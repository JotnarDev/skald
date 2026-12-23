# Plan de la revisión (diciembre de 2026)

Revisión de código y seguridad sobre `8426bff` (0.4.0). Los identificadores (S1, B2…) son los de esa revisión.
Todo se hace en la rama `revision-seguridad`; al terminar se sube a `main` y se borra la rama.

**La rama no se publica en GitHub hasta que haya una release con S1 arreglado:** el repo es público
y este plan describe un fallo presente en la 0.4.0.

## Fase 1 · Seguridad y fiabilidad (sin cambios visibles) → 0.4.1

- [x] S1: reproducido en el emulador (la vía clásica de Android; con Media3 una app ajena ya solo podía leer)
- [x] S1: URIs solo de la propia app; firmar solo las rutas de medios. Prueba repetida
- [x] S3 + B3: portadas con identificador opaco, temporal único y caché con límite
- [x] B1: tokens de Audiobookshelf en memoria
- [x] B2: escritura atómica de los JSON
- [x] S6: lista blanca de ajustes y de la cola al importar (también `tagger_url`: solo en casa o en tu servidor)
- [ ] B6: workflow y Dependabot escritos; falta verlo pasar en GitHub (al subir la rama)

## Fase 2 · Firma y privacidad → 0.5.0

- [ ] S5: clave de release propia con rotación (`--rotation-min-sdk-version 28`; paso aparte de Gradle).
  Conservar la clave de depuración. Las debug dejarán de instalarse sobre la release: actualizar `CLAUDE.md`
- [ ] S2: limitar quién lee la biblioteca (probar Android Auto, widget y controles externos)
- [ ] S4: Music Tags por HTTPS si se puede; aviso de HTTP fuera de casa y del modo `legacy`
- [ ] S7: interruptor de TheAudioDB y sección de privacidad en el README
- [ ] S8: limitar el texto de `MEDIA_PLAY_FROM_SEARCH`
- [ ] B4: rutas casa/fuera sin bloqueos y comparadas por host, puerto y segmentos
- [ ] B7: no tragarse `CancellationException`
- [ ] Aviso de nueva versión
- [ ] Baseline Profile

## Fase 3 · Cambios visibles (diseño aprobado antes) → 0.6.0

- [ ] Textos a `strings.xml` y traducción al español
- [ ] Accesibilidad
- [ ] B5: pantallas `ui/rd` en tablet y TV, borrando las antiguas
- [ ] Transición de elemento compartido, retroceso predictivo, hápticos

## Para después

Series, estadísticas de libros, letras palabra por palabra, Jellyfin y demás ideas de la revisión.
La versión de escritorio, como proyecto aparte.

## Visto al probar en el Pixel (ya pasaba antes; por decidir)

- [ ] Al reabrir la app tras cerrarse, no vuelve el mini-reproductor con lo último (sí sale en "Continue")
- [ ] Las descargas guardan solo el audio: sin conexión pueden faltar la carátula y la letra
