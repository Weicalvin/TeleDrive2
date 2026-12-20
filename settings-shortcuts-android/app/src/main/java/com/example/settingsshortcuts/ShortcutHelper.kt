package com.example.settingsshortcuts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build

object ShortcutHelper {

    /** The Intent a home-screen shortcut fires for a catalog entry. */
    fun intentFor(context: Context, item: SettingItem): Intent =
        if (item.isAdbToggle) {
            Intent(context, AdbToggleActivity::class.java)
        } else {
            Intent(item.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /** Whether this device has an activity that can handle the entry. */
    fun isAvailable(context: Context, item: SettingItem): Boolean =
        item.isAdbToggle || Intent(item.action).resolveActivity(context.packageManager) != null

    /** Asks the launcher to pin a shortcut. Returns false if the launcher does not support it. */
    fun pinToHomeScreen(activity: Activity, item: SettingItem, label: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val sm = activity.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false

        val info = ShortcutInfo.Builder(activity, "setting_" + item.title)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithResource("android", android.R.drawable.ic_menu_preferences))
            .setIntent(intentFor(activity, item))
            .build()
        return sm.requestPinShortcut(info, null)
    }
}
