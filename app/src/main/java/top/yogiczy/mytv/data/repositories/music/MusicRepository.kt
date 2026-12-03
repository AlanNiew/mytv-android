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
 * 音乐数据获取（hntv-api 后台代理层）
 *
 * 服务地址默认 http://60.204.147.98:15002（hntv-api）；后台持有公用会员 cookie，
 * App 不直连上游 15001，也不保存任何会员凭证。端点：
 * - GET /api/music/playlists            -> { playlists: [MusicPlaylist] }
 * - GET /api/music/playlist?id=&pageNum=&pageSize= -> { data: MusicPlaylistDetail }
 * - GET /api/music/search?keyword=&limit= -> { tracks: [MusicTrack] }
 * - GET /api/music/play?id=&level=       -> { url, level }（网易 CDN 直链）
 * - GET /api/music/lyrics?id=            -> { data: { lyrics } }
 *
 * 歌单列表由后台管理（SQLite 唯一数据源），App 不再维护歌单 ID。
 */
class MusicRepository {
    private val log = Logger.create(javaClass.simpleName)

    private val json = Json { ignoreUnknownKeys = true }

    /** 获取后台维护的歌单列表（空列表视为后台尚未配置，展示错误提示） */
    suspend fun getPlaylists(apiUrl: String): List<MusicPlaylist> {
        val body = getJson("$apiUrl/api/music/playlists")
        val playlists = json.decodeFromString<PlaylistsResponse>(body).playlists
        if (playlists.isEmpty()) {
            throw Exception("后台尚未配置音乐歌单")
        }
        return playlists
    }

    /** 获取歌单详情（歌曲分页） */
    suspend fun getPlaylistDetail(
        apiUrl: String,
        playlistId: String,
        pageNum: Int = 1,
        pageSize: Int = 100,
    ): MusicPlaylistDetail {
        val url = "$apiUrl/api/music/playlist?id=${playlistId.urlEncode()}" +
            "&pageNum=$pageNum&pageSize=$pageSize"
        return json.decodeFromString<PlaylistDetailResponse>(getJson(url)).data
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
        return json.decodeFromString<SearchResponse>(getJson(url)).tracks
    }

    /**
     * 获取歌词（LRC 文本）。
     * 注意：搜索/歌单返回的 lyrics 字段通常为空，必须单独请求 /api/music/lyrics。
     * 拉取失败交由调用方静默降级（没有歌词不影响播放）。
     */
    suspend fun getLyrics(apiUrl: String, musicId: String): String {
        val url = "$apiUrl/api/music/lyrics?id=${musicId.urlEncode()}"
        return json.decodeFromString<LyricsResponse>(getJson(url)).data?.lyrics
            ?: throw Exception("歌词数据为空")
    }

    /**
     * 获取歌曲播放地址（网易 CDN 直链，播放器直连）。
     * 后台对部分歌曲会返回 HTTP 502（版权/登录限制），此处抛出错误供上层跳过。
     */
    suspend fun getPlayUrl(apiUrl: String, musicId: String, level: String): String {
        val url = "$apiUrl/api/music/play?id=${musicId.urlEncode()}&level=$level"
        val response = json.decodeFromString<PlayResponse>(getJson(url))
        return response.url.ifBlank { throw Exception("播放地址为空") }
    }

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        log.d("GET $url")
        val request = Request.Builder().url(url).build()
        val response = try {
            OkHttpClientProvider.client.newCall(request).execute()
        } catch (ex: Exception) {
            log.e("音乐接口请求失败", ex)
            throw Exception("音乐接口请求失败，请检查网络连接", ex)
        }
        response.use {
            val body = it.body?.string()
            if (!it.isSuccessful) {
                // 后台 Flask 错误响应为 {"error": "..."}，尽量透出原文方便定位
                val error = body?.let { text ->
                    runCatching { json.decodeFromString<ErrorResponse>(text).error }.getOrNull()
                }
                throw Exception(
                    listOfNotNull(error, "HTTP ${it.code}").joinToString("：").let { msg ->
                        "音乐接口请求失败: $msg"
                    }
                )
            }
            body ?: throw Exception("音乐接口响应为空")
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
    private data class PlayResponse(val url: String = "")

    @Serializable
    private data class LyricsData(val lyrics: String = "")

    @Serializable
    private data class ErrorResponse(val error: String? = null)

    private companion object {
        /** 上游单页最大返回条数 */
        const val PAGE_SIZE = 100

        /** 合并翻页的上限（防止超大歌单发起过多请求） */
        const val MAX_PAGES = 20
    }
}
