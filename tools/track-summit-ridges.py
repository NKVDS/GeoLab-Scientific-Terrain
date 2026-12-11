"""Trace persistent transverse relief on concentric DEM rings (not a watershed classifier)."""
import argparse
from pathlib import Path

import numpy as np


def ring(grid, radius):
    angles = np.deg2rad(np.arange(360))
    centre = grid.shape[0] // 2
    x = centre + radius / 2 * np.sin(angles)
    z = centre - radius / 2 * np.cos(angles)
    i, j = x.astype(int), z.astype(int)
    u, v = x-i, z-j
    return ((1-v)*((1-u)*grid[j,i]+u*grid[j,i+1])
            + v*((1-u)*grid[j+1,i]+u*grid[j+1,i+1]))


def distance(a, b):
    return abs((a-b+180) % 360 - 180)


RADII = range(16, 101, 4)


def transverse_relief(grid, radius):
    h = ring(grid, radius)
    return h, h - np.maximum(np.roll(h, 20), np.roll(h, -20))


def trace(grid, threshold):
    side = grid.shape[0]
    if grid.shape != (side, side) or side < 103 or side % 2 == 0 or not np.isfinite(grid).all():
        raise ValueError("Expected a complete odd square DEM at 2 m spacing with room to interpolate the 100 m ring")
    previous = []
    for radius in RADII:
        h, relief = transverse_relief(grid, radius)
        local = np.maximum.reduce([np.roll(h, a) for a in range(-8, 9)])
        candidates = np.flatnonzero((h == local) & (relief >= threshold))
        peaks = []
        for angle in sorted(candidates, key=lambda a: (-relief[a], a)):
            if all(distance(angle, b) > 8 for b in peaks):
                peaks.append(int(angle))
        if radius == 16:
            previous = [[a] for a in peaks]
            continue
        # One-to-one continuation by shortest transverse displacement. Do not
        # bridge missing rings or introduce farther-out spurs as summit ridges.
        pairs = sorted((distance(p[-1], a), k, a) for k, p in enumerate(previous) for a in peaks)
        assigned, used = {}, set()
        for degrees, k, a in pairs:
            if k not in assigned and a not in used and radius*np.deg2rad(degrees) <= 8:
                assigned[k] = a
                used.add(a)
        previous = [p+[assigned[k]] for k, p in enumerate(previous) if k in assigned]
    return previous


def along_track(grid, path):
    return np.array([transverse_relief(grid, r)[1][a] for r, a in zip(RADII, path, strict=True)])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("csv", type=Path, nargs="?")
    args = parser.parse_args()
    z, x = np.mgrid[-100:101,-100:101]*2
    r = np.hypot(x,z)
    cone = -r
    for rotation in (0, 17, 61):
        three = cone + .5*r*np.cos(3*(np.arctan2(x,-z)-np.deg2rad(rotation)))
        paths = trace(three, 2)
        if (len(paths) != 3 or trace(cone, 2)
                or trace(three[48:-48, 48:-48], 2) != paths
                or any(np.min(along_track(three, p) - along_track(cone, p)) <= 0 for p in paths)):
            raise AssertionError("Analytic ridge controls failed")
    print("Analytic controls passed (three rotations; smooth cone negative; compact window consistent)")
    if args.csv is None:
        return
    rows = np.genfromtxt(args.csv, delimiter=",", names=True, dtype=int)
    idx = np.lexsort((rows["x"], rows["z"]))
    x_axis, z_axis = np.unique(rows["x"]), np.unique(rows["z"])
    side = len(x_axis)
    if (side < 103 or side % 2 == 0 or len(z_axis) != side or not np.all(np.diff(x_axis)==2)
            or not np.all(np.diff(z_axis)==2) or len(np.unique(rows[["x","z"]])) != side**2 or len(rows) != side**2):
        raise ValueError("Missing, irregular or duplicate samples")
    channels = ["bedrock_y", "control_bedrock_y"]
    if "published_bedrock_y" in rows.dtype.names:
        channels.append("published_bedrock_y")
    grids = {name: rows[name][idx].reshape(side,side) for name in channels}
    if len(channels) > 2:
        centre = side // 2
        for name, grid in grids.items():
            crown = grid[centre-12:centre+13, centre-12:centre+13]
            peak = np.argwhere(crown == crown.max()) - 12
            dz, dx = min(peak, key=lambda p: p[0]**2 + p[1]**2)
            print(f"trace_centre_check {name} local_peak_xz_offset_m={2*dx},{2*dz} peak_y={crown.max()}")
    for name, grid in list(grids.items()) + [
            (s,np.loadtxt(args.csv.parent/f"summit-observed-{s}.csv",delimiter=","))
            for s in ("matterhorn","dent-blanche")]:
        for threshold in (1,2,4):
            paths = trace(grid,threshold)
            print(f"{name} relief={threshold}m tracks_16_to_100m={len(paths)} bearings_start_end="
                  + str([(p[0],p[-1]) for p in paths]))
    # Compare the same locations, not independently selected ridge maxima.
    evolved = grids["bedrock_y"]
    for path in trace(evolved, 2):
        after = along_track(evolved, path)
        for reference in channels[1:]:
            before = along_track(grids[reference], path)
            delta = after - before
            print(f"paired_track reference={reference} bearing={path[0]}->{path[-1]} rings={len(path)} "
                  f"median_relief_before_after_m={np.median(before):.2f}/{np.median(after):.2f} "
                  f"median_delta_m={np.median(delta):.2f} stronger_rings={np.count_nonzero(delta >= 1)} "
                  f"weaker_rings={np.count_nonzero(delta <= -1)} threshold_delta_m=1")


if __name__ == "__main__":
    main()
