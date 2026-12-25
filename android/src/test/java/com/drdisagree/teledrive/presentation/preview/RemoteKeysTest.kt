package com.drdisagree.teledrive.presentation.preview

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

class RemoteGestureDetectorTest {

    private val key = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
    private val otherKey = KeyEvent.KEYCODE_MEDIA_NEXT

    private fun detector(mappings: RemoteKeyMappings) =
        RemoteGestureDetector(mappings = { mappings })

    private fun fires(outcomes: List<RemoteGestureOutcome>) =
        outcomes.filterIsInstance<RemoteGestureOutcome.Fire>()

    @Test
    fun unmappedKeyPassesThrough() {
        val detector = detector(emptyMap())
        assertEquals(
            listOf(RemoteGestureOutcome.PassThrough),
            detector.onKeyDown(key, timeMs = 0, repeatCount = 0)
        )
        assertEquals(
            listOf(RemoteGestureOutcome.PassThrough),
            detector.onKeyUp(key, timeMs = 100)
        )
    }

    @Test
    fun singleOnlyFiresOnKeyDownWithoutDelay() {
        val detector = detector(
            mapOf(key to mapOf(RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY)))
        )
        val down = fires(detector.onKeyDown(key, 0, repeatCount = 0))
        assertEquals(1, down.size)
        assertEquals(RemoteGesture.SINGLE, down[0].gesture)
        // Key-up and non-repeatable repeats do not fire again.
        assertTrue(fires(detector.onKeyUp(key, 100)).isEmpty())
    }

    @Test
    fun singleOnlyRepeatableRefiresOnRepeat() {
        val detector = detector(
            mapOf(key to mapOf(RemoteGesture.SINGLE to RemoteBinding(RemoteAction.VOLUME_UP)))
        )
        assertEquals(1, fires(detector.onKeyDown(key, 0, repeatCount = 0)).size)
        assertEquals(1, fires(detector.onKeyDown(key, 500, repeatCount = 1)).size)
        assertEquals(1, fires(detector.onKeyDown(key, 600, repeatCount = 2)).size)
    }

    @Test
    fun singleWithDoubleIsDelayedUntilWindowExpires() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.DOUBLE to RemoteBinding(RemoteAction.NEXT)
                )
            )
        )
        assertTrue(fires(detector.onKeyDown(key, 0, repeatCount = 0)).isEmpty())
        assertTrue(fires(detector.onKeyUp(key, 100)).isEmpty())
        assertEquals(450L, detector.nextDeadlineMs())
        assertTrue(fires(detector.onTimeout(449)).isEmpty())
        val fired = fires(detector.onTimeout(450))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.SINGLE, fired[0].gesture)
        assertNull(detector.nextDeadlineMs())
    }

    @Test
    fun doublePressFiresDoubleAndSuppressesSingle() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.DOUBLE to RemoteBinding(RemoteAction.NEXT)
                )
            )
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        detector.onKeyUp(key, 100)
        detector.onKeyDown(key, 250, repeatCount = 0)
        val fired = fires(detector.onKeyUp(key, 350))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.DOUBLE, fired[0].gesture)
        assertEquals(RemoteAction.NEXT, fired[0].binding.action)
        // No delayed single afterwards.
        assertTrue(fires(detector.onTimeout(1_000)).isEmpty())
    }

    @Test
    fun doubleOnlyKeyStillRecognisesSecondPress() {
        val detector = detector(
            mapOf(key to mapOf(RemoteGesture.DOUBLE to RemoteBinding(RemoteAction.NEXT)))
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        assertTrue(fires(detector.onKeyUp(key, 100)).isEmpty())
        detector.onKeyDown(key, 200, repeatCount = 0)
        val fired = fires(detector.onKeyUp(key, 300))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.DOUBLE, fired[0].gesture)
    }

    @Test
    fun longPressFiresFromTimerAndSwallowsKeyUp() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.LONG to RemoteBinding(RemoteAction.TOGGLE_SBS)
                )
            )
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        assertEquals(600L, detector.nextDeadlineMs())
        // Repeats before the threshold do not fire or restart the press.
        assertTrue(fires(detector.onKeyDown(key, 400, repeatCount = 3)).isEmpty())
        val fired = fires(detector.onTimeout(600))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.LONG, fired[0].gesture)
        assertTrue(fires(detector.onKeyUp(key, 900)).isEmpty())
    }

    @Test
    fun longPressFiresOnKeyUpIfTimerLostRace() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.LONG to RemoteBinding(RemoteAction.TOGGLE_SBS)
                )
            )
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        val fired = fires(detector.onKeyUp(key, 700))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.LONG, fired[0].gesture)
    }

    @Test
    fun singleWithLongButNoDoubleFiresOnKeyUpWithoutDelay() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.LONG to RemoteBinding(RemoteAction.TOGGLE_SBS)
                )
            )
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        val fired = fires(detector.onKeyUp(key, 120))
        assertEquals(1, fired.size)
        assertEquals(RemoteGesture.SINGLE, fired[0].gesture)
        assertNull(detector.nextDeadlineMs())
    }

    @Test
    fun pressingAnotherKeyFlushesPendingSingle() {
        val detector = detector(
            mapOf(
                key to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.TOGGLE_PLAY),
                    RemoteGesture.DOUBLE to RemoteBinding(RemoteAction.NEXT)
                ),
                otherKey to mapOf(
                    RemoteGesture.SINGLE to RemoteBinding(RemoteAction.PREVIOUS)
                )
            )
        )
        detector.onKeyDown(key, 0, repeatCount = 0)
        detector.onKeyUp(key, 100)
        val fired = fires(detector.onKeyDown(otherKey, 200, repeatCount = 0))
        assertEquals(2, fired.size)
        assertEquals(RemoteAction.TOGGLE_PLAY, fired[0].binding.action)
        assertEquals(RemoteAction.PREVIOUS, fired[1].binding.action)
    }

    @Test
    fun navigationKeysAreRecognisedForFocusGuard() {
        assertTrue(RemoteKeys.isNavigationKey(KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue(RemoteKeys.isNavigationKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue(RemoteKeys.isNavigationKey(KeyEvent.KEYCODE_ENTER))
        assertTrue(!RemoteKeys.isNavigationKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertTrue(!RemoteKeys.isNavigationKey(KeyEvent.KEYCODE_VOLUME_UP))
    }
}

class RemoteKeyMappingCodecTest {

    @Test
    fun roundTripPreservesBindingsAndSeekSeconds() {
        val mappings = mapOf(
            KeyEvent.KEYCODE_DPAD_LEFT to mapOf(
                RemoteGesture.SINGLE to RemoteBinding(RemoteAction.SEEK_BACK, 30),
                RemoteGesture.LONG to RemoteBinding(RemoteAction.PREVIOUS)
            ),
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to mapOf(
                RemoteGesture.DOUBLE to RemoteBinding(RemoteAction.TOGGLE_SBS)
            )
        )
        assertEquals(
            mappings,
            RemoteKeyMappingCodec.decode(RemoteKeyMappingCodec.encode(mappings))
        )
    }

    @Test
    fun decodeSkipsMalformedAndUnknownEntries() {
        val raw = "garbage;85:SINGLE:TOGGLE_PLAY:10;86:DOUBLE:NO_SUCH_ACTION:10;" +
                "87:TRIPLE:PLAY:10;88:LONG:SEEK_FORWARD:notanumber"
        val decoded = RemoteKeyMappingCodec.decode(raw)
        assertEquals(setOf(85, 88), decoded.keys)
        assertEquals(
            RemoteBinding.DEFAULT_SEEK_SECONDS,
            decoded[88]?.get(RemoteGesture.LONG)?.seekSeconds
        )
        assertEquals(emptyMap<Int, Map<RemoteGesture, RemoteBinding>>(),
            RemoteKeyMappingCodec.decode(null))
        assertEquals(emptyMap<Int, Map<RemoteGesture, RemoteBinding>>(),
            RemoteKeyMappingCodec.decode(""))
    }
}
