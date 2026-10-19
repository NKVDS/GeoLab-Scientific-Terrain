"""Freeze playtest.7 with final-JAR evidence; never certify flight or frame acceptance."""
from datetime import datetime
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile

from verify_candidate_jar import verify

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--doc-revision", type=int, choices=range(10), default=0)
args = parser.parse_args()
version = "0.3.8-playtest.7"
if f"mod_version={version}" not in (root / "gradle.properties").read_text():
    raise SystemExit("Wrong version for this packager")
jar = root / "build/libs" / f"geolab-{version}.jar"
receipt = verify(jar, root / "build/classes/java/main", version)
sha = receipt["sha256"].lower()
evidence = []


def require_log(path, markers, failures):
    log = path.read_text(encoding="utf-8")
    for marker in markers:
        if marker not in log:
            raise SystemExit(f"Missing final-product marker in {path}: {marker}")
    if any(marker in log for marker in failures):
        raise SystemExit(f"Verification failure in {path}")
    evidence.append(path)


require_log(root / "run-materials-section-verification/logs/latest.log", (
    "SINGLETON_PACK_PROBE_OK checks=86499", "NATIVE_FILL_WORLD_OPTION_OK",
    "NATIVE_FILL_SAVED_ROUTER_OK", "UNIFORM_SECTION_STORAGE_OK", "MC_SECTION_STORAGE_OK",
    "GEOLOGICAL_VALIDATION_PROBE_OK", "DEDICATED_ROCK_PALETTE_OK",
    "NATIVE_FILL_HEIGHTMAP_PROBE_OK", "ASYNC_NOISE_ENGINE_PROBE_OK",
    "SURFACE_NO_OP_RULE_PROBE_OK", "GEOLAB_MATERIALS_SECTION_LAUNCH_OK sha256=" + sha,
), ("GEOLAB_MATERIALS_SECTION_FAILED",))
require_log(root / "run-tall-client-class-probe/logs/latest.log", (
    "GEOLAB_TALL_CLIENT_CLASS_PROBE_OK classes=11", "sha256=" + sha,
), ("GEOLAB_TALL_CLIENT_CLASS_PROBE_FAILED",))
with zipfile.ZipFile(jar) as archive:
    mixins = json.loads(archive.read("geolab.mixins.json"))
    for name in ("ScientificUniformPaletteMixin", "ScientificSingletonPackMixin",
                 "ScientificSingletonPackStrategyMixin"):
        if name not in mixins["mixins"]:
            raise SystemExit("Missing registered mixin: " + name)
    if any("LightBudget" in name for name in archive.namelist()):
        raise SystemExit("Unverified light-budget candidate entered product")
    for language in ("zh_cn", "en_us"):
        labels = json.loads(archive.read(f"assets/geolab/lang/{language}.json"))
        for key in ("native_fill", "terrain_remediation"):
            if "geolab.terrain_config." + key not in labels:
                raise SystemExit("Missing in-game label: " + key)

runs = {}
for name, pack, remediation in (("pack-off-20261007-b", False, False),
                                ("pack-on-20261007-b", True, False),
                                ("terrain-remediation-20261007-a", True, True)):
    trial = root / "run-chunk-throughput-probe/trials" / name
    result_path = trial / "throughput-result.json"
    result = json.loads(result_path.read_text())
    expected = {"product_sha256": sha, "send_ready_targets": 128, "fresh_noise_targets": 128,
                "target_chunks": 128, "acceptance": False, "dedicated_rocks_selected": True,
                "native_enabled": True, "world_native_fill_choice": True, "legacy_jvm_native_fill": False,
                "singleton_pack_selected": pack, "terrain_remediation_selected": remediation}
    if result.get("failure") is not None or any(result.get(k) != v for k, v in expected.items()):
        raise SystemExit("Stale/incomplete/wrong world trial: " + name)
    require_log(trial / "logs/latest.log", (
        "GEOLAB_THROUGHPUT_TRIAL_SAVED sha256=" + sha, "source=world_setting",
        "GEOLAB_THROUGHPUT_TRIAL_FINISHED ready=128 fresh=128 targets=128",
    ), ("GEOLAB_THROUGHPUT_TRIAL_FAILED",))
    summary_path = trial / "throughput-jfr-summary.json"
    summary = json.loads(summary_path.read_text())
    if any(summary.get(k) != result[k] for k in ("run", "started_at", "finished_at")):
        raise SystemExit("JFR interval mismatch: " + name)
    runs[name] = result
    evidence.extend((result_path, summary_path))
baseline_path = root / "docs/feedback/evidence/P0-20261007/uniform-section/uniform-v3-native-20261007-a-result.json"
baseline = json.loads(baseline_path.read_text())
for name in ("pack-on-20261007-b", "pack-off-20261007-b"):
    if any(runs[name][key] != baseline[key] for key in (
            "profile", "semantic_block_and_height_hashes", "dedicated_rock_blocks_after_timed_interval")):
        raise SystemExit("NBT execution optimization changed final scientific content")
evidence.append(baseline_path)
ignored = {"memo_enabled", "memo_peak_weight_bytes", "prepare_ms", "total_ms"}
publication_facts = None
for name in ("off-20261007-a", "on-20261007-a", "off-20261007-b", "on-20261007-b"):
    path = root / "build" / f"terrain-remediation-{name}.json"
    publication = json.loads(path.read_text())
    facts = {k: v for k, v in publication.items() if k not in ignored}
    if publication.get("gameplay_acceptance") is not False or publication.get("client") is not False:
        raise SystemExit("Wrong publication evidence scope")
    if publication_facts is not None and publication_facts != facts:
        raise SystemExit("Integer memo changed complete publication facts")
    publication_facts = facts
    evidence.append(path)

base = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
out = root.parents[1] / "dist" / f"GeoLab-{version}-terrain-remediation-{base[:7]}"
if args.doc_revision:
    out = out.with_name(out.name + f"-docs{args.doc_revision}")
zip_path = Path(str(out) + ".zip")
if out.exists() or zip_path.exists():
    raise SystemExit("Refusing to overwrite frozen package")
readme = root / "docs/PLAYTEST_0.3.8_7_ZH.md"
report = root / "docs/feedback/TERRAIN_REMEDIATION_2026-10-07.md"
if not readme.is_file() or not report.is_file():
    raise SystemExit("Version documentation missing")
out.mkdir(parents=True)
shutil.copy2(jar, out / jar.name)
shutil.copy2(readme, out / "README-试玩与速度.md")
shutil.copy2(report, out / "verification-report.md")
for source in evidence:
    relative = source.relative_to(root)
    dest = out / "verification" / relative
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, dest)
    if hashlib.sha256(dest.read_bytes()).digest() != hashlib.sha256(source.read_bytes()).digest():
        raise SystemExit("Evidence copy differs")
(out / "local-repair.patch").write_bytes(subprocess.check_output(["git", "diff", "--binary", "HEAD"], cwd=root))
changed = subprocess.check_output(["git", "diff", "--name-only", "HEAD"], cwd=root, text=True).splitlines()
untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], cwd=root, text=True).splitlines()
hashes = {}
for name in sorted(set(changed + [p for p in untracked if p.startswith((
        "src/", "docs/feedback/", "docs/PLAYTEST_", "tools/package-", "tools/verify-terrain-"))])):
    source = root / name
    if not source.is_file():
        continue
    dest = out / "source-overrides" / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, dest)
    hashes[name] = hashlib.sha256(dest.read_bytes()).hexdigest()
receipt.update({"packaged_at": datetime.now().astimezone().isoformat(), "git_base_commit": base,
                "documentation_revision": args.doc_revision,
                "local_uncommitted_repair": True, "source_override_sha256": hashes,
                "native_default": False, "native_in_game_choice": True, "jvm_argument_required": False,
                "singleton_pack_default": True, "planning_integer_memo_default": False,
                "client_light_budget_candidate_in_product": False, "client_frame_telemetry_installed": True,
                "engine_codec_verified": True, "client_class_transform_verified": True,
                "old_material_profile_and_content_unchanged": True, "publication_memo_facts_equal": True,
                "terrain_remediation_model": "v4-regional-alpine-terrain-remediation-1m-experiment-v1",
                "client_ui_clicked": False, "world_save_reopen_verified": False,
                "stutter_fix_verified": False, "sustained_elytra_32_chunk_acceptance": False,
                "terrain_water_remediation_complete": False,
                "world_trials": {name: {key: r[key] for key in (
                    "terrain_remediation_selected", "singleton_pack_selected", "elapsed_ms",
                    "target_ready_per_second", "tick_p95_ms", "tick_max_ms")} for name, r in runs.items()}})
(out / "artifact-receipt.json").write_text(json.dumps(receipt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
files = sorted(p for p in out.rglob("*") if p.is_file())
(out / "SHA256SUMS.txt").write_text("".join(
    f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.relative_to(out).as_posix()}\n" for p in files), encoding="utf-8")
with zipfile.ZipFile(zip_path, "x", compression=zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(out.rglob("*")):
        if path.is_file():
            archive.write(path, path.relative_to(out.parent))
with zipfile.ZipFile(zip_path) as archive:
    if archive.testzip() is not None or hashlib.sha256(archive.read(out.name + "/" + jar.name)).hexdigest() != sha:
        raise SystemExit("Distribution readback failed")
zip_sha = hashlib.sha256(zip_path.read_bytes()).hexdigest()
Path(str(zip_path) + ".sha256").write_text(f"{zip_sha}  {zip_path.name}\n", encoding="utf-8")
print(json.dumps({"directory": str(out), "zip": str(zip_path), "jar_sha256": sha,
                  "zip_sha256": zip_sha, "stutter_fix_verified": False}, ensure_ascii=False))
