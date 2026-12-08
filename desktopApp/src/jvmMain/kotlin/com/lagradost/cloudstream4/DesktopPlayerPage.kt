package com.lagradost.cloudstream4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.co.caprica.vlcj.player.component.EmbeddedMediaPlayerComponent
import javax.swing.JPanel
import javax.swing.JLabel

@Composable
fun DesktopPlayerPage(url: String?) {
    var player by remember { mutableStateOf<EmbeddedMediaPlayerComponent?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var seekValue by remember { mutableStateOf(0f) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.mediaPlayer()?.controls()?.stop() }
            runCatching { player?.release() }
            player = null
        }
    }

    LaunchedEffect(player) {
        while (true) {
            player?.let { active ->
                runCatching {
                    val status = active.mediaPlayer().status()
                    val duration = status.length().coerceAtLeast(0L)
                    val position = status.time().coerceAtLeast(0L)
                    durationMs = duration
                    positionMs = position
                    if (duration > 0L) seekValue = (position.toFloat() / duration).coerceIn(0f, 1f)
                }
            }
            delay(500)
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("CloudStream Player", style = MaterialTheme.typography.headlineLarge)
        Text(
            when {
                url.isNullOrBlank() -> "Choose a stream from a title page to start playback."
                playerError != null -> playerError!!
                player == null -> "Initializing video engine…"
                else -> "Ready · VLC desktop playback engine"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwingPanel(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = {
                try {
                    EmbeddedMediaPlayerComponent().also { player = it }
                } catch (error: Throwable) {
                    playerError = "VLC/libVLC could not start. Install the 64-bit VLC desktop app and restart CloudStream. Details: ${error.message ?: error::class.simpleName}"
                    JPanel().apply { add(JLabel("VLC/libVLC was not found.")) }
                }
            },
            update = {},
        )
        Slider(
            value = seekValue,
            onValueChange = { seekValue = it },
            onValueChangeFinished = {
                if (durationMs > 0L) runCatching {
                    player?.mediaPlayer()?.controls()?.setTime((durationMs * seekValue).toLong())
                }
            },
            enabled = player != null && durationMs > 0L,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatPlayerTime(positionMs))
            Text(formatPlayerTime(durationMs))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = player != null && !url.isNullOrBlank(),
                onClick = {
                    val target = url ?: return@Button
                    runCatching { player?.mediaPlayer()?.media()?.play(target) ?: false }
                        .onFailure { playerError = "Could not play stream: ${it.message}" }
                },
            ) { Text("Play / Load stream") }
            Button(enabled = player != null, onClick = {
                runCatching { player?.mediaPlayer()?.controls()?.pause() }
            }) { Text("Pause") }
            Button(enabled = player != null, onClick = {
                runCatching { player?.mediaPlayer()?.controls()?.stop() }
                positionMs = 0L
                seekValue = 0f
            }) { Text("Stop") }
        }
        url?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private fun formatPlayerTime(milliseconds: Long): String {
    if (milliseconds <= 0L) return "00:00"
    val seconds = milliseconds / 1000
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remainder)
    else "%02d:%02d".format(minutes, remainder)
}
