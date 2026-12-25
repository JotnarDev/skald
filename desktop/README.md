# Skald para escritorio

Reproductor de [Skald](../README.md) para Linux y Windows: Rust, Slint y libmpv.

Música desde Navidrome o cualquier servidor Subsonic (sin cortes entre canciones y con ReplayGain) y
audiolibros y podcasts desde Audiobookshelf (capítulos, velocidad, temporizador y progreso sincronizado).
Listas, búsqueda de canciones, cola y letra sincronizada. Tres minirreproductores, teclas multimedia (MPRIS, solo Linux), español e inglés.
La contraseña de música y la sesión de Audiobookshelf se guardan en el llavero del sistema.

## Compilar en Linux

```sh
sudo apt install libmpv2 libfontconfig-dev
cargo run --release
```

`cargo test` para las pruebas. `SKALD_AO=null` reproduce sin sonido (para probar).

## Pendiente

Inicio,
descargas, barra ondulada del diseño, teclas multimedia en Windows, paquetes instalables.
En Windows no se ha compilado ni probado; necesita `libmpv-2.dll` junto al ejecutable.
En Wayland una ventana no puede fijarse «siempre encima» ni moverse sola.

## Licencias

MIT, como el resto del repositorio. Google Sans Flex: SIL OFL 1.1 (`fonts/`). Interfaz hecha con [Slint](https://slint.dev)
bajo su licencia gratuita (Royalty-free), que pide mostrar la atribución (está en Ajustes).
