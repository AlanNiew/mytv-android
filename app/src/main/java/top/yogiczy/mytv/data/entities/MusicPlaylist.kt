package top.yogiczy.mytv.data.entities

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 音乐歌单
 *
 * 两个接口的封面字段名不同：列表接口 /api/music/playlists 返回 coverUrl，
 * 详情接口 /api/music/playlist 返回 coverImgUrl，这里两者都接收。
 */
@Serializable
data class MusicPlaylist(
    /** 歌单ID */
    val id: String = "",

    /** 歌单名 */
    val name: String = "",

    /** 歌单详情接口返回的封面 */
    @SerialName("coverImgUrl") val coverImgUrl: String = "",

    /** 歌单列表接口返回的封面 */
    @SerialName("coverUrl") val listCoverUrl: String = "",

    /** 歌曲总数 */
    val trackCount: Int = 0,

    /** 歌单简介 */
    val description: String = "",

    /** 创建者（官方榜单为“网易云音乐”） */
    val creator: String = "",
) {
    /** 统一封面地址（优先详情接口字段，兼容列表接口字段） */
    val coverUrl: String get() = coverImgUrl.ifBlank { listCoverUrl }
}

/**
 * 歌单详情（歌单信息 + 歌曲分页）
 */
@Serializable
data class MusicPlaylistDetail(
    val playlist: MusicPlaylist = MusicPlaylist(),
    val tracks: List<MusicTrack> = emptyList(),
    val pageNum: Int = 1,
    val pageSize: Int = 0,
    val total: Int = 0,
    val pageCount: Int = 0,
)
