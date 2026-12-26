package com.nexo.launcher

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.app.LocaleManager
import android.os.LocaleList
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import android.app.WallpaperManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.io.File

@Composable
internal fun NexoSettingsDialog(
    onDismiss: () -> Unit,
    onDefaultHome: () -> Unit,
    onIcons: () -> Unit,
    onBackup: () -> Unit,
    onUpdates: () -> Unit,
    onDiagnostics: () -> Unit,
    onRepair: () -> Unit = {},
    onGestures: () -> Unit,
    onEditHome: () -> Unit = {},
    onResetLayout: () -> Unit = {},
    oneHandEnabled: Boolean = false,
    onOneHandChange: (Boolean) -> Unit = {},
    previewApps: List<AppItem>,
    homeCellHeightDp: Float,
    iconScale: Float,
    gridGapDp: Float,
    onGridGapChange: (Float) -> Unit,
    onIconScaleChange: (Float) -> Unit,
    showLabels: Boolean,
    personalization: NexoPersonalization,
    onPersonalizationChange: (NexoPersonalization) -> Unit,
    onWallpaperApplied: (String) -> Unit = {},
    temaPreviewActivity: MainActivity? = null,
    onApplyPreviewTheme: (NexoTema) -> Unit = {},
    onApplyPreviewIconPack: (IconTheme) -> Unit = {},
    onRefreshSelectedAdwPack: () -> Unit = {},
    selectedThemeId: String,
    selectedIconPack: IconTheme,
    temaPreviewCurrentPage: Int = 0,
    temaPreviewQuoteVisible: Boolean = false,
    temaPreviewNow: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    temaPreviewDate: String = "",
    temaPreviewWeather: WeatherInfo? = null,
    temaPreviewCity: String = "",
    temaPreviewHeaderMode: NexoHeaderMode = NexoHeaderMode.CLOCK_WEATHER
) {
    val accentColor = personalization.accent.color
    val ctx = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    var languagePickerVisible by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var appearanceSheet by remember { mutableStateOf<AppearanceSheetKind?>(null) }
    var iconPreselection by remember { mutableStateOf(selectedIconPack) }
    var selectorEntries by remember { mutableStateOf<List<IconSelectorEntry>>(emptyList()) }
    var selectorLoading by remember { mutableStateOf(false) }
    var selectedSelectorId by remember { mutableStateOf(selectedIconSelectorId(ctx, selectedIconPack)) }
    var showUnifiedIconSelector by remember { mutableStateOf(false) }
    var themePreselection by remember { mutableStateOf(NexoTemasStore.selectedThemeId(ctx)) }
    var wallpaperPreselection by remember { mutableStateOf(NexoWallpaperCatalog.selected(ctx)) }
    fun dismissAppearanceSheet() { appearanceSheet = null }
    var iconPreviews: Map<IconTheme, List<AppItem>> by remember(previewApps) {
        mutableStateOf(IconTheme.entries.associateWith { previewApps.take(4) })
    }
    var iconPreviewPacksAttempted by remember { mutableStateOf(emptySet<IconTheme>()) }
    LaunchedEffect(appearanceSheet, showUnifiedIconSelector) {
        if (showUnifiedIconSelector) {
            selectorLoading = true
            selectorEntries = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { loadIconSelectorEntries(ctx) }.getOrDefault(emptyList()) }
            selectedSelectorId = selectedIconSelectorId(ctx, selectedIconPack)
            selectorLoading = false
        }
        if (appearanceSheet == AppearanceSheetKind.ICONS) {
            appearanceSheet = null
            showUnifiedIconSelector = true
        }
    }
    val scope = rememberCoroutineScope()
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            // Stage the photo choice; it is persisted only when the user presses Aplicar.
            wallpaperPreselection = "photo"
        }
    }
    LaunchedEffect(Unit) { visible = true }
    fun close(after: () -> Unit = onDismiss) {
        visible = false
        scope.launch { delay(180); after() }
    }
    BackHandler(enabled = true) {
        if (showUnifiedIconSelector) showUnifiedIconSelector = false
        else if (appearanceSheet != null) dismissAppearanceSheet()
        else if (languagePickerVisible) languagePickerVisible = false
        else close()
    }
    Dialog(
        onDismissRequest = { if (showUnifiedIconSelector) showUnifiedIconSelector = false else if (appearanceSheet != null) dismissAppearanceSheet() else if (languagePickerVisible) languagePickerVisible = false else close() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val contentAlpha by animateFloatAsState(if (visible) 1f else 0f, tween(180), label = "settings-fade")
        val contentOffset by animateFloatAsState(if (visible) 0f else 18f, tween(180), label = "settings-slide")
        CompositionLocalProvider(LocalNexoAccent provides accentColor) {
        Surface(
            Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha; translationY = contentOffset * density },
            color = nexoTemaColor(NexoTema.porId(selectedThemeId).tokens.settings), contentColor = Color(0xFFF3EEE4)
        ) {
            if (languagePickerVisible) {
                NexoLanguagePanel(onDismiss = { languagePickerVisible = false })
            } else Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(localizedUiText("NEXO"), color = accentColor, style = MaterialTheme.typography.labelLarge)
                        Text(localizedUiText("Ajustes"), color = Color(0xFFF3EEE4), fontSize = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    }
                    TextButton(onClick = { close() }, modifier = Modifier.testTag("close-nexo-settings")) { Text(localizedUiText("Listo")) }
                }
                Text(localizedUiText("Tu inicio, a tu manera."), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp))
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).testTag("settings-content"), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
                    SettingsSection("APARIENCIA") {
                        val currentTheme = NexoTema.porId(selectedThemeId)
                        val currentWallpaperId = NexoWallpaperCatalog.selected(ctx)
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val shortcutWidth = ((maxWidth - 24.dp - 20.dp) / 3).coerceAtLeast(1.dp)
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp).testTag("appearance-shortcuts"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AppearanceShortcut("Iconos", selectedIconPack.title, iconPreviews[selectedIconPack].orEmpty(), Modifier.width(shortcutWidth), "appearance-open-icons") { iconPreselection = selectedIconPack; selectedSelectorId = selectedIconSelectorId(ctx, selectedIconPack); showUnifiedIconSelector = true }
                                AppearanceShortcut("Temas", currentTheme.titulo, previewApps.take(3), Modifier.width(shortcutWidth), "appearance-open-themes", temaPreview = currentTheme) { themePreselection = selectedThemeId; appearanceSheet = AppearanceSheetKind.THEMES }
                                AppearanceShortcut("Fondos", NexoWallpaperCatalog.title(ctx, currentWallpaperId), previewApps.take(4), Modifier.width(shortcutWidth), "appearance-open-wallpapers", wallpaperId = currentWallpaperId) { wallpaperPreselection = currentWallpaperId; appearanceSheet = AppearanceSheetKind.WALLPAPERS }
                            }
                        }
                        HomeIconSizeSettings(
                            previewApps = previewApps,
                            homeCellHeightDp = homeCellHeightDp,
                            iconScale = iconScale,
                            showLabels = showLabels,
                            onIconScaleChange = onIconScaleChange
                        )
                        Text(localizedUiText("Columnas y filas de la cuadrícula no se cambian en esta versión para no mover la distribución existente."), color = Color(0xFF9E9589), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
                    }
                    SettingsSection("Personalización NEXO") {
                        Text(localizedUiText("Color acento"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(
                            options = NexoAccent.entries,
                            selected = personalization.accent,
                            tag = "personalization-accent",
                            wrap = true,
                            optionColor = { it.color },
                            onSelect = { onPersonalizationChange(personalization.copy(accent = it)) }
                        )
                        PersonalizationSlider("Oscurecer fondo", personalization.wallpaperDim, 0f..0.6f, "personalization-wallpaper-dim", onChange = { onPersonalizationChange(personalization.copy(wallpaperDim = it)) })
                        PersonalizationSlider("Tinte cálido", personalization.wallpaperWarmTint, 0f..0.4f, "personalization-wallpaper-warm", onChange = { onPersonalizationChange(personalization.copy(wallpaperWarmTint = it)) })
                        Text(localizedUiText("Cabecera"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(NexoHeaderMode.entries, personalization.headerMode, "personalization-header", itemsPerRow = 2, wrapLabels = true) { onPersonalizationChange(personalization.copy(headerMode = it)) }
                        PersonalizationToggle("Mostrar nombres de iconos", personalization.showLabels, "personalization-show-labels") { onPersonalizationChange(personalization.copy(showLabels = it)) }
                        HomeGridSpacingSettings(gridGapDp, onGridGapChange)
                        Text(localizedUiText("Velocidad de página"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(NexoSwipeSpeed.entries, personalization.swipeSpeed, "personalization-swipe") { onPersonalizationChange(personalization.copy(swipeSpeed = it)) }
                        PersonalizationToggle("Mostrar dock", personalization.dockVisible, "personalization-dock-visible") { onPersonalizationChange(personalization.copy(dockVisible = it)) }
                        if (personalization.dockVisible) {
                            Text(localizedUiText("Cantidad en dock: ${personalization.dockCount}"), color = Color(0xFFF3EEE4), modifier = Modifier.padding(horizontal = 16.dp))
                            NexoSlider(value = personalization.dockCount.toFloat(), onValueChange = { onPersonalizationChange(personalization.copy(dockCount = it.toInt().coerceIn(3, 6))) }, valueRange = 3f..6f, steps = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("personalization-dock-count"))
                        }
                        Text(localizedUiText("Vidrio de carpetas"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(NexoFolderGlass.entries, personalization.folderGlass, "personalization-folder-glass") { onPersonalizationChange(personalization.copy(folderGlass = it)) }
                    }
                    SettingsSection("LAUNCHER") {
                        SettingsAction("⌂", "Launcher predeterminado", "Elegí qué inicio abre Android", "Abrir", "settings-default-home") { close(onDefaultHome) }
                        SettingsAction("↕", "Gestos de Inicio", "Configurá los deslizamientos verticales", "Cambiar", "settings-gestures") { close(onGestures) }
                        SettingsAction("✎", "Editar inicio", "Mover, quitar y agregar páginas, apps y widgets", "Editar", "settings-edit-home") { close(onEditHome) }
                        SettingsAction("↺", "Restaurar diseño por defecto", "Reemplazá páginas, accesos y carpetas del escritorio", "Restaurar", "settings-reset-layout") { onResetLayout() }
                        Row(Modifier.fillMaxWidth().testTag("settings-one-hand"), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(localizedUiText("Modo una mano"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.bodyLarge)
                                Text(localizedUiText("Bajá el inicio para alcanzarlo mejor"), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = oneHandEnabled, onCheckedChange = onOneHandChange)
                        }
                    }
                    SettingsSection("RESPALDO") {
                        SettingsAction("▤", "Copia de seguridad", "Guardá o restaurá tu inicio", "Abrir", "settings-backup") { close(onBackup) }
                    }
                    SettingsSection("ACTUALIZACIONES") {
                        SettingsAction("↻", "Actualizaciones", "Consultá versión y novedades", "Buscar", "settings-updates") { close(onUpdates) }
                        SettingsAction("⌁", "Diagnóstico de NEXO", "Incidentes y última reparación, solo en este teléfono", "Ver", "settings-diagnostics") { close(onDiagnostics) }
                        SettingsAction("⚒", "Revisar y reparar", "Revisa inicio, apps, dock, iconos y widgets sin borrar datos", "Revisar", "settings-repair") { close(onRepair) }
                    }
                    SettingsSection("COMUNIDAD") {
                        SettingsAction("✉", "Comentarios", "Contame qué te gusta y qué mejorarías", "Escribir", "settings-comments") { showComments = true }
                    }
                    SettingsSection("IDIOMA") {
                        SettingsAction("文", "Idioma de NEXO", "Elegí el idioma del launcher", "Cambiar", "settings-language") { languagePickerVisible = true }
                    }
                    Text(localizedUiText("Los permisos de Android se solicitan solo cuando activás una función que los necesita."),
                        color = Color(0xFF9E9589), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
                }
            }
        }
        if (showComments) NexoCommentsDialog(onDismiss = { showComments = false })
        }
    }
    if (showUnifiedIconSelector) IconSelectorDialog(
        entries = selectorEntries,
        selectedId = selectedSelectorId,
        loading = selectorLoading,
        routeTag = "settings",
        restoreTag = "restore-nexo-original-settings",
        listTag = "unified-icon-selector-list-settings",
        showRestore = true,
        onRestoreLegacyOriginal = {
            onApplyPreviewTheme(NexoTema.ORIGINAL)
            IconSelectorStore.selectLegacy(ctx, IconTheme.ORIGINAL)
            selectedSelectorId = "system"
            iconPreselection = IconTheme.ORIGINAL
            showUnifiedIconSelector = false
        },
        onRestoreSystem = {
            onApplyPreviewTheme(NexoTema.ORIGINAL)
            IconSelectorStore.selectLegacy(ctx, IconTheme.ORIGINAL)
            selectedSelectorId = "system"
            iconPreselection = IconTheme.ORIGINAL
            showUnifiedIconSelector = false
        },
        onDismiss = { showUnifiedIconSelector = false },
        onSelect = { entry ->
            val applied = when {
                entry.adwPack != null -> IconSelectorStore.selectAdw(ctx, entry.adwPack.packageName)
                entry.id == "system" -> IconSelectorStore.selectSystem(ctx)
                entry.embeddedStyle != null -> IconSelectorStore.selectEmbedded(ctx, entry.embeddedStyle, entry.legacyTheme ?: legacyThemeForEmbeddedStyle(entry.embeddedStyle))
                else -> false
            }
            if (applied) {
                selectedSelectorId = entry.id
                iconPreselection = entry.legacyTheme ?: selectedIconPack
                showUnifiedIconSelector = false
                onRefreshSelectedAdwPack()
            }
        }
    )
    appearanceSheet?.let { kind ->
        val currentThemeId = NexoTemasStore.selectedThemeId(ctx)
        val currentPack = NexoTemasStore.selectedIconPack(ctx)
        val currentWallpaperId = NexoWallpaperCatalog.selected(ctx)
        AppearanceSelectionSheet(
            kind = kind,
            selectedIcon = iconPreselection,
            selectedTheme = themePreselection,
            selectedWallpaper = wallpaperPreselection,
            iconPreviews = iconPreviews,
            themePreviewApps = previewApps,
            wallpaperAppliedId = currentWallpaperId,
            onSelectIcon = { iconPreselection = it },
            onSelectTheme = { themePreselection = it },
            onSelectWallpaper = { wallpaperPreselection = it },
            onPickPhoto = {
                runCatching { wallpaperPickerLauncher.launch(Intent(Intent.ACTION_SET_WALLPAPER)) }
                    .onFailure { Toast.makeText(ctx, localizedUiText("No se pudo abrir el selector de fondos", ctx), Toast.LENGTH_SHORT).show() }
            },
            temaPreviewActivity = temaPreviewActivity,
            homeCellHeightDp = homeCellHeightDp,
            showLabels = showLabels,
            currentPage = temaPreviewCurrentPage,
            quoteVisible = temaPreviewQuoteVisible,
            now = temaPreviewNow,
            date = temaPreviewDate,
            weather = temaPreviewWeather,
            city = temaPreviewCity,
            headerMode = temaPreviewHeaderMode,
            wallpaperDim = personalization.wallpaperDim,
            wallpaperWarmTint = personalization.wallpaperWarmTint,
            onDismiss = ::dismissAppearanceSheet,
            onApply = {
                var applied = true
                when (kind) {
                    AppearanceSheetKind.ICONS -> Unit
                    AppearanceSheetKind.THEMES -> onApplyPreviewTheme(NexoTema.porId(themePreselection))
                    AppearanceSheetKind.WALLPAPERS -> {
                        if (wallpaperPreselection == "photo" || wallpaperPreselection == NexoWallpaperCatalog.SYSTEM_ID) {
                            applied = ctx.getSharedPreferences("nexo_appearance", 0).edit().putString("wallpaper_id", wallpaperPreselection).commit()
                        } else {
                            val normalized = NexoWallpaperCatalog.normalize(ctx, wallpaperPreselection)
                            val bitmap = runCatching { NexoWallpaperCatalog.load(ctx, normalized)?.asAndroidBitmap() }.getOrNull()
                            applied = normalized.startsWith("nexo:") && bitmap != null
                            if (applied) applied = ctx.getSharedPreferences("nexo_appearance", 0).edit().putString("wallpaper_id", normalized).commit()
                            if (applied && bitmap != null) {
                                // Only an explicit user choice of an internal NEXO wallpaper changes the phone wallpaper.
                                runCatching { WallpaperManager.getInstance(ctx).setBitmap(bitmap) }
                                    .onFailure { Toast.makeText(ctx, localizedUiText("Se aplicó dentro de NEXO, pero Android no permitió cambiar el fondo del teléfono", ctx), Toast.LENGTH_SHORT).show() }
                            }
                            if (!applied) Toast.makeText(ctx, localizedUiText("No se pudo aplicar el fondo; se mantiene el fondo del sistema", ctx), Toast.LENGTH_SHORT).show()
                        }
                        if (applied) onWallpaperApplied(NexoWallpaperCatalog.normalize(ctx, wallpaperPreselection))
                    }
                }
                if (applied) appearanceSheet = null
            }
        )
    }

}

private enum class AppearanceSheetKind { ICONS, THEMES, WALLPAPERS }

private fun appearanceWallpaperTitle(context: android.content.Context, id: String): String = NexoWallpaperCatalog.title(context, id)

@Composable
private fun AppearanceShortcut(label: String, current: String, apps: List<AppItem>, modifier: Modifier = Modifier, testTag: String, surfaceColor: Color = Color(0xFF171411), wallpaperId: String? = null, temaPreview: NexoTema? = null, onClick: () -> Unit) {
    val accent = LocalNexoAccent.current
    Column(
        modifier.fillMaxWidth().height(122.dp).testTag(testTag).clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF2B2520)).border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).semantics { contentDescription = "$label, $current" }.padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(12.dp)).background(surfaceColor), contentAlignment = Alignment.Center) {
            when {
                temaPreview != null -> CompactThemeSwatch(temaPreview, apps)
                label == "Iconos" && apps.isNotEmpty() -> BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 1.dp)) {
                    val iconSize = minOf(20.dp, ((maxWidth - 6.dp) / 4).coerceAtLeast(1.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(iconSize), contentScale = ContentScale.Fit) }
                    }
                }
                wallpaperId != null && wallpaperId.startsWith("nexo:") -> WallpaperShortcutPreview(wallpaperId.removePrefix("nexo:"), apps)
                label == "Fondos" && wallpaperId == "system" -> SystemWallpaperHomePreview(apps, compact = true)
                label == "Fondos" -> Text("▧", color = accent, fontSize = 23.sp)
                else -> Text("NEXO", color = Color(0xFFD6AE70), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Text(localizedUiText(label), color = Color(0xFFF3EEE4), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 1.dp))
        Text(if (label == "Fondos") current else localizedUiText(current), color = Color(0xFFBDB4A7), fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 3.dp))
    }
}

@Composable
private fun CompactThemeSwatch(tema: NexoTema, apps: List<AppItem>) {
    val tokens = tema.tokens
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(nexoTemaColor(tokens.drawer)).padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth(0.68f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(nexoTemaColor(tokens.headerPill)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            apps.take(3).forEach { app ->
                Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(nexoTemaColor(tokens.card)), contentAlignment = Alignment.Center) {
                    Image(app.icon, app.label, Modifier.size(15.dp), contentScale = ContentScale.Fit)
                }
            }
        }
        Box(Modifier.fillMaxWidth(0.78f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(nexoTemaColor(tokens.dock)))
    }
}

@Composable
private fun WallpaperShortcutPreview(id: String, apps: List<AppItem>) {
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).testTag("wallpaper-shortcut-preview-$id")) {
        WallpaperBackgroundLayer(id)
        Column(Modifier.fillMaxSize().padding(5.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text("09:41", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(18.dp)) } }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.42f)).padding(2.dp), horizontalArrangement = Arrangement.SpaceEvenly) { apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(15.dp)) } }
        }
    }
}

@Composable
private fun WallpaperHomePreview(
    id: String, previewApps: List<AppItem>, activity: MainActivity?, homeCellHeightDp: Float,
    showLabels: Boolean, currentPage: Int, quoteVisible: Boolean, now: java.time.LocalDateTime,
    date: String, weather: WeatherInfo?, city: String, headerMode: NexoHeaderMode,
    wallpaperDim: Float, wallpaperWarmTint: Float
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf(previewApps) }
    val pack = NexoTemasStore.selectedIconPack(context)
    LaunchedEffect(pack) { apps = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { loadApps(context, pack) }.getOrDefault(previewApps) } }
    val data = remember(context, activity, currentPage, quoteVisible, homeCellHeightDp) {
        readNexoTemaPreviewData(context, activity, currentPage, quoteVisible, homeCellHeightDp)
    }
    val selectedTheme = NexoTema.porId(NexoTemasStore.selectedThemeId(context))
    Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(12.dp)).testTag("wallpaper-preview-home-$id")) {
        WallpaperBackgroundLayer(id)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = wallpaperDim.coerceIn(0f, 0.60f))))
        Box(Modifier.fillMaxSize().background(Color(0xFFD6AE70).copy(alpha = wallpaperWarmTint.coerceIn(0f, 0.4f))))
        NexoTemaHomePreview(apps, apps.associateBy { it.pkg }, data, activity, homeCellHeightDp, showLabels, selectedTheme.tokens, now, date, weather, city, headerMode)
    }
}

@Composable
private fun WallpaperBackgroundLayer(id: String) {
    val context = LocalContext.current
    var bitmap by remember(id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(id) { bitmap = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { NexoWallpaperCatalog.load(context, id) }.getOrNull() } }
    bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

@Composable
private fun SystemWallpaperHomePreview(apps: List<AppItem>, compact: Boolean = false) {
    val context = LocalContext.current
    val wallpaper = remember(context) { runCatching {
        WallpaperManager.getInstance(context).drawable?.toBitmap(480, 800)?.asImageBitmap()
    }.getOrNull() }
    Box(
        Modifier.fillMaxWidth().then(if (compact) Modifier.fillMaxHeight() else Modifier.height(120.dp))
            .clip(RoundedCornerShape(if (compact) 0.dp else 12.dp)).background(Color(0xFF24211D))
            .testTag("wallpaper-preview-home-system")
    ) {
        wallpaper?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (compact) {
            Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text("09:41", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.42f)).padding(2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(16.dp)) }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text("09:41 · Sistema", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(20.dp)) } }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.4f)).padding(3.dp), horizontalArrangement = Arrangement.SpaceEvenly) { apps.take(4).forEach { Image(it.icon, it.label, Modifier.size(18.dp)) } }
            }
        }
    }
}

@Composable
private fun AppearanceSelectionSheet(
    kind: AppearanceSheetKind, selectedIcon: IconTheme, selectedTheme: String, selectedWallpaper: String,
    iconPreviews: Map<IconTheme, List<AppItem>>, themePreviewApps: List<AppItem>, wallpaperAppliedId: String,
    onSelectIcon: (IconTheme) -> Unit, onSelectTheme: (String) -> Unit, onSelectWallpaper: (String) -> Unit,
    onPickPhoto: () -> Unit, temaPreviewActivity: MainActivity?, homeCellHeightDp: Float, showLabels: Boolean,
    currentPage: Int, quoteVisible: Boolean, now: java.time.LocalDateTime, date: String, weather: WeatherInfo?, city: String,
    headerMode: NexoHeaderMode, wallpaperDim: Float, wallpaperWarmTint: Float,
    onDismiss: () -> Unit, onApply: () -> Unit
) {
    val selectedId = when (kind) { AppearanceSheetKind.ICONS -> selectedIcon.key; AppearanceSheetKind.THEMES -> selectedTheme; AppearanceSheetKind.WALLPAPERS -> selectedWallpaper }
    val appliedId = when (kind) { AppearanceSheetKind.ICONS -> NexoTemasStore.selectedIconPack(LocalContext.current).key; AppearanceSheetKind.THEMES -> NexoTemasStore.selectedThemeId(LocalContext.current); AppearanceSheetKind.WALLPAPERS -> wallpaperAppliedId }
    val accent = LocalNexoAccent.current
    val context = LocalContext.current
    val wallpapers = remember(context) { NexoWallpaperCatalog.all(context) }
    val title = when(kind) { AppearanceSheetKind.ICONS -> "Iconos"; AppearanceSheetKind.THEMES -> "Temas"; AppearanceSheetKind.WALLPAPERS -> "Fondos de pantalla" }
    val subtitle = when(kind) { AppearanceSheetKind.ICONS -> "Elegí un pack."; AppearanceSheetKind.THEMES -> "Elegí un tema."; AppearanceSheetKind.WALLPAPERS -> "Elegí un fondo." }
    var sheetVisible by remember { mutableStateOf(false) }
    val sheetProgress by androidx.compose.animation.core.animateFloatAsState(if (sheetVisible) 0f else 1f, androidx.compose.animation.core.tween(220), label = "appearance-sheet-slide")
    LaunchedEffect(Unit) { sheetVisible = true }
    val scope = rememberCoroutineScope()
    fun closeSheet() { scope.launch { sheetVisible = false; kotlinx.coroutines.delay(230); onDismiss() } }
    androidx.compose.ui.window.Dialog(onDismissRequest = ::closeSheet, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)).pointerInput(kind) { detectTapGestures { closeSheet() } },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.92f).graphicsLayer { translationY = size.height * sheetProgress }
                    .pointerInput(kind) { detectTapGestures { } }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFF171411))
                    .navigationBarsPadding().testTag("appearance-sheet-${kind.name.lowercase()}")
            ) {
                Box(Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF4B4339)))
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp).pointerInput(kind) { var drag = 0f; detectVerticalDragGestures(onVerticalDrag = { _, amount -> drag += amount }, onDragEnd = { if (drag > 90f) closeSheet() }) }.testTag("appearance-sheet-header-${kind.name.lowercase()}"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(localizedUiText(title), color = Color(0xFFF3EEE4), fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text(localizedUiText(subtitle), color = Color(0xFFBDB4A7), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    TextButton(onClick = ::closeSheet, modifier = Modifier.testTag("appearance-sheet-close-${kind.name.lowercase()}")) { Text("×", color = accent, fontSize = 28.sp) }
                }
                LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp).testTag("appearance-grid-${kind.name.lowercase()}"), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 10.dp, bottom = 16.dp)) {
                    when (kind) {
                        AppearanceSheetKind.ICONS -> Unit
                        AppearanceSheetKind.THEMES -> items(NexoTema.orden, key = { "theme-${it.id}" }) { tema ->
                            val model = nexoTemaCardModels(appliedId).first { it.tema == tema }
                            NexoTemaCard(model, themePreviewApps, selected = selectedId == tema.id, previewHeight = 125.dp) { onSelectTheme(tema.id) }
                        }
                        AppearanceSheetKind.WALLPAPERS -> {
                            item(key = "wallpaper-system") {
                                AppearanceChoiceCard("Fondo del sistema", selectedId == NexoWallpaperCatalog.SYSTEM_ID, appliedId == NexoWallpaperCatalog.SYSTEM_ID, "appearance-wallpaper-system", onClick = { onSelectWallpaper(NexoWallpaperCatalog.SYSTEM_ID) }) {
                                    SystemWallpaperHomePreview(themePreviewApps)
                                }
                            }
                            item(key = "wallpaper-photo") {
                                AppearanceChoiceCard("Tu foto", selectedId == "photo", appliedId == "photo", "appearance-wallpaper-photo", onClick = onPickPhoto) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("▧", color = accent, fontSize = 28.sp)
                                        Text(localizedUiText("Elegí una foto de tu galería"), color = Color(0xFF9E9589), fontSize = 10.sp)
                                    }
                                }
                            }
                            items(wallpapers, key = { "wallpaper-${it.id}" }) { wallpaper ->
                                val id = NexoWallpaperCatalog.persistedId(wallpaper.id)
                                AppearanceChoiceCard(wallpaper.title, selectedId == id, appliedId == id, "appearance-wallpaper-${wallpaper.id}", onClick = { onSelectWallpaper(id) }, canonicalName = wallpaper.assetPath != null) {
                                    WallpaperHomePreview(wallpaper.id, themePreviewApps, temaPreviewActivity, homeCellHeightDp, showLabels, currentPage, quoteVisible, now, date, weather, city, headerMode, wallpaperDim, wallpaperWarmTint)
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = onApply, enabled = selectedId != appliedId,
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 12.dp).height(52.dp).testTag("appearance-apply-${kind.name.lowercase()}"),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF241C12), disabledContainerColor = Color(0xFF2A251F), disabledContentColor = Color(0xFF8E8578))
                ) { Text(localizedUiText(if (selectedId == appliedId) "En uso" else "Aplicar"), fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun AppearanceChoiceCard(title: String, selected: Boolean, applied: Boolean, tag: String, onClick: () -> Unit, canonicalName: Boolean = false, preview: @Composable () -> Unit) {
    val accent = LocalNexoAccent.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF211C17))
            .border(if (selected) 2.dp else 1.dp, if (selected || applied) accent else Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(8.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(125.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF171411)), contentAlignment = Alignment.Center) {
            preview()
            if (applied) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(50)).background(accent).padding(horizontal = 8.dp, vertical = 3.dp).testTag("appearance-applied-$tag"),
                contentAlignment = Alignment.Center
            ) { Text("✓", color = Color(0xFF2B2118), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        Text(
            if (canonicalName) title else localizedUiText(title),
            color = if (selected || applied) Color(0xFFF3EEE4) else Color(0xFFDDD5C7),
            fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, softWrap = true,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
        )
    }
}


@Composable
fun NexoCommentsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var texto by remember { mutableStateOf("") }
    var tipo by remember { mutableStateOf("Mejora") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Comentarios NEXO") },
        text = {
            Column {
                Text("La estética de NEXO no se toca. Contame qué opción, efecto o arreglo te serviría.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                    TextButton(onClick = { tipo = "Mejora" }, modifier = Modifier.testTag("comment-type-improvement")) { Text(if (tipo == "Mejora") "✓ Mejora" else "Mejora") }
                    TextButton(onClick = { tipo = "Problema" }, modifier = Modifier.testTag("comment-type-issue")) { Text(if (tipo == "Problema") "✓ Problema" else "Problema") }
                }
                OutlinedTextField(texto, { texto = it }, label = { Text("Tu comentario") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val asunto = "Comentario NEXO - $tipo"
                val cuerpo = "Comentario:\n$texto\n\nVersión: ${BuildConfig.VERSION_NAME}"
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:matiascaggiano740@gmail.com?subject=${Uri.encode(asunto)}&body=${Uri.encode(cuerpo)}"))
                runCatching { ctx.startActivity(intent) }
                onDismiss()
            }) { Text("Enviar por mail") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun NexoLanguagePanel(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val selectedLanguage = if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales
            .toLanguageTags().substringBefore(',').substringBefore('-').takeIf(String::isNotBlank)
    } else null
    val choices = listOf(
        "en" to ("English" to "EN"),
        "es" to ("Español" to "ES"),
        "fr" to ("Français" to "FR"),
        "it" to ("Italiano" to "IT"),
        "ko" to ("한국어" to "KO"),
        "ja" to ("日本語" to "JA")
    )
    fun chooseLanguage(language: String?) {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(context, localizedUiText("En Android 12 o anteriores, cambiá el idioma desde los ajustes del sistema.", context), Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language)
        }.onFailure {
            Toast.makeText(context, localizedUiText("No se pudo cambiar el idioma de NEXO", context), Toast.LENGTH_LONG).show()
        }
    }
    Surface(Modifier.fillMaxSize().testTag("language-settings-screen"), color = Color(0xFF171411), contentColor = Color(0xFFF3EEE4)) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp).testTag("language-settings-back")
                    ) {
                        Text("←", color = LocalNexoAccent.current, fontSize = 25.sp)
                    }
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(localizedUiText("NEXO"), color = LocalNexoAccent.current, style = MaterialTheme.typography.labelLarge)
                        Text(localizedUiText("Idioma de NEXO"), color = Color(0xFFF3EEE4), fontSize = 26.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    }
                }
                Text(
                    localizedUiText("Personalizá el idioma de la experiencia NEXO."),
                    color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 20.dp)
                )
                Text(localizedUiText("IDIOMA"), color = LocalNexoAccent.current, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                    LanguageChoiceRow(
                        title = localizedUiText("Predeterminado del sistema"),
                        subtitle = localizedUiText("Usar el idioma del teléfono"),
                        code = "OS",
                        selected = selectedLanguage == null,
                        tag = "language-option-system",
                        onClick = { chooseLanguage(null) }
                    )
                    HorizontalDivider(color = Color(0xFF3B342B), modifier = Modifier.padding(vertical = 12.dp))
                    choices.forEach { (tag, label) ->
                        LanguageChoiceRow(
                            title = label.first,
                            subtitle = when (tag) {
                                "en" -> "United States"
                                "es" -> "Argentina"
                                "fr" -> "France"
                                "it" -> "Italia"
                                "ko" -> "Korean"
                                else -> "Japanese"
                            },
                            code = label.second,
                            selected = selectedLanguage == tag,
                            tag = "language-option-$tag",
                            onClick = { chooseLanguage(tag) }
                        )
                    }
                }
                Text(
                    localizedUiText("El cambio se aplica a NEXO; no modifica el idioma del teléfono."),
                    color = Color(0xFF8E8578), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, bottom = 4.dp)
                )
            }
        }
}

@Composable
private fun LanguageChoiceRow(
    title: String,
    subtitle: String,
    code: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color(0xFF332B20) else Color(0xFF211D18),
        border = BorderStroke(1.dp, if (selected) LocalNexoAccent.current else Color(0xFF39332B))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) LocalNexoAccent.current else Color(0xFF302A22)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(code, color = if (selected) Color(0xFF211B13) else LocalNexoAccent.current,
                        style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleMedium)
                Text(subtitle, color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall)
            }
            if (selected) Text("✓", color = LocalNexoAccent.current, fontSize = 20.sp, modifier = Modifier.padding(start = 10.dp))
        }
    }
}


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun NexoSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0
) {
    val accent = LocalNexoAccent.current
    val span = (valueRange.endInclusive - valueRange.start).let { if (it == 0f) 1f else it }
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        modifier = modifier,
        thumb = {
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(Color(0xFF171411)).border(2.dp, accent, RoundedCornerShape(50)),
                contentAlignment = Alignment.Center
            ) { Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(accent)) }
        },
        track = {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3E372E))) {
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(accent))
            }
        }
    )
}

@Composable
private fun PersonalizationSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(localizedUiText("$title · ${(value * 100).toInt()}%"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.bodyMedium)
        NexoSlider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.fillMaxWidth().testTag(tag))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> NexoSegmentedControl(
    options: List<T>, selected: T, tag: String, wrap: Boolean = false,
    itemsPerRow: Int? = null, wrapLabels: Boolean = false,
    optionColor: ((T) -> Color)? = null, onSelect: (T) -> Unit
) where T : Enum<T> {
    fun key(option: T): String = when (option) {
        is NexoAccent -> option.key
        is NexoHeaderMode -> option.key
        is NexoSwipeSpeed -> option.key
        is NexoFolderGlass -> option.key
        else -> option.name.lowercase()
    }
    fun title(option: T): String = when (option) {
        is NexoAccent -> option.title
        is NexoHeaderMode -> option.title
        is NexoSwipeSpeed -> option.title
        is NexoFolderGlass -> option.title
        else -> option.name
    }
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp), color = Color(0xFF211B16),
        shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Color(0xFFD6AE70).copy(alpha = 0.18f))) {
        FlowRow(Modifier.fillMaxWidth().padding(5.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(5.dp),
            maxItemsInEachRow = itemsPerRow ?: if (wrap) 3 else options.size) {
            options.forEach { option ->
                val isSelected = option == selected
                Surface(Modifier.weight(1f).testTag("$tag-${key(option)}").clickable { onSelect(option) },
                    shape = RoundedCornerShape(12.dp), color = if (isSelected) Color(0xFFD6AE70) else Color(0xFF3A342C),
                    border = if (isSelected) BorderStroke(1.dp, Color(0xFFF0D39F)) else null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        optionColor?.invoke(option)?.let { color ->
                            Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(color)); Spacer(Modifier.width(5.dp))
                        }
                        Text(localizedUiText(title(option)), color = if (isSelected) Color(0xFF30261A) else Color(0xFFF3EEE4),
                            style = MaterialTheme.typography.labelMedium, maxLines = if (wrapLabels) 2 else 1, softWrap = wrapLabels)
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalizationToggle(title: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(localizedUiText(title), color = Color(0xFFF3EEE4), modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HomeGridSpacingSettings(gapDp: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(localizedUiText("Separación de la cuadrícula"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall)
        Text(localizedUiText("Ajustá el espacio entre apps y widgets."), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall)
        NexoSlider(value = gapDp, onValueChange = onChange, valueRange = 4f..14f, steps = 4,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp).testTag("home-grid-gap-slider"))
        Text("${localizedUiText("Separación actual")}: ${gapDp.toInt()} dp", color = Color(0xFFBDB4A7), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun HomeIconSizeSettings(
    previewApps: List<AppItem>,
    homeCellHeightDp: Float,
    iconScale: Float,
    showLabels: Boolean,
    onIconScaleChange: (Float) -> Unit
) {
    val sizing = homeIconSizing(homeCellHeightDp, iconScale, showLabels)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(localizedUiText("Tamaño de iconos"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall)
        Text(localizedUiText("Agrandá o achicá iconos y nombres juntos."), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall)
        Surface(
            Modifier.fillMaxWidth().testTag("home-icon-size-preview"),
            color = Color(0xFF171411),
            shape = RoundedCornerShape(20.dp)
        ) {
            if (previewApps.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    previewApps.take(2).forEachIndexed { index, app ->
                        Column(
                            Modifier.width(sizing.iconSizeDp.dp + 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                app.icon, app.label,
                                Modifier.size(sizing.iconSizeDp.dp)
                                    .testTag("home-icon-preview-app-$index-image"),
                                contentScale = ContentScale.Crop
                            )
                            if (showLabels) Text(
                                localizedUiText(app.label), color = Color.White,
                                fontSize = sizing.labelFontSizeSp.sp,
                                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(top = sizing.labelTopGapDp.dp)
                            )
                        }
                    }
                    FolderIcon(
                        "Carpeta", previewApps.take(9), sizing.iconSizeDp.dp, onClick = {},
                        labelFontSize = sizing.labelFontSizeSp.sp,
                        labelTopGap = sizing.labelTopGapDp.dp
                    )
                }
            } else {
                Text(localizedUiText("La vista previa aparece cuando hay aplicaciones disponibles."),
                    color = Color(0xFFBDB4A7), modifier = Modifier.padding(16.dp))
            }
        }
        Text(
            localizedUiText(if (showLabels) "Vista previa en Inicio: ${sizing.iconSizeDp.toInt()} dp · texto ${sizing.labelFontSizeSp.toInt()} sp" else "Vista previa en Inicio: ${sizing.iconSizeDp.toInt()} dp · nombres ocultos"),
            color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("home-icon-size-value")
        )
        NexoSlider(
            value = iconScale.coerceIn(0f, 1f),
            onValueChange = onIconScaleChange,
            valueRange = 0f..1f,
            modifier = Modifier.fillMaxWidth().testTag("home-icon-size-slider")
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(localizedUiText("Más chicos"), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.labelSmall)
            Text(localizedUiText("Más grandes"), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Text(localizedUiText(title), color = LocalNexoAccent.current, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 4.dp))
        Surface(color = Color(0xFF25211C), shape = RoundedCornerShape(22.dp), tonalElevation = 0.dp) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsAction(glyph: String, title: String, subtitle: String, action: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).padding(horizontal = 15.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(color = LocalNexoAccent.current.copy(alpha = 0.13f), shape = RoundedCornerShape(14.dp), modifier = Modifier.size(42.dp)) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Text(localizedUiText(glyph), color = LocalNexoAccent.current, fontSize = 22.sp)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(localizedUiText(title), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, maxLines = 2, softWrap = true)
            Text(localizedUiText(subtitle), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 3.dp), maxLines = 2, softWrap = true)
        }
        Text(localizedUiText(action), color = LocalNexoAccent.current, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun NexoActionDialog(
    glyph: String,
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF25211C),
            contentColor = Color(0xFFF3EEE4),
            shadowElevation = 14.dp
        ) {
            Column(Modifier.padding(22.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                Surface(color = LocalNexoAccent.current.copy(alpha = 0.13f), shape = RoundedCornerShape(16.dp), modifier = Modifier.size(48.dp)) {
                    androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                        Text(localizedUiText(glyph), color = LocalNexoAccent.current, fontSize = 24.sp)
                    }
                }
                Text(localizedUiText(title), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.headlineSmall)
                Text(localizedUiText(message), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onClick = onDismiss) { Text(localizedUiText(dismissLabel)) }
                    TextButton(onClick = onConfirm, modifier = Modifier.testTag("nexo-action-confirm")) { Text(localizedUiText(confirmLabel)) }
                }
            }
        }
    }
}

@Composable
internal fun UpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? MainActivity
    val manager = remember(context) { UpdateManager(context) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var update by remember { mutableStateOf<NexoUpdate?>(null) }
    val updatePrefs = remember(context) { context.getSharedPreferences("nexo_updates", 0) }
    var downloaded by remember {
        mutableStateOf(updatePrefs.getString("downloaded_apk", null)?.let(::File)?.takeIf(File::exists))
    }
    var downloadedVersion by remember { mutableStateOf(updatePrefs.getLong("downloaded_version", -1L)) }
    var message by remember { mutableStateOf("Consultando versiones publicadas…") }

    fun checkForUpdates() {
        if (busy) return
        busy = true; error = null; message = "Consultando versiones publicadas…"
        scope.launch {
            try {
                result = manager.check()
                update = (result as? UpdateCheckResult.Available)?.update
                val installed = runCatching { manager.installedVersionCode() }.getOrDefault(-1L)
                message = if (update == null) "Tenés la versión $installed. NEXO ya está actualizado." else "Hay una actualización disponible."
            } catch (t: Throwable) {
                val installed = runCatching { manager.installedVersionCode() }.getOrDefault(-1L)
                if (t is NoPublishedNexoReleaseException) {
                    error = null
                    result = runCatching { UpdateCheckResult.Current(installed) }.getOrNull()
                    message = "Zapia todavía no publicó una versión nueva en GitHub. Tenés la $installed. Cuando la publique, va a aparecer acá."
                } else error = t.message ?: "No se pudo consultar el servidor."
            } finally { busy = false }
        }
    }

    fun install(file: File, targetVersion: Long) {
        val app = activity ?: run { error = "No se pudo abrir el instalador desde esta pantalla."; return }
        if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
            app.getSharedPreferences("nexo_updates", 0).edit().putLong("pending_version", targetVersion).putBoolean("waiting_permission", true).apply()
            runCatching {
                app.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
                message = "Permití instalar aplicaciones para NEXO y volvé aquí; Android te pedirá confirmar la instalación."
            }.onFailure { error = "No se pudieron abrir los permisos de instalación: ${it.message}" }
            return
        }
        runCatching {
            app.getSharedPreferences("nexo_updates", 0).edit().putLong("pending_version", targetVersion).putBoolean("waiting_permission", false).apply()
            val uri = manager.installerUri(file)
            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            app.startActivity(intent)
            message = "Se abrió el instalador oficial de Android. Confirmá allí la actualización."
        }.onFailure { error = "No se pudo iniciar el instalador: ${it.message}" }
    }

    LaunchedEffect(Unit) { checkForUpdates() }
    DisposableEffect(lifecycleOwner, downloaded, downloadedVersion, update) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val prefs = context.getSharedPreferences("nexo_updates", 0)
                val pending = prefs.getLong("pending_version", -1L)
                if (pending > 0L && prefs.getBoolean("waiting_permission", false)) {
                    prefs.edit().putBoolean("waiting_permission", false).apply()
                    if (Build.VERSION.SDK_INT >= 26 && context.packageManager.canRequestPackageInstalls() &&
                        downloaded != null && downloadedVersion == pending) {
                        install(downloaded!!, pending)
                    } else if (downloadedVersion != pending) {
                        message = "La descarga guardada corresponde a otra versión. Tocá Actualizar ahora para descargar la versión pendiente."
                    } else message = "El permiso de instalación no está habilitado. La descarga se conserva; tocá Actualizar ahora para reintentar."
                } else if (pending > 0L) {
                    val installed = runCatching { manager.installedVersionCode() }.getOrDefault(-1L)
                    prefs.edit().remove("pending_version").apply()
                    if (installed >= pending) {
                        prefs.edit().remove("downloaded_apk").remove("downloaded_version").apply()
                        downloaded = null
                        downloadedVersion = -1L
                        message = "Actualización instalada. NEXO está en versionCode $installed."
                        result = UpdateCheckResult.Current(installed)
                    } else message = "La instalación se canceló o no se completó; la versión actual se conserva."
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val installedCode = (result as? UpdateCheckResult.Available)?.installedVersionCode
        ?: (result as? UpdateCheckResult.Current)?.installedVersionCode
    AlertDialog(
        modifier = Modifier.testTag("nexo-update-dialog"),
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(localizedUiText("Actualizaciones de NEXO")) },
        text = {
            Column {
                installedCode?.let { Text(localizedUiText("Versión instalada: $it"), style = MaterialTheme.typography.bodySmall) }
                update?.let {
                    Text(localizedUiText("Versión ${it.versionName} · código ${it.versionCode}"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    Text(localizedUiText("Publicada: ${it.publishedAt}"), style = MaterialTheme.typography.bodySmall)
                    Text(localizedUiText(it.changelog), modifier = Modifier.padding(top = 8.dp))
                }
                Text(localizedUiText(error ?: message), modifier = Modifier.padding(top = 8.dp).testTag("update-status-message"), color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if (busy && update != null) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).testTag("update-download-progress"))
            }
        },
        confirmButton = {
            if (update != null && !busy) TextButton(onClick = {
                val selected = update ?: return@TextButton
                busy = true; error = null; progress = 0
                scope.launch {
                    try {
                        val reusable = downloaded?.takeIf { it.exists() && downloadedVersion == selected.versionCode }
                        if (reusable == null && downloaded != null) {
                            updatePrefs.edit().remove("downloaded_apk").remove("downloaded_version").apply()
                            downloaded = null
                            downloadedVersion = -1L
                        }
                        val readyFile = reusable ?: manager.downloadAndVerify(selected) { progress = it }.also { file ->
                            updatePrefs.edit().putString("downloaded_apk", file.absolutePath)
                                .putLong("downloaded_version", selected.versionCode).apply()
                            downloadedVersion = selected.versionCode
                        }
                        downloaded = readyFile
                        install(readyFile, selected.versionCode)
                    } catch (t: Throwable) { error = t.message ?: "No se pudo preparar la actualización." }
                    finally { busy = false }
                }
            }) {
                val canContinue = downloaded?.exists() == true && update?.versionCode == downloadedVersion
                Text(localizedUiText(if (canContinue) "Continuar instalación" else "Actualizar ahora"))
            }
            else TextButton(enabled = !busy, onClick = ::checkForUpdates) { Text(localizedUiText("Buscar actualizaciones")) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(localizedUiText("Cerrar")) } }
    )
}
