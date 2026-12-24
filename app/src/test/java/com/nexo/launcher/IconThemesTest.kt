package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun retiredThemeIdsRemainReadableButOnlySevenThemeChoicesAreOffered() {
        assertEquals(listOf("original", "amanecer", "noche_calida", "esmalte", "marino_profundo", "crema_marino", "vector_geometric"), NexoTema.orden.map { it.id })
        assertEquals(IconTheme.COLOR_ORIGINAL, IconTheme.fromKey("color_original"))
        assertEquals("Azul Marino", IconTheme.AZUL_MARINO.title)
        assertEquals("Crema Marino", IconTheme.CREMA_MARINO.title)
        assertEquals("Vector Geométrico", IconTheme.GEOMETRIC.title)
        assertEquals("Color Original", IconTheme.COLOR_ORIGINAL.title)
        assertEquals(IconTheme.AZUL_MARINO, IconTheme.fromKey("azul_marino"))
        assertEquals(IconTheme.CREMA_MARINO, IconTheme.fromKey("crema_marino"))
        assertEquals(IconTheme.ORIGINAL, IconTheme.fromKey("unknown"))
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("Blanco Relieve", IconTheme.GLASS_WHITE.title)
        assertEquals("Negro Neón", IconTheme.GLASS_DARK.title)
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

    @Test fun sixApprovedEmbeddedPacksComeFromOpenLicensedRealIconCollections() {
        assertEquals(6, EmbeddedIconPackCatalog.packs.size)
        assertEquals(
            listOf("white_flat", "soft_squircle", "enamel_blue_embedded", "dark_glass_embedded", "white_glass", "vector_geometric"),
            EmbeddedIconPackCatalog.packs.map { it.style.id }
        )
        assertEquals(6, EmbeddedIconPackCatalog.packs.map { it.style.id }.distinct().size)
        assertEquals(EmbeddedIconStyle.WHITE_FLAT, EmbeddedIconPackCatalog.find("white_flat")?.style)
        assertNull(EmbeddedIconPackCatalog.find("color_original"))
        assertNull(EmbeddedIconPackCatalog.find("not-a-pack"))
        assertEquals(EmbeddedIconStyle.SOFT_SQUIRCLE, canonicalNexoPackStyle("color_original"))
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.WHITE_FLAT.source)
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.ENAMEL_BLUE.source)
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.GEOMETRIC.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.DARK_GLASS.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.SOFT_SQUIRCLE.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.WHITE_GLASS.source)
        assertTrue(EmbeddedIconPackCatalog.packs.all { it.license.contains("CC0") || it.license.contains("CC BY-SA 4.0") })
        assertEquals("Logo propio en blanco sobre base NEXO oscura", EmbeddedIconPackCatalog.find("white_flat")?.description)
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

    @Test fun originalAndSixEmbeddedPacksHaveOneAssociatedTheme() {
        val models = nexoTemaCardModels(null)
        assertEquals(7, NexoTema.orden.size)
        assertEquals(IconTheme.ORIGINAL, models.first().tema.iconPack)
        val packThemes = EmbeddedIconPackCatalog.packs.map { legacyThemeForEmbeddedStyle(it.style) }
        assertEquals("every embedded pack maps to a distinct IconTheme", 6, packThemes.distinct().size)
        EmbeddedIconPackCatalog.packs.forEach { pack ->
            assertEquals("${pack.style} has exactly one theme", 1, models.count { it.tema.iconPack == legacyThemeForEmbeddedStyle(pack.style) })
            assertEquals(pack.style, embeddedStyleForLegacyPack(legacyThemeForEmbeddedStyle(pack.style)))
        }
        assertNull(embeddedStyleForLegacyPack(IconTheme.ORIGINAL))
    }

    @Test fun everyEmbeddedPackShowsItsMatchingVisibleTheme() {
        assertEquals(NexoTema.MARINO_PROFUNDO, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.WHITE_FLAT))
        assertEquals(NexoTema.AMANECER, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.SOFT_SQUIRCLE))
        assertEquals(NexoTema.ESMALTE, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.ENAMEL_BLUE))
        assertEquals(NexoTema.NOCHE_CALIDA, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.DARK_GLASS))
        assertEquals(NexoTema.CREMA_MARINO, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.WHITE_GLASS))
        assertEquals(NexoTema.VECTOR_GEOMETRIC, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.GEOMETRIC))
        assertEquals(6, EmbeddedIconPackCatalog.packs.mapNotNull { nexoThemeForEmbeddedStyle(it.style) }.distinct().size)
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
        assertEquals(IconTheme.AZUL_MARINO, NexoTema.MARINO_PROFUNDO.iconPack)
        assertEquals(IconTheme.CREMA_MARINO, NexoTema.CREMA_MARINO.iconPack)
        assertEquals(IconTheme.GEOMETRIC, NexoTema.VECTOR_GEOMETRIC.iconPack)
        assertEquals("vector_geometric", NexoTema.VECTOR_GEOMETRIC.id)
        assertEquals(7, NexoTema.orden.size)
    }
}
