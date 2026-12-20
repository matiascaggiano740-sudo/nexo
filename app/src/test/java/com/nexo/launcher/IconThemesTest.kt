package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun themesAreSelectableInRequiredStableOrder() {
        assertEquals(
            listOf("original", "glass_white", "glass_dark", "enamel_blue", "azul_marino", "crema_marino", "vector_geometric",
                "color_original", "color_porcelana", "color_crema", "color_hielo", "color_vidrio", "color_fondo"),
            IconTheme.entries.map { it.key }
        )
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

    @Test fun twelveEmbeddedPacksComeFromOpenLicensedRealIconCollections() {
        assertEquals(12, EmbeddedIconPackCatalog.packs.size)
        assertEquals(
            listOf("white_flat", "soft_squircle", "enamel_blue_embedded", "dark_glass_embedded", "white_glass_embedded", "vector_geometric",
                "color_original", "color_porcelana", "color_crema", "color_hielo", "color_vidrio", "color_fondo"),
            EmbeddedIconPackCatalog.packs.map { it.style.id }
        )
        assertEquals(12, EmbeddedIconPackCatalog.packs.map { it.style.id }.distinct().size)
        assertEquals(EmbeddedIconStyle.WHITE_FLAT, EmbeddedIconPackCatalog.find("white_flat")?.style)
        assertEquals(EmbeddedIconStyle.COLOR_ORIGINAL, EmbeddedIconPackCatalog.find("color_original")?.style)
        assertNull(EmbeddedIconPackCatalog.find("not-a-pack"))
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.WHITE_FLAT.source)
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.ENAMEL_BLUE.source)
        assertEquals(IconPackSource.ARCTICONS, EmbeddedIconStyle.GEOMETRIC.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.SOFT_SQUIRCLE.source)
        assertEquals(IconPackSource.SIMPLE_ICONS, EmbeddedIconStyle.WHITE_GLASS.source)
        listOf(EmbeddedIconStyle.DARK_GLASS, EmbeddedIconStyle.COLOR_ORIGINAL, EmbeddedIconStyle.COLOR_PORCELANA,
            EmbeddedIconStyle.COLOR_CREMA, EmbeddedIconStyle.COLOR_HIELO, EmbeddedIconStyle.COLOR_VIDRIO,
            EmbeddedIconStyle.COLOR_FONDO).forEach { assertEquals(IconPackSource.SVG_LOGOS, it.source) }
        assertTrue(EmbeddedIconPackCatalog.packs.all { it.license.contains("CC0") || it.license.contains("CC BY-SA 4.0") })
        assertEquals("Línea blanca de Arcticons sobre fondo transparente", EmbeddedIconPackCatalog.find("white_flat")?.description)
        assertEquals("Logo a todo color de SVG Logos sobre squircle claro", EmbeddedIconPackCatalog.find("color_original")?.description)
        assertEquals("Logo a todo color de SVG Logos directamente sobre el fondo, sin placa", EmbeddedIconPackCatalog.find("color_fondo")?.description)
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

    @Test fun originalAndAllTwelveEmbeddedPacksHaveOneAssociatedTheme() {
        val models = nexoTemaCardModels(null)
        assertEquals(13, models.size)
        assertEquals(IconTheme.ORIGINAL, models.first().tema.iconPack)
        val packThemes = EmbeddedIconPackCatalog.packs.map { legacyThemeForEmbeddedStyle(it.style) }
        assertEquals("every embedded pack maps to a distinct IconTheme", 12, packThemes.distinct().size)
        EmbeddedIconPackCatalog.packs.forEach { pack ->
            assertEquals("${pack.style} has exactly one theme", 1, models.count { it.tema.iconPack == legacyThemeForEmbeddedStyle(pack.style) })
            assertEquals(pack.style, embeddedStyleForLegacyPack(legacyThemeForEmbeddedStyle(pack.style)))
        }
        assertNull(embeddedStyleForLegacyPack(IconTheme.ORIGINAL))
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
        assertEquals(IconTheme.COLOR_ORIGINAL, NexoTema.COLOR_ORIGINAL.iconPack)
        assertEquals(IconTheme.COLOR_FONDO, NexoTema.COLOR_FONDO.iconPack)
        assertEquals(13, NexoTema.orden.size)
    }
}
