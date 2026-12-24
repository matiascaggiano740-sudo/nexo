# NEXO_STATE

## Estado actual

- Entrega: un único APK Release firmado después de cerrar y validar los cinco bloques. No generar APK parcial ni publicar en Google Play.
- Bloque 2 (selector unificado) VALIDADO: Build #50353358638, SHA `e1fdab7a…`, 72/72. Bloque 3 (WCAG AA) VALIDADO: #50386359987, SHA `d0db897a…`, 102/102. Bloque 4 (fondos NEXO) VALIDADO: #50433275040, SHA `527f2ffe…`, 102/102. Build normal #50493965592, HEAD `c091cbe4ba8a159f9f92db31033b0a7ba1a9958e`, pasó unit tests y suite instrumentada completa: HomeNavigation 74/74, IconSelector 8/8, DrawerCategory 1/1; total instrumentado 83/83, 0 fallos/errores/omitidas. Incluye pruebas del fix de original/brand art y fallback de sistema sin mapping. OTA validada previamente en #50488312460, SHA `7a893287…`; debe volver a correr en el HEAD actual antes de Release integral. No se generó ni publicó un APK final.

## Bloque 2: validación y pruebas

- Historia de la validación del selector: 10 intentos iniciales entre Build #50220243084 y #50327648751 resolvieron bugs de tags, host Compose, clicks/scroll y auto-cierre. Los tests nunca se deshabilitaron; el build de cierre posterior #50353358638 pasó las 72 pruebas requeridas.

## Bloque 3 — cerrado

- VALIDADO: Build NEXO #50386359987, SHA `d0db897a929f765757ff8d5842f5cc7a3bcdbe88`, éxito; XML `tests=102`, `failures=0`, `errors=0`, `skipped=0`, incluye clases A/B/C y matriz WCAG AA con tokens reales.

## Bloque 4 — cerrado

- Carpeta aprobada: Drive `1-J64Nd4tLjN5oK4WvYM8NHSYOwCAX7oq`; Matías confirmó derechos de distribución el 2026-12-18. Se descargaron cinco JPG originales, cada uno 672x1456; peso total 700,360 bytes. Nombres canónicos (sin extensión, sin traducir): `Amanecer en la montaña`, `La piedra y la luz`, `Paloma de vidrio líquido`, `Columna de luz en el desierto`, `Olivo esmalte sobre crema`. Mantener además los seis recursos actuales `nexo_wall_1`–`nexo_wall_6`.
- Implementado: catálogo versionado JSON + assets empacados; selección interna de Home con ID persistido `nexo:<id>`, predeterminado y fallback `system`; no modifica wallpaper global de Android al aplicar fondo NEXO; conserva `FLAG_SHOW_WALLPAPER`. Aplicar con preselección cancelable, opción visible Fondo del sistema y preview Home con fondo, tema, iconos, grilla y dock.
- VALIDADO: Build NEXO #50433275040, SHA `527f2ffe8bf2c6872892277aa1f8bbbac3ff57b5`, éxito; XML `tests=102`, `failures=0`, `errors=0`, `skipped=0`. Incluye catálogo de seis recursos anteriores y cinco de Drive, nombres exactos, previews, aplicación/persistencia/fallback. Runs anteriores #50420452763 y #50431790632 ejecutaron la suite pero fallaron por intermitencias ajenas a Fondos (drawer/IME y mensaje transitorio de reparación); repetición íntegra verde confirmó.
- Ingesta futura sin tocar código Kotlin: validar imagen y nombre, añadir JPG/entrada al catálogo del repo. No se optimizaron los originales (73–272 KB por imagen; resolución ya 672x1456). Procedencia y derechos documentados arriba.
- `HomeNavigationTest` prueba los 11 fondos y nombres, decodificación/preview, cancelar sin guardar, aplicación interna, persistencia tras recrear Activity, fallback de ID ausente a sistema y `FLAG_SHOW_WALLPAPER`; todos pasaron en Build #50433275040 (102/102). Sin APK parcial.


## Bloque 1 — estilos embebidos implementados; verificación en curso

- Arquitectura aprobada por Matías: seis estilos NEXO embebidos en una app; IconPackManager lee solo packs ADW externos instalados. Selector conjunto, seis catálogos, renderer y thumbnails ya integrados; disclaimer visible y licencia oficial Material Design Icons Apache-2.0 incluida.
- Fix validado en Build #50493965592: apps de sistema sin símbolo Material mapeado conservan icono original; Soft Squircle/Vidrio Blanco respetan el color/arte original de terceros sobre el tile claro. Tests unitarios e instrumentados añadidos. Test de suite total cubre fallback y pixels reales; appfilter fixture solo en androidTest. No se incorporaron logos comerciales ni se asumieron derechos.
- Build #50493965592, SHA `c091cbe4ba8a159f9f92db31033b0a7ba1a9958e`, cerró 83/83 instrumentados, 0 fallos/errores/omitidas; Bloque 1 implementación y validación CI cerrados según alcance acordado de estilos embebidos.
## Bloque 5 — OTA E2E validada en SHA anterior; repetir en HEAD actual

- El workflow anterior `.github/workflows/release-delivery.yml` fija `VERSION_CODE=1024`, `VERSION_NAME=1.0.23`, versión baseline 1023/1.0.22 y deja el APK referencia dentro del artefacto. La última Release observada era v1.0.23/1024 con `NEXO-1.0.23-1024-release.apk`.
- Borrador de Release dinámico subido a la rama en `f4919c32f14e174a47a7a0a9f7e44334af1783a7`; Build normal #50440866127 pasó y conserva 102 tests ampliados. Workflow Release cambia baseline al APK de la última Release (SHA, package/version y certificado validados), calcula `baseline code + 1` y patch semver, actualiza manifest/nombre dinámicamente, prueba upgrade en emulator con UID/dataDir iguales y produce artifact con solo un APK candidato + evidencia (sin reference APK; sin publicar). Gradle permite propiedades `nexo.release.versionCode/name` solo en `assembleRelease`/`bundleRelease`; bloquea test overrides allí y prohíbe Release overrides en tareas debug.
- En SHA `0321d5bb570829267eda89544353e8669f0466ff`, Build NEXO #50446045439 terminó success (instrumentación ampliada incluida) y signed E2E #50446045376 terminó success: variantes debug temporales, guard que rechaza overrides de test en `assembleRelease`, actualización firmada y comprobación de UID/datos completadas. No es el workflow dinámico de Release.
- En SHA `7a8932877b798b9a28027ea08f6eb916f3c904bc`, OTA E2E #50488312460 terminó success: consulta del updater, rechazo de hash inválido, descarga/verificación real, confirmación por PackageInstaller Android 35, actualización firmada a versionCode 1024 y test post-install fresco `OK (1 test)` con preferencias de usuario preservadas. Artefacto `NEXO-OTA-E2E-logs-7a8932877b798b9a28027ea08f6eb916f3c904bc` contiene `ota-e2e-result.txt` PASS y `post-install-instrumentation.txt`.
- Build normal #50488312451 presentó 2 fallos intermitentes de drawer/IME. El mismo SHA tuvo después Build #50489771086 verde con HomeNavigation 72/72. HEAD actual #50493965592 también verde con HomeNavigation 74/74. No se ocultaron ni deshabilitaron pruebas.
- El parser del workflow Release acepta el formato histórico de `SHA256.txt` (64 hex sin nombre) y formatos estándar; hash real de v1.0.23 coincide. OTA #50488312460 fue verde solo en `7a893287…`; repetir OTA en HEAD actual, revisar su evidencia, y recién después de todos los gates correr Release dinámica. Sin APK final/publicación hasta terminar identidad, firma, upgrade in-place y checklist físico de 34 pruebas de Matías.
- Parser SHA-256 del workflow Release corregido para aceptar el formato histórico de `SHA256.txt` (64 hex sin nombre, newline), además de los formatos estándar con nombre. Probado con el `SHA256.txt`/APK reales de v1.0.23: hash esperado y descargado coinciden (`6C99…DC21`); pruebas del parser en tres formatos verdes. No se ejecutó el workflow de entrega. No generar APK mientras Bloque 1 siga pendiente.
- Build #50433275040 de la rama, SHA `527f2ffe8bf2c6872892277aa1f8bbbac3ff57b5`, confirma que `assembleRelease` depende de unit tests Release y compilación de tests android, pero no representa el Release/OTA integral. El run de OTA #50420452760 del SHA `5d305fbc67e955ae4e4bde43d35697f1c5da0dec` fue éxito en su comprobación específica; no valida aún el workflow dinámico ni la integración del cambio de Fondos.

## 2026-12-19 — Auditoría de packs y contraste (en validación)
- Matías señaló que los packs/temas se ven mal; se confirmó que el renderer embebido mostraba arte original a una escala única y que la corrección previa de iniciales no validaba visualmente los seis estilos.
- Cambio acotado propuesto en `EmbeddedIconPacks.kt`: mantener intacto el arte real de terceros (sin monogramas ni recolor), escalarlo según el tile de cada uno de los seis estilos; refinar Soft Squircle, Cristal Oscuro y Vidrio Blanco con superficies, borde/reflejo y sombra diferenciados. IDs, fallback original, materiales de sistema y metadatos de licencia se conservan.
- Temas: aplicar un tema completo despeja selección manual de iconos para volver al pack asociado; «solo iconos» conserva tema/fondo. Las previsualizaciones de tema cargan explícitamente su pack asociado. Añadida selección de color de texto con contraste WCAG >= 4.5:1 sobre superficies compuestas y prueba unitaria por tema.
- Archivos a validar: `Apps.kt`, `EmbeddedIconPacks.kt`, `NexoTemas.kt`, `NexoTemasUi.kt`, `IconThemesTest.kt`, `IconSelectorInstrumentedTest.kt`. Sin cambios de APK ni publicación. CI y revisión visual física todavía pendientes; no afirmar aprobación estética ni compatibilidad POCO.


## 2026-12-20 — Corrección solicitada: Original + seis packs y temas

- Especificación vigente de Matías: selector de Iconos con **Original del teléfono + seis packs NEXO integrados**, sin APK externas ni descargas; Temas con **NEXO Original + un tema para cada uno de los seis packs**. Aplicar solo iconos no modifica colores/tema; cada tema completo aplica su pack asociado.
- Causa en HEAD `eb7ef9c`: `loadIconSelectorEntries()` devolvía solo ADW externos; selección embebida se borraba al elegirla y el render activo no usaba el renderer NEXO. El Pack 6 no tenía tema propio.
- Corrección propuesta en rama: selector compartido retorna original + catálogo NEXO + ADW externos; selección embebida/original se persiste; Home y dock renderizan el pack elegido y fallback original; Pack 6 (`vector_geometric`) tiene tema asociado propio sin cambiar claves legacy. Pruebas actualizadas para verificar lista, miniaturas, selección y asociación.
- Primera CI #50589492731: unit tests OK; instrumentación detectó una expectativa de test equivocada (`white_glass` legacy vs `white_glass_embedded`). 73/74 pasaron. Corregido el test. Repetición Build #50590592952 en SHA `9797023439623e6e362411da5e79ac4e41480c27`: unit tests e instrumentación Android 35 verdes; 74/74, 0 fallos/errores/omitidas. OTA #50589492724 en SHA padre `66536c0d6cef71d54464ade922036bd8ffc27a7e` terminó success. No se generó APK parcial. Revisión visual de los siete temas/opciones y prueba física POCO X7 Pro siguen pendientes; el Build verde no equivale a aprobación visual.


## 2026-12-20 — Recientes visibles durante búsqueda

- Matías reportó que las apps recientes desaparecen al buscar en el cajón. Causa confirmada en `Home.kt`: el árbol Compose solo creaba la sección Recientes cuando `q.isBlank()` y además la vaciaba con el teclado abierto.
- Corrección preparada: mantener Recientes al inicio durante búsqueda/IME; excluir los paquetes de ese bloque de la lista de Resultados para no duplicarlos; conservar categorías solo cuando la búsqueda está vacía; mostrar estado sin coincidencias solo si no hay coincidencia ni en la lista reciente.
- Pruebas instrumentadas actualizadas para exigir Recientes durante búsqueda y con IME y distinguir el paquete reciente del paquete buscado. Primer Build #50628942276 intentó compilar el test instrumentado y detectó una referencia fuera de alcance (`appPackage`) introducida por edición accidental en el test de categorías; ninguna instrumentación llegó a ejecutarse. Se está corrigiendo el test y se repetirá Build completo antes de declarar validado el cambio.
- Packs originales: NEXO tiene lector ADW de packs instalados, pero la referencia visual no contiene nombre de producto ni package IDs. No se van a generar iconos sustitutivos. Para integrar esos packs exactos hacen falta sus package IDs/enlaces y validar permiso de redistribución; el APK 1.0.24 no contiene los seis packs exactos y no debe tomarse como solución visual.

## 2026-12-20 — Packs embebidos aplicados a todas las apps

- Pedido de Matías: que los packs embebidos queden realmente aplicados a los iconos y generar el APK al terminar. Hasta este cambio, Blanco plano dejaba el icono original casi intacto (fondo transparente) y Esmalte Azul, Cristal Oscuro y Vector Geométrico solo ponían una placa detrás del icono original a color; Soft Squircle y Vidrio Blanco sí rodeaban el arte original.
- Cambio en `EmbeddedIconPacks.kt`: los seis packs reestilizan el arte original de la app instalada (sin incorporar logos de terceros ni sustituirlos por símbolos genéricos). Blanco plano, Esmalte Azul, Cristal Oscuro y Vector Geométrico convierten el icono propio en silueta blanca sobre su fondo (transparente con sombra suave, placa azul esmaltada, cristal oscuro y rombo geométrico). Soft Squircle y Vidrio Blanco conservan el arte original a color sobre su squircle/vidrio claro. Apps del sistema con símbolo Material mapeado mantienen ese símbolo. Si un icono es una foto o degradado de borde a borde sin silueta reconocible, se dibuja el arte original a color sobre la placa para evitar un bloque sólido. Política de terceros renombrada a `RESTYLED_OWN_ARTWORK`; IDs, títulos, claves legacy y asociaciones tema→pack no cambian.
- Pruebas actualizadas: `IconThemesTest` y `EmbeddedIconPacksInstrumentedTest` (seis placas distintas para apps de sistema, silueta blanca sin color original en los cuatro packs monocromos, arte a color y placa clara en Soft Squircle/Vidrio Blanco, símbolos Material solo para packages de sistema mapeados). La validación se hace con Build NEXO del push (`nexo-block-c-ci`, suites estándar) y un dispatch del mismo workflow con `home_test_filter` que agrega `IconThemesInstrumentedTest` y `EmbeddedIconPacksInstrumentedTest`.
- Validación: Build NEXO #50642870090 (commit `5bbe18c6`) falló al compilar `IconThemesInstrumentedTest` por el import incorrecto `android.graphics.BitmapDrawable`; corregido a `android.graphics.drawable.BitmapDrawable`. Se repite el Build con el filtro extendido.

## 2026-12-20 — Recientes solo con búsqueda vacía

- Corrección pedida por Matías: Recientes se ve al abrir el cajón y también al enfocar el buscador con el texto vacío; al escribir una búsqueda (texto no vacío) Recientes se oculta y solo se muestran Resultados. Al borrar la búsqueda, Recientes vuelve. Reemplaza la conducta anterior de mantener Recientes durante la búsqueda.
- `Home.kt`: `showRecents = q.isBlank()` controla la sección Recientes y las categorías; con texto en la búsqueda se usa la lista de Resultados completa (sin exclusiones por paquetes recientes) y el estado sin coincidencias.
- `HomeNavigationTest`: pruebas actualizadas para exigir Recientes con el buscador enfocado y vacío, ausencia de Recientes al escribir, y reaparición al limpiar la búsqueda.
- Validación: Build NEXO #50644732355 (`c9570210`) ejecutó 125 pruebas y falló en 5. Fallos reales corregidos: (1) `renderOwnArtwork` en `EmbeddedIconPacks.kt` reciclaba el bitmap del drawable recibido cuando `iconArtworkBitmap` reutilizaba su bitmap de 128 px; ahora trabaja sobre una copia propia. (2) `NexoTemasBloqueBTest.ordenYCorrespondenciaTemaPackDeLasSeisTarjetas` esperaba 6 tarjetas pero el listado tiene 7 (Original + seis packs); se corrigió la expectativa. Los otros 3 fallos fueron de entorno: un diálogo ANR de `com.google.android.apps.nexuslauncher` bloqueó los toques inyectados y la apertura del teclado en dos pruebas de `HomeNavigationTest`; se repite el Build.
- Validación pendiente en Build NEXO; el APK firmado se genera después con `release-delivery.yml` (candidato sin publicación) y se entrega a Matías para probar en POCO X7 Pro. No se declara aprobación visual hasta la prueba física.

## 2026-12-20 — NEXO fuera de Aplicaciones recientes

- Pedido de Matías: al estar configurado como launcher predeterminado, NEXO aparece en Aplicaciones recientes como una app abierta. Debe comportarse como el launcher de POCO y no listarse.
- Cambio en `AndroidManifest.xml`: `MainActivity` agrega `android:excludeFromRecents="true"` (mantiene `singleTask`, filtros HOME+DEFAULT y LAUNCHER). Así la tarea de NEXO queda excluida de Aplicaciones recientes aunque se haya abierto con el icono LAUNCHER; las apps que abre NEXO siguen en sus propias tareas.
- `HomeNavigationTest.androidCanResolveNexoAsAHomeActivityWithoutChangingTheDefault` ahora verifica también `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`.
- Validación: pendiente en Build NEXO; el APK Release firmado se genera después con `release-delivery.yml` (candidato sin publicación). Primera APK candidata de esta sesión: `NEXO-1.0.24-1025-Release-d86e531f` (release-delivery #50653309362, éxito), anterior a este cambio de manifiesto.
- Intento #50656048207 sobre `ed5c2f19` falló al compilar la prueba: la constante correcta es `ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS` (no `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`). `assembleRelease` depende de `compileDebugAndroidTestKotlin`, por eso `release-delivery` #50656266518 también falló. Corregido.

## 2026-12-20 — Iconos reales a color (Pack 7 + A + C)

- Integrados los tres packs abiertos aprobados: SVG Logos (Pack 7, a todo color, CC0), Simple Icons (color de marca, CC0) y Arcticons (línea blanca, CC BY-SA 4.0). Packs 8-12 quedan fuera. Los temas oscuros conservan el logo original a todo color (placa clara para Negro Neón).
- `EmbeddedIconPacks.kt`: 12 estilos con assets WebP reales + map.json; `IconPackAssets` carga mapeo; fallback propio sin símbolos genéricos; licencias en assets.
- `IconThemes.kt`, `NexoTemas.kt`, `NexoTemasUi.kt`, `Apps.kt`: 13 temas (Original + 12 packs) y títulos actualizados.
- Tests instrumentados/unitarios actualizados a 12 packs y 13 temas. Pendiente validación CI y APK.

## 2026-12-20 — Recientes y búsqueda: una app reciente también sale en Resultados

- Pedido de Matías: una app que está en Recientes también debe aparecer como resultado de búsqueda; una cosa no quita la otra. Con `showRecents = q.isBlank()`, al escribir la búsqueda `visibleRecentApps` queda vacío, `searchResultApps` incluye todas las apps (incluidas las recientes) y no hay exclusiones por paquete reciente. Al borrar la búsqueda, Recientes vuelve.
- `drawerSearchFiltersAsYouTypeAndKeepsPartialRowsLeftAligned` ahora también busca la app que está en Recientes y exige que aparezca como `drawer-app-<pkg>` en Resultados, sin sección Recientes durante la búsqueda.


## 2026-12-23 — Hallazgos de auditoría, ruta legacy y procedencia

- La auditoría PDF recibida evaluó SHA `01f022bf3a4864cd7e35f1be20d1fb443167d94a`, no la punta posterior. En HEAD de esta tanda, varias observaciones ya estaban resueltas: selector unificado con staging Aplicar/Cancelar y grilla; preview moderno de wallpapers con `Fondo del sistema`; lockfile de npm y workflow `npm ci`; Notice Apache 2.0 de Lawnicons; manifest de procedencia por colecciones.
- Hallazgo confirmado y corregido en `b5a58b2e0572da7f1ca211e6861cc3fdd87f2199`: la ruta legacy de Fondos en Edición del Inicio ya no llama `WallpaperManager.setBitmap` al elegir; ahora preselecciona/cancela y persiste solo el ID interno de NEXO, con preview y opción sistema. Build #51432351378: success, instrumentación Android 35 success. Incluye prueba instrumentada de staging/Cancelar/Aplicar.
- Cachés corregidas en `05c2ac3293dda6061652d1c1607bafc89f51e562`: glyph cache de 8 MiB y rendered cache de 12 MiB, medidos por `allocationByteCount`/`byteCount`, no nominalmente por cantidad de entradas. Build #51436283841 y test #51436283693 success.
- Proveniencia de iconos: `83ced13aca25cf9931647e73dd0247cbca578d39` añadió hashes SHA-256 a cada WebP (schema 2); workflow de assets #51440161960 success regeneró y subió manifest con 13.889 archivos arc, 944 si y 256 logo. En esa generación los jobs de assets/test acabaron verdes. Build #51440161911 success, aunque inició antes del commit automático del catálogo generado.
- Se reparó la cobertura duplicada del test y se integraron verificaciones de hash/memoria en `b69da9d59a46bf3a60acfd223cd2fa4292be5ff3`. El test instrumentado recalcula SHA-256 de una muestra de cada colección y verifica un solo test de límites. Build #51480428158 success: instrumentación Android 35 y validación Bash 3.2 verdes; unit workflow #51480428120 success. Esto valida los checks añadidos y la compilación del estado con manifest schema 2 disponible en rama.
- Licencias: Arcticons CC BY-SA 4.0, Lawnicons Apache-2.0, Simple Icons CC0 1.0, SVG Logos CC0 1.0 y Material Design Icons Apache-2.0 con notices empacados. Lockfile actual fija dependencias directas y `npm ci`; el manifest relaciona fuente/repositorio/versión o commit/licencia/notice/renderer y SHA-256 por archivo.
- Riesgo no cerrable por CI: licencia de colección no constituye autorización de marca. No declarar clearance para logos de Google, WhatsApp u otras marcas por disclaimer o licencia CC0 del paquete. Cualquier decisión de redistribución por marca debe basarse en guía/permisos oficiales o en assets aportados con derechos; sin esa evidencia, riesgo sigue pendiente.
- Quedan como desconocidos, no defectos confirmados: matriz de saludo por país/idioma (no hay requisito funcional vigente verificable en el hilo); PSS/frame timing/ANR en POCO X7 Pro; fidelidad visual de cada pack en teléfono real. CI Android 35 no certifica HyperOS ni reemplaza QA física.
- No se generó APK durante estos cambios ni se publicó nada en Google Play.
