package com.nexo.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap, val intent: Intent, val category: Int = ApplicationInfo.CATEGORY_UNDEFINED, val usesThemeAsset: Boolean = false)

/** Volatile diagnostics for instrumentation; does not retain additional bitmap references. */
internal object LauncherBitmapAudit {
    @Volatile var lastDrop: String = "none"
    @Volatile var icons: String = "not-loaded"
    @Volatile var photo: String = "not-loaded"
    @Volatile var imageBitmapBytes: Long = 0L
}

/** Read the package's declared launcher resource directly, bypassing system monochrome/themed-icon substitution. */
private fun originalLauncherDrawable(pm: PackageManager, info: android.content.pm.ActivityInfo): android.graphics.drawable.Drawable {
    val resources=runCatching { pm.getResourcesForApplication(info.applicationInfo) }.getOrNull()
    val ids=listOf(info.icon,info.applicationInfo.icon).distinct().filter{it!=0}
    val original=ids.firstNotNullOfOrNull { id -> runCatching { resources?.getDrawable(id,null) }.getOrNull() }
        ?: info.loadIcon(pm)
    if(info.packageName!="com.android.chrome" || resources==null)return original
    fun chroma(drawable:android.graphics.drawable.Drawable):Int=runCatching {
        val sample=if(drawable is android.graphics.drawable.AdaptiveIconDrawable) drawable.foreground.toBitmap(96,96) else drawable.toBitmap(96,96)
        val pixels=IntArray(sample.width*sample.height);sample.getPixels(pixels,0,sample.width,0,0,sample.width,sample.height)
        pixels.count{c->android.graphics.Color.alpha(c)>80 && maxOf(android.graphics.Color.red(c),android.graphics.Color.green(c),android.graphics.Color.blue(c))-minOf(android.graphics.Color.red(c),android.graphics.Color.green(c),android.graphics.Color.blue(c))>28}
    }.getOrDefault(0)
    var best=original;var bestScore=chroma(original)
    // Android may expose Chrome's monochrome themed icon as the activity icon; probe only named launcher alternatives.
    val candidates=listOf("ic_launcher","ic_launcher_round","app_icon","chrome_app_icon","ic_launcher_product_logo","ic_launcher_color")
    for(name in candidates) for(type in listOf("mipmap","drawable")) {
        val id=runCatching{resources.getIdentifier(name,type,info.packageName)}.getOrDefault(0)
        if(id==0||id in ids)continue
        val candidate=runCatching{resources.getDrawable(id,null)}.getOrNull()?:continue
        val score=chroma(candidate)
        if(score>bestScore){best=candidate;bestScore=score}
    }
    return best
}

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
            val originalDrawable = originalLauncherDrawable(pm, ri.activityInfo)
            val originalBitmap = iconArtworkBitmap(originalDrawable, IconTheme.ORIGINAL)
            val external = if (honorManualSelection) resolveSelectedAdwIcon(ctx, launch, originalDrawable) else null to false
            val embedded = if (honorManualSelection) {
                if (external.second) null else selectedEmbeddedStyle(ctx, theme)
            } else embeddedStyleForLegacyPack(theme)
            val icon = external.first ?: embedded?.let { renderEmbeddedPackIcon(ctx, originalDrawable, it, pkg, ri.loadLabel(pm).toString()) } ?: originalBitmap.asImageBitmap()
            AppItem(ri.loadLabel(pm).toString(), pkg, icon, launch, ri.activityInfo.applicationInfo.category, theme != IconTheme.ORIGINAL)
        }.getOrNull() }
        .sortedBy { it.label.lowercase() }
        .toList()
        .also { loaded ->
            val bitmapBytes = loaded.sumOf { it.icon.asAndroidBitmap().byteCount.toLong() }
            android.util.Log.i("NEXO_MEMORY_AUDIT", "app_icons theme=$theme count=${loaded.size} retained_bitmap_bytes=$bitmapBytes")
        }
}

/** Launcher drawer art: preserve the app's native colors, remove adaptive light plates, and fit every mark on one black tile. */
fun loadDrawerColorApps(ctx: Context): List<AppItem> {
    val pm = ctx.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(main, 0)
        .asSequence()
        .filter { it.activityInfo.packageName != ctx.packageName }
        .distinctBy { it.activityInfo.packageName }
        .mapNotNull { ri -> runCatching {
            val pkg = ri.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg) ?: return@runCatching null
            val drawable = originalLauncherDrawable(pm, ri.activityInfo)
            val artwork = iconArtworkBitmap(drawable, IconTheme.GLASS_DARK)
            val size = 128
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(output)
            val radius = size * 0.25f
            canvas.drawRoundRect(android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius,
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK })
            val maxArtwork = size * 0.68f
            val scale = minOf(maxArtwork / artwork.width, maxArtwork / artwork.height)
            val width = artwork.width * scale
            val height = artwork.height * scale
            val left = (size - width) * 0.5f
            val top = (size - height) * 0.5f
            canvas.drawBitmap(artwork, null, android.graphics.RectF(left, top, left + width, top + height),
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
            artwork.recycle()
            AppItem(ri.loadLabel(pm).toString(), pkg, output.asImageBitmap(), launch,
                ri.activityInfo.applicationInfo.category, usesThemeAsset = false)
        }.getOrNull() }
        .sortedBy { it.label.lowercase() }
        .toList()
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
    return intents.map { intent -> runCatching {
        val ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) ?: return@runCatching null
        val info = ri.activityInfo
        val originalDrawable = originalLauncherDrawable(pm, info)
        val label = info.loadLabel(pm).toString()
        val originalBitmap = iconArtworkBitmap(originalDrawable, IconTheme.ORIGINAL)
        val external = if (honorManualSelection) resolveSelectedAdwIcon(ctx, intent, originalDrawable) else null to false
        val embedded = if (honorManualSelection) {
            if (external.second) null else selectedEmbeddedStyle(ctx, theme)
        } else embeddedStyleForLegacyPack(theme)
        val icon = external.first ?: embedded?.let { renderEmbeddedPackIcon(ctx, originalDrawable, it, info.packageName, label) } ?: originalBitmap.asImageBitmap()
        AppItem(label, info.packageName, icon, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), usesThemeAsset = theme != IconTheme.ORIGINAL)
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
    /** Persists phone Original, one of three reference treatments, or an installed ADW pack. */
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

/** Load real examples for every embedded and installed ADW entry; no empty tile placeholders. */
fun loadIconSelectorEntries(context: Context): List<IconSelectorEntry> {
    val pm = context.packageManager
    val adwRepository = IconPackRepository(pm)
    val installedAdw = adwRepository.installedPacks(forceReload = true)
    val activities = runCatching {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .asSequence().filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }.toList()
    }.getOrDefault(emptyList())
    val samples = activities.mapNotNull { info -> runCatching {
        val intent = pm.getLaunchIntentForPackage(info.activityInfo.packageName) ?: return@runCatching null
        val original = originalLauncherDrawable(pm, info.activityInfo)
        SelectorSample(info.activityInfo.packageName, info.loadLabel(pm).toString(), intent, original)
    }.getOrNull() }
    val guaranteedSamples = (samples + listOfNotNull(
        knownSelectorSample(pm, "com.android.settings", "Configuración"),
        knownSelectorSample(pm, "com.android.dialer", "Teléfono"),
        knownSelectorSample(pm, "com.android.camera2", "Cámara"),
    )).distinctBy { it.packageName }.take(12)
    val fallbackOriginal = runCatching { context.getDrawable(R.drawable.nexo_launcher_foreground) }.getOrNull()
        ?: android.graphics.drawable.ColorDrawable(android.graphics.Color.DKGRAY)
    val baseSamples = guaranteedSamples.ifEmpty {
        val systemIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        listOf(SelectorSample("android", "Android", systemIntent, fallbackOriginal))
    }
    // Every pack always exposes five preview icons, as required by the selector contract.
    val previewSamples = baseSamples.take(10).let { samples ->
        if (samples.size >= 8) samples else List(8) { index -> samples[index % samples.size] }
    }
    val systemEntry = IconSelectorEntry(
        id = "system", title = "Iconos originales", subtitle = "Iconos originales de Android y tus aplicaciones",
        legacyTheme = IconTheme.ORIGINAL, themeTitle = NexoTema.ORIGINAL.titulo,
        thumbnails = previewSamples.map { it.original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
    )
    val bundled = EmbeddedIconPackCatalog.packs.map { pack ->
        val theme = legacyThemeForEmbeddedStyle(pack.style)
        val matchingTheme = nexoThemeForEmbeddedStyle(pack.style)
        val themeTitle = matchingTheme?.titulo ?: theme.title
        val thumbnails = previewSamples.map { app ->
            renderEmbeddedPackIcon(context, app.original, pack.style, app.packageName, app.label)
        }
        IconSelectorEntry(
            id = pack.style.id, title = pack.style.title,
            subtitle = "Integrado en NEXO · tema asociado: $themeTitle",
            embeddedStyle = pack.style, legacyTheme = theme, themeTitle = themeTitle,
            thumbnails = thumbnails.ifEmpty { systemEntry.thumbnails }
        )
    }
    val external = installedAdw.mapNotNull { pack ->
        val images = previewSamples.map { app ->
            val resolved = adwRepository.resolveIcon(pack, app.intent, app.original)
            runCatching { resolved.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
                .getOrElse { app.original.toBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap() }
        }
        IconSelectorEntry(pack.id, pack.name, "Pack ADW instalado · ${pack.packageName}", adwPack = pack,
            thumbnails = images.ifEmpty { listOf(fallbackOriginal.toBitmap(96,96,Bitmap.Config.ARGB_8888).asImageBitmap()) })
    }
    return listOf(systemEntry) + bundled + external
}

private data class SelectorSample(val packageName: String, val label: String, val intent: Intent, val original: android.graphics.drawable.Drawable)

private fun knownSelectorSample(pm: PackageManager, packageName: String, fallbackLabel: String): SelectorSample? = runCatching {
    val appInfo = pm.getApplicationInfo(packageName, 0)
    val launch = pm.getLaunchIntentForPackage(packageName) ?: return@runCatching null
    val drawable = pm.getApplicationIcon(appInfo)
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
    EmbeddedIconStyle.DARK_GLASS -> IconTheme.GLASS_DARK
    else -> IconTheme.GLASS_WHITE
}


private fun selectedEmbeddedStyle(context: Context, legacy: IconTheme): EmbeddedIconStyle? {
    val external = IconSelectorStore.selectedAdwPackage(context)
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
