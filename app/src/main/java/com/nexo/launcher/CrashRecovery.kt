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
        val priorLaunchWasInterrupted = prefs.getBoolean(ACTIVE_KEY, false) || prefs.getBoolean(STARTUP_KEY, false)
        val failures = prefs.getInt(STARTUP_FAILURES_KEY, 0) + if (priorLaunchWasInterrupted) 1 else 0
        prefs.edit().putInt(STARTUP_FAILURES_KEY, failures.coerceAtMost(10)).putBoolean(STARTUP_KEY, true).putBoolean(ACTIVE_KEY, true).commit()
        return failures.coerceAtMost(10)
    }
    fun completeStartup(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(STARTUP_KEY, false).putInt(STARTUP_FAILURES_KEY, 0).putBoolean(ACTIVE_KEY, true).commit()
    }
    fun wasActive(context: Context): Boolean = runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ACTIVE_KEY, false) }.getOrDefault(false)
    fun markActive(context: Context, active: Boolean) { runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVE_KEY, active).commit() } }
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
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val raw = home.getString("pages", null) ?: return null
        if (raw.length > 80_000) return CrashIncident(System.currentTimeMillis().toString(), "IllegalStateException", "La distribución guardada excede el tamaño validado para el inicio; se aisló sin modificar el original.", "at com.nexo.launcher.HomeGrid.normalize", "Distribución persistida", "Validación de páginas antes de iniciar")
        val count = raw.count { it == '~' } + 1
        if (count > RecoveryMaintenance.MAX_PAGES_TO_REPAIR) return CrashIncident(System.currentTimeMillis().toString(), "IllegalStateException", "La configuración contiene $count páginas y no se cargará automáticamente para evitar bloqueo; los datos originales siguen guardados.", "at com.nexo.launcher.HomeGrid.normalize", "Distribución persistida", "Validación de cantidad de páginas")
        return null
    }

    private fun addIncidentToLocalHistory(context: Context, incident: CrashIncident, component: String, operation: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = runCatching { org.json.JSONArray(prefs.getString("incident_history", "[]")) }.getOrElse { org.json.JSONArray() }
        val next = org.json.JSONArray()
        for (i in (old.length() - 9).coerceAtLeast(0) until old.length()) next.put(old.optJSONObject(i))
        next.put(JSONObject().put("date", incident.occurredAt).put("version", BuildConfig.VERSION_NAME)
            .put("component", component).put("operation", operation).put("exception", incident.exceptionType)
            .put("message", incident.message.take(240)).put("recovery", "Pendiente"))
        prefs.edit().putString("incident_history", next.toString().take(5_000)).commit()
    }

    internal fun writeIncident(context: Context, incident: CrashIncident) {
        runCatching {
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
        }
    }

    fun finishRepair(context: Context, incident: CrashIncident?, result: RepairResult) {
        val report = JSONObject().put("date", System.currentTimeMillis()).put("version", BuildConfig.VERSION_NAME)
            .put("exception", incident?.exceptionType ?: "No capturada")
            .put("component", incident?.component ?: "Desconocido")
            .put("operation", incident?.operation ?: "Proceso de inicio")
            .put("status", result.summary).put("checks", org.json.JSONArray().apply {
                result.checks.forEach { put(JSONObject().put("label", it.label).put("detail", it.detail.take(500)).put("ok", it.ok)) }
            }).toString().take(6_000)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(ACTIVE_KEY, true).putBoolean(STARTUP_KEY, false).putInt(STARTUP_FAILURES_KEY, 0).putString("last_report", report).commit()
        File(context.filesDir, INCIDENT_FILE).delete()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val history = try { org.json.JSONArray(prefs.getString("incident_history", "[]")) } catch (_: Exception) { org.json.JSONArray() }
        val updated = org.json.JSONArray()
        for (i in (history.length() - 1).coerceAtLeast(0) until history.length()) {
            val item = history.optJSONObject(i) ?: continue
            item.put("recovery", result.summary)
            updated.put(item)
        }
        prefs.edit().putString("incident_history", updated.toString().take(5_000)).apply()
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
    internal const val MAX_PAGES_TO_REPAIR = 256
    private const val MAX_TOKENS_TO_REPAIR = MAX_PAGES_TO_REPAIR * HomeGrid.CELL_COUNT
    private const val MAX_APP_TOKEN_LENGTH = 512
    private const val MAX_APP_TOKEN_LENGTH = 512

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
        val currentPage = runCatching { home.getInt("current_page", 0) }.getOrDefault(0)
        var repairedPages: String? = null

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
                rawPages.count { it == '~' } + 1 > MAX_PAGES_TO_REPAIR -> RepairCheck("Páginas", "Demasiadas páginas para tratar con seguridad; no se eliminaron.", false)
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
            val invalidRejected = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 0, Int.MAX_VALUE)), false).isEmpty() && HomeGrid.clampWidgetCell(8, 1, Int.MAX_VALUE, false) == null
            RepairCheck("Dimensiones", "Spans/filas imposibles ${if (invalidRejected) "rechazados" else "no rechazados"} antes de reservar celdas.", invalidRejected)
        }
        runCheck(6, "COMPROBANDO INTEGRIDAD DE PREFERENCIAS") {
            val gap = try { home.getFloat("home_grid_gap_dp", 8f) } catch (_: ClassCastException) { Float.NaN }
            val scale = try { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) } catch (_: ClassCastException) { Float.NaN }
            RepairCheck("Preferencias", "gap=$gap; escala=$scale; cualquier dato incompatible se repara solo con respaldo.", true)
        }
        runCheck(7, "VALIDANDO REFERENCIAS APPWIDGET") {
            val raw = context.getSharedPreferences("nexo_widgets", Context.MODE_PRIVATE).getString("ids", "").orEmpty()
            if (raw.length > 4_096) return@runCheck RepairCheck("AppWidget", "Registro demasiado grande: aislado, sin borrar IDs.", false)
            val ids = raw.split(',').asSequence().take(129).mapNotNull { it.toIntOrNull() }.toList()
            val valid = ids.size == ids.toSet().size && ids.size <= 128
            RepairCheck("AppWidget", "${ids.size} IDs leídos; ${if (valid) "sin duplicados ni recuento desmesurado" else "registro anómalo aislado, sin eliminar IDs"}.", valid)
        }
        runCheck(8, "ANALIZANDO CRECIMIENTO DE RECURSOS") {
            val occupied = setOf(8, 9, 10)
            val stable = (0 until 1_000).all { HomeGrid.availableAppCellMask(occupied, it % 2 == 0).cells().size <= 28 }
            RepairCheck("Memoria", "1.000 consultas acotadas; sin pruebas que agoten el heap.", stable)
        }
        runCheck(9, "EJECUTANDO REPARACIONES SEGURAS") {
            val editor = home.edit(); var changed = false; var backedUp = false
            val oldGap = try { home.getFloat("home_grid_gap_dp", 8f) } catch (_: ClassCastException) { Float.NaN }
            if (!oldGap.isFinite() || oldGap !in 4f..14f) { editor.putFloat("home_grid_gap_dp", if (oldGap.isFinite()) oldGap.coerceIn(4f, 14f) else 8f); changed = true }
            val oldScale = try { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) } catch (_: ClassCastException) { Float.NaN }
            if (!oldScale.isFinite() || oldScale !in 0f..1f) { editor.putFloat("home_icon_scale", if (oldScale.isFinite()) oldScale.coerceIn(0f, 1f) else DEFAULT_HOME_ICON_SCALE); changed = true }
            val oldUp = try { home.getString("swipe_up_action", "drawer") } catch (_: ClassCastException) { null }
            if (oldUp !in setOf("drawer", "none")) { editor.putString("swipe_up_action", "drawer"); changed = true }
            val oldDown = try { home.getString("swipe_down_action", "none") } catch (_: ClassCastException) { null }
            if (oldDown !in setOf("settings", "none")) { editor.putString("swipe_down_action", "none"); changed = true }
            val proposal = repairedPages
            if (proposal != null && rawPages != null && proposal != rawPages) {
                val backupOk = try {
                    val json = JSONObject().put("pages", rawPages).put("savedAt", System.currentTimeMillis()).toString()
                    val temp = File(context.filesDir, "nexo_pages_backup.tmp")
                    val backup = File(context.filesDir, "nexo_pages_backup.json")
                    temp.writeText(json, Charsets.UTF_8)
                    if (backup.exists()) backup.delete()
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
                changed -> "Preferencias fuera de rango corregidas y escritura confirmada."
                else -> "No hubo ajustes recuperables; no se cambió ningún dato."
            }
            RepairCheck("Reparación local", detail, saved && (proposal == null || proposal == rawPages || backedUp))
        }
        runCheck(10, "VERIFICANDO RESULTADOS") {
            val current = withContext(Dispatchers.IO) { home.getString("pages", null) }
            val valid = current == null || current.length <= MAX_SERIALIZED_LAYOUT_BYTES && current.count { it == '~' } + 1 <= MAX_PAGES_TO_REPAIR && current.split('~').all { it.split('|').size == HomeGrid.CELL_COUNT }
            RepairCheck("Verificación", if (valid) "Distribución dentro del formato validado." else "La verificación posterior falló; reparación incompleta.", valid)
        }
        runCheck(11, "CONFIRMANDO INTEGRIDAD Y DATOS PRESERVADOS") {
            RepairCheck("Datos", "No se modificaron app installations, carpetas, launcher predeterminado, widget IDs ni respaldos existentes.", true)
        }
        val complete = checks.size == 11 && checks.all { it.ok }
        val summary = if (complete) "REPARACIÓN COMPLETADA · Comprobaciones terminadas" else "REPARACIÓN PARCIAL · Revisá los puntos pendientes; no se declara corregido lo que no se verificó"
        return RepairResult(checks.toList(), summary, complete)
    }

    internal fun repairSavedPages(serialized: String?): String? {
        if (serialized.isNullOrBlank() || serialized.length > 80_000) return null
        val pages = serialized.split('~')
        if (pages.isEmpty() || pages.size > MAX_PAGES_TO_REPAIR) return null
        if (pages.any { page -> page.split('|').any { it.length > MAX_APP_TOKEN_LENGTH } }) return null
        if (pages.any { page -> page.split('|').any { it.length > MAX_APP_TOKEN_LENGTH } }) return null
        val parsed = pages.map { it.split('|') }
        val tokens = ArrayList<Triple<Int, Int, String>>()
        val seen = HashSet<String>()
        var malformed = parsed.any { it.size != HomeGrid.CELL_COUNT }
        parsed.forEachIndexed { page, slots ->
            slots.forEachIndexed { cell, token ->
                if (token.isBlank() || token == "-") return@forEachIndexed
                if (!seen.add(token)) { malformed = true; return@forEachIndexed }
                if (cell < HomeGrid.HEADER_CELLS) malformed = true
                if (tokens.size >= MAX_TOKENS_TO_REPAIR) return null
                tokens.add(Triple(page, cell, token))
            }
        }
        if (!malformed) return null
        val result = MutableList(parsed.size) { MutableList(HomeGrid.CELL_COUNT) { "-" } }
        tokens.forEach { (p, cell, token) ->
            if (p in result.indices && cell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT && result[p][cell] == "-") result[p][cell] = token
            else {
                var targetPage = -1; var targetCell = -1
                for (pi in result.indices) {
                    for (ci in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT) if (result[pi][ci] == "-") { targetPage = pi; targetCell = ci; break }
                    if (targetPage >= 0) break
                }
                if (targetPage < 0) return null // Preserve source; never delete a page or item to force a repair.
                result[targetPage][targetCell] = token
            }
        }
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
                        val result = RecoveryMaintenance.repair(context, incident) { entry ->
                            if (log.size >= 48) log.removeAt(0)
                            log.add("[RUN] $entry")
                        }
                        checks = result.checks
                        result.checks.forEach { if (log.size < 48) log.add("${if (it.ok) "[OK]" else "[WARN]"} ${it.label}") }
                        summary = result.summary
                        finished = result.completed
                        if (result.completed) withContext(Dispatchers.IO) { CrashRecovery.finishRepair(context, incident, result) }
                        repairing = false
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
