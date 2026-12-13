# Skald · roadmap

Estado revisado el 2026-12-13 contra el código. ✅ hecho · 🟡 a medias · ❌ falta.
Cada fase: pantallas nuevas primero en el lienzo (aprobación), tests, commit y push por mejora.
Nada se escribe en Navidrome/Audiobookshelf sin una acción explícita del usuario.

## Estado por área

### 1. Conectividad y servidores
| Punto | Estado | Notas |
|---|---|---|
| Varios servidores a la vez | 🟡 | Navidrome + Audiobookshelf + música del teléfono. Faltan Jellyfin/Plex, WebDAV/SMB y varias cuentas por tipo |
| Perfiles / filtros de biblioteca | 🟡 | Pestañas Music/Books/Podcasts, chips All/Server/This phone, fuentes on/off. Falta "perfil" de un toque |
| Red híbrida LAN/VPN | ✅ | Dirección de casa + de fuera con cambio automático (`ServerRoutes`) |
| Certificados propios, mTLS, cabeceras | ❌ | |
| Sincronización con el servidor | 🟡 | Progreso ABS cada 15 s + cola offline; favoritos y playlists al momento. Faltan ratings y cambios del servidor en vivo |

### 2. Colas
| Punto | Estado | Notas |
|---|---|---|
| Colas separadas música / voz | 🟡 | Una cola; la de música se guarda y se recupera desde Inicio |
| Estado por cola | 🟡 | Posición sí; velocidad global de voz; shuffle/repeat no por cola |
| Puntos de reanudación | ✅ | Libros y podcasts (en ABS) |
| Historial de posiciones | ❌ | Fase 1 |

### 3. Motor de audio
| Punto | Estado | Notas |
|---|---|---|
| Bit-perfect / DAC USB | ❌ | Android 14+ con DAC compatible |
| Códecs | 🟡 | FLAC/WAV/Opus/AAC/MP3/Ogg; ALAC según el móvil; sin DSD |
| Gapless | 🟡 | Media3 lo hace; sin verificar con álbumes reales |
| Crossfade | ❌ | |
| Ecualizador paramétrico + AutoEQ | ❌ | |
| Perfiles por dispositivo | ❌ | |
| ReplayGain | ❌ | |

### 4. Podcasts y audiolibros
| Punto | Estado | Notas |
|---|---|---|
| Velocidad granular / por libro | 🟡 | 10 valores fijos 0,8–3×, uno global. Fase 1 |
| Corrección de tono | ✅ | Media3 (Sonic) |
| Saltar silencios | ❌ | Fase 1 |
| Realce de voz | ❌ | Fase 1 |
| Capítulos | ✅ | Lista, salto, progreso |
| Marcadores con notas | 🟡 | Se crean en ABS con título automático; falta nota y lista. Fase 1 |
| Temporizador | 🟡 | Minutos con fundido, fin de canción/capítulo; falta agitar para alargar. Fase 1 |
| Saltos configurables | ❌ | Fijos −10/+30. Fase 1 |

### 5. Offline y datos
| Punto | Estado | Notas |
|---|---|---|
| Transcodificar con datos móviles | ❌ | |
| Pre-caché de lo siguiente | ❌ | |
| Descarga automática de episodios | ❌ | |
| Colecciones "siempre offline" | ❌ | |
| Límite de almacenamiento | ❌ | Solo "solo Wi-Fi" |

### 6. Interfaz y metadatos
| Punto | Estado | Notas |
|---|---|---|
| Letras LRC | 🟡 | Navidrome sincronizadas + .lrc locales; faltan LRCLIB e incrustadas |
| Listas inteligentes | ❌ | |
| Metadatos ricos | 🟡 | Año/bitrate/formato; faltan varios artistas separados y compositor |
| Radio / mix instantáneo | ❌ | |
| UI personalizable | ✅ | Material You, colores de portada, widget, reproductor por tipo. Falta AMOLED |

### 7. Ecosistema Android
| Punto | Estado | Notas |
|---|---|---|
| Android Auto | ✅ | Catálogo + voz |
| Cast / multiroom | ❌ | |
| Wear OS | 🟡 | Controles de medios del sistema; sin app propia |
| Scrobbling | 🟡 | Vía Navidrome (que reenvía a Last.fm/ListenBrainz) |
| Automatización (Tasker) | 🟡 | Voz y reanudar por Bluetooth; faltan intents propios |
| Copia de ajustes | ❌ | |

## Fases

1. **Escucha de voz** ← en curso
   - [ ] Saltar silencios y realce de voz
   - [ ] Saltos configurables (−5/10/15/30, +10/15/30/45/60)
   - [ ] Velocidad en pasos de 0,05 + velocidad por libro/serie
   - [ ] Marcadores con nota y lista
   - [ ] Agitar para alargar el temporizador
   - [ ] Historial de posiciones (20 por libro, "volver aquí")
2. **Datos y offline**: transcodificar con datos, pre-caché, tope de almacenamiento, colecciones siempre offline, auto-descarga de episodios.
3. **Música**: mix instantáneo, ReplayGain, LRCLIB, varios artistas + compositor, AMOLED, verificar gapless.
4. **Colas de verdad**: cola de música y cola de voz independientes con su estado.
5. **Audio avanzado**: EQ paramétrico + AutoEQ, perfiles por dispositivo, crossfade, bit-perfect USB.
6. **Conectividad y ecosistema**: certificados/mTLS/cabeceras, varias cuentas por tipo, Chromecast, intents para Tasker, exportar ajustes, ListenBrainz directo.
7. **Grandes**: Jellyfin/Plex, WebDAV/SMB, listas inteligentes, app Wear OS. DSD fuera de alcance.
