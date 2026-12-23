# Plan de la revisión (diciembre de 2026)

Revisión de código y seguridad sobre `8426bff` (0.4.0). Los identificadores (S1, B2…) son los de esa revisión.
Todo se hace en la rama `revision-seguridad`; al terminar se sube a `main` y se borra la rama.

**La rama no se publica en GitHub hasta que haya una release con S1 arreglado:** el repo es público
y este plan describe un fallo presente en la 0.4.0.

## Fase 1 · Seguridad y fiabilidad (sin cambios visibles) → 0.4.1

- [ ] S1: reproducirlo en el AVD `Skald_Shots` con el servidor falso y una app de prueba
- [ ] S1: URIs solo de la propia app; firmar solo las rutas de medios. Repetir la prueba
  - En Audiobookshelf, comprobar antes qué `contentUrl` devuelve el servidor
  - Permitir las búsquedas por voz (`searchQuery`) que lleguen por `onAddMediaItems`
- [ ] S3 + B3: portadas con identificador opaco, temporal único y caché con límite
- [ ] B1: tokens de Audiobookshelf en memoria
- [ ] B2: escritura atómica de los JSON
- [ ] S6: lista blanca de claves y de la cola al importar una copia
- [ ] B6: GitHub Actions con tests, lint y compilación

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
