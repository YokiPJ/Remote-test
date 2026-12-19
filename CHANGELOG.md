# Changelog

## V12 Stability — 2026-12-17

- Added host battery/telemetry guards, bounded AVC reconnects, keyframe validation, MJPEG fallback, cleanup checks, and locked-state sampling.
- Reported local validation: 25 Java checks, 13 Node tests, and lint passed.
- Physical reconnect/fallback evidence used the installed V11 APK; it does not validate the V12 APK.
- Candidate APK metadata: versionCode 12 / versionName 2.1. Signing, installation, long-duration soak, and full V12 physical regression remain pending.

See [V12 release notes](docs/releases/v12-stability.md) and [benchmark evidence](docs/benchmarks/README.md).
