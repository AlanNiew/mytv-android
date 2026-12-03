package top.yogiczy.mytv

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.data.entities.MusicPlaylist
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack

/**
 * 守护 hntv-api 音乐接口的响应契约：
 * 歌单列表 {playlists}、详情 {data}、播放 {url}、搜索 {tracks}，
 * 且 music_id 既可能是数字也可能是字符串（上游原样保留网易云字段）。
 */
class MusicRepositorySerializationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PlaylistsStub(val playlists: List<MusicPlaylist> = emptyList())

    @Serializable
    private data class DetailStub(val data: MusicPlaylistDetail? = null)

    @Serializable
    private data class SearchStub(val tracks: List<MusicTrack> = emptyList())

    @Serializable
    private data class PlayStub(val url: String = "")

    @Test
    fun `搜索返回歌曲数组且 music_id 为数字时正确解码`() {
        val body = """
            {"tracks":[{
              "music_id":3404293607,
              "music_name":"稻香",
              "artist":"周杰伦",
              "album":"魔杰座",
              "duration":218.462,
              "pic_url":"http://p3.music.126.net/x.jpg",
              "levels":[{"level":"exhigh"}],
              "player_url":null
            }]}
        """.trimIndent()

        val track = json.decodeFromString<SearchStub>(body).tracks.single()
        assertEquals("3404293607", track.musicId)
        assertEquals("稻香", track.name)
        assertEquals("周杰伦", track.artist)
        assertEquals(218.462, track.duration, 0.0001)
        assertEquals("http://p3.music.126.net/x.jpg", track.coverUrl)
    }

    @Test
    fun `歌单列表解析为后台维护的歌单对象`() {
        val body = """
            {"playlists":[{"id":"3778678","name":"热歌榜","coverUrl":"http://c.jpg",
              "trackCount":200,"description":"每日更新","creator":"网易云音乐"}]}
        """.trimIndent()

        val playlist = json.decodeFromString<PlaylistsStub>(body).playlists.single()
        assertEquals("3778678", playlist.id)
        assertEquals("热歌榜", playlist.name)
        assertEquals("http://c.jpg", playlist.coverUrl)
        assertEquals(200, playlist.trackCount)
        assertEquals("网易云音乐", playlist.creator)
    }

    @Test
    fun `歌单详情解析为分页数据`() {
        val body = """
            {"data":{
              "playlist":{"id":"3778678","name":"热歌榜","coverImgUrl":"http://c.jpg","trackCount":200},
              "tracks":[{
                "music_id":"1973665667","music_name":"海屿你","artist":"s","album":"a",
                "duration":295.94,"pic_url":""
              }],
              "pageNum":1,"pageSize":1,"total":200,"pageCount":200
            }}
        """.trimIndent()

        val detail = json.decodeFromString<DetailStub>(body).data!!
        assertEquals("热歌榜", detail.playlist.name)
        assertEquals(200, detail.playlist.trackCount)
        assertEquals(1, detail.tracks.size)
        assertEquals("1973665667", detail.tracks[0].musicId)
        assertEquals(295.94, detail.tracks[0].duration, 0.0001)
        assertEquals(200, detail.pageCount)
    }

    @Test
    fun `播放地址解析为 CDN 直链`() {
        val body = """{"url":"http://m801.music.126.net/a.mp3","level":"exhigh"}"""
        assertEquals("http://m801.music.126.net/a.mp3", json.decodeFromString<PlayStub>(body).url)
    }
}
