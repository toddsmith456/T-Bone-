# Video benchmark fixtures

The three original patterned MP4 fixtures are generated specifically for this test and contain no user media.

Two public real-content fixtures were added for the follow-up compression matrix:

- `sintel-trailer-1080p.mp4` — 52-second source from the Blender Foundation Durian open movie *Sintel*, 1920×1080 H.264/AAC trailer. Three deterministic QuickTime metadata markers are added to the source fixture (`©day`, `©mak`, `©mod`) so instrumentation can check whether date, camera maker, and model strings survive preparation. Credit: **© copyright Blender Foundation | durian.blender.org**. Licensed under [Creative Commons Attribution 3.0](https://creativecommons.org/licenses/by/3.0/). Project licensing statement: <https://durian.blender.org/sharing/>. Download page: <https://durian.blender.org/download/>. This benchmark does not imply Blender Foundation endorsement.
- `labradorescence-portrait.webm` — 1080×1920 VP9 camera footage of labradorite, recorded with a Nexus 5X; no audio. Author: **Grendelkhan**. Licensed under [Creative Commons Attribution-ShareAlike 4.0](https://creativecommons.org/licenses/by-sa/4.0/). Source/file page: <https://commons.wikimedia.org/wiki/File:Labradorescence_in_labradorite.webm>. The file page lists a camera location; do not use this media as evidence that the transcode strips geolocation. This fixture is included for compression testing under the same license and attribution.

No user media is read, transmitted, or uploaded. Do not remove this attribution/license note while distributing these fixtures.
