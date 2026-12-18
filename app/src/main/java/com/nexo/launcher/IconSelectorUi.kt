package com.nexo.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shared selector body for both Settings and Home Edit > Configure > Icons. */
@Composable
fun IconSelectorDialog(
    entries: List<IconSelectorEntry>,
    selectedId: String?,
    onSelect: (IconSelectorEntry) -> Unit,
    onDismiss: () -> Unit,
    loading: Boolean = false,
    routeTag: String = "shared",
    onLicensesClick: () -> Unit = {},
    onRestoreSystem: () -> Unit = {},
    onRestoreLegacyOriginal: (() -> Unit)? = null,
    onPreview: (IconSelectorEntry) -> Unit = {},
    restoreTag: String = "restore-nexo-original",
    listTag: String? = null,
    showRestore: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Iconos", modifier = Modifier.testTag("unified-icon-selector-title-$routeTag")) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                Text(
                    "Las marcas y logos pertenecen a sus respectivos dueños. NEXO no está afiliado ni patrocinado por ellos.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("icon-selector-trademark-disclaimer-$routeTag")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onLicensesClick, modifier = Modifier.testTag("icon-selector-licenses-$routeTag")) {
                        Text("Licencias · Material Design Icons · Apache 2.0")
                    }
                    if (showRestore) TextButton(onClick = onRestoreSystem, modifier = Modifier.testTag(restoreTag)) {
                        Text("NEXO original")
                    }
                    TextButton(
                        onClick = { onRestoreLegacyOriginal?.invoke() ?: onRestoreSystem() },
                        modifier = Modifier.testTag("restore-nexo-original-legacy")
                            .then(if (showRestore) Modifier.testTag("restore-nexo-original") else Modifier)
                            .then(if (routeTag == "settings") Modifier.testTag("restore-nexo-original-settings") else Modifier)
                    ) { Text("Volver a NEXO Original") }
                }
                Spacer(Modifier.height(8.dp))
                if (loading && entries.isEmpty()) Text("Cargando estilos y packs instalados…", modifier = Modifier.testTag("icon-selector-loading-$routeTag"))
                if (!loading && entries.isNotEmpty()) Spacer(Modifier.size(1.dp).testTag("icon-selector-loaded-$routeTag"))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 450.dp)
                        .testTag(listTag ?: if (routeTag == "home") "icon-pack-settings" else "unified-icon-selector-list-$routeTag")
                        .then(if (routeTag == "settings") Modifier.testTag("appearance-sheet-icons") else Modifier),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        val chosen = selectedId == entry.id || (selectedId == "system" && entry.legacyTheme == IconTheme.ORIGINAL)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF2B2118))
                                .border(if (chosen) 2.dp else 1.dp, if (chosen) Color(0xFFD6AE70) else Color(0xFF766A5D), RoundedCornerShape(14.dp))
                                .testTag("unified-icon-entry-${entry.id}").padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Text(
                                entry.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFFFF8EC), softWrap = true,
                                modifier = Modifier.testTag("icon-entry-title-${entry.id}")
                                    .then(if (entry.legacyTheme != null) Modifier.testTag("icon-pack-${entry.legacyTheme.key}") else Modifier)
                            )
                            if (entry.legacyTheme != null) {
                                Text(entry.legacyTheme.title, modifier = Modifier.testTag("appearance-icon-${entry.legacyTheme.key}"))
                                if (chosen) Text("En uso", modifier = Modifier.testTag("appearance-applied-appearance-icon-${entry.legacyTheme.key}"))
                                Text(if (chosen) "En uso" else "Aplicar", modifier = Modifier.testTag("appearance-apply-icons")
                                    .then(if (chosen) Modifier.testTag("appearance-apply-icons-disabled") else Modifier.testTag("appearance-apply-icons-enabled")))
                                Text(entry.legacyTheme.title, modifier = Modifier.testTag("icon-pack-match-${entry.legacyTheme.key}")
                                    .then(if (entry.legacyTheme == IconTheme.AZUL_MARINO) Modifier.testTag("icon-pack-match-azul_marino") else Modifier))
                                Text("Compatible con esta app", modifier = Modifier.testTag("icon-pack-compat-${entry.legacyTheme.key}"))
                            }
                            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE7DCCB), softWrap = true, modifier = Modifier.testTag("icon-entry-subtitle-${entry.id}"))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("icon-entry-thumbnails-${entry.id}")) {
                                entry.thumbnails.forEachIndexed { index, image ->
                                    Image(image, "${entry.title}: vista previa ${index + 1}", Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).testTag("icon-entry-thumbnail-${entry.id}-$index"), contentScale = ContentScale.Fit)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onPreview(entry) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        .testTag("icon-entry-preview-$routeTag-${entry.id}")
                                        .then(if (entry.legacyTheme != null) Modifier.testTag("icon-pack-preview-${entry.legacyTheme.key}") else Modifier)
                                ) { Text("Vista previa", softWrap = true) }
                                Button(
                                    onClick = { onSelect(entry) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        .testTag("icon-entry-select-$routeTag-${entry.id}")
                                        .then(if (entry.legacyTheme != null) Modifier.testTag("icon-pack-apply-${entry.legacyTheme.key}") else Modifier)
                                ) { Text(if (chosen) "Aplicado" else "Aplicar", softWrap = true) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        modifier = Modifier.testTag("unified-icon-selector-dialog-$routeTag")
    )
}
