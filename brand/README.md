# Skald — identidad

## La idea

**Página y play**: un botón de play del que se separa una página. Es música y libros en un solo
símbolo. La página es ámbar (el color de los audiolibros en la app) y el play es índigo/lavanda (el
color de la música), así que el logo usa el mismo código de colores que la interfaz.

## Colores

| Nombre | HEX | Uso |
|---|---|---|
| **Ink** | `#111318` | Versión de un color, wordmark sobre fondo claro |
| **Indigo 40** | `#4355B9` | Play sobre fondo claro |
| **Indigo 80** | `#B9C3FF` | Play sobre fondo oscuro (= `primary` de la app) |
| **Indigo 90** | `#DEE0FF` | Fondo del icono claro |
| **Amber 40** | `#8B5A00` | Página sobre fondo claro |
| **Amber 80** | `#F5BD6F` | Página sobre fondo oscuro (= color de audiolibros) |
| **Dark** | `#121318` | Fondo de la app y del icono principal |

Sin degradados ni sombras. En un color, las dos piezas van del mismo color: Ink o blanco.

## Tipografía

**Google Sans Flex** (SIL OFL 1.1, permite uso en logos). Wordmark: peso 600, `ROND` 100, `opsz` 144,
tracking −2 %, convertido a trazados en los SVG. En la app: titulares 550–650 con `ROND`, texto 400.

## Archivos

| Archivo | Cuándo |
|---|---|
| `symbol*.svg` | Símbolo solo: `-color` (fondo claro), `-color-dark` (fondo oscuro), negro y `-white` |
| `symbol-small*.svg` | **24 px o menos** (notificación, favicon): hueco más ancho para que no se cierre |
| `lockup-horizontal*.svg` | Logo por defecto: cabeceras, README, banners |
| `lockup-stacked*.svg` | Espacios cuadrados |
| `wordmark*.svg` | Solo el nombre, cuando el símbolo ya está cerca |
| `app-icon*.svg` | Iconos de tienda y previsualización (`-square` sin esquinas, para Google Play) |
| `android/` | Icono adaptativo (`ic_launcher*.xml`: fondo, primer plano y monocromo para Material You) e icono de notificación `ic_stat_player.xml` |
| `png/` | PNG de 512 px (icono de Play Store y símbolo) |
| `tools/kit.py` | Regenera todo desde la geometría: `cd tools && python3 kit.py` |
| `concepts/` | Direcciones exploradas (rondas 1 y 2) |

## Construcción

Un triángulo de esquinas redondeadas (punta r28, esquinas traseras r18) cortado por dos arcos
concéntricos (r170 y r186, centro muy a la izquierda). El hueco entre ellos es la separación de la
página. La caja del símbolo va de x 52 a 216: queda un poco a la derecha del centro porque el play
pesa visualmente hacia su punta.

## Uso

- **Espacio libre:** alrededor del logo, como mínimo el ancho de la página (≈ ⅛ de la altura del símbolo).
- **Tamaño mínimo:** símbolo de 16 px (usa `symbol-small`), lockup horizontal de 96 px de ancho.
- **Fondos:** `-color` sobre blanco o Indigo 90; `-color-dark` sobre Dark o fotos oscuras; blanco
  sobre colores fuertes.
- **No:** girar el símbolo, cambiar los colores de las piezas entre sí, juntar la página con el play,
  añadir degradados o sombras, poner el wordmark con otra fuente.

Sin búsqueda de marcas registradas hecha: es un proyecto personal.
