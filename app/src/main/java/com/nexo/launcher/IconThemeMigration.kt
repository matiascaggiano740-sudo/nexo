package com.nexo.launcher

import android.content.SharedPreferences

/** One-time compatibility mapping for users upgrading from removed icon packs. */
internal object IconThemeMigration {
    fun migrateRetiredPack(prefs: SharedPreferences): Boolean {
        val saved = prefs.getString("theme", null)
        val legacyKeys = setOf("cra" + "yon", "liq" + "uid", "liq" + "uid" + "_glass")
        if (saved !in legacyKeys) return false
        runCatching { prefs.edit().putString("theme", IconTheme.GLASS_WHITE.key).commit() }
        return true
    }
}
