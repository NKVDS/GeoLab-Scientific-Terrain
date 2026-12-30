# SPDX-License-Identifier: AGPL-3.0-only
"""Compare checked format 8 and 9 ice exports (Python 3.10+, Matplotlib, NumPy)."""
import argparse
import csv
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
from matplotlib import font_manager, pyplot as plt
from matplotlib.colors import LinearSegmentedColormap, Normalize
from matplotlib.ticker import MaxNLocator
import numpy as np

from verify_v6_ice import verify

PAPER, INK, DIM, RULE = "#faf9f4", "#16343a", "#486268", "#c2ceca"
OLD, NEW = "#b4562d", "#027585"
CJK = next((font.name for font in font_manager.fontManager.ttflist
            if font.name in ("Noto Sans CJK JP", "Noto Sans CJK SC", "Microsoft YaHei", "PingFang SC")), None)


def tr(zh, en):
    return zh if CJK else en


def read(folder):
    verify(folder)
    info = dict(s.split("=", 1) for s in (folder / "ice.properties").read_text().splitlines())
    data = {}
    with (folder / "ice.csv").open(encoding="utf-8") as f:
        for r in csv.DictReader(f):
            data[int(r["x"]), int(r["z"])] = int(r["ice_m"]), int(r["rock_y"])
    return info, data


def plot(first, second, output):
    (a, old), (b, new) = read(first), read(second)
    if (a["format"], b["format"]) != ("8", "9"):
        raise ValueError("Supply the format 8 survey first and format 9 second")
    for key in ("seed", "x", "z", "thermal", "latitude", "moisture", "season", "skeleton"):
        if a[key] != b[key]:
            raise ValueError(f"Different survey inputs for {key}")
    overlap = old.keys() & new.keys()
    if any(old[p][1] != new[p][1] for p in overlap):
        raise ValueError("Bedrock changed under the shared footprint")
    xs, zs = zip(*(old.keys() | new.keys()))
    xmin, xmax, zmin, zmax = min(xs), max(xs), min(zs), max(zs)
    dx, dz = xmax-xmin+1, zmax-zmin+1
    if dx * dz > 10_000_000:
        raise ValueError("Footprint too elongated for this raster")
    across_x = dx <= dz
    origin = int(a["x"]), int(a["z"])
    fixed = origin[1] if across_x else origin[0]
    line = [p for p in old.keys() | new.keys() if p[1 if across_x else 0] == fixed]
    along = [p[0 if across_x else 1] for p in line]
    abscissa = np.arange(min(along), max(along)+1)
    transect = [(u, fixed) if across_x else (fixed, u) for u in abscissa]
    peak = max(int(a["max_m"]), int(b["max_m"]))
    lo, hi = min(xs), max(xs)
    if not across_x:
        lo, hi = min(zs), max(zs)
    pad = max((max(along)-min(along)) / 10, 5)
    lo, hi = max(lo, min(along)-pad), min(hi, max(along)+pad)
    family = [CJK, "DejaVu Sans"] if CJK else ["DejaVu Sans"]
    plt.rcParams.update({"font.family": family, "text.color": INK, "axes.labelcolor": INK,
                         "xtick.color": DIM, "ytick.color": DIM, "axes.edgecolor": RULE, "axes.unicode_minus": False,
                         "font.size": 11, "axes.spines.top": False, "axes.spines.right": False})
    fig = plt.figure(figsize=(16, 10), dpi=120, facecolor=PAPER)
    fig.text(.04, .95, "GEOLAB    /    ALPINE      •      " + tr("同一岩床上的谷冰川", "Ice over a common bed"),
             fontsize=12, color=DIM, weight="bold")
    fig.text(.04, .885, tr("从谷心到边缘，冰层如何变薄", "Ice thickness from centre to margin"), fontsize=25, weight="bold")
    fig.text(.96, .948, f"SEED   {a['seed']}      /      X {a['x']}     Z {a['z']}", ha="right", fontsize=13, weight="bold")
    fig.text(.96, .89, f"{a['thermal']}   {a['latitude']}°   {a['moisture']}   {a['season']}      /      {a['skeleton']}",
             ha="right", fontsize=11, color=DIM)
    palette = LinearSegmentedColormap.from_list("depth", ["#bce6dc", "#61bdbf", "#0c8296", "#174969", "#122742"])
    norm = Normalize(0, peak)
    y0, y1 = .193, .733
    x0 = .548
    ax = fig.add_axes([x0, .544, .404, .218], facecolor=PAPER)
    hist = fig.add_axes([x0, .193, .404, .183], facecolor=PAPER)
    for i, (info, grid, color) in enumerate([(a, old, OLD), (b, new, NEW)]):
        left = .04 + i*.235
        title = tr("格式 ", "Format ") + info["format"]
        fig.text(left, .812, title, color=color, weight="bold", fontsize=17)
        fig.text(left, .770, f"{int(info['area_m2']):,} m²    /    {int(info['volume_m3']):,} m³", fontsize=12)
        drawn = fig.add_axes([left, y0, .208, y1-y0], facecolor="#eef0e9")
        raster = np.full((dz, dx), np.nan, dtype=np.float32)
        for (x, z), (thick, _) in grid.items():
            raster[z-zmin, x-xmin] = thick
        im = drawn.imshow(raster, norm=norm, cmap=palette, interpolation="nearest", origin="upper",
                          extent=[xmin-.5, xmax+.5, zmax+.5, zmin-.5])
        if across_x:
            drawn.plot([lo, hi], [fixed, fixed], color="#e86323", lw=1.8)
        else:
            drawn.plot([fixed, fixed], [lo, hi], color="#e86323", lw=1.8)
        drawn.set_xticks([])
        drawn.set_yticks([])
        for spine in drawn.spines.values():
            spine.set_visible(False)
        series = np.array([grid.get(p, (0, 0))[0] for p in transect])
        ax.step(abscissa, series, where="mid", color=color, lw=2, label=title)
        values = np.array([pair[0] for pair in grid.values()])
        fraction = 100 * (len(values)-np.cumsum(np.bincount(values, minlength=peak+1))[:-1]) / len(values)
        hist.plot(np.arange(1, peak+1), fraction, lw=2.3, color=color)
        fig.text(left, .143, tr("均厚 ", "Mean ") + f"{float(info['mean_m']):.2f} m    /    "
                 + tr("最厚 ", "Peak ") + f"{info['max_m']} m", color=color, fontsize=12, weight="bold")
    fig.text(x0, .815, tr("橙线上的净冰厚", "Thickness along orange line") +
             f"      {'Z' if across_x else 'X'} = {fixed} m", fontsize=15, weight="bold")
    fig.text(x0, .432, tr("达到各厚度的冰体面积比例", "Area at or above each thickness"), fontsize=15, weight="bold")
    ax.set_ylim(0, peak * 1.13)
    ax.set_xlabel(("X" if across_x else "Z") + "  (m)", loc="right")
    ax.set_ylabel("m", rotation=0, labelpad=10)
    ax.set_xlim(min(along)-.5, max(along)+.5)
    ax.legend(frameon=False, loc="best", ncol=2, fontsize=10)
    hist.set(xlim=(1, peak + .1), ylim=(0, 103))
    hist.set_xlabel(tr("净冰厚", "Ice thickness") + "  (m)", loc="right")
    hist.set_ylabel("%", rotation=0, labelpad=10)
    for panel in (ax, hist):
        panel.grid(axis="y", color=RULE, lw=.7)
        panel.set_axisbelow(True)
        panel.xaxis.set_major_locator(MaxNLocator(6, integer=True))
        panel.ticklabel_format(axis="x", style="plain", useOffset=False)
    scale = fig.add_axes([.041, .093, .24, .014])
    fig.colorbar(im, cax=scale, orientation="horizontal", ticks=[0, peak//2, peak])
    fig.text(.31, .09, tr("冰厚", "Ice") + "  (m)     N ↑", fontsize=11, color=DIM)
    fig.text(.04, .026, f"{dx} × {dz} m   /   " + tr("同一范围与色标。仅计连通冰格，排除冰下空腔、积雪与表碛。",
             "Matched extent and colours. Connected ice only. Voids, snow and surface debris excluded."), fontsize=10, color=DIM)
    fig.text(.96, .026, "V6    /    " + tr("逐米模型投影", "Metre-grid projection"), ha="right", fontsize=10, color=DIM)
    with output.open("xb") as f:
        fig.savefig(f, format="png")
    plt.close(fig)
    print("V6_ICE_PLOT_OK", output, len(overlap), "common bedrock columns",
          f"{(int(b['volume_m3'])/int(a['volume_m3'])-1)*100:.2f}% volume")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("baseline", type=Path)
    parser.add_argument("current", type=Path)
    parser.add_argument("output_png", type=Path)
    args = parser.parse_args()
    plot(args.baseline, args.current, args.output_png)
