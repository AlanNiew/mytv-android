package top.yogiczy.mytv.ui.screens.leanback.music.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.yogiczy.mytv.R
import top.yogiczy.mytv.ui.screens.leanback.music.MusicPlayerState

/**
 * 主界面右下角"正在播放"迷你条（音乐在播且不在音乐界面时显示）
 */
@Composable
fun LeanbackMusicNowPlayingBar(
    playerState: MusicPlayerState,
    modifier: Modifier = Modifier,
) {
    val track = playerState.currentTrack ?: return

    Row(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.music_now_playing, track.name),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
