"""The header of the README: your server sending music, audiobooks and podcasts to a phone with Skald open.
It has its own dark background, so it reads in GitHub's light and dark themes.

    python3 brand/tools/banner.py <chrome>

Uses the public-domain covers and the phone screenshot of the website (site/img) and writes brand/banner.webp.
Needs Pillow."""
import base64
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
GOLD, TEAL, BLUE = "#F5BD6F", "#82D5C8", "#B9C3FF"
def uri(path: Path, mime: str) -> str:
    return f"data:{mime};base64,{base64.b64encode(path.read_bytes()).decode()}"


def sent(top: int, cover: str, color: str, kind: str, title: str, sub: str) -> str:
    """One of the things the server is sending, on its way to the phone."""
    image = uri(ROOT / f"site/img/covers/{cover}.jpg", "image/jpeg")
    return (f'<div class="sent" style="top:{top}px"><img src="{image}">'
            f'<div><small style="color:{color}">{kind}</small><b>{title}</b><span>{sub}</span></div></div>')


def main(chrome: str):
    font = uri(ROOT / "brand/tools/GoogleSansFlex-variable-latin.woff2", "font/woff2")
    logo = uri(ROOT / "brand/lockup-horizontal-color-dark.svg", "image/svg+xml")
    items = (sent(62, "al-tidewater", GOLD, "MUSIC", "La mer", "Claude Debussy")
             + sent(188, "bk-oz", TEAL, "AUDIOBOOK", "The Wizard of Oz", "Chapter 4 of 12")
             + sent(314, "pc-harbour", BLUE, "PODCAST", "Harbour Lights", "New episode"))
    screen = uri(ROOT / "site/img/phone-book.webp", "image/webp")
    links = "".join(
        f'<path d="M668 230C700 230 692 {y} 724 {y}" stroke="{c}"/>'
        f'<path d="M980 {y}C1014 {y} 1004 230 1040 230" stroke="{c}"/><circle cx="724" cy="{y}" r="6" fill="{c}"/>'
        f'<circle cx="980" cy="{y}" r="6" fill="{c}"/>'
        for y, c in ((104, GOLD), (230, TEAL), (356, BLUE)))
    rack = "".join(
        f'<rect x="10" y="{y}" width="60" height="18" rx="6"/><circle cx="21" cy="{y + 9}" r="3" fill="{c}" stroke="none"/>'
        f'<path d="M46 {y + 9}h14"/>' for y, c in ((8, GOLD), (31, TEAL), (54, BLUE)))
    html = f"""<!doctype html><meta charset="utf-8"><style>
@font-face {{ font-family: G; src: url({font}); font-weight: 100 900; }}
html, body {{ margin: 0; width: 1280px; height: 460px; background: transparent; overflow: hidden; }}
.card {{ position: relative; width: 1280px; height: 460px; border-radius: 36px; overflow: hidden; background: #121318;
  font-family: G, sans-serif; color: #ECE1D4; }}
.glow {{ position: absolute; inset: 0; background: radial-gradient(760px 520px at 0% 0%, #5C4300 0%, transparent 70%),
  radial-gradient(520px 520px at 89% 50%, #262E57 0%, transparent 70%); }}
.text {{ position: absolute; left: 60px; top: 62px; }}
.logo {{ display: block; height: 98px; margin-left: -20px; }}
h1 {{ margin: 34px 0 0; font-size: 64px; line-height: 1.04; letter-spacing: -.035em; font-weight: 880; font-variation-settings: 'ROND' 100; }}
h1 b {{ color: {GOLD}; display: block; font-weight: 880; }}
p {{ margin: 22px 0 0; font-size: 21px; line-height: 1.45; color: #D3C6B4; width: 380px; }}
.server {{ position: absolute; left: 540px; top: 142px; width: 128px; height: 176px; border-radius: 30px; background: #231F17;
  box-shadow: inset 0 0 0 1px #ffffff1f; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 9px; }}
.server b {{ font-size: 16px; }}
.server span {{ font-size: 12px; line-height: 1.4; color: #D3C6B4; text-align: center; }}
.links {{ position: absolute; left: 0; top: 0; fill: none; stroke-width: 3; stroke-linecap: round; stroke-dasharray: 1 9; }}
.sent {{ position: absolute; left: 724px; width: 256px; height: 84px; border-radius: 24px; background: #231F17;
  box-shadow: inset 0 0 0 1px #ffffff1a, 0 12px 26px #0006; display: flex; align-items: center; gap: 12px; }}
.sent img {{ width: 62px; height: 62px; border-radius: 15px; margin-left: 11px; object-fit: cover; }}
.sent div {{ display: flex; flex-direction: column; line-height: 1.3; }}
.sent small {{ font-size: 10px; font-weight: 800; letter-spacing: .14em; }}
.sent b {{ font-size: 16px; white-space: nowrap; }}
.sent span {{ font-size: 13px; color: #D3C6B4; }}
.phone {{ position: absolute; left: 1040px; top: 22px; width: 192px; padding: 6px; border-radius: 34px; background: #05060a;
  box-shadow: 0 0 0 2px #ffffff30, 0 24px 50px #000a; }}
.phone img {{ display: block; width: 192px; border-radius: 28px; }}
</style><div class="card"><div class="glow"></div>
<svg class="links" width="1280" height="460">{links}</svg>
<div class="text"><img class="logo" src="{logo}"><h1>Your server.<b>Every screen.</b></h1>
<p>Music, audiobooks and podcasts, played from your own server.</p></div>
<div class="server"><svg width="80" height="80" viewBox="0 0 80 80" fill="none" stroke="#ECE1D4" stroke-width="2.5" stroke-linecap="round">{rack}</svg>
<b>Your server</b><span>Navidrome<br>Audiobookshelf</span></div>
{items}<div class="phone"><img src="{screen}"></div></div>"""
    with tempfile.TemporaryDirectory() as tmp:
        page, png = Path(tmp) / "b.html", Path(tmp) / "b.png"
        page.write_text(html)
        subprocess.run([chrome, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--window-size=1280,460",
                        "--default-background-color=00000000", "--virtual-time-budget=3000", f"--screenshot={png}",
                        page.as_uri()], check=True, capture_output=True)
        Image.open(png).save(ROOT / "brand/banner.webp", quality=90, method=6)


if __name__ == "__main__":
    main(sys.argv[1])
