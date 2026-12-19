# Benchmark and test evidence

This directory contains sanitized, versioned JSON evidence. These records describe specific runs, not universal performance guarantees.

| File | Stage | Summary | Limitation |
|---|---|---|---|
| [v12-guard-2026-12-17.json](v12-guard-2026-12-17.json) | V12 host guard | Refused to start while charging; no lab process/display or physical stream started | Guard behavior only; no performance measurement |
| [v12-runner-v11-reconnect-fallback.json](v12-runner-v11-reconnect-fallback.json) | V12 runner on V11 APK | AVC reconnect sample plus deliberate AVC failure and MJPEG fallback | Installed APK was V11; transport counters are not browser decode or visual latency |

## Interpretation rules

- `null` means not measured or unavailable; it is not zero.
- Received packets/frames do not prove browser decode, monitor presentation, or input-to-photon latency.
- FPS targets are not measured FPS.
- Short battery-temperature samples do not prove multi-hour thermal stability.
- Keep raw logs, device identifiers, signing keys, and private recordings out of this repository.

For implementation status and remaining validation, see [V12 Stability](../releases/v12-stability.md).
