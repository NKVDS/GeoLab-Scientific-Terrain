"""Freeze playtest.6 only after saved-world on/off evidence; not flight acceptance."""
from datetime import datetime
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import zipfile

from verify_candidate_jar import verify

root = Path(__file__).resolve().parents[1]
version = "0.3.8-playtest.6"
if f"mod_version={version}" not in (root / "gradle.properties").read_text():
    raise SystemExit("Wrong version for this packager")
jar = root / "build/libs" / f"geolab-{version}.jar"
receipt = verify(jar, root / "build/classes/java/main", version)
sha = receipt["sha256"].lower()
engine_log = root / "run-materials-section-verification/logs/latest.log"
log = engine_log.read_text(encoding="utf-8")
for marker in ("NATIVE_FILL_WORLD_OPTION_OK", "NATIVE_FILL_SAVED_ROUTER_OK", "UNIFORM_SECTION_STORAGE_OK", "MC_SECTION_STORAGE_OK",
               "GEOLOGICAL_VALIDATION_PROBE_OK", "DEDICATED_ROCK_PALETTE_OK",
               "NATIVE_FILL_HEIGHTMAP_PROBE_OK", "ASYNC_NOISE_ENGINE_PROBE_OK",
               "SURFACE_NO_OP_RULE_PROBE_OK", "GEOLAB_MATERIALS_SECTION_LAUNCH_OK sha256=" + sha):
    if marker not in log:
        raise SystemExit("Current engine verification missing: " + marker)
if "GEOLAB_MATERIALS_SECTION_FAILED" in log:
    raise SystemExit("Engine verification failed")
with zipfile.ZipFile(jar) as archive:
    if "public net.minecraft.world.level.chunk.PalettedContainer$Data" not in archive.read("META-INF/accesstransformer.cfg").decode():
        raise SystemExit("Missing palette AT")
    if "ScientificUniformPaletteMixin" not in json.loads(archive.read("geolab.mixins.json"))["mixins"]:
        raise SystemExit("Missing palette mixin")
    for language in ("zh_cn", "en_us"):
        if "geolab.terrain_config.native_fill" not in json.loads(archive.read(f"assets/geolab/lang/{language}.json")):
            raise SystemExit("Missing in-game option label")

runs, evidence = {}, [engine_log]
for name, native in (("ui-v3-native-20261007-b", True), ("ui-v3-off-20261007-b", False)):
    trial = root / "run-chunk-throughput-probe/trials" / name
    result_path = trial / "throughput-result.json"
    result = json.loads(result_path.read_text())
    if (result["product_sha256"] != sha or result.get("failure") is not None
            or result["send_ready_targets"] != 128 or result["fresh_noise_targets"] != 128
            or result["acceptance"] is not False or result["dedicated_rocks_selected"] is not True
            or result["native_enabled"] != native or result["world_native_fill_choice"] != native
            or result["legacy_jvm_native_fill"] == native):
        raise SystemExit("Stale/incomplete/wrong saved-choice world trial: " + name)
    trial_log = trial / "logs/latest.log"
    line_marker = "SCIENTIFIC_NATIVE_FILL_APPLIED" if native else "SCIENTIFIC_NATIVE_FILL_DISABLED"
    if not any(line_marker in line and "source=world_setting" in line for line in trial_log.read_text(encoding="utf-8").splitlines()):
        raise SystemExit("Saved choice did not actually select execution path: " + name)
    summary_path = trial / "throughput-jfr-summary.json"
    summary = json.loads(summary_path.read_text())
    if summary["run"] != name or summary["started_at"] != result["started_at"]:
        raise SystemExit("Wrong JFR interval: " + name)
    runs[name] = result
    evidence.extend((result_path, summary_path, trial_log))
baseline_path = root / "docs/feedback/evidence/P0-20261007/uniform-section/uniform-v3-native-20261007-a-result.json"
baseline = json.loads(baseline_path.read_text())
for result in runs.values():
    if (result["profile"] != baseline["profile"]
            or result["semantic_block_and_height_hashes"] != baseline["semantic_block_and_height_hashes"]
            or result["dedicated_rock_blocks_after_timed_interval"] != baseline["dedicated_rock_blocks_after_timed_interval"]):
        raise SystemExit("Execution setting changed scientific profile or final content")
evidence.append(baseline_path)

base = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
out = root.parents[1] / "dist" / f"GeoLab-{version}-in-game-option-{base[:7]}"
zip_path = Path(str(out) + ".zip")
if out.exists() or zip_path.exists():
    raise SystemExit("Refusing to overwrite frozen package")
readme = root / "docs/PLAYTEST_0.3.8_6_ZH.md"
report = root / "docs/feedback/NATIVE_FILL_UI_2026-10-07.md"
if not readme.is_file() or not report.is_file():
    raise SystemExit("Version documentation missing")
out.mkdir(parents=True)
shutil.copy2(jar, out / jar.name)
shutil.copy2(readme, out / "README-试玩与速度.md")
shutil.copy2(report, out / "verification-report.md")
verification = out / "verification"
verification.mkdir()
for source in evidence:
    name = (source.parent.parent.name + "-engine.log" if source.name == "latest.log"
            else source.parent.name + "-" + source.name)
    dest = verification / name
    if dest.exists():
        raise SystemExit("Evidence filename collision")
    shutil.copy2(source, dest)
    if hashlib.sha256(dest.read_bytes()).digest() != hashlib.sha256(source.read_bytes()).digest():
        raise SystemExit("Evidence copy differs")
(out / "local-repair.patch").write_bytes(subprocess.check_output(["git", "diff", "--binary", "HEAD"], cwd=root))
changed = subprocess.check_output(["git", "diff", "--name-only", "HEAD"], cwd=root, text=True).splitlines()
untracked = subprocess.check_output(["git", "ls-files", "--others", "--exclude-standard"], cwd=root, text=True).splitlines()
hashes = {}
for name in sorted(set(changed + [p for p in untracked if p.startswith(("src/", "docs/feedback/", "docs/PLAYTEST_", "tools/package-"))])):
    source = root / name
    if not source.is_file():
        continue
    dest = out / "source-overrides" / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(source, dest)
    hashes[name] = hashlib.sha256(dest.read_bytes()).hexdigest()
receipt.update({"packaged_at": datetime.now().astimezone().isoformat(), "git_base_commit": base,
                "local_uncommitted_repair": True, "source_override_sha256": hashes,
                "native_default": False, "native_in_game_choice": True, "jvm_argument_required": False,
                "saved_choice_precedence_verified": True, "profile_and_final_content_unchanged": True,
                "engine_codec_verified": True, "client_ui_clicked": False, "world_save_reopen_verified": False,
                "sustained_elytra_32_chunk_acceptance": False, "terrain_water_remediation_complete": False,
                "world_trials": {name: {key: r[key] for key in ("native_enabled", "world_native_fill_choice",
                    "legacy_jvm_native_fill", "elapsed_ms", "target_ready_per_second", "tick_p95_ms", "tick_max_ms")}
                    for name, r in runs.items()}})
(out / "artifact-receipt.json").write_text(json.dumps(receipt, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
files = sorted(p for p in out.rglob("*") if p.is_file())
(out / "SHA256SUMS.txt").write_text("".join(f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.relative_to(out).as_posix()}\n" for p in files), encoding="utf-8")
with zipfile.ZipFile(zip_path, "x", compression=zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(out.rglob("*")):
        if path.is_file():
            archive.write(path, path.relative_to(out.parent))
with zipfile.ZipFile(zip_path) as archive:
    if archive.testzip() is not None or hashlib.sha256(archive.read(out.name + "/" + jar.name)).hexdigest() != sha:
        raise SystemExit("Distribution readback failed")
zip_sha = hashlib.sha256(zip_path.read_bytes()).hexdigest()
Path(str(zip_path) + ".sha256").write_text(f"{zip_sha}  {zip_path.name}\n", encoding="utf-8")
print(json.dumps({"directory": str(out), "zip": str(zip_path), "jar_sha256": sha, "zip_sha256": zip_sha}, ensure_ascii=False))
