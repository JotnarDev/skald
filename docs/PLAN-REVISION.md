# Plan de la revisión (diciembre de 2026)

Revisión de código y seguridad sobre `8426bff` (0.4.0). Los identificadores (S1, B2…) son los de esa revisión.
Todo se hace en la rama `revision-seguridad`; al terminar se sube a `main` y se borra la rama.

La fase 1 se publicó como 0.4.1 y la 2 como 0.5.0; la rama sigue para la fase 3.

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

## Dónde quedó (2026-12-23)

Hecho y publicado: fases 1 (0.4.1) y 2 (0.5.0). El Pixel tiene la firma nueva; tablet y TV siguen con la anterior.

Para seguir:

- [ ] Probar en el Pixel (arranca y las cuentas siguen). Falta: descargas; reproducir; notificación, bloqueo,
  widget y auriculares; interruptores "Find artist logos online" y "Check for new versions"
- [ ] Android Auto real (S2 se publicó sin probar ahí)
- [x] Dependabot (#4 a #13): aplicadas juntas y agrupadas en `dependabot.yml`
- [ ] Instalar en tablet y TV (preguntar antes: la firma nueva no tiene vuelta atrás)
- [x] Publicar la 0.5.0
- [x] 0.5.1: Replay más visual, con imagen para compartir (diseño aprobado el 2026-12-23)

Visto en los emuladores de demo (2026-12-23): interruptor "Check for new versions", tarjeta y "Download" en móvil
(abre el navegador) y en TV (foco con el mando y aviso sin navegador), diálogo y aviso de HTTP en móvil.

## Fase 3 · Cambios visibles (diseño aprobado antes) → 0.6.0

Publicada como 0.6.0 el 2026-12-24.

- [x] Textos a `strings.xml` y traducción al español (2026-12-24). El código los pide con `str()` /
  `plural()` (`l10n/`), también fuera de Compose; un test comprueba que el español tenga las mismas claves y huecos.
  Idioma elegible por app en Android 13+. Las secciones de Ajustes y los nombres de salida de audio siguen en
  inglés por dentro porque son claves
- [x] Accesibilidad (2026-12-24): barra de posición, volumen y ecualizador como deslizadores; reordenar con
  "Subir"/"Bajar"; historias de Replay; pestañas, chips, encabezados; etiquetas de la barra con letra grande.
  Falta probar con TalkBack en un aparato real
- [x] B5 (2026-12-24): TV con Inicio y reproductor de música nuevos (propuesta aprobada); tablet con
  el panel solo en horizontal y barra ancha en vertical; borradas las ramas de móvil/tablet de las pantallas
  antiguas. Álbum, artista, biblioteca, libros, búsqueda y ajustes de TV conservan su diseño. Probado en
  emuladores de demo; falta en la tele y la tablet reales
- [x] Transición de elemento compartido (carátula del mini al reproductor), retroceso predictivo también en
  Android 13–15 y hápticos (2026-12-24). Los hápticos y el gesto atrás faltan por probar en un aparato real

## Para después

Pequeñas de la revisión, sin fase: informes de estabilidad de Compose y redibujar menos la barra de progreso;
icono temático en widget y banner de TV; registrar en el log los errores de caché y progreso (B7).

Series, estadísticas de libros, letras palabra por palabra y demás ideas de la revisión. Jellyfin queda descartado.
La versión de escritorio, como proyecto aparte.

## Visto al probar en el Pixel (ya pasaba antes; por decidir)

- [ ] Al reabrir la app tras cerrarse, no vuelve el mini-reproductor con lo último (sí sale en "Continue")
- [ ] Las descargas guardan solo el audio: sin conexión pueden faltar la carátula y la letra
- [ ] (Emulador) Al quitar la dirección de fuera con "Home address" elegido, el modo se queda fijo en casa: si
  luego se añade otra, no vuelve a "Automatic" solo
