"""Compare actual JAR-derived surface exports, not Minecraft screenshots."""
import argparse
from pathlib import Path
import numpy as np
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource

p=argparse.ArgumentParser()
p.add_argument('played',type=Path)
p.add_argument('candidate',type=Path)
p.add_argument('output',type=Path)
a=p.parse_args()
fig,axes=plt.subplots(3,2,figsize=(12,15),layout='constrained')
for col,(path,title) in enumerate([(a.played,'Played 92778D42'),(a.candidate,'Candidate 19F1FFDE')]):
    data=np.genfromtxt(path,delimiter=',',names=True,dtype=None,encoding='utf-8')
    for row in range(3):
        d=data[data['sample']==row];xs=np.unique(d['x']);zs=np.unique(d['z'])
        h=d['height'].reshape(len(zs),len(xs));w=d['water'].reshape(h.shape)
        rgb=LightSource(315,40).shade(h,cmap=plt.get_cmap('gist_earth'),dx=3,dy=3,vert_exag=1)
        rgb[np.isfinite(w)&(w>h)]=[.05,.3,.48,1]
        cover=d['cover'].reshape(h.shape)
        rgb[cover=='ERRATIC']=[.83,.48,.44,1]
        ax=axes[row,col];ax.imshow(rgb,origin='lower',extent=[xs[0],xs[-1],zs[0],zs[-1]])
        ax.contour(xs,zs,h,levels=np.arange(40,321,10),colors='k',alpha=.45,linewidths=.4)
        ax.set(title=f'{title} / sample {row}',xlabel='X (blocks)',ylabel='Z (blocks)',aspect='equal')
fig.suptitle('Same player-world seed / independent first three wet basins\nTerrain diagnostics only; no client rendering, no aesthetic approval')
fig.savefig(a.output,dpi=110)
print('FEEDBACK_BASELINE_RENDERED',a.output)
