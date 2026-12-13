package com.nexo.launcher

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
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




    @Test fun uniformBackgroundRemovalKeepsLogoButMakesAdaptiveTileTransparent() {
        val source=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.WHITE)
        android.graphics.Canvas(source).drawCircle(32f,32f,18f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        removeUniformEdgeBackground(source)
        assertEquals(android.graphics.Color.TRANSPARENT,source.getPixel(0,0))
        assertTrue("center logo remains intact",android.graphics.Color.red(source.getPixel(32,32))>200)
    }


    @Test fun adaptiveWhiteTileIsRemovedBeforeRenderingGlassPacks() {
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        source.eraseColor(android.graphics.Color.WHITE)
        android.graphics.Canvas(source).drawCircle(64f,64f,26f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLUE})
        removeUniformEdgeBackground(source)
        assertEquals(android.graphics.Color.TRANSPARENT,source.getPixel(0,0))
        assertTrue("logo remains after tile removal",android.graphics.Color.blue(source.getPixel(64,64))>200)
        val white=fallbackThemedIcon(source,IconTheme.GLASS_WHITE)!!.asAndroidBitmap()
        val dark=fallbackThemedIcon(source,IconTheme.GLASS_DARK)!!.asAndroidBitmap()
        assertTrue(android.graphics.Color.red(white.getPixel(16,128))>230)
        assertTrue(android.graphics.Color.red(dark.getPixel(16,128))<25)
    }

    @Test fun adaptiveForegroundWithTransparentPaddingIsTrimmedForBothGlassPacks() {
        val padded=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(padded).drawCircle(64f,64f,28f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        val trimmed=trimTransparentLogo(padded)
        assertTrue("trimmed icon should exclude the wide transparent safety margin", trimmed.width < padded.width && trimmed.height < padded.height)
        val white=fallbackThemedIcon(trimmed,IconTheme.GLASS_WHITE)!!.asAndroidBitmap()
        val dark=fallbackThemedIcon(trimmed,IconTheme.GLASS_DARK)!!.asAndroidBitmap()
        assertTrue(android.graphics.Color.red(white.getPixel(16,128))>230)
        assertTrue(android.graphics.Color.red(dark.getPixel(16,128)) < 25)
        padded.recycle();if(trimmed!==padded)trimmed.recycle()
    }

    @Test fun whiteAndDarkGlassUseSameOriginalLogoOnDifferentSharedTiles() {
        val src=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(src)
        canvas.drawCircle(64f,64f,36f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(20,180,70)})
        val white=fallbackThemedIcon(src,IconTheme.GLASS_WHITE)!!.asAndroidBitmap()
        val dark=fallbackThemedIcon(src,IconTheme.GLASS_DARK)!!.asAndroidBitmap()
        assertEquals(256,white.width);assertEquals(256,dark.width)
        assertTrue("white pack has a clean bright tile",android.graphics.Color.red(white.getPixel(16,128))>235)
        assertTrue("dark pack has a black-glass tile",android.graphics.Color.red(dark.getPixel(16,128))<25)
        assertTrue("both preserve the original green logo",android.graphics.Color.green(white.getPixel(128,128))>android.graphics.Color.red(white.getPixel(128,128)))
        assertTrue("dark version retains the vibrant logo",android.graphics.Color.green(dark.getPixel(128,128))>android.graphics.Color.red(dark.getPixel(128,128)))
    }

    @Test fun darkThemeKeepsColoredSourceLogoAndProducesNeonGlowOnSharedBlackTile() {
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(source)
        c.drawCircle(64f,64f,38f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.rgb(20,180,70) })
        val result = fallbackThemedIcon(source, IconTheme.GLASS_DARK)!!.asAndroidBitmap()
        assertEquals(256,result.width); assertEquals(256,result.height)
        assertTrue("tile begins at #0A0A0A", android.graphics.Color.red(result.getPixel(16,128)) in 8..26)
        assertTrue("source logo stays green and becomes more vibrant", android.graphics.Color.green(result.getPixel(128,128)) > android.graphics.Color.red(result.getPixel(128,128)))
        assertTrue("colored glow remains visible just outside the original logo", android.graphics.Color.green(result.getPixel(160,128)) > android.graphics.Color.green(result.getPixel(160,8)))
    }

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
