package com.drdisagree.teledrive.presentation.preview

import android.content.Context
import android.view.KeyEvent

/** How a mapped button was pressed. */
enum class RemoteGesture(val label: String) {
    SINGLE("單擊"),
    DOUBLE("雙擊"),
    LONG("長按")
}

/**
 * One mapped action. [seekSeconds] only applies to SEEK_BACK / SEEK_FORWARD
 * and is adjustable per binding in the settings screen.
 */
data class RemoteBinding(
    val action: RemoteAction,
    val seekSeconds: Int = DEFAULT_SEEK_SECONDS
) {
    val label: String
        get() = when (action) {
            RemoteAction.SEEK_BACK, RemoteAction.SEEK_FORWARD ->
                "${action.label} $seekSeconds 秒"
            else -> action.label
        }

    companion object {
        const val DEFAULT_SEEK_SECONDS = 10
        val SEEK_SECOND_STEPS = listOf(3, 5, 10, 15, 30, 60, 120)
    }
}

/** keyCode -> gesture -> binding. Keys absent here keep default behaviour. */
typealias RemoteKeyMappings = Map<Int, Map<RemoteGesture, RemoteBinding>>

/**
 * Persistence codec, kept pure so it is unit-testable without Android.
 * Format: `keyCode:GESTURE:ACTION:seekSeconds` entries joined by `;`.
 * Unknown actions/gestures (e.g. from a newer build) are skipped, not fatal.
 */
object RemoteKeyMappingCodec {

    fun encode(mappings: RemoteKeyMappings): String =
        mappings.entries.sortedBy { it.key }.flatMap { (keyCode, gestures) ->
            gestures.entries.sortedBy { it.key.ordinal }.map { (gesture, binding) ->
                "$keyCode:${gesture.name}:${binding.action.name}:${binding.seekSeconds}"
            }
        }.joinToString(";")

    fun decode(raw: String?): RemoteKeyMappings {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<Int, MutableMap<RemoteGesture, RemoteBinding>>()
        for (entry in raw.split(';')) {
            val parts = entry.split(':')
            if (parts.size != 4) continue
            val keyCode = parts[0].toIntOrNull() ?: continue
            val gesture = RemoteGesture.entries.firstOrNull { it.name == parts[1] } ?: continue
            val action = RemoteAction.entries.firstOrNull { it.name == parts[2] } ?: continue
            val seekSeconds = (parts[3].toIntOrNull() ?: RemoteBinding.DEFAULT_SEEK_SECONDS)
                .coerceIn(1, 600)
            result.getOrPut(keyCode) { mutableMapOf() }[gesture] =
                RemoteBinding(action, seekSeconds)
        }
        return result
    }
}

/** SharedPreferences-backed store, same pattern as SbsSettingsStore. */
class RemoteKeyMappingStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): RemoteKeyMappings =
        RemoteKeyMappingCodec.decode(prefs.getString(KEY_BINDINGS, null))

    fun save(mappings: RemoteKeyMappings) {
        // Drop empty per-key maps so "clear last gesture" removes the key.
        val cleaned = mappings.filterValues { it.isNotEmpty() }
        prefs.edit()
            .putString(KEY_BINDINGS, RemoteKeyMappingCodec.encode(cleaned))
            .apply()
    }

    fun clearAll() {
        prefs.edit().remove(KEY_BINDINGS).apply()
    }

    private companion object {
        const val PREFS_NAME = "remote_key_mapping"
        const val KEY_BINDINGS = "bindings_v1"
    }
}

/** Human-readable key name for the learn mode, e.g. "KEYCODE_MEDIA_PLAY (126)". */
fun remoteKeyLabel(keyCode: Int): String {
    val name = runCatching { KeyEvent.keyCodeToString(keyCode) }.getOrNull()
    return if (name.isNullOrBlank() || name == keyCode.toString()) {
        "按鍵 $keyCode"
    } else {
        "$name ($keyCode)"
    }
}

sealed interface RemoteGestureOutcome {
    /** Not mapped (or not tracked): caller falls back to default handling. */
    data object PassThrough : RemoteGestureOutcome

    /** Mapped key event swallowed; a gesture may still fire later. */
    data object Consumed : RemoteGestureOutcome

    /** A gesture resolved; execute [binding] now. */
    data class Fire(
        val keyCode: Int,
        val gesture: RemoteGesture,
        val binding: RemoteBinding
    ) : RemoteGestureOutcome
}

/**
 * Single / double / long-press resolution for mapped keys. Pure logic with
 * caller-supplied timestamps (KeyEvent.eventTime, uptimeMillis based) so it
 * is unit-testable; the caller arms a timer for [nextDeadlineMs] and calls
 * [onTimeout] when it elapses.
 *
 * Trade-offs, deliberately:
 * - A key with ONLY a single binding fires on key-down (and again on key
 *   repeat for repeatable actions), exactly like the default keys: no lag.
 * - A key that also has a double binding cannot fire single on key-up,
 *   because a second press may still come; single is delayed by
 *   [doubleWindowMs] after key-up. That delay is the price of double-click
 *   on the same button, so the settings screen explains it.
 * - A key with single + long (no double) fires single on key-up with no
 *   extra delay; long fires from the timer while still held (or on key-up
 *   if the timer lost the race), and the following key-up is swallowed.
 * - Key repeat never starts a new press: it only re-fires repeatable
 *   single-only bindings, or trips the long-press threshold.
 * - Pressing a different mapped key flushes a pending delayed single
 *   immediately instead of dropping it.
 */
class RemoteGestureDetector(
    private val mappings: () -> RemoteKeyMappings,
    private val doubleWindowMs: Long = DEFAULT_DOUBLE_WINDOW_MS,
    private val longPressMs: Long = DEFAULT_LONG_PRESS_MS
) {
    private var downKeyCode: Int? = null
    private var downTimeMs: Long = 0L
    private var downIsSecondPress: Boolean = false
    private var longFired: Boolean = false

    private var pendingSingleKeyCode: Int? = null
    private var pendingSingleDeadlineMs: Long = 0L

    fun onKeyDown(keyCode: Int, timeMs: Long, repeatCount: Int): List<RemoteGestureOutcome> {
        val gestures = mappings()[keyCode]
        if (gestures.isNullOrEmpty()) return listOf(RemoteGestureOutcome.PassThrough)

        if (repeatCount > 0) {
            if (downKeyCode != keyCode) return listOf(RemoteGestureOutcome.Consumed)
            val longBinding = gestures[RemoteGesture.LONG]
            if (!longFired && longBinding != null && timeMs - downTimeMs >= longPressMs) {
                longFired = true
                return listOf(fire(keyCode, RemoteGesture.LONG, longBinding))
            }
            val single = gestures[RemoteGesture.SINGLE]
            if (isSingleOnly(gestures) && single != null && single.action.repeatable) {
                return listOf(fire(keyCode, RemoteGesture.SINGLE, single))
            }
            return listOf(RemoteGestureOutcome.Consumed)
        }

        val outcomes = mutableListOf<RemoteGestureOutcome>()
        // A fresh press of another key resolves a delayed single now.
        val pending = pendingSingleKeyCode
        if (pending != null && pending != keyCode) {
            flushPendingSingle()?.let { outcomes += it }
        }

        downIsSecondPress = pending != null && pending == keyCode &&
                timeMs <= pendingSingleDeadlineMs
        if (downIsSecondPress) {
            pendingSingleKeyCode = null
        }
        downKeyCode = keyCode
        downTimeMs = timeMs
        longFired = false

        val single = gestures[RemoteGesture.SINGLE]
        if (!downIsSecondPress && isSingleOnly(gestures) && single != null) {
            outcomes += fire(keyCode, RemoteGesture.SINGLE, single)
        } else {
            outcomes += RemoteGestureOutcome.Consumed
        }
        return outcomes
    }

    fun onKeyUp(keyCode: Int, timeMs: Long): List<RemoteGestureOutcome> {
        val gestures = mappings()[keyCode]
        if (gestures.isNullOrEmpty() || downKeyCode != keyCode) {
            return listOf(RemoteGestureOutcome.PassThrough)
        }
        val wasSecondPress = downIsSecondPress
        val wasLongFired = longFired
        val heldMs = timeMs - downTimeMs
        downKeyCode = null
        downIsSecondPress = false
        longFired = false

        if (wasLongFired) return listOf(RemoteGestureOutcome.Consumed)
        if (isSingleOnly(gestures)) {
            // Already fired on key-down.
            return listOf(RemoteGestureOutcome.Consumed)
        }
        val longBinding = gestures[RemoteGesture.LONG]
        if (longBinding != null && heldMs >= longPressMs) {
            return listOf(fire(keyCode, RemoteGesture.LONG, longBinding))
        }
        if (wasSecondPress) {
            val double = gestures[RemoteGesture.DOUBLE]
            return if (double != null) {
                listOf(fire(keyCode, RemoteGesture.DOUBLE, double))
            } else {
                listOf(RemoteGestureOutcome.Consumed)
            }
        }
        val single = gestures[RemoteGesture.SINGLE]
        return if (gestures.containsKey(RemoteGesture.DOUBLE)) {
            // Wait out the double window; onTimeout fires the single (if
            // any — a double-only key still needs the pending marker so
            // the second press is recognised).
            pendingSingleKeyCode = keyCode
            pendingSingleDeadlineMs = timeMs + doubleWindowMs
            listOf(RemoteGestureOutcome.Consumed)
        } else if (single != null) {
            listOf(fire(keyCode, RemoteGesture.SINGLE, single))
        } else {
            listOf(RemoteGestureOutcome.Consumed)
        }
    }

    /** Timer expiry: long-press while held, or the delayed single. */
    fun onTimeout(timeMs: Long): List<RemoteGestureOutcome> {
        val outcomes = mutableListOf<RemoteGestureOutcome>()
        val down = downKeyCode
        if (down != null && !longFired && timeMs - downTimeMs >= longPressMs) {
            val longBinding = mappings()[down]?.get(RemoteGesture.LONG)
            if (longBinding != null) {
                longFired = true
                outcomes += fire(down, RemoteGesture.LONG, longBinding)
            }
        }
        val pending = pendingSingleKeyCode
        if (pending != null && timeMs >= pendingSingleDeadlineMs) {
            flushPendingSingle()?.let { outcomes += it }
        }
        if (outcomes.isEmpty()) outcomes += RemoteGestureOutcome.Consumed
        return outcomes
    }

    /** Next time [onTimeout] should run, or null when nothing is pending. */
    fun nextDeadlineMs(): Long? {
        val deadlines = mutableListOf<Long>()
        val down = downKeyCode
        if (down != null && !longFired &&
            mappings()[down]?.containsKey(RemoteGesture.LONG) == true
        ) {
            deadlines += downTimeMs + longPressMs
        }
        if (pendingSingleKeyCode != null) deadlines += pendingSingleDeadlineMs
        return deadlines.minOrNull()
    }

    fun cancel() {
        downKeyCode = null
        downIsSecondPress = false
        longFired = false
        pendingSingleKeyCode = null
    }

    private fun flushPendingSingle(): RemoteGestureOutcome.Fire? {
        val pending = pendingSingleKeyCode ?: return null
        pendingSingleKeyCode = null
        val single = mappings()[pending]?.get(RemoteGesture.SINGLE) ?: return null
        return fire(pending, RemoteGesture.SINGLE, single)
    }

    private fun isSingleOnly(gestures: Map<RemoteGesture, RemoteBinding>): Boolean =
        gestures.size == 1 && gestures.containsKey(RemoteGesture.SINGLE)

    private fun fire(
        keyCode: Int,
        gesture: RemoteGesture,
        binding: RemoteBinding
    ): RemoteGestureOutcome.Fire = RemoteGestureOutcome.Fire(keyCode, gesture, binding)

    companion object {
        const val DEFAULT_DOUBLE_WINDOW_MS = 350L
        const val DEFAULT_LONG_PRESS_MS = 600L
    }
}
