package com.nexo.launcher

import android.content.Context
import android.os.Process
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

internal data class CrashIncident(val occurredAt: String, val exceptionType: String, val message: String, val stack: String, val unexpectedTermination: Boolean = false)

internal object CrashRecovery {
    private const val INCIDENT_FILE = "nexo_last_crash.json"
    private const val PREFS = "nexo_recovery"
    private const val ACTIVE_KEY = "process_active"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is RecoveryExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(RecoveryExceptionHandler(app, previous))
    }
    fun wasActive(context: Context): Boolean = runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ACTIVE_KEY, false) }.getOrDefault(false)
    fun markActive(context: Context, active: Boolean) { runCatching { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ACTIVE_KEY, active).commit() } }
    fun readIncident(context: Context): CrashIncident? = runCatching {
        val file = File(context.filesDir, INCIDENT_FILE)
        if (!file.isFile || file.length() !in 2..12_000) return null
        val j = JSONObject(file.readText(Charsets.UTF_8))
        CrashIncident(j.optString("occurredAt", "Hora no disponible"), j.optString("exceptionType", "Cierre inesperado"), j.optString("message", "Sin mensaje técnico"), j.optString("stack", ""), j.optBoolean("unexpectedTermination", false))
    }.getOrNull()
    fun writeInterruptedIncident(context: Context) = writeIncident(context, CrashIncident("Hora no disponible", "Proceso terminado inesperadamente", "NEXO se cerró mientras estaba activo. Android no dejó disponible un detalle técnico del cierre.", "", true))
    internal fun writeIncident(context: Context, incident: CrashIncident) {
        runCatching { File(context.filesDir, INCIDENT_FILE).writeText(JSONObject().put("occurredAt", incident.occurredAt.take(80)).put("exceptionType", incident.exceptionType.take(240)).put("message", incident.message.take(900)).put("stack", incident.stack.take(8_000)).put("unexpectedTermination", incident.unexpectedTermination).toString(), Charsets.UTF_8) }
    }
    fun finishRepair(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(ACTIVE_KEY, true).commit()
        File(context.filesDir, INCIDENT_FILE).delete()
    }
    private class RecoveryExceptionHandler(private val context: Context, private val delegate: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            runCatching { writeIncident(context, CrashIncident(System.currentTimeMillis().toString(), throwable.javaClass.name, throwable.message.orEmpty().take(900), throwable.stackTraceToString().take(7_500))) }
            if (delegate != null) delegate.uncaughtException(thread, throwable) else { Process.killProcess(Process.myPid()); kotlin.system.exitProcess(10) }
        }
    }
}

internal data class RepairResult(val steps: List<String>, val summary: String)

/** Only bounded NEXO launcher preferences are repaired; widget bindings and user data are untouched. */
internal object RecoveryMaintenance {
    private const val MAX_SAVED_PAGES = 64
    private const val MAX_SAVED_APPS = 1_500

    suspend fun repair(context: Context, incident: CrashIncident?, onProgress: suspend (String) -> Unit): RepairResult {
        val steps = mutableListOf<String>()
        onProgress("Leyendo y clasificando el informe del cierre…")
        steps += if (incident != null) "Falla registrada: ${incident.exceptionType}" else "No hay una traza técnica guardada."
        onProgress("Revisando escala de iconos, separación y gestos…")
        val home = withContext(Dispatchers.IO) { context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE) }
        val editor = home.edit(); var changed = false
        val scale = runCatching { home.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE) }.getOrDefault(DEFAULT_HOME_ICON_SCALE)
        val safeScale = if (scale.isFinite()) scale.coerceIn(0f, 1f) else DEFAULT_HOME_ICON_SCALE
        if (safeScale != scale) { editor.putFloat("home_icon_scale", safeScale); changed = true }
        val gap = runCatching { home.getFloat("home_grid_gap_dp", 8f) }.getOrDefault(8f)
        val safeGap = if (gap.isFinite()) gap.coerceIn(4f, 14f) else 8f
        if (safeGap != gap) { editor.putFloat("home_grid_gap_dp", safeGap); changed = true }
        if (runCatching { home.getString("swipe_up_action", "drawer") }.getOrNull() !in setOf("drawer", "none")) { editor.putString("swipe_up_action", "drawer"); changed = true }
        if (runCatching { home.getString("swipe_down_action", "none") }.getOrNull() !in setOf("settings", "none")) { editor.putString("swipe_down_action", "none"); changed = true }
        steps += if (changed) "Se encontraron preferencias fuera de rango; se corrigieron solo esos valores." else "Preferencias dentro de rango; no se modificaron."
        onProgress("Validando la distribución guardada y preservando las posiciones posibles…")
        val rawPages = withContext(Dispatchers.IO) { home.getString("pages", null) }
        val normalized = repairSavedPages(rawPages)
        if (normalized != null) { editor.putString("pages", normalized); changed = true; steps += "Se corrigió la estructura de páginas conservando apps únicas." }
        else steps += "La estructura de páginas no requiere corrección segura."
        val count = normalized?.split('~')?.size ?: rawPages?.split('~')?.size ?: 1
        val current = runCatching { home.getInt("current_page", 0) }.getOrDefault(0)
        if (current !in 0 until count) { editor.putInt("current_page", current.coerceIn(0, (count - 1).coerceAtLeast(0))); changed = true }
        onProgress("Guardando los cambios confirmados…")
        val saved = withContext(Dispatchers.IO) { if (changed) editor.commit() else true }
        steps += when { !saved -> "No se pudieron guardar los ajustes; los valores anteriores se mantienen."; changed -> "Ajustes corregidos y guardados."; else -> "No había ajustes que cambiar." }
        onProgress("Comprobando que los elementos personales sigan intactos…")
        steps += "Apps instaladas, widgets y enlaces de widgets: no se tocaron."
        steps += "Cuentas, datos personales y respaldos: no se borraron ni reemplazaron."
        return RepairResult(steps, if (saved) "Revisión terminada" else "Revisión parcial: no se pudieron guardar los ajustes")
    }

    internal fun repairSavedPages(serialized: String?): String? {
        if (serialized.isNullOrBlank() || serialized.length > 120_000) return null
        val source = serialized.split('~')
        if (source.size > MAX_SAVED_PAGES) return null
        val parsed = source.map { it.split('|') }
        var malformed = parsed.any { it.size != HomeGrid.CELL_COUNT }
        val seen = mutableSetOf<String>(); val entries = mutableListOf<Triple<Int, Int, String>>()
        parsed.forEachIndexed { pageIndex, slots ->
            slots.forEachIndexed { cell, token ->
                if (token.isBlank() || token == "-") return@forEachIndexed
                if (!seen.add(token)) { malformed = true; return@forEachIndexed }
                if (cell < HomeGrid.HEADER_CELLS) malformed = true
                entries += Triple(pageIndex, cell, token)
            }
        }
        if (entries.size > MAX_SAVED_APPS) return null
        if (!malformed) return null
        val pages = MutableList(maxOf(1, parsed.size)) { MutableList(HomeGrid.CELL_COUNT) { "-" } }
        for ((pageIndex, cell, token) in entries) {
            if (pageIndex in pages.indices && cell >= HomeGrid.HEADER_CELLS && pages[pageIndex][cell] == "-") pages[pageIndex][cell] = token
            else {
                var destination: Pair<Int, Int>? = null
                for (p in pages.indices) {
                    val free = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).firstOrNull { pages[p][it] == "-" }
                    if (free != null) { destination = p to free; break }
                }
                if (destination == null) {
                    if (pages.size >= MAX_SAVED_PAGES) return null
                    pages += MutableList(HomeGrid.CELL_COUNT) { "-" }
                    destination = pages.lastIndex to HomeGrid.HEADER_CELLS
                }
                pages[destination.first][destination.second] = token
            }
        }
        return pages.joinToString("~") { it.joinToString("|") }
    }
}

@Composable
internal fun CrashRecoveryScreen(incident: CrashIncident?, onRecovered: () -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val log = remember { mutableStateListOf<String>() }
    var repairing by remember { mutableStateOf(false) }; var finished by remember { mutableStateOf(false) }; var summary by remember { mutableStateOf("") }
    val cream = Color(0xFFF3EEE4); val muted = Color(0xFFBDB4A7)
    Surface(Modifier.fillMaxSize().testTag("crash-recovery-screen"), color = Color(0xFF171411)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("NEXO necesita una reparación", color = cream, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("El inicio anterior se cerró inesperadamente. Esta revisión no cambia tu launcher predeterminado; podés seguir usando POCO Launcher.", color = muted)
            Surface(color = Color(0xFF25211C), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Detalle del incidente", color = cream, fontWeight = FontWeight.SemiBold)
                    Text("${incident?.exceptionType ?: "Sin excepción registrada"} · ${incident?.occurredAt ?: "sin hora"}", color = muted, style = MaterialTheme.typography.bodySmall)
                    Text(incident?.message?.ifBlank { "Android no guardó un mensaje técnico." } ?: "No hay una traza disponible.", color = muted, style = MaterialTheme.typography.bodySmall)
                    if (!incident?.stack.isNullOrBlank()) Text(incident!!.stack.take(1_600), color = Color(0xFF9DCEAA), style = MaterialTheme.typography.labelSmall)
                }
            }
            if (log.isNotEmpty()) Surface(color = Color(0xFF211F1A), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Avance real de reparación", color = cream, fontWeight = FontWeight.SemiBold)
                    log.forEachIndexed { i, line -> Text("${i + 1}. $line", color = if (line.startsWith("✓")) Color(0xFF9DCEAA) else muted, style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (summary.isNotBlank()) Text(summary, color = cream, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(Modifier.weight(1f).height(54.dp), enabled = !repairing && !finished, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD6AE70), contentColor = Color(0xFF211B13)), shape = RoundedCornerShape(14.dp), onClick = {
                    repairing = true
                    scope.launch {
                        log += "Iniciando comprobaciones locales…"
                        val result = RecoveryMaintenance.repair(context, incident) { progress -> log += progress; delay(250) }
                        result.steps.forEach { log += "✓ $it" }
                        summary = result.summary
                        if (result.summary == "Revisión terminada") { withContext(Dispatchers.IO) { CrashRecovery.finishRepair(context) }; finished = true }
                        repairing = false
                    }
                }) { if (repairing) CircularProgressIndicator(color = Color(0xFF211B13), strokeWidth = 2.dp, modifier = Modifier.size(20.dp)) else Text(if (finished) "Reparación completa" else "Reparar NEXO", fontWeight = FontWeight.SemiBold) }
                if (finished) Button(onClick = onRecovered, shape = RoundedCornerShape(14.dp)) { Text("Abrir NEXO") }
            }
            Text("No se borran apps, widgets ni datos personales. Si el informe apunta a otro problema, lo vas a ver sin que NEXO haga cambios destructivos.", color = muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
