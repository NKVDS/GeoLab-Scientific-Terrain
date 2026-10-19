"""Freeze playtest.5 with exact engine/world evidence; never certifies flight acceptance."""
from datetime import datetime
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile

from verify_candidate_jar import verify

root = Path(__file__).resolve().parents[1]
version = "0.3.8-playtest.5"
if f"mod_version={version}" not in (root / "gradle.properties").read_text():
    raise SystemExit("This packager is scoped only to the reviewed playtest.5")
jar = root / "build/libs" / f"geolab-{version}.jar"
receipt = verify(jar, root / "build/classes/java/main", version)
product_sha = receipt["sha256"].lower()
log = (root / "run-materials-section-verification/logs/latest.log").read_text(encoding="utf-8")
for marker in ("UNIFORM_SECTION_STORAGE_OK", "GEOLOGICAL_VALIDATION_PROBE_OK",
               "ASYNC_NOISE_ENGINE_PROBE_OK", "NATIVE_FILL_HEIGHTMAP_PROBE_OK",
               "MC_SECTION_STORAGE_OK", "DEDICATED_ROCK_PALETTE_OK",
               "GEOLAB_MATERIALS_SECTION_LAUNCH_OK sha256=" + product_sha):
    if marker not in log:
        raise SystemExit("Missing current engine verification: " + marker)
if "GEOLAB_MATERIALS_SECTION_FAILED" in log:
    raise SystemExit("Engine verification failed")
with zipfile.ZipFile(jar) as archive:
    if "public net.minecraft.world.level.chunk.PalettedContainer$Data" not in archive.read(
            "META-INF/accesstransformer.cfg").decode():
        raise SystemExit("Missing packaged palette access transformer")
    if "ScientificUniformPaletteMixin" not in json.loads(archive.read("geolab.mixins.json"))["mixins"]:
        raise SystemExit("Missing packaged palette mixin")

runs = {}
evidence = []
for name, dedicated, native in (("uniform-v2-native-20261007-a", False, True),
                               ("uniform-v3-native-20261007-a", True, True),
                               ("uniform-v3-default-20261007-a", True, False)):
    trial = root / "run-chunk-throughput-probe/trials" / name
    result_file = trial / "throughput-result.json"
    result = json.loads(result_file.read_text())
    if (result["product_sha256"] != product_sha or result.get("failure") is not None
            or result["send_ready_targets"] != 128 or result["fresh_noise_targets"] != 128
            or result["acceptance"] is not False or result["dedicated_rocks_selected"] != dedicated
            or result["native_enabled"] != native):
        raise SystemExit("Incomplete/stale/wrong mode world evidence: " + name)
    if (sum(result["dedicated_rock_blocks_after_timed_interval"].values()) > 0) != dedicated:
        raise SystemExit("Actual rock realization differs: " + name)
    summary_file = trial / "throughput-jfr-summary.json"
    summary = json.loads(summary_file.read_text())
    if summary["run"] != name or summary["started_at"] != result["started_at"]:
        raise SystemExit("JFR interval differs: " + name)
    runs[name] = result
    evidence.extend((result_file, summary_file))
baseline = json.loads((root / "docs/feedback/evidence/P0-20261007/throughput/baseline-20261007-b-result.json").read_text())
if runs["uniform-v2-native-20261007-a"]["semantic_block_and_height_hashes"] != baseline["semantic_block_and_height_hashes"]:
    raise SystemExit("v2 content differs from baseline")
if runs["uniform-v3-native-20261007-a"]["semantic_block_and_height_hashes"] != runs["uniform-v3-default-20261007-a"]["semantic_block_and_height_hashes"]:
    raise SystemExit("v3 native/default content differs")

base = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
branch = subprocess.check_output(["git", "branch", "--show-current"], cwd=root, text=True).strip()
out = root.parents[1] / "dist" / f"GeoLab-{version}-uniform-section-{base[:7]}"
archive_path = Path(str(out) + ".zip")
if out.exists() or archive_path.exists():
    raise SystemExit("Refusing to overwrite a frozen playtest")
readme = root / "docs/PLAYTEST_0.3.8_5_ZH.md"
report = root / "docs/feedback/UNIFORM_SECTION_2026-10-07.md"
if not readme.is_file() or not report.is_file():
    raise SystemExit("Missing version-specific instructions/report")
out.mkdir(parents=True)
shutil.copy2(jar, out / jar.name)
shutil.copy2(readme, out / "README-试玩与速度.md")
shutil.copy2(report, out / "verification-report.md")
verification = out / "verification"
verification.mkdir()
shutil.copy2(root / "run-materials-section-verification/logs/latest.log", verification / "engine-section.log")
for source in evidence:
    shutil.copy2(source, verification / f"{source.parent.name}-{source.name}")
(out / "local-repair.patch").write_bytes(subprocess.check_output(["git", "diff", "--binary", "HEAD"], cwd=root))
changed = subprocess.check_output(["git", "diff", "--name-only", "HEAD"], cwd=root, text=True).splitlines()
untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], cwd=root, text=True).splitlines()
sources = sorted(set(changed + [p for p in untracked if p.startswith(("src/", "docs/feedback/", "docs/PLAYTEST_", "tools/package-section-"))]))
hashes = {}
for name in sources:
    source = root / name
    if not source.is_file():
        continue
    dest = out / "source-overrides" / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, dest)
    hashes[name] = hashlib.sha256(dest.read_bytes()).hexdigest()
receipt.update({
    "packaged_at": datetime.now().astimezone().isoformat(), "git_base_commit": base,
    "git_branch": branch, "local_uncommitted_repair": True, "source_override_sha256": hashes,
    "native_fill_enabled_by_default": False, "materials_v3_requires_explicit_choice": True,
    "world_trials": {name: {key: result[key] for key in ("native_enabled", "dedicated_rocks_selected",
        "elapsed_ms", "target_ready_per_second", "tick_p95_ms", "tick_max_ms")} for name, result in runs.items()},
    "client_creation_verified": False, "sustained_elytra_32_chunk_acceptance": False,
    "terrain_water_remediation_complete": False, "engine_storage_verified": True,
    "v2_baseline_hashes_match": True, "v3_native_default_hashes_match": True,
    "qa_classes_embedded": False,
})
(out / "artifact-receipt.json").write_text(json.dumps(receipt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
files = sorted(p for p in out.rglob("*") if p.is_file())
(out / "SHA256SUMS.txt").write_text("".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.relative_to(out).as_posix()}\n" for p in files), encoding="utf-8")
with zipfile.ZipFile(archive_path, "x", compression=zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(out.rglob("*")):
        if path.is_file():
            archive.write(path, path.relative_to(out.parent))
with zipfile.ZipFile(archive_path) as archive:
    if archive.testzip() is not None or hashlib.sha256(archive.read(out.name + "/" + jar.name)).hexdigest() != product_sha:
        raise SystemExit("Distribution verification failed")
zip_sha = hashlib.sha256(archive_path.read_bytes()).hexdigest()
Path(str(archive_path) + ".sha256").write_text(f"{zip_sha}  {archive_path.name}\n", encoding="utf-8")
print(json.dumps({"directory": str(out), "zip": str(archive_path), "jar_sha256": product_sha, "zip_sha256": zip_sha}, ensure_ascii=False))
