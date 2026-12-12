package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun onlyThreeThemesAreSelectableAndOldKeysAreNotThemeOptions() {
        assertEquals(listOf("original", "glass_white", "glass_dark"), IconTheme.entries.map { it.key })
        assertEquals(IconTheme.ORIGINAL, IconTheme.fromKey("unknown"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("Vidrio Blanco", IconTheme.GLASS_WHITE.title)
        assertEquals("Vidrio Negro", IconTheme.GLASS_DARK.title)
    }

    @Test fun whiteAndDarkDriveArtworkMapsStayWithinTheirSelectedPacks() {
        val white = bundledIconAssets(IconTheme.GLASS_WHITE).toSet()
        val dark = bundledIconAssets(IconTheme.GLASS_DARK).toSet()
        assertEquals(R.drawable.icon_glass_white_whatsapp, themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp"))
        assertEquals(R.drawable.icon_glass_dark_spotify, themedIconResource(IconTheme.GLASS_DARK, "com.spotify.music"))
        assertEquals(true, themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp")?.let(white::contains) == true)
        assertEquals(true, themedIconResource(IconTheme.GLASS_DARK, "com.spotify.music")?.let(dark::contains) == true)
        assertNull(themedIconResource(IconTheme.GLASS_WHITE, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.ORIGINAL, "com.whatsapp"))
        assertEquals(0, bundledIconAssets(IconTheme.ORIGINAL).size)
    }

    @Test fun everyWhiteAndDarkListedAssetIsUnique() {
        listOf(IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK).forEach { theme ->
            val assets = bundledIconAssets(theme)
            assertTrue("${theme.title} should expose its actual Drive artwork", assets.isNotEmpty())
            assertEquals("${theme.title} asset list should not duplicate entries", assets.size, assets.toSet().size)
        }
    }
}
