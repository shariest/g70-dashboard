# G70에서 계기판의 RPM·온도·부스트 등이 비어 있음: NModeManager 콜백 없음, HSCAN 매핑은 벨로스터 전용

- 상태: done
- 발견: 2026-12-16, 2019 G70 실차 (`apps/dashboard`)
- 영역: apps/dashboard (VehicleDataClient, HscanDataClient, HscanFrameDecoder), shared/.../Telemetry.java

## 요약

플랫폼 키로 서명한 계기판을 G70에 설치·실행하면 차속만 수신되고 나머지 값은 대시로 표시된다. `NModeManager` 리스너는 등록 오류 없이 등록되지만 콜백이 한 번도 오지 않는다. HSCAN 경로는 `jsn_kr` 빌드에서만 켜지고, 함수 코드 대응도 G70과 다르다.

## 재현

1. 계기판을 빌드하고 AOSP 4.2.2 플랫폼 테스트 키로 서명해 설치한다(서명 조건: `2026-12-16_g70-probe-apk-rejected-by-head-unit-signature.md`).
2. 정차·시동 상태에서 `adb -d shell am start -n com.github.shariest.g70.dashboard/.DashboardActivity`를 실행한다.
3. `adb -d logcat -s 'VehicleDash:*'`의 5초 진단 줄을 확인한다.

## 근거

- 진단 줄: 신호 7(차속)만 `1/60ms`로 한 번 수신하고, 0~6과 8 이후는 모두 `0/-1ms/unknown`이다. `unit=-1`(단위 미수신)이다.
- 같은 프로세스 로그: `BCMCanManager getIGNStatus()`, `VehicleInfoManager [onVehicleSpeedChanged()] speed: 0`, `[onGearChanged()] gear: 0`, `[onParkingBrakeChanged()] parkingBrake: 1`은 기록된다. NModeManager 관련 로그와 `G70Dashboard Subscription unavailable` 오류는 없다.
- Probe 캡처(`apps/g70probe/capture-20261216-182213-UUeLcK`, `capture-20261216-182320-JT7kwK`, 각 256 KB, 약 10 프레임/초): 컨테이너 헤더 `ff 0b 8e 01 8b c7 01 00`, 도메인 `0xc7`, 264바이트, XOR 0은 벨로스터와 같다. 1984 프레임 전부 유효하다. 함수 코드는 `0x00`~`0x22`이고, 벨로스터 디코더가 쓰는 `0x07`/`0x23`/`0x53`/`0x5a`/`0x6e`의 값 형태와 맞지 않는다(예: G70 `0x07`은 `03 00 00 80 c0 00 00 00` 고정).
- 기기에 `com.hkmc.ext.hcan` 공유 라이브러리와 `com.hkmc.telematics.hscan.tm_interface.ITM_HSCANService`가 있고, 문자열에 `CAN_GET_RPM`, `CAN_RPM`, `CAN_SPEED`, `ENGINE_TEMP`, `CAN_ODOMETER`가 있다. 사용 여부와 방식은 확인하지 않았다.

## 원인

- `VehicleDataClient`의 RPM·G·온도·단위·추가정보는 `NModeListener` 콜백에만 의존한다. G70 MICOM은 N모드 데이터를 보내지 않는 것으로 보인다.
- `HscanDataClient.start()`(`HscanDataClient.java:19-20`)는 `jsn_kr`/`eng.vmadmin.20250902.081552`에서만 시작하고, `HscanFrameDecoder.batch()`와 `Telemetry.hscanJsn()`은 벨로스터 함수 코드만 해석한다.
- 차속 단위가 NMode에서만 오므로 `Telemetry.speed()`의 유효성 판단(`speedUnit>=0`)이 실패해 차속도 표시되지 않을 수 있다(미확인).

## 영향

G70에서 계기판이 사실상 빈 화면이다. 차속·기어·주차 브레이크 외 신호는 아직 소스가 없다.

## 현재 우회

없음.

## 수정안

1. HSCAN 함수 코드와 신호 대응을 실측으로 찾는다: 정차 상태에서 공회전 → 약 2000 rpm 유지 → 공회전 → 약 3000 rpm 유지 구간을 Probe로 캡처하고, 계기판의 수온·외기온과 비교한다. 주행 캡처로 휠 속도를 찾는다.
2. 확인된 대응만 G70 전용 디코더(`ik19_kr`/`eng.vmadmin.20260114.093105` 게이트)로 추가한다.
3. 차속 단위를 VehicleInfo/설정에서 얻을 수 있는지 확인한다.
4. `ITM_HSCANService`의 RPM 조회가 수동 조회로 쓸 수 있는지는 별도로 조사한다.


## 해결 (2026-12-17 정리)

- 수정안 1·2대로 Probe 캡처를 실측해 G70 함수 코드를 해석했습니다. 해석 코드는 `Telemetry.hscanG70`입니다. `HscanDataClient`·`HscanFrameDecoder`는 `ik19_kr`/`eng.vmadmin.20260114.093105`에서 G70 함수 코드로 동작합니다. 해석한 값과 근거는 [신호 해석 현황](../../docs/G70_ko.md#신호-해석-현황)에 있습니다.
- 수정안 3: G70은 차속 단위를 보내지 않아 국내 계기판 기준 km/h로 가정했습니다. 코드에 `shortcut` 주석으로 남겼습니다.
- 수정안 4(`ITM_HSCANService` 수동 조회)는 조사하지 않았습니다.

## 검증 결과

- 2026-12-16: 이전 G70 빌드(10월 원작 기반)를 플랫폼 키로 서명해 정차한 차 한 대에 설치했습니다. HSCAN 수신과 신호 해석 현황의 값 표시를 확인했습니다.
- 그 해석을 원작 v1.19.1 위로 옮긴 이 저장소의 빌드는 PC 테스트(`tests/HscanTelemetryTest.java`, `tests/HscanFrameDecoderTest.java`)만 했습니다.
- 원문의 `docs/STATUS.md`는 이 저장소에 없습니다. 확인 범위는 [G70 안내](../../docs/G70_ko.md#아직-지원하지-않는-것)에 있습니다.
