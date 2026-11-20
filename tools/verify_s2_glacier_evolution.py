#!/usr/bin/env python3
"""Fresh pure-Java verification for S2 inherited glacier evolution; no Minecraft runtime."""

from __future__ import annotations

import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import time
from verify_v5_model import MAIN_SOURCES


ROOT = Path(__file__).resolve().parents[1]
MAIN_ROOT = ROOT / "src/main/java"
TEST_ROOT = ROOT / "src/test/java"
NEW_TEST = TEST_ROOT / "com/geolab/worldgen/v5/S2InheritedGlacierEvolutionTest.java"
NATURAL_TEST = TEST_ROOT / "com/geolab/worldgen/natural/SparseGlacialHistoryTest.java"
LAND_TEST = TEST_ROOT / "com/geolab/worldgen/v5/S2OpenLandGlacierEvolutionTest.java"
NATURAL_LAND_TEST = TEST_ROOT / "com/geolab/worldgen/natural/SparseGlacialLandMarginTest.java"
BASE = ROOT / "work/s2-glacier-evolution"
COMPILE_TIMEOUT_SECONDS = 120
TEST_TIMEOUT_SECONDS = 45


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def relative(path: Path) -> str:
    return path.resolve().relative_to(ROOT.resolve()).as_posix()


def candidate_sources() -> list[Path]:
    # Production sources are transitive javac candidates; all four executed tests are explicit candidates.
    return sorted([*MAIN_ROOT.rglob("*.java"), NEW_TEST, NATURAL_TEST, LAND_TEST, NATURAL_LAND_TEST], key=relative)


def parsed_sources(verbose_log: str, candidates: list[Path]) -> tuple[list[Path], list[str]]:
    parsing_lines = [line for line in verbose_log.splitlines() if "parsing started" in line]
    matched: set[Path] = set()
    unmatched: list[str] = []
    forms = []
    for source in candidates:
        root = MAIN_ROOT if source.is_relative_to(MAIN_ROOT) else TEST_ROOT
        suffix = source.relative_to(root).as_posix()
        forms.append((source, source.resolve().as_posix(), root.resolve().as_posix() + ":" + suffix, suffix))
    for line in parsing_lines:
        normalized = line.replace("\\", "/")
        line_matches: list[Path] = []
        for source, absolute, sourcepath_form, suffix in forms:
            if absolute in normalized or sourcepath_form in normalized:
                line_matches.append(source)
        if not line_matches:
            # DirectoryFileObject formatting can omit the source root; package suffix is still unique here.
            suffix_matches = [source for source, _, _, suffix in forms if suffix in normalized]
            line_matches = suffix_matches
        if len(line_matches) == 1:
            matched.add(line_matches[0])
        else:
            unmatched.append(line)
    return sorted(matched, key=relative), unmatched


def run_command(argv: list[str], log: Path, timeout: int) -> dict[str, object]:
    started = time.monotonic()
    timed_out = False
    error = None
    try:
        completed = subprocess.run(
            argv,
            cwd=ROOT,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
            check=False,
        )
        output = completed.stdout
        exit_code = completed.returncode
    except subprocess.TimeoutExpired as failure:
        timed_out = True
        partial = failure.stdout or b""
        if isinstance(partial, bytes):
            partial = partial.decode("utf-8", errors="replace")
        output = partial + "\nTIMEOUT after %d seconds\n" % timeout
        exit_code = -1
    except OSError as failure:
        output = "OS ERROR: %s\n" % failure
        exit_code = -1
        error = repr(failure)
    duration = time.monotonic() - started
    log.write_text(output, encoding="utf-8")
    return {
        "argv": argv,
        "exit_code": exit_code,
        "duration_seconds": round(duration, 6),
        "timeout_seconds": timeout,
        "timed_out": timed_out,
        "error": error,
        "log": log.name,
    }


def main() -> int:
    BASE.mkdir(parents=True, exist_ok=True)
    run = Path(tempfile.mkdtemp(prefix="run-", dir=BASE))
    classes = run / "classes"
    classes.mkdir()

    candidates = candidate_sources()
    before = {relative(source): digest(source) for source in candidates}
    explicit = [ROOT / name for name in MAIN_SOURCES] + [
        MAIN_ROOT / "com/geolab/worldgen/natural/SparseGlacialHistory.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2InheritedRelief.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2InheritedGlacierEvolution.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2GlacierClimate.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/climate/L7ClimateFields.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/climate/TriCellAtmosphericCirculation.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/climate/RossbyWavePerturbation.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/climate/ElevationMappingMatrix.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/climate/PlanetaryCoordinateSystem.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2DeglaciatedGround.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2ValleyFloorFill.java",
        MAIN_ROOT / "com/geolab/worldgen/v5/S2WeatheringHistory.java",
        NEW_TEST, NATURAL_TEST, LAND_TEST, NATURAL_LAND_TEST,
    ]
    compile_argv = [
        "javac", "-J-Xmx512m", "-J-Duser.language=en", "-J-Duser.country=US",
        "-verbose", "-proc:none", "-encoding", "UTF-8", "-implicit:none",
        "-classpath", str(classes), "-sourcepath", str(MAIN_ROOT), "-d", str(classes),
        *map(str, explicit),
    ]
    commands: list[dict[str, object]] = []
    compile_result = run_command(compile_argv, run / "00-javac.log", COMPILE_TIMEOUT_SECONDS)
    commands.append(compile_result)

    compile_log = (run / "00-javac.log").read_text(encoding="utf-8")
    parsed, unmatched = parsed_sources(compile_log, candidates)
    if compile_result["exit_code"] == 0:
        java_common = ["java", "-Xms16m", "-Xmx256m", "-XX:ActiveProcessorCount=2",
                       "-cp", str(classes)]
        commands.append(run_command(
            [*java_common, "com.geolab.worldgen.v5.S2InheritedGlacierEvolutionTest"],
            run / "01-s2-inherited-glacier-evolution-test.log", TEST_TIMEOUT_SECONDS,
        ))
        commands.append(run_command(
            [*java_common, "com.geolab.worldgen.natural.SparseGlacialHistoryTest"],
            run / "02-sparse-glacial-history-test.log", TEST_TIMEOUT_SECONDS,
        ))
        commands.append(run_command(
            [*java_common, "com.geolab.worldgen.v5.S2OpenLandGlacierEvolutionTest"],
            run / "03-s2-open-land-glacier-evolution-test.log", TEST_TIMEOUT_SECONDS,
        ))
        commands.append(run_command(
            [*java_common, "com.geolab.worldgen.natural.SparseGlacialLandMarginTest"],
            run / "04-sparse-glacial-land-margin-test.log", TEST_TIMEOUT_SECONDS,
        ))

    # Final hashes follow all four test processes, so source drift during tests is visible.
    final_hashes = {relative(source): digest(source) for source in candidates}
    changed = sorted(path for path, hash_before in before.items() if final_hashes.get(path) != hash_before)
    parsed_evidence = [
        {
            "path": relative(source),
            "sha256_before_compile": before[relative(source)],
            "sha256_after_all_tests": final_hashes[relative(source)],
            "unchanged": before[relative(source)] == final_hashes[relative(source)],
        }
        for source in parsed
    ]
    candidate_manifest = json.dumps(before, sort_keys=True, separators=(",", ":")).encode("utf-8")

    explicit_parsed = {relative(source) for source in parsed}
    expected_explicit = {relative(source) for source in explicit}
    passed = (
        len(commands) == 5
        and all(command["exit_code"] == 0 for command in commands)
        and expected_explicit.issubset(explicit_parsed)
        and not unmatched
        and not changed
    )
    report = {
        "schema": "s2-glacier-evolution-verification-v1",
        "run_directory": str(run),
        "minecraft_tested": False,
        "limits": {
            "javac_heap": "512m",
            "test_heap": "256m",
            "active_processors": 2,
            "compile_timeout_seconds": COMPILE_TIMEOUT_SECONDS,
            "test_timeout_seconds": TEST_TIMEOUT_SECONDS,
        },
        "candidate_source_count": len(before),
        "candidate_hash_manifest_sha256_before_compile": hashlib.sha256(candidate_manifest).hexdigest(),
        "parsed_sources": parsed_evidence,
        "unmatched_javac_parsing_lines": unmatched,
        "candidate_sources_changed_during_run": changed,
        "commands": commands,
        "passed": passed,
    }
    results = run / "results.json"
    results.write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")

    for command in commands:
        print("argv=" + json.dumps(command["argv"], ensure_ascii=False))
        print("exit_code=%s duration_seconds=%s log=%s" %
              (command["exit_code"], command["duration_seconds"], command["log"]))
        log_text = (run / str(command["log"])).read_text(encoding="utf-8")
        if command["exit_code"] != 0:
            print(log_text[-12000:], end="" if log_text.endswith("\n") else "\n")
    print("parsed_sources=%d changed_sources=%d unmatched_parsing_lines=%d minecraft_tested=false" %
          (len(parsed), len(changed), len(unmatched)))
    print(results)
    return 0 if passed else 1


if __name__ == "__main__":
    raise SystemExit(main())
