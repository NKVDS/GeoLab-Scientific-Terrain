"""Create the version-bound 0.3.0 GeoLab package after V3 runtime evidence."""
from pathlib import Path
import hashlib, json, re, shutil, tomllib, zipfile

root = Path(__file__).resolve().parents[1]
gate = root / 'build/verified-full-objective.json'
if not gate.is_file():
    raise SystemExit('V3_RELEASE_BLOCKED: complete objective proof absent; partial samples cannot certify all variants, subsurface, client and deployment requirements')
version = re.search(r'^mod_version=(.+)$', (root/'gradle.properties').read_text(), re.M).group(1).strip()
assert version == '0.3.0', f'Expected V3 release version, got {version}'
jar = root/'build/libs'/f'geolab-{version}.jar'
tested = root/'run-scientific-verification/mods'/jar.name
audit = root/'build/scientific-runtime-audit-r5.log'
assert jar.is_file() and tested.is_file() and jar.read_bytes() == tested.read_bytes(), 'Final jar was not the tested jar'
log = audit.read_text(encoding='utf-8', errors='replace')
for marker in (
    'GEOLAB_V3_STATIC_OK profiles=6 water_probes=36',
    'GEOLAB_V3_COMMAND_AUDIT_OK registered=true permissions=true server_player_teleports=4 position_packets=4 client_network_tested=false',
    'GEOLAB_V3_AUDIT_OK profiles=6 ticks=240 water_probes=36',
    'BUILD SUCCESSFUL',
):
    assert marker in log, marker
assert 'GEOLAB_V3_AUDIT_FAILED' not in log
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
with zipfile.ZipFile(jar) as z:
    assert z.testzip() is None
    names = set(z.namelist())
    meta = tomllib.loads(z.read('META-INF/neoforge.mods.toml').decode())
    assert meta['mods'][0]['modId'] == 'geolab' and meta['mods'][0]['version'] == version
    assert 'geolab.mixins.json' in names
    assert 'com/geolab/worldgen/v3/ScientificTerrainV3.class' in names
    assert 'com/geolab/worldgen/v3/NearestLandformSearch.class' in names
    assert 'com/geolab/GeoLabCommands.class' in names
    assert 'data/geolab/tags/worldgen/biome/static_climate.json' in names
    v3 = [n for n in names if n.startswith('data/geolab/worldgen/noise_settings/v3/') and n.endswith('.json')]
    assert len(v3) == 6
    for n in names:
        if n.endswith('.json'):
            json.loads(z.read(n))
    for n in v3:
        assert json.loads(z.read(n))['noise_router']['final_density']['generation_revision'] == 3
    assert not any(n.startswith(('net/minecraft/', 'net/neoforged/')) for n in names)
    assert not any(n.startswith('data/geolab/block/') for n in names), 'No custom block resources'
out = root/'dist'/f'GeoLab-{version}-MC26.2-NeoForge'
archive = out.parent / (out.name + '.zip')
assert not archive.exists(), 'Refusing package overwrite'
if out.exists():
    assert (out/jar.name).is_file() and (out/jar.name).read_bytes() == jar.read_bytes(), 'Existing package directory does not match final JAR'
else:
    out.mkdir(parents=True)
shutil.copy2(jar, out/jar.name)
for src, name in (
    (root/'docs/RELEASE_0.3.0_ZH.md', 'README-安装与功能说明.md'),
    (root/'docs/ACCEPTANCE_0.3.0.md', '逐项验收记录.md'),
    (audit, 'V3运行验收日志.txt'),
    (root/'docs/implementation/TP_COMMAND_CONTRACT.md', '地貌定位指令说明.md'),
):
    assert src.is_file(), src
    shutil.copy2(src, out/name)
files = sorted(p for p in out.rglob('*') if p.is_file())
(out/'SHA256SUMS.txt').write_text(''.join(f'{sha(p)}  {p.relative_to(out).as_posix()}\n' for p in files), encoding='utf-8')
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
    for p in sorted(out.rglob('*')):
        if p.is_file():
            z.write(p, p.relative_to(out.parent).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    assert z.read(f'{out.name}/{jar.name}') == jar.read_bytes()
archive.with_suffix('.zip.sha256').write_text(f'{sha(archive)}  {archive.name}\n', encoding='utf-8')
print('V3_RELEASE_PACKAGE_OK')
print('JAR_SHA256=' + sha(jar))
print('ZIP_SHA256=' + sha(archive))
print('ZIP=' + str(archive))
