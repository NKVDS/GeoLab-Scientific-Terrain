# SPDX-License-Identifier: AGPL-3.0-only
"""Read two fully verified ice sections in Blender and write a self-contained offline comparison."""
import argparse
import base64
import csv
import json
from pathlib import Path
import sys

import bpy

sys.path.insert(0, str(Path(__file__).resolve().parent))
from verify_v6_section import check, column_runs, require

ICE = {"blue", "packed", "ice"}


def read(survey, section):
    check(survey, section)
    meta = json.loads((section/"section.json").read_text(encoding="utf-8"))
    require("frame_y" in meta, "Re-render both sections with the same --frame-y")
    bottom, top = meta["frame_y"]
    require(bottom == meta["bottom_y"] == meta["datum_y"], "Different vertical origin")
    xmin, xmax, zmin, zmax = meta["offset_bounds"]
    x0, z0 = meta["x"], meta["z"]
    cells = {}
    with (survey/"columns.csv").open(encoding="utf-8") as stream:
        for r in csv.DictReader(stream):
            x, z = int(r["x"]), int(r["z"])
            if xmin <= x-x0 <= xmax and zmin <= z-z0 <= zmax:
                rock = int(r["rock_y"])
                require(bottom <= rock <= int(r["top_y"]) <= top, "Frame does not expose the entire ice layer")
                cells[x, z] = [rock, 0, []]
    require(len(cells) == meta["columns"] == (xmax-xmin+1)*(zmax-zmin+1), "Incomplete coverage")
    bed = {}
    for x, z, lo, hi, key in column_runs(survey):
        if (x, z) not in cells or hi < bottom:
            continue
        lo = max(bottom, lo)
        c = cells[x, z]
        if lo <= c[0]:
            bed[x, z, lo, min(hi, c[0])] = key
        if key in ICE:
            c[1] += hi-lo+1
        c[2].append((lo, hi, key))
    volume = sum(c[1] for c in cells.values())
    require(volume == sum(meta["block_counts"].get(k, 0) for k in ICE), "Ice volume mismatch")
    bpy.ops.wm.open_mainfile(filepath=str((section/"section.blend").resolve()), load_ui=False, use_scripts=False)
    scene = bpy.context.scene
    cam = scene.camera
    require(cam.data.type == "ORTHO", "Expected orthographic camera")
    camera = (tuple(tuple(r) for r in cam.matrix_world), cam.data.ortho_scale, scene.render.resolution_x,
              scene.render.resolution_y, scene.render.resolution_percentage, scene.render.pixel_aspect_x,
              scene.render.pixel_aspect_y, cam.data.shift_x, cam.data.shift_y)
    rows = [[cells[x+x0, z+z0] for x in range(xmin, xmax+1)] for z in range(zmin, zmax+1)]
    image = base64.b64encode((section/"section.png").read_bytes()).decode()
    return meta, bed, camera, dict(rows=rows, volume=volume, img=image)


def compare(a, b, out):
    u, left, first_camera, one = a
    v, right, second_camera, two = b
    for field in ("seed", "x", "z", "frame_y", "offset_bounds", "climate", "columns", "metres_per_block"):
        require(u[field] == v[field], f"Different {field}")
    older, newer = int(u["format"]), int(v["format"])
    require(8 <= older < newer <= 11, "Supply two different supported formats in chronological order")
    require(left == right, "Rock intervals do not match")
    require(first_camera == second_camera, "Cameras do not match")
    require(one["volume"] > 0, "No original ice")
    for key in u["colors"].keys() & v["colors"].keys():
        require(u["colors"][key] == v["colors"][key], "Colour scale changed")
    x, _, z, _ = u["offset_bounds"]
    data = dict(x=u["x"]+x, z=u["z"]+z, seed=u["seed"], frame=u["frame_y"], a=one, b=two,
                colors={**u["colors"], **v["colors"]})
    template = Path(__file__).with_name("v6_section_pair.html").read_text(encoding="utf-8")
    xlo, xhi, zlo, zhi = u["offset_bounds"]
    tall = u["frame_y"][1] - u["frame_y"][0] > 1.6 * (xhi - xlo + zhi - zlo + 2)
    template = template.replace("__FRAMING__", "tall" if tall else "")
    template = template.replace("__OLDER__", str(older)).replace("__NEWER__", str(newer))
    with out.open("x", encoding="utf-8") as f:
        f.write(template.replace("__SECTION_DATA__", json.dumps(data, separators=(",", ":")).replace("<", "\\u003c")))
    print("V6_SECTION_PAIR_OK", u["columns"], "columns", len(left), "bedrock intervals",
          one["volume"], two["volume"], "ice m3; same camera and datum")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("old_survey", "old_section", "new_survey", "new_section", "out"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args(sys.argv[sys.argv.index("--")+1:])
    compare(read(args.old_survey, args.old_section), read(args.new_survey, args.new_section), args.out)
