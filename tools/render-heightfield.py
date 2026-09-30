"""Plot the seeded algorithm export. This is NOT a client screenshot."""
import argparse
from pathlib import Path
import numpy as np
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource

p = argparse.ArgumentParser()
p.add_argument("csv", type=Path)
p.add_argument("output", type=Path)
p.add_argument("--stride", type=int, default=2, help="3-D mesh sampling stride (1 preserves all exported samples)")
args = p.parse_args()
if args.stride < 1:
    p.error("stride must be positive")
data = np.genfromtxt(args.csv, delimiter=",", names=True)
xs, zs = np.unique(data["x"]), np.unique(data["z"])
h = data["height"].reshape(len(zs), len(xs))
w = data["water"].reshape(h.shape)
visible = np.where(np.isfinite(w) & (w > h), w, h)
light = LightSource(azdeg=315, altdeg=40)
rgb = light.shade(h, cmap=plt.get_cmap("gist_earth"), vert_exag=1, dx=xs[1]-xs[0], dy=zs[1]-zs[0])
rgb[np.isfinite(w) & (w > h)] = [0.06, 0.23, 0.40, 1]
fig = plt.figure(figsize=(16, 8), layout="constrained")
ax = fig.add_subplot(121)
ax.imshow(rgb, origin="lower", extent=[xs[0], xs[-1], zs[0], zs[-1]])
ax.contour(xs, zs, h, levels=np.arange(50, 300, 25), colors="black", linewidths=0.3, alpha=0.4)
ax.set(xlabel="X (blocks)", ylabel="Z (blocks)", title="Seeded heightfield + water (not a game screenshot)")
ax = fig.add_subplot(122, projection="3d")
s = args.stride
x, z = np.meshgrid(xs[::s], zs[::s])
ax.plot_surface(x, z, visible[::s, ::s], facecolors=rgb[::s, ::s], rstride=1, cstride=1, shade=False, linewidth=0, antialiased=False)
ax.set_box_aspect((xs[-1] - xs[0], zs[-1] - zs[0], h.max() - h.min()))
ax.view_init(elev=38, azim=-52)
ax.set(xlabel="X", ylabel="Z", zlabel="Y", title="Geometric overview (equal block scale)")
args.output.parent.mkdir(parents=True, exist_ok=True)
fig.savefig(args.output, dpi=140)
plt.close(fig)
print(f"HEIGHTFIELD_PLOT_OK range={h.min():.2f}..{h.max():.2f} water_pixels={np.isfinite(w).sum()} output={args.output}")
