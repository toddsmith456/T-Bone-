#!/usr/bin/env python3
"""Add deterministic QuickTime user-data tags to an MP4 benchmark fixture."""
from __future__ import annotations

import argparse
import struct
from pathlib import Path

# Use explicit marker values so instrumentation can tell these tags apart from
# movie payload bytes and can report exactly whether a pipeline retained them.
TEST_TAGS = {
    b"\xa9day": "TBONE_TEST_CAPTURE_DATE_2021-11-23T10:11:12Z",
    b"\xa9mak": "TBONE_TEST_CAMERA_MAKE",
    b"\xa9mod": "TBONE_TEST_CAMERA_MODEL",
}


def box(kind: bytes, payload: bytes) -> bytes:
    if len(kind) != 4:
        raise ValueError(f"MP4 atom type must be 4 bytes: {kind!r}")
    return struct.pack(">I4s", len(payload) + 8, kind) + payload


def children(data: bytes, start: int, end: int):
    offset = start
    while offset + 8 <= end:
        size, kind = struct.unpack_from(">I4s", data, offset)
        header_size = 8
        if size == 1:
            if offset + 16 > end:
                raise ValueError("truncated extended-size atom")
            size = struct.unpack_from(">Q", data, offset + 8)[0]
            header_size = 16
        elif size == 0:
            size = end - offset
        if size < header_size or offset + size > end:
            raise ValueError(f"invalid {kind!r} atom size {size}")
        yield offset, int(size), kind, header_size
        offset += int(size)
    if offset != end:
        raise ValueError("child atoms do not fill their parent")


def replace_child(parent: bytes, wanted: bytes, edit) -> bytes:
    size, kind = struct.unpack_from(">I4s", parent)
    if size != len(parent):
        raise ValueError(f"unexpected parent size for {kind!r}")
    prefix_size = 12 if kind == b"meta" else 8
    prefix = parent[:prefix_size]
    child_parts: list[bytes] = []
    found = False
    for offset, child_size, child_kind, _ in children(parent, prefix_size, len(parent)):
        child = parent[offset:offset + child_size]
        if child_kind == wanted:
            child = edit(child)
            found = True
        child_parts.append(child)
    if not found:
        raise ValueError(f"{wanted!r} not found under {kind!r}")
    return box(kind, prefix[8:] + b"".join(child_parts))


def add_test_tags(ilst: bytes) -> bytes:
    size, kind = struct.unpack_from(">I4s", ilst)
    if size != len(ilst) or kind != b"ilst":
        raise ValueError("expected a complete ilst atom")
    existing = {child_kind for _, _, child_kind, _ in children(ilst, 8, len(ilst))}
    additions = []
    for atom, value in TEST_TAGS.items():
        if atom in existing:
            raise ValueError(f"fixture already has test tag {atom!r}")
        data_atom = box(b"data", struct.pack(">II", 1, 0) + value.encode("utf-8"))
        additions.append(box(atom, data_atom))
    return box(b"ilst", ilst[8:] + b"".join(additions))


def patch_mp4(data: bytes) -> bytes:
    top = list(children(data, 0, len(data)))
    moov_index = next((i for i, (_, _, kind, _) in enumerate(top) if kind == b"moov"), None)
    if moov_index is None:
        raise ValueError("no moov atom found")
    moov_offset, moov_size, _, _ = top[moov_index]
    if moov_offset + moov_size != len(data):
        raise ValueError("expected moov at EOF so media chunk offsets remain unchanged")
    moov = data[moov_offset:]
    tagged = replace_child(
        moov,
        b"udta",
        lambda udta: replace_child(
            udta,
            b"meta",
            lambda meta: replace_child(meta, b"ilst", add_test_tags),
        ),
    )
    return data[:moov_offset] + tagged


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.write_bytes(patch_mp4(args.input.read_bytes()))
    print(f"Added {len(TEST_TAGS)} deterministic QuickTime tags to {args.output}")


if __name__ == "__main__":
    main()
