package com.nexo.launcher

import android.content.Context
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/** Versioned, portable subset of NEXO's user-owned launcher layout and settings. */
object LauncherBackup {
    private const val VERSION = 1

    data class Restored(
        val pages: List<List<String>>,
        val dock: List<String>,
        val folders: List<Pair<String, List<String>>>,
        val widgetSpecs: JSONArray,
        val city: String,
        val quote: String,
        val homeIconScale: Float
    )

    fun export(context: Context, activity: MainActivity?): String {
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val pagesRaw = home.getString("pages", "").orEmpty()
        val pages = if (pagesRaw.isBlank()) listOf(home.getString("packages", "").orEmpty())
            else pagesRaw.split("~")
        val widgets = JSONArray()
        activity?.hostedWidgetIds?.forEach { id ->
            val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id) ?: return@forEach
            widgets.put(JSONObject()
                .put("provider", info.provider.flattenToString())
                .put("package", info.provider.packageName)
                .put("page", activity.hostedWidgetPages[id] ?: 0)
                .put("heightDp", activity.widgetHeightDp(id))
                .put("widthSpan", activity.widgetColumnSpan(id))
                .put("cell", activity.hostedWidgetCells[id] ?: JSONObject.NULL))
        }
        val legacyCategories = context.getSharedPreferences("nexo_app_categories", Context.MODE_PRIVATE)
        val assignments = context.getSharedPreferences("nexo_drawer_assignments", Context.MODE_PRIVATE)
        val customCategories = context.getSharedPreferences("nexo_drawer_categories", Context.MODE_PRIVATE)
        val visual = context.getSharedPreferences("nexo", Context.MODE_PRIVATE)
        val catJson = JSONObject()
        legacyCategories.all.forEach { (key, value) -> if (value is String) catJson.put(key, value) }
        val drawerAssignmentsJson = JSONObject()
        assignments.all.forEach { (key, value) -> if (value is String) drawerAssignmentsJson.put(key, value) }
        val drawerCategoriesJson = runCatching {
            JSONArray(customCategories.getString("categories", "[]")).let { stored ->
                JSONArray().also { exported ->
                    (0 until stored.length()).map { stored.optString(it).trim() }
                        .filter(String::isNotBlank).distinct().forEach(exported::put)
                }
            }
        }.getOrDefault(JSONArray())
        val folderRaw = home.getString("user_folders", "[]").orEmpty()
        val photoData = portablePhoto(context, visual.getString("photo", null))
            ?: visual.getString("photo_backup_b64", null)
        return JSONObject()
            .put("format", "com.nexo.launcher.backup")
            .put("version", VERSION)
            .put("home", JSONObject()
                .put("pages", JSONArray(pages))
                .put("dock", home.getString("dock_packages", "").orEmpty())
                .put("folders", JSONArray(folderRaw)))
            .put("settings", JSONObject()
                .put("city", visual.getString("city", ""))
                .put("quote", visual.getString("quote", DEFAULT_QUOTE))
                .put("wallpaperDim", visual.getFloat("wallpaper_dim", 0.04f))
                .put("homeIconScale", home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE))
                .put("photoJpegBase64", photoData ?: JSONObject.NULL)
                .put("manualCategories", catJson)
                .put("drawerAssignments", drawerAssignmentsJson)
                .put("drawerCategories", drawerCategoriesJson)
                .put("iconTheme", savedIconTheme(context).key)
                .put("hiddenApps", JSONArray(readHiddenAppPackages(context).sorted()))
                .put("homeGridGapDp", home.getFloat("home_grid_gap_dp", 8f))
                .put("swipeUpAction", home.getString("swipe_up_action", "drawer"))
                .put("swipeDownAction", home.getString("swipe_down_action", "none")))
            .put("widgets", widgets)
            .put("notes", JSONObject()
                .put("wallpaper", "Android manages the live system wallpaper; its image is not included. NEXO's overlay preference is included.")
                .put("widgets", "Widget provider, page, grid position, height and supported width span are recorded. Android widget IDs/configuration cannot be transferred; widgets without a matching active instance must be added and configured again."))
            .toString(2)
    }

    @Throws(JSONException::class)
    fun parse(text: String): JSONObject {
        require(text.length <= 2_000_000) { "El archivo de respaldo es demasiado grande." }
        val root = JSONObject(text)
        require(root.optString("format") == "com.nexo.launcher.backup") { "Este archivo no es un respaldo de NEXO." }
        require(root.optInt("version", -1) == VERSION) { "La versión de este respaldo no es compatible." }
        val home = root.getJSONObject("home")
        val pages = home.getJSONArray("pages")
        require(pages.length() in 1..50) { "El respaldo no tiene páginas válidas." }
        for (index in 0 until pages.length()) {
            val page = pages.getString(index)
            require(page.split('|').size <= 28 && page.length <= 8192) { "Una página del respaldo no es válida." }
        }
        require(home.getJSONArray("folders").length() <= 200) { "El respaldo tiene demasiadas carpetas." }
        val photo = root.optJSONObject("settings")?.optString("photoJpegBase64", "") ?: ""
        require(photo.length <= 1_700_000) { "La imagen del respaldo supera el tamaño permitido." }
        return root
    }

    fun read(context: Context, uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri) ?: error("No se pudo leer el archivo")
        return stream.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 2_000_000) { "El archivo de respaldo es demasiado grande." }
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }

    fun restore(context: Context, root: JSONObject): Restored {
        val homeData = root.getJSONObject("home")
        val pagesJson = homeData.getJSONArray("pages")
        val pages = (0 until pagesJson.length()).map { i ->
            val raw = pagesJson.getString(i)
            if (raw.isBlank()) emptyList() else raw.split('|')
        }
        val savedDock = homeData.optString("dock", "")
        val values = if (savedDock.isBlank()) emptyList() else savedDock.split('|').map { it.ifBlank { "-" } }
        val dock = values.take(4) + List((4 - values.size).coerceAtLeast(0)) { "-" }
        val foldersJson = homeData.getJSONArray("folders")
        val folders = (0 until foldersJson.length()).mapNotNull { i ->
            val obj = foldersJson.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            val pkgs = obj.optJSONArray("packages") ?: JSONArray()
            val list = (0 until pkgs.length()).mapNotNull { j -> pkgs.optString(j).takeIf(String::isNotBlank) }
            if (name.isBlank() || list.isEmpty()) null else name to list
        }
        val pagesRaw = pages.joinToString("~") { it.joinToString("|") }
        val foldersRaw = JSONArray().also { arr -> folders.forEach { (name, pkgs) ->
            arr.put(JSONObject().put("name", name).put("packages", JSONArray(pkgs)))
        } }.toString()

        val settings = root.optJSONObject("settings") ?: JSONObject()
        val homePreferences = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val restoredIconScale = (if (settings.has("homeIconScale")) {
            settings.optDouble("homeIconScale", DEFAULT_HOME_ICON_SCALE.toDouble()).toFloat()
        } else {
            homePreferences.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE)
        }).coerceIn(0f, 1f)
        homePreferences.edit()
            .putString("pages", pagesRaw)
            .putString("packages", pages.firstOrNull().orEmpty().joinToString("|"))
            .putString("dock_packages", dock.joinToString("|"))
            .putString("user_folders", foldersRaw)
            .putFloat("home_icon_scale", restoredIconScale).apply()

        if (settings.has("iconTheme")) {
            val theme = IconTheme.fromKey(settings.optString("iconTheme", "original"))
            context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).edit().putString("theme", theme.key).apply()
        }
        val city = settings.optString("city", "")
        val quote = settings.optString("quote", DEFAULT_QUOTE)
        val photoData = settings.optString("photoJpegBase64", "").takeIf { it.isNotBlank() && it != "null" }
        context.getSharedPreferences("nexo", Context.MODE_PRIVATE).edit()
            .putString("city", city)
            .putString("quote", quote)
            .putFloat("wallpaper_dim", settings.optDouble("wallpaperDim", 0.04).toFloat().coerceIn(0f, 0.30f))
            .putString("photo", "")
            .putString("photo_backup_b64", photoData).apply()
        val hiddenApps = settings.optJSONArray("hiddenApps")
        if (hiddenApps != null) {
            val packages = (0 until hiddenApps.length()).mapNotNull { index -> hiddenApps.optString(index).takeIf(String::isNotBlank) }.toSet()
            context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE).edit().putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, packages).apply()
        }
        val homeEditor = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE).edit()
        if (settings.has("homeGridGapDp")) homeEditor.putFloat("home_grid_gap_dp", settings.optDouble("homeGridGapDp", 8.0).toFloat().coerceIn(4f, 14f))
        if (settings.has("swipeUpAction")) homeEditor.putString("swipe_up_action", settings.optString("swipeUpAction", "drawer").takeIf { it in setOf("drawer", "none") } ?: "drawer")
        if (settings.has("swipeDownAction")) homeEditor.putString("swipe_down_action", settings.optString("swipeDownAction", "none").takeIf { it in setOf("settings", "none") } ?: "none")
        homeEditor.apply()
        val assignments = context.getSharedPreferences("nexo_drawer_assignments", Context.MODE_PRIVATE)
        val customCategories = context.getSharedPreferences("nexo_drawer_categories", Context.MODE_PRIVATE)
        if (settings.has("drawerAssignments")) {
            val assignmentJson = settings.optJSONObject("drawerAssignments") ?: JSONObject()
            val assignmentEditor = assignments.edit().clear()
            assignmentJson.keys().forEach { packageName ->
                assignmentJson.optString(packageName).takeIf(String::isNotBlank)?.let { assignmentEditor.putString(packageName, it) }
            }
            assignmentEditor.apply()
        }
        if (settings.has("drawerCategories")) {
            val categoryJson = settings.optJSONArray("drawerCategories") ?: JSONArray()
            val categories = (0 until categoryJson.length()).mapNotNull { categoryJson.optString(it).trim().takeIf(String::isNotBlank) }.distinct()
            customCategories.edit().putString("categories", JSONArray(categories).toString()).apply()
        }
        // Version-1 backups used manualCategories. Import them only when the modern
        // organizer stores are still empty; never replace current assignments/categories.
        val existingCustomCategories = runCatching {
            JSONArray(customCategories.getString("categories", "[]")).let { stored ->
                (0 until stored.length()).mapNotNull { stored.optString(it).trim().takeIf(String::isNotBlank) }.toSet()
            }
        }.getOrElse { setOf("__unreadable_existing_categories__") }
        if (!settings.has("drawerAssignments") && !settings.has("drawerCategories") && settings.has("manualCategories") &&
            assignments.all.isEmpty() && existingCustomCategories.isEmpty()) {
            val legacyMap = settings.optJSONObject("manualCategories") ?: JSONObject()
            val assignmentEditor = assignments.edit()
            val importedLabels = mutableSetOf<String>()
            legacyMap.keys().forEach { packageName ->
                legacyMap.optString(packageName).trim().takeIf(String::isNotBlank)?.let { category ->
                    assignmentEditor.putString(packageName, drawerCategoryKey(category))
                    importedLabels += category
                }
            }
            assignmentEditor.apply()
            if (importedLabels.isNotEmpty()) {
                val stored = runCatching { JSONArray(customCategories.getString("categories", "[]")) }.getOrDefault(JSONArray())
                val merged = (0 until stored.length()).map { stored.optString(it).trim() }.filter(String::isNotBlank).toMutableSet()
                merged.addAll(importedLabels)
                customCategories.edit().putString("categories", JSONArray(merged.toList()).toString()).apply()
                val oldCustomPrefs = context.getSharedPreferences("nexo_custom_categories", Context.MODE_PRIVATE)
                val oldMerged = oldCustomPrefs.getStringSet("names", emptySet()).orEmpty().toMutableSet().apply { addAll(importedLabels) }
                oldCustomPrefs.edit().putStringSet("names", oldMerged).apply()
            }
        }
        return Restored(pages, dock, folders, root.optJSONArray("widgets") ?: JSONArray(), city, quote, restoredIconScale)
    }

    private fun drawerCategoryKey(name: String): String {
        val normalized = Normalizer.normalize(name.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return normalized.replace(Regex("[^a-z0-9]+"), "_").trim('_').take(48)
    }

    private fun portablePhoto(context: Context, uriText: String?): String? {
        if (uriText.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriText)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1280) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return null
            val output = java.io.ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
            bitmap.recycle()
            val bytes = output.toByteArray()
            if (bytes.size > 1_200_000) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }
}
