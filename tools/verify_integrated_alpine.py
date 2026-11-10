#!/usr/bin/env python3
"""Fresh Java 21+ S2 compilation and selected standalone tests, without Minecraft."""
from pathlib import Path
import argparse, hashlib, importlib.util, json, subprocess, tempfile, time
ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument('tests', nargs='+')
parser.add_argument('--extra-source', action='append', default=[])
parser.add_argument('--timeout', type=int, default=120)
args = parser.parse_args()
spec = importlib.util.spec_from_file_location('verify_s2', ROOT / 'tools/verify_s2_model.py')
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)
extra_names = ('S2AlpineColumnCheck', 'S2MetreSnowRedistribution', 'S2LoadedColumnObservation', 'S2LoadedSurfaceSurvey', 'S2PostRunoffRunoutHistory')
args.extra_source += [f'src/{kind}/java/com/geolab/worldgen/v5/{name}{suffix}.java' for name in extra_names for kind,suffix in [('main',''),('test','Test')]]
args.extra_source.append('src/test/java/com/geolab/worldgen/v5/S2CoupledSlopeRunoutTest.java')
sources = list(dict.fromkeys([*mod.SOURCES, *(ROOT/p for p in args.extra_source)]))
base=ROOT/'work/integrated-alpine'; base.mkdir(parents=True,exist_ok=True)
run=Path(tempfile.mkdtemp(prefix='run-',dir=base)); classes=run/'classes'; classes.mkdir()
hashes=lambda:{str(p.relative_to(ROOT)):hashlib.sha256(p.read_bytes()).hexdigest() for p in sources}
report={'minecraft_tested':False,'sources_before':hashes(),'commands':[]}
commands=[['java','-m','jdk.compiler/com.sun.tools.javac.Main','-implicit:none','-classpath',str(classes),'-d',str(classes),*map(str,sources)]]
commands.extend(['java','-Xmx512m','-cp',str(classes),('com.geolab.worldgen.v5.'+name if '.' not in name else name)] for name in args.tests)
passed=True
for i,cmd in enumerate(commands):
    start=time.monotonic(); log=run/f'{i}.log'
    try:
        result=subprocess.run(cmd,cwd=ROOT,capture_output=True,text=True,timeout=args.timeout)
        output=result.stdout+result.stderr; code=result.returncode
    except subprocess.TimeoutExpired as error:
        output='TIMEOUT '+str(error); code=-1
    log.write_text(output)
    report['commands'].append({'argv':cmd,'exit_code':code,'seconds':round(time.monotonic()-start,3),'log':str(log)})
    print(output, end='', flush=True)
    print('step',i,'exit',code,'seconds',report['commands'][-1]['seconds'],flush=True)
    if code: passed=False; break
report['sources_after']=hashes()
report['passed']=passed and report['sources_before']==report['sources_after']
(run/'results.json').write_text(json.dumps(report,indent=2)+'\n')
print(run/'results.json')
raise SystemExit(0 if report['passed'] else 1)
