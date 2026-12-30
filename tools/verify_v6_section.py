# SPDX-License-Identifier: AGPL-3.0-only
"""Verify V6 material runs with Python 3 and optionally reimport a cutaway in Blender 4.3.

python3 tools/verify_v6_section.py SURVEY
blender --background --factory-startup --python-exit-code 1 --python tools/verify_v6_section.py -- SURVEY SECTION
"""
import argparse
import csv
import json
import math
from collections import Counter
from itertools import groupby, zip_longest
from pathlib import Path
import sys


def require(ok, message):
    if not ok:
        raise ValueError(message)


def at(row):
    return int(row["x"]), int(row["z"])


def column_runs(directory):
    with (directory / "columns.csv").open(encoding="utf-8") as columns, \
            (directory / "strata.csv").open(encoding="utf-8") as strata:
        groups = groupby(csv.DictReader(strata), key=at)
        for row, group in zip_longest(csv.DictReader(columns), groups):
            require(row and group and at(row) == group[0], "Unpaired material runs or reordered columns")
            x, z = at(row)
            top, solid, rock = (int(row[k]) for k in ("top_y", "solid_or_ice_y", "rock_y"))
            bottom = -2048
            deposit = water = 0
            last = None
            for run in group[1]:
                lo, hi, key = int(run["from_y"]), int(run["to_y"]), run["material"]
                require(lo == bottom and lo <= hi and last != key, f"Broken material run at {(x, z, lo)}")
                if lo <= rock <= hi:
                    require(key == row["rock"], f"Rock mismatch at {(x, z, rock)}")
                if key == row["deposit"]:
                    deposit += hi - lo + 1
                if key in ("water", "falling"):
                    water += max(0, hi - max(lo, solid + 1) + 1)
                bottom = hi + 1
                last = key
                yield x, z, lo, hi, key
            require(last != "air" and bottom == top + 1 and top >= solid >= rock, f"Top mismatch at {(x, z)}")
            require(water == int(row["water_depth_m"]), f"Water mismatch at {(x, z)}")
            require(deposit == int(row["deposit_m"]), f"Deposit mismatch at {(x, z)}")


def check(directory, section):
    props = dict(line.split("=", 1) for line in (directory / "survey.properties").read_text().splitlines())
    expected = Counter()
    counts = Counter()
    if section:
        meta = json.loads((section / "section.json").read_text())
        for k in ("x", "z", "seed", "format"):
            require(str(meta[k]) == props[k], f"Different survey {k}")
        require(all(meta["climate"][k] == props[k] for k in ("thermal", "latitude", "moisture", "season", "skeleton")),
                "Different survey climate")
        xmin, xmax, zmin, zmax = meta["offset_bounds"]
    sites = set()
    total = runs = 0
    for x, z, lo, hi, key in column_runs(directory):
        sites.add((x, z))
        total += hi - lo + 1
        runs += 1
        if not section or key == "air":
            continue
        dx, dz = x - meta["x"], z - meta["z"]
        if not (xmin <= dx <= xmax and zmin <= dz <= zmax):
            continue
        lo = max(lo, meta["bottom_y"])
        if hi < lo:
            continue
        counts[key] += hi - lo + 1
        height = int(key[-1]) / 8 if key.startswith("snow") else 1
        expected[key, dx, dz, lo - meta["datum_y"]] -= 1
        expected[key, dx, dz, hi + height - meta["datum_y"]] += 1
    require(len(sites) == int(props["side_m"]) ** 2, "Missing columns")
    print("V6_STRATA_OK", directory.name, len(sites), "columns", runs, "runs", total, "cells")
    if section:
        require(counts == meta["block_counts"], "Wrong material counts")
        check_mesh(section, expected, counts)


def check_mesh(section, expected, counts):
    import bpy
    import bmesh
    require(bpy.app.background, "Run in Blender background mode")
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str((section / "section.glb").resolve()))
    measured = Counter()
    volumes = {}
    for obj in bpy.context.scene.objects:
        if obj.type != "MESH":
            continue
        key = obj.active_material.name
        require(key in counts and key not in volumes, f"Unexpected material {key}")
        mesh = bmesh.new()
        mesh.from_mesh(obj.data)
        mesh.transform(obj.matrix_world)
        cubic_metres = mesh.calc_volume(signed=True)
        mesh.free()
        target = counts[key] * (int(key[-1]) / 8 if key.startswith("snow") else 1)
        require(math.isclose(cubic_metres, target, rel_tol=0, abs_tol=1e-5), f"Wrong volume for {key}")
        volumes[key] = target
        # Every horizontal triangle lies inside exactly one metre cell. Compare
        # its oriented area to the original upper/lower material boundaries.
        obj.data.calc_loop_triangles()
        for tri in obj.data.loop_triangles:
            a, b, c = [obj.matrix_world @ obj.data.vertices[i].co for i in tri.vertices]
            area = (b - a).cross(c - a).z * .5
            if area:
                require(a.z == b.z == c.z, "Non-horizontal interface")
                p = (a + b + c) / 3
                measured[key, round(p.x), -round(p.y), a.z] += area
    require(measured == expected, "Wrong horizontal interface position, normal or area")
    print("V6_GLB_OK", section.name, len(measured), "oriented interfaces", volumes, "m3")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("section", type=Path, nargs="?")
    args = parser.parse_args(sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else None)
    check(args.directory, args.section)
