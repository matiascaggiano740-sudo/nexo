package com.nexo.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Shared selector body for both Settings and Home Edit > Configure > Icons. */
@OptIn(ExperimentalLayoutApi::class)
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
    val accent = LocalNexoAccent.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color(0xFF171411))
                    .navigationBarsPadding()
                    .testTag("unified-icon-selector-dialog-$routeTag")
            ) {
                Box(
                    Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF4B4339))
                )
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Iconos",
                        color = Color(0xFFF3EEE4), fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).testTag("unified-icon-selector-title-$routeTag")
                    )
                    TextButton(onClick = onDismiss) { Text("Cerrar", color = accent, fontWeight = FontWeight.SemiBold) }
                }
                Text(
                    "Las marcas y logos pertenecen a sus respectivos dueños. NEXO no está afiliado ni patrocinado por ellos.",
                    color = Color(0xFF9E9589), fontSize = 11.sp, lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                        .testTag("icon-selector-trademark-disclaimer-$routeTag")
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = onLicensesClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 36.dp).testTag("icon-selector-licenses-$routeTag")
                    ) { Text("Licencias · Material Design Icons · Apache 2.0", fontSize = 12.sp) }
                    if (showRestore) TextButton(
                        onClick = onRestoreSystem,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 36.dp).testTag(restoreTag)
                    ) { Text("NEXO original", fontSize = 12.sp) }
                    TextButton(
                        onClick = { onRestoreLegacyOriginal?.invoke() ?: onRestoreSystem() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 36.dp)
                            .testTag("restore-nexo-original-legacy")
                            .then(if (showRestore) Modifier.testTag("restore-nexo-original") else Modifier)
                            .then(if (routeTag == "settings") Modifier.testTag("restore-nexo-original-settings") else Modifier)
                    ) { Text("Volver a NEXO Original", fontSize = 12.sp) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF2C251E)))
                if (loading && entries.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            "Cargando estilos y packs instalados…", color = Color(0xFFBDB4A7),
                            modifier = Modifier.testTag("icon-selector-loading-$routeTag")
                        )
                    }
                } else if (entries.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp).testTag("icon-selector-empty-$routeTag"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No hay packs de íconos instalados", color = Color(0xFFF3EEE4), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "NEXO usa los packs instalados en el teléfono en formato ADW (el que usan Nova, Lawnchair y la mayoría). Instalá uno desde la tienda de apps y volvé a abrir esta lista.",
                            color = Color(0xFFBDB4A7), fontSize = 13.sp, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(1.dp).testTag("icon-selector-loaded-$routeTag"))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f)
                            .testTag(listTag ?: if (routeTag == "home") "icon-pack-settings" else "unified-icon-selector-list-$routeTag")
                            .then(if (routeTag == "settings") Modifier.testTag("appearance-sheet-icons") else Modifier),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            IconSelectorEntryCard(entry, selectedId, routeTag, onPreview, onSelect)
                        }
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 12.dp).height(52.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF241C12))
                ) { Text("Listo", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun IconSelectorEntryCard(
    entry: IconSelectorEntry,
    selectedId: String?,
    routeTag: String,
    onPreview: (IconSelectorEntry) -> Unit,
    onSelect: (IconSelectorEntry) -> Unit
) {
    val chosen = selectedId == entry.id || (selectedId == "system" && entry.legacyTheme == IconTheme.ORIGINAL)
    val accent = LocalNexoAccent.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (chosen) Color(0xFF2A2118) else Color(0xFF211C17))
            .border(
                if (chosen) 1.5.dp else 1.dp,
                if (chosen) accent else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(20.dp)
            )
            .testTag("unified-icon-entry-${entry.id}").padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("icon-entry-thumbnails-${entry.id}")
            ) {
                entry.thumbnails.forEachIndexed { index, image ->
                    Image(
                        image, "${entry.title}: vista previa ${index + 1}",
                        Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).testTag("icon-entry-thumbnail-${entry.id}-$index"),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    entry.title, color = Color(0xFFF3EEE4), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, softWrap = true,
                    modifier = Modifier.testTag("icon-entry-title-${entry.id}")
                )
                Text(
                    entry.subtitle, color = Color(0xFFBDB4A7), fontSize = 11.sp, lineHeight = 15.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis, softWrap = true,
                    modifier = Modifier.testTag("icon-entry-subtitle-${entry.id}")
                )
            }
        }
        if (entry.legacyTheme != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    entry.legacyTheme.title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("icon-pack-match-${entry.legacyTheme.key}")
                )
                Text(
                    "Compatible con esta app", color = Color(0xFF9E9589), fontSize = 11.sp,
                    modifier = Modifier.weight(1f).testTag("icon-pack-compat-${entry.legacyTheme.key}")
                )
                if (chosen) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "En uso", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("appearance-applied-appearance-icon-${entry.legacyTheme.key}")
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (entry.legacyTheme != null) OutlinedButton(
                onClick = { onPreview(entry) },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    .testTag("icon-entry-preview-$routeTag-${entry.id}"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) { Text("Vista previa", softWrap = true, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            Button(
                onClick = { onSelect(entry) },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    .testTag("icon-entry-select-$routeTag-${entry.id}"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF241C12))
            ) { Text(if (chosen) "Aplicado" else "Aplicar", softWrap = true, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
