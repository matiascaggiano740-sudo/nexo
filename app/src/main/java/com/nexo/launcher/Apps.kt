package com.nexo.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ApplicationInfo
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppItem(val label: String, val pkg: String, val icon: ImageBitmap, val intent: Intent, val category: Int = ApplicationInfo.CATEGORY_UNDEFINED, val usesThemeAsset: Boolean = false)

/** Volatile diagnostics for instrumentation; does not retain additional bitmap references. */
internal object LauncherBitmapAudit {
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

fun loadApps(ctx: Context, theme: IconTheme = savedIconTheme(ctx)): List<AppItem> {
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
            val originalBitmap = iconArtworkBitmap(originalDrawable, theme)
            val themeResource = themedIconResource(theme, pkg)
            val themedIcon = themeResource?.let { decodeThemeIcon(ctx, it) }
            val icon = if (theme == IconTheme.ORIGINAL) themedIcon ?: originalBitmap.asImageBitmap()
                else themedIcon ?: fallbackThemedIcon(originalBitmap, theme, seed = pkg.hashCode().toLong(), preserveBrandColor = theme == IconTheme.ENAMEL_BLUE && pkg in setOf("com.android.chrome", "com.google.android.chrome")) ?: glassFallbackEmergency(theme)
            AppItem(ri.loadLabel(pm).toString(), pkg, icon, launch, ri.activityInfo.applicationInfo.category, theme != IconTheme.ORIGINAL)
        }.getOrNull() }
        .sortedBy { it.label.lowercase() }
        .toList()
        .also { loaded ->
            val bitmapBytes = loaded.sumOf { it.icon.asAndroidBitmap().byteCount.toLong() }
            android.util.Log.i("NEXO_MEMORY_AUDIT", "app_icons theme=$theme count=${loaded.size} retained_bitmap_bytes=$bitmapBytes")
        }
}

/** Teléfono, Mensajes y Cámara: las apps predeterminadas del sistema. */
fun loadSystemDock(ctx: Context, theme: IconTheme = savedIconTheme(ctx)): List<AppItem?> {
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
        val originalBitmap = iconArtworkBitmap(originalDrawable, theme)
        val themeResource = themedIconResource(theme, info.packageName)
        val themedIcon = themeResource?.let { decodeThemeIcon(ctx, it) }
        val icon = if (theme == IconTheme.ORIGINAL) themedIcon ?: originalBitmap.asImageBitmap()
            else themedIcon ?: fallbackThemedIcon(originalBitmap, theme, seed = info.packageName.hashCode().toLong(), preserveBrandColor = theme == IconTheme.ENAMEL_BLUE && info.packageName in setOf("com.android.chrome", "com.google.android.chrome")) ?: glassFallbackEmergency(theme)
        AppItem(info.loadLabel(pm).toString(), info.packageName, icon, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), usesThemeAsset = theme != IconTheme.ORIGINAL)
    }.getOrNull() }
}
