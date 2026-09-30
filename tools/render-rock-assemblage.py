"""Show both individual operators and their actual production surroundings."""
import argparse
import numpy as np
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource
p=argparse.ArgumentParser();p.add_argument('csv');p.add_argument('output');a=p.parse_args()
d=np.genfromtxt(a.csv,delimiter=',',names=True,dtype=None,encoding='utf-8')
fig,axes=plt.subplots(3,4,figsize=(17,12),layout='constrained')
for i in range(6):
    s=d[d['sample']==i];xs=np.unique(s['x']);zs=np.unique(s['z']);kind=s['kind'][0]
    row=i//2;col=2*(i%2)
    for j,key in enumerate(['addition','final_surface']):
        h=s[key].reshape(len(zs),len(xs));ax=axes[row,col+j]
        rgb=LightSource(315,40).shade(h,cmap=plt.get_cmap('gist_earth'),dx=1,dy=1,vert_exag=1)
        ax.imshow(rgb,origin='lower',extent=[xs[0],xs[-1],zs[0],zs[-1]])
        if h.max()>h.min():ax.contour(xs,zs,h,levels=8,colors='k',linewidths=.4,alpha=.4)
        ax.set(title=f'{kind} #{i} / '+('local operator' if j==0 else 'composed surface'),xlabel='X',ylabel='Z',aspect='equal')
fig.suptitle('Independent local rock bodies / exact production sample\nNot Minecraft screenshots; local operator is not proof of surviving relief')
fig.savefig(a.output,dpi=110);print('ROCK_ASSEMBLAGE_RENDERED',a.output)
