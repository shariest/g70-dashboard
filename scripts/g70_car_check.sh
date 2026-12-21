#!/bin/bash
# Genesis G70 fork: run this with the head unit on ADB (docs/G70.md explains the USB switch).
#
#   scripts/g70_car_check.sh                 report what the phone link and wireless update need. Changes nothing.
#   scripts/g70_car_check.sh --install DIR   also remove the old G70 build and install DIR/dashboard.apk and DIR/hub.apk
#   scripts/g70_car_check.sh --logs FILE     save the phone-link / update log lines (run it after trying them in the car)
#
# ADB may name the adb executable; otherwise adb must be on PATH. Park the car first.
set -euo pipefail
ADB="${ADB:-adb}"
command -v "$ADB" >/dev/null || { echo "adb not found; set ADB=/path/to/adb" >&2; exit 1; }
export MSYS_NO_PATHCONV=1
serial=$("$ADB" -d get-serialno 2>/dev/null | tr -d '\r') || true
if [[ -z "${serial:-}" || "$serial" == unknown || "$("$ADB" -s "$serial" get-state 2>/dev/null | tr -d '\r')" != device ]]; then
    echo "No head unit on ADB. Switch the USB port to debugging (0A 01, 65 01, 0A 02) and connect an A-to-A data cable." >&2
    exit 1
fi
car=("$ADB" -s "$serial")
sh() { "${car[@]}" shell "$@" | tr -d '\r'; }

if [[ "${1:-}" == "--logs" ]]; then
    out="${2:?file to write}"
    "${car[@]}" logcat -d -v time | grep -E " [VDIWE]/(G70-PAN|NDashboard|VehicleDash|G70BtExport|BtPatch|PanService|AndroidRuntime)" > "$out" || true
    echo "saved $(wc -l < "$out" | tr -d ' ') lines to $out"
    exit 0
fi

product=$(sh getprop ro.product.name); build=$(sh getprop ro.build.version.incremental); sdk=$(sh getprop ro.build.version.sdk)
ok() { [[ "$1" == "$2" ]] && echo "ok" || echo "DIFFERENT (this fork expects $2)"; }
echo "== Head unit"
echo "product   $product   $(ok "$product" ik19_kr)"
echo "build     $build   $(ok "$build" eng.vmadmin.20260114.093105)"
echo "Android   API $sdk   $(ok "$sdk" 17)"
echo
echo "== What the phone link and wireless update need"
for tool in /system/bin/amossu /system/bin/busybox; do
    line=$(sh "ls -l $tool 2>&1" | head -1)
    if [[ "$line" == *"No such file"* || -z "$line" ]]; then echo "MISSING   $tool  -> the phone link cannot work on this head unit as written"
    else echo "found     $line"; fi
done
echo "bluetooth $(sh pm list features | grep -c 'android.hardware.bluetooth') feature(s); adapter setting bluetooth_on=$(sh settings get global bluetooth_on 2>/dev/null || echo '?')"
echo "tether    bluetooth tether interfaces: $(sh getprop ro.tether.denied 2>/dev/null | sed 's/^$/-/') ; net.tethering.noprovisioning=$(sh getprop net.tethering.noprovisioning | sed 's/^$/-/')"
echo "-- network interfaces (a phone tether shows up as bt-pan or bnep0 while connected)"
sh "netcfg 2>/dev/null || ip addr 2>/dev/null || cat /proc/net/dev" | sed 's/^/   /' | head -20
echo
echo "== Installed"
sh pm list packages | grep -E "veloster|shariest" | sed 's/^/   /' || echo "   (none)"
for package in com.github.shariest.g70.dashboard com.github.shariest.g70.carplayhub com.github.shariest.g70.hub; do
    version=$(sh dumpsys package "$package" | grep -m1 -E "versionCode|versionName" | sed 's/^ *//') || true
    [[ -n "${version:-}" ]] && echo "   $package  $version"
done

if [[ "${1:-}" == "--install" ]]; then
    dir="${2:?folder with dashboard.apk and hub.apk}"
    [[ -f "$dir/dashboard.apk" && -f "$dir/hub.apk" ]] || { echo "need $dir/dashboard.apk and $dir/hub.apk" >&2; exit 1; }
    echo
    echo "== Install"
    # The earlier private G70 build used the same dashboard id and its own My Apps (...g70.hub): start clean of both.
    for old in com.github.shariest.g70.dashboard com.github.shariest.g70.hub; do
        if sh pm list packages | grep -q "package:$old"; then
            echo "removing $old: $("${car[@]}" uninstall "$old" | tr -d '\r' | tail -1)"
        fi
    done
    for apk in dashboard hub; do echo "$apk.apk: $("${car[@]}" install -r "$dir/$apk.apk" 2>&1 | tr -d '\r' | tail -1)"; done
    "${car[@]}" logcat -c
    sh am start -n com.github.shariest.g70.dashboard/.DashboardActivity | tail -1
    echo "Now try the phone link in the car, then run: scripts/g70_car_check.sh --logs g70-update-log.txt"
fi
