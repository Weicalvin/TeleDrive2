package com.drdisagree.teledrive.presentation.preview

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Stereoscopic (side-by-side) glyph for the real-time 2D → 3D control.
 *
 * Drawn in code on purpose: it keeps the player independent of whichever
 * `material-icons-extended` release happens to be on the classpath, and the
 * two panels mirror what the SBS mode actually writes to the frame.
 */
val ThreeDIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "TeleDriveThreeD",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        // Left eye panel.
        path(fill = SolidColor(Color.Black)) {
            moveTo(3f, 6f)
            lineTo(10.5f, 6f)
            lineTo(10.5f, 18f)
            lineTo(3f, 18f)
            close()
        }
        // Right eye panel.
        path(fill = SolidColor(Color.Black)) {
            moveTo(13.5f, 6f)
            lineTo(21f, 6f)
            lineTo(21f, 18f)
            lineTo(13.5f, 18f)
            close()
        }
    }.build()
}
