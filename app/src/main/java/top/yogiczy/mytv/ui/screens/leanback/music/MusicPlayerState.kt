package top.yogiczy.mytv.ui.screens.leanback.music

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yogiczy.mytv.R
import top.yogiczy.mytv.data.entities.LyricLine
import top.yogiczy.mytv.data.entities.LrcParser
import top.yogiczy.mytv.data.entities.MusicTrack
import top.yogiczy.mytv.data.repositories.music.MusicRepository
import top.yogiczy.mytv.ui.utils.SP
import top.yogiczy.mytv.utils.Logger

/**
 * 音乐播放器状态（ExoPlayer 纯音频）
 *
 * 设计要点：
 * - 与视频播放器完全独立（各自持有 ExoPlayer 实例），互不干扰
 * - 歌曲切换时实时向音乐接口服务拉取播放地址（网易直链会过期，不能复用）
 * - 播完自动下一首（循环整个歌单），单曲失败自动跳过
 * - 此状态由主界面持有，音乐界面关闭后仍可后台继续播放
 */
@OptIn(UnstableApi::class)
@Stable
class MusicPlayerState(
    private val context: Context,
    private val coroutineScope: CoroutineScope,
) {
    private val log = Logger.create(javaClass.simpleName)
    private val repository = MusicRepository()

    /** 当前播放列表（歌单歌曲） */
    var tracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set

    /** 当前播放下标 */
    var currentIndex by mutableIntStateOf(-1)
        private set

    /** 当前歌曲（无播放时 null） */
    val currentTrack: MusicTrack?
        get() = tracks.getOrNull(currentIndex)

    /** 是否播放中 */
    var isPlaying by mutableStateOf(false)
        private set

    /** 是否缓冲中 */
    var isBuffering by mutableStateOf(false)
        private set

    /** 播放进度（毫秒） */
    var position by mutableLongStateOf(0)
        private set

    /** 总时长（毫秒） */
    var duration by mutableLongStateOf(0)
        private set

    /** 当前歌曲歌词（LRC 解析结果，按播放进度自动跟随） */
    var lyrics by mutableStateOf<List<LyricLine>>(emptyList())
        private set

    /** 当前高亮的歌词行下标（-1 表示尚未到第一行） */
    var lyricIndex by mutableIntStateOf(-1)
        private set

    /** 错误信息（整张歌单全失败时展示） */
    var error by mutableStateOf<String?>(null)
        private set

    private val player = ExoPlayer.Builder(
        context,
        androidx.media3.exoplayer.DefaultRenderersFactory(context)
            .setExtensionRendererMode(
                androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            ),
    ).build().apply {
        playWhenReady = true
        setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true,
        )
        setWakeMode(C.WAKE_MODE_NETWORK)
        setHandleAudioBecomingNoisy(true)
    }

    private var loadJob: Job? = null
    private var positionJob: Job? = null
    private var lyricsJob: Job? = null
    /** 单曲失败连续跳歌计数（防坏列表无限循环跳歌） */
    private var failSkipCount = 0

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    isBuffering = true
                    error = null
                }

                Player.STATE_READY -> {
                    isBuffering = false
                    isPlaying = player.isPlaying
                    duration = player.duration.coerceAtLeast(0)
                }

                Player.STATE_ENDED -> {
                    // 单曲播完自动下一首（循环）
                    playNext()
                }

                else -> {
                    isBuffering = false
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@MusicPlayerState.isPlaying = isPlaying
            if (isPlaying) {
                failSkipCount = 0
                startPositionJob()
            } else {
                // 暂停时停止轮询，避免每 500ms 空转刷新（白耗 CPU 与触发重组）
                positionJob?.cancel()
                positionJob = null
                updatePosition()
            }
        }

        override fun onPlayerError(ex: androidx.media3.common.PlaybackException) {
            // 单曲播放失败：自动跳过，最多跳完整张歌单
            log.w("歌曲播放失败: ${currentTrack?.name}（${ex.errorCodeName}）")
            if (failSkipCount >= tracks.size.coerceAtLeast(1)) {
                error = context.getString(
                    R.string.music_play_failed,
                    currentTrack?.name ?: context.getString(R.string.music_unknown_track),
                )
                isBuffering = false
                failSkipCount = 0
                return
            }
            failSkipCount++
            playNext()
        }
    }

    private val dataSourceFactory = DefaultDataSource.Factory(
        context,
        DefaultHttpDataSource.Factory().apply {
            setUserAgent(SP.videoPlayerUserAgent)
            setConnectTimeoutMs(SP.videoPlayerLoadTimeout.toInt())
            setReadTimeoutMs(SP.videoPlayerLoadTimeout.toInt())
            setKeepPostFor302Redirects(true)
            setAllowCrossProtocolRedirects(true)
        },
    )

    fun initialize() {
        player.addListener(playerListener)
    }

    /**
     * 用新歌单替换播放列表并开始播放
     */
    fun playTracks(newTracks: List<MusicTrack>, startIndex: Int = 0) {
        if (newTracks.isEmpty()) return
        tracks = newTracks
        error = null
        playIndex(startIndex)
    }

    /**
     * 播放指定下标的歌曲（每次实时拉取播放地址）
     */
    fun playIndex(index: Int) {
        if (tracks.isEmpty()) return
        val target = index % tracks.size
        if (target < 0) return

        loadJob?.cancel()
        lyricsJob?.cancel()
        lyrics = emptyList()
        lyricIndex = -1
        loadJob = coroutineScope.launch {
            val track = tracks[target]
            log.d("播放歌曲(${target + 1}/${tracks.size}): ${track.name}")
            try {
                val url = repository.getPlayUrl(SP.musicApiUrl, track.musicId, SP.musicPlayLevel)
                if (url.isBlank()) throw Exception("播放地址为空")
                currentIndex = target
                position = 0
                duration = 0
                isBuffering = true
                error = null
                val mediaItem = MediaItem.fromUri(android.net.Uri.parse(url))
                player.setMediaSource(
                    ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
                )
                player.prepare()
                player.play()

                // 歌词单独拉取：失败静默降级为「无歌词」，不影响播放
                lyricsJob = coroutineScope.launch {
                    try {
                        val raw = repository.getLyrics(SP.musicApiUrl, track.musicId)
                        lyrics = LrcParser.parse(raw)
                        updatePosition()
                    } catch (ex: Exception) {
                        log.w("获取歌词失败: ${track.name}（${ex.message}）")
                    }
                }
            } catch (ex: Exception) {
                // 拉地址失败：自动跳过
                log.w("获取播放地址失败: ${track.name}（${ex.message}）")
                if (failSkipCount >= tracks.size.coerceAtLeast(1)) {
                    error = context.getString(R.string.music_play_failed, track.name)
                    isBuffering = false
                    failSkipCount = 0
                    return@launch
                }
                failSkipCount++
                playIndex(target + 1)
            }
        }
    }

    /** 下一首（循环） */
    fun playNext() {
        if (tracks.isEmpty()) return
        playIndex(currentIndex + 1)
    }

    /** 上一首（循环） */
    fun playPrev() {
        if (tracks.isEmpty()) return
        if (position > 3000) {
            // 播放超过 3 秒：回到开头
            player.seekTo(0)
        } else {
            playIndex(currentIndex - 1)
        }
    }

    /** 播放/暂停切换 */
    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    /** 跳转进度 */
    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceIn(0, duration.coerceAtLeast(0)))
        // 暂停时没有轮询任务，跳转后立即刷新进度与歌词高亮
        updatePosition()
    }

    /** 同步播放器进度、时长与当前歌词行 */
    private fun updatePosition() {
        position = player.currentPosition.coerceAtLeast(0)
        duration = player.duration.coerceAtLeast(0)
        lyricIndex = if (lyrics.isEmpty()) {
            -1
        } else {
            lyrics.indexOfLast { it.timeMs <= position }
        }
    }

    private fun startPositionJob() {
        positionJob?.cancel()
        positionJob = coroutineScope.launch {
            while (isActive) {
                updatePosition()
                delay(500)
            }
        }
    }

    fun release() {
        loadJob?.cancel()
        loadJob = null
        positionJob?.cancel()
        positionJob = null
        lyricsJob?.cancel()
        lyricsJob = null
        player.removeListener(playerListener)
        player.release()
    }
}

@Composable
fun rememberLeanbackMusicPlayerState(): MusicPlayerState {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val state = remember { MusicPlayerState(context, coroutineScope) }

    DisposableEffect(Unit) {
        state.initialize()
        onDispose { state.release() }
    }

    return state
}
