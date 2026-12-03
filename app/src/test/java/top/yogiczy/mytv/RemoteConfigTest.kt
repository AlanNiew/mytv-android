package top.yogiczy.mytv

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.yogiczy.mytv.data.repositories.config.RemoteConfig

/**
 * 远程配置解析测试：保证用户维护的 JSON 格式契约稳定。
 */
class RemoteConfigTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `完整配置正确解析`() {
        val body = """
            {"musicApiUrl":"http://a:18085","musicPlaylistIds":["1","2"],
             "iptvSourceUrl":"http://a:15002/live.m3u8","epgXmlUrl":"http://a:15002/epg.xml"}
        """.trimIndent()
        val config = json.decodeFromString<RemoteConfig>(body)
        assertEquals("http://a:18085", config.musicApiUrl)
        assertEquals(listOf("1", "2"), config.musicPlaylistIds)
        assertEquals("http://a:15002/live.m3u8", config.iptvSourceUrl)
        assertEquals("http://a:15002/epg.xml", config.epgXmlUrl)
    }

    @Test
    fun `缺失字段与未知字段安全忽略`() {
        val body = """{"musicApiUrl":"http://a:18085","unknownField":123}"""
        val config = json.decodeFromString<RemoteConfig>(body)
        assertEquals("http://a:18085", config.musicApiUrl)
        assertNull(config.musicPlaylistIds)
        assertNull(config.iptvSourceUrl)
        assertNull(config.epgXmlUrl)
    }

    @Test
    fun `空JSON得到全空配置`() {
        val config = json.decodeFromString<RemoteConfig>("{}")
        assertNull(config.musicApiUrl)
        assertNull(config.musicPlaylistIds)
        assertNull(config.iptvSourceUrl)
        assertNull(config.epgXmlUrl)
    }
}
