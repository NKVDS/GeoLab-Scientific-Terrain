"""Deterministic original 16px rock textures and 26.2 resource templates.

Run --check to verify checked-in resources without writing. Textures are visual
teaching proxies, not mineral proportions or physical calibration.
The independent materials-v3 adapter consumes these same conventional resources;
no normal/roughness/height maps or custom shader are required or generated.
"""
import argparse
import hashlib
import json
from pathlib import Path
import random
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
ROCKS = ("sandstone", "mudstone", "limestone", "quartzite", "hornfels", "marble", "schist", "gneiss")
ORIENTED = {"schist", "gneiss"}
COLORS = {
    "sandstone": (132, 137, 132), "mudstone": (89, 98, 104),
    "limestone": (163, 168, 159), "quartzite": (190, 198, 199),
    "hornfels": (62, 67, 75), "marble": (207, 212, 205),
    "schist": (92, 104, 108), "gneiss": (136, 140, 148),
}


def texture(rock, end=False):
    rng = random.Random(int.from_bytes(hashlib.sha256((rock + str(end)).encode()).digest()[:8], "big"))
    grains = [(rng.randrange(16), rng.randrange(16), rng.randrange(-14, 15)) for _ in range(22)]
    pixels = []
    for y in range(16):
        row = []
        for x in range(16):
            nearest = min(grains, key=lambda g: min(abs(x-g[0]), 16-abs(x-g[0]))**2
                          + min(abs(y-g[1]), 16-abs(y-g[1]))**2)
            shade = nearest[2] + rng.randrange(-5, 6)
            if rock == "sandstone":
                shade += (0, -5, 2, 1)[y % 4]
            elif rock == "mudstone":
                shade = shade // 2 + (0, 1, -6, 1)[y % 4]
            elif rock == "limestone":
                shade = shade // 2 - (14 if (y + (x//6)) % 9 == 0 else 0)
            elif rock == "quartzite":
                shade += 13 if rng.random() < .12 else 0
            elif rock == "hornfels":
                shade = shade // 2 + (18 if rng.random() < .06 else 0)
            elif rock == "marble":
                # Meandering veins, without suggesting a lithological change.
                shade = shade // 3 - (43 if (x + y//2 + (y//4 % 2)) % 13 <= 1 else 0)
            elif rock == "schist":
                shade += (0 if end else (0, -18, 16, 3)[(y + x//7) % 4])
                shade += 25 if rng.random() < .09 else 0
            elif rock == "gneiss":
                shade += 0 if end else (-32, -23, 20, 26, 18, -8)[(y + x//8) % 6]
            row.append(tuple(max(0, min(255, channel + shade)) for channel in COLORS[rock]))
        pixels.append(row)
    return pixels


def png(pixels):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    height, width = len(pixels), len(pixels[0])
    raw = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in pixels)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def resources():
    files = {}
    def add(path, value):
        files[RES / path] = (json.dumps(value, indent=2) + "\n").encode("ascii")
    for rock in ROCKS:
        block = f"geolab:block/{rock}"
        if rock in ORIENTED:
            variants = {"axis=x": {"model": block, "x": 90, "y": 90},
                        "axis=y": {"model": block}, "axis=z": {"model": block, "x": 90}}
            model = {"parent": "minecraft:block/cube_column", "textures": {"end": block + "_top", "side": block}}
            files[RES / f"assets/geolab/textures/block/{rock}_top.png"] = png(texture(rock, True))
        else:
            variants = {"": {"model": block}}
            model = {"parent": "minecraft:block/cube_all", "textures": {"all": block}}
        add(f"assets/geolab/blockstates/{rock}.json", {"variants": variants})
        add(f"assets/geolab/models/block/{rock}.json", model)
        add(f"assets/geolab/items/{rock}.json", {"model": {"type": "minecraft:model", "model": block}})
        add(f"data/geolab/loot_table/blocks/{rock}.json", {
            "type": "minecraft:block", "pools": [{"rolls": 1.0,
                "conditions": [{"condition": "minecraft:survives_explosion"}],
                "entries": [{"type": "minecraft:item", "name": f"geolab:{rock}"}]}],
            "random_sequence": f"geolab:blocks/{rock}"})
        files[RES / f"assets/geolab/textures/block/{rock}.png"] = png(texture(rock))
    add("data/minecraft/tags/block/mineable/pickaxe.json", {
        "replace": False, "values": [f"geolab:{rock}" for rock in ROCKS]})
    # No needs_stone_tool tag: these use stone gameplay defaults, so wooden picks work.
    return files


def contact_sheet():
    # Two rows, four columns, 8x nearest-neighbor magnification; same order as ROCKS.
    tile, gap = 128, 12
    width, height = 4 * tile + 5 * gap, 2 * tile + 3 * gap
    pixels = [[(35, 37, 40)] * width for _ in range(height)]
    for index, rock in enumerate(ROCKS):
        image = texture(rock)
        left, top = gap + index % 4 * (tile + gap), gap + index // 4 * (tile + gap)
        for y in range(tile):
            for x in range(tile):
                pixels[top+y][left+x] = image[y//8][x//8]
    return png(pixels)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    files = resources()
    files[ROOT / "docs/feedback/evidence/P2-20261007/rock-texture-sheet.png"] = contact_sheet()
    for path, data in files.items():
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                raise SystemExit(f"Resource mismatch: {path.relative_to(ROOT)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f"ROCK_ASSETS_{'CHECKED' if args.check else 'GENERATED'} files={len(files)} rocks=8 textures=10 original=true")


if __name__ == "__main__":
    main()
