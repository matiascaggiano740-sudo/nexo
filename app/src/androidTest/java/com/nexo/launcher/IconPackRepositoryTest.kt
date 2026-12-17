package com.nexo.launcher

import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconPackRepositoryTest {
    @Test
    fun discoversInstalledAdwFixtureAndLoadsThreeMappedRealPackages() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val testPackage = instrumentation.context.packageName
        val repository = IconPackRepository(instrumentation.targetContext.packageManager)
        val pack = repository.installedPacks(forceReload = true).firstOrNull { it.packageName == testPackage }
        assertNotNull("Installed androidTest ADW fixture must be detected", pack)
        pack!!
        assertEquals("adw:$testPackage", pack.id)

        val mappings = listOf(
            "com.whatsapp" to "com.whatsapp.Main",
            "com.instagram.android" to "com.instagram.android.activity.MainTabActivity",
            "com.spotify.music" to "com.spotify.music.MainActivity",
        )
        val resourceContext = instrumentation.context
        val diagnostics = mappings.map { (appPackage, activityName) ->
            val drawableName = when (appPackage) {
                "com.whatsapp" -> "fixture_whatsapp"
                "com.instagram.android" -> "fixture_instagram"
                else -> "fixture_spotify"
            }
            val resourceId = resourceContext.resources.getIdentifier(drawableName, "drawable", testPackage)
            val raw = if (resourceId != 0) runCatching { resourceContext.resources.getDrawable(resourceId, null) }.getOrNull() else null
            val intent = Intent(Intent.ACTION_MAIN).setComponent(ComponentName(appPackage, activityName))
            val drawable = pack.loadIcon(intent)
            "package=$appPackage component=$activityName resourceName=$drawableName resourceId=$resourceId raw=${raw?.javaClass?.name}:${raw?.intrinsicWidth}x${raw?.intrinsicHeight} loaded=${drawable?.javaClass?.name}:${drawable?.intrinsicWidth}x${drawable?.intrinsicHeight}"
        }
        diagnostics.forEach { android.util.Log.i("NexoAdwFixtureDiagnostic", it) }
        assertEquals("All mapped fixture drawables must resolve with real dimensions: ${diagnostics.joinToString(" | ")}", 0, diagnostics.count { it.contains("loaded=null:") || !Regex("loaded=[^:]+:[1-9][0-9]*x[1-9][0-9]*$").containsMatchIn(it) })
        val resources = pack.reader.getAllIconResources()
        assertEquals("Fixture appfilter must expose three mappings", 3, resources.size)
    }

    @Test
    fun missingMappingReturnsExactOriginalDrawable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val repository = IconPackRepository(instrumentation.targetContext.packageManager)
        val pack = repository.installedPacks(forceReload = true).firstOrNull { it.packageName == instrumentation.context.packageName }
        assertNotNull("Installed androidTest ADW fixture must be detected", pack)
        val original = ColorDrawable(0xFF123456.toInt())
        val missing = Intent(Intent.ACTION_MAIN).setComponent(ComponentName("example.unmapped", "example.unmapped.Launcher"))
        assertSame("Unmapped app falls back without transforming the original", original, repository.resolveIcon(pack!!, missing, original))
    }
}
