#!/usr/bin/env python3
"""Generates all squishy tsunami textures (animated fluid strips, underwater
overlays, bucket icons) plus the small json files (models, blockstates, lang).

Run from the project root:  python3 tools/generate_textures.py
Needs: pip install pillow numpy
"""
import colorsys, json, math, os
import numpy as np
from PIL import Image, ImageDraw

SS = 6          # supersampling factor
N = 32          # animation frames (seamless loop)
FRAMETIME = 4   # ticks per frame -> 6.4 s loop
MODID = "squishytsunami"
ROOT = os.path.join("src", "main", "resources", "assets", MODID)

VARIANTS = {
    "pink":    dict(base=(255, 205, 228), light=(255, 240, 248), alpha=(0.58, 0.78), bucket=(255, 150, 190)),
    "yellow":  dict(base=(255, 240, 150), light=(255, 252, 215), alpha=(0.60, 0.80), bucket=(255, 225, 90)),
    "blue":    dict(base=(175, 224, 255), light=(225, 246, 255), alpha=(0.58, 0.78), bucket=(90, 175, 245)),
    "rainbow": dict(base=(255, 255, 255), light=(255, 255, 255), alpha=(0.60, 0.78), bucket=(200, 160, 255)),
}
NAMES = {"pink": "Pink", "yellow": "Yellow", "blue": "Blue", "rainbow": "Rainbow"}
NAMES_PT = {"pink": "Rosa", "yellow": "Amarelo", "blue": "Azul", "rainbow": "Arco-Íris"}


def hsv(h, s, v):
    r, g, b = colorsys.hsv_to_rgb(h % 1.0, s, v)
    return (int(r * 255), int(g * 255), int(b * 255))


def hsv_np(h, s, v):
    h = h % 1.0
    i = np.floor(h * 6).astype(int) % 6
    f = h * 6 - np.floor(h * 6)
    p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
    r = np.choose(i, [v, q, p, p, t, v * np.ones_like(h)])
    g = np.choose(i, [t, v * np.ones_like(h), v * np.ones_like(h), q, p, p])
    b = np.choose(i, [p, p, t, v * np.ones_like(h), v * np.ones_like(h), q])
    return np.stack([r, g, b], axis=-1)


# ---------------------------------------------------------------- base jelly
def base_layer(key, size, t):
    """Seamless, looping soft jelly blobs (float RGBA at SS resolution)."""
    v = VARIANTS[key]
    S = size * SS
    ys, xs = np.mgrid[0:S, 0:S] / S
    ph = 2 * math.pi * t / N
    f = (np.sin(2 * np.pi * (xs + ys) + ph)
         + np.sin(2 * np.pi * (2 * xs - ys) - ph)
         + np.sin(2 * np.pi * (2 * ys + xs) + 2 * ph)) / 3.0
    m = (f + 1) / 2                      # 0..1
    m = m * m * (3 - 2 * m)              # smoothstep -> soft glossy blobs
    a0, a1 = v["alpha"]
    alpha = a0 + (a1 - a0) * m
    if key == "rainbow":
        hue = (xs + ys) + t / N
        rgb = hsv_np(hue, 0.30 + 0.20 * (1 - m), 1.0) * 255
        rgb = rgb * (1 - 0.35 * m[..., None]) + 255 * (0.35 * m[..., None])
    else:
        base = np.array(v["base"], float)
        light = np.array(v["light"], float)
        rgb = base * (1 - 0.7 * m[..., None]) + light * (0.7 * m[..., None])
    out = np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8)
    return Image.fromarray(out, "RGBA")


# ------------------------------------------------------------------ sprites
def _e(d, cx, cy, rx, ry, fill):
    d.ellipse([(cx - rx) * SS, (cy - ry) * SS, (cx + rx) * SS, (cy + ry) * SS], fill=fill)


def sprite(kind, hue=0.0):
    """One mini squishy on a 16x16-unit canvas (drawn at SS scale)."""
    im = Image.new("RGBA", (16 * SS, 16 * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if kind == "pink":      # paw jelly with deep pink pads
        paws = [(8, 9.7, 2.8, 2.2), (4.5, 7.2, 1.2, 1.55), (6.7, 4.8, 1.2, 1.65),
                (9.3, 4.8, 1.2, 1.65), (11.5, 7.2, 1.2, 1.55)]
        for cx, cy, rx, ry in paws:                      # clear jelly body
            _e(d, cx, cy, rx + 0.9, ry + 0.9, (255, 238, 246, 215))
        _e(d, 8, 10.4, 4.6, 3.0, (255, 238, 246, 215))
        for cx, cy, rx, ry in paws:                      # pads
            _e(d, cx, cy, rx, ry, (255, 85, 150, 255))
            _e(d, cx - rx * 0.25, cy - ry * 0.35, rx * 0.45, ry * 0.4, (255, 160, 200, 255))
    elif kind == "yellow":  # butter stick
        d.rounded_rectangle([2.4 * SS, 4.6 * SS, 13.6 * SS, 11.4 * SS], radius=1.1 * SS, fill=(222, 170, 40, 255))
        d.rounded_rectangle([3 * SS, 5.1 * SS, 13 * SS, 10.6 * SS], radius=0.9 * SS, fill=(255, 228, 95, 255))
        d.rectangle([3.4 * SS, 9.5 * SS, 12.6 * SS, 10.5 * SS], fill=(240, 196, 60, 255))
        d.rectangle([3.5 * SS, 5.4 * SS, 12.5 * SS, 6.0 * SS], fill=(255, 247, 185, 255))
        ink = (45, 70, 150, 255)
        d.rectangle([4.2 * SS, 7.5 * SS, 4.8 * SS, 8.5 * SS], fill=ink)      # "4OZ"
        d.rectangle([5.2 * SS, 7.5 * SS, 6.0 * SS, 8.5 * SS], fill=ink)
        for x in (7.4, 8.4, 9.4, 10.4, 11.4):                                 # "BUTTER"
            d.rectangle([x * SS, 7.5 * SS, (x + 0.7) * SS, 8.5 * SS], fill=ink)
    elif kind == "blue":    # Nee-Doh style cube
        d.rounded_rectangle([3.3 * SS, 3.8 * SS, 12.7 * SS, 12.6 * SS], radius=2.6 * SS, fill=(30, 120, 215, 255))
        d.rounded_rectangle([3.8 * SS, 4.2 * SS, 12.2 * SS, 12.0 * SS], radius=2.3 * SS, fill=(75, 170, 245, 255))
        d.rounded_rectangle([4.2 * SS, 10.0 * SS, 11.8 * SS, 11.8 * SS], radius=1.2 * SS, fill=(45, 140, 230, 255))
        _e(d, 6.2, 6.3, 1.5, 1.0, (235, 250, 255, 255))
        _e(d, 5.2, 7.6, 0.45, 0.45, (235, 250, 255, 255))
    elif kind == "rainbow": # dumpling with a tiny face
        fill, edge, pleat = hsv(hue, 0.42, 1.0), hsv(hue, 0.75, 0.88), hsv(hue, 0.65, 0.92)
        box = [3 * SS, 5 * SS, 13 * SS, 15 * SS]
        d.pieslice([2.5 * SS, 4.5 * SS, 13.5 * SS, 15.5 * SS], 180, 360, fill=edge)
        d.ellipse([2.5 * SS, 8.0 * SS, 13.5 * SS, 11.4 * SS], fill=edge)
        d.pieslice(box, 180, 360, fill=fill)
        d.ellipse([3 * SS, 8.2 * SS, 13 * SS, 11.0 * SS], fill=fill)
        for x in (5.2, 6.8, 9.2, 10.8):
            ye = 10 - math.sqrt(max(25 - (x - 8) ** 2, 0))
            d.line([x * SS, (ye + 0.15) * SS, x * SS, (ye + 1.5) * SS], fill=pleat, width=int(0.55 * SS))
        _e(d, 6.5, 8.6, 0.38, 0.45, (70, 45, 60, 255))
        _e(d, 9.5, 8.6, 0.38, 0.45, (70, 45, 60, 255))
        _e(d, 5.6, 9.5, 0.55, 0.35, (255, 150, 170, 200))
        _e(d, 10.4, 9.5, 0.55, 0.35, (255, 150, 170, 200))
        d.arc([7.2 * SS, 8.7 * SS, 8.8 * SS, 9.9 * SS], 20, 160, fill=(70, 45, 60, 255), width=int(0.3 * SS))
    return im


def place(layer, spr, cx, cy, t, phase):
    """Wobbling squash-and-stretch placement, periodic in t."""
    ph = 2 * math.pi * t / N + phase
    sx, sy = 1 + 0.07 * math.sin(ph), 1 - 0.07 * math.sin(ph)
    w, h = int(16 * SS * sx), int(16 * SS * sy)
    s = spr.resize((w, h), Image.BICUBIC)
    c = Image.new("RGBA", (16 * SS, 16 * SS), (0, 0, 0, 0))
    c.paste(s, ((16 * SS - w) // 2, (16 * SS - h) // 2))
    c = c.rotate(10 * math.sin(ph + 1), resample=Image.BICUBIC)
    dx, dy = 0.8 * math.sin(ph + 2), 1.1 * math.sin(ph)
    tmp = Image.new("RGBA", layer.size, (0, 0, 0, 0))
    tmp.paste(c, (int((cx - 8 + dx) * SS), int((cy - 8 + dy) * SS)))
    return Image.alpha_composite(layer, tmp)


def frame(key, size, t):
    img = base_layer(key, size, t)
    spots = []  # squishies are now real 3D models (see generate_models.py)
    for i, (cx, cy, phase) in enumerate(spots):
        hue = (t / N + i * 0.5) % 1.0
        img = place(img, sprite(key, hue), cx, cy, t, phase)
    return img.resize((size, size), Image.BOX)


def strip(key, size):
    out = Image.new("RGBA", (size, size * N))
    for t in range(N):
        out.paste(frame(key, size, t), (0, size * t))
    return out


# ------------------------------------------------------------------- buckets
def bucket(key):
    c = VARIANTS[key]["bucket"] + (255,)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dark, mid, light = (85, 88, 100, 255), (165, 168, 180, 255), (210, 213, 222, 255)
    d.arc([3, 0, 12, 8], 180, 360, fill=dark)                               # handle
    d.polygon([(2, 4), (13, 4), (11, 14), (4, 14)], fill=dark)              # outline
    d.polygon([(3, 5), (12, 5), (10, 13), (5, 13)], fill=mid)               # body
    d.polygon([(3, 5), (5, 5), (6, 13), (5, 13)], fill=light)               # shine
    d.polygon([(3, 5), (12, 5), (12, 7), (3, 7)], fill=c)                   # jelly
    if key == "rainbow":
        for i, hx in enumerate(range(3, 13)):
            d.point((hx, 5), fill=hsv(i / 10, 0.45, 1.0) + (255,))
            d.point((hx, 6), fill=hsv(i / 10 + 0.1, 0.45, 1.0) + (255,))
    return im


# ---------------------------------------------------------------- json files
def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)


def main():
    en, pt = {"item.%s.bucket_prefix" % MODID: ""}, {}
    en, pt = {}, {}
    for key in VARIANTS:
        name = f"{key}_squishy_tsunami"
        strip(key, 16).save(f"{ROOT}/textures/block/{key}_still.png")
        strip(key, 32).save(f"{ROOT}/textures/block/{key}_flow.png")
        for suffix in ("still", "flow"):
            write_json(f"{ROOT}/textures/block/{key}_{suffix}.png.mcmeta",
                       {"animation": {"frametime": FRAMETIME, "interpolate": True}})
        base_layer(key, 64, 0).resize((64, 64), Image.BOX).save(f"{ROOT}/textures/misc/{key}_underwater.png")
        bucket(key).save(f"{ROOT}/textures/item/{name}_bucket.png")

        write_json(f"{ROOT}/models/item/{name}_bucket.json",
                   {"parent": "item/generated", "textures": {"layer0": f"{MODID}:item/{name}_bucket"}})

        en[f"block.{MODID}.{name}"] = f"{NAMES[key]} Squishy Tsunami"
        en[f"fluid.{MODID}.{name}"] = f"{NAMES[key]} Squishy Tsunami"
        en[f"item.{MODID}.{name}_bucket"] = f"{NAMES[key]} Squishy Tsunami Bucket"
        pt[f"block.{MODID}.{name}"] = f"Tsunami Squishy {NAMES_PT[key]}"
        pt[f"fluid.{MODID}.{name}"] = f"Tsunami Squishy {NAMES_PT[key]}"
        pt[f"item.{MODID}.{name}_bucket"] = f"Balde de Tsunami Squishy {NAMES_PT[key]}"
    en["death.attack.squishy_tsunami"] = "%1$s was swept away by a squishy tsunami"
    pt["death.attack.squishy_tsunami"] = "%1$s foi levado por um tsunami squishy"
    write_json(f"{ROOT}/lang/en_us.json", en)
    write_json(f"{ROOT}/lang/pt_br.json", pt)
    import generate_models
    generate_models.main()
    print("done")


if __name__ == "__main__":
    main()
