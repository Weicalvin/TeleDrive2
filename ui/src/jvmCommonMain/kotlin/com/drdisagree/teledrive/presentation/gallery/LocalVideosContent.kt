package com.drdisagree.teledrive.presentation.gallery

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Local device videos (MediaStore + Download folders on Android). */
@Composable
expect fun LocalVideosContent(
    topPadding: Dp,
    bottomPadding: Dp,
    onOpenLocalMedia: (path: String, title: String, mimeType: String) -> Unit,
    modifier: Modifier = Modifier
)
