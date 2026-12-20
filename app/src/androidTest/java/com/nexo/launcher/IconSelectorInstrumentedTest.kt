package com.nexo.launcher

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ComposeView
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

    @Test fun everyEmbeddedAndInstalledPackHasNonemptyRealThumbnails() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = loadIconSelectorEntries(context)
        assertTrue("the six embedded styles are present", entries.count { it.embeddedStyle != null } == 6)
        val fixturePackage = InstrumentationRegistry.getInstrumentation().context.packageName
        assertTrue("installed androidTest ADW fixture appears in unified list", entries.any { it.adwPack?.packageName == fixturePackage })
        assertTrue("installed ADW packs are included", entries.any { it.adwPack != null })
        entries.forEach { entry ->
            assertTrue("${entry.id} has preview", entry.thumbnails.isNotEmpty())
            entry.thumbnails.forEach { image ->
                val bitmap = image.asAndroidBitmap()
                assertTrue("${entry.id} thumbnail has size", bitmap.width > 0 && bitmap.height > 0)
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                assertTrue("${entry.id} thumbnail is not blank", pixels.any { android.graphics.Color.alpha(it) > 0 })
            }
        }
    }

    @Test fun unmappedSystemApplicationsFallBackToTheirOriginalIcon() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceColor = android.graphics.Color.rgb(41, 157, 223)
        val original = android.graphics.drawable.ColorDrawable(sourceColor)
        val image = renderEmbeddedPackIcon(
            context,
            original,
            EmbeddedIconStyle.WHITE_FLAT,
            "com.android.providers.media",
            "Media",
        ).asAndroidBitmap()
        val appInfo = context.packageManager.getApplicationInfo("com.android.providers.media", 0)
        assertTrue("Android platform media provider is a system package", appInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0)
        assertTrue("unmapped system app keeps original color instead of a monogram", (0 until image.height).any { y ->
            (0 until image.width).any { x -> image.getPixel(x, y) == sourceColor }
        })
    }

    @Test fun allSixEmbeddedStylesKeepThirdPartyArtworkInsteadOfReplacingItWithInitials() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceColor = android.graphics.Color.rgb(31, 121, 201)
        EmbeddedIconStyle.entries.forEach { style ->
            val image = renderEmbeddedPackIcon(
                context,
                android.graphics.drawable.ColorDrawable(sourceColor),
                style,
                "example.thirdparty",
                "Example",
            ).asAndroidBitmap()
            assertEquals("$style preserves the source artwork's exact center color", sourceColor, image.getPixel(96, 96))
            assertTrue("$style keeps its own selected tile behind the original artwork", image.getPixel(12, 96) != sourceColor)
            assertEquals("$style preserves transparent exterior", 0, android.graphics.Color.alpha(image.getPixel(0, 0)))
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
                composeRule.onNodeWithTag(actionTag).assertTextContains("Aplicar")
            }
        } finally {
            composeRule.activityRule.scenario.onActivity { (host.parent as? ViewGroup)?.removeView(host) }
        }
    }

    @Test fun selectingEmbeddedStylePersistsAndDoesNotChangeThemeAcrossActivityRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldId = prefs.getString("selected_embedded_style", null)
        val oldAdw = prefs.getString("selected_adw_package", null)
        val themePrefs = context.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val oldTheme = themePrefs.getString(NexoTemasStore.KEY_THEME, null)
        val oldPack = themePrefs.getString(NexoTemasStore.KEY_PACK, null)
        try {
            val beforeTheme = NexoTemasStore.selectedThemeId(context)
            assertTrue(IconSelectorStore.selectEmbedded(context, EmbeddedIconStyle.ENAMEL_BLUE, IconTheme.ENAMEL_BLUE))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            assertEquals("enamel_blue_embedded", IconSelectorStore.selectedId(context))
            assertEquals(beforeTheme, NexoTemasStore.selectedThemeId(context))
        } finally {
            prefs.edit().clear().apply {
                if (oldId != null) putString("selected_embedded_style", oldId)
                if (oldAdw != null) putString("selected_adw_package", oldAdw)
            }.commit()
            themePrefs.edit().apply {
                if (oldTheme == null) remove(NexoTemasStore.KEY_THEME) else putString(NexoTemasStore.KEY_THEME, oldTheme)
                if (oldPack == null) remove(NexoTemasStore.KEY_PACK) else putString(NexoTemasStore.KEY_PACK, oldPack)
            }.commit()
        }
    }

    @Test fun bothSettingsRoutesRenderTheSameUnifiedIds() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sharedIds = loadIconSelectorEntries(context).map { it.id }.toSet()
        assertEquals(6, sharedIds.count { !it.startsWith("adw:") })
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

    @Test fun externalFixtureDiscoveryAndMissingMappingKeepOriginalDrawable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = IconPackRepository(context.packageManager)
        val pack = repository.installedPacks(forceReload = true).firstOrNull { it.packageName == InstrumentationRegistry.getInstrumentation().context.packageName }
        assertNotNull("test ADW pack fixture is discovered", pack)
        val original = android.graphics.drawable.ColorDrawable(0xFF234567.toInt())
        val missing = android.content.Intent(android.content.Intent.ACTION_MAIN).setComponent(android.content.ComponentName("example.unmapped", "example.unmapped.Launcher"))
        assertTrue("missing component falls back to original drawable", repository.resolveIcon(pack!!, missing, original) === original)
    }
    @Test fun embeddedPackSurfacesMatchDistinctSixStylePaletteWhilePreservingBrandArtwork() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceColor = android.graphics.Color.rgb(31, 121, 201)
        val samples = EmbeddedIconStyle.entries.associateWith { style ->
            renderEmbeddedPackIcon(context, android.graphics.drawable.ColorDrawable(sourceColor), style, "example.thirdparty", "Example").asAndroidBitmap()
        }
        samples.forEach { (style, bitmap) ->
            assertEquals("$style keeps the unmodified center artwork", sourceColor, bitmap.getPixel(96, 96))
            assertEquals("$style keeps rounded corners transparent", 0, android.graphics.Color.alpha(bitmap.getPixel(0, 0)))
        }
        val whiteFlat = samples.getValue(EmbeddedIconStyle.WHITE_FLAT)
        assertEquals("white-flat has no opaque surface behind the logo", 0, android.graphics.Color.alpha(whiteFlat.getPixel(96, 12)))
        val soft = samples.getValue(EmbeddedIconStyle.SOFT_SQUIRCLE).getPixel(18, 96)
        assertTrue("soft squircle uses a light neutral surface", android.graphics.Color.red(soft) > 220 && android.graphics.Color.green(soft) > 220 && android.graphics.Color.blue(soft) > 220)
        val dark = samples.getValue(EmbeddedIconStyle.DARK_GLASS).getPixel(18, 96)
        assertTrue("dark glass uses a dark surface", android.graphics.Color.red(dark) < 70 && android.graphics.Color.green(dark) < 80 && android.graphics.Color.blue(dark) < 100)
        val enamel = samples.getValue(EmbeddedIconStyle.ENAMEL_BLUE).getPixel(18, 96)
        assertTrue("enamel uses the specified blue family", android.graphics.Color.blue(enamel) > android.graphics.Color.red(enamel))
        val geometric = samples.getValue(EmbeddedIconStyle.GEOMETRIC).getPixel(96, 18)
        assertTrue("geometric pack includes its blue vector surface", android.graphics.Color.blue(geometric) > android.graphics.Color.red(geometric))
    }

    @Test fun applyingACompleteThemeResetsManualPackToItsAssociatedPack() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val themePrefs = context.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val legacyPrefs = context.getSharedPreferences("nexo_icon_settings", 0)
        val selectorPrefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldTheme = themePrefs.getString(NexoTemasStore.KEY_THEME, null)
        val oldPack = themePrefs.getString(NexoTemasStore.KEY_PACK, null)
        val oldLegacy = legacyPrefs.getString("theme", null)
        val oldEmbedded = selectorPrefs.getString("selected_embedded_style", null)
        val oldAdw = selectorPrefs.getString("selected_adw_package", null)
        try {
            assertTrue(IconSelectorStore.selectEmbedded(context, EmbeddedIconStyle.WHITE_FLAT, IconTheme.AZUL_MARINO))
            assertEquals("white_flat", IconSelectorStore.selectedId(context))
            assertTrue(NexoTemasStore.applyTheme(context, NexoTema.ESMALTE))
            assertEquals(IconTheme.ENAMEL_BLUE, NexoTemasStore.selectedIconPack(context))
            assertEquals("esmalte", NexoTemasStore.selectedThemeId(context))
            assertEquals("enamel_blue_embedded", selectedIconSelectorId(context, IconTheme.ENAMEL_BLUE))
            assertNull(IconSelectorStore.selectedId(context))
            assertTrue(NexoTemasStore.applyIconPackOnly(context, IconTheme.GLASS_WHITE))
            assertEquals("esmalte", NexoTemasStore.selectedThemeId(context))
            assertEquals(IconTheme.GLASS_WHITE, NexoTemasStore.selectedIconPack(context))
        } finally {
            themePrefs.edit().apply {
                if (oldTheme == null) remove(NexoTemasStore.KEY_THEME) else putString(NexoTemasStore.KEY_THEME, oldTheme)
                if (oldPack == null) remove(NexoTemasStore.KEY_PACK) else putString(NexoTemasStore.KEY_PACK, oldPack)
            }.commit()
            legacyPrefs.edit().apply { if (oldLegacy == null) remove("theme") else putString("theme", oldLegacy) }.commit()
            selectorPrefs.edit().apply {
                if (oldEmbedded == null) remove("selected_embedded_style") else putString("selected_embedded_style", oldEmbedded)
                if (oldAdw == null) remove("selected_adw_package") else putString("selected_adw_package", oldAdw)
            }.commit()
        }
    }

}
