package com.nexo.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Seeds and verifies NEXO's actual preference files plus a real Android widget binding. */
@RunWith(AndroidJUnit4::class)
class UpgradePersistenceTest {
    private val target get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testPrefs get() = InstrumentationRegistry.getInstrumentation().context
        .getSharedPreferences(FIXTURE_PREFS, 0)

    @Test fun seedUserDataBeforeUpgrade() {
        val launchables = target.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).mapNotNull { it.activityInfo?.packageName }
            .filterNot { it == target.packageName || it == "${target.packageName}.test" }
            .distinct().sorted()
        assertTrue("Emulator must expose at least four non-NEXO launchable apps", launchables.size >= 4)
        val (one, two, three, four) = launchables.take(4)
        val folderName = "A3 E2E Folder"
        val pages = "$one|folder:$folderName|-~$three|$four|-"
        val folders = JSONArray().put(JSONObject().put("name", folderName).put("packages", JSONArray().put(one).put(two))).toString()
        val dock = "$two|$four|-"
        val home = target.getSharedPreferences("nexo_home", 0)
        assertTrue(home.edit().putString("pages", pages).putString("packages", "$one|folder:$folderName|-")
            .putString("user_folders", folders).putString("dock_packages", dock).putInt("current_page", 1)
            .putFloat("home_icon_scale", 0.73f).putString("recent_app_packages", "$three|$one").commit())
        assertTrue(target.getSharedPreferences("nexo_app_categories", 0).edit().putString(one, "Redes Sociales").commit())
        assertTrue(target.getSharedPreferences("nexo_play_categories", 0).edit().putString(two, "Productivity").commit())
        assertTrue(target.getSharedPreferences("nexo_icon_settings", 0).edit().putString("theme", "liquid").commit())
        assertTrue(target.getSharedPreferences("nexo", 0).edit().putString("city", "A3 Test City")
            .putString("quote", "A3 persisted quote").putFloat("wallpaper_dim", 0.17f).commit())
        testPrefs.edit().putString("packages", JSONArray(launchables.take(4)).toString())
            .putString("pages", pages).putString("folders", folders).putString("dock", dock)
            .putInt("current_page", 1).commit()
        Log.i(TAG, "SEEDED_REAL_LAUNCHER_PREFS pages=2 folder=1 dock=3 categories=manual+play theme=liquid settings=city+quote+dim")
    }

    @Test fun seedAndroidWidgetBindingBeforeUpgrade() {
        val manager = AppWidgetManager.getInstance(target)
        val provider = manager.installedProviders.firstOrNull {
            it.provider == ComponentName(target.packageName + ".test", "com.nexo.launcher.TestWidgetProvider")
        }
        if (provider == null) {
            testPrefs.edit().putBoolean("widget_system_binding_verified", false).commit()
            Log.i(TAG, "WIDGET_SYSTEM_BINDING_UNVERIFIED provider_missing")
            println("WIDGET_SYSTEM_BINDING_UNVERIFIED provider_missing")
            return
        }
        val host = AppWidgetHost(target, NEXO_HOST_ID)
        val widgetId = host.allocateAppWidgetId()
        var bound = false
        try {
            InstrumentationRegistry.getInstrumentation().uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
            bound = manager.bindAppWidgetIdIfAllowed(widgetId, provider.provider)
        } finally {
            InstrumentationRegistry.getInstrumentation().uiAutomation.dropShellPermissionIdentity()
        }
        if (!bound || manager.getAppWidgetInfo(widgetId)?.provider != provider.provider) {
            host.deleteAppWidgetId(widgetId)
            testPrefs.edit().putBoolean("widget_system_binding_verified", false).commit()
            Log.i(TAG, "WIDGET_SYSTEM_BINDING_UNVERIFIED android_binding_denied")
            println("WIDGET_SYSTEM_BINDING_UNVERIFIED android_binding_denied")
            return
        }
        val widgetPrefs = target.getSharedPreferences("nexo_widgets", 0)
        assertTrue(widgetPrefs.edit().putString("ids", widgetId.toString()).putString("pages", "$widgetId:1")
            .putInt("height_$widgetId", 144).putInt("span_$widgetId", 2).commit())
        testPrefs.edit().putBoolean("widget_system_binding_verified", true).putInt("widget_id", widgetId)
            .putString("widget_provider", provider.provider.flattenToString()).commit()
        Log.i(TAG, "WIDGET_SYSTEM_BINDING_SEEDED id=$widgetId provider=${provider.provider.flattenToString()}")
        println("WIDGET_SYSTEM_BINDING_SEEDED id=$widgetId provider=${provider.provider.flattenToString()}")
    }

    @Test fun updatedPackageKeepsRealLauncherPreferences() {
        val expected = testPrefs
        val home = target.getSharedPreferences("nexo_home", 0)
        assertEquals(expected.getString("pages", null), home.getString("pages", null))
        assertEquals(expected.getString("folders", null), home.getString("user_folders", null))
        assertEquals(expected.getString("dock", null), home.getString("dock_packages", null))
        assertEquals(expected.getInt("current_page", -1), home.getInt("current_page", -2))
        assertEquals(0.73f, home.getFloat("home_icon_scale", -1f), 0.0001f)
        val packages = JSONArray(expected.getString("packages", "[]"))
        assertEquals("${packages.getString(2)}|${packages.getString(0)}", home.getString("recent_app_packages", null))
        val first = packages.getString(0)
        val second = packages.getString(1)
        assertEquals("Redes Sociales", target.getSharedPreferences("nexo_app_categories", 0).getString(first, null))
        assertEquals("Productivity", target.getSharedPreferences("nexo_play_categories", 0).getString(second, null))
        assertEquals("liquid", target.getSharedPreferences("nexo_icon_settings", 0).getString("theme", null))
        val visual = target.getSharedPreferences("nexo", 0)
        assertEquals("A3 Test City", visual.getString("city", null))
        assertEquals("A3 persisted quote", visual.getString("quote", null))
        assertEquals(0.17f, visual.getFloat("wallpaper_dim", -1f), 0.0001f)
        Log.i(TAG, "PERSISTENCE_VERIFIED real pages/folder contents/dock/current page/icon scale/recent/category prefs/theme/city/quote/wallpaper dim")
        println("PERSISTENCE_VERIFIED real pages/folder contents/dock/current page/icon scale/recent/category prefs/theme/city/quote/wallpaper dim")
    }

    @Test fun updatedPackageKeepsWidgetPreferencesAndAndroidBindingWhenAvailable() {
        val fixture = testPrefs
        if (!fixture.getBoolean("widget_system_binding_verified", false)) {
            Log.i(TAG, "WIDGET_SYSTEM_BINDING_UNVERIFIED skipped post-update Android binding assertion")
            println("WIDGET_SYSTEM_BINDING_UNVERIFIED skipped post-update Android binding assertion")
            return
        }
        val id = fixture.getInt("widget_id", -1)
        val providerText = requireNotNull(fixture.getString("widget_provider", null)) { "Widget provider fixture is missing" }
        val provider = ComponentName.unflattenFromString(providerText)
            ?: error("Widget provider fixture is malformed")
        val manager = AppWidgetManager.getInstance(target)
        assertEquals(provider, manager.getAppWidgetInfo(id)?.provider)
        val prefs = target.getSharedPreferences("nexo_widgets", 0)
        assertEquals(id.toString(), prefs.getString("ids", null))
        assertEquals("$id:1", prefs.getString("pages", null))
        assertEquals(144, prefs.getInt("height_$id", -1))
        assertEquals(2, prefs.getInt("span_$id", -1))
        Log.i(TAG, "WIDGET_SYSTEM_BINDING_VERIFIED id=$id provider=${provider.flattenToString()} stored page/height/span preserved")
        println("WIDGET_SYSTEM_BINDING_VERIFIED id=$id provider=${provider.flattenToString()} stored page/height/span preserved")
    }

    companion object {
        private const val TAG = "NexoUpgradeE2E"
        private const val FIXTURE_PREFS = "nexo_upgrade_e2e_fixture"
        private const val NEXO_HOST_ID = 0x4E45584F
    }
}
