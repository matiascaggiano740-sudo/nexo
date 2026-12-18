
## Bloque 3

- VALIDADO: Build NEXO #50386359987, SHA `d0db897a929f765757ff8d5842f5cc7a3bcdbe88`, run success; artefacto XML: `tests=102`, `failures=0`, `errors=0`, `skipped=0`. Incluye suites base, A/B/C y matriz WCAG AA basada en tokens reales de los seis temas.

## Bloque 4 — implementación en curso

- Fuente aprobada: carpeta Drive `1-J64Nd4tLjN5oK4WvYM8NHSYOwCAX7oq`; el usuario confirmó derechos para distribuir los archivos el 2026-12-18. Se encontraron cinco JPEG 672x1456, en total 700,360 bytes. Nombres canónicos (sin traducción): `Amanecer en la montaña`, `La piedra y la luz`, `Paloma de vidrio líquido`, `Columna de luz en el desierto`, `Olivo esmalte sobre crema`. Conservar los seis recursos originales `nexo_wall_1`–`nexo_wall_6`.
- La implementación de selector actual guardaba `wallpaper_id`, pero cambiaba el wallpaper global con WallpaperManager. Se está sustituyendo por fondo interno de Home, ID persistido `nexo:<id>`, predeterminado `system`, fallback seguro a system; `FLAG_SHOW_WALLPAPER` se conserva. La hoja permite preselección/cancelación y acción Aplicar, con opción explícita Fondo del sistema y previsualización fiel Home/iconos/dock.
- Incorporación de assets como catálogo JSON versionado más JPG bajo `app/src/main/assets/wallpapers/`; futuros fondos se incorporan añadiendo registro + archivo validado sin editar lógica de Kotlin. Procedencia y derecho de distribución declarados por Matías; optimización no requerida para los JPG recibidos (672x1456, 73–272 KB c/u).
- Pruebas previstas: 11 recursos (6 existentes + 5 Drive), nombres exactos, preview, preselección/cancelación, aplicación interna, persistencia tras recrear Activity, fallback a system ante ID inválido/recurso faltante, FLAG_SHOW_WALLPAPER. Pendiente CI ampliada verde; no APK.
