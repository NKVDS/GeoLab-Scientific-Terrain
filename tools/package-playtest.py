"""Package the current TEST snapshot; never certifies production world generation."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import tomllib
import zipfile

root = Path(__file__).resolve().parents[1]
version = re.search(r"^mod_version=(.+)$", (root / "gradle.properties").read_text(), re.M).group(1).strip()
if version != "0.3.6-playtest.1":
    raise SystemExit("Review test-snapshot scope before packaging another version")
jar = root / "build/libs" / f"geolab-{version}.jar"
with zipfile.ZipFile(jar) as z:
    if z.testzip() is not None:
        raise SystemExit("Corrupt JAR")
    names = set(z.namelist())
    metadata = z.read("META-INF/neoforge.mods.toml").decode()
    if tomllib.loads(metadata)["mods"][0]["version"] != version:
        raise SystemExit("JAR metadata version mismatch")
    for name in names:
        if name.endswith(".json"):
            json.loads(z.read(name))
    required = (
        "com/geolab/worldgen/metre/NativeMetreColumnSource.class",
        "com/geolab/worldgen/metre/ApprovedMetreCatalogue.class",
        "com/geolab/worldgen/metre/MetreCatchmentDiscovery.class",
        "com/geolab/worldgen/metre/SpatialMetreMaterialLedger.class",
        "geolab.mixins.json",
    )
    if any(name not in names for name in required):
        raise SystemExit("Missing current product code")
    if any(n.startswith(("net/minecraft/", "net/neoforged/", "com/geolab/qa/"))
           or n.endswith("Test.class") for n in names):
        raise SystemExit("Third-party or QA/test classes leaked into product")
    noise = json.loads(z.read("data/geolab/worldgen/noise_settings/scientific_tall_bare_rock.json"))
    if noise["noise"]["min_y"] != -2048 or noise["noise"]["height"] != 8192:
        raise SystemExit("Scientific height envelope mismatch")
    if noise["noise_router"]["final_density"]["generation_revision"] != 4:
        raise SystemExit("Unexpected rollback of native density")
    phase = z.read("META-INF/geolab-phase1.properties").decode()
    if "release_state=phase1-incomplete-planning-gate" not in phase:
        raise SystemExit("Incomplete release incorrectly labelled")

out = root / "dist" / f"GeoLab-{version}"
out.mkdir(parents=True, exist_ok=True)
target = out / jar.name
if target.exists() and target.read_bytes() != jar.read_bytes():
    raise SystemExit("Refusing to overwrite a different test artifact")
shutil.copy2(jar, target)
shutil.copy2(root / "docs/PLAYTEST_0.3.6_ZH.md", out / "README-测试说明.md")
sha = hashlib.sha256(target.read_bytes()).hexdigest()
(out / (jar.name + ".sha256")).write_text(f"{sha}  {jar.name}\n", encoding="utf-8")
receipt = {
    "version": version, "date": "2026-09-30", "jar": jar.name,
    "sha256": sha, "bytes": target.stat().st_size,
    "jar_structure_verified": True, "metadata_version_verified": True,
    "all_json_parsed": True, "qa_classes_embedded": False,
    "configured_height_min": -2048, "configured_height_max": 6143,
    "native_generation_revision": 4, "native_publication_status": "not-configured",
    "runtime_verified": False, "full_phase1_complete": False,
    "scientific_native_world_generation_verified": False,
    "note": "TEST SNAPSHOT ONLY; current scientific native generation remains fail-closed",
}
(out / "artifact-receipt.json").write_text(json.dumps(receipt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print("GEOLAB_TEST_SNAPSHOT_PACKAGED " + json.dumps(receipt, ensure_ascii=False))
