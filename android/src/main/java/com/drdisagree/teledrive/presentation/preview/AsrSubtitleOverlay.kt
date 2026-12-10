package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.drdisagree.teledrive.core.asr.AsrEngine
import kotlinx.coroutines.delay

/**
 * Renders the current on-device recognised cue (聽譯). The cue list lives in
 * [AsrEngine]; this overlay only picks the cue whose time window contains the
 * current playback position.
 */
@Composable
fun AsrSubtitleOverlay(
    player: Player,
    modifier: Modifier = Modifier,
) {
    val cues by AsrEngine.cues.collectAsStateWithLifecycle()
    var position by remember(player) { mutableLongStateOf(player.currentPosition) }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            delay(200)
        }
    }

    val cue = cues.lastOrNull { position >= it.startTimeMs && position <= it.endTimeMs }
    if (cue == null) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = cue.text,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
