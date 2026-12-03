package top.yogiczy.mytv.data.entities

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive

/**
 * 音乐歌曲（GeWhale 网易云接口返回）
 *
 * 注意：上游 music_id 在不同响应里既可能是数字（3404293607）也可能是字符串，
 * 这里用 [FlexibleStringSerializer] 统一兼容，避免 kotlinx.serialization 因
 * 数字无法解码到 String 而抛异常。
 */
@Serializable
data class MusicTrack(
    /** 歌曲ID */
    @Serializable(with = FlexibleStringSerializer::class)
    @SerialName("music_id") val musicId: String = "",

    /** 歌曲名 */
    @SerialName("music_name") val name: String = "",

    /** 歌手 */
    val artist: String = "",

    /** 专辑 */
    val album: String = "",

    /** 时长（秒，上游返回 float） */
    val duration: Double = 0.0,

    /** 封面地址（上游字段为 pic_url） */
    @SerialName("pic_url") val coverUrl: String = "",
) {
    companion object {
        val EXAMPLE = MusicTrack(
            musicId = "186016",
            name = "稻香",
            artist = "周杰伦",
            album = "魔杰座",
            duration = 221.0,
            coverUrl = "",
        )
    }
}

/**
 * 兼容字符串/数字的 String 序列化器：把任意 JSON 原始值的字符串表示作为结果。
 * 仅用于上游字段类型不稳定的场景（如 music_id）。
 */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        if (decoder is JsonDecoder) {
            val element = decoder.decodeJsonElement()
            return if (element is JsonPrimitive) element.content else element.toString()
        }
        return decoder.decodeString()
    }

    override fun serialize(encoder: Encoder, value: String) =
        encoder.encodeString(value)
}
