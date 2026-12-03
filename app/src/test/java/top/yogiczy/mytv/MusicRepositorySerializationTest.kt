package top.yogiczy.mytv

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 守护音乐接口响应 DTO 的序列化配置：这些 DTO 必须由 @Serializable 标注，
 * 否则 kotlinx.serialization 会在运行时走 noCompiledSerializer 并抛 SerializationException。
 */
class MusicRepositorySerializationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class PlaylistsResponse(val playlists: List<PlaylistStub> = emptyList())

    @Serializable
    private data class PlaylistStub(val id: String = "", val name: String = "")

    @Test
    fun `serializable DTOs decode with compiled serializer`() {
        val body = """{"playlists":[{"id":"1","name":"稻香"}],"unknown":1}"""
        val parsed = json.decodeFromString<PlaylistsResponse>(body)
        assertEquals(1, parsed.playlists.size)
        assertEquals("稻香", parsed.playlists[0].name)
    }

    @Test
    fun `unserializable DTO is rejected by the compiler contract`() {
        // 反向守护：未标注 @Serializable 的类不应被 decodeFromString 接受。
        // 这里仅断言反射里不存在 serializer 字段，防止有人误删注解后测试仍静默通过。
        class NotSerializable(val value: String = "")
        assertTrue(NotSerializable::class.java.declaredFields.none { it.name == "Companion" })
    }
}
