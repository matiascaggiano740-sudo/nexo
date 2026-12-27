package com.nexo.launcher

import android.content.Intent
import android.app.Activity
import android.app.KeyguardManager
import android.net.Uri
import android.provider.Settings
import android.os.SystemClock
import android.appwidget.AppWidgetProviderInfo
import android.appwidget.AppWidgetManager
import android.graphics.Rect
import android.graphics.Point
import android.graphics.Paint
import android.graphics.Canvas
import android.content.ClipData
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ClipDescription
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import android.widget.Toast
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Offset as ComposeOffset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import android.view.View
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal val LocalNexoAccent = staticCompositionLocalOf { NexoAccent.DORADO.color }

private val Cream = Color(0xFFF3EEE4)
private val Brown = Color(0xFF3A342C)

private val Glass = Color.White.copy(alpha = 0.20f)

private val PRIORITY = listOf(
    listOf("com.whatsapp", "com.whatsapp.w4b"),
    listOf("com.spotify.music"),
        listOf("com.instagram.android"),
    listOf("com.google.android.apps.maps"),
    listOf("com.miui.gallery", "com.google.android.apps.photos"),
    listOf("com.android.chrome"),
)

private val MESSAGES = listOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging")

private fun readUserFolders(ctx: android.content.Context): List<Pair<String, List<String>>> = runCatching {
    val raw = ctx.getSharedPreferences("nexo_home", 0).getString("user_folders", "[]") ?: "[]"
    val array = JSONArray(raw)
    (0 until array.length()).mapNotNull { i ->
        val obj = array.optJSONObject(i) ?: return@mapNotNull null
        val name = obj.optString("name").trim()
        val pkgs = obj.optJSONArray("packages") ?: JSONArray()
        val values = (0 until pkgs.length()).mapNotNull { pkgs.optString(it).takeIf(String::isNotBlank) }
        if (name.isBlank() || values.isEmpty()) null else name to values
    }
}.getOrDefault(emptyList())

private fun serializeUserFolders(folders: List<Pair<String, List<String>>>): String {
    val array = JSONArray()
    folders.forEach { (name, packages) ->
        array.put(JSONObject().put("name", name).put("packages", JSONArray(packages)))
    }
    return array.toString()
}

/** Persist the folder registry and its page tokens atomically so a crash cannot split the layout. */
private fun commitHomeStructure(
    ctx: android.content.Context,
    pages: List<List<String>>,
    folders: List<Pair<String, List<String>>>,
    dockPackages: List<String>? = null,
    currentPage: Int? = null
): Boolean {
    if (pages.isEmpty() || pages.size > RecoveryMaintenance.MAX_PAGES_TO_REPAIR || pages.any { it.size != HomeGrid.CELL_COUNT }) return false
    val serialized = pages.joinToString("~") { it.joinToString("|") }
    if (!RecoveryMaintenance.validateSerializedLayout(serialized)) return false
    val editor = ctx.getSharedPreferences("nexo_home", 0).edit()
        .putString("user_folders", serializeUserFolders(folders))
        .putString("pages", serialized)
        .putString("packages", pages.firstOrNull().orEmpty().joinToString("|"))
    dockPackages?.let { editor.putString("dock_packages", it.joinToString("|")) }
    currentPage?.let { editor.putInt("current_page", it.coerceIn(0, pages.lastIndex)) }
    val saved = editor.commit()
    if (saved) CrashRecovery.saveLastGoodSnapshot(ctx)
    return saved
}

private fun drawerCategoryKey(name: String): String {
    val normalized = java.text.Normalizer.normalize(name.trim().lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
    return normalized.replace(Regex("[^a-z0-9]+"), "_").trim('_').take(48)
}

private fun readDrawerCategories(ctx: android.content.Context): Set<String> = runCatching {
    val prefs = ctx.getSharedPreferences("nexo_drawer_categories", 0)
    val serialized = prefs.getString("categories", null)
    val loaded = if (serialized == null) {
        // Preserve user-defined categories from older builds; built-in categories remain immutable.
        val legacy = ctx.getSharedPreferences("nexo_custom_categories", 0).getStringSet("names", emptySet()).orEmpty().toSet()
        val array = org.json.JSONArray().also { values -> legacy.sorted().forEach(values::put) }
        prefs.edit().putString("categories", array.toString()).commit()
        legacy
    } else {
        val data = org.json.JSONArray(serialized)
        (0 until data.length()).mapNotNull { data.optString(it).trim().takeIf(String::isNotBlank) }.toSet()
    }
    loaded.filterNot { name -> DRAWER_CATEGORY_ORDER.any { it.equals(name, ignoreCase = true) } }.toSet()
}.getOrDefault(emptySet())

private fun readDrawerAssignments(ctx: android.content.Context, customCategories: Set<String>): Map<String, String> {
    val prefs = ctx.getSharedPreferences("nexo_drawer_assignments", 0)
    if (prefs.all.isEmpty()) {
        val legacy = ctx.getSharedPreferences("nexo_app_categories", 0).all
            .mapNotNull { (pkg, value) -> (value as? String)?.let { pkg to it } }.toMap()
        if (legacy.isNotEmpty()) prefs.edit().also { editor -> legacy.forEach { (pkg, category) -> editor.putString(pkg, drawerCategoryKey(category)) } }.commit()
    }
    val names = DRAWER_CATEGORY_ORDER + customCategories.toList()
    return prefs.all.mapNotNull { (pkg, raw) ->
        val key = raw as? String ?: return@mapNotNull null
        val label = names.firstOrNull { drawerCategoryKey(it) == key } ?: names.firstOrNull { it == key } ?: return@mapNotNull null
        pkg to label
    }.toMap()
}

private fun saveDrawerCategories(ctx: android.content.Context, categories: Set<String>) {
    val json = org.json.JSONArray().also { array -> categories.sortedBy { it.lowercase(Locale.ROOT) }.forEach(array::put) }
    ctx.getSharedPreferences("nexo_drawer_categories", 0).edit().putString("categories", json.toString()).apply()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun Home() {
    val ctx = LocalContext.current
    val uiLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val launcherActivity = ctx as? MainActivity
    var personalization by remember(ctx) { mutableStateOf(loadPersonalization(ctx)) }
    fun updatePersonalization(value: NexoPersonalization) {
        personalization = value
        savePersonalization(ctx, value)
    }
    var apps by remember { mutableStateOf(emptyList<AppItem>()) }
    var dock by remember { mutableStateOf(emptyList<AppItem>()) }
    var dockPackages by remember {
        mutableStateOf(ctx.getSharedPreferences("nexo_home", 0).getString("dock_packages", "")
            ?.takeIf { it.isNotBlank() }?.split("|") ?: emptyList())
    }
    var dockDropPreview by remember { mutableStateOf(false) }
    // Dock shortcuts are intentional launch points, but are not repeated in the home grid.
    val defaultHomeApps = PRIORITY.mapNotNull { group ->
        group.firstNotNullOfOrNull { pkg -> apps.find { it.pkg == pkg } }
    }
    var homePackages by remember {
        val prefs = ctx.getSharedPreferences("nexo_home", 0)
        val savedPages = prefs.getString("pages", "")?.takeIf { it.isNotBlank() }
            ?.split("~")?.map { it.split("|").filter(String::isNotBlank) }
        val requestedPage = ctx.getSharedPreferences("nexo_personalization", 0).getInt("primary_page", 0).coerceAtLeast(0)
        mutableStateOf(savedPages?.getOrNull(requestedPage) ?: savedPages?.firstOrNull() ?: prefs.getString("packages", "")
            ?.takeIf { it.isNotBlank() }?.split("|") ?: emptyList())
    }
    var homePages by remember {
        val prefs = ctx.getSharedPreferences("nexo_home", 0)
        val savedPages = prefs.getString("pages", "")?.takeIf { it.isNotBlank() }
            ?.split("~")?.map { it.split("|").filter(String::isNotBlank) }
        mutableStateOf(savedPages ?: listOf(homePackages))
    }
    val homeCellBounds = remember { mutableStateMapOf<Int, ComposeRect>() }
    val dockCellBounds = remember { mutableStateMapOf<Int, ComposeRect>() }
    val pageIndicatorBounds = remember { mutableStateMapOf<Int, ComposeRect>() }
    val editPageThumbnailBounds = remember { mutableStateMapOf<Int, ComposeRect>() }
    var movingHomeItemFrom by remember { mutableIntStateOf(-1) }
    var currentPage by remember {
        mutableIntStateOf(ctx.getSharedPreferences("nexo_personalization", 0).getInt("primary_page", 0).coerceAtLeast(0))
    }
    var primaryPage by remember { mutableIntStateOf(ctx.getSharedPreferences("nexo_personalization", 0).getInt("primary_page", 0).coerceAtLeast(0)) }
    var transientEmptyPage by remember { mutableStateOf(false) }
    // Widget hosting can select a later/new page from ActivityResult callbacks. Observe the
    // Activity-owned generation and reload committed Home state so Compose follows that choice.
    val widgetLayoutVersion = launcherActivity?.widgetLayoutGeneration?.intValue ?: 0
    LaunchedEffect(widgetLayoutVersion) {
        val prefs = ctx.getSharedPreferences("nexo_home", 0)
        val storedRaw = prefs.getString("pages", "").orEmpty()
        if (storedRaw.isNotBlank()) {
            val storedPages = storedRaw.split("~").map { page -> page.split("|").filter(String::isNotBlank) }
            if (storedPages.isNotEmpty()) {
                homePages = storedPages
                val selected = prefs.getInt("current_page", currentPage).coerceIn(0, storedPages.lastIndex)
                currentPage = selected
                homePackages = storedPages[selected]
            }
        }
    }
    LaunchedEffect(homePages.size, currentPage) {
        val last = (homePages.size - 1).coerceAtLeast(0)
        val normalized = currentPage.coerceIn(0, last)
        if (normalized != currentPage) currentPage = normalized
        else ctx.getSharedPreferences("nexo_home", 0).edit().putInt("current_page", currentPage).apply()
    }
    fun selectHomePage(index: Int) {
        if (index !in homePages.indices) return
        currentPage = index
        homePackages = homePages[index]
        ctx.getSharedPreferences("nexo_home", 0).edit().putInt("current_page", index).apply()
    }
    var userFolders by remember { mutableStateOf(readUserFolders(ctx)) }
    fun removeHomeItem(token: String) {
        if (token.isBlank() || token == "-") return
        val updatedPages = homePages.map { it.toMutableList() }.toMutableList()
        val sourcePage = updatedPages.indexOfFirst { token in it }
        if (sourcePage < 0) return
        val sourceIndex = updatedPages[sourcePage].indexOf(token)
        if (sourceIndex < 0) return
        updatedPages[sourcePage][sourceIndex] = "-"
        val updatedFolders = if (token.startsWith("folder:")) {
            userFolders.filterNot { it.first == token.removePrefix("folder:") }
        } else userFolders
        val widgetPages = launcherActivity?.hostedWidgetPages?.values?.toSet().orEmpty()
        val (committedPages, committedCurrentPage) = if (movingHomeItemFrom == sourcePage) updatedPages to currentPage
            else HomeGrid.removeEmptyPageAt(updatedPages, sourcePage, widgetPages, currentPage)
        if (!commitHomeStructure(ctx, committedPages, updatedFolders, currentPage = committedCurrentPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo quitar el elemento del inicio", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        if (committedPages.size < updatedPages.size) launcherActivity?.deleteWidgetPage(sourcePage)
        userFolders = updatedFolders
        homePages = committedPages
        currentPage = committedCurrentPage
        homePackages = committedPages.getOrNull(currentPage).orEmpty()
    }
    var folderEditor by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showPageManager by remember { mutableStateOf(false) }
    var pagePendingDelete by remember { mutableStateOf<Int?>(null) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showResetLayoutConfirmation by remember { mutableStateOf(false) }
    var showGestureDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showRepairDialog by remember { mutableStateOf(false) }
    var repairProgress by remember { mutableStateOf("") }
    var repairSummary by remember { mutableStateOf("") }
    val repairBusy = launcherActivity?.manualRepairBusy?.value ?: false
    var swipeUpAction by remember { mutableStateOf(ctx.getSharedPreferences("nexo_home", 0).getString("swipe_up_action", "drawer") ?: "drawer") }
    var swipeDownAction by remember { mutableStateOf(ctx.getSharedPreferences("nexo_home", 0).getString("swipe_down_action", "none") ?: "none") }
    var doubleTapAction by remember { mutableStateOf(ctx.getSharedPreferences("nexo_home", 0).getString("double_tap_action", "none") ?: "none") }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (ctx.getSharedPreferences("nexo_updates", 0).getLong("pending_version", -1L) > 0L) showUpdateDialog = true
    }
    var showIconPackChoices by remember { mutableStateOf(false) }
    var showTemaChoices by remember { mutableStateOf(false) }
    var selectorEntries by remember { mutableStateOf<List<IconSelectorEntry>>(emptyList()) }
    var selectorLoading by remember { mutableStateOf(false) }
    var lastSelectorRoute by remember { mutableStateOf("home") }
    var selectedSelectorId by remember { mutableStateOf(selectedIconSelectorId(ctx, NexoTemasStore.selectedIconPack(ctx))) }
    var iconReloadKey by remember { mutableIntStateOf(0) }
    var showMaterialLicense by remember { mutableStateOf(false) }
    var iconTheme by remember { mutableStateOf(NexoTemasStore.selectedIconPack(ctx)) }
    var previewApplyPack by remember { mutableStateOf<IconTheme?>(null) }
    LaunchedEffect(showIconPackChoices) {
        if (showIconPackChoices) {
            selectorLoading = true
            selectorEntries = withContext(Dispatchers.IO) { runCatching { loadIconSelectorEntries(ctx) }.getOrDefault(emptyList()) }
            selectorLoading = false
            selectedSelectorId = selectedIconSelectorId(ctx, NexoTemasStore.selectedIconPack(ctx))
        }
    }
    var largePreviewTema by remember { mutableStateOf<NexoTema?>(null) }
    var largePreviewData by remember { mutableStateOf<NexoTemaPreviewData?>(null) }
    var selectedThemeId by remember { mutableStateOf(NexoTemasStore.selectedThemeId(ctx)) }
    val activeNexoTheme = NexoTema.porId(selectedThemeId)
    fun applyPreviewTheme(tema: NexoTema) {
        if (NexoTemasStore.applyTheme(ctx, tema)) {
            IconSelectorStore.selectLegacy(ctx, tema.iconPack)
            selectedSelectorId = selectedIconSelectorId(ctx, tema.iconPack)
            selectedThemeId = tema.id
            iconTheme = tema.iconPack
            CrashRecovery.saveLastGoodSnapshot(ctx)
        }
    }
    fun applyPreviewIconPack(pack: IconTheme) {
        if (NexoTemasStore.applyIconPackOnly(ctx, pack)) {
            iconTheme = pack
            CrashRecovery.saveLastGoodSnapshot(ctx)
        }
    }
    var homeIconScale by remember {
        mutableFloatStateOf(ctx.getSharedPreferences("nexo_home", 0)
            .getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE).coerceIn(0f, 1f))
    }
    var homeGridGapDp by remember {
        mutableFloatStateOf(ctx.getSharedPreferences("nexo_home", 0).getFloat("home_grid_gap_dp", 8f).coerceIn(4f, 14f))
    }
    var drawer by remember { mutableStateOf(false) }
    var oneHand by remember { mutableStateOf(ctx.getSharedPreferences("nexo_home", 0).getBoolean("one_hand", false)) }
    val homeIntentGeneration = launcherActivity?.homeIntentGeneration?.intValue ?: 0
                var editingHome by remember { mutableStateOf(false) }
    var appContextMenu by remember { mutableStateOf<Pair<AppItem, ComposeRect>?>(null) }
    var pendingAddAppCell by remember { mutableIntStateOf(-1) }
    var lockedPackages by remember { mutableStateOf(readLockedAppPackages(ctx)) }
    var pendingLockedLaunch by remember { mutableStateOf<AppItem?>(null) }
    val credentialLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val pending = pendingLockedLaunch
        pendingLockedLaunch = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) launchAppFromNexo(ctx, pending, authenticatedUnlock = true)
    }
    fun launchAppOrUnlock(app: AppItem) {
        if (app.pkg !in lockedPackages) {
            launchAppFromNexo(ctx, app)
            return
        }
        pendingLockedLaunch = app
        val keyguard = ctx.getSystemService(KeyguardManager::class.java)
        val credentialIntent = if (keyguard?.isDeviceSecure == true) keyguard.createConfirmDeviceCredentialIntent(
            localizedUiText("Desbloquear ${app.label}", ctx),
            localizedUiText("Confirmá para abrir ${app.label}", ctx)
        ) else null
        if (credentialIntent != null) credentialLauncher.launch(credentialIntent)
        else {
            pendingLockedLaunch = null
            Toast.makeText(ctx, localizedUiText("Poné un PIN o huella en Ajustes para usar el bloqueo", ctx), Toast.LENGTH_SHORT).show()
        }
    }
    fun toggleAppLock(app: AppItem) {
        val updated = if (app.pkg in lockedPackages) lockedPackages - app.pkg else lockedPackages + app.pkg
        if (writeLockedAppPackages(ctx, updated)) {
            lockedPackages = updated
            val message = if (app.pkg in updated) "${app.label} bloqueada" else "${app.label} desbloqueada"
            Toast.makeText(ctx, localizedUiText(message, ctx), Toast.LENGTH_SHORT).show()
        }
    }
var lastPackageRefresh by remember { mutableStateOf(0) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    isForeground = true
                    selectedThemeId = NexoTemasStore.selectedThemeId(ctx)
                    val persistedPack = NexoTemasStore.selectedIconPack(ctx)
                    if (iconTheme != persistedPack) iconTheme = persistedPack
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var dragPreview by remember { mutableStateOf<Pair<AppItem, ComposeOffset>?>(null) }
    var folderDragPreview by remember { mutableStateOf<Triple<String, List<AppItem>, ComposeOffset>?>(null) }
    // The root owns edge-navigation continuation so disposal of the source cell cannot end the drag.
    var homeDragPageChanged by remember { mutableStateOf(false) }
    var homeDragPageTarget by remember { mutableIntStateOf(-1) }
    var activeHomeDragPayload by remember { mutableStateOf<String?>(null) }
    val homeDragPointerPosition = remember { mutableStateOf<ComposeOffset?>(null) }
    var folderHoveringTrash by remember { mutableStateOf(false) }
    var homeItemPointerDragActive by remember { mutableStateOf(false) }
    var widgetHoveringTrash by remember { mutableStateOf(false) }
    var homeSurfaceCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val density = LocalDensity.current
    val editHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val edgeTracker = remember(density) { HomeDragEdgeDwellTracker(with(density) { 48.dp.toPx() }) }
    val latestDragPreview = rememberUpdatedState(dragPreview)
    val latestFolderDragPreview = rememberUpdatedState(folderDragPreview)
    val latestDragPayload = rememberUpdatedState(activeHomeDragPayload)
    val latestCurrentPage = rememberUpdatedState(currentPage)
    val latestHomePages = rememberUpdatedState(homePages)
    var editingWidgetDragId by remember { mutableIntStateOf(-1) }
    var widgetDropCell by remember { mutableIntStateOf(-1) }
    var widgetDropTargetPage by remember { mutableIntStateOf(-1) }
    var selectedWidgetId by remember { mutableIntStateOf(-1) }
    var trashTargetBounds by remember { mutableStateOf<ComposeRect?>(null) }
    var activeItemDrag by remember { mutableStateOf(false) }
    val widgetBoundsInRoot = remember { mutableStateMapOf<Int, ComposeRect>() }
    val widgetCellMetricsPx = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val widgetAppCellCounts = remember { mutableStateMapOf<Int, Int>() }
    var widgetDragging by remember { mutableStateOf(false) }
    var widgetDragOffset by remember { mutableStateOf(ComposeOffset.Zero) }
    var widgetPageMenuForId by remember { mutableIntStateOf(-1) }
    var editResetGeneration by remember { mutableIntStateOf(0) }
    var editOverlayCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var editOverlayBoundsInRoot by remember { mutableStateOf<ComposeRect?>(null) }
    var trashReservedBounds by remember { mutableStateOf<ComposeRect?>(null) }
    var pageSwipeX by remember { mutableFloatStateOf(0f) }
    val pageSwipeScope = rememberCoroutineScope()
    // Keep measured hit targets stable throughout editing and drag activation.
    val homeEditScale by animateFloatAsState(
        if (editingHome) 0.90f else 1f,
        tween(260, easing = FastOutSlowInEasing), label = "home-edit-scale"
    )
    val latestCellBounds = rememberUpdatedState(homeCellBounds.toMap())
    var city by remember { mutableStateOf(savedCity(ctx)) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var editCity by remember { mutableStateOf(false) }
    var quote by remember { mutableStateOf(savedQuote(ctx)) }
    var photo by remember { mutableStateOf<ImageBitmap?>(null) }
    var photoTick by remember { mutableStateOf(0) }
    var editCard by remember { mutableStateOf(false) }
    val latestTrashBoundsForEdge = rememberUpdatedState(trashTargetBounds)
    val trashTargetEnabled = !drawer && openFolder == null && !showPageManager && (editingHome || activeItemDrag)
    val trashHintVisible = trashTargetEnabled && (activeItemDrag || widgetDragging || editingWidgetDragId >= 0)
    val latestTrashTargetEnabled = rememberUpdatedState(trashTargetEnabled)
    SideEffect {
        val surface = homeSurfaceCoordinates?.takeIf { it.isAttached }
        if (!trashTargetEnabled || surface == null) {
            trashTargetBounds = null
            trashReservedBounds = null
        } else {
            val bounds = surface.boundsInRoot()
            val targetWidth = with(density) { 220.dp.toPx() }.coerceAtMost(bounds.width - with(density) { 24.dp.toPx() })
            val targetHeight = with(density) { 48.dp.toPx() }
            // Keep the trash in the upper safe area, clear of both the clock and bottom toolbar.
            val top = bounds.top + with(density) { 36.dp.toPx() }
            trashReservedBounds = ComposeRect(bounds.center.x - targetWidth / 2f, top, bounds.center.x + targetWidth / 2f, top + targetHeight)
            // Keep hit-testing bounds alive while edit mode is idle; only the visual target is hidden.
            val targetWidthPx = minOf(with(density) { 210.dp.toPx() }, targetWidth - with(density) { 16.dp.toPx() })
            val targetHeightPx = with(density) { 40.dp.toPx() }
            trashTargetBounds = ComposeRect(bounds.center.x - targetWidthPx / 2f, top + (targetHeight - targetHeightPx) / 2f,
                bounds.center.x + targetWidthPx / 2f, top + (targetHeight + targetHeightPx) / 2f)
        }
    }
    fun exitHomeEditMode() {
        editingHome = false
        selectedWidgetId = -1
        editingWidgetDragId = -1
        widgetDropCell = -1
        widgetDropTargetPage = -1
        trashTargetBounds = null
        trashReservedBounds = null
        dragPreview = null
        folderDragPreview = null
        activeHomeDragPayload = null
        homeDragPointerPosition.value = null
        folderHoveringTrash = false
        widgetHoveringTrash = false
        homeItemPointerDragActive = false
        homeDragPageChanged = false
        homeDragPageTarget = -1
        pageIndicatorBounds.clear()
        editPageThumbnailBounds.clear()
        appContextMenu = null
        showPageManager = false
        showNewFolder = false
        folderEditor = null
        editCity = false
        editCard = false
        widgetDragging = false
        widgetDragOffset = ComposeOffset.Zero
        widgetPageMenuForId = -1
        pageSwipeX = 0f
        edgeTracker.reset()
        pageSwipeScope.coroutineContext.cancelChildren()
        editResetGeneration++
    }
    var wallpaperDim by remember { mutableFloatStateOf(ctx.getSharedPreferences("nexo", 0).getFloat("wallpaper_dim", 0.04f).coerceIn(0f, 0.30f)) }
    var activeWallpaperId by remember { mutableStateOf(NexoWallpaperCatalog.selected(ctx)) }
    var activeWallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) {
        val prefs = ctx.getSharedPreferences("nexo_appearance", 0)
        val raw = prefs.getString("wallpaper_id", NexoWallpaperCatalog.SYSTEM_ID)
        val safe = NexoWallpaperCatalog.normalize(ctx, raw)
        if (safe != raw) prefs.edit().putString("wallpaper_id", safe).commit()
        activeWallpaperId = safe
    }
    LaunchedEffect(activeWallpaperId) {
        val requested = NexoWallpaperCatalog.normalize(ctx, activeWallpaperId)
        if (requested != activeWallpaperId) activeWallpaperId = requested
        activeWallpaperBitmap = if (requested.startsWith("nexo:")) {
            withContext(Dispatchers.IO) { runCatching { NexoWallpaperCatalog.load(ctx, requested) }.getOrNull() }
                ?: run {
                    ctx.getSharedPreferences("nexo_appearance", 0).edit().putString("wallpaper_id", NexoWallpaperCatalog.SYSTEM_ID).commit()
                    activeWallpaperId = NexoWallpaperCatalog.SYSTEM_ID
                    null
                }
        } else null
    }
    val hourNow = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val effectiveDim = wallpaperDim
    LaunchedEffect(homeIntentGeneration) {
        selectedThemeId = NexoTemasStore.selectedThemeId(ctx)
        val persistedPack = NexoTemasStore.selectedIconPack(ctx)
        if (iconTheme != persistedPack) iconTheme = persistedPack
        if (homeIntentGeneration > 0) {
            drawer = false
            openFolder = null
            exitHomeEditMode()
            showSettingsDialog = false
            showGestureDialog = false
            showDiagnosticsDialog = false
            showUpdateDialog = false
            showBackupDialog = false
            showNewFolder = false
            showPageManager = false
            editCard = false
        }
    }

    fun appCellsForPage(page: Int): Set<Int> {
        val saved = homePages.getOrNull(page).orEmpty()
        val source = if (page == 0 && saved.isEmpty()) List(8) { "-" } + defaultHomeApps.map { it.pkg } else saved
        return source.mapIndexedNotNull { index, token -> index.takeIf { index in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT && token.isNotBlank() && token != "-" } }.toSet()
    }

    fun widgetPlacementsForPage(page: Int, cellHeightDp: Float = launcherActivity?.homeCellHeightDp?.floatValue ?: 72f): List<HomeWidgetPlacement> {
        val activity = launcherActivity ?: return emptyList()
        val specs = activity.hostedWidgetIds.filter { activity.hostedWidgetPages[it] == page && activity.isWidgetProviderBound(it) }.map { id ->
            HomeWidgetSpec(id, activity.widgetColumnSpan(id), widgetRowsForHeight(activity.widgetHeightDp(id), cellHeightDp), activity.hostedWidgetCells[id])
        }
        return HomeGrid.placeWidgets(specs, quoteVisible = page == 0 && quote.isNotBlank(), reservedCells = appCellsForPage(page))
    }

    fun dropAppOnDock(targetIndex: Int, payload: String): Boolean {
        val fromDock = payload.startsWith("dock:")
        val pkg = payload.removePrefix("home:").removePrefix("dock:")
        if (apps.none { it.pkg == pkg }) return false
        val capacity = 5
        val compact = dockPackages.filter { it.isNotBlank() && it != "-" }.distinct().take(capacity).toMutableList()
        val sourceDockIndex = compact.indexOf(pkg)
        if (fromDock) {
            if (sourceDockIndex < 0 || targetIndex !in compact.indices) return false
            if (sourceDockIndex != targetIndex) {
                compact.removeAt(sourceDockIndex)
                compact.add(targetIndex.coerceIn(0, compact.size), pkg)
            }
        } else {
            if (sourceDockIndex < 0 && compact.size >= capacity) {
                Toast.makeText(ctx, localizedUiText("El dock ya está completo", ctx), Toast.LENGTH_SHORT).show()
                return false
            }
            if (sourceDockIndex >= 0) compact.removeAt(sourceDockIndex)
            val insertionIndex = if (targetIndex >= 0) targetIndex.coerceIn(0, compact.size) else compact.size
            compact.add(insertionIndex, pkg)
            val pages = homePages.map { it.toMutableList() }.toMutableList()
            val sourcePage = pages.indexOfFirst { pkg in it }
            if (sourcePage >= 0) {
                val sourceSlot = pages[sourcePage].indexOf(pkg)
                pages[sourcePage][sourceSlot] = "-"
                val savedPages = pages.joinToString("~") { it.joinToString("|") }
                val savedHome = ctx.getSharedPreferences("nexo_home", 0).edit()
                    .putString("pages", savedPages).putString("packages", pages.firstOrNull().orEmpty().joinToString("|")).commit()
                if (!savedHome) return false
                homePages = pages.map { it.toList() }
                homePackages = homePages.getOrNull(currentPage).orEmpty()
            }
        }
        val updated = compact + List(6 - compact.size) { "-" }
        val dockSaved = ctx.getSharedPreferences("nexo_home", 0).edit().putString("dock_packages", updated.joinToString("|")).commit()
        if (!dockSaved) return false
        CrashRecovery.saveLastGoodSnapshot(ctx)
        dockPackages = updated
        dock = updated.mapNotNull { item -> apps.find { it.pkg == item } }
        return true
    }

    fun dropAppOnHomePage(targetPage: Int, payload: String) {
        val fromDock = payload.startsWith("dock:")
        val token = payload.removePrefix("home:").removePrefix("dock:")
        val isFolder = token.startsWith("folder:") && userFolders.any { it.first == token.removePrefix("folder:") }
        if ((!isFolder && apps.none { it.pkg == token }) || targetPage !in 0..homePages.size) return
        val pages = homePages.map { it.toMutableList() }.toMutableList()
        if (pages.isNotEmpty() && pages[0].isEmpty()) pages[0].addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
        val widgetCells = (0 until homePages.size).associateWith { page ->
            widgetPlacementsForPage(page).flatMapTo(mutableSetOf()) { it.occupiedCells }
        }
        val transfer = HomeGrid.moveTokenToPage(
            pages = pages,
            token = token,
            targetPage = targetPage,
            widgetCellsByPage = widgetCells,
            quoteVisible = quote.isNotBlank(),
        )
        if (transfer == null) {
            Toast.makeText(ctx, localizedUiText("No hay una celda libre en esa página para ubicar la aplicación sin tapar widgets", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        val updatedDock = if (fromDock) dockPackages.map { if (it == token) "-" else it } else null
        if (!commitHomeStructure(ctx, transfer.pages, userFolders, updatedDock, transfer.selectedPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo guardar el movimiento", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        transfer.removedSourcePage?.let { launcherActivity?.deleteWidgetPage(it) }
        homePages = transfer.pages
        currentPage = transfer.selectedPage
        homePackages = transfer.pages.getOrNull(currentPage).orEmpty()
        updatedDock?.let { dockPackages = it; dock = it.mapNotNull { pkg -> apps.find { app -> app.pkg == pkg } } }
        drawer = false
    }

    fun createAndSelectEmptyHomePage(): Boolean {
        val expanded = homePages + listOf(List(HomeGrid.CELL_COUNT) { "-" })
        val newPage = expanded.lastIndex
        if (!commitHomeStructure(ctx, expanded, userFolders, currentPage = newPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo crear la página nueva", ctx), Toast.LENGTH_SHORT).show()
            return false
        }
        homePages = expanded
        currentPage = newPage
        homePackages = expanded[newPage]
        ctx.getSharedPreferences("nexo_home", 0).edit().putInt("current_page", newPage).commit()
        CrashRecovery.saveLastGoodSnapshot(ctx)
        return true
    }

    fun dropDraggedTokenOnCell(payload: String, rootPosition: ComposeOffset) {
        val token = payload.removePrefix("home:").removePrefix("dock:")
        val isFolder = token.startsWith("folder:") && userFolders.any { it.first == token.removePrefix("folder:") }
        if (!isFolder && apps.none { it.pkg == token }) return
        val bounds = latestCellBounds.value
        // A soltada en espacio vacío no reubica el acceso: queda en su celda original.
        val rawCell = bounds.entries.firstOrNull { (_, rect) -> rect.contains(rootPosition) }?.key
        // Las celdas pueden registrarse por posición visual cuando hay celdas ocupadas por widgets;
        // se convierten al índice lógico de la grilla antes de mover o comparar con el origen.
        val logicalCells = HomeGrid.availableAppCells(
            widgetPlacementsForPage(currentPage).flatMapTo(mutableSetOf()) { it.occupiedCells },
            quoteVisible = quote.isNotBlank()
        )
        val cell = rawCell?.let { key ->
            if (key in logicalCells) key
            else logicalCells.minByOrNull { candidate ->
                val rect = bounds[candidate]
                if (rect == null) Int.MAX_VALUE.toFloat() else {
                    val dx = rect.center.x - rootPosition.x
                    val dy = rect.center.y - rootPosition.y
                    dx * dx + dy * dy
                }
            }
        }
        if (cell == null) {
            Toast.makeText(ctx, localizedUiText("No se encontró una celda de destino", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        if (!payload.startsWith("dock:")) {
            val sourcePage = homePages.indexOfFirst { it.getOrNull(cell) == token }
            if (sourcePage == currentPage) return
        }
        val pages = homePages.map { it.toList() }
        val widgetCells = (pages.indices).associateWith { page ->
            widgetPlacementsForPage(page).flatMapTo(mutableSetOf()) { it.occupiedCells }
        }
        val transfer = HomeGrid.moveTokenToCell(pages, token, currentPage, cell, widgetCells, quote.isNotBlank())
        if (transfer == null) {
            Toast.makeText(ctx, localizedUiText("No se pudo ubicar el acceso sin tapar aplicaciones ni widgets", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        val fromDock = payload.startsWith("dock:")
        val updatedDock = if (fromDock && !isFolder) dockPackages.map { if (it == token) "-" else it } else null
        if (!commitHomeStructure(ctx, transfer.pages, userFolders, updatedDock, transfer.selectedPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo guardar el movimiento", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        transfer.removedSourcePage?.let { launcherActivity?.deleteWidgetPage(it) }
        homePages = transfer.pages
        currentPage = transfer.selectedPage
        homePackages = transfer.pages.getOrNull(currentPage).orEmpty()
        updatedDock?.let { dockPackages = it; dock = it.mapNotNull { pkg -> apps.find { app -> app.pkg == pkg } } }
    }



    fun addAppToCurrentHome(app: AppItem) {
        val pages = homePages.map { it.toMutableList() }.toMutableList()
        while (pages.size <= currentPage) pages.add(mutableListOf())
        val page = pages[currentPage]
        if (currentPage == 0 && page.isEmpty()) {
            page.addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
        }
        val existingPage = pages.indexOfFirst { app.pkg in it }
        if (existingPage >= 0) {
            currentPage = existingPage
            homePackages = pages[existingPage]
            drawer = false
            Toast.makeText(ctx, localizedUiText("La aplicación ya está en la página ${existingPage + 1}", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        val occupiedWidgetCells = widgetPlacementsForPage(currentPage).flatMapTo(mutableSetOf()) { it.occupiedCells }
        while (page.size < 28) page.add("-")
        var targetPage = currentPage
        var slot = HomeGrid.firstFreeAppCell(page, occupiedWidgetCells, quoteVisible = currentPage == 0 && quote.isNotBlank())
        if (slot == null) {
            val newPage = MutableList(HomeGrid.CELL_COUNT) { "-" }
            pages.add(newPage)
            targetPage = pages.lastIndex
            slot = HomeGrid.firstFreeAppCell(newPage, emptySet(), quoteVisible = false)
        }
        if (slot == null) return
        pages[targetPage][slot] = app.pkg
        val saved = pages.map { it.toList() }
        if (!commitHomeStructure(ctx, saved, userFolders, currentPage = targetPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo guardar la aplicación en Inicio", ctx), Toast.LENGTH_SHORT).show()
            return
        }
        homePages = saved
        currentPage = targetPage
        homePackages = saved.getOrNull(currentPage).orEmpty()
        drawer = false
    }

    fun deleteHomePage(index: Int) {
        if (index !in homePages.indices || homePages.size <= 1) return
        val finalPages = homePages.toMutableList().apply { removeAt(index) }
        val storedPrimaryPage = ctx.getSharedPreferences("nexo_personalization", 0).getInt("primary_page", 0)
        val nextPrimaryPage = when { storedPrimaryPage > index -> storedPrimaryPage - 1; storedPrimaryPage == index -> 0; else -> storedPrimaryPage }.coerceIn(0, finalPages.lastIndex)
        val nextCurrentPage = when { currentPage > index -> currentPage - 1; currentPage == index -> nextPrimaryPage; else -> currentPage.coerceAtMost(finalPages.lastIndex) }
        if (!commitHomeStructure(ctx, finalPages, userFolders, currentPage = nextCurrentPage)) {
            Toast.makeText(ctx, localizedUiText("No se pudo guardar la eliminación de la página", ctx), Toast.LENGTH_LONG).show()
            return
        }
        launcherActivity?.deleteWidgetsOnPageAndRemap(index)
        ctx.getSharedPreferences("nexo_personalization", 0).edit().putInt("primary_page", nextPrimaryPage).commit()
        primaryPage = nextPrimaryPage
        currentPage = nextCurrentPage
        homePages = finalPages
        homePackages = finalPages.getOrNull(currentPage).orEmpty()
        CrashRecovery.saveLastGoodSnapshot(ctx)
    }

    fun requestDeleteHomePage(index: Int) {
        if (index !in homePages.indices || homePages.size <= 1) return
        pagePendingDelete = index
    }

    fun removeAppFromHomePage(pageIndex: Int, packageName: String) {
        if (pageIndex !in homePages.indices || packageName.isBlank()) return
        val pages = homePages.map { it.toMutableList() }.toMutableList()
        val page = pages[pageIndex]
        if (page.isEmpty() && pageIndex == 0) {
            page.addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
        }
        val slot = page.indexOf(packageName)
        if (slot < 0) return
        page[slot] = "-"
        val savedPages = pages.map { it.toList() }
        val committed = ctx.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", savedPages.joinToString("~") { it.joinToString("|") })
            .putString("packages", savedPages.firstOrNull().orEmpty().joinToString("|"))
            .commit()
        if (!committed) {
            Toast.makeText(ctx, localizedUiText("No se pudo quitar la aplicación de esta página", ctx), Toast.LENGTH_LONG).show()
            return
        }
        homePages = savedPages
        homePackages = savedPages.getOrNull(currentPage).orEmpty()
        CrashRecovery.saveLastGoodSnapshot(ctx)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            savePhoto(ctx, uri.toString())
            photoTick++
        }
    }
    val exportBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                val contents = LauncherBackup.export(ctx, launcherActivity).toByteArray(Charsets.UTF_8)
                val output = ctx.contentResolver.openOutputStream(uri) ?: error("No se pudo crear el archivo")
                output.use { it.write(contents) }
            }.onSuccess { Toast.makeText(ctx, localizedUiText("Respaldo exportado", ctx), Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(ctx, localizedUiText("No se pudo exportar el respaldo", ctx), Toast.LENGTH_LONG).show() }
        }
    }
    val importBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = LauncherBackup.read(ctx, uri)
                LauncherBackup.parse(text)
                pendingImportText = text
            }.onFailure { Toast.makeText(ctx, localizedUiText(it.message ?: "El archivo no es un respaldo válido", ctx), Toast.LENGTH_LONG).show() }
        }
    }
    LaunchedEffect(iconTheme, iconReloadKey) {
        val requestedTheme = iconTheme
        val loaded = withContext(Dispatchers.IO) {
            val list = loadApps(ctx, requestedTheme)
            val sys = loadSystemDock(ctx, requestedTheme)
            val msgs = list.firstOrNull { it.pkg in MESSAGES } ?: sys.getOrNull(1)
            val chrome = list.find { it.pkg == "com.android.chrome" }
            val defaultDock = listOfNotNull(sys.getOrNull(0), msgs, chrome, sys.getOrNull(2)).map { it.pkg }
            val savedDock = ctx.getSharedPreferences("nexo_home", 0).getString("dock_packages", "")
                ?.takeIf { it.isNotBlank() }?.split("|")
            val selectedDock = (savedDock ?: defaultDock).take(6).toMutableList()
            while (selectedDock.size < 6) selectedDock.add("-")
            list to selectedDock
        }
        if (iconTheme == requestedTheme) {
            apps = loaded.first
            LauncherBitmapAudit.icons = "theme=$requestedTheme count=${loaded.first.size}"
            LauncherBitmapAudit.imageBitmapBytes = loaded.first.sumOf { it.icon.asAndroidBitmap().byteCount.toLong() }
            dockPackages = loaded.second
            dock = loaded.second.mapNotNull { pkg -> loaded.first.find { it.pkg == pkg } }
        }
    }
    val packageRefreshScope = rememberCoroutineScope()
    DisposableEffect(ctx) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                val changedPackage = intent?.data?.schemeSpecificPart
                val removed = intent?.let { it.action == Intent.ACTION_PACKAGE_REMOVED && !it.getBooleanExtra(Intent.EXTRA_REPLACING, false) } == true
                val requestedTheme = savedIconTheme(ctx)
                packageRefreshScope.launch {
                    val latest = withContext(Dispatchers.IO) { loadApps(ctx, requestedTheme) }
                    if (savedIconTheme(ctx) != requestedTheme) return@launch
                    apps = latest
                    dock = dockPackages.mapNotNull { pkg -> latest.find { it.pkg == pkg } }
                    if (removed && changedPackage != null) {
                        val updatedFolders = userFolders.map { folder ->
                            folder.first to folder.second.filterNot { pkg -> pkg == changedPackage }
                        }.filterNot { it.second.isEmpty() }
                        val removedFolders = userFolders.map { it.first }.toSet() - updatedFolders.map { it.first }.toSet()
                        val updatedPages = homePages.map { page -> page.map { token ->
                            if (token == changedPackage || (token.startsWith("folder:") && token.removePrefix("folder:") in removedFolders)) "-" else token
                        } }
                        var cleanedPages = updatedPages
                        var remappedCurrentPage = currentPage
                        val widgetPages = launcherActivity?.hostedWidgetPages?.values?.toSet().orEmpty()
                        for (pageIndex in updatedPages.indices.reversed()) {
                            val before = homePages.getOrNull(pageIndex).orEmpty()
                            val after = cleanedPages.getOrNull(pageIndex).orEmpty()
                            val removedLastAccess = before.any { it == changedPackage || (it.startsWith("folder:") && it.removePrefix("folder:") in removedFolders) } &&
                                after.all { it.isBlank() || it == "-" }
                            if (removedLastAccess) {
                                val removed = HomeGrid.removeEmptyPageAt(cleanedPages, pageIndex, widgetPages, remappedCurrentPage)
                                cleanedPages = removed.first
                                remappedCurrentPage = removed.second
                                if (cleanedPages.size < updatedPages.size) launcherActivity?.deleteWidgetPage(pageIndex)
                            }
                        }
                        val updatedDock = dockPackages.map { if (it == changedPackage) "-" else it }
                        if (commitHomeStructure(ctx, cleanedPages, updatedFolders, updatedDock, remappedCurrentPage)) {
                            userFolders = updatedFolders
                            homePages = cleanedPages
                            currentPage = remappedCurrentPage
                            homePackages = cleanedPages.getOrNull(currentPage).orEmpty()
                            dockPackages = updatedDock
                            dock = updatedDock.mapNotNull { pkg -> latest.find { it.pkg == pkg } }
                        }
                    }
                }
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { ctx.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(isForeground) {
        while (isForeground) {
            now = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    LaunchedEffect(city, isForeground) {
        if (!isForeground) return@LaunchedEffect
        while (city.isNotBlank()) {
            weather = withContext(Dispatchers.IO) { loadWeather(city) } ?: weather
            delay(30 * 60_000L)
        }
    }
    LaunchedEffect(personalization.headerMode, city) {
        if (personalization.headerMode != NexoHeaderMode.CLOCK_WEATHER || city.isBlank()) return@LaunchedEffect
        weather = withContext(Dispatchers.IO) { loadWeather(city) } ?: weather
    }
    LaunchedEffect(photoTick) {
        val loadedPhoto = withContext(Dispatchers.IO) { loadCardPhoto(ctx) }
        photo = loadedPhoto
        val bitmap = loadedPhoto?.asAndroidBitmap()
        LauncherBitmapAudit.photo = bitmap?.let { "${it.width}x${it.height}/${it.byteCount}bytes" } ?: "none"
    }

    // Keep the HOME activity alive at its root; Back closes the drawer only after the IME hides.
    BackHandler((drawer && !WindowInsets.isImeVisible) || (!drawer && openFolder == null && !editingHome)) {
        if (drawer) drawer = false
    }
    BackHandler(openFolder != null) { openFolder = null }
    BackHandler(showPageManager && editingHome) { showPageManager = false }
    BackHandler(editingHome && !drawer && openFolder == null) { exitHomeEditMode() }

    val priority = if (homePackages.isEmpty() && currentPage == 0) {
        defaultHomeApps
    } else {
        homePackages.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
    }

    val homeSlots: List<String?> = if (homePackages.isEmpty() && currentPage == 0) {
        priority.map { it.pkg }
    } else {
        homePackages.map { it.takeIf { value -> value != "-" } }
    }
    val datePattern = when (uiLocale.language) {
        "es" -> "EEEE, d 'de' MMMM"
        "en" -> "EEEE, MMM d"
        "ko" -> "M월 d일 EEEE"
        "ja" -> "M月d日 EEEE"
        else -> "EEEE d MMMM"
    }
    val date = now.format(DateTimeFormatter.ofPattern(datePattern, uiLocale))
        .replaceFirstChar { it.titlecase(uiLocale) }
    val w = weather

    val latestSelectHomePage = rememberUpdatedState<(Int) -> Unit> { selectHomePage(it) }
    val latestCurrentPageForSwipe = rememberUpdatedState(currentPage)
    val latestCreateEmptyPage = rememberUpdatedState<() -> Boolean> { createAndSelectEmptyHomePage() }
    val latestDropDraggedToken = rememberUpdatedState<(String, ComposeOffset) -> Unit> { payload, pos -> dropDraggedTokenOnCell(payload, pos) }
    val latestRemoveHomeItem = rememberUpdatedState<(String) -> Unit> { removeHomeItem(it) }
    // Switch pages by distance (25% of screen width) or a fast flick; never leave the
    // launcher stranded halfway across the page after a short, quick swipe.
    Box(
        Modifier.fillMaxSize()
            .testTag("home-surface")
            // Sin translationX acá: solo la grilla se desliza, dock / indicadores / Buscar quedan fijos.
            .pointerInput(homePages.size, editingHome, drawer, dragPreview, folderDragPreview, transientEmptyPage) {
                if (!editingHome && !drawer && dragPreview == null && folderDragPreview == null) {
                    var dragStartTime = 0L
                    var dragStartPage = latestCurrentPageForSwipe.value
                    detectHorizontalDragGestures(
                        onDragStart = { dragStartTime = SystemClock.uptimeMillis(); dragStartPage = latestCurrentPageForSwipe.value },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            val proposed = pageSwipeX + amount
                            pageSwipeX = when {
                                !transientEmptyPage && dragStartPage == 0 && proposed > 0f -> 0f
                                else -> proposed
                            }
                        },
                        onDragCancel = {
                            val dragStart = pageSwipeX
                            pageSwipeScope.launch {
                                Animatable(dragStart).animateTo(0f, tween(280, easing = LinearOutSlowInEasing)) { pageSwipeX = value }
                            }
                        },
                        onDragEnd = {
                            val dragStart = pageSwipeX
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val elapsed = (SystemClock.uptimeMillis() - dragStartTime).coerceAtLeast(1L)
                            val velocityPxPerSec = dragStart / elapsed.toFloat() * 1000f
                            val gestureTargetPage = when {
                                transientEmptyPage -> dragStartPage
                                dragStart < 0f && dragStartPage < homePages.lastIndex -> dragStartPage + 1
                                dragStart > 0f && dragStartPage > 0 -> dragStartPage - 1
                                else -> dragStartPage
                            }
                            val distanceThreshold = width * 0.25f
                            val velocityThreshold = 800f
                            val direction = when {
                                transientEmptyPage && (dragStart > distanceThreshold || velocityPxPerSec > velocityThreshold) -> -1
                                !transientEmptyPage && dragStartPage == homePages.lastIndex && (dragStart < -distanceThreshold || velocityPxPerSec < -velocityThreshold) -> 2
                                dragStartPage < homePages.lastIndex && (dragStart < -distanceThreshold || velocityPxPerSec < -velocityThreshold) -> 1
                                dragStartPage > 0 && (dragStart > distanceThreshold || velocityPxPerSec > velocityThreshold) -> -1
                                else -> 0
                            }
                            pageSwipeScope.launch {
                                val animation = Animatable(dragStart)
                                if (direction != 0) {
                                    animation.animateTo(if (direction > 0 || direction == 2) -width else width, tween(290, easing = LinearOutSlowInEasing)) {
                                        pageSwipeX = value
                                    }
                                    when {
                                        direction == 2 -> transientEmptyPage = true
                                        transientEmptyPage && direction == -1 -> transientEmptyPage = false
                                        else -> selectHomePage(gestureTargetPage)
                                    }
                                    pageSwipeX = 0f
                                } else {
                                    animation.animateTo(0f, tween(280, easing = LinearOutSlowInEasing)) { pageSwipeX = value }
                                }
                            }
                        }
                    )
                }
            }
            .pointerInput(drawer, editingHome, swipeUpAction, swipeDownAction) {
                if (!drawer && !editingHome) {
                    var verticalDistance = 0f
                    var horizontalDistance = 0f
                    var dragOrigin = ComposeOffset.Zero
                    detectVerticalDragGestures(
                        onDragStart = { start -> dragOrigin = start; verticalDistance = 0f; horizontalDistance = 0f },
                        onVerticalDrag = { change, amount ->
                            verticalDistance += amount
                            horizontalDistance = change.position.x - dragOrigin.x
                            change.consume()
                        },
                        onDragEnd = {
                            val verticalIntent = kotlin.math.abs(verticalDistance) > maxOf(viewConfiguration.touchSlop * 2f, kotlin.math.abs(horizontalDistance) * 1.2f)
                            if (verticalIntent) when {
                                verticalDistance < 0f && swipeUpAction == "drawer" -> drawer = true
                                verticalDistance > 0f && swipeDownAction == "settings" -> showSettingsDialog = true
                            }
                            verticalDistance = 0f
                            horizontalDistance = 0f
                        },
                        onDragCancel = { verticalDistance = 0f; horizontalDistance = 0f }
                    )
                }
            }
            .onGloballyPositioned { homeSurfaceCoordinates = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    var sawActiveDrag = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue
                            val appDrag = latestDragPreview.value
                            val folderDrag = latestFolderDragPreview.value
                            val active = appDrag != null || folderDrag != null
                            if (active) {
                                sawActiveDrag = true
                                val rootPosition = homeSurfaceCoordinates?.localToRoot(change.position) ?: change.position
                                // The root pointerInput remains alive when the source cell leaves composition.
                                homeDragPointerPosition.value = rootPosition
                                val overTrash = latestTrashTargetEnabled.value && latestTrashBoundsForEdge.value?.contains(rootPosition) == true
                                val hoverPage = editPageThumbnailBounds.entries.firstOrNull { it.value.contains(rootPosition) }?.key
                                homeDragPageTarget = hoverPage?.takeIf { it != currentPage } ?: -1
                                if (folderHoveringTrash != overTrash) folderHoveringTrash = overTrash
                                edgeTracker.update(change.position.x, size.width.toFloat(), change.uptimeMillis)
                            }
                            if (!change.pressed) {
                                if (sawActiveDrag) {
                                    val payload = latestDragPayload.value
                                    if (payload != null) {
                                        val rootPosition = homeSurfaceCoordinates?.localToRoot(change.position) ?: change.position
                                        val releasePageTarget = editPageThumbnailBounds.entries.firstOrNull { it.value.contains(rootPosition) }?.key
                                        if (latestTrashTargetEnabled.value && latestTrashBoundsForEdge.value?.contains(rootPosition) == true) {
                                            val token = payload.removePrefix("home:").removePrefix("dock:")
                                            latestRemoveHomeItem.value(if (payload.startsWith("folder:")) payload else token)
                                        } else if (releasePageTarget != null && releasePageTarget != currentPage) {
                                            dropAppOnHomePage(releasePageTarget, payload)
                                        } else if (homeDragPageTarget >= 0) {
                                            dropAppOnHomePage(homeDragPageTarget, payload)
                                        } else if (homeDragPageChanged) latestDropDraggedToken.value(payload, rootPosition)
                                    }
                                    dragPreview = null
                                    folderDragPreview = null
                                }
                                folderHoveringTrash = false
                                widgetHoveringTrash = false
                                edgeTracker.reset()
                                homeDragPageChanged = false
                                homeDragPageTarget = -1
                                homeItemPointerDragActive = false
                                activeHomeDragPayload = null
                                homeDragPointerPosition.value = null
                                break
                            }
                    }
                }
            }
    ) {
        CompositionLocalProvider(
            LocalNexoAccent provides personalization.accent.color,
            LocalNexoThemeTokens provides activeNexoTheme.tokens
        ) {
        val baseDim = personalization.wallpaperDim.coerceIn(0f, 0.60f)
        activeWallpaperBitmap?.let { wallpaper ->
            Image(wallpaper, contentDescription = null, modifier = Modifier.fillMaxSize().testTag("home-nexo-wallpaper-${activeWallpaperId.removePrefix("nexo:")}"), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().offset { androidx.compose.ui.unit.IntOffset((-currentPage * 18), 0) }
            .background(Color.Black.copy(alpha = if (editingHome) minOf(baseDim, 0.12f) else baseDim)))
        Box(Modifier.fillMaxSize().background(Color(0xFFD6AE70).copy(alpha = personalization.wallpaperWarmTint)))
        // 1dp transparent state probe confirms applied theme changes in-place, without affecting layout.
        Box(Modifier.size(1.dp).align(Alignment.TopStart).graphicsLayer { alpha = 0f }
            .testTag("home-applied-theme-${activeNexoTheme.id}"))
        if (oneHand) Box(Modifier.fillMaxWidth().height(100.dp).align(Alignment.TopCenter).zIndex(40f).clickable {
            oneHand = false
            ctx.getSharedPreferences("nexo_home", 0).edit().putBoolean("one_hand", false).apply()
        }.testTag("one-hand-exit"))
        @Composable
        fun PageGrid(page: Int) {
            val pageWidgetIds = launcherActivity?.hostedWidgetIds?.filter { launcherActivity.hostedWidgetPages[it] == page && launcherActivity.isWidgetProviderBound(it) }.orEmpty()
            val quoteRows = if (page == 0 && quote.isNotBlank()) 2 else 0
            val headerCellCount = HomeGrid.HEADER_CELLS
            val pageAppCellCount = (if (homePages.getOrNull(page).orEmpty().isEmpty() && page == 0) defaultHomeApps.size else homePages.getOrNull(page).orEmpty().count { it != "-" }) + headerCellCount + quoteRows * 4
            val widgetLayoutKey = launcherActivity?.hostedWidgetIds?.take(128)?.joinToString(",") { id ->
                "$id:${launcherActivity.hostedWidgetPages[id]?.coerceIn(0, 256) ?: 0}:${launcherActivity.widgetHeightDp(id).coerceIn(1, 100_000)}:${launcherActivity.widgetColumnSpan(id).coerceIn(1, 4)}:${launcherActivity.hostedWidgetCells[id]?.coerceIn(0, HomeGrid.CELL_COUNT - 1) ?: -1}"
            }.orEmpty()
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val gridGap = homeGridGapDp.dp
                val cellWidth = ((maxWidth - gridGap * 3) / 4).coerceAtLeast(1.dp)
                val cellHeight = homeGridCellHeightDp(maxHeight.value, quoteRows > 0, gridGap.value).dp
                val cellHeightPx = with(LocalDensity.current) { cellHeight.toPx() }
                val cellWidthPx = with(LocalDensity.current) { cellWidth.toPx() }
                val gapPx = with(LocalDensity.current) { gridGap.toPx() }
                val pageSpecs = pageWidgetIds.take(128).map { id -> HomeWidgetSpec(id,
                    (launcherActivity?.widgetColumnSpan(id) ?: 4).coerceIn(1, 4),
                    widgetRowsForHeight(launcherActivity?.widgetHeightDp(id) ?: 132, cellHeight.value),
                    launcherActivity?.hostedWidgetCells?.get(id)?.takeIf { it in 0 until HomeGrid.CELL_COUNT }) }
                val widgetPlacements = remember(pageSpecs, quoteRows, homePages, page) {
                    HomeGrid.placeWidgets(pageSpecs, quoteVisible = quoteRows > 0, reservedCells = appCellsForPage(page))
                }
                val occupiedWidgetCells = remember(widgetPlacements) { widgetPlacements.flatMapTo(mutableSetOf()) { it.occupiedCells } }
                val appCellIndices = remember(occupiedWidgetCells, quoteRows) { HomeGrid.availableAppCells(occupiedWidgetCells, quoteVisible = quoteRows > 0) }
                val pageSlots = remember(homePages, page, defaultHomeApps) {
                    val saved = homePages.getOrNull(page).orEmpty()
                    if (saved.isEmpty() && page == 0) List(8) { "-" } + defaultHomeApps.map { it.pkg } + List((HomeGrid.CELL_COUNT - 8 - defaultHomeApps.size).coerceAtLeast(0)) { "-" }
                    else List(HomeGrid.CELL_COUNT) { index -> saved.getOrNull(index)?.takeIf(String::isNotBlank) ?: "-" }
                }
                SideEffect {
                    launcherActivity?.let { activity ->
                        if (kotlin.math.abs(activity.homeCellHeightDp.floatValue - cellHeight.value) > 0.25f) activity.homeCellHeightDp.floatValue = cellHeight.value
                        if (!activity.homeCellHeightMeasured.value) activity.homeCellHeightMeasured.value = true
                    }
                }
                val quoteHeight = cellHeight * quoteRows
                val headerHeight = maxOf(cellHeight * 2, 168.dp)
                val gridCoordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
                val homeGridExternalDropTarget = remember(page, currentPage) {
                    object : DragAndDropTarget {
                        override fun onDrop(event: DragAndDropEvent): Boolean {
                            val androidEvent = event.toAndroidDragEvent()
                            val payload = androidEvent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                                ?: return false
                            val packageName = payload.removePrefix("home:").removePrefix("dock:")
                            if (apps.none { it.pkg == packageName }) return false
                            val dropPoint = ComposeOffset(androidEvent.x, androidEvent.y)
                            val gridCoords = gridCoordinates.value ?: return false
                            val rootPosition = gridCoords.localToRoot(dropPoint)
                            if (page != currentPage) return false
                            val logicalRow = ((dropPoint.y + gapPx) / (cellHeightPx + gapPx)).toInt()
                                .coerceIn(HomeGrid.HEADER_ROWS, HomeGrid.ROW_COUNT - 1)
                            val logicalColumn = (dropPoint.x / (cellWidthPx + gapPx)).toInt()
                                .coerceIn(0, HomeGrid.COLUMN_COUNT - 1)
                            val requestedCell = logicalRow * HomeGrid.COLUMN_COUNT + logicalColumn
                            val savedPage = homePages.getOrNull(page).orEmpty()
                            val pageSlotsForDrop = if (page == 0 && savedPage.isEmpty()) {
                                List(8) { "-" } + defaultHomeApps.map { it.pkg } + List((HomeGrid.CELL_COUNT - 8 - defaultHomeApps.size).coerceAtLeast(0)) { "-" }
                            } else List(HomeGrid.CELL_COUNT) { savedPage.getOrNull(it)?.takeIf(String::isNotBlank) ?: "-" }
                            val targetCell = appCellIndices
                                .filter { candidate ->
                                    val row = candidate / HomeGrid.COLUMN_COUNT
                                    val top = row * (cellHeightPx + gapPx) - gapPx
                                    dropPoint.y >= top && dropPoint.y <= top + cellHeightPx && pageSlotsForDrop.getOrNull(candidate) == "-"
                                }
                                .minByOrNull { candidate ->
                                    val bounds = homeCellBounds[candidate]
                                    if (bounds == null) {
                                        val candidateRow = candidate / HomeGrid.COLUMN_COUNT
                                        val candidateColumn = candidate % HomeGrid.COLUMN_COUNT
                                        val dx = ((candidateColumn * (cellWidthPx + gapPx)) + cellWidthPx / 2f) - dropPoint.x
                                        val dy = ((candidateRow * (cellHeightPx + gapPx)) + cellHeightPx / 2f) - dropPoint.y
                                        dx * dx + dy * dy
                                    } else {
                                        val dx = bounds.center.x - rootPosition.x
                                        val dy = bounds.center.y - rootPosition.y
                                        dx * dx + dy * dy
                                    }
                                } ?: return false
                            LauncherBitmapAudit.lastDrop += " homeGridFallback package=$packageName page=$page requested=$requestedCell target=$targetCell x=${androidEvent.x} y=${androidEvent.y}"
                            val pages = homePages.map { it.toMutableList() }.toMutableList()
                            while (pages.size <= page) pages.add(mutableListOf())
                            val destination = pages[page]
                            while (destination.size < HomeGrid.CELL_COUNT) destination.add("-")
                            val existing = destination[targetCell]
                            if (existing.isNotBlank() && existing != "-") return false
                            val existingPage = pages.indexOfFirst { packageName in it }
                            if (existingPage >= 0) pages[existingPage][pages[existingPage].indexOf(packageName)] = "-"
                            destination[targetCell] = packageName
                            val updatedPages = pages.map { it.toList() }
                            if (!commitHomeStructure(ctx, updatedPages, userFolders, currentPage = page)) return false
                            homePages = updatedPages
                            currentPage = page
                            homePackages = updatedPages[page]
                            drawer = false
                            return true
                        }
                    }
                }
                Box(Modifier.fillMaxSize()
                    .onGloballyPositioned { coordinates ->
                        if (page == currentPage) {
                            gridCoordinates.value = coordinates
                        }
                    }
                    .dragAndDropTarget(
                        shouldStartDragAndDrop = { event -> event.toAndroidDragEvent().clipDescription
                            ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true },
                        target = homeGridExternalDropTarget
                    )
                    .testTag("home-cell-grid")) {
                    HomeHeader(
                        now = now, date = date, weather = w, city = city, headerMode = personalization.headerMode,
                        modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().height(headerHeight),
                        onLongPress = { editingHome = true }, onWeatherClick = { editCity = true }, onSettings = { showSettingsDialog = true }
                    )
                    if (editingWidgetDragId >= 0) {
                        val dragPlacement = widgetPlacements.firstOrNull { it.id == editingWidgetDragId }
                        // The widget itself follows the pointer; no placement rectangle is drawn.
                    }
                    widgetPlacements.forEach { placement ->
                        key(placement.id) {
                            val widgetId = placement.id
                            val widgetHostView = remember(widgetId) { launcherActivity?.createWidgetHostView(widgetId) }
                            val row = placement.firstCell / HomeGrid.COLUMN_COUNT
                            val column = placement.firstCell % HomeGrid.COLUMN_COUNT
                            val x = (cellWidth + gridGap) * column
                            val y = cellHeight * row + gridGap * (row - 1)
                            val widgetWidth = cellWidth * placement.columnSpan + gridGap * (placement.columnSpan - 1)
                            val widgetHeight = widgetSpanHeightDp(placement.rows, cellHeight.value, gridGap.value).dp
                            var widgetCoordinates by remember(widgetId) { mutableStateOf<LayoutCoordinates?>(null) }
                            LaunchedEffect(editResetGeneration) {
                                widgetDragging = false
                                widgetDragOffset = ComposeOffset.Zero
                                if (selectedWidgetId != widgetId) widgetPageMenuForId = -1
                            }
                            DisposableEffect(widgetId) {
                                onDispose {
                                    widgetBoundsInRoot.remove(widgetId)
                                    widgetCellMetricsPx.remove(widgetId)
                                    widgetAppCellCounts.remove(widgetId)
                                }
                            }
                            SideEffect {
                                widgetAppCellCounts[widgetId] = pageAppCellCount
                                widgetCellMetricsPx[widgetId] = cellWidthPx to gapPx
                            }
                            Box(
                                Modifier.offset {
                                    val dragOffset = if (widgetDragging && editingWidgetDragId == widgetId) widgetDragOffset else ComposeOffset.Zero
                                    IntOffset((x.roundToPx() + dragOffset.x.roundToInt()), (y.roundToPx() + dragOffset.y.roundToInt()))
                                }.width(widgetWidth).height(widgetHeight)
                                    .testTag("home-widget-$widgetId")
                                    .onGloballyPositioned { coordinates ->
                                        widgetCoordinates = coordinates
                                        widgetBoundsInRoot[widgetId] = coordinates.boundsInRoot()
                                    }
                                    .pointerInput(widgetId, cellWidthPx, cellHeightPx, gapPx, editResetGeneration) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            val startCoords = widgetCoordinates
                                            val startGrid = gridCoordinates.value
                                            val startOrigin = if (startCoords != null && startGrid != null) startGrid.localPositionOf(startCoords, ComposeOffset.Zero) else ComposeOffset.Zero
                                            val grabOffset = down.position
                                            var change = down
                                            var dragging = false
                                            var cancelled = false
                                            var deltaTotal = ComposeOffset.Zero
                                            var edgeSince = 0L
                                            var edgePageDirection = 0
                                            while (change.pressed) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                val pressedFor = change.uptimeMillis - down.uptimeMillis
                                                if (!dragging && pressedFor >= 300L) {
                                                    editHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                    dragging = true
                                                    widgetDragging = true
                                                    editingHome = true
                                                    editingWidgetDragId = widgetId
                                                    selectedWidgetId = widgetId
                                                    change.consume()
                                                }
                                                if (dragging) {
                                                    val pointerRoot = startCoords?.localToRoot(change.position) ?: change.position
                                                    val overTrash = latestTrashTargetEnabled.value && latestTrashBoundsForEdge.value?.contains(pointerRoot) == true
                                                    if (widgetHoveringTrash != overTrash) widgetHoveringTrash = overTrash
                                                    val delta = change.position - change.previousPosition
                                                    deltaTotal += delta
                                                    widgetDragOffset = deltaTotal
                                                    val previewTopLeft = startOrigin + deltaTotal
                                                    val edgeZone = with(density) { 36.dp.toPx() }
                                                    val pointerInGrid = if (startCoords != null && startGrid != null) startGrid.localPositionOf(startCoords, change.position) else change.position
                                                    val gridWidthPx = startGrid?.size?.width?.toFloat() ?: size.width.toFloat()
                                                    val direction = when { pointerInGrid.x < edgeZone -> -1; pointerInGrid.x > gridWidthPx - edgeZone -> 1; else -> 0 }
                                                    if (direction == 0) { edgeSince = 0L; edgePageDirection = 0 }
                                                    else if (direction != edgePageDirection) { edgePageDirection = direction; edgeSince = change.uptimeMillis }
                                                    else if (edgeSince > 0L && change.uptimeMillis - edgeSince >= 500L) {
                                                        val nextPage = (currentPage + direction).coerceIn(0, homePages.lastIndex)
                                                        if (nextPage != currentPage) {
                                                            currentPage = nextPage
                                                            launcherActivity?.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)?.edit()?.putInt("current_page", nextPage)?.apply()
                                                            widgetDropTargetPage = nextPage
                                                        }
                                                        edgeSince = change.uptimeMillis
                                                    }
                                                    val previewColumn = (previewTopLeft.x / (cellWidthPx + gapPx)).toInt().coerceIn(0, HomeGrid.COLUMN_COUNT - 1)
                                                    val previewRow = ((previewTopLeft.y + gapPx + 1f) / (cellHeightPx + gapPx)).toInt().coerceAtLeast(0)
                                                    widgetDropCell = previewRow * HomeGrid.COLUMN_COUNT + previewColumn
                                                    change.consume()
                                                } else if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                                    cancelled = true
                                                    break
                                                }
                                            }
                                            if (dragging && !cancelled) {
                                                val endRoot = startCoords?.localToRoot(grabOffset + deltaTotal) ?: (grabOffset + deltaTotal)
                                                if (latestTrashTargetEnabled.value && latestTrashBoundsForEdge.value?.contains(endRoot) == true) {
                                                    launcherActivity?.removeWidget(widgetId)
                                                    exitHomeEditMode()
                                                } else if (startGrid != null) {
                                                    val topLeft = startOrigin + deltaTotal
                                                    val col = (topLeft.x / (cellWidthPx + gapPx)).toInt().coerceIn(0, HomeGrid.COLUMN_COUNT - 1)
                                                    val targetRow = ((topLeft.y + gapPx + 1f) / (cellHeightPx + gapPx)).toInt().coerceAtLeast(0)
                                                    val targetPage = widgetDropTargetPage.takeIf { it >= 0 } ?: currentPage
                                                    if (targetPage != currentPage) {
                                                        launcherActivity?.moveWidgetToPage(widgetId, targetPage, homePages.size, pageAppCellCount)
                                                        selectedWidgetId = widgetId
                                                    }
                                                    if (launcherActivity?.moveWidgetToCell(widgetId, targetRow * HomeGrid.COLUMN_COUNT + col) == true) {
                                                        editHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            }
                                            widgetDragging = false
                                            widgetHoveringTrash = false
                                            widgetDragOffset = ComposeOffset.Zero
                                            widgetDropCell = -1
                                            widgetDropTargetPage = -1
                                            editingWidgetDragId = -1
                                        }
                                    }
                            ) {
                                if (widgetHostView != null) {
                                    AndroidView(factory = { widgetHostView }, modifier = Modifier.fillMaxSize())
                                } else Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                                    Text(localizedUiText("No se pudo mostrar este widget. Quitalo y volvé a agregarlo."), color = Color(0xFF4A433A), textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                    appCellIndices.filter { it / HomeGrid.COLUMN_COUNT >= HomeGrid.HEADER_ROWS }.forEach { logicalIndex ->
                        val row = logicalIndex / HomeGrid.COLUMN_COUNT
                        val column = logicalIndex % HomeGrid.COLUMN_COUNT
                        val x = (cellWidth + gridGap) * column
                        val y = cellHeight * row + gridGap * (row - 1)
                        val slot = pageSlots.getOrNull(logicalIndex)
                        val folderName = slot?.takeIf { it.startsWith("folder:") }?.removePrefix("folder:")
                        val folderApps = folderName?.let { name -> userFolders.find { it.first == name }?.second.orEmpty().mapNotNull { pkg -> apps.find { it.pkg == pkg } } }.orEmpty()
                        val app = slot?.takeUnless { it.startsWith("folder:") }?.let { pkg -> apps.find { it.pkg == pkg } }
                        HomeAppCell(
                            app = app, folderName = folderName, folderApps = folderApps,
                            onFolderClick = { if (folderName != null) openFolder = "user:$folderName" }, index = logicalIndex,
                            editingHome = editingHome, cellHeight = cellHeight, iconSizing = homeIconSizing(cellHeight.value, homeIconScale, personalization.showLabels),
                            onLongPress = { if (app == null && folderName == null) editingHome = true else homeItemPointerDragActive = true },
                            onEmptyCellClick = {
                                if (!editingHome) editingHome = true
                                pendingAddAppCell = logicalIndex
                            },
                            onEmptyCellDoubleTap = {
                                when (doubleTapAction) {
                                    "drawer" -> drawer = true
                                    "settings" -> showSettingsDialog = true
                                }
                            },
                            onAppContextMenu = { item, bounds -> appContextMenu = item to bounds; editingHome = false },
                            onAppClick = { if (!editingHome) app?.let(::launchAppOrUnlock) },
                            onRemove = { pkg -> removeHomeItem(pkg) }, trashBounds = trashTargetBounds,
                            onTrashDrop = { payload ->
                                val token = payload.removePrefix("home:").removePrefix("dock:")
                                removeHomeItem(if (payload.startsWith("folder:")) payload else token)
                            },
                            cellBounds = homeCellBounds, dockCellBounds = dockCellBounds, pageIndicatorBounds = pageIndicatorBounds,
                            editPageThumbnailBounds = editPageThumbnailBounds,
                            onCellBoundsChanged = { cellIndex, bounds -> if (page == currentPage) homeCellBounds[cellIndex] = bounds },
                            onDockDrop = { payload, targetIndex -> dropAppOnDock(targetIndex, payload) },
                            onPageDrop = { payload, targetIndex -> dropAppOnHomePage(targetIndex, payload) },
                            onDragActiveChange = { active -> activeItemDrag = active },
                            onDragPreview = { item, position ->
                                if (item != null && position != null) {
                                    activeHomeDragPayload = "home:${item.pkg}"
                                    if (dragPreview?.first?.pkg != item.pkg) dragPreview = item to position
                                } else if (!homeDragPageChanged) {
                                    dragPreview = null
                                    homeItemPointerDragActive = false
                                }
                            },
                            onFolderDragPreview = { name, folderItems, position ->
                                if (position != null) {
                                    activeHomeDragPayload = "folder:$name"
                                    if (folderDragPreview?.first != name) folderDragPreview = Triple(name, folderItems, position)
                                } else if (!homeDragPageChanged) {
                                    folderDragPreview = null
                                    homeItemPointerDragActive = false
                                }
                            },
                            isDragged = isHomeItemDragged(app?.pkg, folderName, dragPreview?.first?.pkg, folderDragPreview?.first),
                            onDrop = { payload, targetIndex ->
                                val fromDock = payload.startsWith("dock:")
                                val draggedPkg = payload.removePrefix("home:").removePrefix("dock:")
                                val draggedFolderName = draggedPkg.removePrefix("folder:").takeIf { draggedPkg.startsWith("folder:") }
                                val draggedFolder = draggedFolderName?.let { name -> userFolders.find { it.first == name } }
                                val draggedAllowed = if (draggedFolderName != null) draggedFolder != null else apps.any { it.pkg == draggedPkg }
                                LauncherBitmapAudit.lastDrop += " allowed=$draggedAllowed inCells=${targetIndex in appCellIndices} page=$page"
                                if (draggedAllowed && targetIndex in appCellIndices) {
                                    val pages = homePages.map { it.toMutableList() }.toMutableList()
                                    if (pages.isNotEmpty() && pages[0].isEmpty()) pages[0].addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
                                    while (pages.size <= page) pages.add(mutableListOf())
                                    val dest = pages[page]
                                    while (dest.size <= targetIndex) dest.add("-")
                                    val sourcePage = pages.indexOfFirst { it.contains(draggedPkg) }
                                    var updatedFolders = userFolders
                                    var canApplyDrop = true
                                    val target = dest[targetIndex]
                                    if (target == draggedPkg) canApplyDrop = false
                                    else if (target?.startsWith("folder:") == true) {
                                        val folderName = target.removePrefix("folder:")
                                        val targetFolder = userFolders.find { it.first == folderName }
                                        if (targetFolder != null) {
                                            val addPackages = draggedFolder?.second ?: listOf(draggedPkg)
                                            updatedFolders = userFolders.mapNotNull { folder -> when (folder.first) {
                                                folderName -> folder.first to (folder.second + addPackages).distinct()
                                                draggedFolderName -> null
                                                else -> folder.second.filterNot { it in addPackages }.takeIf { it.isNotEmpty() }?.let { folder.first to it }
                                            } }
                                            val removedNames = userFolders.map { it.first }.toSet() - updatedFolders.map { it.first }.toSet()
                                            val sourceIndex = if (sourcePage >= 0) pages[sourcePage].indexOf(draggedPkg) else -1
                                            pages.forEach { pageSlots -> pageSlots.indices.forEach { index -> if (pageSlots[index].startsWith("folder:") && pageSlots[index].removePrefix("folder:") in removedNames) pageSlots[index] = "-" } }
                                            if (sourcePage >= 0 && sourceIndex in pages[sourcePage].indices) pages[sourcePage][sourceIndex] = "-"
                                        }
                                    } else if (target != null && target != "-") {
                                        val existingApp = apps.firstOrNull { it.pkg == target }
                                        val draggedApp = apps.firstOrNull { it.pkg == draggedPkg }
                                        if (draggedFolder != null && existingApp != null) {
                                            val sourceIndex = if (sourcePage >= 0) pages[sourcePage].indexOf(draggedPkg) else -1
                                            if (sourceIndex >= 0) { pages[sourcePage][sourceIndex] = existingApp.pkg; dest[targetIndex] = draggedPkg } else canApplyDrop = false
                                        } else if (existingApp != null && draggedApp != null) {
                                            var folderName = "Carpeta"; var suffix = 1
                                            while (updatedFolders.any { it.first == folderName }) { folderName = "Carpeta $suffix"; suffix++ }
                                            updatedFolders = updatedFolders + (folderName to listOf(existingApp.pkg, draggedApp.pkg).distinct())
                                            dest[targetIndex] = "folder:$folderName"
                                            if (sourcePage >= 0) pages[sourcePage][pages[sourcePage].indexOf(draggedPkg)] = "-"
                                        }
                                    } else if (sourcePage == page) {
                                        val sourceIndex = dest.indexOf(draggedPkg)
                                        if (sourceIndex >= 0) { val displaced = dest[targetIndex]; dest[targetIndex] = draggedPkg; dest[sourceIndex] = displaced ?: "-" }
                                    } else if (sourcePage >= 0) {
                                        val sourceSlots = pages[sourcePage]; val sourceIndex = sourceSlots.indexOf(draggedPkg)
                                        val displaced = dest[targetIndex]; sourceSlots[sourceIndex] = displaced ?: "-"; dest[targetIndex] = draggedPkg
                                    } else dest[targetIndex] = draggedPkg
                                    LauncherBitmapAudit.lastDrop += " can=$canApplyDrop"
                                    if (canApplyDrop) {
                                        val updatedPages: List<List<String>> = pages.map { it.toList() }
                                        val updatedDock = if (fromDock) dockPackages.map { if (it == draggedPkg) "-" else it } else null
                                        if (commitHomeStructure(ctx, updatedPages, updatedFolders, updatedDock)) {
                                            userFolders = updatedFolders; homePages = updatedPages; homePackages = updatedPages.getOrNull(page).orEmpty()
                                            if (updatedDock != null) { dockPackages = updatedDock; dock = updatedDock.mapNotNull { pkg -> apps.find { it.pkg == pkg } } }
                                            drawer = false
                                        } else Toast.makeText(ctx, localizedUiText("No se pudo guardar el movimiento", ctx), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.offset(x = x, y = y).width(cellWidth)
                        )
                    }
                    if (quoteRows > 0) {
                        val quoteTop = cellHeight * (HomeGrid.ROW_COUNT - HomeGrid.QUOTE_ROWS) + gridGap * (HomeGrid.ROW_COUNT - HomeGrid.QUOTE_ROWS - 1)
                        Box(Modifier.offset(y = quoteTop).fillMaxWidth().height(quoteHeight), contentAlignment = Alignment.Center) {
                            QuoteCard(quote, photo, onClick = { editCard = true }, height = minOf(quoteHeight, 150.dp), modifier = Modifier.fillMaxWidth().testTag("home-quote-card"))
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)
            .offset { if (oneHand) androidx.compose.ui.unit.IntOffset(0, 220) else androidx.compose.ui.unit.IntOffset.Zero }
            .graphicsLayer {
                scaleX = homeEditScale * if (oneHand) 0.92f else 1f
                scaleY = homeEditScale * if (oneHand) 0.92f else 1f
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
            }.testTag("home-live-content")) {
            if (!transientEmptyPage) Spacer(Modifier.fillMaxWidth().height(8.dp).testTag("home-trash-reserved-region"))
            // El clipping se conserva para el swipe de páginas; overlays de edición son hermanos externos.
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                if (!transientEmptyPage) {
                    Box(Modifier.fillMaxSize().graphicsLayer { translationX = pageSwipeX }) {
                        PageGrid(currentPage)
                    }
                    if (pageSwipeX != 0f) {
                        val neighbor = if (pageSwipeX < 0f) currentPage + 1 else currentPage - 1
                        if (neighbor in homePages.indices) {
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val neighborX = pageSwipeX + (if (pageSwipeX < 0f) with(LocalDensity.current) { maxWidth.toPx() } else -with(LocalDensity.current) { maxWidth.toPx() })
                                Box(Modifier.fillMaxSize().graphicsLayer { translationX = neighborX }) { PageGrid(neighbor) }
                            }
                        }
                    }
                }
            }
            if (!transientEmptyPage && personalization.dockVisible) {
            Spacer(Modifier.height(24.dp))
            val visibleDockEntries = dockPackages.mapIndexedNotNull { slot, pkg ->
                if (pkg.isBlank() || pkg == "-") null else apps.find { it.pkg == pkg }?.let { slot to it }
            }.take(5)
            val dockDropTarget = remember(dockPackages, apps, personalization.dockCount) {
                object : DragAndDropTarget {
                    override fun onStarted(event: DragAndDropEvent) { dockDropPreview = true }
                    override fun onEnded(event: DragAndDropEvent) { dockDropPreview = false }
                    override fun onExited(event: DragAndDropEvent) { dockDropPreview = false }
                    override fun onEntered(event: DragAndDropEvent) { dockDropPreview = true }
                    override fun onDrop(event: DragAndDropEvent): Boolean {
                        dockDropPreview = false
                        val clip = event.toAndroidDragEvent().clipData ?: return false
                        if (clip.itemCount == 0) return false
                        val payload = clip.getItemAt(0).text?.toString() ?: return false
                        LauncherBitmapAudit.lastDrop = "dockContainer payload:$payload"
                        return dropAppOnDock(-1, payload)
                    }
                }
            }
            Surface(
                color = nexoTemaColor(activeNexoTheme.tokens.dock),
                shape = RoundedCornerShape(28.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, nexoTemaColor(activeNexoTheme.tokens.accent).copy(alpha = 0.26f)),
                modifier = Modifier.fillMaxWidth().height(70.dp).dragAndDropTarget(
                    shouldStartDragAndDrop = { event -> event.toAndroidDragEvent().clipDescription
                        ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true }, target = dockDropTarget
                ).testTag("dock-container")
            ) {
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 3.dp), contentAlignment = Alignment.Center) {
                    val previewSlot = dockDropPreview && visibleDockEntries.size < 5
                    val displayedCount = visibleDockEntries.size + if (previewSlot) 1 else 0
                    val cellWidth = if (displayedCount == 0) 0.dp else minOf(maxWidth / displayedCount, 72.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        visibleDockEntries.forEach { (dockIndex, dockApp) ->
                            DockCell(
                                modifier = Modifier.width(cellWidth).fillMaxHeight(),
                                app = dockApp,
                                iconSize = (if (visibleDockEntries.size >= 5) 44f else 52f + 12f * homeIconScale).dp,
                                showLabel = false,
                                index = dockIndex,
                                editing = false,
                                onBoundsChanged = { target, bounds -> dockCellBounds[target] = bounds },
                                onRemove = {
                                    val updated = dockPackages.toMutableList().apply { while (size < 6) add("-"); this[dockIndex] = "-" }
                                    dockPackages = updated
                                    ctx.getSharedPreferences("nexo_home", 0).edit().putString("dock_packages", updated.joinToString("|")).apply()
                                    dock = updated.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
                                },
                                onDrop = { payload -> dropAppOnDock(visibleDockEntries.indexOfFirst { it.first == dockIndex }, payload) },
                                onDragHover = { hovering -> dockDropPreview = hovering && visibleDockEntries.size < 5 }
                            )
                        }
                        if (previewSlot) Spacer(Modifier.width(cellWidth).fillMaxHeight().testTag("dock-drop-preview"))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            }
        }
        if (transientEmptyPage) {
            Box(Modifier.fillMaxSize().zIndex(20f).testTag("home-transient-empty-page"), contentAlignment = Alignment.Center) {
                TextButton(onClick = { if (latestCreateEmptyPage.value()) transientEmptyPage = false }, modifier = Modifier.testTag("home-transient-empty-page-add")) {
                    Text("+", color = LocalNexoAccent.current, fontSize = 52.sp, lineHeight = 56.sp, fontWeight = FontWeight.Light)
                }
            }
        }
        AnimatedVisibility(
            visible = drawer,
            modifier = Modifier.fillMaxSize().zIndex(10f),
            enter = fadeIn(tween(150)) + slideInVertically(tween(170)) { it / 18 },
            exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { it / 24 }
        ) {
            Box(Modifier.fillMaxSize()) {
                activeWallpaperBitmap?.let { wallpaper ->
                    Image(
                        bitmap = wallpaper,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer { scaleX = 1.08f; scaleY = 1.08f }
                            .blur(28.dp)
                    )
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f))) {
                    Box(Modifier.fillMaxSize().background(nexoTemaColor(LocalNexoThemeTokens.current.drawer).copy(alpha = 0.20f))) {
                        Drawer(
                            apps = apps,
                            close = { drawer = false },
                            onAppContextMenu = { item, bounds -> appContextMenu = item to bounds }
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = openFolder != null,
            modifier = Modifier.fillMaxSize().zIndex(11f),
            enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.97f, animationSpec = tween(160)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.98f, animationSpec = tween(120))
        ) {
            val name = openFolder ?: return@AnimatedVisibility
            val contents = if (name.startsWith("user:")) {
                val key = name.removePrefix("user:")
                userFolders.find { it.first == key }?.second.orEmpty().mapNotNull { pkg -> apps.find { it.pkg == pkg } }
            } else emptyList()
            val userFolderName = name.removePrefix("user:").takeIf { name.startsWith("user:") }
            val folderSizing = homeIconSizing(96f, homeIconScale)
            FolderPanel(
                name.removePrefix("user:"), contents,
                close = { openFolder = null },
                iconSize = folderSizing.iconSizeDp.dp,
                folderGlass = personalization.folderGlass,
                showLabels = personalization.showLabels,
                labelFontSizeSp = folderSizing.labelFontSizeSp,
                labelTopGapDp = folderSizing.labelTopGapDp,
                onEdit = {
                    userFolderName?.let { folderName -> userFolders.find { it.first == folderName }?.let { folderEditor = it } }
                    openFolder = null
                }
            )
        }
        appContextMenu?.let { (menuApp, menuBounds) ->
            AppContextMenu(
                app = menuApp, anchor = menuBounds, locked = menuApp.pkg in lockedPackages,
                onDismiss = { appContextMenu = null },
                onToggleLock = { toggleAppLock(menuApp) },
                onRemoveFromHome = if (homePages.any { it.contains(menuApp.pkg) }) {
                    { removeHomeItem(menuApp.pkg) }
                } else null,
                onSelect = { appContextMenu = null; drawer = false; editingHome = true }
            )
        }
        val addToHomeApps = remember(apps, homePages, dockPackages) {
            apps.filter { candidate ->
                homePages.none { candidate.pkg in it } && candidate.pkg !in dockPackages && candidate.pkg != "-"
            }.sortedBy { it.label.lowercase() }
        }
        if (pendingAddAppCell >= 0) AlertDialog(
            onDismissRequest = { pendingAddAppCell = -1 },
            title = { Text(localizedUiText("Agregar aplicación")) },
            text = {
                if (addToHomeApps.isEmpty()) {
                    Text(localizedUiText("No hay aplicaciones nuevas para agregar."))
                } else LazyColumn(Modifier.heightIn(max = 420.dp).testTag("home-add-app-list")) {
                    items(addToHomeApps, key = { it.pkg }) { candidate ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth().testTag("home-add-app-${candidate.pkg}"),
                            onClick = {
                                val pageIndex = currentPage
                                val widgetCells = widgetPlacementsForPage(pageIndex).flatMapTo(mutableSetOf()) { it.occupiedCells }
                                val available = HomeGrid.availableAppCells(widgetCells, quoteVisible = pageIndex == 0 && quote.isNotBlank())
                                val target = pendingAddAppCell
                                val pages = homePages.map { it.toMutableList() }.toMutableList()
                                while (pages.size <= pageIndex) pages.add(mutableListOf())
                                val page = pages[pageIndex]
                                if (pageIndex == 0 && page.isEmpty()) page.addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
                                while (page.size < HomeGrid.CELL_COUNT) page.add("-")
                                val targetAvailable = target in available && (page[target].isBlank() || page[target] == "-")
                                if (targetAvailable) {
                                    page[target] = candidate.pkg
                                    val saved = pages.map { it.toList() }
                                    if (commitHomeStructure(ctx, saved, userFolders, currentPage = pageIndex)) {
                                        homePages = saved
                                        homePackages = saved.getOrNull(pageIndex).orEmpty()
                                        CrashRecovery.saveLastGoodSnapshot(ctx)
                                        pendingAddAppCell = -1
                                    } else Toast.makeText(ctx, localizedUiText("No se pudo guardar la aplicación en Inicio", ctx), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(ctx, localizedUiText("Esa celda ya está ocupada", ctx), Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) { Text(candidate.label, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pendingAddAppCell = -1 }) { Text(localizedUiText("Cerrar")) } },
            dismissButton = { }
        )
        if (editingHome && !drawer && openFolder == null && !transientEmptyPage) {
            HomeEditOverview(
                pages = homePages,
                currentPage = currentPage,
                apps = apps,
                folders = userFolders,
                dockPackages = dockPackages,
                quote = quote,
                timeText = now.format(DateTimeFormatter.ofPattern("HH:mm")),
                dateText = date,
                weatherText = if (w != null) "${w.temp}° · ${w.label} · ${w.city}" else city.ifBlank { "Tocá para elegir ciudad" },
                defaultPackages = defaultHomeApps.map { it.pkg },
                widgetIdsByPage = launcherActivity?.hostedWidgetIds?.groupBy { id -> launcherActivity.hostedWidgetPages[id] ?: 0 }.orEmpty(),
                onDeletePage = { requestDeleteHomePage(it) },
                onMarkPrimary = {
                    val prefs = ctx.getSharedPreferences("nexo_home", 0)
                    if (prefs.edit().putInt("current_page", currentPage).commit()) {
                        ctx.getSharedPreferences("nexo_personalization", 0).edit().putInt("primary_page", currentPage).apply()
                        primaryPage = currentPage
                        homePackages = homePages.getOrNull(currentPage).orEmpty()
                    }
                },
                primaryPage = primaryPage,
                onRemoveApp = { pageIndex, packageName -> removeAppFromHomePage(pageIndex, packageName) },
                onSelectPage = { page -> selectHomePage(page) },
                onPageBoundsChanged = { page, bounds -> editPageThumbnailBounds[page] = bounds },
                onClose = { exitHomeEditMode() },
                onWidget = {
                    val quoteArea = if (currentPage == 0 && quote.isNotBlank()) 8 else 0
                    val count = (if (homePages.getOrNull(currentPage).orEmpty().isEmpty() && currentPage == 0) defaultHomeApps.size else homePages.getOrNull(currentPage).orEmpty().count { it != "-" }) + 8 + quoteArea
                    launcherActivity?.launchWidgetPicker(currentPage, count, appCellsForPage(currentPage))
                },
                onWallpaper = { activeWallpaperId },
                onWallpaperApplied = { wallpaperId ->
                    val normalized = NexoWallpaperCatalog.normalize(ctx, wallpaperId)
                    val available = normalized == NexoWallpaperCatalog.SYSTEM_ID || runCatching {
                        NexoWallpaperCatalog.load(ctx, normalized) != null
                    }.getOrDefault(false)
                    val safeId = if (available) normalized else NexoWallpaperCatalog.SYSTEM_ID
                    if (ctx.getSharedPreferences("nexo_appearance", 0).edit().putString("wallpaper_id", safeId).commit()) {
                        activeWallpaperId = safeId
                    }
                },
                onAddPage = {
                    val expanded = homePages + listOf(List(HomeGrid.CELL_COUNT) { "-" })
                    val newPage = expanded.lastIndex
                    if (commitHomeStructure(ctx, expanded, userFolders, currentPage = newPage)) {
                        homePages = expanded
                        selectHomePage(newPage)
                    }
                },
                onFolder = { showNewFolder = true },
                onIcons = { lastSelectorRoute = "home"; showIconPackChoices = true },
                onManage = { showPageManager = true },
                onSettings = { showSettingsDialog = true },
                onQuote = { editCard = true },
                onEffect = { value ->
                    wallpaperDim = value
                    updatePersonalization(personalization.copy(wallpaperDim = value.coerceIn(0f, 0.6f)))
                },
                pageAdminMode = showPageManager,
            )
        }
        Box(Modifier.fillMaxSize().onGloballyPositioned {
            editOverlayCoordinates = it
            editOverlayBoundsInRoot = it.boundsInRoot()
        }.testTag("widget-edit-overlay-layer")) {
            val selectedId = selectedWidgetId
            val bounds = widgetBoundsInRoot[selectedId]
            if (editingHome && selectedId >= 0 && bounds != null && !showPageManager) {
                val overlayOriginInRoot = editOverlayBoundsInRoot?.topLeft ?: ComposeOffset.Zero
                val origin = bounds.topLeft - overlayOriginInRoot
                val width = with(density) { bounds.width.toDp() }
                val height = with(density) { bounds.height.toDp() }
                if (!widgetDragging) Box(Modifier.offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                    .size(width, height).border(2.dp, LocalNexoAccent.current.copy(alpha = 0.92f), RoundedCornerShape(16.dp))
                    .testTag("widget-edit-outline-$selectedId"))
                if (!widgetDragging) {
                val handle = 36.dp
                val handlePx = with(density) { handle.toPx() }
                Box(Modifier.offset { IntOffset((origin.x + bounds.width - handlePx - with(density) { 7.dp.toPx() }).roundToInt(), (origin.y + bounds.height - handlePx - with(density) { 7.dp.toPx() }).roundToInt()) }
                    .size(handle).clip(RoundedCornerShape(12.dp)).background(Color(0xF0251B16))
                    .border(1.dp, LocalNexoAccent.current.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                    .testTag("widget-resize-handle-$selectedId")
                    .semantics { contentDescription = localizeUiText("Ajustar tamaño del widget", ctx) }
                    .pointerInput(selectedId, widgetLayoutVersion, editResetGeneration) {
                        var dx = 0f; var dy = 0f
                        var startSpan = launcherActivity?.widgetColumnSpan(selectedId) ?: 1
                        var startHeight = launcherActivity?.widgetHeightDp(selectedId) ?: 132
                        detectDragGestures(onDragStart = {
                            startSpan = launcherActivity?.widgetColumnSpan(selectedId) ?: 1
                            startHeight = launcherActivity?.widgetHeightDp(selectedId) ?: 132
                            dx = 0f; dy = 0f
                        }, onDrag = { change, amount ->
                            change.consume(); dx += amount.x; dy += amount.y
                            val pitch = widgetCellMetricsPx[selectedId]?.let { it.first + it.second } ?: 1f
                            val cols = (startSpan + (dx / pitch).toInt()).coerceIn(1, 4)
                            val targetHeight = startHeight + (dy / density.density).toInt()
                            launcherActivity?.setWidgetSize(selectedId, cols, targetHeight, widgetAppCellCounts[selectedId] ?: 0)
                        })
                    }, contentAlignment = Alignment.Center) { Text("⤢", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                val screen = editOverlayBoundsInRoot
                val toolbarHeightPx = with(density) { 52.dp.toPx() }
                val toolbarWidthPx = minOf(
                    with(density) { 260.dp.toPx() },
                    (screen?.width ?: bounds.width) - with(density) { 16.dp.toPx() },
                    maxOf(with(density) { 215.dp.toPx() }, bounds.width)
                )
                val toolbarWidth = with(density) { toolbarWidthPx.toDp() }
                val rowTop = screen?.top ?: 0f
                val leftLimit = (screen?.left ?: 0f) + with(density) { 8.dp.toPx() }
                val rightLimit = (screen?.right ?: bounds.right) - toolbarWidthPx - with(density) { 8.dp.toPx() }
                val desiredX = bounds.left + (bounds.width - toolbarWidthPx) / 2f
                val xRoot = desiredX.coerceIn(leftLimit, rightLimit.coerceAtLeast(leftLimit))
                val topInsetPx = with(density) { 32.dp.toPx() }
                val yRoot = if (bounds.top - toolbarHeightPx >= rowTop + topInsetPx) {
                    bounds.top - toolbarHeightPx - with(density) { 6.dp.toPx() }
                } else {
                    (bounds.bottom + with(density) { 6.dp.toPx() }).coerceAtMost((screen?.bottom ?: bounds.bottom + toolbarHeightPx) - toolbarHeightPx)
                }
                val toolbarLocal = ComposeOffset(xRoot, yRoot) - overlayOriginInRoot
                Surface(color = Color(0xF0251B16), contentColor = Cream, shape = RoundedCornerShape(18.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoAccent.current.copy(alpha = 0.55f)), shadowElevation = 8.dp,
                    modifier = Modifier.offset { IntOffset(toolbarLocal.x.roundToInt(), toolbarLocal.y.roundToInt()) }.width(toolbarWidth).height(52.dp).testTag("widget-edit-toolbar-$selectedId")) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = { launcherActivity?.reorderWidget(selectedId, -1) }, modifier = Modifier.sizeIn(minWidth = 38.dp, minHeight = 48.dp).testTag("widget-move-up-$selectedId"), contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)) { Text("↑", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                        Box {
                            TextButton(onClick = { widgetPageMenuForId = selectedId }, modifier = Modifier.sizeIn(minWidth = 72.dp, minHeight = 48.dp).testTag("widget-change-page-$selectedId"), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)) { Text(localizedUiText("Página ${(launcherActivity?.hostedWidgetPages?.get(selectedId) ?: currentPage) + 1} ▾"), color = Cream, fontSize = 10.sp, maxLines = 1) }
                            DropdownMenu(expanded = widgetPageMenuForId == selectedId, onDismissRequest = { widgetPageMenuForId = -1 }) {
                                homePages.indices.forEach { destination -> DropdownMenuItem(text = { Text(localizedUiText("Página ${destination + 1}")) }, modifier = Modifier.testTag("widget-page-option-$selectedId-$destination"), onClick = {
                                    launcherActivity?.moveWidgetToPage(selectedId, destination, homePages.size, widgetAppCellCounts[selectedId] ?: 0); widgetPageMenuForId = -1
                                }) }
                            }
                        }
                        TextButton(onClick = { launcherActivity?.reorderWidget(selectedId, 1) }, modifier = Modifier.sizeIn(minWidth = 38.dp, minHeight = 48.dp).testTag("widget-move-down-$selectedId"), contentPadding = PaddingValues(horizontal = 3.dp, vertical = 2.dp)) { Text("↓", color = Cream, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
                }
            }
            HomeTrashTarget(
                region = trashReservedBounds.takeIf { trashTargetEnabled },
                visible = trashHintVisible,
                folderOverTarget = folderHoveringTrash || widgetHoveringTrash,
                pointerPosition = homeDragPointerPosition,
                onBoundsChanged = { trashTargetBounds = it }
            )
        }
        HomeDragPreviewLayer(
            app = dragPreview?.first,
            folder = folderDragPreview?.let { it.first to it.second },
            pointerPosition = homeDragPointerPosition
        )

    }
    // Transparent non-layout targets are siblings of Home, never inside the measured grid or dock.
    if (homePages.size > 1 && !transientEmptyPage) Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0f }.testTag("home-page-indicators")) {
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = if (personalization.dockVisible) 108.dp else 28.dp).wrapContentWidth().height(40.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                homePages.indices.forEach { pageIndex ->
                    HomePageIndicator(
                        page = pageIndex,
                        selected = pageIndex == currentPage,
                        onDrop = { payload -> dropAppOnHomePage(pageIndex, payload) },
                        onBoundsChanged = { id, bounds -> pageIndicatorBounds[id] = bounds }
                    )
                }
            }
        }
    val availableWidgetProviders = launcherActivity?.availableWidgetProviders.orEmpty()
    if (availableWidgetProviders.isNotEmpty()) WidgetPickerScreen(
        providers = availableWidgetProviders,
        onDismiss = { launcherActivity?.cancelWidgetPicker() },
        onSelect = { provider, requestedColumns, requestedHeight -> launcherActivity?.selectWidgetProvider(provider, requestedColumns, requestedHeight) }
    )
    if (showSettingsDialog) NexoSettingsDialog(
        onDismiss = { showSettingsDialog = false },
        onDefaultHome = { launcherActivity?.requestDefaultHomeRole() },
        onIcons = { showSettingsDialog = false; previewApplyPack = null; lastSelectorRoute = "settings"; showIconPackChoices = true },
        onBackup = { showSettingsDialog = false; showBackupDialog = true },
        onUpdates = { showSettingsDialog = false; showUpdateDialog = true },
        onDiagnostics = { showSettingsDialog = false; showDiagnosticsDialog = true },
        onRepair = { showSettingsDialog = false; showRepairDialog = true },
        onGestures = { showSettingsDialog = false; showGestureDialog = true },
        onEditHome = { showSettingsDialog = false; editingHome = true },
        onResetLayout = { showSettingsDialog = false; showResetLayoutConfirmation = true },
        oneHandEnabled = oneHand,
        onOneHandChange = { enabled ->
            oneHand = enabled
            ctx.getSharedPreferences("nexo_home", 0).edit().putBoolean("one_hand", enabled).apply()
        },
        previewApps = apps.take(9),
        homeCellHeightDp = launcherActivity?.homeCellHeightDp?.floatValue?.takeIf { it > 0f } ?: 80f,
        iconScale = homeIconScale,
        gridGapDp = homeGridGapDp,
        showLabels = personalization.showLabels,
        onGridGapChange = { gap ->
            homeGridGapDp = gap.coerceIn(4f, 14f)
            ctx.getSharedPreferences("nexo_home", 0).edit().putFloat("home_grid_gap_dp", homeGridGapDp).apply()
        },
        onIconScaleChange = { scale ->
            homeIconScale = scale.coerceIn(0f, 1f)
            ctx.getSharedPreferences("nexo_home", 0).edit().putFloat("home_icon_scale", homeIconScale).apply()
        },
        personalization = personalization,
        onPersonalizationChange = ::updatePersonalization,
        onWallpaperApplied = { activeWallpaperId = NexoWallpaperCatalog.normalize(ctx, it) },
        temaPreviewActivity = launcherActivity,
        onApplyPreviewTheme = ::applyPreviewTheme,
        onApplyPreviewIconPack = { pack ->
            applyPreviewIconPack(pack)
            selectedSelectorId = selectedIconSelectorId(ctx, pack)
            iconReloadKey++
        },
        onRefreshSelectedAdwPack = {
            iconTheme = NexoTemasStore.selectedIconPack(ctx)
            selectedSelectorId = selectedIconSelectorId(ctx, iconTheme)
            iconReloadKey++
        },
        selectedThemeId = selectedThemeId,
        selectedIconPack = iconTheme,
        temaPreviewCurrentPage = currentPage,
        temaPreviewQuoteVisible = quote.isNotBlank(),
        temaPreviewNow = now, temaPreviewDate = date, temaPreviewWeather = w,
        temaPreviewCity = city, temaPreviewHeaderMode = personalization.headerMode
    )
    if (showIconPackChoices) IconSelectorDialog(
        entries = selectorEntries,
        selectedId = selectedSelectorId,
        loading = selectorLoading,
        routeTag = lastSelectorRoute,
        onLicensesClick = { showMaterialLicense = true },
        restoreTag = "restore-nexo-original",
        onRestoreLegacyOriginal = {
            applyPreviewTheme(NexoTema.ORIGINAL)
            IconSelectorStore.selectLegacy(ctx, IconTheme.ORIGINAL)
            selectedSelectorId = selectedIconSelectorId(ctx, IconTheme.ORIGINAL)
            iconReloadKey++
            showIconPackChoices = false
        },
        onRestoreSystem = {
            if (NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)) {
                IconSelectorStore.selectLegacy(ctx, IconTheme.ORIGINAL)
                selectedThemeId = NexoTema.ORIGINAL.id
                iconTheme = IconTheme.ORIGINAL
                selectedSelectorId = selectedIconSelectorId(ctx, IconTheme.ORIGINAL)
                iconReloadKey++
                showIconPackChoices = false
            }
        },
        onDismiss = { showIconPackChoices = false },
        onSelect = { entry ->
            val applied = when {
                entry.adwPack != null -> IconSelectorStore.selectAdw(ctx, entry.adwPack.packageName)
                entry.id == "system" -> IconSelectorStore.selectSystem(ctx)
                entry.embeddedStyle != null -> IconSelectorStore.selectEmbedded(ctx, entry.embeddedStyle, entry.legacyTheme ?: legacyThemeForEmbeddedStyle(entry.embeddedStyle))
                else -> false
            }
            if (applied) {
                selectedSelectorId = entry.id
                iconTheme = NexoTemasStore.selectedIconPack(ctx)
                iconReloadKey++
                CrashRecovery.saveLastGoodSnapshot(ctx)
                showIconPackChoices = false
            }
        }
    )
    if (showMaterialLicense) {
        val licenseText = remember(ctx) {
            listOf(
                "Material-Design-Icons-Apache-2.0.txt" to "Google Material Design Icons · Apache License 2.0",
                "Arcticons-CC-BY-SA-4.0.txt" to "Arcticons · CC BY-SA 4.0",
                "Lawnicons-Apache-2.0.txt" to "Lawnicons · Apache License 2.0",
                "Simple-Icons-CC0-1.0.txt" to "Simple Icons · CC0 1.0",
                "SVG-Logos-CC0-1.0.txt" to "SVG Logos · CC0 1.0"
            ).joinToString("\n\n") { (file, title) ->
                val body = runCatching { ctx.assets.open("licenses/$file").bufferedReader().use { it.readText() } }
                    .getOrDefault("Aviso de licencia incluido en la aplicación.")
                "$title\n$body"
            }
        }
        AlertDialog(
            onDismissRequest = { showMaterialLicense = false },
            title = { Text(localizedUiText("Licencias de iconos")) },
            text = { Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text(localizedUiText("Licencias de iconos incluidos en NEXO"), fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Text(licenseText, style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = { showMaterialLicense = false }) { Text(localizedUiText("Cerrar")) } },
            modifier = Modifier.testTag("material-symbols-license-dialog")
        )
    }
    if (largePreviewTema != null && largePreviewData != null) NexoTemaLargePreviewDialog(
        tema = largePreviewTema!!, iconPack = previewApplyPack, data = largePreviewData!!, activity = launcherActivity,
        homeCellHeightDp = launcherActivity?.homeCellHeightDp?.floatValue?.takeIf { it > 0f } ?: 80f,
        showLabels = personalization.showLabels, now = now, date = date, weather = w, city = city,
        headerMode = personalization.headerMode,
        onDismiss = { largePreviewTema = null; largePreviewData = null; previewApplyPack = null },
        onApplyTheme = { if (previewApplyPack == null) applyPreviewTheme(largePreviewTema!!); largePreviewTema = null; largePreviewData = null; previewApplyPack = null },
        onApplyIcons = { applyPreviewIconPack(previewApplyPack ?: largePreviewTema!!.iconPack); largePreviewTema = null; largePreviewData = null; previewApplyPack = null }
    )
    if (showRepairDialog) RepairDialog(
        busy = repairBusy,
        progress = repairProgress,
        summary = repairSummary,
        onDismiss = { if (!repairBusy) showRepairDialog = false },
        onStart = {
            repairProgress = ""
            repairSummary = ""
            launcherActivity?.startDeepRepair { message ->
                if (message.startsWith("NEXO está") || message.startsWith("Se reparó") || message.startsWith("La revisión terminó") || message.startsWith("La revisión se interrumpió")) {
                    repairSummary = message
                } else repairProgress = message
            }
        }
    )
    if (showDiagnosticsDialog) AlertDialog(
        onDismissRequest = { showDiagnosticsDialog = false },
        title = { Text(localizedUiText("Diagnóstico de NEXO")) },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { Text(CrashRecovery.reportSummary(ctx)); Spacer(Modifier.height(8.dp)); Text(CrashRecovery.incidentHistorySummary(ctx), style = MaterialTheme.typography.bodySmall) } },
        confirmButton = { TextButton(onClick = { showDiagnosticsDialog = false }) { Text(localizedUiText("Cerrar")) } }
    )
    if (showResetLayoutConfirmation) AlertDialog(
        modifier = Modifier.testTag("reset-layout-dialog"),
        onDismissRequest = { showResetLayoutConfirmation = false },
        title = { Text(localizedUiText("¿Restaurar diseño por defecto?"), modifier = Modifier.testTag("reset-layout-title")) },
        text = { Text(localizedUiText("Se reemplazarán páginas, accesos, carpetas, dock y widgets del escritorio. No se desinstalan aplicaciones ni se borran sus datos.")) },
        confirmButton = { TextButton(modifier = Modifier.testTag("reset-layout-confirm"), onClick = {
            val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
            val oldPages = homePrefs.getString("pages", null)
            val oldPackages = homePrefs.getString("packages", null)
            val oldFolders = homePrefs.getString("user_folders", null)
            val oldDock = homePrefs.getString("dock_packages", null)
            val oldCurrent = homePrefs.getInt("current_page", 0)
            val oldPrimary = ctx.getSharedPreferences("nexo_personalization", 0).getInt("primary_page", 0)
            val widgetsToRemove = launcherActivity?.hostedWidgetIds?.toList().orEmpty()
            val defaultPage = List(HomeGrid.CELL_COUNT) { "-" }
            val clearedDock = List(6) { "-" }
            val saved = commitHomeStructure(ctx, listOf(defaultPage), emptyList(), clearedDock, currentPage = 0)
            if (saved) {
                widgetsToRemove.forEach { id -> launcherActivity?.removeWidget(id) }
                ctx.getSharedPreferences("nexo_personalization", 0).edit().putInt("primary_page", 0).apply()
                homePrefs.edit().putBoolean("desktop_locked", false).apply()
                homePages = listOf(defaultPage); homePackages = defaultPage; userFolders = emptyList()
                dockPackages = clearedDock; dock = emptyList(); currentPage = 0; primaryPage = 0
                launcherActivity?.widgetLayoutGeneration?.let { it.intValue++ }
                showResetLayoutConfirmation = false; showSettingsDialog = false
                Toast.makeText(ctx, localizedUiText("Diseño del escritorio restaurado", ctx), Toast.LENGTH_SHORT).show()
            } else {
                homePrefs.edit().apply {
                    if (oldPages != null) putString("pages", oldPages)
                    if (oldPackages != null) putString("packages", oldPackages)
                    if (oldFolders != null) putString("user_folders", oldFolders)
                    if (oldDock != null) putString("dock_packages", oldDock)
                    putInt("current_page", oldCurrent)
                }.commit()
                ctx.getSharedPreferences("nexo_personalization", 0).edit().putInt("primary_page", oldPrimary).apply()
                Toast.makeText(ctx, localizedUiText("No se pudo guardar el diseño restaurado", ctx), Toast.LENGTH_LONG).show()
            }
        }) { Text(localizedUiText("Restaurar")) } },
        dismissButton = { TextButton(onClick = { showResetLayoutConfirmation = false }) { Text(localizedUiText("Cancelar")) } }
    )
    if (showGestureDialog) AlertDialog(
        onDismissRequest = { showGestureDialog = false },
        title = { Text(localizedUiText("Gestos de Inicio")) },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(localizedUiText("Deslizá hacia arriba"), style = MaterialTheme.typography.titleSmall)
            listOf("drawer" to "Abrir cajón", "none" to "No hacer nada").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().testTag("gesture-up-$value").clickable {
                    swipeUpAction = value
                    ctx.getSharedPreferences("nexo_home", 0).edit().putString("swipe_up_action", value).apply()
                }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = swipeUpAction == value, onClick = {
                        swipeUpAction = value
                        ctx.getSharedPreferences("nexo_home", 0).edit().putString("swipe_up_action", value).apply()
                    })
                    Text(localizedUiText(label))
                }
            }
            Text(localizedUiText("Deslizá hacia abajo"), style = MaterialTheme.typography.titleSmall)
            listOf("settings" to "Abrir ajustes", "none" to "No hacer nada").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().testTag("gesture-down-$value").clickable {
                    swipeDownAction = value
                    ctx.getSharedPreferences("nexo_home", 0).edit().putString("swipe_down_action", value).apply()
                }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = swipeDownAction == value, onClick = {
                        swipeDownAction = value
                        ctx.getSharedPreferences("nexo_home", 0).edit().putString("swipe_down_action", value).apply()
                    })
                    Text(localizedUiText(label))
                }
            }
            Text(localizedUiText("Doble toque en un espacio vacío"), style = MaterialTheme.typography.titleSmall)
            listOf("none" to "No hacer nada", "drawer" to "Abrir cajón", "settings" to "Abrir ajustes").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth().testTag("gesture-double-tap-$value").clickable {
                    doubleTapAction = value
                    ctx.getSharedPreferences("nexo_home", 0).edit().putString("double_tap_action", value).apply()
                }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = doubleTapAction == value, onClick = {
                        doubleTapAction = value
                        ctx.getSharedPreferences("nexo_home", 0).edit().putString("double_tap_action", value).apply()
                    })
                    Text(localizedUiText(label))
                }
            }
        } },
        confirmButton = { TextButton(modifier = Modifier.testTag("gesture-settings-confirm"), onClick = { showGestureDialog = false }) { Text(localizedUiText("Listo")) } }
    )
    if (showUpdateDialog) UpdateDialog(onDismiss = { showUpdateDialog = false })
    if (showBackupDialog) AlertDialog(
        onDismissRequest = { showBackupDialog = false },
        title = { Text(localizedUiText("Respaldo de NEXO")) },
        text = { Text(localizedUiText("Incluye páginas, posiciones, carpetas, dock, ciudad, frase, imagen, categorías, apps ocultas, separación y gestos. Restaurar reemplaza esos ajustes y la distribución del inicio. Los widgets solo se reasignan si ya existen en este teléfono; los demás hay que agregarlos y configurarlos. El fondo del sistema no se incluye.")) },
        confirmButton = { TextButton(onClick = {
            showBackupDialog = false
            exportBackup.launch("NEXO-respaldo.json")
        }) { Text(localizedUiText("Exportar archivo")) } },
        dismissButton = { Row {
            TextButton(onClick = {
                showBackupDialog = false
                importBackup.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            }) { Text(localizedUiText("Importar")) }
            TextButton(onClick = { showBackupDialog = false }) { Text(localizedUiText("Cancelar")) }
        } }
    )
    pendingImportText?.let { backupText ->
        AlertDialog(
            onDismissRequest = { pendingImportText = null },
            title = { Text(localizedUiText("¿Restaurar este respaldo?")) },
            text = { Text(localizedUiText("Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen, las categorías, las apps ocultas, la separación, los gestos y el conjunto de widgets actuales. Los widgets que no estén en el respaldo se quitarán. Los que no estén disponibles en este teléfono habrá que agregarlos y configurarlos de nuevo.")) },
            confirmButton = { TextButton(onClick = {
                runCatching {
                    val saved = LauncherBackup.restore(ctx, LauncherBackup.parse(backupText))
                    iconTheme = savedIconTheme(ctx)
                    homePages = saved.pages
                    homePackages = saved.pages.firstOrNull().orEmpty()
                    currentPage = 0
                    dockPackages = saved.dock
                    dock = saved.dock.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
                    packageRefreshScope.launch {
                        val refreshed = withContext(Dispatchers.IO) { loadApps(ctx) }
                        apps = refreshed
                        dock = saved.dock.mapNotNull { pkg -> refreshed.find { it.pkg == pkg } }
                    }
                    userFolders = saved.folders
                    homeIconScale = saved.homeIconScale
                    homeGridGapDp = ctx.getSharedPreferences("nexo_home", 0).getFloat("home_grid_gap_dp", 8f).coerceIn(4f, 14f)
                    swipeUpAction = ctx.getSharedPreferences("nexo_home", 0).getString("swipe_up_action", "drawer") ?: "drawer"
                    swipeDownAction = ctx.getSharedPreferences("nexo_home", 0).getString("swipe_down_action", "none") ?: "none"
                    city = saved.city
                    quote = saved.quote
                    photoTick++
                    val widgetCounts = launcherActivity?.restoreWidgetPlacements(saved.widgetSpecs, saved.pages.size) ?: Triple(0, saved.widgetSpecs.length(), 0)
                    pendingImportText = null
                    Toast.makeText(ctx, localizedUiText("Respaldo restaurado. ${widgetCounts.second} widget(s) hay que agregarlos de nuevo; se quitaron ${widgetCounts.third} widget(s) ajenos al respaldo.", ctx), Toast.LENGTH_LONG).show()
                }.onFailure { Toast.makeText(ctx, localizedUiText(it.message ?: "No se pudo restaurar el respaldo", ctx), Toast.LENGTH_LONG).show() }
            }) { Text(localizedUiText("Restaurar")) } },
            dismissButton = { TextButton(onClick = { pendingImportText = null }) { Text(localizedUiText("Cancelar")) } }
        )
    }
    if (editCity) {
        var t by remember { mutableStateOf(city) }
        AlertDialog(
            onDismissRequest = { editCity = false },
            title = { Text(localizedUiText("Tu ciudad")) },
            text = { OutlinedTextField(t, { t = it }, singleLine = true, placeholder = { Text(localizedUiText("Ej: Buenos Aires")) }) },
            confirmButton = { TextButton({ saveCity(ctx, t.trim()); city = t.trim(); weather = null; editCity = false }) { Text(localizedUiText("Guardar")) } },
            dismissButton = { TextButton({ editCity = false }) { Text(localizedUiText("Cancelar")) } },
        )
    }
    if (editCard) {
        var t by remember { mutableStateOf(quote) }
        AlertDialog(
            onDismissRequest = { editCard = false }, title = { Text(localizedUiText("Tu tarjeta")) },
            text = { Column { OutlinedTextField(t, { t = it.take(80) }, label = { Text(localizedUiText("Frase (vacía para quitar)")) }, modifier = Modifier.fillMaxWidth()); TextButton({ picker.launch(arrayOf("image/*")) }) { Text(localizedUiText("Elegir foto de la galería")) } } },
            confirmButton = { TextButton({ val v = t.trim(); saveQuote(ctx, v); quote = v; editCard = false }) { Text(localizedUiText("Guardar")) } },
            dismissButton = { TextButton({ editCard = false }) { Text(localizedUiText("Cancelar")) } },
        )
    }
    if (showNewFolder) UserFolderDialog(apps, null, onDismiss = { showNewFolder = false }, onSave = { name, packages ->
        val pages = homePages.map { it.toMutableList() }.toMutableList()
        while (pages.size <= currentPage) pages.add(mutableListOf())
        if (currentPage == 0 && pages[0].isEmpty()) pages[0].addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
        var existingFolderSlot = -1
        pages.forEachIndexed { pageIndex, savedPage -> savedPage.forEachIndexed { slotIndex, token ->
            if (token == "folder:$name") {
                if (pageIndex == currentPage && existingFolderSlot < 0) existingFolderSlot = slotIndex
                savedPage[slotIndex] = "-"
            }
        } }
        val page = pages[currentPage]
        if (page.isEmpty() && currentPage == 0) page.addAll(List(8) { "-" } + defaultHomeApps.map { it.pkg })
        var reusableIndex = -1
        pages.forEachIndexed { pageIndex, savedPage ->
            savedPage.forEachIndexed { slotIndex, token ->
                if (token in packages) {
                    if (pageIndex == currentPage && reusableIndex < 0) reusableIndex = slotIndex
                    savedPage[slotIndex] = "-"
                }
            }
        }
        val targetPage = pages[currentPage]
        // Única fuente de verdad: mismas celdas ocupadas por widgets y mismo índice lógico que el render.
        val occupiedWidgetCells = widgetPlacementsForPage(currentPage).flatMapTo(mutableSetOf()) { it.occupiedCells }
        val availableCells = HomeGrid.availableAppCells(occupiedWidgetCells, quoteVisible = quote.isNotBlank())
        val availableSet = availableCells.toSet()
        val emptySlot = availableCells.firstOrNull { targetPage.getOrNull(it) == "-" } ?: -1
        val folderSlot = when {
            existingFolderSlot in availableSet -> existingFolderSlot
            reusableIndex in availableSet -> reusableIndex
            emptySlot >= 0 -> emptySlot
            availableCells.isNotEmpty() && targetPage.size < availableCells.last() + 1 -> availableCells.last().also { slot -> while (targetPage.size <= slot) targetPage.add("-") }
            else -> -1
        }
        if (folderSlot < 0) {
            Toast.makeText(ctx, localizedUiText("No hay una celda libre para la carpeta", ctx), Toast.LENGTH_SHORT).show()
        } else {
            targetPage[folderSlot] = "folder:$name"
            val remainingFolders = userFolders.filterNot { it.first == name }.map { folder ->
                folder.first to folder.second.filterNot { it in packages }
            }.filterNot { it.second.isEmpty() }
            val updatedFolders = remainingFolders + (name to packages.distinct())
            val deletedNames = userFolders.map { it.first }.toSet() - updatedFolders.map { it.first }.toSet()
            pages.forEach { page -> page.indices.forEach { index ->
                if (page[index].startsWith("folder:") && page[index].removePrefix("folder:") in deletedNames) page[index] = "-"
            } }
            val updatedPages = pages.map { it.toList() }
            val updatedDock = dockPackages.map { if (it in packages) "-" else it }
            if (commitHomeStructure(ctx, updatedPages, updatedFolders, updatedDock)) {
                userFolders = updatedFolders
                dockPackages = updatedDock
                dock = updatedDock.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
                homePages = updatedPages
                homePackages = updatedPages.getOrNull(currentPage).orEmpty()
                showNewFolder = false
            } else {
                Toast.makeText(ctx, localizedUiText("No se pudo guardar la carpeta", ctx), Toast.LENGTH_LONG).show()
            }
        }
    })
    folderEditor?.let { existing -> UserFolderDialog(apps, existing, onDismiss = { folderEditor = null }, onSave = { name, packages ->
        val baseFolders = userFolders.filterNot { it.first == existing.first || it.first == name }.map { folder ->
            folder.first to folder.second.filterNot { it in packages }
        }.filterNot { it.second.isEmpty() }
        val updated = baseFolders + (name to packages.distinct())
        val removedNames = userFolders.map { it.first }.toSet() - updated.map { it.first }.toSet()
        val renamedPages = homePages.map { page -> page.map { token ->
            when {
                token == "folder:${existing.first}" -> "folder:$name"
                token.startsWith("folder:") && token.removePrefix("folder:") in removedNames -> "-"
                else -> token
            }
        } }
        val updatedDock = dockPackages.map { if (it in packages) "-" else it }
        if (commitHomeStructure(ctx, renamedPages, updated, updatedDock)) {
            userFolders = updated
            dockPackages = updatedDock
            dock = updatedDock.mapNotNull { pkg -> apps.find { it.pkg == pkg } }
            homePages = renamedPages
            homePackages = renamedPages.getOrNull(currentPage).orEmpty()
            folderEditor = null
        } else {
            Toast.makeText(ctx, localizedUiText("No se pudieron guardar los cambios de la carpeta", ctx), Toast.LENGTH_LONG).show()
        }
    }, onDelete = {
        val updated = userFolders.filterNot { it.first == existing.first }
        val changedPages = homePages.map { page -> page.map { if (it == "folder:${existing.first}") "-" else it } }
        if (commitHomeStructure(ctx, changedPages, updated)) {
            userFolders = updated
            homePages = changedPages
            homePackages = changedPages.getOrNull(currentPage).orEmpty()
            folderEditor = null
        } else {
            Toast.makeText(ctx, localizedUiText("No se pudo eliminar la carpeta", ctx), Toast.LENGTH_LONG).show()
        }
    }) }
    pagePendingDelete?.let { index ->
        val appCount = homePages.getOrNull(index)?.let { page ->
            if (index == 0 && page.isEmpty()) defaultHomeApps.size else page.count { it.isNotBlank() && it != "-" }
        } ?: 0
        val widgetCount = launcherActivity?.hostedWidgetPages?.values?.count { it == index } ?: 0
        val hasContent = appCount > 0 || widgetCount > 0
        AlertDialog(
            onDismissRequest = { pagePendingDelete = null },
            title = { Text(localizedUiText("¿Borrar página ${index + 1}?")) },
            text = {
                Text(localizedUiText(if (hasContent) "Se borrarán esta página y su contenido: $appCount aplicación(es), carpetas y $widgetCount widget(s). Las demás páginas no se modifican."
                else "La página está vacía. ¿Querés eliminarla?"))
            },
            confirmButton = { TextButton(modifier = Modifier.testTag("confirm-delete-home-page"), onClick = {
                pagePendingDelete = null
                deleteHomePage(index)
            }) { Text(localizedUiText("Borrar página")) } },
            dismissButton = { TextButton(modifier = Modifier.testTag("cancel-delete-home-page"), onClick = { pagePendingDelete = null }) { Text(localizedUiText("Cancelar")) } }
        )
    }
    }
}
@Composable
private fun UserFolderDialog(
    apps: List<AppItem>, existing: Pair<String, List<String>>?, onDismiss: () -> Unit,
    onSave: (String, List<String>) -> Unit, onDelete: (() -> Unit)? = null
) {
    var name by remember(existing) { mutableStateOf(existing?.first.orEmpty()) }
    val selected = remember(existing) { mutableStateListOf<String>().apply { addAll(existing?.second.orEmpty()) } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(localizedUiText(if (existing == null) "Nueva carpeta" else "Editar carpeta")) },
        text = { Column {
            OutlinedTextField(name, { value -> name = value.filter { it != '|' && it != '~' }.take(24) }, label = { Text(localizedUiText("Nombre")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("folder-name-field"))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                apps.sortedBy { it.label.lowercase() }.forEach { app ->
                    Row(Modifier.fillMaxWidth().testTag("folder-app-select-${app.pkg}")
                        .clickable { if (app.pkg in selected) selected.remove(app.pkg) else selected.add(app.pkg) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(app.pkg in selected, onCheckedChange = null)
                        Text(localizedUiText(app.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank() && selected.isNotEmpty(), onClick = { onSave(name.trim(), selected.toList()) }) { Text(localizedUiText("Guardar")) } },
        dismissButton = { Row(verticalAlignment = Alignment.CenterVertically) {
            if (onDelete != null) TextButton(onClick = onDelete) { Text(localizedUiText("Borrar"), color = Color(0xFFB3261E)) }
            TextButton(onClick = onDismiss) { Text(localizedUiText("Cancelar")) }
        } })
}

@Composable
private fun PageManagerDialog(
    pages: List<List<String>>, current: Int, widgetPages: Set<Int>, onDismiss: () -> Unit, onSelect: (Int) -> Unit,
    onMove: (Int, Int) -> Unit, onDelete: (Int) -> Unit
) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(localizedUiText("Páginas de inicio")) },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            pages.forEachIndexed { index, page ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onSelect(index) }, modifier = Modifier.weight(1f)) {
                        Text(localizedUiText("Página ${index + 1}${if (index == current) " · actual" else ""} · ${page.count { it != "-" }} apps"), maxLines = 1)
                    }
                    TextButton(enabled = index > 0, onClick = { onMove(index, index - 1) }) { Text(localizedUiText("↑")) }
                    TextButton(enabled = index < pages.lastIndex, onClick = { onMove(index, index + 1) }) { Text(localizedUiText("↓")) }
                    TextButton(enabled = pages.size > 1, onClick = { onDelete(index) }, modifier = Modifier.testTag("page-manager-delete-$index")) { Text(localizedUiText("×")) }
                }
            }
            Text(localizedUiText("Al borrar una página también se quitan sus apps y widgets."), style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(localizedUiText("Listo")) } })
}

@Composable
private fun HomeAppsDialog(
    apps: List<AppItem>,
    selectedPackages: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val selected = remember(selectedPackages) {
        androidx.compose.runtime.mutableStateListOf<String>().apply {
            addAll(selectedPackages)
        }
    }

    val displayedApps =
        selected.mapNotNull { pkg -> apps.find { it.pkg == pkg } } +
            apps.filter { app -> app.pkg !in selected }
                .sortedBy { it.label.lowercase() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedUiText("Accesos del inicio")) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
            ) {
                Text(localizedUiText("Elegí las apps y ordená las seleccionadas con las flechas."))
                Spacer(Modifier.height(10.dp))

                displayedApps.forEach { app ->
                    val position = selected.indexOf(app.pkg)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = position >= 0,
                            onCheckedChange = { checked ->
                                if (checked && app.pkg !in selected) {
                                    selected.add(app.pkg)
                                } else if (!checked) {
                                    selected.remove(app.pkg)
                                }
                            }
                        )

                        Text(
                            localizedUiText(app.label),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (position >= 0) {
                            TextButton(
                                enabled = position > 0,
                                onClick = {
                                    val item = selected.removeAt(position)
                                    selected.add(position - 1, item)
                                }
                            ) {
                                Text(localizedUiText("↑"))
                            }

                            TextButton(
                                enabled = position < selected.lastIndex,
                                onClick = {
                                    val item = selected.removeAt(position)
                                    selected.add(position + 1, item)
                                }
                            ) {
                                Text(localizedUiText("↓"))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty(),
                onClick = { onSave(selected.toList()) }
            ) {
                Text(localizedUiText("Guardar"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(localizedUiText("Cancelar"))
            }
        }
    )
}

@Composable
internal fun HomeHeader(
    now: LocalDateTime,
    date: String,
    weather: WeatherInfo?,
    city: String,
    headerMode: NexoHeaderMode = NexoHeaderMode.CLOCK_WEATHER,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null,
    onLongPress: () -> Unit,
    onWeatherClick: () -> Unit,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier) {
        val clockFontSize = (maxHeight.value * 0.32f).coerceIn(34f, 58f).sp
        Column(Modifier.fillMaxSize().padding(top = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                localizedUiText(now.format(DateTimeFormatter.ofPattern("HH:mm"))),
                color = nexoTemaColor(LocalNexoThemeTokens.current.headerText),
                fontSize = clockFontSize,
                maxLines = 1,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Light,
                modifier = Modifier.weight(1f).testTag(testTagPrefix?.let { "$it-clock" } ?: "home-clock").combinedClickable(onClick = {}, onLongClick = onLongPress)
            )
            // Engranaje fuera del header: en uso normal no se muestra nada acá, queda limpio.
            // El engranaje vive solo en la barrita de edición (poco-edit-toolbar, Ajustes).
        }
        if (headerMode != NexoHeaderMode.CLOCK_ONLY) Text(localizedUiText(date), color = nexoTemaColor(LocalNexoThemeTokens.current.headerText), fontSize = 14.sp, maxLines = 2, softWrap = true, overflow = TextOverflow.Clip, modifier = Modifier.fillMaxWidth().testTag(testTagPrefix?.let { "$it-date-full" } ?: "home-date-full"))
        if (headerMode == NexoHeaderMode.CLOCK_WEATHER) Spacer(Modifier.height(4.dp))
        if (headerMode == NexoHeaderMode.CLOCK_WEATHER) Surface(
            color = nexoTemaColor(LocalNexoThemeTokens.current.headerPill),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(onClick = onWeatherClick)
        ) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(localizedUiText(weather?.let { "${it.temp}°" } ?: "--°"), color = nexoTemaColor(LocalNexoThemeTokens.current.headerText), fontSize = 24.sp, fontFamily = FontFamily.Serif)
                Spacer(Modifier.width(12.dp))
                Text(
                    localizedUiText(weather?.let { "${it.label} · ${it.city}" } ?: if (city.isBlank()) "Toca para elegir tu ciudad" else "Cargando clima..."),
                    color = nexoTemaColor(LocalNexoThemeTokens.current.headerText),
                    fontSize = 12.sp,
                    maxLines = 3,
                    softWrap = true,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f).testTag(testTagPrefix?.let { "$it-weather-full" } ?: "home-weather-full")
                )
            }
        }
        }
    }
}

@Composable
fun QuoteCard(
    text: String,
    photo: ImageBitmap?,
    onClick: () -> Unit,
    subtitle: String? = null,
    height: Dp = 110.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFA89578), Color(0xFF6D5A45))))
            .clickable { onClick() }
    ) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99281F18)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp).widthIn(max = 260.dp)) {
            Text(localizedUiText(text), color = Color.White, fontSize = 21.sp, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic,
                lineHeight = 25.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(localizedUiText(subtitle), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
        }
    }
}

@Composable
fun FolderIcon(
    name: String, apps: List<AppItem>, size: Dp, onClick: () -> Unit,
    labelFontSize: androidx.compose.ui.unit.TextUnit = 11.sp,
    labelTopGap: Dp = 6.dp,
    showLabel: Boolean = true,
    testTag: String? = null,
    interactive: Boolean = true,
    expandLabelToCell: Boolean = false,
    modifier: Modifier = Modifier
) {
    val previewGap = 1.dp
    val previewIconSize = homeFolderPreviewIconSize(size.value).dp
    val previewSlots = remember(apps.size) { folderPreviewSlots(apps.size).toSet() }
    val previewItemsBySlot = remember(apps) {
        buildMap {
            folderPreviewSlots(apps.size).forEachIndexed { appIndex, slot ->
                put(slot, apps[appIndex])
            }
        }
    }
    // HomeAppCell owns long-press/drag. Keep only a click semantic here to avoid nested drag detectors.
    val interactionModifier = if (interactive) Modifier.clickable(onClick = onClick) else Modifier
    val labelWidthModifier = if (expandLabelToCell) Modifier.widthIn(min = size + 12.dp).fillMaxWidth() else Modifier.width(size + 12.dp)
    Column(modifier.then(labelWidthModifier).then(interactionModifier).testTag(testTag ?: "home-folder-$name"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(size * 0.3f)).background(nexoTemaColor(LocalNexoThemeTokens.current.folder)).padding(4.dp)) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(previewGap, Alignment.CenterVertically)) {
                    (0 until 3).forEach { rowIndex ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(previewGap, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically) {
                            (0 until 3).forEach { columnIndex ->
                                val slot = rowIndex * 3 + columnIndex
                                val item = if (slot in previewSlots) previewItemsBySlot[slot] else null
                                if (item != null) Image(item.icon, null,
                                    Modifier.size(previewIconSize).clip(RoundedCornerShape(previewIconSize * 0.24f))
                                        .testTag("folder-preview-$name-$slot"), contentScale = ContentScale.Fit)
                                else Spacer(Modifier.size(previewIconSize).testTag("folder-preview-empty-$name-$slot"))
                            }
                        }
                    }
                }
            }
        }
        if (showLabel) Text(localizedUiText(name), color = Color.White, fontSize = labelFontSize, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = labelTopGap)
                .then(if (testTag == null) Modifier else Modifier.testTag("$testTag-label")))
    }
}

@Composable
fun FolderPanel(
    name: String, apps: List<AppItem>, close: () -> Unit,
    iconSize: Dp = 56.dp, labelFontSizeSp: Float = 11f, labelTopGapDp: Float = 9f,
    folderGlass: NexoFolderGlass = NexoFolderGlass.OSCURO, showLabels: Boolean = true,
    onEdit: (() -> Unit)? = null
) {
    val glassColor = if (folderGlass == NexoFolderGlass.OSCURO) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.35f)
    val glassBorderAlpha = if (folderGlass == NexoFolderGlass.OSCURO) 0.10f else 0.60f
    Box(
        Modifier.fillMaxSize().background(Color(0x99201810)).pointerInput(Unit) { detectTapGestures { close() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 28.dp).clip(RoundedCornerShape(32.dp)).background(glassColor)
                .border(1.dp, Color.White.copy(alpha = glassBorderAlpha), RoundedCornerShape(32.dp))
                .pointerInput(Unit) { detectTapGestures { } }.padding(22.dp)
        ) {
            Text(
                localizedUiText(name),
                color = Brown,
                fontSize = 25.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().testTag("folder-panel-title-$name")
                    .combinedClickable(onClick = {}, onLongClick = { onEdit?.invoke() })
            )
            Spacer(Modifier.height(18.dp))
            BoxWithConstraints(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val responsiveIconSize = minOf(iconSize, ((maxWidth - 24.dp) / 3f - 12.dp).coerceAtLeast(32.dp))
                val scaleFactor = (responsiveIconSize / iconSize).coerceIn(0.65f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    apps.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { app ->
                                AppIcon(app, responsiveIconSize, if (folderGlass == NexoFolderGlass.OSCURO) Color.White else Brown, showLabel = showLabels, onLaunch = close,
                                    labelFontSize = (labelFontSizeSp * scaleFactor).sp,
                                    labelTopGap = (labelTopGapDp * scaleFactor).dp)
                            }
                            repeat(3 - row.size) { Spacer(Modifier.width(responsiveIconSize + 12.dp)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
private class AppIconDragShadowBuilder(
    view: View,
    private val bitmap: android.graphics.Bitmap,
    private val sizePx: Int
) : View.DragShadowBuilder(view) {
    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(sizePx, sizePx)
        outShadowTouchPoint.set(sizePx / 2, sizePx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        canvas.drawBitmap(bitmap, null, Rect(0, 0, sizePx, sizePx), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
}

@Composable
fun AppIcon(
    app: AppItem,
    size: Dp,
    textColor: Color,
    showLabel: Boolean = true,
    labelFontSize: androidx.compose.ui.unit.TextUnit = 11.sp,
    labelTopGap: Dp = 9.dp,
    onLaunch: () -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    onContextMenu: (() -> Unit)? = null,
    dragPayload: String? = null,
    testTag: String? = null,
    longPressEnabled: Boolean = true,
    expandLabelToConstraints: Boolean = false,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val dragView = LocalView.current
    val density = LocalDensity.current.density
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var pressed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.runtime.LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> pressed = true
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel -> pressed = false
            }
        }
    }
    val pressScale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.92f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 500f), label = "nexo-press")
    val iconModifier = modifier
        .then(if (expandLabelToConstraints) Modifier.widthIn(min = size + 12.dp).fillMaxWidth() else Modifier.width(size + 12.dp))
        .then(if (testTag == null) Modifier else Modifier.testTag(testTag))
        .then(if (longPressEnabled) Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                val launched = launchAppFromNexo(ctx, app)
                if (BuildConfig.DEBUG) android.util.Log.i("NEXO_LAUNCH_DIAG", "iconClick pkg=${app.pkg} launched=$launched intent=${app.intent}")
                if (launched) onLaunch()
            },
            onLongClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                if (onContextMenu != null) {
                    onContextMenu.invoke()
                    return@combinedClickable
                }
                onLongPress?.invoke()
                if (dragPayload != null) {
                    val clip = ClipData.newPlainText("nexo-app", dragPayload)
                    dragView.startDragAndDrop(
                        clip,
                        AppIconDragShadowBuilder(dragView, app.icon.asAndroidBitmap(), (size.value * density).toInt().coerceAtLeast(48)),
                        dragPayload,
                        View.DRAG_FLAG_GLOBAL
                    )
                }
            }
        ) else Modifier)
    Column(
        iconModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).graphicsLayer { scaleX = pressScale; scaleY = pressScale }) {
            Image(app.icon, app.label, Modifier.fillMaxSize().clip(RoundedCornerShape(size * 0.3f)), contentScale = ContentScale.Fit)
        }
        if (showLabel) {
            Text(
                localizedUiText(app.label),
                color = textColor,
                fontSize = labelFontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = labelTopGap)
                    .then(if (testTag == null) Modifier else Modifier.testTag("$testTag-label"))
            )
        }
    }
}
@Composable
private fun HomeTrashTarget(
    region: ComposeRect?,
    visible: Boolean,
    folderOverTarget: Boolean,
    pointerPosition: State<ComposeOffset?>,
    onBoundsChanged: (ComposeRect?) -> Unit
) {
    val density = LocalDensity.current
    val target = region
    if (target != null && target.width > 0f && target.height > 0f) {
        val origin = target.topLeft
        val heightPx = with(density) { 40.dp.toPx() }
        val widthPx = minOf(with(density) { 210.dp.toPx() }, target.width - with(density) { 16.dp.toPx() })
        val isOverTarget = folderOverTarget
        Surface(
            color = if (!visible) Color.Transparent else if (isOverTarget) Color(0xFF8B2525) else Color(0xFF30231D),
            shape = RoundedCornerShape(24.dp),
            shadowElevation = if (visible) 8.dp else 0.dp,
            modifier = Modifier.offset {
                IntOffset(
                    (origin.x + (target.width - widthPx) / 2f).roundToInt(),
                    (origin.y + (target.height - heightPx) / 2f).roundToInt()
                )
            }.width(with(density) { widthPx.toDp() }).height(with(density) { heightPx.toDp() })
                .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
                .semantics { if (visible) stateDescription = if (isOverTarget) "Destino activo" else "Arrastrá acá para quitar" }
                .then(if (visible) Modifier.testTag("home-trash-target") else Modifier.testTag("home-trash-hit-region"))
        ) {
            if (visible) Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp).testTag("home-trash-hint"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("🗑", color = Color.White, fontSize = 16.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    localizedUiText("Soltá para quitar"),
                    color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium
                )
            }
        }
    } else onBoundsChanged(null)
}

@Composable
private fun HomeDragPreviewLayer(
    app: AppItem?,
    folder: Pair<String, List<AppItem>>?,
    pointerPosition: State<ComposeOffset?>
) {
    val density = LocalDensity.current
    app?.let { item ->
        Image(
            bitmap = item.icon,
            contentDescription = localizeUiText("Moviendo ${item.label}"),
            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).graphicsLayer {
                val position = pointerPosition.value ?: ComposeOffset.Zero
                translationX = position.x - with(density) { 30.dp.toPx() }
                translationY = position.y - with(density) { 30.dp.toPx() }
                alpha = 0.88f; shadowElevation = 14.dp.toPx()
            }
                .zIndex(30f).testTag("dragging-app-preview"),
            contentScale = ContentScale.Crop
        )
    }
    folder?.let { (name, items) ->
        FolderIcon(
            name = name, apps = items, size = 60.dp, onClick = {}, testTag = "dragging-folder-preview",
            interactive = false,
            modifier = Modifier.zIndex(30f).graphicsLayer {
                val position = pointerPosition.value ?: ComposeOffset.Zero
                translationX = position.x - with(density) { 30.dp.toPx() }
                translationY = position.y - with(density) { 30.dp.toPx() }
                alpha = 0.92f; shadowElevation = 14.dp.toPx()
            }
        )
    }
}

@Composable
private fun HomeEditOverview(
    pages: List<List<String>>,
    currentPage: Int,
    apps: List<AppItem>,
    folders: List<Pair<String, List<String>>>,
    dockPackages: List<String>,
    quote: String,
    timeText: String,
    dateText: String,
    weatherText: String,
    defaultPackages: List<String>,
    widgetIdsByPage: Map<Int, List<Int>>,
    onDeletePage: (Int) -> Unit,
    onMarkPrimary: () -> Unit,
    primaryPage: Int,
    onRemoveApp: (Int, String) -> Unit,
    onSelectPage: (Int) -> Unit,
    onPageBoundsChanged: (Int, ComposeRect) -> Unit,
    onClose: () -> Unit,
    onWidget: () -> Unit,
    onWallpaper: () -> String,
    onWallpaperApplied: (String) -> Unit,
    onAddPage: () -> Unit,
    onFolder: () -> Unit,
    onIcons: () -> Unit,
    onManage: () -> Unit,
    onSettings: () -> Unit,
    onQuote: () -> Unit,
    onEffect: (Float) -> Unit,
    pageAdminMode: Boolean
) {
    val context = LocalContext.current
    var showConfigure by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var showNexoWallpapers by remember { mutableStateOf(false) }
    var nexoWallpaperPick by remember { mutableStateOf<String?>(null) }
    var nexoWallpaperChoices by remember { mutableStateOf<List<Pair<NexoWallpaper, ImageBitmap?>>>(emptyList()) }
    LaunchedEffect(showNexoWallpapers) {
        if (showNexoWallpapers) {
            nexoWallpaperChoices = withContext(Dispatchers.IO) {
                NexoWallpaperCatalog.all(context).map { it to runCatching { NexoWallpaperCatalog.load(context, it.id) }.getOrNull() }
            }
            nexoWallpaperPick = onWallpaper()
        }
    }
    var overlayEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { overlayEntered = true }
    val editMotion by animateFloatAsState(if (overlayEntered) 1f else 0.94f, tween(150), label = "poco-edit-entry")
    var dim by remember(context) { mutableFloatStateOf(context.getSharedPreferences("nexo", 0).getFloat("wallpaper_dim", 0.04f).coerceIn(0f, 0.30f)) }
    Box(Modifier.fillMaxSize().graphicsLayer {
        alpha = editMotion
        scaleX = 0.98f + 0.02f * editMotion
        scaleY = 0.98f + 0.02f * editMotion
    }.testTag("home-edit-overlay")) {
        if (!pageAdminMode) {
            // Edit mode: keep the live wallpaper, icons, widgets and dock visible and interactive.
            // Only a light tint is drawn, so drag, remove and widget controls keep receiving touches.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.09f)))
            Surface(
                color = LocalNexoAccent.current,
                shape = RoundedCornerShape(28.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 10.dp, end = 22.dp)
                    .height(44.dp).testTag("finish-home-edit").clickable(onClick = onClose)
            ) {
                Box(Modifier.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                    Text(localizedUiText("Listo"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val miniWidth = 82.dp
                val miniListState = rememberLazyListState()
                LaunchedEffect(currentPage, pages.size) { miniListState.animateScrollToItem(currentPage.coerceIn(0, pages.lastIndex)) }
                LazyRow(state = miniListState, modifier = Modifier.fillMaxWidth().height(136.dp).testTag("edit-page-thumbnails"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                    contentPadding = PaddingValues(horizontal = 6.dp)) {
                    items(pages.size, key = { "edit-mini-page-$it" }) { page ->
                        HomePageThumbnail(page, page == currentPage, page == primaryPage, pages[page], apps, folders, dockPackages,
                            widgetIdsByPage[page].orEmpty(), quote.takeIf { page == 0 }.orEmpty(),
                            modifier = Modifier.width(miniWidth).height(128.dp)
                                .onGloballyPositioned { onPageBoundsChanged(page, it.boundsInRoot()) }
                                .testTag("edit-page-thumbnail-$page").clickable { onSelectPage(page) })
                    }
                    item(key = "edit-add-page-tile") {
                        Surface(color = Color(0xFF211D18), shape = RoundedCornerShape(20.dp),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFC6A15B)),
                            modifier = Modifier.width(miniWidth).height(128.dp).semantics { contentDescription = "Agregar página" }
                                .testTag("add-home-page-tile").clickable(onClick = onAddPage)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(localizedUiText("+"), color = Color(0xFFC6A15B), fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Light)
                                Spacer(Modifier.height(5.dp))
                                Text(localizedUiText("Agregar página"), color = Cream, fontSize = 10.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, lineHeight = 12.sp)
                            }
                        }
                    }
                }
                Surface(color = Color(0xFF221E19), shape = RoundedCornerShape(30.dp), shadowElevation = 14.dp,
                    modifier = Modifier.fillMaxWidth().height(86.dp).testTag("poco-edit-toolbar")) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        EditToolbarAction("▧", "Fondo", "edit-wallpaper") { nexoWallpaperPick = null; showNexoWallpapers = true }
                        EditToolbarAction("◌", "Efectos", "edit-effects") { showEffects = true }
                        EditToolbarAction("▦", "Widgets", "edit-widgets", onWidget)
                        EditToolbarAction("✎", "Configurar", "edit-configure") { showConfigure = true }
                        EditToolbarAction("⚙", "Ajustes", "open-nexo-settings", onSettings)
                    }
                }
            }
        } else {
        Box(Modifier.fillMaxSize().background(Color(0xF0110F0C)))
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(localizedUiText("Editar páginas"), color = Cream, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text(localizedUiText("Página ${currentPage + 1} de ${pages.size}${if (currentPage == primaryPage) " · Principal" else ""}"), color = Cream.copy(alpha = 0.72f), fontSize = 12.sp)
                }
                TextButton(onClick = onMarkPrimary, modifier = Modifier.testTag("mark-primary-page"), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(localizedUiText(if (primaryPage == currentPage) "Principal ✓" else "Hacer principal"), color = if (primaryPage == currentPage) LocalNexoAccent.current else Cream, fontSize = 11.sp, maxLines = 1)
                }
                Surface(color = LocalNexoAccent.current, shape = RoundedCornerShape(17.dp), shadowElevation = 6.dp,
                    modifier = Modifier.padding(start = 3.dp).height(42.dp).testTag("finish-home-edit").clickable(onClick = onClose)) {
                    Box(Modifier.padding(horizontal = 17.dp), contentAlignment = Alignment.Center) { Text(localizedUiText("Listo"), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val cardWidth = minOf(maxWidth * 0.55f, (maxHeight - 12.dp).coerceAtLeast(120.dp) * 0.46f).coerceAtLeast(130.dp)
                val listState = rememberLazyListState()
                LaunchedEffect(currentPage) { listState.animateScrollToItem(currentPage.coerceIn(0, pages.lastIndex)) }
                LazyRow(state = listState, modifier = Modifier.fillMaxSize().testTag("home-page-admin-carousel"),
                    contentPadding = PaddingValues(horizontal = ((maxWidth - cardWidth) / 2).coerceAtLeast(10.dp)),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(pages.size, key = { "home-page-$it" }) { index ->
                        Box(Modifier.width(cardWidth).aspectRatio(0.46f).animateContentSize(tween(220)).testTag("page-preview-$index")) {
                            HomePageThumbnail(index, index == currentPage, index == primaryPage, pages[index], apps, folders, dockPackages,
                                widgetIdsByPage[index].orEmpty(), quote.takeIf { index == 0 }.orEmpty(),
                                modifier = Modifier.fillMaxSize().clickable { onSelectPage(index) })
                            if (pages.size > 1) Surface(color = Color(0xFF6F3028), shape = RoundedCornerShape(50), shadowElevation = 5.dp,
                                modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(28.dp).testTag("delete-home-page-$index")
                                    .semantics { contentDescription = localizeUiText("Borrar página ${index + 1}", context) }.clickable { onDeletePage(index) }) {
                                Box(contentAlignment = Alignment.Center) { Text(localizedUiText("−"), color = Color.White, fontSize = 18.sp, lineHeight = 20.sp) }
                            }
                        }
                    }
                    item(key = "add-home-page-card") {
                        Surface(color = Color(0xFF26221D), shape = RoundedCornerShape(25.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoAccent.current.copy(alpha = 0.42f)),
                            modifier = Modifier.width(cardWidth).aspectRatio(0.46f).testTag("add-home-page-card").clickable(onClick = onAddPage)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Surface(color = LocalNexoAccent.current.copy(alpha = 0.16f), shape = RoundedCornerShape(50), modifier = Modifier.size(56.dp)) {
                                    Box(contentAlignment = Alignment.Center) { Text(localizedUiText("+"), color = LocalNexoAccent.current, fontSize = 32.sp, lineHeight = 36.sp) }
                                }
                                Spacer(Modifier.height(12.dp)); Text(localizedUiText("Nueva página"), color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(localizedUiText("Vacía y lista para usar"), color = Cream.copy(alpha = 0.62f), fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                pages.indices.forEach { page ->
                    Box(Modifier.padding(horizontal = 4.dp).size(if (page == currentPage) 8.dp else 6.dp).clip(RoundedCornerShape(50))
                        .background(if (page == currentPage) LocalNexoAccent.current else Cream.copy(alpha = 0.4f))
                        .testTag("edit-select-page-$page").clickable { onSelectPage(page) })
                }
                TextButton(onClick = onAddPage, modifier = Modifier.testTag("add-home-page"), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(localizedUiText("+ Página"), color = LocalNexoAccent.current, fontSize = 12.sp)
                }
            }
            Surface(color = Color(0xFF221E19), shape = RoundedCornerShape(25.dp), shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 78.dp, max = 88.dp).testTag("poco-edit-toolbar")) {
                Row(Modifier.fillMaxSize().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    EditToolbarAction("▧", "Fondo", "edit-wallpaper") { nexoWallpaperPick = null; showNexoWallpapers = true }
                    EditToolbarAction("◌", "Efectos", "edit-effects") { showEffects = true }
                    EditToolbarAction("▦", "Widgets", "edit-widgets", onWidget)
                    EditToolbarAction("✎", "Configurar", "edit-configure") { showConfigure = true }
                    EditToolbarAction("⚙", "Ajustes", "open-nexo-settings", onSettings)
                }
            }
        }
        }
    }
    if (showNexoWallpapers) AlertDialog(
        onDismissRequest = { showNexoWallpapers = false; nexoWallpaperPick = null },
        title = { Text(localizedUiText("Fondos de pantalla")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (nexoWallpaperPick == NexoWallpaperCatalog.SYSTEM_ID) LocalNexoAccent.current.copy(alpha = 0.20f) else Color(0xFF2C251E))
                        .clickable { nexoWallpaperPick = NexoWallpaperCatalog.SYSTEM_ID }
                        .testTag("nexo-wallpaper-system"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("◌", color = LocalNexoAccent.current, fontSize = 24.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                    Text("Fondo del sistema", color = Color(0xFFF3EEE4), modifier = Modifier.weight(1f))
                }
                if (nexoWallpaperChoices.isEmpty()) {
                    Text("Cargando fondos…", color = Color(0xFFBDB4A7), modifier = Modifier.padding(12.dp))
                } else {
                    nexoWallpaperChoices.chunked(2).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (wallpaper, bitmap) ->
                                Column(
                                    Modifier.weight(1f).padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF2C251E))
                                        .border(
                                            if (nexoWallpaperPick == NexoWallpaperCatalog.persistedId(wallpaper.id)) 2.dp else 1.dp,
                                            if (nexoWallpaperPick == NexoWallpaperCatalog.persistedId(wallpaper.id)) LocalNexoAccent.current else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable(enabled = bitmap != null) { nexoWallpaperPick = NexoWallpaperCatalog.persistedId(wallpaper.id) }
                                        .testTag("nexo-wallpaper-choice-${wallpaper.id}")
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    if (bitmap != null) Image(bitmap, wallpaper.title, Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                                    else Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF171411)), contentAlignment = Alignment.Center) { Text("Fondo no disponible", color = Color(0xFFBDB4A7), fontSize = 10.sp) }
                                    Text(wallpaper.title, color = Color(0xFFF3EEE4), fontSize = 11.sp, lineHeight = 14.sp, softWrap = true, modifier = Modifier.padding(top = 5.dp))
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        confirmButton = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { showNexoWallpapers = false; nexoWallpaperPick = null }, modifier = Modifier.testTag("nexo-wallpaper-cancel")) { Text(localizedUiText("Cancelar")) }
            TextButton(
                enabled = nexoWallpaperPick != null,
                onClick = {
                    nexoWallpaperPick?.let(onWallpaperApplied)
                    showNexoWallpapers = false
                    nexoWallpaperPick = null
                },
                modifier = Modifier.testTag("nexo-wallpaper-apply")
            ) { Text(localizedUiText("Aplicar")) }
        } }
    )
    if (showEffects) AlertDialog(
        onDismissRequest = { showEffects = false },
        title = { Text(localizedUiText("Efectos del fondo")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Original" to 0f, "Suave" to 0.10f, "Oscuro" to 0.22f).forEach { (label, value) ->
                    TextButton(onClick = {
                        dim = value
                        context.getSharedPreferences("nexo", 0).edit().putFloat("wallpaper_dim", value).apply()
                        onEffect(value)
                        showEffects = false
                    }, modifier = Modifier.fillMaxWidth().testTag("wallpaper-effect-${label.lowercase()}")) {
                        Text(localizedUiText(if (kotlin.math.abs(dim - value) < 0.01f) "✓  $label" else label))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { showEffects = false }) { Text(localizedUiText("Cerrar")) } }
    )
    if (showConfigure) ConfigureHomeDialog(
        onDismiss = { showConfigure = false },
        onManage = { showConfigure = false; onManage() },
        onFolder = { showConfigure = false; onFolder() },
        onIcons = { showConfigure = false; onIcons() },
        onQuote = { showConfigure = false; onQuote() },
        onSettings = { showConfigure = false; onSettings() }
    )
}

@Composable
private fun ConfigureHomeDialog(
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    onFolder: () -> Unit,
    onIcons: () -> Unit,
    onQuote: () -> Unit,
    onSettings: () -> Unit
) {
    val actions = listOf(
        Triple("▤", "Páginas", "configure-home-pages") to onManage,
        Triple("▣", "Carpeta", "configure-home-folder") to onFolder,
        Triple("◈", "Iconos", "configure-home-icons") to onIcons,
        Triple("⚙", "Ajustes de NEXO", "configure-home-settings") to onSettings
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 380.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xF51C1915),
            contentColor = Cream,
            border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoAccent.current.copy(alpha = 0.34f)),
            shadowElevation = 24.dp
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp)) {
                Text(localizedUiText("Configurar inicio"), color = Cream, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(localizedUiText("Personalizá tu espacio"), color = Cream.copy(alpha = 0.62f), fontSize = 12.sp)
                Spacer(Modifier.height(16.dp))
                val actionRows = actions.chunked(2)
                actionRows.forEachIndexed { rowIndex, rowActions ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowActions.forEach { (item, action) ->
                            ConfigureHomeActionButton(item.first, item.second, item.third, action, Modifier.weight(1f))
                        }
                        if (rowActions.size == 1) Spacer(Modifier.weight(1f))
                    }
                    if (rowIndex < actionRows.lastIndex) Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun ConfigureHomeActionButton(glyph: String, title: String, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.height(104.dp).testTag(tag).clickable(onClick = onClick),
        shape = RoundedCornerShape(19.dp),
        color = Color(0xFF29231C),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoAccent.current.copy(alpha = 0.20f))
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Surface(shape = RoundedCornerShape(50), color = LocalNexoAccent.current.copy(alpha = 0.13f), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(localizedUiText(glyph), color = LocalNexoAccent.current, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(localizedUiText(title), color = Cream, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun EditToolbarAction(glyph: String, title: String, tag: String, onClick: () -> Unit) {
    Column(Modifier.width(64.dp).fillMaxHeight().testTag(tag).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(localizedUiText(glyph), color = Color.White, fontSize = 24.sp, lineHeight = 26.sp)
        Spacer(Modifier.height(4.dp))
        Text(localizedUiText(title), color = Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun HomePageThumbnail(
    index: Int, selected: Boolean, primary: Boolean, packages: List<String>, apps: List<AppItem>,
    folders: List<Pair<String, List<String>>>, dockPackages: List<String>, widgetIds: List<Int>, quote: String, modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewWallpaper by remember(context) { mutableStateOf(NexoWallpaperCatalog.selected(context)) }
    var previewWallpaperBitmap by remember(previewWallpaper) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(previewWallpaper) {
        previewWallpaperBitmap = if (previewWallpaper.startsWith("nexo:")) withContext(Dispatchers.IO) {
            runCatching { NexoWallpaperCatalog.load(context, previewWallpaper) }.getOrNull()
        } else null
    }
    val pageSlots = remember(packages, apps, index) {
        val source = if (packages.isEmpty() && index == 0) List(8) { "-" } + apps.take(8).map { it.pkg } else packages
        List(HomeGrid.CELL_COUNT) { source.getOrNull(it)?.takeIf(String::isNotBlank) ?: "-" }
    }
    val pageSpecs = remember(widgetIds, context, index, quote) {
        val manager = AppWidgetManager.getInstance(context)
        val quoteVisible = index == 0 && quote.isNotBlank()
        widgetIds.take(128).mapNotNull { id ->
            val info = runCatching { manager.getAppWidgetInfo(id) }.getOrNull() ?: return@mapNotNull null
            val columns = widgetColumnsForProvider(info, 72f)
            val rows = widgetRowsForHeight(runCatching { info.minHeight }.getOrDefault(72), 72f)
            HomeWidgetSpec(id, columns.coerceIn(1, HomeGrid.COLUMN_COUNT), rows.coerceIn(1, HomeGrid.ROW_COUNT), null)
        }.also { if (quoteVisible) Unit }
    }
    val placements = remember(pageSpecs, pageSlots, index, quote) {
        val occupiedApps = pageSlots.indices.filter { pageSlots[it] != "-" }.toSet()
        HomeGrid.placeWidgets(pageSpecs, quoteVisible = index == 0 && quote.isNotBlank(), reservedCells = occupiedApps)
    }
    val occupied = remember(placements) { placements.flatMapTo(mutableSetOf()) { it.occupiedCells } }
    val appCells = remember(occupied, index, quote) { HomeGrid.availableAppCells(occupied, quoteVisible = index == 0 && quote.isNotBlank()) }
    val pageTheme = LocalNexoThemeTokens.current
    Surface(
        modifier = modifier
            .clipToBounds()
            .semantics {
                contentDescription = localizeUiText("Página ${index + 1}${if (selected) ", seleccionada" else ""}${if (primary) ", principal" else ""} · ${pageSlots.count { it != "-" }} apps · ${widgetIds.size} widgets", context)
            },
        color = Color(0xFF15191F),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) LocalNexoAccent.current else Cream.copy(alpha = 0.32f)),
        shadowElevation = if (selected) 8.dp else 3.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF15191F)).testTag("home-page-thumbnail-real-$index")) {
            val w = maxWidth
            val h = maxHeight
            val gap = 8.dp
            val cellW = ((w - gap * 3) / HomeGrid.COLUMN_COUNT).coerceAtLeast(1.dp)
            val cellH = homeGridCellHeightDp(h.value, index == 0 && quote.isNotBlank(), gap.value).dp
            val headerH = maxOf(cellH * 2, h * 0.20f)
            val scale = (w.value / 390f).coerceAtLeast(0.1f)
            Box(Modifier.fillMaxSize()) {
                previewWallpaperBitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
                Column(Modifier.align(Alignment.TopStart).fillMaxWidth().height(headerH).padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text(localizedUiText("23:57"), color = Cream, fontSize = (34f * scale).coerceAtLeast(6f).sp, maxLines = 1, lineHeight = (38f * scale).coerceAtLeast(7f).sp)
                    Text(localizedUiText("Sábado, 26 de diciembre"), color = Cream.copy(alpha = 0.92f), fontSize = (13f * scale).coerceAtLeast(4f).sp, maxLines = 1, overflow = TextOverflow.Clip)
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.fillMaxWidth().height((30f * scale).coerceAtLeast(7f).dp).clip(RoundedCornerShape(20.dp)).background(Color(0x77211A16)), contentAlignment = Alignment.CenterStart) {
                        Text(localizedUiText("21°   Despejado · Buenos Aires"), color = Cream, fontSize = (10f * scale).coerceAtLeast(4f).sp, maxLines = 1, modifier = Modifier.padding(horizontal = 7.dp))
                    }
                }
                placements.forEach { placement ->
                    val row = placement.firstCell / HomeGrid.COLUMN_COUNT
                    val col = placement.firstCell % HomeGrid.COLUMN_COUNT
                    val widgetW = cellW * placement.columnSpan + gap * (placement.columnSpan - 1)
                    val widgetH = widgetSpanHeightDp(placement.rows, cellH.value, gap.value).dp
                    val label = runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(placement.id)?.loadLabel(context.packageManager)?.toString() }.getOrNull().orEmpty()
                    Box(Modifier.offset(x = (cellW + gap) * col, y = cellH * row + gap * (row - 1)).width(widgetW).height(widgetH)
                        .clip(RoundedCornerShape(8.dp)).background(Color(0x995E594F)).border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Text(localizedUiText(label.ifBlank { "▦" }), color = Color.White.copy(alpha = 0.86f), fontSize = (9f * scale).coerceAtLeast(3f).sp, maxLines = 2, textAlign = TextAlign.Center)
                    }
                }
                appCells.filter { it / HomeGrid.COLUMN_COUNT >= HomeGrid.HEADER_ROWS }.forEach { cell ->
                    val row = cell / HomeGrid.COLUMN_COUNT
                    val col = cell % HomeGrid.COLUMN_COUNT
                    val token = pageSlots.getOrNull(cell) ?: "-"
                    if (token != "-") {
                        val folderName = token.removePrefix("folder:").takeIf { token.startsWith("folder:") }
                        val app = if (folderName == null) apps.firstOrNull { it.pkg == token } else null
                        val folderApps = folderName?.let { name -> folders.firstOrNull { it.first == name }?.second.orEmpty().mapNotNull { pkg -> apps.firstOrNull { it.pkg == pkg } }.take(4) }.orEmpty()
                        Column(Modifier.offset(x = (cellW + gap) * col, y = cellH * row + gap * (row - 1)).width(cellW).height(cellH).padding(1.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            when {
                                app != null -> {
                                    Image(app.icon, contentDescription = app.label, modifier = Modifier.size((cellH.value * 0.44f).coerceIn(4f, 34f).dp), contentScale = ContentScale.Fit)
                                    Text(localizedUiText(app.label), color = Cream, fontSize = (8f * scale).coerceAtLeast(3f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                folderApps.isNotEmpty() -> Row(Modifier.clip(RoundedCornerShape(5.dp)).background(Cream.copy(alpha = 0.16f)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                    folderApps.forEach { item -> Image(item.icon, contentDescription = null, modifier = Modifier.size((cellH.value * 0.19f).coerceIn(3f, 12f).dp), contentScale = ContentScale.Fit) }
                                }
                            }
                        }
                    }
                }
                if (index == 0 && quote.isNotBlank()) {
                    val quoteRows = HomeGrid.QUOTE_ROWS
                    val quoteY = cellH * (HomeGrid.ROW_COUNT - quoteRows) + gap * (HomeGrid.ROW_COUNT - quoteRows - 1)
                    Box(Modifier.offset(y = quoteY).fillMaxWidth().height(cellH * quoteRows).padding(horizontal = 3.dp, vertical = 1.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Color(0xAA30251F)), contentAlignment = Alignment.Center) {
                        Text(localizedUiText(quote), color = Color.White, fontSize = (10f * scale).coerceAtLeast(3f).sp, lineHeight = (12f * scale).coerceAtLeast(4f).sp, maxLines = 4, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(4.dp))
                    }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(horizontal = 5.dp, vertical = 4.dp).fillMaxWidth().height((12f * scale).coerceAtLeast(4f).dp)
                    .clip(RoundedCornerShape(20.dp)).background(Color(0xBB28231E)), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    dockPackages.take(5).forEach { pkg ->
                        val app = apps.firstOrNull { it.pkg == pkg }
                        if (app != null) Image(app.icon, contentDescription = app.label, modifier = Modifier.size((10f * scale).coerceAtLeast(3f).dp), contentScale = ContentScale.Fit)
                    }
                }
                if (primary) Text(localizedUiText("PRINCIPAL"), color = LocalNexoAccent.current, fontSize = (7f * scale).coerceAtLeast(3f).sp, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp))
            }
        }
    }
}


@Composable
private fun HomeMiniPagePreview(
    index: Int,
    selected: Boolean,
    packages: List<String>,
    apps: List<AppItem>,
    folders: List<Pair<String, List<String>>>,
    dockPackages: List<String>,
    quote: String,
    timeText: String,
    dateText: String,
    weatherText: String,
    widgetIds: List<Int>,
    canDelete: Boolean,
    onDeletePage: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val outline = if (selected) LocalNexoAccent.current else Color.White.copy(alpha = 0.17f)
    val context = LocalContext.current
    val widgetPreviews = remember(widgetIds) {
        widgetIds.mapNotNull { id ->
            val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id) ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(context.packageManager).toString() }
                .getOrDefault(info.provider.className.substringAfterLast('.'))
            val preview = if (android.os.Build.VERSION.SDK_INT >= 28) runCatching {
                info.loadPreviewImage(context, context.resources.displayMetrics.densityDpi)
                    ?.let { drawable ->
                        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 480
                        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 180
                        val bitmap = android.graphics.Bitmap.createBitmap(width.coerceAtMost(720), height.coerceAtMost(360), android.graphics.Bitmap.Config.ARGB_8888)
                        android.graphics.Canvas(bitmap).also { canvas ->
                            drawable.setBounds(0, 0, canvas.width, canvas.height)
                            drawable.draw(canvas)
                        }
                        bitmap.asImageBitmap()
                    }
            }.getOrNull() else null
            label to preview
        }
    }
    Box(modifier.testTag("page-preview-$index")) {
        Surface(
            color = Color(0xFF292722), shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, outline),
            modifier = Modifier.fillMaxSize().semantics {
                contentDescription = localizeUiText("Página ${index + 1}${if (selected) ", seleccionada" else ""} · ${packages.count { it.isNotBlank() && it != "-" }} apps · ${widgetIds.size} widgets", context)
            }
        ) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF39352F), Color(0xFF201F1D))))
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Text(localizedUiText("Pantalla ${index + 1}"), color = Cream, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(localizedUiText("$timeText   ·   $dateText"), color = Cream.copy(alpha = 0.7f), fontSize = 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(5.dp))
            Surface(color = Color.White.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(27.dp).clickable(onClick = onClick)) {
                Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                    Text(localizedUiText(weatherText), color = Cream, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(7.dp))
            widgetPreviews.forEachIndexed { widgetIndex, (label, preview) ->
                Surface(
                    color = Color.White.copy(alpha = 0.10f), shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.fillMaxWidth().height(34.dp).testTag("page-preview-$index-widget-$widgetIndex").clickable(onClick = onClick)
                ) {
                    if (preview != null) {
                        Image(preview, contentDescription = label, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Row(Modifier.fillMaxSize().padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(localizedUiText("▦"), color = Cream, fontSize = 11.sp)
                            Text(localizedUiText(label), color = Cream, fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
            }
            Column(Modifier.weight(1f).fillMaxWidth().clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(if (index == 0) 3 else 5) { row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(4) { column ->
                            val slot = 8 + row * 4 + column
                            val token = packages.getOrNull(slot)?.takeIf { it != "-" }
                            val folderName = token?.removePrefix("folder:")?.takeIf { token.startsWith("folder:") }
                            val folderApps = folderName?.let { key -> folders.find { it.first == key }?.second.orEmpty() }.orEmpty()
                            val app = token?.takeUnless { it.startsWith("folder:") }?.let { pkg -> apps.find { it.pkg == pkg } }
                            Column(
                                Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                when {
                                    app != null -> Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                        Image(
                                            app.icon, app.label,
                                            Modifier.size(23.dp).clip(RoundedCornerShape(7.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Box(
                                            Modifier.align(Alignment.TopEnd).size(24.dp)
                                                .testTag("remove-home-app-page-$index-${app.pkg}")
                                                .semantics { contentDescription = localizeUiText("Quitar ${app.label} de la página ${index + 1}", context) }
                                                .clickable { onRemoveApp(app.pkg) },
                                            contentAlignment = Alignment.TopEnd
                                        ) {
                                            Surface(color = Color(0xFFB3261E), shape = RoundedCornerShape(50), modifier = Modifier.size(15.dp)) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(localizedUiText("−"), color = Color.White, fontSize = 11.sp, lineHeight = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                    folderName != null -> {
                                        Column(Modifier.size(23.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                                            (0 until 3).forEach { rowIndex ->
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                    (0 until 3).forEach { columnIndex ->
                                                        val folderPackage = folderApps.getOrNull(rowIndex * 3 + columnIndex)
                                                        val folderApp = folderPackage?.let { pkg -> apps.find { it.pkg == pkg } }
                                                        if (folderApp != null) Image(folderApp.icon, null,
                                                            Modifier.size(6.dp).clip(RoundedCornerShape(1.5.dp)), contentScale = ContentScale.Crop)
                                                        else Spacer(Modifier.size(6.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    else -> Spacer(Modifier.size(23.dp))
                                }
                                if (app != null) Text(localizedUiText(app.label), color = Color.White, fontSize = 5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            if (index == 0 && quote.isNotBlank()) {
                Surface(color = Color.White.copy(alpha = 0.10f), shape = RoundedCornerShape(9.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(localizedUiText(quote), color = Cream, fontSize = 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(76.dp).height(20.dp).clickable(onClick = onClick)) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(localizedUiText("⌕"), color = Cream.copy(alpha = 0.9f), fontSize = 10.sp)
                        Spacer(Modifier.width(3.dp))
                        Text(localizedUiText("Buscar"), color = Cream.copy(alpha = 0.9f), fontSize = 7.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(4) { i ->
                    val app = dockPackages.getOrNull(i)?.let { pkg -> apps.find { it.pkg == pkg } }
                    if (app != null) Image(app.icon, app.label, Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                    else Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.12f)))
                }
            }
        }
        }
        if (canDelete) {
            IconButton(
                onClick = onDeletePage,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).zIndex(2f)
                    .testTag("delete-home-page-$index")
                    .semantics { contentDescription = localizeUiText("Borrar página ${index + 1}", context) }
            ) {
                Surface(color = Color(0xFFB3261E), shape = RoundedCornerShape(50), modifier = Modifier.size(28.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text(localizedUiText("×"), color = Color.White, fontSize = 18.sp, lineHeight = 18.sp) }
                }
            }
        }
    }
}

@Composable
private fun HomeEditActionCard(
    glyph: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    compact: Boolean = false,
    primary: Boolean = false,
    testTag: String? = null
) {
    Surface(
        color = if (primary) Color(0xFF3A3022) else Color(0xFF26231F),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (primary) 1.5.dp else 1.dp,
            if (primary) LocalNexoAccent.current.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.12f)
        ),
        shadowElevation = if (primary) 5.dp else 2.dp,
        modifier = modifier.height(if (compact) 74.dp else 84.dp)
            .then(if (testTag == null) Modifier else Modifier.testTag(testTag)).clickable(onClick = onClick)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp))
                .background(LocalNexoAccent.current.copy(alpha = if (primary) 0.22f else 0.12f)), contentAlignment = Alignment.Center) {
                Text(localizedUiText(glyph), color = LocalNexoAccent.current, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(localizedUiText(title), color = nexoTemaColor(LocalNexoThemeTokens.current.drawerText), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                Text(localizedUiText(subtitle), color = Cream.copy(alpha = 0.70f), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 2, softWrap = true)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun HomePageIndicator(
    page: Int,
    selected: Boolean,
    onDrop: (String) -> Unit,
    onBoundsChanged: (Int, ComposeRect) -> Unit
) {
    val context = LocalContext.current
    val target = remember(page, onDrop) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount == 0) return false
                val payload = clip.getItemAt(0).text?.toString() ?: return false
                LauncherBitmapAudit.lastDrop = "pageIndicator:$page payload:$payload"
                onDrop(payload)
                return true
            }
        }
    }
    Box(Modifier.size(40.dp)
        .onGloballyPositioned { coordinates -> onBoundsChanged(page, coordinates.boundsInRoot()) }
        .testTag(if (selected) "home-page-indicator-selected-$page" else "home-page-indicator-$page")
        .dragAndDropTarget(
            shouldStartDragAndDrop = { event -> event.toAndroidDragEvent().clipDescription
                ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true }, target = target
        ), contentAlignment = Alignment.Center) {
        Spacer(Modifier.fillMaxSize())
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DockCell(
    modifier: Modifier, app: AppItem?, index: Int, editing: Boolean, iconSize: Dp, showLabel: Boolean = true,
    onBoundsChanged: (Int, ComposeRect) -> Unit,
    onRemove: () -> Unit, onDrop: (String) -> Boolean, onDragHover: (Boolean) -> Unit
) {
    val target = remember(index, onDrop) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { onDragHover(true) }
            override fun onExited(event: DragAndDropEvent) { onDragHover(false) }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                onDragHover(false)
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount == 0) return false
                val pkg = clip.getItemAt(0).text?.toString() ?: return false
                LauncherBitmapAudit.lastDrop = "dockCell:$index pkg:$pkg"
                return onDrop(pkg)
            }
        }
    }
    Box(modifier.onGloballyPositioned { coordinates -> onBoundsChanged(index, coordinates.boundsInRoot()) }.testTag("dock-cell-$index").dragAndDropTarget(
        shouldStartDragAndDrop = { event -> event.toAndroidDragEvent().clipDescription
            ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true }, target = target
    ), contentAlignment = Alignment.Center) {
        if (app != null) AppIcon(app, iconSize, Cream, showLabel = showLabel,
            labelFontSize = 10.sp, labelTopGap = 3.dp, expandLabelToConstraints = true,
            dragPayload = "dock:${app.pkg}", testTag = "dock-app-${app.pkg}")
        if (editing && app != null) Surface(color = Color(0xFFE5E8EF), shape = RoundedCornerShape(50),
            modifier = Modifier.align(Alignment.TopEnd).size(20.dp).clickable { onRemove() }) {
            Box(contentAlignment = Alignment.Center) { Text(localizedUiText("×"), color = Color(0xFF343943), fontSize = 15.sp, lineHeight = 15.sp) }
        }
    }
}

@Composable
private fun AppContextMenu(
    app: AppItem, anchor: ComposeRect, locked: Boolean,
    onDismiss: () -> Unit, onToggleLock: () -> Unit, onSelect: () -> Unit,
    onRemoveFromHome: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Transparent).clickable { onDismiss() }) {
            Box(
                Modifier.align(Alignment.TopStart).offset(12.dp, 12.dp).size(36.dp)
                    .clip(RoundedCornerShape(50)).background(Color(0xFF8A8A8E))
                    .testTag("app-context-menu-close").clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) { Text(localizedUiText("×"), color = Color.White, fontSize = 20.sp, lineHeight = 20.sp) }
            val cardWidth = 268.dp
            val left = with(density) { anchor.left.toDp() }
                .coerceIn(12.dp, (config.screenWidthDp.dp - cardWidth - 12.dp).coerceAtLeast(12.dp))
            val anchorTop = with(density) { anchor.top.toDp() }
            val anchorBottom = with(density) { anchor.bottom.toDp() }
            val top = if (anchorTop > config.screenHeightDp.dp / 2) (anchorTop - 340.dp).coerceAtLeast(56.dp)
                else anchorBottom.coerceAtLeast(60.dp)
            val availableHeight = (config.screenHeightDp.dp - top - 24.dp).coerceAtLeast(180.dp)
            Surface(
                color = Color(0xD91F2126), shape = RoundedCornerShape(24.dp), shadowElevation = 12.dp,
                modifier = Modifier.align(Alignment.TopStart).offset(left, top).width(cardWidth)
                    .heightIn(max = availableHeight)
                    .testTag("app-context-menu-${app.pkg}").clickable(enabled = false) { }
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    AppContextMenuRow(
                        icon = localizedUiText("ⓘ"), title = localizedUiText("Información de ${app.label}"),
                        testTag = "app-context-menu-info",
                        onClick = {
                            onDismiss()
                            runCatching {
                                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.pkg, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        }
                    )
                    AppContextMenuRow(
                        icon = localizedUiText("🔒"), title = localizedUiText("Bloquear con huella"),
                        subtitle = localizedUiText(if (locked) "Activado, pide huella o PIN" else "Pide huella o PIN al abrir"),
                        testTag = "app-context-menu-lock", onClick = { onToggleLock(); onDismiss() }
                    )
                    AppContextMenuRow(icon = localizedUiText("✓"), title = localizedUiText("Seleccionar"),
                        testTag = "app-context-menu-select", onClick = onSelect)
                    if (onRemoveFromHome != null) {
                        AppContextMenuRow(icon = localizedUiText("⊖"), title = localizedUiText("Quitar de inicio"),
                            testTag = "app-context-menu-remove-home",
                            onClick = { onRemoveFromHome(); onDismiss() })
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Color.White.copy(alpha = 0.18f)).testTag("app-context-menu-uninstall-divider"))
                    AppContextMenuRow(
                        icon = localizedUiText("🗑"), title = localizedUiText("Desinstalar"),
                        titleColor = Color(0xFFFF6B6B), testTag = "app-context-menu-uninstall",
                        onClick = {
                            onDismiss()
                            if (app.pkg != ctx.packageName) {
                                val uninstallIntent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.pkg, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { ctx.startActivity(uninstallIntent) }
                                    .onFailure { error ->
                                        android.util.Log.e("NEXO_UNINSTALL", "ACTION_DELETE rejected for ${app.pkg}", error)
                                        Toast.makeText(ctx, localizedUiText("No se pudo abrir la confirmación de desinstalación", ctx), Toast.LENGTH_LONG).show()
                                    }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppContextMenuRow(
    icon: String, title: String, subtitle: String? = null,
    titleColor: Color = Color.White, testTag: String, onClick: () -> Unit
) {
    Column(Modifier.fillMaxWidth().testTag(testTag).clickable { onClick() }.padding(horizontal = 18.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(icon, color = Color.White, fontSize = 16.sp, modifier = Modifier.width(28.dp))
            Text(title, color = titleColor, fontSize = 16.sp)
        }
        if (!subtitle.isNullOrBlank()) Text(subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp,
            modifier = Modifier.padding(start = 28.dp))
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun HomeAppCell(
    app: AppItem?,
    folderName: String? = null,
    folderApps: List<AppItem> = emptyList(),
    onFolderClick: () -> Unit = {},
    index: Int,
    editingHome: Boolean,
    cellHeight: Dp,
    iconSizing: HomeIconSizing,
    onLongPress: () -> Unit,
    onEmptyCellClick: () -> Unit = {},
    onEmptyCellDoubleTap: () -> Unit = {},
    onAppContextMenu: (AppItem, ComposeRect) -> Unit = { _, _ -> },
    onAppClick: () -> Unit = {},
    cellBounds: Map<Int, ComposeRect>,
    dockCellBounds: Map<Int, ComposeRect>,
    pageIndicatorBounds: Map<Int, ComposeRect>,
    editPageThumbnailBounds: Map<Int, ComposeRect> = emptyMap(),
    onCellBoundsChanged: (Int, ComposeRect) -> Unit,
    onDockDrop: (String, Int) -> Unit,
    onPageDrop: (String, Int) -> Unit,
    onRemove: (String) -> Unit,
    onDragPreview: (AppItem?, ComposeOffset?) -> Unit = { _, _ -> },
    onDragActiveChange: (Boolean) -> Unit = {},
    onFolderDragPreview: (String, List<AppItem>, ComposeOffset?) -> Unit = { _, _, _ -> },
    isDragged: Boolean = false,
    trashBounds: ComposeRect? = null,
    onTrashDrop: (String) -> Unit = {},
    onDrop: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dropTarget = remember(editingHome, index, onDrop) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val clip = event.toAndroidDragEvent().clipData ?: return false
                if (clip.itemCount == 0) return false

                val pkg = clip.getItemAt(0).text?.toString() ?: return false
                val dragEvent = event.toAndroidDragEvent()
                LauncherBitmapAudit.lastDrop = "cell:$index pkg:$pkg editing:$editingHome x:${dragEvent.x} y:${dragEvent.y}"
                onDrop(pkg, index)
                return true
            }
        }
    }

    val gestureHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val dragPayload = app?.let { "home:${it.pkg}" } ?: folderName?.let { "folder:$it" }
    val latestTrashBounds by rememberUpdatedState(trashBounds)
    val latestOnTrashDrop by rememberUpdatedState(onTrashDrop)
    var layoutCoordinates by remember(index) { mutableStateOf<LayoutCoordinates?>(null) }
    Box(
        modifier.then(Modifier
            .fillMaxWidth()
            .height(cellHeight)
            .onGloballyPositioned { coordinates ->
                layoutCoordinates = coordinates
                onCellBoundsChanged(index, coordinates.boundsInRoot())
            }
            .then(if (dragPayload != null) Modifier.pointerInput(index, dragPayload) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var dragStarted = false
                    var released = false
                    var finalChange = down
                    val gestureResult = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (finalChange.pressed) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            finalChange = event.changes.firstOrNull { it.id == down.id } ?: break
                            val elapsed = finalChange.uptimeMillis - down.uptimeMillis
                            val delta = finalChange.position - down.position
                            moved = moved || delta.getDistance() > viewConfiguration.touchSlop
                            if (moved && elapsed >= 500L) return@withTimeoutOrNull true
                            if (!finalChange.pressed) {
                                released = true
                                return@withTimeoutOrNull false
                            }
                        }
                        false
                    }
                    if (gestureResult == true && moved && finalChange.pressed) {
                        dragStarted = true
                        gestureHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onLongPress()
                        var rootPosition = layoutCoordinates?.localToRoot(finalChange.position) ?: finalChange.position
                        onDragActiveChange(true)
                        if (app != null) onDragPreview(app, rootPosition)
                        else if (folderName != null) onFolderDragPreview(folderName, folderApps, rootPosition)
                        try {
                            drag(down.id) { change ->
                                change.consume()
                                rootPosition = layoutCoordinates?.localToRoot(change.position) ?: change.position
                                if (app != null) onDragPreview(app, rootPosition)
                                else if (folderName != null) onFolderDragPreview(folderName, folderApps, rootPosition)
                            }
                        } finally {
                            onDragActiveChange(false)
                            if (app != null) onDragPreview(null, null)
                            else if (folderName != null) onFolderDragPreview(folderName, emptyList(), null)
                        }
                        val homeDestination = cellBounds.entries.firstOrNull { entry -> entry.value.contains(rootPosition) }?.key
                        val dockDestination = dockCellBounds.entries.firstOrNull { entry -> entry.value.contains(rootPosition) }?.key
                        val pageDestination = editPageThumbnailBounds.entries.firstOrNull { entry -> entry.value.contains(rootPosition) }?.key
                            ?: pageIndicatorBounds.entries.firstOrNull { entry -> entry.value.contains(rootPosition) }?.key
                        if (latestTrashBounds?.contains(rootPosition) == true) latestOnTrashDrop(dragPayload)
                        else if (pageDestination != null) onPageDrop(dragPayload, pageDestination)
                        else if (dockDestination != null && app != null) onDockDrop(dragPayload, dockDestination)
                        else if (homeDestination != null) onDrop(dragPayload, homeDestination)
                    } else if (gestureResult == null && !moved && finalChange.pressed && app != null) {
                        // Match the platform long-press timeout: a stationary hold opens the app menu, never edit mode.
                        layoutCoordinates?.boundsInRoot()?.let { onAppContextMenu(app, it) }
                        while (currentEvent.changes.any { it.id == down.id && it.pressed }) awaitPointerEvent(PointerEventPass.Initial)
                    } else if (!dragStarted && released && !finalChange.pressed) {
                        val elapsed = finalChange.uptimeMillis - down.uptimeMillis
                        val distance = (finalChange.position - down.position).getDistance()
                        if (!moved && distance <= viewConfiguration.touchSlop && elapsed <= 500L && !finalChange.isConsumed) {
                            if (app != null) onAppClick() else if (folderName != null) {
                                gestureHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                onFolderClick()
                            }
                        }
                    }
                }
            } else if (app == null && folderName == null) Modifier
                .pointerInput(index, onEmptyCellClick, onEmptyCellDoubleTap, onLongPress) {
                    detectTapGestures(onTap = { onEmptyCellClick() }, onLongPress = { onLongPress() }, onDoubleTap = { onEmptyCellDoubleTap() })
                }
                else Modifier)
            .testTag("home-cell-$index")
            .clipToBounds()
            .dragAndDropTarget(
                shouldStartDragAndDrop = { event ->
                    event.toAndroidDragEvent().clipDescription
                        ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
                },
                target = dropTarget
            )),
        contentAlignment = Alignment.Center
    ) {
        if (app != null) {
            AppIcon(
                app, iconSizing.iconSizeDp.dp, Color.White,
                showLabel = iconSizing.showLabel,
                labelFontSize = iconSizing.labelFontSizeSp.sp,
                labelTopGap = iconSizing.labelTopGapDp.dp,
                testTag = "home-page-app",
                longPressEnabled = false,
                expandLabelToConstraints = true,
                modifier = Modifier.graphicsLayer { alpha = if (isDragged) 0.28f else 1f }
            )
        } else if (folderName != null) {
            FolderIcon(
                folderName, folderApps, iconSizing.iconSizeDp.dp, onFolderClick,
                showLabel = iconSizing.showLabel,
                labelFontSize = iconSizing.labelFontSizeSp.sp,
                labelTopGap = iconSizing.labelTopGapDp.dp,
                interactive = false,
                expandLabelToCell = true,
                modifier = Modifier.graphicsLayer { alpha = if (isDragged) 0.28f else 1f }
            )
        }
    }
}

private val SOCIAL_PACKAGES = setOf(
    "com.whatsapp",
    "com.whatsapp.w4b",
    "com.instagram.android",
    "com.facebook.katana",
    "com.facebook.orca",
    "com.zhiliaoapp.musically",
    "com.ss.android.ugc.trill",
    "com.pinterest",
    "org.telegram.messenger",
    "com.twitter.android",
    "com.instagram.barcelona",
    "com.facebook.lite",
    "com.discord",
    "com.linkedin.android",
    "com.reddit.frontpage",
)

private fun AppItem.matchesAny(vararg terms: String): Boolean {
    val text = (label + " " + pkg).lowercase(Locale.ROOT)
    return terms.any { term -> text.contains(term) }
}

internal fun appCategory(app: AppItem): String {
    val info = app.category

    return when {
        app.pkg in SOCIAL_PACKAGES ||
            info == android.content.pm.ApplicationInfo.CATEGORY_SOCIAL ->
            "Redes Sociales"

        app.pkg == "com.spotify.music" ||
            app.pkg == "com.snapchat.android" ||
            info == android.content.pm.ApplicationInfo.CATEGORY_AUDIO ||
            info == android.content.pm.ApplicationInfo.CATEGORY_VIDEO ||
            info == android.content.pm.ApplicationInfo.CATEGORY_IMAGE ||
            app.matchesAny(
                "spotify", "snapchat", "music", "música", "podcast",
                "radio", "netflix", "youtube", "video", "vídeo",
                "camera", "cámara", "gallery", "galería", "photos",
                "fotos", "editor", "capcut"
            ) ->
            "Multimedia"

        info == android.content.pm.ApplicationInfo.CATEGORY_GAME ||
            app.matchesAny(
                "game", "juego", "pubg", "supercell", "garena",
                "activision", "roblox", "moonton", "netmarble",
                "clash", "minecraft"
            ) ->
            "Juegos"

        app.pkg == "com.android.chrome" ||
            app.pkg.startsWith("com.google.android.") ||
            app.pkg.startsWith("com.google.") ||
            app.matchesAny("google chrome", "gmail", "google drive") ->
            "Google"

        info == android.content.pm.ApplicationInfo.CATEGORY_MAPS ||
            app.matchesAny(
                "maps", "mapas", "navigation", "navegación",
                "uber", "cabify", "booking", "airbnb", "despegar"
            ) ->
            "Mapas y viajes"

        app.matchesAny(
            "mercadopago", "mercado pago", "banco", "bank",
            "wallet", "billetera", "paypal", "prex", "uala",
            "brubank", "finanzas"
        ) ->
            "Finanzas"

        app.matchesAny(
            "shopping", "shop", "compras", "store", "tienda",
            "mercadolibre", "mercado libre", "amazon",
            "aliexpress", "temu", "shein", "pedidosya", "rappi"
        ) ->
            "Compras"

        info == android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY ||
            app.matchesAny(
                "calendar", "calendario", "docs", "document",
                "office", "notas", "notes", "task", "tarea",
                "todo", "drive", "mail", "email"
            ) ->
            "Productividad"

        app.matchesAny(
            "whatsapp", "telegram", "messenger", "messages",
            "mensajes", "phone", "teléfono", "dialer",
            "llamadas", "contactos", "contacts"
        ) ->
            "Comunicación"

        info == android.content.pm.ApplicationInfo.CATEGORY_NEWS ||
            app.matchesAny(
                "news", "noticias", "diario", "reader",
                "lectura", "kindle", "book", "libro"
            ) ->
            "Noticias y lectura"

        app.pkg.startsWith("com.android.") ||
            app.pkg.startsWith("com.miui.") ||
            app.matchesAny(
                "settings", "ajustes", "calculator", "calculadora",
                "clock", "reloj", "security", "seguridad",
                "file manager", "archivos", "tools", "herramientas"
            ) ->
            "Herramientas"

        else ->
            "Otras"
    }
}

private val DRAWER_CATEGORY_ORDER = listOf(
    "Redes Sociales", "Multimedia", "Juegos", "Google", "Mapas y viajes", "Finanzas",
    "Compras", "Comida", "Productividad", "Comunicación", "Noticias y lectura",
    "Herramientas", "Otras"
)

/** New installs are classified locally and cached once per package. */
internal fun automaticDrawerCategory(app: AppItem): String = nexoOfflineCategory(app)


/** Assign each installed package to exactly one category; unknown saved categories remain visible. */
internal fun buildDrawerCategories(
    apps: List<AppItem>,
    playCategories: Map<String, String>,
    manualCategories: Map<String, String>,
    customCategories: Set<String> = emptySet()
): List<Pair<String, List<AppItem>>> {
    val grouped = linkedMapOf<String, MutableList<AppItem>>()
    apps.distinctBy { it.pkg }.forEach { app ->
        grouped.getOrPut(drawerCategoryForApp(app, manualCategories, playCategories)) { mutableListOf() }
            .add(app)
    }
    customCategories.forEach { grouped.putIfAbsent(it, mutableListOf()) }
    val orderedNames = DRAWER_CATEGORY_ORDER.filter { it in grouped } +
        grouped.keys.filterNot { it in DRAWER_CATEGORY_ORDER }.sortedBy { it.lowercase(Locale.ROOT) }
    return orderedNames.map { name ->
        name to grouped.getValue(name).sortedBy { it.label.lowercase(Locale.ROOT) }
    }
}

@Composable
private fun DrawerCategoryTitle(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(top = 12.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tokens = LocalNexoThemeTokens.current
        Surface(
            shape = RoundedCornerShape(50),
            color = nexoTemaColor(tokens.card),
            border = androidx.compose.foundation.BorderStroke(1.dp, nexoTemaColor(tokens.divider))
        ) {
            Text(
                localizedUiText(title), color = nexoTemaColor(tokens.drawerText), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(nexoTemaColor(tokens.drawerText).copy(alpha = 0.28f), nexoTemaColor(tokens.drawerText).copy(alpha = 0.04f)))))
    }
}
@Composable
private fun AppWithCategoryMenu(
    app: AppItem,
    category: String,
    close: () -> Unit,
    categories: List<String> = DRAWER_CATEGORY_ORDER,
    onCategoryChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(app, 56.dp, Color.White, onLaunch = close)

        Box {
            TextButton(
                onClick = { expanded = true },
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(localizedUiText("Mover"))
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                categories.forEach { name ->
                    DropdownMenuItem(
                        text = { Text(localizedUiText(if (name == category) "✓ $name" else name)) },
                        onClick = {
                            onCategoryChange(name)
                            expanded = false
                        }
                    )
                }
            }
        }
    }

}
// Use a dedicated full-screen catalog so provider previews remain readable on phone-sized displays.
@Composable
private fun WidgetPickerScreen(
    providers: List<AppWidgetProviderInfo>,
    onDismiss: () -> Unit,
    onSelect: (AppWidgetProviderInfo, Int, Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    var expandedProvider by remember { mutableStateOf<String?>(null) }
    val selectedSize = remember { mutableStateMapOf<String, Int>() }
    val context = LocalContext.current
    val packageLabels = remember(providers) {
        providers.map { it.provider.packageName }.distinct().sortedBy { packageName ->
            runCatching {
                context.packageManager.getApplicationLabel(
                    context.packageManager.getApplicationInfo(packageName, 0)
                ).toString()
            }.getOrDefault(packageName).lowercase(Locale.ROOT)
        }
    }
    val visibleProviders = remember(providers, query, selectedPackage) {
        providers.filter { provider ->
            val appLabel = runCatching {
                context.packageManager.getApplicationLabel(
                    context.packageManager.getApplicationInfo(provider.provider.packageName, 0)
                ).toString()
            }.getOrDefault(provider.provider.packageName)
            val widgetLabel = runCatching { provider.loadLabel(context.packageManager).toString() }
                .getOrDefault(provider.provider.className.substringAfterLast('.'))
            (selectedPackage == null || selectedPackage == provider.provider.packageName) &&
                (query.isBlank() || appLabel.contains(query, true) || widgetLabel.contains(query, true) ||
                    provider.provider.packageName.contains(query, true))
        }.sortedWith(compareBy<AppWidgetProviderInfo> { it.provider.packageName.lowercase(Locale.ROOT) }
            .thenBy { runCatching { it.loadLabel(context.packageManager).toString() }.getOrDefault("").lowercase(Locale.ROOT) })
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            Modifier.fillMaxSize().testTag("widget-picker-screen"),
            color = nexoTemaColor(LocalNexoThemeTokens.current.settings),
            contentColor = Cream
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(localizedUiText("NEXO  /  INICIO"), color = LocalNexoAccent.current, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(localizedUiText("Widgets"), color = Cream, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Surface(
                        Modifier.size(44.dp).testTag("widget-picker-close").clickable(onClick = onDismiss),
                        color = Color(0xFF29231C), shape = RoundedCornerShape(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) { Text(localizedUiText("×"), color = Cream, fontSize = 25.sp, lineHeight = 26.sp) }
                    }
                }
                Text(
                    localizedUiText("Elegí algo útil y dale tu lugar en la pantalla."),
                    color = Cream.copy(alpha = 0.66f), fontSize = 13.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                )
                Surface(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(50.dp)
                        .testTag("widget-picker-search-surface"),
                    color = Color(0xFF292622), shape = RoundedCornerShape(25.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(localizedUiText("⌕"), color = LocalNexoAccent.current, fontSize = 23.sp)
                        Spacer(Modifier.width(10.dp))
                        BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Cream),
                            cursorBrush = SolidColor(LocalNexoAccent.current),
                            modifier = Modifier.weight(1f).testTag("widget-picker-search"),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text(localizedUiText("Buscar app o widget"), color = Cream.copy(alpha = 0.58f), fontSize = 14.sp)
                                    inner()
                                }
                            }
                        )
                        if (query.isNotEmpty()) Text(localizedUiText("×"), color = Cream.copy(alpha = 0.72f), fontSize = 20.sp,
                            modifier = Modifier.testTag("widget-picker-clear-search").clickable { query = "" })
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedPackage == null,
                        onClick = { selectedPackage = null },
                        label = { Text(localizedUiText("Todo")) },
                        modifier = Modifier.testTag("widget-app-filter-all"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF604B2F), selectedLabelColor = Cream,
                            labelColor = Cream.copy(alpha = 0.76f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true, selected = selectedPackage == null,
                            borderColor = Color.White.copy(alpha = 0.10f), selectedBorderColor = LocalNexoAccent.current.copy(alpha = 0.6f)
                        )
                    )
                    packageLabels.forEach { packageName ->
                        val label = runCatching {
                            context.packageManager.getApplicationLabel(
                                context.packageManager.getApplicationInfo(packageName, 0)
                            ).toString()
                        }.getOrDefault(packageName.substringAfterLast('.'))
                        FilterChip(
                            selected = selectedPackage == packageName,
                            onClick = { selectedPackage = if (selectedPackage == packageName) null else packageName },
                            label = { Text(localizedUiText(label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("widget-app-filter-${packageName.replace('.', '-')}")
                                .widthIn(max = 148.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF604B2F), selectedLabelColor = Cream,
                                labelColor = Cream.copy(alpha = 0.76f)
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = selectedPackage == packageName,
                                borderColor = Color.White.copy(alpha = 0.10f), selectedBorderColor = LocalNexoAccent.current.copy(alpha = 0.6f)
                            )
                        )
                    }
                }
                if (visibleProviders.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(localizedUiText("No encontramos ese widget"), color = Cream, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(localizedUiText("Probá con el nombre de la app."), color = Cream.copy(alpha = 0.62f), fontSize = 13.sp,
                                modifier = Modifier.padding(top = 5.dp))
                        }
                    }
                } else {
                    val grouped = visibleProviders.groupBy { it.provider.packageName }
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f).testTag("widget-picker-list"),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        grouped.forEach { (packageName, appProviders) ->
                            item(key = "widget-group-$packageName") {
                                val appLabel = runCatching {
                                    context.packageManager.getApplicationLabel(
                                        context.packageManager.getApplicationInfo(packageName, 0)
                                    ).toString()
                                }.getOrDefault(packageName.substringAfterLast('.'))
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 3.dp, top = 5.dp, bottom = 1.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(localizedUiText(appLabel.uppercase(Locale.ROOT)), color = LocalNexoAccent.current,
                                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f).testTag("widget-app-group-${packageName.replace('.', '-')}")
                                    )
                                    Text(localizedUiText("${appProviders.size} ${if (appProviders.size == 1) "opción" else "opciones"}"),
                                        color = Cream.copy(alpha = 0.50f), fontSize = 11.sp)
                                }
                            }
                            items(appProviders, key = { "widget-${it.provider.flattenToString()}" }) { provider ->
                                val key = provider.provider.flattenToString()
                                WidgetProviderPreviewCard(
                                    provider = provider,
                                    expanded = expandedProvider == key,
                                    selectedSize = selectedSize[key] ?: 0,
                                    onExpand = { expandedProvider = if (expandedProvider == key) null else key },
                                    onSize = { selectedSize[key] = it },
                                    onAdd = { columns, height -> onSelect(provider, columns, height) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetProviderPreviewCard(
    provider: AppWidgetProviderInfo,
    expanded: Boolean,
    selectedSize: Int,
    onExpand: () -> Unit,
    onSize: (Int) -> Unit,
    onAdd: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val packageName = provider.provider.packageName
    val label = remember(provider) {
        runCatching { provider.loadLabel(context.packageManager).toString() }
            .getOrDefault(provider.provider.className.substringAfterLast('.'))
    }
    val appLabel = remember(provider) {
        runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
    }
    val appIcon = remember(provider) {
        runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    var selectedSizeForCard by remember(provider) { mutableIntStateOf(selectedSize) }
    var previewExpanded by remember(provider) { mutableStateOf(false) }
    val densityDpi = context.resources.displayMetrics.densityDpi
    val preview = remember(provider, densityDpi) {
        if (android.os.Build.VERSION.SDK_INT >= 28) runCatching {
            provider.loadPreviewImage(context, densityDpi)?.let { drawable ->
                val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 480
                val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 240
                drawable.toBitmap(width.coerceAtMost(720), height.coerceAtMost(480)).asImageBitmap()
            }
        }.getOrNull() else null
    }
    val sizeChoices = remember(provider, context) {
        val cellWidth = ((context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density - 48f - 24f) / 4f).coerceAtLeast(40f)
        val minColumns = widgetColumnsForProvider(provider, cellWidth)
        val maxResizeWidth = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) provider.maxResizeWidth.coerceAtLeast(0) else 0
        val maxResizeHeight = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) provider.maxResizeHeight.coerceAtLeast(0) else 0
        val maxColumns = if (maxResizeWidth > 0) kotlin.math.ceil((maxResizeWidth + 8f) / (cellWidth + 8f)).toInt().coerceAtLeast(minColumns).coerceAtMost(4).coerceAtLeast(minColumns) else minColumns
        val minHeight = providerWidgetHeightDp(provider, 72f)
        val maxHeight = (maxResizeHeight.takeIf { it > 0 } ?: minHeight).coerceAtLeast(minHeight)
        val heights = listOf(minHeight, if (maxHeight > minHeight) ((minHeight + maxHeight) / 2) else minHeight, maxHeight).distinct().filter { widgetRowsForHeight(it,72f) in 1..HomeGrid.ROW_COUNT }
        (minColumns..maxColumns).flatMap { columns -> heights.map { height -> columns to height } }
            .filter { (_,height) -> widgetRowsForHeight(height,72f) in 1..HomeGrid.ROW_COUNT }.distinct()
    }
    Surface(
        color = Color(0xFF26231F),
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalNexoAccent.current.copy(alpha = 0.22f)),
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth().testTag("widget-provider-${provider.provider.flattenToString()}")
    ) {
        Column(Modifier.fillMaxWidth().padding(11.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    Modifier.size(38.dp), color = LocalNexoAccent.current.copy(alpha = 0.13f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (appIcon != null) Image(appIcon, appLabel, Modifier.fillMaxSize().padding(5.dp), contentScale = ContentScale.Fit)
                    else Box(contentAlignment = Alignment.Center) { Text(localizedUiText("▦"), color = LocalNexoAccent.current, fontSize = 20.sp) }
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(localizedUiText(label), color = Cream, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(localizedUiText(appLabel), color = Cream.copy(alpha = 0.62f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(localizedUiText("${provider.minWidth} × ${provider.minHeight}"), color = Cream.copy(alpha = 0.62f),
                    fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
            if (expanded) {
                Text("Tamaño", color = LocalNexoAccent.current, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    sizeChoices.forEachIndexed { index, (columns, height) ->
                        FilterChip(
                            selected = selectedSizeForCard == index,
                            onClick = { selectedSizeForCard = index; onSize(index) },
                            label = { Text("${columns} × ${widgetRowsForHeight(height, 72f)}") },
                            modifier = Modifier.testTag("widget-size-${provider.provider.flattenToString().hashCode()}-$index")
                        )
                    }
                }
                TextButton(onClick = { val size = sizeChoices.getOrNull(selectedSizeForCard) ?: sizeChoices.firstOrNull() ?: (4 to 132); onAdd(size.first, size.second) },
                    modifier = Modifier.align(Alignment.End).testTag("widget-confirm-add-${provider.provider.flattenToString().hashCode()}")) {
                    Text("Agregar con este tamaño", color = LocalNexoAccent.current)
                }
            }
            Surface(
                color = Color(0xFFF3EEE4),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = if (previewExpanded) 280.dp else 116.dp, max = if (previewExpanded) 420.dp else 190.dp)
                    .testTag(if (previewExpanded) "widget-preview-large" else "widget-preview-${provider.provider.flattenToString().hashCode()}")
            ) {
                if (preview != null) {
                    Image(preview, contentDescription = localizedUiText("Vista previa de $label"),
                        modifier = Modifier.fillMaxWidth().padding(6.dp), contentScale = ContentScale.Fit)
                } else {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        if (appIcon != null) Image(appIcon, appLabel, Modifier.size(44.dp), contentScale = ContentScale.Fit)
                        else Text(localizedUiText("▦"), color = Color(0xFF80643F), fontSize = 28.sp)
                        Text(localizedUiText(label), color = Color(0xFF332C22), fontSize = 14.sp, fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp))
                        Text(localizedUiText("La app no ofrece imagen previa"), color = Color(0xFF71695E), fontSize = 11.sp,
                            modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 3.dp, end = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(localizedUiText("Vista previa"), color = Cream.copy(alpha = 0.60f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { previewExpanded = !previewExpanded }, modifier = Modifier.testTag("widget-preview-open-${provider.provider.flattenToString().hashCode()}")) {
                    Text(if (previewExpanded) "Reducir" else "Ampliar", color = LocalNexoAccent.current)
                }
                Surface(
                    color = LocalNexoAccent.current, shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("widget-add-${provider.provider.flattenToString().hashCode()}")
                        .clickable(onClick = {
                            if (expanded) { val size = sizeChoices.getOrNull(selectedSizeForCard) ?: sizeChoices.firstOrNull() ?: (4 to 132); onAdd(size.first, size.second) }
                            else onExpand()
                        })
                ) {
                    Text(localizedUiText(if (expanded) "Agregar  +" else "Elegir tamaño"), color = Color(0xFF201A12), fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
    }

}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Drawer(
    apps: List<AppItem>,
    close: () -> Unit,
    onAppContextMenu: (AppItem, ComposeRect) -> Unit = { _, _ -> }
) {
    var q by remember { mutableStateOf("") }
    val drawerListState = rememberLazyListState()
    var showOrganizer by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var hiddenPackages by remember(ctx) { mutableStateOf(readHiddenAppPackages(ctx)) }
    val configuration = LocalConfiguration.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var recentPackages by remember(ctx) {
        mutableStateOf(decodeRecentAppPackages(
            ctx.getSharedPreferences("nexo_home", 0).getString(RECENT_APPS_PREFERENCE, null)
        ))
    }
    var cachedCategories by remember(ctx, apps) {
        val prefs = ctx.getSharedPreferences("nexo_cached_category", 0)
        val known = prefs.all.mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap().toMutableMap()
        val changed = mutableMapOf<String, String>()
        apps.distinctBy { it.pkg }.forEach { app -> if (known[app.pkg].isNullOrBlank()) {
            val category = nexoOfflineCategory(app)
            known[app.pkg] = category
            changed[app.pkg] = category
        } }
        if (changed.isNotEmpty()) prefs.edit().also { editor -> changed.forEach { (pkg, category) -> editor.putString(pkg, category) } }.apply()
        mutableStateOf(known.toMap())
    }
    var customCategories by remember(ctx) {
        mutableStateOf(readDrawerCategories(ctx))
    }
    var manualCategories by remember {
        mutableStateOf(
            readDrawerAssignments(ctx, customCategories)
        )
    }
    val imeVisible = WindowInsets.isImeVisible
    val themeTokens = LocalNexoThemeTokens.current
    val drawerText = nexoTemaColor(themeTokens.drawerText)
    LaunchedEffect(q) { drawerListState.scrollToItem(0) }

    val visibleApps = remember(apps, hiddenPackages) { apps.filterNot { it.pkg in hiddenPackages } }
    val appByPackage = remember(visibleApps) { visibleApps.associateBy { it.pkg } }
    val orderedApps = remember(visibleApps, q, recentPackages) {
        rankDrawerAppEntries(
            visibleApps.map { DrawerAppEntry(it.pkg, it.label) },
            q,
            recentPackages
        ).mapNotNull { appByPackage[it.packageName] }
    }
    val categoryGroups = remember(visibleApps, cachedCategories, manualCategories, customCategories) {
        buildDrawerCategories(visibleApps, cachedCategories, manualCategories, customCategories)
    }
    val recentApps = remember(visibleApps, recentPackages) {
        recentPackages.mapNotNull(appByPackage::get)
    }
    val recentLimit = if (configuration.screenHeightDp < 720) 4 else 6
    // Recents show when the drawer opens and when search is focused but still empty.
    // Once the query has text, only matching results are shown.
    val showRecents = q.isBlank()
    val visibleRecentApps = if (showRecents) recentApps.take(recentLimit) else emptyList()
    val visibleRecentPackages = remember(visibleRecentApps) { visibleRecentApps.mapTo(mutableSetOf()) { it.pkg } }
    val searchResultApps = remember(orderedApps, visibleRecentPackages) {
        orderedApps.filterNot { it.pkg in visibleRecentPackages }
    }

    Column(
        Modifier.fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to nexoTemaColor(themeTokens.drawer).copy(alpha = 0.48f),
                    0.48f to nexoTemaColor(themeTokens.drawer).copy(alpha = 0.62f),
                    1f to nexoTemaColor(themeTokens.drawer).copy(alpha = 0.70f)
                )
            )
            // Translucent, soft specular wash over the live wallpaper: glass treatment is
            // deliberately background-only, leaving all existing drawer content untouched.
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.30f, size.height * 0.14f),
                        radius = size.maxDimension * 0.76f
                    )
                )
            }
            .statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp)
            .pointerInput(drawerListState, imeVisible) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var lastPosition = down.position
                    val startedAtListTop = drawerListState.firstVisibleItemIndex == 0 && drawerListState.firstVisibleItemScrollOffset == 0
                    var downwardDistance = 0f
                    var horizontalDistance = 0f
                    var finished = false
                    while (!finished) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val delta = change.position - lastPosition
                        lastPosition = change.position
                        if (startedAtListTop && delta.y > 0f && !imeVisible) {
                            downwardDistance += delta.y
                            horizontalDistance += kotlin.math.abs(delta.x)
                            val intentionalVertical = downwardDistance > maxOf(viewConfiguration.touchSlop * 2f, horizontalDistance * 1.25f)
                            // At the top, take ownership of a deliberate downward gesture before LazyColumn
                            // turns it into a scroll. A scrolled list is never intercepted and can return to top.
                            if (intentionalVertical) change.consume()
                        }
                        if (!change.pressed) finished = true
                    }
                    val intentionalVertical = downwardDistance > maxOf(with(density) { 220.dp.toPx() }, horizontalDistance * 1.25f)
                    if (startedAtListTop && intentionalVertical && drawerListState.firstVisibleItemIndex == 0 && drawerListState.firstVisibleItemScrollOffset == 0 && !imeVisible) close()
                }
            }
            .testTag("app-drawer-surface")
    ) {
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(localizedUiText("Aplicaciones"), color = drawerText, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    localizedUiText(if (q.isBlank()) "Tus aplicaciones, ordenadas para encontrarlas rápido"
                    else "${orderedApps.size} resultado${if (orderedApps.size == 1) "" else "s"}"),
                    color = drawerText.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = drawerListState,
            contentPadding = PaddingValues(bottom = 16.dp),
            modifier = Modifier.weight(1f).fillMaxWidth().testTag("app-drawer-list")
        ) {
            if (showRecents) {
                item(key = "recent-heading") {
                    DrawerCategoryTitle("Recientes", Modifier.testTag("recent-apps-heading"))
                }
                if (visibleRecentApps.isEmpty()) {
                    item(key = "recent-empty") {
                        Text(
                            localizedUiText("Las apps que abras desde NEXO aparecerán aquí."),
                            color = drawerText.copy(alpha = 0.72f), fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("recent-apps-empty"),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    items(visibleRecentApps.chunked(4), key = { row -> "recent-${row.joinToString { it.pkg }}" }) { row ->
                        DrawerAppRow(row, "drawer-recent-app", textColor = drawerText, close = close,
                            onContextMenu = onAppContextMenu, onLaunch = {
                            recentPackages = decodeRecentAppPackages(
                                ctx.getSharedPreferences("nexo_home", 0).getString(RECENT_APPS_PREFERENCE, null)
                            )
                            close()
                        })
                    }
                }
                categoryGroups.forEach { (category, members) ->
                    item(key = "category-$category") {
                        DrawerCategoryTitle(category, Modifier.testTag("drawer-category-$category"))
                    }
                    items(members.chunked(4), key = { row -> "$category-${row.joinToString { it.pkg }}" }) { row ->
                        DrawerAppRow(row, "drawer-app", textColor = drawerText, close = close,
                            onContextMenu = onAppContextMenu, onLaunch = {
                            recentPackages = decodeRecentAppPackages(
                                ctx.getSharedPreferences("nexo_home", 0).getString(RECENT_APPS_PREFERENCE, null)
                            )
                            close()
                        }, categoryName = category)
                    }
                }
            } else if (searchResultApps.isEmpty()) {
                item(key = "empty-search") {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 36.dp).testTag("drawer-empty-search"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(localizedUiText("⌕"), color = LocalNexoAccent.current, fontSize = 30.sp)
                        Text(localizedUiText("No se encontraron aplicaciones"), color = drawerText, fontSize = 15.sp,
                            modifier = Modifier.padding(top = 6.dp))
                        Text(localizedUiText("Probá con otro nombre o parte del nombre."), color = drawerText.copy(alpha = 0.72f), fontSize = 12.sp,
                            modifier = Modifier.padding(top = 3.dp))
                    }
                }
            } else if (searchResultApps.isNotEmpty()) {
                item(key = "search-results-heading") {
                    DrawerCategoryTitle("Resultados", Modifier.testTag("drawer-search-results-heading"))
                }
                items(searchResultApps.chunked(4), key = { row -> "all-${row.joinToString { it.pkg }}" }) { row ->
                    DrawerAppRow(row, "drawer-app", textColor = drawerText, close = close,
                        onContextMenu = onAppContextMenu, onLaunch = {
                        recentPackages = decodeRecentAppPackages(
                            ctx.getSharedPreferences("nexo_home", 0).getString(RECENT_APPS_PREFERENCE, null)
                        )
                        close()
                    })
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().testTag("app-drawer-search-container"), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier.weight(1f).height(46.dp).testTag("drawer-search-pill"),
                color = nexoTemaColor(themeTokens.card).copy(alpha = 0.92f), shape = RoundedCornerShape(23.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, nexoTemaColor(themeTokens.divider))
            ) {
                Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(localizedUiText("⌕"), color = drawerText, fontSize = 21.sp, lineHeight = 22.sp)
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = q,
                        onValueChange = { q = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = drawerText),
                        cursorBrush = SolidColor(LocalNexoAccent.current),
                        modifier = Modifier.weight(1f).testTag("drawer-search-field"),
                        decorationBox = { innerTextField ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (q.isEmpty()) Text(localizedUiText("Buscar aplicaciones"), color = drawerText.copy(alpha = 0.62f), fontSize = 14.sp)
                                innerTextField()
                            }
                        }
                    )
                    if (q.isNotEmpty()) {
                        Box(
                            Modifier.size(28.dp).clip(RoundedCornerShape(14.dp))
                                .testTag("drawer-search-clear")
                                .clickable { q = "" },
                            contentAlignment = Alignment.Center
                        ) { Text(localizedUiText("×"), color = drawerText.copy(alpha = 0.82f), fontSize = 19.sp, lineHeight = 20.sp) }
                    }
                }
            }
            Surface(
                modifier = Modifier.size(46.dp).testTag("drawer-organize-apps").clickable { showOrganizer = true },
                color = nexoTemaColor(themeTokens.card).copy(alpha = 0.92f), shape = RoundedCornerShape(23.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, nexoTemaColor(themeTokens.divider))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(localizedUiText("☷"), color = drawerText, fontSize = 20.sp,
                        modifier = Modifier.semantics { contentDescription = localizeUiText("Organizar aplicaciones", ctx) })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (showOrganizer) {
            OrganizeAppsDialog(
                apps = apps,
                playCategories = cachedCategories,
                manualCategories = manualCategories,
                onCategoryChange = { pkg, name ->
                    ctx.getSharedPreferences("nexo_drawer_assignments", 0).edit().putString(pkg, drawerCategoryKey(name)).apply()
                    manualCategories = manualCategories + (pkg to name)
                },
                customCategories = customCategories,
                onCreateCategory = { name ->
                    val clean = name.trim().take(32)
                    if (!clean.isBlank() && DRAWER_CATEGORY_ORDER.none { it.equals(clean, ignoreCase = true) }) {
                        val existing = customCategories.firstOrNull { it.equals(clean, ignoreCase = true) }
                        val updated = if (existing == null) customCategories + clean else customCategories
                        saveDrawerCategories(ctx, updated)
                        customCategories = updated
                    }
                },
                onRenameCategory = { old, name ->
                    val cleanName = name.trim().take(32)
                    val collisions = DRAWER_CATEGORY_ORDER.any { it.equals(cleanName, ignoreCase = true) } || customCategories.any { it != old && it.equals(cleanName, ignoreCase = true) }
                    if (cleanName.isNotBlank() && !collisions) {
                        val updated = customCategories - old + cleanName
                        saveDrawerCategories(ctx, updated)
                        manualCategories = manualCategories.mapValues { (_, value) -> if (value == old) cleanName else value }
                        ctx.getSharedPreferences("nexo_drawer_assignments", 0).edit().clear().also { editor -> manualCategories.forEach { (pkg, value) -> editor.putString(pkg, drawerCategoryKey(value)) } }.apply()
                        customCategories = updated
                    }
                },
                onDeleteCategory = { name ->
                    val updated = customCategories - name
                    saveDrawerCategories(ctx, updated)
                    val changed = manualCategories.filterValues { value -> value != name }
                    ctx.getSharedPreferences("nexo_drawer_assignments", 0).edit().clear().also { editor -> changed.forEach { (pkg, value) -> editor.putString(pkg, value) } }.apply()
                    manualCategories = changed
                    customCategories = updated
                },
                hiddenPackages = hiddenPackages,
                onHiddenChange = { pkg, hide ->
                    val next = if (hide) hiddenPackages + pkg else hiddenPackages - pkg
                    if (writeHiddenAppPackages(ctx, next)) hiddenPackages = next
                    else Toast.makeText(ctx, localizedUiText("No se pudo guardar la visibilidad de la aplicación", ctx), Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showOrganizer = false }
            )
        }
    }
}

@Composable
private fun DrawerAppRow(
    apps: List<AppItem>, tagPrefix: String, textColor: Color,
    close: () -> Unit,
    onContextMenu: (AppItem, ComposeRect) -> Unit,
    onLaunch: () -> Unit,
    categoryName: String? = null
) {
    val context = LocalContext.current
    val dragView = LocalView.current
    val density = LocalDensity.current
    val viewConfiguration = androidx.compose.ui.platform.LocalViewConfiguration.current
    val dragHaptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Start) {
        repeat(4) { column ->
            val app = apps.getOrNull(column)
            val categoryTag = if (app != null && categoryName != null) Modifier.testTag("drawer-category-app-$categoryName-${app.pkg}") else Modifier
            Box(Modifier.weight(1f).then(categoryTag), contentAlignment = Alignment.CenterStart) {
                if (app != null) {
                    var iconCoordinates by remember(app.pkg) { mutableStateOf<LayoutCoordinates?>(null) }
                    Box(Modifier.fillMaxWidth().onGloballyPositioned { iconCoordinates = it }
                        .pointerInput(app.pkg, onContextMenu, onLaunch) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var change = down
                                var cancelled = false
                                var dragging = false
                                var distance = 0f
                                while (change.pressed) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val elapsed = change.uptimeMillis - down.uptimeMillis
                                    distance = (change.position - down.position).getDistance()
                                    if (distance > viewConfiguration.touchSlop) {
                                        if (elapsed < viewConfiguration.longPressTimeoutMillis) {
                                            cancelled = true // ordinary vertical scroll remains with LazyColumn
                                            break
                                        }
                                        dragging = true
                                        change.consume()
                                        val clip = ClipData.newPlainText("nexo-app", app.pkg)
                                        val shadowSize = with(density) { 56.dp.toPx() }.roundToInt().coerceAtLeast(48)
                                        val started = runCatching {
                                            dragView.startDragAndDrop(clip,
                                                AppIconDragShadowBuilder(dragView, app.icon.asAndroidBitmap(), shadowSize),
                                                app.pkg, View.DRAG_FLAG_GLOBAL)
                                        }.getOrDefault(false)
                                        if (started) {
                                            dragHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                            close()
                                        }
                                        else android.util.Log.w("NEXO_DRAWER_DRAG", "startDragAndDrop rejected for ${app.pkg}")
                                        break
                                    }
                                    if (!change.pressed) break
                                }
                                val elapsed = change.uptimeMillis - down.uptimeMillis
                                if (!cancelled && !dragging && !change.pressed && distance <= viewConfiguration.touchSlop) {
                                    if (elapsed >= viewConfiguration.longPressTimeoutMillis) {
                                        iconCoordinates?.boundsInRoot()?.let { onContextMenu(app, it) }
                                    } else if (launchAppFromNexo(context, app)) onLaunch()
                                }
                            }
                        }) {
                        AppIcon(app, 56.dp, textColor, longPressEnabled = false, dragPayload = null,
                            testTag = "$tagPrefix-${app.pkg}")
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizeAppsDialog(

    apps: List<AppItem>,
    playCategories: Map<String, String>,
    manualCategories: Map<String, String>,
    onCategoryChange: (String, String) -> Unit,
    customCategories: Set<String> = emptySet(),
    onCreateCategory: (String) -> Unit = {},
    onRenameCategory: (String, String) -> Unit = { _, _ -> },
    onDeleteCategory: (String) -> Unit = {},
    hiddenPackages: Set<String>,
    onHiddenChange: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val categoryNames = (listOf(
        "Redes Sociales", "Multimedia", "Juegos", "Google",
        "Mapas y viajes", "Finanzas", "Compras", "Comida", "Productividad",
        "Comunicación", "Noticias y lectura", "Herramientas", "Otras"
    ) + customCategories).distinct()
    var newCategory by remember { mutableStateOf("") }
    var renameCategory by remember { mutableStateOf<String?>(null) }
    var renameValue by remember { mutableStateOf("") }

    if (renameCategory != null) AlertDialog(
        onDismissRequest = { renameCategory = null },
        title = { Text(localizedUiText("Renombrar categoría")) },
        text = { OutlinedTextField(renameValue, { renameValue = it.take(32) }, singleLine = true, modifier = Modifier.testTag("organizer-rename-field")) },
        confirmButton = { TextButton(onClick = { val old = renameCategory; val name = renameValue.trim(); if (old != null && name.isNotEmpty()) onRenameCategory(old, name); renameCategory = null }) { Text(localizedUiText("Guardar")) } },
        dismissButton = { TextButton(onClick = { renameCategory = null }) { Text(localizedUiText("Cancelar")) } }
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedUiText("Organizar aplicaciones")) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("organize-apps-list")
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newCategory, { newCategory = it.take(32) }, label = { Text(localizedUiText("Nueva categoría")) }, singleLine = true, modifier = Modifier.weight(1f).testTag("organizer-new-category"))
                    TextButton(onClick = { val name = newCategory.trim(); if (name.isNotEmpty()) { onCreateCategory(name); newCategory = "" } }, modifier = Modifier.testTag("organizer-create-category")) { Text(localizedUiText("Crear")) }
                }
                customCategories.sortedBy { it.lowercase() }.forEach { category ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(localizedUiText(category), Modifier.weight(1f))
                        TextButton(onClick = { renameCategory = category; renameValue = category }, modifier = Modifier.testTag("organizer-rename-$category")) { Text(localizedUiText("Renombrar")) }
                        TextButton(onClick = { onDeleteCategory(category) }, modifier = Modifier.testTag("organizer-delete-$category")) { Text(localizedUiText("Borrar")) }
                    }
                }
                apps.sortedBy { it.label.lowercase() }.forEach { app ->
                    var expanded by remember(app.pkg) { mutableStateOf(false) }
                    val currentCategory = drawerCategoryForApp(app, manualCategories, playCategories)

                    Row(
                        Modifier.fillMaxWidth().testTag("organizer-app-${app.pkg}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            localizedUiText(app.label),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Box {
                            TextButton(
                                modifier = Modifier.testTag("organizer-category-${app.pkg}"),
                                onClick = { expanded = true }
                            ) {
                                Text(localizedUiText(currentCategory), maxLines = 1)
                            }

                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                categoryNames.forEach { name ->
                                    DropdownMenuItem(
                                        modifier = Modifier.testTag("organizer-category-option-$name"),
                                        text = { Text(localizedUiText(name)) },
                                        onClick = {
                                            onCategoryChange(app.pkg, name)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }
                        TextButton(
                            modifier = Modifier.testTag("organizer-visibility-${app.pkg}"),
                            onClick = { onHiddenChange(app.pkg, app.pkg !in hiddenPackages) }
                        ) {
                            Text(localizedUiText(if (app.pkg in hiddenPackages) "Mostrar" else "Ocultar"), maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(modifier = Modifier.testTag("organizer-finish"), onClick = onDismiss) {
                Text(localizedUiText("Listo"))
            }
        }
    )
}
