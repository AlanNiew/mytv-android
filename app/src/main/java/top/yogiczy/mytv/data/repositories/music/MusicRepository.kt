package top.yogiczy.mytv.data.repositories.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import top.yogiczy.mytv.data.OkHttpClientProvider
import top.yogiczy.mytv.data.entities.MusicPlaylist
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack
import top.yogiczy.mytv.utils.Logger

/**
 * 音乐数据获取（GeWhale 网易云接口服务，直连，无 /api 前缀）。
 *
 * 地址默认 http://106.15.25.251:18085；所有响应统一为 {code,message,data} 信封：
 * - POST /playlist  body {"id":歌单ID,"pageNum":..,"pageSize":..} -> data 为歌单详情
 * - GET  /search?keyword=&limit=    -> data 为歌曲数组
 * - GET  /player?id=&level=         -> data 为播放直链
 * - GET  /lyrics?id=                -> data 为 LRC 文本
 *
 * 上游没有歌单列表端点，歌单列表由传入的 ID 列表逐个拉取详情拼成；
 * 会员 cookie 由服务端持有，App 不保存任何会员凭证。
 */
class MusicRepository {
    private val log = Logger.create(javaClass.simpleName)

    private val json = Json { ignoreUnknownKeys = true }

    /** 按传入的歌单 ID 并发获取歌单概览（单个失败用占位卡，全部失败才抛出错误） */
    suspend fun getPlaylists(
        apiUrl: String,
        playlistIds: List<String>,
    ): List<MusicPlaylist> = coroutineScope {
        val results = playlistIds.map { id ->
            async(Dispatchers.IO) {
                runCatching {
                    val detail = getPlaylistDetail(apiUrl, id, pageNum = 1, pageSize = 1)
                    val playlist = detail.playlist
                    MusicPlaylist(
                        id = id,
                        name = playlist.name.ifBlank { "歌单 $id" },
                        coverImgUrl = playlist.coverUrl,
                        trackCount = playlist.trackCount,
                        description = playlist.description,
                        creator = playlist.creator,
                    )
                }
            }
        }.awaitAll()

        // 全部失败时展示错误提示，而不是一堆无意义的占位卡
        if (results.all { it.isFailure }) {
            throw results.first().exceptionOrNull() ?: Exception("加载歌单失败")
        }
        results.mapIndexed { index, result ->
            result.getOrNull() ?: MusicPlaylist(
                id = playlistIds[index],
                name = "歌单 ${playlistIds[index]}",
            )
        }
    }

    /** 获取歌单详情（歌曲分页） */
    suspend fun getPlaylistDetail(
        apiUrl: String,
        playlistId: String,
        pageNum: Int = 1,
        pageSize: Int = 100,
    ): MusicPlaylistDetail {
        val body = json.encodeToString(PlaylistRequest(playlistId, pageNum, pageSize))
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        return decodeEnvelope<MusicPlaylistDetail>(request("$apiUrl/playlist", body))
    }

    /**
     * 获取歌单全部歌曲：先取第一页获知页数，再并发拉取其余页并合并。
     * 上游单页最多返回 [PAGE_SIZE] 首（即使 pageSize 传更大也会被截断），
     * 因此大歌单需要翻页；为防失控最多合并 [MAX_PAGES] 页。
     */
    suspend fun getPlaylistTracks(
        apiUrl: String,
        playlistId: String,
    ): MusicPlaylistDetail = coroutineScope {
        val first = getPlaylistDetail(apiUrl, playlistId, pageNum = 1, pageSize = PAGE_SIZE)
        val pageCount = first.pageCount.coerceIn(1, MAX_PAGES)
        if (pageCount <= 1) {
            return@coroutineScope first
        }
        val rest = (2..pageCount).map { page ->
            async(Dispatchers.IO) {
                getPlaylistDetail(apiUrl, playlistId, pageNum = page, pageSize = PAGE_SIZE)
            }
        }.awaitAll()
        first.copy(tracks = (listOf(first) + rest).flatMap { it.tracks })
    }

    /** 搜索歌曲（无结果返回空列表，不视为错误） */
    suspend fun search(apiUrl: String, keyword: String, limit: Int = 30): List<MusicTrack> {
        val url = "$apiUrl/search?keyword=${keyword.urlEncode()}&limit=$limit"
        return decodeEnvelope<List<MusicTrack>>(request(url))
    }

    /**
     * 获取歌词（LRC 文本）。
     * 搜索/歌单返回的 lyrics 字段通常为空，必须单独请求 /lyrics。
     * 拉取失败交由调用方静默降级（没有歌词不影响播放）。
     */
    suspend fun getLyrics(apiUrl: String, musicId: String): String {
        val url = "$apiUrl/lyrics?id=${musicId.urlEncode()}"
        return decodeEnvelope<LyricsData>(request(url)).lyrics
    }

    /**
     * 获取歌曲播放地址（网易 CDN 直链，播放器直连）。
     * 部分歌曲上游返回 code=500（版权/登录限制），此处抛出错误供上层跳过。
     */
    suspend fun getPlayUrl(apiUrl: String, musicId: String, level: String): String {
        val url = "$apiUrl/player?id=${musicId.urlEncode()}&level=$level"
        val data = decodeEnvelope<PlayData>(request(url))
        return data.url.ifBlank { throw Exception("播放地址为空") }
    }

    private suspend fun request(url: String, body: okhttp3.RequestBody? = null): String =
        withContext(Dispatchers.IO) {
            log.d("音乐接口请求 $url")
            val builder = Request.Builder().url(url)
            if (body != null) builder.post(body)
            val response = try {
                OkHttpClientProvider.client.newCall(builder.build()).execute()
            } catch (ex: Exception) {
                log.e("音乐接口请求失败", ex)
                throw Exception("音乐接口请求失败，请检查网络连接", ex)
            }
            response.use {
                val text = it.body?.string()
                if (!it.isSuccessful) {
                    throw Exception("音乐接口请求失败：HTTP ${it.code}")
                }
                text ?: throw Exception("音乐接口响应为空")
            }
        }

    /** 解析统一信封；code 非 200 或 data 为空都视为错误 */
    private inline fun <reified T> decodeEnvelope(body: String): T {
        val envelope = json.decodeFromString<ApiResponse<T>>(body)
        if (envelope.code != 200) {
            throw Exception(envelope.message.ifBlank { "音乐接口请求失败" })
        }
        return envelope.data ?: throw Exception("音乐接口返回空数据")
    }

    private fun String.urlEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8")

    @Serializable
    private data class ApiResponse<T>(
        val code: Int = 0,
        val message: String = "",
        val data: T? = null,
    )

    @Serializable
    private data class PlaylistRequest(
        val id: String,
        val pageNum: Int,
        val pageSize: Int,
    )

    @Serializable
    private data class PlayData(val url: String = "")

    @Serializable
    private data class LyricsData(val lyrics: String = "")

    private companion object {
        /** 上游单页最大返回条数 */
        const val PAGE_SIZE = 100

        /** 合并翻页的上限（防止超大歌单发起过多请求） */
        const val MAX_PAGES = 20
    }
}
