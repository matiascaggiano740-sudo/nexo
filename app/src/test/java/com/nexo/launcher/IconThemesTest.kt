package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemesTest {
    @Test fun sixThemesAreSelectableInRequiredStableOrder() {
        assertEquals(listOf("original", "glass_white", "glass_dark", "enamel_blue", "azul_marino", "crema_marino", "vector_geometric"), IconTheme.entries.map { it.key })
        assertEquals("Azul Marino", IconTheme.AZUL_MARINO.title)
        assertEquals("Crema Marino", IconTheme.CREMA_MARINO.title)
        assertEquals("Vector Geométrico", IconTheme.GEOMETRIC.title)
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

    @Test fun unmappedSystemAppsKeepTheirOwnArtworkInsteadOfGenericSymbols() {
        assertNull("unmapped system packages have no generic symbol", SystemMaterialSymbolCatalog.drawableFor("com.android.deskclock"))
        assertTrue("all embedded packs restyle the app's own installed artwork", EmbeddedIconPackCatalog.packs.all {
            it.style.thirdPartyPolicy == ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK
        })
    }

    @Test fun sixEmbeddedPacksAreIndependentOfLegacyThemeKeys() {
        assertEquals(6, EmbeddedIconPackCatalog.packs.size)
        assertEquals(listOf("white_flat", "soft_squircle", "enamel_blue_embedded", "dark_glass_embedded", "white_glass_embedded", "vector_geometric"), EmbeddedIconPackCatalog.packs.map { it.style.id })
        assertEquals(6, EmbeddedIconPackCatalog.packs.map { it.style.id }.distinct().size)
        assertEquals(EmbeddedIconStyle.WHITE_FLAT, EmbeddedIconPackCatalog.find("white_flat")?.style)
        assertNull(EmbeddedIconPackCatalog.find("not-a-pack"))
        assertTrue("all six embedded packs restyle the app's own installed artwork", EmbeddedIconPackCatalog.packs.all {
            it.style.thirdPartyPolicy == ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK
        })
        assertNull("third-party social logos are not substituted with Material brand mappings", SystemMaterialSymbolCatalog.drawableFor("com.whatsapp"))
        assertNull(SystemMaterialSymbolCatalog.drawableFor("com.spotify.music"))
        assertTrue(SystemMaterialSymbolCatalog.mappedPackages().all { it.startsWith("com.android.") })
        assertEquals(IconTheme.GLASS_WHITE, IconTheme.fromKey("glass_white"))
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

    @Test fun embeddedPackPoliciesRestyleOwnArtworkWithoutReplacingBrandArtWithMonograms() {
        assertTrue(EmbeddedIconPackCatalog.packs.all { it.style.thirdPartyPolicy == ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK })
        assertEquals("Silueta blanca del icono original sobre fondo transparente", EmbeddedIconPackCatalog.find("white_flat")?.description)
        assertEquals("Cristal oscuro con reflejo, borde y silueta blanca del icono", EmbeddedIconPackCatalog.find("dark_glass_embedded")?.description)
    }

    @Test fun originalAndAllSixEmbeddedPacksHaveOneAssociatedTheme() {
        val models = nexoTemaCardModels(null)
        assertEquals(7, models.size)
        assertEquals(IconTheme.ORIGINAL, models.first().tema.iconPack)
        EmbeddedIconPackCatalog.packs.forEach { pack ->
            assertEquals("${pack.style} has exactly one theme", 1, models.count { it.tema.iconPack == legacyThemeForEmbeddedStyle(pack.style) })
        }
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
