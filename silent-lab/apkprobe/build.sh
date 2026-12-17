#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_JAR:?Set ANDROID_JAR to an Android SDK platform android.jar}"
npm install --ignore-scripts
mkdir -p assets/game/node_modules/three/build classes dex
cp node_modules/three/build/three.{core,module}.js assets/game/node_modules/three/build/
javac --release 8 -cp "$SDK" -d classes Probe.java TestActivity.java WebProbe.java MjpegStream.java AvcProbe.java AvcStream.java
d8 --min-api 29 --lib "$SDK" --output dex $(find classes -name '*.class')
aapt2 link -I "$SDK" --manifest AndroidManifest.xml -A assets -o unsigned.apk
jar uf unsigned.apk -C dex classes.dex
if [ ! -f probe-debug.jks ]; then
  keytool -genkeypair -keystore probe-debug.jks -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=YOKI Local Debug"
fi
apksigner sign --ks probe-debug.jks --ks-pass pass:android --key-pass pass:android --out silent-probe-v11.apk unsigned.apk
apksigner verify silent-probe-v11.apk
