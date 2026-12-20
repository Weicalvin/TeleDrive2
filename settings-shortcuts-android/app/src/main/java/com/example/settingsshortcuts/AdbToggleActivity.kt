package com.example.settingsshortcuts

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * Flips Settings.Global.ADB_ENABLED (USB debugging). Requires WRITE_SECURE_SETTINGS,
 * which must be granted once via adb (see README). Has no UI: it toggles and finishes.
 */
class AdbToggleActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, R.string.adb_need_permission, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val resolver = contentResolver
        val currentlyOn = Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, 0) == 1
        val newValue = if (currentlyOn) 0 else 1
        val ok = Settings.Global.putInt(resolver, Settings.Global.ADB_ENABLED, newValue)

        val msg = when {
            !ok -> R.string.adb_need_permission
            newValue == 1 -> R.string.adb_on
            else -> R.string.adb_off
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        finish()
    }
}
