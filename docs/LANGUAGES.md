# Korean and English UI

> **G70 포크 안내 / G70 fork note.** 원작 [Veloster N Dashboard](https://github.com/reikop/veloster-n-dashboard)의 문서를 이름만 이 포크에 맞게 바꾼 것입니다. "확인"이라고 적힌 내용은 원작 차량(벨로스터 N)에서 확인된 것이고, G70에서 확인한 내용은 [G70 안내](G70_ko.md)에만 있습니다. This page comes from the original project with only the names changed; what it calls verified was verified on the original car (Veloster N). What was checked on a G70 is in the [G70 guide](G70.md) only.

[Documentation / 문서 안내](README.md) · [Status / 확인 범위](G70.md#not-supported-yet)

My Apps and G70 Dashboard support Korean and English. The default is **System**: Korean when the head-unit system language is Korean, English for all other system languages. This changes only our apps' display text; it does not change the vehicle/system language, numeric formatting, data decoding, units, or stored gauge/graph layouts.

- **My Apps:** open **Language / 언어** in the top bar. Select System, 한국어, or English, then Save. An enabled edge button and notification refresh in the selected language.
- **G70 Dashboard:** tap **KO** or **EN** in the top bar, just left of the clock, and choose a language.
- Each app saves its own preference. Setting English in My Apps does not overwrite a language explicitly chosen in G70 Dashboard.
- Android launcher/app-list names use system-language resources: **My Apps / 내 앱**, **G70 Dashboard / G70 계기판**. An in-app override does not rename the icon in another app's launcher.
- Media titles/artists, Bluetooth device names, other installed apps' labels and OEM screens are not translated. Diagnostic JSON keys and technical units remain stable.

Install with the installers from the release: [install guide](../INSTALL.md).

**Checks:** both API17 APKs build against API16, V1 signatures and packaged English/Korean labels are verified, 11 Java test programs and 43 Python tests pass. The service harness covers 16 scenarios including saved language, corrupt preference fallback, live overlay refresh and persisted error translation. Vehicle data/subscription/layout methods (137) are instruction-identical to v5; language choice leaves `Locale.getDefault()` untouched. These are offline/host checks, not emulator or vehicle execution.

## 한국어

‘내 앱’과 ‘G70 계기판’은 한국어·영어를 지원합니다. 기본값은 **System / 시스템**이며 내비 시스템 언어가 한국어이면 한국어, 그 외에는 영어로 표시합니다.

- **내 앱:** 상단 **Language / 언어** → 시스템·한국어·English 선택 → 저장.
- **G70 계기판:** 시계 왼쪽 상단 **KO / EN** 버튼에서 선택.
- 언어는 앱별로 따로 저장합니다. 차량 전체 언어나 다른 앱 설정을 변경하지 않습니다.
- 메뉴·차량 항목·게이지/그래프 편집·오류 안내·바로가기·알림을 번역했습니다. 음악 제목, 기기 이름, 순정 설정 화면은 그대로입니다.
- 런처에 보이는 앱 이름은 시스템 언어를 따릅니다. 앱 안에서 선택한 언어가 외부 런처 이름까지 바꾸지는 않습니다.

설치는 릴리스의 설치기로 합니다: [설치 안내](../INSTALL.md).
