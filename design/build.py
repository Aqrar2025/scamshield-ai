"""Draws every picture and font used by the website and the app. Run: npm install && node malaysia.mjs && python build.py
Needs: pip install playwright pillow opencv-python-headless fonttools brotli, and Chrome or Chromium."""
import base64
import http.server
import json
import os
import shutil
import threading
from functools import partial
from pathlib import Path

import cv2
import numpy as np
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from PIL import Image
from playwright.sync_api import sync_playwright

HERE = Path(__file__).resolve().parent
OUT, ROOT = HERE / "out", HERE.parent
WEB, APP = ROOT / "web/public/art", ROOT / "android/app/src/main/res"
SCENES = dict(hero=(1500, 1200), shield=(900, 1010), podium=(1200, 1200), robot=(1200, 1130), search=(520, 520), alert=(520, 520), bars=(520, 520))
# name: website width and quality, app width and quality
SIZES = dict(hero=(1100, 84, 760, 84), podium=(900, 82, 640, 82), robot=(760, 84, 560, 84), brain=(820, 78, 0, 0), search=(240, 86, 240, 86), alert=(240, 86, 240, 86), bars=(240, 86, 240, 86), shield=(420, 86, 0, 0), city=(2200, 74, 1400, 72), map=(1500, 72, 0, 0))


class Quiet(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass


def draw():
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), partial(Quiet, directory=str(HERE)))
    threading.Thread(target=server.serve_forever, daemon=True).start()
    save = lambda name, url: (OUT / f"{name}.png").write_bytes(base64.b64decode(url.split(",")[1]))
    with sync_playwright() as p:
        chrome = os.environ.get("CHROME") or shutil.which("google-chrome") or shutil.which("chromium")
        browser = p.chromium.launch(executable_path=chrome, args=["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader"])
        page = browser.new_page()
        page.goto(f"http://127.0.0.1:{server.server_port}/scene.html"); page.wait_for_function("window.ready", timeout=60000)
        for name, size in SCENES.items(): save(name, page.evaluate("([n, w, h]) => draw(n, w, h)", [name, *size]))
        page.goto(f"http://127.0.0.1:{server.server_port}/scenery.html"); page.wait_for_function("window.ready")
        save("city", page.evaluate("([w, h]) => city(w, h)", [2600, 900])); save("brain", page.evaluate("([w, h]) => brain(w, h)", [1100, 1000]))
        save("map", page.evaluate("([p, w, h]) => map(p, w, h)", [json.loads((OUT / "malaysia.json").read_text()), 1800, 650]))
        browser.close()


def glow(name, spread, strength, colour=(255, 140, 30)):
    """Adds blue light around a picture, behind it."""
    a = cv2.imread(str(OUT / f"{name}.png"), -1); h, w = a.shape[:2]; alpha = a[..., 3]
    small = cv2.resize(alpha, (w // 4, h // 4), interpolation=cv2.INTER_AREA)
    light = cv2.addWeighted(cv2.GaussianBlur(small, (0, 0), spread / 4), .65, cv2.GaussianBlur(small, (0, 0), spread / 1.4), .55, 0)
    light = np.clip(cv2.resize(light, (w, h)).astype(np.float32) / 255 * strength, 0, .95)
    front = alpha.astype(np.float32) / 255; total = front + light * (1 - front)
    rgb = (a[..., :3].astype(np.float32) * front[..., None] + np.array(colour, np.float32) * (light * (1 - front))[..., None]) / np.maximum(total, 1e-4)[..., None]
    return Image.fromarray(np.dstack([np.clip(rgb, 0, 255)[..., ::-1], total * 255]).astype(np.uint8))


def trim(image, pad=4):
    l, t, r, b = image.getchannel("A").point(lambda v: 255 if v > 6 else 0).getbbox()
    return image.crop((max(l - pad, 0), max(t - pad, 0), min(r + pad, image.width), min(b + pad, image.height)))


def export():
    WEB.mkdir(parents=True, exist_ok=True); (APP / "drawable-nodpi").mkdir(parents=True, exist_ok=True)
    for name, (ww, wq, aw, aq) in SIZES.items():
        raw = Image.open(OUT / f"{name}.png")
        image = glow("hero", 46, .62) if name == "hero" else glow("podium", 34, .45) if name == "podium" else raw if name in ("city", "map") else trim(raw)
        for width, quality, path in ((ww, wq, WEB / f"{name}.webp"), (aw, aq, APP / f"drawable-nodpi/art_{name}.webp")):
            if width: image.resize((width, round(image.height * width / image.width)), Image.LANCZOS).save(path, quality=quality, method=6, alpha_quality=80); print(path.relative_to(ROOT), path.stat().st_size // 1024, "KB")


def fonts():
    """Android reads fixed weights, so three are cut from the variable font."""
    for name, weight in (("semibold", 600), ("bold", 700), ("extrabold", 800)):
        f = instancer.instantiateVariableFont(TTFont(HERE / "node_modules/@fontsource-variable/figtree/files/figtree-latin-wght-normal.woff2"), {"wght": weight})
        f.flavor = None; f.save(APP / f"font/figtree_{name}.ttf")


if __name__ == "__main__":
    OUT.mkdir(exist_ok=True); draw(); export(); fonts()
