package com.nexo.launcher

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.ComposeView
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconSelectorInstrumentedTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun homeAppSnapshotSurvivesHomeRecompositionAndInvalidatesWhenRequested() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.MAGENTA) }
        val item = AppItem("Snapshot test", "org.test.snapshot", bitmap.asImageBitmap(), android.content.Intent(android.content.Intent.ACTION_MAIN))
        try {
            LauncherAppSnapshotCache.invalidate()
            assertTrue("empty cache starts empty", LauncherAppSnapshotCache.apps(context, IconTheme.ORIGINAL).isEmpty())
            LauncherAppSnapshotCache.put(context, IconTheme.ORIGINAL, listOf(item))
            assertEquals("Home recreation can immediately reuse the app list", listOf(item.pkg), LauncherAppSnapshotCache.apps(context, IconTheme.ORIGINAL).map { it.pkg })
            assertTrue("different themes never reuse stale app snapshots", LauncherAppSnapshotCache.apps(context, IconTheme.GLASS_DARK).isEmpty())
            LauncherAppSnapshotCache.invalidate()
            assertTrue("package changes can explicitly clear the snapshot", LauncherAppSnapshotCache.apps(context, IconTheme.ORIGINAL).isEmpty())
        } finally { LauncherAppSnapshotCache.invalidate(); bitmap.recycle() }
    }

    @Test fun homeFolderTileRendersOpaqueForEveryVisibleTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val empty = emptyList<AppItem>()
        listOf(NexoTema.ORIGINAL, NexoTema.NOCHE_CALIDA, NexoTema.AMANECER, NexoTema.ESMALTE).forEach { theme ->
            var bitmap: android.graphics.Bitmap? = null
            var tileSampleX = 0
            var tileSampleY = 0
            composeRule.activityRule.scenario.onActivity { activity ->
                val density = activity.resources.displayMetrics.density
                val widthPx = (256f * density).toInt()
                val heightPx = (120f * density).toInt()
                val host = ComposeView(activity).apply {
                    setContent {
                        CompositionLocalProvider(LocalNexoThemeTokens provides theme.tokens) {
                            FolderIcon("CI-${theme.id}", empty, 64.dp, onClick = {}, showLabel = false)
                        }
                    }
                }
                activity.addContentView(host, ViewGroup.LayoutParams(256, 120))
                host.measure(android.view.View.MeasureSpec.makeMeasureSpec(widthPx, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(heightPx, android.view.View.MeasureSpec.EXACTLY))
                host.layout(0, 0, widthPx, heightPx)
                tileSampleX = (38f * density).toInt()
                tileSampleY = (32f * density).toInt()
                bitmap = android.graphics.Bitmap.createBitmap(widthPx, heightPx, android.graphics.Bitmap.Config.ARGB_8888)
                host.draw(android.graphics.Canvas(bitmap))
                (host.parent as? android.view.ViewGroup)?.removeView(host)
            }
            val rendered = requireNotNull(bitmap)
            val folderTileEdge = rendered.getPixel(tileSampleX, tileSampleY)
            assertEquals("${theme.id} folder tile edge must be fully opaque", 255, android.graphics.Color.alpha(folderTileEdge))
            assertTrue("${theme.id} folder tile edge must not be transparent", folderTileEdge != android.graphics.Color.TRANSPARENT)
            rendered.recycle()
        }
    }

    @Test fun selectorIncludesLiquidGlassAsASeparateIconPack() {
        assertEquals(listOf("original", "liquid_glass_icons", "glass_dark", "glass_white", "enamel_blue"), IconTheme.visibleChoices.map { it.key })
        assertEquals(listOf("system", "liquid_glass_icons", "dark_glass_embedded", "white_glass", "enamel_blue_embedded"),
            loadIconSelectorEntries(InstrumentationRegistry.getInstrumentation().targetContext).take(5).map { it.id })
        assertEquals(NexoTema.NOCHE_CALIDA, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.DARK_GLASS))
        assertEquals(NexoTema.AMANECER, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.WHITE_GLASS))
        assertEquals(NexoTema.ESMALTE, nexoThemeForEmbeddedStyle(EmbeddedIconStyle.ENAMEL_BLUE))
    }

    @Test fun currentXLogoAssetIsNotTheRetiredTwitterBird() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val currentX = requireNotNull(IconPackAssets.glyph(context, "logo", "x"))
        val retiredBird = requireNotNull(IconPackAssets.glyph(context, "logo", "twitter"))
        fun signature(bitmap: android.graphics.Bitmap): List<Int> = (0 until bitmap.height step 4).flatMap { y ->
            (0 until bitmap.width step 4).map { x -> bitmap.getPixel(x, y) }
        }
        assertTrue("X uses its current X glyph, not the legacy Twitter bird", signature(currentX) != signature(retiredBird))
    }

    @Test fun liquidGlassSelectorPersistsSeparateIconIdWithoutThemeAssociation() {
        assertEquals("liquid_glass_icons", IconTheme.LIQUID_GLASS.key)
        assertEquals(EmbeddedIconStyle.LIQUID_GLASS, canonicalNexoPackStyle("liquid_glass_icons"))
        assertNull(nexoThemeForEmbeddedStyle(EmbeddedIconStyle.LIQUID_GLASS))
        assertNull(embeddedStyleForLegacyPack(IconTheme.ORIGINAL))
        assertNotNull(EmbeddedIconPackCatalog.find("liquid_glass_icons"))
    }

    @Test fun eachReferenceTreatmentUsesOnlyItsDeclaredIconArtworkCollection() {
        val mapping = PackMapping(arc = "real-line-glyph", simple = "real-color-glyph", logo = "brand-logo-with-tile", color = null)
        assertEquals("White treatment uses its declared collection", "si/real-color-glyph", mappedIconAsset(EmbeddedIconStyle.WHITE_GLASS, mapping))
        assertEquals("Tinted treatment uses its declared collection", "arc/real-line-glyph", mappedIconAsset(EmbeddedIconStyle.ENAMEL_BLUE, mapping))
        assertEquals("Dark treatment uses its declared collection", "si/real-color-glyph", mappedIconAsset(EmbeddedIconStyle.DARK_GLASS, mapping))
        assertNull("White does not borrow an icon from a different collection", mappedIconAsset(EmbeddedIconStyle.WHITE_GLASS, PackMapping(arc = "line", simple = null, logo = "brand", color = null)))
        assertNull("Dark does not borrow an icon from a different collection", mappedIconAsset(EmbeddedIconStyle.DARK_GLASS, PackMapping(arc = "line", simple = null, logo = "brand", color = null)))
    }

    @Test fun darkGlassKeepsMappedColorGlyphsUntinted() {
        val glyph = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        glyph.eraseColor(android.graphics.Color.TRANSPARENT)
        android.graphics.Canvas(glyph).drawCircle(8f, 8f, 6f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF168A4A.toInt() })
        try {
            val rendered = renderMappedBitmap(EmbeddedIconStyle.DARK_GLASS, glyph, tintWhite = false).asAndroidBitmap()
            val center = rendered.getPixel(96, 96)
            assertTrue("the mapped green glyph stays colored on the dark plate", android.graphics.Color.green(center) > android.graphics.Color.red(center) * 2)
        } finally { glyph.recycle() }
    }

    @Test fun retainedLegacyVectorUsesRoundedTileInsteadOfDiamondPlate() {
        val glyph = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        glyph.eraseColor(android.graphics.Color.WHITE)
        try {
            val rendered = renderMappedBitmap(EmbeddedIconStyle.GEOMETRIC, glyph, tintWhite = true).asAndroidBitmap()
            val cornerInsideRoundedTile = rendered.getPixel(30, 30)
            assertTrue("pack 6's plate fills the rounded corner area instead of forming a diamond", android.graphics.Color.alpha(cornerInsideRoundedTile) > 0)
        } finally { glyph.recycle() }
    }

    @Test fun originalAndFourIconTreatmentsHaveNonemptyRealThumbnails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = loadIconSelectorEntries(context, includeExternal = false)
        val localEntries = entries.filter { it.adwPack == null }
        val approvedIds = setOf("system", "dark_glass_embedded", "white_glass", "enamel_blue_embedded", "liquid_glass_icons")
        assertEquals("original phone plus four embedded icon treatments", approvedIds, localEntries.map { it.id }.toSet())
        assertEquals("the phone-original option is first", "system", localEntries.first().id)
        assertEquals("four distinct embedded treatments are listed", 4, localEntries.mapNotNull { it.embeddedStyle }.map { it.id }.toSet().size)
        val fixturePackage = InstrumentationRegistry.getInstrumentation().context.packageName
        assertTrue("fast first pass lists the bundled choices without waiting for external ADW discovery", entries.none { it.adwPack != null })
        val withExternal = loadIconSelectorEntries(context, includeExternal = true)
        assertNotNull("installed androidTest ADW fixture appears after external discovery", withExternal.firstOrNull { it.adwPack?.packageName == fixturePackage })
        assertTrue("installed ADW packs are appended after fast first pass", withExternal.any { it.adwPack != null })
        withExternal.forEach { entry ->
            assertTrue("${entry.id} exposes 8–12 previews", entry.thumbnails.size in 8..12)
            entry.thumbnails.forEach { image ->
                val bitmap = image.asAndroidBitmap()
                assertTrue("${entry.id} thumbnail has size", bitmap.width > 0 && bitmap.height > 0)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val visiblePixels = pixels.count { android.graphics.Color.alpha(it) > 0 }
                assertTrue("${entry.id} thumbnail must show at least 5% visible pixels, got $visiblePixels/${pixels.size}", visiblePixels >= pixels.size / 20)
            }
        }
    }

    @Test fun fourIconTreatmentsAreListedAndOldIdsNormalize() {
        val entries = loadIconSelectorEntries(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(listOf("system", "liquid_glass_icons", "dark_glass_embedded", "white_glass", "enamel_blue_embedded"), entries.take(5).map { it.id })
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("white_flat"))
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("soft_squircle"))
        assertEquals(EmbeddedIconStyle.WHITE_GLASS, canonicalNexoPackStyle("color_original"))
        assertEquals(EmbeddedIconStyle.DARK_GLASS, canonicalNexoPackStyle("dark_glass_embedded"))
    }

    @Test fun iconTreatmentsKeepThemeLinksAndLiquidGlassIsManualOnly() {
        val entries = loadIconSelectorEntries(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals("Original + four NEXO icon treatments before optional ADW packs", 5, entries.take(5).size)
        assertEquals("Iconos originales", entries.first().title)
        val bundled = entries.drop(1).take(4)
        assertEquals(EmbeddedIconPackCatalog.packs.map { it.style.id }, bundled.map { it.embeddedStyle?.id })
        bundled.forEach { entry ->
            val style = entry.embeddedStyle!!
            val associatedTheme = legacyThemeForEmbeddedStyle(style)
            val matchingTheme = nexoThemeForEmbeddedStyle(style)
            if (style == EmbeddedIconStyle.LIQUID_GLASS) {
                assertNull("Liquid Glass is a manual icon-only pack", matchingTheme)
                assertNull(entry.themeTitle)
                assertEquals(IconTheme.LIQUID_GLASS, entry.legacyTheme)
                assertTrue(entry.subtitle.contains("Liquid Glass"))
            } else {
                assertNotNull("$style has a visible matching theme", matchingTheme)
                assertEquals("Integrado en NEXO · tema asociado: ${matchingTheme!!.titulo}", entry.subtitle)
                assertEquals(matchingTheme.titulo, entry.themeTitle)
                assertEquals(associatedTheme, entry.legacyTheme)
            }
        }
        assertEquals(IconTheme.ORIGINAL, NexoTema.ORIGINAL.iconPack)
        assertEquals(IconTheme.GLASS_DARK, NexoTema.NOCHE_CALIDA.iconPack)
        assertEquals(IconTheme.GLASS_WHITE, NexoTema.AMANECER.iconPack)
        assertEquals(IconTheme.ENAMEL_BLUE, NexoTema.ESMALTE.iconPack)
    }

    @Test fun selectorStagesSelectionUntilApplyAndCancelDoesNotPersist() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = loadIconSelectorEntries(context)
        val target = entries.first { it.embeddedStyle != null }
        var applied: IconSelectorEntry? = null
        var dismissals = 0
        lateinit var host: ComposeView
        composeRule.activityRule.scenario.onActivity { activity ->
            host = ComposeView(activity).apply {
                setContent {
                    IconSelectorDialog(
                        entries, selectedId = null, onSelect = { applied = it },
                        onDismiss = { dismissals++ }, routeTag = "staging"
                    )
                }
            }
            activity.addContentView(host, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        try {
            composeRule.onNodeWithTag("unified-icon-selector-list-staging").performScrollToNode(hasTestTag("icon-entry-select-staging-${target.id}"))
            composeRule.onNodeWithTag("icon-entry-select-staging-${target.id}").assertExists().performClick()
            composeRule.waitForIdle()
            assertNull("Tapping a pack must not persist before Aplicar", applied)
            composeRule.onNodeWithTag("icon-selector-cancel-staging").assertExists().performClick()
            assertNull("Cancelar must not persist the staged pack", applied)
            assertEquals("Cancelar invokes onDismiss once", 1, dismissals)
            composeRule.onNodeWithTag("icon-entry-select-staging-${target.id}").performClick()
            composeRule.onNodeWithTag("icon-selector-apply-staging").assertExists().assertIsEnabled().performClick()
            assertEquals("Aplicar persists the staged pack", target.id, applied?.id)
        } finally {
            composeRule.activityRule.scenario.onActivity { activity -> (host.parent as? ViewGroup)?.removeView(host) }
        }
    }

    @Test fun sharedSelectorShowsFullTextAndBothRoutesUseSameCatalog() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = loadIconSelectorEntries(context)
        val oneRouteIds = entries.map { it.id }.toSet()
        val otherRouteIds = loadIconSelectorEntries(context).map { it.id }.toSet()
        assertEquals(oneRouteIds, otherRouteIds)
        lateinit var host: ComposeView
        composeRule.activityRule.scenario.onActivity { activity ->
            host = ComposeView(activity).apply {
                setContent { IconSelectorDialog(entries, selectedId = null, onSelect = {}, onDismiss = {}, routeTag = "test") }
            }
            activity.addContentView(host, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        try {
            entries.forEach { entry ->
                val actionTag = "icon-entry-select-test-${entry.id}"
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-title-${entry.id}"))
                composeRule.onNodeWithTag("icon-entry-title-${entry.id}").assertExists().assertIsDisplayed()
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-thumbnail-${entry.id}-0"))
                composeRule.onNodeWithTag("icon-entry-thumbnail-${entry.id}-0").assertExists()
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag(actionTag))
                composeRule.onNodeWithTag(actionTag).assertExists()
            }
            composeRule.onNodeWithTag("icon-selector-trademark-disclaimer-test").assertExists()
            entries.forEach { entry ->
                val actionTag = "icon-entry-select-test-${entry.id}"
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-title-${entry.id}"))
                val title = composeRule.onNodeWithTag("icon-entry-title-${entry.id}").fetchSemanticsNode().config
                assertTrue("${entry.id} title is exposed as a complete semantic string", title.toString().contains(entry.title))
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-subtitle-${entry.id}"))
                composeRule.onNodeWithTag("icon-entry-subtitle-${entry.id}").assertExists().assertTextContains(entry.subtitle)
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag(actionTag))
                composeRule.onNodeWithTag(actionTag).assertTextContains("Tocar para elegir")
                composeRule.onNodeWithTag("icon-selector-apply-test").assertExists().assertTextContains("Aplicar")
            }
        } finally {
            composeRule.activityRule.scenario.onActivity { (host.parent as? ViewGroup)?.removeView(host) }
        }
    }

    @Test fun bothSettingsRoutesRenderTheSameUnifiedIdsIncludingLiquidGlass() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sharedIds = loadIconSelectorEntries(context).map { it.id }.toSet()
        assertTrue("installed ADW packs are listed", sharedIds.isNotEmpty())
        assertEquals("phone original plus four bundled treatments are listed", 5, sharedIds.count { !it.startsWith("adw:") })
        assertTrue(sharedIds.contains("system"))
        assertEquals(setOf("dark_glass_embedded", "white_glass", "enamel_blue_embedded", "liquid_glass_icons"), EmbeddedIconPackCatalog.packs.map { it.style.id }.toSet())
        assertTrue(EmbeddedIconPackCatalog.packs.all { sharedIds.contains(it.style.id) })
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-open-icons").performClick()
        composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("icon-selector-loaded-settings").fetchSemanticsNodes().isNotEmpty() }
        sharedIds.forEach { id ->
            composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$id"))
            composeRule.onNodeWithTag("unified-icon-entry-$id").assertExists()
        }
        composeRule.onNodeWithTag("unified-icon-selector-dialog-settings").assertExists()
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performTouchInput { swipeDown() }
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performTouchInput { swipeDown() }
        composeRule.onNodeWithTag("unified-icon-selector-dialog-settings").performTouchInput { swipeDown() }
        composeRule.onNodeWithTag("unified-icon-selector-dialog-settings").performTouchInput { swipeDown() }
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.onNodeWithTag("settings-edit-home").performClick()
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.onNodeWithTag("configure-home-icons").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-home").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("icon-selector-loaded-home").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("icon-pack-settings").assertExists()
        sharedIds.forEach { id ->
            composeRule.onNodeWithTag("icon-pack-settings").performScrollToNode(hasTestTag("unified-icon-entry-$id"))
            composeRule.onNodeWithTag("unified-icon-entry-$id").assertExists()
        }
        composeRule.onNodeWithTag("unified-icon-selector-dialog-home").assertExists()
    }

    @Test fun selectingAdwFixturePersistsAcrossActivityRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = IconPackRepository(context.packageManager)
        val fixture = repo.installedPacks(forceReload = true).firstOrNull { it.packageName == InstrumentationRegistry.getInstrumentation().context.packageName }
        assertNotNull(fixture)
        val prefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldEmbedded = prefs.getString("selected_embedded_style", null)
        val oldAdw = prefs.getString("selected_adw_package", null)
        try {
            assertTrue(IconSelectorStore.selectAdw(context, fixture!!.packageName))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            assertEquals("adw:${fixture.packageName}", IconSelectorStore.selectedId(context))
            assertEquals(fixture.packageName, IconSelectorStore.selectedAdwPackage(context))
        } finally {
            prefs.edit().clear().apply {
                if (oldEmbedded != null) putString("selected_embedded_style", oldEmbedded)
                if (oldAdw != null) putString("selected_adw_package", oldAdw)
            }.commit()
        }
    }

    @Test fun selectingBundledPackPersistsAcrossRecreationAndSystemRestoresPhoneIcons() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldValues = prefs.all.toMap()
        val themes = context.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val oldTheme = themes.getString(NexoTemasStore.KEY_THEME, null)
        val oldPack = themes.getString(NexoTemasStore.KEY_PACK, null)
        try {
            val activeTheme = NexoTemasStore.selectedThemeId(context)
            assertTrue(IconSelectorStore.selectEmbedded(context, EmbeddedIconStyle.WHITE_GLASS, IconTheme.CREMA_MARINO))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            assertEquals("white_glass", selectedIconSelectorId(context, NexoTemasStore.selectedIconPack(context)))
            assertEquals("manual icon-only selection preserves current theme", activeTheme, NexoTemasStore.selectedThemeId(context))
            assertTrue(IconSelectorStore.selectSystem(context))
            assertEquals("system", selectedIconSelectorId(context, NexoTemasStore.selectedIconPack(context)))
        } finally {
            prefs.edit().clear().commit()
            prefs.edit().apply { oldValues.forEach { (key, value) -> when (value) {
                is String -> putString(key, value); is Boolean -> putBoolean(key, value); is Int -> putInt(key, value)
                is Long -> putLong(key, value); is Float -> putFloat(key, value); is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
            } } }.commit()
            themes.edit().apply { if (oldTheme == null) remove(NexoTemasStore.KEY_THEME) else putString(NexoTemasStore.KEY_THEME, oldTheme)
                if (oldPack == null) remove(NexoTemasStore.KEY_PACK) else putString(NexoTemasStore.KEY_PACK, oldPack) }.commit()
        }
    }

    @Test fun externalFixtureDiscoveryAndMissingMappingKeepOriginalDrawable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = IconPackRepository(context.packageManager)
        val pack = repository.installedPacks(forceReload = true).firstOrNull { it.packageName == InstrumentationRegistry.getInstrumentation().context.packageName }
        assertNotNull("test ADW pack fixture is discovered", pack)
        val original = android.graphics.drawable.ColorDrawable(0xFF234567.toInt())
        val missing = android.content.Intent(android.content.Intent.ACTION_MAIN).setComponent(android.content.ComponentName("example.unmapped", "example.unmapped.Launcher"))
        assertTrue("missing component falls back to original drawable", repository.resolveIcon(pack!!, missing, original) === original)
    }

    @Test fun applyingACompleteThemeClearsManualAdwSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixturePackage = InstrumentationRegistry.getInstrumentation().context.packageName
        val themePrefs = context.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val legacyPrefs = context.getSharedPreferences("nexo_icon_settings", 0)
        val selectorPrefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldTheme = themePrefs.getString(NexoTemasStore.KEY_THEME, null)
        val oldPack = themePrefs.getString(NexoTemasStore.KEY_PACK, null)
        val oldLegacy = legacyPrefs.getString("theme", null)
        val oldSelector = selectorPrefs.all.toMap()
        try {
            assertTrue(IconSelectorStore.selectAdw(context, fixturePackage))
            assertEquals("adw:$fixturePackage", IconSelectorStore.selectedId(context))
            assertTrue(NexoTemasStore.applyTheme(context, NexoTema.ESMALTE))
            assertEquals(IconTheme.ENAMEL_BLUE, NexoTemasStore.selectedIconPack(context))
            assertEquals("esmalte", NexoTemasStore.selectedThemeId(context))
            assertNull("complete theme clears the manual ADW selection", IconSelectorStore.selectedId(context))
            assertEquals("enamel_blue_embedded", selectedIconSelectorId(context, IconTheme.ENAMEL_BLUE))
            assertTrue(NexoTemasStore.applyIconPackOnly(context, IconTheme.GLASS_WHITE))
            assertEquals("esmalte", NexoTemasStore.selectedThemeId(context))
            assertEquals(IconTheme.GLASS_WHITE, NexoTemasStore.selectedIconPack(context))
        } finally {
            themePrefs.edit().apply {
                if (oldTheme == null) remove(NexoTemasStore.KEY_THEME) else putString(NexoTemasStore.KEY_THEME, oldTheme)
                if (oldPack == null) remove(NexoTemasStore.KEY_PACK) else putString(NexoTemasStore.KEY_PACK, oldPack)
            }.commit()
            legacyPrefs.edit().apply { if (oldLegacy == null) remove("theme") else putString("theme", oldLegacy) }.commit()
            selectorPrefs.edit().clear().apply {
                oldSelector.forEach { (key, value) -> when (value) {
                    is String -> putString(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                } }
            }.commit()
        }
    }
    @Test fun enamelBlueHasProfessionalBlueGradientAndPreservesWhiteArtwork() {
        val glyph = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(glyph).drawLine(
            60f, 130f, 132f, 130f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                strokeWidth = 8f
            },
        )
        try {
            val rendered = renderMappedBitmap(EmbeddedIconStyle.ENAMEL_BLUE, glyph, tintWhite = false).asAndroidBitmap()
            val upper = rendered.getPixel(96, 25)
            val lower = rendered.getPixel(96, 170)
            val upperLightness = android.graphics.Color.red(upper) + android.graphics.Color.green(upper) + android.graphics.Color.blue(upper)
            val lowerLightness = android.graphics.Color.red(lower) + android.graphics.Color.green(lower) + android.graphics.Color.blue(lower)
            assertTrue("enamel has a visible, smooth light-to-deep-blue gradient", upperLightness > lowerLightness + 35)
            assertTrue("enamel remains blue rather than gray", android.graphics.Color.blue(lower) > android.graphics.Color.red(lower))
            val glyphPixel = rendered.getPixel(96, 117)
            assertTrue("white artwork remains bright", android.graphics.Color.red(glyphPixel) > 240 && android.graphics.Color.green(glyphPixel) > 240 && android.graphics.Color.blue(glyphPixel) > 240)
        } finally {
            glyph.recycle()
        }
    }

    @Test fun whiteFlatKeepsArtworkVisibleWithTranslucentContrastBacking() {
        val glyph = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(glyph).drawLine(
            60f, 96f, 132f, 96f,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                strokeWidth = 8f
            },
        )
        try {
            val rendered = renderMappedBitmap(EmbeddedIconStyle.WHITE_FLAT, glyph, tintWhite = false).asAndroidBitmap()
            val backing = rendered.getPixel(18, 96)
            assertTrue("translucent dark backing is present", android.graphics.Color.alpha(backing) in 140..165)
            assertTrue("backing remains dark enough for contrast", android.graphics.Color.red(backing) < 40 && android.graphics.Color.green(backing) < 50 && android.graphics.Color.blue(backing) < 70)
            val glyphPixel = rendered.getPixel(96, 96)
            assertTrue("white glyph remains unchanged and bright", android.graphics.Color.red(glyphPixel) > 240 && android.graphics.Color.green(glyphPixel) > 240 && android.graphics.Color.blue(glyphPixel) > 240)
        } finally {
            glyph.recycle()
        }
    }

    @Test fun metaAiAndThreadsKeepPackCoverageAndStyledOriginalFallback() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val meta = IconPackAssets.mappingFor(context, "com.facebook.stella")
        assertNotNull(meta)
        assertNull("Meta AI has no Arcticons mapping; Pack 1 must not substitute another collection", mappedIconAsset(EmbeddedIconStyle.WHITE_FLAT, meta!!))
        assertEquals("metaai", meta.simple)
        assertEquals("meta-ai", meta.logo)
        assertNotNull(IconPackAssets.glyph(context, "si", "metaai"))
        assertEquals("threads", IconPackAssets.mappingFor(context, "com.instagram.barcelona")?.simple)
        assertNotNull(IconPackAssets.glyph(context, "si", "threads"))
        val original = context.getDrawable(R.drawable.nexo_launcher_foreground)!!
        val rendered = renderEmbeddedPackIcon(context, original, EmbeddedIconStyle.WHITE_FLAT, "com.facebook.stella", "Meta AI").asAndroidBitmap()
        val expected = original.toBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        assertTrue("Meta AI keeps the original art while applying the selected Pack 1 tile", !expected.sameAs(rendered))
        val corner = rendered.getPixel(18, 96)
        assertTrue("Meta AI receives Pack 1's dark contrast backing", android.graphics.Color.alpha(corner) > 80)
        expected.recycle()
    }

    @Test fun unmappedAppLabelFindsBundledArcticonsGlyph() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("brick-blast", IconPackAssets.labelMappedName(context, "arc", "Brick Blast"))
        assertEquals("clash-royale", IconPackAssets.labelMappedName(context, "arc", "Clash Royale"))
        assertEquals("pizza-ready", IconPackAssets.labelMappedName(context, "arc", "Pizza Ready"))
    }

    @Test fun missingArtworkKeepsOriginalArtInsideEachSelectedPackTreatment() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertNull(IconPackAssets.labelMappedName(context, "arc", "zzzzunknownapplication"))
        assertNull(IconPackAssets.labelMappedName(context, "si", "zzzzunknownapplication"))
        val icon = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        icon.eraseColor(android.graphics.Color.RED)
        android.graphics.Canvas(icon).drawCircle(64f, 64f, 34f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE })
        val original = android.graphics.drawable.BitmapDrawable(context.resources, icon)
        val expected = original.toBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            listOf(EmbeddedIconStyle.ENAMEL_BLUE, EmbeddedIconStyle.DARK_GLASS, EmbeddedIconStyle.WHITE_GLASS, EmbeddedIconStyle.LIQUID_GLASS).forEach { style ->
                val rendered = renderEmbeddedPackIcon(context, original, style, "org.example.zzzzunknownapplication", "zzzzunknownapplication").asAndroidBitmap()
                assertTrue("$style keeps the installed artwork but applies its tile", !expected.sameAs(rendered))
                val tileProbe = if (style == EmbeddedIconStyle.WHITE_GLASS) rendered.getPixel(168, 65) else rendered.getPixel(8, 96)
                assertTrue("$style has a visible pack tile at an interior probe", android.graphics.Color.alpha(tileProbe) > 80)
                if (style == EmbeddedIconStyle.WHITE_GLASS) {
                    assertTrue("Blanco uses the warm ivory cushion surface", android.graphics.Color.red(tileProbe) - android.graphics.Color.blue(tileProbe) >= 14)
                }
                val center = rendered.getPixel(96, 96)
                assertTrue("$style preserves visible installed artwork", android.graphics.Color.alpha(center) > 80)
            }
        } finally { expected.recycle(); icon.recycle() }
    }

}
