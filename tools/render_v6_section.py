# SPDX-License-Identifier: AGPL-3.0-only
"""Render a geologic block from V6 survey runs with Blender 4.3 in background mode.

blender --background --factory-startup --python-exit-code 1 --python tools/render_v6_section.py -- INPUT OUTPUT
INPUT is a survey directory. Coordinates and dimensions retain the 1 m voxel scale.
"""
import argparse
import csv
import json
import math
from collections import Counter, defaultdict
from pathlib import Path
import sys

import bpy
from mathutils import Vector


# Diagram colours, deliberately independent of native resource packs.
COLORS = {
    "SCHIST": "566879", "SLATE": "79848b", "QUARTZITE": "d4ccbd", "MUDSTONE": "926f54",
    "SANDSTONE": "bd9872", "LIMESTONE": "d6c9a7", "CONGLOMERATE": "ac8368", "GRANITE": "b2938c",
    "GNEISS": "706c79", "HORNFELS": "434951", "MARBLE": "e0d9d0", "BASALT": "3d454a",
    "PYROCLASTIC_TUFF": "988271", "ANDESITE": "7f7169", "MAFIC_INTRUSIVE": "404750",
    "INTERMEDIATE_INTRUSIVE": "81888b", "GLACIAL_TILL": "8e8675", "ALLUVIAL_GRAVEL": "968e7a",
    "ALLUVIAL_SILT": "e2a050", "TALUS_BRECCIA": "9a8a7b", "WEATHERED_REGOLITH": "78654f",
    "water": "0e9ebe", "falling": "34b5c2", "ice": "87bdd9", "blue": "639cc0", "packed": "a6cde3",
    **{f"snow{i}": "f1f5f9" for i in range(1, 9)}
}


def rgb(hex_value):
    def linear(c):
        c = c / 255.0
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    return tuple(linear(v) for v in bytes.fromhex(hex_value)) + (1.0,)


def options():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("out", type=Path)
    parser.add_argument("--bounds", type=int, nargs=4, default=(-34, 14, -24, 0),
                        metavar=("XMIN", "XMAX", "ZMIN", "ZMAX"), help="Inclusive offsets from survey point")
    depth = parser.add_mutually_exclusive_group()
    depth.add_argument("--below", type=int, default=18, help="Minimum metres below spill or centre surface")
    depth.add_argument("--frame-y", type=int, nargs=2, metavar=("BOTTOM", "TOP"),
                       help="Inclusive world heights for identical origin and camera across matched surveys")
    parser.add_argument("--width", type=int, default=1500)
    parser.add_argument("--samples", type=int, default=32)
    parser.add_argument("--blend", action="store_true", help="Also retain the editable scene")
    args = parser.parse_args(sys.argv[sys.argv.index("--") + 1:])
    if not 384 <= args.width <= 4096 or not 1 <= args.samples <= 256 or not 2 <= args.below <= 128:
        parser.error("Width 384–4096, samples 1–256, depth 2–128")
    if args.out.exists() and any(args.out.iterdir()):
        parser.error("Choose a new or empty output folder")
    return args


def volume(args):
    folder = args.directory
    values = dict(line.split("=", 1) for line in (folder / "survey.properties").read_text().splitlines())
    x0, z0 = int(values["x"]), int(values["z"])
    xmin, xmax, zmin, zmax = args.bounds
    if xmin > xmax or zmin > zmax or (xmax - xmin + 1) * (zmax - zmin + 1) > 8192:
        raise ValueError("Cut a rectangle containing 1–8192 columns")
    columns = defaultdict(list)
    with (folder / "strata.csv").open(encoding="utf-8") as stream:
        for row in csv.DictReader(stream):
            x, z = int(row["x"]) - x0, int(row["z"]) - z0
            if xmin <= x <= xmax and zmin <= z <= zmax:
                lo, hi = int(row["from_y"]), int(row["to_y"])
                runs = columns[x, z]
                if hi < lo or (runs and runs[-1][1] != lo - 1):
                    raise ValueError("Non-contiguous material runs")
                runs.append((lo, hi, row["material"]))
    if len(columns) != (xmax - xmin + 1) * (zmax - zmin + 1):
        raise ValueError("Bounds outside measured columns")
    tops = [runs[-1][1] for runs in columns.values()]
    datum = int(values.get("sill_y", columns.get((0, 0), [(0, max(tops))])[-1][1])) + 1
    bottom = min(datum - args.below, min(tops) - 2)
    if args.frame_y is not None:
        bottom, ceiling = args.frame_y
        if bottom < -2048 or ceiling > 6143 or bottom >= ceiling or ceiling - bottom > 512:
            raise ValueError("Choose a world frame spanning 1–512 m")
        if min(tops) < bottom or max(tops) > ceiling:
            raise ValueError("Frame must contain all surface elevations")
        # Z in the GLB and Blend file is relative to this same world base in both runs.
        datum = bottom
    if sum(y + 1 - bottom for y in tops) > 1_000_000:
        raise ValueError("Choose a smaller window or a shallower cut")
    blocks = {}
    for (x, z), runs in columns.items():
        for low, high, key in runs:
            if key == "air":
                continue
            for y in range(max(bottom, low), high + 1):
                blocks[x, -z, y - datum] = key
    metadata = dict(seed=values["seed"], format=values["format"], x=x0, z=z0, datum_y=datum, bottom_y=bottom,
                    offset_bounds=args.bounds, metres_per_block=1, columns=len(columns),
                    climate={k: values[k] for k in ("thermal", "latitude", "moisture", "season", "skeleton")},
                    block_counts=dict(Counter(blocks.values())), colors={k: COLORS[k] for k in set(blocks.values())})
    if args.frame_y is not None:
        metadata["frame_y"] = args.frame_y
    return blocks, metadata


def material(key, color):
    mat = bpy.data.materials.new(key)
    mat.use_nodes = True
    mat.diffuse_color = rgb(color)
    node = mat.node_tree.nodes.get("Principled BSDF")
    node.inputs["Base Color"].default_value = mat.diffuse_color
    node.inputs["Roughness"].default_value = 0.24 if key in ("water", "falling") else 0.83
    return mat


def mesh_layers(blocks, scene):
    # Keep material interfaces so hiding water and then silt reveals the measured bed.
    layers = defaultdict(lambda: ({}, []))
    faces = (
        ((1, 0, 0), (1, 3, 7, 5)), ((-1, 0, 0), (2, 0, 4, 6)),
        ((0, 1, 0), (3, 2, 6, 7)), ((0, -1, 0), (0, 1, 5, 4)),
        ((0, 0, 1), (4, 5, 7, 6)), ((0, 0, -1), (0, 2, 3, 1))
    )
    for (x, y, z), key in blocks.items():
        vertices, quads = layers[key]
        h = int(key[-1]) / 8 if key.startswith("snow") else 1
        for (dx, dy, dz), indices in faces:
            if blocks.get((x + dx, y + dy, z + dz)) == key:
                continue
            quad = []
            for v in indices:
                co = (x + (v & 1) - .5, y + ((v >> 1) & 1) - .5, z + (h if v & 4 else 0))
                quad.append(vertices.setdefault(co, len(vertices)))
            quads.append(quad)
    parts = []
    for key, (verts, quads) in sorted(layers.items()):
        data = bpy.data.meshes.new(key)
        data.from_pydata(list(verts), [], quads)
        data.update()
        obj = bpy.data.objects.new(key, data)
        scene.collection.objects.link(obj)
        data.materials.append(material(key, COLORS[key]))
        obj.select_set(True)
        parts.append(obj)
    return parts


def render(scene, args, low, high):
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = args.samples
    scene.cycles.use_denoising = False  # Also works in distro builds without OIDN.
    scene.cycles.max_bounces = 3
    scene.render.resolution_x = args.width
    scene.render.resolution_y = round(args.width * .73)
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = str(args.out.resolve() / "section.png")
    scene.unit_settings.system = "METRIC"
    scene.view_settings.view_transform = "AgX"
    scene.world = bpy.data.worlds.new("Diffuse sky")
    scene.world.use_nodes = True
    bg = scene.world.node_tree.nodes.get("Background")
    bg.inputs["Color"].default_value = (.83, .91, 1, 1)
    bg.inputs["Strength"].default_value = .48
    mid = (low + high) * .5
    bpy.ops.mesh.primitive_plane_add(size=4000, location=(mid.x, mid.y, low.z - .025))
    bpy.context.object.data.materials.append(material("Stage", "f5f4ed"))
    bpy.ops.object.light_add(type="SUN", location=(0, 0, 200))
    sun = bpy.context.object
    sun.data.energy = 4.0
    sun.data.angle = math.radians(15)
    sun.rotation_euler = Vector((.42, .085, -1)).to_track_quat("-Z", "Y").to_euler()
    direction = Vector((-.48, -1, .56)).normalized()
    bpy.ops.object.camera_add(location=mid + direction * 400)
    camera = bpy.context.object
    camera.rotation_euler = (-direction).to_track_quat("-Z", "Y").to_euler()
    camera.data.type = "ORTHO"
    camera.data.clip_end = 2000
    scene.camera = camera
    return camera


def main():
    args = options()
    blocks, meta = volume(args)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    parts = mesh_layers(blocks, scene)
    args.out.mkdir(parents=True, exist_ok=True)
    result = bpy.ops.export_scene.gltf(filepath=str(args.out.resolve() / "section.glb"), export_format="GLB",
                                      use_selection=True, export_yup=True)
    if "FINISHED" not in result:
        raise RuntimeError("Failed to export the section")
    (args.out / "section.json").write_text(json.dumps(meta, indent=2, sort_keys=True) + "\n")
    if args.frame_y is not None:
        # Orthographic bounds depend on the requested spatial box, never on ice thickness.
        xmin, xmax, zmin, zmax = args.bounds
        points = [Vector((x, y, z)) for x in (xmin - .5, xmax + .5)
                  for y in (-zmax - .5, -zmin + .5)
                  for z in (0, args.frame_y[1] + 1 - args.frame_y[0])]
    else:
        points = [v.co.copy() for obj in parts for v in obj.data.vertices]
    low = Vector(map(min, zip(*points)))
    high = Vector(map(max, zip(*points)))
    camera = render(scene, args, low, high)
    rot = camera.rotation_euler.to_matrix()
    inverse = rot.transposed()
    view = [inverse @ (p - camera.location) for p in points]
    xs, ys, _ = zip(*view)
    camera.location += rot @ Vector(((max(xs) + min(xs)) / 2, (max(ys) + min(ys)) / 2, 0))
    camera.data.ortho_scale = 1.13 * max(max(xs) - min(xs), (max(ys) - min(ys)) / .73)
    if args.blend:
        scene.render.filepath = "//section.png"
        bpy.ops.wm.save_as_mainfile(filepath=str(args.out.resolve() / "section.blend"))
    bpy.ops.render.render(write_still=True)
    print("V6_SECTION_OK", meta["columns"], "columns", len(blocks), "voxel cells", len(parts), "materials")


if __name__ == "__main__":
    main()
