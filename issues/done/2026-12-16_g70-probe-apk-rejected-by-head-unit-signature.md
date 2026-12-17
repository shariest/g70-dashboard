# 포함된 G70 Probe APK가 실차 G70 헤드유닛에서 서명 때문에 설치 거부됨

- 상태: done
- 발견: 2026-12-16, 2019 G70 실차 ADB 세션 (`apps/g70probe/G70-Probe-debug.apk`, `run-probe.sh`)
- 영역: apps/g70probe (빌드·서명), run-probe.sh, docs/INSTALL.md, docs/BUILD.md

## 요약

저장소에 포함된 `apps/g70probe/G70-Probe-debug.apk`는 실차 G70에서 `adb install` 시 `INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES`로 거부된다. 같은 APK를 공개 AOSP 4.2.2 플랫폼 테스트 키(`platform.pk8`/`platform.x509.pem`)로 다시 서명하면 설치·실행된다. 따라서 `./run-probe.sh`는 G70에서 설치 단계에서 실패한다.

## 재현

1. 헤드유닛을 USB 디버그 모드로 전환한다: 엔지니어링 모드 → Diagnosis → Factory Test에서 `0A 01`, `65 01`, `0A 02`를 차례로 SEND.
2. 맥 → USB-C 허브의 USB-A 포트 → A–A 데이터 경로 → 차량 앞 멀티박스 USB 포트로 연결한다. `adb devices -l`에 `product:ik19_kr model:daudioplus`가 `device`로 표시된다.
3. 저장소 루트에서 다음을 실행한다.

```sh
adb -d install -r apps/g70probe/G70-Probe-debug.apk
# Failure [INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES]
```

## 근거

- 대상 기기: `ro.product.name=ik19_kr`, `ro.product.model=daudioplus`, Android 4.2.2 / API 17, `ro.build.type=user`, `ro.build.tags=dev-keys`, `ro.build.version.incremental=eng.vmadmin.20260114.093105`, `persist.sys.dipo.state=debug`, `sys.usb.config=adb`.
- 기기 기능 목록에 `com.hkmc.software.engineermode.adb_hide`가 있다.
- 포함된 APK(SHA-256 `65cd6b5748d3dcabdd1fadce48db8a80a8deb479cc6f97d8e98233598e8e2bff`)의 v1 서명: 서명자 `CN=Android Debug, O=Android, C=US`, `META-INF/ANDROIDD.SF`/`.RSA`, SHA-1 다이제스트, 서명 속성 없음, `X-Android-APK-Signed: 2, 3`. v1 형식 자체는 API 17 조건을 만족한다.
- 시도별 결과(2026-12-16, 같은 기기):
  | 서명 | 결과 |
  | --- | --- |
  | 포함된 APK 그대로 (apksigner, Android Debug 인증서) | `INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES` |
  | 같은 페이로드, jarsigner 배치(META-INF 앞, v2 블록 없음) + 속성 없는 SHA1/RSA PKCS#7, 새 자체 서명 키 | `INSTALL_PARSE_FAILED_INCONSISTENT_CERTIFICATES` |
  | 같은 배치, 공개 AOSP `android-4.2.2_r1` 플랫폼 테스트 키 | `Success`, `am start` → `Status: ok` |
- 기기의 `/system/framework/framework-res.apk` 서명 인증서 SHA-256은 `C8:A2:E9:BC:CF:59:7C:2F:B6:DC:66:BE:E2:93:FC:13:F2:FC:47:EC:77:BC:6B:2B:0D:52:C1:1F:51:19:2A:B8`이다. `menu-entry/tool-sources.json`의 AOSP 플랫폼 인증서, `archive/upstream/apks/*`의 서명자와 같다.
- 설치 실패 시 `logcat`의 main/system/events 버퍼에는 PackageParser 사유가 남지 않았다.
- 플랫폼 키로 서명한 Probe는 `hscan_mux`에 연결해 256 KB 원시 캡처를 두 번 완료했다(`capture-20261216-182213-UUeLcK`, `capture-20261216-182320-JT7kwK`).

## 원인

`apps/g70probe/build.sh:25`가 `~/.android/debug.keystore`의 Android Debug 키로 서명한다. 이 헤드유닛은 시스템 플랫폼 인증서(공개 AOSP 테스트 키)가 아닌 인증서로 서명된 패키지를 `INCONSISTENT_CERTIFICATES`로 거부하는 것으로 보인다. 서명 형식을 바꾸고 키만 그대로 둔 시도는 실패했고, 키만 플랫폼 키로 바꾼 시도는 성공했다. 거부하는 OEM 코드 위치는 확인하지 않았다.

## 영향

- README와 `docs/INSTALL.md`의 기본 절차(`./run-probe.sh`, `.\run-probe.cmd`)가 G70에서 설치 단계에서 실패한다.
- `docs/BUILD.md`의 미서명 대시보드·내 앱 빌드도 같은 조건을 만족해야 할 가능성이 높다(미검증).

## 현재 우회

포함된 APK의 페이로드를 공개 AOSP 4.2.2 플랫폼 테스트 키로 다시 서명해 설치한다. jarsigner(`-sigalg SHA1withRSA -digestalg SHA1 -sigfile CERT`)로 서명한 뒤 `META-INF/CERT.RSA`를 `openssl cms -sign -binary -noattr -md sha1`로 만든 속성 없는 분리 서명으로 교체했다. 키는 `menu-entry/tool-sources.json`에 고정된 URL·SHA-256으로 받았다.

## 수정안

1. `apps/g70probe/build.sh`가 `menu-entry/tool-sources.json`의 해시 고정 AOSP 플랫폼 키로 v1 서명하도록 바꾼다(`scripts/build_menu_entry.py`의 `sign()`과 같은 속성 없는 SHA1/RSA 형식).
2. 새로 서명한 `G70-Probe-debug.apk`로 교체하고 `SHA256SUMS`, `apps/g70probe/README.md`, `docs/STATUS.md`의 해시·서명 설명을 갱신한다.
3. `docs/INSTALL.md`·`docs/BUILD.md`에 G70이 플랫폼 키 서명을 요구한다는 실차 근거를 기록한다.


## 해결 (2026-12-17 정리)

- 수정안 1: `apps/g70probe/build.sh`가 공개 AOSP 4.2.2 플랫폼 테스트 키로 서명합니다. 키는 `scripts/ci_tools.sh`가 고정 URL에서 받아 SHA-256을 확인합니다. 원문의 `menu-entry/tool-sources.json`은 원작 전용 메뉴 도구와 함께 이 저장소에서 빠졌습니다.
- 수정안 2: 포함된 Probe는 `apps/g70probe/G70-Probe.apk`입니다. 그 키로 서명한 빌드이고, 2026-12-16에 차에서 실제로 돌린 것입니다.
- 수정안 3: 계기판과 '내 앱'도 같은 키로 서명해야 합니다. [G70 안내](../../docs/G70_ko.md#엔지니어링-모드-진입과-usb-디버깅-전환)와 [설치 안내](../../INSTALL.md#직접-빌드해서-설치)에 적었습니다.

## 검증 결과

- 플랫폼 키로 서명한 Probe를 차에 설치해 실행했습니다. `hscan_mux` 원시 캡처 두 번(각 256 KB)을 받았습니다(2026-12-16).
- 같은 키로 서명한 이전 G70 빌드의 계기판도 같은 날 설치되었습니다.
