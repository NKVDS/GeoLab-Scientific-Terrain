"""Read-only H2 preflight for the isolated r7 save; never measures load speed.

The current QA permit can open only the 8192 recipe. This inventories existing
evidence and sampled saved chunks without starting Minecraft or writing saves.
"""
from __future__ import annotations

import gzip
import hashlib
import json
import sys
from pathlib import Path

sys.dont_write_bytecode = True
from read_saved_column import Nbt, read_chunk


ROOT = Path(__file__).resolve().parents[1]
QA_ROOT = ROOT / "run-tall-world-probe"
WORLD = QA_ROOT / "geolab-tall-world-probe-20260925-r7"
EVIDENCE = QA_ROOT / "qa-evidence" / "r7"
STATIONS = ((0, 0), (1, 0), (-1, -1))
JARS = {
    "product": ROOT / "build" / "libs" / "geolab-0.3.5-playtest.1.jar",
    "harness": ROOT / "build" / "qa-harness" / "geolab-tall-qa-1.jar",
}


def isolated_file(path: Path) -> Path:
    """Reject a link anywhere beneath the fixed workspace root."""
    relative = path.relative_to(ROOT)
    cursor = ROOT
    if cursor.is_symlink():
        raise ValueError("Workspace root is a symlink")
    for part in relative.parts:
        cursor = cursor / part
        if cursor.is_symlink():
            raise ValueError(f"Isolated evidence path is a symlink: {cursor}")
    if not path.is_file():
        raise FileNotFoundError(path)
    return path


def properties(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for line in isolated_file(path).read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith(("#", "!")):
            continue
        key, separator, value = line.partition("=")
        if not separator or not key or key in values:
            raise ValueError(f"Invalid or duplicate property in {path}: {line}")
        values[key] = value
    return values


def file_hash(path: Path) -> str:
    digest = hashlib.sha256()
    with isolated_file(path).open("rb") as source:
        while chunk := source.read(1024 * 1024):
            digest.update(chunk)
    return digest.hexdigest()


def saved_level_name() -> str:
    compressed = isolated_file(WORLD / "level.dat").read_bytes()
    if len(compressed) > 8 * 1024 * 1024:
        raise ValueError("level.dat exceeds preflight input bound")
    raw = gzip.decompress(compressed)
    if len(raw) > 32 * 1024 * 1024:
        raise ValueError("level.dat exceeds expanded input bound")
    nbt = Nbt(raw)
    if nbt.number("B") != 10:
        raise ValueError("level.dat root is not a compound")
    nbt.text()
    return nbt.payload(10)["Data"]["LevelName"]


def inspect_chunk(cx: int, cz: int) -> dict:
    region = WORLD / "dimensions" / "minecraft" / "overworld" / "region"
    path = region / f"r.{cx // 32}.{cz // 32}.mca"
    chunk = read_chunk(isolated_file(path), cx, cz)
    sections = chunk.get("sections", [])
    palettes = set()
    for section in sections:
        states = section.get("block_states", {})
        palettes.update(state["Name"] for state in states.get("palette", []))
    return {
        "chunk": [cx, cz],
        "status": chunk.get("Status"),
        "saved_sections": len(sections),
        "saved_section_y_span": [min(s["Y"] for s in sections), max(s["Y"] for s in sections)] if sections else None,
        "palette_membership_only": sorted(palettes),
    }


def report() -> dict:
    blockers = []
    version = properties(ROOT / "gradle.properties")
    if (version.get("minecraft_version"), version.get("neo_version")) != ("26.2", "26.2.0.76"):
        blockers.append("Pinned Minecraft/NeoForge versions changed; re-audit this preflight")
    receipts = {phase: properties(EVIDENCE / f"{phase}.txt") for phase in ("fresh", "reopen")}
    for phase, receipt in receipts.items():
        if receipt.get("phase") != phase or receipt.get("scope") != "isolated_actual_8192_serverlevel":
            blockers.append(f"r7 {phase} receipt is not the expected isolated 8192 run")
        if "performance" not in receipt.get("not_proven", "").split(","):
            blockers.append(f"r7 {phase} receipt no longer explicitly excludes performance")
    if (receipts["fresh"].get("product_sha256") != receipts["reopen"].get("product_sha256")
            or receipts["fresh"].get("harness_sha256") != receipts["reopen"].get("harness_sha256")):
        blockers.append("r7 fresh and reopen receipts do not share JAR identities")

    current_jars = {}
    for kind, path in JARS.items():
        if path.exists():
            current_jars[kind] = file_hash(path)
            if current_jars[kind] != receipts["fresh"].get(kind + "_sha256"):
                blockers.append(f"Current {kind} JAR differs from the r7 receipts")
        else:
            current_jars[kind] = None
            blockers.append(f"Current {kind} JAR is not present")

    name = saved_level_name()
    if name != WORLD.name:
        blockers.append("Saved level name is not the isolated r7 world")
    chunks = [inspect_chunk(*coords) for coords in STATIONS]
    if any(chunk["status"] != "minecraft:full" for chunk in chunks):
        blockers.append("A sampled r7 chunk is not saved at FULL status")
    blockers += [
        "No live 6144 world/QA permit exists: current bound tuple and permit are exact-8192 only",
        "r7 receipts contain no per-chunk disk-read/load latency or generation split",
        "r7 forced chunks and natural columns are not four controlled H2 material fixtures",
    ]
    return {
        "purpose": "H2 read-only preflight, NOT a runtime measurement or release gate",
        "minecraft": version.get("minecraft_version"),
        "neoforge": version.get("neo_version"),
        "saved_world": str(WORLD),
        "saved_level_name": name,
        "receipt_jar_sha256": {
            kind: receipts["fresh"].get(kind + "_sha256") for kind in JARS
        },
        "current_jar_sha256": current_jars,
        "sampled_saved_chunks": chunks,
        "measurement_performed": False,
        "8192_vs_6144_comparison_available": False,
        "h2_performance_certified": False,
        "blockers": blockers,
    }


if __name__ == "__main__":
    print(json.dumps(report(), indent=2, ensure_ascii=True))
