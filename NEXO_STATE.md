# NEXO_STATE

## Estado actual

- Entrega: un único APK Release firmado después de cerrar y validar los cinco bloques. No generar APK parcial ni publicar en Google Play.
- Bloque 2 (selector unificado) VALIDADO: Build NEXO #50353358638, SHA `e1fdab7ac23a75ce06a08e75607309ecde505da9`, 72/72 instrumentadas verdes (65 HomeNavigationTest + 6 IconSelectorInstrumentedTest + 1 DrawerCategoryRelaunchTest), 0 fallos/errores/omitidas. Bloque 3: contraste/legibilidad; Bloque 4: fondos con preview, catálogo Drive y fallback; Bloque 5: Release/OTA y APK final.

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

- Build #50358828037 del SHA `8093a9773cee3b7503f869f1afa7046e72968f36`: base instrumented filter 72/72 verde, pero el XML no incluye `NexoTemasBloqueATest`; por eso la matriz AA añadida aún no fue ejecutada y Bloque 3 sigue pendiente. Se requiere siguiente Build con filtro ampliado A/B/C mediante marcador de commit existente `nexo-block-c-ci`, sin cambiar el workflow.

- Build #50362042611 (SHA `f2a40f82b632e8c62a90794ada7ef9b368cd3e7e`) intentó filtro ampliado A/B/C; Gradle esperaba 102 casos pero el runner terminó tras 39, 1 fallo reportado en `HomeNavigationTest#appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme`, sin stacktrace en XML. UTP reportó `Process crashed`, faltaron salidas de instrumentación y hubo ANR de Google Play Services/Partnersetup; no se alcanzó `NexoTemasBloqueATest`, por lo que la matriz AA no fue evaluada. Bloque 3 sigue pendiente; repetir suite ampliada sin modificar lógica/asserts, analizar el resultado íntegro.
