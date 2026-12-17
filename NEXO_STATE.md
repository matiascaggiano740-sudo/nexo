# NEXO_STATE

## Catálogo cerrado de packs y temas

1. Únicos objetivos: Pack 1 Blanco plano; Pack 2 Soft Squircle; Pack 3 Esmalte Azul; Pack 4 Cristal Oscuro; Pack 5 Vidrio Blanco; Pack 6 Vector Geométrico y temas basados en esa misma estética. Prohibido inventar temas o mostrar packs genéricos como propios.
2. Conservar literalmente las claves actuales persistidas de los seis packs/temas y sus asociaciones tema→iconos; el lector ADW no puede reemplazarlas ni cambiar la selección.
3. Pack standalone: aplicar solo iconos cambia el pack seleccionado, sin alterar color, contraste ni fondo del tema activo.
4. Tema completo: aplicar exactamente los valores de color/contraste/fondo y el pack de iconos asociado a ese tema. No permitir fallback genérico.
5. Un tema sin pack asociado es válido y mantiene el pack activo; un icono individual sin mapeo puede usar el original de esa app.
6. Los selectores de Iconos y Temas comparten la fuente de packs, pero `NexoTemasUi.kt` queda fuera de esta etapa.
7. Un pack externo del emulador se etiqueta “pack de prueba/ADW externo” y no se mezcla con los seis packs propios.
8. No sustituir iconos definidos ni logos por símbolos genéricos. Si la licencia del logo no está verificada, documentarlo y dejarlo pendiente. Material Symbols primario para símbolos genéricos; Simple Icons solo con licencia individual revisada y documentada.

## Etapa actual — selector de Iconos (inconclusa)

- Alcance: reparar miniaturas vacías y controles truncados; lector ADW compartido como fuente futura. No generar los seis packs finales ni modificar el diseño de Temas.
- Pruebas obligatorias antes de aceptar: (a) los seis packs/temas aparecen con IDs/claves actuales exactos; (b) cada tema aplica valores exactos de color/contraste/fondo y pack asociado; (c) solo iconos no altera el tema activo; (d) el cambio de lector no altera resultados de selección/persistencia; (e) ninguna tarjeta vacía ni placeholder genérico; además, detección ADW en emulador, tres mapeos package→drawable, fallback original para app no cubierta y mismos packs por ambas rutas.
- Textos de tarjeta, botones y etiquetas deben mostrarse completos en densidad de emulador, sin truncamiento.
- No construir APK si el diff no incluye los archivos prometidos y sus tests. Actualizar el estado después de cada paso; no avanzar con tests fallidos u omitidos.
- Si IconPackManager 8.0 no cubre un requisito o no resulta técnicamente compatible, documentarlo y detenerse para informar antes de investigar otra alternativa.

## Paso 1 — lector ADW y fixture (bloqueado)

- Commit base de implementación/fixture: `0c4bdecd7a5e080e62a1b59b05df037f9e736959`.
- IconPackManager 8.6 bloqueó `:app:checkDebugAarMetadata` al forzar `compileSdkPreview=CinnamonBun`, incompatible con compileSdk 35.
- Selección provisional 8.0: AAR sin forceCompileSdkPreview, pero CI #? (commit `a5a71490e08ba658093c2b250ffcfe3fa62ac16a`) falla al compilar `IconPackRepository.kt`: la dependencia tiene metadatos Kotlin 2.3.0 y el compilador del proyecto es Kotlin 2.0.0. Unit tests no terminan y tests instrumentados fueron omitidos.
- La detección del fixture ADW sí se ejecutó en CI el 2026-12-17; la prueba verificó el pack instalado. La lectura del mapeo de WhatsApp falló al retornar un drawable con dimensiones intrínsecas vacías. No se han validado con éxito los tres drawables. La prueba de fallback original no reportó fallo en esa corrida.
- CI anterior también encontró que un archivo Gradle se había guardado como base64 literal; fue restaurado como texto en el commit `a5a71490e08ba658093c2b250ffcfe3fa62ac16a`. La corrida actual ya llega a compilación Kotlin y revela el bloqueo de metadatos descrito arriba.


## Experimento Kotlin 2.3.0 — en validación

- Aprobación de Matías: probar KGP 2.3.0, manteniendo compileSdk 35 y sin abordar la UI de Temas.
- Cambio limitado a `build.gradle.kts`: alinear `org.jetbrains.kotlin.android` y `org.jetbrains.kotlin.plugin.compose` de 2.0.21 a 2.3.0. AGP permanece 8.7.3; workflow usa Gradle 8.14.4.
- KGP 2.3.0 debía leer el AAR IconPackManager 8.0 compilado con metadatos Kotlin 2.3.0. En `8fb24990a657c7258e197f81cac1a09bb21bf3cb`, CI rechazó el antiguo `kotlinOptions.jvmTarget`; el ajuste mínimo migró el target equivalente a JVM 17 usando el DSL `compilerOptions`, sin cambiar bytecode, AGP 8.7.3 ni compileSdk 35.
- CI principal #49966784629 (`e09e6459576e68ba010573fd1a35693dda8a0529`) pasó compilación, unit tests y suite habitual instrumentada de Home en Android 35. Esa suite no ejecutó `IconPackRepositoryTest`.
- CI específica #49968733381, mismo commit y filtro `com.nexo.launcher.IconPackRepositoryTest`, completó compilación y unit tests, pero falló instrumentación. JUnit: 2 tests, 1 fallo, 0 errores, 0 omitidos. El fixture ADW se detecta; falló `discoversInstalledAdwFixtureAndLoadsThreeMappedRealPackages`; `missingMappingReturnsExactOriginalDrawable` pasó.
- Diagnóstico por mapeo añadido solo en `IconPackRepositoryTest.kt`, commit `39e81026724e09068a59c4bf9f690d164add2721`. CI específica #49974533062 reporta para los tres mapeos (`com.whatsapp`, `com.instagram.android`, `com.spotify.music`): recurso real encontrado, carga directa como `VectorDrawable` 126x126; `IconPackManager.loadIcon()` lo devuelve como `BitmapDrawable` -1x-1. La hipótesis sobre `res/xml/appfilter` queda descartada como causa de este fallo: la inspección de la rama `master` del repositorio upstream (no una copia de fuente versionada verificada como 8.0) muestra búsqueda del recurso `appfilter` de tipo xml; la CI además confirma que el pack fue detectado. La causa está en cómo la librería convierte los vectores cargados desde recursos.
- CI general #49972728240 pasó las 62 pruebas normales en Android 35, pero no ejecutó la clase ADW específica. La evidencia del fallo ADW procede del dispatch #49974533062, donde la instrumentación falló con el diagnóstico explícito de dimensiones y el test de fallback no reportó fallo.
- Conclusión: KGP 2.3.0 + IconPackManager 8.0 supera compilación, unit tests y suite normal con compileSdk 35. No hay validación satisfactoria del lector ADW porque las tres miniaturas producidas reportan -1x-1. No se hizo prueba manual en teléfono ni se generó/publicó APK.
- Siguiente paso bloqueado por las reglas de cambio: antes de editar, presentar los archivos exactos, hipótesis y prueba de fallo/reparación; investigar si el lector puede cargar iconos vectoriales con dimensión válida sin modificar assets ni aplicar sustituciones genéricas. Repetir la suite específica ADW tras cualquier reparación. No ampliar UI ni implementar la sección futura de fondos.


## Ajuste Apariencia — validación pendiente en `zapia/launcher-refresh`

- Commit de implementación/cambio de UI: `4c9844be5ef0d6c2503399604270c70181590dac`; correcciones posteriores de pruebas/layout en `d2c8eb448307bf68870e3b8c837dee5030135ae4`, `8fc522ef027d7b6b9e6855ba877f08bab75e0f2b`, `9bd17ed8555c62e4cfab1fb5bf2baf02243c98bb`, `b282bb7a7417fb7e28d0fc214c2e25a876abd937`, `bd4f6ab302ee7b5aaa2a81d360ae365263fd0a6a` y `eff243ae8c0083a5ed5517a8743447be35a4f157`.
- Auditoría solicitada: se confirmó que el commit `eff243ae8c0083a5ed5517a8743447be35a4f157` modifica solo `app/src/main/java/com/nexo/launcher/UpdateUi.kt`, con el cambio mínimo de tipo `MutableMap`→`Map` para `iconPreviews`; no contiene cambios de alcance ni edita este archivo de estado.
- En `eff243ae`, la CI de build quedó lanzada y sin resultado final confirmado en la revisión de estado. Workflow esperado: “Build NEXO” — unit tests y pruebas instrumentadas en emulador Android 35, incluyendo suite ADW cuando se despache específicamente. No declarar verde/terminado ni generar/entregar APK hasta validar JUnit.
- La CI #50002301967, commit `0640a0c4d41f92c235311ca0707757d9462e05f4`, no es evidencia para `eff243ae`; reportó tests de interfaz fallidos/ajustes de aserción. OTA de ese commit quedó como validación separada y terminó con fallo por actividad de launcher del emulador; no se usa como validación de Apariencia.
- Estado actual de Apariencia sigue pendiente: tres hojas y separación preselección/aplicar implementadas en la rama, pero la validación instrumentada reportó fallos y requiere revisión JUnit del commit correcto. Mantener el alcance en Apariencia y sus pruebas; Personalización NEXO y la barra de edición deben seguir intactas.
- Próximo paso si la CI/JUnit pasa: cerrar esta etapa del selector de Iconos y pasar a lo siguiente del plan aprobado. Si falla: registrar y reportar la causa exacta, actualizar solo el fix necesario y repetir CI; no ampliar alcance ni entregar APK.
- La especificación futura de fondos se mantiene pendiente; no implementarla hasta cerrar las etapas previas.

## Corrección de compilación instrumentada — pendiente de CI

- Causa raíz confirmada en Build NEXO #50056557911 (commit `a42833f4fc2754d0dea7e6f07ea186e9efb00bf0`, hijo documental de `eff243ae`): `:app:compileDebugAndroidTestKotlin` falló en `HomeNavigationTest.kt:2726:75` por `Unresolved reference 'hasText'`. Los unit tests pasaron; AndroidTest no compiló y por eso no se ejecutaron las pruebas instrumentadas/ADW.
- Fix aplicado: agregado solamente `import androidx.compose.ui.test.hasText` a `HomeNavigationTest.kt`; no se modificó la prueba ni sus criterios.
- Workflow: añadido `paths-ignore: [NEXO_STATE.md]` al trigger `push` de `zapia/launcher-refresh`. Un commit solo documental no debe disparar ni cancelar `Build NEXO`; el resto de pushes a la rama conserva el trigger.
- Este arreglo y la actualización de estado se registran en el mismo commit. La CI de ese commit queda pendiente de validación; no avanzar al selector de Iconos hasta que Build NEXO tenga unit tests y suite instrumentada ADW verdes.
- Alcance de esta corrección: solo el import faltante, el filtro del trigger y esta documentación; sin cambios de producción, temas, packs ni compileSdk.

## Resultado Build NEXO — commit `3cac7df` (2026-12-17)

- Run [#50060277025](https://github.com/matiascaggiano740-sudo/nexo/actions/runs/50060277025), commit `3cac7dfbe14ee536e7fa18875f888144bb2cd04d`: **failure**. El job Bash 3.2 pasó. `testDebugUnitTest` y `testReleaseUnitTest` pasaron. Android 35 compiló e instaló la instrumentación; de los 66 casos esperados, el reporte registró 39 ejecutados, 1 failure y 0 errors/skipped, antes de que el runner terminara con `Expected 66 tests, received 38`.
- Único failure JUnit: `com.nexo.launcher.HomeNavigationTest#appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme`. El archivo JUnit de `outputs/androidTest-results/connected/debug/TEST-emulator-5554 - 15-_app-.xml` contiene `<failure></failure>` vacío; el logcat específico confirma inicio, pero no expone aserción ni stacktrace. No inferir causa ni alterar el test/criterios hasta recuperar evidencia con detalle.
- Las pruebas nuevas del selector que sí aparecen en este reporte incluyen `appearanceShortcutsOpenThreeSheetsAndXDiscardsSelection`, `appearanceWallpaperSheetListsSixBundledResourcesAndPreselectionIsLocal` e `iconPackSelectionIsReachableFromAppearanceSheet`, y terminaron sin fallo registrado. No es suite ADW completa aprobada: la suite Android 35 esperada de 66 no terminó completa. No avanzar al selector de Iconos.
- Diff de `3cac7df`: `HomeNavigationTest.kt` (+1 import), `.github/workflows/build.yml` (+2 líneas para `paths-ignore: NEXO_STATE.md`) y `NEXO_STATE.md` (+8); sin cambios en temas, packs ni `compileSdk`.
- E2E separada #50060276935, mismo SHA, falló en el guard preventivo `Fail closed on branch or source mismatch` antes de compilar/instalar: el workflow espera `VERSION_CODE=1016`, `VERSION_NAME=1.0.15`, mientras el árbol contiene `1024`/`1.0.23`. Baseline obsoleto del propio workflow, ajeno al import y a la causa del fallo instrumentado; fuera de alcance de esta etapa, no tocar E2E.
- El Build NEXO publicó su resumen `ci-failure.txt` mediante un commit automático posterior a `3cac7df`; HEAD de rama observado al registrar el resultado: `fde4ebd530b579d77c6bcb3e5e836899bb44b9e4`. Para cerrar Apariencia se necesita primero recuperar la causa concreta del failure JUnit y una corrida completa en verde, incluyendo instrumentación/ADW. No hacer fix especulativo ni avanzar de fase.

## Diagnóstico del aborto instrumentado y mitigación — CI pendiente

- Diagnóstico aprobado por Matías para Build NEXO #50060277025 / commit `3cac7df`: el proceso de instrumentación murió durante `appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme`, test 39/66, PID 4559; no fue una aserción. UTP perdió el logcat a mitad de línea unos 250 ms antes del cierre. La corrida no establece cuál fue el detonante del proceso.
- Paso A aplicado en `scripts/run-instrumented-home-suite.sh`: tras capturar el código real de Gradle, y antes de salir/devolver el control que apaga el emulador, guarda en `app/build/diagnostics/home-suite/` los logcat `all` y `crash`, Dropbox `data_app_crash`, `data_app_native_crash`, `system_app_anr`, procesos de `dumpsys activity processes` filtrados por `nexo` y primeras 80 líneas de `dumpsys meminfo`. Cada dump es best-effort con serial activo (`ANDROID_SERIAL` o emulador por defecto); fallos/no coincidencias individuales quedan anotados y no reemplazan `gradle_status` ni el código de salida de pruebas.
- Paso B aplicado únicamente en `NexoSettingsDialog` de `UpdateUi.kt`: se quitó la recarga separada por `selectedIconPack` y la carga paralela de seis `async/awaitAll`; al abrir Iconos, las previsualizaciones faltantes se cargan secuencialmente en IO y se marcan en caché para no volver a solicitarlas. El preview inicial ya existente se conserva. Sin cambios de texto, layout, aserciones, timeout, temas, packs ni compileSdk.
- No se modificó `HomeNavigationTest.kt` ni el workflow E2E. La E2E #50060276935 sigue registrada como fallo previo del guard por baseline obsoleto `1016/1.0.15` frente a `1024/1.0.23`, ajeno a esta mitigación y fuera de alcance.
- Estado de validación de A+B: CI pendiente en el commit único que contiene estos cambios y esta actualización. No consultar su resultado durante esta tarea, no declarar verde, no entregar APK y no avanzar al selector de Iconos hasta verificar build + unit tests + instrumentado ADW en verde.

## Especificación futura — Fondos de pantalla de NEXO (PENDIENTE, no implementar)

**Bloqueo de alcance:** No crear código ni UI de fondos hasta cerrar la etapa del selector de Iconos y validar Kotlin 2.3.0 junto con IconPackManager 8.0. Esta sección registra requisitos solamente.

**Origen y derechos**
- Carpeta Drive designada por Matías: https://drive.google.com/drive/folders/1-J64Nd4tLjN5oK4WvYM8NHSYOwCAX7oq. Empieza vacía; Matías agregará los fondos.
- No diseñar, generar, dibujar, inventar ni sustituir fondos. Línea inicial evangélica; después podrán ampliarse estéticas de NEXO.
- El nombre del archivo sin extensión es el nombre canónico visible. No renombrar ni traducir; ejemplo: `Amanecer de Esperanza.webp` → `Amanecer de Esperanza`.
- El usuario provee assets; registrar procedencia y validar derechos/licencia para uso comercial, sin asumir que existen.

**Ingesta y empaquetado**
- La app nunca debe depender de Drive en tiempo real. Definir ingesta/sincronización acotada desde carpeta Drive o lote recibido por repo.
- Validar formato, resolución y nombre; optimizar WebP/AVIF sin pérdida visible ni inflar APK; registrar ID y nombre canónico derivados del archivo.
- Disponibles embebidos o mediante catálogo/manifiesto remoto versionado. Documentar cómo incorporar fondos nuevos sin reescribir código.

**Comportamiento del fondo**
- Default `system`: fondo vivo actual de Android, mantener `FLAG_SHOW_WALLPAPER` y compatibilidad con `activityAlwaysRequestsTheLiveAndroidWallpaper`.
- Estado persistido: `system` por defecto o `nexo:<id>`, restaurado al recrear Activity.
- En modo NEXO renderizar una capa interna con efectos y dim actuales (`wallpaper_dim`, `oscuro`, etc.); no duplicar dim sobre el wallpaper del sistema.
- Si el usuario no eligió fondo NEXO, el recurso falta o falla carga: regresar automáticamente al wallpaper del sistema. Nunca pantalla negra, gris ni placeholder vacío.

**Configuración y vista previa**
- Opción exacta en Configuración: “Fondos de pantalla de NEXO”. Al tocarla, abrir selector (hoja/pantalla/ventana) con fondos disponibles y opción visible “Fondo del sistema”.
- Cada tarjeta muestra previsualización real de Home de NEXO con iconos, dock y grilla superpuestos, no una miniatura plana aislada.
- Cerrar/cancelar vuelve a la misma sección de Configuración donde se abrió; no ir al Home del teléfono ni reiniciar navegación.

**Independencia y asociación con temas**
- Aplicar solo iconos nunca altera fondo; aplicar solo fondo nunca altera iconos ni colores/contraste.
- Aplicar tema completo establece color/contraste + iconos + fondo asociado si lo trae; sin fondo asociado conserva el fondo actual o vuelve a `system` conforme a decisión documentada y probada.
- Catálogo/IDs de fondos debe interoperar con el criterio de catálogo de iconos sin romper claves persistidas actuales.

**Tests obligatorios cuando se habilite la etapa futura**
- Default system; elegir NEXO muestra el fondo elegido y oculta el del sistema; volver a system restaura wallpaper del teléfono.
- Fallback a system ante recurso inexistente o fallo de carga; persistencia al recrear Activity.
- Nombre visible idéntico al basename del archivo aportado, sin extensión.
- Previsualización real del Home con iconos/dock/grilla; sin tarjeta vacía/placeholders.
- Cancelar/cerrar vuelve a la misma pantalla de Configuración.
- Compatibilidad con `FLAG_SHOW_WALLPAPER`/test de wallpaper vivo.
- Contraste/legibilidad de textos e iconos sobre cada fondo.

- No implementar nada de esta sección durante la etapa actual. El requisito exacto de tema sin fondo asociado (mantener fondo actual vs. `system`) debe aclararse/decidirse antes de codificar porque la especificación admite ambas opciones.

## Build NEXO de `3cac7df` — resultado final (fallo instrumentado)

- Validación consultada una vez, ya con el workflow finalizado. Workflow "Build NEXO" #50060277025 (run #996), commit `3cac7dfbe14ee536e7fa18875f888144bb2cd04d` ("fix: import hasText and ignore state-only CI pushes"), push a `zapia/launcher-refresh`. Inicio 2026-12-17 13:08:49 UTC; fin 13:17:33 UTC. Conclusión final: `failure`.
- Job "Validate diagnostic script with macOS Bash 3.2": `success`. Job "Build and instrumented emulator tests": `failure`. Pasos con `success`: checkout exacto, auditoría de seguridad de procesos, tests unitarios (`testDebugUnitTest testReleaseUnitTest`), sintaxis del script de diagnóstico y preparación del SDK. Paso con `failure`: "Ejecutar pruebas instrumentadas en emulador Android 35". El paso "Publicar resumen de fallos instrumentados" hizo `success` y publicó `ci-failure.txt` en el commit `fde4ebd` ("nexo-ci: failure summary"), hijo de `3cac7df`.
- Filtro efectivo según el log del paso instrumentado: `NEXO_HOME_TEST_FILTER=com.nexo.launcher.HomeNavigationTest,com.nexo.launcher.DrawerCategoryRelaunchTest`; `instrumentation_filter=com.nexo.launcher.HomeNavigationTest,com.nexo.launcher.DrawerCategoryRelaunchTest`. El mensaje de `3cac7df` no contiene `nexo-block-c-ci`, por eso se aplicó el filtro por defecto de dos clases.
- Resultado instrumentado: se esperaban 66 tests (las dos clases del filtro); se ejecutaron 39; 38 pasaron y 1 falló. `DrawerCategoryRelaunchTest` no llegó a ejecutarse. El runner se detuvo con `INSTRUMENTATION_FAILED`: "Test run failed to complete. Expected 66 tests, received 38".
- JUnit XML (único archivo generado): clase `com.nexo.launcher.HomeNavigationTest` con 39 tests, 1 failure, 0 errors, 0 skipped. Test fallido: `appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme` (6.214 s). El elemento `<failure>` está vacío; no hay mensaje de aserción ni traza en el XML, en el log de Gradle ni en el resumen `ci-failure.txt`. El logcat de ese test termina durante su ejecución y no registra `FATAL EXCEPTION` ni cierre del proceso. Con esta evidencia no se puede demostrar la causa exacta del fallo; solo se confirma el fallo y la interrupción del runner en 39/66.
- Conclusión: la corrección de compilación de `3cac7df` funciona (compila androidTest, unit tests verdes y se ejecutan 39 tests instrumentados), pero la etapa de Apariencia/selector de Iconos NO queda validada ni cerrada porque el JUnit no está verde. No generar ni entregar APK. No avanzar al cierre de la etapa ni a lo siguiente del plan aprobado.
- E2E separada: la falla del workflow E2E corresponde a baseline desactualizado (1016/1.0.15 frente a 1024/1.0.23); se registra como ajena a `3cac7df` y fuera de esta etapa. No se tocó nada de E2E.
- Próximo paso: revisar por qué falló `appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme` y por qué el runner se detuvo en 39/66; aplicar solo el fix mínimo necesario y repetir "Build NEXO". No volver a lanzar CI por cambios solo documentales: este commit modifica únicamente `NEXO_STATE.md` y el trigger de `Build NEXO` ignora ese archivo.


## Fix assertion text match — CI pendiente

- Causa exacta en Build NEXO #50069076960, commit `81117bbe0eb7df4edffcb16451051935e8a7f05f`: el único fallo fue `appearanceKeepsPersonalizationNexoControlsPresent`, `HomeNavigationTest.kt:2731`. `onNodeWithText("Oscurecer fondo", useUnmergedTree = true)` buscaba coincidencia exacta, pero la UI presenta `Oscurecer fondo · X%`. JUnit confirmó `assertExists` sin hallar el texto exacto.
- Resultado previo: unit tests verdes; instrumentación Android 35 ejecutó los 66/66 tests, con 1 fallo de aserción y 0 errores/omitidos. `DrawerCategoryRelaunchTest` sí se ejecutó. El artefacto `NEXO-build-and-test-diagnostics` incluyó `app/build/diagnostics/home-suite/`; logcat crash vacío y Dropbox sin entradas para app crash, native crash ni ANR.
- Fix mínimo: en `appearanceKeepsPersonalizationNexoControlsPresent`, la consulta del control usa `substring = true`; mantiene el criterio de presencia y no cambia texto de UI ni código de producción.
- CI de este fix queda pendiente. No avanzar al selector de Iconos hasta que Build NEXO (unit tests + instrumentación Android 35/ADW requerida) termine verde.


## Entrega integral única — estado de trabajo actualizado (2026-12-17)

- El usuario redefinió el objetivo como **un único APK final**, sin artefactos parciales ni publicación en Google Play. Deben cerrarse en el mismo resultado funcional los seis packs, temas/contraste, fondos Drive dinámicos, sincronización, OTA/Release y suite completa; no avanzar por entregas intermedias ni pedir aprobaciones intermedias. No publicar candidatos durante el desarrollo.
- Base de trabajo confirmada: rama `zapia/launcher-refresh`, HEAD anterior `0f47aebb9b1553d8eebf72f63fdca059382d14b1`; no había corrida activa al comenzar esta fase. El fallo de Build NEXO #50072303191 sobre `fe00666d` fue un crash real durante `longPressDragMovesAnAppIntoAnEmptyHomeCellAndPersistsIt`: PID 4413, `IllegalStateException: Must run runDetachLifecycle() once after runAttachLifecycle() and before markAsDetached()` durante `MainActivity` teardown. Dropbox `data_app_crash` contiene el evento; native crash y system ANR no tienen entradas. Los diagnósticos nuevos sí están en `NEXO-build-and-test-diagnostics`.
- Mitigación/diagnóstico inicial aplicado aquí: BOM Compose `2025.04.01` → `2025.08.00`, que fija `androidx.compose.ui` y `ui-test-junit4` en 1.9.0. Issue de Compose 314128080 identifica la máscara de excepciones de teardown de ActivityScenario/Compose Test y marca la corrección de teardown disponible desde Compose UI test 1.9.0. La aserción ya usa `substring = true` en `HomeNavigationTest.kt:2731`. No modificar tests/criterios para ocultar crash; volver a ejecutar las 66+ pruebas y leer home-suite si persiste.
- Drive designado fue inspeccionado con el usuario conectado y se concedió enlace público lector en la carpeta `1-J64Nd4tLjN5oK4WvYM8NHSYOwCAX7oq`. Contiene cinco imágenes JPEG 672×1456: “Amanecer en la montaña”, “Columna de luz en el desierto”, “La piedra y la luz”, “Olivo esmalte sobre crema” y “Paloma de vidrio líquido”. Descarga autenticada local verificada. Listado HTML público funciona (`drive.google.com/embeddedfolderview?id=...`) y descargas anónimas por `drive.google.com/uc?export=download&id=<id>` funcionan con urllib/requests; curl del sandbox no siguió el redirect y por eso su primer intento quedó vacío. Implementar sincronizador autenticado/robusto o cliente Drive público HTML/UC, con caché WebP/SHA-256 y recursos fallback; nombres exactos derivados del basename remoto. No inventar ni diseñar fondos.
- La carpeta antes vacía ya contiene los cinco fondos anteriores y su permiso público amplía la exposición a cualquier persona con el enlace; no revertir sin instrucción. No escribir ni editar archivos en Drive.
- Catálogo de logos: fuente Simple Icons 15.13.0 enumera metadatos; paquete entero CC0 no equivale a licencia CC0 de cada marca. Para logos mainstream (WhatsApp, Instagram, Spotify, Google, etc.) el campo individual no declara licencia; documentar y no tratar como derecho comercial. Preferir descargar solo logos con licencia comercial explícita o fuente/guía oficial y mantenerlos trazables; Material Symbols (Apache-2.0) solo para conceptos genéricos, no marcas. La muestra consultada incluía 46 íconos con Apache-2.0, 11 CC0, 14 CC-BY-4.0, 4 CC-BY-3.0, 3158 sin licencia individual. No generar logos genéricos para reemplazar marcas.
- Reutilizar las seis claves actuales de `IconTheme`/`NexoTema`; la implementación actual contiene artefactos únicamente para GLASS_DARK y GLASS_WHITE y numerosos fallbacks procedurales. Pipeline/ADW y los seis packs aprobados siguen pendientes y requieren lector que realmente entregue drawables con dimensiones positivas; `IconPackManager 8.0` históricamente retorna -1×-1 desde VectorDrawable. Mantener fallback original exacto cuando falte mapping. La grilla de Iconos debe compartir un solo catálogo/recurso entre Ajustes y Configurar.
- Fondos: la Activity ya conserva `FLAG_SHOW_WALLPAPER`, pero Home solo dibuja capas de dim/tinte; el selector existente está hardcodeado a seis `nexo_wall_1..6` sin previsualización real del Home y el edit dialog aplica `WallpaperManager.setBitmap`. Implementar fondo de sistema default, catálogo dinámico Drive, fallback seguro y previsualización Home real; integrar las cinco imágenes existentes y futuros archivos por nombre/hash sin rehacer código.
- Temas: 6 temas existentes con claves y asociaciones por conservar. Añadir validación de contraste accesible (texto/controles/tarjetas sobre superficies) y pruebas de legibilidad sin introducir nuevos temas. Solo aplicar pack no puede alterar el tema.
- E2E obsoleta `signed-upgrade-e2e.yml` sigue hardcodeada a 1015/1.0.14→1016/1.0.15 y artifact ID viejo; está explícitamente fuera de este primer fix y no se debe activar aún. Plan: sustituir por lectura dinámica y referencia 1023/1.0.22 ya compatible con la Release 1024/1.0.23, sin cambiar certificado; validar upgrade in-place y datos. `release-delivery.yml` ya produce `NEXO-1.0.23-1024-Release-<sha>` sin publicar y su verificación emulador 1023→1024 usa cert SHA-256 existente `058532948c51385e15884cb14dc6a916deb3bc8d42d170a1c70336467d99a463`. Ese artefacto se ejecuta solo después de toda la validación funcional verde; el APK se entrega una sola vez al final y la prueba física POCO X7 Pro queda claramente identificada.
- Estado actual: cambios de esta actualización son solo Compose BOM + esta nota de estado y CI pendiente; `compileSdk=35`, KGP/Kotlin 2.3.0, AGP 8.7.3, IconPackManager 8.0 y firma intactos. El build/unit/instrumental sobre el commit actualizado está pendiente. Mantener las excepciones históricas en esta sección, no reportar verde hasta JUnit completo.
- Próximos trabajos integrados tras esta prueba: (1) resolver crash de Compose drag/teardown de forma comprobable; (2) pipeline de assets de iconos licencia-verificados y contratos/fixture ADW con drawables positivos; (3) dos rutas selectoras comparten catálogo/previews y accesibilidad; (4) aplicar tema/solo pack y contraste, preservar persistencia; (5) incorporar cinco fondos Drive + sincronización, preview real, fallback y test de persistencia/cancelación; (6) actualizar OTA workflow baseline/versiones; (7) suite completa, Android 35, verificación Release firmada y upgrade in-place en emulador; (8) construir/entregar exactamente un APK final POCO X7 Pro installable/no Play. No APK candidato parcial ni avance/fin de fase comunicado.

## Build NEXO de `a6fad01b` — resultado final (verde)

- Validación consultada una sola vez, ya con el workflow finalizado. Workflow "Build NEXO" #50084953212 (run #999), commit `a6fad01b778569c8d0022d7d71bdf42600cfe4b8` ("fix: upgrade Compose testing to 1.9 for teardown diagnostics"), push a `zapia/launcher-refresh`. Inicio 2026-12-17 15:11:05 UTC; fin 15:27:22 UTC (16m 17s). Conclusión final: `success`.
- Jobs: "Validate diagnostic script with macOS Bash 3.2" `success` (15:11:11–15:11:21 UTC). "Build and instrumented emulator tests" `success` (15:11:08–15:27:21 UTC); tests unitarios `testDebugUnitTest testReleaseUnitTest` `success`; paso instrumentado en emulador Android 35 `success`; el paso "Publicar resumen de fallos instrumentados" se omitió por `if: failure()`; el artefacto `NEXO-build-and-test-diagnostics` (id 17131782536) se subió con éxito.
- Filtro efectivo: `HomeNavigationTest,DrawerCategoryRelaunchTest` (`NEXO_HOME_TEST_FILTER`).
- Resultado instrumentado: **66 de 66 tests ejecutados, 0 fallos, 0 errores, 0 omitidos** (JUnit `tests=66, failures=0, errors=0, skipped=0`, tiempo 481,743 s; `Finished 66 tests`; `BUILD SUCCESSFUL in 9m 40s`). Por clase: `HomeNavigationTest` 65/65 y `DrawerCategoryRelaunchTest` 1/1 (`organizerCategorySurvivesClosingAndRelaunchingNexo`, 12,743 s). `longPressDragMovesAnAppIntoAnEmptyHomeCellAndPersistsIt` pasó (5,354 s) y `appearanceKeepsPersonalizationNexoControlsPresent` pasó con la coincidencia por `substring = true`.
- Diagnósticos `home-suite` del artefacto: `logcat-crash.txt` solo tiene `capture=ok` (11 bytes); Dropbox `data_app_crash`, `data_app_native_crash` y `system_app_anr` sin entradas; `logcat-all.txt` sin `FATAL EXCEPTION`, `runDetachLifecycle` ni `Unable to destroy activity`; `gradle-exit-code.txt` = `0`. No hubo crash de teardown.
- Causa del teardown anterior (Build NEXO #50072303191 sobre `fe00666d`, fallo): crash real durante `longPressDragMovesAnAppIntoAnEmptyHomeCellAndPersistsIt` al destruir `MainActivity` (PID 4413). `Activity.performDestroy` → `WrappedComposition.dispose` → `CompositionImpl.dispose` → `UiApplier.onClear` → `LayoutNode.detach` → `Modifier.Node.runDetachLifecycle$ui_release`, con `IllegalStateException: Must run runDetachLifecycle() once after runAttachLifecycle() and before markAsDetached()`; Dropbox `data_app_crash` lo registró. Fue un fallo de ciclo de vida/detach de nodos Compose en el teardown con Compose 1.8.x, no de la lógica de la prueba; con Compose 1.9.0 ya no se reprodujo.
- Cambio de BOM: en `app/build.gradle.kts`, `androidx.compose:compose-bom:2025.04.01` → `2025.08.00` tanto en `implementation` como en `androidTestImplementation`, lo que fija `androidx.compose.ui` y `ui-test-junit4` en 1.9.0. Con ese cambio los 66 tests pasaron sin crash de teardown. No se modificó código de producción, tests ni criterios para ocultar el fallo.
- Nota de compatibilidad lint/AGP 8.7.3 vs Compose 1.9: Compose 1.9 exige AGP/Lint 8.8.2 o superior para sus checks de lint (documentación oficial de Compose). El proyecto mantiene AGP 8.7.3 y `compileSdk=35`; la compilación de tests unitarios/release y androidTest debug con Compose 1.9 pasó en esta corrida. "Build NEXO" no ejecuta lint ni `assembleRelease`/`lintRelease`, así que esos checks no quedan validados. Antes de un pipeline de Release con lint, elegir una vía: (a) subir AGP a 8.8.2 o superior (Gradle 8.14.4 ya cumple el mínimo 8.10.2), o (b) fijar solo la versión de lint con `android.experimental.lint.version=8.8.2` en `gradle.properties`, sin cambiar AGP. No se cambió AGP en este commit.
- Alcance de `a6fad01b` (`git show --stat`): solo `NEXO_STATE.md` (+16) y `app/build.gradle.kts` (+2/-2). Confirmado: no se tocaron temas, packs, `compileSdk`, iconos ni workflows E2E; KGP/Kotlin 2.3.0, IconPackManager 8.0, firma y AGP 8.7.3 quedaron intactos. `signed-upgrade-e2e.yml` sigue fuera de esta etapa. El commit documental de este registro no dispara Build NEXO (`paths-ignore: NEXO_STATE.md`).
- Estado de la etapa: Build NEXO en verde y teardown resuelto de forma comprobable (66/66, sin crash). No se generó ni entregó APK; el APK final y las etapas siguientes siguen pendientes según el plan aprobado.
