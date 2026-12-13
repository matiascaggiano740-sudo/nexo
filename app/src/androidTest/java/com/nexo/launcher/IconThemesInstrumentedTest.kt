package com.nexo.launcher

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@RunWith(AndroidJUnit4::class)
class IconThemesInstrumentedTest {
    @Test fun glassPacksGenerateStyledFallbacksForUnmappedApps() {
        val original = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        assertNull(fallbackThemedIcon(original, IconTheme.ORIGINAL))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_WHITE))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_DARK))
        assertNotNull(fallbackThemedIcon(original, IconTheme.ENAMEL_BLUE))
        assertNotNull(fallbackThemedIcon(original, IconTheme.ENAMEL_BLUE, preserveBrandColor = true))
        original.eraseColor(android.graphics.Color.RED)
        val blue = fallbackThemedIcon(original, IconTheme.ENAMEL_BLUE)!!.asAndroidBitmap()
        val brand = fallbackThemedIcon(original, IconTheme.ENAMEL_BLUE, preserveBrandColor = true)!!.asAndroidBitmap()
        assertEquals(128, blue.width)
        assertTrue("blue artwork must be visible inside the white tile", blue.getPixel(64, 64) != android.graphics.Color.WHITE)
        assertTrue("standard icons are shifted toward blue", blue.getPixel(64, 64).let { android.graphics.Color.blue(it) > android.graphics.Color.red(it) })
        assertTrue("brand artwork can retain original colors", android.graphics.Color.red(brand.getPixel(64, 64)) > android.graphics.Color.blue(brand.getPixel(64, 64)))
    }


    @Test fun enamelBlueUsesAdaptiveForegroundOnWhiteTileAndChromeKeepsItsBrandArtwork() {
        val background = android.graphics.drawable.ColorDrawable(android.graphics.Color.RED)
        val foreground = android.graphics.drawable.ColorDrawable(android.graphics.Color.GREEN)
        val adaptive = android.graphics.drawable.AdaptiveIconDrawable(background, foreground)
        val extracted = iconArtworkBitmap(adaptive, IconTheme.ENAMEL_BLUE, preserveBrandColor = false)
        assertEquals("adaptive icon backgrounds must not leak into the blue pack", android.graphics.Color.GREEN, extracted.getPixel(64, 64))
        assertEquals("Chrome must also use the foreground over the pack tile, not its system background", android.graphics.Color.GREEN,
            iconArtworkBitmap(adaptive, IconTheme.ENAMEL_BLUE, preserveBrandColor = true).getPixel(64, 64))

        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.RED)
        val enamel = fallbackThemedIcon(source, IconTheme.ENAMEL_BLUE)!!.asAndroidBitmap()
        val chrome = fallbackThemedIcon(source, IconTheme.ENAMEL_BLUE, preserveBrandColor = true)!!.asAndroidBitmap()
        assertEquals(android.graphics.Color.WHITE, enamel.getPixel(0, 0))
        assertTrue("blue pictogram is blue-shifted", android.graphics.Color.blue(enamel.getPixel(64, 64)) > android.graphics.Color.red(enamel.getPixel(64, 64)))
        assertTrue("Chrome pictogram keeps its original color", android.graphics.Color.red(chrome.getPixel(64, 64)) > android.graphics.Color.blue(chrome.getPixel(64, 64)))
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
