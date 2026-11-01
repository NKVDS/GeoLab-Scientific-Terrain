"""Plot the actual v34 test heightfield export (optional numpy/matplotlib tool).

This is numerical terrain evidence, not a Minecraft render. Run the Java test
with a TSV output argument first; the plot never fabricates or smooths heights.
"""
import argparse
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("heightfield", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    field = np.genfromtxt(args.heightfield, delimiter="\t", names=True)
    width, depth = int(field["x_m"].max()) + 1, int(field["z_m"].max()) + 1
    if len(field) != width * depth:
        parser.error("Expected a complete one-metre lattice")
    x, z = np.meshgrid(np.arange(width), np.arange(depth))
    if not (np.array_equal(field["x_m"], x.ravel()) and np.array_equal(field["z_m"], z.ravel())):
        parser.error("Expected ordered, unique one-metre coordinates")
    candidate = field["lithology_surface_m"].reshape(depth, width)
    shallow = field["uniform1_surface_m"].reshape(depth, width)
    deep = field["uniform4_surface_m"].reshape(depth, width)
    rock_delta = (field["lithology_bedrock_m"] - field["uniform4_bedrock_m"]).reshape(depth, width)
    witness_z, witness_x = np.unravel_index(np.argmax(np.abs(rock_delta)), rock_delta.shape)
    fig = plt.figure(figsize=(12, 7), constrained_layout=True)
    grid = fig.add_gridspec(2, 3, height_ratios=[1, .65])
    maps = [(candidate, "Candidate final surface", "terrain"),
            (candidate - deep, "Change vs 4 m control", "RdBu_r"),
            (candidate - shallow, "Change vs 1 m control", "RdBu_r")]
    limit = max(np.max(np.abs(candidate - deep)), np.max(np.abs(candidate - shallow)))
    for i, (values, title, palette) in enumerate(maps):
        ax = fig.add_subplot(grid[0, i])
        scale = {} if i == 0 else {"vmin": -limit, "vmax": limit}
        im = ax.imshow(values, origin="lower", extent=(-.5, width-.5, -.5, depth-.5),
                       interpolation="nearest", cmap=palette, **scale)
        ax.axhline(witness_z, color="#171717", lw=.8, ls="--")
        ax.set(title=title, xlabel="x (m)", ylabel="z (m)")
        fig.colorbar(im, ax=ax, shrink=.75, label="elevation (m)" if i == 0 else "surface difference (m)")
    ax = fig.add_subplot(grid[1, :])
    for values, label, color in [(deep, "uniform 4 m / v26 physical control", "#737373"),
                                  (shallow, "uniform 1 m control", "#1b9e77"),
                                  (candidate, "granite 1 m / sandstone 4 m candidate", "#d95f02")]:
        ax.plot(np.arange(width), values[witness_z], label=label, color=color, lw=1.4)
    ax.axvline(witness_x, color="#171717", lw=.8, ls="--")
    ax.set(xlabel="x (m)", ylabel="surface elevation (m)",
           title=f"Actual continuous-field section at z={witness_z} m; maximum bedrock-difference witness x={witness_x} m")
    ax.legend(fontsize=8)
    ax.grid(alpha=.2)
    fig.suptitle("V5 v34 | seed 73 | 256 m finite domain | fixed four-stage physical history\n"
                 "Uncalibrated inherited source inventory; numerical evidence, no native-world acceptance", fontsize=12)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(args.output, dpi=160)
    plt.close(fig)
    print(args.output)


if __name__ == "__main__":
    main()
