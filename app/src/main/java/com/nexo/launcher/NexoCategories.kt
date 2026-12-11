package com.nexo.launcher

fun nexoOfflineCategory(app: AppItem): String {
    val pkg = app.pkg.lowercase()
    if (pkg.contains("instagram") || pkg.contains("facebook") || pkg.contains("threads") || pkg.contains("tiktok")) return "Redes Sociales"
    if (pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("messenger")) return "Comunicación"
    if (pkg.contains("spotify") || pkg.contains("youtube") || pkg.contains("netflix")) return "Multimedia"
    if (pkg.contains("bank") || pkg.contains("banco") || pkg.contains("mercadopago") || pkg.contains("uala")) return "Finanzas"
    return when (app.category) {
        android.content.pm.ApplicationInfo.CATEGORY_SOCIAL -> "Redes Sociales"
        android.content.pm.ApplicationInfo.CATEGORY_GAME -> "Juegos"
        android.content.pm.ApplicationInfo.CATEGORY_MUSIC -> "Multimedia"
        android.content.pm.ApplicationInfo.CATEGORY_MAPS -> "Mapas y viajes"
        android.content.pm.ApplicationInfo.CATEGORY_NEWS -> "Noticias y lectura"
        android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productividad"
        else -> "Otras"
    }
}


fun drawerCategoryForApp(app: AppItem, manual: Map<String, String>, cached: Map<String, String>): String =
    manual[app.pkg]?.takeIf { it.isNotBlank() }
        ?: cached[app.pkg]?.takeIf { it.isNotBlank() }
        ?: nexoOfflineCategory(app)
