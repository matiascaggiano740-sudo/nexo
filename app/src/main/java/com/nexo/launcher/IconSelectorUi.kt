package com.nexo.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Shared selector body for both Settings and Home Edit > Configure > Icons.
 *
 * Selection is staged: tapping a pack only marks it as pending. Nothing is persisted until the
 * user presses "Aplicar". "Cancelar", the close button, back and outside taps dismiss without
 * changing the applied icon pack.
 */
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
    restoreTag: String = "restore-nexo-original",
    listTag: String? = null,
    showRestore: Boolean = false,
) {
    val accent = LocalNexoAccent.current
    var pendingId by remember(selectedId, entries) { mutableStateOf(selectedId) }
    var showInstalledAdw by remember { mutableStateOf(false) }
    val visibleEntries = remember(entries, showInstalledAdw) {
        entries.filter { (it.adwPack != null) == showInstalledAdw }
    }
    val pendingEntry = entries.firstOrNull { it.id == pendingId }
    val canApply = pendingEntry != null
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
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("icon-selector-close-$routeTag")
                    ) { Text("Cerrar", color = accent, fontWeight = FontWeight.SemiBold) }
                }
                Text(
                    "Las marcas y logos pertenecen a sus respectivos dueños. NEXO no está afiliado ni patrocinado por ellos.",
                    color = Color(0xFF9E9589), fontSize = 11.sp, lineHeight = 15.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp)
                        .testTag("icon-selector-trademark-disclaimer-$routeTag")
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "NEXO · Original + 6 packs", color = if (!showInstalledAdw) accent else Color(0xFFBDB4A7),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (!showInstalledAdw) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { showInstalledAdw = false }.padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("icon-selector-tab-nexo-$routeTag")
                    )
                    Text(
                        "ADW instalados", color = if (showInstalledAdw) accent else Color(0xFFBDB4A7),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (showInstalledAdw) accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { showInstalledAdw = true }.padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("icon-selector-tab-adw-$routeTag")
                    )
                }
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
                } else if (visibleEntries.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().weight(1f).padding(horizontal = 24.dp).testTag("icon-selector-empty-$routeTag"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(if (showInstalledAdw) "No hay packs ADW instalados" else "No hay estilos disponibles", color = Color(0xFFF3EEE4), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (showInstalledAdw) "Los packs instalados compatibles aparecen acá. Los seis packs NEXO están en la pestaña anterior." else "Probá cerrar y volver a abrir el selector.",
                            color = Color(0xFFBDB4A7), fontSize = 13.sp, lineHeight = 18.sp,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(1.dp).testTag("icon-selector-loaded-$routeTag"))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                            .testTag(listTag ?: if (routeTag == "home") "icon-pack-settings" else "unified-icon-selector-list-$routeTag")
                            .then(if (routeTag == "settings") Modifier.testTag("appearance-sheet-icons") else Modifier),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = visibleEntries,
                            key = { it.id },
                            span = { entry ->
                                if (entry.id == "system" || entry.adwPack != null) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                            }
                        ) { entry ->
                            IconSelectorEntryCard(
                                entry = entry,
                                pendingId = pendingId,
                                appliedId = selectedId,
                                routeTag = routeTag,
                                onChoose = { pendingId = entry.id }
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(52.dp).testTag("icon-selector-cancel-$routeTag")
                    ) { Text("Cancelar", color = Color(0xFFBDB4A7), fontWeight = FontWeight.SemiBold) }
                    Button(
                        onClick = { pendingEntry?.let(onSelect) },
                        enabled = canApply,
                        modifier = Modifier.weight(1f).height(52.dp).testTag("icon-selector-apply-$routeTag"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = Color(0xFF241C12),
                            disabledContainerColor = Color(0xFF2A251F),
                            disabledContentColor = Color(0xFF8E8578)
                        )
                    ) { Text("Aplicar", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun IconSelectorEntryCard(
    entry: IconSelectorEntry,
    pendingId: String?,
    appliedId: String?,
    routeTag: String,
    onChoose: () -> Unit
) {
    val selected = pendingId == entry.id
    val applied = appliedId == entry.id
    val accent = LocalNexoAccent.current
    val wide = entry.id == "system" || entry.adwPack != null
    val thumbSize = if (wide) 38.dp else 26.dp
    val previewColumns = if (wide) 5 else 3
    val previews = entry.thumbnails.take(5).withIndex().toList()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (wide) 20.dp else 16.dp))
            .background(if (selected) Color(0xFF2A2118) else Color(0xFF211C17))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) accent else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(if (wide) 20.dp else 16.dp)
            )
            .testTag("unified-icon-entry-${entry.id}")
            .padding(if (wide) 12.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 8.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (wide) 5.dp else 3.dp),
            modifier = Modifier.testTag("icon-entry-thumbnails-${entry.id}")
        ) {
            previews.chunked(previewColumns).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(if (wide) 6.dp else 3.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEach { indexed ->
                        Image(
                            indexed.value, "${entry.title}: vista previa ${indexed.index + 1}",
                            Modifier.size(thumbSize).clip(RoundedCornerShape(if (wide) 10.dp else 7.dp))
                                .testTag("icon-entry-thumbnail-${entry.id}-${indexed.index}"),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                entry.title, color = Color(0xFFF3EEE4),
                fontSize = if (wide) 15.sp else 12.sp, lineHeight = if (wide) 19.sp else 15.sp,
                fontWeight = FontWeight.SemiBold, softWrap = true,
                textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("icon-entry-title-${entry.id}")
            )
            Text(
                entry.subtitle, color = Color(0xFFBDB4A7),
                fontSize = if (wide) 11.sp else 9.sp, lineHeight = if (wide) 15.sp else 12.sp,
                softWrap = true,
                textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                modifier = Modifier.fillMaxWidth().testTag("icon-entry-subtitle-${entry.id}")
            )
        }
        if (entry.legacyTheme != null) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    entry.themeTitle ?: entry.legacyTheme.title, color = accent,
                    fontSize = if (wide) 11.sp else 9.sp, lineHeight = if (wide) 14.sp else 11.sp,
                    fontWeight = FontWeight.Medium, softWrap = true, textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("icon-pack-match-${entry.legacyTheme.key}")
                )
                Text(
                    "Tema e iconos a juego", color = Color(0xFF9E9589),
                    fontSize = if (wide) 11.sp else 8.sp, lineHeight = if (wide) 14.sp else 10.sp,
                    softWrap = true, textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("icon-pack-compat-${entry.legacyTheme.key}")
                )
                if (applied) {
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "En uso", color = accent, fontSize = if (wide) 11.sp else 9.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("appearance-applied-appearance-icon-${entry.legacyTheme.key}")
                        )
                    }
                }
            }
        }
        Button(
            onClick = onChoose,
            modifier = Modifier.fillMaxWidth().heightIn(min = if (wide) 44.dp else 34.dp)
                .testTag("icon-entry-select-$routeTag-${entry.id}"),
            shape = RoundedCornerShape(if (wide) 14.dp else 10.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (applied || selected) accent else Color(0xFF3A3229),
                contentColor = if (applied || selected) Color(0xFF241C12) else Color(0xFFF3EEE4)
            )
        ) {
            Text(
                if (applied) "En uso" else if (selected) "Elegido" else "Elegir",
                softWrap = true, fontSize = if (wide) 13.sp else 10.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
}
