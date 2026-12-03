package top.yogiczy.mytv

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.data.entities.MusicPlaylistDetail
import top.yogiczy.mytv.data.entities.MusicTrack

/**
 * 守护上游统一信封 {code,message,data} 及关键字段契约：
 * - music_id 既可能是数字也可能是字符串
 * - 歌单详情分页字段、播放直链、失败时 data=null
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
    private data class PlayData(val url: String = "")

    @Test
    fun `搜索返回歌曲数组且 music_id 为数字时正确解码`() {
        val body = """
            {"code":200,"message":"成功","data":[{
              "music_id":3404293607,
              "music_name":"稻香",
              "artist":"周杰伦",
              "album":"魔杰座",
              "duration":218.462,
              "pic_url":"http://p3.music.126.net/x.jpg",
              "player_url":null,
              "lyrics":""
            }]}
        """.trimIndent()

        val track = json.decodeFromString<Envelope<List<MusicTrack>>>(body).data!!.single()
        assertEquals("3404293607", track.musicId)
        assertEquals("稻香", track.name)
        assertEquals("周杰伦", track.artist)
        assertEquals(218.462, track.duration, 0.0001)
        assertEquals("http://p3.music.126.net/x.jpg", track.coverUrl)
    }

    @Test
    fun `歌单详情解析为分页数据`() {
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
    fun `播放地址解析为 CDN 直链`() {
        val body = """{"code":200,"message":"成功","data":{"url":"http://m801.music.126.net/a.mp3"}}"""
        val data = json.decodeFromString<Envelope<PlayData>>(body).data!!
        assertEquals("http://m801.music.126.net/a.mp3", data.url)
    }

    @Test
    fun `失败响应 code 非200 且 data 为空`() {
        val body = """{"code":500,"message":"获取播放地址失败","data":null}"""
        val envelope = json.decodeFromString<Envelope<PlayData>>(body)
        assertEquals(500, envelope.code)
        assertEquals("获取播放地址失败", envelope.message)
        assertNull(envelope.data)
    }
}
