package top.yogiczy.mytv.data.repositories.config

import kotlinx.serialization.Serializable

/**
 * 远程配置文件（托管在 Gitee 仓库，用户可自行维护）。
 *
 * 推荐托管在 Gitee 仓库的 raw 文件，例如：
 * https://gitee.com/southwind9984/android-tv/raw/main/mytv-config.json
 *
 * 文件示例：
 * ```json
 * {
 *   "musicApiUrl": "http://106.15.25.251:18085",
 *   "musicPlaylistIds": ["3778678", "3779629", "19723756", "2884035"],
 *   "iptvSourceUrl": "http://106.15.25.251:15002/api/live.m3u8",
 *   "epgXmlUrl": "http://106.15.25.251:15002/api/live.xml.gz"
 * }
 * ```
 *
 * 所有字段均可选：缺失或解析失败的字段不会被应用。
 */
@Serializable
data class RemoteConfig(
    val musicApiUrl: String? = null,
    /** 歌单 ID 列表；上游无歌单列表端点，缺失时回退内置榜单 ID */
    val musicPlaylistIds: List<String>? = null,
    val iptvSourceUrl: String? = null,
    val epgXmlUrl: String? = null,
)
