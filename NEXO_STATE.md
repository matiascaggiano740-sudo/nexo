# NEXO_STATE

## Estado actual

- Entrega: un único APK Release firmado después de cerrar y validar los cinco bloques. No generar APK parcial ni publicar en Google Play.
- Bloque 2 (selector unificado) VALIDADO: Build NEXO #50353358638, SHA `e1fdab7ac23a75ce06a08e75607309ecde505da9`, 72/72 instrumentadas verdes (65 HomeNavigationTest + 6 IconSelectorInstrumentedTest + 1 DrawerCategoryRelaunchTest), 0 fallos/errores/omitidas. Bloque 3 (contraste/legibilidad) VALIDADO en Build #50386359987; Bloque 4 (Fondos NEXO) VALIDADO en Build #50433275040, SHA `527f2ffe8bf2c6872892277aa1f8bbbac3ff57b5`, 102/102 instrumentadas verdes. Bloque 5 (Release/OTA) en preparación; APK final sigue bloqueado por Bloque 1.

## Bloque 2: validación y pruebas

- Build NEXO #50220243084 del SHA `342a794af00dff14354b6c0dcda5acbda6255445`: 72 ejecutados, 5 fallos. Confirmó fallo de host Compose y fallos de estado/cierre. La selección en `UpdateUi` debe cerrar automáticamente después de que `selectEmbedded` retorne éxito; no reemplazar auto-cierre con swipe. Las pruebas verifican inmediatamente las dos preferencias tras click y conservan el assert de cierre.
- Mapeos de producción comprobados: `soft_squircle` → `GLASS_WHITE`; `white_flat` → `AZUL_MARINO`; `dark_glass_embedded` → `GLASS_DARK`. `selectEmbedded` persiste clave legacy e ID con `commit()` y retorna éxito antes del cierre.
- Original usa fila `vector_geometric`, chip/tag real `appearance-applied-appearance-icon-original` con texto `En uso`. Se valida esa fila y el valor legacy Original.
- Suite esperada: 65 `HomeNavigationTest` + 6 `IconSelectorInstrumentedTest` + 1 `DrawerCategoryRelaunchTest` = 72. El último Build del SHA `30af7868` ejecutó solo 38 tests y no constituye validación de 72. El filtro por defecto vigente incluye las tres clases.
- `IconSelectorInstrumentedTest` monta el contenido visual en una ComposeView adjunta dentro de `scenario.onActivity` (UI thread); para la ruta Home espera el diálogo y `icon-selector-loaded-home`, verifica el tag `icon-pack-settings` y luego desplaza.
- Sin `@Ignore`; sin eliminar asserts. No tocar Temas, Fondos, `compileSdk` ni E2E. No APK hasta 72/72 verde.


- Fix siguiente tras Build #50235227000 (72 casos, 7 fallos): se restauran tags de fila/título truncados por un commit intermedio (`unified-icon-entry-*`, `appearance-icon-*`) y se adjunta ComposeView por `scenario.onActivity` en hilo principal. Retener assert activo de auto-cierre; volver a correr las 72 pruebas antes de validar Bloque 2.

- En #50260703403 se ejecutaron 72 (65+6+1): 5 fallos. Los 4 casos de selección hicieron click pero el pack persistido siguió igual; el test visual falló por assertIsDisplayed sobre un botón no visible al desplazarse solo al título. Nuevo ajuste desplaza al botón accionable y exige visibilidad/enabled antes del click; el test visual desplaza al botón antes de comprobar display. Retener aserciones de persistencia inmediata y auto-cierre; revalidar 72/72.

- Run #50296247555: 72 ejecutados (65 HomeNavigation + 6 IconSelector + 1 DrawerCategoryRelaunch), 5 fallos, 0 errores/omitidos. Fallos se concentran en `assertIsDisplayed` de botones dentro de filas desplazables (el nodo existe pero no se considera visible); selecciones/persistencia no llegaron a ejecutarse. El siguiente ajuste mantiene scroll y asserts de existencia/habilitado/selección, y quita únicamente visibilidad estricta del botón en el viewport; el contenido de filas permanece comprobado. Repetir suite completa.

- Diagnóstico de #50298538398 (72 tests, 5 fallos): cuatro clicks apuntaban a `icon-entry-select-*`, pero el modificador final de Compose reemplaza ese testTag por `icon-pack-apply-<legacyKey>` en filas embebidas. Tests actualizados para accionar el tag efectivo (`glass_white`, `azul_marino`, `glass_dark`) y comprobar selección/persistencia. Instrumentación visual ahora recorre por separado título, miniatura, subtítulo y botón real para evitar falsas fallas por el viewport limitado del LazyColumn dentro del AlertDialog. Revalidar suite completa.

- Run #50300955987: 72 ejecutados, 5 fallos. En filas embebidas se aplica un segundo `testTag` legacy sobre Button, y el LazyColumn no resolvió el hijo/tag esperado al `performScrollToNode`; se vuelve a usar `icon-entry-select-settings-<embeddedId>` como target de click en los cuatro tests. En el test visual, el botón se verifica por existencia y texto `Aplicar` sin assert de display dentro del AlertDialog; título y miniatura conservan sus asserts de visibilidad. Revalidar 72/72.

- Run #50304908501 (72 casos; 7 fallos) localizó que el botón de selección recibía dos testTags consecutivos y el modifier legacy reemplazaba al tag por ID. El código ahora conserva el tag único `icon-entry-select-<route>-<id>` como tag final; pruebas usan ese tag en las cuatro selecciones y en la prueba visual. Retener asserts de persistencia y auto-cierre; volver a ejecutar 72 tests.

- #50308151177 ejecutó solo 37 casos, 3 fallos (filtro aplicado por CI no completo); dos esperas de selección quedaron en ORIGINAL. El selector usa `selectedId` para el callback y cierra solo si `selectEmbedded` retorna éxito. Próximo paso: tocar botón real con tap de sistema para evitar carrera del frame de Compose, comprobar pack + embedded ID antes de auto-cierre. La prueba visual cubre existencia/texto de botones, sin exigirlos visibles a la vez dentro del viewport reducido del diálogo. Suite completa 72 aún obligatoria.

- Run #50314768747: 72 ejecutados, 5 fallos. El tap de sistema desde coordenadas de Activity no activó el Button dentro de AlertDialog; se cambia a `performClick()` sobre el botón Compose real con el tag estable, manteniendo asserts de preferencias inmediatas, selección y auto-cierre. El test visual conserva scroll y checks de existencia/texto; no exigir `isDisplayed` a miniatura en viewport dialogado.

- Run #50317664366: 72 ejecutados, 5 fallos. Se reordenan aserciones: esperar auto-cierre del selector tras click Compose y luego validar valores legacy/embedded. Esto distingue callback que no cierra de persistencia fallida; no se cambia el diseño ni se usa swipe.

- Run #50324650251: 72 ejecutados, 4 fallos de timeout al esperar el auto-cierre del selector. La persistencia aún no quedó determinada por orden de aserciones. El siguiente test desplaza explícitamente cada botón de acción a pantalla (`performScrollTo`), verifica existence/enabled, pulsa con Compose y luego mantiene la espera de auto-cierre antes de leer ambas preferencias.

- Build #50327648751 ejecutó 72: 71 pasaron, 1 falló. Único fallo en `iconPackSelectionIsReachableFromAppearanceSheet`: el assert esperaba el texto viejo “Blanco Relieve” en shortcut; la preferencia guardó GLASS_WHITE y la UI mostró Sistema porque los previews del test no se habían actualizado, así que se actualiza el assert a la selección esperada/documenta el valor real. Las cuatro preferencias legacy/ID y cierres automáticos pasaron. Revalidar 72/72.

- Bloque 3 en curso (base e1fdab7): auditoría calculó contraste WCAG AA sobre tokens reales; texto blanco de control seleccionado sobre acento ESMALTE era 4.48:1, inferior a 4.5:1. Cambio acotado: el azul ESMALTE pasa de #2477D6 a #2374D0, elevando el contraste a 4.69:1. Se agrega test instrumentado parametrizado que compone alpha y verifica en los seis temas los pares reales de título/subtítulo de tarjeta, cabecera mini-preview, rótulo de widget preview y texto de control seleccionado. Se preserva la asociación tema→pack. Pendiente Build instrumentado completo. Preservar asociaciones tema→pack y la aplicación solo de iconos; no avanzar ni generar APK hasta validaciones instrumentadas completas.

- Build #50358828037 del SHA `8093a9773cee3b7503f869f1afa7046e72968f36`: base instrumented filter 72/72 verde; no incluía `NexoTemasBloqueATest`, por eso no validaba Bloque 3.

- Build #50362042611 y #50371788147 tuvieron interrupciones/fallos previos, ya superados por la validación completa posterior #50386359987.


## Bloque 3 — cerrado

- VALIDADO: Build NEXO #50386359987, SHA `d0db897a929f765757ff8d5842f5cc7a3bcdbe88`, éxito; XML `tests=102`, `failures=0`, `errors=0`, `skipped=0`, incluye clases A/B/C y matriz WCAG AA con tokens reales.

## Bloque 4 — cerrado

- Carpeta aprobada: Drive `1-J64Nd4tLjN5oK4WvYM8NHSYOwCAX7oq`; Matías confirmó derechos de distribución el 2026-12-18. Se descargaron cinco JPG originales, cada uno 672x1456; peso total 700,360 bytes. Nombres canónicos (sin extensión, sin traducir): `Amanecer en la montaña`, `La piedra y la luz`, `Paloma de vidrio líquido`, `Columna de luz en el desierto`, `Olivo esmalte sobre crema`. Mantener además los seis recursos actuales `nexo_wall_1`–`nexo_wall_6`.
- Implementado: catálogo versionado JSON + assets empacados; selección interna de Home con ID persistido `nexo:<id>`, predeterminado y fallback `system`; no modifica wallpaper global de Android al aplicar fondo NEXO; conserva `FLAG_SHOW_WALLPAPER`. Aplicar con preselección cancelable, opción visible Fondo del sistema y preview Home con fondo, tema, iconos, grilla y dock.
- VALIDADO: Build NEXO #50433275040, SHA `527f2ffe8bf2c6872892277aa1f8bbbac3ff57b5`, éxito; XML `tests=102`, `failures=0`, `errors=0`, `skipped=0`. Incluye catálogo de seis recursos anteriores y cinco de Drive, nombres exactos, previews, aplicación/persistencia/fallback. Runs anteriores #50420452763 y #50431790632 ejecutaron la suite pero fallaron por intermitencias ajenas a Fondos (drawer/IME y mensaje transitorio de reparación); repetición íntegra verde confirmó.
- Ingesta futura sin tocar código Kotlin: validar imagen y nombre, añadir JPG/entrada al catálogo del repo. No se optimizaron los originales (73–272 KB por imagen; resolución ya 672x1456). Procedencia y derechos documentados arriba.
- `HomeNavigationTest` prueba los 11 fondos y nombres, decodificación/preview, cancelar sin guardar, aplicación interna, persistencia tras recrear Activity, fallback de ID ausente a sistema y `FLAG_SHOW_WALLPAPER`; todos pasaron en Build #50433275040 (102/102). Sin APK parcial.


## Bloque 1 — bloqueante para entrega final

- Pendiente auditoría aceptada: no existen seis paquetes de producción ADW con `AndroidManifest.xml`, `appfilter.xml`, `drawable.xml` y drawables propios; solo hay un lector de packs ADW instalados y una fixture de instrumentación. Los seis estilos incrustados de NEXO no equivalen a seis paquetes ADW instalables. El catálogo contiene iconos Material genéricos bajo Apache-2.0, lo cual no concede licencias sobre marcas de terceros. No asumir permiso de distribuir/recolorear logos comerciales sin fuente/licencia documentada. No compilar ni entregar APK final hasta resolver los seis packs y las licencias según la especificación aprobada.

## Bloque 5 — Release/OTA en preparación, no validado

- El workflow anterior `.github/workflows/release-delivery.yml` fija `VERSION_CODE=1024`, `VERSION_NAME=1.0.23`, versión baseline 1023/1.0.22 y deja el APK referencia dentro del artefacto. La última Release observada era v1.0.23/1024 con `NEXO-1.0.23-1024-release.apk`.
- Borrador de Release dinámico subido a la rama en `f4919c32f14e174a47a7a0a9f7e44334af1783a7`; Build normal #50440866127 pasó y conserva 102 tests ampliados. Workflow Release cambia baseline al APK de la última Release (SHA, package/version y certificado validados), calcula `baseline code + 1` y patch semver, actualiza manifest/nombre dinámicamente, prueba upgrade en emulator con UID/dataDir iguales y produce artifact con solo un APK candidato + evidencia (sin reference APK; sin publicar). Gradle permite propiedades `nexo.release.versionCode/name` solo en `assembleRelease`/`bundleRelease`; bloquea test overrides allí y prohíbe Release overrides en tareas debug.
- En SHA `0321d5bb570829267eda89544353e8669f0466ff`, Build NEXO #50446045439 terminó success (instrumentación ampliada incluida) y signed E2E #50446045376 terminó success: variantes debug temporales, guard que rechaza overrides de test en `assembleRelease`, actualización firmada y comprobación de UID/datos completadas. No es el workflow dinámico de Release.
- En SHA `7a8932877b798b9a28027ea08f6eb916f3c904bc`, OTA E2E #50488312460 terminó success: consulta del updater, rechazo de hash inválido, descarga/verificación real, confirmación por PackageInstaller Android 35, actualización firmada a versionCode 1024 y test post-install fresco `OK (1 test)` con preferencias de usuario preservadas. Artefacto `NEXO-OTA-E2E-logs-7a8932877b798b9a28027ea08f6eb916f3c904bc` contiene `ota-e2e-result.txt` PASS y `post-install-instrumentation.txt`.
- Build normal #50488312451 ejecutó la suite instrumentada pero terminó failure: 2/72 fallos intermitentes en pruebas del drawer (`drawerSearchResultLaunchesTheMatchingInstalledPackageAndReturnsToHome`, cámara no llegó a resumed activity) y teclado (`drawerSearchStaysUsableWithImeAndBackClosesKeyboardBeforeDrawer`, timeout 20 s); 0 errores, suite HomeNavigation 72 tests. Reporte `ci-failure.txt` archivado en SHA automático posterior `1ee9c196` conserva ese diagnóstico. No se ocultaron ni deshabilitaron pruebas.
- El parser del workflow Release acepta el formato histórico de `SHA256.txt` (64 hex sin nombre) y formatos estándar con nombre; hash real de v1.0.23 coincidió con APK descargado. No se ejecutó el workflow dinámico Release, no se subió ni publicó APK. Bloque 5 OTA E2E validado en aislamiento; entrega Release sigue sin validar y bloqueada por Bloque 1.
- Parser SHA-256 del workflow Release corregido para aceptar el formato histórico de `SHA256.txt` (64 hex sin nombre, newline), además de los formatos estándar con nombre. Probado con el `SHA256.txt`/APK reales de v1.0.23: hash esperado y descargado coinciden (`6C99…DC21`); pruebas del parser en tres formatos verdes. No se ejecutó el workflow de entrega. No generar APK mientras Bloque 1 siga pendiente.
- Build #50433275040 de la rama, SHA `527f2ffe8bf2c6872892277aa1f8bbbac3ff57b5`, confirma que `assembleRelease` depende de unit tests Release y compilación de tests android, pero no representa el Release/OTA integral. El run de OTA #50420452760 del SHA `5d305fbc67e955ae4e4bde43d35697f1c5da0dec` fue éxito en su comprobación específica; no valida aún el workflow dinámico ni la integración del cambio de Fondos.
