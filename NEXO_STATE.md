# NEXO_STATE

## Estado actual (2026-12-17)

- Objetivo único: entregar **un solo APK final** cuando los 5 bloques estén cerrados y validados. No generar ni publicar APK parcial/candidato; no publicar en Google Play.
- Rama de trabajo: `zapia/launcher-refresh`. Base funcional previa verde: `a6fad01b` (Build NEXO 66/66 tests, Compose 1.9.0 sin crash de teardown).
- Build NEXO #50184192051 sobre `88d654ddbf02934cf0093af45c5e549b08a5e67f` terminó **failure** a los 8m29s en compilación Kotlin: `Apps.kt:172,177,178,181,213–216`, `Unresolved reference: Bitmap`. Unit tests debug/release e instrumentación Android 35 fueron omitidos; Bash 3.2 pasó. No se generó APK.
- Fix mínimo de este cambio: agregar `import android.graphics.Bitmap` a `Apps.kt`. La nueva ejecución Build NEXO de este fix queda pendiente; no avanzar al Bloque 3 hasta que cierre verde.
- La instrumentación omitida no aporta conteos ni diagnósticos de crash/ANR/OOM/teardown para #50184192051. El fallo fue de compilación, antes de arrancar pruebas.
- Nota: el commit automático `b62d9fc` ("nexo-ci: failure summary") fue creado por el workflow al fallar; contiene solo `ci-failure.txt` y se ignora.

## Plan de 5 bloques

1. **Bloque 1 (en validación)**: infraestructura, licencias visibles, fallbacks y pruebas de los 6 estilos embebidos. Implementado en `b82208e`; fix de compilación en este commit.
2. **Bloque 2 (pendiente)**: selector unificado de Iconos con los 6 estilos embebidos y packs ADW externos, miniaturas reales, sin truncamiento y accesible por ambas rutas (Ajustes y Configurar).
3. **Bloque 3 (pendiente)**: auditoría de contraste/legibilidad de los 6 temas y controles, sin crear temas nuevos.
4. **Bloque 4 (pendiente)**: fondos de pantalla en Configuración con preview real del Home, catálogo dinámico desde Drive (5 imágenes ya disponibles) y fallback al fondo del sistema.
5. **Bloque 5 (pendiente)**: Release/OTA con versiones/baseline dinámicos, suite completa en verde, verificación y entrega del APK único final.

## Catálogo, licencias y decisiones

- Seis estilos NEXO embebidos dentro del APK único (no seis APK ADW): Blanco plano, Soft Squircle, Esmalte Azul, Cristal Oscuro, Vidrio Blanco y Vector Geométrico. IDs propios: `white_flat`, `soft_squircle`, `enamel_blue_embedded`, `dark_glass_embedded`, `white_glass_embedded`, `vector_geometric`. `IconPackManager 8.0` e `IconPackRepository` quedan solo para packs ADW externos instalados.
- Se conservan las claves persistidas legacy `IconTheme.key` (`original`, `glass_white`, `glass_dark`, `enamel_blue`, `azul_marino`, `crema_marino`) y sus asociaciones; los IDs nuevos son independientes y no se modifican datos guardados.
- Material Design Icons (Apache License 2.0) en `third_party/material-symbols/LICENSE` y en assets de la app (`app/src/main/assets/licenses/Material-Design-Icons-Apache-2.0.txt`). El selector incluye el texto de licencia y el aviso: "Las marcas y logos pertenecen a sus respectivos dueños. NEXO no está afiliado ni patrocinado por ellos."
- Solo se mapean packages de plataforma `com.android.*` a símbolos genéricos. Apps de terceros: inicial neutral en estilos monocromos; Soft Squircle y Vidrio Blanco conservan el icono original; fallback original ante error. Sin logos comerciales; marcas como WhatsApp/Meta, Instagram/Meta, Spotify y YouTube quedan excluidas hasta tener autorización verificada.
- Tests del Bloque 1: catálogo/IDs/políticas en `IconThemesTest`; render de 6 estilos, fallback original, monograma, vectors y licencia en `IconThemesInstrumentedTest` (`EmbeddedIconPacksInstrumentedTest`).

## Base técnica y compatibilidad

- `compileSdk=35`; KGP/Kotlin 2.3.0; AGP 8.7.3; Gradle 8.14.4; Compose BOM 2025.08.00 (Compose 1.9.0); IconPackManager 8.0; firma intacta.
- `gradle.properties`: `android.experimental.lint.version=8.8.2` para compatibilidad de lint con Compose 1.9 sin subir AGP.
- Crash de teardown previo en drag (`runDetachLifecycle()` en `MainActivity`) desapareció con Compose 1.9.0: Build NEXO de `a6fad01b` pasó 66/66 (HomeNavigationTest 65 + DrawerCategoryRelaunchTest 1), sin crash, ANR ni entradas Dropbox. Filtro por defecto de push: `HomeNavigationTest,DrawerCategoryRelaunchTest`.
- Otras CI del commit `16ec5120`: Build NEXO, updater OTA y signed in-place upgrade E2E quedaron en verde (confirmado por el usuario). `signed-upgrade-e2e.yml` y `release-delivery.yml` quedan fuera de los Bloques 1–2; no tocar E2E sin indicación.

## Reglas operativas vigentes

- En el fix del selector no se instaló SDK/Gradle local ni se compiló localmente. `HomeNavigationTest.kt` contiene 65 tests y no usa `@Ignore`; el selector suma 6 tests instrumentados. Se corrigió el caso de selección inmediata y restauración; validar asserts funcionales en CI.

- No avanzar al Bloque 3 hasta que Build NEXO del fix del Bloque 2 cierre en verde.
- No hacer pushes que cancelen CI activa; comprobar ejecuciones activas antes de pushear.
- No tocar temas, fondos, `compileSdk` ni workflows E2E sin pedido explícito.
- Actualizar este estado compacto en el mismo commit que cada cambio funcional.
- El entregable final es un único APK firmado, con SHA-256/certificado reportados; sin publicación en Play. La validación física en POCO X7 Pro queda aparte.

## Bloque 2 — selector unificado (fix pendiente de CI)

- Build NEXO #50184192051, SHA `88d654ddbf02934cf0093af45c5e549b08a5e67f`, falló durante compilación Kotlin antes de ejecutar tests: faltaba `import android.graphics.Bitmap` en `Apps.kt` (líneas 172, 177–181, 213–216). El fix mínimo agrega ese import. Bash 3.2 pasó; instrumentación Android 35 y unit tests quedaron sin ejecutar por el fallo de compilación.
- Se corrigió el test de Ajustes que aún describía «descartar con X»: ahora verifica selección inmediata persistida tras cerrar, tema sin cambios y restaura preferencias en `finally`. El selector conserva pruebas de miniaturas reales, mismas dos rutas, fallback ADW y recreación Activity; no se eliminan tests ni asserts ni se introduce `@Ignore`.
- Pendiente: push único del fix luego de confirmar que no haya Actions activa; no consultar Actions después del push. Build NEXO del nuevo SHA debe quedar verde antes de Bloque 3. Scope: import en `Apps.kt`, asserts equivalentes en `HomeNavigationTest.kt`/`IconSelectorInstrumentedTest.kt`, tag común en `UpdateUi.kt` y este registro. Sin Temas, Fondos, compileSdk, workflows ni E2E; sin APK.

- Un selector compartido presenta seis estilos internos (`EmbeddedIconPackCatalog`) y packs ADW externos encontrados por `IconPackRepository`/IconPackManager 8.0. Ambas rutas abren `IconSelectorDialog`; la de Configuración y Editar inicio → Configurar → Iconos usan la misma función de catálogo y visualización.
- Cada tarjeta carga vistas previas reales: se prueban apps instaladas y, si no están, handlers de sistema disponibles; estilos embebidos usan su renderizador y ADW usa mappings reales con icono original exacto como fallback. Cada fila muestra título, descripción, miniaturas y acciones envueltas, sin `maxLines`/ellipsis en el selector.
- `IconSelectorStore` guarda estilo embebido o paquete ADW en preferencias separadas. Al elegir embebido, conserva tema actual mediante `applyIconPackOnly`; al elegir ADW guarda package id sin reescribir IDs de tema ni la preferencia legacy del pack. `Apps.kt` aplica el ADW activo a Home/dock y usa original para mappings ausentes. Un paquete ADW desinstalado cae al estilo legacy/original de forma segura.
- Se añadió `IconSelectorInstrumentedTest`: miniaturas reales y no vacías, textos y acciones por cada fila, mismo catálogo por ambas rutas, selección embebida y ADW con recreación, fixture ADW visible/detectable y fallback original. Tests existentes de `HomeNavigationTest` se adaptaron a la UI compartida manteniendo los asserts funcionales de tema y selección; no se agregó `@Ignore` ni se borró una prueba. Build NEXO debe confirmar compilación, instrumentación y suite completa.
- Scope del cambio: `Apps.kt`, `IconSelectorUi.kt`, `UpdateUi.kt`, `Home.kt`, tests instrumentados y este registro. No tocar Temas (salvo persistencia icon-only existente), Fondos, compileSdk, workflows ni E2E. No producir APK. `NEXO_STATE.md` se mantiene compacto, <15 KB.

## Pendiente resumido

- Validar Bloque 2 en Build NEXO verde para el SHA del commit; no avanzar al Bloque 3 antes del verde.
- Bloque 3: contraste/legibilidad de controles y seis temas con pruebas.
- Bloque 4: Fondos NEXO en Configuración, preview real del Home, descubrimiento dinámico Drive, fallback sistema y navegación estable.
- Bloque 5: Release/OTA dinámicos, baseline y entrega de exactamente un APK Release firmado solo tras validar todos los bloques.
