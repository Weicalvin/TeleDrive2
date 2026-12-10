package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.media.video3d.Video3DController
import com.drdisagree.teledrive.core.media.video3d.Video3DMode
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_3d_depth
import com.drdisagree.teledrive.resources.player_3d_enable
import com.drdisagree.teledrive.resources.player_3d_mode
import com.drdisagree.teledrive.resources.player_3d_mode_anaglyph
import com.drdisagree.teledrive.resources.player_3d_mode_off
import com.drdisagree.teledrive.resources.player_3d_mode_sbs
import com.drdisagree.teledrive.resources.player_3d_note
import com.drdisagree.teledrive.resources.player_3d_open_settings
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom sheet for the real-time 2D → 3D conversion: on/off, mode and depth.
 *
 * Everything is a standard Material3 control, so it is reachable and operable
 * with a D-pad / Oculus Go controller (focus traversal + select) and needs no
 * touch input.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Video3DSettingsSheet(
    controller: Video3DController,
    onDismiss: () -> Unit,
) {
    val mode by controller.mode.collectAsStateWithLifecycle()
    val depth by controller.depth.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.player_3d_open_settings),
                style = MaterialTheme.typography.titleMedium
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.player_3d_enable),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = mode.enabled,
                    onCheckedChange = { checked ->
                        controller.setMode(if (checked) Video3DMode.SBS else Video3DMode.OFF)
                    },
                    modifier = Modifier.playerFocusRing()
                )
            }

            Text(
                text = stringResource(Res.string.player_3d_mode),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Video3DMode.entries.forEach { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = mode == candidate,
                            role = Role.RadioButton,
                            onClick = { controller.setMode(candidate) }
                        )
                        .playerFocusRing()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = mode == candidate, onClick = null)
                    Text(
                        text = stringResource(
                            when (candidate) {
                                Video3DMode.OFF -> Res.string.player_3d_mode_off
                                Video3DMode.SBS -> Res.string.player_3d_mode_sbs
                                Video3DMode.ANAGLYPH -> Res.string.player_3d_mode_anaglyph
                            }
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            Text(
                text = stringResource(Res.string.player_3d_depth),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = depth,
                onValueChange = { controller.setDepth(it) },
                valueRange = 0f..1f,
                enabled = mode.enabled,
                modifier = Modifier.fillMaxWidth().playerFocusRing()
            )

            Text(
                text = stringResource(Res.string.player_3d_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.padding(bottom = 16.dp))
        }
    }
}
