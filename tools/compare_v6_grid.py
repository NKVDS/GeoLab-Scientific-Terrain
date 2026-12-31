# SPDX-License-Identifier: AGPL-3.0-only
"""Reconstruct each body, verify grid membership and export a portable, metre-scale ice atlas."""
import argparse
import base64
import csv
import json
from pathlib import Path
import struct

from assess_v6_ice import envelope, measure
from compare_v6_ice import REFERENCE
from verify_v6_ice import require

META = ("seed", "format", "thermal", "latitude", "moisture", "season", "skeleton")
HEADER = (*META, "origin_x", "origin_z", "area_m2", "volume_m3", "max_m", "mean_m",
          "low_m", "reference_m", "high_m", "delta_m", "result", "body", "grid_hits", "peak_choice")
CELL = struct.Struct("<hhHH")  # bedrock and substrate Y, net thickness and basal cavity in metres


def properties(file):
    return dict(s.split("=", 1) for s in file.read_text(encoding="utf-8").splitlines())


def read_grid(folder, fit, include_map):
    meta = properties(folder/"grid.properties")
    x, z, side, step, hits, count = (int(meta[k]) for k in ("x", "z", "side", "spacing_m", "hits", "bodies"))
    require(1 <= side <= 17 and side % 2 == 1 and step > 0, "Invalid lattice")
    require(0 <= count <= hits <= side*side, "Invalid grid totals")
    require({p.name for p in folder.glob("body-*")} == {f"body-{i+1}" for i in range(count)}, "Missing or spare body")
    points = {}
    with (folder/"grid.csv").open(encoding="utf-8") as f:
        reader = csv.reader(f)
        require(next(reader) == ["x", "z", "rock_y", "net_m", "body"], "Invalid grid header")
        for index, row in enumerate(reader):
            a, b, bed, thickness, body = map(int, row)
            pos = x+(index % side-side//2)*step, z+(index//side-side//2)*step
            require((a, b) == pos, f"Missing or reordered sample {pos}")
            require(0 <= body <= count and thickness >= 0 and (body == 0) == (thickness == 0),
                    f"Invalid assignment {pos}")
            points[pos] = bed, thickness, body
    require(len(points) == side*side and hits == sum(v[1] > 0 for v in points.values()), "Incomplete samples")
    peak = max(points, key=lambda p: points[p][1])  # first maximum in Z, X order
    selected = points[peak][2]
    found, occupied = set(), set()
    rows, layers = [], []
    for number in range(1, count+1):
        directory = folder/f"body-{number}"
        # Independently reconstruct connectivity and the entire fringe, even outside the grid.
        row = measure(directory, fit)
        require(row[:7] == [meta[k] for k in META], "Body from another run")
        probes = [p for p, data in points.items() if data[2] == number]
        require(probes and probes[0] == (int(row[7]), int(row[8])), "Unexpected trace origin")
        rows.append([*row, number, len(probes), int(number == selected)])
        runs, payload = [], bytearray()
        with (directory/"ice.csv").open(encoding="utf-8") as f:
            for cell in csv.DictReader(f):
                a, b, bed, ground, h, cavity = (int(cell[k]) for k in
                                                ("x", "z", "rock_y", "ground_y", "ice_m", "cavity_m"))
                pos = a, b
                # A grid can cover distinct components in the same chunk. Disallow repeated columns.
                key = (a << 32) | (b & 0xffffffff)
                require(key not in occupied, f"Repeated ice body at {pos}")
                occupied.add(key)
                if pos in points:
                    require(points[pos] == (bed, h, number), f"Probe disagrees with ice export at {pos}")
                    found.add(pos)
                if include_map:
                    if not runs or b != runs[-1][1] or a != runs[-1][0]+runs[-1][2]:
                        runs.append([a, b, 0])
                    runs[-1][2] += 1
                    payload += CELL.pack(bed, ground, h, cavity)
        if include_map:
            require(len(payload) == int(row[9])*CELL.size, "Truncated map")
            layers.append(dict(id=number, probes=probes, runs=runs, data=base64.b64encode(payload).decode("ascii"),
                               area=int(row[9]), volume=int(row[10]), maximum=int(row[11]), mean=row[12],
                               low=row[13], reference=row[14], high=row[15], delta=row[16]))
    require(found == {p for p, v in points.items() if v[2]}, "Untraced ice at a sampling point")
    summary = [meta["seed"], meta["format"], len(points), hits,
               peak[0] if hits else 0, peak[1] if hits else 0, points[peak][1]]
    print("V6_GRID_CHECK_OK", meta["seed"], "samples", len(points), "hits", hits, "bodies", count, flush=True)
    return rows, summary, dict(meta=meta, peak=peak if hits else None, selected=selected, bodies=layers)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("surveys", type=Path, nargs="+")
    parser.add_argument("--reference", type=Path, default=REFERENCE)
    parser.add_argument("--check-selection", type=Path, help="Original V6IceSample.csv for the exact same seeds and order")
    parser.add_argument("--page", action="store_true", help="Include an offline HTML atlas")
    args = parser.parse_args()
    fit = envelope(args.reference)
    samples, tables, maps, seen = [], [], [], set()
    for folder in args.surveys:
        rows, sample, data = read_grid(folder, fit, args.page)
        key = tuple(data["meta"][field] for field in META)
        require(key not in seen, "Separate overlapping grids for the same world")
        seen.add(key)
        samples.append(sample)
        tables.extend(rows)
        maps.append(data)
    if args.check_selection:
        with args.check_selection.open(encoding="utf-8") as f:
            reader = csv.reader(f)
            require(next(reader) == ["seed", "format", "samples", "hits", "x", "z", "net_m"], "Wrong selection columns")
            require(list(reader) == [list(map(str, sample)) for sample in samples], "Peak selection changed")
        for data in maps:
            m = data["meta"]
            require([m[k] for k in ("thermal", "latitude", "moisture", "season", "skeleton", "x", "z", "spacing_m")]
                    == ["Dc", "42.5", "Im-B", "w", "DEEPLY_INCISED_RANGE", "0", "0", "128"], "Different grid inputs")
    args.output.mkdir(parents=True, exist_ok=True)
    if args.page:
        template = Path(__file__).with_name("v6_grid_atlas.html").read_text(encoding="utf-8")
        require(template.count("__GRIDS__") == 1, "Invalid template")
        with (args.output/"atlas.html").open("x", encoding="utf-8") as f:
            f.write(template.replace("__GRIDS__", json.dumps(maps, separators=(",", ":")).replace("<", "\\u003c")))
    with (args.output/"bodies.csv").open("x", newline="", encoding="utf-8") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow(HEADER)
        writer.writerows(tables)
    print("V6_GRID_TOTAL", len(samples), "grids", sum(r[2] for r in samples), "points",
          sum(r[3] for r in samples), "hits", len(tables), "distinct bodies")


if __name__ == "__main__":
    main()
