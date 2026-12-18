# NEXO_STATE

## Estado actual (2026-12-17)

- Objetivo Ãºnico: entregar **un solo APK final** cuando los 5 bloques estÃ©n cerrados y validados. No generar ni publicar APK parcial/candidato; no publicar en Google Play.
- Rama de trabajo: `zapia/launcher-refresh`. Base funcional previa verde: `a6fad01b` (Build NEXO 66/66 tests, Compose 1.9.0 sin crash de teardown).
- Build NEXO #50184192051 sobre `88d654ddbf02934cf0093af45c5e549b08a5e67f` terminÃ³ **failure** a los 8m29s en compilaciÃ³n Kotlin: `Apps.kt:172,177,178,181,213â€“216`, `Unresolved reference: Bitmap`. Unit tests debug/release e instrumentaciÃ³n Android 35 fueron omitidos; Bash 3.2 pasÃ³. No se generÃ³ APK.
- Fix mÃ­nimo de este cambio: agregar `import android.graphics.Bitmap` a `Apps.kt`. La nueva ejecuciÃ³n Build NEXO de este fix queda pendiente; no avanzar al Bloque 3 hasta que cierre verde.
- La instrumentaciÃ³n omitida no aporta conteos ni diagnÃ³sticos de crash/ANR/OOM/teardown para #50184192051. El fallo fue de compilaciÃ³n, antes de arrancar pruebas.
- Nota: el commit automÃ¡tico `b62d9fc` ("nexo-ci: failure summary") fue creado por el workflow al fallar; contiene solo `ci-failure.txt` y se ignora.

## Plan de 5 bloques

1. **Bloque 1 (en validaciÃ³n)**: infraestructura, licencias visibles, fallbacks y pruebas de los 6 estilos embebidos. Implementado en `b82208e`; fix de compilaciÃ³n en este commit.
2. **Bloque 2 (pendiente)**: selector unificado de Iconos con los 6 estilos embebidos y packs ADW externos, miniaturas reales, sin truncamiento y accesible por ambas rutas (Ajustes y Configurar).
3. **Bloque 3 (pendiente)**: auditorÃ­a de contraste/legibilidad de los 6 temas y controles, sin crear temas nuevos.
4. **Bloque 4 (pendiente)**: fondos de pantalla en ConfiguraciÃ³n con preview real del Home, catÃ¡logo dinÃ¡mico desde Drive (5 imÃ¡genes ya disponibles) y fallback al fondo del sistema.
5. **Bloque 5 (pendiente)**: Release/OTA con versiones/baseline dinÃ¡micos, suite completa en verde, verificaciÃ³n y entrega del APK Ãºnico final.

## CatÃ¡logo, licencias y decisiones

- Seis estilos NEXO embebidos dentro del APK Ãºnico (no seis APK ADW): Blanco plano, Soft Squircle, Esmalte Azul, Cristal Oscuro, Vidrio Blanco y Vector GeomÃ©trico. IDs propios: `white_flat`, `soft_squircle`, `enamel_blue_embedded`, `dark_glass_embedded`, `white_glass_embedded`, `vector_geometric`. `IconPackManager 8.0` e `IconPackRepository` quedan solo para packs ADW externos instalados.
- Se conservan las claves persistidas legacy `IconTheme.key` (`original`, `glass_white`, `glass_dark`, `enamel_blue`, `azul_marino`, `crema_marino`) y sus asociaciones; los IDs nuevos son independientes y no se modifican datos guardados.
- Material Design Icons (Apache License 2.0) en `third_party/material-symbols/LICENSE` y en assets de la app (`app/src/main/assets/licenses/Material-Design-Icons-Apache-2.0.txt`). El selector incluye el texto de licencia y el aviso: "Las marcas y logos pertenecen a sus respectivos dueÃ±os. NEXO no estÃ¡ afiliado ni patrocinado por ellos."
- Solo se mapean packages de plataforma `com.android.*` a sÃ­mbolos genÃ©ricos. Apps de terceros: inicial neutral en estilos monocromos; Soft Squircle y Vidrio Blanco conservan el icono original; fallback original ante error. Sin logos comerciales; marcas como WhatsApp/Meta, Instagram/Meta, Spotify y YouTube quedan excluidas hasta tener autorizaciÃ³n verificada.
- Tests del Bloque 1: catÃ¡logo/IDs/polÃ­ticas en `IconThemesTest`; render de 6 estilos, fallback original, monograma, vectors y licencia en `IconThemesInstrumentedTest` (`EmbeddedIconPacksInstrumentedTest`).

## Base tÃ©cnica y compatibilidad

- `compileSdk=35`; KGP/Kotlin 2.3.0; AGP 8.7.3; Gradle 8.14.4; Compose BOM 2025.08.00 (Compose 1.9.0); IconPackManager 8.0; firma intacta.
- `gradle.properties`: `android.experimental.lint.version=8.8.2` para compatibilidad de lint con Compose 1.9 sin subir AGP.
- Crash de teardown previo en drag (`runDetachLifecycle()` en `MainActivity`) desapareciÃ³ con Compose 1.9.0: Build NEXO de `a6fad01b` pasÃ³ 66/66 (HomeNavigationTest 65 + DrawerCategoryRelaunchTest 1), sin crash, ANR ni entradas Dropbox. Filtro por defecto de push: `HomeNavigationTest,DrawerCategoryRelaunchTest`.
- Otras CI del commit `16ec5120`: Build NEXO, updater OTA y signed in-place upgrade E2E quedaron en verde (confirmado por el usuario). `signed-upgrade-e2e.yml` y `release-delivery.yml` quedan fuera de los Bloques 1â€“2; no tocar E2E sin indicaciÃ³n.

## Reglas operativas vigentes

- En el fix del selector no se instalÃ³ SDK/Gradle local ni se compilÃ³ localmente. `HomeNavigationTest.kt` contiene 65 tests y no usa `@Ignore`; el selector suma 6 tests instrumentados. Se corrigiÃ³ el caso de selecciÃ³n inmediata y restauraciÃ³n; validar asserts funcionales en CI.

- No avanzar al Bloque 3 hasta que Build NEXO del fix del Bloque 2 cierre en verde.
- No hacer pushes que cancelen CI actiwYbë7Óİ…ªìrëS…ëh¢V¥­æÊ¶§NŠŞiÛazjŞiÛh¢Z.¶›­‰Øv;¤Â¶±ø•Û-v‹­¡÷ìzŞ¹ëØš[]\ˆ\ÜÙ\ËˆX\[ÈYØXŞH[[˜Ú[Û˜[Øİ[Y[YÈHİXšY\ÈÜˆ\İÎˆÛÙÜ]Z\˜Ûx¡¤‘ÓTÔ×ÕÒUKÚ]H›]8¡¤V•SÓPT’S“Ë\šÈÛ\Üø¡¤‘ÓTÔ×ÑT’Ë‚‚‹H[ˆÙ[XİÜˆÛÛ\\YÈ™\Ù[HÙZ\È\İ[ÜÈ[\››ÜÈ
[X™YYXÛÛ”XÚĞØ][ÙØ
HHXÚÜÈQÈ^\››ÜÈ[˜ÛÛ˜YÜÈÜˆXÛÛ”XÚÔ™\ÜÚ]ÜXÒXÛÛ”XÚÓX[˜YÙ\ˆŒˆ[X˜\È]\ÈXœ™[ˆXÛÛ”Ù[XİÜ‘X[ÙØÈHHÛÛ™šYİ\˜XÚpìÛˆHY]\ˆ[šXÚ[È8¡¤ˆÛÛ™šYİ\˜\ˆ8¡¤ˆXÛÛ›ÜÈ\Ø[ˆHZ\ÛXH[˜ÚpìÛˆHØ]0è[ÙÛÈHš\İX[^˜XÚpìÛ‹‚‹HØYH\š™]HØ\™ØHš\İ\È™]šX\È™X[\ÎˆÙHYX˜[ˆ\È[œİ[Y\ÈKÚH›È\İ0è[‹[™\œÈHÚ\İ[XH\ÜÛšX›\ÎÈ\İ[ÜÈ[X™XšYÜÈ\Ø[ˆİH™[™\š^˜YÜˆHQÈ\ØHX\[™ÜÈ™X[\ÈÛÛˆXÛÛ›ÈÜšYÚ[˜[^XİÈÛÛ[È˜[˜XÚËˆØYHš[H]Y\İ˜H0ë][Ë\ØÜš\ÚpìÛ‹Z[šX]\˜\ÈHXØÚ[Û™\È[Y[\ËÚ[ˆX^[™\ØÙ[\Ú\È[ˆ[Ù[XİÜ‹‚‹HXÛÛ”Ù[XİÜ”İÜ™XİX\™H\İ[È[X™XšYÈÈ\]Y]HQÈ[ˆ™Y™\™[˜ÚX\ÈÙ\\˜Y\Ëˆ[[YÚ\ˆ[X™XšYËÛÛœÙ\˜H[XHXİX[YYX[H\RXÛÛ”XÚÓÛ›XÈ[[YÚ\ˆQÈİX\™HXÚØYÙHYÚ[ˆ™Y\ØÜšXš\ˆQÈH[XHšHH™Y™\™[˜ÚXHYØXŞH[XÚËˆ\Ëšİ\XØH[QÈXİ]›ÈHÛYKÙØÚÈH\ØHÜšYÚ[˜[\˜HX\[™ÜÈ]\Ù[\Ëˆ[ˆ\]Y]HQÈ\Ú[œİ[YÈØYH[\İ[ÈYØXŞKÛÜšYÚ[˜[H›Ü›XHÙYİ\˜K‚‹HÙHpìXYpìÈXÛÛ”Ù[XİÜ’[œİ[Y[Y\İˆZ[šX]\˜\È™X[\ÈH›È˜XğëX\Ë^ÜÈHXØÚ[Û™\ÈÜˆØYHš[KZ\Û[ÈØ]0è[ÙÛÈÜˆ[X˜\È]\ËÙ[XØÚpìÛˆ[X™XšYHHQÈÛÛˆ™XÜ™XXÚpìÛ‹š^\™HQÈš\ÚX›KÙ]XİX›HH˜[˜XÚÈÜšYÚ[˜[ˆ\İÈ^\İ[\ÈHÛYS˜]šYØ][Û•\İÙHY\\›ÛˆHHRHÛÛ\\YHX[[šY[™ÈÜÈ\ÜÙ\È[˜Ú[Û˜[\ÈH[XHHÙ[XØÚpìÛÈ›ÈÙHYÜ™YğìÈYÛ›Ü™XšHÙH›Üœ°ìÈ[˜HYX˜KˆZ[‘VÈX™HÛÛ™š\›X\ˆÛÛ\[XÚpìÛ‹[œİ[Y[XÚpìÛˆHİZ]HÛÛ\]K‚‹HØÛÜH[Ø[Xš[Îˆ\ËšİXÛÛ”Ù[XİÜ•ZKšİ\]UZKšİÛYKšİ\İÈ[œİ[Y[YÜÈH\İH™YÚ\İ›Ëˆ›ÈØØ\ˆ[X\È
Ø[›È\œÚ\İ[˜ÚXHXÛÛ‹[Û›H^\İ[JK›Û™ÜËÛÛ\[TÙËÛÜšÙ›İÜÈšHL‘Kˆ›È›ÙXÚ\ˆTËˆ‘V×ÔÕUK›YÙHX[Y[™HÛÛ\XİËMHĞ‹‚‚ˆÈÈ[™Y[H™\İ[ZYÂ‚‹H˜[Y\ˆ›Ü]YHˆ[ˆZ[‘VÈ™\™H\˜H[ÒH[ÛÛ[Z]È›È]˜[˜\ˆ[›Ü]YHÈ[\È[™\™K‚‹H›Ü]YHÎˆÛÛ˜\İKÛYÚXš[YYHÛÛ›Û\ÈHÙZ\È[X\ÈÛÛˆYX˜\Ë‚‹H›Ü]YHˆ›Û™ÜÈ‘VÈ[ˆÛÛ™šYİ\˜XÚpìÛ‹™]šY]È™X[[ÛYK\ØİXœš[ZY[È[°è[ZXÛÈš]™K˜[˜XÚÈÚ\İ[XHH˜]™YØXÚpìÛˆ\İX›K‚‹H›Ü]YHNˆ™[X\ÙKÓÕH[°è[ZXÛÜË˜\Ù[[™HH[™YØHH^Xİ[Y[H[ˆTÈ™[X\ÙHš\›XYÈÛÛÈ˜\È˜[Y\ˆÙÜÈÜÈ›Ü]Y\Ë‚