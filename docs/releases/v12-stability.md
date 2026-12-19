# YOKI Silent Lab V12 Stability

**Status:** development / partial validation  
**Recorded evidence:** 2026-12-17  
**Compatibility baseline:** V11 APK on POCO X3 Pro / Android 13

## Scope

V12 focuses on stability, bounded recovery, cleanup, telemetry integrity, and conservative device protection. V11 remains the last physically validated baseline until the V12 APK is installed and the required physical regression passes.

## Implemented

- Host-side battery and telemetry guard.
- Bounded AVC reconnects (up to three deliberate reconnects in supported streaming sessions).
- AVC reconnect acceptance requires a keyframe as the first packet of the new connection.
- Explicit MJPEG fallback after an injected AVC failure.
- Resource cleanup checks for codec, input surface, muxer, and virtual display.
- Power/keyguard samples for locked-state scenarios; at least two samples are required and missing telemetry fails closed.
- Expanded parser/retry tests for fragmented and truncated packets, retry exhaustion, permanent failure, and cancellation.
- Candidate manifest metadata: versionCode 12, versionName 2.1.

## Evidence and limits

| Check | Recorded result | What it establishes |
|---|---:|---|
| Host tests | 25 Java checks, 13 Node tests, lint passed | Local non-device validation reported in the validation log |
| Battery guard | Refused start while charging | Guard prevented a physical session from starting |
| AVC reconnect runner | 20 s, 720p30; 3 connections, 6 retries | Runner reconnect and transport behavior with V11 APK installed |
| AVC packets | 458 received; 20 server drops | Transport sample; not a zero-drop claim |
| AVC encode sample | 578 MP4 samples verified; 27.53 FPS mean | Encoder-side sample, not browser display FPS |
| MJPEG fallback | 93/93 frames received; 0 reported drops | Fallback transport after deliberate AVC failure |
| Cleanup | Codec, surface, muxer, display released | Cleanup flags reported after the tested session |
| Thermal sample | 32.5 °C to 32.5 °C; fallback 32.2 °C to 32.2 °C | Short-session battery temperature only |

The reconnect/fallback physical runner used the installed **V11** APK. The evidence does not establish V12 APK behavior, browser decoding, visual latency, multi-hour stability, or absence of long-duration leaks.

## Pending before calling V12 validated

1. Build and sign with the user's local development key; do not commit keys or signed APKs.
2. Install the V12 APK on the POCO X3 Pro and record the installed version.
3. Run the physical regression matrix (AVC, MJPEG, GL, locked/background/no-audio where supported).
4. Verify reconnect and fallback on the V12 APK, including cleanup after repeated sessions.
5. Run a bounded extended soak while respecting the existing battery and thermal guards.
6. Publish sanitized JSON evidence; keep raw device logs, identifiers, and private recordings out of Git.

## Related documents

- [Validation matrix and commands](../validation.md)
- [Architecture](../architecture.md)
- [Security and data handling](../security.md)
- [Benchmark evidence index](../benchmarks/README.md)
