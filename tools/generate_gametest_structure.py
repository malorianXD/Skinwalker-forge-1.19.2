#!/usr/bin/env python3
"""Generate a minimal valid Minecraft 1.19.2 gzipped NBT structure file (5x5x5)
for Forge GameTests: src/main/resources/data/skinwalker/structures/empty.nbt.
Floor at y=0 is polished_deepslate; y=1..4 is air.
"""
import gzip
import os
import struct

TAG_END = 0
TAG_BYTE = 1
TAG_SHORT = 2
TAG_INT = 3
TAG_LONG = 4
TAG_FLOAT = 5
TAG_DOUBLE = 6
TAG_BYTE_ARRAY = 7
TAG_STRING = 8
TAG_LIST = 9
TAG_COMPOUND = 10
TAG_INT_ARRAY = 11
TAG_LONG_ARRAY = 12


def enc_str(s: str) -> bytes:
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def tag_header(t: int, name: str) -> bytes:
    return struct.pack(">B", t) + enc_str(name)


def tag_int(name: str, val: int) -> bytes:
    return tag_header(TAG_INT, name) + struct.pack(">i", val)


def tag_str(name: str, val: str) -> bytes:
    return tag_header(TAG_STRING, name) + enc_str(val)


def tag_list_ints(vals):
    return struct.pack(">Bi", TAG_INT, len(vals)) + b"".join(struct.pack(">i", v) for v in vals)


def tag_list_compounds(items):
    return struct.pack(">Bi", TAG_COMPOUND, len(items)) + b"".join(items)


def compound_body(entries: bytes) -> bytes:
    return entries + struct.pack(">B", TAG_END)


def build_structure(width=7, height=7, length=7) -> bytes:
    # Palette: 0 = minecraft:deepslate_tiles (floor), 1 = minecraft:air
    palette_entries = [
        compound_body(tag_str("Name", "minecraft:deepslate_tiles")),
        compound_body(tag_str("Name", "minecraft:air")),
    ]

    blocks_entries = []
    for x in range(width):
        for y in range(height):
            for z in range(length):
                state = 0 if y == 0 else 1
                pos_tag = tag_header(TAG_LIST, "pos") + tag_list_ints([x, y, z])
                blocks_entries.append(compound_body(pos_tag + tag_int("state", state)))

    root_body = (
        tag_int("DataVersion", 3120)  # Minecraft 1.19.2
        + tag_header(TAG_LIST, "size") + tag_list_ints([width, height, length])
        + tag_header(TAG_LIST, "entities") + tag_list_compounds([])
        + tag_header(TAG_LIST, "palette") + tag_list_compounds(palette_entries)
        + tag_header(TAG_LIST, "blocks") + tag_list_compounds(blocks_entries)
    )
    return tag_header(TAG_COMPOUND, "") + compound_body(root_body)


def main():
    out_path = os.path.join("src", "main", "resources", "data", "skinwalker", "structures", "empty.nbt")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    raw = build_structure(7, 7, 7)
    with gzip.open(out_path, "wb") as f:
        f.write(raw)
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes gzipped, {len(raw)} bytes raw)")


if __name__ == "__main__":
    main()
