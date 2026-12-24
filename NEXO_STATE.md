# NEXO Launcher — estado verificado

**Repo:** `matiascaggiano740-sudo/nexo` · **rama:** `zapia/launcher-refresh` · **HEAD:** `4cc256fdbd65808539c83d5b6e99d9550c732a51` (2026-12-24). Sin publicación en Google Play. No se generó APK para los cambios de auditoría recientes.

## Evidencia de esta ronda

- Commit `b5a58b2e`: picker legacy de fondos en Edición del Inicio con selección staged, Cancelar/Aplicar y persistencia interna de NEXO; no cambia el wallpaper global al seleccionar. Build #51432351378, instrumentación Android 35: success.
- Commit `05c2ac32`: caches de glifos/renderizados limitadas a 8/12 MiB por bytes asignados. Build #51436283841 y tests #51436283693: success.
- Commit `83ced13a`: generador de manifest schema 2 con SHA-256 por WebP. Workflow de assets #51440161960 y test #51440161991: success; assets incluyen Arcticons, Simple Icons y SVG Logos.
- Commit `b69da9d5`: test de caché sin duplicado y comprobaciones del schema/digests, incluyendo recálculo de hash de una muestra por colección. Build #51480428158, instrumentación Android 35: success; tests #51480428120: success.
- Commit documental `4cc256fd`: test #51482609597: success. El Build anterior validó código hasta `b69da9d5`; el último commit solo modificó este estado.

## Límites y pendientes

- CI/emulador no equivalen a QA física. No hay evidencia de instalación ni checklist de 34 pruebas en POCO X7 Pro/HyperOS; no afirmar compatibilidad visual o táctil allí.
- No se midieron en dispositivo PSS, tiempos de cuadro ni ANR. Los topes de caché limitan uso de esas cachés, no certifican rendimiento total.
- Las licencias de colecciones no prueban autorización de marcas. No afirmar clearance de trademarks sin permiso oficial/documentado.
- Saludo por país/idioma y alertas de temperatura/máxima-mínima quedaron como hallazgos no confirmados: falta requisito o evidencia reproducible.
- No se avanzan fases de Google Play: target/API, permisos, variante sin OTA externo, Data Safety/política, AAB, licencias de marcas y workflows requieren etapa y autorización propias. NEXO no está publicado en Play.

## Reglas de entrega

Trabajar en esta rama autorizada, cambios acotados y verificables por SHA. Antes de push, comprobar HEAD, diff y que no haya workflows activos; no cancelar CI concurrente. No debilitar tests ni usar `@Ignore`. Distinguir pruebas unitarias, instrumentación, build/firmado, emulador y QA física. No llamar final/distribuible a una Release candidata sin sus gates y autorización. No inventar casos del checklist físico.
