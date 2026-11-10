#!/usr/bin/env python3
"""Export bounded real S2 terrain/snow columns and a portable SVG comparison (Java 21+)."""
import argparse
import csv
import importlib.util
import json
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--seed', type=int, default=73)
    parser.add_argument('--x', type=int, default=400)
    parser.add_argument('--z', type=int, default=400)
    parser.add_argument('--side', type=int, choices=range(1, 65), default=16)
    parser.add_argument('--runout', action='store_true', help='Preview v18 ground reworking plus snow')
    parser.add_argument('--coupled', action='store_true', help='Compare v19 failure and runout against v18')
    args = parser.parse_args()
    if args.coupled: args.runout = True
    base = ROOT / 'work/alpine-preview'
    base.mkdir(parents=True, exist_ok=True)
    run = Path(tempfile.mkdtemp(prefix='run-', dir=base))
    classes = run / 'classes'
    classes.mkdir()
    spec = importlib.util.spec_from_file_location('s2_sources', ROOT / 'tools/verify_s2_model.py')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    sources = list(module.SOURCES)
    sources += [ROOT / f'src/main/java/com/geolab/worldgen/v5/{name}.java' for name in
                ('S2MetreSnowRedistribution', 'S2AlpineColumnCheck', 'S2PostRunoffRunoutHistory')]
    sources.append(ROOT / 'src/test/java/com/geolab/worldgen/v5/S2AlpinePreview.java')
    subprocess.run(['java', '-m', 'jdk.compiler/com.sun.tools.javac.Main', '-implicit:none',
                    '-classpath', str(classes), '-d', str(classes), *map(str, sources)], check=True, timeout=120)
    result = subprocess.run(['java', '-Xmx512m', '-cp', str(classes), 'com.geolab.worldgen.v5.S2AlpinePreview',
                    str(args.seed), str(args.x), str(args.z), str(args.side), str(run/'columns.csv'), *(['coupled'] if args.coupled else ['runout'] if args.runout else [])],
                    check=True, timeout=120, capture_output=True, text=True)
    rows = list(csv.DictReader((run/'columns.csv').open()))
    if len(rows) != args.side**2:
        raise RuntimeError('Incomplete column export')
    size = 320 / args.side
    svg = ['<svg xmlns="http://www.w3.org/2000/svg" width="1100" height="450" viewBox="0 0 1100 450">',
           '<rect width="1100" height="450" fill="#18232d"/>',
           f'<text x="25" y="30" fill="white" font-family="sans-serif" font-size="18">S2 seed {args.seed} | x={args.x}, z={args.z} | 1 cell = 1 metre</text>']
    peak = max(1, max(int(r[k]) for r in rows for k in ('before_eighths','after_eighths')))
    for panel, key, title in [(0,'before_eighths','v18 snow' if args.coupled else 'v15 snow'), (1,'after_eighths','v19 snow' if args.coupled else 'v18 snow' if args.runout else 'v17 snow'), (2,None,'Change: red loss / blue gain / grey same')]:
        left = 25 + panel * 360
        svg.append(f'<text x="{left}" y="65" fill="white" font-family="sans-serif" font-size="14">{title}</text>')
        for row in rows:
            before, after = int(row['before_eighths']), int(row['after_eighths'])
            if key:
                shade = int(40 + 215 * int(row[key]) / peak)
                color = f'rgb({shade},{shade},{shade})'
            else:
                color = '#e47463' if after < before else '#69b5ec' if after > before else '#37434d'
            x = left + (int(row['x']) - args.x) * size
            y = 80 + (int(row['z']) - args.z) * size
            svg.append(f'<rect x="{x}" y="{y}" width="{size}" height="{size}" fill="{color}"><title>x={row["x"]} z={row["z"]}; ground Y={row["ground_top"]}; snow {before}/8 to {after}/8 m</title></rect>')
    svg.append(f'<text x="25" y="430" fill="white" font-family="sans-serif" font-size="13">Shared scale: black = 0, white = {peak}/8 m snow. Canonical projection only; Minecraft not tested.</text></svg>')
    (run/'comparison.svg').write_text('\n'.join(svg))
    if args.runout:
        low = min(int(r[k]) for r in rows for k in ('before_ground_top','ground_top'))
        high = max(int(r[k]) for r in rows for k in ('before_ground_top','ground_top'))
        ground_svg = ['<svg xmlns="http://www.w3.org/2000/svg" width="1100" height="450">',
                      '<rect width="1100" height="450" fill="#18232d"/>']
        for panel,key,label in [(0,'before_ground_top','v18 ground' if args.coupled else 'v15 ground'),(1,'ground_top','v19 ground' if args.coupled else 'v18 ground'),(2,None,'Red: lowered / blue: deposited')]:
            left=25+panel*360
            ground_svg.append(f'<text x="{left}" y="45" fill="white">{label}</text>')
            for r in rows:
                before,after=int(r['before_ground_top']),int(r['ground_top'])
                shade=int(40+215*(int(r[key])-low)/max(1,high-low)) if key else 0
                color=f'rgb({shade},{shade},{shade})' if key else '#e47463' if after<before else '#69b5ec' if after>before else '#37434d'
                x=left+(int(r['x'])-args.x)*size;y=70+(int(r['z'])-args.z)*size
                ground_svg.append(f'<rect x="{x}" y="{y}" width="{size}" height="{size}" fill="{color}"><title>x={r["x"]} z={r["z"]}; ground {before} to {after}</title></rect>')
        ground_svg.append(f'<text x="25" y="425" fill="white">seed {args.seed}, origin {args.x},{args.z}; 1 cell = 1 m; shared Y scale {low}..{high}. Model projection, not Minecraft.</text></svg>')
        (run/'ground-comparison.svg').write_text('\n'.join(ground_svg))
    (run/'summary.json').write_text(json.dumps({'seed':args.seed, 'min_x':args.x, 'min_z':args.z,
        'side':args.side, 'runout':args.runout, 'coupled':args.coupled, 'minecraft_tested':False, 'receipt':result.stdout.strip()}, indent=2)+'\n')
    print(result.stdout, end='')
    print(run)

if __name__ == '__main__':
    main()
