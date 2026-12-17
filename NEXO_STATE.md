# NEXO_STATE

## Contexto conocido para etapas futuras — Temas (fuera del alcance actual)

- La idea original del proyecto fue crear un pack de iconos; después se plantearon packs de temas basados en la misma estética.
- El trabajo previo en packs de iconos y packs de temas fue deficiente. En Temas se reportaron problemas de contraste y legibilidad de textos.
- Problema conocido de Temas: contraste de textos, pendiente para etapa posterior.
- No modificar `NexoTemasUi.kt` ni abordar Temas en la etapa actual del selector de Iconos.

## Etapa actual — selector de Iconos

- Alcance: soporte ADW para packs de iconos, selector y pipeline verificable; incluye las dos rutas que abren el mismo selector.
- No asumir que Simple Icons completo es libre para uso comercial. Usar Material Symbols como fuente primaria; incorporar un icono de Simple Icons solo tras verificar y documentar individualmente licencia y guía de marca.
- No cambiar código ni construir/publicar APK si el diff no contiene los archivos prometidos y las pruebas que cubren el cambio.
