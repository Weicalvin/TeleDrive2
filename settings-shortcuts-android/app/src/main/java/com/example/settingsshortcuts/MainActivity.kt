package com.example.settingsshortcuts

import android.app.Activity
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var entries: List<SettingItem>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        entries = SettingsCatalog.items.filter { ShortcutHelper.isAvailable(this, it) }
        val titles = entries.map { it.title }

        val list = ListView(this)
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, titles)
        list.setOnItemClickListener { _, _, position, _ ->
            val item = entries[position]
            val ok = ShortcutHelper.pinToHomeScreen(this, item, item.title)
            Toast.makeText(
                this,
                if (ok) R.string.shortcut_added else R.string.shortcut_unsupported,
                Toast.LENGTH_SHORT
            ).show()
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            startActivity(ShortcutHelper.intentFor(this, entries[position]))
            true
        }
        setContentView(list)
    }
}
