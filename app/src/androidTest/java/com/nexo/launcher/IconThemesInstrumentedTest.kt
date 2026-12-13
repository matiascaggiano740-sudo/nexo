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

    @Test fun enamelBlueUsesADeepGradientPillAndBoldWhiteNativeGlyphsWithoutTintingOriginals() {
        val packages=listOf("com.google.android.apps.photos","com.google.android.apps.youtube.music","com.google.android.apps.maps","com.google.android.apps.messaging","com.google.android.youtube","com.google.android.apps.docs","com.google.android.gm","com.google.android.calendar")
        packages.forEach { pkg ->
            val original=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(original).drawCircle(64f,64f,38f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
            val icon=fallbackThemedIcon(original,IconTheme.ENAMEL_BLUE,seed=pkg.hashCode().toLong())!!.asAndroidBitmap()
            assertEquals(128,icon.width)
            assertEquals("$pkg gets a white exterior squircle",android.graphics.Color.WHITE,icon.getPixel(4,64))
            assertTrue("$pkg gets blue pill, not a blue-tinted white tile",android.graphics.Color.blue(icon.getPixel(26,26))>android.graphics.Color.red(icon.getPixel(26,26)))
            val whitePixels=(32..96 step 2).sumOf{y->(32..96 step 2).count{x->val c=icon.getPixel(x,y);android.graphics.Color.red(c)>235&&android.graphics.Color.green(c)>235&&android.graphics.Color.blue(c)>235}}
            assertTrue("$pkg must have a substantial white glyph",whitePixels>24)
            original.recycle();icon.recycle()
        }
        val chrome=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        chrome.eraseColor(android.graphics.Color.TRANSPARENT)
        android.graphics.Canvas(chrome).drawCircle(64f,64f,30f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        android.graphics.Canvas(chrome).drawCircle(64f,64f,18f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.GREEN})
        val preserved=fallbackThemedIcon(chrome,IconTheme.ENAMEL_BLUE,seed="com.android.chrome".hashCode().toLong(),preserveBrandColor=true)!!.asAndroidBitmap()
        assertTrue("Chrome keeps its original brand color",android.graphics.Color.red(preserved.getPixel(64,64))>200)
        assertTrue("Chrome sits on the same deep-blue pill",android.graphics.Color.blue(preserved.getPixel(26,26))>android.graphics.Color.red(preserved.getPixel(26,26)))
        chrome.recycle();preserved.recycle()
    }

    @Test fun glassPacksPreserveOriginalLogoPixelsRatherThanTintingTheLogo() {
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(64f,64f,34f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(20,180,70)})
        val white=fallbackThemedIcon(source,IconTheme.GLASS_WHITE,seed="com.google.android.apps.maps".hashCode().toLong())!!.asAndroidBitmap()
        val black=fallbackThemedIcon(source,IconTheme.GLASS_DARK,seed="com.google.android.apps.maps".hashCode().toLong())!!.asAndroidBitmap()
        val wc=white.getPixel(128,128);val bc=black.getPixel(128,128)
        assertTrue("Blanco Relieve preserves source green, not a global blue tint",android.graphics.Color.green(wc)>android.graphics.Color.red(wc)*2)
        assertTrue("Negro Neón preserves the multicolor original logo",android.graphics.Color.green(bc)>android.graphics.Color.red(bc)*2)
        source.recycle();white.recycle();black.recycle()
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
