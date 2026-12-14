package com.nexo.launcher

internal fun nexoOfflineCategory(packageName: String, category: Int): String {
    val pkg = packageName.lowercase()
    if (pkg.contains("instagram") || pkg.contains("facebook") || pkg.contains("threads") || pkg.contains("tiktok")) return "Redes Sociales"
    if (pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("messenger")) return "Comunicación"
    if (pkg.contains("spotify") || pkg.contains("youtube") || pkg.contains("netflix")) return "Multimedia"
    if (pkg.contains("bank") || pkg.contains("banco") || pkg.contains("mercadopago") || pkg.contains("uala")) return "Finanzas"
    return when (category) {
        android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "Redes Sociales"
        android.content.pm.ApplicationInfo.CATEGORY_GAME -> "Juegos"
        android.content.pm.ApplicationInfo.CATEGORY_MAPS -> "Mapas y viajes"
        android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "Noticias y lectura"
        android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productividad"
        else -> "Otras"
    }
}

fun nexoOfflineCategory(app: AppItem): String = nexoOfflineCategory(app.pkg, app.category)


fun drawerCategoryForApp(app: AppItem, manual: Map<String, String>, cached: Map<String, String>): String =
    manual[app.pkg]?.takeIf { it.isNotBlank() }
        ?: cached[app.pkg]?.takeIf { it.isNotBlank() }
        ?: nexoOfflineCategory(app)
