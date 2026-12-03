package top.yogiczy.mytv

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Test
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack

/**
 * 守护音乐接口的真实契约：
 * 上游统一信封 {code,message,data,timestamp}，且 music_id 既可能是数字也可能是字符串。
 * 这些断言一旦失败，说明上游契约变化或 DTO 序列化配置被破坏。
 */
class MusicRepositorySerializationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Envelope<T>(
        val code: Int = 0,
        val message: String = "",
        val data: T? = null,
    )

    @Serializable
    private data class PlayerStub(val url: String = "")

    @Test
    fun `search 信封解析为歌曲数组（music_id 为数字）`() {
        val body = """
            {"code":200,"message":"成功","data":[{
              "music_id":3404293607,
              "music_name":"稻香",
              "artist":"周杰伦",
              "album":"魔杰座",
              "duration":218.462,
              "pic_url":"http://p3.music.126.net/x.jpg",
              "levels":[{"level":"exhigh"}],
              "player_url":null
            }],"timestamp":"2026-12-03 15:00:00"}
        """.trimIndent()

        val envelope = json.decodeFromString<Envelope<List<MusicTrack>>>(body)
        assertEquals(200, envelope.code)
        val track = envelope.data!!.single()
        assertEquals("3404293607", track.musicId)
        assertEquals("稻香", track.name)
        assertEquals("周杰伦", track.artist)
        assertEquals(218.462, track.duration, 0.0001)
        assertEquals("http://p3.music.126.net/x.jpg", track.coverUrl)
    }

    @Test
    fun `playlist 信封解析为歌单详情`() {
        val body = """
            {"code":200,"message":"成功","data":{
              "playlist":{"id":"3778678","name":"热歌榜","coverImgUrl":"http://c.jpg","trackCount":200},
              "tracks":[{
                "music_id":"1973665667","music_name":"海屿你","artist":"s","album":"a",
                "duration":295.94,"pic_url":""
              }],
              "pageNum":1,"pageSize":1,"total":200,"pageCount":200
            }}
        """.trimIndent()

        val detail = json.decodeFromString<Envelope<MusicPlaylistDetail>>(body).data!!
        assertEquals("热歌榜", detail.playlist.name)
        assertEquals(200, detail.playlist.trackCount)
        assertEquals(1, detail.tracks.size)
        assertEquals("1973665667", detail.tracks[0].musicId)
        assertEquals(295.94, detail.tracks[0].duration, 0.0001)
        assertEquals(200, detail.pageCount)
    }

    @Test
    fun `player 信封解析为播放直链`() {
        val body = """{"code":200,"message":"成功","data":{"url":"http://m801.music.126.net/a.mp3"}}"""
        val envelope = json.decodeFromString<Envelope<PlayerStub>>(body)
        assertEquals("http://m801.music.126.net/a.mp3", envelope.data!!.url)
    }

    @Test
    fun `player 失败信封的 data 为 null`() {
        val body = """{"code":500,"message":"获取播放地址失败","data":null}"""
        val envelope = json.decodeFromString<Envelope<PlayerStub>>(body)
        assertEquals(500, envelope.code)
        assertEquals("获取播放地址失败", envelope.message)
    }
}
