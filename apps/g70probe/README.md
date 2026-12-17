# G70 Probe

A small read-only app for the Genesis G70 head unit. It records the Android build, the OEM vehicle services it can see and about 40 seconds (256 KB) of raw `hscan_mux` data, which is how the [G70 signal map](../../docs/G70.md#signal-map) was made.

G70 헤드유닛용 읽기 전용 조사 앱입니다. Android 빌드 정보, 보이는 OEM 차량 서비스, 약 40초(256 KB) 분량의 `hscan_mux` 원시 데이터를 기록합니다. [G70 신호 해석 현황](../../docs/G70_ko.md#신호-해석-현황)은 이 앱으로 만들었습니다.

| File | Purpose |
| --- | --- |
| `G70-Probe.apk` | The build that ran on the test car, signed with the public AOSP 4.2.2 platform test key. It always writes `/sdcard/g70_hscan.bin` |
| `run_probe.sh` | Installs and starts the probe, saves its log while it runs and pulls the capture. Run `./run-probe.sh` or `run-probe.cmd` from the repository root |
| `run_probe.sh body [action...]` · `tools/body_diff.py` | One timed capture per body action (doors, boot, bonnet, windows) and the tool that lists the bits which follow it. See the G70 guide: [English](../../docs/G70.md#find-the-door-boot-and-window-signals) · [한국어](../../docs/G70_ko.md#문트렁크창문-신호-찾기). |
| `build.sh` | Builds the current source and signs it with that key (`AJAR`, `BT`, `KEY`, `CERT`) |
| `tools/G70HscanScan.java` | Offline frame tally for a pulled capture |

Usage, the USB debugging switch and the results are in [docs/G70.md](../../docs/G70.md) · [한국어](../../docs/G70_ko.md). Captures are written to `capture-*/` here and stay out of git.
