package com.drdisagree.teledrive.presentation.preview

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.asr.AsrEngine
import com.drdisagree.teledrive.core.asr.AsrLifecycle
import com.drdisagree.teledrive.core.asr.AsrModelStatus
import com.drdisagree.teledrive.core.asr.AsrSubtitleController
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.player_ai_cancel
import com.drdisagree.teledrive.resources.player_ai_download
import com.drdisagree.teledrive.resources.player_ai_enable
import com.drdisagree.teledrive.resources.player_ai_error
import com.drdisagree.teledrive.resources.player_ai_export
import com.drdisagree.teledrive.resources.player_ai_export_failed
import com.drdisagree.teledrive.resources.player_ai_language
import com.drdisagree.teledrive.resources.player_ai_lifecycle_decoding
import com.drdisagree.teledrive.resources.player_ai_lifecycle_error
import com.drdisagree.teledrive.resources.player_ai_lifecycle_initializing
import com.drdisagree.teledrive.resources.player_ai_lifecycle_listening
import com.drdisagree.teledrive.resources.player_ai_lifecycle_ready
import com.drdisagree.teledrive.resources.player_ai_lifecycle_uninitialized
import com.drdisagree.teledrive.resources.player_ai_model
import com.drdisagree.teledrive.resources.player_ai_open_settings
import com.drdisagree.teledrive.resources.player_ai_space_warning
import com.drdisagree.teledrive.resources.player_ai_status
import com.drdisagree.teledrive.resources.player_ai_status_downloaded
import com.drdisagree.teledrive.resources.player_ai_status_downloading
import com.drdisagree.teledrive.resources.player_ai_status_error
import com.drdisagree.teledrive.resources.player_ai_status_extracting
import com.drdisagree.teledrive.resources.player_ai_status_invalid
import com.drdisagree.teledrive.resources.player_ai_status_not_installed
import com.drdisagree.teledrive.resources.player_ai_status_ready
import com.drdisagree.teledrive.resources.player_ai_status_unsupported
import com.drdisagree.teledrive.resources.player_ai_status_validating
import com.drdisagree.teledrive.resources.player_ai_uninstall
import com.drdisagree.teledrive.resources.player_ai_unsupported
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Bottom sheet with the AI subtitle (聽譯) controls: enable/disable, recognizer
 * status, language, model install/management and error reporting.
 *
 * All controls are standard Material3 components, so they participate in the
 * same focus traversal as the rest of the player and work with a D-pad /
 * Oculus Go remote without touch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AsrSettingsSheet(
    controller: AsrSubtitleController,
    onDismiss: () -> Unit,
) {
    val enabled by controller.enabled.collectAsStateWithLifecycle()
    val language by controller.language.collectAsStateWithLifecycle()
    val modelStatus by controller.modelStatus.collectAsStateWithLifecycle()
    val modelProgress by controller.modelProgress.collectAsStateWithLifecycle()
    val extractProgress by controller.extractProgress.collectAsStateWithLifecycle()
    val installError by controller.installError.collectAsStateWithLifecycle()
    val lifecycle by AsrEngine.state.collectAsStateWithLifecycle()
    val engineError by AsrEngine.error.collectAsStateWithLifecycle()
    val supported = controller.supported
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exportFailedMessage = stringResource(Res.string.player_ai_export_failed)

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
                text = stringResource(Res.string.player_ai_open_settings),
                style = MaterialTheme.typography.titleMedium
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.player_ai_enable),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { controller.setEnabled(it) },
                    enabled = supported,
                    modifier = Modifier.playerFocusRing()
                )
            }
            if (!supported) {
                Text(
                    text = stringResource(Res.string.player_ai_unsupported),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Text(
                text = stringResource(Res.string.player_ai_status),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(text = modelStatusLabel(modelStatus), style = MaterialTheme.typography.bodyMedium)
            Text(text = lifecycleLabel(lifecycle), style = MaterialTheme.typography.bodyMedium)
            if (modelStatus == AsrModelStatus.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { modelProgress.percent / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "${modelProgress.percent}%",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (modelStatus == AsrModelStatus.EXTRACTING) {
                LinearProgressIndicator(
                    progress = { extractProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                text = stringResource(Res.string.player_ai_language),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AsrSubtitleController.LANGUAGES.forEach { (code, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = language == code,
                            role = Role.RadioButton,
                            onClick = { controller.setLanguage(code) }
                        )
                        .playerFocusRing()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = language == code, onClick = null)
                    Text(text = label, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Text(
                text = stringResource(Res.string.player_ai_model),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            when (modelStatus) {
                AsrModelStatus.NOT_INSTALLED,
                AsrModelStatus.INVALID,
                AsrModelStatus.ERROR -> {
                    Button(
                        onClick = { controller.installModel() },
                        enabled = supported,
                        modifier = Modifier.fillMaxWidth().playerFocusRing()
                    ) {
                        Text(text = stringResource(Res.string.player_ai_download))
                    }
                }

                AsrModelStatus.DOWNLOADING -> {
                    Button(
                        onClick = { controller.cancelInstall() },
                        modifier = Modifier.fillMaxWidth().playerFocusRing()
                    ) {
                        Text(text = stringResource(Res.string.player_ai_cancel))
                    }
                }

                AsrModelStatus.READY -> {
                    TextButton(
                        onClick = { controller.uninstallModel() },
                        modifier = Modifier.fillMaxWidth().playerFocusRing()
                    ) {
                        Text(text = stringResource(Res.string.player_ai_uninstall))
                    }
                }

                else -> Unit
            }
            Text(
                text = stringResource(Res.string.player_ai_space_warning),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (installError != null) {
                Text(
                    text = stringResource(Res.string.player_ai_error) + ": " + installError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (engineError != null) {
                Text(
                    text = stringResource(Res.string.player_ai_error) + ": " + engineError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        val path = controller.exportSrt("ai-subtitle")
                        Toast.makeText(
                            context,
                            path ?: exportFailedMessage,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().playerFocusRing()
            ) {
                Text(text = stringResource(Res.string.player_ai_export))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun modelStatusLabel(status: AsrModelStatus): String = stringResource(
    when (status) {
        AsrModelStatus.NOT_INSTALLED -> Res.string.player_ai_status_not_installed
        AsrModelStatus.DOWNLOADING -> Res.string.player_ai_status_downloading
        AsrModelStatus.DOWNLOADED -> Res.string.player_ai_status_downloaded
        AsrModelStatus.EXTRACTING -> Res.string.player_ai_status_extracting
        AsrModelStatus.VALIDATING -> Res.string.player_ai_status_validating
        AsrModelStatus.READY -> Res.string.player_ai_status_ready
        AsrModelStatus.INVALID -> Res.string.player_ai_status_invalid
        AsrModelStatus.ERROR -> Res.string.player_ai_status_error
        AsrModelStatus.UNSUPPORTED -> Res.string.player_ai_status_unsupported
    }
)

@Composable
private fun lifecycleLabel(lifecycle: AsrLifecycle): String = stringResource(
    when (lifecycle) {
        AsrLifecycle.UNINITIALIZED -> Res.string.player_ai_lifecycle_uninitialized
        AsrLifecycle.INITIALIZING -> Res.string.player_ai_lifecycle_initializing
        AsrLifecycle.READY -> Res.string.player_ai_lifecycle_ready
        AsrLifecycle.LISTENING -> Res.string.player_ai_lifecycle_listening
        AsrLifecycle.DECODING -> Res.string.player_ai_lifecycle_decoding
        AsrLifecycle.ERROR -> Res.string.player_ai_lifecycle_error
    }
)
