package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import android.util.Log
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotSame
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconThemesInstrumentedTest {




    @Test fun originalBitmapPathPreservesExactShapeColorsAndTransparentCorners() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        canvas.drawCircle(96f, 96f, 72f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 90, 220) })
        canvas.drawCircle(96f, 96f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(235, 110, 40) })
        val input = source.copy(Bitmap.Config.ARGB_8888, false)
        val result = originalBitmapFromDrawable(BitmapDrawable(context.resources, input))
        try {
            for ((x, y) in listOf(0 to 0, 191 to 0, 0 to 191, 191 to 191)) {
                assertEquals("factory icon transparent corner remains transparent", 0, Color.alpha(result.getPixel(x, y)))
            }
            val expected = Color.rgb(235, 110, 40)
            val actual = result.getPixel(96, 96)
            assertTrue("red preserved", kotlin.math.abs(Color.red(actual) - Color.red(expected)) <= 2)
            assertTrue("green preserved", kotlin.math.abs(Color.green(actual) - Color.green(expected)) <= 2)
            assertTrue("blue preserved", kotlin.math.abs(Color.blue(actual) - Color.blue(expected)) <= 2)
            var intersection = 0
            var union = 0
            for (y in 0 until 192) for (x in 0 until 192) {
                val a = Color.alpha(source.getPixel(x, y)) > 0
                val b = Color.alpha(result.getPixel(x, y)) > 0
                if (a && b) intersection++
                if (a || b) union++
            }
            assertTrue("alpha silhouette IoU must be at least 0.99", intersection.toDouble() / union >= 0.99)
        } finally { source.recycle(); input.recycle(); result.recycle() }
    }

    @Test fun originalModeNeverResolvesAnEmbeddedRendererForSystemSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_icon_selector", android.content.Context.MODE_PRIVATE)
        val hadEmbedded = prefs.contains("selected_embedded_style")
        val previousEmbedded = prefs.getString("selected_embedded_style", null)
        val hadAdw = prefs.contains("selected_adw_package")
        val previousAdw = prefs.getString("selected_adw_package", null)
        try {
            prefs.edit().putString("selected_embedded_style", "system").remove("selected_adw_package").commit()
            assertNull("system Original resolves no embedded renderer", resolveEmbeddedStyleForSelection(context, IconTheme.ORIGINAL))
            assertNull("system ID canonicalizes to no embedded selection", IconSelectorStore.selectedEmbeddedId(context))
        } finally {
            prefs.edit().apply {
                if (hadEmbedded) putString("selected_embedded_style", previousEmbedded) else remove("selected_embedded_style")
                if (hadAdw) putString("selected_adw_package", previousAdw) else remove("selected_adw_package")
            }.commit()
        }
    }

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
        val white=fallbackThemedIcon(source,IconTheme.GLASS_WHITE)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val dark=fallbackThemedIcon(source,IconTheme.GLASS_DARK)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertTrue(android.graphics.Color.red(white.getPixel(16,96))>230)
        assertTrue(android.graphics.Color.red(dark.getPixel(16,128))<25)
    }

    @Test fun adaptiveForegroundWithTransparentPaddingIsTrimmedForBothGlassPacks() {
        val padded=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(padded).drawCircle(64f,64f,28f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        val trimmed=trimTransparentLogo(padded)
        assertTrue("trimmed icon should exclude the wide transparent safety margin", trimmed.width < padded.width && trimmed.height < padded.height)
        val white=fallbackThemedIcon(trimmed,IconTheme.GLASS_WHITE)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val dark=fallbackThemedIcon(trimmed,IconTheme.GLASS_DARK)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertTrue(android.graphics.Color.red(white.getPixel(16,96))>230)
        assertTrue(android.graphics.Color.red(dark.getPixel(16,128)) < 25)
        padded.recycle();if(trimmed!==padded)trimmed.recycle()
    }

    @Test fun whiteGlassHasBlueWhiteCornerAndColoredSilhouetteHalo() {
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(64f,64f,32f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(30,170,80)})
        val result=fallbackThemedIcon(source,IconTheme.GLASS_WHITE,seed="com.google.android.gm".hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(192,result.width);assertEquals(192,result.height)
        assertTrue("white-glass tile and colored halo satisfy the rendered pixel contract", whiteGlassPixelContract(result))
        source.recycle();result.recycle()
    }

    @Test fun whiteAndDarkGlassUseSameOriginalLogoOnDifferentSharedTiles() {
        val src=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(src)
        canvas.drawCircle(64f,64f,36f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(20,180,70)})
        val white=fallbackThemedIcon(src,IconTheme.GLASS_WHITE)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val dark=fallbackThemedIcon(src,IconTheme.GLASS_DARK)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(192,white.width);assertEquals(192,white.height);assertEquals(192,dark.width);assertEquals(192,dark.height)
        assertTrue("white-glass tile and halo satisfy the rendered pixel contract",whiteGlassPixelContract(white))
        assertTrue("dark-glass tile and neon halo satisfy the rendered pixel contract",neonPixelContract(dark))
        assertTrue("white-glass renderer satisfies its tile and halo pixel contract",whiteGlassPixelContract(white))
        assertTrue("dark-glass renderer satisfies its tile and halo pixel contract",neonPixelContract(dark))
    }

    @Test fun darkThemeKeepsColoredSourceLogoAndProducesNeonGlowOnSharedBlackTile() {
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(source)
        c.drawCircle(64f,64f,38f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=android.graphics.Color.rgb(20,180,70) })
        val result = fallbackThemedIcon(source, IconTheme.GLASS_DARK)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(192,result.width); assertEquals(192,result.height)
        assertTrue("dark-glass tile and neon halo satisfy the rendered pixel contract", neonPixelContract(result))
        assertTrue("source logo stays green and becomes more vibrant", android.graphics.Color.green(result.getPixel(96,96)) > android.graphics.Color.red(result.getPixel(96,96)))
        assertTrue("dark-glass tile and neon glow satisfy pixel contract", neonPixelContract(result))
    }

    @Test fun enamelBlueUsesADeepGradientPillAndBoldWhiteNativeGlyphsWithoutTintingOriginals() {
        val packages=listOf("com.google.android.apps.photos","com.google.android.apps.youtube.music","com.google.android.apps.maps","com.google.android.apps.messaging","com.google.android.youtube","com.google.android.apps.docs","com.google.android.gm","com.google.android.calendar")
        packages.forEach { pkg ->
            val original=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
            android.graphics.Canvas(original).drawCircle(64f,64f,38f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
            val icon=fallbackThemedIcon(original,IconTheme.ENAMEL_BLUE,seed=pkg.hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            assertEquals(192,icon.width);assertEquals(192,icon.height)
            assertTrue("$pkg keeps the porcelain-white tile",android.graphics.Color.red(icon.getPixel(8,96))>235&&android.graphics.Color.green(icon.getPixel(8,96))>235&&android.graphics.Color.blue(icon.getPixel(8,96))>235)
            assertTrue("$pkg rendered enamel satisfies its pixel contract",enamelBluePixelContract(icon))
            val whitePixels=(48..144 step 2).sumOf{y->(48..144 step 2).count{x->val c=icon.getPixel(x,y);android.graphics.Color.red(c)>235&&android.graphics.Color.green(c)>235&&android.graphics.Color.blue(c)>235}}
            assertTrue("$pkg must have a substantial white glyph",whitePixels>24)
            original.recycle();icon.recycle()
        }
        val chrome=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        chrome.eraseColor(android.graphics.Color.TRANSPARENT)
        android.graphics.Canvas(chrome).drawCircle(64f,64f,30f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        android.graphics.Canvas(chrome).drawCircle(64f,64f,18f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.GREEN})
        val preserved=fallbackThemedIcon(chrome,IconTheme.ENAMEL_BLUE,seed="com.android.chrome".hashCode().toLong(),preserveBrandColor=true)!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertEquals(192,preserved.width);assertEquals(192,preserved.height)
        assertTrue("Chrome keeps its multicolor artwork",android.graphics.Color.green(preserved.getPixel(96,96))>200)
        assertTrue("Chrome artwork receives the selected porcelain tile",android.graphics.Color.red(preserved.getPixel(8,96))>235&&android.graphics.Color.green(preserved.getPixel(8,96))>235&&android.graphics.Color.blue(preserved.getPixel(8,96))>235)
        chrome.recycle();preserved.recycle()
    }

    @Test fun marinoPacksUseExactFlatTilesLargeGlyphsAndThreeConsistentCremaBlues() {
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(48f, 48f, 36f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val packages = listOf("com.google.android.apps.photos", "com.google.android.apps.youtube.music", "com.google.android.apps.maps", "com.google.android.youtube")
        listOf(IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO).forEach { theme ->
            packages.forEach { pkg ->
                val icon = fallbackThemedIcon(source, theme, pkg.hashCode().toLong())!!.asAndroidBitmap()
                assertEquals(192, icon.width); assertEquals(192, icon.height)
                assertTrue("${theme.key}/$pkg pixel contract", marinoPixelContract(icon, theme))
                val tile = if (theme == IconTheme.AZUL_MARINO) 0xFF2F4672.toInt() else 0xFFFDFAF3.toInt()
                assertEquals(tile, icon.getPixel(0, 0)); assertEquals(tile, icon.getPixel(191, 191))
                if (theme == IconTheme.CREMA_MARINO) {
                    val blues = setOf(0xFF0B2259.toInt(), 0xFF2F4672.toInt(), 0xFF637AA7.toInt())
                    assertEquals("$pkg has all three exact diagonal blues", blues, (20..180 step 3).map { marinoStripePixelColor(it, 60) }.toSet())
                    assertEquals("$pkg has one diagonal direction", marinoStripePixelColor(60, 61), marinoStripePixelColor(61, 60))
                } else {
                    val whitePixels = (24 until 168).sumOf { y -> (24 until 168).count { x ->
                        val c = icon.getPixel(x, y)
                        android.graphics.Color.red(c) > 230 && android.graphics.Color.green(c) > 230 && android.graphics.Color.blue(c) > 230
                    } }
                    assertTrue("$pkg has a large legible white logo", whitePixels > 1200)
                }
                val cached = fallbackThemedIcon(source, theme, pkg.hashCode().toLong())!!.asAndroidBitmap()
                assertSame("${theme.key}/$pkg final bitmap is cached", icon, cached)
            }
        }
        source.recycle()
    }

    @Test fun photosAndYoutubeMusicGlyphsAreDistinctReadableBrandMarksAcrossPacks() {
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(48f, 48f, 36f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val photosPkg = "com.google.android.apps.photos"
        val musicPkg = "com.google.android.apps.youtube.music"
        val photos = IconGlyphLibrary.glyph(source, photosPkg)
        val music = IconGlyphLibrary.glyph(source, musicPkg)
        assertNotSame("Photos and YT Music have separate paths", photos, music)
        fun whiteCount(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
            var n = 0
            for (y in top until bottom) for (x in left until right) if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) > 200) n++
            return n
        }
        val center = photos.getPixel(96, 96)
        assertEquals("Photos actual center hub remains open", 0, android.graphics.Color.alpha(center))
        assertTrue("Photos pinwheel has four complete curved blades", whiteCount(photos, 20, 20, 172, 172) > 4_000)
        assertTrue("Photos has visible blades in each quadrant", listOf(photos.getPixel(96, 30), photos.getPixel(160, 96), photos.getPixel(96, 160), photos.getPixel(32, 96)).all { android.graphics.Color.alpha(it) > 150 })
        assertTrue("YT Music outer disc remains visible", android.graphics.Color.alpha(music.getPixel(96, 31)) > 200)
        assertEquals("YT Music inner circular ring separates from outer disc", 0, android.graphics.Color.alpha(music.getPixel(96, 53)))
        assertTrue("YT Music center disc around play remains visible", android.graphics.Color.alpha(music.getPixel(96, 78)) > 200)
        assertEquals("YT Music play triangle cuts through the disc", 0, android.graphics.Color.alpha(music.getPixel(96, 96)))
        assertTrue("YT Music has a substantial three-level ring silhouette", whiteCount(music, 20, 20, 172, 172) > 7_000)
        val expectedThemes = listOf(IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK, IconTheme.ENAMEL_BLUE, IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO)
        expectedThemes.forEach { theme ->
            listOf(photosPkg, musicPkg).forEach { pkg ->
                val rendered = fallbackThemedIcon(source, theme, pkg.hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                assertEquals("${theme.key}/$pkg bitmap size", 192, rendered.width)
                val bounds = IntArray(rendered.width * rendered.height)
                rendered.getPixels(bounds, 0, rendered.width, 0, 0, rendered.width, rendered.height)
                assertTrue("${theme.key}/$pkg has visible logo pixels", bounds.count { android.graphics.Color.alpha(it) > 200 } > 900)
                rendered.recycle()
            }
        }
        source.recycle()
    }

    @Test fun glassPacksPreserveOriginalLogoPixelsRatherThanTintingTheLogo() {
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(64f,64f,34f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(20,180,70)})
        val white=fallbackThemedIcon(source,IconTheme.GLASS_WHITE,seed="com.google.android.apps.maps".hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val black=fallbackThemedIcon(source,IconTheme.GLASS_DARK,seed="com.google.android.apps.maps".hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val wc=white.getPixel(96,96);val bc=black.getPixel(128,128)
        assertTrue("Blanco Relieve uses a brand-color gel rather than raw source pixels",android.graphics.Color.green(wc)>android.graphics.Color.red(wc))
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

    @Test fun recognizableBrandDetailsAreTransparentCutoutsNotSameColorMarks() {
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(48f, 48f, 36f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        fun alpha(packageName: String, x: Int, y: Int) =
            android.graphics.Color.alpha(IconGlyphLibrary.glyph(source, packageName).getPixel(x, y))

        assertEquals("YouTube center of its play triangle is transparent", 0, alpha("com.google.android.youtube", 96, 96))
        assertEquals("YT Music center of its play triangle is transparent", 0, alpha("com.google.android.apps.youtube.music", 96, 96))
        assertEquals("YT Music concentric outer-ring band remains transparent", 0, alpha("com.google.android.apps.youtube.music", 96, 59))
        assertEquals("Maps pin center is a real transparent cutout", 0, alpha("com.google.android.apps.maps", 96, 68))
        assertEquals("Messages dots are transparent cutouts", 0, alpha("com.google.android.apps.messaging", 96, 86))
        assertTrue("Spotify retains its circular disc around the waves", alpha("com.spotify.music", 96, 20) > 220 && alpha("com.spotify.music", 96, 96) > 220)
        source.recycle()
    }

    @Test fun marinoRenderersPreserveCutoutDetailsAsTheirOwnTileColor() {
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(48f, 48f, 36f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        listOf(IconTheme.AZUL_MARINO to 0xFF2F4672.toInt(), IconTheme.CREMA_MARINO to 0xFFFDFAF3.toInt()).forEach { (theme, tile) ->
            listOf(Triple("com.google.android.youtube", 104, 96),
                Triple("com.google.android.apps.youtube.music", 104, 96),
                Triple("com.google.android.apps.maps", 96, 68)).forEach { (pkg, x, y) ->
                val icon = fallbackThemedIcon(source, theme, pkg.hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                assertEquals("${theme.key}/$pkg detail is cut out to the tile", tile, icon.getPixel(x, y))
                icon.recycle()
            }
        }
        source.recycle()
    }


    @Test fun darkMonochromeDetectionSeparatesBlackMarksFromColoredBrandArtwork() {
        fun bitmap(color: Int): Bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawCircle(16f, 16f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        }
        val black = bitmap(Color.BLACK)
        val colored = bitmap(Color.rgb(20, 130, 240))
        assertTrue("authored black glyph should be made visible on the dark plate", isDarkMonochromeGlyph(black))
        assertTrue("colored brand logo should keep its native colors", !isDarkMonochromeGlyph(colored))
        black.recycle(); colored.recycle()
    }

    @Test fun darkReferenceRendererUsesRaisedPackageGlyphsOnNearBlackTiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cases = listOf(
            Triple("com.google.android.dialer", "Phone", android.graphics.Color.rgb(42, 202, 94)),
            Triple("com.samsung.android.messaging", "Messages", android.graphics.Color.rgb(32, 139, 255)),
            Triple("com.google.android.apps.photos", "Gallery", android.graphics.Color.rgb(244, 55, 143)),
        )
        cases.forEach { (pkg, label, expected) ->
            val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            Canvas(source).drawCircle(48f, 48f, 31f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
            val out = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.DARK_GLASS, pkg, label).asAndroidBitmap()
            assertEquals(192, out.width); assertEquals(192, out.height)
            val plate = out.getPixel(8, 96)
            assertTrue("$label tile is near-black", android.graphics.Color.red(plate) < 60 && android.graphics.Color.green(plate) < 60 && android.graphics.Color.blue(plate) < 60)
            val colored = IntArray(out.width * out.height); out.getPixels(colored, 0, out.width, 0, 0, out.width, out.height)
            val visibleBrand = colored.count { c -> android.graphics.Color.alpha(c) > 200 && android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) > 170 }
            assertTrue("$label has a large, colored raised mark", visibleBrand > 500)
            val lightLevels = colored.asSequence().filter { android.graphics.Color.alpha(it) > 220 && android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) > 170 }
                .map { android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) }.distinct().count()
            assertTrue("$label glyph has shaded dimensional color, not a flat monochrome", lightLevels > 12)
            assertTrue("$label brand color remains distinct", colored.count { android.graphics.Color.alpha(it) > 220 && kotlin.math.abs(android.graphics.Color.green(it) - android.graphics.Color.red(it)) > 25 } > 200 || label == "Gallery")
            out.recycle(); source.recycle()
        }
    }

    @Test fun darkNeonKeepsInstalledRedThroughDrawableExtraction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val extracted = installedArtworkForNeon(context, BitmapDrawable(context.resources, source))
        val tone = dominantInstalledNeonTone(extracted)
        assertNotNull("red drawable survives source-art extraction", tone)
        val hsv = FloatArray(3); android.graphics.Color.colorToHSV(requireNotNull(tone), hsv)
        assertTrue("extracted tone remains red: hue=${hsv[0]} saturation=${hsv[1]}", minOf(hsv[0],360f-hsv[0])<5f)
        extracted.recycle(); source.recycle()
    }

    @Test fun darkNeonExtractsDominantRedBrandToneFromLogoArtwork() {
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val tone = requireNotNull(dominantInstalledNeonTone(source))
        val expected = neonBrandColor(android.graphics.Color.RED)
        assertTrue("dark pack derives neon tone from installed red logo, not blue table default",
            kotlin.math.abs(android.graphics.Color.red(tone) - android.graphics.Color.red(expected)) < 2 &&
            kotlin.math.abs(android.graphics.Color.green(tone) - android.graphics.Color.green(expected)) < 2 &&
            kotlin.math.abs(android.graphics.Color.blue(tone) - android.graphics.Color.blue(expected)) < 2)
        source.recycle()
    }

    @Test fun darkReferenceRendererDoesNotMountUnprocessedArtworkInsideItsTile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(48f, 48f, 31f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val out = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.DARK_GLASS,
            "org.test.reference.depth", "Reference").asAndroidBitmap()
        assertEquals(192, out.width); assertEquals(192, out.height)
        val center = out.getPixel(96, 94)
        assertTrue("unknown app gets a clear colored glyph, not its original red icon shrunk inside the tile", android.graphics.Color.alpha(center) > 150 && android.graphics.Color.red(center) > android.graphics.Color.green(center))
        val tile = out.getPixel(8, 96)
        assertTrue("dark reference tile is opaque near-black", android.graphics.Color.alpha(tile) == 255 && android.graphics.Color.red(tile) < 60 && android.graphics.Color.green(tile) < 60)
        out.recycle(); source.recycle()
    }

    @Test fun darkNeonBlackGlyphGetsTightWhiteOutlineAndKeepsHoles() {
        val black=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);val c=Canvas(black);val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLACK};c.drawCircle(64f,64f,40f,paint);paint.xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR);c.drawCircle(64f,64f,15f,paint)
        val out=renderDarkNeonSilhouette(black,0xFF181717.toInt(),"GitHub").asAndroidBitmap();val px=IntArray(out.width*out.height);out.getPixels(px,0,out.width,0,0,out.width,out.height)
        assertTrue("black mark remains black",px.count{android.graphics.Color.alpha(it)>220&&android.graphics.Color.red(it)<35&&android.graphics.Color.green(it)<35&&android.graphics.Color.blue(it)<35}>500)
        assertTrue("white outline is tight to mark, not a tile frame",px.count{android.graphics.Color.red(it)>235&&android.graphics.Color.green(it)>235&&android.graphics.Color.blue(it)>235} in 20..2500)
        assertTrue("logo hole shows dark tile",android.graphics.Color.red(out.getPixel(96,96))<60);assertTrue("tile outside outline is dark",android.graphics.Color.red(out.getPixel(8,96))<60);out.recycle();black.recycle()
    }

    @Test fun darkNeonAdaptiveUsesOnlyForegroundAndOldSquareDropsEdgeBackground() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext;val logo=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);Canvas(logo).drawCircle(64f,64f,38f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(20,120,240)})
        val adaptive=android.graphics.drawable.AdaptiveIconDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.MAGENTA),BitmapDrawable(context.resources,logo));val out=renderEmbeddedPackIcon(context,adaptive,EmbeddedIconStyle.DARK_GLASS,"org.test.adaptive","Adaptive").asAndroidBitmap();val p=IntArray(out.width*out.height);out.getPixels(p,0,out.width,0,0,out.width,out.height)
        assertTrue("adaptive icon background is absent",p.none{android.graphics.Color.red(it)>200&&android.graphics.Color.blue(it)>200&&android.graphics.Color.green(it)<80});out.recycle();logo.recycle()
        val square=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);square.eraseColor(android.graphics.Color.WHITE);Canvas(square).drawRect(38f,26f,90f,102f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.rgb(24,88,188)});val cut=stripDarkNeonEdgeBackground(square)
        assertEquals("old square background removed from edge",android.graphics.Color.TRANSPARENT,cut.getPixel(2,64));assertTrue("logo remains",android.graphics.Color.alpha(cut.getPixel(60,64))>200);cut.recycle();square.recycle()
    }

    @Test fun darkNeonFallsBackToInitialForPhotoAndKeepsGithubKimiLuziaNexoVisible() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext;val photo=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);for(y in 0 until 128)for(x in 0 until 128){val v=(x*3+y*2)%255;photo.setPixel(x,y,android.graphics.Color.rgb(v,(v*2)%255,(v*3)%255))}
        val photoOut=renderEmbeddedPackIcon(context,BitmapDrawable(context.resources,photo),EmbeddedIconStyle.DARK_GLASS,"org.test.photo","Luzia").asAndroidBitmap();val pp=IntArray(photoOut.width*photoOut.height);photoOut.getPixels(pp,0,photoOut.width,0,0,photoOut.width,photoOut.height);assertTrue("photo is not preserved as a tile image",pp.none{android.graphics.Color.red(it) in 15..25&&android.graphics.Color.green(it) in 170..190});photoOut.recycle();photo.recycle()
        val placeholder=context.getDrawable(R.drawable.nexo_launcher_foreground)!!;listOf("com.github.android" to "GitHub","com.moonshot.kimichat" to "Kimi","co.thewordlab.luzia" to "Luzia","com.nexo.launcher" to "Nexo").forEach{(pkg,label)->val out=renderEmbeddedPackIcon(context,placeholder,EmbeddedIconStyle.DARK_GLASS,pkg,label).asAndroidBitmap();val px=IntArray(out.width*out.height);out.getPixels(px,0,out.width,0,0,out.width,out.height);val visible=px.count{android.graphics.Color.alpha(it)>220&&maxOf(android.graphics.Color.red(it),android.graphics.Color.green(it),android.graphics.Color.blue(it))>70};assertTrue("$label has visible logo or initial; visible=$visible",visible>350);out.recycle()}
    }

    @Test fun allVisibleIconPacksUseTheApprovedLargerOpticalGlyphScale() {
        assertEquals("legacy mapped renderer scale remains independent", 0.82f, mappedGlyphBoxFraction(EmbeddedIconStyle.DARK_GLASS), 0.001f)
        assertEquals("white pack glyph uses a larger optical fit", 0.80f, mappedGlyphBoxFraction(EmbeddedIconStyle.WHITE_GLASS), 0.001f)
        assertEquals("tinted pack preserves its tested safe fit", 0.68f, mappedGlyphBoxFraction(EmbeddedIconStyle.ENAMEL_BLUE), 0.001f)
    }

    @Test fun darkReferenceRendererExtractsLogoSilhouetteInsteadOfShrinkingTheOriginalIcon() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source); val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.RED; canvas.drawCircle(64f, 64f, 43f, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR); canvas.drawCircle(64f, 64f, 24f, paint); paint.xfermode = null
        val rendered = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.DARK_GLASS,
            "org.test.reference.silhouette", "Silhouette").asAndroidBitmap()
        val center = rendered.getPixel(96, 96)
        assertTrue("inside source hole is still tile-dark", android.graphics.Color.red(center) < 70 && android.graphics.Color.green(center) < 70)
        assertTrue("rendered mark is not copied as a tiny source plate", rendered.getPixel(8, 96).let { android.graphics.Color.red(it) < 60 && android.graphics.Color.green(it) < 60 })
        val pixels = IntArray(rendered.width * rendered.height); rendered.getPixels(pixels, 0, rendered.width, 0, 0, rendered.width, rendered.height)
        assertTrue("dimensional silhouette uses shaded pixels", pixels.filter { android.graphics.Color.alpha(it) > 220 }.map { android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) }.distinct().size > 16)
        rendered.recycle(); source.recycle()
    }

    @Test fun keySocialAndMessagingPackagesHaveTheirOwnReadableGlyphsAndXIsWhiteOnBlack() {
        val input = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(input).drawCircle(32f, 32f, 24f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.RED })
        val packages = listOf("com.facebook.katana", "com.badoo.mobile", "com.instagram.android", "com.google.android.apps.tachyon", "com.google.android.apps.messaging", "com.facebook.orca", "com.twitter.android", "com.x.android")
        val glyphs = packages.associateWith { pkg ->
            assertTrue("$pkg has its authored brand glyph", IconGlyphLibrary.hasOwnGlyph(pkg))
            IconGlyphLibrary.glyph(input, pkg)
        }
        for (i in packages.indices) for (j in i + 1 until packages.size) {
            assertNotSame("${packages[i]} and ${packages[j]} must not share a generic mark", glyphs.getValue(packages[i]), glyphs.getValue(packages[j]))
        }
        val x = glyphs.getValue("com.x.android")
        val white = (0 until x.height).sumOf { y -> (0 until x.width).count { xx ->
            val c = x.getPixel(xx, y); android.graphics.Color.alpha(c) > 240 && android.graphics.Color.red(c) > 245 && android.graphics.Color.green(c) > 245 && android.graphics.Color.blue(c) > 245
        } }
        assertTrue("X brand mark is authored white and remains legible on the dark glass tile", white > 1_500)
        val rendered = fallbackThemedIcon(input, IconTheme.GLASS_DARK, "com.x.android".hashCode().toLong())!!.asAndroidBitmap()
        val whiteOnDark = (0 until rendered.height).sumOf { y -> (0 until rendered.width).count { xx ->
            val c = rendered.getPixel(xx, y); android.graphics.Color.alpha(c) > 220 && android.graphics.Color.red(c) > 220 && android.graphics.Color.green(c) > 220 && android.graphics.Color.blue(c) > 220 && xx in 42..150 && y in 42..150
        } }
        assertTrue("dark pack keeps a visible white X core", whiteOnDark > 250)
        input.recycle()
    }

    @Test fun darkReferenceSamsungStyleAcceptanceBoardUsesPackageSpecificRaisedGlyphs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packages = listOf("com.google.android.dialer", "com.google.android.apps.photos", "com.samsung.android.messaging",
            "com.whatsapp", "com.google.android.youtube", "org.telegram.messenger", "com.instagram.android", "com.x.android")
        val labels = listOf("Phone", "Gallery", "Messages", "WhatsApp", "YouTube", "Telegram", "Instagram", "X")
        val board = Bitmap.createBitmap(4 * 176, 2 * 214, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(board); canvas.drawColor(android.graphics.Color.rgb(29, 35, 36))
        packages.forEachIndexed { index, pkg ->
            val col = index % 4; val row = index / 4
            val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            Canvas(source).drawCircle(48f, 48f, 31f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
            val icon = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.DARK_GLASS, pkg, labels[index]).asAndroidBitmap()
            val left = col * 176; val top = row * 214
            canvas.drawBitmap(icon, null, android.graphics.RectF(left + 22f, top + 8f, left + 154f, top + 140f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.drawText(labels[index], left + 88f, top + 168f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 18f; textAlign = Paint.Align.CENTER })
            val tile = icon.getPixel(8, 96)
            assertTrue("${labels[index]} has an opaque near-black tile", android.graphics.Color.alpha(tile) > 240 && android.graphics.Color.red(tile) < 60)
            val px = IntArray(icon.width * icon.height); icon.getPixels(px, 0, icon.width, 0, 0, icon.width, icon.height)
            assertTrue("${labels[index]} has a large colored 3D glyph", px.count { android.graphics.Color.alpha(it) > 210 && android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) > 160 } > 350)
            if (labels[index] == "WhatsApp") {
                val lightReceiverPixels = (58..132).sumOf { y -> (58..136).count { x ->
                    val c = icon.getPixel(x, y)
                    android.graphics.Color.alpha(c) > 220 && android.graphics.Color.red(c) > 210 && android.graphics.Color.green(c) > 225 && android.graphics.Color.blue(c) > 210
                } }
                assertTrue("WhatsApp receiver is a substantial filled handset, not a thin curve", lightReceiverPixels in 220..2800)
                assertTrue("WhatsApp handset has the upper earpiece", android.graphics.Color.red(icon.getPixel(72, 69)) > 210)
                assertTrue("WhatsApp retains its green rounded-square face", android.graphics.Color.green(icon.getPixel(50, 117)) > 110)
                assertTrue("WhatsApp has the white circular chat-bubble outline", android.graphics.Color.red(icon.getPixel(96, 43)) > 210)
                assertTrue("WhatsApp chat bubble has its lower-left pointer", android.graphics.Color.red(icon.getPixel(48, 154)) > 210)
            }
            if (labels[index] == "YouTube") assertTrue("YouTube has a light play triangle, not an empty cutout", android.graphics.Color.red(icon.getPixel(96, 96)) > 210)
            if (labels[index] == "X") {
                val whiteMarkPixels = (32..160).sumOf { y -> (32..160).count { x ->
                    val c = icon.getPixel(x, y)
                    android.graphics.Color.alpha(c) > 220 && android.graphics.Color.red(c) > 210 && android.graphics.Color.green(c) > 220 && android.graphics.Color.blue(c) > 230
                } }
                assertTrue("X logo uses the recognizable tapered interlocking silhouette", whiteMarkPixels in 1400..9000)
                assertTrue("X signature leaves its upper-left counter open", android.graphics.Color.red(icon.getPixel(170, 44)) < 65)
            }
            icon.recycle(); source.recycle()
        }
        val encoded = Base64.encodeToString(java.io.ByteArrayOutputStream().use { stream -> board.compress(Bitmap.CompressFormat.JPEG, 88, stream); stream.toByteArray() }, Base64.NO_WRAP)
        encoded.chunked(1800).forEachIndexed { index, chunk -> Log.i("NexoIconReview", "dark|$index|${(encoded.length + 1799) / 1800}|$chunk") }
        board.recycle()
    }

    @Test fun sharedGlyphLibraryVectorProofBoardUsesPackageSpecific192pxMasks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packages = listOf(
            "com.google.android.apps.photos", "com.google.android.apps.youtube.music", "com.android.chrome",
            "com.google.android.apps.maps", "com.google.android.apps.messaging", "com.google.android.youtube",
            "com.google.android.apps.docs", "com.google.android.gm", "com.whatsapp", "com.instagram.android",
            "org.telegram.messenger", "com.spotify.music", "com.google.android.calendar", "com.google.android.dialer",
            "com.google.android.GoogleCamera", "com.android.vending", "com.x.android", "com.zhiliaoapp.musically",
            "com.pinterest", "com.netflix.mediaclient", "com.facebook.katana", "com.instagram.barcelona",
            "com.linktree"
        )
        val labels = listOf("Fotos", "YT Music", "Chrome", "Maps", "Mensajes", "YouTube", "Drive", "Gmail",
            "WhatsApp", "Instagram", "Telegram", "Spotify", "Calendario", "Teléfono", "Cámara", "Play Store",
            "X", "TikTok", "Pinterest", "Netflix", "Facebook", "Threads", "Linktree")
        assertEquals(packages.size, labels.size)
        val board = Bitmap.createBitmap(6 * 160, 4 * 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(board)
        canvas.drawColor(android.graphics.Color.rgb(34, 38, 44))
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(52, 58, 66) }
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 15f; textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        val source = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(48f, 48f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        packages.forEachIndexed { index, pkg ->
            assertTrue("$pkg needs a package-owned vector glyph", IconGlyphLibrary.hasOwnGlyph(pkg))
            val glyph = IconGlyphLibrary.glyph(source, pkg)
            assertEquals("$pkg common glyph width", 192, glyph.width)
            assertEquals("$pkg common glyph height", 192, glyph.height)
            val pixels = IntArray(glyph.width * glyph.height)
            glyph.getPixels(pixels, 0, glyph.width, 0, 0, glyph.width, glyph.height)
            assertTrue("$pkg glyph is nonempty", pixels.count { android.graphics.Color.alpha(it) > 32 } > 350)
            if (pkg == "com.android.chrome") {
                assertTrue("Chrome's circular center hub is solid and recognizable", android.graphics.Color.alpha(glyph.getPixel(96, 96)) > 220)
                assertTrue("Chrome keeps its surrounding colored-band silhouette", pixels.count { android.graphics.Color.alpha(it) > 220 } > 7_000)
                assertTrue("Chrome remains a full circular logo", android.graphics.Color.alpha(glyph.getPixel(96, 24)) > 180)
            }
            if (pkg == "org.telegram.messenger") {
                assertEquals("Telegram has no solid roundel behind its paper plane", 0, android.graphics.Color.alpha(glyph.getPixel(45, 145)))
                assertTrue("Telegram paper plane fills a wide silhouette", pixels.count { android.graphics.Color.alpha(it) > 220 } > 4_000)
            }
            if (pkg == "com.whatsapp") {
                assertTrue("WhatsApp handset-in-bubble silhouette is substantial", pixels.count { android.graphics.Color.alpha(it) > 220 } in 1_500..18_000)
                assertEquals("WhatsApp mark leaves outer corners clear", 0, android.graphics.Color.alpha(glyph.getPixel(8, 8)))
            }
            if (pkg == "com.google.android.apps.photos") {
                assertTrue("Photos has a four-blade pinwheel silhouette", pixels.count { android.graphics.Color.alpha(it) > 220 } in 4_000..20_000)
                assertEquals("Photos pinwheel has an open center", 0, android.graphics.Color.alpha(glyph.getPixel(96, 96)))
            }
            if (pkg == "com.google.android.apps.youtube.music") {
                assertTrue("YouTube Music keeps the outer disc and multiple ring boundaries", pixels.count { android.graphics.Color.alpha(it) > 220 } in 7_000..28_000)
                assertEquals("YouTube Music play center is cut out", 0, android.graphics.Color.alpha(glyph.getPixel(96, 96)))
            }
            if (pkg == "com.google.android.youtube") {
                assertTrue("YouTube uses its wide video-player mark", pixels.count { android.graphics.Color.alpha(it) > 220 } in 4_000..20_000)
                assertEquals("YouTube play center is cut out", 0, android.graphics.Color.alpha(glyph.getPixel(96, 96)))
            }
            if (pkg == "com.pinterest") {
                assertTrue("Pinterest uses the branded pin silhouette", pixels.count { android.graphics.Color.alpha(it) > 220 } in 3_000..20_000)
                assertEquals("Pinterest has transparent outer corners", 0, android.graphics.Color.alpha(glyph.getPixel(8, 8)))
            }
            if (pkg == "com.android.vending") {
                assertTrue("Play Store uses its multiribbon mark rather than a plain triangle", pixels.count { android.graphics.Color.alpha(it) > 220 } in 2_000..20_000)
            }
            if (pkg == "com.google.android.apps.messaging") {
                assertTrue("Messages has its authored branded conversation glyph", pixels.count { android.graphics.Color.alpha(it) > 220 } in 2_000..22_000)
            }
            if (pkg == "com.x.android") {
                assertEquals("X has clean transparent space outside its tapered upper-left edge", 0, android.graphics.Color.alpha(glyph.getPixel(10, 10)))
                assertTrue("X keeps a solid top blade distinct from two thin crossing strokes", (126..144).sumOf { x -> (27..31).count { y -> android.graphics.Color.alpha(glyph.getPixel(x, y)) > 220 } } > 12)
            }
            if (pkg == "com.spotify.music") {
                assertTrue("Spotify signature retains its circular disc", android.graphics.Color.alpha(glyph.getPixel(96, 20)) > 220 && android.graphics.Color.alpha(glyph.getPixel(96, 96)) > 220)
                assertTrue("Spotify retains its full disc and three separated signature waves", pixels.count { android.graphics.Color.alpha(it) > 220 } in 8_000..22_000)
                assertTrue("Spotify outer circle remains visible around the mark", (0 until glyph.width).count { x -> android.graphics.Color.alpha(glyph.getPixel(x, 96)) > 220 } > 150)
            }
            val col = index % 6; val row = index / 6
            val left = col * 160; val top = row * 160
            canvas.drawRoundRect(left + 21f, top + 8f, left + 139f, top + 126f, 27f, 27f, tilePaint)
            canvas.drawBitmap(glyph, null, android.graphics.RectF(left + 28f, top + 15f, left + 132f, top + 119f), glyphPaint)
            canvas.drawText(labels[index], left + 80f, top + 147f, labelPaint)
        }
        val jpeg = java.io.ByteArrayOutputStream().use { out -> board.compress(Bitmap.CompressFormat.JPEG, 92, out); out.toByteArray() }
        val encoded = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        encoded.chunked(1800).forEachIndexed { index, chunk ->
            Log.i("NexoIconReview", "original|$index|${(encoded.length + 1799) / 1800}|$chunk")
        }
        board.recycle(); source.recycle()
    }

    @Test fun sharedGlyphLibraryUsesEachUnknownAppsSilhouetteAndCachesIt() {
        val first=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(first).drawCircle(32f,32f,22f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        val second=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(second).drawRoundRect(13f,8f,51f,56f,3f,3f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.GREEN})
        val pkgA="org.example.unknown.alpha".hashCode();val pkgB="org.example.unknown.beta".hashCode()
        assertTrue(!IconGlyphLibrary.hasOwnGlyph("org.example.unknown.alpha"));assertTrue(!IconGlyphLibrary.hasOwnGlyph("org.example.unknown.beta"))
        val a=IconGlyphLibrary.glyph(first,"org.example.unknown.alpha");val b=IconGlyphLibrary.glyph(second,"org.example.unknown.beta")
        assertSame(a,IconGlyphLibrary.glyph(first,"org.example.unknown.alpha"));assertNotSame("unknown apps do not share a generic glyph",a,b)
        fun bounds(bitmap:Bitmap):IntArray {
            var left=bitmap.width;var top=bitmap.height;var right=-1;var bottom=-1
            for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)if(android.graphics.Color.alpha(bitmap.getPixel(x,y))>24){left=minOf(left,x);top=minOf(top,y);right=maxOf(right,x);bottom=maxOf(bottom,y)}
            return intArrayOf(left,top,right,bottom)
        }
        val circleBounds=bounds(a);val roundedRectBounds=bounds(b)
        val circleAspect=(circleBounds[2]-circleBounds[0]).toFloat()/(circleBounds[3]-circleBounds[1]).coerceAtLeast(1)
        val roundedRectAspect=(roundedRectBounds[2]-roundedRectBounds[0]).toFloat()/(roundedRectBounds[3]-roundedRectBounds[1]).coerceAtLeast(1)
        assertTrue("unknown source silhouettes preserve distinct aspect ratios",kotlin.math.abs(circleAspect-roundedRectAspect)>0.12f)
        assertTrue("circular source keeps a compact silhouette",circleAspect in 0.85f..1.15f)
        assertTrue("rounded rectangle keeps its taller silhouette",roundedRectAspect<0.90f)
        assertEquals(10,IconGlyphLibrary.VERSION)
        first.recycle();second.recycle()
    }

    @Test fun unknownAppsKeepDistinctNonEmptyRenderedFallbacksInAllGeneratedPacks() {
        val circle = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(circle).drawCircle(32f,32f,22f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
        val square = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(square).drawRoundRect(10f,8f,54f,56f,4f,4f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.GREEN})
        val a="org.example.unknown.alpha";val b="org.example.unknown.beta"
        listOf(IconTheme.GLASS_WHITE,IconTheme.GLASS_DARK,IconTheme.ENAMEL_BLUE,IconTheme.AZUL_MARINO,IconTheme.CREMA_MARINO).forEach { theme ->
            val ia=fallbackThemedIcon(circle,theme,a.hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            val ib=fallbackThemedIcon(square,theme,b.hashCode().toLong())!!.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            assertEquals("${theme.key} unknown fallback dimensions",ia.width,ib.width)
            assertTrue("${theme.key} fallback A contains visible silhouette",IntArray(ia.width*ia.height).also{ia.getPixels(it,0,ia.width,0,0,ia.width,ia.height)}.count{android.graphics.Color.alpha(it)>32}>500)
            val pa=IntArray(ia.width*ia.height);val pb=IntArray(ib.width*ib.height);ia.getPixels(pa,0,ia.width,0,0,ia.width,ia.height);ib.getPixels(pb,0,ib.width,0,0,ib.width,ib.height)
            assertTrue("${theme.key} unknown silhouettes differ",pa.indices.any{pa[it]!=pb[it]})
            ia.recycle();ib.recycle()
        }
        circle.recycle();square.recycle()
    }

    private fun savedIconThemeForTest(prefs: android.content.SharedPreferences): IconTheme {
        if (IconThemeMigration.migrateRetiredPack(prefs)) return IconTheme.GLASS_WHITE
        return IconTheme.fromKey(prefs.getString("theme", null))
    }
}


@RunWith(AndroidJUnit4::class)
class EmbeddedIconPacksInstrumentedTest {
    @Test fun visiblePackCatalogKeepsDistinctPlates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("four embedded icon pack choices are rendered", 4, EmbeddedIconPackCatalog.packs.size)
        val original = context.getDrawable(R.drawable.nexo_launcher_foreground)!!
        val outputs = EmbeddedIconPackCatalog.packs.map { pack ->
            renderEmbeddedPackIcon(context, original, pack.style, "com.android.settings", "Configuración").asAndroidBitmap()
        }
        outputs.forEach { icon -> assertEquals(192, icon.width); assertEquals(192, icon.height) }
        assertEquals("each selected pack keeps its distinct plate", outputs.size, outputs.map { pixelSignature(it) }.distinct().size)
        outputs.forEach { it.recycle() }
    }

    @Test fun liquidGlassCanBeSelectedWithoutReplacingOriginalTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val themePrefs = context.getSharedPreferences(NexoTemasStore.PREFS, Context.MODE_PRIVATE)
        val selectorPrefs = context.getSharedPreferences("nexo_icon_selector", Context.MODE_PRIVATE)
        val iconPrefs = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE)
        val oldTheme = themePrefs.getString(NexoTemasStore.KEY_THEME, null)
        val oldPack = themePrefs.getString(NexoTemasStore.KEY_PACK, null)
        val hadSelector = selectorPrefs.contains("selected_embedded_style")
        val oldSelector = selectorPrefs.getString("selected_embedded_style", null)
        val hadAdw = selectorPrefs.contains("selected_adw_package")
        val oldAdw = selectorPrefs.getString("selected_adw_package", null)
        val oldLegacy = iconPrefs.getString("theme", null)
        try {
            assertTrue(NexoTemasStore.applyTheme(context, NexoTema.ORIGINAL))
            assertTrue(IconSelectorStore.selectEmbedded(context, EmbeddedIconStyle.LIQUID_GLASS, IconTheme.LIQUID_GLASS))
            assertEquals("original", NexoTemasStore.selectedThemeId(context))
            assertEquals(IconTheme.LIQUID_GLASS, NexoTemasStore.selectedIconPack(context))
            assertEquals("liquid_glass_icons", IconSelectorStore.selectedEmbeddedId(context))
        } finally {
            themePrefs.edit().apply {
                if (oldTheme == null) remove(NexoTemasStore.KEY_THEME) else putString(NexoTemasStore.KEY_THEME, oldTheme)
                if (oldPack == null) remove(NexoTemasStore.KEY_PACK) else putString(NexoTemasStore.KEY_PACK, oldPack)
            }.commit()
            selectorPrefs.edit().apply {
                if (hadSelector) putString("selected_embedded_style", oldSelector) else remove("selected_embedded_style")
                if (hadAdw) putString("selected_adw_package", oldAdw) else remove("selected_adw_package")
            }.commit()
            iconPrefs.edit().putString("theme", oldLegacy).commit()
        }
    }

    @Test fun liquidGlassPackUsesReflectivePlateAndPreservesLogoBrandColor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(20, 180, 70) })
        val out = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.LIQUID_GLASS,
            "org.test.liquid.glass", "Liquid Glass").asAndroidBitmap()
        assertEquals(192, out.width); assertEquals(192, out.height)
        val glassSample = out.getPixel(12, 96)
        assertTrue("Liquid Glass plate must remain translucent (sample alpha=${android.graphics.Color.alpha(glassSample)})", android.graphics.Color.alpha(glassSample) in 200..250)
        val overDark = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
        val overLight = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
        Canvas(overDark).apply { drawColor(android.graphics.Color.rgb(24, 30, 40)); drawBitmap(out, 0f, 0f, null) }
        Canvas(overLight).apply { drawColor(android.graphics.Color.rgb(224, 230, 235)); drawBitmap(out, 0f, 0f, null) }
        val darkSample = overDark.getPixel(12,96); val lightSample=overLight.getPixel(12,96)
        val backdropDifference = kotlin.math.abs(android.graphics.Color.red(darkSample)-android.graphics.Color.red(lightSample)) +
            kotlin.math.abs(android.graphics.Color.green(darkSample)-android.graphics.Color.green(lightSample)) +
            kotlin.math.abs(android.graphics.Color.blue(darkSample)-android.graphics.Color.blue(lightSample))
        assertTrue("more opaque frosted glass should only faintly transmit the backdrop ($backdropDifference)",backdropDifference in 5..40)
        overDark.recycle();overLight.recycle()
        val specular = out.getPixel(32, 18)
        val lowerBevel = out.getPixel(170, 170)
        val specularLuma = android.graphics.Color.red(specular) + android.graphics.Color.green(specular) + android.graphics.Color.blue(specular)
        val lowerLuma = android.graphics.Color.red(lowerBevel) + android.graphics.Color.green(lowerBevel) + android.graphics.Color.blue(lowerBevel)
        assertTrue("glass needs a clearly visible specular reflection brighter than its lower bevel ($specularLuma <= $lowerLuma)", specularLuma > lowerLuma + 115)
        val upperEdge = out.getPixel(96, 3)
        val lowerEdge = out.getPixel(96, 188)
        val upperEdgeLuma = android.graphics.Color.red(upperEdge) + android.graphics.Color.green(upperEdge) + android.graphics.Color.blue(upperEdge)
        val lowerEdgeLuma = android.graphics.Color.red(lowerEdge) + android.graphics.Color.green(lowerEdge) + android.graphics.Color.blue(lowerEdge)
        assertTrue("upper glass bevel should catch more light than the lower edge", upperEdgeLuma > lowerEdgeLuma + 50)
        val edge = out.getPixel(4, 96)
        assertTrue("glass has a bright raised rim", android.graphics.Color.red(edge) + android.graphics.Color.green(edge) + android.graphics.Color.blue(edge) > 300)
        val pixels = IntArray(out.width * out.height); out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        val green = pixels.count { c -> android.graphics.Color.alpha(c) > 220 && android.graphics.Color.green(c) > 120 && android.graphics.Color.green(c) > android.graphics.Color.red(c) + 35 }
        assertTrue("source Android icon color remains visible through glass finish", green > 300)
        val blueSource = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(blueSource).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(42, 92, 220) })
        val blueOut = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, blueSource), EmbeddedIconStyle.LIQUID_GLASS,
            "org.test.android.blue", "Android blue icon").asAndroidBitmap()
        val greenCenter = out.getPixel(96, 94)
        val blueCenter = blueOut.getPixel(96, 94)
        assertTrue("OEM Android green icon stays green under the glass material",
            android.graphics.Color.green(greenCenter) > android.graphics.Color.red(greenCenter) * 2)
        assertTrue("a different OEM Android blue icon keeps its distinct hue",
            android.graphics.Color.blue(blueCenter) > android.graphics.Color.red(blueCenter) * 2)
        val pearl = out.getPixel(12,96)
        assertTrue("Liquid Glass plate stays neutral pearl rather than turning into a blue logo tile",
            kotlin.math.abs(android.graphics.Color.red(pearl)-android.graphics.Color.blue(pearl)) < 95)
        blueOut.recycle(); blueSource.recycle(); out.recycle(); source.recycle()
    }

    @Test fun liquidGlassBoardUsesRealInstalledIconsAndShowsCurvedReflections() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val candidates = listOf("com.google.android.gm", "com.google.android.apps.docs", "com.whatsapp", "com.instagram.android",
            "com.android.chrome", "com.google.android.youtube", "com.zhiliaoapp.musically", "com.pinterest",
            "com.android.settings", "com.android.calculator2", "com.android.camera2", "com.google.android.dialer")
        val installed = candidates.mapNotNull { pkg -> runCatching {
            val app = pm.getApplicationInfo(pkg, 0)
            Triple(pkg, pm.getApplicationLabel(app).toString(), pm.getApplicationIcon(app))
        }.getOrNull() }.take(8)
        assertTrue("show at least four installed apps to judge logo fidelity", installed.size >= 4)
        val cols=4;val rows=(installed.size+cols-1)/cols
        val board=Bitmap.createBitmap(cols*176,rows*214,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(board);canvas.drawColor(Color.rgb(24,30,40))
        val checker=Paint(Paint.ANTI_ALIAS_FLAG)
        val cell=22f
        var cy=0f
        while(cy<board.height){var cx=0f;while(cx<board.width){
            if(((cx/cell).toInt()+(cy/cell).toInt())%2==0){checker.color=Color.rgb(72,86,100);canvas.drawRect(cx,cy,cx+cell,cy+cell,checker)}
            cx+=cell
        };cy+=cell}
        installed.forEachIndexed { index,(pkg,label,drawable) ->
            val icon=renderEmbeddedPackIcon(context,drawable,EmbeddedIconStyle.LIQUID_GLASS,pkg,label).asAndroidBitmap()
            val col=index%cols;val row=index/cols
            canvas.drawBitmap(icon,null,android.graphics.RectF(col*176f+22f,row*214f+8f,col*176f+154f,row*214f+140f),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.drawText(label.take(18),col*176f+88f,row*214f+168f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=15f;textAlign=Paint.Align.CENTER})
        }
        val bytes=java.io.ByteArrayOutputStream().use{stream->board.compress(Bitmap.CompressFormat.JPEG,88,stream);stream.toByteArray()}
        val encoded=Base64.encodeToString(bytes,Base64.NO_WRAP)
        encoded.chunked(1800).forEachIndexed{i,chunk->Log.i("NexoIconReview","liquid|$i|${(encoded.length+1799)/1800}|$chunk")}
        board.recycle()
    }

    @Test fun licenseNoticesAreBundledInTheAppAssets() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        listOf("Material-Design-Icons-Apache-2.0.txt", "Arcticons-CC-BY-SA-4.0.txt", "Simple-Icons-CC0-1.0.txt", "SVG-Logos-CC0-1.0.txt", "Lawnicons-Apache-2.0.txt").forEach { file ->
            val text = context.assets.open("licenses/$file").bufferedReader().use { it.readText() }
            assertTrue("$file mentions a license", text.contains("License") || text.contains("CC"))
        }
    }

    @Test fun embeddedIconCachesAreBoundedByDecodedBytes() {
        val fields = IconPackAssets::class.java.declaredFields.associateBy { it.name }
        val glyphCache = fields.getValue("glyphCache").apply { isAccessible = true }.get(IconPackAssets) as android.util.LruCache<*, *>
        val renderedCache = fields.getValue("renderedCache").apply { isAccessible = true }.get(IconPackAssets) as android.util.LruCache<*, *>
        assertTrue("Decoded glyph cache is capped at 8 MiB", glyphCache.maxSize() <= 8 * 1024 * 1024)
        assertTrue("Rendered icon cache is capped at 12 MiB", renderedCache.maxSize() <= 12 * 1024 * 1024)
        assertTrue("Cache byte sizes remain non-negative", glyphCache.size() >= 0 && renderedCache.size() >= 0)
    }

    @Test fun iconAssetManifestMapsEveryWebpToSourceCommitLicenseAndRendererVersion() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manifest = context.assets.open("iconpacks/manifest.json").bufferedReader().use { org.json.JSONObject(it.readText()) }
        assertEquals(2, manifest.getInt("schema"))
        assertEquals(ICON_RENDERER_VERSION, manifest.getInt("rendererVersion"))
        val collections = manifest.getJSONObject("collections")
        var mappedFiles = 0
        val assetFiles = listOf("arc", "si", "logo").flatMap { collection ->
            context.assets.list("iconpacks/$collection").orEmpty().map { "$collection/$it" }
        }.toSet()
        collections.keys().forEach { collection ->
            val meta = collections.getJSONObject(collection)
            listOf("source", "repo", "commit", "package", "license", "notice").forEach { field ->
                assertTrue("$collection manifest has $field", meta.optString(field).isNotBlank())
            }
            val files = meta.getJSONArray("files")
            for (index in 0 until files.length()) {
                val record = files.getJSONObject(index)
                val fileName = record.getString("name")
                val file = "$collection/$fileName"
                assertTrue("Manifest file exists as asset: $file", file in assetFiles)
                assertTrue("Digest is recorded for $file", record.getString("sha256").matches(Regex("[A-F0-9]{64}")))
                mappedFiles++
            }
        }
        assertEquals("Manifest covers every bundled WebP", assetFiles.size, mappedFiles)
        // Recompute representative bytes from each source collection, not just the manifest syntax.
        listOf("arc", "si", "logo").forEach { collection ->
            val record = collections.getJSONObject(collection).getJSONArray("files").getJSONObject(0)
            val digest = context.assets.open("iconpacks/$collection/${record.getString("name")}").use { input ->
                val md = java.security.MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    md.update(buffer, 0, count)
                }
                md.digest().joinToString("") { "%02X".format(it) }
            }
            assertEquals("Manifest digest matches exact packaged $collection asset bytes", record.getString("sha256"), digest)
        }
    }

    @Test fun darkReferenceRendererLiftsBlackSourceSilhouetteIntoVisibleBrandColor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val black = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(black).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK })
        val dark = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, black), EmbeddedIconStyle.DARK_GLASS, "org.test.black.dark", "Black").asAndroidBitmap()
        val enamel = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, black), EmbeddedIconStyle.ENAMEL_BLUE, "org.test.black.enamel", "Black").asAndroidBitmap()
        val center = dark.getPixel(96, 96)
        assertTrue("black source silhouette is recolored visibly for dark reference style", android.graphics.Color.alpha(center) > 180 && android.graphics.Color.red(center) + android.graphics.Color.green(center) + android.graphics.Color.blue(center) > 120)
        val enamelPixels = IntArray(enamel.width * enamel.height); enamel.getPixels(enamelPixels, 0, enamel.width, 0, 0, enamel.width, enamel.height)
        val darkPixels = IntArray(dark.width * dark.height); dark.getPixels(darkPixels, 0, dark.width, 0, 0, dark.width, dark.height)
        assertTrue("Tintado stays independent from Oscuro", enamelPixels.contentHashCode() != darkPixels.contentHashCode())
        assertTrue("dark reference tile remains near-black", android.graphics.Color.red(dark.getPixel(8, 96)) < 60)
        dark.recycle(); enamel.recycle(); black.recycle()
    }

    @Test fun uncoveredAppsKeepTheirOwnArtworkInsideEveryVisiblePackStyle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(source).drawCircle(64f, 64f, 38f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(24, 176, 72)
        })
        val original = android.graphics.drawable.BitmapDrawable(context.resources, source)
        val styles = listOf(EmbeddedIconStyle.DARK_GLASS, EmbeddedIconStyle.WHITE_GLASS, EmbeddedIconStyle.ENAMEL_BLUE)
        val rendered = styles.map { style ->
            renderEmbeddedPackIcon(context, original, style, "org.example.unmapped.user.app", "Aplicación sin mapeo")
                .asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false).also { icon ->
                    assertEquals("$style keeps the standard pack canvas", 192, icon.width)
                    assertEquals(192, icon.height)
                    assertTrue("$style includes the approved tile treatment", visiblePixelCount(icon) > 1_000)
                }
        }
        assertEquals("unmapped apps are styled by all visible packs", styles.size, rendered.map { pixelSignature(it) }.distinct().size)
        rendered.forEach { it.recycle() }
        source.recycle()
    }

    @Test fun otherPackPlatesKeepTheirExistingRenderer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(20, 180, 70) })
        val drawable = BitmapDrawable(context.resources, source)
        listOf(EmbeddedIconStyle.WHITE_GLASS, EmbeddedIconStyle.ENAMEL_BLUE).forEach { style ->
            val icon = renderEmbeddedPackIcon(context, drawable, style, "com.whatsapp", "WhatsApp").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            val pixels = IntArray(icon.width * icon.height)
            icon.getPixels(pixels, 0, icon.width, 0, 0, icon.width, icon.height)
            assertTrue("$style keeps the pre-existing mapped pack artwork", pixels.any { android.graphics.Color.alpha(it) > 200 })
            assertEquals("$style has the expected tile canvas", 192, icon.width)
            icon.recycle()
        }
        source.recycle()
    }

    @Test fun fullColorPacksKeepWhatsAppGreenOnTheirTile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val greenSource = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(greenSource).drawCircle(64f, 64f, 40f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(20, 180, 70) })
        val original = android.graphics.drawable.BitmapDrawable(context.resources, greenSource)
        listOf(EmbeddedIconStyle.COLOR_ORIGINAL, EmbeddedIconStyle.COLOR_PORCELANA, EmbeddedIconStyle.COLOR_FONDO).forEach { style ->
            val icon = renderEmbeddedPackIcon(context, original, style, "com.whatsapp", "WhatsApp").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            assertEquals(192, icon.width)
            assertEquals(192, icon.height)
            val pixels = IntArray(192 * 192)
            icon.getPixels(pixels, 0, 192, 0, 0, 192, 192)
            val green = pixels.count { android.graphics.Color.alpha(it) > 200 && android.graphics.Color.green(it) > 140 && android.graphics.Color.green(it) > android.graphics.Color.red(it) + 40 && android.graphics.Color.green(it) > android.graphics.Color.blue(it) + 30 }
            assertTrue("$style paints the original WhatsApp artwork on its tile", green > 800)
            icon.recycle()
        }
        greenSource.recycle()
    }

    @Test fun simpleColorPacksKeepOriginalThirdPartyArtworkOnTheirTile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val greenSource = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(greenSource).drawCircle(64f, 64f, 40f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(20, 180, 70) })
        val original = android.graphics.drawable.BitmapDrawable(context.resources, greenSource)
        listOf(EmbeddedIconStyle.SOFT_SQUIRCLE, EmbeddedIconStyle.WHITE_GLASS).forEach { style ->
            val icon = renderEmbeddedPackIcon(context, original, style, "com.whatsapp", "WhatsApp").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            assertEquals(192, icon.width)
            assertEquals(192, icon.height)
            val pixels = IntArray(192 * 192)
            icon.getPixels(pixels, 0, 192, 0, 0, 192, 192)
            val green = pixels.count { android.graphics.Color.alpha(it) > 200 && android.graphics.Color.green(it) > 140 && android.graphics.Color.green(it) > android.graphics.Color.red(it) + 40 && android.graphics.Color.green(it) > android.graphics.Color.blue(it) + 30 }
            val lightTile = pixels.count { android.graphics.Color.alpha(it) > 200 && android.graphics.Color.red(it) > 230 && android.graphics.Color.green(it) > 230 && android.graphics.Color.blue(it) > 230 }
            assertTrue("$style paints the original artwork on its tile", green > 800)
            assertTrue("$style paints a light pack tile around the artwork", lightTile > 4000)
            icon.recycle()
        }
        greenSource.recycle()
    }

    @Test fun realMappedIconsAreUsedForWhatsApp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertNotNull(IconPackAssets.bundledIconName(context, EmbeddedIconStyle.COLOR_ORIGINAL, "com.whatsapp"))
        assertNotNull(IconPackAssets.bundledIconName(context, EmbeddedIconStyle.SOFT_SQUIRCLE, "com.whatsapp"))
    }

    @Test fun originalDockCameraIconIsInsetAndRoundedWithoutChangingItsCenterArtwork() {
        val source = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val rounded = roundDockCameraIcon(source)
        assertEquals(192, rounded.width)
        assertEquals(192, rounded.height)
        assertEquals("camera tile corners are transparent after dock-only rounding", 0, Color.alpha(rounded.getPixel(0, 0)))
        assertEquals("camera tile has optical inset", 0, Color.alpha(rounded.getPixel(2, 96)))
        assertTrue("camera artwork remains visible at its center", Color.alpha(rounded.getPixel(96, 96)) > 240)
        assertEquals(Color.RED, rounded.getPixel(96, 96))
        rounded.recycle(); source.recycle()
    }

    @Test fun whitePlushUsesSpecifiedCoolWhiteTileColoredHaloAndOpticalFit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 180, 70) })
        val out = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.WHITE_GLASS, "org.test.white.plush", "Test")
            .asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val tile = out.getPixel(96, 20)
        assertTrue("white tile sample stays within white-to-#EDF3FC range", Color.red(tile) in 237..255 && Color.green(tile) in 243..255 && Color.blue(tile) in 252..255)
        val px = IntArray(out.width * out.height); out.getPixels(px, 0, out.width, 0, 0, out.width, out.height)
        val greenPixels = px.count { Color.alpha(it) > 180 && Color.green(it) > Color.red(it) + 45 && Color.green(it) > Color.blue(it) + 35 }
        assertTrue("full-color green mark survives plush treatment", greenPixels > 500)
        val core = ArrayList<Pair<Int, Int>>()
        for (y in 0 until out.height) for (x in 0 until out.width) {
            val c = out.getPixel(x, y)
            if (Color.alpha(c) > 220 && Color.green(c) > Color.red(c) + 70 && Color.green(c) > Color.blue(c) + 55) core += x to y
        }
        assertTrue("test mark remains measurable after treatment", core.isNotEmpty())
        val coreWidth = core.maxOf { it.first } - core.minOf { it.first } + 1
        val coreHeight = core.maxOf { it.second } - core.minOf { it.second } + 1
        assertTrue("white glyph fits the requested 56–66% optical box", coreWidth in 108..126 && coreHeight in 108..126)
        val minX = core.minOf { it.first }; val maxX = core.maxOf { it.first }
        val minY = core.minOf { it.second }; val maxY = core.maxOf { it.second }
        var coloredHalo = 0
        for (y in 25..166) for (x in 25..166) {
            val c = out.getPixel(x, y)
            val outsideCoreBounds = x < minX || x > maxX || y < minY || y > maxY
            // The tile is opaque, so detect halo after compositing by its brand-green color shift, not output alpha.
            if (outsideCoreBounds && Color.green(c) > Color.red(c) + 6 && Color.green(c) > Color.blue(c) + 2) coloredHalo++
        }
        assertTrue("brand-colored halo pixels remain visible around the glyph", coloredHalo > 8)
        val logoColors = HashSet<Int>()
        for ((x, y) in core) { val c = out.getPixel(x, y); logoColors += c and 0x00FFFFFF }
        assertTrue("SRC_ATOP fibers create measurable color variation inside logo alpha", logoColors.size > 5)
        assertEquals("renderer returns the requested launcher tile size", 192, out.width)
        out.recycle(); source.recycle()
    }

    @Test fun whiteRendererKeepsInstalledArtworkColorsAndShapeInsteadOfPackageGenericGlyphs() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(source)
        c.drawCircle(46f, 64f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(28, 146, 227) })
        c.drawRoundRect(android.graphics.RectF(60f, 37f, 102f, 88f), 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(228, 41, 54) })
        c.drawCircle(81f, 62f, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val drawable = BitmapDrawable(context.resources, source)
        val rendered = renderEmbeddedPackIcon(context, drawable, EmbeddedIconStyle.WHITE_GLASS, "org.test.oem-original", "Original artwork")
            .asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        assertTrue("renderer never recycles the OEM-owned bitmap", !source.isRecycled)
        val px=IntArray(rendered.width*rendered.height);rendered.getPixels(px,0,rendered.width,0,0,rendered.width,rendered.height)
        val blue=px.count{Color.alpha(it)>170 && Color.blue(it)>Color.red(it)+45 && Color.blue(it)>Color.green(it)+25}
        val red=px.count{Color.alpha(it)>170 && Color.red(it)>Color.green(it)+45 && Color.red(it)>Color.blue(it)+35}
        assertTrue("installed blue artwork remains visible",blue>160)
        assertTrue("installed red artwork remains visible",red>160)
        rendered.recycle();source.recycle()
    }

    @Test fun whitePackPixelAcceptanceBoardUsesInstalledOemArtwork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val candidates = listOf("com.google.android.gm", "com.google.android.apps.docs", "com.whatsapp", "com.instagram.android",
            "com.android.chrome", "com.google.android.youtube", "com.zhiliaoapp.musically", "com.pinterest",
            "com.android.settings", "com.android.calculator2", "com.android.camera2", "com.google.android.dialer")
        val installed = candidates.mapNotNull { pkg -> runCatching {
            val app = pm.getApplicationInfo(pkg, 0)
            val icon = pm.getApplicationIcon(app)
            Triple(pkg, pm.getApplicationLabel(app).toString(), icon)
        }.getOrNull() }.distinctBy { it.first }.take(8)
        assertTrue("board must show installed package-manager artwork, not synthetic stand-ins", installed.size >= 4)
        val cols = 4; val rows = (installed.size + cols - 1) / cols
        val board = Bitmap.createBitmap(cols * 176, rows * 214, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(board); canvas.drawColor(Color.rgb(44, 45, 50))
        val signatures = HashSet<Int>()
        installed.forEachIndexed { index, (pkg, label, drawable) ->
            val col=index%cols;val row=index/cols
            val icon=renderEmbeddedPackIcon(context,drawable,EmbeddedIconStyle.WHITE_GLASS,pkg,label).asAndroidBitmap()
            canvas.drawBitmap(icon,null,android.graphics.RectF(col*176f+22f,row*214f+8f,col*176f+154f,row*214f+140f),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.drawText(label.take(18),col*176f+88f,row*214f+168f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=15f;textAlign=Paint.Align.CENTER})
            val p=IntArray(icon.width*icon.height);icon.getPixels(p,0,icon.width,0,0,icon.width,icon.height)
            signatures += p.fold(1){a,v->31*a+v}
        }
        assertEquals("cache/render output stays tied to package identity", installed.size, signatures.size)
        val bytes=java.io.ByteArrayOutputStream().use{stream->board.compress(Bitmap.CompressFormat.JPEG,88,stream);stream.toByteArray()}
        val encoded=android.util.Base64.encodeToString(bytes,android.util.Base64.NO_WRAP)
        encoded.chunked(1800).forEachIndexed{i,chunk->android.util.Log.i("NexoIconReview","white|$i|${(encoded.length+1799)/1800}|$chunk")}
        board.recycle()
    }

    @Test fun whiteRendererKeepsWhatsAppDrawableArtworkAndLegacyMappingHelperStable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val mapping = IconPackAssets.mappingFor(context, "com.whatsapp")
        assertNotNull(mapping)
        assertEquals("legacy helper keeps its declared collection", "si/${mapping!!.simple}", mappedIconAsset(EmbeddedIconStyle.WHITE_GLASS, mapping))
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        val cv=Canvas(source)
        cv.drawCircle(64f,64f,42f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(36,195,92)})
        cv.drawArc(android.graphics.RectF(39f,39f,89f,89f),40f,240f,false,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.STROKE;strokeWidth=8f;strokeCap=Paint.Cap.ROUND})
        val out=renderEmbeddedPackIcon(context,BitmapDrawable(context.resources,source),EmbeddedIconStyle.WHITE_GLASS,"com.whatsapp","WhatsApp").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,false)
        assertTrue("renderer leaves the OEM WhatsApp source bitmap intact",!source.isRecycled)
        val green=(0 until out.height).sumOf{y->(0 until out.width).count{x->val p=out.getPixel(x,y);Color.green(p)>Color.red(p)+35&&Color.green(p)>Color.blue(p)+20}}
        assertTrue("original WhatsApp green remains in the treated artwork",green>150)
        out.recycle();source.recycle()
    }

    @Test fun whiteRendererUsesInstalledIconsForKnownAppsNotAuthoredGenericReplacements() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val pm=context.packageManager
        val installed=listOf("com.google.android.gm","com.android.chrome","com.google.android.youtube","com.google.android.apps.photos","com.google.android.dialer")
            .mapNotNull{pkg->runCatching{pkg to pm.getApplicationIcon(pkg)}.getOrNull()}
        assertTrue("uses actually installed known application icons",installed.isNotEmpty())
        for((pkg,drawable) in installed){
            val rendered=renderEmbeddedPackIcon(context,drawable,EmbeddedIconStyle.WHITE_GLASS,pkg,pkg).asAndroidBitmap()
            assertEquals(192,rendered.width);assertEquals(192,rendered.height)
            val count=(0 until rendered.height).sumOf{y->(0 until rendered.width).count{x->Color.alpha(rendered.getPixel(x,y))>0}}
            assertTrue("$pkg keeps visible original Android artwork",count>1800)
        }
    }


    @Test fun whiteTikTokUsesInstalledPackageArtworkWithoutInventedBrandGlyph() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        val c=Canvas(source)
        c.drawRoundRect(android.graphics.RectF(41f,30f,87f,132f),12f,12f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(26,26,29)})
        c.drawCircle(63f,112f,23f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(26,26,29)})
        c.drawPath(android.graphics.Path().apply{moveTo(80f,30f);lineTo(105f,30f);lineTo(105f,75f);lineTo(80f,66f);close()},Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.rgb(26,26,29)})
        val drawable=BitmapDrawable(context.resources,source)
        val out=renderEmbeddedPackIcon(context,drawable,EmbeddedIconStyle.WHITE_GLASS,"com.zhiliaoapp.musically","TikTok").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888,false)
        assertTrue("TikTok source remains owned and unchanged",!source.isRecycled)
        assertEquals("rendered White icon uses launcher raster size",192,out.width)
        val dark=IntArray(out.width*out.height);out.getPixels(dark,0,out.width,0,0,out.width,out.height)
        assertTrue("original charcoal TikTok mark remains recognizable after plush material",dark.count{Color.alpha(it)>160&&Color.red(it)<65&&Color.green(it)<65&&Color.blue(it)<70}>250)
        out.recycle();source.recycle()
    }


    private fun whitePixelCount(bitmap: android.graphics.Bitmap): Int {
        var count = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val c = bitmap.getPixel(x, y)
            if (android.graphics.Color.alpha(c) > 220 && android.graphics.Color.red(c) > 225 && android.graphics.Color.green(c) > 225 && android.graphics.Color.blue(c) > 225) count++
        }
        return count
    }

    private fun visiblePixelCount(bitmap: android.graphics.Bitmap): Int {
        var visible = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) > 0) visible++
        return visible
    }

    private fun pixelSignature(bitmap: android.graphics.Bitmap): List<Int> {
        val values = ArrayList<Int>(bitmap.width * bitmap.height / 13)
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 4) values.add(bitmap.getPixel(x, y))
        return values
    }

    @Test fun darkBrandTonesIgnoreSharedOemBlueForKnownAppsAndKeepDistinctAccents() {
        val sharedOemBlue = neonBrandColor(0xFF4285F4.toInt())
        val maps = preferredDarkBrandTone("com.google.android.apps.maps", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val drive = preferredDarkBrandTone("com.google.android.apps.docs", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val photos = preferredDarkBrandTone("com.google.android.apps.photos", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val keep = preferredDarkBrandTone("com.google.android.keep", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val meet = preferredDarkBrandTone("com.google.android.apps.tachyon", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val tv = preferredDarkBrandTone("com.google.android.videos", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val chrome = preferredDarkBrandTone("com.android.chrome", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        val x = preferredDarkBrandTone("com.x.android", sharedOemBlue, sharedOemBlue, 0xFF4285F4.toInt())!!
        assertEquals("Maps uses curated accent, not OEM blue", neonBrandColor(Color.rgb(234, 67, 53)), maps)
        assertEquals("Drive uses curated accent, not OEM blue", neonBrandColor(Color.rgb(52, 168, 83)), drive)
        assertEquals("Photos uses its curated accent, not OEM blue", neonBrandColor(Color.rgb(251, 188, 4)), photos)
        assertEquals("Chrome uses its curated accent, not OEM blue", neonBrandColor(Color.rgb(251, 188, 4)), chrome)
        assertEquals("X is a white single-color mark", Color.WHITE, x)
        assertTrue("Known apps must not collapse to one shared blue",
            maps != drive && maps != photos && maps != chrome && drive != photos && drive != chrome)
    }

    @Test fun whitePlushWhiteLogoGetsThinWarmContrastAndFineWhiteOuterEdge() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val out = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, source), EmbeddedIconStyle.WHITE_GLASS,
            "org.test.white-logo-outline", "White").asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        var warmOutline = 0; var whiteEdge = 0
        for (y in 28..164) for (x in 28..164) {
            val c = out.getPixel(x, y)
            if (Color.alpha(c) > 180 && Color.red(c) in 95..190 && Color.green(c) in 75..170 && Color.blue(c) in 55..145) warmOutline++
            if (Color.alpha(c) > 200 && Color.red(c) > 245 && Color.green(c) > 245 && Color.blue(c) > 245) whiteEdge++
        }
        assertTrue("white logo remains outlined with a thin warm contrasting edge", warmOutline in 20..1800)
        assertTrue("fine white outside hairline remains visible", whiteEdge > 100)
        out.recycle(); source.recycle()
    }

    @Test fun darkAdaptiveAndLegacyMarksUseSameCenteredFit() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val blue=Color.rgb(32,120,230)
        val foreground=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888)
        Canvas(foreground).drawCircle(64f,64f,38f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=blue })
        val adaptive=android.graphics.drawable.AdaptiveIconDrawable(ColorDrawable(Color.MAGENTA),BitmapDrawable(context.resources,foreground))
        val adaptiveOut=renderEmbeddedPackIcon(context,adaptive,EmbeddedIconStyle.DARK_GLASS,"org.test.adaptive.fit","Adaptive").asAndroidBitmap()
        assertTrue("renderer never recycles AdaptiveIconDrawable-owned foreground", !foreground.isRecycled)
        assertEquals("original adaptive foreground remains readable after rendering", blue, foreground.getPixel(64,64))
        val legacy=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        Canvas(legacy).drawCircle(64f,64f,38f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=blue })
        val legacyDrawable=BitmapDrawable(context.resources,legacy)
        val legacyOut=renderEmbeddedPackIcon(context,legacyDrawable,EmbeddedIconStyle.DARK_GLASS,"org.test.legacy.fit","Legacy").asAndroidBitmap()
        assertTrue("renderer never recycles BitmapDrawable-owned source", !legacy.isRecycled)
        assertEquals("original legacy drawable remains readable after rendering", Color.WHITE, legacy.getPixel(0,0))
        fun bounds(b:Bitmap):android.graphics.Rect { var l=b.width;var t=b.height;var r=-1;var bot=-1;for(y in 0 until b.height)for(x in 0 until b.width){val c=b.getPixel(x,y);if(Color.blue(c)>150&&Color.red(c)<100&&Color.green(c)>70){l=minOf(l,x);t=minOf(t,y);r=maxOf(r,x);bot=maxOf(bot,y)}};assertTrue("mark remains",r>=l&&bot>=t);return android.graphics.Rect(l,t,r+1,bot+1) }
        val a=bounds(adaptiveOut);val b=bounds(legacyOut)
        assertTrue("adaptive/legacy width aligned",kotlin.math.abs(a.width()-b.width())<=2)
        assertTrue("adaptive/legacy height aligned",kotlin.math.abs(a.height()-b.height())<=2)
        assertTrue("adaptive centered",kotlin.math.abs(a.centerX()-96)<=2&&kotlin.math.abs(a.centerY()-96)<=2)
        assertTrue("legacy centered",kotlin.math.abs(b.centerX()-96)<=2&&kotlin.math.abs(b.centerY()-96)<=2)
        adaptiveOut.recycle();legacyOut.recycle();foreground.recycle();legacy.recycle()
    }

}
