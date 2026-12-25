package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.presentation.preview.ChannelMediaScreen
import com.drdisagree.teledrive.presentation.preview.LocalMediaScreen
import com.drdisagree.teledrive.presentation.preview.PreviewScreen
import com.drdisagree.teledrive.presentation.settings.MimiSettingsScreen
import com.drdisagree.teledrive.presentation.settings.RemoteKeySettingsScreen

object AndroidPlatformScreens : PlatformScreens {

    @Composable
    override fun Preview(onBack: () -> Unit, onEditNote: (String, String) -> Unit) {
        PreviewScreen(onBack = onBack, onEditNote = onEditNote)
    }

    @Composable
    override fun RemoteKeySettings() {
        RemoteKeySettingsScreen()
    }

    @Composable
    override fun MimiSettings() {
        MimiSettingsScreen()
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

    @Composable
    override fun LocalMedia(
        path: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    ) {
        LocalMediaScreen(path = path, title = title, mimeType = mimeType, onBack = onBack)
    }
}
