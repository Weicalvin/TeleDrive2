package com.drdisagree.teledrive.presentation.preview

import android.view.KeyEvent

/**
 * Every player function a remote button can be mapped to. [label] is shown
 * in the mapping settings (Traditional Chinese directly, like the SBS and
 * translation UI: there is no zh-rTW string table). [repeatable] actions
 * fire again on key repeat when only a single-click binding exists, so
 * holding volume / seek / parallax keeps stepping like the default keys.
 */
enum class RemoteAction(val label: String, val repeatable: Boolean = false) {
    TOGGLE_PLAY("播放／暫停"),
    PLAY("播放"),
    PAUSE("暫停"),
    SEEK_BACK("快退", repeatable = true),
    SEEK_FORWARD("快進", repeatable = true),
    PREVIOUS("上一部"),
    NEXT("下一部"),
    VOLUME_UP("音量增加", repeatable = true),
    VOLUME_DOWN("音量減少", repeatable = true),
    TOGGLE_MUTE("靜音開關"),
    TOGGLE_SUBTITLES("字幕開關"),
    TOGGLE_TRANSLATE("翻譯字幕開關"),
    OPEN_TRANSLATE_PANEL("翻譯設定"),
    TOGGLE_SBS("SBS 2D轉3D 開關"),
    PARALLAX_UP("3D 深度（視差）增加", repeatable = true),
    PARALLAX_DOWN("3D 深度（視差）減少", repeatable = true),
    SWAP_EYES("SBS 左右眼交換"),
    TOGGLE_FULLSCREEN("全螢幕開關"),
    SHOW_CONTROLS("顯示控制列"),
    HIDE_CONTROLS("隱藏控制列"),
    TOGGLE_CONTROLS("顯示／隱藏控制列"),
    BACK("返回"),
    CYCLE_RESIZE_MODE("畫面比例切換"),
    SPEED_UP("播放速度增加"),
    SPEED_DOWN("播放速度減少"),
    TOGGLE_REPEAT("單曲重複開關"),
    LOCK_CONTROLS("鎖定控制列"),
    ENTER_PIP("子母畫面"),
    CYCLE_DECODER_MODE("硬體／軟體解碼切換")
}

object RemoteKeys {

    fun playerAction(keyCode: Int, controlsVisible: Boolean): RemoteAction? =
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_HEADSETHOOK -> RemoteAction.TOGGLE_PLAY

            KeyEvent.KEYCODE_MEDIA_PLAY -> RemoteAction.PLAY
            KeyEvent.KEYCODE_MEDIA_PAUSE -> RemoteAction.PAUSE
            KeyEvent.KEYCODE_MEDIA_REWIND -> RemoteAction.SEEK_BACK
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> RemoteAction.SEEK_FORWARD
            KeyEvent.KEYCODE_VOLUME_UP -> RemoteAction.VOLUME_UP
            KeyEvent.KEYCODE_VOLUME_DOWN -> RemoteAction.VOLUME_DOWN
            else -> if (controlsVisible) null else hiddenControlsAction(keyCode)
        }

    fun isSelect(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER

    /**
     * D-pad / select keys drive focus navigation while the controls are
     * shown, so custom mappings for them only apply while controls are
     * hidden (see MediaPlayer). Other mapped keys apply in both states.
     */
    fun isNavigationKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                isSelect(keyCode)

    private fun hiddenControlsAction(keyCode: Int): RemoteAction? = when {
        keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> RemoteAction.SEEK_BACK
        keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> RemoteAction.SEEK_FORWARD
        // Center/Enter toggles playback directly (Oculus Go / TV remotes);
        // the player also reveals the controls with play focused, so the next
        // press lands on the play/pause button. Up/Down only reveal controls.
        isSelect(keyCode) -> RemoteAction.TOGGLE_PLAY
        keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> RemoteAction.SHOW_CONTROLS

        else -> null
    }
}
