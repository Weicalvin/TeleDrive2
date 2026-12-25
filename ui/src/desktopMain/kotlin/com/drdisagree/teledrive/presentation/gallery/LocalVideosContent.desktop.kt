package com.drdisagree.teledrive.presentation.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.local_videos_unsupported
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun LocalVideosContent(
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenLocalMedia: (path: String, title: String, mimeType: String) -> Unit,
    modifier: Modifier
) {
    Box(
        modifier = modifier.fillMaxSize()
            .padding(top = topPadding, bottom = bottomPadding, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(stringResource(Res.string.local_videos_unsupported))
    }
}
