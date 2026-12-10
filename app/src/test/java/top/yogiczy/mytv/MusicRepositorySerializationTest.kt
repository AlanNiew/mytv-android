package top.yogiczy.mytv

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.data.entities.MusicPlaylist
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack

/**
 * 守护 live-source 音乐后台代理（/api/music 系列接口）的响应契约：
 * - playlists / playlist / search / play / lyrics 各自的包裹结构
 * - music_id 既可能是数字也可能是字符串
 */
class MusicRepositorySerializationTest {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Serializable
    private data class PlaylistsStub(val playlists: List<MusicPlaylist> = emptyList())

    @Serializable
    private data class DetailStub(val data: MusicPlaylistDetail? = null)

    @Serializable
    private data class SearchStub(val tracks: List<MusicTrack> = emptyList())

    @Serializable
    private data class PlayStub(val url: String = "")

    @Serializable
    private data class LyricsStub(val data: LyricsDataStub? = null)

    @Serializable
    private data class LyricsDataStub(val lyrics: String = "")

    @Test
    fun `后台歌单列表包含后台维护的歌单与封面字段`() {
        val body = """
            {"playlists":[
              {"id":"19723756","name":"飙升榜","coverUrl":"http://c1.jpg",
               "creator":"网易云音乐","description":"每日更新","trackCount":100},
              {"id":"7886271216","name":"百听不厌","coverUrl":null,
               "creator":null,"description":null,"trackCount":98}
            ]}
        """.trimIndent()

        val playlists = json.decodeFromString<PlaylistsStub>(body).playlists
        assertEquals(2, playlists.size)
        assertEquals("19723756", playlists[0].id)
        assertEquals("飙升榜", playlists[0].name)
        assertEquals("http://c1.jpg", playlists[0].coverUrl)
        assertEquals("网易云音乐", playlists[0].creator)
        assertEquals("百听不厌", playlists[1].name)
        assertEquals(98, playlists[1].trackCount)
        // 后台自建歌单这些字段可能为 null，应回落到实体默认值而不是抛解码异常
        assertEquals("", playlists[1].coverUrl)
        assertEquals("", playlists[1].creator)
        assertEquals("", playlists[1].description)
    }

    @Test
    fun `歌单详情解析为 data 包裹的分页数据`() {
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
    fun `搜索结果 music_id 为数字时仍正确解码`() {
        val body = """
            {"tracks":[{
              "music_id":3404293607,"music_name":"稻香","artist":"周杰伦","album":"魔杰座",
              "duration":218.462,"pic_url":"http://p3.music.126.net/x.jpg"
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
    fun `播放直链与歌词分别解析为独立包裹`() {
        assertEquals(
            "http://m802.music.126.net/a.mp3",
            json.decodeFromString<PlayStub>("""{"url":"http://m802.music.126.net/a.mp3"}""").url,
        )
        val lyrics = json.decodeFromString<LyricsStub>(
            """{"data":{"lyrics":"[00:00.00] 作词 : 测试"}}""",
        ).data?.lyrics ?: ""
        assertEquals("[00:00.00] 作词 : 测试", lyrics)
    }
}
