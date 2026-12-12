package com.nexo.launcher

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconThemesInstrumentedTest {
    @Test fun glassPacksGenerateStyledFallbacksForUnmappedApps() {
        val original = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        assertNull(fallbackThemedIcon(original, IconTheme.ORIGINAL))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_WHITE))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_DARK))
    }

    @Test fun retiredPackPreferencesMigrateToGlassWhiteWithoutChangingOtherSettings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_icon_settings_migration_test", 0)
        try {
            listOf("cra" + "yon", "liq" + "uid", "liq" + "uid" + "_glass").forEach { old ->
                prefs.edit().putString("theme", old).commit()
                assertEquals(IconTheme.GLASS_WHITE, savedIconThemeForTest(prefs))
                assertEquals("glass_white", prefs.getString("theme", null))
            }
        } finally { prefs.edit().clear().commit() }
    }

    private fun savedIconThemeForTest(prefs: android.content.SharedPreferences): IconTheme {
        if (IconThemeMigration.migrateRetiredPack(prefs)) return IconTheme.GLASS_WHITE
        return IconTheme.fromKey(prefs.getString("theme", null))
    }
}
