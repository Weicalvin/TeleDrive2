package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

interface PlatformScreens {

    @Composable
    fun Preview(onBack: () -> Unit, onEditNote: (String, String) -> Unit)

    /** Streams one joined-channel media message; [remoteFileId] is a TDLib file id. */
    /** Bluetooth remote custom key mapping (Android only). */
    @Composable
    fun RemoteKeySettings()

    /** MIMI live-translation settings (Android only). */
    @Composable
    fun MimiSettings()

    @Composable
    fun ChannelMedia(
        chatId: Long,
        messageId: Long,
        remoteFileId: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    )

    @Composable
    fun LocalMedia(
        path: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    )
}

val LocalPlatformScreens = staticCompositionLocalOf<PlatformScreens> {
    error("PlatformScreens is not provided")
}
