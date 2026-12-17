#!/usr/bin/env bash
# Called by run-probe.sh. Also works directly with adb on PATH.
set -euo pipefail
cd "$(dirname "$0")"
command -v adb >/dev/null || { echo "저장소 루트에서 ./run-probe.sh 를 실행하세요. / Run ./run-probe.sh from the repository root." >&2; exit 1; }
# Keep Android paths intact for native adb.exe in Git Bash. Local paths below are relative.
export MSYS_NO_PATHCONV=1

adb devices -l
if ! serial=$(adb -d get-serialno | tr -d '\r') ||
   [[ -z "$serial" || "$serial" == unknown || "$(adb -s "$serial" get-state | tr -d '\r')" != device ]]; then
    echo "대상 헤드유닛 한 대를 USB로 연결하고 docs/G70_ko.md의 USB 디버깅 전환을 확인하세요. / Connect one head unit and check the USB switch in docs/G70.md." >&2
    exit 1
fi
target=(adb -s "$serial")
"${target[@]}" install -r G70-Probe.apk

# One capture into its own folder: start the probe, save its log, pull the raw stream when it is done.
# $1: empty for a plain capture, or a body action (door_fl ...): then the script times the action instead of waiting for Enter.
capture_once() {
    local action="${1:-}" capture logger result remote
    capture=$(mktemp -d "capture-$(date +%Y%m%d-%H%M%S)${action:+-$action}-XXXXXX")
    # The head unit logs heavily and old lines rotate out, so the probe's log is saved while it runs.
    "${target[@]}" shell rm -f /sdcard/g70_hscan.bin "/sdcard/g70-$capture.bin"
    "${target[@]}" logcat -c
    "${target[@]}" logcat -v time -s 'G70PROBE:*' > "$capture/g70_probe_log.txt" &
    logger=$!
    trap 'kill "$logger" 2>/dev/null || true' EXIT
    result=$("${target[@]}" shell am start -S -W -n com.github.shariest.g70.probe/.ProbeActivity --es capture_id "$capture")
    printf '%s\n' "$result"
    if ! grep -Eq '^Status: ok[[:space:]]*$' <<< "$result"; then
        echo "G70 Probe 실행을 확인할 수 없습니다. / The probe did not start." >&2
        exit 1
    fi
    if [[ -z "$action" ]]; then
        echo "정차 상태에서 Probe 화면을 열어 두세요. 화면에 캡처 완료(약 40초) 또는 미연결 메시지가 나오면 Enter를 누르세요."
        echo "Keep the probe open while parked. Press Enter when it reports the capture is complete (about 40 s) or not connected."
        read -r _
    else
        timed "$action" "$capture"
    fi
    kill "$logger" 2>/dev/null || true
    # The bundled APK writes g70_hscan.bin; a build from the current source writes g70-<capture>.bin.
    for remote in "/sdcard/g70-$capture.bin" /sdcard/g70_hscan.bin; do
        if "${target[@]}" pull "$remote" "$capture/g70_hscan.bin.part" >/dev/null 2>&1 && [[ -s "$capture/g70_hscan.bin.part" ]]; then
            mv "$capture/g70_hscan.bin.part" "$capture/g70_hscan.bin"
            break
        fi
    done
    [[ -s "$capture/g70_hscan.bin" ]] || echo "이번 실행의 원시 데이터가 없습니다. g70_probe_log.txt에서 연결 상태를 확인하세요. / No raw data; see g70_probe_log.txt." >&2
    echo "수집 폴더 / Capture folder: $(pwd)/$capture"
}

# Body signals (doors, boot, bonnet, windows): one action per capture, so that whatever changes with it stands out.
# The capture runs about 40 s: closed for the first 10 s, one beep = open, two beeps at 24 s = close. steps.txt records
# those seconds and how long the capture took; tools/body_diff.py reads it.
wait_log() {   # $1 text, $2 log file, $3 seconds
    local until=$((SECONDS + $3))
    until grep -q "$1" "$2" 2>/dev/null; do
        (( SECONDS < until )) || return 1
        sleep 0.2
    done
}
timed() {
    local action="$1" capture="$2" start
    if ! wait_log 'connected hscan_mux' "$capture/g70_probe_log.txt" 30; then
        echo "차량 데이터에 연결되지 않았습니다. / Not connected to the vehicle data." >&2
        return
    fi
    start=$SECONDS
    echo "[$action] 캡처 시작. 10초 동안 그대로 두세요. / Capture started: leave it closed for 10 s."
    while (( SECONDS - start < 10 )); do sleep 0.2; done
    printf '\a'; echo "[$action] 지금 여세요(창문은 끝까지 내리세요). / Open it now (window: all the way down)."
    while (( SECONDS - start < 24 )); do sleep 0.2; done
    printf '\a'; sleep 0.3; printf '\a'; echo "[$action] 지금 닫으세요. / Close it now."
    wait_log 'raw capture full' "$capture/g70_probe_log.txt" 60 || echo "캡처 완료 기록이 없습니다. / No end-of-capture line." >&2
    printf 'action %s\nopen 10\nclose 24\nduration %s\n' "$action" "$((SECONDS - start))" > "$capture/steps.txt"
}

ACTIONS="door_fl door_fr door_rl door_rr trunk bonnet window_fl window_fr window_rl window_rr"
if [[ "${1:-}" == body ]]; then
    shift
    # shellcheck disable=SC2086
    (( $# )) || set -- $ACTIONS
    for action in "$@"; do
        [[ " $ACTIONS " == *" $action "* ]] || { echo "알 수 없는 동작 / unknown action: $action ($ACTIONS)" >&2; exit 1; }
    done
    for action in "$@"; do
        echo
        echo "== $action == 그 자리로 가서 준비한 뒤 Enter. 소리 한 번에 열고, 두 번에 닫습니다. / Get in place, then press Enter. One beep: open. Two beeps: close."
        read -r _
        capture_once "$action"
    done
    echo
    echo "분석 / Analyse: python3 apps/g70probe/tools/body_diff.py $(pwd)/capture-*"
else
    capture_once
fi
