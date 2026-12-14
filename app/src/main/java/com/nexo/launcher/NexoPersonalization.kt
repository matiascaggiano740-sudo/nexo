package com.nexo.launcher

import android.content.Context
import androidx.compose.ui.graphics.Color

enum class NexoAccent(val key: String, val title: String, val color: Color) {
    DORADO("dorado", "Dorado", Color(0xFFD6AE70)),
    TERRACOTA("terracota", "Terracota", Color(0xFFC87B5E)),
    BRONCE("bronce", "Bronce", Color(0xFFB08D57)),
    ARENA("arena", "Arena", Color(0xFFD9C19A)),
    ROSA_VIEJO("rosa_viejo", "Rosa viejo", Color(0xFFC99A8B));

    companion object {
        fun fromKey(key: String?): NexoAccent = entries.firstOrNull { it.key == key } ?: DORADO
    }
}

enum class NexoHeaderMode(val key: String, val title: String) {
    CLOCK_ONLY("clock_only", "Solo hora"),
    CLOCK_DATE("clock_date", "Hora y fecha"),
    CLOCK_WEATHER("clock_weather", "Hora, fecha y clima");

    companion object {
        fun fromKey(key: String?): NexoHeaderMode = entries.firstOrNull { it.key == key } ?: CLOCK_WEATHER
    }
}

enum class NexoFolderGlass(val key: String, val title: String) {
    OSCURO("oscuro", "Vidrio oscuro"),
    BLANCO("blanco", "Vidrio blanco");

    companion object {
        fun fromKey(key: String?): NexoFolderGlass = entries.firstOrNull { it.key == key } ?: OSCURO
    }
}

enum class NexoSwipeSpeed(val key: String, val title: String) {
    SUAVE("suave", "Suave"),
    NORMAL("normal", "Normal"),
    RAPIDO("rapido", "Rápido");

    companion object {
        fun fromKey(key: String?): NexoSwipeSpeed = entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

data class NexoPersonalization(
    val accent: NexoAccent = NexoAccent.DORADO,
    val wallpaperDim: Float = 0.15f,
    val wallpaperWarmTint: Float = 0.10f,
    val headerMode: NexoHeaderMode = NexoHeaderMode.CLOCK_WEATHER,
    val showLabels: Boolean = true,
    val dockVisible: Boolean = true,
    val dockCount: Int = 5,
    val folderGlass: NexoFolderGlass = NexoFolderGlass.OSCURO,
    val swipeSpeed: NexoSwipeSpeed = NexoSwipeSpeed.NORMAL
)

fun loadPersonalization(ctx: Context): NexoPersonalization {
    val p = ctx.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE)
    return NexoPersonalization(
        accent = NexoAccent.fromKey(p.getString("accent", "dorado")),
        wallpaperDim = p.getFloat("wallpaper_dim", 0.15f).coerceIn(0f, 0.6f),
        wallpaperWarmTint = p.getFloat("wallpaper_warm", 0.10f).coerceIn(0f, 0.4f),
        headerMode = NexoHeaderMode.fromKey(p.getString("header_mode", "clock_weather")),
        showLabels = p.getBoolean("show_labels", true),
        dockVisible = p.getBoolean("dock_visible", true),
        dockCount = p.getInt("dock_count", 5).coerceIn(3, 6),
        folderGlass = NexoFolderGlass.fromKey(p.getString("folder_glass", "oscuro")),
        swipeSpeed = NexoSwipeSpeed.fromKey(p.getString("swipe_speed", "normal"))
    )
}

fun savePersonalization(ctx: Context, value: NexoPersonalization) {
    ctx.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE).edit()
        .putString("accent", value.accent.key)
        .putFloat("wallpaper_dim", value.wallpaperDim)
        .putFloat("wallpaper_warm", value.wallpaperWarmTint)
        .putString("header_mode", value.headerMode.key)
        .putBoolean("show_labels", value.showLabels)
        .putBoolean("dock_visible", value.dockVisible)
        .putInt("dock_count", value.dockCount)
        .putString("folder_glass", value.folderGlass.key)
        .putString("swipe_speed", value.swipeSpeed.key)
        .apply()
}

