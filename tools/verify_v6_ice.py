# SPDX-License-Identifier: AGPL-3.0-only
"""Check connected ice, the entire immediate boundary and cavity-corrected volume (Python 3.10+)."""
import argparse
import csv
import math
from pathlib import Path


def require(condition, message):
    if not condition:
        raise ValueError(message)


def columns(file):
    stacks = {}
    with file.open(encoding="utf-8") as f:
        for r in csv.DictReader(f):
            pos = int(r["x"]), int(r["z"])
            require(pos not in stacks, f"Duplicate position {pos}")
            rock, ground, void, upper, surface, ice = (
                int(r[k]) for k in ("rock_y", "ground_y", "cavity_m", "upper_y", "surface_y", "ice_m"))
            low = ground + void + 1
            require(rock <= ground <= upper <= surface and void >= 0, f"Invalid bed or surface at {pos}")
            require(upper-low+1 == ice >= 0 and (ice == 0) == (r["phase"] == "NONE"), f"Ice mismatch at {pos}")
            require(void == 0 or ice >= 4, f"Unsupported cavity at {pos}")
            stacks[pos] = low, upper, void
    return stacks


def verify(directory):
    props = dict(line.split("=", 1) for line in (directory/"ice.properties").read_text().splitlines())
    inside, rim = columns(directory/"ice.csv"), columns(directory/"margin.csv")
    require(inside.keys().isdisjoint(rim), "A stack occurs in both sets")
    origin = int(props["x"]), int(props["z"])
    require(origin in inside, "The requested point is missing")
    # Rebuild a graph of contiguous vertical intervals. A single common Y is sufficient.
    stack, reached, fringe = [origin], {origin}, set()
    while stack:
        p = stack.pop()
        x, z = p
        lo, hi, _ = inside[p]
        require(hi >= lo, f"Empty interval at {p}")
        for q in ((x-1, z), (x+1, z), (x, z-1), (x, z+1)):
            if q in reached:
                continue
            if q in inside:
                lower, upper, _ = inside[q]
                if lo <= upper and hi >= lower:
                    reached.add(q)
                    stack.append(q)
            else:
                require(q in rim, f"Unverified edge {p} -> {q}")
                lower, upper, _ = rim[q]
                require(upper < lower or upper < lo or lower > hi, f"Connected ice was left out at {q}")
                fringe.add(q)
    require(reached == inside.keys() and fringe == rim.keys(), "Detached component or spare boundary cells")
    sizes = [hi - lo + 1 for lo, hi, _ in inside.values()]
    cavities = sum(n for _, _, n in inside.values())
    chunks = {(x//16, z//16) for x, z in reached | fringe}
    for field, value in [("area_m2", len(sizes)), ("volume_m3", sum(sizes)), ("max_m", max(sizes)),
                         ("margin_m2", len(rim)), ("cavity_m3", cavities), ("checked_chunks", len(chunks))]:
        require(int(props[field]) == value, f"Inconsistent {field}")
    require(math.isclose(float(props["mean_m"]), sum(sizes)/len(sizes), rel_tol=1e-12), "Incorrect mean")
    print("V6_ICE_CSV_OK", directory.name, "area", len(sizes), "volume", sum(sizes), "cavity", cavities,
          "margin", len(fringe), "chunks", len(chunks))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sites", nargs="+", type=Path)
    for path in parser.parse_args().sites:
        verify(path)
