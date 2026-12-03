package top.yogiczy.mytv.data.entities

/**
 * 一行歌词：时间点（毫秒）+ 文本
 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
)

/**
 * LRC 歌词解析（纯 Kotlin，无第三方依赖）。
 *
 * 支持标准 `[mm:ss.xx]` / `[mm:ss.xxx]` 时间标签；
 * 一行带多个时间标签时会展开成多行；无时间标签的元信息行（如 `[ti:歌名]`）会被跳过。
 */
object LrcParser {
    private val TIME_TAG = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]""")

    fun parse(lrc: String): List<LyricLine> {
        if (lrc.isBlank()) return emptyList()

        val result = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { rawLine ->
            val tags = TIME_TAG.findAll(rawLine).toList()
            // 元信息行、空行没有时间标签，直接跳过
            if (tags.isEmpty()) return@forEach

            val text = rawLine.substring(tags.last().range.endInclusive + 1).trim()
            if (text.isEmpty()) return@forEach

            tags.forEach { tag ->
                val minutes = tag.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = tag.groupValues[2].toLongOrNull() ?: return@forEach
                val fraction = tag.groupValues[3]
                // 小数部分按位数换算：两位是百分秒（47 -> 470ms），三位是毫秒
                val millis = if (fraction.isEmpty()) {
                    0L
                } else {
                    val value = fraction.toLongOrNull() ?: return@forEach
                    value * 1000L / pow10(fraction.length)
                }
                result += LyricLine(minutes * 60_000L + seconds * 1000L + millis, text)
            }
        }
        return result.sortedBy { it.timeMs }
    }

    private fun pow10(n: Int): Long {
        var value = 1L
        repeat(n) { value *= 10 }
        return value
    }
}
