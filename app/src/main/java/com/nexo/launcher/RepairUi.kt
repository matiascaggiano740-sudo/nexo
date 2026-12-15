package com.nexo.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun RepairDialog(
    busy: Boolean,
    progress: String,
    summary: String,
    onDismiss: () -> Unit,
    onStart: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = Modifier.testTag("repair-dialog"),
        title = { Text("Revisar y reparar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NEXO revisa inicio, páginas, dock, iconos, ajustes y caché local. No borra datos ni cambia tu tema o pack.")
                if (progress.isNotBlank()) Text(progress, modifier = Modifier.testTag("repair-progress"), style = MaterialTheme.typography.bodySmall)
                if (summary.isNotBlank()) Text(summary, modifier = Modifier.testTag("repair-summary"), fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            Button(onClick = { if (!busy) onStart() }, enabled = !busy, modifier = Modifier.testTag("repair-start")) {
                Text(if (busy) "Revisando…" else "Revisar y reparar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.testTag("repair-close")) { Text("Cerrar") }
        }
    )
}
