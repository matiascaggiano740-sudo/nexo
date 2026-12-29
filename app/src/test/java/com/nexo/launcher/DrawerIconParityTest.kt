package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerIconParityTest {
    @Test fun originalColoredAppArtworkMountLeavesThePackPlateVisible() {
        assertEquals(0.80f, originalIconMountFraction(), 0.0001f)
        assertTrue(originalIconMountFraction() in 0.65f..0.88f)
    }

    @Test fun contrastLiftAppliesOnlyToDarkPackPlates() {
        assertTrue(isDarkPackPlate(EmbeddedIconStyle.DARK_GLASS))
        assertTrue(isDarkPackPlate(EmbeddedIconStyle.ENAMEL_BLUE))
        assertFalse(isDarkPackPlate(EmbeddedIconStyle.WHITE_GLASS))
        assertFalse(isDarkPackPlate(EmbeddedIconStyle.WHITE_FLAT))
    }
    @Test fun systemSelectorIdIsNotAnEmbeddedPack() {
        assertEquals(null, canonicalNexoPackStyle("system"))
    }

    @Test fun legacyOriginalThemeNeverResolvesToAnEmbeddedPack() {
        assertEquals(null, embeddedStyleForLegacyPack(IconTheme.ORIGINAL))
    }

}
