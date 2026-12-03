package top.yogiczy.mytv.data.entities

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 音乐歌曲（ge-whale-music 网易云接口返回）
 */
@Serializable
data class MusicTrack(
    /** 歌曲ID */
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
