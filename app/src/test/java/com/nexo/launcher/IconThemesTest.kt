package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun onlyFourThemesAreSelectableAndOldKeysAreNotThemeOptions() {
        assertEquals(listOf("original", "glass_white", "glass_dark", "enamel_blue"), IconTheme.entries.map { it.key })
        assertEquals(IconTheme.ORIGINAL, IconTheme.fromKey("unknown"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("Vidrio Blanco", IconTheme.GLASS_WHITE.title)
        assertEquals("Vidrio Negro", IconTheme.GLASS_DARK.title)
        assertEquals("Esmalte Azul", IconTheme.ENAMEL_BLUE.title)
        assertEquals(IconTheme.ENAMEL_BLUE, IconTheme.fromKey("enamel_blue"))
        assertEquals(0, bundledIconAssets(IconTheme.ENAMEL_BLUE).size)
        listOf("com.android.dialer", "com.google.android.apps.translate", "com.google.android.apps.messaging",
            "com.android.camera", "com.google.android.contacts", "com.android.chrome",
            "com.google.android.apps.walletnfcrel", "com.google.android.deskclock").forEach { pkg ->
            assertNull("Enamel uses its shared Drive-asset-free template for $pkg", themedIconResource(IconTheme.ENAMEL_BLUE, pkg))
        }
    }

    @Test fun darkThemeAlwaysUsesOriginalPackageArtInsteadOfGenericBundledGlyphs() {
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.google.android.apps.youtube.music"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.miui.gallery"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.google.android.apps.photos"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.spotify.music"))
    }

    @Test fun whiteAndDarkDriveArtworkMapsStayWithinTheirSelectedPacks() {
        val white = bundledIconAssets(IconTheme.GLASS_WHITE).toSet()
        val dark = bundledIconAssets(IconTheme.GLASS_DARK).toSet()
        assertEquals(R.drawable.icon_glass_white_whatsapp, themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp"))
        assertNull("Vidrio Negro uses each app's own original artwork", themedIconResource(IconTheme.GLASS_DARK, "com.spotify.music"))
        assertEquals(true, themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp")?.let(white::contains) == true)
        assertTrue("Vidrio Negro must not select a generic replacement icon", dark.isEmpty())
        assertNull(themedIconResource(IconTheme.GLASS_WHITE, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.ORIGINAL, "com.whatsapp"))
        assertEquals(0, bundledIconAssets(IconTheme.ORIGINAL).size)
    }

    @Test fun everyWhiteAndDarkListedAssetIsUnique() {
        listOf(IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK).forEach { theme ->
            val assets = bundledIconAssets(theme)
            if (theme == IconTheme.GLASS_DARK) assertTrue("Vidrio Negro is generated from original app icons", assets.isEmpty())
        else assertTrue("${theme.title} should expose its actual Drive artwork", assets.isNotEmpty())
            assertEquals("${theme.title} asset list should not duplicate entries", assets.size, assets.toSet().size)
        }
    }
}
