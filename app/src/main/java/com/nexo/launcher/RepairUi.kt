package com.nexo.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val RepairGold = Color(0xFFD6AE70)

@Composable
internal fun RepairDialog(
    busy: Boolean,
    progress: String,
    summary: String,
    onDismiss: () -> Unit,
    onStart: () -> Unit
) {
    val phases = listOf(
        "Validando inicio, páginas, dock, pack y ajustes",
        "Reindexando aplicaciones instaladas",
        "Reconstruyendo caché local",
        "Recargando widgets, hora y clima",
        "Verificando datos"
    )
    val finished = !busy && summary.isNotBlank()
    val active = phases.indexOfFirst { progress.contains(it, ignoreCase = true) }
    val percent = when { finished -> 100; active >= 0 -> ((active + 1) * 80 / phases.size); busy -> 0; else -> 0 }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.testTag("repair-dialog"),
        containerColor = Color(0xFF171411),
        titleContentColor = Color(0xFFF3EEE4),
        textContentColor = Color(0xFFD8D0C4),
        title = { Text("Revisar y reparar", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Revisión local de NEXO. No borra tus datos ni cambia el tema o el pack.", style = MaterialTheme.typography.bodySmall)
                if (busy || finished) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (finished) "Completado" else "Paso ${active.coerceAtLeast(0) + 1} de ${phases.size}", color = RepairGold, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("$percent%", color = Color(0xFFF3EEE4), modifier = Modifier.testTag("repair-percent"))
                    }
                    LinearProgressIndicator(
                        progress = { percent / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp).testTag("repair-progress-bar"),
                        color = RepairGold,
                        trackColor = Color(0xFF3A3229)
                    )
                    phases.forEachIndexed { index, label ->
                        val done = finished || (active >= 0 && index < active)
                        val current = busy && index == active
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (done) "✓" else if (current) "•" else "○", color = if (done || current) RepairGold else Color(0xFF81796E))
                            Text(label, color = if (done || current) Color(0xFFF3EEE4) else Color(0xFF9E9589), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (busy && active < 0 && progress.isNotBlank()) Text(progress, color = RepairGold, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("repair-current-step"))
                }
                if (summary.isNotBlank() && finished) Text(summary, color = Color(0xFFF3EEE4), fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("repair-summary"))
            }
        },
        confirmButton = {
            Button(onClick = onStart, enabled = !busy, modifier = Modifier.testTag("repair-start")) {
                Text(if (busy) "Revisando…" else if (finished) "Volver a revisar" else "Revisar y reparar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.testTag("repair-close")) { Text("Cerrar", color = RepairGold) } }
    )
}
