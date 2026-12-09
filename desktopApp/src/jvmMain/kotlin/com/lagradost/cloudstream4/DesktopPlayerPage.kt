package com.lagradost.cloudstream4

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.openani.mediamp.playUri
import org.openani.mediamp.togglePlayWhenReady
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.compose.rememberMediampPlayer

/**
 * Desktop playback is provided by MediaMP's MPV backend. The matching MPV and
 * FFmpeg native runtimes are supplied by desktopApp's runtimeOnly dependencies.
 */
@Composable
fun DesktopPlayerPage(url: String?) {
    val player = rememberMediampPlayer()
    val scope = rememberCoroutineScope()

    LaunchedEffect(player, url) {
        if (!url.isNullOrBlank()) {
            player.playUri(url)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("CloudStream Player", style = MaterialTheme.typography.headlineLarge)
        Text(
            when {
                url.isNullOrBlank() -> "Choose a stream from a title page to start playback."
                else -> "Desktop playback engine: MPV"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        MediampPlayerSurface(
            mediampPlayer = player,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !url.isNullOrBlank(),
                onClick = {
                    val target = url ?: return@Button
                    scope.launch { player.playUri(target) }
                },
            ) {
                Text("Play / Reload")
            }
            Button(onClick = { player.togglePlayWhenReady() }) {
                Text("Play / Pause")
            }
        }

        url?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
