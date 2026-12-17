#!/bin/bash
# Genesis G70 fork: a quick local build of the two car APKs and g70-usb-update.zip, the bundle that the car's wireless
# update and the USB update accept. The full release with the PC and phone installers is scripts/build_release.sh.
# Never connects to a vehicle.
#
#   JAVA    JDK 17 java                         AJAR   android.jar (API 16 or 17)
#   AAPT2   aapt2                               R8     r8.jar (with D8)
#   KEY     AOSP platform.pk8 (PKCS#8 DER)      CERT   AOSP platform.x509.pem      (public test key the head unit accepts)
#   UPDATE_KEY  this fork's private update key (PEM); default ~/.g70-dashboard/update-signing-key.pem
#
# The bundle is for product ik19_kr and is signed with the fork's update key; UsbUpdateKey.java holds the public half.
# Publish it as the asset g70-usb-update.zip of a release tagged v<versionName>. A car updates only to a higher
# versionCode, so raise both app manifests first.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${JAVA:?path to JDK 17 java}" "${AJAR:?path to android.jar}" "${AAPT2:?path to aapt2}" "${R8:?path to r8.jar}"
: "${KEY:?path to platform.pk8}" "${CERT:?path to platform.x509.pem}"
UPDATE_KEY="${UPDATE_KEY:-$HOME/.g70-dashboard/update-signing-key.pem}"
[ -f "$UPDATE_KEY" ] || { echo "update key not found: $UPDATE_KEY" >&2; exit 1; }
OUT="$ROOT/build/g70-release"
rm -rf "$OUT"; mkdir -p "$OUT"
cd "$ROOT"
python3 webapp/build.py >/dev/null
for app in dashboard hub; do
    python3 scripts/build.py "$app" --java "$JAVA" --android-jar "$AJAR" --aapt2 "$AAPT2" --r8-jar "$R8" --out "$OUT/$app" >/dev/null
    python3 scripts/sign_apk_v1_legacy.py "$OUT/$app/$app-UNSIGNED.apk" "$OUT/$app.apk" --key "$KEY" --cert "$CERT" >/dev/null
done
python3 scripts/usb_update.py --dashboard "$OUT/dashboard.apk" --hub "$OUT/hub.apk" --key "$UPDATE_KEY" --cert "$CERT" \
    --product ik19_kr --out "$OUT/g70-usb-update.zip"
# Check the bundle the way the car does: the manifest signature against the public key built into the apps.
python3 - "$OUT/g70-usb-update.zip" "$ROOT/apps/hub/src/com/github/shariest/g70/carplayhub/usb/UsbUpdateKey.java" <<'PY'
import re, subprocess, sys, tempfile, zipfile, pathlib
bundle, source = sys.argv[1:]
der = bytes.fromhex(re.search(r'DER = "([0-9a-f]+)"', pathlib.Path(source).read_text()).group(1))
with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(bundle) as z:
    t = pathlib.Path(tmp)
    (t / "pub.der").write_bytes(der); (t / "m.txt").write_bytes(z.read("g70-update/manifest.txt")); (t / "m.sig").write_bytes(z.read("g70-update/manifest.sig"))
    subprocess.run(["openssl", "dgst", "-sha256", "-verify", str(t / "pub.der"), "-keyform", "DER", "-signature", str(t / "m.sig"), str(t / "m.txt")], check=True, stdout=subprocess.DEVNULL)
print("signature matches the key in UsbUpdateKey.java")
PY
echo "bundle: $OUT/g70-usb-update.zip"
