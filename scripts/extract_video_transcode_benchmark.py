#!/usr/bin/env python3
"""Reassemble and validate chunked Android Logcat video benchmark JSON."""
from __future__ import annotations

import json
import math
import re
import sys
from pathlib import Path

PART_RE = re.compile(r"MEDIA_FORMAT_VIDEO_BENCHMARK_PART=(\d+)/(\d+):(.*)$")
EXPECTED_SCHEMA = "tbone-video-transcode-benchmark-v3"
EXPECTED_FIXTURES = 5
EXPECTED_CANDIDATES = 11


def fail(message: str) -> "NoReturn":
    print(f"video benchmark extraction failed: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if len(sys.argv) not in (2, 3):
        fail("usage: extract_video_transcode_benchmark.py OUTPUT.json [EXPECTED_API]")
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
        fail("no video benchmark chunks found in Logcat")
    missing = sorted(set(range(1, declared_total + 1)) - set(chunks))
    if missing:
        fail(f"missing chunk(s): {missing}")
    try:
        report = json.loads("".join(chunks[index] for index in range(1, declared_total + 1)))
    except json.JSONDecodeError as exc:
        fail(f"reassembled report is invalid JSON: {exc}")

    if report.get("schema") != EXPECTED_SCHEMA:
        fail(f"unexpected schema: {report.get('schema')!r}")
    if expected_api is not None and report.get("android_api") != expected_api:
        fail(f"expected Android API {expected_api}, got {report.get('android_api')!r}")
    points = report.get("points", [])
    if len(points) != EXPECTED_FIXTURES:
        fail(f"expected {EXPECTED_FIXTURES} fixture results, got {len(points)}")

    required = {
        "fixture", "source_bytes", "source_duration_ms", "source_width", "source_height",
        "source_display_width", "source_display_height", "source_total_avg_bitrate_bps", "source_video_mime",
        "output_bytes", "output_duration_ms", "output_width", "output_height",
        "output_display_width", "output_display_height", "output_rotation_degrees", "output_total_avg_bitrate_bps",
        "output_video_mime", "prepared_display_width", "prepared_display_height", "prepared_mime", "prepared_extension", "used_transcode",
        "output_to_source_size_ratio", "size_change_percent", "prepare_wall_ms", "sampled_psnr_db",
    }
    for position, point in enumerate(points, 1):
        missing_fields = required - point.keys()
        if missing_fields:
            fail(f"point {position} missing fields: {sorted(missing_fields)}")
        if not isinstance(point["used_transcode"], bool):
            fail(f"point {position} has invalid used_transcode")
        for key in ("source_bytes", "output_bytes", "source_width", "source_height", "source_display_width", "source_display_height", "output_width", "output_height", "output_display_width", "output_display_height"):
            if not isinstance(point[key], int) or point[key] <= 0:
                fail(f"point {position} has invalid {key}: {point[key]!r}")
        for key in ("source_total_avg_bitrate_bps", "output_total_avg_bitrate_bps", "output_to_source_size_ratio", "size_change_percent", "prepare_wall_ms", "sampled_psnr_db"):
            value = point[key]
            if not isinstance(value, (int, float)) or not math.isfinite(value):
                fail(f"point {position} has invalid {key}: {value!r}")

    candidates = report.get("candidate_points", [])
    if len(candidates) != EXPECTED_CANDIDATES:
        fail(f"expected {EXPECTED_CANDIDATES} candidate profile results, got {len(candidates)}")
    candidate_required = {
        "fixture", "profile", "target_bitrate_bps", "maximum_display_height", "source_bytes",
        "output_bytes", "output_display_width", "output_display_height", "prepare_wall_ms",
        "sampled_psnr_db", "sampled_psnr_min_db", "sampled_psnr_samples_db", "size_change_percent",
    }
    for position, point in enumerate(candidates, 1):
        missing_fields = candidate_required - point.keys()
        if missing_fields:
            fail(f"candidate {position} missing fields: {sorted(missing_fields)}")
        if len(point["sampled_psnr_samples_db"]) < 2:
            fail(f"candidate {position} has fewer than two quality samples")
        for key in ("source_bytes", "output_bytes", "output_display_width", "output_display_height", "target_bitrate_bps", "maximum_display_height"):
            if not isinstance(point[key], int) or point[key] <= 0:
                fail(f"candidate {position} has invalid {key}: {point[key]!r}")
        for key in ("prepare_wall_ms", "sampled_psnr_db", "sampled_psnr_min_db", "size_change_percent"):
            value = point[key]
            if not isinstance(value, (int, float)) or not math.isfinite(value):
                fail(f"candidate {position} has invalid {key}: {value!r}")

    metadata = report.get("small_source_metadata_experiments", [])
    if len(metadata) != 2:
        fail(f"expected GPS and date/make/model metadata experiments, got {len(metadata)}")
    experiments = {point.get("experiment"): point for point in metadata}
    gps = experiments.get("small-source-gps-bypass-remux-transcode")
    if gps is None:
        fail("small-source GPS experiment is missing")
    gps_required = {
        "source_location_present", "bypass_location_present", "remux_location_present",
        "transcode_location_present", "source_bytes", "bypass_bytes", "remux_bytes", "transcode_bytes",
        "bypass_prepare_ms_including_local_copy", "remux_prepare_ms", "transcode_prepare_ms",
    }
    missing_fields = gps_required - gps.keys()
    if missing_fields:
        fail(f"small-source GPS experiment missing fields: {sorted(missing_fields)}")
    if gps["source_location_present"] is not True:
        fail("small-source metadata experiment did not inject a readable source location tag")

    marker = experiments.get("date-make-model-marker-copy-vs-remux")
    if marker is None:
        fail("date/make/model marker experiment is missing")
    marker_required = {"source_marker_presence", "copy_marker_presence", "remux_marker_presence", "source_bytes", "remux_bytes", "copy_ms", "remux_ms"}
    missing_fields = marker_required - marker.keys()
    if missing_fields:
        fail(f"date/make/model marker experiment missing fields: {sorted(missing_fields)}")
    expected_markers = {"capture_date", "camera_make", "camera_model"}
    if set(marker["source_marker_presence"]) != expected_markers or not all(marker["source_marker_presence"].values()):
        fail("Sintel source fixture is missing one or more injected date/make/model tags")

    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"Validated {len(points)} video fixtures for API {report['android_api']}; wrote {output}")


if __name__ == "__main__":
    main()
