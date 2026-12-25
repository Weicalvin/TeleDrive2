package com.drdisagree.teledrive.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.platform.PlatformScreens
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.channel_media_unsupported
import com.drdisagree.teledrive.resources.common_back
import org.jetbrains.compose.resources.stringResource

object DesktopPlatformScreens : PlatformScreens {

    @Composable
    override fun Preview(onBack: () -> Unit, onEditNote: (String, String) -> Unit) {
        DesktopPreviewScreen(onBack = onBack)
    }

    @Composable
    override fun RemoteKeySettings() {
        // Remote key mapping is Android-only (Bluetooth remote / VR).
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Remote key mapping is only available on Android.")
        }
    }

    @Composable
    override fun MimiSettings() {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("MIMI live translation is only available on Android.")
        }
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
        // Joined-channel streaming playback is Android-only for now.
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(Res.string.channel_media_unsupported))
                Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(Res.string.common_back))
                }
            }
        }
    }

    @Composable
    override fun LocalMedia(
        path: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Local video playback is only available on Android.")
                Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(Res.string.common_back))
                }
            }
        }
    }

    @Composable
    override fun Network(onOpenMedia: (String, String, String) -> Unit) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("網路資源僅在 Android 版提供。")
        }
    }

    @Composable
    override fun Playlist(onOpenMedia: (String, String, String) -> Unit) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("播放清單僅在 Android 版提供。")
        }
    }

    @Composable
    override fun NetworkMedia(
        url: String,
        title: String,
        mimeType: String,
        onBack: () -> Unit
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("網路影片播放僅在 Android 版提供。")
                Button(onClick = onBack, modifier = Modifier.padding(top = 16.dp)) {
                    Text(stringResource(Res.string.common_back))
                }
            }
        }
    }
}
