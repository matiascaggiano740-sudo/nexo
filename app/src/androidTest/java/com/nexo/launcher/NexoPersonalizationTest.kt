package com.nexo.launcher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoPersonalizationTest {
    @Test fun settingsPersistAndClampAcrossReload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE).edit().clear().commit()
        val chosen = NexoPersonalization(
            accent = NexoAccent.TERRACOTA,
            wallpaperDim = 0.42f,
            wallpaperWarmTint = 0.25f,
            headerMode = NexoHeaderMode.CLOCK_DATE,
            showLabels = false,
            dockVisible = false,
            dockCount = 6,
            folderGlass = NexoFolderGlass.BLANCO,
            swipeSpeed = NexoSwipeSpeed.RAPIDO
        )
        savePersonalization(context, chosen)
        assertEquals(chosen, loadPersonalization(context))
        val prefs = context.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE)
        prefs.edit().putFloat("wallpaper_dim", 8f).putFloat("wallpaper_warm", -2f).putInt("dock_count", 99).commit()
        val clamped = loadPersonalization(context)
        assertEquals(0.6f, clamped.wallpaperDim, 0.0001f)
        assertEquals(0f, clamped.wallpaperWarmTint, 0.0001f)
        assertEquals(6, clamped.dockCount)
    }

    @Test fun unknownKeysFallBackToWarmNexoDefaults() {
        assertEquals(NexoAccent.DORADO, NexoAccent.fromKey("electric_blue"))
        assertEquals(NexoHeaderMode.CLOCK_WEATHER, NexoHeaderMode.fromKey("rotating_phrase"))
        assertEquals(NexoFolderGlass.OSCURO, NexoFolderGlass.fromKey("neon"))
        assertEquals(NexoSwipeSpeed.NORMAL, NexoSwipeSpeed.fromKey("instant"))
    }

    @Test fun wallpaperCatalogShowsOnlyUserProvidedNamesAndKeepsSystemOption() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expected = listOf(
            "Amanecer en la montaña",
            "La piedra y la luz",
            "Paloma de vidrio líquido",
            "Columna de luz en el desierto",
            "Olivo esmalte sobre crema"
        )
        val wallpapers = NexoWallpaperCatalog.all(context)
        assertEquals(expected, wallpapers.map { it.title })
        assertTrue(wallpapers.none { it.title.matches(Regex("NEXO [0-9]+")) })
        assertEquals("Fondo del sistema", NexoWallpaperCatalog.title(context, NexoWallpaperCatalog.SYSTEM_ID))
        assertEquals(NexoWallpaperCatalog.SYSTEM_ID, NexoWallpaperCatalog.normalize(context, "nexo:nexo_wall_1"))
    }

    @Test fun iconSettingsKeepOriginalPackageKeysUnchanged() {
        assertEquals("original", IconTheme.ORIGINAL.key)
        assertEquals("Sistema", IconTheme.ORIGINAL.title)
        assertEquals("glass_white", IconTheme.GLASS_WHITE.key)
        assertEquals("Blanco Relieve", IconTheme.GLASS_WHITE.title)
        assertEquals("glass_dark", IconTheme.GLASS_DARK.key)
        assertEquals("Negro Neón", IconTheme.GLASS_DARK.title)
    }
}
