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

    /** Network resources page (DLNA/FTP/WebDAV/SMB/SFTP). */
    @Composable
    fun Network(onOpenMedia: (url: String, title: String, mimeType: String) -> Unit)

    /** Playlists page (favorites/URL/recent/custom). */
    @Composable
    fun Playlist(onOpenMedia: (url: String, title: String, mimeType: String) -> Unit)

    /** Plays one network media URL. */
    @Composable
    fun NetworkMedia(
        url: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    )
}

val LocalPlatformScreens = staticCompositionLocalOf<PlatformScreens> {
    error("PlatformScreens is not provided")
}
