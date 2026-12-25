# Skald para escritorio

Reproductor de [Skald](../README.md) para Linux y Windows: Rust, Slint y libmpv.

Música desde Navidrome o cualquier servidor Subsonic (sin cortes entre canciones y con ReplayGain) y
audiolibros y podcasts desde Audiobookshelf (capítulos, velocidad, temporizador y progreso sincronizado).
Artistas con su página (logo, datos, álbumes, populares, parecidos y discografía), ficha del álbum, favoritos y
puntuación, listas, búsqueda de canciones, cola y letra sincronizada con traducción. Datos, discografía y traducción
son de [Music Tags](../README.md) (opcional); los logos, de TheAudioDB, y las letras que falten, de LRCLIB (ambos se
activan en Ajustes). Tres minirreproductores, teclas multimedia (MPRIS, solo Linux), español e inglés.
La contraseña de música y la sesión de Audiobookshelf se guardan en el llavero del sistema.

Inicio recomienda lo que casi no has escuchado y encaja con tus gustos (Descubrimiento, mixes diarios por género,
álbumes por descubrir), con accesos rápidos y reproducción desde la propia tarjeta. Listas inteligentes por reglas
(dentro de Listas) y Replay de la semana, el mes, el año o todo. Las recomendaciones, las listas y Replay se calculan
y se guardan en este equipo; Replay solo cuenta lo escuchado aquí (y el tiempo de Audiobookshelf).

Además: un buscador para todo, ecualizador, marcadores, marcar libros como terminados y renombrar, borrar o
vaciar listas. Descargas de álbumes, listas, libros y episodios para escuchar sin conexión (la posición se envía al
volver el servidor, salvo que allí haya algo más nuevo); se borran al cerrar sesión.

## Compilar en Linux

```sh
sudo apt install libmpv2 libfontconfig-dev
cargo run --release
```

`cargo test` para las pruebas. `SKALD_AO=null` reproduce sin sonido (para probar).

## Pendiente

Del móvil faltan: historial de posiciones, fundido entre canciones, reordenar
listas y ecualizador paramétrico (AutoEq). Del escritorio: barra ondulada del diseño, teclas
multimedia en Windows y paquetes instalables.
En Windows compila en CI pero no se ha probado; necesita `libmpv-2.dll` junto al ejecutable.
En Wayland una ventana no puede fijarse «siempre encima» ni moverse sola.

## Licencias

MIT, como el resto del repositorio. Google Sans Flex: SIL OFL 1.1 (`fonts/`). Interfaz hecha con [Slint](https://slint.dev)
bajo su licencia gratuita (Royalty-free), que pide mostrar la atribución (está en Ajustes).
