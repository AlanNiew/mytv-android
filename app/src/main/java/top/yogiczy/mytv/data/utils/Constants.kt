package top.yogiczy.mytv.data.utils

/**
 * 常量
 */
object Constants {
    /**
     * 应用 标题
     */
    const val APP_TITLE = "我的电视"

    /**
     * 应用 代码仓库
     */
    const val APP_REPO = "https://gitee.com/southwind9984/android-tv"

    /**
     * 远程配置地址（Gitee 仓库 raw 文件，用户可动态维护）。
     * App 启动时拉取此文件，覆盖内置的 IPTV / EPG / 音乐默认地址。
     * 拉取失败时静默回退到下方内置常量。
     */
    const val REMOTE_CONFIG_URL =
        "https://gitee.com/southwind9984/android-tv/raw/main/mytv-config.json"

    /**
     * IPTV源地址
     */
    const val IPTV_SOURCE_URL = "http://60.204.147.98:15002/api/live.m3u8"

    /**
     * IPTV源缓存时间（毫秒）
     */
    const val IPTV_SOURCE_CACHE_TIME = 1000 * 60 * 60 * 2L // 2小时

    /**
     * 节目单XML地址
     */
    const val EPG_XML_URL = "http://60.204.147.98:15002/api/live.xml.gz"

    /**
     * 音乐API地址（GeWhale 网易云接口服务，端口 15001）
     */
    const val MUSIC_API_URL = "http://60.204.147.98:15001"

    /**
     * 音乐默认音质：standard/exhigh/lossless/hires
     */
    const val MUSIC_PLAY_LEVEL = "exhigh"

    /**
     * 音乐默认歌单ID列表（网易云官方榜单）。
     * 上游服务没有"歌单列表"端点，这里维护歌单ID，由 App 逐个拉取详情展示。
     * 可在远程配置文件 mytv-config.json 的 musicPlaylistIds 中覆盖。
     * - 3778678  热歌榜
     * - 3779629  新歌榜
     * - 19723756 飙升榜
     * - 2884035  原创榜
     */
    val MUSIC_DEFAULT_PLAYLIST_IDS = listOf(
        "3778678",
        "3779629",
        "19723756",
        "2884035",
    )

    /**
     * 节目单刷新时间阈值（小时）
     */
    const val EPG_REFRESH_TIME_THRESHOLD = 2 // 不到2点不刷新

    /**
     * Git最新版本信息
     */
    const val GIT_RELEASE_LATEST_URL =
        "https://gitee.com/api/v5/repos/southwind9984/android-tv/releases/latest"

    /**
     * HTTP请求重试次数
     */
    const val HTTP_RETRY_COUNT = 10L

    /**
     * HTTP请求重试间隔时间（毫秒）
     */
    const val HTTP_RETRY_INTERVAL = 3000L

    /**
     * 播放器 userAgent
     */
    const val VIDEO_PLAYER_USER_AGENT = "ExoPlayer"

    /**
     * 日志历史最大保留条数
     */
    const val LOG_HISTORY_MAX_SIZE = 50

    /**
     * 播放器加载超时
     */
    const val VIDEO_PLAYER_LOAD_TIMEOUT = 1000L * 15 // 15秒

    /**
     * 更新检查最小间隔(毫秒)
     */
    const val UPDATE_CHECK_INTERVAL = 1000L * 60 * 60 * 6 // 6小时

    /**
     * 界面 超时未操作自动关闭界面
     */
    const val UI_SCREEN_AUTO_CLOSE_DELAY = 1000L * 15 // 15秒

    /**
     * 界面 时间显示前后范围
     */
    const val UI_TIME_SHOW_RANGE = 1000L * 30 // 前后30秒

    /**
     * 界面 临时面板界面显示时间
     */
    const val UI_TEMP_PANEL_SCREEN_SHOW_DURATION = 1500L // 1.5秒
}
