package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.presentation.preview.ChannelMediaScreen
import com.drdisagree.teledrive.presentation.preview.PreviewScreen

object AndroidPlatformScreens : PlatformScreens {

    @Composable
    override fun Preview(onBack: () -> Unit, onEditNote: (String, String) -> Unit) {
        PreviewScreen(onBack = onBack, onEditNote = onEditNote)
    }

    @Composable
    override fun ChannelMedia(
        chatId: Long,
        messageId: Long,
        remoteFileId: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    ) {
        ChannelMediaScreen(
            chatId = chatId,
            messageId = messageId,
            remoteFileId = remoteFileId,
            title = title,
            mimeType = mimeType,
            onBack = onBack
        )
    }
}
