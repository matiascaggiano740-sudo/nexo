package com.nexo.launcher

import android.content.Context
import android.app.WallpaperManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Temas: selector de vista previa grande y acciones de aplicación.
 */
internal val LocalNexoThemeTokens = staticCompositionLocalOf { NexoTema.ORIGINAL.tokens }

internal data class NexoTemaCardModel(
    val tema: NexoTema,
    val nombre: String,
    val packTitulo: String,
    val aplicado: Boolean
)

internal fun nexoTemaCardModels(selectedThemeId: String?): List<NexoTemaCardModel> =
    NexoTema.orden.map { tema ->
        val packTitulo = when (tema.iconPack) {
            IconTheme.ORIGINAL -> "Original del teléfono"
            IconTheme.GLASS_DARK -> "Oscuro"
            IconTheme.GLASS_WHITE -> "Blanco"
            IconTheme.ENAMEL_BLUE -> "Tintado"
            else -> "Blanco"
        }
        NexoTemaCardModel(tema, tema.titulo, packTitulo, tema.id == selectedThemeId)
    }

internal fun nexoTemaColor(argb: Long): Color = Color(argb.toInt())

private fun modelChipLabel(tema: NexoTema): String = when (tema.iconPack) { IconTheme.ORIGINAL -> "Original"; IconTheme.GLASS_DARK -> "Oscuro"; IconTheme.GLASS_WHITE -> "Blanco"; IconTheme.ENAMEL_BLUE -> "Tintado"; else -> tema.iconPack.title }

/** Vista real del usuario para la mini y la gran vista previa. Solo se lee. */
internal data class NexoTemaPreviewData(
    val pages: List<List<String>>,
    val currentPage: Int,
    val folders: List<Pair<String, List<String>>>,
    val dockTokens: List<String>,
    val quoteVisible: Boolean,
    val widgetPlacements: List<HomeWidgetPlacement>
)

internal fun readNexoTemaPreviewData(
    context: Context,
    activity: MainActivity?,
    currentPage: Int,
    quoteVisible: Boolean,
    cellHeightDp: Float
): NexoTemaPreviewData {
    val prefs = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    val rawPages = prefs.getString("pages", null)
    val pages = if (rawPages.isNullOrBlank()) emptyList()
        else rawPages.split("~").map { page -> page.split("|").map { it.ifBlank { "-" } } }
    val safePage = currentPage.coerceIn(0, (pages.lastIndex).coerceAtLeast(0))
    val dockTokens = prefs.getString("dock_packages", null)
        ?.takeIf { it.isNotBlank() }?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
    val folders = runCatching {
        val raw = prefs.getString("user_folders", "[]") ?: "[]"
        val array = org.json.JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            val pkgs = obj.optJSONArray("packages") ?: org.json.JSONArray()
            val values = (0 until pkgs.length()).mapNotNull { pkgs.optString(it).takeIf { v -> v.isNotBlank() } }
            if (name.isBlank() || values.isEmpty()) null else name to values
        }
    }.getOrDefault(emptyList())
    val placements = if (activity == null || pages.isEmpty()) emptyList() else runCatching {
        val reserved = pages[safePage].mapIndexedNotNull { index, token ->
            index.takeIf { index in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT && token != "-" }
        }.toSet()
        val specs = activity.hostedWidgetIds
            .filter { activity.hostedWidgetPages[it] == safePage && activity.isWidgetProviderBound(it) }
            .map { id ->
                HomeWidgetSpec(
                    id,
                    activity.widgetColumnSpan(id),
                    widgetRowsForHeight(activity.widgetHeightDp(id), cellHeightDp),
                    activity.hostedWidgetCells[id]
                )
            }
        HomeGrid.placeWidgets(specs, quoteVisible = quoteVisible && safePage == 0, reservedCells = reserved)
    }.getOrDefault(emptyList())
    return NexoTemaPreviewData(pages, safePage, folders, dockTokens, quoteVisible, placements)
}

@Composable
internal fun NexoTemasSection(
    selectedThemeId: String,
    previewApps: List<AppItem>,
    onOpenPreview: (NexoTema) -> Unit
) {
    val ctx = LocalContext.current
    val effectiveThemeId = NexoTemasStore.selectedThemeId(ctx)
    val models = remember(effectiveThemeId) { nexoTemaCardModels(effectiveThemeId) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(
            localizedUiText("Temas"),
            color = Color(0xFFF3EEE4), style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Text(
            localizedUiText("Tocá un tema para ver cómo quedaría tu inicio y tu cajón."),
            color = Color(0xFFE8DCC8), style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
        Column(
            Modifier.fillMaxWidth().testTag("nexo-temas-grid").padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            models.chunked(2).forEach { rowModels ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowModels.forEach { model ->
                        Box(Modifier.weight(1f)) { NexoTemaCard(model, previewApps) { onOpenPreview(model.tema) } }
                    }
                    if (rowModels.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun NexoTemaCard(
    model: NexoTemaCardModel,
    previewApps: List<AppItem>,
    selected: Boolean = model.aplicado,
    previewHeight: Dp = 132.dp,
    onClick: () -> Unit
) {
    val tokens = model.tema.tokens
    val accent = nexoTemaColor(tokens.accent)
    val borderColor = if (selected || model.aplicado) accent else Color.White.copy(alpha = 0.14f)
    val description = "${model.nombre}, ${model.packTitulo}${if (model.aplicado) ", aplicado" else ""}"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(nexoTemaColor(tokens.card))
            .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description; role = Role.Button }
            .testTag("nexo-tema-card-${model.tema.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().padding(8.dp)) {
            NexoTemaMiniPreview(model.tema, previewApps, previewHeight)
            if (model.aplicado) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(26.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                        .testTag("nexo-tema-applied-${model.tema.id}")
                        .semantics { contentDescription = "Tema aplicado" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = nexoTemaColor(nexoReadableTextColor(tokens.onAccent, tokens.accent)), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text(
            localizedUiText(model.nombre),
            color = nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.card)),
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold, softWrap = true,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).testTag("nexo-tema-name-${model.tema.id}")
        )
        Text(
            localizedUiText(model.packTitulo),
            color = nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.card)),
            fontSize = 12.sp, softWrap = true,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp).testTag("nexo-tema-pack-${model.tema.id}")
        )
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf("Paleta", model.packTitulo, if (model.aplicado) "En uso" else "Vista previa").forEach { chip ->
                Text(chip, color = nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.card)), fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp).clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.18f)).padding(horizontal = 7.dp, vertical = 3.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** Mini vista previa construida con tokens reales e iconos del tema temporal. */
@Composable
internal fun NexoTemaMiniPreview(tema: NexoTema, previewApps: List<AppItem>, previewHeight: Dp = 132.dp) {
    val context = LocalContext.current
    var themedApps by remember(tema) { mutableStateOf<List<AppItem>>(emptyList()) }
    LaunchedEffect(tema) {
        themedApps = withContext(Dispatchers.IO) { runCatching { loadApps(context, tema.iconPack, honorManualSelection = false) }.getOrDefault(emptyList()) }
    }
    val allApps = themedApps.ifEmpty { previewApps }
    val preferredPackages = listOf("com.android.chrome", "com.google.android.apps.maps", "com.google.android.gm", "com.google.android.apps.messaging", "com.whatsapp")
    val byPackage = allApps.associateBy { it.pkg }
    val sampleApps = (preferredPackages.mapNotNull(byPackage::get) + allApps).distinctBy { it.pkg }.take(4)
    val tokens = tema.tokens
    Column(
        Modifier.fillMaxWidth().height(previewHeight).clip(RoundedCornerShape(14.dp))
            .background(nexoTemaColor(tokens.drawer)).testTag("nexo-tema-mini-${tema.id}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp)
                .clip(RoundedCornerShape(13.dp)).background(nexoTemaColor(tokens.headerPill))
                .padding(horizontal = 9.dp, vertical = 6.dp)
        ) {
            Text(localizedUiText(tema.titulo), color = nexoTemaColor(nexoTextForLayer(tokens.headerText, tokens.headerPill, tokens.drawer)), fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            sampleApps.forEach { app ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(40.dp)) {
                    Box(
                        Modifier.size(39.dp).clip(RoundedCornerShape(11.dp)).background(nexoTemaColor(tokens.card))
                            .border(1.dp, nexoTemaColor(tokens.accent).copy(alpha = 0.30f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center
                    ) { Image(app.icon, localizedUiText(app.label), Modifier.size(31.dp), contentScale = ContentScale.Fit) }
                    Text(localizedUiText(app.label), color = nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.drawer)),
                        fontSize = 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
                }
            }
            repeat((4 - sampleApps.size).coerceAtLeast(0)) {
                Box(Modifier.width(40.dp).height(44.dp).clip(RoundedCornerShape(11.dp))
                    .background(nexoTemaColor(tokens.card).copy(alpha = 0.72f))
                    .border(1.dp, nexoTemaColor(tokens.accent).copy(alpha = 0.24f), RoundedCornerShape(11.dp)))
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("10:08", color = nexoTemaColor(nexoReadableTextColor(tokens.headerText, tokens.drawer)), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(Modifier.padding(horizontal = 9.dp, vertical = 7.dp).fillMaxWidth().height(17.dp)
            .clip(RoundedCornerShape(10.dp)).background(nexoTemaColor(tokens.dock)))
    }
}

@Composable
internal fun NexoTemaLargePreviewDialog(
    tema: NexoTema,
    iconPack: IconTheme? = null,
    data: NexoTemaPreviewData,
    activity: MainActivity?,
    homeCellHeightDp: Float,
    showLabels: Boolean,
    initialDrawer: Boolean = false,
    now: java.time.LocalDateTime = java.time.LocalDateTime.now(),
    date: String = "",
    weather: WeatherInfo? = null,
    city: String = "",
    headerMode: NexoHeaderMode = NexoHeaderMode.CLOCK_WEATHER,
    onDismiss: () -> Unit,
    onApplyTheme: () -> Unit = {},
    onApplyIcons: () -> Unit = {}
) {
    val context = LocalContext.current
    val previewPack = iconPack ?: tema.iconPack
    var showDrawer by remember(tema.id, previewPack) { mutableStateOf(initialDrawer) }
    var themedApps by remember(tema, previewPack) { mutableStateOf<List<AppItem>>(emptyList()) }
    var themedDockByPackage by remember(tema, previewPack) { mutableStateOf<Map<String, AppItem>>(emptyMap()) }
    LaunchedEffect(tema, previewPack) {
        val loaded = withContext(Dispatchers.IO) { runCatching { loadApps(context, previewPack, honorManualSelection = false) }.getOrDefault(emptyList()) }
        themedApps = loaded
        themedDockByPackage = loaded.associateBy { it.pkg }
    }
    val tokens = tema.tokens
    val accent = nexoTemaColor(tokens.accent)
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val wallpaper = remember(context) {
            runCatching {
                val drawable = WallpaperManager.getInstance(context).drawable ?: return@runCatching null
                drawable.toBitmap(context.resources.displayMetrics.widthPixels.coerceAtLeast(1), context.resources.displayMetrics.heightPixels.coerceAtLeast(1)).asImageBitmap()
            }.getOrNull()
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f)).clickable { onDismiss() }
                .testTag("nexo-tema-preview"), contentAlignment = Alignment.Center
        ) {
            if (wallpaper != null) Image(wallpaper, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(24.dp)).background(Color(0xFF171411).copy(alpha = 0.86f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                    .testTag("nexo-tema-preview-panel"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Volver: cierra solo la vista previa, sin guardar nada.
                TextButton(onClick = onDismiss, modifier = Modifier.testTag("nexo-tema-preview-back")) {
                    Text(localizedUiText("Volver"), color = Color(0xFFF3EEE4))
                }
                Text(
                    localizedUiText(if (iconPack == null) tema.titulo else "${previewPack.title} · ${tema.titulo}"),
                    color = Color(0xFFF3EEE4), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).testTag("nexo-tema-preview-title"),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Paleta: ${tema.titulo}", "Pack: ${previewPack.title}", if (tema == NexoTema.ORIGINAL) "Original" else "Vista previa").forEachIndexed { index, label ->
                    Text(label, color = if (index == 0) accent else Color(0xFFD8D0C4), fontSize = 10.sp,
                        modifier = Modifier.weight(1f, fill = false).clip(RoundedCornerShape(50)).background(Color(0xFF2A231C))
                            .padding(horizontal = 8.dp, vertical = 5.dp).testTag("nexo-tema-attribute-chip-$index"))
                }
            }
            }
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = { showDrawer = false },
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (!showDrawer) accent else Color.Transparent)
                        .testTag("nexo-tema-preview-home")
                ) {
                    Text(
                        localizedUiText("Home"),
                        color = if (!showDrawer) nexoTemaColor(nexoReadableTextColor(tokens.onAccent, tokens.accent)) else Color(0xFFF3EEE4)
                    )
                }
                TextButton(
                    onClick = { showDrawer = true },
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(if (showDrawer) accent else Color.Transparent)
                        .testTag("nexo-tema-preview-drawer")
                ) {
                    Text(
                        localizedUiText("Cajón"),
                        color = if (showDrawer) nexoTemaColor(nexoReadableTextColor(tokens.onAccent, tokens.accent)) else Color(0xFFF3EEE4)
                    )
                }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp)).background(nexoTemaColor(tokens.drawer))
                    .testTag(if (showDrawer) "nexo-tema-preview-drawer-surface" else "nexo-tema-preview-home-surface")
            ) {
                if (showDrawer) {
                    NexoTemaDrawerPreview(themedApps, tokens)
                } else {
                    NexoTemaHomePreview(themedApps, themedDockByPackage, data, activity, homeCellHeightDp, showLabels, tokens, now, date, weather, city, headerMode)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("nexo-tema-preview-actions"),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                TextButton(onClick = onApplyTheme, enabled = iconPack == null, modifier = Modifier.testTag("nexo-tema-apply-theme")) { Text(localizedUiText(if (iconPack == null && tema == NexoTema.ORIGINAL) "Volver a NEXO Original" else "Aplicar tema")) }
                TextButton(onClick = onApplyIcons, modifier = Modifier.testTag("nexo-tema-apply-icons")) { Text(localizedUiText("Aplicar solo iconos")) }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("nexo-tema-preview-cancel")
                ) { Text(localizedUiText("Cerrar"), color = Color(0xFFF3EEE4)) }
            }
            }
        }
    }
}

/** Home de solo lectura: layout real del usuario, iconos del tema temporal, dock y widgets como marco. */
@Composable
internal fun NexoTemaHomePreview(
    apps: List<AppItem>,
    dockByPackage: Map<String, AppItem>,
    data: NexoTemaPreviewData,
    activity: MainActivity?,
    homeCellHeightDp: Float,
    showLabels: Boolean,
    tokens: NexoThemeTokens,
    now: java.time.LocalDateTime,
    date: String,
    weather: WeatherInfo?,
    city: String,
    headerMode: NexoHeaderMode
) {
    val byPackage = remember(apps) { apps.associateBy { it.pkg } }
    val pageTokens = data.pages.getOrNull(data.currentPage).orEmpty()
    val slots = List(HomeGrid.CELL_COUNT) { index -> pageTokens.getOrNull(index)?.takeIf { it.isNotBlank() } ?: "-" }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compactPreview = maxHeight < 220.dp
        val widthDp = maxWidth.value.coerceAtLeast(1f)
        val columns = HomeGrid.COLUMN_COUNT.toFloat()
        val gapDp = HOME_GRID_GAP_DP
        val cellWidthDp = ((widthDp - gapDp * (columns - 1f)) / columns).coerceAtLeast(1f)
        val cellHeightDp = homeCellHeightDp.coerceAtLeast(1f)
        val iconSize = (cellWidthDp * 0.62f).coerceIn(18f, 56f).dp
        val header = nexoTemaColor(tokens.headerPill)
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            // Datos y modo de cabecera actuales, con el token temporal del tema.
            Box(
                Modifier.fillMaxWidth().height(maxOf((cellHeightDp * 2f).dp, 168.dp)).clip(RoundedCornerShape(22.dp)).background(header)
                    .padding(horizontal = 16.dp, vertical = 10.dp).testTag("nexo-tema-preview-header")
            ) {
                Column {
                    Text(localizedUiText(now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))), color = nexoTemaColor(nexoTextForLayer(tokens.headerText, tokens.headerPill, tokens.drawer)), fontSize = 28.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                    if (headerMode != NexoHeaderMode.CLOCK_ONLY) {
                        val previewDate = if (compactPreview) now.format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault())) else date
                        Text(localizedUiText(previewDate), color = nexoTemaColor(nexoTextForLayer(tokens.headerText, tokens.headerPill, tokens.drawer)), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (headerMode == NexoHeaderMode.CLOCK_WEATHER) {
                        val previewWeather = weather?.let { if (compactPreview) "${it.temp}° · ${it.label}" else "${it.temp}° · ${it.label} · ${it.city}" }
                            ?: if (city.isBlank()) "Toca para elegir tu ciudad" else city
                        Text(localizedUiText(previewWeather), color = nexoTemaColor(nexoTextForLayer(tokens.headerText, tokens.headerPill, tokens.drawer)), fontSize = 11.sp, maxLines = if (compactPreview) 1 else 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(Modifier.weight(1f).fillMaxWidth().testTag("nexo-tema-preview-grid")) {
                // Carolina de apps/carpetas en sus celdas reales. Sin clics ni gestos.
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(gapDp.dp)
                ) {
                    (HomeGrid.HEADER_ROWS until HomeGrid.ROW_COUNT).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(gapDp.dp)
                        ) {
                            (0 until HomeGrid.COLUMN_COUNT).forEach { column ->
                                val index = row * HomeGrid.COLUMN_COUNT + column
                                val token = slots.getOrNull(index) ?: "-"
                                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                    when {
                                        token == "-" || token.isBlank() -> Spacer(Modifier.size(iconSize))
                                        token.startsWith("folder:") -> {
                                            val folderName = token.removePrefix("folder:")
                                            val folderApps = data.folders.find { it.first == folderName }?.second.orEmpty()
                                                .mapNotNull { byPackage[it] }.take(9)
                                            FolderIcon(
                                                folderName, folderApps, iconSize,
                                                onClick = {}, interactive = false, showLabel = showLabels,
                                                testTag = "nexo-tema-preview-folder-$folderName"
                                            )
                                        }
                                        else -> {
                                            val app = byPackage[token]
                                            if (app != null) {
                                                AppIcon(
                                                    app, iconSize, nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.drawer)),
                                                    showLabel = showLabels,
                                                    longPressEnabled = false,
                                                    testTag = "nexo-tema-preview-app-${app.pkg}"
                                                )
                                            } else {
                                                Spacer(Modifier.size(iconSize))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Widgets: host vivo si la arquitectura lo permite; si no, marco en la misma posición y tamaño.
                data.widgetPlacements.forEach { placement ->
                    val row = placement.firstCell / HomeGrid.COLUMN_COUNT
                    val column = placement.firstCell % HomeGrid.COLUMN_COUNT
                    val x = ((cellWidthDp + gapDp) * column).dp
                    val y = ((cellHeightDp + gapDp) * (row - HomeGrid.HEADER_ROWS)).coerceAtLeast(0f).dp
                    val w = (cellWidthDp * placement.columnSpan + gapDp * (placement.columnSpan - 1)).dp
                    val h = widgetSpanHeightDp(placement.rows, cellHeightDp, gapDp).dp
                    Box(
                        Modifier.padding(start = x, top = y).width(w).height(h)
                            .clip(RoundedCornerShape(16.dp))
                            .background(nexoTemaColor(tokens.card).copy(alpha = 0.55f))
                            .border(1.dp, nexoTemaColor(tokens.folderBorder), RoundedCornerShape(16.dp))
                            .testTag("nexo-tema-preview-widget-${placement.id}")
                    ) {
                        Text(localizedUiText("Widget"), color = nexoTemaColor(nexoTextForLayer(tokens.drawerText, tokens.card and 0x8CFFFFFFL, tokens.drawer)), fontSize = 11.sp, modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
            // Dock real con el fondo del token del tema.
            if (data.dockTokens.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                        .background(nexoTemaColor(tokens.dock)).padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("nexo-tema-preview-dock"),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    data.dockTokens.take(6).forEach { pkg ->
                        val app = dockByPackage[pkg] ?: byPackage[pkg]
                        if (app != null) {
                            AppIcon(
                                app, iconSize * 0.85f, nexoTemaColor(nexoTextForLayer(tokens.drawerText, tokens.dock, tokens.drawer)),
                                showLabel = false, longPressEnabled = false,
                                expandLabelToConstraints = true,
                                testTag = "nexo-tema-preview-dock-app-${app.pkg}"
                            )
                        } else {
                            Spacer(Modifier.width(iconSize))
                        }
                    }
                }
            }
        }
    }
}

/** Cajón de solo lectura con las apps reales renderizadas con el pack del tema. */
@Composable
private fun NexoTemaDrawerPreview(apps: List<AppItem>, tokens: NexoThemeTokens) {
    val textColor = nexoTemaColor(nexoReadableTextColor(tokens.drawerText, tokens.drawer))
    val visible = remember(apps) { apps.take(24) }
    Column(
        Modifier.fillMaxSize().padding(16.dp).testTag("nexo-tema-preview-drawer-list")
    ) {
        Text(
            localizedUiText("Aplicaciones"),
            color = textColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("nexo-tema-preview-drawer-title")
        )
        Spacer(Modifier.height(10.dp))
        visible.chunked(4).forEach { row ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { app ->
                    AppIcon(
                        app, 44.dp, textColor,
                        showLabel = true, longPressEnabled = false,
                        testTag = "nexo-tema-preview-drawer-app-${app.pkg}"
                    )
                }
                repeat((4 - row.size).coerceAtLeast(0)) { Spacer(Modifier.width(56.dp)) }
            }
        }
        if (visible.isEmpty()) {
            Text(
                localizedUiText("Las aplicaciones aparecerán acá."),
                color = textColor, fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                .background(nexoTemaColor(tokens.divider))
        )
    }
}
