"""Generates the 3D mini-squishy block models, their textures and the blockstates.

Every fluid block (level 0-2 and falling 8-15) gets a randomly chosen pose
(offset + tilt + yaw) of its squishy: paw jelly, butter stick, Nee-Doh cube or
a rainbow of dumplings. Models are cuboid-only (vanilla JSON model format).
"""
import colorsys, json, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont

MODID = "squishytsunami"
ROOT = os.path.join("src", "main", "resources", "assets", MODID)
TEX = f"{ROOT}/textures/block"
MODELS = f"{ROOT}/models/block"
STATES = f"{ROOT}/blockstates"

# (dx, dy, dz, axis, angle) -- small offsets + tilt so blocks do not look cloned
POSES = [(0, 0, 0, "y", 0), (1.5, .5, -1.5, "y", 22.5), (-1.5, -.5, 1, "y", -22.5),
         (1, 1, 1, "x", 22.5), (-1, 0, -1.5, "z", -22.5), (0, -1, 1.5, "y", 45)]
HUES = [0.0, 0.08, 0.15, 0.33, 0.58, 0.78]          # rainbow dumplings
VISIBLE_LEVELS = [0, 1, 2] + list(range(8, 16))      # shallow flowing levels stay empty


# ------------------------------------------------------------------ textures
def blob(S, cx, cy, r):
    ys, xs = np.mgrid[0:S, 0:S] / S
    d = np.sqrt((xs - cx) ** 2 + (ys - cy) ** 2) / r
    return (np.clip(1 - d, 0, 1) ** 1.5)[..., None]


def save_arr(arr, name):
    Image.fromarray(arr.clip(0, 255).astype(np.uint8), "RGBA").save(f"{TEX}/{name}.png")


def make_textures():
    os.makedirs(TEX, exist_ok=True)
    S = 32
    b = blob(S, .3, .3, .8)
    save_arr(np.array([255, 205, 228, 150.]) * (1 - b) + np.array([255, 245, 250, 215.]) * b, "squishy_paw_jelly")
    save_arr(np.array([255, 85, 150, 255.]) * (1 - b) + np.array([255, 175, 210, 255.]) * b, "squishy_paw_pad")
    ys = (np.mgrid[0:S, 0:S][0] / S)[..., None]
    c = np.array([45, 135, 235, 228.]) * (1 - b) + np.array([190, 235, 255, 238.]) * b
    c[..., :3] *= (1 - 0.22 * ys)
    save_arr(c, "squishy_cube")

    # butter: 64px, uv units = px/4. up/down (0,0)-(36,12), north/south (0,12)-(36,24), ends (36,0)-(48,12)
    im = Image.new("RGBA", (64, 64), (255, 228, 95, 255))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 35, 11], fill=(255, 238, 125, 255))
    d.rectangle([0, 12, 35, 23], fill=(252, 226, 92, 255))
    d.rectangle([36, 0, 47, 11], fill=(238, 200, 60, 255))
    try:
        font = ImageFont.load_default(size=9)
    except TypeError:
        font = ImageFont.load_default()
    for y in (0, 12):
        d.text((3, y + 0), "BUTTER", fill=(40, 65, 150, 255), font=font)
        d.text((3, y + 8), "4OZ", fill=(40, 65, 150, 255), font=ImageFont.load_default())
    im.save(f"{TEX}/squishy_butter.png")

    # dumplings: face region (0,0)-(36,10) -> uv [0,0,9,2.5]; plain color elsewhere -> uv [0,4,16,16]
    for i, h in enumerate(HUES):
        fill = tuple(int(v * 255) for v in colorsys.hsv_to_rgb(h, .42, 1.0)) + (255,)
        edge = tuple(int(v * 255) for v in colorsys.hsv_to_rgb(h, .70, .88)) + (255,)
        im = Image.new("RGBA", (64, 64), fill)
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, 35, 7], fill=fill)
        d.rectangle([0, 56, 63, 63], fill=edge)
        for x in (10, 23):
            d.rectangle([x, 2, x + 2, 5], fill=(70, 45, 60, 255))                 # eyes
        d.ellipse([5, 5, 9, 7], fill=(255, 150, 170, 255))                        # cheeks
        d.ellipse([27, 5, 31, 7], fill=(255, 150, 170, 255))
        d.line([15, 5, 17, 7, 19, 7, 21, 5], fill=(70, 45, 60, 255), width=1)     # smile
        im.save(f"{TEX}/squishy_dumpling_{i}.png")


# -------------------------------------------------------------------- shapes
def faces(tex, uv=None):
    out = {}
    for s in ("north", "south", "east", "west", "up", "down"):
        f = {"texture": tex}
        if uv and s in uv:
            f["uv"] = uv[s]
        out[s] = f
    return out


def el(frm, to, fc):
    return {"from": list(map(float, frm)), "to": list(map(float, to)), "faces": fc}


def shape_paw():
    parts = [(8, 10.2, 5.6, 4.6), (4.0, 7.6, 3.0, 3.4), (6.7, 5.0, 3.0, 3.4),
             (9.3, 5.0, 3.0, 3.4), (12.0, 7.6, 3.0, 3.4)]
    els = []
    for cx, cz, sx, sz in parts:
        els.append(el([cx - sx / 2, 6, cz - sz / 2], [cx + sx / 2, 9, cz + sz / 2], faces("#body")))
    for cx, cz, sx, sz in parts:
        els.append(el([cx - sx / 2 + .6, 6.6, cz - sz / 2 + .6], [cx + sx / 2 - .6, 8.5, cz + sz / 2 - .6], faces("#pad")))
    return els, {"body": "squishy_paw_jelly", "pad": "squishy_paw_pad"}, "minecraft:translucent"


def shape_butter():
    uv = {"up": [0, 0, 9, 3], "down": [0, 0, 9, 3], "north": [0, 3, 9, 6], "south": [0, 3, 9, 6],
          "east": [9, 0, 12, 3], "west": [9, 0, 12, 3]}
    return [el([3.5, 6, 6.5], [12.5, 9, 9.5], faces("#t", uv))], {"t": "squishy_butter"}, "minecraft:cutout"


def shape_cube():
    f = faces("#t")
    els = [el([5, 4, 6], [11, 10, 10], f), el([5.02, 5, 5], [10.98, 9, 11], f), el([6, 4.02, 5.02], [10, 9.98, 10.98], f)]
    return els, {"t": "squishy_cube"}, "minecraft:translucent"


def shape_dumpling(i):
    plain = [0, 4, 16, 16]
    pl = {k: plain for k in ("north", "south", "east", "west", "up", "down")}
    face = dict(pl)
    face["south"] = [0, 0, 9, 2]
    layers = [(4, 5, 3.0, 13.0, 4.8, 11.2), (5, 7, 3.3, 12.7, 5.3, 10.7), (7, 8.4, 3.8, 12.2, 5.9, 10.1),
              (8.4, 9.4, 4.4, 11.6, 6.6, 9.4), (9.4, 10.2, 5.0, 11.0, 7.3, 8.7)]
    els = []
    for y0, y1, x0, x1, z0, z1 in layers:
        els.append(el([x0, y0, z0], [x1, y1, z1], faces("#t", face if y0 == 5 else pl)))
    for x in (5.2, 6.7, 8.2, 9.7):
        els.append(el([x, 10.2, 7.2], [x + 1.0, 10.9, 8.8], faces("#t", pl)))
    return els, {"t": f"squishy_dumpling_{i}"}, "minecraft:cutout"


def apply_pose(els, pose):
    dx, dy, dz, axis, ang = pose
    out = []
    for e in els:
        e2 = json.loads(json.dumps(e))
        e2["from"] = [a + o for a, o in zip(e["from"], (dx, dy, dz))]
        e2["to"] = [a + o for a, o in zip(e["to"], (dx, dy, dz))]
        if ang:
            e2["rotation"] = {"origin": [8, 8, 8], "axis": axis, "angle": ang}
        out.append(e2)
    return out


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1)


def build_shape(key, i):
    if key == "pink":
        return shape_paw()
    if key == "yellow":
        return shape_butter()
    if key == "blue":
        return shape_cube()
    return shape_dumpling(i % len(HUES))


def main():
    make_textures()
    for key in ("pink", "yellow", "blue", "rainbow"):
        name = f"{key}_squishy_tsunami"
        # empty model (particle only): used for shallow flowing levels
        write_json(f"{MODELS}/{name}.json", {"textures": {"particle": f"{MODID}:block/{key}_still"}})
        model_names = []
        for i, pose in enumerate(POSES):
            els, tex, _rtype = build_shape(key, i)
            tex = {k: f"{MODID}:block/{v}" for k, v in tex.items()}
            tex["particle"] = f"{MODID}:block/{key}_still"
            write_json(f"{MODELS}/{name}_p{i}.json", {
                "ambientocclusion": False,
                "textures": tex, "elements": apply_pose(els, pose)})
            model_names.append(f"{MODID}:block/{name}_p{i}")
        variants = {}
        for level in range(16):
            # plain=false: the cell shows a random pose of the 3D squishy.
            # plain=true: plain jelly (used for most tsunami wave cells), no model at all.
            if level in VISIBLE_LEVELS:
                variants[f"level={level},plain=false"] = [{"model": m, "y": y} if y else {"model": m}
                                                          for m in model_names for y in (0, 90, 180, 270)]
            else:
                variants[f"level={level},plain=false"] = {"model": f"{MODID}:block/{name}"}
            variants[f"level={level},plain=true"] = {"model": f"{MODID}:block/{name}"}
        write_json(f"{STATES}/{name}.json", {"variants": variants})


if __name__ == "__main__":
    main()
