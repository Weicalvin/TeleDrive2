package com.drdisagree.teledrive.presentation.preview

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteKeysTest {

    @Test
    fun mediaKeysWorkWhetherControlsShowOrNot() {
        for (visible in listOf(true, false)) {
            assertEquals(
                RemoteAction.TOGGLE_PLAY,
                RemoteKeys.playerAction(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, visible)
            )
            assertEquals(
                RemoteAction.SEEK_FORWARD,
                RemoteKeys.playerAction(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, visible)
            )
            assertEquals(
                RemoteAction.SEEK_BACK,
                RemoteKeys.playerAction(KeyEvent.KEYCODE_MEDIA_REWIND, visible)
            )
        }
    }

    @Test
    fun dpadSeeksAndShowsControlsWhileHidden() {
        assertEquals(
            RemoteAction.SEEK_BACK,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_LEFT, controlsVisible = false)
        )
        assertEquals(
            RemoteAction.SEEK_FORWARD,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_RIGHT, controlsVisible = false)
        )
        // Center toggles playback directly (Oculus Go / TV remotes).
        assertEquals(
            RemoteAction.TOGGLE_PLAY,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_CENTER, controlsVisible = false)
        )
        assertEquals(
            RemoteAction.SHOW_CONTROLS,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_DOWN, controlsVisible = false)
        )
    }

    @Test
    fun dpadMovesFocusWhileControlsShow() {
        assertNull(RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_LEFT, controlsVisible = true))
        assertNull(RemoteKeys.playerAction(KeyEvent.KEYCODE_DPAD_CENTER, controlsVisible = true))
    }

    @Test
    fun volumeKeysAdjustVolumeAndOtherKeysAreLeftAlone() {
        assertEquals(
            RemoteAction.VOLUME_UP,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_VOLUME_UP, controlsVisible = false)
        )
        assertEquals(
            RemoteAction.VOLUME_DOWN,
            RemoteKeys.playerAction(KeyEvent.KEYCODE_VOLUME_DOWN, controlsVisible = true)
        )
        assertNull(RemoteKeys.playerAction(KeyEvent.KEYCODE_BACK, controlsVisible = false))
    }
}
