# Security and verification

**English** | [한국어](SECURITY_ko.md)

This repository publishes evidence anyone can check: the hashes of the release files, a way to rebuild the car APKs and compare them, and the permissions and network destinations of every app.

## 1. Check where a file came from
This fork's releases are built on the maintainer's computer with `scripts/build_release.sh`, not by GitHub Actions, so unlike the original project they carry no GitHub build attestation. Use the release's `SHA256SUMS.txt` to check that a downloaded file is the published one.

## 2. Rebuild and compare (car APKs)
```sh
git checkout v0.1.1
python3 scripts/reproduce.py --aapt2 "$ANDROID_HOME/build-tools/35.0.0/aapt2" --release v0.1.1
```

`IDENTICAL` means the APKs in the release installers are byte-for-byte what you built. It needs JDK 17, Python 3, openssl and Android build-tools. 0.1.1 was built on macOS with the aapt2 of build-tools 35.0.0; whether another computer or another aapt2 version produces the same bytes has not been checked.

## 3. What the apps do

| App | Internet permission | Network |
|---|---|---|
| G70 Dashboard | yes | Bluetooth PAN, local name discovery and optional GitHub release checks and downloads |
| My Apps | none (from 1.16.0) | None |
| Phone installer | yes | GitHub only (version check, its own update) |
| PC installers | — | GitHub releases; Google's official platform-tools when adb is missing |

G70 Dashboard uses `INTERNET` for its built-in server and app updates. It waits automatically after boot, updates and launch. HTTP binds to the private Bluetooth PAN address and accepts only the tethering gateway. mDNS advertises g70.local on PAN. Sessions have random tokens and Host and Origin checks. This is plain HTTP and WebSocket without TLS or a separate password. Anyone operating the tethering device can open the page. Use only trusted devices.

**PAN and app updates** start after choosing a bonded device on the head unit. The app keeps the Bluetooth address in private storage even when automatic connection is off. Choosing 기기 선택 해제 removes it. The per-connection internet usage estimate lives in memory and excludes local dashboard traffic. While the ignition is on, connectivity probes and signed release checks use mobile data to reach `github.com` and `release-assets.githubusercontent.com` over HTTPS. Servers see the connection IP. The client sends no vehicle data, Bluetooth address or web tokens. Downloads and installation each require a local tap. The USB update public key authenticates the manifest, followed by APK hash and signer checks. Browser requests cannot trigger installation or choose URLs. [Operation and limits](pan/README.md#english)

The circuit page on phones and tablets receives the track number, progress along its centreline, lap and sector times for the current and five most recent laps, the session best lap, best sector times, peak speeds and peak lateral G per corner for the current lap and two preceding completed laps. This discloses approximate location on a known course to the tethering device. The service withholds raw GPS fixes and off-course positions.

The browser displays car readings and CUSTOM feedback. Stationary requests include odometer queries, destination dispatch and settings snapshots. Restoring requires confirmation on the head unit. There is no settings upload or drive-mode write. Searches go from the browser to Photon. Speech handling depends on the browser provider. Ledger entries and photos stay in that browser. The phone requests a fixed, cacheable OCR worker from the head unit for fuel receipts. The worker uses a bundled Korean model with network connections disabled by its content security policy. The server has no receipt upload endpoint. [Service and storage details](webapp/README.md#english)

G70 Dashboard (`com.github.shariest.g70.dashboard`)

| Permission | Used for |
|---|---|
| `INTERNET` | N Web and app updates |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | List bonded devices and reconnect the selected PAN |
| `INSTALL_PACKAGES` | Apply verified dashboard and My Apps updates after a local tap and stationary check |
| `ACCESS_FINE_LOCATION` | Regional taxi fares, circuit lap timer, day/night |
| `SYSTEM_ALERT_WINDOW` | Floating window |
| `RECEIVE_BOOT_COMPLETED` | Start N Web and resume enabled PAN and floating window options |
| `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` | Settings backup, records, fonts |
| `REBOOT` | Restart after a font change |

My Apps (`com.github.shariest.g70.carplayhub`)

| Permission | Used for |
|---|---|
| `INSTALL_PACKAGES` | [USB update](docs/USB_UPDATE.md): installs only the two apps, after you tap Install, when signature and hashes match |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` | Bluetooth pairing |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE` | Wi-Fi in the Android utilities: the connection checks, and the Wi-Fi page (turns Wi-Fi on and joins the chosen network only on a tap; the password is stored in Android's Wi-Fi settings) |
| `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE` | Shortcut button |
| `RECEIVE_BOOT_COMPLETED` | Restoring the shortcut after boot, if switched on |
| `WRITE_EXTERNAL_STORAGE` | USB update, diagnostic files |
| `REBOOT` | Restart |

Phone installer (`com.github.shariest.g70.installer`): `INTERNET`, `REQUEST_INSTALL_PACKAGES` (its own update).

CI checks the permission list, placement of network code and prohibited network and code-loading APIs. [Checks](tests/test_security_policy.py)

**Signing**: the car apps carry the public AOSP platform test key, the only one the head unit accepts. Anyone can get that key, so a signature alone does not show a file is from this repository. Download from this repository's releases and check as above.

**Root**: The factory `amossu` helper is used for Settings → Fonts when you tap Apply, and Settings → Navigation when you confirm Install navigation patch or Restore factory. The navigation patch backs up the navigation's data and installs a patch made from the car's own factory navigation with `pm install -r` (`/system` is not changed). Restoring uses `pm uninstall`. Phone icon → 연결 설정 → Bluetooth patch does the same for the factory Bluetooth: it backs up the Bluetooth app's data, switches on PAN (two bool resources and one branch of the reverse-tethering stop) and installs the result with `pm install -r`. These operations use `FontManager.root`. With PAN enabled on the supported JSN firmware, `NetGuard` also uses this helper for temporary PAN rules, routes and, on PAN-only connections, DNS. It preserves the vehicle modem route. A separate pinned ARMv7 HTTPS helper handles release traffic. [Components](third_party/vnnet/THIRD_PARTY_NOTICES.txt)

**Navigation patch signing**: the dashboard carries the public platform test key above. The factory navigation and Bluetooth are signed with it, so the dashboard uses it to sign the patches it makes on the car. The G70's factory Bluetooth signature has not been checked on a car yet; if the key differs, `pm install` refuses and nothing changes. The key is public, not a secret.

## 4. Not covered
- The PC installers have no paid code signing, so Windows SmartScreen and macOS Gatekeeper warn.
- Compatibility beyond the target head unit (`jsn_kr`, API 17) and in-car behaviour: see [status](docs/G70.md#not-supported-yet).

## Reporting a vulnerability
Please use **Security → Report a vulnerability** instead of a public issue.

## Genesis G70 fork

This fork adds one service to the dashboard, `BtExportService`, with two secure Bluetooth RFCOMM sockets, so only a phone already paired with the head unit can connect. The capture socket streams the raw `hscan_mux` bytes to that phone for offline analysis and only sends: bytes from the phone are read and discarded and never reach the vehicle. The upload socket accepts one length-prefixed text file of at most 8 KB, a CUSTOM page layout; the dashboard validates every line (`CustomLayout`), stores it as a display setting and answers OK or the error. A layout is never executed and nothing from it is sent to the vehicle; a silent connection is dropped after 15 seconds. It uses the Bluetooth permission the dashboard already declares and opens no network connection. The service starts with the dashboard and at boot. It has not been exercised between a car and a phone yet. [G70 notes](docs/G70.md)

| G70 app | Permissions | Used for |
| --- | --- | --- |
| G70 Probe (head unit) | `WRITE_EXTERNAL_STORAGE` | Saving the 256 KB capture to `/sdcard` |
| G70 Capture (phone) | `BLUETOOTH` (Android 11 and older), `BLUETOOTH_CONNECT`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `POST_NOTIFICATIONS`, `WAKE_LOCK` | Connecting to the paired car and recording with the screen off. No Internet permission |

Updates in this fork: the apps hold the fork's own update key (public half SHA-256 `12b6ddac9a55a2224d669bc201fb7a0048f5fc0983704b1585abcf3e6cd51758`) and read this fork's releases, so an upstream bundle is refused and a G70 head unit takes only a bundle made for `ik19_kr`. The phone link's root helper is allowed on the one G70 build this fork targets and has not run on a car.
