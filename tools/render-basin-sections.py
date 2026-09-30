"""Read exported production sections. Not a client screenshot or scientific calibration."""
import argparse
from pathlib import Path
import numpy as np
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

parser = argparse.ArgumentParser()
parser.add_argument("csv", type=Path)
parser.add_argument("output", type=Path)
args = parser.parse_args()
data = np.genfromtxt(args.csv, delimiter=",", names=True, dtype=None, encoding="utf-8")
fig, axes = plt.subplots(3, 1, figsize=(12, 12), layout="constrained")
for ax, kind in zip(axes, ["BROAD", "FLOW_ELONGATED", "ASYMMETRIC"]):
    part = data[data["kind"] == kind]
    if not len(part):
        raise ValueError("Missing shape: " + kind)
    x = part["along"]
    ax.plot(x, part["before"], color="gray", linestyle="--", label="Before broad erosion")
    ax.plot(x, part["rock"], color="#4d4033", label="Final rock substrate")
    ax.plot(x, part["surface"], color="#bd7c32", label="Final solid surface")
    wet = np.isfinite(part["water"]) & (part["water"] > part["surface"])
    ax.fill_between(x, part["surface"], part["water"], where=wet, color="#6bb6da", alpha=.5, label="Solved standing water")
    ax.plot(x, part["reference"], color="#216d37", linestyle=":", label="Inherited downstream reference")
    ax.set(title=kind + " — sampled production longitudinal section", xlabel="Along inherited flow (blocks)", ylabel="Y (blocks)")
    ax.legend(loc="upper right", fontsize=8)
    ax.grid(alpha=.15)
fig.suptitle("Static basin geometry — not a Minecraft screenshot; coefficients uncalibrated")
args.output.parent.mkdir(parents=True, exist_ok=True)
fig.savefig(args.output, dpi=130)
print("BASIN_SECTIONS_RENDERED", args.output)
