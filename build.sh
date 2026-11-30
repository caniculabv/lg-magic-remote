#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:/opt/homebrew/bin:$PATH"

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BUILD_TOOLS="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
PLATFORM_DIR="$(ls -d "$SDK"/platforms/android-* 2>/dev/null | sort -V | tail -n 1)"
PLATFORM_JAR="$PLATFORM_DIR/android.jar"

if [[ -z "$BUILD_TOOLS" || ! -f "$PLATFORM_JAR" ]]; then
  echo "Android SDK build-tools or platform not found under $SDK" >&2
  exit 1
fi

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

rm -rf build lg-remote.apk
mkdir -p build/gen build/classes build/dex

"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link \
  --manifest AndroidManifest.xml \
  -I "$PLATFORM_JAR" \
  -o build/unaligned.apk \
  build/res.zip \
  --java build/gen \
  --min-sdk-version 26 \
  --target-sdk-version 35

find src build/gen -name '*.java' > build/sources.txt
javac --release 11 -g:none -Xlint:unchecked -cp "$PLATFORM_JAR" -d build/classes @build/sources.txt

r8 --release --min-api 26 --lib "$PLATFORM_JAR" --pg-conf proguard-rules.pro --output build/dex $(find build/classes -name '*.class')

(cd build/dex && zip -9 -q ../unaligned.apk classes.dex)
"$ZIPALIGN" -f -p 4 build/unaligned.apk build/aligned.apk

KEYSTORE="${KEYSTORE_PATH:-$HOME/.android/debug.keystore}"
if [[ ! -f "$KEYSTORE" ]]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -alias androiddebugkey \
    -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

"$APKSIGNER" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --ks-key-alias androiddebugkey \
  --key-pass pass:android \
  --out lg-remote.apk \
  build/aligned.apk

"$APKSIGNER" verify lg-remote.apk
BYTES=$(stat -f%z lg-remote.apk)
KB=$(awk "BEGIN {printf \"%.1f\", $BYTES / 1024}")
echo "Built $ROOT/lg-remote.apk ($BYTES bytes / ${KB} KB)"
