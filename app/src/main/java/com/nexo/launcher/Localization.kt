package com.nexo.launcher

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

/** UI translations for the launcher. App names and user-provided content are intentionally untouched. */
internal fun localizeUiText(text: String, language: String): String {
    val lang = language.substringBefore('-').lowercase()
    val exact = (translations[lang].orEmpty() + supplementalTranslations[lang].orEmpty() + extraTranslations[lang].orEmpty() + settingsTranslations[lang].orEmpty())[text]
    if (exact != null) return exact
    val page = Regex("^Página (\\d+)$").matchEntire(text)
    if (page != null) return when (lang) {
        "en" -> "Page ${page.groupValues[1]}"
        "it" -> "Pagina ${page.groupValues[1]}"
        "fr" -> "Page ${page.groupValues[1]}"
        "ko" -> "페이지 ${page.groupValues[1]}"
        "ja" -> "ページ ${page.groupValues[1]}"
        else -> text
    }
    val screen = Regex("^Pantalla (\\d+)$").matchEntire(text)
    if (screen != null) return when (lang) {
        "en" -> "Screen ${screen.groupValues[1]}"
        "it" -> "Schermata ${screen.groupValues[1]}"
        "fr" -> "Écran ${screen.groupValues[1]}"
        "ko" -> "화면 ${screen.groupValues[1]}"
        "ja" -> "画面 ${screen.groupValues[1]}"
        else -> text
    }
    val count = Regex("^(\\d+) resultado(s?)$").matchEntire(text)
    if (count != null) {
        val n = count.groupValues[1]
        return when (lang) {
            "en" -> "$n result${if (n == "1") "" else "s"}"
            "it" -> "$n risultat${if (n == "1") "o" else "i"}"
            "fr" -> "$n résultat${if (n == "1") "" else "s"}"
            "ko" -> "결과 ${n}개"
            "ja" -> "検索結果 ${n}件"
            else -> text
        }
    }
    val version = Regex("^Versión (.+) · código (.+)$").matchEntire(text)
    if (version != null) return when (lang) {
        "en" -> "Version ${version.groupValues[1]} · build ${version.groupValues[2]}"
        "it" -> "Versione ${version.groupValues[1]} · codice ${version.groupValues[2]}"
        "fr" -> "Version ${version.groupValues[1]} · code ${version.groupValues[2]}"
        "ko" -> "버전 ${version.groupValues[1]} · 코드 ${version.groupValues[2]}"
        "ja" -> "バージョン ${version.groupValues[1]} · コード ${version.groupValues[2]}"
        else -> text
    }
    val installed = Regex("^Versión instalada: (.+)$").matchEntire(text)
    if (installed != null) return when (lang) {
        "en" -> "Installed version: ${installed.groupValues[1]}"
        "it" -> "Versione installata: ${installed.groupValues[1]}"
        "fr" -> "Version installée : ${installed.groupValues[1]}"
        "ko" -> "설치된 버전: ${installed.groupValues[1]}"
        "ja" -> "インストール済みバージョン: ${installed.groupValues[1]}"
        else -> text
    }
    val emptyPage = Regex("^¿Borrar página (\\d+)\\?$").matchEntire(text)
    if (emptyPage != null) return when (lang) {
        "en" -> "Delete page ${emptyPage.groupValues[1]}?"
        "it" -> "Eliminare la pagina ${emptyPage.groupValues[1]}?"
        "fr" -> "Supprimer la page ${emptyPage.groupValues[1]} ?"
        "ko" -> "${emptyPage.groupValues[1]}페이지를 삭제할까요?"
        "ja" -> "${emptyPage.groupValues[1]}ページを削除しますか？"
        else -> text
    }
    val pageCount = Regex("^Esta página contiene (\\d+) aplicación\\(es\\) y (\\d+) widget\\(s\\)\\. Se quitarán junto con la página\\.$").matchEntire(text)
    if (pageCount != null) {
        val apps = pageCount.groupValues[1].toInt()
        val widgets = pageCount.groupValues[2].toInt()
        return when (lang) {
            "en" -> "This page contains $apps app${if (apps == 1) "" else "s"} and $widgets widget${if (widgets == 1) "" else "s"}. They will be removed with the page."
            "it" -> "Questa pagina contiene $apps app e $widgets widget. Verranno rimossi insieme alla pagina."
            "fr" -> "Cette page contient $apps application${if (apps == 1) "" else "s"} et $widgets widget${if (widgets == 1) "" else "s"}. Ils seront supprimés avec la page."
            "ko" -> "이 페이지에는 앱 ${apps}개와 위젯 ${widgets}개가 있습니다. 페이지와 함께 삭제됩니다."
            "ja" -> "このページにはアプリが${apps}個、ウィジェットが${widgets}個あります。ページと一緒に削除されます。"
            else -> text
        }
    }
    val preview = Regex("^Vista previa en Inicio: ([0-9.]+) dp · texto ([0-9.]+) sp$").matchEntire(text)
    if (preview != null) return when (lang) {
        "en" -> "Home preview: ${preview.groupValues[1]} dp · label ${preview.groupValues[2]} sp"
        "it" -> "Anteprima Home: ${preview.groupValues[1]} dp · testo ${preview.groupValues[2]} sp"
        "fr" -> "Aperçu de l'accueil : ${preview.groupValues[1]} dp · texte ${preview.groupValues[2]} sp"
        "ko" -> "홈 미리보기: ${preview.groupValues[1]} dp · 라벨 ${preview.groupValues[2]} sp"
        "ja" -> "ホームのプレビュー：${preview.groupValues[1]} dp · ラベル ${preview.groupValues[2]} sp"
        else -> text
    }
    val options = Regex("^(\\d+) opci[oó]n(?:es)?$", RegexOption.IGNORE_CASE).matchEntire(text)
    if (options != null) {
        val n = options.groupValues[1]
        return when (lang) {
            "en" -> "$n option${if (n == "1") "" else "s"}"
            "it" -> "$n opzion${if (n == "1") "e" else "i"}"
            "fr" -> "$n option${if (n == "1") "" else "s"}"
            "ko" -> "옵션 ${n}개"
            "ja" -> "オプション${n}件"
            else -> text
        }
    }
    val published = Regex("^Publicada: (.+)$").matchEntire(text)
    if (published != null) return when (lang) {
        "en" -> "Published: ${published.groupValues[1]}"
        "it" -> "Pubblicata: ${published.groupValues[1]}"
        "fr" -> "Publiée : ${published.groupValues[1]}"
        "ko" -> "게시일: ${published.groupValues[1]}"
        "ja" -> "公開日: ${published.groupValues[1]}"
        else -> text
    }
    val deletePage = Regex("^Borrar página (\\d+)$").matchEntire(text)
    if (deletePage != null) return when (lang) {
        "en" -> "Delete page ${deletePage.groupValues[1]}"
        "it" -> "Elimina pagina ${deletePage.groupValues[1]}"
        "fr" -> "Supprimer la page ${deletePage.groupValues[1]}"
        "ko" -> "${deletePage.groupValues[1]}페이지 삭제"
        "ja" -> "ページ${deletePage.groupValues[1]}を削除"
        else -> text
    }
    val pageSummary = Regex("^Página (\\d+)(, seleccionada)? · (\\d+) apps · (\\d+) widgets$").matchEntire(text)
    if (pageSummary != null) {
        val n = pageSummary.groupValues[1]
        val selected = pageSummary.groupValues[2].isNotEmpty()
        val apps = pageSummary.groupValues[3]
        val widgets = pageSummary.groupValues[4]
        return when (lang) {
            "en" -> "Page $n${if (selected) ", selected" else ""} · $apps apps · $widgets widgets"
            "it" -> "Pagina $n${if (selected) ", selezionata" else ""} · $apps app · $widgets widget"
            "fr" -> "Page $n${if (selected) ", sélectionnée" else ""} · $apps applications · $widgets widgets"
            "ko" -> "${n}페이지${if (selected) " (선택됨)" else ""} · 앱 ${apps}개 · 위젯 ${widgets}개"
            "ja" -> "ページ${n}${if (selected) "（選択中）" else ""} · アプリ${apps}件 · ウィジェット${widgets}件"
            else -> text
        }
    }
    val moving = Regex("^Moviendo (.+)$").matchEntire(text)
    if (moving != null) return when (lang) {
        "en" -> "Moving ${moving.groupValues[1]}"
        "it" -> "Spostamento di ${moving.groupValues[1]}"
        "fr" -> "Déplacement de ${moving.groupValues[1]}"
        "ko" -> "${moving.groupValues[1]} 이동 중"
        "ja" -> "${moving.groupValues[1]}を移動中"
        else -> text
    }
    val widgetPreview = Regex("^Vista previa de (.+)$").matchEntire(text)
    if (widgetPreview != null) return when (lang) {
        "en" -> "Preview of ${widgetPreview.groupValues[1]}"
        "it" -> "Anteprima di ${widgetPreview.groupValues[1]}"
        "fr" -> "Aperçu de ${widgetPreview.groupValues[1]}"
        "ko" -> "${widgetPreview.groupValues[1]} 미리보기"
        "ja" -> "${widgetPreview.groupValues[1]}のプレビュー"
        else -> text
    }
    val pageNavigation = Regex("^Ir a la página (\\d+)(, seleccionada)?$").matchEntire(text)
    if (pageNavigation != null) {
        val n = pageNavigation.groupValues[1]
        val selected = pageNavigation.groupValues[2].isNotEmpty()
        return when (lang) {
            "en" -> "Go to page $n${if (selected) ", selected" else ""}"
            "it" -> "Vai alla pagina $n${if (selected) ", selezionata" else ""}"
            "fr" -> "Aller à la page $n${if (selected) ", sélectionnée" else ""}"
            "ko" -> "${n}페이지로 이동${if (selected) " (선택됨)" else ""}"
            "ja" -> "ページ${n}に移動${if (selected) "（選択中）" else ""}"
            else -> text
        }
    }
    val removeApp = Regex("^Quitar (.+) de la página (\\d+)$").matchEntire(text)
    if (removeApp != null) return when (lang) {
        "en" -> "Remove ${removeApp.groupValues[1]} from page ${removeApp.groupValues[2]}"
        "it" -> "Rimuovi ${removeApp.groupValues[1]} dalla pagina ${removeApp.groupValues[2]}"
        "fr" -> "Retirer ${removeApp.groupValues[1]} de la page ${removeApp.groupValues[2]}"
        "ko" -> "${removeApp.groupValues[1]} 앱을 ${removeApp.groupValues[2]}페이지에서 삭제"
        "ja" -> "${removeApp.groupValues[1]}をページ${removeApp.groupValues[2]}から削除"
        else -> text
    }
    val httpError = Regex("^El servidor respondió HTTP (\\d+)$").matchEntire(text)
    if (httpError != null) return when (lang) {
        "en" -> "The server returned HTTP ${httpError.groupValues[1]}"
        "it" -> "Il server ha risposto HTTP ${httpError.groupValues[1]}"
        "fr" -> "Le serveur a répondu HTTP ${httpError.groupValues[1]}"
        "ko" -> "서버 응답: HTTP ${httpError.groupValues[1]}"
        "ja" -> "サーバー応答：HTTP ${httpError.groupValues[1]}"
        else -> text
    }
    val downloadFailure = Regex("^Falló la descarga \\(código (.+)\\)$").matchEntire(text)
    if (downloadFailure != null) return when (lang) {
        "en" -> "Download failed (code ${downloadFailure.groupValues[1]})"
        "it" -> "Download non riuscito (codice ${downloadFailure.groupValues[1]})"
        "fr" -> "Échec du téléchargement (code ${downloadFailure.groupValues[1]})"
        "ko" -> "다운로드 실패 (코드 ${downloadFailure.groupValues[1]})"
        "ja" -> "ダウンロードに失敗しました（コード ${downloadFailure.groupValues[1]}）"
        else -> text
    }
    val updateTitle = Regex("^Actualización de NEXO (.+)$").matchEntire(text)
    if (updateTitle != null) return when (lang) {
        "en" -> "NEXO update ${updateTitle.groupValues[1]}"
        "it" -> "Aggiornamento NEXO ${updateTitle.groupValues[1]}"
        "fr" -> "Mise à jour NEXO ${updateTitle.groupValues[1]}"
        "ko" -> "NEXO 업데이트 ${updateTitle.groupValues[1]}"
        "ja" -> "NEXOアップデート ${updateTitle.groupValues[1]}"
        else -> text
    }
    val updateCode = Regex("^Actualización instalada\\. NEXO está en versionCode (\\d+)\\.$").matchEntire(text)
    if (updateCode != null) return when (lang) {
        "en" -> "Update installed. NEXO is on version code ${updateCode.groupValues[1]}."
        "it" -> "Aggiornamento installato. NEXO è alla versione codice ${updateCode.groupValues[1]}."
        "fr" -> "Mise à jour installée. NEXO est à la version code ${updateCode.groupValues[1]}."
        "ko" -> "업데이트 설치 완료. NEXO 버전 코드: ${updateCode.groupValues[1]}."
        "ja" -> "アップデートをインストールしました。NEXOのバージョンコードは${updateCode.groupValues[1]}です。"
        else -> text
    }
    return text
}

internal fun localizeUiText(text: String, context: android.content.Context): String =
    localizeUiText(text, context.resources.configuration.locales[0]?.language ?: "es")

internal fun localizedUiText(text: String, context: android.content.Context): String =
    localizeUiText(text, context)

@Composable
internal fun localizeUiText(text: String): String {
    val configuration = LocalConfiguration.current
    val language = configuration.locales[0]?.toLanguageTag() ?: "es"
    return localizeUiText(text, language)
}

@Composable
internal fun localizedUiText(text: String): String = localizeUiText(text)

private val translations: Map<String, Map<String, String>> = mapOf(
    "en" to mapOf(
        "Accesos del inicio" to "Home shortcuts", "Agregar  +" to "Add  +",
        "Al borrar una página también se quitan sus apps y widgets." to "Deleting a page also removes its apps and widgets.",
        "Aplicaciones" to "Apps", "Borrar" to "Delete", "Borrar página" to "Delete page",
        "Buscar" to "Search", "Buscar aplicaciones" to "Search apps", "Buscar app o widget" to "Search apps or widgets",
        "Cancelar" to "Cancel", "Cargando clima..." to "Loading weather...", "Cerrar" to "Close",
        "Configurar inicio" to "Set up Home", "Editar carpeta" to "Edit folder", "Efectos del fondo" to "Wallpaper effects",
        "Ej: Buenos Aires" to "E.g. London", "Elegir foto de la galería" to "Choose a photo from Gallery",
        "Elegí algo útil y dale tu lugar en la pantalla." to "Choose something useful and give it a place on your screen.",
        "Elegí las apps y ordená las seleccionadas con las flechas." to "Choose apps and arrange them with the arrows.",
        "Escribí para buscar entre todas las aplicaciones." to "Type to search all apps.",
        "Estilo de iconos" to "Icon style", "Exportar archivo" to "Export file",
        "Frase (vacía para quitar)" to "Quote (leave blank to remove)", "Guardar" to "Save", "Importar" to "Import",
        "La app no ofrece imagen previa" to "This app doesn't provide a preview image",
        "La página está vacía. ¿Querés eliminarla?" to "This page is empty. Do you want to delete it?",
        "Las apps que abras desde NEXO aparecerán aquí." to "Apps you open from NEXO will appear here.",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Your Drive images take priority. Apps without their own image are generated in the same style from their original icon, so none keep the POCO original.",
        "Listo" to "Done", "Mover" to "Move", "NEXO  /  INICIO" to "NEXO  /  HOME",
        "No encontramos ese widget" to "We couldn't find that widget", "No se encontraron aplicaciones" to "No apps found",
        "No se pudo mostrar este widget. Quitalo y volvé a agregarlo." to "This widget couldn't be displayed. Remove it and add it again.",
        "Nombre" to "Name", "Nueva carpeta" to "New folder", "Organizar aplicaciones" to "Organize apps",
        "Personalizá tu espacio" to "Make your space yours", "Probá con el nombre de la app." to "Try the app name.",
        "Probá con otro nombre o parte del nombre." to "Try another name or part of a name.", "Página" to "Page",
        "Páginas de inicio" to "Home pages", "Quitar de inicio" to "Remove from Home", "Respaldo de NEXO" to "NEXO backup", "Restaurar" to "Restore",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "Your Home layout, folders, dock, city, quote, card image, manual categories, and current widgets will be replaced. Widgets not in the backup will be removed. Any widgets unavailable on this phone must be added and set up again.",
        "Soltá para quitar" to "Drop to remove", "Toca para elegir tu ciudad" to "Tap to choose your city", "Todo" to "All",
        "Tu ciudad" to "Your city", "Tu tarjeta" to "Your card", "Tus aplicaciones, ordenadas para encontrarlas rápido" to "Your apps, organized for quick access",
        "Vista previa" to "Preview", "Widgets" to "Widgets", "¿Restaurar este respaldo?" to "Restore this backup?",
        "Actualizaciones de NEXO" to "NEXO updates", "Actualizar ahora" to "Update now",
        "Agrandá o achicá iconos y nombres juntos." to "Resize icons and labels together.", "Ajustes" to "Settings",
        "Buscar actualizaciones" to "Check for updates", "Continuar instalación" to "Continue installation",
        "La vista previa aparece cuando hay aplicaciones disponibles." to "The preview appears when apps are available.",
        "Los permisos de Android se solicitan solo cuando activás una función que los necesita." to "Android permissions are requested only when you enable a feature that needs them.",
        "Más chicos" to "Smaller", "Más grandes" to "Larger", "Tamaño de iconos" to "Icon size",
        "Tu inicio, a tu manera." to "Your Home, your way.",
        "Tu inicio, a tu manera." to "Your Home, your way."
    ),
    "it" to mapOf(
        "Accesos del inicio" to "Scorciatoie Home", "Agregar  +" to "Aggiungi  +",
        "Al borrar una página también se quitan sus apps y widgets." to "Eliminando una pagina si rimuovono anche app e widget.",
        "Aplicaciones" to "App", "Borrar" to "Elimina", "Borrar página" to "Elimina pagina",
        "Buscar" to "Cerca", "Buscar aplicaciones" to "Cerca app", "Buscar app o widget" to "Cerca app o widget",
        "Cancelar" to "Annulla", "Cargando clima..." to "Caricamento meteo...", "Cerrar" to "Chiudi",
        "Configurar inicio" to "Configura Home", "Editar carpeta" to "Modifica cartella", "Efectos del fondo" to "Effetti dello sfondo",
        "Ej: Buenos Aires" to "Es.: Roma", "Elegir foto de la galería" to "Scegli una foto dalla galleria",
        "Elegí algo útil y dale tu lugar en la pantalla." to "Scegli qualcosa di utile e dagli un posto sullo schermo.",
        "Elegí las apps y ordená las seleccionadas con las flechas." to "Scegli le app e disponile con le frecce.",
        "Escribí para buscar entre todas las aplicaciones." to "Digita per cercare tra tutte le app.",
        "Estilo de iconos" to "Stile delle icone", "Exportar archivo" to "Esporta file",
        "Frase (vacía para quitar)" to "Frase (vuoto per rimuoverla)", "Guardar" to "Salva", "Importar" to "Importa",
        "La app no ofrece imagen previa" to "L'app non offre un'anteprima", "La página está vacía. ¿Querés eliminarla?" to "La pagina è vuota. Vuoi eliminarla?",
        "Las apps que abras desde NEXO aparecerán aquí." to "Le app che apri da NEXO appariranno qui.",
        "Listo" to "Fatto", "Mover" to "Sposta", "NEXO  /  INICIO" to "NEXO  /  HOME",
        "No encontramos ese widget" to "Widget non trovato", "No se encontraron aplicaciones" to "Nessuna app trovata",
        "No se pudo mostrar este widget. Quitalo y volvé a agregarlo." to "Impossibile mostrare il widget. Rimuovilo e aggiungilo di nuovo.",
        "Nombre" to "Nome", "Nueva carpeta" to "Nuova cartella", "Organizar aplicaciones" to "Organizza app",
        "Personalizá tu espacio" to "Personalizza il tuo spazio", "Probá con el nombre de la app." to "Prova con il nome dell'app.",
        "Probá con otro nombre o parte del nombre." to "Prova un altro nome o una parte del nome.", "Página" to "Pagina",
        "Páginas de inicio" to "Pagine Home", "Quitar de inicio" to "Rimuovi dalla Home", "Respaldo de NEXO" to "Backup NEXO", "Restaurar" to "Ripristina",
        "Soltá para quitar" to "Rilascia per rimuovere", "Toca para elegir tu ciudad" to "Tocca per scegliere la città", "Todo" to "Tutto",
        "Tu ciudad" to "La tua città", "Tu tarjeta" to "La tua scheda", "Tus aplicaciones, ordenadas para encontrarlas rápido" to "Le tue app, organizzate per trovarle subito",
        "Vista previa" to "Anteprima", "Widgets" to "Widget", "¿Restaurar este respaldo?" to "Ripristinare questo backup?",
        "Actualizaciones de NEXO" to "Aggiornamenti NEXO", "Actualizar ahora" to "Aggiorna ora",
        "Agrandá o achicá iconos y nombres juntos." to "Ridimensiona insieme icone e nomi.", "Ajustes" to "Impostazioni",
        "Buscar actualizaciones" to "Cerca aggiornamenti", "Continuar instalación" to "Continua installazione",
        "La vista previa aparece cuando hay aplicaciones disponibles." to "L'anteprima appare quando sono disponibili delle app.",
        "Los permisos de Android se solicitan solo cuando activás una función que los necesita." to "Android richiede i permessi solo quando attivi una funzione che ne ha bisogno.",
        "Más chicos" to "Più piccoli", "Más grandes" to "Più grandi", "Tamaño de iconos" to "Dimensione icone",
        "Tu inicio, a tu manera." to "La tua Home, a modo tuo."
    ),
    "fr" to mapOf(
        "Accesos del inicio" to "Raccourcis de l'accueil", "Agregar  +" to "Ajouter  +",
        "Al borrar una página también se quitan sus apps y widgets." to "Supprimer une page supprime aussi ses applications et widgets.",
        "Aplicaciones" to "Applications", "Borrar" to "Supprimer", "Borrar página" to "Supprimer la page",
        "Buscar" to "Rechercher", "Buscar aplicaciones" to "Rechercher des applications", "Buscar app o widget" to "Rechercher une application ou un widget",
        "Cancelar" to "Annuler", "Cargando clima..." to "Chargement de la météo...", "Cerrar" to "Fermer",
        "Configurar inicio" to "Configurer l'accueil", "Editar carpeta" to "Modifier le dossier", "Efectos del fondo" to "Effets du fond d'écran",
        "Ej: Buenos Aires" to "Ex. : Paris", "Elegir foto de la galería" to "Choisir une photo de la galerie",
        "Elegí algo útil y dale tu lugar en la pantalla." to "Choisissez quelque chose d'utile et donnez-lui sa place à l'écran.",
        "Elegí las apps y ordená las seleccionadas con las flechas." to "Choisissez des applications et organisez-les avec les flèches.",
        "Escribí para buscar entre todas las aplicaciones." to "Saisissez un nom pour rechercher parmi toutes les applications.",
        "Estilo de iconos" to "Style des icônes", "Exportar archivo" to "Exporter le fichier",
        "Frase (vacía para quitar)" to "Citation (laisser vide pour supprimer)", "Guardar" to "Enregistrer", "Importar" to "Importer",
        "La app no ofrece imagen previa" to "L'application ne propose pas d'aperçu", "La página está vacía. ¿Querés eliminarla?" to "Cette page est vide. Voulez-vous la supprimer ?",
        "Las apps que abras desde NEXO aparecerán aquí." to "Les applications ouvertes depuis NEXO apparaîtront ici.",
        "Listo" to "Terminé", "Mover" to "Déplacer", "NEXO  /  INICIO" to "NEXO  /  ACCUEIL",
        "No encontramos ese widget" to "Widget introuvable", "No se encontraron aplicaciones" to "Aucune application trouvée",
        "No se pudo mostrar este widget. Quitalo y volvé a agregarlo." to "Impossible d'afficher ce widget. Supprimez-le puis ajoutez-le à nouveau.",
        "Nombre" to "Nom", "Nueva carpeta" to "Nouveau dossier", "Organizar aplicaciones" to "Organiser les applications",
        "Personalizá tu espacio" to "Personnalisez votre espace", "Probá con el nombre de la app." to "Essayez le nom de l'application.",
        "Probá con otro nombre o parte del nombre." to "Essayez un autre nom ou une partie du nom.", "Página" to "Page",
        "Páginas de inicio" to "Pages d'accueil", "Quitar de inicio" to "Retirer de l'accueil", "Respaldo de NEXO" to "Sauvegarde NEXO", "Restaurar" to "Restaurer",
        "Soltá para quitar" to "Relâchez pour supprimer", "Toca para elegir tu ciudad" to "Touchez pour choisir votre ville", "Todo" to "Tout",
        "Tu ciudad" to "Votre ville", "Tu tarjeta" to "Votre carte", "Tus aplicaciones, ordenadas para encontrarlas rápido" to "Vos applications, organisées pour les retrouver rapidement",
        "Vista previa" to "Aperçu", "Widgets" to "Widgets", "¿Restaurar este respaldo?" to "Restaurer cette sauvegarde ?",
        "Actualizaciones de NEXO" to "Mises à jour de NEXO", "Actualizar ahora" to "Mettre à jour maintenant",
        "Agrandá o achicá iconos y nombres juntos." to "Redimensionnez ensemble les icônes et leurs noms.", "Ajustes" to "Paramètres",
        "Buscar actualizaciones" to "Rechercher des mises à jour", "Continuar instalación" to "Continuer l'installation",
        "La vista previa aparece cuando hay aplicaciones disponibles." to "L'aperçu s'affiche lorsque des applications sont disponibles.",
        "Los permisos de Android se solicitan solo cuando activás una función que los necesita." to "Android ne demande des autorisations que lorsque vous activez une fonction qui en a besoin.",
        "Más chicos" to "Plus petits", "Más grandes" to "Plus grands", "Tamaño de iconos" to "Taille des icônes",
        "Tu inicio, a tu manera." to "Votre accueil, à votre façon."
    ),
    "ko" to mapOf(
        "Accesos del inicio" to "홈 바로가기", "Agregar  +" to "추가  +",
        "Al borrar una página también se quitan sus apps y widgets." to "페이지를 삭제하면 앱과 위젯도 함께 삭제됩니다.",
        "Aplicaciones" to "앱", "Borrar" to "삭제", "Borrar página" to "페이지 삭제",
        "Buscar" to "검색", "Buscar aplicaciones" to "앱 검색", "Buscar app o widget" to "앱 또는 위젯 검색",
        "Cancelar" to "취소", "Cargando clima..." to "날씨 불러오는 중...", "Cerrar" to "닫기",
        "Configurar inicio" to "홈 설정", "Editar carpeta" to "폴더 편집", "Efectos del fondo" to "배경화면 효과",
        "Ej: Buenos Aires" to "예: 서울", "Elegir foto de la galería" to "갤러리에서 사진 선택",
        "Elegí algo útil y dale tu lugar en la pantalla." to "유용한 항목을 골라 홈 화면에 배치하세요.",
        "Elegí las apps y ordená las seleccionadas con las flechas." to "앱을 선택하고 화살표로 순서를 정하세요.",
        "Escribí para buscar entre todas las aplicaciones." to "입력하여 전체 앱을 검색하세요.",
        "Estilo de iconos" to "아이콘 스타일", "Exportar archivo" to "파일 내보내기",
        "Frase (vacía para quitar)" to "문구 (비우면 삭제)", "Guardar" to "저장", "Importar" to "가져오기",
        "La app no ofrece imagen previa" to "이 앱은 미리보기를 제공하지 않습니다", "La página está vacía. ¿Querés eliminarla?" to "페이지가 비어 있습니다. 삭제할까요?",
        "Las apps que abras desde NEXO aparecerán aquí." to "NEXO에서 연 앱이 여기에 표시됩니다.",
        "Listo" to "완료", "Mover" to "이동", "NEXO  /  INICIO" to "NEXO  /  홈",
        "No encontramos ese widget" to "위젯을 찾을 수 없습니다", "No se encontraron aplicaciones" to "앱을 찾을 수 없습니다",
        "No se pudo mostrar este widget. Quitalo y volvé a agregarlo." to "위젯을 표시할 수 없습니다. 삭제한 뒤 다시 추가하세요.",
        "Nombre" to "이름", "Nueva carpeta" to "새 폴더", "Organizar aplicaciones" to "앱 정리",
        "Personalizá tu espacio" to "나만의 공간 꾸미기", "Probá con el nombre de la app." to "앱 이름을 입력해 보세요.",
        "Probá con otro nombre o parte del nombre." to "다른 이름이나 이름의 일부를 입력해 보세요.", "Página" to "페이지",
        "Páginas de inicio" to "홈 페이지", "Quitar de inicio" to "홈에서 삭제", "Respaldo de NEXO" to "NEXO 백업", "Restaurar" to "복원",
        "Soltá para quitar" to "놓아서 삭제", "Toca para elegir tu ciudad" to "탭하여 도시 선택", "Todo" to "전체",
        "Tu ciudad" to "내 도시", "Tu tarjeta" to "내 카드", "Tus aplicaciones, ordenadas para encontrarlas rápido" to "앱을 빠르게 찾을 수 있도록 정리합니다",
        "Vista previa" to "미리보기", "Widgets" to "위젯", "¿Restaurar este respaldo?" to "이 백업을 복원할까요?",
        "Actualizaciones de NEXO" to "NEXO 업데이트", "Actualizar ahora" to "지금 업데이트",
        "Agrandá o achicá iconos y nombres juntos." to "아이콘과 이름 크기를 함께 조절합니다.", "Ajustes" to "설정",
        "Buscar actualizaciones" to "업데이트 확인", "Continuar instalación" to "설치 계속",
        "La vista previa aparece cuando hay aplicaciones disponibles." to "앱을 사용할 수 있으면 미리보기가 표시됩니다.",
        "Los permisos de Android se solicitan solo cuando activás una función que los necesita." to "필요한 기능을 켤 때만 Android 권한을 요청합니다.",
        "Más chicos" to "작게", "Más grandes" to "크게", "Tamaño de iconos" to "아이콘 크기",
        "Tu inicio, a tu manera." to "나만의 홈 화면."
    ),
    "ja" to mapOf(
        "Accesos del inicio" to "ホームのショートカット", "Agregar  +" to "追加  +",
        "Al borrar una página también se quitan sus apps y widgets." to "ページを削除すると、アプリとウィジェットも削除されます。",
        "Aplicaciones" to "アプリ", "Borrar" to "削除", "Borrar página" to "ページを削除",
        "Buscar" to "検索", "Buscar aplicaciones" to "アプリを検索", "Buscar app o widget" to "アプリ・ウィジェットを検索",
        "Cancelar" to "キャンセル", "Cargando clima..." to "天気を読み込み中...", "Cerrar" to "閉じる",
        "Configurar inicio" to "ホームを設定", "Editar carpeta" to "フォルダを編集", "Efectos del fondo" to "壁紙の効果",
        "Ej: Buenos Aires" to "例：東京", "Elegir foto de la galería" to "ギャラリーから写真を選択",
        "Elegí algo útil y dale tu lugar en la pantalla." to "便利な項目を選んで、画面に配置しましょう。",
        "Elegí las apps y ordená las seleccionadas con las flechas." to "アプリを選び、矢印で並べ替えます。",
        "Escribí para buscar entre todas las aplicaciones." to "入力してすべてのアプリを検索します。",
        "Estilo de iconos" to "アイコンのスタイル", "Exportar archivo" to "ファイルをエクスポート",
        "Frase (vacía para quitar)" to "フレーズ（空欄で削除）", "Guardar" to "保存", "Importar" to "インポート",
        "La app no ofrece imagen previa" to "このアプリはプレビュー画像を提供していません", "La página está vacía. ¿Querés eliminarla?" to "このページは空です。削除しますか？",
        "Las apps que abras desde NEXO aparecerán aquí." to "NEXOから開いたアプリがここに表示されます。",
        "Listo" to "完了", "Mover" to "移動", "NEXO  /  INICIO" to "NEXO  /  ホーム",
        "No encontramos ese widget" to "ウィジェットが見つかりません", "No se encontraron aplicaciones" to "アプリが見つかりません",
        "No se pudo mostrar este widget. Quitalo y volvé a agregarlo." to "ウィジェットを表示できません。削除してもう一度追加してください。",
        "Nombre" to "名前", "Nueva carpeta" to "新しいフォルダ", "Organizar aplicaciones" to "アプリを整理",
        "Personalizá tu espacio" to "自分らしいホームに", "Probá con el nombre de la app." to "アプリ名を入力してください。",
        "Probá con otro nombre o parte del nombre." to "別の名前、または名前の一部を入力してください。", "Página" to "ページ",
        "Páginas de inicio" to "ホームページ", "Quitar de inicio" to "ホームから削除", "Respaldo de NEXO" to "NEXOバックアップ", "Restaurar" to "復元",
        "Soltá para quitar" to "離して削除", "Toca para elegir tu ciudad" to "タップして都市を選択", "Todo" to "すべて",
        "Tu ciudad" to "都市", "Tu tarjeta" to "カード", "Tus aplicaciones, ordenadas para encontrarlas rápido" to "アプリを見つけやすく整理します",
        "Vista previa" to "プレビュー", "Widgets" to "ウィジェット", "¿Restaurar este respaldo?" to "このバックアップを復元しますか？",
        "Actualizaciones de NEXO" to "NEXOのアップデート", "Actualizar ahora" to "今すぐ更新",
        "Agrandá o achicá iconos y nombres juntos." to "アイコンとラベルのサイズをまとめて変更します。", "Ajustes" to "設定",
        "Buscar actualizaciones" to "アップデートを確認", "Continuar instalación" to "インストールを続ける",
        "La vista previa aparece cuando hay aplicaciones disponibles." to "アプリが利用可能になるとプレビューが表示されます。",
        "Los permisos de Android se solicitan solo cuando activás una función que los necesita." to "必要な機能を有効にしたときだけ、Androidの権限を求めます。",
        "Más chicos" to "小さく", "Más grandes" to "大きく", "Tamaño de iconos" to "アイコンのサイズ",
        "Tu inicio, a tu manera." to "自分らしいホーム画面。"
    )
)

private val supplementalTranslations: Map<String, Map<String, String>> = mapOf(
    "en" to mapOf(
        "Exporta o restaura páginas, posiciones, carpetas, dock, ciudad, frase, imagen de la tarjeta y categorías manuales. La restauración reemplaza esos datos. Los widgets solo se reasignan si ya existen en este teléfono; los demás habrá que agregarlos y configurarlos. El fondo del sistema no se incluye." to "Export or restore pages, positions, folders, dock, city, quote, card image, and manual categories. Restoring replaces that data. Widgets are restored only if they already exist on this phone; add and set up any others again. The system wallpaper is not included.",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Your Drive images take priority. Apps without their own image are generated in the same style from their original icon, so none keep the POCO original.",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "Your Home layout, folders, dock, city, quote, card image, manual categories, and current widgets will be replaced. Widgets not in the backup will be removed. Any widgets unavailable on this phone must be added and set up again."
    ),
    "it" to mapOf(
        "Exporta o restaura páginas, posiciones, carpetas, dock, ciudad, frase, imagen de la tarjeta y categorías manuales. La restauración reemplaza esos datos. Los widgets solo se reasignan si ya existen en este teléfono; los demás habrá que agregarlos y configurarlos. El fondo del sistema no se incluye." to "Esporta o ripristina pagine, posizioni, cartelle, dock, città, frase, immagine della scheda e categorie manuali. Il ripristino sostituisce questi dati. I widget vengono ripristinati solo se sono già presenti sul telefono; aggiungi e configura di nuovo gli altri. Lo sfondo di sistema non è incluso.",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Le immagini di Drive hanno la priorità. Le app senza un’immagine propria vengono generate nello stesso stile a partire dall’icona originale, così nessuna mantiene l’icona originale POCO.",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "La disposizione della Home, le cartelle, il dock, la città, la frase, l'immagine della scheda, le categorie manuali e i widget attuali verranno sostituiti. I widget non inclusi nel backup saranno rimossi. Quelli non disponibili sul telefono dovranno essere aggiunti e configurati di nuovo."
    ),
    "fr" to mapOf(
        "Exporta o restaura páginas, posiciones, carpetas, dock, ciudad, frase, imagen de la tarjeta y categorías manuales. La restauración reemplaza esos datos. Los widgets solo se reasignan si ya existen en este teléfono; los demás habrá que agregarlos y configurarlos. El fondo del sistema no se incluye." to "Exportez ou restaurez les pages, positions, dossiers, dock, ville, citation, image de la carte et catégories manuelles. La restauration remplace ces données. Les widgets ne sont rétablis que s'ils sont déjà disponibles sur ce téléphone ; ajoutez et configurez les autres à nouveau. Le fond d'écran du système n'est pas inclus.",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Vos images Drive sont prioritaires. Les applications sans image dédiée sont générées dans le même style à partir de leur icône d’origine, afin qu’aucune ne conserve l’icône POCO d’origine.",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "La disposition de l'accueil, les dossiers, le dock, la ville, la citation, l'image de la carte, les catégories manuelles et les widgets actuels seront remplacés. Les widgets absents de la sauvegarde seront supprimés. Ceux qui ne sont pas disponibles sur ce téléphone devront être ajoutés et configurés à nouveau."
    ),
    "ko" to mapOf(
        "Exporta o restaura páginas, posiciones, carpetas, dock, ciudad, frase, imagen de la tarjeta y categorías manuales. La restauración reemplaza esos datos. Los widgets solo se reasignan si ya existen en este teléfono; los demás habrá que agregarlos y configurarlos. El fondo del sistema no se incluye." to "페이지, 위치, 폴더, 독, 도시, 문구, 카드 이미지와 직접 설정한 카테고리를 내보내거나 복원합니다. 복원하면 해당 데이터가 교체됩니다. 위젯은 이 휴대전화에 이미 있는 경우에만 복원됩니다. 나머지는 다시 추가하고 설정해야 합니다. 시스템 배경화면은 포함되지 않습니다.",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Drive 이미지가 우선 적용됩니다. 자체 이미지가 없는 앱은 원래 아이콘을 같은 스타일로 변환해 생성하므로 POCO 기본 아이콘이 그대로 남지 않습니다.",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "홈 화면 배치, 폴더, 독, 도시, 문구, 카드 이미지, 직접 설정한 카테고리와 현재 위젯이 교체됩니다. 백업에 없는 위젯은 삭제됩니다. 이 휴대전화에서 사용할 수 없는 위젯은 다시 추가하고 설정해야 합니다."
    ),
    "ja" to mapOf(
        "Exporta o restaura páginas, posiciones, carpetas, dock, ciudad, frase, imagen de la tarjeta y categorías manuales. La restauración reemplaza esos datos. Los widgets solo se reasignan si ya existen en este teléfono; los demás habrá que agregarlos y configurarlos. El fondo del sistema no se incluye." to "ページ、配置、フォルダ、ドック、都市、フレーズ、カード画像、手動カテゴリをエクスポートまたは復元します。復元するとこれらのデータは置き換わります。ウィジェットはこの端末にすでにある場合のみ復元されます。それ以外は再追加して設定してください。システムの壁紙は含まれません。",
        "Tus imágenes de Drive tienen prioridad. Las apps sin imagen propia se generan en el mismo estilo desde su icono original, para que ninguna quede con el original del POCO." to "Drive の画像が優先されます。専用画像がないアプリは元のアイコンから同じスタイルで生成されるため、POCO の元のアイコンのまま残ることはありません。",
        "Se reemplazarán la distribución del inicio, las carpetas, el dock, la ciudad, la frase, la imagen de tarjeta, las categorías manuales y el conjunto de widgets actuales. Los widgets que no formen parte del respaldo se quitarán. Los que no estén disponibles en este teléfono tendrás que agregarlos y configurarlos de nuevo." to "ホーム画面の配置、フォルダ、ドック、都市、フレーズ、カード画像、手動カテゴリ、現在のウィジェットが置き換わります。バックアップにないウィジェットは削除されます。この端末で利用できないウィジェットは、再追加して設定してください。"
    )
)
