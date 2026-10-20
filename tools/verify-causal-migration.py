#!/usr/bin/env python3
"""Compile/run the focused pure-Java migration contracts using real sources.

Minecraft/NeoForge/native bootstrap and game acceptance are separate checks.
This runner neither downloads dependencies nor supplies engine stand-ins.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import time
import uuid


MAINS = (
    "com.geolab.worldgen.SeededV4KernelBoundaryTest",
    "com.geolab.worldgen.natural.NaturalTerrainFieldEquivalenceTest",
    "com.geolab.worldgen.natural.GlobalPrimalNaturalHistoryTest",
    "com.geolab.worldgen.natural.GlobalPrimalSourceTraceTest",
    "com.geolab.worldgen.natural.GlobalPrimalSedimentSurfaceTest",
    "com.geolab.worldgen.causal.CausalNativeRepresentationTest",
    "com.geolab.worldgen.causal.CausalWorldManifestTest",
    "com.geolab.worldgen.causal.CausalPrimalGeologicalSourceTest",
    "com.geolab.worldgen.causal.CausalWorldParentExecutorTest",
    "com.geolab.worldgen.causal.CausalJointCapabilityCompilerTest",
    "com.geolab.worldgen.causal.CausalJointCapabilityExpansionTest",
    "com.geolab.worldgen.causal.CausalSourceOccupancyAlignmentTest",
)


def inventory(root: Path) -> dict[str, str]:
    paths = [*root.glob("src/**/*.java"), root / "build.gradle", root / "settings.gradle",
             root / "gradle.properties", Path(__file__).resolve()]
    return {path.relative_to(root).as_posix(): hashlib.sha256(path.read_bytes()).hexdigest()
            for path in sorted(paths) if path.is_file()}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java-home", type=Path)
    parser.add_argument("--run-id", default=uuid.uuid4().hex)
    parser.add_argument("--timeout", type=int, default=120)
    args = parser.parse_args()
    if not args.run_id or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-" for c in args.run_id):
        parser.error("run-id must contain only letters, digits, underscore or hyphen")
    if args.timeout < 1:
        parser.error("timeout must be positive")
    root = Path(__file__).resolve().parents[1]
    directory = root / "work" / "causal-migration-validation" / args.run_id
    directory.mkdir(parents=True, exist_ok=False)
    executable_suffix = ".exe" if os.name == "nt" else ""
    java = str(args.java_home / "bin" / ("java" + executable_suffix)) if args.java_home else shutil.which("java")
    javac = str(args.java_home / "bin" / ("javac" + executable_suffix)) if args.java_home else shutil.which("javac")
    if not java or not javac:
        parser.error("Java25 JDK required; pass --java-home")
    before = inventory(root)
    (directory / "before.json").write_text(json.dumps(before, indent=2) + "\n", encoding="utf-8")
    report = {"scope": "focused_real_source_pure_java", "native_engine_validation": False,
              "minecraft_save_reopen": False, "production_migration_complete": False, "tests": []}
    failure = None
    try:
        version = subprocess.run([java, "-version"], cwd=root, capture_output=True, text=True, timeout=30)
        (directory / "java-version.log").write_text(version.stdout + version.stderr, encoding="utf-8")
        if version.returncode or 'version "25.' not in version.stdout + version.stderr:
            raise RuntimeError("A Java25 JDK is required; see java-version.log")
        classes = directory / "classes"
        classes.mkdir()
        command = [javac, "-encoding", "UTF-8", "-d", str(classes), "-sourcepath",
                   os.pathsep.join(("src/main/java", "src/test/java"))]
        command += ["src/test/java/" + name.replace(".", "/") + ".java" for name in MAINS]
        with (directory / "compile.log").open("wb") as output:
            compiled = subprocess.run(command, cwd=root, stdout=output, stderr=subprocess.STDOUT, timeout=args.timeout)
        if compiled.returncode:
            raise RuntimeError("Focused source compilation failed; see compile.log")
        for name in MAINS:
            started = time.monotonic()
            log = directory / (name.rsplit(".", 1)[-1] + ".log")
            with log.open("wb") as output:
                result = subprocess.run([java, "-Xmx1G", "-cp", str(classes), name], cwd=root,
                                        stdout=output, stderr=subprocess.STDOUT, timeout=args.timeout)
            report["tests"].append({"main": name, "exit_code": result.returncode,
                                    "elapsed_seconds": time.monotonic() - started, "log": log.name})
            print(f"{name}: {'PASS' if result.returncode == 0 else 'FAIL'}", flush=True)
            if result.returncode:
                raise RuntimeError(f"Contract failed: {name}; see {log.name}")
    except (RuntimeError, OSError, subprocess.TimeoutExpired) as error:
        failure = str(error)
    after = inventory(root)
    (directory / "after.json").write_text(json.dumps(after, indent=2) + "\n", encoding="utf-8")
    report["frozen_source_paths"] = len(before)
    report["source_inventory_unchanged"] = before == after
    if before != after:
        failure = "Source inventory changed during validation"
    report["failure"] = failure
    report["passed"] = failure is None
    (directory / "summary.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"Evidence: {directory.relative_to(root)}", flush=True)
    if failure:
        print(failure, flush=True)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
