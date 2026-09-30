"""Package only a JAR that passed the final real-runtime and resource gates."""
from pathlib import Path
import hashlib, io, json, re, shutil, tomllib, zipfile

root = Path(__file__).resolve().parents[1]
version = re.search(r'^mod_version=(.+)$', (root/'gradle.properties').read_text(), re.M).group(1).strip()
assert version == '0.2.0', 'Historical v2 packager cannot certify v3 with stale v2 logs; a version-bound v3 release audit is required'
jar = root/'build/libs'/f'geolab-{version}.jar'
tested = root/'run-packaged-verification/mods'/jar.name
digest = lambda data: hashlib.sha256(data).hexdigest()
assert jar.read_bytes() == tested.read_bytes(), 'Untested JAR'
log = (root/'build/release-validation-final.log').read_text(encoding='utf-8', errors='replace')
assert 'GEOLAB_WORLD_AUDIT_FAILED' not in log
assert 'GEOLAB_WORLD_AUDIT_OK inspected_dimensions=6 live_fluid_ticks=1200' in log
assert 'GEOLAB_LIVE_FLUID_AUDIT_OK ticks=1200' in log
assert len(re.findall('GEOLAB_PROFILE_AUDIT_OK profile=', log)) == 6
assert len(re.findall('GEOLAB_EXPOSURE_SAMPLE profile=', log)) >= 4
report = next(line for line in log.splitlines() if 'GEOLAB_WATER_FILL_REPORT stage=after_1200_ticks' in line)
assert ' missing=0 ' in report
for marker in ('REGION_TEST_OK', 'GEOMETRY_TEST_OK', 'HYDROLOGY_TEST_OK', 'SEEPAGE_NETWORK_TEST_OK'):
    assert marker in log

with zipfile.ZipFile(jar) as z:
    assert z.testzip() is None
    names = set(z.namelist())
    meta = tomllib.loads(z.read('META-INF/neoforge.mods.toml').decode())
    assert meta['mods'][0]['modId'] == 'geolab' and meta['mods'][0]['version'] == version
    assert int.from_bytes(z.read('com/geolab/GeoLab.class')[6:8], 'big') == 69
    assert 'com/geolab/worldgen/SeepageNetwork$Exposure.class' in names
    assert not any(n.startswith(('net/minecraft/', 'net/neoforged/', 'geolabqa/')) for n in names)
    biomes = [n for n in names if n.startswith('data/geolab/worldgen/biome/') and n.endswith('.json')]
    assert len(biomes) == 6
    for n in names:
        if n.endswith('.json'): json.loads(z.read(n))
    for n in biomes:
        b = json.loads(z.read(n))
        for category, entries in b['spawners'].items():
            assert all(category == 'creature' and e['type'] == 'minecraft:goat' for e in entries)
        assert 'geolab:alpine_surface' in b['features'][10]
        assert b['effects']['water_color'] == '#123B68'
    for profile in ('typical_landscape','horn_peak','u_valley','talus_rock_glacier','ridge_labyrinth','cirque_lake'):
        settings = json.loads(z.read(f'data/geolab/worldgen/noise_settings/{profile}.json'))
        assert settings['noise_router']['final_density']['profile'] == profile
        assert settings['noise_router']['final_density']['regional_seed'] == 'geolab:regional_seed'

out = root/'dist'/f'GeoLab-{version}-MC26.2-NeoForge'
archive = out.parent/(out.name+'.zip')
assert not out.exists() and not archive.exists(), 'Refusing overwrite'
out.mkdir(parents=True)
shutil.copy2(jar,out/jar.name)
shutil.copy2(root/'docs/RELEASE_0.2.0_ZH.md',out/'README-安装与功能说明.md')
shutil.copy2(root/'docs/ACCEPTANCE_0.2.0.md',out/'逐项验收记录.md')
shutil.copy2(root/'docs/WATER_FILL_INSPECTION_2026-09-06.md',out/'地下水检查说明.md')
evidence = [line for line in log.splitlines() if 'GEOLAB_' in line or '_TEST_OK' in line or 'BUILD SUCCESSFUL' in line]
(out/'最终运行验收摘要.txt').write_text('\n'.join(evidence)+'\n',encoding='utf-8')
screens = out/'screenshots'; screens.mkdir()
for src,dest in [('build/qa/config-after-fix.png','配置页面.png'),('build/qa/seepage-cavity-nightvision.png','地下含水空隙-夜视诊断.png')]:
    shutil.copy2(root/src,screens/dest)
lake = sorted((root/'run-packaged-client/screenshots').glob('*.png'))[0]
shutil.copy2(lake,screens/'深湖与岸冰-正午.png')
(screens/'说明.txt').write_text('现场截图记录配置、水色与地下空隙。地下开启夜视。新增短段出露的坐标及方块检查见运行摘要；不把夜视或高度图当作默认画面。\n',encoding='utf-8')
files = sorted(p for p in out.rglob('*') if p.is_file())
(out/'SHA256SUMS.txt').write_text(''.join(f'{digest(p.read_bytes())}  {p.relative_to(out).as_posix()}\n' for p in files),encoding='utf-8')
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted(out.rglob('*')):
        if p.is_file():z.write(p,p.relative_to(out.parent).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    assert z.read(f'{out.name}/{jar.name}') == jar.read_bytes()
    manifest = z.read(f'{out.name}/SHA256SUMS.txt').decode()
    for line in manifest.splitlines():
        expected,name=line.split('  ',1)
        assert digest(z.read(f'{out.name}/{name}'))==expected
archive.with_suffix('.zip.sha256').write_text(digest(archive.read_bytes())+'  '+archive.name+'\n',encoding='utf-8')
print('RELEASE_PACKAGE_OK')
print('JAR_SHA256='+digest(jar.read_bytes()))
print('ZIP_SHA256='+digest(archive.read_bytes()))
print('ZIP='+str(archive))
