#!/usr/bin/env python3
"""Compile and run actual V5 model tests without Minecraft, dependencies or stubs.

Uses a fresh output directory and real repository sources. This limited suite
checks numerical scenes, snow, archives and continuation, not native adapters,
Mixin integration, Java25/NeoForge product compilation or client behavior.
"""
import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parent.parent

MAIN_SOURCES = [
    "src/main/java/com/geolab/worldgen/natural/SedimentDiffusionFlux.java",
    "src/main/java/com/geolab/worldgen/natural/CoverLimitedWeathering.java",
    "src/main/java/com/geolab/worldgen/geology/GeologicalHistory.java",
    "src/main/java/com/geolab/worldgen/height/TallWorldSpec.java",
    "src/main/java/com/geolab/worldgen/natural/NaturalDigests.java",
    "src/main/java/com/geolab/worldgen/natural/SparseDryBedrockSlopeFailure.java",
    "src/main/java/com/geolab/worldgen/natural/SparseHistoryReconstruction.java",
    "src/main/java/com/geolab/worldgen/natural/SparseLandscapeEvolution.java",
    "src/main/java/com/geolab/worldgen/natural/SparseProcessChronology.java",
    "src/main/java/com/geolab/worldgen/natural/SparseRegolithProduction.java",
    "src/main/java/com/geolab/worldgen/natural/SparseSingleBasinReservoir.java",
    "src/main/java/com/geolab/worldgen/natural/SparseTalusRelaxation.java",
    "src/main/java/com/geolab/worldgen/performance/PlanningCancellation.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1Archive.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1BlockColumn.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1BlockMapper.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1BufferedRidgeSaddle.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1Checks.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1DebrisFeatureWitness.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1FailureProvenance.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1DebrisCorridor.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1DrainageConstrainedMainProfile.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1FinalWater.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1FootSlopePostprocess.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedHangingValley.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedMainProfile.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedOpenHollow.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedRidgeSaddle.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedRockSill.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedTributaries.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedValleyShoulders.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1InheritedWeakBand.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1HeterogeneousFailureLayer.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1Lithology.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1ObservationSearch.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1Part1Field.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1PlayableContinuation.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1ProductionAdmission.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1RaisedRidgeSaddle.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1Scene.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1SceneGenerator.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1SceneRequest.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1SnowSnapshot.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1TalusRouteCompiler.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1ValleyFillTransport.java",
    "src/main/java/com/geolab/worldgen/v5/V5S1WorldAccess.java",
    "src/main/java/com/geolab/worldgen/v5/V5S2PaleoGlacierChecks.java",
    "src/main/java/com/geolab/worldgen/v5/V5S2PaleoGlacierScene.java",
    "src/main/java/com/geolab/worldgen/natural/SparseFinalHydrology.java",
    "src/main/java/com/geolab/worldgen/natural/SparseFinalWaterVoxelPlan.java",
    "src/main/java/com/geolab/worldgen/metre/StagedMetrePatch.java"
]

TESTS = [
    "V5S1ArchivePreflightTest",
    "V5S1PreparedArchiveTest",
    "V5S1FiniteBedrockLayerTest",
    "V5S1FiniteSourceFillTest",
    "V5S1HeterogeneousFailureLayerTest",
    "V5S1HeterogeneousSnowSceneTest",
    "V5S1ExpandedDrainingSceneTest",
    "V5S1DryWaterBindingTest",
    "V5S1FailureProvenanceTest",
    "V5S1DebrisCorridorTest",
    "V5S1PlayableContinuationTest",
    "V5S1ShelteredSnowSceneTest",
    "V5S1ShelteredSnowTest",
    "V5S1SnowSnapshotTest"
]

def _hashes(paths):
    return {str(path.relative_to(ROOT)).replace("\\", "/"):
            hashlib.sha256(path.read_bytes()).hexdigest() for path in paths}


def _run(command, log_path, timeout, cwd):
    started = time.monotonic()
    with log_path.open("w", encoding="utf-8") as log:
        try:
            result = subprocess.run(command, cwd=cwd, stdout=log, stderr=subprocess.STDOUT,
                                    timeout=timeout, check=False)
            code, status = result.returncode, "finished"
        except subprocess.TimeoutExpired:
            log.write("\nRunner timeout exceeded.\n")
            code, status = 124, "timeout"
        except OSError as failure:
            log.write(f"{type(failure).__name__}: {failure}\n")
            code, status = 126, "execution_error"
    return {"command": command, "exit": code, "status": status,
            "seconds": round(time.monotonic() - started, 3), "log": str(log_path)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", default="java", help="Java 21+ executable with compiler module")
    parser.add_argument("--work-dir", type=Path, default=ROOT / "work/v5-model-verification")
    parser.add_argument("--timeout-seconds", type=int, default=180, help="Per-command timeout")
    args = parser.parse_args()
    if args.timeout_seconds < 1:
        parser.error("Timeout must be positive")
    args.work_dir.mkdir(parents=True, exist_ok=True)
    run_dir = Path(tempfile.mkdtemp(prefix="run-", dir=args.work_dir.resolve()))
    classes = run_dir / "classes"
    classes.mkdir()
    sources = [ROOT / name for name in MAIN_SOURCES]
    sources += [ROOT / f"src/test/java/com/geolab/worldgen/v5/{name}.java" for name in TESTS]
    missing = [str(path) for path in sources if not path.is_file()]
    if missing:
        parser.error("Missing source files: " + ", ".join(missing))
    before = _hashes(sources)
    command = [args.java, "-m", "jdk.compiler/com.sun.tools.javac.Main", "-source", "21",
               "-target", "21", "-encoding", "UTF-8", "-proc:none", "-implicit:none",
               "-cp", str(classes), "-d", str(classes), "-sourcepath", str(ROOT / "src/main/java")]
    command += [str(path) for path in sources]
    summary = {"schema": "geolab-v5-model-verification-v1",
               "started_utc": datetime.now(timezone.utc).isoformat(),
               "scope": "actual model and prepared-archive tests; no native/Minecraft/client acceptance",
               "class_output_initially_empty": True, "stubs_or_edited_source_copies": False,
               "source_sha256": before, "tests": []}
    summary["java"] = _run([args.java, "-version"], run_dir / "java-version.log", args.timeout_seconds, run_dir)
    summary["compile"] = _run(command, run_dir / "compile.log", args.timeout_seconds, run_dir)
    print("V5 model compile exit=" + str(summary["compile"]["exit"]), flush=True)
    if summary["compile"]["exit"] == 0:
        for name in TESTS:
            result = _run([args.java, "-Xmx2g", "-cp", str(classes), "com.geolab.worldgen.v5." + name],
                          run_dir / (name + ".log"), args.timeout_seconds, ROOT)
            result["name"] = name
            text = Path(result["log"]).read_text(encoding="utf-8", errors="replace")
            result["reported_checks"] = [int(value) for value in re.findall(r"\bchecks=(\d+)", text)]
            summary["tests"].append(result)
            print(f"{name}: exit={result['exit']} checks={result['reported_checks']}", flush=True)
    after = _hashes(sources)
    summary["sources_changed_during_run"] = [name for name in before if before[name] != after[name]]
    summary["passed"] = (summary["compile"]["exit"] == 0 and len(summary["tests"]) == len(TESTS)
                         and all(result["exit"] == 0 for result in summary["tests"])
                         and not summary["sources_changed_during_run"])
    result_path = run_dir / "results.json"
    result_path.write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print("Evidence: " + str(result_path))
    return 0 if summary["passed"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
