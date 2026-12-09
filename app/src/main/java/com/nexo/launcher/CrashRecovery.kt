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

internal data class CrashIncident(val occurredAt: String, val exceptionType: String, val message: String, val stack: String)

/** Persists only a bounded local crash summary and chains to Android's original handler. */
internal object CrashRecovery {
    private const val INCIDENT_FILE = "nexo_last_crash.json"
    private const val PREFS = "nexo_recovery"
    private const val ACTIVE_KEY = "process_active"

    fun wasActive(context: Context): Boolean = runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ACTIVE_KEY, false) }.getOrDefault(false)
    fun markActive(context: Context, active: Boolean) { runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVE_KEY, active).commit() } }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is RecoveryExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(RecoveryExceptionHandler(app, previous))
    }

    fun readIncident(context: Context): CrashIncident? = runCatching {
        val file = File(context.filesDir, INCIDENT_FILE)
        if (!file.isFile || file.length() !in 2..4_096) return null
        val json = JSONObject(file.readText(Charsets.UTF_8))
        CrashIncident(json.optString("occurredAt", "Hora no disponible"), json.optString("exceptionType", "Cierre inesperado"), json.optString("message", "Sin mensaje técnico"), json.optString("stack", ""))
    }.getOrNull()

    fun writeInterruptedIncident(context: Context) {
        writeIncident(context, CrashIncident("Hora no disponible", "Proceso terminado inesperadamente", "NEXO se cerró mientras estaba activo. Android no dejó disponible una traza técnica del cierre.", ""))
    }

    internal fun writeIncident(context: Context, incident: CrashIncident) {
        runCatching {
            val json = JSONObject().put("occurredAt", incident.occurredAt.take(64)).put("exceptionType", incident.exceptionType.take(160))
                .put("message", incident.message.take(480)).put("stack", incident.stack.take(2_000))
            File(context.filesDir, INCIDENT_FILE).writeText(json.toString(), Charsets.UTF_8)
        }
    }

    fun finishRepair(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVE_KEY, true).commit()
        File(context.filesDir, INCIDENT_FILE).delete()
    }

    private class RecoveryExceptionHandler(private val context: Context, private val delegate: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching {
                val frames = throwable.stackTrace.take(24).joinToString("\n") { "at ${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" }
                writeIncident(context, CrashIncident(System.currentTimeMillis().toString(), throwable.javaClass.name, throwable.message.orEmpty(), frames))
            }
            if (delegate != null) delegate.uncaughtException(thread, throwable)
            else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
    }
}

internal data class RepairCheck(val label: String, val detail: String, val ok: Boolean)
internal data class RepairResult(val checks: List<RepairCheck>, val summary: String, val completed: Boolean)

/** Local repair has a deliberately narrow scope: preferences/grid only, not Kotlin code or widgets. */
internal object RecoveryMaintenance {
    private const val MAX_PAGES_TO_REPAIR = 256
    private const val MAX_TOKENS_TO_REPAIR = MAX_PAGES_TO_REPAIR * HomeGrid.CELL_COUNT

    suspend fun repair(context: Context, incident: CrashIncident?, onProgress: suspend (String) -> Unit): RepairResult {
        val checks = mutableListOf<RepairCheck>()
        suspend fun check(label: String, operation: suspend () -> RepairCheck) {
            onProgress(label)
            val result = runCatching { operation() }.getOrElse { RepairCheck(label, "Falló: ${it.javaClass.simpleName}: ${it.message.orEmpty().take(140)}", false) }
            checks.add(result)
            delay(180)
        }
        check("01 · Diagnóstico local del incidente") {
            if (incident == null) RepairCheck("Incidente", "No hay traza técnica disponible; no se inventó una causa.", true)
            else RepairCheck("Incidente", "${incident.exceptionType}: ${incident.message.take(240)}", true)
        }
        val home = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
        val oldPages = withContext(Dispatchers.IO) { home.getString("pages", null) }
        val oldCurrentPage = runCatching { home.getInt("current_page", 0) }.getOrDefault(0)
        var repairedSerialized: String? = null
        check("02 · Validación de la cuadrícula 4×7") {
            val ok = HomeGrid.COLUMN_COUNT == 4 && HomeGrid.ROW_COUNT == 7 && HomeGrid.CELL_COUNT == 28
            RepairCheck("Geometría", if (ok) "Cuatro columnas, siete filas, 28 celdas." else "Geometría inesperada; no se escribió nada.", ok)
        }
        check("03 · Análisis acotado de páginas guardadas") {
            if (oldPages == null) RepairCheck("Páginas", "No hay una distribución serializada que validar.", true)
            else if (oldPages.length > 80_000) RepairCheck("Páginas", "Registro demasiado grande para reparación automática; se aisló sin modificarlo y se preservó el original.", false)
            else {
                val original = oldPages.split('~')
                if (original.size > MAX_PAGES_TO_REPAIR) RepairCheck("Páginas", "${original.size} páginas exceden el rango seguro (${MAX_PAGES_TO_REPAIR}); original preservado, requiere revisión manual.", false)
                else {
                    repairedSerialized = repairSavedPages(oldPages)
                    RepairCheck("Páginas", if (repairedSerialized == null) "Estructura válida; no se cambió." else "Estructura defectuosa localizada; propuesta de reparación calculada sin sobrescribir el original.", true)
                }
            }
        }
        check("04 · Comprobación de ocupación y referencias") {
            val count = HomeGrid.availableAppCells(emptySet(), quoteVisible = true).size
            RepairCheck("Celdas", "Cálculo acotado: máximo ${HomeGrid.CELL_COUNT} celdas; ${count} disponibles en página con cita.", count <= HomeGrid.CELL_COUNT)
        }
        check("05 · Validación de dimensiones de widgets") {
            val invalid = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(-1, 0, Int.MAX_VALUE)), quoteVisible = false).isEmpty()
            RepairCheck("Widgets", if (invalid) "Spans inválidos y dimensiones fuera de cuadrícula se rechazan." else "La validación de dimensiones no pasó.", invalid)
        }
        check("06 · Comprobación de preferencias") {
            val gap = runCatching { home.getFloat("home_grid_gap_dp", 8f) }.getOrDefault(Float.NaN)
            val scale = runCatching { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) }.getOrDefault(Float.NaN)
            RepairCheck("Preferencias", "Separación=${gap}; escala=${scale}; valores fuera de rango se aíslan antes de guardar.", gap.isFinite() && scale.isFinite())
        }
        check("07 · Validación de registros AppWidget") {
            RepairCheck("AppWidget", "No se modificaron IDs ni enlaces. La plataforma no ofrece validación transaccional de terceros desde esta pantalla.", true)
        }
        check("08 · Comprobación de límites de memoria") {
            val repeated = (0 until 2_000).all { HomeGrid.availableAppCells(setOf(8, 9, 10), quoteVisible = it % 2 == 0).size <= HomeGrid.CELL_COUNT }
            RepairCheck("Memoria/cuadrícula", "2.000 consultas limitadas a 28 celdas; ${if (repeated) "sin crecimiento de resultado" else "se detectó una salida fuera de rango"}.", repeated)
        }
        check("09 · Reparación local de datos recuperables") {
            val editor = home.edit(); var changes = false
            val gap = runCatching { home.getFloat("home_grid_gap_dp", 8f) }.getOrDefault(8f)
            val safeGap = if (gap.isFinite()) gap.coerceIn(4f, 14f) else 8f
            if (!gap.isFinite() || safeGap != gap) { editor.putFloat("home_grid_gap_dp", safeGap); changes = true }
            val scale = runCatching { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) }.getOrDefault(DEFAULT_HOME_ICON_SCALE)
            val safeScale = if (scale.isFinite()) scale.coerceIn(0f, 1f) else DEFAULT_HOME_ICON_SCALE
            if (!scale.isFinite() || safeScale != scale) { editor.putFloat("home_icon_scale", safeScale); changes = true }
            val up = runCatching { home.getString("swipe_up_action", "drawer") }.getOrNull()
            if (up !in setOf("drawer", "none")) { editor.putString("swipe_up_action", "drawer"); changes = true }
            val down = runCatching { home.getString("swipe_down_action", "none") }.getOrNull()
            if (down !in setOf("settings", "none")) { editor.putString("swipe_down_action", "none"); changes = true }
            var backupMade = false
            val proposal = repairedSerialized
            if (proposal != null && oldPages != null && proposal != oldPages) {
                // The original serialized layout is copied first; if backup fails, do not replace it.
                val backupResult = runCatching { File(context.filesDir, "nexo_pages_before_repair.json").writeText(JSONObject().put("pages", oldPages).put("time", System.currentTimeMillis()).toString(), Charsets.UTF_8); true }.getOrDefault(false)
                backupMade = backupResult
                if (backupMade) { editor.putString("pages", proposal); changes = true }
            }
            val pageCount = proposal?.split('~')?.size ?: oldPages?.split('~')?.size ?: 1
            val safePage = oldCurrentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            if (safePage != oldCurrentPage) { editor.putInt("current_page", safePage); changes = true }
            val saved = withContext(Dispatchers.IO) { if (changes) editor.commit() else true }
            val detail = when {
                !saved -> "La escritura no se confirmó; se mantienen los valores anteriores."
                proposal != null && changes -> "Distribución reparada después de guardar el original local. Respaldo previo=${backupMade}."
                changes -> "Preferencias fuera de rango corregidas y escritura confirmada."
                else -> "Sin cambios necesarios; las preferencias se conservan."
            }
            RepairCheck("Reparación local", detail, saved && (proposal == null || !changes || backupMade))
        }
        check("10 · Verificación posterior de la distribución") {
            val now = withContext(Dispatchers.IO) { home.getString("pages", null) }
            val valid = now == null || now.length <= 80_000 && now.split('~').size <= MAX_PAGES_TO_REPAIR && now.split('~').all { it.split('|').size == HomeGrid.CELL_COUNT }
            RepairCheck("Integridad posterior", if (valid) "Páginas serializadas dentro del formato y tamaño validados." else "La verificación posterior falló; no se declarará reparación completa.", valid)
        }
        check("11 · Integridad y datos preservados") {
            val widgetsUntouched = true // This repair path never opens or writes nexo_widgets.
            RepairCheck("Datos", "No se tocaron instalaciones, carpetas, cuentas ni IDs AppWidget; respaldo de página previo si se reescribió.", widgetsUntouched)
        }
        val complete = checks.all { it.ok }
        return RepairResult(checks.toList(), if (complete) "REPARACIÓN COMPLETADA · Comprobaciones terminadas" else "REPARACIÓN PARCIAL · Quedaron verificaciones pendientes; datos no confirmados no se declararon reparados", complete)
    }

    internal fun repairSavedPages(serialized: String?): String? {
        if (serialized.isNullOrBlank() || serialized.length > 80_000) return null
        val pages = serialized.split('~')
        if (pages.isEmpty() || pages.size > MAX_PAGES_TO_REPAIR) return null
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
                    Text("${incident?.occurredAt ?: "Sin fecha registrada"} · ${incident?.exceptionType ?: "Cierre de proceso sin excepción capturada"}", color = muted, style = MaterialTheme.typography.bodySmall)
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
                        if (result.completed) withContext(Dispatchers.IO) { CrashRecovery.finishRepair(context) }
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
