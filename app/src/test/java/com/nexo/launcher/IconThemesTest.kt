package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun retiredThemeIdsRemainReadableButOnlyFourThemeChoicesAreOffered() {
        assertEquals(listOf("original", "noche_calida", "amanecer", "esmalte"), NexoTema.orden.map { it.id })
        assertEquals(IconTheme.COLOR_ORIGINAL, IconTheme.fromKey("color_original"))
        assertEquals("Azul Marino", IconTheme.AZUL_MARINO.title)
        assertEquals("Crema Marino", IconTheme.CREMA_MARINO.title)
        assertEquals("Vector Geométrico", IconTheme.GEOMETRIC.title)
        assertEquals("Color Original", IconTheme.COLOR_ORIGINAL.title)
        assertEquals(IconTheme.AZUL_MARINO, IconTheme.fromKey("azul_marino"))
        assertEquals(IconTheme.CREMA_MARINO, IconTheme.fromKey("crema_marino"))
        assertEquals(IconTheme.ORIGINAL, IconTheme.fromKey("unknown"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("Blanco", IconTheme.GLASS_WHITE.title)
        assertEquals("Oscuro", IconTheme.GLASS_DARK.title)
        assertEquals(listOf("original", "glass_dark", "glass_white", "enamel_blue"), IconTheme.visibleChoices.map { it.key })
        assertEquals(NexoTema.AMANECER, NexoTema.porId("color_original"))
        assertEquals(NexoTema.CREMA_MARINO, NexoTema.porId("color_vidrio"))
        assertEquals("Esmalte Azul", IconTheme.ENAMEL_BLUE.title)
        assertEquals(IconTheme.ENAMEL_BLUE, IconTheme.fromKey("enamel_blue"))
        assertEquals(IconTheme.COLOR_ORIGINAL, IconTheme.fromKey("color_original"))
        assertEquals(IconTheme.COLOR_FONDO, IconTheme.fromKey("color_fondo"))
        assertEquals(0, bundledIconAssets(IconTheme.ENAMEL_BLUE).size)
    }

    @Test fun allThemesUseTheSharedRenderedPackPathInsteadOfBundledGenericGlyphs() {
        IconTheme.entries.forEach { theme ->
            assertNull("$theme does not substitute generic bundled artwork", themedIconResource(theme, "com.google.android.apps.photos"))
            assertNull("$theme does not substitute generic bundled artwork", themedIconResource(theme, "com.google.android.apps.youtube.music"))
            assertTrue("$theme has no legacy bundled artwork", bundledIconAssets(theme).isEmpty())
        }
        assertNull(themedIconResource(IconTheme.ORIGINAL, "com.whatsapp"))
    }

    @Test fun threeReferenceTreatmentsKeepRealOpenLicensedArtworkAndOldKeysRemainReadable() {
        assertEquals(3, EmbeddedIconPackCatalog.packs.size)
        assertEquals(listOf("dark_glass_embedded", "white_glass", "enamel_blue_embedded"), EmbeddedIconPackCatalog.packs.map { it.style.id })
        assertEquals(3, EmbeddedIconPackCatalog.packs.map { it.style.id }.distinct().size)
        assertNull(EmbeddedIconPackCatalog.find("white_flat"))
        assertNull(EmbeddedIconPackCatalog.find("color_original"))
        assertNull(EmbeddedIconPackCatalog.find("not-a-pack"))
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("white_flat"))
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("soft_squircle"))
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("color_original"))
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.DARK_GLASS.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.WHITE_GLASS.source)
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.ENAMEL_BLUE.source)
        assertTrue(EmbeddedIconPackCatalog.packs.all { it.license.contains("CC0") || it.license.contains("CC BY-SA 4.0") })
        assertEquals("Blanco", EmbeddedIconPackCatalog.find("white_glass")?.style?.title)
        assertEquals(IconTheme.GLASS_WHITE, IconTheme.fromKey("glass_white"))
    }

    @Test fun embeddedPackPoliciesMatchTheirIconSource() {
        EmbeddedIconPackCatalog.packs.forEach { pack ->
            val expected = when (pack.style.source) {
                IconPackSource.ARCTICONS -> ThirdPartyIconPolicy.ARCTICONS_LINE
                IconPackSource.SIMPLE_ICONS -> ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR
                IconPackSource.SVG_LOGOS -> ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR
            }
            assertEquals(expected, pack.style.thirdPartyPolicy)
        }
    }

    @Test fun marinoThemesHaveStableKeysAndNoBundledAssets() {
        assertEquals("azul_marino", IconTheme.AZUL_MARINO.key)
        assertEquals("crema_marino", IconTheme.CREMA_MARINO.key)
        assertTrue(bundledIconAssets(IconTheme.AZUL_MARINO).isEmpty())
        assertTrue(bundledIconAssets(IconTheme.CREMA_MARINO).isEmpty())
    }

    @Test fun originalAndThreeReferenceTreatmentsHaveOneAssociatedTheme() {
        val models = nexoTemaCardModels(null)
        assertEquals(4, NexoTema.orden.size)
        assertEquals(IconTheme.ORIGINAL, models.first().tema.iconPack)
        val expected = mapOf(
            EmbeddedIconStyle.DARK_GLASS to NexoTema.NOCHE_CALIDA,
            EmbeddedIconStyle.WHITE_GLASS to NexoTema.AMANECER,
            EmbeddedIconStyle.ENAMEL_BLUE to NexoTema.ESMALTE,
        )
        assertEquals(3, expected.size)
        expected.forEach { (style, theme) ->
            assertEquals(theme, nexoThemeForEmbeddedStyle(style))
            assertEquals(1, models.count { it.tema == theme })
            assertEquals(theme.iconPack, legacyThemeForEmbeddedStyle(style))
        }
        assertNull(embeddedStyleForLegacyPack(IconTheme.ORIGINAL))
    }

    @Test fun everyReferenceTreatmentShowsItsMatchingVisibleTheme() {
        assertEquals(NexoTema.AMANECER, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.WHITE_GLASS))
        assertEquals(NexoTema.NOCHE_CALIDA, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.DARK_GLASS))
        assertEquals(NexoTema.ESMALTE, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.ENAMEL_BLUE))
        assertEquals(3, EmbeddedIconPackCatalog.packs.mapNotNull { nexoThemeForEmbeddedStyle(it.style) }.distinct().size)
        assertNull(nexoThemeForEmbeddedStyle(EmbeddedIconStyle.GEOMETRIC))
    }

    @Test fun everyThemeKeepsReadableTextOnItsActualLabeledSurfaces() {
        NexoTema.orden.forEach { theme ->
            val tokens = theme.tokens
            listOf(
                "drawer" to (tokens.drawerText to tokens.drawer),
                "card title" to (tokens.drawerText to tokens.card),
                "dock label" to (tokens.drawerText to tokens.dock),
                "accent action" to (tokens.onAccent to tokens.accent),
            ).forEach { (surfaceName, colors) ->
                val readable = nexoReadableTextColor(colors.first, colors.second)
                val surface = nexoCompositeArgb(colors.second, 0xFF000000L)
                val rendered = nexoCompositeArgb(readable, surface)
                assertTrue("${theme.id} $surfaceName contrast < 4.5:1", nexoContrastRatio(rendered, surface) >= 4.5)
            }
            val headerSurface = nexoCompositeArgb(tokens.headerPill, tokens.drawer)
            val headerText = nexoTextForLayer(tokens.headerText, tokens.headerPill, tokens.drawer)
            assertTrue("${theme.id} header contrast < 4.5:1", nexoContrastRatio(nexoCompositeArgb(headerText, headerSurface), headerSurface) >= 4.5)
        }
    }

    @Test fun applyingCompleteThemeUsesItsAssociatedPackAndManualIconSelectionDoesNotChangeAssociation() {
        assertEquals(IconTheme.GLASS_WHITE, NexoTema.AMANECER.iconPack)
        assertEquals(IconTheme.GLASS_DARK, NexoTema.NOCHE_CALIDA.iconPack)
        assertEquals(IconTheme.ENAMEL_BLUE, NexoTema.ESMALTE.iconPack)
        assertEquals(4, NexoTema.orden.size)
        assertEquals(IconTheme.GLASS_DARK, NexoTema.NOCHE_CALIDA.iconPack)
        assertEquals(IconTheme.GLASS_WHITE, NexoTema.AMANECER.iconPack)
        assertEquals(IconTheme.ENAMEL_BLUE, NexoTema.ESMALTE.iconPack)
    }
}
