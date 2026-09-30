"""Reproducible H0 source inventory, NOT a tall-world engine certification.

Reads the pinned local Minecraft source JAR without extracting or changing it.
Known findings and heuristic candidates stay separate: a match for asLong is
not proof of block-position packing (SectionPos and ChunkPos also use longs).
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]

# id, source, evidence regex, classification. Keep classifications explicit.
RULES = (
    ("block_y_bits", "net/minecraft/core/BlockPos.java", r"PACKED_Y_LENGTH = 64 - 2", "BLOCK_KEY_BLOCKER"),
    ("position_wire_read", "net/minecraft/network/FriendlyByteBuf.java", r"BlockPos\.of\(input\.readLong\(\)\)", "BLOCK_KEY_BLOCKER"),
    ("position_wire_write", "net/minecraft/network/FriendlyByteBuf.java", r"output\.writeLong\(pos\.asLong\(\)\)", "BLOCK_KEY_BLOCKER"),
    ("section_nbt_read", "net/minecraft/world/level/chunk/storage/SerializableChunkData.java", r'getByteOr\("Y",', "STORAGE_BLOCKER"),
    ("section_nbt_write", "net/minecraft/world/level/chunk/storage/SerializableChunkData.java", r'putByte\("Y",', "STORAGE_BLOCKER"),
    ("dimension_bounds", "net/minecraft/world/level/dimension/DimensionType.java", r"Y_SIZE = \(1 << BITS_FOR_Y\) - 32", "CODEC_BLOCKER"),
    ("noise_height", "net/minecraft/world/level/levelgen/NoiseSettings.java", r'Codec\.intRange\(0, DimensionType\.Y_SIZE\)', "CODEC_BLOCKER"),
    ("light_block_queue", "net/minecraft/world/level/lighting/LightEngine.java", r"pos\.asLong\(\)", "BLOCK_KEY_BLOCKER"),
    ("light_halo", "net/minecraft/world/level/lighting/LevelLightEngine.java", r"getSectionsCount\(\) \+ 2|getMinSectionY\(\) - 1", "LIGHT_ONLY_HALO_REQUIRED"),
    ("section_key_bits", "net/minecraft/core/SectionPos.java", r"PACKED_Y_LENGTH = 20", "SECTION_KEY_WIDTH_SUFFICIENT_ONLY"),
    ("collision_visited", "net/minecraft/world/level/BlockGetter.java", r"visitedBlocks\.add\(.*\.asLong\(\)", "BLOCK_KEY_BLOCKER"),
    ("entity_visited", "net/minecraft/world/entity/Entity.java", r"visitedBlocks.*asLong", "BLOCK_KEY_BLOCKER"),
    ("path_type_cache", "net/minecraft/world/level/pathfinder/PathTypeCache.java", r"long key = pos\.asLong\(\)", "BLOCK_KEY_BLOCKER"),
    ("client_prediction", "net/minecraft/client/multiplayer/prediction/BlockStatePredictionHandler.java", r"\.asLong\(\)|BlockPos\.of\(", "BLOCK_KEY_BLOCKER"),
    ("chunk_packet_limit", "net/minecraft/network/protocol/game/ClientboundLevelChunkPacketData.java", r"TWO_MEGABYTES = 2097152", "PAYLOAD_BUDGET_REVIEW_REQUIRED"),
    ("heightmap_width", "net/minecraft/world/level/levelgen/Heightmap.java", r"chunk\.getHeight\(\) \+ 1", "DYNAMIC_WIDTH_NOT_END_TO_END_PROOF"),
    ("client_full_height", "net/minecraft/client/renderer/ViewArea.java", r"renderDistance, minSectionY, maxSectionY", "FULL_HEIGHT_ALLOCATION_REVIEW_REQUIRED"),
    ("existing_world_branch", "net/minecraft/server/Main.java", r"if \(levelDataTag != null\)", "LEGACY_LOADING_BRANCH_MUST_REMAIN_UNCHANGED"),
)

CANDIDATE_PATTERNS = {
    "explicit_block_key": re.compile(r"\bBlockPos\.(?:asLong|of|getX|getY|getZ|offset)\s*\("),
    "position_wire": re.compile(r"\b(?:readBlockPos|writeBlockPos)\s*\("),
    "explicit_section_key": re.compile(r"\bSectionPos\.(?:asLong|of|x|y|z|offset)\s*\("),
    "unresolved_instance_long": re.compile(r"\.asLong\s*\("),
}


def source_matches(text: str, pattern: str) -> list[dict]:
    regex = re.compile(pattern)
    return [{"line": i, "source": line.strip()} for i, line in enumerate(text.splitlines(), 1)
            if regex.search(line)]


def audit(jar: Path) -> dict:
    with jar.open("rb") as source:
        digest = hashlib.file_digest(source, "sha256").hexdigest()
    with ZipFile(jar) as archive:
        sources = {name: archive.read(name).decode("utf-8") for name in sorted(archive.namelist())
                   if name.endswith(".java")}
    source_digest = hashlib.sha256()
    for name, text in sources.items():
        source_digest.update(name.encode("utf-8") + b"\x00")
        source_digest.update("\n".join(text.splitlines()).encode("utf-8") + b"\x00")
    findings = []
    for key, path, pattern, classification in RULES:
        matches = source_matches(sources.get(path, ""), pattern)
        findings.append({"id": key, "file": path, "classification": classification,
                         "status": "SOURCE_OBSERVED" if matches else "SOURCE_DRIFT_REVIEW_REQUIRED",
                         "evidence": matches})
    candidates = []
    for path, text in sources.items():
        for number, line in enumerate(text.splitlines(), 1):
            labels = [label for label, pattern in CANDIDATE_PATTERNS.items() if pattern.search(line)]
            if labels:
                candidates.append({"file": path, "line": number, "labels": labels,
                                   "source": line.strip(), "review": "NOT_CERTIFIED"})
    return {
        "schema_version": 1, "source_jar": jar.name, "source_sha256": digest,
        "normalized_java_sha256": source_digest.hexdigest(),
        "java_files_scanned": len(sources), "engine_admission": "H1B_ENGINE_ADAPTER_PENDING",
        "limitations": [
            "Static source inventory only; not a whole-program call graph or runtime test.",
            "Instance asLong calls may be block, section, chunk, or unrelated keys.",
            "No match does not prove safe: aliases, arithmetic, dependencies and mods require review.",
            "Known findings must be rerun after any dependency update; candidates are not closed consumers.",
        ],
        "findings": findings, "candidate_count": len(candidates),
        "candidate_files": len({c['file'] for c in candidates}), "candidates": candidates,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-jar", type=Path)
    parser.add_argument("--output", type=Path, default=ROOT / "build/reports/tall-world/consumer-audit.json")
    args = parser.parse_args()
    neo = re.search(r"^neo_version=(.+)$", (ROOT / "gradle.properties").read_text(), re.MULTILINE)
    if neo is None:
        parser.error("Missing neo_version in gradle.properties")
    jar = args.source_jar or ROOT / f"build/moddev/artifacts/minecraft-patched-{neo[1].strip()}-sources.jar"
    if not jar.is_file():
        parser.error(f"Pinned local source jar not found: {jar}")
    result = audit(jar)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    drift = [f['id'] for f in result['findings'] if f['status'] != 'SOURCE_OBSERVED']
    print(f"TALL_WORLD_SOURCE_INVENTORY findings={len(result['findings'])} "
          f"candidates={result['candidate_count']} files={result['candidate_files']} drift={len(drift)} "
          f"sourceSha256={result['source_sha256']} engine=H1B_ENGINE_ADAPTER_PENDING")
    if drift:
        print("Review changed evidence anchors: " + ", ".join(drift))
    print(f"Report: {args.output}")
    return 1 if drift else 0


if __name__ == "__main__":
    raise SystemExit(main())
