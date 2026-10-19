"""Read a bounded recent Anvil sample; emit aggregate light sizes, no save names."""
import argparse
import json
import struct
from pathlib import Path
from read_saved_column import read_chunk


def inspect(root, count):
    candidates = []
    for region in sorted((path for path in root.rglob("r.*.*.mca")
                          if path.parent.name == "region"),
                         key=lambda p: p.stat().st_mtime, reverse=True)[:4]:
        _, rx, rz, _ = region.name.split(".")
        with region.open("rb") as stream:
            offsets = struct.unpack(">1024I", stream.read(4096))
            timestamps = struct.unpack(">1024I", stream.read(4096))
        for index, (offset, stamp) in enumerate(zip(offsets, timestamps)):
            if offset:
                candidates.append((stamp, region, int(rx) * 32 + index % 32,
                                   int(rz) * 32 + index // 32))
    results, errors = [], 0
    for _, region, x, z in sorted(candidates, key=lambda item: item[0], reverse=True)[:count]:
        try:
            chunk = read_chunk(region, x, z)
        except (ValueError, OSError):
            errors += 1
            continue
        sections = chunk.get("sections", [])
        result = {"sections": len(sections), "sky_layers": 0, "block_layers": 0,
                  "sky_bytes": 0, "block_bytes": 0, "uniform_sky_layers": 0,
                  "full_sky_layers": 0, "zero_sky_layers": 0, "mixed_sky_layers": 0}
        for section in sections:
            for name, prefix in (("SkyLight", "sky"), ("BlockLight", "block")):
                value = section.get(name)
                if isinstance(value, bytes):
                    result[prefix + "_layers"] += 1
                    result[prefix + "_bytes"] += len(value)
                    if name == "SkyLight" and value:
                        uniform = all(byte == value[0] for byte in value)
                        result["uniform_sky_layers" if uniform else "mixed_sky_layers"] += 1
                        if uniform and value[0] == 255:
                            result["full_sky_layers"] += 1
                        if uniform and value[0] == 0:
                            result["zero_sky_layers"] += 1
        results.append(result)
    return {"scope": "recent_saved_chunks_not_live_heap_or_packet_queue",
            "sampled": len(results), "errors": errors,
            "ranges": {key: {"min": min(item[key] for item in results),
                             "max": max(item[key] for item in results),
                             "mean": sum(item[key] for item in results) / len(results)}
                       for key in results[0]} if results else {}}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("saves", type=Path)
    parser.add_argument("--count", type=int, choices=range(1, 33), default=16)
    args = parser.parse_args()
    print(json.dumps(inspect(args.saves, args.count), indent=2))
