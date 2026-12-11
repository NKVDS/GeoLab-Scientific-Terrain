"""Export small British National Grid terrain windows at the S2 process spacing."""

import argparse
from pathlib import Path

import numpy as np


WALES_DTM = "https://dmwproductionblob.blob.core.windows.net/cogs/lidar/wales_dtm_32bit_cog.tif"
SPACING = 24
# Approximate study-window centres, not interpreted cirque floors or outlet coordinates.
SITES = {
    "cwm-clyd": (263460, 359700, 480),
    "cwm-cneifion": (264720, 358320, 528),
    "cwm-idwal": (264480, 358992, 1536),
}
# Transects aligned with the observed openings for scale comparison only.
# The origin is the first displayed low-relief station, not a palaeo bed boundary.
TRANSECTS = {
    "cwm-clyd": (263472, 359712, 1, 0),
    "cwm-cneifion": (264720, 358608, 0, 1),
    "cwm-idwal": (264480, 359112, 0, 1),
}


def sample(dataset, east, north, reach):
    from rasterio.windows import Window

    centre_e = round(east / SPACING) * SPACING
    centre_n = round(north / SPACING) * SPACING
    e = np.arange(centre_e - reach, centre_e + reach + SPACING, SPACING)
    n = np.arange(centre_n + reach, centre_n - reach - SPACING, -SPACING)
    # Height at the node, not the average of a 24 m cell or an overview pixel.
    col = (e - dataset.transform.c) / dataset.transform.a - .5
    row = (n - dataset.transform.f) / dataset.transform.e - .5
    x, y = np.floor(col).astype(int), np.floor(row).astype(int)
    u, v = col - x, row - y
    if x[0] < 0 or y[0] < 0 or x[-1] + 1 >= dataset.width or y[-1] + 1 >= dataset.height:
        raise ValueError("Study window extends beyond the terrain raster")
    native = dataset.read(1, window=Window(x[0], y[0], x[-1] - x[0] + 2, y[-1] - y[0] + 2),
                          masked=True)
    x, y = x - x[0], y - y[0]

    def interpolate_columns(rows):
        return (1 - u) * native[np.ix_(rows, x)] + u * native[np.ix_(rows, x + 1)]

    grid = (1 - v[:, None]) * interpolate_columns(y) + v[:, None] * interpolate_columns(y + 1)
    if np.any(np.ma.getmaskarray(grid)) or not np.all(np.isfinite(grid)):
        raise ValueError("Missing elevations in the requested study window")
    return e, n, np.asarray(grid)


def plot_profiles(directory, sites, output):
    import matplotlib.pyplot as plt
    from matplotlib.collections import LineCollection
    from matplotlib.lines import Line2D

    fig, axes = plt.subplots(2, len(sites), figsize=(5 * len(sites), 7), layout="constrained", squeeze=False,
                             height_ratios=[2.4, 1])
    for ax, profile_ax, name in zip(*axes, sites, strict=True):
        grid = np.genfromtxt(directory / f"{name}.csv", delimiter=",", names=True)
        profiles = np.genfromtxt(directory / f"{name}-profiles.csv", delimiter=",", names=True, ndmin=1)
        e0, n0, _ = SITES[name]
        if name == "cwm-idwal":
            grid = grid[(np.abs(grid["east_m"] - e0) <= 792) & (np.abs(grid["north_m"] - n0) <= 792)]
        side = int(np.sqrt(grid.size))
        x = grid["east_m"].reshape(side, side) - e0
        y = grid["north_m"].reshape(side, side) - n0
        bed = grid["surface_m"].reshape(side, side)
        shading = ax.contourf(x, y, bed, levels=18, cmap="terrain")
        levels = np.arange(np.ceil(bed.min() / 50) * 50, bed.max(), 50)
        ax.clabel(ax.contour(x, y, bed, levels=levels, colors="#233139", linewidths=.5), fontsize=7)
        if profiles.size:
            starts = np.column_stack((profiles["toe_e"] - e0, profiles["toe_n"] - n0))
            ends = np.column_stack((profiles["mouth_e"] - e0, profiles["mouth_n"] - n0))
            ax.add_collection(LineCollection(np.stack((starts, ends), axis=1), colors="#af163a", linewidths=1.2))
            ax.scatter(starts[:, 0], starts[:, 1], color="#af163a", s=8)
        east, north, de, dn = TRANSECTS[name]
        cross = (grid["east_m"] - east) * dn - (grid["north_m"] - north) * de
        line = grid[cross == 0]
        along = (line["east_m"] - east) * de + (line["north_m"] - north) * dn
        order = np.argsort(along)
        ax.plot(line["east_m"][order] - e0, line["north_m"][order] - n0, color="#182949", linestyle="--",
                linewidth=1.3)
        profile_ax.axvspan(0, 4 * SPACING, color="#f4b35e", alpha=.3)
        profile_ax.plot(along[order], line["surface_m"][order], color="#182949")
        profile_ax.set(xlabel="Distance along survey line (m)", ylabel="Surface (m)")
        ax.set(title=name.replace("-", " ").title(), xlabel="East from study centre (m)",
               ylabel="North from study centre (m)", aspect="equal")
        fig.colorbar(shading, ax=ax, label="Surveyed surface (m)", shrink=.65)
    fig.legend(handles=[
        Line2D([], [], color="#af163a", marker=".", label="Passed short-profile probe"),
        Line2D([], [], color="#182949", linestyle="--", label="Survey line (lake surface, not bathymetry)"),
        Line2D([], [], color="#f4b35e", linewidth=5, label="96 m axial reach projected on survey line"),
    ], loc="outside lower center", frameon=False, ncols=3)
    fig.suptitle("Welsh LiDAR at 24 m | geometry only, not former ice limits")
    fig.savefig(output, dpi=160)
    plt.close(fig)


def plot_idwal_basin(directory, output):
    import matplotlib.pyplot as plt

    grid = np.genfromtxt(directory / "cwm-idwal.csv", delimiter=",", names=True)
    floor = np.genfromtxt(directory / "cwm-idwal-outflow-floor.csv", delimiter=",", names=True)
    reach = np.genfromtxt(directory / "cwm-idwal-lake-route.csv", delimiter=",", names=True)
    side = int(np.sqrt(grid.size))
    e, n, bed = (grid[k].reshape(side, side) for k in ("east_m", "north_m", "surface_m"))
    outlet_e, outlet_n = 264672, 359832
    fig, (overview, detail) = plt.subplots(1, 2, figsize=(12, 6), layout="constrained")
    for ax, bounds in ((overview, (263150, 265450, 358100, 360150)),
                       (detail, (264450, 264920, 359590, 360080))):
        shading = ax.contourf(e, n, bed, levels=np.arange(200, 1040, 40), cmap="terrain")
        ax.contour(e, n, bed, levels=np.arange(350, 1000, 25), colors="#393a34", linewidths=.4)
        ax.scatter(floor["east_m"], floor["north_m"], c="#167c94", s=6, alpha=.5, label="Upstream gentle surface")
        ax.plot(reach["east_m"], reach["north_m"], color="#f7f8f6", linewidth=3.4)
        ax.plot(reach["east_m"], reach["north_m"], color="#17265e", linewidth=1.2, label="Drainage route")
        ax.scatter(outlet_e, outlet_n, c="#fcaa25", edgecolors="#2a200e", s=60, zorder=4, label="North outflow node")
        ax.set(xlim=bounds[:2], ylim=bounds[2:], xlabel="Easting (m)", ylabel="Northing (m)", aspect="equal")
        ax.ticklabel_format(style="plain", useOffset=False)
    overview.scatter(264144, 359160, marker="x", c="#a11130", s=54, zorder=5, label="Former false outlet")
    overview.legend(loc="lower left", fontsize=8)
    overview.set_title("Basin upstream of the northern outflow")
    detail.set_title("Lake shore and downstream channel")
    fig.colorbar(shading, ax=[overview, detail], label="Surveyed surface (m)", shrink=.73)
    fig.suptitle("Cwm Idwal | 24 m samples of Welsh 1 m LiDAR (not bathymetry)")
    fig.savefig(output, dpi=160)
    plt.close(fig)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", default=WALES_DTM)
    parser.add_argument("--output", type=Path, default=Path("build/cirque-reference"))
    parser.add_argument("--site", choices=SITES, action="append")
    plot = parser.add_mutually_exclusive_group()
    plot.add_argument("--plot-profiles", type=Path, help="Plot existing terrain and Java profile CSVs; no download")
    plot.add_argument("--plot-idwal-basin", type=Path, help="Plot the existing 2D Idwal basin survey; no download")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if args.plot_profiles is not None:
        plot_profiles(args.output, list(args.site or SITES), args.plot_profiles)
        return
    if args.plot_idwal_basin is not None:
        plot_idwal_basin(args.output, args.plot_idwal_basin)
        return
    import rasterio

    with rasterio.Env(GDAL_DISABLE_READDIR_ON_OPEN="EMPTY_DIR", GDAL_HTTP_TIMEOUT="30"):
        with rasterio.open(args.source) as dataset:
            if dataset.crs is None or dataset.crs.to_epsg() != 27700:
                raise ValueError(f"Expected British National Grid, received {dataset.crs}")
            if not dataset.transform.is_rectilinear or dataset.transform.a <= 0 or dataset.transform.e >= 0:
                raise ValueError("Expected a north-up east-increasing terrain raster")
            print(f"Source pixel size: {dataset.res}; nodal sample spacing: {SPACING} m")
            for name in args.site or SITES:
                e, n, grid = sample(dataset, *SITES[name])
                path = args.output / f"{name}.csv"
                east, north = np.meshgrid(e, n)
                np.savetxt(path, np.column_stack((east.ravel(), north.ravel(), grid.ravel())),
                           delimiter=",", header="east_m,north_m,surface_m", comments="",
                           fmt=("%d", "%d", "%.3f"))
                print(f"{name}: {grid.shape[1]} x {grid.shape[0]} nodes; "
                      f"{grid.min():.1f} to {grid.max():.1f} m; {path}")


if __name__ == "__main__":
    main()
