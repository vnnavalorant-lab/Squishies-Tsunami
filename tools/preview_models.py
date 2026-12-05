"""Isometric preview of the generated 3D squishy models inside a 3x3 slab of fluid.
Usage (project root): python3 tools/preview_models.py out.png
Rough preview only (flat face colors, no lighting engine) -- the real look is in-game."""
import json, math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFont

MODID = "squishytsunami"
ROOT = os.path.join("src", "main", "resources", "assets", MODID)
S = 7.0
FLUID = {"pink": (255, 190, 220), "yellow": (255, 235, 130), "blue": (140, 205, 255), "rainbow": (215, 195, 255)}
LABEL = {"pink": "Pink: paw jellies", "yellow": "Yellow: butter sticks", "blue": "Blue: Nee-Doh cubes",
         "rainbow": "Rainbow: dumplings"}


def rot(v, axis, deg, o=(8, 8, 8)):
    a = math.radians(deg)
    x, y, z = (v[0] - o[0], v[1] - o[1], v[2] - o[2])
    c, s = math.cos(a), math.sin(a)
    if axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    elif axis == "x":
        y, z = y * c - z * s, y * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + o[0], y + o[1], z + o[2])


FACES = {"up": ((0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1), (0, 1, 0)),
         "down": ((0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1), (0, -1, 0)),
         "north": ((0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0), (0, 0, -1)),
         "south": ((0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1), (0, 0, 1)),
         "west": ((0, 0, 0), (0, 0, 1), (0, 1, 1), (0, 1, 0), (-1, 0, 0)),
         "east": ((1, 0, 0), (1, 0, 1), (1, 1, 1), (1, 1, 0), (1, 0, 0))}
SHADE = {"up": 1.0, "south": 0.78, "east": 0.62, "north": 0.7, "west": 0.55, "down": 0.4}


def avg(tex, uv):
    w, h = tex.size
    k = w / 16
    box = (int(uv[0] * k), int(uv[1] * k), max(int(uv[2] * k), int(uv[0] * k) + 1), max(int(uv[3] * k), int(uv[1] * k) + 1))
    a = np.asarray(tex.crop(box).convert("RGBA"), float).reshape(-1, 4)
    w8 = a[:, 3:4] + 1e-6
    return tuple((a[:, :3] * w8).sum(0) / w8.sum()), a[:, 3].mean()


def proj(p, ox, oy):
    return (ox + (p[0] - p[2]) * 0.866 * S, oy + (p[0] + p[2]) * 0.5 * S - p[1] * S)


def collect(key, rnd, bx, bz, cache):
    i = rnd.randrange(6)
    m = json.load(open(f"{ROOT}/models/block/{key}_squishy_tsunami_p{i}.json"))
    yrot = rnd.choice((0, 90, 180, 270))
    out = []
    for e in m["elements"]:
        f, t = e["from"], e["to"]
        for side, fc in e["faces"].items():
            idx = FACES[side]
            pts = [(t[0] if c[0] else f[0], t[1] if c[1] else f[1], t[2] if c[2] else f[2]) for c in idx[:4]]
            n = idx[4]
            if "rotation" in e:
                r = e["rotation"]
                pts = [rot(p, r["axis"], r["angle"], r["origin"]) for p in pts]
                n = tuple(rot(tuple(n), r["axis"], r["angle"], (0, 0, 0)))
            pts = [rot(p, "y", yrot) for p in pts]
            n = rot(tuple(n), "y", yrot, (0, 0, 0))
            if n[0] + n[1] + n[2] <= 1e-6:
                continue
            tn = m["textures"][fc["texture"][1:]].split("/")[-1]
            tex = cache.setdefault(tn, Image.open(f"{ROOT}/textures/block/{tn}.png").convert("RGBA"))
            col, al = avg(tex, fc.get("uv", [0, 0, 16, 16]))
            sh = SHADE[side]
            col = tuple(int(min(255, c * (0.55 + 0.45 * sh))) for c in col)
            pts = [(p[0] + bx * 16, p[1], p[2] + bz * 16) for p in pts]
            dep = sum(p[0] + p[1] + p[2] for p in pts) / 4
            out.append((dep, pts, col, int(al)))
    return out


def panel(key, W=640, H=560):
    rnd = random.Random(7)
    img = Image.new("RGBA", (W, H), (150, 205, 235, 255))
    d = ImageDraw.Draw(img)
    ox, oy = W / 2, 150
    cache = {}
    # grass floor
    for bx in range(3):
        for bz in range(3):
            q = [proj((bx * 16 + dx, 0, bz * 16 + dz), ox, oy) for dx, dz in ((0, 0), (16, 0), (16, 16), (0, 16))]
            d.polygon(q, fill=(96, 168, 72, 255), outline=(78, 140, 58, 255))
    faces = []
    for bx in range(3):
        for bz in range(3):
            faces += collect(key, rnd, bx, bz, cache)
    for dep, pts, col, al in sorted(faces, key=lambda f: f[0]):
        layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(layer).polygon([proj(p, ox, oy) for p in pts], fill=col + (al,), outline=tuple(int(c * .7) for c in col) + (min(255, al + 40),))
        img.alpha_composite(layer)
    # fluid slab front faces (translucent), height of a source block
    hgt, c = 14.2, FLUID[key]
    for quad, k in (([(0, hgt, 0), (48, hgt, 0), (48, hgt, 48), (0, hgt, 48)], 0.55),
                    ([(0, 0, 48), (48, 0, 48), (48, hgt, 48), (0, hgt, 48)], 0.38),
                    ([(48, 0, 0), (48, 0, 48), (48, hgt, 48), (48, hgt, 0)], 0.30)):
        layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ImageDraw.Draw(layer).polygon([proj(p, ox, oy) for p in quad], fill=c + (int(255 * k * .8),), outline=c + (200,))
        img.alpha_composite(layer)
    try:
        font = ImageFont.load_default(size=22)
    except TypeError:
        font = ImageFont.load_default()
    ImageDraw.Draw(img).text((16, 14), LABEL[key], fill=(30, 40, 60, 255), font=font)
    return img.convert("RGB")


if __name__ == "__main__":
    ps = [panel(k) for k in ("pink", "yellow", "blue", "rainbow")]
    w, h = ps[0].size
    sheet = Image.new("RGB", (w * 2 + 30, h * 2 + 30), (30, 30, 40))
    for i, p in enumerate(ps):
        sheet.paste(p, (10 + (i % 2) * (w + 10), 10 + (i // 2) * (h + 10)))
    sheet.save(sys.argv[1] if len(sys.argv) > 1 else "preview_3d.png")
