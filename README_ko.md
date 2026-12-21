# Genesis G70 Dashboard — 제네시스 G70 계기판

[English](README.md) | **한국어**

<img src="docs/images/g70/in-car-performance.jpg" alt="차량 화면에 뜬 G70 계기판: 주행 중 퍼포먼스 화면" width="100%">

시험 차량 헤드유닛의 퍼포먼스 화면입니다. 2026-12-20 주행 중에 찍은 사진입니다.

국내 사양 2019년식 제네시스 G70 2.0T의 순정 내비(표준형 5세대, 기기 이름 `ik19_kr`)에 설치하는 독립 계기판 **G70 계기판**과 앱 실행 도우미 **'내 앱'**입니다. 차량이 내비로 이미 보내는 데이터를 읽기만 하고 차량에는 아무것도 보내지 않습니다. 제네시스·현대자동차의 공식 앱이 아닙니다.

> **0.1.1 버전입니다.** 두 앱은 0.1.0에서 시험 차량에 설치해 실행했고 유온·흡기·냉각수·외기 온도, 기어, 타이어 공기압이 화면에 나오는 것을 확인했습니다. 0.1.1에 넣은 블루투스 패치와 휴대폰 연결·USB·무선 업데이트·Wi-Fi는 아직입니다. 신호 해석은 실제 차에서 캡처한 데이터로 맞췄습니다. 확인한 것과 확인하지 못한 것은 [G70 안내](docs/G70_ko.md)에 나눠 적었습니다.

[설치](#설치) · [G70 안내](docs/G70_ko.md) · [문서](docs/README.md) · [보안·검증](SECURITY_ko.md) · [릴리스](https://github.com/shariest/g70-dashboard/releases/latest)

[MIT 라이선스](LICENSE)이며 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)(벨로스터 N용, MIT) v1.19.1을 포크해 G70에 맞춘 것입니다.

## 화면

PC에서 실제 화면 코드로 그린 그림입니다(`scripts/g70_screens.py`). 모든 화면에 D 4단 주행의 같은 순간을 G70 프레임으로 넣었습니다. 배터리·외기·유온·타이어 공기압은 차에서 캡처한 프레임이고, 나머지는 같은 형식의 예시 값입니다. G70이 주지 않는 값(계산 출력·토크, 배터리 SOC, TCS/ESC/ABS, 바퀴별 휠 속도)이 있던 칸은 G70이 주는 값으로 바꿨습니다.

<table>
<tr><td width="50%"><img src="docs/images/g70/startup.png" alt="시동 화면" width="100%"><br><b>시동 화면</b></td><td width="50%"><img src="docs/images/g70/overview.png" alt="전체 조망" width="100%"><br><b>전체 조망</b></td></tr>
<tr><td><img src="docs/images/g70/performance.png" alt="퍼포먼스, 마블 화이트" width="100%"><br><b>퍼포먼스</b> · 마블 화이트</td><td><img src="docs/images/g70/performance-blue.png" alt="퍼포먼스, 로열 블루" width="100%"><br><b>퍼포먼스</b> · 차를 누르면 색이 바뀝니다</td></tr>
<tr><td><img src="docs/images/g70/race.png" alt="레이스" width="100%"><br><b>레이스</b></td><td><img src="docs/images/g70/apex.png" alt="에이펙스" width="100%"><br><b>에이펙스</b></td></tr>
<tr><td><img src="docs/images/g70/f1.png" alt="F1" width="100%"><br><b>F1</b></td><td><img src="docs/images/g70/gauges.png" alt="게이지" width="100%"><br><b>게이지</b></td></tr>
<tr><td><img src="docs/images/g70/tacho.png" alt="타코" width="100%"><br><b>타코</b></td><td><img src="docs/images/g70/retro.png" alt="레트로, VFD 스타일" width="100%"><br><b>레트로</b> · 9가지 중 첫 스타일</td></tr>
<tr><td><img src="docs/images/g70/g70-apex.png" alt="G70 에이펙스" width="100%"><br><b>G70 에이펙스</b> · 이 포크의 화면</td><td><img src="docs/images/g70/g70-custom.png" alt="커스텀, 예시 레이아웃" width="100%"><br><b>커스텀</b> · 휴대폰에서 보낸 레이아웃(예시)</td></tr>
</table>

G70에서 고를 수 있는 화면은 23개입니다. 원작의 22개에 이 포크가 만든 **G70 에이펙스**와 **커스텀**을 더하고, 원작의 **내 차**(3D)는 뺐습니다. 이 포크가 만든 G70 3D 모델은 완성도가 낮아 지웠고, 원작의 벨로스터 N 모델은 G70이 아니기 때문입니다. 원작 화면 설명은 [원작 README](https://github.com/reikop/veloster-n-dashboard/blob/main/README_ko.md#화면)에, 두 화면의 구성과 커스텀 파일 형식은 [디자인 문서](docs/DESIGN_ko.md)에 있습니다. 차량 그림은 G70 탑뷰이며 마블 화이트, 레이싱 그레이, 타이타늄 블랙, 로열 블루, 라피스 블루, 블레이징 레드 여섯 색 중에서 고르면 저장됩니다.

## 표시하는 값

| 상태 | 값 |
| --- | --- |
| 차에서 캡처한 데이터로 맞춤 | 엔진 회전수, 가속 페달, 냉각수 온도, 유온, 흡기 온도, 외기 온도, 브레이크 압력, 가로·세로 G, 변속 레버, 현재 단수, 조향각, 조향 속도, 배터리 전압, 타이어 공기압, 흡기 압력(부스트), 차속 |
| 아직 못 찾음 (화면에 넣지 않음) | 타이어 온도, 연료량, 엔진 부하, 드라이브 모드, 문·램프 상태 |

차 한 대의 캡처로 확인했습니다. 외기 온도는 0.5 °C 단위로 표시하며, 유효한 값이 없으면 퍼포먼스 화면에 “신호 없음”이 나옵니다. 흡기 온도는 순정 계기판에 비교할 값이 없고 OBD 스캐너보다 4–6 °C 높게 읽혔습니다. 차속은 차량 속도와 조금 다르게 나오며 아직 보정하지 않았습니다. 주행 중 G값의 부호와 페달 비율은 확인하지 못했습니다. 근거와 바이트 위치는 [신호 해석 현황](docs/G70_ko.md#신호-해석-현황)에 있습니다. 추측한 값은 표시하지 않습니다.

## 설치

1. [최신 릴리스](https://github.com/shariest/g70-dashboard/releases/latest)에서 기기에 맞는 설치기 **하나**를 받습니다. 계기판과 '내 앱'은 설치기 안에 들어 있습니다.

   | 기기 | 파일 |
   | --- | --- |
   | Windows | `g70-installer-windows.zip` |
   | 맥 | `g70-installer-mac.zip` |
   | 리눅스 | `g70-installer-linux.zip` |
   | 안드로이드 폰 (OTG) | `g70-installer-android.apk` |

2. 차에서 엔지니어링 모드로 들어가 USB 포트를 디버깅으로 바꿉니다. 방법은 [G70 안내](docs/G70_ko.md#엔지니어링-모드-진입과-usb-디버깅-전환)에 그림과 함께 있습니다.
3. 앞쪽 멀티박스 USB 포트와 컴퓨터를 A–A 데이터 연결로 잇고 설치기에서 [설치]를 누릅니다. A–A 케이블이 없으면 A–C 케이블과 다이소 C(암)→A(수) 젠더로 만들 수 있습니다([케이블 구성](INSTALL.md#usb-케이블)). 설치기는 `ik19_kr`·API 17인 기기에만 설치합니다.

자세한 순서, 지우는 법, 안 될 때: [설치 안내](INSTALL.md)

## 사용 안내

- **시동을 걸었을 때:** 시동을 한참 껐다가 켜면 계기판이 스스로 다시 열립니다(시험 차량 사용자의 보고).
- **MAP·NAV 버튼을 누른 뒤:** 순정 내비 화면으로 넘어가면 계기판은 스스로 다시 열리지 않습니다.
- **다시 열려면:** 휴대폰이 차와 블루투스로 연결된 상태에서 휴대폰 **G70 캡처** 앱의 **차량 계기판 열기**를 눌러 보세요. 계기판 0.0.8 이상과 G70 캡처 1.1 이상(릴리스의 `G70-Capture.apk`, 안드로이드 10 이상)이 필요하고, 앱에서 차를 한 번 골라 두어야 합니다.

휴대폰에서 여는 기능은 차와 휴대폰 사이에서 아직 확인하지 못했습니다. 열리지 않으면 앱에 나오는 안내 문구를 확인해 주세요. 자세한 내용은 [G70 안내](docs/G70_ko.md#휴대폰으로-주행-캡처)에 있습니다.

## 업데이트

- **무선:** 휴대폰 블루투스 테더링을 연결하고 계기판 → 휴대폰 아이콘 → 앱 업데이트.
- **USB 메모리:** 릴리스의 `g70-usb-update.zip` 또는 USB 도구(`g70-usb-tool-windows.zip`, `g70-usb-tool-mac.zip`)로 메모리를 만들어 꽂습니다. [USB 업데이트](docs/USB_UPDATE.md)

두 방법 모두 이 포크의 키로 서명한 G70용 묶음만 설치합니다. 차에서는 아직 해보지 못했습니다.

## 신호 조사 도구

- **G70 Probe** (`apps/g70probe`): 내비 빌드, OEM 서비스, 차량 원시 데이터를 기록합니다. [사용법](apps/g70probe/README.md)
- **G70 캡처** (`apps/phone`, 릴리스의 `G70-Capture.apk`): 계기판이 블루투스로 보내는 원시 데이터를 안드로이드 폰에 저장하고, 커스텀 화면 레이아웃을 차로 보냅니다. [앱 구성](docs/DESIGN_ko.md#폰-앱-g70-캡처)

## 문서

[G70 안내](docs/G70_ko.md) · [설치 안내](INSTALL.md) · [화면·앱 디자인](docs/DESIGN_ko.md) · [문서 목록](docs/README.md) · [빌드·테스트](docs/BUILD.md) · [보안·검증](SECURITY_ko.md) · [출처·서명](NOTICE.md)

## 원작과 라이선스

[MIT](LICENSE). 원작은 [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard)이고, 원작이 가져온 [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard)(MIT)의 부분도 그대로 들어 있습니다. 원작의 이름을 무엇으로 바꿨는지와 포크에서 뺀 것은 [G70 안내](docs/G70_ko.md#원본에서-바꾼-것)에 있습니다.
