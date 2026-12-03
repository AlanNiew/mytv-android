package top.yogiczy.mytv.data.repositories.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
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
 * 音乐数据获取（GeWhale 网易云接口服务代理层）
 *
 * 上游服务（默认 http://60.204.147.98:15001/）统一返回信封：
 * `{ "code": 200, "message": "成功", "data": ..., "timestamp": "..." }`
 * - GET  /search?keyword=&limit=          -> data: [MusicTrack]
 * - GET  /music?id=                       -> data: MusicTrack
 * - GET  /player?id=&level=               -> data: { url }
 * - POST /playlist {id,pageNum,pageSize}  -> data: MusicPlaylistDetail
 *
 * 该服务没有"歌单列表"端点，歌单列表由 App 维护的歌单ID逐个探测详情得到。
 */
class MusicRepository {
    private val log = Logger.create(javaClass.simpleName)

    private val json = Json { ignoreUnknownKeys = true }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * 获取歌单列表：并发拉取每个歌单的详情，取回歌单名/封面/曲目数。
     * 部分歌单失败时用占位信息兜底；若全部失败（通常是网络不可达）则抛出异常，
     * 让界面展示错误提示而不是一串无意义的占位卡片。
     */
    suspend fun getPlaylists(
        apiUrl: String,
        playlistIds: List<String>,
    ): List<MusicPlaylist> = coroutineScope {
        if (playlistIds.isEmpty()) return@coroutineScope emptyList()

        val results = playlistIds.map { id ->
            async(Dispatchers.IO) {
                id to try {
                    Result.success(
                        getPlaylistDetail(apiUrl, id, pageNum = 1, pageSize = 1).playlist
                    )
                } catch (ex: Exception) {
                    log.e("加载歌单失败: $id", ex)
                    Result.failure(ex)
                }
            }
        }.awaitAll()

        val hasSuccess = results.any { (_, result) ->
            result.getOrNull()?.id?.isNotBlank() == true
        }
        if (!hasSuccess) {
            throw results.firstNotNullOfOrNull { (_, result) -> result.exceptionOrNull() }
                ?: Exception("加载歌单失败")
        }

        results.map { (id, result) ->
            result.getOrNull()?.takeIf { it.id.isNotBlank() }
                ?: MusicPlaylist(id = id, name = "歌单 $id")
        }
    }

    /**
     * 获取歌单详情（歌曲分页）
     */
    suspend fun getPlaylistDetail(
        apiUrl: String,
        playlistId: String,
        pageNum: Int = 1,
        pageSize: Int = 100,
    ): MusicPlaylistDetail {
        val body = postJson(
            "$apiUrl/playlist",
            """{"id":"$playlistId","pageNum":$pageNum,"pageSize":$pageSize}""",
        )
        return decode(body)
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

    /**
     * 搜索歌曲
     */
    suspend fun search(apiUrl: String, keyword: String, limit: Int = 30): List<MusicTrack> {
        val body = getJson("$apiUrl/search?keyword=${keyword.urlEncode()}&limit=$limit")
        return decode(body)
    }

    /**
     * 获取歌词（LRC 文本）。
     * 注意：/search、/music 返回的 lyrics 字段通常为空，必须单独请求 /lyrics。
     * 拉取失败交由调用方静默降级（没有歌词不影响播放）。
     */
    suspend fun getLyrics(apiUrl: String, musicId: String): String {
        val body = getJson("$apiUrl/lyrics?id=$musicId")
        return decode<LyricsData>(body).lyrics
    }

    /**
     * 获取歌曲播放地址（网易 CDN 直链，播放器直连）。
     * 上游对部分歌曲会返回 code=500（版权/登录限制），此处抛出.message 供上层跳过。
     */
    suspend fun getPlayUrl(apiUrl: String, musicId: String, level: String): String {
        val body = getJson("$apiUrl/player?id=$musicId&level=$level")
        return decode<PlayerData>(body).url
    }

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        log.d("GET $url")
        execute(Request.Builder().url(url).build())
    }

    private suspend fun postJson(url: String, body: String): String = withContext(Dispatchers.IO) {
        log.d("POST $url")
        execute(
            Request.Builder()
                .url(url)
                .post(body.toRequestBody(jsonMediaType))
                .build()
        )
    }

    private fun execute(request: Request): String {
        val response = try {
            OkHttpClientProvider.client.newCall(request).execute()
        } catch (ex: Exception) {
            log.e("音乐接口请求失败", ex)
            throw Exception("音乐接口请求失败，请检查网络连接", ex)
        }
        response.use {
            if (!it.isSuccessful) {
                throw Exception("音乐接口请求失败: HTTP ${it.code}")
            }
            return it.body?.string() ?: throw Exception("音乐接口响应为空")
        }
    }

    /** 解析统一信封，code 非 200 时抛出上游 message */
    private inline fun <reified T> decode(body: String): T {
        val response = json.decodeFromString<ApiResponse<T>>(body)
        if (response.code != 200) {
            throw Exception(response.message.ifBlank { "音乐接口错误码 ${response.code}" })
        }
        return response.data ?: throw Exception("音乐接口返回空数据")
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
    private data class PlayerData(val url: String = "")

    @Serializable
    private data class LyricsData(val lyrics: String = "")

    private companion object {
        /** 上游单页最大返回条数 */
        const val PAGE_SIZE = 100

        /** 合并翻页的上限（防止超大歌单发起过多请求） */
        const val MAX_PAGES = 20
    }
}
