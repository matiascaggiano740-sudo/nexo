package com.nexo.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap, val intent: Intent, val category: Int = ApplicationInfo.CATEGORY_UNDEFINED, val usesThemeAsset: Boolean = false)

/** Process-local Home snapshot: avoids blanking and re-decoding every icon after Home recreation. */
internal object LauncherAppSnapshotCache {
    @Volatile private var key: String? = null
    @Volatile private var snapshot: List<AppItem> = emptyList()
    private fun cacheKey(context: Context, theme: IconTheme): String =
        "${context.packageName}|${theme.key}|${IconSelectorStore.selectedId(context) ?: "theme-default"}"
    fun apps(context: Context, theme: IconTheme): List<AppItem> =
        snapshot.takeIf { it.isNotEmpty() && key == cacheKey(context, theme) }.orEmpty()
    fun put(context: Context, theme: IconTheme, apps: List<AppItem>) {
        snapshot = apps.toList()
        key = cacheKey(context, theme)
    }
    fun invalidate() { key = null; snapshot = emptyList() }
}

/** Volatile diagnostics for instrumentation; does not retain additional bitmap references. */
internal object LauncherBitmapAudit {
    @Volatile var lastDrop: String = "none"
    @Volatile var icons: String = "not-loaded"
    @Volatile var photo: String = "not-loaded"
    @Volatile var imageBitmapBytes: Long = 0L
}

/** Cache LauncherActivityInfo resolution across bulk icon reloads; the system list is expensive. */
internal object FactoryLauncherActivityCache {
    @Volatile private var byComponent: Map<android.content.ComponentName, android.content.pm.LauncherActivityInfo>? = null
    fun find(context: Context, component: android.content.ComponentName): android.content.pm.LauncherActivityInfo? {
        val snapshot = byComponent ?: synchronized(this) {
            byComponent ?: runCatching {
                context.getSystemService(android.content.pm.LauncherApps::class.java)
                    ?.getActivityList(null, android.os.Process.myUserHandle())
                    ?.associateBy { it.componentName }.orEmpty()
            }.getOrDefault(emptyMap()).also { byComponent = it }
        }
        return snapshot[component]
    }
    fun invalidate() { byComponent = null }
}

/** Exact factory/OEM launcher icon as provided by the system launcher service (MIUI/HyperOS/OneUI/Pixel). */
private fun loadFactoryLauncherDrawable(
    ctx: android.content.Context,
    pm: android.content.pm.PackageManager,
    info: android.content.pm.ActivityInfo,
): android.graphics.drawable.Drawable {
    val component = android.content.ComponentName(info.packageName, info.name)
    val match = FactoryLauncherActivityCache.find(ctx, component)
    if (match != null) {
        val icon = runCatching { match.getIcon(ctx.resources.displayMetrics.densityDpi) }.getOrNull()
        if (icon != null) return icon
    }
    // Standard PackageManager fallback (with system theme; never getDrawable(id, null)).
    return runCatching { pm.getActivityIcon(component) }.getOrNull() ?: info.loadIcon(pm)
}

/** Original bitmap: pure system drawable scaled uniformly, zero masking, zero tinting, zero background removal. */
internal fun originalBitmapFromDrawable(drawable: android.graphics.drawable.Drawable): Bitmap =
    drawable.toBitmap(192, 192, Bitmap.Config.ARGB_8888)

/** Identify only the Camera shortcut when it is rendered in a dock slot. */
internal fun isDockCameraIcon(packageName: String, label: String): Boolean {
    val pkg = packageName.lowercase()
    val normalizedLabel = label.trim().lowercase()
    return pkg in setOf("com.android.camera", "com.android.camera2", "com.google.android.googlecamera", "com.google.android.camera", "com.miui.camera") ||
        normalizedLabel.contains("cámara") || normalizedLabel.contains("camera")
}

/** Camera's OEM drawable is kept untouched in Original everywhere except its system dock slot. */
internal fun roundDockCameraIcon(source: Bitmap): Bitmap {
    val width = source.width.coerceAtLeast(1)
    val height = source.height.coerceAtLeast(1)
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val insetX = width * 0.04f
    val insetY = height * 0.04f
    val tile = RectF(insetX, insetY, width - insetX, height - insetY)
    val radius = minOf(tile.width(), tile.height()) * 0.23f
    val clip = Path().apply { addRoundRect(tile, radius, radius, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clip)
    canvas.drawBitmap(source, null, tile, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
    return out
}

private fun loadOriginalAppBitmap(
    ctx: android.content.Context,
    pm: android.content.pm.PackageManager,
    info: android.content.pm.ActivityInfo,
): Bitmap = originalBitmapFromDrawable(loadFactoryLauncherDrawable(ctx, pm, info))

fun loadApps(ctx: Context, theme: IconTheme = savedIconTheme(ctx), honorManualSelection: Boolean = true): List<AppItem> {
    val pm = ctx.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(main, 0)
        .asSequence()
        .filter { it.activityInfo.packageName != ctx.packageName }
        // Some apps expose several launcher aliases. Keep one entry per package before decoding icons.
        .distinctBy { it.activityInfo.packageName }
        .mapNotNull { ri -> runCatching {
            val pkg = ri.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg) ?: return@runCatching null
            val adwSelected = honorManualSelection && IconSelectorStore.selectedAdwPackage(ctx) != null
            val embedded = if (honorManualSelection) {
                if (adwSelected) null else selectedEmbeddedStyle(ctx, theme)
            } else embeddedStyleForLegacyPack(theme)
            // Original never enters a pack renderer; decode its factory drawable once at the final 192px size.
            val sourceDrawable = if (adwSelected || embedded != null) loadFactoryLauncherDrawable(ctx, pm, ri.activityInfo) else null
            val icon = when {
                adwSelected -> resolveSelectedAdwIcon(ctx, launch, requireNotNull(sourceDrawable)).first
                    ?: originalBitmapFromDrawable(requireNotNull(sourceDrawable)).asImageBitmap()
                embedded != null -> renderEmbeddedPackIcon(ctx, requireNotNull(sourceDrawable), embedded, pkg, ri.loadLabel(pm).toString())
                else -> loadOriginalAppBitmap(ctx, pm, ri.activityInfo).asImageBitmap()
            }
            AppItem(ri.loadLabel(pm).toString(), pkg, icon, launch, ri.activityInfo.applicationInfo.category, embedded != null || adwSelected)
        }.getOrNull() }
        .sortedBy { it.label.lowercase() }
        .toList()
        .also { loaded ->
            val bitmapBytes = loaded.sumOf { it.icon.asAndroidBitmap().byteCount.toLong() }
            android.util.Log.i("NEXO_MEMORY_AUDIT", "app_icons theme=$theme count=${loaded.size} retained_bitmap_bytes=$bitmapBytes")
        }
}



/** Teléfono, Mensajes y Cámara: las apps predeterminadas del sistema. */
fun loadSystemDock(ctx: Context, theme: IconTheme = savedIconTheme(ctx), honorManualSelection: Boolean = true): List<AppItem?> {
    val pm = ctx.packageManager
    val intents = listOf(
        Intent(Intent.ACTION_DIAL),
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
        Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
    )
    // Keep the dialer/messages/camera positions stable even when a device has no handler for one.
    return intents.mapIndexed { dockPosition, intent -> runCatching {
        val ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return@runCatching null
        val info = ri.activityInfo
        val label = info.loadLabel(pm).toString()
        val adwSelected = honorManualSelection && IconSelectorStore.selectedAdwPackage(ctx) != null
        val embedded = if (honorManualSelection) {
            if (adwSelected) null else selectedEmbeddedStyle(ctx, theme)
        } else embeddedStyleForLegacyPack(theme)
        val sourceDrawable = if (adwSelected || embedded != null) loadFactoryLauncherDrawable(ctx, pm, info) else null
        val renderedIcon = when {
            adwSelected -> resolveSelectedAdwIcon(ctx, intent, requireNotNull(sourceDrawable)).first
                ?: originalBitmapFromDrawable(requireNotNull(sourceDrawable)).asImageBitmap()
            embedded != null -> renderEmbeddedPackIcon(ctx, requireNotNull(sourceDrawable), embedded, info.packageName, label)
            else -> loadOriginalAppBitmap(ctx, pm, info).asImageBitmap()
        }
        // The system camera can expose a sharp-corner OEM tile; clip only its dock output.
        val icon = if (dockPosition == 2 && embedded == null && !adwSelected)
            roundDockCameraIcon(renderedIcon.asAndroidBitmap()).asImageBitmap()
        else renderedIcon
        AppItem(label, info.packageName, icon, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), usesThemeAsset = embedded != null || adwSelected)
    }.getOrNull() }
}

/** A single row in the shared embedded + installed-ADW icon selector. */
data class IconSelectorEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val embeddedStyle: EmbeddedIconStyle? = null,
    val legacyTheme: IconTheme? = null,
    val themeTitle: String? = null,
    val adwPack: InstalledAdwIconPack? = null,
    val thumbnails: List<ImageBitmap>,
)

/** Persists selector identity separately so old theme and pack IDs/associations are never rewritten. */
object IconSelectorStore {
    private const val PREFS = "nexo_icon_selector"
    private const val KEY_EMBEDDED = "selected_embedded_style"
    private const val KEY_ADW = "selected_adw_package"
    /** Persists phone Original, one of four embedded icon treatments, or an installed ADW pack. */
    fun selectedId(context: Context): String? {
        selectedAdwPackage(context)?.let { return "adw:$it" }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_EMBEDDED)) return canonicalNexoPackStyle(prefs.getString(KEY_EMBEDDED, null))?.id ?: "system"
        return null
    }
    fun selectedId(context: Context, legacy: IconTheme): String = selectedId(context) ?: embeddedStyleForLegacyPack(legacy)?.id ?: "system"
    fun selectedEmbeddedId(context: Context): String? = canonicalNexoPackStyle(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EMBEDDED, null)
    )?.id
    fun hasManualSelection(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY_EMBEDDED) || selectedAdwPackage(context) != null
    fun selectedAdwPackage(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ADW, null)
    /** Applying a complete theme must restore its associated embedded pack, not a previous manual selector choice. */
    fun clearManualSelection(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        .remove(KEY_EMBEDDED).remove(KEY_ADW).commit()
    fun activeAdwIcon(context: Context, intent: Intent, original: android.graphics.drawable.Drawable): android.graphics.drawable.Drawable? {
        val packageName = selectedAdwPackage(context) ?: return null
        val repo = IconPackRepository(context.packageManager)
        val pack = repo.installedPacks().firstOrNull { it.packageName == packageName } ?: return original
        return repo.resolveIcon(pack, intent, original)
    }
    /** Select a bundled NEXO pack; this changes icons only and preserves the active theme tokens. */
    fun selectEmbedded(context: Context, style: EmbeddedIconStyle, legacyTheme: IconTheme): Boolean {
        if (!NexoTemasStore.applyIconPackOnly(context, legacyTheme)) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EMBEDDED, style.id).remove(KEY_ADW).commit()
    }
    fun selectSystem(context: Context): Boolean {
        if (!NexoTemasStore.applyIconPackOnly(context, IconTheme.ORIGINAL)) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EMBEDDED, "system").remove(KEY_ADW).commit()
    }
    fun selectAdw(context: Context, packageName: String): Boolean {
        val repo = IconPackRepository(context.packageManager)
        if (repo.installedPacks(forceReload = true).none { it.packageName == packageName }) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_EMBEDDED).putString(KEY_ADW, packageName).commit()
    }
    fun selectLegacy(context: Context, theme: IconTheme): Boolean {
        if (!NexoTemasStore.applyIconPackOnly(context, theme)) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_EMBEDDED).remove(KEY_ADW).commit()
    }
}

/** Selector previews are expensive; keep the built catalog for this process and invalidate on package changes. */
private object IconSelectorEntriesCache {
    @Volatile var entries: List<IconSelectorEntry>? = null
    @Volatile var externalLoaded: Boolean = false
    @Volatile var previewSamples: List<SelectorSample>? = null
}

internal fun invalidateIconSelectorEntriesCache() {
    IconSelectorEntriesCache.entries = null
    IconSelectorEntriesCache.externalLoaded = false
    IconSelectorEntriesCache.previewSamples = null
}

/** Load real examples for every embedded and installed ADW entry; no empty tile placeholders. */
fun loadIconSelectorEntries(context: Context, includeExternal: Boolean = true): List<IconSelectorEntry> {
    IconSelectorEntriesCache.entries?.let { cached ->
        if (!includeExternal) return cached.filter { it.adwPack == null }
        if (IconSelectorEntriesCache.externalLoaded) return cached
        val samples = IconSelectorEntriesCache.previewSamples
        if (samples != null) {
            val repository = IconPackRepository(context.packageManager)
            val external = repository.installedPacks().mapNotNull { pack ->
                val images = samples.map { app ->
                    val resolved = repository.resolveIcon(pack, app.intent, app.original)
                    runCatching { resolved.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
                        .getOrElse { app.original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
                }
                IconSelectorEntry(pack.id, pack.name, "Pack ADW instalado · ${pack.packageName}", adwPack = pack,
                    thumbnails = images)
            }
            return (cached.filter { it.adwPack == null } + external).also {
                IconSelectorEntriesCache.entries = it
                IconSelectorEntriesCache.externalLoaded = true
            }
        }
    }
    val pm = context.packageManager
    val adwRepository = IconPackRepository(pm)
    // Only render the eight thumbnails shown per pack, using representative brands.
    val sampleOrder = listOf(
        "com.google.android.apps.maps", "com.google.android.apps.docs", "com.google.android.apps.photos",
        "com.android.chrome", "com.instagram.android", "com.whatsapp", "com.spotify.music", "com.google.android.keep",
        "com.google.android.gm", "com.google.android.youtube", "com.android.settings", "com.android.camera2",
    )
    val sampleSet = sampleOrder.toSet()
    val available = runCatching {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .asSequence().filter { it.activityInfo.packageName in sampleSet }
            .distinctBy { it.activityInfo.packageName }.associateBy { it.activityInfo.packageName }
    }.getOrDefault(emptyMap())
    val samples = sampleOrder.mapNotNull { available[it]?.activityInfo }.mapNotNull { info -> runCatching {
        val intent = pm.getLaunchIntentForPackage(info.packageName) ?: return@runCatching null
        val original = loadFactoryLauncherDrawable(context, pm, info)
        SelectorSample(info.packageName, info.loadLabel(pm).toString(), intent, original)
    }.getOrNull() }
    val guaranteedSamples = samples.take(8)
    val fallbackOriginal = runCatching { context.getDrawable(R.drawable.nexo_launcher_foreground) }.getOrNull()
        ?: android.graphics.drawable.ColorDrawable(android.graphics.Color.DKGRAY)
    val baseSamples = guaranteedSamples.ifEmpty {
        val systemIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        listOf(SelectorSample("android", "Android", systemIntent, fallbackOriginal))
    }
    // Every pack always exposes five preview icons, as required by the selector contract.
    val previewSamples = baseSamples.take(8).let { samples ->
        if (samples.size >= 8) samples else List(8) { index -> samples[index % samples.size] }
    }
    IconSelectorEntriesCache.previewSamples = previewSamples
    val systemEntry = IconSelectorEntry(
        id = "system", title = "Iconos originales", subtitle = "Iconos originales de Android y tus aplicaciones",
        legacyTheme = IconTheme.ORIGINAL, themeTitle = NexoTema.ORIGINAL.titulo,
        thumbnails = previewSamples.map { it.original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
    )
    val bundled = EmbeddedIconPackCatalog.packs.map { pack ->
        val theme = legacyThemeForEmbeddedStyle(pack.style)
        val matchingTheme = nexoThemeForEmbeddedStyle(pack.style)
        val themeTitle = matchingTheme?.titulo
        val thumbnails = previewSamples.map { app ->
            renderEmbeddedPackIcon(context, app.original, pack.style, app.packageName, app.label)
        }
        val subtitle = if (matchingTheme == null) "Liquid Glass · pack de íconos independiente; no cambia el tema activo"
            else "Integrado en NEXO · tema asociado: ${matchingTheme.titulo}"
        IconSelectorEntry(
            id = pack.style.id, title = pack.style.title, subtitle = subtitle,
            embeddedStyle = pack.style, legacyTheme = theme, themeTitle = themeTitle,
            thumbnails = thumbnails.ifEmpty { systemEntry.thumbnails }
        )
    }
    val external = if (includeExternal) adwRepository.installedPacks().mapNotNull { pack ->
        val images = previewSamples.map { app ->
            val resolved = adwRepository.resolveIcon(pack, app.intent, app.original)
            runCatching { resolved.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
                .getOrElse { app.original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
        }
        IconSelectorEntry(pack.id, pack.name, "Pack ADW instalado · ${pack.packageName}", adwPack = pack,
            thumbnails = images.ifEmpty { listOf(fallbackOriginal.toBitmap(96,96,Bitmap.Config.ARGB_8888).asImageBitmap()) })
    } else emptyList()
    val local = listOf(systemEntry) + bundled
    val combined = local + external
    IconSelectorEntriesCache.entries = combined
    if (includeExternal) IconSelectorEntriesCache.externalLoaded = true
    return combined
}

private data class SelectorSample(val packageName: String, val label: String, val intent: Intent, val original: android.graphics.drawable.Drawable)

private fun knownSelectorSample(context: Context, pm: PackageManager, packageName: String, fallbackLabel: String): SelectorSample? = runCatching {
    val appInfo = pm.getApplicationInfo(packageName, 0)
    val launch = pm.getLaunchIntentForPackage(packageName) ?: return@runCatching null
    val launcherInfo = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .firstOrNull { it.activityInfo.packageName == packageName }?.activityInfo ?: return@runCatching null
    val drawable = loadFactoryLauncherDrawable(context, pm, launcherInfo)
    val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(fallbackLabel)
    SelectorSample(packageName, label, launch, drawable)
}.getOrNull()

fun selectedIconSelectorId(context: Context, legacy: IconTheme): String {
    val external = IconSelectorStore.selectedAdwPackage(context)
    if (external != null) {
        if (IconPackRepository(context.packageManager).installedPacks().any { it.packageName == external }) return "adw:$external"
        IconSelectorStore.selectedEmbeddedId(context)?.let { return it }
        return embeddedStyleForLegacyPack(legacy)?.id ?: "system"
    }
    if (IconSelectorStore.hasManualSelection(context)) return IconSelectorStore.selectedId(context) ?: "system"
    IconSelectorStore.selectedEmbeddedId(context)?.let { return it }
    return embeddedStyleForLegacyPack(legacy)?.id ?: "system"
}

fun resolveSelectorThumbnail(
    context: Context,
    entry: IconSelectorEntry,
    packageName: String,
    label: String,
    intent: Intent,
    original: android.graphics.drawable.Drawable,
): ImageBitmap {
    entry.embeddedStyle?.let { return renderEmbeddedPackIcon(context, original, it, packageName, label) }
    val pack = entry.adwPack ?: return original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap()
    val resolved = runCatching { pack.loadIcon(intent) }.getOrNull() ?: original
    return runCatching { resolved.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
        .getOrElse { original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
}

fun legacyThemeForEmbeddedStyle(style: EmbeddedIconStyle): IconTheme = when (style) {
    EmbeddedIconStyle.ENAMEL_BLUE -> IconTheme.ENAMEL_BLUE
    EmbeddedIconStyle.LIQUID_GLASS -> IconTheme.LIQUID_GLASS
    EmbeddedIconStyle.DARK_GLASS -> IconTheme.GLASS_DARK
    else -> IconTheme.GLASS_WHITE
}


internal fun resolveEmbeddedStyleForSelection(context: Context, theme: IconTheme): EmbeddedIconStyle? =
    selectedEmbeddedStyle(context, theme)

private fun selectedEmbeddedStyle(context: Context, legacy: IconTheme): EmbeddedIconStyle? {
    val explicitAdw = IconSelectorStore.selectedAdwPackage(context)
    // Original means the system icon unless a different embedded pack or ADW is explicitly selected.
    if (legacy == IconTheme.ORIGINAL && IconSelectorStore.selectedEmbeddedId(context) == null) return null
    val external = explicitAdw
    if (external != null) {
        val available = IconPackRepository(context.packageManager).installedPacks().any { it.packageName == external }
        if (available) return null
    }
    if (IconSelectorStore.hasManualSelection(context)) {
        val selected = IconSelectorStore.selectedEmbeddedId(context)
        return canonicalNexoPackStyle(selected)
    }
    return embeddedStyleForLegacyPack(legacy)
}

private fun resolveSelectedAdwIcon(context: Context, intent: Intent, original: android.graphics.drawable.Drawable): Pair<ImageBitmap?, Boolean> {
    if (IconSelectorStore.selectedAdwPackage(context) == null) return null to false
    val resolved = IconSelectorStore.activeAdwIcon(context, intent, original) ?: original
    val bitmap = runCatching { resolved.toBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap() }
        .getOrElse { original.toBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap() }
    return bitmap to true
}
