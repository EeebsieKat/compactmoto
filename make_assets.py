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


def brass_metal(x, y):
    n = random.randint(-6, 6)
    if x in (0, 15) or y in (0, 15):
        v = 148 + n
        return (v, v - 32, v - 88)
    r, g, b = 198 + n, 162 + n, 92 + n // 2
    if x == 1 or y == 1:
        r, g, b = r + 28, g + 24, b + 12
    return (min(255, r), min(255, g), min(255, b))


def brass_dark(x, y):
    v = 138 + random.randint(-5, 5)
    if x in (0, 15) or y in (0, 15):
        v -= 34
    return (v, v - 30, v - 76)


def brass_lamp(base):
    def pixel(x, y):
        n = random.randint(-6, 6)
        if x in (0, 15) or y in (0, 15):
            v = 138 + n
            return (v, v - 30, v - 76)
        return (min(255, base[0] + n), base[1] + n // 2, base[2] + n // 2)
    return pixel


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
        e = 0.01 if angle else 0                                  # stops z-fighting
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


# ------------------------------------------------------------------ brass redstone link
# Geometry is a faithful copy of Create's redstone link models (MIT, The Create
# Team), retextured for brass: brass_link_bridge(_powered) and
# brass_link_antenna(_powered). Placeholders are only written when the PNG does
# not exist yet, so hand-made brass textures are never overwritten.


def _link_faces(fmap):
    return {f: {"uv": uv, **({"rotation": rot} if rot else {}), "texture": tex}
            for f, (uv, rot, tex) in fmap.items()}


def _el(frm, to, fmap):
    return {"from": frm, "to": to, "faces": _link_faces(fmap)}


# The two little frequency-slot plates on top of every link.
_LINK_SLOTS = [
    _el([6, 2.5, 3.5], [10, 3.5, 7.5], {
        "north": ([11, 2, 13, 2.5], 0, "#bridge"), "east": ([11, 2, 13, 2.5], 0, "#bridge"),
        "south": ([11, 2, 13, 2.5], 0, "#bridge"), "west": ([11, 2, 13, 2.5], 0, "#bridge"),
        "up": ([11, 0, 13, 2], 0, "#bridge")}),
    _el([6, 2.5, 8.5], [10, 3.5, 12.5], {
        "north": ([11, 2, 13, 2.5], 0, "#bridge"), "east": ([11, 2, 13, 2.5], 0, "#bridge"),
        "south": ([11, 2, 13, 2.5], 0, "#bridge"), "west": ([11, 2, 13, 2.5], 0, "#bridge"),
        "up": ([13, 0, 15, 2], 0, "#bridge")}),
]

# --- 'flat' shapes: plate on the floor, antenna pointing +Y (attached on top) ---

_LINK_CONTROLLER = _el([2, 0, 2], [14, 3, 14], {
    "north": ([6, 7, 7.5, 13], 90, "#bridge"), "east": ([0, 13, 6, 14.5], 0, "#bridge"),
    "south": ([6, 7, 7.5, 13], 90, "#bridge"), "west": ([0, 13, 6, 14.5], 0, "#bridge"),
    "up": ([0, 7, 6, 13], 270, "#bridge"), "down": ([5, 0, 11, 6], 90, "#bridge")})

_LINK_FLAT_ANTENNA = [
    _el([0, 1, 4], [3, 11, 5], {
        "north": ([0, 0, 3, 10], 0, "#antenna"), "south": ([0, 0, 3, 10], 0, "#antenna"),
        "down": ([0, 9, 3, 10], 0, "#antenna")}),
    _el([1, 1, 3], [2, 11, 6], {
        "east": ([0, 0, 3, 10], 0, "#antenna"), "west": ([0, 0, 3, 10], 0, "#antenna")}),
    _el([1, 9, 4], [2, 10, 5], {"up": ([1, 1, 2, 2], 0, "#antenna")}),
]

_LINK_FLAT_DISH = _el([-1, 7, 2], [4, 7, 7], {
    "up": ([4, 0, 9, 5], 0, "#antenna"), "down": ([4, 0, 9, 5], 0, "#antenna")})

# --- 'vertical' shapes: body against a side face, antenna pointing -Z (north) ---

_LINK_BODY = _el([3, -1, 1], [13, 3, 15], {
    "north": ([7.5, 13, 12.5, 15], 0, "#bridge"),
    "east": ([12.5, 6, 14.5, 13], 90, "#bridge"), "south": ([7.5, 13, 12.5, 15], 0, "#bridge"),
    "west": ([12.5, 6, 14.5, 13], 90, "#bridge"), "up": ([7.5, 6, 12.5, 13], 0, "#bridge"),
    "down": ([0, 0, 5, 7], 0, "#bridge")})

_LINK_V_ANTENNA = [
    _el([3, 3, -5], [6, 4, 5], {
        "south": ([0, 9, 3, 10], 0, "#antenna"), "up": ([0, 0, 3, 10], 0, "#antenna"),
        "down": ([0, 0, 3, 10], 180, "#antenna")}),
    _el([4, 2, -5], [5, 5, 5], {
        "east": ([0, 0, 3, 10], 90, "#antenna"), "west": ([0, 0, 3, 10], 270, "#antenna")}),
    _el([4, 3, -4], [5, 4, -3], {"north": ([1, 1, 2, 2], 0, "#antenna")}),
]

_LINK_V_DISH = _el([2, 1, -1], [7, 6, -1], {
    "north": ([4, 0, 9, 5], 0, "#antenna"), "south": ([4, 0, 9, 5], 0, "#antenna")})


def link_elements(vertical, receiver):
    """Create's redstone link shapes: flat controller plate with an upright
    antenna, or the sideways body with a horizontal antenna; receivers add
    the little dish."""
    if vertical:
        elements = [_LINK_BODY] + _LINK_V_ANTENNA
        if receiver:
            elements.append(_LINK_V_DISH)
    else:
        elements = [_LINK_CONTROLLER] + _LINK_FLAT_ANTENNA
        if receiver:
            elements.append(_LINK_FLAT_DISH)
    return elements + _LINK_SLOTS


# Inventory/hand transforms, copied from Create's flat models.
_LINK_DISPLAY = {
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                              "scale": [0.375, 0.375, 0.375]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0],
                             "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]},
    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "gui": {"rotation": [30, 225, 0], "translation": [0, 1.5, 0], "scale": [0.625, 0.625, 0.625]},
    "fixed": {"rotation": [270, 90, 0], "translation": [0, 0, -4], "scale": [0.5, 0.5, 0.5]},
}


def brass_link_assets():
    name = "brass_redstone_link"

    # Placeholder brass textures, only written when the PNG is not there yet.
    # Drop in hand-made 16x16 brass_link_bridge(_powered) / brass_link_antenna(_powered)
    # textures and this script will never touch them.
    placeholders = {
        "brass_link_bridge": brass_metal,
        "brass_link_bridge_powered": brass_lamp((226, 158, 52)),
        "brass_link_antenna": brass_dark,
        "brass_link_antenna_powered": brass_lamp((238, 172, 64)),
    }
    for tex, pixel in placeholders.items():
        path = ASSETS / f"textures/block/{tex}.png"
        if not path.exists():
            write_png(path, pixel)

    # Eight models in a brass_link/ subfolder, mirroring Create's redstone_link/ one.
    # Like the placeholder textures above, the generated models are only written
    # when the file does not exist yet — hand-made Blockbench replacements are
    # never overwritten.
    for vertical in (False, True):
        for mode, receiver in (("transmitter", False), ("receiver", True)):
            for powered in (False, True):
                model = mode + ("_vertical" if vertical else "") + ("_powered" if powered else "")
                bridge = f"compactmoto:block/brass_link_bridge{'_powered' if powered else ''}"
                antenna = f"compactmoto:block/brass_link_antenna{'_powered' if powered else ''}"
                data = {
                    "parent": "block/block",
                    "textures": {"bridge": bridge, "antenna": antenna, "particle": bridge},
                    "elements": link_elements(vertical, receiver),
                }
                if not vertical:
                    data["display"] = _LINK_DISPLAY
                model_path = ASSETS / f"models/block/brass_link/{model}.json"
                if not model_path.exists():
                    write_json(model_path, data)

    # Blockstate rotations copied from Create's redstone link blockstate, but
    # keyed in OUR property order: powered, receiver, facing (the order the
    # block registers them in createBlockStateDefinition).
    rots = {"up": {"y": 180}, "down": {"x": 180, "y": 180},
            "south": {"x": 270}, "north": {"x": 270, "y": 180},
            "west": {"x": 270, "y": 90}, "east": {"x": 270, "y": 270}}
    variants = {}
    for mode, receiver in (("transmitter", False), ("receiver", True)):
        for powered in (False, True):
            for facing, r in rots.items():
                vertical = facing in ("north", "south", "east", "west")
                model = mode + ("_vertical" if vertical else "") + ("_powered" if powered else "")
                key = (f"powered={str(powered).lower()},"
                       f"receiver={str(receiver).lower()},"
                       f"facing={facing}")
                variants[key] = {"model": f"compactmoto:block/brass_link/{model}", **r}
    write_json(ASSETS / f"blockstates/{name}.json", {"variants": variants})
    write_json(ASSETS / "models/item/{name}.json".format(name=name),
               {"parent": "compactmoto:block/brass_link/transmitter"})

    # Remove the old flat-only models and textures from the first brass version.
    for old in ("brass_redstone_link_transmitter", "brass_redstone_link_transmitter_powered",
                "brass_redstone_link_receiver", "brass_redstone_link_receiver_powered"):
        (ASSETS / f"models/block/{old}.json").unlink(missing_ok=True)
    for old in ("brass_link_plate", "brass_link_mast", "brass_link_lamp", "brass_link_lamp_on"):
        (ASSETS / f"textures/block/{old}.png").unlink(missing_ok=True)

    # Upgrade recipe: brass on top of a vanilla link
    write_json(RES / f"data/compactmoto/recipe/{name}.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "key": {"B": {"item": "create:brass_ingot"},
                "L": {"item": "create:redstone_link"}},
        "pattern": ["B", "L"],
        "result": {"count": 1, "id": f"compactmoto:{name}"},
    })


def chain_pixel(x, y):
    """Roller-chain steel. A 4px link tile repeated on both axes: a dark link
    boundary (the joint/pin row) framing a shaded brushed-steel body. Vanilla
    auto-UV maps every face by world position, so the tile phase lines up with
    the 4px link joints and chains tile seamlessly across blocks."""
    n = random.randint(-6, 6)
    if x % 4 == 0 or y % 4 == 0:               # link boundary / pin row
        v = 76 + n
        return (v, v, v + 4)
    v = (116 if y % 4 == 1 else 106 if y % 4 == 2 else 90) + n
    return (v, v + 2, v + 7)


def chain_cap(x, y):
    """Master-link end plate: dark steel that echoes the link grid faintly."""
    n = random.randint(-5, 5)
    v = 64 + n + (6 if x % 4 == 0 else 0)
    return (v, v + 1, v + 4)


def _chain_box(frm, to, texture):
    """A cuboid with every face textured and UVs left to vanilla's position
    based auto-mapping, which keeps the 4px link pattern in phase everywhere."""
    return {"from": frm, "to": to,
            "faces": {f: {"texture": texture}
                      for f in ("up", "down", "north", "south", "east", "west")}}


_PITCH = 4  # link pitch, px


def _chain_base_elements(part):
    """Roller chain in the base frame: the run goes along +Y, the axle
    (rotation axis) along X — so the flat plate faces are what you see when
    looking along the axle, exactly like a real chain loop — and the chain is
    4.5px thick, 6px wide. Links alternate wide OUTER plates and narrower INNER
    plates; a roller with a protruding pin sits at every joint. end caps are
    slightly oversized "master link" plates on the ends that are NOT
    connected: start = open toward -Y (run continues downward), cap on top;
    end = open toward +Y, cap on the bottom; none = caps on both ends."""
    elements = []

    def link(y1, y2, outer):
        # pair of side plates, thin along the axle (X); inner links are
        # slightly inset so the two rows interleave like a real chain
        xs = ((5.75, 7.25), (8.75, 10.25)) if outer else ((6.0, 7.5), (8.5, 10.0))
        w1, w2 = (5.0, 11.0) if outer else (5.5, 10.5)
        for a, b in xs:
            elements.append(_chain_box([a, y1, w1], [b, y2, w2], "#chain"))

    def roller(y):
        # roller between the plate rows + pin heads poking past the outer
        # plates, centred on a joint; clipped so nothing leaves the block
        y1, y2 = max(y - 1, 0), min(y + 1, 16)
        p1, p2 = max(y - 0.5, 0), min(y + 0.5, 16)
        if y2 - y1 >= 0.5:
            elements.append(_chain_box([7.0, y1, 6.5], [9.0, y2, 9.5], "#chain"))
        if p2 - p1 >= 0.5:
            elements.append(_chain_box([5.5, p1, 7.0], [10.5, p2, 9.0], "#chain"))

    def cap(top):
        # inset 0.25px so no face is coplanar with the link plates
        y1, y2 = (13.75, 15.75) if top else (0.25, 2.25)
        elements.append(_chain_box([5.5, y1, 4.75], [10.5, y2, 11.25], "#plate"))

    if part == "middle":
        for i in range(16 // _PITCH):
            link(i * _PITCH, (i + 1) * _PITCH, outer=(i % 2 == 0))
        for i in range(16 // _PITCH + 1):          # joints, incl. the block seams
            roller(i * _PITCH)
    elif part == "start":
        for i in range(16 // _PITCH):
            link(i * _PITCH, (i + 1) * _PITCH, outer=(i % 2 == 0))
        for i in range(16 // _PITCH):              # no joint under the cap
            roller(i * _PITCH)
        cap(True)
    elif part == "end":
        for i in range(16 // _PITCH):
            link(i * _PITCH, (i + 1) * _PITCH, outer=(i % 2 == 0))
        for i in range(1, 16 // _PITCH + 1):
            roller(i * _PITCH)
        cap(False)
    else:                                          # none: standalone unit
        link(2, 6, outer=True)
        link(6, 10, outer=False)
        link(10, 14, outer=True)
        roller(6)
        roller(10)
        cap(False)
        cap(True)
    return elements


def _bake_chain(elements, axis, connection):
    """Re-express base-frame elements (x = axle/thickness, y = run, z = width)
    in world coordinates for this (axis, connection) pair. The chain is
    symmetric across its own centre in x and z, and part start/end already
    encode the run direction, so a plain axis permutation is enough — no
    blockstate rotation needed at all."""
    third = next(c for c in "xyz" if c not in (axis, connection))
    slot = {axis: 0, connection: 1, third: 2}      # world axis -> base index

    def conv(pt):
        return [pt[slot[c]] for c in "xyz"]

    baked = []
    for el in elements:
        baked.append({"from": conv(el["from"]), "to": conv(el["to"]),
                      "faces": el["faces"]})
    return baked


def chain_drive_assets():
    name = "compact_chain_drive"
    write_png(ASSETS / "textures/block/chain_link.png", chain_pixel)
    write_png(ASSETS / "textures/block/chain_cap.png", chain_cap)

    # One baked model per (axis, connection, part); invalid connection == axis
    # states (never produced by refreshConnections) fall back to the default
    # connection family so every state still has a model.
    def default_conn(a):
        return "z" if a == "x" else "x"

    variants = {}
    for axis in "xyz":
        for conn in "xyz":
            family = f"{axis}{conn if conn != axis else default_conn(axis)}"
            for part in ("none", "start", "middle", "end"):
                model_name = f"{name}_{family}_{part}"
                if conn != axis:
                    write_json(ASSETS / f"models/block/{model_name}.json", {
                        "parent": "block/block",
                        "ambientocclusion": False,
                        "textures": {"chain": "compactmoto:block/chain_link",
                                     "plate": "compactmoto:block/chain_cap",
                                     "particle": "compactmoto:block/chain_link"},
                        "elements": _bake_chain(_chain_base_elements(part), axis, conn)})
                # Property order matches createBlockStateDefinition:
                # AXIS (pillar super class), CONNECTION, PART.
                variants[f"axis={axis},connection={conn},part={part}"] = {
                    "model": f"compactmoto:block/{model_name}"}
    write_json(ASSETS / f"blockstates/{name}.json", {"variants": variants})

    # A standalone east-west chain over a horizontal axle reads best in GUIs
    write_json(ASSETS / f"models/item/{name}.json", {
        "parent": f"compactmoto:block/{name}_yz_none",
        "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.9, 0.9, 0.9]}}})

    # The first flat-strip models, superseded by the baked per-orientation set
    for part in ("none", "start", "middle", "end"):
        (ASSETS / f"models/block/{name}_{part}.json").unlink(missing_ok=True)

    write_json(RES / f"data/compactmoto/recipe/{name}.json", {
        "type": "minecraft:crafting_shaped",
        "category": "misc",
        "key": {"I": {"item": "minecraft:iron_nugget"},
                "A": {"item": "create:andesite_alloy"}},
        "pattern": ["I", "A", "I"],
        "result": {"count": 4, "id": f"compactmoto:{name}"},
    })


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
    blocks = ["compact_engine"] + [f"compact_wheel_{n}" for n in SIZES] + ["brass_redstone_link", "compact_chain_drive"]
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

    # Brass redstone link
    brass_link_assets()

    # Compact chain drive
    chain_drive_assets()

    print("Done.")


if __name__ == "__main__":
    main()