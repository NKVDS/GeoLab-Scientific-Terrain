# SPDX-License-Identifier: AGPL-3.0-only
"""Audit paired terrain 10/11 ice margins (Python 3.10+, plot optional)."""
import argparse
import csv
from pathlib import Path

from verify_v6_section import require

CASES = ("geo", "ridge", "firn", "cold", "portal", "pond")
INPUTS = ("seed", "x", "z", "thermal", "latitude", "moisture", "season", "skeleton", "side_m")
ICE = {"blue", "packed", "ice"}
GLACIERS = {"active_valley_glacier_trunk", "clean_retreating_ablation_tongue",
            "debris_mantled_semi_ablated_glacier", "geothermal_enhanced_collapsing_glacier",
            "accumulation_firn_cirque", "hanging_side_cirque"}
HEADER = ("site", "seed", "x", "z", "detached_10", "detached_11", "removed_interior", "removed_border",
          "net_10_m3", "net_11_m3", "removed_m3", "cavity_m3", "standing_m3", "face_contacts",
          "cross_chunk_contacts", "drop_1", "drop_2", "drop_3", "drop_4")


def read(directory, version):
    meta = dict(s.split("=", 1) for s in (directory/"survey.properties").read_text().splitlines())
    require(int(meta["format"]) == version and int(meta["side_m"]) == 176, "Unexpected survey")
    x0, z0 = int(meta["x"])-88, int(meta["z"])-88
    rock, drift, ice, ground, gross = {}, {}, {}, {}, {}
    standing = 0
    with (directory/"columns.csv").open(encoding="utf-8") as f:
        for i, row in enumerate(csv.DictReader(f)):
            p = int(row["x"]), int(row["z"])
            require(p == (x0+i % 176, z0+i // 176), "Missing or reordered column")
            rock[p], gross[p] = int(row["rock_y"]), int(row["ice_m"])
            drift[p] = tuple(row[k] for k in ("rock", "deposit", "deposit_m", "water_kind", "water_depth_m",
                                               "situation", "local_drainage"))
            if row["water_kind"] == "STANDING":
                standing += int(row["water_depth_m"])
    require(len(rock) == 176**2, "Missing survey rows")
    # Use actual occupied elevations, excluding air and water in basal openings.
    with (directory/"strata.csv").open(encoding="utf-8") as f:
        reader = csv.reader(f)
        require(next(reader) == ["x", "z", "from_y", "to_y", "material"], "Wrong strata header")
        for x, z, lo, hi, key in reader:
            p = int(x), int(z)
            if key in ICE:
                if p in ice:
                    require(ice[p][1]+1 == int(lo), "Non-contiguous ice")
                ice[p] = (ice[p][0] if p in ice else int(lo), int(hi))
            elif not key.startswith("snow"):
                ground.setdefault(p, []).append((int(lo), int(hi), key))
    require(ice.keys() == {p for p, h in gross.items() if h}, "Missing ice")
    net = sum(hi-lo+1 for lo, hi in ice.values())
    return meta, rock, drift, ice, ground, gross, (net, sum(gross.values())-net, standing)


def adjacent(x, z):
    return (x+1, z), (x-1, z), (x, z+1), (x, z-1)


def connected(p, q, ice):
    if p not in ice or q not in ice:
        return False
    a, b = ice[p], ice[q]
    return max(a[0], b[0]) <= min(a[1], b[1])


def isolated(rock, ice):
    # Never classify a cut boundary as an exposed face.
    return {p for p in ice if all(q in rock and not connected(p, q, ice) for q in adjacent(*p))}


def measure(old, new, site):
    a, r, d, before, lower, h, (v, cavity, water) = read(old/site, 10)
    b, rock, drift, after, ground, gross, (w, void, lake) = read(new/site, 11)
    require(all(a[k] == b[k] for k in INPUTS), "Different inputs")
    require(r == rock and d == drift and lower == ground, "Rock, sediment, water or cavity changed")
    require((cavity, water) == (void, lake), "Opening or water volume changed")
    require(all(before.get(p) == layer and h[p] == gross[p] for p, layer in after.items()), "Moved or added ice")
    removed = before.keys()-after.keys()
    detached, remaining = isolated(r, before), isolated(r, after)
    interior = {p for p in removed if all(q in r for q in adjacent(*p))}
    edges = {(p, q) for p in before for q in adjacent(*p) if p < q and connected(p, q, before)}
    cross = sum((p[0]//16, p[1]//16) != (q[0]//16, q[1]//16) for p, q in edges)
    require(all(connected(p, q, after) for p, q in edges), "Severed an existing ice connection")
    eligible = {p for p in detached if h[p] <= 4 and d[p][5].removeprefix("geolab:alpine/") in GLACIERS
                and d[p][3] == "NONE" and before[p][1]+4 <= 3996}
    drop = {p: max(r[p]-r[q] for q in adjacent(*p)) for p in eligible}
    sensitivity = [sum(n >= k for n in drop.values()) for k in range(1, 5)]
    require(interior == {p for p in drop if drop[p] >= 2}, "Unexpected interior erosion")
    require(remaining == detached-interior, "A new ice island appeared")
    require(v-w == sum(h[p] for p in removed), "Lost volume outside detached columns")
    row = [site, a["seed"], a["x"], a["z"], len(detached), len(remaining), len(interior), len(removed-interior),
           v, w, v-w, cavity, water, len(edges), cross, *sensitivity]
    print("V6_MARGINS_OK", *row, flush=True)
    return row, (r, before, after, removed, lower)


def draw(pairs, path):
    from plot_v6_ice import PAPER, INK, DIM, OLD, NEW, RULE, CJK, tr
    from matplotlib import pyplot as plt
    from matplotlib.colors import ListedColormap
    from matplotlib.patches import Rectangle
    from matplotlib.ticker import MaxNLocator

    if CJK:
        plt.rcParams["font.family"] = CJK
    plt.rcParams.update({"text.color": INK, "axes.labelcolor": DIM, "xtick.color": DIM, "ytick.color": DIM,
                         "axes.unicode_minus": False})
    fig = plt.figure(figsize=(13, 10), facecolor=PAPER)
    fig.text(.068, .949, "GEOLAB    /    TERRAIN 10   →   11                                  1 m   ·   X / Z / Y",
             fontsize=11, color=NEW, weight="bold")
    fig.text(.066, .895, tr("陡坡上，哪些薄冰能留住？", "Which ice survives on a steep bed?"), size=25, weight="bold")
    for pos, colour, name in ((.067, NEW, tr("两版都有冰", "Ice in both versions")),
                              (.34, OLD, tr("仅格式 10 有冰", "Ice only in terrain 10")),
                              (.62, "#cec5b6", tr("岩床与冰碛", "Bed and till"))):
        fig.add_artist(Rectangle((pos, .844), .018, .017, transform=fig.transFigure, color=colour))
        fig.text(pos+.026, .844, name, size=12)
    for left, case, x0, z0, cut, title in (
            (.068, "firn", 267, -864, -853, tr("粒雪坡", "Firn slope")+"   /   50002"),
            (.557, "portal", 499, -706, -696, tr("冰舌边缘", "Tongue margin")+"   /   51338")):
        rock, before, after, removed, substrate = pairs[case]
        x1, z1 = x0+37, z0+19
        ax = fig.add_axes([left, .551, .39, .213])
        xs = range(x0, x1+1)
        grid = [[2 if (i, j) in removed else int((i, j) in after) for i in xs] for j in range(z0, z1+1)]
        ax.imshow(grid, extent=(x0-.5, x1+.5, z1+.5, z0-.5), interpolation="nearest",
                  cmap=ListedColormap(["#e7e0d4", NEW, OLD]), vmin=0, vmax=2)
        ax.axhline(cut, color=INK, ls="--", lw=1.6)
        ax.set_title(title, loc="left", pad=12, size=15, weight="bold", color=INK)
        ax.set_ylabel("Z")
        ax.set_xlabel("X")
        ax.yaxis.set_major_locator(MaxNLocator(5, integer=True))
        cross = fig.add_axes([left, .153, .39, .255], facecolor="#f4f1ea")
        low = min(rock[i, cut] for i in xs)-4
        high = max(max(rock[i, cut], before.get((i, cut), (0, 0))[1]) for i in xs)+5
        for i in xs:
            p = i, cut
            for start, end, key in substrate[p]:
                if end < low or key in ("water", "falling", "air"):
                    continue
                start = max(low, start)
                cross.add_patch(Rectangle((i-.5, start-.5), 1, end-start+1, color="#cec5b6", lw=0))
            if p in before:
                bottom, top = before[p]
                y = bottom-1
                cross.add_patch(Rectangle((i-.5, y+.5), 1, top-y, color=OLD if p in removed else NEW, lw=0))
        cross.set_xlim(x0-.5, x1+.5)
        cross.set_ylim(low, high)
        cross.set_xlabel("X")
        cross.set_ylabel(tr("世界 Y", "World Y"))
        cross.set_title(tr("虚线剖面", "Dashed transect")+f"   /   Z = {cut}", loc="left", size=13, pad=10, color=INK)
        for axis in (ax, cross):
            axis.tick_params(length=3, labelsize=10)
            for spine in axis.spines.values():
                spine.set_color(RULE)
    fig.text(.067, .058, tr("颜色按逐米材质判定。平面图上相邻的冰柱若高度错开，可能没有共用的冰面。",
                            "Colours follow occupied metres. Neighbours in plan may share no ice face in 3D."), size=11)
    fig.text(.067, .031, tr("剖面纵横比例不同。只标出净冰，未绘季节积雪。两版为独立生成结果。",
                            "Sections use different axis scales. Seasonal snow is omitted. Each version was generated independently."),
             size=10, color=DIM)
    fig.savefig(path, dpi=150)
    plt.close(fig)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ("old", "new", "out"):
        parser.add_argument(arg, type=Path)
    parser.add_argument("--plot", action="store_true")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    pairs, results = {}, []
    for site in CASES:
        row, pair = measure(args.old, args.new, site)
        results.append(row)
        if args.plot and site in ("firn", "portal"):
            pairs[site] = pair
    with (args.out/"margins.csv").open("w", newline="", encoding="utf-8") as output:
        writer = csv.writer(output, lineterminator="\n")
        writer.writerow(HEADER)
        writer.writerows(results)
    print("V6_MARGINS_TOTAL", dict(zip(HEADER[4:], map(sum, zip(*(r[4:] for r in results))))))
    if args.plot:
        draw(pairs, args.out/"margins.png")


if __name__ == "__main__":
    main()
