"""Expose underwater bed and directed profiles, including fixed old feedback sites."""
import argparse
from pathlib import Path
import numpy as np
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.colors import LightSource

p=argparse.ArgumentParser()
p.add_argument('prefix',type=Path)
p.add_argument('--old',type=Path)
a=p.parse_args()
data=np.genfromtxt(str(a.prefix)+'.csv',delimiter=',',names=True,dtype=None,encoding='utf-8')
profiles=np.genfromtxt(str(a.prefix)+'-profiles.csv',delimiter=',',names=True)
if a.old:
    old=np.genfromtxt(a.old,delimiter=',',names=True,dtype=None,encoding='utf-8')
    for i in range(3):
        before=old[old['sample']==i];after=data[data['sample']==i]
        assert np.array_equal(before['x'],after['x']) and np.array_equal(before['z'],after['z']), 'Must compare pinned sites'
        delta=np.max(np.abs(before['foundation']-after['foundation']))
        assert delta==0, f'Macro foundation changed: {delta}'
        print(f'PINNED_FOUNDATION_IDENTICAL sample={i} columns={len(before)} max_difference={delta}')
for page in range(2):
    fig,axes=plt.subplots(6,3,figsize=(17,25),layout='constrained')
    for row in range(6):
        i=page*6+row;d=data[data['sample']==i];xs=np.unique(d['x']);zs=np.unique(d['z'])
        h=d['height'].reshape(len(zs),len(xs));w=d['water'].reshape(h.shape)
        ax=axes[row,0]
        rgb=LightSource(315,40).shade(h,cmap=plt.get_cmap('gist_earth'),dx=3,dy=3,vert_exag=1)
        ax.imshow(rgb,origin='lower',extent=[xs[0],xs[-1],zs[0],zs[-1]])
        ax.contour(xs,zs,h,levels=np.arange(0,321,5),colors='k',alpha=.38,linewidths=.45)
        wet=np.isfinite(w)&(w>h)
        if wet.any() and not wet.all():ax.contour(xs,zs,wet.astype(float),levels=[.5],colors=['deepskyblue'],linewidths=1.3)
        ax.set(title=f'Sample {i}: actual bed; cyan = water edge',xlabel='X',ylabel='Z',aspect='equal')
        for section in range(2):
            q=profiles[(profiles['sample']==i)&(profiles['section']==section)];ax=axes[row,section+1]
            ax.plot(q['distance'],q['foundation'],color='.6',linestyle='--',label='unchanged foundation')
            ax.plot(q['distance'],q['bedrock'],color='sienna',label='bedrock')
            ax.plot(q['distance'],q['height'],color='black',label='final bed + deposits')
            ax.plot(q['distance'],q['water'],color='deepskyblue',label='water')
            ax.set(title='Longitudinal: headwall -> downstream' if section==0 else 'Transverse: left -> right',xlabel='Distance (blocks)',ylabel='Y')
            ax.grid(alpha=.2)
            if row==0:ax.legend(fontsize=7)
    fig.suptitle('12 unfiltered parents / seed 6260681785106862296 / samples 0-2 pinned old sites\nSource diagnostics, NOT Minecraft screenshots or aesthetic approval')
    output=Path(str(a.prefix)+f'-{page+1}.png');fig.savefig(output,dpi=95);plt.close(fig)
    print('CIRQUE_REWORK_RENDERED',output)
