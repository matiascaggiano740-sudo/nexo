# NEXO_STATE

## Catálogo cerrado de packs y temas

- Únicos objetivos: Pack 1 Blanco plano; Pack 2 Soft Squircle; Pack 3 Esmalte Azul; Pack 4 Cristal Oscuro; Pack 5 Vidrio Blanco; Pack 6 Vector Geométrico, y los temas basados en esa misma estética. No inventar ni presentar packs/temas genéricos como propios.
- Las claves actuales persistidas de los seis packs y temas deben conservarse literalmente; cambiar IconPackManager no puede alterar selección, persistencia ni asociación tema→iconos. Verificar las claves reales antes de cualquier migración.
- Pack de iconos standalone: aplicar solo iconos cambia únicamente el pack elegido; conserva los valores de color, contraste y fondo del tema activo.
- Tema completo: aplicar tema establece sus valores de color/contraste/fondo y exactamente su pack asociado; sin fallback a un pack genérico.
- Un tema sin pack asociado sigue siendo válido y conserva el pack activo; solo el icono individual no cubierto puede caer al original de esa app.
- Selector de Iconos y selección de pack en Temas deben compartir fuente de packs, sin cambiar `NexoTemasUi.kt` en esta etapa.
- Packs externos de prueba se identifican explícitamente como “pack de prueba/ADW externo” y no se mezclan con el catálogo propio.
- Prohibido usar iconos genéricos como sustituto de iconos definidos o logos. Si falta licencia verificada para un logo, documentarlo y dejarlo pendiente; no reemplazarlo.
- Problema conocido de Temas: contraste de textos, pendiente para etapa posterior; no abordarlo ahora.

## Etapa actual — selector de Iconos (sin concluir)

- Alcance: corregir miniaturas vacías y botones/etiquetas truncados, con lector ADW y fuente compartida preparada para futuro. No generar ahora los seis packs finales ni alterar la UI de Temas.
- Material Symbols es la fuente primaria para símbolos genéricos. Simple Icons solo tras verificar licencia individual y documentar el asset en este archivo; nunca asumir que toda la colección permite uso comercial.
- IconPackManager 8.0 es lector ADW únicamente; no agrega ni sugiere temas. No modificar las claves persistidas por cambiar su versión.
- Si ADW 8.0 no cubre una función requerida, registrar la limitación técnica aquí y detenerse para informar antes de investigar alternativas.
- No construir APK hasta que el diff incluya los archivos prometidos y sus tests. Un paso no avanza mientras un test requerido falle o no se haya ejecutado.

## Paso 1 — lector ADW y fixture (pendiente de prueba)

- Commit inicial del repositorio/fixture: `0c4bdecd7a5e080e62a1b59b05df037f9e736959`.
- La primera CI falló por `forceCompileSdkPreview=CinnamonBun` en IconPackManager 8.6. Se eligió 8.0 por su AAR compatible con el nivel de SDK del proyecto.
- La siguiente CI falló porque una actualización automatizada guardó `app/build.gradle.kts` como contenido Base64 literal. Causa identificada; archivo se restaura en texto legible en el commit actual. No se ejecutaron tests instrumentados del fixture en esas corridas.
- La verificación siguiente debe compilar, correr los tests unitarios y ejecutar el fixture ADW en emulador; hasta entonces paso 1 no está validado.
