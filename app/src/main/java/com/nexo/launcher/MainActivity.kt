package com.nexo.launcher

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    val cloudAuthNotice = mutableStateOf<String?>(null)
    val homeIntentGeneration = mutableIntStateOf(0)
    private lateinit var widgetHost: AppWidgetHost
    private val hostedWidgetViews = mutableMapOf<Int, AppWidgetHostView>()
    val hostedWidgetIds = mutableStateListOf<Int>()
    val hostedWidgetPages = mutableStateMapOf<Int, Int>()
    val hostedWidgetHeights = mutableStateMapOf<Int, Int>()
    val hostedWidgetSpans = mutableStateMapOf<Int, Int>()
    val hostedWidgetCells = mutableStateMapOf<Int, Int>()
    val homeCellHeightDp = androidx.compose.runtime.mutableFloatStateOf(72f)
    val homeCellHeightMeasured = androidx.compose.runtime.mutableStateOf(false)
    val widgetLayoutGeneration = androidx.compose.runtime.mutableIntStateOf(0)
    val repairGeneration = mutableIntStateOf(0)
    val manualRepairBusy = mutableStateOf(false)
    private val repairScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val availableWidgetProviders = mutableStateListOf<AppWidgetProviderInfo>()
    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingWidgetPage: Int = 0
    private var widgetOperationGeneration: Int = 0
    private var activeWidgetOperationId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var widgetRequestInProgress: Boolean = false
    private var pendingWidgetAppCells: Int = 0
    private var pendingWidgetRequestedColumns: Int = 0
    private var pendingWidgetRequestedHeight: Int = 0
    private var pendingWidgetOperationId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private val recoveryIncident = androidx.compose.runtime.mutableStateOf<CrashIncident?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleCloudAuthCallback(intent)
        // Reparación automática, rápida y silenciosa antes de leer cualquier estado persistido.
        runCatching { RepairEngine.autoRepairOnStartup(applicationContext) }
        val isLauncherEntry = intent?.action == Intent.ACTION_MAIN && (intent.hasCategory(Intent.CATEGORY_HOME) || intent.hasCategory(Intent.CATEGORY_LAUNCHER))
        val startupFailures = if (savedInstanceState == null && isLauncherEntry) CrashRecovery.beginStartup(this) else CrashRecovery.startupFailureCount(this)
        if (startupFailures >= 2 && CrashRecovery.readIncident(this) == null) CrashRecovery.writeInterruptedIncident(this)
        CrashRecovery.install(this)
        recoveryIncident.value = CrashRecovery.readIncident(this)
        savedInstanceState?.let { state ->
            pendingWidgetId = state.getInt(STATE_PENDING_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            pendingWidgetPage = state.getInt(STATE_PENDING_WIDGET_PAGE, 0)
            pendingWidgetAppCells = state.getInt(STATE_PENDING_WIDGET_APP_CELLS, 0)
            pendingWidgetOperationId = state.getInt(STATE_PENDING_WIDGET_OPERATION, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                // Android may recreate the Activity during external bind/configure. Resume the same op token; do not allocate a second ID.
                widgetOperationGeneration = pendingWidgetOperationId
                activeWidgetOperationId = pendingWidgetOperationId
                widgetRequestInProgress = true
            }
        }
        enableEdgeToEdge()
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        applyWallpaperSurface(intent)
        if (recoveryIncident.value != null || startupFailures >= 2) {
            if (recoveryIncident.value == null) recoveryIncident.value = CrashRecovery.readIncident(this) ?: CrashIncident("Hora no disponible", "Inicio interrumpido repetidamente", "La inicialización de NEXO no terminó en dos aperturas consecutivas. Se inició el modo de recuperación y se mantuvieron los datos originales.", "", "Inicio seguro", "Arranque mínimo")
            setContent {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Color(0xFFD6AE70), onPrimary = Color(0xFF211B13),
                    secondary = Color(0xFFC8AA7C), onSecondary = Color(0xFF211B13),
                    background = Color(0xFF171411), onBackground = Color(0xFFF3EEE4),
                    surface = Color(0xFF25211C), onSurface = Color(0xFFF3EEE4),
                    surfaceVariant = Color(0xFF332E27), onSurfaceVariant = Color(0xFFD1C7B8)
                )) {
                    CrashRecoveryScreen(recoveryIncident.value) {
                        CrashRecovery.completeStartup(this)
                        CrashRecovery.markActive(this, false)
                        finish()
                        startActivity(Intent(this, MainActivity::class.java).apply {
                            action = Intent.ACTION_MAIN
                            addCategory(Intent.CATEGORY_LAUNCHER)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        })
                    }
                }
            }
            return
        }
        widgetHost = AppWidgetHost(this, HOST_ID)
        val widgetPrefs = getSharedPreferences("nexo_widgets", MODE_PRIVATE)
        val rawWidgetIds = widgetPrefs.getString("ids", "").orEmpty()
        val rawIdsValid = rawWidgetIds.length <= 4_096
        val parsedWidgetIds = if (rawIdsValid) rawWidgetIds.split(",").asSequence().take(129).mapNotNull { it.toIntOrNull() }.toList() else emptyList()
        val storedWidgetIds = if (rawIdsValid && parsedWidgetIds.size <= 128 && parsedWidgetIds.size == parsedWidgetIds.toSet().size) parsedWidgetIds else emptyList()
        val rawWidgetPages = widgetPrefs.getString("pages", "").orEmpty()
        val storedWidgetPages = (if (rawWidgetPages.length <= 4_096) rawWidgetPages else "").split(",").asSequence().take(128).mapNotNull { entry ->
            val parts = entry.split(":")
            if (parts.size != 2) null else parts[0].toIntOrNull()?.let { id -> parts[1].toIntOrNull()?.let { id to it } }
        }.toMap()
        val manager = AppWidgetManager.getInstance(this)
        storedWidgetIds.forEach { id ->
            // Un proveedor puede no estar disponible temporalmente (reinicio, app desinstalada y
            // reinstalada, otro usuario). Se preservan ID, página, tamaño y configuración; nunca
            // se borra un binding por no resolver el provider en este instante.
            @Suppress("UNUSED_VARIABLE") val providerAvailable = runCatching { manager.getAppWidgetInfo(id) != null }.getOrDefault(false)
            hostedWidgetIds.add(id)
            hostedWidgetPages[id] = storedWidgetPages[id] ?: 0
            widgetPrefs.getInt("height_$id", -1).takeIf { it > 0 }?.let { hostedWidgetHeights[id] = it }
            widgetPrefs.getInt("span_$id", -1).takeIf { it in 1..4 }?.let { hostedWidgetSpans[id] = it }
            widgetPrefs.getInt("cell_$id", -1).takeIf { it >= HomeGrid.HEADER_CELLS }?.let { hostedWidgetCells[id] = it }
        }
        widgetPrefs.edit().putString("ids", hostedWidgetIds.joinToString(","))
            .putString("pages", hostedWidgetPages.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFD6AE70),
                    onPrimary = Color(0xFF211B13),
                    secondary = Color(0xFFC8AA7C),
                    onSecondary = Color(0xFF211B13),
                    background = Color(0xFF171411),
                    onBackground = Color(0xFFF3EEE4),
                    surface = Color(0xFF25211C),
                    onSurface = Color(0xFFF3EEE4),
                    surfaceVariant = Color(0xFF332E27),
                    onSurfaceVariant = Color(0xFFD1C7B8)
                )
            ) {
                val incident = recoveryIncident.value
                if (incident != null) {
                    CrashRecoveryScreen(incident) {
                        recoveryIncident.value = null
                        CrashRecovery.completeStartup(this)
                        CrashRecovery.markActive(this, true)
                        recreate()
                    }
                } else {
                    androidx.compose.runtime.LaunchedEffect(Unit) { CrashRecovery.completeStartup(this@MainActivity) }
                    Home()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        CrashRecovery.markActive(this, true)
        // A crash card may be the first frame of a new process. Clear startup state only after
        // the minimal recovery activity has actually reached RESUMED.
        if (recoveryIncident.value == null && intent?.action == Intent.ACTION_MAIN && (intent.hasCategory(Intent.CATEGORY_HOME) || intent.hasCategory(Intent.CATEGORY_LAUNCHER))) CrashRecovery.completeStartup(this)
    }

    override fun onStop() {
        if (::widgetHost.isInitialized) widgetHost.stopListening()
        // Write the recovery snapshot off the main thread so Recents and app switches do not wait for disk I/O.
        val appContext = applicationContext
        repairScope.launch(Dispatchers.IO) { runCatching { CrashRecovery.saveLastGoodSnapshot(appContext) } }
        super.onStop()
    }

    /** Revisión manual profunda desde Ajustes: no bloquea la UI y no permite repeticiones simultáneas. */
    fun startDeepRepair(onProgress: (String) -> Unit) {
        if (manualRepairBusy.value) return
        manualRepairBusy.value = true
        repairScope.launch {
            onProgress("Validando inicio, páginas, dock, pack y ajustes…")
            val result = try {
                withContext(Dispatchers.IO) {
                    RepairEngine.deepRepair(applicationContext) { message ->
                        runOnUiThread { onProgress(message) }
                    }
                }
            } catch (error: Exception) {
                RepairResult(emptyList(), "La revisión se interrumpió (${error.javaClass.simpleName}); no se borró nada.", false)
            }
            if (result.completed) {
                repairGeneration.intValue++
                widgetLayoutGeneration.intValue++
                if (::widgetHost.isInitialized) {
                    runCatching { widgetHost.stopListening(); widgetHost.startListening() }
                }
            }
            onProgress(result.summary)
            manualRepairBusy.value = false
        }
    }

    /** Always use Android's live system wallpaper, whether NEXO was opened as HOME or by its app icon. */
    private fun applyWallpaperSurface(source: Intent?) {
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCloudAuthCallback(intent)
        handleHomeIntent(intent)
        applyWallpaperSurface(intent)
    }

    internal fun handleCloudAuthCallback(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "nexo" || uri.host != "auth" || uri.path != "/callback") return
        cloudAuthNotice.value = "Verificando la confirmación del correo…"
        repairScope.launch {
            cloudAuthNotice.value = try {
                CloudBackupClient(applicationContext).confirmEmailCallback(uri)
            } catch (error: Exception) {
                "No se pudo confirmar el correo: ${error.message ?: "revisá el enlace e intentá otra vez."}"
            }
            setIntent(Intent(this@MainActivity, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
            })
        }
    }

    internal fun handleHomeIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeIntentGeneration.intValue++
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) clearIconThemeCaches()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        clearIconThemeCaches()
    }

    override fun onStart() {
        super.onStart()
        if (::widgetHost.isInitialized) widgetHost.startListening()
    }

    fun openAppLanguageSettings() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val languageSettings = Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", packageName, null)
            }
            runCatching { startActivity(languageSettings) }.onFailure {
                Toast.makeText(this, localizedUiText("No se pudieron abrir los ajustes de idioma", this), Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(
                this,
                localizedUiText("En Android 12 o anteriores, cambiá el idioma desde los ajustes del sistema.", this),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestDefaultHomeRole() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roles = getSystemService(RoleManager::class.java)
            if (roles?.isRoleAvailable(RoleManager.ROLE_HOME) == true && !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                runCatching { startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME_ROLE) }
                    .onFailure { openHomeSettings() }
                return
            }
        }
        openHomeSettings()
    }

    private fun openHomeSettings() {
        runCatching { startActivity(Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
            .onFailure { Toast.makeText(this, localizedUiText("No se pudieron abrir las opciones de inicio de Android", this), Toast.LENGTH_LONG).show() }
    }

    fun launchWidgetPicker(page: Int, appCells: Int, savedAppCells: Set<Int> = emptySet()) {
        // The selected provider's real minimum size is not known yet. Do not reject this
        // page before the picker opens: persistWidget() will try this page, later pages, and
        // finally create a new page after it can test the actual widget rectangle.
        @Suppress("UNUSED_VARIABLE") val pickerPageAppCells = appCells to savedAppCells
        pendingWidgetPage = page
        pendingWidgetAppCells = appCells
        pendingWidgetOperationId = ++widgetOperationGeneration
        val manager = AppWidgetManager.getInstance(this)
        availableWidgetProviders.clear()
        availableWidgetProviders.addAll(
            runCatching { manager.installedProviders }
                .getOrDefault(emptyList())
                .sortedBy { provider ->
                    runCatching { provider.loadLabel(packageManager).toString() }
                        .getOrDefault(provider.provider.className)
                        .lowercase(java.util.Locale.ROOT)
                }
        )
        if (availableWidgetProviders.isEmpty()) {
            Toast.makeText(this, localizedUiText("Android no informó widgets disponibles", this), Toast.LENGTH_LONG).show()
        }
    }

    fun cancelWidgetPicker() {
        availableWidgetProviders.clear()
    }

    fun selectWidgetProvider(info: AppWidgetProviderInfo, requestedColumns: Int = 0, requestedHeightDp: Int = 0) {
        if (widgetRequestInProgress || info !in availableWidgetProviders) return
        if (pendingWidgetOperationId != widgetOperationGeneration) return
        pendingWidgetRequestedColumns = requestedColumns.coerceIn(0, HomeGrid.COLUMN_COUNT)
        pendingWidgetRequestedHeight = requestedHeightDp.coerceAtLeast(0)
        widgetRequestInProgress = true
        widgetOperationGeneration++
        val operationGeneration = widgetOperationGeneration
        availableWidgetProviders.clear()
        val id = try { widgetHost.allocateAppWidgetId() } catch (error: RuntimeException) {
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            Toast.makeText(this, localizedUiText("No se pudo reservar el identificador del widget", this), Toast.LENGTH_LONG).show()
            return
        }
        pendingWidgetId = id
        activeWidgetOperationId = operationGeneration
        val manager = AppWidgetManager.getInstance(this)
        val allowed = try { manager.bindAppWidgetIdIfAllowed(id, info.provider) } catch (error: RuntimeException) {
            widgetHost.deleteAppWidgetId(id)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            return
        }
        if (allowed) {
            launchConfiguration(id)
            return
        }
        val bind = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
        runCatching { startActivityForResult(bind, REQUEST_BIND) }.onFailure {
            widgetHost.deleteAppWidgetId(id)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            Toast.makeText(this, localizedUiText("Android no pudo abrir la autorización de este widget", this), Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
            ?: pendingWidgetId
        if (requestCode !in setOf(REQUEST_BIND, REQUEST_CONFIGURE)) return
        if (!widgetRequestInProgress || activeWidgetOperationId != widgetOperationGeneration || pendingWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || id != pendingWidgetId || id in hostedWidgetIds) {
            if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && pendingWidgetId !in hostedWidgetIds) widgetHost.deleteAppWidgetId(pendingWidgetId)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            return
        }
        if (resultCode != Activity.RESULT_OK || id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) widgetHost.deleteAppWidgetId(pendingWidgetId)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            if (requestCode == REQUEST_CONFIGURE && resultCode != Activity.RESULT_OK) {
                Toast.makeText(this, localizedUiText("No se agregó el widget porque se canceló su configuración", this), Toast.LENGTH_SHORT).show()
            }
            return
        }
        when (requestCode) {
            REQUEST_BIND -> launchConfiguration(id)
            REQUEST_CONFIGURE -> persistWidget(id)
        }
    }

    private fun launchConfiguration(id: Int) {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        val configure = info?.configure
        if (configure == null) persistWidget(id)
        else runCatching {
            startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setComponent(configure)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), REQUEST_CONFIGURE)
        }.onFailure {
            widgetHost.deleteAppWidgetId(id)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            widgetRequestInProgress = false
            activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
            Toast.makeText(this, localizedUiText("No se pudo abrir la configuración. El widget no se agregó", this), Toast.LENGTH_LONG).show()
        }
    }

    fun isWidgetProviderBound(id: Int): Boolean =
        runCatching { AppWidgetManager.getInstance(this).getAppWidgetInfo(id) != null }.getOrDefault(false)

    private fun savedAppCellsForPage(page: Int): Set<Int> {
        val raw = getSharedPreferences("nexo_home", MODE_PRIVATE).getString("pages", "").orEmpty().split("~").getOrNull(page).orEmpty()
        return raw.split("|").mapIndexedNotNull { index, token ->
            index.takeIf { it in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT && token.isNotBlank() && token != "-" }
        }.toSet()
    }

    /** AppWidgetProviderInfo.maxResizeWidth/Height were added in API 31. */
    private fun maxWidgetResizeWidth(info: AppWidgetProviderInfo): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) info.maxResizeWidth.coerceAtLeast(0) else 0

    private fun maxWidgetResizeHeight(info: AppWidgetProviderInfo): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) info.maxResizeHeight.coerceAtLeast(0) else 0

    private fun persistWidget(id: Int) {
        val widgetInfo = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        if (widgetInfo == null) {
            rejectPendingWidget(id, "Android ya no encuentra ese widget; elegí otro")
            return
        }
        val minimumColumns = defaultWidgetColumnSpan(widgetInfo)
        val maximumColumns = if (maxWidgetResizeWidth(widgetInfo) > 0) spanForWidgetWidth(maxWidgetResizeWidth(widgetInfo)) else minimumColumns
        val targetColumns = pendingWidgetRequestedColumns.coerceIn(minimumColumns, maxOf(minimumColumns, maximumColumns))
        val minimumHeightDp = providerWidgetHeightDp(widgetInfo, homeCellHeightDp.floatValue)
        val maximumHeightDp = maxWidgetResizeHeight(widgetInfo).takeIf { it > 0 }?.coerceAtLeast(minimumHeightDp) ?: minimumHeightDp
        val targetHeightDp = pendingWidgetRequestedHeight.takeIf { it > 0 }?.coerceIn(minimumHeightDp, maximumHeightDp) ?: minimumHeightDp
        val targetRows = widgetTargetCellHeight(widgetInfo)
        val cellHeight = homeCellHeightDp.floatValue.coerceAtLeast(1f)
        val dpMinimumRows = kotlin.math.ceil((minimumHeightDp + HOME_GRID_GAP_DP) / (cellHeight + HOME_GRID_GAP_DP)).toInt()
        val minimumRows = maxOf(targetRows, dpMinimumRows).coerceAtLeast(1)
        if (minimumColumns !in 1..HomeGrid.COLUMN_COUNT || minimumRows !in 1..HomeGrid.ROW_COUNT) {
            rejectPendingWidget(id, "El tamaño mínimo del proveedor excede la grilla 4×7")
            return
        }

        val currentPage = pendingWidgetPage
        val pageCount = getSharedPreferences("nexo_home", MODE_PRIVATE).getString("pages", "").orEmpty().split("~").size.coerceAtLeast(1)
        val start = currentPage.coerceIn(0, pageCount - 1)
        val candidatePages = (start until pageCount).toList() + pageCount
        var chosenPage: Int? = null
        for (page in candidatePages) {
            val existingIds = hostedWidgetIds.filter { hostedWidgetPages[it] == page }
            val specs = (existingIds.map { existingId ->
                HomeWidgetSpec(existingId, widgetColumnSpan(existingId), widgetRowsForHeight(widgetHeightDp(existingId), homeCellHeightDp.floatValue), hostedWidgetCells[existingId])
            } + HomeWidgetSpec(id, targetColumns, maxOf(minimumRows, widgetRowsForHeight(targetHeightDp, homeCellHeightDp.floatValue)))).toList()
            val quoteVisible = page == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
            val savedApps = if (page < pageCount) savedAppCellsForPage(page) else emptySet()
            val widgetCellCount = HomeGrid.placeWidgets(specs, quoteVisible, reservedCells = savedApps)
            if (widgetCellCount.size != specs.size) continue
            if (HomeGrid.widgetLayoutFits(specs, 0, quoteVisible, savedApps)) {
                chosenPage = page
                break
            }
        }
        if (chosenPage == null) {
            rejectPendingWidget(id, "No hay ninguna página donde quepa el widget sin mover apps ni tapar accesos")
            return
        }

        if (chosenPage == pageCount) {
            val home = getSharedPreferences("nexo_home", MODE_PRIVATE)
            val oldRaw = home.getString("pages", "").orEmpty()
            val basePages = if (oldRaw.isBlank()) listOf(List(HomeGrid.CELL_COUNT) { "-" }) else oldRaw.split("~").map { it.split("|") }
            val expanded = basePages + listOf(List(HomeGrid.CELL_COUNT) { "-" })
            if (!home.edit().putString("pages", expanded.joinToString("~") { it.joinToString("|") })
                    .putString("packages", expanded.firstOrNull().orEmpty().joinToString("|")).commit()) {
                rejectPendingWidget(id, "No se pudo guardar una página nueva para el widget")
                return
            }
        }
        hostedWidgetSpans[id] = targetColumns
        hostedWidgetHeights[id] = targetHeightDp
        if (id !in hostedWidgetIds) hostedWidgetIds.add(id)
        hostedWidgetPages[id] = chosenPage
        applyWidgetOptions(id)
        persistWidgetState()
        pendingWidgetPage = chosenPage
        getSharedPreferences("nexo_home", MODE_PRIVATE).edit().putInt("current_page", chosenPage).commit()
        widgetLayoutGeneration.intValue++
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetRequestedColumns = 0
        pendingWidgetRequestedHeight = 0
        widgetRequestInProgress = false
        activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun rejectPendingWidget(id: Int, message: String) {
        hostedWidgetSpans.remove(id)
        hostedWidgetHeights.remove(id)
        hostedWidgetPages.remove(id)
        hostedWidgetCells.remove(id)
        hostedWidgetIds.remove(id)
        hostedWidgetViews.remove(id)
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) runCatching { widgetHost.deleteAppWidgetId(id) }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        widgetRequestInProgress = false
        activeWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetOperationId = AppWidgetManager.INVALID_APPWIDGET_ID
        Toast.makeText(this, localizedUiText(message, this), Toast.LENGTH_LONG).show()
    }

    fun moveWidgetToPage(id: Int, targetPage: Int, totalPages: Int, appCells: Int) {
        if (targetPage !in 0 until totalPages || id !in hostedWidgetIds) return
        val targetIds = hostedWidgetIds.filter { hostedWidgetPages[it] == targetPage && it != id } + id
        val quote = targetPage == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val apps = savedAppCellsForPage(targetPage)
        val specs = targetIds.map { widgetId -> HomeWidgetSpec(widgetId, widgetColumnSpan(widgetId),
            widgetRowsForHeight(widgetHeightDp(widgetId), homeCellHeightDp.floatValue), hostedWidgetCells[widgetId]) }
        if (!HomeGrid.widgetLayoutFits(specs, apps.size, quote, apps)) {
            Toast.makeText(this, localizedUiText("No hay un rectángulo libre para ese widget en la página", this), Toast.LENGTH_SHORT).show()
            return
        }
        hostedWidgetPages[id] = targetPage
        persistWidgetState()
        applyWidgetOptions(id)
        widgetLayoutGeneration.intValue++
    }

    fun reorderWidget(id: Int, direction: Int) {
        val current = hostedWidgetIds.indexOf(id)
        if (current < 0) return
        val page = hostedWidgetPages[id] ?: 0
        val candidates = hostedWidgetIds.withIndex().filter { hostedWidgetPages[it.value] == page }.map { it.index }
        val inPage = candidates.indexOf(current)
        val targetPageIndex = inPage + direction
        if (targetPageIndex !in candidates.indices) return
        val target = candidates[targetPageIndex]
        val moving = hostedWidgetIds.removeAt(current)
        hostedWidgetIds.add(target.coerceAtMost(hostedWidgetIds.size), moving)
        persistWidgetState()
    }

    fun deleteWidgetsOnPageAndRemap(page: Int) {
        if (page < 0) return
        val toDelete = hostedWidgetIds.filter { hostedWidgetPages[it] == page }.toList()
        toDelete.forEach { id ->
            hostedWidgetIds.remove(id)
            hostedWidgetPages.remove(id)
            hostedWidgetHeights.remove(id)
            hostedWidgetSpans.remove(id)
            hostedWidgetCells.remove(id)
            hostedWidgetViews.remove(id)
            widgetHost.deleteAppWidgetId(id)
            getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit().remove("height_$id").remove("span_$id").remove("cell_$id").apply()
        }
        hostedWidgetPages.keys.toList().forEach { id ->
            val old = hostedWidgetPages[id] ?: return@forEach
            if (old > page) hostedWidgetPages[id] = old - 1
        }
        persistWidgetState()
        widgetLayoutGeneration.intValue++
    }

    fun moveWidgetPages(from: Int, to: Int) {
        hostedWidgetPages.keys.toList().forEach { id ->
            val page = hostedWidgetPages[id] ?: return@forEach
            hostedWidgetPages[id] = when {
                page == from -> to
                from < to && page in (from + 1)..to -> page - 1
                from > to && page in to until from -> page + 1
                else -> page
            }
        }
        persistWidgetState()
    }

    fun deleteWidgetPage(page: Int) {
        hostedWidgetPages.keys.toList().forEach { id ->
            val old = hostedWidgetPages[id] ?: return@forEach
            if (old > page) hostedWidgetPages[id] = old - 1
        }
        persistWidgetState()
    }

    private fun persistWidgetState() {
        val editor = getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit()
            .putString("ids", hostedWidgetIds.joinToString(","))
            .putString("pages", hostedWidgetPages.entries.joinToString(",") { "${it.key}:${it.value}" })
        hostedWidgetHeights.forEach { (id, height) -> editor.putInt("height_$id", height) }
        hostedWidgetSpans.forEach { (id, span) -> editor.putInt("span_$id", span) }
        hostedWidgetCells.forEach { (id, cell) -> editor.putInt("cell_$id", cell) }
        editor.apply()
    }

    fun removeWidget(id: Int) {
        hostedWidgetIds.remove(id)
        hostedWidgetPages.remove(id)
        hostedWidgetHeights.remove(id)
        hostedWidgetSpans.remove(id)
        hostedWidgetCells.remove(id)
        hostedWidgetViews.remove(id)
        getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit().remove("height_$id").remove("span_$id").remove("cell_$id").apply()
        widgetHost.deleteAppWidgetId(id)
        persistWidgetState()
    }

    fun widgetHeightDp(id: Int): Int = hostedWidgetHeights[id]
        ?: AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.let { providerWidgetHeightDp(it, homeCellHeightDp.floatValue) } ?: 132

    private fun widgetGridCellWidthDp(): Float {
        val total = resources.displayMetrics.widthPixels / resources.displayMetrics.density - 48f
        return ((total - 24f) / 4f).coerceAtLeast(40f)
    }

    private fun spanForWidgetWidth(widthDp: Int): Int = kotlin.math.ceil(
        (widthDp.coerceAtLeast(1) + 8f) / (widgetGridCellWidthDp() + 8f)
    ).toInt().coerceIn(1, 4)

    private fun defaultWidgetColumnSpan(info: AppWidgetProviderInfo): Int = widgetColumnsForProvider(info, widgetGridCellWidthDp())

    fun widgetColumnSpan(id: Int): Int = hostedWidgetSpans[id]?.coerceIn(1, 4)
        ?: AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.let(::defaultWidgetColumnSpan) ?: 4

    fun widgetWidthDp(id: Int): Int {
        val span = widgetColumnSpan(id)
        return (widgetGridCellWidthDp() * span + 8f * (span - 1)).toInt().coerceAtLeast(40)
    }

    fun widgetRowsForPage(ids: List<Int>, cellHeightDp: Float): Int {
        var usedColumns = 0
        var rowHeight = 0
        var totalRows = 0
        ids.forEach { id ->
            val span = widgetColumnSpan(id)
            val height = widgetRowsForHeight(widgetHeightDp(id), cellHeightDp)
            if (usedColumns + span > 4) {
                totalRows += rowHeight
                usedColumns = 0
                rowHeight = 0
            }
            usedColumns += span
            rowHeight = maxOf(rowHeight, height)
        }
        return (totalRows + rowHeight).coerceAtMost(7)
    }

    fun moveWidgetToCell(id: Int, firstCell: Int): Boolean {
        if (id !in hostedWidgetIds || firstCell < HomeGrid.HEADER_CELLS) return false
        val page = hostedWidgetPages[id] ?: 0
        val ids = hostedWidgetIds.filter { hostedWidgetPages[it] == page }
        val quote = page == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val specs = ids.map { widgetId ->
            HomeWidgetSpec(
                id = widgetId,
                columnSpan = widgetColumnSpan(widgetId),
                rows = widgetRowsForHeight(widgetHeightDp(widgetId), homeCellHeightDp.floatValue),
                preferredCell = hostedWidgetCells[widgetId]
            )
        }
        val moving = specs.firstOrNull { it.id == id } ?: return false
        val targetCell = HomeGrid.clampWidgetCell(firstCell, moving.columnSpan, moving.rows, quote) ?: return false
        val placements = HomeGrid.placeWidgets(specs.map { spec ->
            if (spec.id == id) spec.copy(preferredCell = targetCell) else spec
        }, quoteVisible = quote, reservedCells = savedAppCellsForPage(page))
        val moved = placements.firstOrNull { it.id == id } ?: return false
        if (moved.firstCell != targetCell) return false
        placements.forEach { hostedWidgetCells[it.id] = it.firstCell }
        persistWidgetState()
        return true
    }

    /**
     * Reflow only app tokens covered by the enlarged widget, preserving other saved slots;
     * the grid resolver carries displaced tokens onto free cells/pages without uninstalling apps.
     */
    private fun shiftAppsForWidgetGrowth(): Boolean {
        val homePrefs = getSharedPreferences("nexo_home", MODE_PRIVATE)
        val raw = homePrefs.getString("pages", "").orEmpty()
        if (raw.isBlank()) return true
        val pages = raw.split("~").map { it.split("|") }
        val quoteVisible = getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val widgetCellsByPage = mutableMapOf<Int, Set<Int>>()
        for (page in pages.indices) {
            val ids = hostedWidgetIds.filter { hostedWidgetPages[it] == page }
            if (ids.isEmpty()) continue
            val specs = ids.map { id -> HomeWidgetSpec(id, widgetColumnSpan(id),
                widgetRowsForHeight(widgetHeightDp(id), homeCellHeightDp.floatValue), hostedWidgetCells[id]) }
            val placements = HomeGrid.placeWidgets(specs, quoteVisible = quoteVisible && page == 0, reservedCells = emptySet())
            if (placements.size != specs.size) return false
            widgetCellsByPage[page] = placements.flatMap { it.occupiedCells }.toSet()
            placements.forEach { hostedWidgetCells[it.id] = it.firstCell }
        }
        val resolved = HomeGrid.resolveWidgetCollisions(pages, widgetCellsByPage, quoteVisible)
        val serialized = resolved.joinToString("~") { it.joinToString("|") }
        if (!homePrefs.edit().putString("pages", serialized)
                .putString("packages", resolved.firstOrNull().orEmpty().joinToString("|" )).commit()) return false
        persistWidgetState()
        widgetLayoutGeneration.intValue++
        return true
    }

    fun canResizeWidgetWidth(id: Int): Boolean = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) != null

    fun resizeWidgetWidth(id: Int, deltaColumns: Int, pageCellCount: Int) {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) ?: return
        if (!canResizeWidgetWidth(id)) return
        val minimum = spanForWidgetWidth(info.minResizeWidth.takeIf { it > 0 } ?: info.minWidth)
        val maximum = maxOf(minimum, (if (maxWidgetResizeWidth(info) > 0) spanForWidgetWidth(maxWidgetResizeWidth(info)) else 4).coerceIn(1, 4))
        val old = widgetColumnSpan(id)
        val next = (old + deltaColumns).coerceIn(minimum, maximum)
        if (next == old) return
        hostedWidgetSpans[id] = next
        val page = hostedWidgetPages[id] ?: 0
        val quote = page == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val specs = hostedWidgetIds.filter { hostedWidgetPages[it] == page }.map { widgetId ->
            HomeWidgetSpec(widgetId, widgetColumnSpan(widgetId), widgetRowsForHeight(widgetHeightDp(widgetId), homeCellHeightDp.floatValue), hostedWidgetCells[widgetId])
        }
        val appCellsNeeded = (pageCellCount - HomeGrid.HEADER_CELLS - if (quote) HomeGrid.QUOTE_CELLS else 0).coerceAtLeast(0)
        if (!HomeGrid.widgetLayoutFits(specs, appCellsNeeded, quote, savedAppCellsForPage(page))) {
            if (!shiftAppsForWidgetGrowth()) {
                hostedWidgetSpans[id] = old
                Toast.makeText(this, localizedUiText("No hay espacio para cambiar el ancho de este widget", this), Toast.LENGTH_SHORT).show()
                return
            }
        }
        persistWidgetState()
        applyWidgetOptions(id)
    }

    fun setWidgetSize(id: Int, targetColumns: Int, targetHeightDp: Int, appCells: Int): Boolean {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) ?: return false
        val minCols = spanForWidgetWidth(info.minResizeWidth.takeIf { it > 0 } ?: info.minWidth)
        val maxCols = maxOf(minCols, (if (maxWidgetResizeWidth(info) > 0) spanForWidgetWidth(maxWidgetResizeWidth(info)) else 4).coerceIn(1, 4))
        val cols = targetColumns.coerceIn(minCols, maxCols)
        val minHeight = info.minResizeHeight.takeIf { it > 0 } ?: info.minHeight.coerceAtLeast(90)
        val maxHeight = maxWidgetResizeHeight(info).takeIf { it > 0 } ?: 700
        val height = targetHeightDp.coerceIn(minHeight, maxOf(minHeight, maxHeight))
        val oldCols = widgetColumnSpan(id)
        val oldHeight = widgetHeightDp(id)
        if (cols == oldCols && height == oldHeight) return true
        hostedWidgetSpans[id] = cols
        hostedWidgetHeights[id] = height
        val page = hostedWidgetPages[id] ?: 0
        val quote = page == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val specs = hostedWidgetIds.filter { hostedWidgetPages[it] == page }.map { widgetId ->
            HomeWidgetSpec(widgetId, widgetColumnSpan(widgetId), widgetRowsForHeight(widgetHeightDp(widgetId), homeCellHeightDp.floatValue), hostedWidgetCells[widgetId])
        }
        val appCellsNeeded = (appCells - HomeGrid.HEADER_CELLS - if (quote) HomeGrid.QUOTE_CELLS else 0).coerceAtLeast(0)
        if (!HomeGrid.widgetLayoutFits(specs, appCellsNeeded, quote, savedAppCellsForPage(page))) {
            if (!shiftAppsForWidgetGrowth()) {
                hostedWidgetSpans[id] = oldCols
                hostedWidgetHeights[id] = oldHeight
                return false
            }
        }
        getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit().putInt("height_$id", height).apply()
        persistWidgetState()
        applyWidgetOptions(id)
        return true
    }

    /** Restores metadata only for widget instances that still exist; never fabricates widget IDs. */
    fun restoreWidgetPlacements(specs: JSONArray, pageCount: Int): Triple<Int, Int, Int> {
        val manager = AppWidgetManager.getInstance(this)
        val used = mutableSetOf<Int>()
        val restoredOrder = mutableListOf<Int>()
        var restored = 0
        var needsReAdd = 0
        for (index in 0 until specs.length()) {
            val spec = specs.optJSONObject(index) ?: continue
            val provider = spec.optString("provider")
            val pkg = spec.optString("package")
            val match = hostedWidgetIds.firstOrNull { id ->
                id !in used && manager.getAppWidgetInfo(id)?.let { info ->
                    info.provider.flattenToString() == provider || (provider.isBlank() && info.provider.packageName == pkg)
                } == true
            }
            if (match == null) {
                needsReAdd++
                continue
            }
            used += match
            restoredOrder += match
            hostedWidgetPages[match] = spec.optInt("page", 0).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            spec.optInt("widthSpan", -1).takeIf { it in 1..4 }?.let { hostedWidgetSpans[match] = it }
            spec.optInt("cell", -1).takeIf { it >= HomeGrid.HEADER_CELLS }?.let { hostedWidgetCells[match] = it }
            val info = manager.getAppWidgetInfo(match)
            if (info != null && spec.has("heightDp")) {
                val minimum = info.minResizeHeight.takeIf { it > 0 } ?: info.minHeight.coerceAtLeast(96)
                val maximum = maxWidgetResizeHeight(info).takeIf { it > 0 } ?: 700
                val height = spec.optInt("heightDp", minimum).coerceIn(minimum, maxOf(minimum, maximum))
                hostedWidgetHeights[match] = height
                val allocatedHeight = widgetSpanHeightDp(
                    widgetRowsForHeight(height, homeCellHeightDp.floatValue),
                    homeCellHeightDp.floatValue
                ).toInt()
                manager.updateAppWidgetOptions(match, Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, allocatedHeight)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, allocatedHeight)
                })
            }
            applyWidgetOptions(match)
            restored++
        }
        val removedIds = hostedWidgetIds.filterNot { it in used }.toList()
        removedIds.forEach { id ->
            hostedWidgetPages.remove(id)
            hostedWidgetHeights.remove(id)
            hostedWidgetSpans.remove(id)
            hostedWidgetCells.remove(id)
            widgetHost.deleteAppWidgetId(id)
            getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit().remove("height_$id").remove("span_$id").remove("cell_$id").apply()
        }
        hostedWidgetIds.clear()
        hostedWidgetIds.addAll(restoredOrder)
        persistWidgetState()
        return Triple(restored, needsReAdd, removedIds.size)
    }

    private fun applyWidgetOptions(id: Int) {
        val heightDp = widgetHeightDp(id)
        val widthDp = widgetWidthDp(id)
        val allocatedHeight = widgetSpanHeightDp(widgetRowsForHeight(heightDp, homeCellHeightDp.floatValue), homeCellHeightDp.floatValue).toInt()
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, allocatedHeight)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, allocatedHeight)
        }
        AppWidgetManager.getInstance(this).updateAppWidgetOptions(id, options)
        hostedWidgetViews[id]?.updateAppWidgetSize(options, listOf(android.util.SizeF(widthDp.toFloat(), allocatedHeight.toFloat())))
    }

    fun canResizeWidget(id: Int): Boolean = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) != null

    fun resizeWidget(id: Int, deltaDp: Int, appCells: Int) {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) ?: return
        if (!canResizeWidget(id)) return
        val minHeight = info.minResizeHeight.takeIf { it > 0 } ?: info.minHeight.coerceAtLeast(90)
        val maxHeight = maxWidgetResizeHeight(info).takeIf { it > 0 } ?: 700
        val oldHeight = widgetHeightDp(id)
        val newHeight = (oldHeight + deltaDp).coerceIn(minHeight, maxOf(minHeight, maxHeight))
        if (newHeight == oldHeight) return
        hostedWidgetHeights[id] = newHeight
        val page = hostedWidgetPages[id] ?: 0
        val quote = page == 0 && getSharedPreferences("nexo", MODE_PRIVATE).getString("quote", DEFAULT_QUOTE).orEmpty().isNotBlank()
        val specs = hostedWidgetIds.filter { hostedWidgetPages[it] == page }.map { widgetId ->
            HomeWidgetSpec(widgetId, widgetColumnSpan(widgetId), widgetRowsForHeight(widgetHeightDp(widgetId), homeCellHeightDp.floatValue), hostedWidgetCells[widgetId])
        }
        val appCellsNeeded = (appCells - HomeGrid.HEADER_CELLS - if (quote) HomeGrid.QUOTE_CELLS else 0).coerceAtLeast(0)
        if (!HomeGrid.widgetLayoutFits(specs, appCellsNeeded, quote, savedAppCellsForPage(page))) {
            if (!shiftAppsForWidgetGrowth()) {
                hostedWidgetHeights[id] = oldHeight
                Toast.makeText(this, localizedUiText("No hay espacio para cambiar la altura de este widget", this), Toast.LENGTH_SHORT).show()
                return
            }
        }
        getSharedPreferences("nexo_widgets", MODE_PRIVATE).edit().putInt("height_$id", newHeight).apply()
        persistWidgetState()
        applyWidgetOptions(id)
    }

    fun createWidgetHostView(id: Int): AppWidgetHostView? {
        hostedWidgetViews[id]?.let { return it }
        return runCatching {
            val manager = AppWidgetManager.getInstance(this)
            val info = manager.getAppWidgetInfo(id) ?: return null
            applyWidgetOptions(id)
            // AppWidgetHost.createView binds exactly this ID/provider. Keep its native view tied to that ID.
            widgetHost.createView(this, id, info).also { hostedWidgetViews[id] = it }
        }.getOrNull()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_PENDING_WIDGET_ID, pendingWidgetId)
        outState.putInt(STATE_PENDING_WIDGET_PAGE, pendingWidgetPage)
        outState.putInt(STATE_PENDING_WIDGET_APP_CELLS, pendingWidgetAppCells)
        outState.putInt(STATE_PENDING_WIDGET_OPERATION, pendingWidgetOperationId)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        repairScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val HOST_ID = 0x4E45584F
        private const val REQUEST_BIND = 4102
        private const val REQUEST_CONFIGURE = 4103
        private const val REQUEST_HOME_ROLE = 4104
        private const val STATE_PENDING_WIDGET_ID = "nexo.pendingWidgetId"
        private const val STATE_PENDING_WIDGET_PAGE = "nexo.pendingWidgetPage"
        private const val STATE_PENDING_WIDGET_APP_CELLS = "nexo.pendingWidgetAppCells"
        private const val STATE_PENDING_WIDGET_OPERATION = "nexo.pendingWidgetOperation"
    }
}
