# Skald — arquitectura de la fase 1 (propuesta)

Estado: **propuesta para aprobar** (2026-12-11). Verificada con respuestas reales de los dos
servidores (`scripts/api-probe.sh`, guardadas fuera de git en `docs/api-samples/`).

## 1. Lo que dicen los servidores

| | Navidrome | Audiobookshelf |
|---|---|---|
| Versión | 0.65.0 (`b2debbb3`), Subsonic 1.16.1, OpenSubsonic | 2.38.0 |
| Autenticación | Token Subsonic (`md5(pass+salt)`) o **API key** (extensión `apiKeyAuthentication`) | Solo `local` (usuario + contraseña) → JWT de acceso + token de refresco |
| Extensiones útiles | `songLyrics` v1–2 (letras sincronizadas por líneas), `formPost` (credenciales en el cuerpo, no en la URL), `indexBasedQueue` (cola sincronizada), `playbackReport`, `transcoding`, `transcodeOffset`, `topSongsByArtistId` | Sesiones de reproducción con pistas, capítulos y posición; progreso por item/episodio |
| Transporte | HTTP plano dentro de Tailscale | HTTP plano dentro de Tailscale |

En el servidor de pruebas las letras `.lrc/.txt` están junto a cada canción, los audiolibros se
organizan como `Autor/[Serie/Vol N - ]Título` y Audiobookshelf descarga solo los episodios nuevos
de cada podcast: la app no debe dar nada de esto por hecho en otros servidores.

### Verificado con respuestas reales

- **ABS login** (`x-return-tokens: true`): devuelve `accessToken` + `refreshToken` (y el `token`
  antiguo). El flujo JWT con refresco funciona en 2.38. La respuesta trae también todo el progreso
  del usuario (`mediaProgress`), que sirve para rellenar "Continue listening" nada más entrar.
- **Libros con varios archivos**: un libro real tiene 17 pistas y solo 7 capítulos; cada pista
  trae `startOffset`, `duration` y `contentUrl`. Los capítulos (`id`, `start`, `end`, `title`, en
  segundos) cruzan archivos → el mapa de tiempo global (§6) es imprescindible.
- **Episodios**: cada uno trae su `audioTrack` con `contentUrl` y sus propios capítulos.
- **Inicio**: `/personalized` devuelve estanterías con id fijo: libros `continue-listening`,
  `recent-series`, `discover`, `newest-authors`; podcasts `continue-listening`, `newest-episodes`,
  `listen-again`. `items-in-progress` trae `recentEpisode` en los podcasts.
- **Letras** (`getLyricsBySongId`): `structuredLyrics` con `synced: true` y líneas
  `{start (ms), value}`: listo para la pantalla de letras sin parsear `.lrc`.
- **Artistas**: `getArtistInfo2` da imágenes grandes (`largeImageUrl`) para la cabecera cuadrada
  y artistas similares; `getArtist` trae `roles`.
- **Navidrome**: canciones con `replayGain`, `bitRate`, `samplingRate`, `contributors`; portadas
  por `coverArt` (`getCoverArt`). Tus listas de reproducción y tu cola guardada están vacías.
- **Permisos**: `getUser` (roles de Navidrome) y `permissions` de ABS (`download`, `update`…) dicen
  qué puede hacer cada usuario; la app oculta lo que no tenga permitido (p. ej. descargas, fase 2).

## 2. Visión general

```
┌──────────────────────── UI (Compose, M3 Expressive) ────────────────────────┐
│  Pantallas + ViewModels (StateFlow)  ·  Navigation 3  ·  MotionScheme.expressive │
└───────────────┬───────────────────────────────────────────────┬──────────────┘
                │ casos de uso / repositorios                    │ MediaController
┌───────────────▼──────────────┐                 ┌───────────────▼──────────────┐
│  Datos                        │                 │  Reproducción                 │
│  LibraryRepository (unificado)│◄────────────────│  PlaybackService              │
│   ├─ NavidromeSource (Subsonic)│  resolver items │  (MediaLibraryService+ExoPlayer)│
│   ├─ AbsSource (REST)          │                 │   ├─ árbol de navegación (Auto)│
│   ├─ Room (caché de catálogo)  │                 │   ├─ AbsSessionManager         │
│   └─ CredentialStore (Keystore)│                 │   └─ Scrobbler (Navidrome)     │
└───────────────────────────────┘                 └──────────────────────────────┘
```

- **Un solo módulo `:app`** con paquetes bien separados. Es una app personal: varios módulos Gradle
  añadirían configuración sin beneficio real. Se puede dividir más adelante.
- **Inyección de dependencias manual** (`AppGraph` creado en `Application`). Evita Hilt/kapt, que
  es el punto más frágil con AGP 9 + Kotlin integrado. KSP solo para Room.
- **App para cualquiera con su servidor**: nada está atado a un servidor concreto. Cada usuario añade
  sus fuentes en la bienvenida o en Ajustes.
- **Fuentes de música intercambiables** (`MusicSource`): `SubsonicSource` (Navidrome, Gonic,
  Airsonic, Ampache… cualquier servidor Subsonic/OpenSubsonic) y `LocalSource` (música del móvil).
  Audiobookshelf es la fuente de audiolibros y podcasts. El usuario elige una o varias; la pestaña
  Música puede mezclarlas o filtrar por fuente.
- **Modelo unificado**: la UI no sabe de qué fuente viene cada cosa. Todo es un `Playable`
  (`Track`, `Book`, `Episode`) o una colección (`Album`, `Artist`, `Playlist`, `Podcast`), con un
  id con prefijo: `srv:<sourceId>:track:<id>`, `local:track:<mediaStoreId>`, `abs:book:<itemId>`, `abs:ep:<itemId>:<episodeId>`.

## 3. Paquetes

```
dev.jotnar.skald
├─ app/            SkaldApp, AppGraph, MainActivity
├─ core/
│  ├─ net/         OkHttp común, interceptores de auth, network security
│  ├─ secure/      CredentialStore (AES-GCM con clave del Android Keystore + DataStore)
│  └─ model/       Playable, Album, Artist, Book, Episode, Progress, Chapter…
├─ data/
│  ├─ navidrome/   SubsonicApi (Retrofit), DTOs, mappers
│  ├─ abs/         AbsApi (Retrofit), AbsAuthenticator (refresco JWT), DTOs, mappers
│  ├─ db/          Room: catálogo en caché + cola de progreso pendiente
│  └─ repo/        LibraryRepository, HomeRepository, ProgressRepository
├─ playback/       PlaybackService, LibraryTree, AbsSessionManager, Scrobbler, AuthDataSource
└─ ui/
   ├─ theme/       colores, tipografía (Google Sans Flex), formas, motion, color dinámico por portada
   ├─ welcome/  login/  home/  music/  books/  podcasts/  player/  settings/
   └─ components/  MiniPlayer, WavyProgress, CoverArt, ShelfRow…
```

## 4. Autenticación y secretos

- **Servidor de música — usuario + contraseña por defecto, API key opcional.** Usuario y contraseña
  funcionan en cualquier servidor Subsonic, así que es lo que ve todo el mundo. La contraseña se
  guarda cifrada (hace falta para firmar cada petición con `md5(contraseña+salt)`); si el servidor
  no admite tokens (algunos con LDAP), se usa la variante `enc:` de la contraseña. Si el servidor
  anuncia `apiKeyAuthentication` (Navidrome reciente), se ofrece "API key" como alternativa: la
  app guarda solo la clave y se puede revocar desde el servidor sin cambiar la contraseña. Si el
  servidor anuncia `formPost`, las credenciales van en el cuerpo de la petición y no en la URL.
- **Audiobookshelf.** `POST /login` con `x-return-tokens: true` → token de acceso (corto) + token de
  refresco. La app guarda **solo el token de refresco**, cifrado; la contraseña se olvida tras el
  login. Un `Authenticator` de OkHttp renueva el acceso con `POST /auth/refresh` ante un 401.
- **CredentialStore**: clave AES-256-GCM en el Android Keystore (no exportable) que cifra los
  secretos guardados en DataStore. Los secretos se excluyen de las copias de seguridad
  (`dataExtractionRules`). Nada de credenciales en el código, en `BuildConfig` ni en el repo.
- **Los tokens nunca van dentro de un `MediaItem`** (que acaba en la notificación, en Android Auto
  y en otros procesos). Las URIs son del tipo `skald://nd/stream/<id>` y un `ResolvingDataSource`
  añade la autenticación justo al abrir la conexión.

## 5. Red

- OkHttp + Retrofit + kotlinx.serialization; Coil 3 (con el mismo OkHttp) para portadas, con
  caché en disco.
- HTTP sin cifrar: como cada usuario pone su propia dirección, no se puede limitar a una IP en
  `network_security_config.xml`. Propuesta: permitir cleartext, pero la app avisa al conectar por
  `http://` a una dirección que no sea de red local o Tailscale (10.x, 172.16–31.x, 192.168.x,
  100.64–127.x, `*.ts.net`, `.local`) y pide confirmación. HTTPS siempre se prefiere.
- Si la app no encuentra el servidor (Tailscale apagado), muestra un aviso y sigue con lo que tenga
  en caché.
- *Opcional, requiere un cambio en el servidor (solo si tú quieres):* publicar Navidrome y ABS
  por HTTPS con `tailscale serve`, como ya haces con Actual Budget, y eliminar el cleartext.

## 6. Reproducción (Media3)

- **`PlaybackService : MediaLibraryService`** con un único ExoPlayer: segundo plano, notificación,
  pantalla de bloqueo y controles Bluetooth salen de Media3 de serie. El árbol de navegación
  (`Continue listening`, `Music`, `Audiobooks`, `Podcasts`) se diseña ya pensando en Android Auto
  (fase 2).
- **Música**: `stream?id=…` (formato original; la transcodificación queda lista vía la extensión
  `transcoding` para cuando la necesites con datos móviles). Scrobbling a Navidrome: "now playing"
  al empezar y `scrobble` al pasar el 50 % o 4 min. La cola puede sincronizarse con Navidrome
  (`savePlayQueueByIndex`) para retomarla desde otro cliente: lo dejo como opcional.
- **Audiolibros y podcasts** — `AbsSessionManager`:
  1. `POST /api/items/<id>/play[/<episodeId>]` abre una sesión: devuelve pistas de audio (un libro
     puede tener varios archivos), capítulos y la posición guardada.
  2. Las pistas se encadenan en el reproductor con un mapa "tiempo global ↔ pista + offset", así
     la barra de progreso, los saltos de 10/30 s y los capítulos funcionan sobre el libro entero.
  3. `POST /api/session/<id>/sync` cada 15 s mientras suena, y al pausar, saltar o cerrar.
  4. `POST /api/session/<id>/close` al parar. Si no hay red, el progreso se guarda en Room y se
     envía después (en la fase 2, con descargas, se usará el endpoint de sesiones locales).
- **Velocidad** por libro (por defecto 1.0×), saltos −10 s / +30 s configurables.

## 6b. Música local

- `LocalSource` lee el **MediaStore** (permiso `READ_MEDIA_AUDIO`): títulos, artistas, álbumes,
  carátulas incrustadas.
- Para las letras `.lrc`/`.txt` junto a cada canción (Android no las trata como multimedia) el
  usuario elige su carpeta de música con el selector del sistema (Storage Access Framework); la app
  solo puede leer esa carpeta. También se leen las letras incrustadas en el archivo.
- Las canciones locales se reproducen con el mismo ExoPlayer (URIs `content://`), sin red.

## 7. Datos y caché

- **Room** guarda el catálogo (artistas, álbumes, listas, libros, podcasts, episodios) para que la
  app abra al instante y se pueda navegar sin red. Patrón: mostrar caché → refrescar en segundo
  plano → actualizar la UI.
- **Inicio "Continue listening"**: `GET /api/me/items-in-progress` + estanterías de
  `/api/libraries/<id>/personalized` (ABS) + `getAlbumList2?type=recent` (Navidrome), mezclados por
  fecha de última escucha.
- Favoritos de música: `star`/`unstar`; listas: `getPlaylists`/`getPlaylist`.

### 7.1 Dos direcciones por servidor (`core/net/ServerRoutes.kt`)

Cada cuenta guarda `url` (casa, red local) y `awayUrl` opcional (fuera, p. ej. Tailscale), más
`addressMode` (Auto / Home / Away). `ServerRoutes` es el **último interceptor de aplicación** de todos los
clientes OkHttp: reescribe las peticiones dirigidas a `url` hacia la dirección en uso. Por eso cachés,
descargas, colas, portadas y la firma Subsonic / el Bearer de ABS siguen viendo siempre la dirección de
casa y nada se duplica al cambiar.

- Comprueba las dos (GET a la raíz, conexión nueva, 2,5 s) al arrancar, al cambiar la red por defecto
  (`registerDefaultNetworkCallback`: Wi-Fi ↔ datos, VPN) y desde *Check now*.
- Automático: casa si responde; si no, fuera. Si una petición falla por red, vuelve a comprobar (una sola
  vez aunque fallen muchas a la vez) y la repite por la otra.
- Los repositorios escuchan `musicServerCore` / `audiobookshelfCore` (la cuenta sin dirección de fuera ni
  modo), así cambiar de dirección no recrea bibliotecas ni sesiones.
- Editar solo las direcciones no pide la contraseña (`AccountService.saveAddresses`).

## 8. UI y movimiento

- Compose + Material 3 Expressive (`MaterialExpressiveTheme`, `MotionScheme.expressive()`), Navigation 3.
- Color dinámico por portada en reproductor, letras y mini reproductor: se extrae el color semilla
  de la portada y se genera un esquema M3 completo (librería MaterialKolor o
  material-color-utilities), con transición animada entre canciones.
- Animaciones del tablero "Motion": `SharedTransitionLayout` para la portada, `MaterialShapes` +
  morph para play/pausa, `LoadingIndicator` expresivo, onda de progreso propia en Canvas, listas con
  aparición escalonada.

## 9. Pruebas

- Tests unitarios de mappers y del mapa de tiempo global de audiolibros (lo más delicado).
- Tests de los clientes contra respuestas reales guardadas (`docs/api-samples`, fuera de git) con
  MockWebServer.
- Prueba manual en el Pixel solo cuando me digas que no está en uso.

## 10. Hitos de la fase 1

| # | Hito | Resultado |
|---|---|---|
| M1 | Esqueleto | Proyecto Gradle (toolchain de Material Island), tema, bienvenida animada, CredentialStore |
| M2 | Conexión | Login Navidrome + ABS, prueba de conexión, ajustes de cuentas |
| M3 | Música | Servidor Subsonic + música local: explorar, reproducir, mini reproductor y reproductor |
| M4 | Audiolibros y podcasts | Explorar, sesiones ABS, capítulos, sincronización de progreso |
| M5 ✅ | Inicio y pulido | "Continue listening", color dinámico, animaciones, modo sin conexión de lectura |
| M6 ✅ | Herramientas de escucha | Temporizador para dormir (en el servicio), cola editable, búsqueda unificada |
| M10 ✅ | Widget | Glance (widget/), estado publicado por PlaybackService (archivo + estado de cada widget); botones = ACTION_MEDIA_BUTTON al servicio; onPlaybackResumption reanuda lo último (música, libro o episodio) |
| M9 ✅ | Listas | getPlaylists/getPlaylist; editar con createPlaylist(playlistId)=reemplazar, updatePlaylist, deletePlaylist; solo por acción del usuario |
| M8 ✅ | Android Auto | MediaLibraryService + LibraryTree (catálogo y búsqueda); portadas vía ArtworkProvider; tests instrumentados con MediaBrowser |
| M7 ✅ | Descargas | Media3 DownloadManager + caché propia; el reproductor lee primero lo descargado; sesión local sin conexión |

## 11. Decisiones pendientes (tuyas)

1. ~~Navidrome: API key o usuario + contraseña~~ → **decidido**: usuario + contraseña por
   defecto, API key opcional cuando el servidor la ofrece.
2. **Usuarios**: ¿uso tu usuario normal o creas uno para Skald en cada servidor?
3. **HTTPS con `tailscale serve`** en tu servidor: ¿lo dejamos en HTTP dentro de Tailscale o lo
   activas tú?
4. **minSdk**: propongo 31 (Android 12, Material You); la app es para tu Pixel 10 Pro.
5. **Repositorio**: ¿privado o público en GitHub (como Material Island)?
