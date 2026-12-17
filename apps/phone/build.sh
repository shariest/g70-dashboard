#!/bin/bash
# Build and sign the Android phone capture app (Android 10+). Never connects to a vehicle.
# Needs Android platform 35 (android.jar), build-tools r35 and JDK 17. TOOLS points at a folder holding
# p35/android-35/android.jar, bt35/android-15 and jdk17; AJAR, BT and KS override single paths.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HERE="$ROOT/apps/phone"
TOOLS="${TOOLS:-$ROOT/build/tools}"
AJAR="${AJAR:-$TOOLS/p35/android-35/android.jar}"
BT="${BT:-$TOOLS/bt35/android-15}"
export JAVA_HOME="$TOOLS/jdk17/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
# The phone only accepts updates signed by the same key: keep this keystore.
KS="${KS:-$HOME/.android/debug.keystore}"
OUT="$ROOT/build/phone"
rm -rf "$OUT"; mkdir -p "$OUT/classes"
if [ ! -f "$KS" ]; then
  mkdir -p "$(dirname "$KS")"
  keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias androiddebugkey \
    -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10000 >/dev/null 2>&1
fi
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$AJAR" -d "$OUT/classes" $(find "$HERE/src" -name '*.java')
"$BT/d8" --min-api 29 --lib "$AJAR" --output "$OUT" $(find "$OUT/classes" -name '*.class')
"$BT/aapt2" link -I "$AJAR" --manifest "$HERE/AndroidManifest.xml" \
    --min-sdk-version 29 --target-sdk-version 34 -o "$OUT/base.apk"
(cd "$OUT" && zip -q -j base.apk classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/base.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
    --v4-signing-enabled false --out "$OUT/G70-Capture.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/G70-Capture.apk"
echo "built: $OUT/G70-Capture.apk"
