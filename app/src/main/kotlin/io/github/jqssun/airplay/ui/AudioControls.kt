package io.github.jqssun.airplay.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.jqssun.airplay.R
import kotlinx.coroutines.delay

// Fire OS 5: replaces media3-ui-compose-material3, which only exists in releases that need Android 6+

private data class AudioState(val positionMs: Long = 0, val durationMs: Long = 0, val playing: Boolean = false)

@Composable
private fun audioState(player: Player): AudioState {
    val state by produceState(AudioState(), player) {
        while (true) {
            val duration = player.duration
            value = AudioState(
                positionMs = player.currentPosition.coerceAtLeast(0),
                durationMs = if (duration == C.TIME_UNSET) 0 else duration,
                playing = player.playWhenReady,
            )
            delay(500)
        }
    }
    return state
}

@Composable
internal fun AudioProgress(player: Player) {
    val s = audioState(player)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(formatVideoTime(s.positionMs), style = MaterialTheme.typography.labelMedium)
        LinearProgressIndicator(
            progress = { if (s.durationMs > 0) (s.positionMs.toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(formatVideoTime(s.durationMs), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun AudioPreviousButton(player: Player) {
    IconButton(onClick = { player.seekToPrevious() }, modifier = Modifier.dpadFocus()) {
        Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.cd_previous))
    }
}

@Composable
internal fun AudioNextButton(player: Player) {
    IconButton(onClick = { player.seekToNext() }, modifier = Modifier.dpadFocus()) {
        Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.cd_next))
    }
}

@Composable
internal fun AudioPlayPauseButton(player: Player, modifier: Modifier = Modifier, small: Boolean = false) {
    val playing = audioState(player).playing
    IconButton(
        onClick = { player.playWhenReady = !player.playWhenReady },
        modifier = modifier.size(if (small) 48.dp else 63.dp).dpadFocus(CircleShape),
    ) {
        Icon(
            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = stringResource(R.string.cd_play_pause),
            modifier = Modifier.size(if (small) 24.dp else 40.dp),
        )
    }
}

@Composable
internal fun AudioMiniBar(player: Player, title: String, artist: String, onClick: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.MusicNote, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (artist.isNotEmpty()) {
                    Text(artist, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AudioPlayPauseButton(player, small = true)
        }
    }
}
