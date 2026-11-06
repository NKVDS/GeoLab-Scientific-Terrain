"""Plot the actual CSV from verify_s2_model.py --only S2SeededDrySlabTest --export.
Requires numpy/matplotlib. Numerical terrain preview, not a Minecraft screenshot.
"""
import argparse
import numpy as np
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('csv')
parser.add_argument('output')
parser.add_argument('--seed', type=int, default=73)
parser.add_argument('--before-label', default='Before: v7 ground')
parser.add_argument('--after-label', default='After: v9 dry slab + deposit')
args = parser.parse_args()
a = np.genfromtxt(args.csv, delimiter=',', names=True)
x = np.unique(a['x']); z = np.unique(a['z'])
assert len(a) == len(x) * len(z)
assert np.all(a['x'] == np.tile(x, len(z))) and np.all(a['z'] == np.repeat(z, len(x)))
shape = (len(z), len(x))
before = (a['old_rock'] + a['old_cover']).reshape(shape)
after = (a['new_rock'] + a['new_cover']).reshape(shape)
delta = (a['new_top'] - a['old_top']).reshape(shape)
extent = (x[0]-.5, x[-1]+.5, z[0]-.5, z[-1]+.5)
fig, axes = plt.subplots(2, 2, figsize=(12, 9), layout='constrained')
light = LightSource(315, 45)
lo = min(before.min(), after.min()); hi = max(before.max(), after.max())
for axis, height, title in zip(axes[0], (before, after), (args.before_label, args.after_label)):
    rgb = light.shade(height, cmap=plt.get_cmap('gist_earth'), vert_exag=1, dx=1, dy=1, vmin=lo, vmax=hi)
    axis.imshow(rgb, extent=extent, origin='lower')
    axis.set(title=title, xlabel='World X (m)', ylabel='World Z (m)')
limit = max(1, np.abs(delta).max())
im = axes[1, 0].imshow(delta, extent=extent, origin='lower', cmap='RdBu', vmin=-limit, vmax=limit)
axes[1, 0].set(title='Rounded ground-column change (blocks)', xlabel='World X (m)', ylabel='World Z (m)')
fig.colorbar(im, ax=axes[1, 0], label='Blue: higher ground / Red: lower ground')
row = int(np.argmax(np.max(np.abs(delta), axis=1)))
axes[1, 1].plot(x, before[row], label='Before', color='#666666', linewidth=1.5)
axes[1, 1].plot(x, after[row], label='After', color='#1453a1', linewidth=1.5)
axes[1, 1].set(title=f'Actual ground profile at Z={z[row]:g} m', xlabel='World X (m)', ylabel='Elevation (m)')
axes[1, 1].legend(); axes[1, 1].grid(alpha=.25)
fig.suptitle(f'Seed {args.seed} | same 64 x 64 m slope | numerical surface preview, not Minecraft\n'
             'A selected steep-slope witness; old/new heights use the same colour scale; snow excluded')
fig.savefig(args.output, dpi=150)
