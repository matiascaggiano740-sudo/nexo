package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.graphics.asAndroidBitmap

class IconThemesTest {
    @Test
    fun crayonThemeUsesOnlyCrayonArtwork() {
        assertEquals(R.drawable.icon_crayon_whatsapp, themedIconResource(IconTheme.CRAYON, "com.whatsapp"))
        assertEquals(R.drawable.icon_crayon_spotify, themedIconResource(IconTheme.CRAYON, "com.spotify.music"))
        assertEquals(R.drawable.icon_crayon_settings, themedIconResource(IconTheme.CRAYON, "com.android.settings"))
        assertEquals(R.drawable.icon_crayon_weather, themedIconResource(IconTheme.CRAYON, "com.miui.weather2"))
        assertEquals(R.drawable.icon_crayon_message_bubble, themedIconResource(IconTheme.CRAYON, "com.google.android.apps.messaging"))
        assertEquals(R.drawable.icon_liquid_photos, themedIconResource(IconTheme.CRAYON, "com.miui.gallery"))
        assertEquals(R.drawable.icon_liquid_photos, themedIconResource(IconTheme.CRAYON, "com.google.android.apps.photos"))
        assertNull(themedIconResource(IconTheme.CRAYON, "com.android.chrome"))
    }

    @Test
    fun liquidGlassThemeUsesLiquidArtworkAndKeepsOriginalFallbacks() {
        assertEquals(R.drawable.icon_liquid_chrome, themedIconResource(IconTheme.LIQUID_GLASS, "com.android.chrome"))
        assertEquals(R.drawable.icon_liquid_instagram, themedIconResource(IconTheme.LIQUID_GLASS, "com.instagram.android"))
        assertEquals(R.drawable.icon_liquid_maps, themedIconResource(IconTheme.LIQUID_GLASS, "com.google.android.apps.maps"))
        assertEquals(R.drawable.icon_crayon_gallery, themedIconResource(IconTheme.LIQUID_GLASS, "com.miui.gallery"))
        assertEquals(R.drawable.icon_crayon_gallery, themedIconResource(IconTheme.LIQUID_GLASS, "com.google.android.apps.photos"))
        assertNull(themedIconResource(IconTheme.LIQUID_GLASS, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.LIQUID_GLASS, "com.twitter.android"))
        assertEquals(R.drawable.icon_liquid_mail, themedIconResource(IconTheme.LIQUID_GLASS, "com.android.email"))
        assertNull(themedIconResource(IconTheme.ORIGINAL, "com.android.chrome"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("original", IconTheme.ORIGINAL.key)
        assertEquals(IconTheme.GLASS_WHITE, IconTheme.fromKey("glass_white"))
        assertEquals(IconTheme.GLASS_DARK, IconTheme.fromKey("glass_dark"))
    }

    @Test
    fun crossedGalleryDriveArtworkIsAssignedByItsActualVisualStyle() {
        // These two preserved resource IDs have misleading names: their pixel artwork is crossed.
        assertEquals(R.drawable.icon_liquid_photos, themedIconResource(IconTheme.CRAYON, "com.miui.gallery"))
        assertEquals(R.drawable.icon_liquid_photos, themedIconResource(IconTheme.CRAYON, "com.google.android.apps.photos"))
        assertEquals(R.drawable.icon_crayon_gallery, themedIconResource(IconTheme.LIQUID_GLASS, "com.miui.gallery"))
        assertEquals(R.drawable.icon_crayon_gallery, themedIconResource(IconTheme.LIQUID_GLASS, "com.google.android.apps.photos"))
        assertTrue(bundledIconAssets(IconTheme.CRAYON).contains(R.drawable.icon_liquid_photos))
        assertTrue(bundledIconAssets(IconTheme.LIQUID_GLASS).contains(R.drawable.icon_crayon_gallery))
    }

    @Test
    fun everyDrivePackImageIsBundled() {
        // Crayon has a duplicate copy of the same phone image in Drive; Liquid has one copied asset
        // named for both CapCut and X. These totals count the packaged resource files, not distinct pixels.
        assertEquals(18, bundledIconAssets(IconTheme.CRAYON).size)
        assertEquals(25, bundledIconAssets(IconTheme.LIQUID_GLASS).size)
        assertEquals(0, bundledIconAssets(IconTheme.ORIGINAL).size)
        assertEquals(20, bundledIconAssets(IconTheme.GLASS_WHITE).size)
        assertEquals(25, bundledIconAssets(IconTheme.GLASS_DARK).size)
    }

    @Test
    fun mappedArtworkBelongsToTheSelectedPack() {
        val crayon = bundledIconAssets(IconTheme.CRAYON).toSet()
        val liquid = bundledIconAssets(IconTheme.LIQUID_GLASS).toSet()
        val white = bundledIconAssets(IconTheme.GLASS_WHITE).toSet()
        val dark = bundledIconAssets(IconTheme.GLASS_DARK).toSet()
        listOf("com.whatsapp", "com.spotify.music", "com.google.android.calendar", "com.android.settings").forEach { pkg ->
            assertEquals(true, themedIconResource(IconTheme.CRAYON, pkg)?.let(crayon::contains) == true)
        }
        listOf("com.android.chrome", "com.google.android.apps.maps", "com.google.android.gm", "com.netflix.mediaclient").forEach { pkg ->
            assertEquals(true, themedIconResource(IconTheme.LIQUID_GLASS, pkg)?.let(liquid::contains) == true)
        }
        assertEquals(true, themedIconResource(IconTheme.CRAYON, "com.miui.gallery")?.let(crayon::contains) == true)
        assertEquals(true, themedIconResource(IconTheme.LIQUID_GLASS, "com.miui.gallery")?.let(liquid::contains) == true)
        assertEquals(true, themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp")?.let(white::contains) == true)
        assertEquals(true, themedIconResource(IconTheme.GLASS_DARK, "com.netflix.mediaclient")?.let(dark::contains) == true)
        assertNull(themedIconResource(IconTheme.GLASS_WHITE, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.unknown.app"))
    }
}
