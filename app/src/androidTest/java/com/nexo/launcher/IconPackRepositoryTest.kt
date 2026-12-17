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
        mappings.forEach { (appPackage, activityName) ->
            val intent = Intent(Intent.ACTION_MAIN).setComponent(ComponentName(appPackage, activityName))
            val drawable = pack.loadIcon(intent)
            assertNotNull("Expected a drawable for mapped package $appPackage", drawable)
            assertTrue("Mapped drawable must have real dimensions: $appPackage", drawable!!.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
        }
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
