"""Compare measured and generated summit relief on identical 2 m grids."""
from pathlib import Path
from zipfile import ZipFile
import argparse
import json
import csv

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np


def measured_summit(name, tiles):
    data = []
    for tile in tiles:
        with ZipFile(Path("build") / f"swissalti3d_2024_{tile}_2_2056_5728.xyz.zip") as archive:
            with archive.open(archive.namelist()[0]) as src:
                data.append(np.loadtxt(src, skiprows=1))
    points = np.concatenate(data)
    x, y, elev = points.T
    cx, cy, top = points[np.argmax(elev)]
    grid = np.full((201,201), np.nan)
    ok = (np.abs(x-cx)<=200) & (np.abs(y-cy)<=200) & (elev>0)
    grid[((cy-y[ok])/2+100).astype(int), ((x[ok]-cx)/2+100).astype(int)] = elev[ok]
    if ok.sum() != grid.size or not np.isfinite(grid).all():
        raise ValueError(f"{name}: incomplete 2 m summit grid")
    print(f"{name} centre LV95 {cx:.0f} {cy:.0f}, terrain height {top:.2f}, coverage {ok.sum()}/{grid.size}")
    return grid


def radial_drop(grid, radius_metres, spacing=2):
    # Interpolate on the same circle for every summit, using azimuth clockwise from north.
    angle = np.deg2rad(np.arange(0, 360, 5))
    centre = (grid.shape[0] - 1) // 2
    col = centre + radius_metres * np.sin(angle) / spacing
    row = centre - radius_metres * np.cos(angle) / spacing
    x, y = np.floor(col).astype(int), np.floor(row).astype(int)
    fx, fy = col - x, row - y
    ring = ((1-fy) * ((1-fx)*grid[y,x] + fx*grid[y,x+1])
            + fy * ((1-fx)*grid[y+1,x] + fx*grid[y+1,x+1]))
    return grid[centre,centre] - ring


def crown_metrics(grid, spacing, depth):
    """Moments of the connected summit cap above top minus depth, on cell centres."""
    centre = (grid.shape[0] - 1) // 2
    allowed = grid >= grid[centre, centre] - depth
    visited = np.zeros_like(allowed)
    visited[centre, centre] = True
    stack = [(centre, centre)]
    while stack:
        row, col = stack.pop()
        for r, c in ((row-1, col), (row+1, col), (row, col-1), (row, col+1)):
            if 0 <= r < grid.shape[0] and 0 <= c < grid.shape[1] and allowed[r, c] and not visited[r, c]:
                visited[r, c] = True
                stack.append((r, c))
    points = np.argwhere(visited) * spacing
    eigenvalues = np.linalg.eigvalsh(np.cov(points, rowvar=False, bias=True)) if len(points) > 2 else [0, 0]
    elongation = np.sqrt(eigenvalues[1] / eigenvalues[0]) if eigenvalues[0] > 0 else np.nan
    censored = bool(visited[0].any() or visited[-1].any() or visited[:, 0].any() or visited[:, -1].any())
    return {"area_m2": len(points) * spacing**2, "elongation": float(elongation), "censored": censored}


def compare_populations(models, observed, output):
    records = []
    for name, grid in zip(("Matterhorn", "Dent Blanche"), observed):
        # The model census uses 4 m nodes. Compare the observations at the same spacing.
        records.append((name, "observed", grid[::2, ::2]))
    for model in models:
        with (Path("build") / f"{model}-inherited-peak-population.csv").open(newline="") as src:
            for row in csv.DictReader(src):
                name = f"{row['seed']}-{row['x']}-{row['z']}"
                path = Path("build") / f"{model}-inherited-crowns" / f"{name}.csv"
                records.append((name, model, np.loadtxt(path, delimiter=",")))
    measurements = []
    for name, model, grid in records:
        if grid.shape != (101, 101) or not np.isfinite(grid).all():
            raise ValueError(f"{model}/{name}: incomplete 4 m crown grid")
        row = {"name": name, "model": model, "height_m": grid[50, 50]}
        for radius in (25, 50, 100, 150):
            row[f"drop{radius}_m"] = float(np.median(radial_drop(grid, radius, spacing=4)))
        for depth in (16, 32, 64):
            row.update({f"{key}_{depth}": value for key, value in crown_metrics(grid, 4, depth).items()})
        measurements.append(row)
    with (Path("build") / "summit-crown-morphometry.csv").open("w", newline="", encoding="utf-8") as dst:
        writer = csv.DictWriter(dst, fieldnames=list(measurements[0]))
        writer.writeheader()
        writer.writerows(measurements)
    fig, panels = plt.subplots(1, 3, figsize=(15, 4.6), layout="constrained")
    labels = [model.rsplit("-", 1)[-1] for model in models]
    for ax, metric, title in zip(panels[:2], ("drop100_m", "elongation_32"),
                               ("Median drop at 100 m (m)", "Closed 32 m cap moment-axis ratio")):
        values = [[row[metric] for row in measurements if row["model"] == model
                   and (metric == "drop100_m" or not row["censored_32"])] for model in models]
        ax.boxplot(values, tick_labels=labels)
        for row, colour in zip(measurements[:2], ("#c04c23", "#07829b")):
            ax.axhline(row[metric], color=colour, label=row["name"])
        ax.set_title(title)
        ax.grid(axis="y", alpha=.25)
    panels[0].legend(fontsize=8)
    fractions = []
    for model in models:
        rows = [row for row in measurements if row["model"] == model]
        closed = [row for row in rows if not row["censored_32"]]
        fraction = len(closed) / len(rows)
        fractions.append(fraction)
        print(model, "n", len(rows), "mean_drop100", round(np.mean([r["drop100_m"] for r in rows]), 2),
              "closed32", len(closed), "median_elongation32", round(np.median([r["elongation_32"] for r in closed]), 2))
    panels[2].bar(labels, fractions, color="#387c67")
    panels[2].set(title="32 m cap closed within 400 x 400 m", ylim=(0, 1), ylabel="Fraction of sampled summits")
    fig.suptitle("Inherited summit population, eight seeds, up to eight separated high points per seed\n4 m comparison grid; cap depth and window are measurement settings")
    output.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(output, dpi=145)
    for row in measurements[:2]:
        print(row)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--model", default="s2-cirque-horn-family-v20")
    parser.add_argument("--surface", default="", help="Export suffix, for example evolved-fixed or without-cirques-relocated")
    parser.add_argument("--output", type=Path, default=Path("docs/v5/evidence/horn-reference-2026-11-21/summits.png"))
    parser.add_argument("--export-observed", action="store_true", help="Export the two measured 2 m grids to build/ and exit")
    parser.add_argument("--population", nargs="+", help="Compare exported inherited-crown populations by model")
    args = parser.parse_args()
    names = ("马特洪峰 · 瑞士实测", "丹布朗什峰 · 瑞士实测", "综合地形 · 种子 73", "综合地形 · 种子 74")
    grids = [measured_summit("Matterhorn", ("2616-1091", "2617-1091")),
             measured_summit("Dent Blanche", ("2613-1097", "2613-1098"))]
    if args.export_observed:
        for name, grid in zip(("matterhorn", "dent-blanche"), grids):
            np.savetxt(Path("build") / f"summit-observed-{name}.csv", grid, fmt="%.2f", delimiter=",")
        return
    if args.population:
        compare_populations(args.population, grids, args.output)
        return
    suffix = f"-{args.surface}" if args.surface else ""
    for seed in (73, 74):
        surface_path = Path(f"build/{args.model}{suffix}-peak-{seed}.csv")
        metadata_path = Path(f"{surface_path}.json")
        if metadata_path.exists():
            metadata = json.loads(metadata_path.read_text(encoding="utf-8"))
            if metadata["censored"]:
                raise ValueError(f"{surface_path}: summit search reached its boundary")
            print(f"Generated seed {seed} centre {metadata['centre_x']} {metadata['centre_z']}")
        grids.append(np.loadtxt(surface_path, delimiter=","))
    if any(grid.shape != (201,201) or not np.isfinite(grid).all() for grid in grids):
        raise ValueError("All panels require complete 201 by 201 height samples")
    plt.rcParams.update({"font.family":"Microsoft YaHei", "axes.unicode_minus":False})
    fig, panels = plt.subplots(2,4,figsize=(14,8.5),layout="constrained")
    distance = np.arange(-200,201,2)
    profiles = [np.r_[g[100,:],g[:,100]] - g[100,100] for g in grids]
    lower = 25 * np.floor(min(p.min() for p in profiles) / 25)
    upper = max(25, 25 * np.ceil(max(p.max() for p in profiles) / 25))
    for i,(name,grid) in enumerate(zip(names,grids)):
        drop = grid[100,100]-grid
        ax=panels[0,i]
        img=ax.imshow(drop,extent=(-201,201,-201,201),vmin=0,vmax=200,cmap="viridis_r")
        levels=[16,32,64,128]
        ax.contour(distance,-distance,drop,levels=levels,colors="white",linewidths=.6)
        ax.scatter([0],[0],marker="+",color="black",s=45)
        ax.set(title=name,xlabel="向东距离 (m)",aspect="equal")
        if i==0: ax.set_ylabel("向北距离 (m)")
        ax=panels[1,i]
        ax.plot(distance,-drop[100,:],label="西 → 东",color="#b53d1f")
        ax.plot(distance,-drop[::-1,100],label="南 → 北",color="#006c88")
        ax.set(xlim=(-200,200),ylim=(lower,upper),aspect="equal",xlabel="距峰顶测点 (m)")
        ax.grid(alpha=.25)
        if i==0:
            ax.set_ylabel("相对峰顶高度 (m)")
            ax.legend(fontsize=8,loc="lower left")
        print(name,"100m N/E/S/W drops",np.round(drop[[50,100,150,100],[100,150,100,50]],2))
        print(name,"25/50/100/150m ring medians",
              [round(float(np.median(radial_drop(grid, r))), 1) for r in (25,50,100,150)])
    fig.colorbar(img,ax=panels[0,:],label="低于峰顶测点的高度 (m)",shrink=.8)
    fig.suptitle(f"同尺度峰顶对照  |  400 × 400 m，剖面无垂直夸张\n{args.model} {args.surface}")
    args.output.parent.mkdir(parents=True,exist_ok=True)
    fig.savefig(args.output,dpi=145)


if __name__ == "__main__":
    main()
