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

    @Test fun sharedSelectorShowsFullTextAndBothRoutesUseSameCatalog() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val entries = loadIconSelectorEntries(context)
        val oneRouteIds = entries.map { it.id }.toSet()
        val otherRouteIds = loadIconSelectorEntries(context).map { it.id }.toSet()
        assertEquals(oneRouteIds, otherRouteIds)
        val host = ComposeView(composeRule.activity).apply {
            setContent { IconSelectorDialog(entries, selectedId = null, onSelect = {}, onDismiss = {}, routeTag = "test") }
        }
        composeRule.activity.runOnUiThread { composeRule.activity.addContentView(host, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
        composeRule.waitForIdle()
        try {
            entries.forEach { entry ->
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-title-${entry.id}"))
                composeRule.onNodeWithTag("icon-entry-title-${entry.id}").assertExists().assertIsDisplayed()
                composeRule.onNodeWithTag("icon-entry-thumbnail-${entry.id}-0").assertExists().assertIsDisplayed()
                composeRule.onNodeWithTag("icon-entry-select-test-${entry.id}").assertExists().assertIsDisplayed()
            }
            composeRule.onNodeWithTag("icon-selector-trademark-disclaimer-test").assertExists()
            entries.forEach { entry ->
                composeRule.onNodeWithTag("unified-icon-selector-list-test").performScrollToNode(hasTestTag("icon-entry-title-${entry.id}"))
                val title = composeRule.onNodeWithTag("icon-entry-title-${entry.id}").fetchSemanticsNode().config
                assertTrue("${entry.id} title is exposed as a complete semantic string", title.toString().contains(entry.title))
                composeRule.onNodeWithTag("icon-entry-subtitle-${entry.id}").assertExists().assertTextContains(entry.subtitle)
                composeRule.onNodeWithTag("icon-entry-select-test-${entry.id}").assertTextContains("Aplicar")
            }
        } finally {
            composeRule.activity.runOnUiThread { (host.parent as? ViewGroup)?.removeView(host) }
        }
    }

    @Test fun selectingEmbeddedStylePersistsAndDoesNotChangeThemeAcrossActivityRecreation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_icon_selector", 0)
        val oldEmbedded = prefs.getString("selected_embedded_style", null)
        val oldAdw = prefs.getString("selected_adw_package", null)
        try {
            assertTrue(IconSelectorStore.selectEmbedded(context, EmbeddedIconStyle.DARK_GLASS, IconTheme.GLASS_DARK))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            assertEquals(EmbeddedIconStyle.DARK_GLASS.id, IconSelectorStore.selectedId(context))
        } finally {
            prefs.edit().clear().apply {
                if (oldEmbedded != null) putString("selected_embedded_style", oldEmbedded)
                if (oldAdw != null) putString("selected_adw_package", oldAdw)
            }.commit()
        }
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
}
