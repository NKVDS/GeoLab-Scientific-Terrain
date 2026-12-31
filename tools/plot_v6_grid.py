# SPDX-License-Identifier: AGPL-3.0-only
"""Make the fixed-seed glacier selection comparison. Python 3.10+, NumPy and Matplotlib."""
import argparse
import csv
from pathlib import Path

from plot_v6_ice import PAPER, INK, DIM, RULE, OLD, NEW, CJK, tr
from assess_v6_ice import envelope
from compare_v6_ice import EXPONENT, REFERENCE
from verify_v6_ice import require
import numpy as np
from matplotlib import pyplot as plt
from matplotlib.colors import LinearSegmentedColormap


def frame(ax):
    ax.set_facecolor("#f2f2eb")
    ax.set_axisbelow(True)
    ax.tick_params(labelsize=10, length=3, color=RULE)
    for spine in ax.spines.values():
        spine.set_color(RULE)


def plot(site, table, output):
    if CJK:
        plt.rcParams["font.family"] = CJK
    plt.rcParams.update({"text.color": INK, "xtick.color": DIM, "ytick.color": DIM, "axes.labelcolor": DIM,
                         "axes.unicode_minus": False})
    with table.open(encoding="utf-8") as f:
        data = list(csv.DictReader(f))
    one = [r for r in data if r["seed"] == "50001"]
    require(len(one) == 12 and all(r["format"] == "11" for r in data), "Expected the terrain 11 reference grids")
    large = max(one, key=lambda r: int(r["area_m2"]))
    chosen = next(r for r in one if r["peak_choice"] == "1")
    require((chosen["body"], large["body"]) == ("9", "11"), "Wrong control bodies")
    with (site/"grid.csv").open(encoding="utf-8") as f:
        points = list(csv.DictReader(f))
    fig = plt.figure(figsize=(13.6, 8.45), facecolor=PAPER)
    fig.text(.064, .938, "GEOLAB     /     TERRAIN 11      +      ICE GRID", color=NEW, weight="bold", size=11)
    fig.text(.064, .862, tr("最厚的测点没有落在最大的冰体上", "The thickest probe missed the largest body"),
             size=25, weight="bold")
    fig.text(.065, .811, tr("种子 50001 的两个冰体最大厚度均为 34 m。间隔 128 m 的格网只在较小的冰体上测到了这个厚度。",
                            "Both bodies reach 34 m. On seed 50001, only the smaller one reaches that value at a grid point."),
             size=12, color=DIM)
    ax = fig.add_axes([.069, .229, .365, .49])
    frame(ax)
    ax.set_title(tr("01   /   同一格网，两片冰", "01   /   Two bodies on one grid"), loc="left", pad=14,
                 color=INK, weight="bold", size=14)
    for r, colour, pale in ((large, NEW, "#b0deda"), (chosen, OLD, "#f2caaf")):
        cells = []
        with (site/f"body-{r['body']}"/"ice.csv").open(encoding="utf-8") as f:
            for row in csv.DictReader(f):
                cells.append((int(row["x"]), int(row["z"]), int(row["ice_m"])))
        require(len(cells) == int(r["area_m2"]) and sum(c[2] for c in cells) == int(r["volume_m3"]),
                "Map and survey volumes differ")
        x, z, h = np.array(cells).T
        image = np.full((int(np.ptp(z))+1, int(np.ptp(x))+1), np.nan)
        image[z-z.min(), x-x.min()] = h
        cmap = LinearSegmentedColormap.from_list("body", [pale, colour])
        ax.imshow(image, cmap=cmap, extent=(x.min()-.5, x.max()+.5, z.max()+.5, z.min()-.5),
                  interpolation="nearest", vmin=0, vmax=34)
        selected = [p for p in points if p["body"] == r["body"]]
        for p in selected:
            xx, zz = int(p["x"]), int(p["z"])
            ax.scatter(xx, zz, s=55, color=colour, edgecolors="white", linewidth=1.5, zorder=5)
        probe = max(selected, key=lambda p: int(p["net_m"]))
        ax.annotate(probe["net_m"]+" m", (int(probe["x"]), int(probe["z"])),
                    xytext=(-70, -155) if r == chosen else (-138, 519), fontsize=12, color=colour, weight="bold",
                    ha="center", va="center", arrowprops=dict(arrowstyle="-", color=colour, lw=1.4))
    ax.set_xlim(-1030, 230)
    ax.set_ylim(1000, -260)
    ax.set_xticks([-960, -640, -320, 0])
    ax.set_yticks([-128, 128, 384, 640, 896])
    ax.set_xlabel("X   /   m")
    ax.set_ylabel("Z   /   m")
    ax.set_aspect("equal", adjustable="box")
    for i, (colour, r, title) in enumerate([(OLD, chosen, tr("最厚测点", "Peak probe")), (NEW, large, tr("最大面积", "Largest body"))]):
        fig.text(.093, .147-i*.038, "●   "+title+f"    {int(r['area_m2']):,} m²     /     "+
                 tr("均厚 ", "Mean ")+r["mean_m"]+" m", size=11, color=colour)
    right = fig.add_axes([.543, .229, .403, .49])
    frame(right)
    right.set_title(tr("02   /   按冰体面积比较均厚", "02   /   Mean thickness by area"), loc="left",
                    pad=14, color=INK, weight="bold", size=14)
    fit, lower, upper = envelope(REFERENCE)
    xmax = max(.16, max(int(r["area_m2"]) for r in data)*1.08e-6)
    area = np.linspace(lower, min(xmax, upper), 200)
    right.fill_between(area, fit[0]*area**EXPONENT, fit[2]*area**EXPONENT, color="#d5e7dd")
    right.plot(area, fit[1]*area**EXPONENT, lw=2, color=NEW)
    right.axvline(lower, color=DIM, ls=":", lw=1)
    right.grid(color=RULE, lw=.65, axis="y")
    for r in data:
        value, h = int(r["area_m2"])/1e6, float(r["mean_m"])
        picked = r["peak_choice"] == "1"
        right.scatter(value, h, s=75 if picked else 40, linewidth=.9, color=OLD if picked else INK,
                      marker="D" if picked else "o", edgecolors=PAPER, zorder=4 if picked else 3)
    right.set_xlim(-.002, xmax)
    right.set_ylim(0, 30)
    right.set_xlabel(tr("冰体面积   /   km²", "Area   /   km²"))
    right.set_ylabel(tr("平均净冰厚   /   m", "Mean net thickness   /   m"))
    right.text(.003, 27.2, tr("低于参照范围", "Below range"), color=DIM, fontsize=11)
    right.text(.074, 27.2, tr("奥地利参照曲线与输入端点范围", "Austrian fit and bounds"), color=NEW, fontsize=11)
    n = sum(bool(r["reference_m"]) for r in data)
    fig.text(.543, .147, tr("◆ 每组最厚测点所在冰体", "Peak probe in each grid"), color=OLD, size=11)
    fig.text(.543, .109, tr("● 其他命中冰体", "Other bodies"), color=INK, size=11)
    fig.text(.943, .11, tr(f"共 {len(data)} 处，{n} 处在参照面积内", f"{n} of {len(data)} in range"), ha="right", color=DIM, size=11)
    fig.text(.064, .038, tr("圆点在左图表示实际格网测点。右图按冰体去重，面积小于 0.069 km² 的冰体不外推。阴影不表示置信区间。",
                            "Left dots mark probes. Each body is counted once at right. No extrapolation below 0.069 km². Shading shows endpoint sensitivity."),
             size=10, color=DIM)
    fig.savefig(output, dpi=150)
    plt.close(fig)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("seed50001", "table", "output"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    plot(args.seed50001, args.table, args.output)
