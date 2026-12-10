package top.yogiczy.mytv.data.repositories.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import top.yogiczy.mytv.data.OkHttpClientProvider
import top.yogiczy.mytv.data.entities.MusicPlaylist
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack
import top.yogiczy.mytv.utils.Logger

/**
 * 音乐数据获取（live-source 后台代理，地址默认 http://106.15.25.251:15002）。
 *
 * 歌单列表由后台管理页 /admin/music 维护，App 启动时动态拉取，不写死 ID。
 * 这些端点无统一 code 信封，各自结构如下：
 * - GET  /api/music/playlists                  -> {"playlists":[...]}
 * - GET  /api/music/playlist?id=&pageNum=&pageSize= -> {"data":{playlist,tracks,...}}
 * - GET  /api/music/search?keyword=&limit=     -> {"tracks":[...]}
 * - GET  /api/music/play?id=&level=            -> {"url":"..."}
 * - GET  /api/music/lyrics?id=                 -> {"data":{"lyrics":"..."}}
 */
class MusicRepository {
    private val log = Logger.create(javaClass.simpleName)

    // 后台自建歌单的 description/creator/cover 等字段可能是 null，统一回落到实体默认值
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** 从后台拉取用户维护的歌单列表（顺序即后台排序） */
    suspend fun getPlaylists(apiUrl: String): List<MusicPlaylist> {
        val playlists = json.decodeFromString<PlaylistsResponse>(
            request("$apiUrl/api/music/playlists"),
        ).playlists
        if (playlists.isEmpty()) throw Exception("后台尚未配置音乐歌单")
        return playlists
    }

    /** 获取歌单详情（歌曲分页） */
    suspend fun getPlaylistDetail(
        apiUrl: String,
        playlistId: String,
        pageNum: Int = 1,
        pageSize: Int = 100,
    ): MusicPlaylistDetail {
        val url =
            "$apiUrl/api/music/playlist?id=${playlistId.urlEncode()}&pageNum=$pageNum&pageSize=$pageSize"
        return json.decodeFromString<PlaylistDetailResponse>(request(url)).data
            ?: throw Exception("歌单数据为空")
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
        val url = "$apiUrl/api/music/search?keyword=${keyword.urlEncode()}&limit=$limit"
        return json.decodeFromString<SearchResponse>(request(url)).tracks
    }

    /**
     * 获取歌词（LRC 文本）。
     * 搜索/歌单返回的 lyrics 字段通常为空，必须单独请求 /lyrics。
     * 拉取失败交由调用方静默降级（没有歌词不影响播放）。
     */
    suspend fun getLyrics(apiUrl: String, musicId: String): String {
        val url = "$apiUrl/api/music/lyrics?id=${musicId.urlEncode()}"
        return json.decodeFromString<LyricsResponse>(request(url)).data?.lyrics ?: ""
    }

    /**
     * 获取歌曲播放地址（网易 CDN 直链，播放器直连）。
     * 每首歌都要重新拉取：CDN 链接带时效参数，不能缓存复用。
     * 部分歌曲上游取不到地址，此处抛出错误供上层跳过。
     */
    suspend fun getPlayUrl(apiUrl: String, musicId: String, level: String): String {
        val url = "$apiUrl/api/music/play?id=${musicId.urlEncode()}&level=$level"
        val data = json.decodeFromString<PlayResponse>(request(url))
        return data.url.ifBlank { throw Exception("播放地址为空") }
    }

    private suspend fun request(url: String): String = withContext(Dispatchers.IO) {
        log.d("音乐接口请求 $url")
        val builder = Request.Builder().url(url)
        val response = try {
            OkHttpClientProvider.client.newCall(builder.build()).execute()
        } catch (ex: Exception) {
            log.e("音乐接口请求失败", ex)
            throw Exception("音乐接口请求失败，请检查网络连接", ex)
        }
        response.use {
            val text = it.body?.string()
            if (!it.isSuccessful) {
                val error = text?.let { body ->
                    runCatching { json.decodeFromString<ErrorResponse>(body).error }.getOrNull()
                }
                val detail = error?.takeIf { it.isNotBlank() }?.let { "：$it" } ?: ""
                throw Exception("音乐接口请求失败$detail：HTTP ${it.code}")
            }
            text ?: throw Exception("音乐接口响应为空")
        }
    }

    private fun String.urlEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8")

    @Serializable
    private data class PlaylistsResponse(val playlists: List<MusicPlaylist> = emptyList())

    @Serializable
    private data class PlaylistDetailResponse(val data: MusicPlaylistDetail? = null)

    @Serializable
    private data class SearchResponse(val tracks: List<MusicTrack> = emptyList())

    @Serializable
    private data class LyricsResponse(val data: LyricsData? = null)

    @Serializable
    private data class LyricsData(val lyrics: String = "")

    @Serializable
    private data class PlayResponse(val url: String = "")

    @Serializable
    private data class ErrorResponse(val error: String = "")

    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 20
    }
}
