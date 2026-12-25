package com.drdisagree.teledrive.presentation

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.IntentCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.core.files.PendingShare
import com.drdisagree.teledrive.core.media.PipController
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.platform.LauncherIconSwitcher
import com.drdisagree.teledrive.presentation.platform.ProvidePlatformActions
import com.drdisagree.teledrive.presentation.platform.ProvideTvFocus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

/** BiometricPrompt requires a FragmentActivity. */
class MainActivity : FragmentActivity() {

    private val settingsRepository: SettingsRepository by inject()
    private val pipController: PipController by inject()


    /**
     * The launch theme can only name a static color, so the window is repainted with the theme's
     * color to hide the seam.
     */
    private fun applyWindowBackground() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val dark = nightMode == Configuration.UI_MODE_NIGHT_YES
        val scheme = if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
        window.setBackgroundDrawable(scheme.background.toArgb().toDrawable())
    }

    private fun observeScreenshotProtection() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.preferences
                    .map { it.appLockEnabled || it.blockScreenCapture }
                    .distinctUntilChanged()
                    .collect { locked ->
                        if (locked) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                        pipController.setSecureWindow(locked)
                    }
            }
        }
    }

    private fun observeLauncherIcon() {
        lifecycleScope.launch {
            settingsRepository.preferences
                .map { it.launcherIcon }
                .distinctUntilChanged()
                .collect { icon ->
                    withContext(Dispatchers.IO) {
                        LauncherIconSwitcher.apply(applicationContext, icon)
                    }
                }
        }
    }

    /**
     * Oculus Go controller touchpad swipes arrive as D-pad keys with the
     * opposite direction (swipe right = DPAD_LEFT, swipe down = DPAD_UP),
     * so focus/cursor moves backwards. The previous gate also required
     * "no touchscreen feature", which the Go apparently reports as
     * present, so the swap never triggered. Now: swap whenever the
     * "觸控板方向反轉" setting is on (default) and the source is not a
     * Bluetooth remote / keyboard / gamepad / mouse, on devices without
     * a touchscreen or with a VR-controller-like device name.
     */
    private fun touchpadInvertEnabled(): Boolean =
        getSharedPreferences("input_settings", Context.MODE_PRIVATE)
            .getBoolean("touchpad_invert", true)

    private fun shouldInvertDirection(device: InputDevice?): Boolean {
        if (!touchpadInvertEnabled()) return false
        val name = device?.name?.lowercase().orEmpty()
        val excluded = listOf(
            "remote", "keyboard", "gamepad", "joystick", "mouse",
            "遙控", "鍵盤", "手把", "滑鼠"
        )
        if (excluded.any { it in name }) return false
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) {
            return true
        }
        if (device == null) return false
        return listOf("oculus", "go", "gear", "vr", "touchpad", "controller")
            .any { it in name }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val swapped = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> KeyEvent.KEYCODE_DPAD_DOWN
            KeyEvent.KEYCODE_DPAD_DOWN -> KeyEvent.KEYCODE_DPAD_UP
            KeyEvent.KEYCODE_DPAD_LEFT -> KeyEvent.KEYCODE_DPAD_RIGHT
            KeyEvent.KEYCODE_DPAD_RIGHT -> KeyEvent.KEYCODE_DPAD_LEFT
            else -> null
        }
        if (swapped != null && shouldInvertDirection(event.device)) {
            val copy = KeyEvent(
                event.downTime, event.eventTime, event.action, swapped,
                event.repeatCount, event.metaState, event.deviceId,
                event.scanCode, event.flags, event.source
            )
            return super.dispatchKeyEvent(copy)
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if ((hatX != 0f || hatY != 0f) && shouldInvertDirection(event.device)) {
            val props = arrayOfNulls<MotionEvent.PointerProperties>(event.pointerCount)
            val coords = arrayOfNulls<MotionEvent.PointerCoords>(event.pointerCount)
            for (i in 0 until event.pointerCount) {
                props[i] = MotionEvent.PointerProperties().also {
                    event.getPointerProperties(i, it)
                }
                coords[i] = MotionEvent.PointerCoords().also {
                    event.getPointerCoords(i, it)
                    it.setAxisValue(MotionEvent.AXIS_HAT_X, -hatX)
                    it.setAxisValue(MotionEvent.AXIS_HAT_Y, -hatY)
                }
            }
            val copy = MotionEvent.obtain(
                event.downTime, event.eventTime, event.action, event.pointerCount,
                props, coords, event.metaState, event.buttonState,
                event.xPrecision, event.yPrecision, event.deviceId,
                event.edgeFlags, event.source, event.flags
            )
            val handled = super.dispatchGenericMotionEvent(copy)
            copy.recycle()
            return handled
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        pipController.enter(this)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipController.onModeChanged(isInPictureInPictureMode)
    }

    private val pendingShare: PendingShare by inject()

    private val destination = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val shared = sharedUris(intent)
        val sharedText = intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.getStringExtra(Intent.EXTRA_TEXT)
        pendingShare.offer(shared.map { it.toString() })
        pendingShare.offerText(sharedText)
        destination.value = when {
            shared.isNotEmpty() -> AppNotifications.DESTINATION_FILES
            !sharedText.isNullOrBlank() -> AppNotifications.DESTINATION_NOTE
            else -> destinationOf(intent)
        }
    }

    private fun sharedUris(intent: Intent?): List<Uri> = when (intent?.action) {
        Intent.ACTION_SEND ->
            listOfNotNull(
                IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
            )

        Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            ).orEmpty()

        else -> emptyList()
    }

    private fun destinationOf(intent: Intent?): String? = intent
        ?.takeIf { it.action == AppNotifications.ACTION_OPEN_DESTINATION }
        ?.getStringExtra(AppNotifications.EXTRA_DESTINATION)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        applyWindowBackground()
        observeScreenshotProtection()
        observeLauncherIcon()
        handleIntent(intent)
        setContent {
            ProvideTvFocus {
                ProvidePlatformActions {
                    TeleDriveApp(
                        pendingShare = pendingShare,
                        notificationDestination = destination.collectAsStateWithLifecycle().value,
                        onDestinationHandled = { destination.value = null }
                    )
                }
            }
        }
    }
}
