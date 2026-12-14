package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun sixThemesAreSelectableInRequiredStableOrder() {
        assertEquals(listOf("original", "glass_white", "glass_dark", "enamel_blue", "azul_marino", "crema_marino"), IconTheme.entries.map { it.key })
        assertEquals("Azul Marino", IconTheme.AZUL_MARINO.title)
        assertEquals("Crema Marino", IconTheme.CREMA_MARINO.title)
        assertEquals(IconTheme.AZUL_MARINO, IconTheme.fromKey("azul_marino"))
        assertEquals(IconTheme.CREMA_MARINO, IconTheme.fromKey("crema_marino"))
        assertEquals(IconTheme.ORIGINAL, IconTheme.fromKey("unknown"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("Blanco Relieve", IconTheme.GLASS_WHITE.title)
        assertEquals("Negro Neón", IconTheme.GLASS_DARK.title)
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
        assertNull("Vidrio Blanco uses each app's original logo on the shared tile", themedIconResource(IconTheme.GLASS_WHITE, "com.whatsapp"))
        assertNull("Vidrio Negro uses each app's original artwork", themedIconResource(IconTheme.GLASS_DARK, "com.spotify.music"))
        assertTrue("Vidrio Blanco avoids duplicated white app backgrounds", white.isEmpty())
        assertTrue("Vidrio Negro must not select a generic replacement icon", dark.isEmpty())
        assertNull(themedIconResource(IconTheme.GLASS_WHITE, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.GLASS_DARK, "com.unknown.app"))
        assertNull(themedIconResource(IconTheme.ORIGINAL, "com.whatsapp"))
        assertEquals(0, bundledIconAssets(IconTheme.ORIGINAL).size)
    }

    @Test fun marinoThemesHaveStableKeysAndNoBundledAssets() {
        assertEquals("azul_marino", IconTheme.AZUL_MARINO.key)
        assertEquals("crema_marino", IconTheme.CREMA_MARINO.key)
        assertTrue(bundledIconAssets(IconTheme.AZUL_MARINO).isEmpty())
        assertTrue(bundledIconAssets(IconTheme.CREMA_MARINO).isEmpty())
    }

    @Test fun everyWhiteAndDarkListedAssetIsUnique() {
        assertTrue("Vidrio Blanco uses original app art on a shared tile", bundledIconAssets(IconTheme.GLASS_WHITE).isEmpty())
        assertTrue("Vidrio Negro uses original app art on a shared tile", bundledIconAssets(IconTheme.GLASS_DARK).isEmpty())
    }


    @Test fun sharedGeneratedThemesRoutePhotosAndMusicThroughRenderer() {
        listOf(IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK, IconTheme.ENAMEL_BLUE, IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO).forEach { theme ->
            assertNull("$theme does not substitute generic theme artwork for Photos", themedIconResource(theme, "com.google.android.apps.photos"))
            assertNull("$theme does not substitute generic theme artwork for YT Music", themedIconResource(theme, "com.google.android.apps.youtube.music"))
        }
    }

}
