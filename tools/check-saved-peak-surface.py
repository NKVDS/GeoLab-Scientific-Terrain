"""Check a saved_peak_surface export against native full chunks and measured DEMs."""
import argparse
from pathlib import Path

import numpy as np
from read_saved_column import block, read_chunk


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path)
    parser.add_argument("region", type=Path)
    args = parser.parse_args()
    rows = np.genfromtxt(args.csv, delimiter=",", names=True, dtype=int)
    xs, zs = np.unique(rows["x"]), np.unique(rows["z"])
    if len(xs) != 201 or len(zs) != 201 or not all(np.all(np.diff(axis) == 2) for axis in (xs, zs)):
        raise ValueError("Incomplete or irregular 400 m window")
    idx = np.lexsort((rows["x"], rows["z"]))
    if len(idx) != 201**2 or len(np.unique(rows[["x", "z"]])) != len(idx):
        raise ValueError("Missing or duplicate samples")
    checked = 0
    packs = {}
    absent = set()
    mismatches = []
    for row in rows:
        x, z, top = map(int, (row["x"], row["z"], row["surface_y"]))
        cx, cz = x >> 4, z >> 4
        key = cx, cz
        if key in absent:
            continue
        if key not in packs:
            region = args.region / f"r.{cx//32}.{cz//32}.mca"
            if not region.exists():
                absent.add(key)
                continue
            try:
                chunk = read_chunk(region, cx, cz)
            except ValueError as exc:
                if str(exc) != "Chunk is not stored in supplied region":
                    raise
                absent.add(key)
                continue
            if chunk["Status"] != "minecraft:full":
                absent.add(key)
                continue
            words = chunk["Heightmaps"]["WORLD_SURFACE"]
            if len(words) != 64:
                raise ValueError("Expected S2 tall world's 14-bit heights")
            packs[key] = chunk, words
        chunk, words = packs[key]
        pos = x % 16 + 16 * (z % 16)
        stored = chunk["yPos"] * 16 - 1 + ((words[pos//4] >> (14 * (pos%4))) & 16383)
        if stored != top:
            mismatches.append((x, z, stored, top, block(chunk, x, stored, z)))
        checked += 1
    if not checked:
        raise ValueError("No overlapping native full chunks")
    matched = checked - len(mismatches)
    print(f"native matched={matched}/{checked} projected_columns={len(rows)} full_chunks={len(packs)} "
          f"centre={xs[100]},{zs[100]}")
    for x, z, actual, expected, material in mismatches[:12]:
        print(f"surface_mismatch x={x} z={z} native={actual} projected={expected} material={material}")
    evolved, control = (rows[field][idx].reshape(201, 201) for field in ("bedrock_y", "control_bedrock_y"))
    delta = evolved - control
    print(f"rock difference min={delta.min()} max={delta.max()} unchanged={np.mean(delta==0):.3f} mean_abs={np.abs(delta).mean():.3f} m")
    for name, grid in [("evolved", evolved), ("control", control)] + [
            (peak, np.loadtxt(args.csv.parent / f"summit-observed-{peak}.csv", delimiter=","))
            for peak in ("matterhorn", "dent-blanche")]:
        if grid.shape != (201, 201) or not np.isfinite(grid).all():
            raise ValueError(f"{name}: invalid grid")
        # Same bilinear circle sampling as compare-s2-horn-reference.py. Reversing
        # the north/south indexing of a DEM does not change these quantiles.
        angles = np.deg2rad(np.arange(0, 360, 5))
        for radius in (25, 50, 100, 150):
            col, row = 100 + radius/2*np.sin(angles), 100 + radius/2*np.cos(angles)
            x, z = col.astype(int), row.astype(int)
            fx, fz = col-x, row-z
            ring = (1-fz)*((1-fx)*grid[z,x]+fx*grid[z,x+1])+fz*((1-fx)*grid[z+1,x]+fx*grid[z+1,x+1])
            q = np.percentile(grid[100,100]-ring, (10, 50, 90))
            print(f"{name} r={radius} m drop p10/50/90=" + "/".join(f"{v:.1f}" for v in q))
    if mismatches:
        deltas = [actual - expected for _, _, actual, expected, _ in mismatches]
        raise SystemExit(f"Native surface mismatch: {len(mismatches)} columns, native minus projected "
                         f"{min(deltas):+d}..{max(deltas):+d} m")


if __name__ == "__main__":
    main()
