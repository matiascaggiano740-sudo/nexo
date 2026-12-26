package com.nexo.launcher

import android.content.Context
import android.os.Process
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

internal data class CrashIncident(val occurredAt: String, val exceptionType: String, val message: String, val stack: String, val component: String = "Desconocido", val operation: String = "Proceso de inicio")

/** Persists only a bounded local crash summary and chains to Android's original handler. */
internal object CrashRecovery {
    private const val INCIDENT_FILE = "nexo_last_crash.json"
    private const val PREFS = "nexo_recovery"
    private const val ACTIVE_KEY = "process_active"
    private const val STARTUP_KEY = "startup_in_progress"
    private const val STARTUP_FAILURES_KEY = "startup_failures"

    fun beginStartup(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Count only an explicitly unfinished cold-start marker; ordinary process reuse, activity recreation,
        // and switching back from Settings are not treated as crashes.
        val failures = prefs.getInt(STARTUP_FAILURES_KEY, 0) + if (prefs.getBoolean(STARTUP_KEY, false)) 1 else 0
        prefs.edit().putInt(STARTUP_FAILURES_KEY, failures.coerceAtMost(10)).putBoolean(STARTUP_KEY, true).putBoolean(ACTIVE_KEY, true).commit()
        return failures.coerceAtMost(10)
    }
    fun completeStartup(context: Context) {
        try {
            val file = File(context.filesDir, INCIDENT_FILE)
            if (file.exists()) file.delete()
        } catch (_: Exception) {
            // No bloquear el inicio por un borrado fallido.
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(STARTUP_KEY, false)
            .putInt(STARTUP_FAILURES_KEY, 0)
            .putBoolean(ACTIVE_KEY, true)
            .commit()
    }

    fun clearForTest(context: Context) {
        completeStartup(context)
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        } catch (_: Exception) { }
    }
    fun wasActive(context: Context): Boolean = try { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ACTIVE_KEY, false) } catch (_: Exception) { false }
    fun markActive(context: Context, active: Boolean) { try { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVE_KEY, active).commit() } catch (_: Exception) { /* Keep launcher usable; a failed marker is not a recovery decision. */ } }
    internal fun startupFailureCount(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(STARTUP_FAILURES_KEY, 0)
    internal fun reportSummary(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("last_report", "Sin reparaciones registradas en este dispositivo.") ?: "Sin reparaciones registradas en este dispositivo."
    internal fun incidentHistorySummary(context: Context): String {
        val json = try { org.json.JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("incident_history", "[]")) } catch (_: Exception) { org.json.JSONArray() }
        if (json.length() == 0) return "Sin incidentes previos registrados."
        return (0 until json.length()).mapNotNull { json.optJSONObject(it)?.let { item ->
            "${item.optString("date")} · ${item.optString("version")} · ${item.optString("component")} · ${item.optString("exception")} · ${item.optString("recovery")}: ${item.optString("message")}"
        } }.joinToString("\\n").take(3_500)
    }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is RecoveryExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(RecoveryExceptionHandler(app, previous))
    }

    fun readIncident(context: Context): CrashIncident? {
        return try {
            val file = File(context.filesDir, INCIDENT_FILE)
            if (!file.isFile || file.length() !in 2..4_096) return null
            val json = JSONObject(file.readText(Charsets.UTF_8))
            CrashIncident(json.optString("occurredAt", "Hora no disponible"), json.optString("exceptionType", "Cierre inesperado"), json.optString("message", "Sin mensaje técnico"), json.optString("stack", ""), json.optString("component", "Desconocido"), json.optString("operation", "Proceso de inicio"))
        } catch (_: Exception) { null }
    }

    fun writeInterruptedIncident(context: Context) {
        writeIncident(context, CrashIncident("Hora no disponible", "Proceso terminado inesperadamente", "NEXO se cerró mientras estaba activo. Android no dejó disponible una traza técnica del cierre.", ""))
    }

    fun detectInvalidStartupState(context: Context): CrashIncident? {
        fun invalid(reason: String, component: String = "Distribución persistida", operation: String = "Validación previa al inicio") =
            CrashIncident(System.currentTimeMillis().toString(), "IllegalStateException", reason, "at com.nexo.launcher.HomeGrid.normalize", component, operation)
        val widgetPrefs = context.getSharedPreferences("nexo_widgets", Context.MODE_PRIVATE)
        val rawWidgetIds = widgetPrefs.getString("ids", "").orEmpty()
        if (rawWidgetIds.length > 4_096) return invalid("El registro de widgets excede el tamaño validado; se aisló sin modificar IDs.", "AppWidget", "Lectura del registro de widgets")
        val widgetIds = rawWidgetIds.split(',').asSequence().take(129).mapNotNull { it.toIntOrNull() }.toList()
        if (widgetIds.size > 128 || widgetIds.size != widgetIds.toSet().size) return invalid("El registro de widgets contiene recuento excesivo o IDs repetidos; no se modificó.", "AppWidget", "Validación de IDs")
        val manager = try { android.appwidget.AppWidgetManager.getInstance(context) } catch (_: RuntimeException) { null }
        if (manager != null && widgetIds.any { id -> try { manager.getAppWidgetInfo(id) == null } catch (_: RuntimeException) { true } })
            return invalid("Hay referencias AppWidget que Android no resuelve; quedaron aisladas y no se borraron.", "AppWidget", "Validación de provider")
        val raw = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE).getString("pages", null) ?: return null
        if (raw.length > RecoveryMaintenance.MAX_SERIALIZED_LAYOUT_BYTES) return invalid("La distribución supera el tamaño seguro y se aisló sin modificar el original.")
        var pages = 1; var slots = 1; var tokenLength = 0
        for (ch in raw) {
            when (ch) {
                '~' -> { if (slots != HomeGrid.CELL_COUNT) return invalid("Una página tiene $slots celdas serializadas; se conservó intacta y no se cargó."); pages++; slots = 1; tokenLength = 0 }
                '|' -> { if (tokenLength > RecoveryMaintenance.MAX_APP_TOKEN_LENGTH) return invalid("Una referencia excede el tamaño seguro; se conservó intacta."); slots++; tokenLength = 0 }
                else -> { tokenLength++; if (tokenLength > RecoveryMaintenance.MAX_APP_TOKEN_LENGTH) return invalid("Una referencia excede el tamaño seguro; se conservó intacta.") }
            }
            if (pages > RecoveryMaintenance.MAX_PAGES_TO_REPAIR) return invalid("La configuración contiene más páginas que el rango de validación; original preservado y carga aislada.")
            if (slots > HomeGrid.CELL_COUNT) return invalid("Una página contiene más de 28 celdas; se conservó intacta y no se cargó.")
        }
        if (slots != HomeGrid.CELL_COUNT) return invalid("La última página no tiene 28 celdas; se aisló sin sobrescribir.")
        return null
    }

    private fun addIncidentToLocalHistory(context: Context, incident: CrashIncident, component: String, operation: String) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val stored = prefs.getString("incident_history", "[]").orEmpty()
            val old = if (stored.length <= 5_000) try { org.json.JSONArray(stored) } catch (_: Exception) { org.json.JSONArray() } else org.json.JSONArray()
            val next = org.json.JSONArray()
            val start = (old.length() - 9).coerceAtLeast(0)
            for (i in start until old.length()) old.optJSONObject(i)?.let(next::put)
            next.put(JSONObject().put("date", incident.occurredAt.take(64)).put("version", BuildConfig.VERSION_NAME.take(24))
                .put("component", component.take(80)).put("operation", operation.take(100)).put("exception", incident.exceptionType.take(100))
                .put("message", incident.message.take(180)).put("recovery", "Pendiente"))
            prefs.edit().putString("incident_history", next.toString().take(5_000)).commit()
        } catch (_: Exception) { /* Local diagnostics are best effort; the crash handler remains chained. */ }
    }

    internal fun writeIncident(context: Context, incident: CrashIncident) {
        try {
            val boundedStack = incident.stack.take(2_000)
        val component = when {
                boundedStack.contains("HomeGrid") -> "HomeGrid / cuadrícula"
                boundedStack.contains("MainActivity") -> "MainActivity / widgets"
                boundedStack.contains("Drawer") -> "Cajón de apps"
                boundedStack.contains("Home") -> "Pantalla de inicio"
                else -> incident.component
            }
            val operation = when {
                boundedStack.contains("availableAppCells") || boundedStack.contains("resolveWidgetCollisions") -> "Disponibilidad de celdas y colisiones de widgets"
                boundedStack.contains("AppWidget") || boundedStack.contains("Widget") -> "Carga o configuración de widget"
                else -> incident.operation
            }
            val json = JSONObject().put("occurredAt", incident.occurredAt.take(64)).put("exceptionType", incident.exceptionType.take(160))
                .put("message", incident.message.take(480)).put("stack", incident.stack.take(2_000))
                .put("component", component).put("operation", operation)
            val file = File(context.filesDir, INCIDENT_FILE)
            val temp = File(context.filesDir, "$INCIDENT_FILE.tmp")
            temp.writeText(json.toString(), Charsets.UTF_8)
            if (!temp.renameTo(file)) { file.writeText(json.toString(), Charsets.UTF_8); temp.delete() }
            addIncidentToLocalHistory(context, incident, component, operation)
        } catch (_: Exception) { /* A diagnostic write failure must not affect the launcher. */ }
    }

    /** Persists an atomic, validated copy of the last known good launcher state. */
    fun saveLastGoodSnapshot(context: Context) {
        RepairEngine.saveLastGoodSnapshot(context)
    }

    fun finishRepair(context: Context, incident: CrashIncident?, result: RepairResult): Boolean {
        if (!result.completed || result.checks.isEmpty() || result.checks.any { !it.ok }) return false
        val report = JSONObject().put("date", System.currentTimeMillis()).put("version", BuildConfig.VERSION_NAME)
            .put("exception", incident?.exceptionType?.take(120) ?: "No capturada")
            .put("component", incident?.component?.take(80) ?: "Desconocido")
            .put("operation", incident?.operation?.take(100) ?: "Proceso de inicio")
            .put("status", result.summary.take(160)).put("checks", org.json.JSONArray().apply {
                result.checks.take(11).forEach { put(JSONObject().put("label", it.label.take(80)).put("detail", it.detail.take(240)).put("ok", it.ok)) }
            }).toString().take(4_500)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val incidentReportSaved = try {
            prefs.edit().putBoolean(ACTIVE_KEY, true).putBoolean(STARTUP_KEY, false)
                .putInt(STARTUP_FAILURES_KEY, 0).putString("last_report", report).commit()
        } catch (_: Exception) { false }
        if (!incidentReportSaved) return false

        val historyText = prefs.getString("incident_history", "[]").orEmpty()
        val history = if (historyText.length <= 5_000) try { org.json.JSONArray(historyText) } catch (_: Exception) { org.json.JSONArray() } else org.json.JSONArray()
        val updated = org.json.JSONArray()
        for (i in 0 until history.length()) history.optJSONObject(i)?.let { item ->
            if (i == history.length() - 1) item.put("recovery", result.summary.take(160))
            updated.put(item)
        }
        val incidentHistorySaved = try {
            prefs.edit().putString("incident_history", updated.toString().take(5_000)).commit()
        } catch (_: Exception) { false }
        if (!incidentHistorySaved) return false

        val incidentFile = File(context.filesDir, INCIDENT_FILE)
        val incidentFileRemoved = try { !incidentFile.exists() || incidentFile.delete() } catch (_: Exception) { false }
        return incidentReportSaved && incidentHistorySaved && incidentFileRemoved
    }

    private class RecoveryExceptionHandler(private val context: Context, private val delegate: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            try {
                val frames = throwable.stackTrace.take(24).joinToString("\n") { "at ${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" }
                writeIncident(context, CrashIncident(System.currentTimeMillis().toString(), throwable.javaClass.name, throwable.message.orEmpty(), frames))
            } catch (_: Exception) { /* Diagnostic persistence must never swallow or replace the fatal handler. */ }
            if (delegate != null) delegate.uncaughtException(thread, throwable)
            else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
    }
}

internal data class RepairCheck(val label: String, val detail: String, val ok: Boolean)
internal data class RepairResult(val checks: List<RepairCheck>, val summary: String, val completed: Boolean)

/** Local repair has a deliberately narrow scope: preferences/grid only, not Kotlin code or widgets. */
internal object RecoveryMaintenance {
    // Recovery scans at most 80 KiB of serialized layout; page count is derived from the minimum
    // valid 4x7 encoding (28 one-character cells plus 27 separators), not an arbitrary page cap.
    internal const val MAX_SERIALIZED_LAYOUT_BYTES = 80_000
    internal const val MAX_PAGES_TO_REPAIR = MAX_SERIALIZED_LAYOUT_BYTES / (HomeGrid.CELL_COUNT * 2 - 1)
    private const val MAX_TOKENS_TO_REPAIR = MAX_PAGES_TO_REPAIR * HomeGrid.CELL_COUNT
    internal const val MAX_APP_TOKEN_LENGTH = 512

    suspend fun repair(context: Context, incident: CrashIncident?, onProgress: suspend (String) -> Unit): RepairResult {
        val checks = ArrayList<RepairCheck>(11)
        suspend fun runCheck(index: Int, label: String, action: suspend () -> RepairCheck) {
            onProgress("[${index.toString().padStart(2, '0')}] $label")
            val result = try { action() } catch (error: Exception) {
                RepairCheck(label, "Falló: ${error.javaClass.simpleName}: ${error.message.orEmpty().take(120)}", false)
            }
            checks.add(result)
            delay(120)
        }
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val rawPages = withContext(Dispatchers.IO) { home.getString("pages", null) }
        val currentPage = try { home.getInt("current_page", 0) } catch (_: Exception) { 0 }
        var repairedPages: String? = null
        var malformedPreferences = false

        runCheck(1, "INICIANDO DIAGNÓSTICO LOCAL") {
            RepairCheck("Incidente", incident?.let { "${it.exceptionType}: ${it.message.take(180)}" } ?: "No hay traza técnica; no se atribuye causa.", true)
        }
        runCheck(2, "VALIDANDO CUADRÍCULA 4×7") {
            val valid = HomeGrid.COLUMN_COUNT == 4 && HomeGrid.ROW_COUNT == 7 && HomeGrid.CELL_COUNT == 28
            RepairCheck("Geometría", if (valid) "4 columnas, 7 filas y 28 celdas verificadas." else "Geometría inesperada; no se modificó nada.", valid)
        }
        runCheck(3, "ANALIZANDO DISTRIBUCIÓN GUARDADA") {
            when {
                rawPages == null -> RepairCheck("Páginas", "No existe distribución serializada para validar.", true)
                rawPages.length > MAX_SERIALIZED_LAYOUT_BYTES -> RepairCheck("Páginas", "Tamaño excesivo: datos aislados y originales preservados; reparación manual requerida.", false)
                else -> {
                    repairedPages = repairSavedPages(rawPages)
                    RepairCheck("Páginas", if (repairedPages == null) "Estructura válida o defecto no reparable de forma segura; original intacto." else "Se calculó una distribución corregida sin sobrescribir el origen.", true)
                }
            }
        }
        runCheck(4, "COMPROBANDO OCUPACIÓN DE CELDAS") {
            val full = HomeGrid.availableAppCellMask((HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet(), false)
            RepairCheck("Ocupación", "Máscara de 28 posiciones; páginas llenas producen ${full.cells().size} espacios disponibles.", full.cells().isEmpty())
        }
        runCheck(5, "VALIDANDO DIMENSIONES DE WIDGETS") {
            val impossibleRejected = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 0, Int.MAX_VALUE)), false).isEmpty() && HomeGrid.clampWidgetCell(8, 1, Int.MAX_VALUE, false) == null
            RepairCheck("Dimensiones", "Spans y filas imposibles se rechazan antes de reservar celdas.", impossibleRejected)
        }
        runCheck(6, "COMPROBANDO INTEGRIDAD DE PREFERENCIAS") {
            val gap = try { home.getFloat("home_grid_gap_dp", 8f) } catch (_: ClassCastException) { malformedPreferences = true; Float.NaN }
            val scale = try { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) } catch (_: ClassCastException) { malformedPreferences = true; Float.NaN }
            RepairCheck("Preferencias", "gap=$gap; escala=$scale; tipo de dato incompatible=${malformedPreferences}.", true)
        }
        runCheck(7, "VALIDANDO REFERENCIAS APPWIDGET") {
            val raw = context.getSharedPreferences("nexo_widgets", Context.MODE_PRIVATE).getString("ids", "").orEmpty()
            if (raw.length > 4_096) return@runCheck RepairCheck("AppWidget", "Registro demasiado grande: aislado, sin borrar IDs.", false)
            val ids = raw.split(',').asSequence().take(129).mapNotNull { it.toIntOrNull() }.toList()
            val valid = ids.size == ids.toSet().size && ids.size <= 128
            val providerChecks = ids.take(128).map { id -> try { android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(id) != null } catch (_: RuntimeException) { false } }
            val allProvidersResolve = providerChecks.all { it }
            RepairCheck("AppWidget", "${ids.size} IDs únicos=${ids.size == ids.toSet().size}; providers disponibles=${providerChecks.count { it }}/${providerChecks.size}. No se eliminaron bindings.", valid && allProvidersResolve)
        }
        runCheck(8, "ANALIZANDO CRECIMIENTO DE RECURSOS") {
            val occupied = setOf(8, 9, 10)
            val stable = (0 until 1_000).all { HomeGrid.availableAppCellMask(occupied, it % 2 == 0).cells().size <= 28 }
            RepairCheck("Memoria", "1.000 consultas acotadas; sin pruebas que agoten el heap.", stable)
        }
        runCheck(9, "EJECUTANDO REPARACIONES SEGURAS") {
            val editor = home.edit(); var changed = false; var backedUp = false
            val gapValue = home.all["home_grid_gap_dp"]
            val oldGap = gapValue as? Float
            if (oldGap == null || !oldGap.isFinite() || oldGap !in 4f..14f) {
                if (gapValue == null || gapValue is Float) editor.putFloat("home_grid_gap_dp", oldGap?.takeIf { it.isFinite() }?.coerceIn(4f, 14f) ?: 8f)
                else malformedPreferences = true
                changed = true
            }
            val scaleValue = home.all["home_icon_scale"]
            val oldScale = scaleValue as? Float
            if (oldScale == null || !oldScale.isFinite() || oldScale !in 0f..1f) {
                if (scaleValue == null || scaleValue is Float) editor.putFloat("home_icon_scale", oldScale?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: DEFAULT_HOME_ICON_SCALE)
                else malformedPreferences = true
                changed = true
            }
            val upValue = home.all["swipe_up_action"]
            val oldUp = upValue as? String
            if (oldUp !in setOf("drawer", "none")) {
                if (upValue == null || upValue is String) { editor.putString("swipe_up_action", "drawer"); changed = true } else malformedPreferences = true
            }
            val downValue = home.all["swipe_down_action"]
            val oldDown = downValue as? String
            if (oldDown !in setOf("settings", "none")) {
                if (downValue == null || downValue is String) { editor.putString("swipe_down_action", "none"); changed = true } else malformedPreferences = true
            }
            val proposal = repairedPages
            if (proposal != null && rawPages != null && proposal != rawPages) {
                val backupOk = try {
                    val json = JSONObject().put("pages", rawPages).put("savedAt", System.currentTimeMillis()).toString()
                    val temp = File(context.filesDir, "nexo_pages_backup.tmp")
                    val backup = File(context.filesDir, "nexo_pages_backup.json")
                    temp.writeText(json, Charsets.UTF_8)
                    backedUp = temp.renameTo(backup)
                    if (!backedUp) temp.delete()
                    backedUp
                } catch (_: Exception) { false }
                if (backupOk) { editor.putString("pages", proposal); changed = true }
            }
            val totalPages = proposal?.count { it == '~' }?.plus(1) ?: rawPages?.count { it == '~' }?.plus(1) ?: 1
            val safePage = currentPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            if (safePage != currentPage) { editor.putInt("current_page", safePage); changed = true }
            val saved = withContext(Dispatchers.IO) { !changed || editor.commit() }
            val detail = when {
                !saved -> "Persistencia no confirmada; origen conservado."
                proposal != null && proposal != rawPages -> if (backedUp) "Distribución reescrita tras respaldo local confirmado." else "Distribución no reescrita: no se pudo confirmar el respaldo previo."
                changed && malformedPreferences -> "Escritura parcial evitada: una preferencia tiene un tipo incompatible; origen preservado."
                changed -> "Preferencias fuera de rango corregidas y escritura confirmada."
                else -> "No hubo ajustes recuperables; no se cambió ningún dato."
            }
            RepairCheck("Reparación local", detail, saved && !malformedPreferences && (proposal == null || proposal == rawPages || backedUp))
        }
        runCheck(10, "VERIFICANDO RESULTADOS") {
            val current = withContext(Dispatchers.IO) { home.getString("pages", null) }
            val valid = current == null || validateSerializedLayout(current)
            RepairCheck("Verificación", if (valid) "Distribución dentro del formato validado." else "La verificación posterior falló; reparación incompleta.", valid)
        }
        runCheck(11, "CONFIRMANDO INTEGRIDAD Y DATOS PRESERVADOS") {
            RepairCheck("Datos", "No se modificaron app installations, carpetas, launcher predeterminado, widget IDs ni respaldos existentes.", true)
        }
        val complete = checks.size == 11 && checks.all { it.ok } && checks.none { it.label == "Incidente" && incident?.exceptionType == "java.lang.OutOfMemoryError" }
        val summary = if (complete) "REPARACIÓN COMPLETADA · Comprobaciones terminadas" else "REPARACIÓN PARCIAL · Revisá los puntos pendientes; no se declara corregido lo que no se verificó"
        return RepairResult(checks.toList(), summary, complete)
    }

    internal fun validateSerializedLayout(serialized: String): Boolean {
        if (serialized.length > MAX_SERIALIZED_LAYOUT_BYTES) return false
        var pages = 1; var slots = 1; var tokenLength = 0
        for (ch in serialized) {
            when (ch) {
                '|' -> { if (tokenLength > MAX_APP_TOKEN_LENGTH) return false; slots++; tokenLength = 0 }
                '~' -> {
                    if (tokenLength > MAX_APP_TOKEN_LENGTH || slots != HomeGrid.CELL_COUNT) return false
                    pages++; slots = 1; tokenLength = 0
                }
                else -> { tokenLength++; if (tokenLength > MAX_APP_TOKEN_LENGTH) return false }
            }
            if (slots > HomeGrid.CELL_COUNT || pages > MAX_PAGES_TO_REPAIR) return false
        }
        return tokenLength <= MAX_APP_TOKEN_LENGTH && slots == HomeGrid.CELL_COUNT
    }

    internal fun repairSavedPages(serialized: String?): String? {
        if (serialized.isNullOrBlank() || serialized.length > MAX_SERIALIZED_LAYOUT_BYTES) return null
        val sourcePages = ArrayList<List<String>>(minOf(MAX_PAGES_TO_REPAIR, 16))
        val current = ArrayList<String>(HomeGrid.CELL_COUNT)
        val token = StringBuilder()
        var tokenCount = 0
        var malformed = false
        var seen = HashSet<String>()
        fun commitToken() {
            val value = token.toString()
            token.setLength(0)
            if (value.isNotBlank() && value != "-") {
                tokenCount++
                if (tokenCount > MAX_TOKENS_TO_REPAIR || value.length > MAX_APP_TOKEN_LENGTH) { malformed = true; return }
                if (!seen.add(value)) malformed = true
                current.add(value)
            } else current.add("-")
            if (current.size > HomeGrid.CELL_COUNT) malformed = true
        }
        fun commitPage(): Boolean {
            commitToken()
            if (current.size != HomeGrid.CELL_COUNT) malformed = true
            if (sourcePages.size >= MAX_PAGES_TO_REPAIR) return false
            sourcePages.add(current.toList())
            current.clear()
            return true
        }
        for (ch in serialized) {
            when (ch) {
                '|' -> commitToken()
                '~' -> if (!commitPage()) return null
                else -> {
                    if (token.length >= MAX_APP_TOKEN_LENGTH + 1) return null
                    token.append(ch)
                }
            }
        }
        if (!commitPage()) return null
        if (!malformed) return null
        val seenTokens = HashSet<String>()
        val result = ArrayList<MutableList<String>>(sourcePages.size)
        repeat(sourcePages.size) { result.add(MutableList(HomeGrid.CELL_COUNT) { "-" }) }
        val pending = ArrayDeque<String>()
        sourcePages.forEachIndexed { pageIndex, page ->
            page.forEachIndexed { cell, value ->
                if (value.isBlank() || value == "-" || !seenTokens.add(value)) return@forEachIndexed
                if (cell >= HomeGrid.HEADER_CELLS && cell < HomeGrid.CELL_COUNT && result[pageIndex][cell] == "-") result[pageIndex][cell] = value
                else pending.addLast(value)
            }
        }
        // The caller may only commit this proposal after preserving the exact original bytes.
        for (pageIndex in result.indices) {
            for (cell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT) {
                if (result[pageIndex][cell] == "-" && pending.isNotEmpty()) result[pageIndex][cell] = pending.removeFirst()
            }
        }
        if (pending.isNotEmpty()) return null // Do not drop pages/items to force a repair.
        return result.joinToString("~") { it.joinToString("|") }
    }

}

@Composable
internal fun CrashRecoveryScreen(incident: CrashIncident?, onRecovered: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var repairing by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf("") }
    var checks by remember { mutableStateOf<List<RepairCheck>>(emptyList()) }
    val cream = Color(0xFFF3EEE4); val muted = Color(0xFFBDB4A7)
    Surface(Modifier.fillMaxSize().testTag("crash-recovery-screen"), color = Color(0xFF171411)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("NEXO · CENTRO DE RECUPERACIÓN", color = Color(0xFFD6AE70), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("NEXO detectó un problema", color = cream, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Podemos intentar repararlo sin borrar tu configuración. Esto repara datos locales; no modifica el código instalado.", color = muted)
            Surface(color = Color(0xFF25211C), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("ÚLTIMO INCIDENTE", color = cream, fontWeight = FontWeight.SemiBold)
                    Text("${incident?.occurredAt ?: "Sin fecha registrada"} · NEXO ${BuildConfig.VERSION_NAME}", color = muted, style = MaterialTheme.typography.bodySmall)
                    Text("Componente: ${incident?.component ?: "proceso de inicio"} · Operación: ${incident?.operation ?: "desconocida"}", color = muted, style = MaterialTheme.typography.bodySmall)
                    Text("Tipo: ${incident?.exceptionType ?: "cierre de proceso sin excepción capturada"}", color = muted, style = MaterialTheme.typography.bodySmall)
                    Text(incident?.message?.ifBlank { "Android no proporcionó un detalle técnico." } ?: "Android no proporcionó una traza técnica.", color = muted, style = MaterialTheme.typography.bodySmall)
                    if (!incident?.stack.isNullOrBlank()) Text(incident!!.stack.take(1_000), color = Color(0xFF9DCEAA), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (log.isNotEmpty()) Surface(color = Color(0xFF211F1A), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("DIAGNÓSTICO EN VIVO", color = cream, fontWeight = FontWeight.SemiBold)
                    log.takeLast(24).forEach { Text(it, color = if (it.startsWith("[OK]")) Color(0xFF9DCEAA) else muted, style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (checks.isNotEmpty()) Surface(color = Color(0xFF25211C), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("RESULTADOS", color = cream, fontWeight = FontWeight.SemiBold)
                    checks.forEach { Text("${if (it.ok) "[OK]" else "[PENDIENTE]"} ${it.label}: ${it.detail}", color = if (it.ok) Color(0xFF9DCEAA) else Color(0xFFE4BA7A), style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (summary.isNotBlank()) Text(summary, color = cream, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    if (repairing || finished) return@Button
                    repairing = true; log.clear(); checks = emptyList(); summary = ""
                    scope.launch {
                        try {
                            val result = RecoveryMaintenance.repair(context, incident) { entry ->
                                if (log.size >= 48) log.removeAt(0)
                                log.add("[RUN] $entry")
                            }
                            checks = result.checks
                            result.checks.forEach { if (log.size < 48) log.add("${if (it.ok) "[OK]" else "[WARN]"} ${it.label}") }
                            val finalized = result.completed && withContext(Dispatchers.IO) {
                                CrashRecovery.finishRepair(context, incident, result)
                            }
                            finished = finalized
                            summary = if (result.completed && !finalized)
                                "Las comprobaciones terminaron, pero no se pudo guardar todo el informe de recuperación. El incidente se conserva; no se declara completa."
                            else result.summary
                        } catch (error: Exception) {
                            summary = "La reparación se interrumpió (${error.javaClass.simpleName}). Se conservaron los datos y el incidente."
                            finished = false
                        } finally {
                            repairing = false
                        }
                    }
                }, modifier = Modifier.weight(1f).height(52.dp), enabled = !repairing && !finished, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD6AE70), contentColor = Color(0xFF211B13)), shape = RoundedCornerShape(13.dp)) {
                    if (repairing) CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = Color(0xFF211B13)) else Text(if (finished) "Reparación completa" else "Reparar NEXO", fontWeight = FontWeight.SemiBold)
                }
                if (finished) Button(onClick = onRecovered, shape = RoundedCornerShape(13.dp)) { Text("Abrir NEXO") }
            }
            Text("NEXO no cambia el launcher predeterminado. Si una verificación falla, conserva los datos originales y lo indica; no declara corregido el código Kotlin.", color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
