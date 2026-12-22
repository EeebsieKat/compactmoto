#!/usr/bin/env python3
"""Run from the compactmoto project root: python3 make_assets.py"""
import json, math, random, struct, zlib
from pathlib import Path

RES = Path("src/main/resources")
ASSETS = RES / "assets/compactmoto"
SIZES = {"small": 10, "medium": 12, "large": 15}   # radius in pixels, matches WheelSize
HALF_T = 3                                        # half of THICKNESS_PX


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def write_png(path, pixel):
    """16x16 RGB PNG; pixel(x, y) returns (r, g, b)."""
    raw = b"".join(b"\0" + bytes(c for x in range(16) for c in pixel(x, y)) for y in range(16))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))

    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n"
                     + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 2, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


def tread(x, y):
    n = random.randint(-3, 3)
    groove = (x + abs(y - 7)) % 5 == 0            # chevron pattern
    v = (22 if groove else 42) + n
    return (v, v, v + 2)


def metal(x, y):
    v = 120 + random.randint(-6, 6)
    if x in (0, 15) or y in (0, 15):
        v -= 35
    elif x == 1 or y == 1:
        v += 30
    return (v, v + 2, v + 6)


def box(x1, y1, z1, x2, y2, z2, texture, angle=0):
    frm, to = [x1, y1, z1], [x2, y2, z2]
    size = [min(16, round(b - a, 3)) for a, b in zip(frm, to)]
    dx, dy, dz = size
    spans = {"up": (dx, dz), "down": (dx, dz), "north": (dx, dy),
             "south": (dx, dy), "east": (dz, dy), "west": (dz, dy)}
    element = {"from": frm, "to": to,
               "faces": {f: {"uv": [0, 0, u, v], "texture": texture} for f, (u, v) in spans.items()}}
    if angle:
        element["rotation"] = {"angle": angle, "axis": "y", "origin": [8, 8, 8]}
    return element


def wheel_elements(radius):
    """A disc with its axle on the Y axis: octagon tyre, four spokes, hub."""
    elements = []
    wall = max(2.0, radius * 0.3)                                  # tyre wall depth
    half_side = round(radius * math.tan(math.radians(22.5)), 3)    # half an octagon edge
    for angle in (0, 45):
        e = 0.01 if angle else 0                                   # stops z-fighting
        y1, y2 = 8 - HALF_T + e, 8 + HALF_T - e
        near, far = 8 - radius, 8 + radius
        lo, hi = 8 - half_side, 8 + half_side
        elements += [
            box(lo, y1, near, hi, y2, near + wall, "#tread", angle),
            box(lo, y1, far - wall, hi, y2, far, "#tread", angle),
            box(near, y1, lo, near + wall, y2, hi, "#tread", angle),
            box(far - wall, y1, lo, far, y2, hi, "#tread", angle),
        ]
        reach = radius - wall + 0.5
        s1, s2 = 6.75 + e, 9.25 - e
        elements += [
            box(8 - reach, s1, 7.25, 8 + reach, s2, 8.75, "#metal", angle),
            box(7.25, s1 + 0.005, 8 - reach, 8.75, s2 - 0.005, 8 + reach, "#metal", angle),
        ]
    return elements


def main():
    if not ASSETS.exists():
        raise SystemExit("Run this from the project root (the folder with build.gradle).")
    random.seed(7)
    write_png(ASSETS / "textures/block/wheel_tread.png", tread)
    write_png(ASSETS / "textures/block/wheel_metal.png", metal)

    for name, radius in SIZES.items():
        block = f"compact_wheel_{name}"
        model = f"compactmoto:block/{block}"
        write_json(ASSETS / f"models/block/{block}.json", {
            "parent": "block/block",
            "ambientocclusion": False,
            "textures": {"tread": "compactmoto:block/wheel_tread",
                         "metal": "compactmoto:block/wheel_metal",
                         "particle": "compactmoto:block/wheel_tread"},
            "elements": wheel_elements(radius),
        })
        # One Y-axis model; the blockstate rotates it for X and Z
        write_json(ASSETS / f"blockstates/{block}.json", {"variants": {
            "axis=y": {"model": model},
            "axis=z": {"model": model, "x": 90},
            "axis=x": {"model": model, "x": 90, "y": 90},
        }})
        s = round(7.5 / radius, 3)
        write_json(ASSETS / f"models/item/{block}.json", {
            "parent": model,
            "display": {"gui": {"rotation": [30, 225, 0], "scale": [s, s, s]}}})

    # Engine: add the up/down variants, the item model and normal inventory transforms
    engine = "compactmoto:block/compact_engine"
    rotations = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270},
                 "up": {"x": 270}, "down": {"x": 90}}
    write_json(ASSETS / "blockstates/compact_engine.json", {"variants": {
        f"facing={d}": {"model": engine, **r} for d, r in rotations.items()}})
    write_json(ASSETS / "models/item/compact_engine.json", {"parent": engine})
    engine_model = ASSETS / "models/block/compact_engine.json"
    data = json.loads(engine_model.read_text())
    data["parent"] = "block/block"
    write_json(engine_model, data)

    # Drops and pickaxe mining
    blocks = ["compact_engine"] + [f"compact_wheel_{n}" for n in SIZES]
    for block in blocks:
        write_json(RES / f"data/compactmoto/loot_table/blocks/{block}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1,
                       "entries": [{"type": "minecraft:item", "name": f"compactmoto:{block}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
    write_json(RES / "data/minecraft/tags/block/mineable/pickaxe.json",
               {"values": [f"compactmoto:{b}" for b in blocks]})

    # Superseded by compact_wheel_small.json (it was really the Y-axis shape)
    (ASSETS / "models/block/compact_wheel_small_x.json").unlink(missing_ok=True)
    print("Done.")


if __name__ == "__main__":
    main()
