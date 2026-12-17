#!/bin/bash
# Build the G70 probe from source and sign it with the key the head unit accepts.
# The 2019 G70 head unit installs only APKs signed with the public AOSP 4.2.2 platform test key and rejects
# debug-signed ones (INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES). scripts/ci_tools.sh downloads the
# two key files and checks their hashes.
#   AJAR  an Android platform android.jar        BT    Android build-tools folder (d8, aapt2)
#   KEY   platform.pk8 (PKCS#8 DER)              CERT  platform.x509.pem
# Needs JDK 17, python3 and openssl on PATH. Never connects to a vehicle.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
: "${AJAR:?path to android.jar}" "${BT:?path to Android build-tools}" "${KEY:?path to platform.pk8}" "${CERT:?path to platform.x509.pem}"
OUT="$ROOT/build/g70probe"
rm -rf "$OUT"; mkdir -p "$OUT/classes"
javac --release 8 -Xlint:-options -encoding UTF-8 -cp "$AJAR" -d "$OUT/classes" $(find "$HERE/src" -name '*.java')
"$BT/d8" --min-api 17 --lib "$AJAR" --output "$OUT" $(find "$OUT/classes" -name '*.class')
"$BT/aapt2" link -I "$AJAR" --manifest "$HERE/AndroidManifest.xml" \
    --min-sdk-version 17 --target-sdk-version 17 -o "$OUT/base.apk"
(cd "$OUT" && zip -q -j base.apk classes.dex)
python3 "$ROOT/scripts/sign_apk_v1_legacy.py" "$OUT/base.apk" "$OUT/G70-Probe.apk" --key "$KEY" --cert "$CERT"
echo "built: $OUT/G70-Probe.apk"
