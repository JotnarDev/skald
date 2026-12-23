# Plan de la revisión (diciembre de 2026)

Revisión de código y seguridad sobre `8426bff` (0.4.0). Los identificadores (S1, B2…) son los de esa revisión.
Todo se hace en la rama `revision-seguridad`; al terminar se sube a `main` y se borra la rama.

La fase 1 se publicó como 0.4.1; la rama sigue para las fases 2 y 3.

## Fase 1 · Seguridad y fiabilidad (sin cambios visibles) → 0.4.1

- [x] S1: reproducido en el emulador (la vía clásica de Android; con Media3 una app ajena ya solo podía leer)
- [x] S1: URIs solo de la propia app; firmar solo las rutas de medios. Prueba repetida
- [x] S3 + B3: portadas con identificador opaco, temporal único y caché con límite
- [x] B1: tokens de Audiobookshelf en memoria
- [x] B2: escritura atómica de los JSON
- [x] S6: lista blanca de ajustes y de la cola al importar (también `tagger_url`: solo en casa o en tu servidor)
- [x] B6: GitHub Actions y Dependabot

## Fase 2 · Firma y privacidad → 0.5.0

- [x] S5: clave de release propia con rotación (`scripts/sign-release.sh`). Probada la actualización en
  emuladores con API 28 y 37. Se publica por primera vez con la 0.5.0
- [x] S2: solo ven la biblioteca las apps de confianza (sistema, acceso a notificaciones, coche). Falta probar Android Auto real
- [x] S4: Music Tags por HTTPS si se puede; aviso de HTTP fuera de casa y del modo `legacy`
- [x] S7: interruptor de TheAudioDB y sección de privacidad en el README
- [x] S8: limitar el texto de las búsquedas por voz
- [x] B4: rutas casa/fuera comparadas por host, puerto y segmentos. La espera al fallar una petición se queda como está
- [x] B7: las corrutinas canceladas siguen canceladas
- [x] Aviso de nueva versión
- [x] Baseline Profile (se regenera con `scripts/baseline-profile.sh <serie>`; no usar las tareas de Gradle con dispositivos conectados)

## Dónde quedó (2026-12-22)

Hecho: fases 1 y 2. La 1 está publicada (0.4.1). La 2 está solo en esta rama (**sin subir ni publicar**) e
instalada en el Pixel con la firma nueva. Tablet y TV siguen con la firma anterior.

Para seguir:

- [ ] Probar la fase 2 en el Pixel: cuentas y descargas siguen; reproducir; notificación, bloqueo, widget y
  auriculares; interruptores "Find artist logos online" y "Check for new versions"
- [ ] Android Auto real (S2 sin probar ahí)
- [ ] Dependabot (#4 a #12), por decidir: aplicarlas juntas en esta rama (los plugins de Kotlin a la misma
  versión; el `com.android.test` de `build.gradle.kts` igual que el de la app) y agrupar en `dependabot.yml`
- [ ] Instalar en tablet y TV (preguntar antes: la firma nueva no tiene vuelta atrás)
- [ ] Publicar la 0.5.0 (firmada con el script; avisar en las notas de que un APK compilado por uno mismo
  no se instala encima)

Sin ver en pantalla: el interruptor "Check for new versions", "Download" con navegador y los avisos de HTTP.

## Fase 3 · Cambios visibles (diseño aprobado antes) → 0.6.0

- [ ] Textos a `strings.xml` y traducción al español
- [ ] Accesibilidad
- [ ] B5: pantallas `ui/rd` en tablet y TV, borrando las antiguas
- [ ] Transición de elemento compartido, retroceso predictivo, hápticos

## Para después

Pequeñas de la revisión, sin fase: informes de estabilidad de Compose y redibujar menos la barra de progreso;
icono temático en widget y banner de TV; registrar en el log los errores de caché y progreso (B7).

Series, estadísticas de libros, letras palabra por palabra, Jellyfin y demás ideas de la revisión.
La versión de escritorio, como proyecto aparte.

## Visto al probar en el Pixel (ya pasaba antes; por decidir)

- [ ] Al reabrir la app tras cerrarse, no vuelve el mini-reproductor con lo último (sí sale en "Continue")
- [ ] Las descargas guardan solo el audio: sin conexión pueden faltar la carátula y la letra
