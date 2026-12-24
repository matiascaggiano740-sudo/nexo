# NEXO Launcher — estado verificado y plan API 36

**Repo:** `matiascaggiano740-sudo/nexo` · **rama:** `zapia/launcher-refresh`. Sin publicación en Google Play.

## Cambios validados antes de API 36

- `b5a58b2e`: selector legacy de fondos con preselección cancelable y Apply interno de NEXO; Build #51432351378 verde Android 35.
- `05c2ac32`: cachés por bytes (8 MiB glifos, 12 MiB renderizados); Build #51436283841 y tests #51436283693 verdes.
- `83ced13a`: manifest de icon packs schema 2 con SHA-256 por WebP; generación/test #51440161960/#51440161991 verdes.
- `b69da9d5`: pruebas de caché y hashes, Build completo #51480428158 incluido emulador Android 35 verde; tests #51480428120 verdes.
- `ac4df7c4`: estado documental compactado; `NEXO_STATE.md` quedó en 2.573 bytes.

## Actualización solicitada a API 36

Cambio en preparación: `compileSdk=36`, `targetSdk=36`, AGP 8.10.2 y CI/Release emulator API 36. AGP 8.10 soporta como máximo API 36; Gradle runner configurado en 8.14.4. Este cambio requiere Build, instrumentación y Release candidata verde en API 36 antes de entregar APK. API 36/target 36 no certifica cumplimiento total de Play.

## Pendientes/gates

- No generar ni entregar APK hasta que Build e instrumentación Android 36 pasen; luego generar Release firmada desde el SHA exacto y verificar firma/hash/identidad/actualización in-place.
- La actualización de target puede cambiar comportamiento de sistema; revisar errores del emulador/API36 y corregir sin debilitar tests.
- QA física en POCO X7 Pro/HyperOS y checklist de 34 casos no ejecutados; no afirmar verificación física.
- No se midieron PSS, tiempos de cuadro ni ANR en dispositivo.
- Licencias de colecciones no prueban autorización de marcas. Play aún requiere revisión independiente de permisos, privacidad/Data Safety, OTA variante Play, licencias/marcas, AAB y workflows. No publicar en Play sin autorización.
- No inventar casos del checklist físico ni convertir hipótesis de saludo/temperatura en defectos confirmados.

## Reglas de cambio

Trabajar solo en `zapia/launcher-refresh`; antes de push revisar HEAD/diff y CI activa; sin force push, sin debilitar pruebas y sin `@Ignore`. Diferenciar unit tests, instrumentación, Release firmada, emulador y QA física.
