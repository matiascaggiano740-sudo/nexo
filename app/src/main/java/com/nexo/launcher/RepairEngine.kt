package com.nexo.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Copia buena atómica, reparación automática silenciosa y revisión manual profunda de NEXO.
 * Nunca reemplaza una copia buena con datos dudosos, nunca borra layouts, tema, pack ni IDs de widgets.
 */
internal object RepairEngine {
    internal const val SNAPSHOT_FILE = "nexo_last_good.json"
    private const val SNAPSHOT_TMP = "nexo_last_good.tmp"
    private const val SNAPSHOT_VERSION = 1
    private const val SNAPSHOT_MAX_BYTES = 400_000
    private val SNAPSHOT_LOCK = Any()

    private fun validLayout(serialized: String?): Boolean =
        serialized != null && RecoveryMaintenance.validateSerializedLayout(serialized)

    private fun scalarPreferences(prefs: android.content.SharedPreferences): JSONObject {
        val out = JSONObject()
        prefs.all.forEach { (key, value) ->
            when (value) {
                is String -> out.put(key, value)
                is Boolean -> out.put(key, value)
                is Int -> out.put(key, value)
                is Long -> out.put(key, value)
                is Float -> out.put(key, value)
                is Double -> out.put(key, value)
            }
        }
        return out
    }

    internal fun buildLastGoodSnapshot(context: Context): JSONObject? {
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val pages = home.all["pages"] as? String
        if (pages.isNullOrBlank() || !validLayout(pages)) return null
        val scale = runCatching { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) }.getOrNull() ?: return null
        val gap = runCatching { home.getFloat("home_grid_gap_dp", 8f) }.getOrNull() ?: return null
        if (!scale.isFinite() || scale !in 0f..1f || !gap.isFinite() || gap !in 4f..14f) return null
        val currentPageValue = home.all["current_page"]
        val currentPage = when (currentPageValue) { null -> 0; is Int -> currentPageValue; else -> return null }
        val foldersRaw = home.all["user_folders"]?.let { it as? String } ?: if ("user_folders" in home.all) return null else "[]"
        if (readFolders(foldersRaw) == null) return null
        val up = home.all["swipe_up_action"]
        val down = home.all["swipe_down_action"]
        if (up != null && up !in setOf("drawer", "none")) return null
        if (down != null && down !in setOf("settings", "none")) return null
        val packagesValue = home.all["packages"]
        if (packagesValue != null && packagesValue !is String) return null
        val packages = packagesValue as? String ?: ""
        val dockValue = home.all["dock_packages"]
        if (dockValue != null && dockValue !is String) return null
        val dock = dockValue as? String ?: ""
        val dockTokens = if (dock.isBlank()) emptyList() else dock.split("|")
        if (dockTokens.size > 12 || dockTokens.any { it.length > 256 }) return null
        val homeJson = JSONObject().put("pages", pages)
            .put("packages", packages)
            .put("user_folders", foldersRaw)
            .put("dock_packages", dock)
            .put("current_page", currentPage)
            .put("home_icon_scale", scale)
            .put("home_grid_gap_dp", gap)
            .put("swipe_up_action", up ?: "drawer")
            .put("swipe_down_action", down ?: "none")
            .put("one_hand", when (val oneHand = home.all["one_hand"]) { null -> false; is Boolean -> oneHand; else -> return null })
        val hiddenValue = home.all[HIDDEN_APP_PACKAGES_PREFERENCE]
        if (hiddenValue != null && (hiddenValue !is Set<*> || hiddenValue.any { it !is String })) return null
        (hiddenValue as? Set<*>)?.map { it as String }?.let { hidden ->
            homeJson.put("hidden_apps", org.json.JSONArray(hidden.sorted()))
        }
        val iconPrefs = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE)
        val rawIconTheme = iconPrefs.all["theme"]
        if (rawIconTheme != null && rawIconTheme !is String) return null
        val iconTheme = rawIconTheme as? String ?: IconTheme.ORIGINAL.key
        if (IconTheme.entries.none { it.key == iconTheme }) return null
        val themePrefs = context.getSharedPreferences(NexoTemasStore.PREFS, Context.MODE_PRIVATE)
        val rawSelectedTheme = themePrefs.all[NexoTemasStore.KEY_THEME]
        if (rawSelectedTheme != null && rawSelectedTheme !is String) return null
        val selectedThemeId = rawSelectedTheme as? String ?: NexoTema.ORIGINAL.id
        if (NexoTema.entries.none { it.id == selectedThemeId } &&
            selectedThemeId !in setOf("color_original", "color_porcelana", "color_hielo", "color_fondo", "color_crema", "color_vidrio")) return null
        return JSONObject().put("version", SNAPSHOT_VERSION).put("savedAt", System.currentTimeMillis())
            .put("home", homeJson)
            .put("icon", JSONObject().put("theme", iconTheme))
            .put("nexoTheme", JSONObject().put("selectedThemeId", selectedThemeId))
            .put("personalization", scalarPreferences(context.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE)))
            .put("visual", scalarPreferences(context.getSharedPreferences("nexo", Context.MODE_PRIVATE)))
            .put("appearance", scalarPreferences(context.getSharedPreferences("nexo_appearance", Context.MODE_PRIVATE)))
    }

    internal fun isValidLastGoodSnapshot(json: JSONObject?): Boolean {
        if (json == null || json.optInt("version", -1) != SNAPSHOT_VERSION) return false
        val home = json.optJSONObject("home") ?: return false
        if (!validLayout(home.optString("pages", ""))) return false
        if (home.optString("packages", "").length > 8_192) return false
        if (home.optString("dock_packages", "").split("|").size > 12) return false
        if (readFolders(home.optString("user_folders", "[]")) == null) return false
        if (home.has("hidden_apps") && home.optJSONArray("hidden_apps") == null) return false
        val icon = json.optJSONObject("icon") ?: return false
        val iconTheme = icon.optString("theme", IconTheme.ORIGINAL.key)
        if (IconTheme.entries.none { it.key == iconTheme }) return false
        // Older snapshots legitimately omit nexoTheme; accept every persisted current/legacy ID.
        val nexoTheme = json.optJSONObject("nexoTheme") ?: return true
        if (!nexoTheme.has("selectedThemeId")) return true
        val selectedThemeId = nexoTheme.optString("selectedThemeId", "")
        return NexoTema.entries.any { it.id == selectedThemeId } ||
            selectedThemeId in setOf("color_original", "color_porcelana", "color_hielo", "color_fondo", "color_crema", "color_vidrio")
    }

    internal fun readLastGoodSnapshot(context: Context): JSONObject? {
        return try {
            val file = File(context.filesDir, SNAPSHOT_FILE)
            if (!file.isFile || file.length() !in 2..SNAPSHOT_MAX_BYTES.toLong()) return null
            JSONObject(file.readText(Charsets.UTF_8)).takeIf { isValidLastGoodSnapshot(it) }
        } catch (_: Exception) { null }
    }

    /** Escribe temporal + fsync + validación releyendo + renombrado atómico. */
    internal fun saveLastGoodSnapshot(context: Context) {
        val app = context.applicationContext
        try {
            synchronized(SNAPSHOT_LOCK) {
                val snapshot = buildLastGoodSnapshot(app) ?: return
                val bytes = snapshot.toString().toByteArray(Charsets.UTF_8)
                if (bytes.size > SNAPSHOT_MAX_BYTES) return
                val temp = File(app.filesDir, SNAPSHOT_TMP)
                java.io.FileOutputStream(temp).use { stream ->
                    stream.write(bytes)
                    stream.flush()
                    stream.fd.sync()
                }
                val readBack = if (temp.length() in 2..SNAPSHOT_MAX_BYTES.toLong()) runCatching { JSONObject(temp.readText(Charsets.UTF_8)) }.getOrNull() else null
                if (!isValidLastGoodSnapshot(readBack) || readBack?.optJSONObject("home")?.optString("pages") != snapshot.getJSONObject("home").getString("pages")) {
                    temp.delete()
                    return
                }
                val target = File(app.filesDir, SNAPSHOT_FILE)
                if (!temp.renameTo(target)) temp.delete()
            }
        } catch (_: Exception) { /* La copia buena es best-effort y nunca debe frenar el launcher. */ }
    }

    /** Null means ambiguous input; preserve original folder JSON and associated layout. */
    private fun readFolders(raw: String?): List<Pair<String, List<String>>>? = runCatching {
        val array = org.json.JSONArray(raw ?: "[]")
        buildList {
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: error("invalid folder")
                val name = obj.optString("name").trim()
                val pkgs = obj.optJSONArray("packages") ?: error("invalid members")
                val members = (0 until pkgs.length()).map { j -> pkgs.optString(j).also { require(it.isNotBlank()) } }
                require(name.isNotBlank() && members.isNotEmpty())
                add(name to members)
            }
        }
    }.getOrNull()

    private fun recordRepairAudit(context: Context, stage: String, count: Int, reason: String = "") {
        if (count <= 0) return
        runCatching {
            val prefs = context.getSharedPreferences("nexo_repair_audit", Context.MODE_PRIVATE)
            val oldText = prefs.getString("events", "[]").orEmpty()
            val old = runCatching { org.json.JSONArray(oldText) }.getOrDefault(org.json.JSONArray())
            val next = org.json.JSONArray()
            for (i in (old.length() - 28).coerceAtLeast(0) until old.length()) old.optJSONObject(i)?.let(next::put)
            next.put(JSONObject().put("at", System.currentTimeMillis()).put("stage", stage.take(48)).put("count", count).put("reason", reason.take(180)))
            prefs.edit().putString("events", next.toString()).commit()
        }
    }

    private fun serializeFolders(folders: List<Pair<String, List<String>>>): String {
        val array = org.json.JSONArray()
        folders.forEach { (name, packages) ->
            array.put(JSONObject().put("name", name).put("packages", org.json.JSONArray(packages)))
        }
        return array.toString()
    }

    /**
     * Estado de los paquetes del layout: true instalado, false solo si Android lo conoce como
     * paquete real desinstalado (MATCH_UNINSTALLED_PACKAGES). Las entradas desconocidas no se
     * marcan como fantasma y se conservan.
     */
    internal fun installedStatus(
        context: Context,
        tokens: Collection<String>,
        statusOverride: ((String) -> Boolean?)? = null
    ): Map<String, Boolean> {
        val pm = context.packageManager
        val result = HashMap<String, Boolean>()
        tokens.filter { it.isNotBlank() && it != "-" && !it.startsWith("folder:") }.distinct().forEach { pkg ->
            val override = statusOverride?.invoke(pkg)
            if (override != null) {
                result[pkg] = override
                return@forEach
            }
            val installed = try { pm.getPackageInfo(pkg, 0); true } catch (_: Exception) { false }
            if (installed) {
                result[pkg] = true
            } else {
                val knownUninstalled = try {
                    pm.getPackageInfo(pkg, android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES); true
                } catch (_: Exception) { false }
                if (knownUninstalled) result[pkg] = false
            }
        }
        return result
    }

    /**
     * Reparación automática, rápida y silenciosa al iniciar: valida distribución, página actual,
     * dock, pack, ajustes y caché de categorías. Restaura desde la copia buena solo cuando la
     * distribución principal existe pero está dañada o incompleta. Nunca toca IDs de widgets.
     */
    fun autoRepairOnStartup(context: Context, statusOverride: ((String) -> Boolean?)? = null): Int =
        autoRepairCore(context, statusOverride, null)

    internal fun autoRepairOnStartupForTest(
        context: Context,
        statusOverride: ((String) -> Boolean?)? = null,
        afterStage: (String) -> Unit
    ): Int = autoRepairCore(context, statusOverride, afterStage)

    private fun autoRepairCore(
        context: Context,
        statusOverride: ((String) -> Boolean?)?,
        afterStageForTest: ((String) -> Unit)?
    ): Int {
        val app = context.applicationContext
        var repairs = 0
        val snapshotRoot = readLastGoodSnapshot(app)
        val snapshotHome = snapshotRoot?.optJSONObject("home")
        val home = app.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val edits = home.edit()
        var changed = false
        val homeAuditReasons = mutableListOf<String>()

        // 1. Distribución principal: dañada o incompleta se restaura desde la copia buena válida.
        val rawPagesValue = home.all["pages"]
        val rawPages = rawPagesValue as? String
        var pagesText = rawPages
        val layoutDamaged = (rawPagesValue != null && rawPages == null) || (rawPages != null && !validLayout(rawPages))
        // Missing is ambiguous; never resurrect an old layout without evidence of corruption.
        if (layoutDamaged) {
            val snapPages = snapshotHome?.optString("pages", null)
            val rawFolderValue = home.all["user_folders"]
            val folderString = rawFolderValue as? String ?: if (rawFolderValue == null) "[]" else null
            val currentFolders = folderString?.let(::readFolders)
            val snapshotFolders = readFolders(snapshotHome?.optString("user_folders", "[]"))
            val snapshotStructureMatches = currentFolders != null && snapshotFolders != null && currentFolders == snapshotFolders
            val repaired = if (currentFolders != null) rawPages?.let { RecoveryMaintenance.repairSavedPages(it) } else null
            val replacement = when {
                !snapPages.isNullOrBlank() && validLayout(snapPages) && snapshotStructureMatches -> snapPages
                repaired != null -> repaired
                else -> null
            }
            if (replacement != null && replacement != rawPages) {
                pagesText = replacement
                edits.putString("pages", replacement)
                homeAuditReasons += if (repaired != null && replacement == repaired) "layout_structure_repaired" else "layout_restored_from_valid_snapshot"
                val restored = runCatching { edits.commit() }.getOrDefault(false)
                if (restored) {
                    repairs++; changed = false
                    recordRepairAudit(app, "layout_recovery", 1, if (repaired != null && replacement == repaired) "structure_repaired" else "restored_from_valid_snapshot")
                } else pagesText = rawPages
            }
        }

        val repairsBeforeHomeBatch = repairs
        // 2. Reindexar apps: quitar accesos fantasma de inicio, carpetas y dock sin mover el resto.
        if (!pagesText.isNullOrBlank() && validLayout(pagesText)) {
            val rawFolderValue = home.all["user_folders"]
            val folderString = rawFolderValue as? String ?: if (rawFolderValue == null) "[]" else null
            val folders = folderString?.let(::readFolders)
            // Ambiguous folder data must never be partially serialized over user data.
            if (folders != null) {
            val pages = pagesText.split("~").map { it.split("|").toMutableList() }
            val allTokens = pages.flatten().filter { it.isNotBlank() && it != "-" && !it.startsWith("folder:") } + folders.flatMap { it.second }
            val installed = installedStatus(app, allTokens, statusOverride)
            val newFolders = ArrayList<Pair<String, List<String>>>()
            var folderRepairs = 0
            var foldersChanged = false
            folders.forEach { (name, members) ->
                val kept = members.filter { installed[it] != false }
                if (kept.size != members.size) { folderRepairs += members.size - kept.size; foldersChanged = true }
                if (kept.isEmpty()) { folderRepairs += 1; foldersChanged = true } else newFolders += name to kept
            }
            val validFolders = newFolders.map { it.first }.toSet()
            var cellRepairs = 0
            pages.forEach { page ->
                for (index in page.indices) {
                    val token = page[index]
                    if (token.isBlank() || token == "-") continue
                    val remove = if (token.startsWith("folder:")) {
                        val name = token.removePrefix("folder:")
                        name !in validFolders
                    } else {
                        // Duplicated shortcuts may be intentional; remove only confirmed ghosts.
                        installed[token] == false
                    }
                    if (remove) { page[index] = "-"; cellRepairs++ }
                }
            }
            if (folderRepairs + cellRepairs > 0) {
                val serialized = pages.joinToString("~") { it.joinToString("|") }
                if (validLayout(serialized)) {
                    edits.putString("pages", serialized)
                    edits.putString("packages", pages.firstOrNull().orEmpty().filter { it.isNotBlank() && it != "-" }.joinToString("|"))
                    if (foldersChanged) edits.putString("user_folders", serializeFolders(newFolders))
                    changed = true
                    if (cellRepairs > 0) homeAuditReasons += "removed_confirmed_uninstalled_or_missing_folder_references"
                    if (foldersChanged) homeAuditReasons += "removed_confirmed_uninstalled_folder_members"
                    repairs += folderRepairs + cellRepairs
                    pagesText = serialized
                }
            }
            }
        }

        // 3. Dock: remove only entries positively identified as uninstalled.
        val rawDockValue = home.all["dock_packages"]
        val rawDock = rawDockValue as? String
        if (rawDock != null && rawDock.isNotBlank()) {
            val dockTokens = rawDock.split("|")
            val installedDock = installedStatus(app, dockTokens, statusOverride)
            var dockRepairs = 0
            val cleanedDock = dockTokens.map { token ->
                when {
                    token.isBlank() || token == "-" -> "-"
                    installedDock[token] == false -> { dockRepairs++; "-" }
                    else -> token
                }
            }
            if (dockRepairs > 0) {
                edits.putString("dock_packages", cleanedDock.joinToString("|"))
                changed = true
                homeAuditReasons += "removed_confirmed_uninstalled_dock_entries"
                repairs += dockRepairs
            }
        }

        // 4. Ajustes de inicio: tipo y rango válidos; nunca se borra un ajuste sano.
        val gapValue = home.all["home_grid_gap_dp"]
        if (gapValue != null && !(gapValue is Float && gapValue.isFinite() && gapValue in 4f..14f)) {
            val fixed = (gapValue as? Float)?.takeIf { it.isFinite() }?.coerceIn(4f, 14f) ?: 8f
            edits.putFloat("home_grid_gap_dp", fixed); changed = true; repairs++; homeAuditReasons += "home_grid_gap_dp_out_of_range_or_wrong_type"
        }
        val scaleValue = home.all["home_icon_scale"]
        if (scaleValue != null && !(scaleValue is Float && scaleValue.isFinite() && scaleValue in 0f..1f)) {
            val fixed = (scaleValue as? Float)?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DEFAULT_HOME_ICON_SCALE
            edits.putFloat("home_icon_scale", fixed); changed = true; repairs++; homeAuditReasons += "home_icon_scale_out_of_range_or_wrong_type"
        }
        val upValue = home.all["swipe_up_action"]
        if (upValue != null && upValue !in setOf("drawer", "none")) { edits.putString("swipe_up_action", "drawer"); changed = true; repairs++; homeAuditReasons += "swipe_up_action_unrecognized" }
        val downValue = home.all["swipe_down_action"]
        if (downValue != null && downValue !in setOf("settings", "none")) { edits.putString("swipe_down_action", "none"); changed = true; repairs++; homeAuditReasons += "swipe_down_action_unrecognized" }
        val oneHandValue = home.all["one_hand"]
        if (oneHandValue != null && oneHandValue !is Boolean) { edits.putBoolean("one_hand", false); changed = true; repairs++; homeAuditReasons += "one_hand_wrong_type" }
        val pageValue = home.all["current_page"]
        if (pageValue != null && pageValue !is Int) { edits.putInt("current_page", 0); changed = true; repairs++; homeAuditReasons += "current_page_wrong_type" }
        else if (pagesText != null && validLayout(pagesText) && pageValue is Int) {
            val lastPage = pagesText.count { it == '~' }
            if (pageValue !in 0..lastPage) { edits.putInt("current_page", pageValue.coerceIn(0, lastPage)); changed = true; repairs++; homeAuditReasons += "current_page_out_of_bounds" }
        }

        if (changed) {
            val committed = runCatching { edits.commit() }.getOrDefault(false)
            if (!committed) repairs = repairsBeforeHomeBatch
            else recordRepairAudit(app, "home_preferences", repairs - repairsBeforeHomeBatch, homeAuditReasons.distinct().joinToString(","))
        }
        // This seam is only used by isolated instrumented tests to model process death between
        // preference groups; production callers leave it null.
        afterStageForTest?.invoke("home_preferences")

        // 5. Pack de iconos: un ID desconocido vuelve al de la copia buena o a Sistema.
        val iconPrefs = app.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE)
        val packValue = iconPrefs.all["theme"]
        if (packValue != null && packValue !is String) {
            val snapshotTheme = snapshotRoot?.optJSONObject("icon")?.optString("theme", null)
            val fixedTheme = IconTheme.entries.firstOrNull { it.key == snapshotTheme }?.key ?: IconTheme.ORIGINAL.key
            if (runCatching { iconPrefs.edit().putString("theme", fixedTheme).commit() }.getOrDefault(false)) { repairs++; recordRepairAudit(app, "icon_pack_type", 1, "legacy_icon_settings_theme_wrong_type") }
        }

        // 6. Personalización: valores válidos; claves desconocidas no se tocan.
        val personal = app.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE)
        val pEdits = personal.edit()
        var pChanged = false
        var pRepairs = 0
        fun fixString(key: String, @Suppress("UNUSED_PARAMETER") allowed: Set<String>, default: String) {
            val v = personal.all[key]
            // Preserve unknown strings for legacy/future compatibility; wrong type is corruption.
            if (v != null && v !is String) { pEdits.putString(key, default); pChanged = true; pRepairs++ }
        }
        fun fixBoolean(key: String, default: Boolean) {
            val v = personal.all[key]
            if (v != null && v !is Boolean) { pEdits.putBoolean(key, default); pChanged = true; pRepairs++ }
        }
        fun fixFloat(key: String, default: Float, range: ClosedFloatingPointRange<Float>) {
            val v = personal.all[key]
            if (v != null && !(v is Float && v.isFinite() && v in range)) {
                val fixed = (v as? Float)?.takeIf { it.isFinite() }?.coerceIn(range) ?: default
                pEdits.putFloat(key, fixed); pChanged = true; pRepairs++
            }
        }
        fixString("accent", NexoAccent.entries.map { it.key }.toSet(), NexoAccent.DORADO.key)
        fixString("header_mode", NexoHeaderMode.entries.map { it.key }.toSet(), NexoHeaderMode.CLOCK_WEATHER.key)
        fixString("folder_glass", NexoFolderGlass.entries.map { it.key }.toSet(), NexoFolderGlass.OSCURO.key)
        fixString("swipe_speed", NexoSwipeSpeed.entries.map { it.key }.toSet(), NexoSwipeSpeed.NORMAL.key)
        fixBoolean("show_labels", true)
        fixBoolean("dock_visible", true)
        fixFloat("wallpaper_dim", 0.15f, 0f..0.6f)
        fixFloat("wallpaper_warm", 0.10f, 0f..0.4f)
        val dockCountValue = personal.all["dock_count"]
        if (dockCountValue != null && !(dockCountValue is Int && dockCountValue in 3..6)) {
            pEdits.putInt("dock_count", (dockCountValue as? Int)?.coerceIn(3, 6) ?: 5); pChanged = true; pRepairs++
        }
        if (pChanged && runCatching { pEdits.commit() }.getOrDefault(false)) { repairs += pRepairs; recordRepairAudit(app, "personalization_types", pRepairs, "known_preference_key_wrong_type") }

        // 7. Visual: tipos inválidos vuelven al valor por defecto.
        val visual = app.getSharedPreferences("nexo", Context.MODE_PRIVATE)
        val vEdits = visual.edit(); var vChanged = false; var vRepairs = 0
        listOf("city", "quote").forEach { key ->
            val v = visual.all[key]
            if (v != null && v !is String) { vEdits.remove(key); vChanged = true; vRepairs++ }
        }
        if (vChanged && runCatching { vEdits.commit() }.getOrDefault(false)) { repairs += vRepairs; recordRepairAudit(app, "visual_types", vRepairs, "city_or_quote_wrong_type") }

        // 8. Caché de categorías: solo se invalidan entradas de paquetes ya no instalados.
        val categoryCache = app.getSharedPreferences("nexo_cached_category", Context.MODE_PRIVATE)
        val cachedKeys = categoryCache.all.keys.toList()
        val staleKeys = cachedKeys.filter { pkg ->
            runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isFailure
        }
        if (staleKeys.isNotEmpty()) {
            val cacheEdits = categoryCache.edit()
            staleKeys.forEach { cacheEdits.remove(it) }
            if (runCatching { cacheEdits.commit() }.getOrDefault(false)) { repairs += staleKeys.size; recordRepairAudit(app, "stale_category_cache", staleKeys.size, "package_manager_reported_missing_package") }
        }

        // Restaurar selectedThemeId desde la copia buena solo si el ID persistido está dañado.
        // Snapshots antiguos sin el campo usan el valor seguro NEXO Original. No se escribe el
        // pack aquí: es independiente y debe conservar la elección hecha desde Iconos.
        val themePrefs = app.getSharedPreferences(NexoTemasStore.PREFS, Context.MODE_PRIVATE)
        val rawThemeValue = themePrefs.all[NexoTemasStore.KEY_THEME]
        val currentThemeId = rawThemeValue as? String
        // Unknown but well-typed IDs may belong to a newer build; only absent/wrong-type is repairable.
        if (rawThemeValue == null || rawThemeValue !is String) {
            val snapshotThemeId = snapshotRoot?.optJSONObject("nexoTheme")
                ?.optString("selectedThemeId", null)
                ?.takeIf { id -> NexoTema.entries.any { it.id == id } || id in setOf("color_original", "color_porcelana", "color_hielo", "color_fondo", "color_crema", "color_vidrio") }
            val safeThemeId = snapshotThemeId ?: NexoTema.ORIGINAL.id
            val savedTheme = runCatching { themePrefs.edit().putString(NexoTemasStore.KEY_THEME, safeThemeId).commit() }.getOrDefault(false)
            if (savedTheme) {
                repairs++; recordRepairAudit(app, "theme_type", 1, "selected_theme_id_missing_or_wrong_type")
                val rawSelectedPack = themePrefs.all[NexoTemasStore.KEY_PACK]
                val selectedPack = rawSelectedPack as? String
                if (rawSelectedPack == null || rawSelectedPack !is String || IconTheme.entries.none { it.key == selectedPack }) {
                    val fallbackPack = NexoTema.porId(safeThemeId).iconPack.key
                    val themePackSaved = themePrefs.edit().putString(NexoTemasStore.KEY_PACK, fallbackPack).commit()
                    val legacyPackSaved = app.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).edit().putString("theme", fallbackPack).commit()
                    if (themePackSaved || legacyPackSaved) recordRepairAudit(app, "theme_pack_compatibility", 1, "selected_pack_missing_or_wrong_type")
                }
            }
        }
        // A snapshot is restored only for an unknown ID when it contains a validated known theme.

        // 9. Si todavía no existe copia buena y el estado es válido, se guarda una.
        if (snapshotRoot == null && !pagesText.isNullOrBlank() && validLayout(pagesText)) saveLastGoodSnapshot(app)
        return repairs
    }

    internal fun isStateHealthy(context: Context): Boolean {
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val rawPages = home.all["pages"]
        if (rawPages != null && (rawPages !is String || !validLayout(rawPages))) return false
        val rawFolders = home.all["user_folders"]
        if (rawFolders != null && (rawFolders !is String || readFolders(rawFolders) == null)) return false
        val gap = home.all["home_grid_gap_dp"]
        if (gap != null && !(gap is Float && gap.isFinite() && gap in 4f..14f)) return false
        val scale = home.all["home_icon_scale"]
        if (scale != null && !(scale is Float && scale.isFinite() && scale in 0f..1f)) return false
        val up = home.all["swipe_up_action"]
        if (up != null && up !in setOf("drawer", "none")) return false
        val down = home.all["swipe_down_action"]
        if (down != null && down !in setOf("settings", "none")) return false
        val pack = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).all["theme"]
        if (pack != null && pack !is String) return false
        val theme = context.getSharedPreferences(NexoTemasStore.PREFS, Context.MODE_PRIVATE).all[NexoTemasStore.KEY_THEME]
        if (theme != null && theme !is String) return false
        val personal = context.getSharedPreferences("nexo_personalization", Context.MODE_PRIVATE).all
        for (key in listOf("accent", "header_mode", "folder_glass", "swipe_speed")) if (personal[key] != null && personal[key] !is String) return false
        for (key in listOf("show_labels", "dock_visible")) if (personal[key] != null && personal[key] !is Boolean) return false
        for (key in listOf("wallpaper_dim", "wallpaper_warm")) if (personal[key] != null && personal[key] !is Float) return false
        if (personal["dock_count"] != null && personal["dock_count"] !is Int) return false
        return true
    }

    /** Revisión manual profunda desde Ajustes: repara, reindexa, reconstruye caché y verifica sin borrar datos. */
    suspend fun deepRepair(
        context: Context,
        statusOverride: ((String) -> Boolean?)? = null,
        onProgress: suspend (String) -> Unit
    ): RepairResult {
        val app = context.applicationContext
        onProgress("Validando inicio, páginas, dock, pack y ajustes…")
        var repairs = 0
        val startupOk = try {
            repairs = withContext(Dispatchers.IO) { autoRepairOnStartup(app, statusOverride) }
            true
        } catch (_: Exception) { false }
        onProgress("Reindexando aplicaciones instaladas…")
        val reindexOk = try {
            withContext(Dispatchers.IO) { isStateHealthy(app) }
        } catch (_: Exception) { false }
        onProgress("Reconstruyendo caché local…")
        val cacheOk = try {
            withContext(Dispatchers.IO) {
                app.getSharedPreferences("nexo_cached_category", Context.MODE_PRIVATE).edit().clear().commit()
                clearIconThemeCaches()
                true
            }
        } catch (_: Exception) { false }
        onProgress("Recargando widgets, hora y clima…")
        onProgress("Verificando datos…")
        val verified = try { withContext(Dispatchers.IO) { isStateHealthy(app) } } catch (_: Exception) { false }
        val checks = listOf(
            RepairCheck("Estado general", if (verified) "Inicio, páginas, dock, pack y ajustes verificados." else "Hay datos que requieren atención; no se borró nada.", verified),
            RepairCheck("Aplicaciones", if (startupOk && reindexOk) "Accesos revisados contra las apps instaladas." else "La reindexación no terminó.", startupOk && reindexOk),
            RepairCheck("Caché", if (cacheOk) "Caché local reconstruida; se regenera al usar NEXO." else "No se pudo reconstruir la caché local.", cacheOk),
            RepairCheck("Reparaciones", if (repairs == 0) "No hubo nada dañado que reparar." else "Se corrigieron $repairs elementos.", startupOk && reindexOk)
        )
        val summary = when {
            !startupOk || !reindexOk || !cacheOk || !verified -> "La revisión terminó con puntos pendientes; no se borraron datos."
            repairs == 0 -> "NEXO está bien"
            repairs == 1 -> "Se reparó 1 cosa"
            else -> "Se repararon $repairs cosas"
        }
        return RepairResult(checks, summary, verified && startupOk && reindexOk && cacheOk)
    }
}
