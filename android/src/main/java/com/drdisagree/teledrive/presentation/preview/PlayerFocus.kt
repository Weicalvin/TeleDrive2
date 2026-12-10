package com.drdisagree.teledrive.presentation.preview

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Highlights the control that currently owns focus.
 *
 * Material3 draws no focus ring of its own, so on a D-pad driven device
 * (Oculus Go controller) the focused control would be invisible. The border is
 * always reserved and only becomes opaque on focus, so gaining focus never
 * shifts the layout.
 */
@Composable
fun Modifier.playerFocusRing(): Modifier {
    var focused by remember { mutableStateOf(false) }
    val ringColor = MaterialTheme.colorScheme.primary
    return this
        .onFocusChanged { state -> focused = state.isFocused }
        .border(
            width = 2.dp,
            color = if (focused) ringColor else Color.Transparent,
            shape = RoundedCornerShape(8.dp)
        )
}
