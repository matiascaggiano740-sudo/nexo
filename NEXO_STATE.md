# NEXO_STATE

## Relación entre packs de iconos y packs de temas

- La idea original del proyecto fue crear un pack de iconos; luego aparecieron packs de temas basados en la misma estética.
- Un pack de iconos es standalone: se puede aplicar solo y debe mantener intactos los ajustes del tema activo.
- Un pack de tema puede referenciar un pack de iconos o incluir sus recursos. Aplicar un tema completo aplica también sus iconos asociados.
- Un tema sin pack de iconos asociado sigue siendo válido: usa el pack activo o, si no se puede resolver, el icono original de la app.
- Los selectores de Iconos y Temas deben compartir una fuente de packs, aunque sus flujos de aplicación sean distintos.
- Problema conocido de Temas: contraste de textos, pendiente para etapa posterior. El trabajo previo en packs de iconos y temas fue deficiente; esto queda como contexto, no como alcance de esta etapa.

## Etapa actual — selector de Iconos (sin implementar aún)

- Alcance aprobado: miniaturas vacías y controles truncados del selector de Iconos; soporte ADW y fuente compartida de packs para que Temas pueda integrarse en una etapa futura.
- No modificar `NexoTemasUi.kt` ahora. No generar los seis packs finales ni alterar el diseño visual de Temas en esta etapa.
- Aplicar solo iconos no debe cambiar identificador ni tokens del tema activo. Aplicar tema completo conserva su asociación tema→pack existente.
- El fallback para pack sin mapeo es el icono original de la app; no sustituir logos de marcas por glifos genéricos.
- Material Symbols será fuente primaria para símbolos genéricos (Apache 2.0). Simple Icons se podrá incorporar solo tras verificar por icono licencia, fuente/guía de marca y documentarlo aquí; CC0 del proyecto no se asumirá como licencia universal de sus iconos.
- No construir APK si el diff no contiene los archivos prometidos y las pruebas correspondientes. Actualizar este estado después de cada paso, con evidencia y pendientes.
