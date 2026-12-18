package com.nexo.launcher

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray

internal data class NexoWallpaper(
    val id: String,
    val title: String,
    val resourceId: Int? = null,
    val assetPath: String? = null
)

internal object NexoWallpaperCatalog {
    const val SYSTEM_ID = "system"
    private val bundled = listOf(
        NexoWallpaper("nexo_wall_1", "NEXO 1", R.drawable.nexo_wall_1),
        NexoWallpaper("nexo_wall_2", "NEXO 2", R.drawable.nexo_wall_2),
        NexoWallpaper("nexo_wall_3", "NEXO 3", R.drawable.nexo_wall_3),
        NexoWallpaper("nexo_wall_4", "NEXO 4", R.drawable.nexo_wall_4),
        NexoWallpaper("nexo_wall_5", "NEXO 5", R.drawable.nexo_wall_5),
        NexoWallpaper("nexo_wall_6", "NEXO 6", R.drawable.nexo_wall_6)
    )

    private fun imported(context: Context): List<NexoWallpaper> = runCatching {
        val json = context.assets.open("wallpapers/catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("id").takeIf { it.matches(Regex("drive-[A-Za-z0-9_-]{10,}")) } ?: return@mapNotNull null
            val title = item.optString("name").trim().takeIf { it.isNotEmpty() && it.length <= 120 } ?: return@mapNotNull null
            val path = item.optString("asset").takeIf { it.startsWith("wallpapers/") && !it.contains("..") } ?: return@mapNotNull null
            if (context.assets.list("wallpapers").orEmpty().none { it == path.substringAfterLast('/') }) return@mapNotNull null
            NexoWallpaper(id, title, assetPath = path)
        }
    }.getOrDefault(emptyList())

    fun all(context: Context): List<NexoWallpaper> = bundled + imported(context)
    fun persistedId(wallpaperId: String): String = "nexo:$wallpaperId"
    fun find(context: Context, id: String): NexoWallpaper? = all(context).firstOrNull { it.id == id.removePrefix("nexo:") }
    fun title(context: Context, id: String): String = when {
        id == SYSTEM_ID -> "Fondo del sistema"
        id == "photo" -> "Tu foto"
        else -> find(context, id)?.title ?: "Fondo del sistema"
    }
    fun normalize(context: Context, stored: String?): String {
        if (stored == null || stored == SYSTEM_ID || stored == "photo") return stored ?: SYSTEM_ID
        val candidate = stored.removePrefix("nexo:")
        return if (find(context, candidate) != null) persistedId(candidate) else SYSTEM_ID
    }
    fun selected(context: Context): String = normalize(
        context,
        context.getSharedPreferences("nexo_appearance", Context.MODE_PRIVATE).getString("wallpaper_id", SYSTEM_ID)
    )
    fun load(context: Context, id: String): ImageBitmap? {
        val wallpaper = find(context, id) ?: return null
        val bitmap = if (wallpaper.resourceId != null) {
            BitmapFactory.decodeResource(context.resources, wallpaper.resourceId)
        } else {
            context.assets.open(wallpaper.assetPath!!).use { BitmapFactory.decodeStream(it) }
        }
        return bitmap?.asImageBitmap()
    }
}
