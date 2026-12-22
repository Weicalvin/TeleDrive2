package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.media.TelegramDataSourceFactory
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * Plays one media message from a joined Telegram channel, streamed through
 * TDLib by [MediaPlayer] (same decoder stack, remote keys and translation
 * as drive files). The file is not in the local database, so this bypasses
 * the Preview route's fileId lookup.
 */
@Composable
fun ChannelMediaScreen(
    chatId: Long,
    messageId: Long,
    remoteFileId: String,
    title: String,
    mimeType: String,
    onBack: () -> Unit
) {
    val dataSourceFactory = koinInject<TelegramDataSourceFactory>()
    var controlsVisible by remember { mutableStateOf(true) }
    val content = remember(remoteFileId, mimeType) {
        PreviewContent.StreamedMedia(
            remoteFileId = remoteFileId,
            isAudio = mimeType.startsWith("audio/"),
            mimeType = mimeType,
            chatId = chatId,
            messageId = messageId
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        MediaPlayer(
            content = content,
            title = title,
            // Stable identity for the subtitle cache: channel + message.
            fileId = "channel:$chatId:$messageId",
            dataSourceFactory = dataSourceFactory,
            isActivePage = true,
            controlsVisible = controlsVisible,
            onControlsVisibilityChanged = { controlsVisible = it },
            onBackAction = onBack,
            modifier = Modifier.fillMaxSize()
        )
        if (controlsVisible) {
            FilledIconButton(
                onClick = onBack,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.5f),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .size(52.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.common_back)
                )
            }
        }
    }
}
