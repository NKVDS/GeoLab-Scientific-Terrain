"""Freeze repaired playtests with final-JAR receipts and no private evidence."""
import argparse
from datetime import datetime
import gzip
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import zipfile

from verify_candidate_jar import verify

VERSION = "0.3.8-playtest.8"
SUPPORTED_VERSIONS = (VERSION, "0.3.8-playtest.9", "0.3.8-playtest.10")
TRIAL = "freeze-repair-20261007-a"
BASELINE = "terrain-remediation-20261007-a"
MATERIAL_MARKERS = (
    "SINGLETON_PACK_PROBE_OK", "NATIVE_FILL_WORLD_OPTION_OK",
    "NATIVE_FILL_SAVED_ROUTER_OK", "UNIFORM_SECTION_STORAGE_OK", "MC_SECTION_STORAGE_OK",
    "GEOLOGICAL_VALIDATION_PROBE_OK", "DEDICATED_ROCK_PALETTE_OK",
    "NATIVE_FILL_HEIGHTMAP_PROBE_OK", "ASYNC_NOISE_ENGINE_PROBE_OK",
    "SURFACE_NO_OP_RULE_PROBE_OK", "VISIBLE_SKY_FAST_PATH_OK",
    "SKY_SET_UNCHANGED_GUARD_OK", "SKY_BULK_FILL_NOTIFICATIONS_OK",
    "GEOLAB_INCIDENT_SKY_PIPELINE_OK",
)
CLIENT_MARKERS = (
    "GEOLAB_CLIENT_LIGHT_DRAIN_PROBE_OK", "GEOLAB_TALL_CLIENT_CLASS_PROBE_OK",
    "GEOLAB_TALL_CLIENT_POSITION_STATE_PROBE_OK", "GEOLAB_TALL_CLIENT_SECTIONS_PROBE_OK",
    "GEOLAB_CLIENT_STALL_WATCHDOG_CLASS_OK",
)
MATERIAL_MARKERS_9 = ("SKY_WHOLE_SOURCE_BULK_OK", "SCIENTIFIC_SKY_SOURCE_EVENTS_FML_OK")
CLIENT_MARKERS_9 = ("GEOLAB_CLIENT_LIGHT_ENQUEUE_PROBE_OK",)
MATERIAL_MARKERS_10 = ("SCIENTIFIC_CLIENT_LIGHT_DATA_OK",)
CLIENT_MARKERS_10 = ("GEOLAB_CLIENT_LIGHT_DATA_TRANSFORM_OK", "GEOLAB_CLIENT_LIGHT_PAYLOAD_PROBE_OK")
REQUIRED_MIXINS = {
    "mixins": (
        "ScientificUniformPaletteMixin", "ScientificSingletonPackMixin",
        "ScientificSingletonPackStrategyMixin", "ScientificSkyLightStorageMixin",
        "ScientificSkyLightSectionMetadataMixin", "ScientificSkyDataLayerMetadataMixin",
        "ScientificSkyLightEngineMixin", "ScientificSkyLightSourceMixin",
    ),
    "client": ("ScientificClientLightQueueAccessor", "ScientificClientLightBudgetMixin"),
}
SOURCE_SUFFIXES = {
    ".gradle", ".kts", ".properties", ".toml", ".json", ".cfg", ".xml",
    ".yaml", ".yml", ".java", ".kt", ".py", ".ps1", ".sh", ".bat", ".cmd",
}
PRIVATE_PATH = re.compile(r"(?i)(?:[a-z]:[\\/](?:users|documents and settings)[\\/]|/(?:home|users)/)")


def digest(content):
    return hashlib.sha256(content).hexdigest()


def encode_json(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def public_content(name, content):
    if PRIVATE_PATH.search(content.decode("utf-8", errors="ignore")):
        raise ValueError("Private absolute path in distributable content: " + name)
    return content


def source_allowed(name):
    path = PurePosixPath(name)
    if path.is_absolute() or ".." in path.parts:
        return False
    if any(part.startswith((".tmp", "__pycache__")) or part in {
            "tmp", "temp", "evidence", "logs", "saves", "playerdata", "world", "worlds"
    } for part in path.parts):
        return False
    if path.parts[0] == "src":
        return True
    if path.parts[0] == "tools":
        return path.suffix in SOURCE_SUFFIXES
    if name in {"gradlew", ".gitignore", ".gitattributes", ".editorconfig"}:
        return True
    if path.parts[:2] == ("gradle", "wrapper"):
        return True
    return (path.parts[0] != "docs" and path.suffix in SOURCE_SUFFIXES
            and path.parts[0] not in {"build", "run", "dist"}
            and not path.parts[0].startswith("run-"))


def require_log(path, markers, sha, final_marker, failure_markers):
    content = path.read_bytes()
    log = (gzip.decompress(content) if path.suffix == ".gz" else content).decode("utf-8")
    for marker in markers:
        if re.search(r"\b" + re.escape(marker) + r"\b", log) is None:
            raise ValueError("Missing final-product marker: " + marker)
    if any(marker in log for marker in failure_markers):
        raise ValueError("Probe failure: " + path.name)
    final_lines = [line for line in log.splitlines() if final_marker in line]
    if not final_lines or any(re.search(r"\bsha256=" + sha + r"\b", line) is None
                              for line in final_lines):
        raise ValueError("Final-product SHA marker absent/stale: " + final_marker)
    return {"product_sha256": sha, "source_log_sha256": digest(content),
            "validated_markers": list(markers), "final_marker": final_marker,
            "scope": "transformed_engine_fixture_only_not_live_client_acceptance"}


def verify_product(content):
    with zipfile.ZipFile(io.BytesIO(content)) as archive:
        mixins = json.loads(archive.read("geolab.mixins.json"))
        package = mixins["package"].replace(".", "/") + "/"
        for group, required in REQUIRED_MIXINS.items():
            for name in required:
                if name not in mixins.get(group, []):
                    raise ValueError("Unregistered repair mixin: " + name)
                if package + name + ".class" not in archive.namelist():
                    raise ValueError("Missing repair mixin class: " + name)
        if "com/geolab/client/ScientificClientStallWatchdog.class" not in archive.namelist():
            raise ValueError("Client stall watchdog absent")
        for language in ("zh_cn", "en_us"):
            labels = json.loads(archive.read(f"assets/geolab/lang/{language}.json"))
            for name in ("native_fill", "terrain_remediation"):
                if "geolab.terrain_config." + name not in labels:
                    raise ValueError("Missing terrain choice label: " + name)


def verify_trial(result, summary, baseline, sha, trial_name=TRIAL):
    expected = {"run": trial_name, "product_sha256": sha, "send_ready_targets": 128,
                "fresh_noise_targets": 128, "target_chunks": 128, "acceptance": False,
                "dedicated_rocks_selected": True, "native_enabled": True,
                "world_native_fill_choice": True, "legacy_jvm_native_fill": False,
                "singleton_pack_selected": True, "terrain_remediation_selected": True,
                "jfr_enabled": True}
    if result.get("failure") is not None or any(result.get(k) != v for k, v in expected.items()):
        raise ValueError("Stale/incomplete/wrong final throughput trial")
    for key, expected_value in {"target_origin_x": 8, "target_origin_z": 8,
                                "target_width": 16, "target_depth": 8}.items():
        if result.get(key, expected_value) != expected_value:
            raise ValueError("Main parity trial must use the baseline origin8,8 rectangle")
    if any(summary.get(k) != result[k] for k in ("run", "started_at", "finished_at")):
        raise ValueError("Final JFR interval mismatch")
    if not isinstance(summary.get("execution_samples"), int) or summary["execution_samples"] <= 0:
        raise ValueError("No JFR execution samples")
    if not isinstance(summary.get("categories"), dict) or not summary["categories"]:
        raise ValueError("Missing JFR sample categories")
    if (any(not isinstance(value, int) or value < 0 for value in summary["categories"].values())
            or sum(summary["categories"].values()) != summary["execution_samples"]):
        raise ValueError("JFR sample category totals differ")
    if summary.get("product_sha256", sha) != sha:
        raise ValueError("JFR product SHA differs")
    old_sha = baseline.get("product_sha256", "")
    if (baseline.get("run") != BASELINE or not re.fullmatch(r"[0-9a-f]{64}", old_sha)
            or old_sha == sha or baseline.get("send_ready_targets") != 128
            or baseline.get("fresh_noise_targets") != 128
            or baseline.get("terrain_remediation_selected") is not True
            or baseline.get("world_native_fill_choice") is not True
            or baseline.get("dedicated_rocks_selected") is not True
            or baseline.get("failure") is not None):
        raise ValueError("Invalid playtest.7 terrain-remediation baseline")
    hashes = result.get("semantic_block_and_height_hashes")
    if not isinstance(hashes, dict) or len(hashes) != 128:
        raise ValueError("Missing 128-target semantic hashes")
    if any(not re.fullmatch(r"[0-9a-f]{64}", value) for value in hashes.values()):
        raise ValueError("Invalid semantic hash")
    for key in ("profile", "semantic_block_and_height_hashes",
                "dedicated_rock_blocks_after_timed_interval"):
        if key not in result or result[key] != baseline.get(key):
            raise ValueError("Freeze repair changed scientific terrain content: " + key)
    return {"baseline_run": BASELINE, "baseline_product_sha256": old_sha,
            "final_product_sha256": sha, "target_count": len(hashes),
            "semantic_hash_manifest_sha256": digest(json.dumps(hashes, sort_keys=True).encode("utf-8")),
            "profile_equal": True, "block_and_height_hashes_equal": True,
            "dedicated_rock_counts_equal": True, "scope": "same_seeded_QA_targets_not_user_world"}


def git_paths(root, arguments):
    return subprocess.check_output(["git", *arguments, "-z"], cwd=root).decode("utf-8").split("\0")[:-1]


def safe_name(value):
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9._-]{0,150}", value):
        raise ValueError("Trial/output stem must be a safe basename")
    if value.split(".", 1)[0].upper() in {"CON", "PRN", "AUX", "NUL", *(
            prefix + str(index) for prefix in ("COM", "LPT") for index in range(1, 10))}:
        raise ValueError("Reserved output/trial basename")
    return value


def supplemental_receipt(path, sha, kind):
    content = path.read_bytes()
    result = json.loads(content)
    if result.get("product_sha256") != sha:
        raise ValueError("Supplemental evidence must match the final JAR SHA")
    safe_name(result.get("run", ""))
    fields = ("run", "mode", "product_sha256", "target_chunks", "target_origin_x",
              "target_origin_z", "target_width", "target_depth", "fresh_noise_targets",
              "send_ready_targets", "native_enabled", "world_native_fill_choice",
              "legacy_jvm_native_fill", "singleton_pack_selected", "dedicated_rocks_selected",
              "terrain_remediation_selected", "elapsed_ms", "target_ready_per_second",
              "tick_samples", "tick_p95_ms", "tick_max_ms", "acceptance", "read_from_save",
              "saved_target_region_payloads_verified_after_stop", "save_reopen_proof_format")
    receipt = {key: result[key] for key in fields if key in result}
    receipt.update({"source_receipt_sha256": digest(content), "evidence_kind": kind,
                    "failure_present": result.get("failure") is not None,
                    "main_baseline_parity_or_gameplay_acceptance": False,
                    "scope": "independent_QA_trial_not_primary_128_target_parity_gate"})
    options = all(result.get(key) is True for key in (
        "native_enabled", "world_native_fill_choice", "singleton_pack_selected",
        "dedicated_rocks_selected", "terrain_remediation_selected"))
    complete = (result.get("failure") is None and options and result.get("acceptance") is False
                and result.get("target_chunks") == 128 and result.get("send_ready_targets") == 128)
    if kind == "coldboundary":
        receipt["completed_independent_fresh_trial"] = (
            complete and result.get("fresh_noise_targets") == 128
            and result.get("mode", "fresh-generation") == "fresh-generation")
    else:
        fresh_path = path.with_name("throughput-result.json")
        if path.name != "throughput-reopen-result.json" or fresh_path == path:
            raise ValueError("Reopen evidence must be its isolated throughput-reopen-result.json")
        fresh_content = fresh_path.read_bytes()
        fresh = json.loads(fresh_content)
        pairs_equal = all(key in fresh and result.get(key) == fresh[key] for key in (
            "profile", "saved_world_identity", "saved_planning_lifecycle",
            "semantic_block_and_height_hashes", "save_reopen_chunk_snapshots",
            "dedicated_rock_blocks_after_timed_interval", "target_origin_x", "target_origin_z",
            "native_enabled", "world_native_fill_choice", "singleton_pack_selected"))
        full_snapshots = all(isinstance(result.get(key), dict) and len(result[key]) == 128
                             for key in ("semantic_block_and_height_hashes", "save_reopen_chunk_snapshots"))
        baseline_bound = (result.get("baseline_receipt_sha256") == digest(fresh_content)
                          and fresh.get("product_sha256") == sha)
        fresh_complete = (fresh.get("failure") is None and fresh.get("target_chunks") == 128
                          and fresh.get("send_ready_targets") == 128
                          and fresh.get("fresh_noise_targets") == 128
                          and fresh.get("saved_target_region_payloads_verified_after_stop") is True)
        receipt.update({"paired_fresh_receipt_sha256": digest(fresh_content),
                        "saved_semantic_snapshots_equal": pairs_equal,
                        "paired_fresh_SHA_bound": baseline_bound,
                        "completed_independent_save_reopen": (
                            complete and baseline_bound and pairs_equal and full_snapshots and fresh_complete
                            and result.get("mode") == "saved-world-reopen"
                            and result.get("read_from_save") is True
                            and result.get("save_reopen_acceptance") is True
                            and result.get("saved_target_region_payloads_verified_after_stop") is True
                            and result.get("fresh_noise_targets") == 0
                            and result.get("regenerated_target_stages") == {})})
    return receipt


def package(root, doc_revision, version=VERSION, trial_name=TRIAL, output_stem=None,
            coldboundary_receipt=None, reopen_receipt=None, throughput_log=None):
    if version not in SUPPORTED_VERSIONS:
        raise ValueError("Unsupported playtest version")
    safe_name(trial_name)
    if output_stem is not None:
        safe_name(output_stem)
    if f"mod_version={version}" not in (root / "gradle.properties").read_text(encoding="utf-8"):
        raise ValueError("Wrong version for freeze-repair packager")
    jar = root / "build/libs" / f"geolab-{version}.jar"
    receipt = verify(jar, root / "build/classes/java/main", version)
    content = jar.read_bytes()
    sha = receipt["sha256"].lower()
    if digest(content) != sha:
        raise ValueError("Product changed during archive verification")
    verify_product(content)
    is_playtest10 = version == "0.3.8-playtest.10"
    is_playtest9 = version in ("0.3.8-playtest.9", "0.3.8-playtest.10")
    material_markers = MATERIAL_MARKERS + (MATERIAL_MARKERS_9 if is_playtest9 else ())
    client_markers = CLIENT_MARKERS + (CLIENT_MARKERS_9 if is_playtest9 else ())
    if is_playtest10:
        material_markers += MATERIAL_MARKERS_10
        client_markers += CLIENT_MARKERS_10
        with zipfile.ZipFile(io.BytesIO(content)) as archive:
            config = json.loads(archive.read("geolab.mixins.json"))
            for name in ("ScientificClientLightDataMixin", "ScientificClientQueuedLightPayloadMixin"):
                if name not in config.get("client", []) or "com/geolab/mixin/" + name + ".class" not in archive.namelist():
                    raise ValueError("Missing OOM repair client mixin: " + name)
        if reopen_receipt is None:
            raise ValueError("OOM repair requires an independent final-SHA save/reopen receipt")
    materials = require_log(root / "run-materials-section-verification/logs/latest.log",
                            material_markers, sha, "GEOLAB_MATERIALS_SECTION_LAUNCH_OK",
                            ("GEOLAB_MATERIALS_SECTION_FAILED",))
    client = require_log(root / "run-tall-client-class-probe/logs/latest.log", client_markers,
                         sha, "GEOLAB_TALL_CLIENT_CLASS_PROBE_OK",
                         ("GEOLAB_TALL_CLIENT_CLASS_PROBE_FAILED",))
    trial = root / "run-chunk-throughput-probe/trials" / trial_name
    result_path = trial / "throughput-result.json"
    summary_path = trial / "throughput-jfr-summary.json"
    baseline_path = root / "run-chunk-throughput-probe/trials" / BASELINE / "throughput-result.json"
    result, summary, baseline = map(read_json, (result_path, summary_path, baseline_path))
    parity = verify_trial(result, summary, baseline, sha, trial_name)
    log_path = throughput_log if throughput_log is not None else trial / "logs/latest.log"
    if log_path.resolve().parent != (trial / "logs").resolve():
        raise ValueError("Fresh throughput log must belong to the selected isolated trial")
    trial_log = require_log(log_path, (
        "GEOLAB_THROUGHPUT_TRIAL_SAVED", "source=world_setting",
        "GEOLAB_THROUGHPUT_TRIAL_FINISHED ready=128 fresh=128 targets=128",
    ), sha, "GEOLAB_THROUGHPUT_TRIAL_SAVED", ("GEOLAB_THROUGHPUT_TRIAL_FAILED",))
    base = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
    out = root.parents[1] / "dist" / (output_stem or f"GeoLab-{version}-freeze-repair-{base[:7]}")
    if doc_revision:
        out = out.with_name(out.name + f"-docs{doc_revision}")
    zip_path = Path(str(out) + ".zip")
    checksum_path = Path(str(zip_path) + ".sha256")
    if any(path.exists() for path in (out, zip_path, checksum_path)):
        raise ValueError("Refusing to overwrite frozen package")

    # Only explicit public documents and allowlisted receipts leave this workspace.
    documents = {
        "README-playtest-zh.md": root / f"docs/PLAYTEST_0.3.8_{'10' if is_playtest10 else '9' if is_playtest9 else '8'}_ZH.md",
        "verification-report.md": root / ("docs/feedback/OOM_REPAIR_2026-10-11.md" if is_playtest10 else "docs/PLAYTEST_0.3.8_9_ZH.md" if is_playtest9
                                            else "docs/feedback/FREEZE_REPAIR_2026-10-07.md"),
    }
    payload = {jar.name: content}
    for name, path in documents.items():
        payload[name] = public_content(name, path.read_bytes())
    changed = sorted(filter(source_allowed, git_paths(root, ["diff", "--name-only", "HEAD"])))
    untracked = sorted(name for name in git_paths(root, ["ls-files", "--others", "--exclude-standard"])
                       if name.startswith(("src/", "tools/")) and source_allowed(name))
    patch = (subprocess.check_output(["git", "diff", "--binary", "HEAD", "--", *changed], cwd=root)
             if changed else b"")
    payload["local-repair.patch"] = public_content("local-repair.patch", patch)
    source_hashes, deleted = {}, []
    for name in sorted(set(changed + untracked)):
        source = root / name
        if source.is_symlink():
            raise ValueError("Symlink not allowed in source overrides: " + name)
        if not source.is_file():
            if name in changed:
                deleted.append(name)
            continue
        source_content = public_content(name, source.read_bytes())
        payload["source-overrides/" + name] = source_content
        source_hashes[name] = digest(source_content)
    metrics = {key: result[key] for key in (
        "run", "product_sha256", "started_at", "finished_at", "native_enabled",
        "world_native_fill_choice", "legacy_jvm_native_fill", "dedicated_rocks_selected",
        "terrain_remediation_selected", "singleton_pack_selected", "target_chunks",
        "fresh_noise_targets", "send_ready_targets", "elapsed_ms", "target_ready_per_second",
        "tick_samples", "tick_p95_ms", "tick_max_ms", "acceptance",
    )}
    metrics.update({"scope": "128_fresh_send_ready_QA_targets_no_client_flight_acceptance",
                    "source_result_sha256": digest(result_path.read_bytes())})
    jfr = {key: summary[key] for key in ("run", "started_at", "finished_at", "execution_samples", "categories")}
    jfr.update({"product_sha256": sha, "source_summary_sha256": digest(summary_path.read_bytes()),
                "top_methods": dict(list(summary.get("top_methods", {}).items())[:15]),
                "scope": "statistical_CPU_samples_only_not_gameplay_acceptance"})
    parity["source_baseline_result_sha256"] = digest(baseline_path.read_bytes())
    for name, value in {"materials-probe.json": materials, "client-probe.json": client,
                        "throughput-log-receipt.json": trial_log, "throughput-receipt.json": metrics,
                        "jfr-summary-receipt.json": jfr, "terrain-parity-receipt.json": parity}.items():
        payload["verification/" + name] = public_content(name, encode_json(value))
    for kind, path in (("coldboundary", coldboundary_receipt), ("reopen", reopen_receipt)):
        if path is not None:
            compact = supplemental_receipt(path, sha, kind)
            if is_playtest10 and kind == "reopen" and not compact.get("completed_independent_save_reopen"):
                raise ValueError("OOM repair save/reopen evidence is incomplete")
            name = "verification/" + kind + "-receipt.json"
            payload[name] = public_content(name, encode_json(compact))
    receipt.pop("jar", None)
    receipt.update({"sha256": sha, "jar_filename": jar.name,
                    "packaged_at": datetime.now().astimezone().isoformat(), "git_base_commit": base,
                    "documentation_revision": doc_revision, "local_uncommitted_repair": True,
                    "source_override_sha256": source_hashes, "deleted_tracked_sources": deleted,
                    "source_patch_sha256": digest(patch), "registered_repair_mixins_verified": True,
                    "client_stall_watchdog_present": True, "QA_classes_in_product": False,
                    "final_SHA_engine_and_client_fixture_verified": True,
                    "scientific_terrain_semantic_parity_verified": True,
                    "raw_incident_logs_packaged": False, "private_player_or_world_data_packaged": False,
                    "client_UI_clicked": False, "live_client_frame_recovery_verified": False,
                    "world_save_reopen_verified": is_playtest10, "stutter_fix_verified": False,
                    "sustained_elytra_32_chunk_acceptance": False,
                    "terrain_water_remediation_complete": False})
    payload["artifact-receipt.json"] = public_content("artifact-receipt.json", encode_json(receipt))
    manifest = {name: digest(data) for name, data in sorted(payload.items())}
    payload["SHA256SUMS.txt"] = "".join(f"{value}  {name}\n" for name, value in manifest.items()).encode("utf-8")
    out.mkdir(parents=True, exist_ok=False)
    for name, data in payload.items():
        destination = out / name
        destination.parent.mkdir(parents=True, exist_ok=True)
        with destination.open("xb") as stream:
            stream.write(data)
        if destination.read_bytes() != data:
            raise ValueError("Distribution copy differs: " + name)
    for name, expected in source_hashes.items():
        if digest((root / name).read_bytes()) != expected:
            raise ValueError("Source changed during packaging: " + name)
    if digest(jar.read_bytes()) != sha:
        raise ValueError("Final JAR changed during packaging")
    with zipfile.ZipFile(zip_path, "x", compression=zipfile.ZIP_DEFLATED) as archive:
        for name in sorted(payload):
            archive.write(out / name, out.name + "/" + name)
    with zipfile.ZipFile(zip_path) as archive:
        if archive.testzip() is not None or len(archive.namelist()) != len(payload):
            raise ValueError("Distribution ZIP integrity/member count failed")
        for name, data in payload.items():
            if archive.read(out.name + "/" + name) != data:
                raise ValueError("Distribution ZIP readback differs: " + name)
        sums = archive.read(out.name + "/SHA256SUMS.txt").decode("utf-8").splitlines()
        for line in sums:
            expected, name = line.split("  ", 1)
            if digest(archive.read(out.name + "/" + name)) != expected:
                raise ValueError("ZIP hash manifest mismatch: " + name)
    zip_sha = digest(zip_path.read_bytes())
    with checksum_path.open("x", encoding="utf-8") as stream:
        stream.write(f"{zip_sha}  {zip_path.name}\n")
    if checksum_path.read_text(encoding="utf-8").split("  ", 1)[0] != digest(zip_path.read_bytes()):
        raise ValueError("ZIP sidecar checksum readback failed")
    return {"directory": str(out), "zip": str(zip_path), "jar_sha256": sha,
            "zip_sha256": zip_sha, "source_overrides": len(source_hashes),
            "compact_receipts_only": True, "stutter_fix_verified": False}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--doc-revision", type=int, choices=range(10), default=0)
    parser.add_argument("--version", choices=SUPPORTED_VERSIONS, default=VERSION)
    parser.add_argument("--trial", default=TRIAL)
    parser.add_argument("--output-stem")
    parser.add_argument("--coldboundary-receipt", type=Path)
    parser.add_argument("--reopen-receipt", type=Path)
    parser.add_argument("--throughput-log", type=Path)
    args = parser.parse_args()
    try:
        result = package(Path(__file__).resolve().parents[1], args.doc_revision,
                         args.version, args.trial, args.output_stem,
                         args.coldboundary_receipt, args.reopen_receipt, args.throughput_log)
    except (ValueError, OSError, KeyError, zipfile.BadZipFile) as error:
        raise SystemExit(str(error)) from error
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
