# Meadowmark Phase 5 — Social Surfaces audit and progress

Scope is copied from `BLUEPRINT.md` v2 §8, Phase 5: thread/shared-element transition, profile, profile edit, search, hashtag, follow lists, verify, account switcher, media viewer, and signing overlay. This phase must not change strings, navigation behavior, privacy/content filtering, signer behavior, or media download behavior.

## Current baseline

- App-wide Meadowmark palette/typography is supplied by the Phase 1 BonyColors bridge, but that alone is not the Phase 5 scene/material treatment.
- The feed has a reusable `MeadowmarkLandscape` viewport and horizon-aware note surfaces. Thread, hashtag, profile-note, and search-result screens did not consistently host those adapters.
- Thread replies use existing depth rails; the root note is full-content. A shared-element transition is wired between feed cards and the thread root, the ivy-tinted rail is active, and the root uses a wider landmark surface without changing note text or behavior.
- Profile already has banner/avatar, tabs, stats, profile-note and media flows. The Meadowmark path now adds a sky-toned banner fallback, a lightweight floral avatar wreath, flower tab chips, and a three-stone motif while preserving the six-word verification copy.
- Search, follow lists, identity verification, account switching, image/video viewers, and signing overlay retain their existing layouts/behaviors; only the global palette currently adapts them.

## Work implemented and technical verification

- Added a thin `social.tbone.ui.meadowmark.MeadowmarkSocialViewport` adapter. It adds the landscape only while Meadowmark is active; otherwise it composes a plain `Box`. Background fallback colors are unchanged while inactive.
- Hosted thread, profile, hashtag, search, follow-list, and profile-edit surfaces in the landscape. Thread, profile, and hashtag supply live lazy-list motion to the horizon; note cards in those screens now use the existing 48-point note surface when the scene is active.
- Added a conditional shared-transition host around navigation and paired stable shared-element keys for feed note cards and thread roots. The host and modifiers are no-ops when Meadowmark is off.
- Restyled search field chrome, profile tab chips (existing labels and actions retained), profile banner fallback, avatar wreath, fingerprint stone motif, follow-list tab strip, account-switcher panel, profile-edit fields, and verification panels using existing Meadowmark palette/material primitives.
- Adapted image/video viewer control chrome and the signing-in-progress panel to Meadowmark neutrals. Media viewport, zoom, content filtering, download, playback, and signer handoff logic were not changed.
- Applied the Meadowmark page palette and birch-toned panels to identity verification without changing its copy or security behavior.
- Signed-beta CI for final Phase 5 code commit `884d8a4` passed on run `47464228313`: assembly, unit tests/art renders, privacy, identity/signature/checksum verification, and artifact upload all succeeded. Artifact: `T-Bone-Meadowmark-phase-5-884d8a4dab`, 15 MB, GitHub artifact digest `sha256:50512f1d6bcb2cdddb64a9c603414d98edf4e067875a3c2408ea4681f0cf63e7`.
- CI art renders cover landscape day/night at mdpi, xhdpi, and xxhdpi. They do not replace the required real-device visual review of the social surfaces or the user's cloud-art acceptance.

## Phase 5 acceptance checklist

- [x] Scene hosts added for thread, profile, hashtag, search, follow lists, and profile edit; scene-backed cards use existing horizon-aware note surfaces where note cards are rendered.
- [x] Feed-card-to-thread-root shared-element pairing is wired behind the Meadowmark-only navigation transition host.
- [x] Search field and selected profile-tab chips receive Meadowmark material treatment; existing text/action behavior retained.
- [x] Profile banner fallback, floral avatar wreath, and three-stone fingerprint motif added without changing existing labels or actions.
- [x] Follow-list, account-switcher, profile-edit, verification panels, viewer controls, and signing overlay receive Meadowmark palette/material treatment; no known behavior changes intended.
- [x] Thread root uses a wider landmark surface when Meadowmark is active; the existing full-content root and reply behavior are unchanged.
- [ ] Screenshot review of the new glass/scene treatments and the cloud correction.
- [x] CI screenshot/art renders (day/night × mdpi/xhdpi/xxhdpi), privacy check, signed beta, signing/identity verification, and artifact upload pass on `884d8a4` / run `47464228313`.
- [x] Owner accepted the improved cloud appearance from the day render as better; feedback: lobes could be rounded slightly more. Treat that small rounding note as future art feedback, not as a rejection of the current correction.
- [ ] The social surfaces were not separately reviewed on a real device; latest CI landscape image: `review/phase5/landscape-day-xxhdpi.png` (cloud-specific capture: `review/clouds-final-day.png`). Do not claim real-device visual acceptance for those screens.

No Phase 6+ work is included in this phase. This document records partial implementation only; it does not certify Phase 5 or cloud-art visual acceptance.
