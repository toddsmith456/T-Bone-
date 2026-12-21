#!/usr/bin/env python3
"""Reassemble and validate chunked Android Logcat benchmark JSON."""
from __future__ import annotations

import json
import math
import re
import sys
from pathlib import Path

PART_RE = re.compile(r"MEDIA_FORMAT_BENCHMARK_JSON_PART=(\d+)/(\d+):(.*)$")
EXPECTED_SCHEMA = "tbone-image-format-benchmark-v1"
EXPECTED_POINTS = 4 * 2 * 5


def fail(message: str) -> "NoReturn":
    print(f"benchmark JSON extraction failed: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if len(sys.argv) not in (2, 3):
        fail("usage: extract_media_format_benchmark.py OUTPUT.json [EXPECTED_API]")
    output = Path(sys.argv[1])
    expected_api = int(sys.argv[2]) if len(sys.argv) == 3 else None

    chunks: dict[int, str] = {}
    declared_total: int | None = None
    for line in sys.stdin:
        match = PART_RE.search(line.rstrip("\r\n"))
        if not match:
            continue
        index, total = int(match.group(1)), int(match.group(2))
        if declared_total is not None and declared_total != total:
            fail(f"inconsistent chunk totals: {declared_total} and {total}")
        declared_total = total
        if index in chunks:
            fail(f"duplicate chunk {index}")
        if index < 1 or index > total:
            fail(f"chunk index {index} outside 1..{total}")
        chunks[index] = match.group(3)

    if declared_total is None or not chunks:
        fail("no benchmark chunks found in Logcat")
    missing = sorted(set(range(1, declared_total + 1)) - set(chunks))
    if missing:
        fail(f"missing chunk(s): {missing}")

    raw = "".join(chunks[index] for index in range(1, declared_total + 1))
    try:
        report = json.loads(raw)
    except json.JSONDecodeError as exc:
        fail(f"reassembled report is invalid JSON: {exc}")

    if report.get("schema") != EXPECTED_SCHEMA:
        fail(f"unexpected schema: {report.get('schema')!r}")
    if len(report.get("points", [])) != EXPECTED_POINTS:
        fail(f"expected {EXPECTED_POINTS} measurement points, got {len(report.get('points', []))}")
    if expected_api is not None and report.get("android_api") != expected_api:
        fail(f"expected Android API {expected_api}, got {report.get('android_api')!r}")

    required = {
        "fixture", "width", "height", "format", "quality_hint", "bytes",
        "psnr_db_sampled", "encode_ms_median", "decode_ms_median",
    }
    for position, point in enumerate(report["points"], 1):
        missing_fields = required - point.keys()
        if missing_fields:
            fail(f"point {position} missing fields: {sorted(missing_fields)}")
        for key in ("bytes", "width", "height"):
            if not isinstance(point[key], int) or point[key] <= 0:
                fail(f"point {position} has invalid {key}: {point[key]!r}")
        for key in ("psnr_db_sampled", "encode_ms_median", "decode_ms_median"):
            value = point[key]
            if not isinstance(value, (int, float)) or not math.isfinite(value):
                fail(f"point {position} has invalid {key}: {value!r}")

    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"Validated {len(report['points'])} points for API {report['android_api']}; wrote {output}")


if __name__ == "__main__":
    main()
