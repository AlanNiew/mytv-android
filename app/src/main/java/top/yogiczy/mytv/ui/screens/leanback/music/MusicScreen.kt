package top.yogiczy.mytv.ui.screens.leanback.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.TvLazyRow
import androidx.tv.foundation.lazy.list.items
import androidx.tv.foundation.lazy.list.itemsIndexed
import androidx.tv.foundation.lazy.list.rememberTvLazyListState
import kotlinx.coroutines.launch
import top.yogiczy.mytv.R
import top.yogiczy.mytv.data.entities.LyricLine
import top.yogiczy.mytv.data.entities.MusicPlaylist
import top.yogiczy.mytv.data.entities.MusicTrack
import top.yogiczy.mytv.data.repositories.music.MusicRepository
import top.yogiczy.mytv.ui.rememberLeanbackChildPadding
import top.yogiczy.mytv.ui.screens.leanback.music.components.MusicAsyncImage
import top.yogiczy.mytv.ui.utils.SP
import top.yogiczy.mytv.ui.utils.handleLeanbackKeyEvents
import java.util.Locale
import kotlin.math.max

/** 音乐界面内部页面 */
private enum class MusicPage { PLAYLISTS, TRACKS, PLAYER }

/**
 * 音乐界面（独立模块，复用主界面持有的 MusicPlayerState）
 *
 * 交互（TV 遥控器）：
 * - 歌单列表：左右切换歌单，OK 进入歌曲列表
 * - 歌曲列表：上下选择歌曲，OK 播放，正在播放的歌曲高亮
 * - 播放页：OK 播放/暂停，上/下切歌，左/右快退/快进10秒，返回回歌曲列表
 *
 * @param registerBackHandler 向主界面注册"返回键"处理回调：
 *        返回 true = 内部消费（返回上一级）；返回 false = 未消费（主界面应退出音乐）
 */
@Composable
fun LeanbackMusicScreen(
    playerState: MusicPlayerState,
    registerBackHandler: (() -> Boolean) -> Unit,
) {
    val repository = remember { MusicRepository() }
    val coroutineScope = rememberCoroutineScope()
    val childPadding = rememberLeanbackChildPadding()

    var page by remember { mutableStateOf(MusicPage.PLAYLISTS) }
    var playlists by remember { mutableStateOf<List<MusicPlaylist>>(emptyList()) }
    var playlistsLoading by remember { mutableStateOf(true) }
    var playlistsError by remember { mutableStateOf<String?>(null) }
    var currentPlaylist by remember { mutableStateOf<MusicPlaylist?>(null) }
    var tracks by remember { mutableStateOf<List<MusicTrack>>(emptyList()) }
    var tracksLoading by remember { mutableStateOf(false) }
    var tracksError by remember { mutableStateOf<String?>(null) }

    // 首次进入加载歌单列表
    LaunchedEffect(Unit) {
        playlistsLoading = true
        playlistsError = null
        try {
            playlists = repository.getPlaylists(SP.musicApiUrl, SP.musicPlaylistIds)
        } catch (ex: Exception) {
            playlistsError = ex.message
        }
        playlistsLoading = false
    }

    fun openPlaylist(playlist: MusicPlaylist) {
        currentPlaylist = playlist
        SP.musicLastPlaylistId = playlist.id
        page = MusicPage.TRACKS
        tracksLoading = true
        tracksError = null
        coroutineScope.launch {
            try {
                val detail = repository.getPlaylistTracks(SP.musicApiUrl, playlist.id)
                tracks = detail.tracks
            } catch (ex: Exception) {
                tracksError = ex.message
            }
            tracksLoading = false
        }
    }

    fun startPlay(startIndex: Int) {
        if (tracks.isEmpty()) return
        playerState.playTracks(tracks, startIndex)
        page = MusicPage.PLAYER
    }

    // 向主界面注册返回键处理：播放页->歌曲列表->歌单列表->(不消费，退出音乐)
    LaunchedEffect(page) {
        registerBackHandler {
            when (page) {
                MusicPage.PLAYER -> {
                    page = MusicPage.TRACKS
                    true
                }

                MusicPage.TRACKS -> {
                    page = MusicPage.PLAYLISTS
                    true
                }

                MusicPage.PLAYLISTS -> false
            }
        }
    }

    val focusRequester = remember { FocusRequester() }
    // 播放页无列表 item，需把焦点给根容器接收按键；列表页由 TvLazy 列表自动聚焦 item
    LaunchedEffect(page) {
        if (page == MusicPage.PLAYER) focusRequester.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .focusRequester(focusRequester)
            .focusable(),
    ) {
        when (page) {
            MusicPage.PLAYLISTS -> MusicPlaylistList(
                playlists = playlists,
                loading = playlistsLoading,
                error = playlistsError,
                onPlaylistSelected = { openPlaylist(it) },
            )

            MusicPage.TRACKS -> MusicTrackList(
                playlist = currentPlaylist,
                tracks = tracks,
                loading = tracksLoading,
                error = tracksError,
                currentTrackIndex = { playerState.currentIndex },
                isCurrentList = { playerState.tracks == tracks },
                onTrackSelected = { startPlay(it) },
                onBack = { page = MusicPage.PLAYLISTS },
            )

            MusicPage.PLAYER -> MusicPlayerPage(
                playerState = playerState,
                modifier = Modifier.padding(
                    start = childPadding.start,
                    top = childPadding.top,
                    end = childPadding.end,
                    bottom = childPadding.bottom,
                ),
            )
        }
    }
}

// ---------------------------------------------------------------- 歌单列表

@Composable
private fun MusicPlaylistList(
    playlists: List<MusicPlaylist>,
    loading: Boolean,
    error: String?,
    onPlaylistSelected: (MusicPlaylist) -> Unit,
) {
    val childPadding = rememberLeanbackChildPadding()

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(
            text = stringResource(R.string.music_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(
                start = childPadding.start,
                top = childPadding.top,
            ),
        )

        when {
            loading -> MusicLoadingHint()

            error != null -> MusicErrorHint(error)

            playlists.isEmpty() -> Text(
                text = stringResource(R.string.music_playlists_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = childPadding.start, vertical = 48.dp),
            )

            else -> TvLazyRow(
                state = rememberTvLazyListState(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(
                    start = childPadding.start,
                    top = 24.dp,
                    end = childPadding.end,
                    bottom = childPadding.bottom,
                ),
            ) {
                itemsIndexed(playlists) { index, playlist ->
                    MusicPlaylistItem(
                        playlist = playlist,
                        initialFocused = index == 0,
                        onSelected = { onPlaylistSelected(playlist) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicPlaylistItem(
    playlist: MusicPlaylist,
    initialFocused: Boolean = false,
    onSelected: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (initialFocused) focusRequester.requestFocus()
    }

    Column(
        modifier = Modifier
            .width(220.dp)
            .focusable()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .handleLeanbackKeyEvents(
                onSelect = {
                    if (focused) onSelected() else focusRequester.requestFocus()
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MusicAsyncImage(
            url = playlist.coverUrl,
            contentDescription = playlist.name,
            modifier = Modifier
                .width(220.dp)
                .aspectRatio(1f)
                .then(
                    if (focused) Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(12.dp),
                    ) else Modifier
                ),
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (focused) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onBackground,
        )

        if (playlist.trackCount > 0) {
            Text(
                text = stringResource(R.string.music_track_count, playlist.trackCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------- 歌曲列表

@Composable
private fun MusicTrackList(
    playlist: MusicPlaylist?,
    tracks: List<MusicTrack>,
    loading: Boolean,
    error: String?,
    currentTrackIndex: () -> Int,
    isCurrentList: () -> Boolean,
    onTrackSelected: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val childPadding = rememberLeanbackChildPadding()

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Text(
            text = stringResource(R.string.music_back_to_playlist),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(
                start = childPadding.start,
                top = childPadding.top,
                end = childPadding.end,
            ),
        )

        when {
            loading -> MusicLoadingHint()

            error != null -> MusicErrorHint(error)

            tracks.isEmpty() -> Text(
                text = stringResource(R.string.music_tracks_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = childPadding.start, vertical = 48.dp),
            )

            else -> Column(modifier = Modifier.fillMaxSize()) {
                MusicTrackListHeader(
                    playlist = playlist,
                    trackCount = tracks.size,
                    onPlayAll = { onTrackSelected(0) },
                    modifier = Modifier.padding(
                        start = childPadding.start,
                        end = childPadding.end,
                        top = 16.dp,
                    ),
                )

                // 列标题，宽度与下方每一行严格对齐
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = childPadding.start + 16.dp,
                            end = childPadding.end + 16.dp,
                            top = 16.dp,
                            bottom = 4.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "#",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(44.dp),
                    )
                    // 与下方每行的「序号 + 48dp 封面 + 12dp 间距」对齐
                    Spacer(modifier = Modifier.width(60.dp))
                    Text(
                        text = stringResource(R.string.music_column_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.music_column_album),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(280.dp),
                    )
                    Text(
                        text = stringResource(R.string.music_column_duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(72.dp),
                    )
                }

                TvLazyColumn(
                    modifier = Modifier.weight(1f),
                    state = rememberTvLazyListState(max(0, currentTrackIndex())),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    contentPadding = PaddingValues(
                        bottom = childPadding.bottom,
                        start = childPadding.start + 16.dp,
                        end = childPadding.end + 16.dp,
                    ),
                ) {
                    itemsIndexed(tracks) { index, track ->
                        MusicTrackItem(
                            index = index,
                            track = track,
                            playing = isCurrentList() && index == currentTrackIndex(),
                            initialFocused = if (isCurrentList() && currentTrackIndex() >= 0) {
                                index == currentTrackIndex()
                            } else {
                                index == 0
                            },
                            onSelected = { onTrackSelected(index) },
                        )
                    }
                }
            }
        }
    }
}

/** 歌单信息头：封面 + 名称 + 创建者/简介 + 播放全部（仿网易云歌单详情页） */
@Composable
private fun MusicTrackListHeader(
    playlist: MusicPlaylist?,
    trackCount: Int,
    onPlayAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        MusicAsyncImage(
            url = playlist?.coverUrl ?: "",
            contentDescription = playlist?.name,
            modifier = Modifier
                .width(180.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp)),
            imageSizePx = 400,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist?.name ?: "",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(6.dp))

            val creator = playlist?.creator.orEmpty()
            val countText = if (trackCount > 0) {
                stringResource(R.string.music_track_count, trackCount)
            } else ""
            val meta = listOf(creator, countText)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!playlist?.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = playlist.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .background(
                        color = if (focused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(20.dp),
                    )
                    .focusable()
                    .onFocusChanged { focused = it.isFocused || it.hasFocus }
                    .handleLeanbackKeyEvents(onSelect = onPlayAll)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.music_play_all),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun MusicTrackItem(
    index: Int,
    track: MusicTrack,
    playing: Boolean,
    initialFocused: Boolean = false,
    onSelected: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (initialFocused) focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (focused || playing) Modifier.background(
                    color = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                ) else Modifier
            )
            .padding(vertical = 10.dp)
            .focusable()
            .focusRequester(focusRequester)
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .handleLeanbackKeyEvents(
                onSelect = {
                    if (focused) onSelected() else focusRequester.requestFocus()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (playing) "♪" else "${index + 1}".padStart(2, '0'),
            style = MaterialTheme.typography.titleMedium,
            color = if (playing) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )

        MusicAsyncImage(
            url = track.coverUrl,
            contentDescription = track.name,
            modifier = Modifier
                .width(48.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(4.dp)),
            imageSizePx = 120,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (focused) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onBackground,
            )

            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = track.album,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(280.dp),
        )

        Text(
            text = if (track.duration > 0) formatDuration(track.duration) else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(72.dp),
        )
    }
}

// ---------------------------------------------------------------- 播放页

@Composable
private fun MusicPlayerPage(
    playerState: MusicPlayerState,
    modifier: Modifier = Modifier,
) {
    val track = playerState.currentTrack
    val focusRequester = remember { FocusRequester() }

    // 播放页必须主动抢焦点，否则遥控器 OK/上下键会被背后的主界面接收
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusable()
            .focusRequester(focusRequester)
            .handleLeanbackKeyEvents(
                onSelect = { playerState.togglePlayPause() },
                onUp = { playerState.playPrev() },
                onDown = { playerState.playNext() },
                onLeft = { playerState.seekTo(playerState.position - 10_000) },
                onRight = { playerState.seekTo(playerState.position + 10_000) },
            ),
    ) {
        if (track == null) {
            MusicErrorHint(playerState.error ?: stringResource(R.string.music_tracks_empty))
            return@Box
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // 手机横屏高度有限：按可用高度收缩封面与歌词窗口，避免溢出到下方
            // 进度条/提示行造成重叠；TV 大屏仍保持原来的 380dp 封面和 48dp 行高。
            val bottomHeight = minOf(112.dp, maxHeight * 0.28f)
            val upperHeight = maxHeight - bottomHeight
            val coverSize = minOf(380.dp, (upperHeight - 8.dp).coerceAtLeast(80.dp))
            val infoWidth = minOf(520.dp, (maxWidth - coverSize - 96.dp).coerceAtLeast(160.dp))
            val lyricLineHeight = minOf(48.dp, ((upperHeight - 104.dp) / 5).coerceAtLeast(28.dp))
            val compact = upperHeight < 320.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // 上半部：封面 + 歌曲信息 + 滚动歌词
                Row(
                    modifier = Modifier
                        .height(upperHeight)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(
                        48.dp,
                        Alignment.CenterHorizontally,
                    ),
                ) {
                    MusicAsyncImage(
                        url = track.coverUrl,
                        contentDescription = track.name,
                        modifier = Modifier.size(coverSize),
                    )

                    Column(modifier = Modifier.width(infoWidth)) {
                        Text(
                            text = track.name,
                            style = if (compact) {
                                MaterialTheme.typography.titleLarge
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = buildString {
                                append(track.artist)
                                if (track.album.isNotBlank()) {
                                    append(" · ")
                                    append(track.album)
                                }
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(modifier = Modifier.height(if (compact) 12.dp else 24.dp))

                        // 歌词只做展示，不获取焦点——上下键仍用于切歌
                        MusicLyricsView(
                            lyrics = playerState.lyrics,
                            currentIndex = playerState.lyricIndex,
                            lineHeight = lyricLineHeight,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (playerState.error != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = playerState.error ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }

                // 底部：播放进度条 + 遥控器操作提示（固定高度，不参与上层缩放）
                Column(
                    modifier = Modifier
                        .height(bottomHeight)
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(
                            imageVector = if (playerState.isPlaying) Icons.Default.Pause
                            else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )

                        LinearProgressIndicator(
                            progress = {
                                if (playerState.duration > 0) {
                                    (playerState.position.toFloat() / playerState.duration)
                                        .coerceIn(0f, 1f)
                                } else 0f
                            },
                            modifier = Modifier.weight(1f),
                        )

                        Text(
                            text = "${formatMillis(playerState.position)} / ${formatMillis(playerState.duration)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            24.dp,
                            Alignment.CenterHorizontally,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.music_controls_ok),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.music_controls_prev_next),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.music_controls_seek),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.music_controls_back),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 滚动歌词：固定显示 5 行窗口，当前行高亮居中，随播放进度平滑滚动。
 * 不持有焦点，因此不影响遥控器的上/下一首操作。
 */
@Composable
private fun MusicLyricsView(
    lyrics: List<LyricLine>,
    currentIndex: Int,
    lineHeight: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val visibleCount = 5
    val center = visibleCount / 2

    if (lyrics.isEmpty()) {
        Box(
            modifier = modifier.height(lineHeight * visibleCount),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = stringResource(R.string.music_no_lyrics),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val index = currentIndex.coerceAtLeast(0)
    val start = (index - center).coerceIn(0, (lyrics.size - visibleCount).coerceAtLeast(0))
    val visible = lyrics.subList(start, (start + visibleCount).coerceAtMost(lyrics.size))

    // 让当前行落在窗口中心：start 之前的行用正偏移下移，结尾则用负偏移上移
    val targetOffsetDp = (center - (index - start)) * lineHeight.value
    val offsetAnim = remember { Animatable(0f) }
    LaunchedEffect(targetOffsetDp) {
        offsetAnim.animateTo(targetOffsetDp, tween(300))
    }
    val offsetY = offsetAnim.value.dp

    Box(
        modifier = modifier
            .height(lineHeight * visibleCount)
            .clipToBounds(),
    ) {
        Column(modifier = Modifier.offset(y = offsetY)) {
            visible.forEachIndexed { i, line ->
                val distance = (start + i) - index
                val isCurrent = distance == 0
                Text(
                    text = line.text,
                    style = when {
                        isCurrent && lineHeight < 40.dp -> MaterialTheme.typography.titleMedium
                        isCurrent -> MaterialTheme.typography.titleLarge
                        lineHeight < 40.dp -> MaterialTheme.typography.bodyMedium
                        else -> MaterialTheme.typography.bodyLarge
                    },
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(
                            alpha = (1f - kotlin.math.abs(distance) * 0.25f).coerceIn(0.25f, 1f),
                        )
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(lineHeight),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 通用

@Composable
private fun MusicLoadingHint() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.common_loading),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MusicErrorHint(message: String?) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.music_loading_failed),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            if (!message.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 秒 -> mm:ss */
private fun formatDuration(seconds: Double): String {
    val totalSeconds = seconds.toInt()
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", m, s)
}

/** 毫秒 -> mm:ss */
private fun formatMillis(millis: Long): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", m, s)
}
