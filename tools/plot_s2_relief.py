import argparse
import numpy as np
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource
parser=argparse.ArgumentParser(description='Plot CSV from verify_s2_model.py --export; needs numpy and matplotlib.')
parser.add_argument('csv')
parser.add_argument('output')
args=parser.parse_args()
v=np.genfromtxt(args.csv,delimiter=',',names=True)
n=257
fig,axs=plt.subplots(2,2,figsize=(12,9),layout='constrained')
for col,(key,title) in enumerate([('old_y','v1: 32 m lattice'),('new_y','v2: inherited random relief')]):
 h=v[key].reshape(n,n)
 rgb=LightSource(315,45).shade(h,cmap=plt.get_cmap('gist_earth'),vert_exag=1,dx=16,dy=16,vmin=-48,vmax=304)
 axs[0,col].imshow(rgb,extent=[-2048,2048,-2048,2048],origin='lower')
 axs[0,col].set_title(title)
 axs[0,col].set_xlabel('world X (m)');axs[0,col].set_ylabel('world Z (m)')
 axs[1,col].plot(np.arange(-2048,2049,16),h[128],lw=1)
 axs[1,col].set_ylim(-64,320);axs[1,col].set_xlabel('world X at Z=0 (m)');axs[1,col].set_ylabel('surface Y (m)')
 axs[1,col].grid(alpha=.25)
fig.suptitle('Seed 73 | same 4096 m domain | numerical surface, not a Minecraft screenshot')
fig.savefig(args.output,dpi=150)
