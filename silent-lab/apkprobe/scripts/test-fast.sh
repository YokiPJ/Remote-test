#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
JAVAC="${JAVAC:-javac}"; JAVA_TEST="${JAVA_TEST:-java}"
"$JAVAC" -source 8 -target 8 -d "$work" src/common/{H264,LocalHttp,FramePacket,LatestFrameQueue,JpegInfo}.java tests/FastJavaTest.java
"$JAVA_TEST" -cp "$work" com.yoki.silentprobe.FastJavaTest
npm test
npm run lint
