package top.yogiczy.mytv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yogiczy.mytv.data.entities.LrcParser

class LrcParserTest {
    @Test
    fun `解析标准LRC并按时间排序`() {
        val lrc = """
            [00:16.47]第二句
            [00:01.00]第一句
            [01:05.94]第三句
        """.trimIndent()

        val lines = LrcParser.parse(lrc)

        assertEquals(3, lines.size)
        assertEquals(1_000L, lines[0].timeMs)
        assertEquals("第一句", lines[0].text)
        assertEquals(16_470L, lines[1].timeMs)
        assertEquals(65_940L, lines[2].timeMs)
    }

    @Test
    fun `跳过元信息行与空行`() {
        val lrc = """
            [ti:降温]
            [ar:Zzh]
            [00:00.00] 作词 : emo王子

            [00:16.59]你的爱像反季节思念
        """.trimIndent()

        val lines = LrcParser.parse(lrc)

        assertEquals(2, lines.size)
        assertEquals("作词 : emo王子", lines[0].text)
        assertEquals("你的爱像反季节思念", lines[1].text)
    }

    @Test
    fun `一行多个时间标签展开为多行`() {
        val lines = LrcParser.parse("[00:10.00][00:20.00]重复歌词")

        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals(20_000L, lines[1].timeMs)
        assertEquals("重复歌词", lines[1].text)
    }

    @Test
    fun `支持三位毫秒精度`() {
        val lines = LrcParser.parse("[02:03.456]高精度")

        assertEquals(1, lines.size)
        assertEquals(123_456L, lines[0].timeMs)
    }

    @Test
    fun `空歌词返回空列表`() {
        assertTrue(LrcParser.parse("").isEmpty())
        assertTrue(LrcParser.parse("  \n ").isEmpty())
        assertTrue(LrcParser.parse("[ti:只有元信息]").isEmpty())
    }
}
