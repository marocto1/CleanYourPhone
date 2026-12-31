"""Рисует тему «Чернила и пепел»: чёрная обложка старой тетради, готические часы, перо, красное яблоко, список как страница.
Все рисунки посчитаны здесь, чужих картинок нет. Нужны Pillow и numpy: python ink_and_ash.py
"""
import json, math, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont
HERE = Path(__file__).resolve().parent; sys.path.insert(0, str(HERE.parent / 'tools')); import penfont as pen
OUT = HERE / 'ink-and-ash'; INK, PAPER, RED = (22, 20, 25), (232, 220, 194), (196, 22, 38)
for d in ('images', 'icons', 'fonts'): (OUT / d).mkdir(parents=True, exist_ok=True)

def noise(w, h, cell, seed, octaves=4):
    r = np.random.default_rng(seed); a = np.zeros((h, w), np.float32); k = 1; total = 0
    for _ in range(octaves):
        gw, gh = max(2, int(w / cell) + 2), max(2, int(h / cell) + 2); g = Image.fromarray(r.random((gh, gw), np.float32)); a += k * np.asarray(g.resize((w, h), Image.BICUBIC)); total += k; k *= .5; cell = max(1, cell / 2)
    return a / total
def save(img, name, q=88):
    img.save(OUT / name, 'WEBP', quality=q, method=6, alpha_quality=92); print(name, img.size, (OUT / name).stat().st_size // 1024, 'КБ')
def rgb(a): return Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), 'RGB')

# ---------- бумага ----------
def paper(w, h, seed, age=1.0):
    r = np.random.default_rng(seed); n1, n2, n3 = noise(w, h, 420, seed), noise(w, h, 60, seed + 1), r.normal(0, 1, (h, w)).astype(np.float32); base = np.array(PAPER, np.float32); a = np.ones((h, w, 1), np.float32) * base
    a *= (1 + (n1[..., None] - .5) * .22 * age + (n2[..., None] - .5) * .10 * age); a += n3[..., None] * 2.2
    y, x = np.mgrid[0:h, 0:w].astype(np.float32); edge = np.minimum(np.minimum(x, w - x), np.minimum(y, h - y)) / min(w, h) + (n2 - .5) * .09; burn = np.clip(1 - edge / .16, 0, 1) ** 2 * .42 * age; a = a * (1 - burn[..., None]) + np.array((120, 84, 46), np.float32) * burn[..., None]
    img = rgb(a); d = ImageDraw.Draw(img, 'RGBA')
    for _ in range(int(w * h / 5200)):   # волокна
        px, py, t, l = r.random() * w, r.random() * h, r.random() * 6.3, 4 + r.random() * 16; d.line([(px, py), (px + math.cos(t) * l, py + math.sin(t) * l)], fill=(110, 84, 50, 18) if r.random() < .6 else (255, 250, 235, 34))
    for _ in range(int(3 * age + w * h / 9e5)):   # пятна
        px, py, s = r.random() * w, r.random() * h, w * (.03 + r.random() * .07); ring = Image.new('L', (w, h), 0); q = ImageDraw.Draw(ring); q.ellipse((px - s, py - s, px + s, py + s), outline=54, width=max(2, int(s * .06)), fill=14); ring = ring.filter(ImageFilter.GaussianBlur(s * .035)); img.paste((116, 78, 38), (0, 0), ImageChops.multiply(ring, Image.fromarray((np.clip(n2 * 1.5 - .1, 0, 1) * 255).astype(np.uint8))))
    return img
def tear(w, h, m, seed):
    """Маска рваного листа и светлая полоска разрыва."""
    def side(n, s): return noise(n, 1, 90, s, 6)[0] * m * 1.1 + np.random.default_rng(s).random(n) * m * .05
    y, x = np.mgrid[0:h, 0:w].astype(np.float32); d = np.minimum(np.minimum(x - side(h, seed)[:, None], w - x - side(h, seed + 1)[:, None]), np.minimum(y - side(w, seed + 2)[None], h - y - side(w, seed + 3)[None]))
    return np.clip(d, 0, 1), np.clip(1 - d / (m * .28 + 2), 0, 1)
def leaf(w, h, seed, m, age=1.0):
    img = paper(w, h, seed, age); mask, rim = tear(w, h, m, seed + 9); a = np.asarray(img, np.float32); a = a * (1 - rim[..., None] * .75) + np.array((250, 243, 226), np.float32) * rim[..., None] * .75
    return Image.merge('RGBA', (*rgb(a).split(), Image.fromarray((mask * 255).astype(np.uint8))))

# ---------- перо в чернилах ----------
def strokes(d, src, box, k, color, a=3.6, b=1.7, seed=1):
    """Рисунок из тех же ходов пера, что и буквы. Клетка 100 на 100, вниз положительно."""
    x0, y0, s = box; r = np.random.default_rng(seed)
    for st in src.split(';'):
        kind, *p = st.split(); p = [tuple(map(float, q.split(','))) for q in p]
        if kind == 'd': x, y, z = p[0][0], p[0][1], p[1][0]; d.ellipse([(x0 + (x - z) * s) * k, (y0 + (y - z) * s) * k, (x0 + (x + z) * s) * k, (y0 + (y + z) * s) * k], fill=color); continue
        if kind == 'f': d.polygon([((x0 + x * s) * k, (y0 + y * s) * k) for x, y in pen.spline(p + [p[0]])], fill=color); continue
        p = [(x + r.uniform(-.5, .5), y + r.uniform(-.5, .5)) for x, y in p]
        p = pen.spline(p) if kind == 's' else [z for u, v in zip(p, p[1:]) for z in ((u[0] + (v[0] - u[0]) * i / 6, u[1] + (v[1] - u[1]) * i / 6) for i in range(6))] + [p[-1]]
        for c in pen.outline([(x, -y) for x, y in p], a, b, math.radians(48), .35): d.polygon([((x0 + x * s) * k, (y0 - y * s) * k) for x, y in c], fill=color)

ICONS = {
 'phone': 's 30,22 24,30 27,48 41,66 60,76 72,74 77,66;s 30,22 38,24 43,37 37,43;s 37,43 43,54 56,62;s 56,62 62,56 75,61 77,66', 'messages': 's 24,28 50,23 77,27 80,46 76,62 54,66 44,66;l 44,66 30,79 32,65;s 32,65 22,61 20,45 24,28;l 35,40 65,39;l 35,51 56,51',
 'browser': 's 50,20 24,32 21,54 34,76 56,80 78,64 79,42 66,25 48,20;s 50,20 39,38 39,62 50,80;s 50,20 62,38 62,62 50,80;l 22,41 78,41;l 23,61 77,61', 'camera': 'l 20,35 36,34 42,24 60,24 65,34 81,35 80,75 20,75 20,35;s 50,42 38,48 38,62 50,68 62,62 62,48 49,42;d 72,43 2.6',
 'gallery': 'l 21,24 79,25 78,76 21,75 21,24;l 23,69 40,48 52,62 62,52 77,69;d 62,38 5', 'music': 's 40,70 30,64 22,72 30,79 40,71;s 74,62 64,56 56,64 64,71 74,63;l 40,70 40,30 74,23 74,62;l 40,40 74,33', 'maps': 's 50,82 32,56 28,42 34,27 50,20 66,27 72,42 68,56 50,82;s 50,33 41,39 43,49 53,51 59,43 49,33',
 'calendar': 'l 22,30 78,29 78,78 22,78 22,30;l 22,43 78,43;l 36,21 36,36;l 64,21 64,36;d 37,55 3;d 50,55 3;d 63,55 3;d 37,67 3;d 50,67 3', 'clock': 's 50,20 28,28 20,50 28,72 50,80 72,72 80,50 72,28 48,20;l 50,33 50,51 63,60', 'calculator': 'l 28,20 73,20 72,80 28,80 28,20;l 36,30 64,30 64,40 36,40 36,30;d 38,53 3.4;d 50,53 3.4;d 62,53 3.4;d 38,67 3.4;d 50,67 3.4;d 62,67 3.4',
 'settings': 'l 43,21 43,12 57,12 57,21 66,24 73,18 82,27 76,34 79,43 88,43 88,57 79,57 76,66 82,73 73,82 66,76 57,79 57,88 43,88 43,79 34,76 27,82 18,73 24,66 21,57 12,57 12,43 21,43 24,34 18,27 27,18 34,24 43,21;s 50,38 40,43 39,55 50,62 60,56 61,44 49,38', 'mail': 'l 19,30 81,30 80,72 20,72 19,30;l 20,32 50,54 80,32;l 21,71 41,49;l 79,71 59,49', 'store': 'l 24,38 76,38 80,79 20,79 24,38;s 38,48 38,28 50,20 62,28 62,48',
 'contacts': 's 50,22 38,28 38,43 50,50 62,43 62,28 49,22;s 24,79 28,62 50,57 72,62 76,79;l 24,79 76,79', 'files': 'l 20,75 20,27 42,27 49,36 80,36 80,75 20,75;l 20,46 80,46'}
def icons():
    n = 216; k = 2
    for i, (role, src) in enumerate(ICONS.items()):
        base = leaf(n * k, n * k, 300 + i * 7, 13 * k, .75); lay = Image.new('L', (n * k, n * k), 0); strokes(ImageDraw.Draw(lay), src, (n * .5 - 50 * 1.72, n * .5 - 50 * 1.72, 1.72), k, 255, 3.5, 2.0, i)
        bleed = lay.filter(ImageFilter.GaussianBlur(1.2 * k)); base.paste((90, 70, 52), (0, 0), bleed.point(lambda v: v // 4)); al = base.getchannel('A'); base.paste(INK, (0, 0), lay); base.putalpha(al); base = base.rotate((-3, 2, -1.5, 3, 1)[i % 5], Image.BICUBIC).resize((n, n), Image.LANCZOS); save(base, f'icons/{role}.webp', 86)

# ---------- обложка ----------
def cover(w=1080, h=2400):
    """Чёрная кожа старой тетради: зерно, потёртости по краям, тиснёная рамка, корешок слева."""
    g = noise(w, h, 9, 3, 3); big = noise(w, h, 700, 4, 5); mid = noise(w, h, 150, 5, 5); gy, gx = np.gradient(g); light = (gx * .6 + gy) * 210; a = 19 + big * 16 + (mid - .5) * 9 + light
    y, x = np.mgrid[0:h, 0:w].astype(np.float32); edge = np.minimum(np.minimum(x, w - x), np.minimum(y, h - y)) + (mid - .5) * 26 + (g - .5) * 22; worn = np.clip(1 - edge / 9, 0, 1); a += worn * 46; a *= 1 - .34 * np.clip(np.hypot((x - w * .42) / w, (y - h * .3) / h) - .35, 0, 1)
    a = a[..., None] * np.array((1.0, .975, 1.03), np.float32); img = rgb(a)
    m = Image.new('L', (w, h), 0); d = ImageDraw.Draw(m)
    for inset, t in ((46, 3), (60, 1)): d.rounded_rectangle((inset, inset, w - inset, h - inset), 26, outline=255, width=t)
    for sx, sy in ((0, 0), (1, 0), (0, 1), (1, 1)):   # завитки по углам
        c = Image.new('L', (220, 220), 0); q = ImageDraw.Draw(c); strokes(q, 's 6,70 10,30 30,10 70,6;s 6,70 20,64 22,52 12,50;s 70,6 64,20 52,22 50,12;s 24,24 44,30 46,46 34,46 34,36', (10, 10, 1.9), 1, 255, 1.5, .8); c = c.transpose(Image.FLIP_LEFT_RIGHT) if sx else c; c = c.transpose(Image.FLIP_TOP_BOTTOM) if sy else c; m.paste(255, (w - 64 - 220 if sx else 64, h - 64 - 220 if sy else 64), c)
    wear = Image.fromarray((np.clip(mid * 1.6 - .1, 0, 1) * 255).astype(np.uint8)); hi = ImageChops.multiply(ImageChops.offset(m, 0, 2), wear); img.paste((4, 4, 6), (0, 0), m.filter(ImageFilter.GaussianBlur(1))); img.paste((112, 105, 104), (0, 0), hi.point(lambda v: int(v * .7)))
    r = np.random.default_rng(8); d = ImageDraw.Draw(img, 'RGBA')
    for _ in range(70): px, py, t, l = r.random() * w, r.random() * h, r.normal(.5, .5), 20 + r.random() ** 3 * 260; d.line([(px, py), (px + math.cos(t) * l, py + math.sin(t) * l)], fill=(190, 180, 180, int(6 + r.random() * 16)))
    for _ in range(420): px, py, s = r.random() * w, r.random() * h, r.random() ** 3 * 3 + .5; d.ellipse((px - s, py - s, px + s, py + s), fill=(200, 194, 190, int(14 + r.random() * 34)))
    return img

# ---------- перо ----------
def quill(w=760, h=1010, k=2):
    W, H = w * k, h * k; img = Image.new('RGBA', (W, H), (0, 0, 0, 0)); d = ImageDraw.Draw(img); r = np.random.default_rng(21); axis = pen.spline([(70, 965), (196, 742), (340, 512), (500, 300), (640, 140), (706, 62)], 3); n = len(axis)
    def at(t): i = min(n - 2, int(t * (n - 1))); a, b = axis[i], axis[i + 1]; g = math.atan2(b[1] - a[1], b[0] - a[0]); return a[0], a[1], g
    def width(t, side): u = (t - .2) / .8; return 0 if u <= 0 else (118 if side > 0 else 80) * (1 - math.exp(-u * 9)) * (1 - max(0, (u - .68) / .32) ** 2.2) ** .7
    gaps = {1: ((.42, .455), (.66, .685)), -1: ((.55, .58), (.78, .80))}
    for side in (1, -1):
        base = []
        for i in range(260):
            t = .2 + .8 * i / 259; x, y, g = at(t); ww = width(t, side); cut = any(a < t < b for a, b in gaps[side]); ww *= .42 if cut else 1; ww *= .97 + r.random() * .05; q = g + side * (.98 - .5 * (t - .2)); base.append((x + math.cos(q) * ww, y + math.sin(q) * ww))
        spine = [at(.2 + .8 * i / 259)[:2] for i in range(260)]; d.polygon([(x * k, y * k) for x, y in spine + base[::-1]], fill=(238, 232, 219, 255) if side > 0 else (222, 214, 200, 255))
        for i in range(0, 259, 1):   # бородки: тонкие чёрные линии, как на гравюре
            t = .2 + .8 * i / 259; x, y, g = at(t); ww = width(t, side) * (.42 if any(a < t < b for a, b in gaps[side]) else 1); q = g + side * (.98 - .5 * (t - .2)); f0, f1 = (.04 + r.random() * .1, .50 + r.random() * .5) if i % 3 else (.0, .99); pts = [(x + math.cos(q - side * .16 * (1 - z)) * ww * z, y + math.sin(q - side * .16 * (1 - z)) * ww * z) for z in np.linspace(f0, f1, 7)]
            d.line([(px * k, py * k) for px, py in pts], fill=(INK if i % 3 == 0 else (92, 86, 88)) + (255 if i % 3 == 0 else 150,), width=k if i % 3 else k + 1)
        for _ in range(26): t = .19 + r.random() * .07; x, y, g = at(t); q = g + side * (1.5 + r.random() * .9); l = 14 + r.random() * 34; d.line([(x * k, y * k), ((x + math.cos(q) * l * .6) * k, (y + math.sin(q) * l * .6) * k), ((x + math.cos(q - side * .5) * l) * k, (y + math.sin(q - side * .5) * l) * k)], fill=(226, 219, 205, 210), width=k)
    for i in range(n - 1): t = i / n; s = (7.5 * (1 - t) ** .8 + 1.2) * k; x, y = axis[i][0] * k, axis[i][1] * k; d.ellipse((x - s, y - s, x + s, y + s), fill=(232, 222, 200, 255))
    for i in range(n - 1): t = i / n; s = (7.5 * (1 - t) ** .8 + 1.2) * k; x, y, g = at(t); ox, oy = math.sin(g), -math.cos(g); d.line([((x - ox * s * .8 / k) * k, (y - oy * s * .8 / k) * k), ((axis[i + 1][0] - ox * s * .8 / k) * k, (axis[i + 1][1] - oy * s * .8 / k) * k)], fill=INK + (235,), width=k + 1)
    x, y, g = at(.0); tip = [(x - math.cos(g) * 34, y - math.sin(g) * 34), (x + math.sin(g) * 9 + math.cos(g) * 46, y - math.cos(g) * 9 + math.sin(g) * 46), (x - math.sin(g) * 9 + math.cos(g) * 34, y + math.cos(g) * 9 + math.sin(g) * 34)]; d.polygon([(a * k, b * k) for a, b in tip], fill=(24, 21, 25, 255)); d.line([(tip[0][0] * k, tip[0][1] * k), ((x + math.cos(g) * 30) * k, (y + math.sin(g) * 30) * k)], fill=(210, 200, 182, 255), width=k)
    for px, py, s in ((44, 992, 5), (28, 978, 2.6), (62, 1000, 2)): d.ellipse(((px - s) * k, (py - s) * k, (px + s) * k, (py + s) * k), fill=RED + (255,))
    return img.resize((w, h), Image.LANCZOS)

# ---------- яблоко ----------
def apple(n=560, k=2):
    N = n * k; body = [(280, 176), (214, 146), (134, 168), (92, 262), (112, 388), (182, 492), (244, 510), (280, 498), (318, 510), (380, 490), (446, 386), (468, 260), (424, 166), (344, 146)]; form = pen.spline(body + [body[0]], 3); mask = Image.new('L', (N, N), 0); ImageDraw.Draw(mask).polygon([(x * k, y * k) for x, y in form], fill=255)
    y, x = np.mgrid[0:N, 0:N].astype(np.float32) / k; light = np.clip(1.12 - np.hypot(x - 200, (y - 250) * .92) / 330, .1, 1.1); g = noise(N, N, 60 * k, 31, 4); a = np.stack([(214 * light + 18) * (.92 + g * .16), 26 * light ** 1.6 + 6, 40 * light ** 1.5 + 12], -1); img = rgb(a).convert('RGBA'); img.putalpha(mask); hatch = Image.new('L', (N, N), 0); d = ImageDraw.Draw(hatch); r = np.random.default_rng(5)
    for i in range(64):   # штрихи по форме: чем дальше от света, тем гуще
        u = i / 63 * 2 - 1; pts = [(280 + u * (188 * math.sin(max(.02, min(1, (yy - 140) / 370)) * math.pi) ** .55), yy) for yy in np.linspace(168, 506, 40)]; shade = [max(0, min(1, (math.hypot(px - 200, (py - 250) * .92) - 130) / 230)) for px, py in pts]
        for (p, q, s) in zip(pts, pts[1:], shade):
            if s > .06 and (s > .5 or i % 2 == 0 or s > .3 and i % 3 == 0): d.line([(p[0] * k, p[1] * k), (q[0] * k, q[1] * k)], fill=int(255 * min(1, .35 + s)), width=max(1, round((.6 + s * 3.4) * k)))
    dent = Image.new('L', (N, N), 0); ImageDraw.Draw(dent).ellipse((214 * k, 150 * k, 346 * k, 206 * k), fill=170); hatch = ImageChops.lighter(hatch, dent.filter(ImageFilter.GaussianBlur(16 * k))); al = img.getchannel('A'); img.paste((38, 4, 10), (0, 0), ImageChops.multiply(hatch, mask)); img.putalpha(al)
    d = ImageDraw.Draw(img); shine = pen.outline(pen.spline([(150, 330), (140, 268), (166, 212), (208, 190)], 3), 9, 5, .8, .9); [d.polygon([(px * k, py * k) for px, py in c], fill=(255, 226, 218, 235)) for c in shine]; d.ellipse((140 * k, 350 * k, 154 * k, 372 * k), fill=(255, 226, 218, 220))
    for c in pen.outline(pen.spline([(280, 184), (276, 132), (292, 84), (318, 52)], 3), 10, 6, .4, 0): d.polygon([(px * k, py * k) for px, py in c], fill=(30, 24, 24, 255))
    lf = pen.spline([(292, 112), (338, 60), (410, 48), (462, 70), (420, 116), (350, 130), (292, 112)], 3); d.polygon([(px * k, py * k) for px, py in lf], fill=(228, 218, 196, 255)); d.line([(px * k, py * k) for px, py in lf], fill=INK + (255,), width=3 * k)
    for a, b in (((296, 111), (458, 71)), ((340, 100), (356, 66)), ((340, 100), (372, 122)), ((384, 89), (404, 56)), ((384, 89), (412, 112))): d.line([(a[0] * k, a[1] * k), (b[0] * k, b[1] * k)], fill=INK + (255,), width=2 * k)
    return img.resize((n, n), Image.LANCZOS)

# ---------- страница ----------
def ruled(img, step, top, margin):
    w, h = img.size; d = ImageDraw.Draw(img, 'RGBA'); r = np.random.default_rng(2)
    for y in range(top, h, step): d.line([(x, y + math.sin(x / 190 + y) * .8) for x in range(0, w + 8, 8)], fill=(58, 66, 92, 84), width=2)
    if margin: d.line([(margin, 0), (margin + 2, h)], fill=(*RED, 168), width=3); d.line([(margin + 9, 0), (margin + 10, h)], fill=(*RED, 92), width=2)
    return img
def page(w=1080, h=2400):
    img = ruled(paper(w, h, 77), 92, 250, 118); y, x = np.mgrid[0:h, 0:w].astype(np.float32); a = np.asarray(img, np.float32) * (1 - .5 * np.exp(-x / 46))[..., None]; return rgb(a)   # тень у корешка

def preview():
    """Картинка для списка тем: собрана из тех же рисунков, без чужих названий."""
    w, h = 1080, 2340; im = cover().crop((0, 30, w, 30 + h)).convert('RGBA'); f = lambda n, s: ImageFont.truetype(str(OUT / 'fonts' / n), s); d = ImageDraw.Draw(im); d.text((92, 128), '07', font=f('gotika.ttf', 420), fill=(240, 234, 222)); d.text((92, 480), '43', font=f('gotika.ttf', 420), fill=(240, 234, 222)); d.text((100, 960), 'Четверг, 31 декабря', font=f('pero.ttf', 58), fill=(226, 217, 198))
    q = Image.open(OUT / 'images/quill.webp').convert('RGBA').resize((590, 784), Image.LANCZOS); s = Image.new('RGBA', q.size, (0, 0, 0, 0)); s.putalpha(q.getchannel('A').filter(ImageFilter.GaussianBlur(12)).point(lambda v: v * 6 // 10)); im.alpha_composite(s, (474, 214)); im.alpha_composite(q, (466, 196)); ap = Image.open(OUT / 'images/apple.webp').convert('RGBA').resize((300, 300), Image.LANCZOS); im.alpha_composite(ap, (716, 900))
    roles = list(ICONS); names = ['Телефон', 'Сообщения', 'Браузер', 'Камера', 'Галерея', 'Музыка', 'Карты', 'Календарь', 'Часы', 'Счёт', 'Настройки', 'Почта']
    for i in range(12):
        x, y = 70 + (i % 4) * 243, 1330 + (i // 4) * 280; ic = Image.open(OUT / f'icons/{roles[i]}.webp').convert('RGBA').resize((176, 176), Image.LANCZOS); im.alpha_composite(ic, (x + 17, y)); t = f('pero.ttf', 42); d.text((x + 105 - d.textlength(names[i], font=t) / 2, y + 186), names[i], font=t, fill=(240, 234, 222))
    return im.convert('RGB')

if __name__ == '__main__':
    pen.ttf(OUT / 'fonts/pero.ttf', 'CleanHome Pero', pen.G, False); pen.ttf(OUT / 'fonts/gotika.ttf', 'CleanHome Gotika', {**pen.G, **pen.BLACK}, True)
    save(cover(), 'images/cover.webp', 84); save(page(), 'images/page.webp', 84); save(leaf(480, 480, 55, 15), 'images/scrap.webp', 86); save(paper(900, 900, 64, .7), 'images/paper.webp', 84); save(quill(), 'images/quill.webp'); save(apple(), 'images/apple.webp'); icons(); save(preview().resize((540, 1170), Image.LANCZOS), 'preview.webp', 86)
