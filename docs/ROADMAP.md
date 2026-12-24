# Skald · roadmap

Estado revisado el 2026-12-13 contra el código. ✅ hecho · 🟡 a medias · ❌ falta.
Cada fase: pantallas nuevas primero en el lienzo (aprobación), tests, commit y push por mejora.
Nada se escribe en Navidrome/Audiobookshelf sin una acción explícita del usuario.

## Estado por área

### 1. Conectividad y servidores
| Punto | Estado | Notas |
|---|---|---|
| Varios servidores a la vez | 🟡 | Navidrome + Audiobookshelf + música del teléfono. Faltan WebDAV/SMB y varias cuentas por tipo; Jellyfin descartado |
| Perfiles / filtros de biblioteca | 🟡 | Pestañas Music/Books/Podcasts, chips All/Server/This phone, fuentes on/off. Falta "perfil" de un toque |
| Red híbrida LAN/VPN | ✅ | Dirección de casa + de fuera con cambio automático (`ServerRoutes`) |
| Certificados propios, mTLS, cabeceras | ➖ | Descartado (fase 6): con Tailscale no hace falta |
| Sincronización con el servidor | 🟡 | Progreso ABS cada 15 s + cola offline; favoritos, estrellas y playlists al momento. Faltan cambios del servidor en vivo |

### 2. Colas
| Punto | Estado | Notas |
|---|---|---|
| Colas separadas música / voz | ✅ | Cambio Music \| Book en el reproductor; pestañas en Queues; Up next de libros y episodios que sigue solo |
| Estado por cola | ✅ | Música: canción, segundo, aleatorio, repetición y mix. Voz: posición y velocidad de cada libro |
| Puntos de reanudación | ✅ | Libros y podcasts (en ABS) |
| Historial de posiciones | ✅ | Últimas 20 por libro, en el teléfono |

### 3. Motor de audio
| Punto | Estado | Notas |
|---|---|---|
| Bit-perfect / DAC USB | ❌ | Aplazado: Android 14+ con DAC compatible; sin DAC para probarlo |
| Códecs | 🟡 | FLAC/WAV/Opus/AAC/MP3/Ogg; ALAC según el móvil; sin DSD |
| Gapless | 🟡 | Media3 lo hace; sin verificar con álbumes reales |
| Crossfade | ✅ | 0–12 s con un segundo reproductor; no dentro de un álbum en orden (opcional) |
| Ecualizador paramétrico + AutoEQ | ✅ | Biquads propios en ExoPlayer; perfiles de AutoEq (GitHub, solo al buscar) o ParametricEQ.txt |
| Perfiles por dispositivo | ✅ | EQ, nivelado y crossfade por salida (Bluetooth, cable, USB, altavoz) |
| ReplayGain | ✅ | Off / Track / Album / Auto, sin pasar del pico; −6 dB (ajustable) para canciones sin datos |

### 4. Podcasts y audiolibros
| Punto | Estado | Notas |
|---|---|---|
| Velocidad granular / por libro | ✅ | 0,5–3× en pasos de 0,05; propia por libro/podcast o general |
| Corrección de tono | ✅ | Media3 (Sonic) |
| Saltar silencios | ✅ | Por libro, con valor por defecto |
| Realce de voz | ✅ | Compresor + limitador (DynamicsProcessing) |
| Capítulos | ✅ | Lista, salto, progreso |
| Marcadores con notas | ✅ | En ABS: crear con nota, lista, editar, borrar |
| Temporizador | ✅ | + agitar para sumar 5/10/15 min, +5 min, deshacer |
| Saltos configurables | ✅ | 5–30 s atrás, 10–60 s adelante; también notificación, auriculares y coche |

### 5. Offline y datos
| Punto | Estado | Notas |
|---|---|---|
| Transcodificar con datos móviles | ✅ | Calidad con Wi-Fi y con datos (Original–96 kbps); Navidrome convierte a MP3; las descargas siempre en original |
| Pre-caché de lo siguiente | ✅ | "Get ahead": siguientes 3/5/10 canciones y 15/30/60 min de libro o podcast |
| Descarga automática de episodios | ✅ | Últimos 1/3/5 por podcast, borrar los escuchados; unas veces al día (WorkManager) |
| Colecciones "siempre offline" | ✅ | Playlists "Keep offline": bajan las nuevas, se quitan las borradas; sin duplicar canciones ya descargadas |
| Límite de almacenamiento | ✅ | Caché de streaming con tope (512 MB–10 GB, lo más antiguo primero) y "Clear cache"; las descargas no se borran solas |

### 6. Interfaz y metadatos
| Punto | Estado | Notas |
|---|---|---|
| Letras LRC | ✅ | Navidrome (sincronizadas e incrustadas que lea el servidor) + .lrc locales + incrustadas en archivos del teléfono (MP3 USLT, FLAC, M4A) + LRCLIB opcional |
| Listas inteligentes | ✅ | Reglas (favorita, estrellas, año, género, artista, reproducciones, última escucha, añadida), orden y límite; solo en el teléfono, con las canciones del servidor |
| Metadatos ricos | ✅ | Varios artistas por separado, compositor, género, bits y frecuencia, ReplayGain |
| Radio / mix instantáneo | ✅ | Desde canción, álbum o artista (parecidas de Navidrome + mismo artista/género); "Keep it going" |
| UI personalizable | ✅ | Material You, colores de portada, negro puro (OLED), widget, reproductor por tipo |

### 7. Ecosistema Android
| Punto | Estado | Notas |
|---|---|---|
| Android Auto | ✅ | Catálogo + voz |
| Cast / multiroom | ➖ | Descartado (fase 6): solo funcionaría en casa y añade la librería cerrada de Google |
| Wear OS | 🟡 | Controles de medios del sistema; sin app propia |
| Scrobbling | ✅ | Vía Navidrome (que reenvía a Last.fm/ListenBrainz); directo descartado para no contar dos veces |
| Automatización (Tasker) | 🟡 | Voz y reanudar por Bluetooth; intents propios descartados (fase 6) |
| Copia de ajustes | ✅ | Exportar/importar a un archivo: ajustes, EQ, colas, servidores (sin contraseñas ni tokens) |

## Fases

1. **Escucha de voz** ✅ (2026-12-13; velocidad por libro o podcast, no por serie)
   - [x] Saltar silencios y realce de voz
   - [x] Saltos configurables (−5/10/15/30, +10/15/30/45/60)
   - [x] Velocidad en pasos de 0,05 + velocidad por libro/serie
   - [x] Marcadores con nota y lista
   - [x] Agitar para alargar el temporizador
   - [x] Historial de posiciones (20 por libro, "volver aquí")
2. **Datos y offline** ✅ (2026-12-13; solo playlists como colección offline, no álbumes ni artistas)
   - [x] Calidad de streaming con Wi-Fi y con datos móviles
   - [x] Guardar por adelantado lo siguiente ("Get ahead")
   - [x] Caché con tope, barra de espacio y "Clear cache"
   - [x] Playlists "Keep offline" sincronizadas
   - [x] Descarga automática de episodios y borrar los escuchados
3. **Música** ✅ (2026-12-13; gapless sin verificar con álbumes reales)
   - [x] Mix instantáneo que sigue solo
   - [x] Nivelado de volumen (ReplayGain)
   - [x] Letras de LRCLIB (opcional, apagado por defecto)
   - [x] Varios artistas, compositor, género y calidad en Details
   - [x] Negro puro
   - [ ] Gapless: probar en el móvil con un álbum en directo (con calidad reducida puede haber un corte)
4. **Colas de verdad** ✅ (2026-12-13)
   - [x] Cola de música y cola de libros/podcasts independientes, con su estado
   - [x] Cambio Music | Book en el reproductor
   - [x] Up next: "Play next" / "Add to Up next" en episodios y libros; "Play the next one" al terminar
5. **Audio avanzado** ✅ (2026-12-13)
   - [x] Ecualizador paramétrico con AutoEq (búsqueda) e importación de archivos
   - [x] Perfiles por salida de audio
   - [x] Crossfade (verificar de oído en el móvil)
   - [ ] Bit-perfect USB: aplazado hasta tener un DAC para probarlo
6. **Conectividad y ecosistema** ➖ descartada (2026-12-13): no hace falta con un Navidrome y un Audiobookshelf por Tailscale.
   - [x] Exportar e importar ajustes (lo único que se hizo)
   - Descartado: certificados/mTLS/cabeceras, varias cuentas por tipo, Chromecast, intents para Tasker, ListenBrainz directo
   - Sueltos hechos a la vez: aviso "Sign in again" si Audiobookshelf cierra la sesión; letras incrustadas en archivos del teléfono
7. **Grandes** 🟡 (2026-12-13): solo lo útil con un Navidrome por Tailscale.
   - [x] Listas inteligentes (Music › Playlists › Smart lists), con 5 puntos de partida
   - [x] Estrellas: ⋮ › Rate en canciones y en el reproductor (se guardan en Navidrome)
   - No previsto: Jellyfin/Plex, WebDAV/SMB, app Wear OS. DSD fuera de alcance
8. **Tablet, tele y PC** 🟡 (orden: tablet → tele → PC; los diseños de tablet sirven también para la tele)
   - [x] Tablet (2026-12-13): barra lateral desde 600 dp; desde 840 dp biblioteca y álbum lado a lado,
     reproductor a dos paneles (Up next / Lyrics / Details; en libros Chapters / Bookmarks / Up next) y barra de reproducción ancha
   - [x] Android TV (2026-12-13): la misma app con los diseños de tablet, en el menú de inicio de la tele (banner),
     sin pantalla táctil obligatoria; foco del mando visible (marco y la portada crece)
   - [x] Android 9 o superior (antes 12) para que funcione en sticks de tele antiguos; probado en un emulador Android TV 9
   - [x] Releases en GitHub (v0.2.0): un APK para móvil y tablet (arm64), otro para tele (32 bits) y uno universal
   - [x] Pantallas de tele para el mando (lienzo "16 · TV"), v0.3.0
   - [x] Web (2026-12-14): jotnardev.github.io/skald, en `site/` y publicada con GitHub Pages; Material 3 Expressive,
     modo claro y oscuro, parallax y animaciones con muelle; capturas con portadas de dominio público
   - [ ] Probar en una tele de verdad (instalada en el stick Xiaomi 2026-12-14, falta usarla) y en una tablet real
   - [ ] PC Linux y Windows: decidir tecnología (Compose Multiplatform o Rust) antes de empezar
