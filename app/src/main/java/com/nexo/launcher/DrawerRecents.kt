package com.nexo.launcher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import java.util.Locale
import java.text.Normalizer

internal const val RECENT_APPS_PREFERENCE = "recent_app_packages"
internal const val MAX_RECENT_APP_PACKAGES = 12
internal const val HIDDEN_APP_PACKAGES_PREFERENCE = "hidden_app_packages"

internal fun normalizedDrawerSearchText(text: String): String = Normalizer.normalize(
    text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD
).replace(Regex("\\p{M}+"), "")

internal fun readHiddenAppPackages(context: Context): Set<String> = context
    .getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    .getStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, emptySet())
    .orEmpty().toSet()

internal fun writeHiddenAppPackages(context: Context, packages: Set<String>): Boolean = context
    .getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    .edit().putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, packages.toSet()).commit()

internal data class DrawerAppEntry(val packageName: String, val label: String)

/** Keeps a small most-recently-launched-first history without querying device usage statistics. */
internal fun decodeRecentAppPackages(serialized: String?): List<String> =
    serialized.orEmpty().split('|')
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .take(MAX_RECENT_APP_PACKAGES)

internal fun encodeRecentAppPackages(packages: List<String>): String =
    packages.filter(String::isNotBlank).distinct().take(MAX_RECENT_APP_PACKAGES).joinToString("|")

internal fun updatedRecentAppPackages(
    current: List<String>,
    launchedPackage: String,
    limit: Int = MAX_RECENT_APP_PACKAGES
): List<String> {
    val packageName = launchedPackage.trim()
    if (packageName.isEmpty() || limit <= 0) return current.distinct().take(limit.coerceAtLeast(0))
    return (listOf(packageName) + current.filterNot { it == packageName })
        .distinct()
        .take(limit)
}

internal fun recordRecentAppLaunch(preferences: SharedPreferences, packageName: String): List<String> {
    val next = updatedRecentAppPackages(
        decodeRecentAppPackages(preferences.getString(RECENT_APPS_PREFERENCE, null)),
        packageName
    )
    preferences.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(next)).commit()
    return next
}

/** Search relevance is stable and never drops a match; recency only breaks relevance ties. */
internal fun rankDrawerAppEntries(
    entries: List<DrawerAppEntry>,
    query: String,
    recentPackages: List<String> = emptyList()
): List<DrawerAppEntry> {
    val normalizedQuery = normalizedDrawerSearchText(query)
    val recentOrder = recentPackages.withIndex().associate { it.value to it.index }
    if (normalizedQuery.isEmpty()) {
        return entries.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }
    return entries.asSequence()
        .filter { entry ->
            normalizedDrawerSearchText(entry.label).contains(normalizedQuery) ||
                normalizedDrawerSearchText(entry.packageName).contains(normalizedQuery)
        }
        .sortedWith(
            compareBy<DrawerAppEntry> { entry ->
                val label = normalizedDrawerSearchText(entry.label)
                val packageName = normalizedDrawerSearchText(entry.packageName)
                when {
                    label == normalizedQuery -> 0
                    label.startsWith(normalizedQuery) -> 1
                    label.split(Regex("[^\\p{L}\\p{N}]+"))
                        .any { it.startsWith(normalizedQuery) } -> 2
                    label.contains(normalizedQuery) -> 3
                    packageName.startsWith(normalizedQuery) -> 4
                    else -> 5
                }
            }
                .thenBy { recentOrder[it.packageName] ?: Int.MAX_VALUE }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
        )
        .toList()
}

internal const val LOCKED_APP_PACKAGES_PREFERENCE = "locked_app_packages"

internal fun readLockedAppPackages(context: Context): Set<String> = context
    .getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    .getStringSet(LOCKED_APP_PACKAGES_PREFERENCE, emptySet())
    .orEmpty().toSet()

internal fun writeLockedAppPackages(context: Context, packages: Set<String>): Boolean = context
    .getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    .edit().putStringSet(LOCKED_APP_PACKAGES_PREFERENCE, packages.toSet()).commit()

/** Contract for launch intents produced by PackageManager. Preserve the target app task; never clear it. */
internal fun launchIntentPreservesExistingTask(intent: Intent): Boolean =
    intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TASK == 0 &&
        intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP == 0

internal fun launchAppFromNexo(context: Context, app: AppItem, authenticatedUnlock: Boolean = false): Boolean {
    if (!authenticatedUnlock && app.pkg in readLockedAppPackages(context)) {
        android.widget.Toast.makeText(context, localizedUiText("App bloqueada", context), android.widget.Toast.LENGTH_SHORT).show()
        return false
    }
    if (!launchIntentPreservesExistingTask(app.intent)) return false
    if (BuildConfig.DEBUG) android.util.Log.i("NEXO_LAUNCH_DIAG", "request pkg=${app.pkg} label=${app.label} action=${app.intent.action} component=${app.intent.component} flags=0x${app.intent.flags.toString(16)}")
    return runCatching {
        context.startActivity(app.intent)
        recordRecentAppLaunch(
            context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE),
            app.pkg
        )
        if (BuildConfig.DEBUG) android.util.Log.i("NEXO_LAUNCH_DIAG", "accepted pkg=${app.pkg}")
        true
    }.onFailure { error -> if (BuildConfig.DEBUG) android.util.Log.e("NEXO_LAUNCH_DIAG", "rejected pkg=${app.pkg} intent=${app.intent}", error) }
        .getOrDefault(false)
}
