"""Create a verified, explicitly non-final candidate archive; no save files."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import tomllib
import zipfile

root = Path(__file__).resolve().parents[1]
version = re.search(r"^mod_version=(.+)$", (root / "gradle.properties").read_text(), re.M).group(1).strip()
assert version == '0.2.0', 'Historical candidate packager cannot certify v3 with v2-only evidence'
jar = root / "build/libs" / f"geolab-{version}.jar"
tested = root / "run-packaged-verification/mods" / jar.name
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
if sha(jar) != sha(tested):
    raise SystemExit("Current JAR differs from the JAR used in packaged runtime verification")
with zipfile.ZipFile(jar) as z:
    names = set(z.namelist())
    meta = tomllib.loads(z.read("META-INF/neoforge.mods.toml").decode())
    assert meta["mods"][0]["modId"] == "geolab"
    assert meta["mods"][0]["version"] == version
    required = ["com/geolab/GeoLab.class", "com/geolab/worldgen/SeepageNetwork.class",
                "com/geolab/client/ScientificTerrainPresetScreen.class",
                "data/geolab/worldgen/noise/regional_seed.json",
                "data/geolab/worldgen/placed_feature/alpine_surface.json"]
    assert all(n in names for n in required)
    assert int.from_bytes(z.read("com/geolab/GeoLab.class")[6:8], "big") == 69
    biomes = [n for n in names if n.startswith("data/geolab/worldgen/biome/") and n.endswith(".json")]
    assert len(biomes) == 6
    for name in biomes:
        biome = json.loads(z.read(name))
        for category, entries in biome["spawners"].items():
            assert all(e["type"] == "minecraft:goat" and category == "creature" for e in entries)
        assert "geolab:alpine_surface" in biome["features"][10]
    for name in names:
        if name.endswith(".json"):
            json.loads(z.read(name))
    assert not any(n.startswith(("net/minecraft/", "net/neoforged/", "geolabqa/")) for n in names)

audit = (root / "build/seepage-runtime-audit-r1.log").read_text(encoding="utf-8", errors="replace")
assert "GEOLAB_WORLD_AUDIT_OK inspected_dimensions=6 live_fluid_ticks=200" in audit
assert "GEOLAB_LIVE_FLUID_AUDIT_OK ticks=200 refilled_probes=36" in audit
assert "GEOLAB_WORLD_AUDIT_FAILED" not in audit
out = root / "dist" / f"GeoLab-{version}-RC1-MC26.2-NeoForge"
if out.exists():
    raise SystemExit(f"Refusing to overwrite {out}")
out.mkdir(parents=True)
shutil.copy2(jar, out / jar.name)
shutil.copy2(root / "docs/INSTALL_RC1_ZH.md", out / "README-安装与验收说明.md")
shutil.copy2(root / "docs/SEEPAGE_REWORK.md", out / "渗漏系统改造说明.md")
lines = [line for line in audit.splitlines() if "GEOLAB_" in line or "_TEST_OK" in line or "BUILD SUCCESSFUL" in line]
(out / "运行验收摘要.txt").write_text("\n".join(lines) + "\n", encoding="utf-8")
images = out / "screenshots"
images.mkdir()
for src, dest in [(root / "build/qa/config-after-fix.png", "配置页面.png"),
                  (root / "build/qa/seepage-cavity-nightvision.png", "地下含水空隙-夜视诊断.png")]:
    assert src.is_file(), src
    shutil.copy2(src, images / dest)
shots = sorted((root / "run-packaged-client/screenshots").glob("*.png"))
assert shots, "Missing lake screenshot"
shutil.copy2(shots[0], images / "深蓝湖面与岸冰-正午.png")
files = sorted(p for p in out.rglob("*") if p.is_file())
(out / "SHA256SUMS.txt").write_text("".join(f"{sha(p)}  {p.relative_to(out).as_posix()}\n" for p in files), encoding="utf-8")
archive = out.parent / (out.name + ".zip")
with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as z:
    for p in sorted(out.rglob("*")):
        if p.is_file():
            z.write(p, p.relative_to(out.parent).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    assert hashlib.sha256(z.read(f"{out.name}/{jar.name}")).hexdigest() == sha(jar)
archive.with_suffix(".zip.sha256").write_text(f"{sha(archive)}  {archive.name}\n", encoding="utf-8")
print(f"CANDIDATE_PACKAGE_OK\nJAR_SHA256={sha(jar)}\nZIP={archive}\nZIP_SHA256={sha(archive)}")
