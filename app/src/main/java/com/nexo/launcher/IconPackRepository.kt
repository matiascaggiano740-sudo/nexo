package com.nexo.launcher

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap

/** One appfilter.xml mapping: which drawable in the pack represents an app. */
data class AdwIconMapping(val packageName: String, val component: String?, val drawableName: String)

/**
 * Self-contained ADW icon pack reader. Parses the pack's appfilter.xml and loads each mapped
 * drawable directly from the pack resources, so vector, adaptive and bitmap art render as drawn.
 */
class AdwPackReader internal constructor(
    private val packageManager: PackageManager,
    val packageName: String,
) {
    private val resources: Resources? = runCatching { packageManager.getResourcesForApplication(packageName) }.getOrNull()

    val mappings: List<AdwIconMapping> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { parseAppFilter() }

    private val byComponent: Map<String, String> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        mappings.mapNotNull { m -> m.component?.let { "${m.packageName}/$it" to m.drawableName } }.toMap()
    }
    private val byPackage: Map<String, String> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        mappings.filter { it.component == null }.associate { it.packageName to it.drawableName }
    }

    /** Diagnostics: every mapping declared in the pack appfilter. */
    fun getAllIconResources(): List<AdwIconMapping> = mappings

    /** Returns null when the pack has no icon for this app, so the caller keeps the real icon. */
    fun loadIcon(launchIntent: Intent): Drawable? {
        val res = resources ?: return null
        val component = resolveComponent(launchIntent) ?: return null
        val drawableName = byComponent["${component.packageName}/${component.className}"]
            ?: byPackage[component.packageName]
            ?: return null
        return loadDrawable(res, drawableName)
    }

    private fun resolveComponent(launchIntent: Intent): ComponentName? {
        launchIntent.component?.let { return it }
        return runCatching {
            packageManager.resolveActivity(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        }.getOrNull()?.let { ComponentName(it.packageName, it.name) }
    }

    private fun loadDrawable(res: Resources, rawName: String): Drawable? {
        val name = rawName.trim().removePrefix("@drawable/").removePrefix("@mipmap/")
        if (name.isEmpty()) return null
        val id = listOf("drawable", "mipmap").firstNotNullOfOrNull { type ->
            res.getIdentifier(name, type, packageName).takeIf { it != 0 }
        } ?: return null
        return runCatching { res.getDrawable(id, null) }.getOrNull()
    }

    private fun parseAppFilter(): List<AdwIconMapping> {
        val res = resources ?: return emptyList()
        val xmlId = runCatching { res.getIdentifier("appfilter", "xml", packageName) }.getOrDefault(0)
        if (xmlId == 0) return emptyList()
        val result = LinkedHashMap<String, AdwIconMapping>()
        runCatching {
            res.getXml(xmlId).use { parser ->
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG) {
                        val tag = parser.name?.lowercase().orEmpty()
                        if (tag == "item" || tag == "icon") {
                            val drawable = attr(parser, "drawable") ?: attr(parser, "icon") ?: ""
                            val componentRaw = attr(parser, "component")
                            val pkg = attr(parser, "package")?.trim().orEmpty()
                            val clsRaw = attr(parser, "class") ?: attr(parser, "activity") ?: attr(parser, "name")
                            if (drawable.isNotBlank()) {
                                val parsed = parseComponent(componentRaw, pkg, clsRaw)
                                if (parsed != null) {
                                    val (p, c) = parsed
                                    result.putIfAbsent("component:$p/$c", AdwIconMapping(p, c, drawable.trim()))
                                } else if (pkg.isNotEmpty()) {
                                    result.putIfAbsent("package:$pkg", AdwIconMapping(pkg, null, drawable.trim()))
                                }
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        return result.values.toList()
    }

    private fun parseComponent(rawComponent: String?, attrPackage: String, attrClass: String?): Pair<String, String>? {
        if (!rawComponent.isNullOrBlank()) {
            var text = rawComponent.trim()
            if (text.startsWith("ComponentInfo{") && text.endsWith("}")) {
                text = text.substring("ComponentInfo{".length, text.length - 1)
            }
            val parts = text.split("/", limit = 2)
            if (parts.size == 2) {
                val pkg = parts[0].trim()
                var cls = parts[1].trim()
                if (pkg.isNotEmpty() && cls.isNotEmpty()) {
                    if (cls.startsWith(".")) cls = pkg + cls
                    return pkg to cls
                }
            }
        }
        if (attrPackage.isNotEmpty() && !attrClass.isNullOrBlank()) {
            val cls = attrClass.trim()
            val looksLikeClass = cls.startsWith(".") || cls.contains(".")
            if (looksLikeClass) return attrPackage to if (cls.startsWith(".")) attrPackage + cls else cls
        }
        return null
    }

    private fun attr(parser: XmlPullParser, name: String): String? =
        parser.getAttributeValue(null, name) ?: run {
            var found: String? = null
            for (i in 0 until parser.attributeCount) {
                val attrName = parser.getAttributeName(i)?.substringAfter(':')
                if (attrName == name) { found = parser.getAttributeValue(i); break }
            }
            found
        }
}

/** Stable identity and ADW reader for an installed icon pack. */
data class InstalledAdwIconPack internal constructor(
    val packageName: String,
    val name: String,
    internal val reader: AdwPackReader,
) {
    val id: String get() = "adw:$packageName"

    fun loadIcon(launchIntent: Intent): Drawable? =
        runCatching { reader.loadIcon(launchIntent) }.getOrNull()
}

/** Discovers installed ADW-format icon packs and resolves their appfilter mappings. */
class IconPackRepository(private val packageManager: PackageManager) {

    fun installedPacks(forceReload: Boolean = false): List<InstalledAdwIconPack> {
        if (!forceReload) cachedPacks?.let { return it }
        val scanned = scanInstalledPacks()
        cachedPacks = scanned
        return scanned
    }

    /** A missing ADW mapping must preserve the app's original launcher drawable. */
    fun resolveIcon(pack: InstalledAdwIconPack, launchIntent: Intent, original: Drawable): Drawable =
        pack.loadIcon(launchIntent) ?: original

    private fun scanInstalledPacks(): List<InstalledAdwIconPack> = runCatching {
        val candidates = LinkedHashSet<String>()
        listOf(
            "org.adw.launcher.THEMES",
            "com.gau.go.launcherex.theme",
            "com.novalauncher.THEME",
            "ch.deletescape.lawnchair.ICONPACK",
        ).forEach { action ->
            runCatching { packageManager.queryIntentActivities(Intent(action), 0) }.getOrNull()
                ?.forEach { candidates += it.activityInfo.packageName }
        }
        runCatching { packageManager.getInstalledApplications(0) }.getOrNull()?.forEach { info ->
            if (info.packageName == "android") return@forEach
            val res = runCatching { packageManager.getResourcesForApplication(info) }.getOrNull() ?: return@forEach
            if (runCatching { res.getIdentifier("appfilter", "xml", info.packageName) }.getOrDefault(0) != 0) {
                candidates += info.packageName
            }
        }
        candidates.mapNotNull { pkg ->
            val reader = readerFor(pkg)
            if (reader.mappings.isEmpty()) return@mapNotNull null
            val label = runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
            InstalledAdwIconPack(pkg, label, reader)
        }.distinctBy { it.packageName }.sortedBy { it.name.lowercase() }
    }.getOrDefault(emptyList())

    private fun readerFor(packageName: String): AdwPackReader =
        readers.getOrPut(packageName) { AdwPackReader(packageManager, packageName) }

    companion object {
        @Volatile private var cachedPacks: List<InstalledAdwIconPack>? = null
        fun invalidateInstalledPacksCache() { cachedPacks = null }
        private val readers = ConcurrentHashMap<String, AdwPackReader>()
    }
}
