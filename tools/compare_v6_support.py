# SPDX-License-Identifier: AGPL-3.0-only
"""Compare paired ice surveys. Write measured edge counts, net ice profiles and a PNG.
Python 3.10+, NumPy and Matplotlib. See PLAYTEST-0.4.0-v6.10.md.
"""
import argparse
import csv
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
from matplotlib import pyplot as plt
from matplotlib.colors import LinearSegmentedColormap
from matplotlib.ticker import MaxNLocator
import numpy as np

from verify_v6_section import require
from plot_v6_ice import PAPER, INK, DIM, OLD, NEW, RULE, CJK, tr

CASES = ("geo", "ridge", "firn", "cold", "portal", "pond")
INPUTS = ("seed", "x", "z", "thermal", "latitude", "moisture", "season", "skeleton", "side_m")


def read(directory, version):
    meta = dict(s.split("=", 1) for s in (directory / "survey.properties").read_text().splitlines())
    side = int(meta["side_m"])
    require(int(meta["format"]) == version and side == 176, "Wrong format or coverage")
    x0, z0 = int(meta["x"]) - side // 2, int(meta["z"]) - side // 2
    grid = np.zeros((5, side, side), dtype=np.int32)
    rock, top, gross, net, lake = grid
    material = []
    with (directory / "columns.csv").open(encoding="utf-8") as f:
        for i, row in enumerate(csv.DictReader(f)):
            z, x = divmod(i, side)
            require(int(row["x"]) == x0+x and int(row["z"]) == z0+z, "Missing or reordered column")
            rock[z, x], top[z, x], gross[z, x] = row["rock_y"], row["top_y"], row["ice_m"]
            if row["water_kind"] == "STANDING":
                lake[z, x] = row["water_depth_m"]
            material.append(row["rock"])
    require(len(material) == side**2, "Missing survey rows")
    # Read actual ice blocks independently of the ice interval that includes basal water and air.
    with (directory / "strata.csv").open(encoding="utf-8") as f:
        for x, z, lo, hi, key in list_rows(f):
            if key in ("blue", "packed", "ice"):
                net[int(z)-z0, int(x)-x0] += int(hi) - int(lo) + 1
    void = gross-net
    require(np.all((0 <= void) & (void <= (4 if version == 9 else 3))), "Inconsistent cavity size")
    require(np.all((void == 0) | (net >= 4)), "Unsupported ice roof")
    stats = [int(np.count_nonzero(gross)), int(gross.sum()), int(net.sum()), int(void.sum()), int(lake.sum())]
    samples = [(gross[:, 1:] + gross[:, :-1]) > 0, (gross[1:] + gross[:-1]) > 0]
    stats.append(sum(np.count_nonzero(mask) for mask in samples))
    for layer in (gross, net, top):
        edges = np.concatenate([np.abs(np.diff(layer, axis=axis))[mask] for axis, mask in zip((1, 0), samples)])
        stats.extend([int((edges > 15).sum()), int(edges.max(initial=0))])
    return meta, grid, material, stats


def list_rows(f):
    reader = csv.reader(f)
    require(next(reader) == ["x", "z", "from_y", "to_y", "material"], "Unexpected material header")
    return reader


def draw(pairs, path):
    if CJK:
        plt.rcParams["font.family"] = CJK
    plt.rcParams.update({"text.color": INK, "axes.labelcolor": DIM, "xtick.color": DIM, "ytick.color": DIM})
    cmap = LinearSegmentedColormap.from_list("ice", ["#ede8dc", "#acd8d8", "#488fa5", "#173f62"])
    fig = plt.figure(figsize=(13.4, 11.5), facecolor=PAPER)
    grid = fig.add_gridspec(3, 3, left=.045, right=.955, bottom=.105, top=.845,
                            width_ratios=[1, 1, 2.14], hspace=.36, wspace=.19)
    fig.text(.048, .958, "GEOLAB     /     V6.10      •      1 m", color=DIM, size=11)
    fig.text(.048, .911, tr("同一岩床上的三处冰厚突变", "Three abrupt changes in ice over the same bed"),
             size=24, weight="bold")
    fig.text(.05, .875, tr("两图各 176 × 176 m，白线标出右侧剖面。净冰厚扣除水、空气与表面覆盖。",
                            "Each map spans 176 × 176 m. White lines mark the profiles. Ice excludes water, air and cover."), size=12)
    for j, (name, caption) in enumerate(zip(CASES[:3], (tr("地热区", "Warm bed"), tr("山脊", "Ridge"), tr("粒雪区", "Firn")))):
        a, b = pairs[name]
        meta = a[0]
        along_z = name == "geo"
        center = int(meta["z" if along_z else "x"])
        fixed = int(meta["x" if along_z else "z"])
        for k, (version, color, site) in enumerate(((9, OLD, a), (10, NEW, b))):
            ax = fig.add_subplot(grid[j, k])
            pic = ax.imshow(site[1][3], vmin=0, vmax=48, cmap=cmap, interpolation="nearest")
            track = np.arange(48, 128)
            fixed_axis = np.full(80, 88)
            xs, ys = (fixed_axis, track) if along_z else (track, fixed_axis)
            ax.plot(xs, ys, lw=1.8, color="white")
            ax.scatter(88, 88, s=18, color=color, edgecolor="white", linewidth=.8, zorder=3)
            ax.set_title("V6."+str(version), loc="left", color=color, weight="bold", size=12)
            ax.set_axis_off()
        ax = fig.add_subplot(grid[j, 2], facecolor=PAPER)
        for site, col in ((a, OLD), (b, NEW)):
            ax.step(track-88+center, site[1][3, ys, xs], where="mid", lw=2.1, color=col)
        ax.axvspan(center-1.5, center+.5, lw=0, color="#e5dfce", zorder=-1)
        ax.set_title(f"{caption}    /    {meta['seed']}     {'X' if along_z else 'Z'} = {fixed}", loc="left",
                     fontsize=13, weight="bold", pad=9)
        ax.set_xlim(center-40, center+39)
        ax.set_ylim(0, 50)
        ax.set_ylabel(tr("净冰厚 (m)", "Net ice (m)"))
        ax.set_xlabel("Z (m)" if along_z else "X (m)", labelpad=0)
        ax.xaxis.set_major_locator(MaxNLocator(7, integer=True))
        ax.grid(axis="y", color=RULE, lw=.6)
        for spine in ax.spines.values():
            spine.set_visible(False)
    cax = fig.add_axes([.067, .047, .33, .012])
    fig.colorbar(pic, cax=cax, orientation="horizontal", ticks=(0, 12, 24, 36, 48))
    fig.text(.435, .045, tr("净冰厚 (m)    ·    浅色竖带标出相邻两柱，横纵刻度不同。",
                             "Net ice (m)   ·   The shaded band marks two neighbours. Axis scales differ."), size=10, color=DIM)
    fig.savefig(path, dpi=140, facecolor=PAPER)
    plt.close(fig)


def compare(old, new, out):
    out.mkdir(exist_ok=False)
    cases = {}
    with (out / "windows.csv").open("x", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(("case", "format", *INPUTS, "ice_columns", "gross_m3", "net_m3", "cavity_m3", "standing_m3",
                         "pairs", "gross_gt15", "max_gross", "net_gt15", "max_net", "top_gt15", "max_top"))
        for name in CASES:
            a, b = read(old/name, 9), read(new/name, 10)
            require(all(a[0][key] == b[0][key] for key in INPUTS), "Mismatched site")
            require(np.array_equal(a[1][0], b[1][0]) and a[2] == b[2], "Bedrock changed")
            for site in (a, b):
                writer.writerow([name, site[0]["format"], *(site[0][k] for k in INPUTS), *site[3]])
            cases[name] = a, b
            print("V6_SUPPORT_OK", name, "gross steps above 15 m", a[3][6], b[3][6], flush=True)
    draw(cases, out / "support.png")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("format9", "format10", "out"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    compare(args.format9, args.format10, args.out)
