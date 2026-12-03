package top.yogiczy.mytv.data.entities

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 音乐歌单
 */
@Serializable
data class MusicPlaylist(
    /** 歌单ID */
    val id: String = "",

    /** 歌单名 */
    val name: String = "",

    /** 歌单封面 */
    @SerialName("coverImgUrl") val coverUrl: String = "",

    /** 歌曲总数 */
    val trackCount: Int = 0,

    /** 歌单简介 */
    val description: String = "",

    /** 创建者（官方榜单为“网易云音乐”） */
    val creator: String = "",
)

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
