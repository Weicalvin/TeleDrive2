package com.drdisagree.teledrive.presentation.preview

import android.util.Base64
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.media.TelegramDataSourceFactory
import com.drdisagree.teledrive.presentation.playlist.PlaylistItem
import com.drdisagree.teledrive.presentation.playlist.PlaylistStore
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import java.net.URI
import java.net.URLDecoder
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Plays one network media URL with the same player as drive files. */
@Composable
fun NetworkMediaScreen(
    url: String,
    title: String,
    mimeType: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val dataSourceFactory = koinInject<TelegramDataSourceFactory>()
    var controlsVisible by remember { mutableStateOf(true) }

    LaunchedEffect(url) {
        runCatching {
            PlaylistStore(context).recordPlayed(PlaylistItem(title, url))
        }
    }

    val content = remember(url, mimeType) {
        val isHttp = url.startsWith("http://") || url.startsWith("https://")
        var playUrl = url
        var authHeader = ""
        if (isHttp) {
            runCatching {
                val uri = URI(url)
                val userInfo = uri.userInfo
                if (!userInfo.isNullOrBlank()) {
                    val decoded = URLDecoder.decode(userInfo, "UTF-8")
                    authHeader = "Basic " + Base64.encodeToString(
                        decoded.toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP
                    )
                    playUrl = URI(
                        uri.scheme, null, uri.host, uri.port,
                        uri.path, uri.query, uri.fragment
                    ).toString()
                }
            }
        }
        PreviewContent.NetworkMedia(
            url = playUrl,
            isAudio = mimeType.startsWith("audio/"),
            mimeType = mimeType,
            authHeader = authHeader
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
            fileId = "network:$url",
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
