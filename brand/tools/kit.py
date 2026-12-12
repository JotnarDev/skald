# Skald — identidad "Página y play".
# Un botón de play del que se separa una página: música y libros en un solo símbolo.
# La página (izquierda) es ámbar = audiolibros; el play es lavanda/índigo = música,
# los mismos colores que usa la app para cada tipo de contenido.
# Todo se construye con rectas, arcos concéntricos y esquinas redondeadas; sin máscaras.
# Ejecutar desde brand/tools:  python3 kit.py   → escribe en ../ (SVG) y ../android/
import math, os
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen

INK = '#111318'
INDIGO40 = '#4355B9'   # play sobre fondo claro
INDIGO80 = '#B9C3FF'   # play sobre fondo oscuro (= primary de la app)
INDIGO90 = '#DEE0FF'   # fondo de icono claro
AMBER40 = '#8B5A00'    # página sobre fondo claro
AMBER80 = '#F5BD6F'    # página sobre fondo oscuro (= color de audiolibros en la app)
DARK = '#121318'       # fondo de la app
ON_DARK = '#E3E1E9'

def f2(v): return f'{v:.2f}'

def symbol(gap=16, R=170, cx=-68, r_tip=28, r_back=18, ox=-8):
    """Devuelve (page_d, play_d). Triángulo V1-V2-V3 cortado por dos arcos concéntricos."""
    V1, V2, V3 = (60+ox, 34), (224+ox, 128), (60+ox, 222)   # caja 52–216: centro 134, un poco a la derecha por el peso óptico del play
    cy = 128
    def hit(P, Q, rad):
        # intersección del segmento P→Q con el círculo (cx,cy,rad); devuelve el punto
        dx, dy = Q[0]-P[0], Q[1]-P[1]
        fx, fy = P[0]-cx, P[1]-cy
        a = dx*dx+dy*dy; b = 2*(fx*dx+fy*dy); c = fx*fx+fy*fy-rad*rad
        t = (-b+math.sqrt(b*b-4*a*c))/(2*a)
        return (P[0]+t*dx, P[1]+t*dy)
    def toward(A, B, d):
        L = math.dist(A, B); return (A[0]+(B[0]-A[0])*d/L, A[1]+(B[1]-A[1])*d/L)
    R2 = R+gap
    P1, P3 = hit(V1, V2, R), hit(V3, V2, R)      # borde derecho de la página
    Q1, Q3 = hit(V1, V2, R2), hit(V3, V2, R2)    # borde izquierdo del play
    p = lambda pt: f'{f2(pt[0])},{f2(pt[1])}'
    # página: P1 → arco (abombado a la derecha) → P3 → V3 (redondeado) → V1 (redondeado) → P1
    a3, b3 = toward(V3, P3, r_back), toward(V3, V1, r_back)
    a1, b1 = toward(V1, V3, r_back), toward(V1, P1, r_back)
    page = (f'M{p(P1)} A{R},{R} 0 0 1 {p(P3)} L{p(a3)} Q{p(V3)} {p(b3)} '
            f'L{p(a1)} Q{p(V1)} {p(b1)} Z')
    # play: Q1 → V2 (redondeado) → Q3 → arco de vuelta (cóncavo) → Q1
    a2, b2 = toward(V2, V1, r_tip), toward(V2, V3, r_tip)
    play = (f'M{p(Q1)} L{p(a2)} Q{p(V2)} {p(b2)} L{p(Q3)} A{R2},{R2} 0 0 0 {p(Q1)} Z')
    return page, play

PAGE, PLAY = symbol()
PAGE_S, PLAY_S = symbol(gap=24, R=166)   # versión ≤24 px: hueco más ancho para que no se cierre

def wordmark(text, wght=600, rond=100, opsz=144, track=-0.02, size=100):
    f = TTFont('GoogleSansFlex-variable-latin.woff2')
    f = instantiateVariableFont(f, {'wght': wght, 'ROND': rond, 'opsz': opsz, 'wdth': 100, 'slnt': 0})
    gs = f.getGlyphSet(); cmap = f.getBestCmap(); s = size/f['head'].unitsPerEm
    asc = f['hhea'].ascent; pen = SVGPathPen(gs); x = 0
    for ch in text:
        g = cmap[ord(ch)]
        gs[g].draw(TransformPen(pen, (s, 0, 0, -s, x, asc*s))); x += gs[g].width*s+track*size
    return pen.getCommands(), x-track*size, asc*s, f['OS/2'].sCapHeight*s

OUT = '..'; AND = '../android'
os.makedirs(AND, exist_ok=True)
def w(name, txt): open(os.path.join(OUT, name), 'w').write(txt)
def sym_paths(page_fill, play_fill, page=PAGE, play=PLAY, tr=''):
    t = f' transform="{tr}"' if tr else ''
    return f'<path fill="{page_fill}" d="{page}"{t}/><path fill="{play_fill}" d="{play}"{t}/>'
def svg(body, vb='0 0 256 256'):
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}">{body}</svg>\n'

# --- símbolo
w('symbol.svg', svg(sym_paths(INK, INK)))
w('symbol-white.svg', svg(sym_paths('#FFFFFF', '#FFFFFF')))
w('symbol-color.svg', svg(sym_paths(AMBER40, INDIGO40)))
w('symbol-color-dark.svg', svg(sym_paths(AMBER80, INDIGO80)))
w('symbol-small.svg', svg(sym_paths(INK, INK, PAGE_S, PLAY_S)))
w('symbol-small-color-dark.svg', svg(sym_paths(AMBER80, INDIGO80, PAGE_S, PLAY_S)))

# --- wordmark "Skald"
wm, ww, asc, cap = wordmark('Skald')
w('wordmark.svg', svg(f'<path fill="{INK}" d="{wm}"/>', f'0 0 {ww:.0f} 120'))
w('wordmark-white.svg', svg(f'<path fill="#FFFFFF" d="{wm}"/>', f'0 0 {ww:.0f} 120'))

def lockup(page_fill, play_fill, word_fill, name):
    sc = 0.40*256/cap; gap = 8; W = 256+gap+ww*sc; ty = 128-asc*sc+cap*sc/2
    w(name, svg(sym_paths(page_fill, play_fill) +
                f'<path fill="{word_fill}" transform="translate({256+gap} {ty:.2f}) scale({sc:.4f})" d="{wm}"/>',
                f'0 0 {W:.0f} 256'))
lockup(INK, INK, INK, 'lockup-horizontal.svg')
lockup(AMBER40, INDIGO40, INK, 'lockup-horizontal-color.svg')
lockup(AMBER80, INDIGO80, ON_DARK, 'lockup-horizontal-color-dark.svg')
lockup('#FFFFFF', '#FFFFFF', '#FFFFFF', 'lockup-horizontal-white.svg')

def stacked(page_fill, play_fill, word_fill, name):
    sc = 0.30*256/cap; W = max(256, ww*sc)+32; sx = (W-256)/2; ty = 256+40+cap*sc-asc*sc
    H = 256+40+cap*sc+24
    w(name, svg(sym_paths(page_fill, play_fill, tr=f'translate({sx:.2f} 0)') +
                f'<path fill="{word_fill}" transform="translate({(W-ww*sc)/2:.2f} {ty:.2f}) scale({sc:.4f})" d="{wm}"/>',
                f'0 0 {W:.0f} {H:.0f}'))
stacked(INK, INK, INK, 'lockup-stacked.svg')
stacked(AMBER40, INDIGO40, INK, 'lockup-stacked-color.svg')
stacked(AMBER80, INDIGO80, ON_DARK, 'lockup-stacked-color-dark.svg')

# --- iconos de tienda / previsualización (símbolo al 62 %, centrado ópticamente: el play pesa a la derecha)
def appicon(bg, page_fill, play_fill, name, rx=56, s=0.66):
    t = 128*(1-s)
    w(name, svg(f'<rect width="256" height="256" rx="{rx}" fill="{bg}"/>' +
                sym_paths(page_fill, play_fill, tr=f'translate({t:.2f} {t:.2f}) scale({s})')))
appicon(DARK, AMBER80, INDIGO80, 'app-icon.svg')
appicon(INDIGO90, AMBER40, INDIGO40, 'app-icon-light.svg')
appicon(DARK, AMBER80, INDIGO80, 'app-icon-square.svg', rx=0)

# --- Android: icono adaptativo (108 dp, zona segura 66 dp) + monocromo (Material You)
def avd(layers, scale, dx=0):
    t = (108-256*scale)/2
    paths = ''.join(f'        <path android:fillColor="{c}" android:pathData="{d}" />\n' for c, d in layers)
    return ('<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
            '    <!-- Skald · "Página y play": página = audiolibros, play = música -->\n'
            f'    <group android:translateX="{t+dx:.3f}" android:translateY="{t:.3f}" android:scaleX="{scale}" android:scaleY="{scale}">\n'
            f'{paths}    </group>\n</vector>\n')
open(f'{AND}/ic_launcher_foreground.xml', 'w').write(avd([(AMBER80, PAGE), (INDIGO80, PLAY)], 0.24))
open(f'{AND}/ic_launcher_monochrome.xml', 'w').write(avd([('#FFFFFF', PAGE), ('#FFFFFF', PLAY)], 0.24))
open(f'{AND}/ic_launcher_background.xml', 'w').write(
    f'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">{DARK}</color>\n</resources>\n')
open(f'{AND}/ic_launcher.xml', 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
    '    <background android:drawable="@color/ic_launcher_background" />\n'
    '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
    '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n</adaptive-icon>\n')
# icono de notificación (24 dp, blanco, versión pequeña)
open(f'{AND}/ic_stat_player.xml', 'w').write(
    '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
    '    android:width="24dp" android:height="24dp" android:viewportWidth="256" android:viewportHeight="256">\n'
    f'    <path android:fillColor="#FFFFFF" android:pathData="{PAGE_S}" />\n'
    f'    <path android:fillColor="#FFFFFF" android:pathData="{PLAY_S}" />\n</vector>\n')
print('kit ok', round(ww), round(cap, 1))
