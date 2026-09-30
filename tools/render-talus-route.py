"""Single-owner fixed regression scene. This is not a Minecraft screenshot."""
import argparse
import numpy as np
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt

p = argparse.ArgumentParser()
p.add_argument("prefix")
a = p.parse_args()
d = np.genfromtxt(a.prefix + ".csv", delimiter=",", names=True)
r = np.genfromtxt(a.prefix + "-routes.csv", delimiter=",", names=True)
x, z = np.unique(d["x"]), np.unique(d["z"])
shape = len(z), len(x)
fig, axes = plt.subplots(1, 2, figsize=(12, 7), layout="constrained")
ax = axes[0]
ax.contourf(x, z, d["final_height"].reshape(shape), levels=24, cmap="gist_earth")
ax.contour(x, z, d["other_deposit"].reshape(shape), levels=[.001], colors="red", linewidths=1.4)
ax.contour(x, z, d["talus"].reshape(shape), levels=[.001], colors="cyan", linewidths=.8, linestyles="dashed")
visible = np.floor(d["final_height"]) - np.floor(d["final_height"] - d["talus"])
ax.contour(x, z, (visible >= 1).astype(float).reshape(shape), levels=[.5], colors="cyan", linewidths=1.5)
ax.set(title="Actual composed terrain / transport corridors", xlabel="X", ylabel="Z", aspect="equal")
for i in np.unique(r["feeder"]):
    q = r[r["feeder"] == i]
    ax.plot(q["x"], q["z"], label=f"Feeder {int(i)}")
    ax.scatter(q["x"][0], q["z"][0], s=18)
    distance = np.r_[0, np.cumsum(np.hypot(np.diff(q["x"]), np.diff(q["z"])))]
    axes[1].plot(distance, q["height"], label=f"Feeder {int(i)}")
ax.legend()
axes[1].set(title="Every route uses measured host heights", xlabel="Route distance (blocks)", ylabel="Host elevation")
axes[1].legend()
fig.suptitle("Seed 19870423 / owner (-3,-2)\nRed: protected deposits. Cyan solid: >=1 added block; dashed: numerical support.\nSource diagnostic, not an in-game view.")
fig.savefig(a.prefix + ".png", dpi=150)
print(a.prefix + ".png")
