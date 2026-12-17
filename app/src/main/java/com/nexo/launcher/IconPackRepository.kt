package com.nexo.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import cn.lalaki.iconpackmanager.IconPackManager

/** Stable identity and ADW reader for an installed icon pack. */
data class InstalledAdwIconPack internal constructor(
    val packageName: String,
    val name: String,
    internal val reader: IconPackManager.IconPack,
) {
    val id: String get() = "adw:$packageName"

    fun loadIcon(launchIntent: Intent): Drawable? =
        runCatching { reader.loadIcon(launchIntent) }.getOrNull()
}

/** Single source for discovering ADW packs and resolving their appfilter mappings. */
class IconPackRepository(private val packageManager: PackageManager) {
    private val reader by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { IconPackManager(packageManager) }

    fun installedPacks(forceReload: Boolean = false): List<InstalledAdwIconPack> =
        runCatching {
            reader.isSupportedIconPacks(forceReload)
                .map { InstalledAdwIconPack(it.packageName, it.name.toString(), it) }
                .distinctBy { it.packageName }
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())

    /** A missing ADW mapping must preserve the app's original launcher drawable. */
    fun resolveIcon(pack: InstalledAdwIconPack, launchIntent: Intent, original: Drawable): Drawable =
        pack.loadIcon(launchIntent) ?: original
}
