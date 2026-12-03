package top.yogiczy.mytv.data.repositories.music

import kotlinx.coroutines.Dispatchers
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
 * 音乐数据获取（hntv-api 的 /api/music 代理层）
 */
class MusicRepository {
    private val log = Logger.create(javaClass.simpleName)

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun getJson(url: String): String = withContext(Dispatchers.IO) {
        log.d("请求音乐接口: $url")

        val request = Request.Builder().url(url).build()

        try {
            OkHttpClientProvider.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("音乐接口请求失败: ${response.code}")
                }
                return@withContext response.body!!.string()
            }
        } catch (ex: Exception) {
            log.e("音乐接口请求失败", ex)
            throw Exception("音乐接口请求失败，请检查网络连接", ex)
        }
    }

    /**
     * 获取歌单列表（hntv-api 静态+动态合并）
     */
    suspend fun getPlaylists(apiUrl: String): List<MusicPlaylist> = withContext(Dispatchers.IO) {
        val body = getJson("$apiUrl/api/music/playlists")
        try {
            json.decodeFromString<PlaylistsResponse>(body).playlists
        } catch (ex: Exception) {
            log.e("解析歌单列表失败", ex)
            throw Exception("解析歌单列表失败", ex)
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
    ): MusicPlaylistDetail = withContext(Dispatchers.IO) {
        val body = getJson("$apiUrl/api/music/playlist?id=$playlistId&pageNum=$pageNum&pageSize=$pageSize")
        try {
            json.decodeFromString<PlaylistDetailResponse>(body).data
        } catch (ex: Exception) {
            log.e("解析歌单详情失败", ex)
            throw Exception("解析歌单详情失败", ex)
        }
    }

    /**
     * 搜索歌曲
     */
    suspend fun search(apiUrl: String, keyword: String, limit: Int = 30): List<MusicTrack> =
        withContext(Dispatchers.IO) {
            val body = getJson("$apiUrl/api/music/search?keyword=${keyword.urlEncode()}&limit=$limit")
            try {
                json.decodeFromString<SearchResponse>(body).tracks
            } catch (ex: Exception) {
                log.e("解析搜索结果失败", ex)
                throw Exception("解析搜索结果失败", ex)
            }
        }

    /**
     * 获取歌曲播放地址（网易 CDN 直链，播放器直连）
     */
    suspend fun getPlayUrl(apiUrl: String, musicId: String, level: String): String =
        withContext(Dispatchers.IO) {
            val body = getJson("$apiUrl/api/music/play?id=$musicId&level=$level")
            try {
                json.decodeFromString<PlayResponse>(body).url
            } catch (ex: Exception) {
                log.e("解析播放地址失败", ex)
                throw Exception("解析播放地址失败", ex)
            }
        }

    private fun String.urlEncode(): String =
        java.net.URLEncoder.encode(this, "UTF-8")

    @Serializable
    private data class PlaylistsResponse(val playlists: List<MusicPlaylist> = emptyList())

    @Serializable
    private data class PlaylistDetailResponse(val data: MusicPlaylistDetail = MusicPlaylistDetail())

    @Serializable
    private data class SearchResponse(val tracks: List<MusicTrack> = emptyList())

    @Serializable
    private data class PlayResponse(val url: String = "")
}
