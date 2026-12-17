#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
die(){ printf 'Build error: %s\n' "$*" >&2; exit 1; }
build="$PWD/build"
debug=false; unsigned=false; check=false
for arg in "$@"; do
  case "$arg" in
    --clean) [ "$#" -eq 1 ] || die '--clean must be used alone'; rm -rf -- "$build"; exit 0 ;;
    --check) check=true ;;
    --debug) debug=true ;;
    --unsigned) unsigned=true ;;
    *) die "Unknown option $arg (use --check, --clean, --debug, --unsigned)" ;;
  esac
done
for c in node npm java keytool; do command -v "$c" >/dev/null || die "$c is missing"; done
JAVAC="${JAVAC:-javac}"; JAR="${JAR:-jar}"
command -v "$JAVAC" >/dev/null || die "javac missing: $JAVAC"
command -v "$JAR" >/dev/null || die "jar missing: $JAR"
node -e 'if(+process.versions.node.split(".")[0]<20)process.exit(1)' || die 'Node.js >=20 required'
npm_major="$(npm --version | cut -d. -f1)"
[ "$npm_major" -ge 9 ] || die 'npm >=9 required'
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
if [ -z "${ANDROID_JAR:-}" ]; then
  ANDROID_JAR="$(find "$sdk/platforms" -name android.jar -type f 2>/dev/null | sort -V | tail -1 || true)"
  if [ -z "$ANDROID_JAR" ] && [ -f "$HOME/yoki-fps/android.jar" ]; then ANDROID_JAR="$HOME/yoki-fps/android.jar"; fi
fi
[ -f "${ANDROID_JAR:-}" ] || die 'android.jar missing; set ANDROID_JAR or ANDROID_SDK_ROOT (API >=33 recommended)'
tool_dir="${ANDROID_BUILD_TOOLS:-}"
if [ -z "$tool_dir" ]; then tool_dir="$(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d 2>/dev/null | sort -V | tail -1 || true)"; fi
resolve(){ local name="$1" override="$2"; if [ -n "$override" ]; then command -v "$override"; elif [ -n "$tool_dir" ] && [ -x "$tool_dir/$name" ]; then printf '%s\n' "$tool_dir/$name"; else command -v "$name"; fi; }
D8="$(resolve d8 "${D8:-}")" || die 'd8 missing'
AAPT2="$(resolve aapt2 "${AAPT2:-}")" || die 'aapt2 missing'
APKSIGNER="$(resolve apksigner "${APKSIGNER:-}")" || die 'apksigner missing'
[ -s package-lock.json ] || die 'package-lock.json missing'
[ -f AndroidManifest.xml ] && [ -d src ] && [ -f assets/game/index.html ] || die 'source tree incomplete'
node --version; npm --version; "$JAVAC" -version; java -version
"$D8" --version; "$AAPT2" version; "$APKSIGNER" version
printf 'Android platform: %s\n' "$ANDROID_JAR"
if "$check"; then echo 'CHECK_OK'; exit 0; fi
mkdir -p "$build"
work="$(mktemp -d "$build/.work.XXXXXX")"
trap 'rm -rf -- "$work"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
cp package.json package-lock.json "$work/"
npm ci --prefix "$work" --ignore-scripts --no-audit --no-fund
cp -R assets "$work/assets"
mkdir -p "$work/assets/game/node_modules/three/build" "$work/classes" "$work/dex"
cp "$work/node_modules/three/build/"three.{core,module}.js "$work/assets/game/node_modules/three/build/"
cp "$work/node_modules/three/LICENSE" "$work/assets/game/node_modules/three/LICENSE"
cp AndroidManifest.xml "$work/AndroidManifest.xml"
if "$debug"; then sed -i 's/android:debuggable="false"/android:debuggable="true"/' "$work/AndroidManifest.xml"; fi
mapfile -t sources < <(find src -name '*.java' -type f | sort)
[ "${#sources[@]}" -gt 0 ] || die 'no Java sources'
if "$JAVAC" -version 2>&1 | grep -q 'javac 1\.8'; then
  "$JAVAC" -source 8 -target 8 -cp "$ANDROID_JAR" -d "$work/classes" "${sources[@]}"
else
  "$JAVAC" --release 8 -cp "$ANDROID_JAR" -d "$work/classes" "${sources[@]}"
fi
mapfile -t classes < <(find "$work/classes" -name '*.class' -type f | sort)
"$D8" --min-api 29 --lib "$ANDROID_JAR" --output "$work/dex" "${classes[@]}"
"$AAPT2" link -I "$ANDROID_JAR" --manifest "$work/AndroidManifest.xml" -A "$work/assets" -o "$work/unsigned.apk"
"$JAR" uf "$work/unsigned.apk" -C "$work/dex" classes.dex
if "$unsigned"; then
  mv "$work/unsigned.apk" "$build/silent-probe-v11-unsigned.apk"
  echo "BUILD_OK $build/silent-probe-v11-unsigned.apk"
else
  keytool -genkeypair -keystore "$work/local.jks" -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 365 -dname 'CN=YOKI Ephemeral Lab' -noprompt
  "$APKSIGNER" sign --ks "$work/local.jks" --ks-pass pass:android --key-pass pass:android --out "$work/signed.apk" "$work/unsigned.apk"
  "$APKSIGNER" verify "$work/signed.apk"
  mv "$work/signed.apk" "$build/silent-probe-v11.apk"
  echo "BUILD_OK $build/silent-probe-v11.apk"
fi
