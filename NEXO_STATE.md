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
- No se ha probado detección del fixture, lectura de drawables ni fallback en emulador. La compatibilidad de 8.0 queda como limitación técnica pendiente de decisión; no buscar otra librería/versión ni tocar compileSdk/Kotlin hasta informar y recibir indicación.
- CI anterior también encontró que un archivo Gradle se había guardado como base64 literal; fue restaurado como texto en el commit `a5a71490e08ba658093c2b250ffcfe3fa62ac16a`. La corrida actual ya llega a compilación Kotlin y revela el bloqueo de metadatos descrito arriba.


## Experimento Kotlin 2.3.0 — en validación

- Aprobación de Matías: probar KGP 2.3.0, manteniendo compileSdk 35 y sin abordar la UI de Temas.
- Cambio limitado a `build.gradle.kts`: alinear `org.jetbrains.kotlin.android` y `org.jetbrains.kotlin.plugin.compose` de 2.0.21 a 2.3.0. AGP permanece 8.7.3; workflow usa Gradle 8.14.4.
- Hipótesis: KGP 2.3.0 leerá el AAR IconPackManager 8.0 compilado con metadatos Kotlin 2.3.0. La CI debe compilar, pasar unit tests y luego ejecutar tests instrumentados de ADW.
- No ampliar el alcance ni generar APK; resultado automático/manual se anotará después de la corrida.
