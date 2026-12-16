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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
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
    temaPreviewActivity: MainActivity? = null,
    onApplyPreviewTheme: (NexoTema) -> Unit = {},
    onApplyPreviewIconPack: (IconTheme) -> Unit = {},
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
    val accentColor = nexoTemaColor(NexoTema.porId(selectedThemeId).tokens.accent)
    val ctx = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    var languagePickerVisible by remember { mutableStateOf(false) }
    var showComments by remember { mutableStateOf(false) }
    var previewTema by remember { mutableStateOf<NexoTema?>(null) }
    var previewData by remember { mutableStateOf<NexoTemaPreviewData?>(null) }
    var previewIconPack by remember { mutableStateOf<IconTheme?>(null) }
    var iconCatalogVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { visible = true }
    fun close(after: () -> Unit = onDismiss) {
        visible = false
        scope.launch { delay(180); after() }
    }
    BackHandler(enabled = true) {
        if (previewTema != null) { previewTema = null; previewIconPack = null; previewData = null }
        else if (iconCatalogVisible) iconCatalogVisible = false
        else if (languagePickerVisible) languagePickerVisible = false
        else close()
    }
    Dialog(
        onDismissRequest = { if (previewTema != null) { previewTema = null; previewIconPack = null; previewData = null } else if (iconCatalogVisible) iconCatalogVisible = false else if (languagePickerVisible) languagePickerVisible = false else close() },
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
                        Text(localizedUiText("Estilo de iconos"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        TextButton(onClick = { iconCatalogVisible = true }, modifier = Modifier.testTag("open-icon-packs")) { Text(localizedUiText("Elegir pack de iconos")) }
                        HomeIconSizeSettings(
                            previewApps = previewApps,
                            homeCellHeightDp = homeCellHeightDp,
                            iconScale = iconScale,
                            showLabels = showLabels,
                            onIconScaleChange = onIconScaleChange
                        )
                        Text(localizedUiText("Columnas y filas de la cuadrícula no se cambian en esta versión para no mover la distribución existente."), color = Color(0xFF9E9589), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
                        NexoTemasSection(
                            selectedThemeId = selectedThemeId,
                            previewApps = previewApps,
                            onOpenPreview = { tema ->
                                previewIconPack = null
                                previewData = readNexoTemaPreviewData(
                                    ctx, temaPreviewActivity, temaPreviewCurrentPage,
                                    temaPreviewQuoteVisible, homeCellHeightDp
                                )
                                previewTema = tema
                            }
                        )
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
                        NexoSegmentedControl(NexoHeaderMode.entries, personalization.headerMode, "personalization-header") { onPersonalizationChange(personalization.copy(headerMode = it)) }
                        PersonalizationToggle("Mostrar nombres de iconos", personalization.showLabels, "personalization-show-labels") { onPersonalizationChange(personalization.copy(showLabels = it)) }
                        HomeGridSpacingSettings(gridGapDp, onGridGapChange)
                        Text(localizedUiText("Velocidad de página"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(NexoSwipeSpeed.entries, personalization.swipeSpeed, "personalization-swipe") { onPersonalizationChange(personalization.copy(swipeSpeed = it)) }
                        PersonalizationToggle("Mostrar dock", personalization.dockVisible, "personalization-dock-visible") { onPersonalizationChange(personalization.copy(dockVisible = it)) }
                        if (personalization.dockVisible) {
                            Text(localizedUiText("Cantidad en dock: ${personalization.dockCount}"), color = Color(0xFFF3EEE4), modifier = Modifier.padding(horizontal = 16.dp))
                            Slider(value = personalization.dockCount.toFloat(), onValueChange = { onPersonalizationChange(personalization.copy(dockCount = it.toInt().coerceIn(3, 6))) }, valueRange = 3f..6f, steps = 2, colors = SliderDefaults.colors(thumbColor = Color(0xFFD6AE70), activeTrackColor = Color(0xFFD6AE70), inactiveTrackColor = Color(0xFF6A6257)), modifier = Modifier.testTag("personalization-dock-count"))
                        }
                        Text(localizedUiText("Vidrio de carpetas"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                        NexoSegmentedControl(NexoFolderGlass.entries, personalization.folderGlass, "personalization-folder-glass") { onPersonalizationChange(personalization.copy(folderGlass = it)) }
                    }
                    SettingsSection("LAUNCHER") {
                        SettingsAction("⌂", "Launcher predeterminado", "Elegí qué inicio abre Android", "Abrir", "settings-default-home") { close(onDefaultHome) }
                        SettingsAction("↕", "Gestos de Inicio", "Configurá los deslizamientos verticales", "Cambiar", "settings-gestures") { close(onGestures) }
                        SettingsAction("✎", "Editar inicio", "Mover, quitar y agregar páginas, apps y widgets", "Editar", "settings-edit-home") { close(onEditHome) }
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
    if (iconCatalogVisible) IconPackSettings(
        selectedPack = selectedIconPack,
        onPreview = { pack ->
            previewIconPack = pack
            previewTema = NexoTema.porId(selectedThemeId)
            previewData = readNexoTemaPreviewData(ctx, temaPreviewActivity, temaPreviewCurrentPage, temaPreviewQuoteVisible, homeCellHeightDp)
            iconCatalogVisible = false
        },
        onApply = { pack -> onApplyPreviewIconPack(pack); iconCatalogVisible = false },
        onRestoreOriginal = { onApplyPreviewTheme(NexoTema.ORIGINAL); iconCatalogVisible = false },
        onDismiss = { iconCatalogVisible = false },
        modifier = Modifier.testTag("icon-pack-settings")
    )
    val temaToPreview = previewTema
    val dataToPreview = previewData
    if (temaToPreview != null && dataToPreview != null) {
        NexoTemaLargePreviewDialog(
            tema = temaToPreview,
            iconPack = previewIconPack,
            data = dataToPreview,
            activity = temaPreviewActivity,
            homeCellHeightDp = homeCellHeightDp,
            showLabels = showLabels,
            now = temaPreviewNow, date = temaPreviewDate, weather = temaPreviewWeather,
            city = temaPreviewCity, headerMode = temaPreviewHeaderMode,
            onDismiss = { previewTema = null; previewIconPack = null; previewData = null },
            onApplyTheme = { if (previewIconPack == null) onApplyPreviewTheme(temaToPreview); previewTema = null; previewIconPack = null; previewData = null },
            onApplyIcons = { onApplyPreviewIconPack(previewIconPack ?: temaToPreview.iconPack); previewTema = null; previewIconPack = null; previewData = null }
        )
    }
}

@Composable
private fun IconPackSettings(
    selectedPack: IconTheme,
    onPreview: (IconTheme) -> Unit,
    onApply: (IconTheme) -> Unit,
    onRestoreOriginal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(modifier.fillMaxSize().background(Color(0xFF171411)).verticalScroll(rememberScrollState()).testTag("icon-pack-settings"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onRestoreOriginal, modifier = Modifier.testTag("restore-nexo-original")) { Text(localizedUiText("Volver a NEXO Original")) }
        IconTheme.entries.forEach { pack ->
            val associated = NexoTema.orden.firstOrNull { it.iconPack == pack } ?: NexoTema.ORIGINAL
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(localizedUiText(pack.title + if (pack == selectedPack) " · Aplicado" else ""), color = Color(0xFFF3EEE4), modifier = Modifier.testTag("icon-pack-${pack.key}"))
                Text(localizedUiText("Combina con el tema ${associated.titulo}"), color = Color(0xFFBDB4A7), modifier = Modifier.testTag("icon-pack-match-${pack.key}"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onPreview(pack) }, modifier = Modifier.testTag("icon-pack-preview-${pack.key}")) { Text(localizedUiText("Ver cómo queda")) }
                    TextButton(onClick = { onApply(pack) }, modifier = Modifier.testTag("icon-pack-apply-${pack.key}")) { Text(localizedUiText("Aplicar solo iconos")) }
                }
            }
        }
        Text(localizedUiText("Aplicar solo iconos conserva el tema actual."), color = Color(0xFFBDB4A7), modifier = Modifier.padding(horizontal = 12.dp))
        TextButton(onClick = onDismiss, modifier = Modifier.testTag("close-icon-pack-settings")) { Text(localizedUiText("Cerrar")) }
    }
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

@Composable
private fun PersonalizationSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(localizedUiText("$title · ${(value * 100).toInt()}%"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.bodyMedium)
        Slider(value = value, onValueChange = onChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = Color(0xFFD6AE70), activeTrackColor = Color(0xFFD6AE70), inactiveTrackColor = Color(0xFF6A6257)), modifier = Modifier.testTag(tag))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> NexoSegmentedControl(
    options: List<T>, selected: T, tag: String, wrap: Boolean = false,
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
            maxItemsInEachRow = if (wrap) 3 else options.size) {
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
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalizationToggle(title: String, checked: Boolean, tag: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Text(localizedUiText(title), color = Color(0xFFF3EEE4), modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HomeGridSpacingSettings(gapDp: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text(localizedUiText("Separación de la cuadrícula"), color = Color(0xFFF3EEE4), style = MaterialTheme.typography.titleSmall)
        Text(localizedUiText("Ajustá el espacio entre apps y widgets."), color = Color(0xFFBDB4A7), style = MaterialTheme.typography.bodySmall)
        Slider(value = gapDp, onValueChange = onChange, valueRange = 4f..14f, steps = 4,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFD6AE70), activeTrackColor = Color(0xFFD6AE70), inactiveTrackColor = Color(0xFF6A6257)), modifier = Modifier.fillMaxWidth().testTag("home-grid-gap-slider"))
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
        Slider(
            value = iconScale.coerceIn(0f, 1f),
            onValueChange = onIconScaleChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = Color(0xFFD6AE70), activeTrackColor = Color(0xFFD6AE70), inactiveTrackColor = Color(0xFF6A6257)),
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
