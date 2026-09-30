"""Read-only local Anvil/NBT diagnostic, based on bundled Minecraft 26.2 sources.
Supports standard gzip/zlib/raw region entries; rejects external/other codecs.
Never edits worlds. Block names are evidence, not a generic solidity oracle.
"""
import argparse
import gzip
import io
import struct
import zlib
from pathlib import Path


class Nbt:
    def __init__(self, data):
        self.stream = io.BytesIO(data)

    def take(self, n):
        if n < 0 or n > 32 * 1024 * 1024:
            raise ValueError("NBT size outside diagnostic bound")
        b = self.stream.read(n)
        if len(b) != n:
            raise ValueError("Truncated NBT")
        return b

    def number(self, fmt):
        return struct.unpack(">" + fmt, self.take(struct.calcsize(">" + fmt)))[0]

    def text(self):
        return self.take(self.number("H")).decode("utf-8")

    def payload(self, tag, depth=0):
        if depth > 128:
            raise ValueError("NBT exceeds diagnostic depth")
        if 1 <= tag <= 6:
            return self.number({1: "b", 2: "h", 3: "i", 4: "q", 5: "f", 6: "d"}[tag])
        if tag == 7:
            return self.take(self.number("i"))
        if tag == 8:
            return self.text()
        if tag == 10:
            result = {}
            while (child := self.number("B")) != 0:
                name = self.text()
                if name in result:
                    raise ValueError("Duplicate compound key")
                result[name] = self.payload(child, depth + 1)
            return result
        if tag in (9, 11, 12):
            child = self.number("B") if tag == 9 else {11: 3, 12: 4}[tag]
            size = self.number("i")
            if not 0 <= size <= 1_000_000:
                raise ValueError("Invalid NBT array/list length")
            return [self.payload(child, depth + 1) for _ in range(size)]
        raise ValueError("Unsupported NBT tag " + str(tag))


def read_chunk(path, cx, cz):
    # RegionFile: offset index x + z*32, sector number in high 24 bits.
    with Path(path).open("rb") as f:
        f.seek(4 * ((cx % 32) + (cz % 32) * 32))
        offset = int.from_bytes(f.read(4), "big")
        if not offset or not (offset & 255):
            raise ValueError("Chunk is not stored in supplied region")
        f.seek((offset >> 8) * 4096)
        length = int.from_bytes(f.read(4), "big")
        codec = f.read(1)[0]
        if not 1 <= length <= (offset & 255) * 4096 - 4 or codec not in (1, 2, 3):
            raise ValueError("External, unsupported, or invalid region stream")
        data = f.read(length - 1)
    raw = gzip.decompress(data) if codec == 1 else zlib.decompress(data) if codec == 2 else data
    nbt = Nbt(raw)
    if nbt.number("B") != 10:
        raise ValueError("Root is not compound")
    nbt.text()
    chunk = nbt.payload(10)
    if chunk.get("xPos") != cx or chunk.get("zPos") != cz:
        raise ValueError("Stored chunk identity differs from requested coordinates")
    return chunk


def block(chunk, x, y, z):
    section = next((s for s in chunk["sections"] if s["Y"] == y // 16), None)
    if section is None or "block_states" not in section:
        return "minecraft:air"
    state = section["block_states"]
    palette = state["palette"]
    if len(palette) == 1:
        return palette[0]["Name"]
    # SimpleBitStorage: values never straddle longs; section x is fastest.
    bits = max(4, (len(palette) - 1).bit_length())
    per_long = 64 // bits
    index = (y % 16) * 256 + (z % 16) * 16 + x % 16
    value = (state["data"][index // per_long] >> ((index % per_long) * bits)) & ((1 << bits) - 1)
    return palette[value]["Name"]


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("region", type=Path)
    p.add_argument("x", type=int); p.add_argument("z", type=int)
    p.add_argument("--low", type=int, default=115); p.add_argument("--high", type=int, default=143)
    args = p.parse_args()
    chunk = read_chunk(args.region, args.x // 16, args.z // 16)
    print("SAVED_CHUNK", chunk["xPos"], chunk["zPos"], "status=", chunk.get("Status"), "DataVersion=", chunk.get("DataVersion"))
    for y in range(args.low, args.high + 1):
        print("SAVED_BLOCK", args.x, y, args.z, block(chunk, args.x, y, args.z))
