# Genesis G70 Dashboard

**English** | [한국어](README_ko.md)

<img src="docs/images/g70/in-car-performance.jpg" alt="G70 Dashboard on the car's screen: the Performance page while driving" width="100%">

The Performance page on the test car's head unit, photographed while driving on 2026-12-20.

A standalone dashboard, **G70 Dashboard**, and the app launcher **My Apps** for the factory head unit of the Korean-market 2019 Genesis G70 2.0T (Standard Gen5, product `ik19_kr`). It only reads data the car already sends to the head unit and sends nothing to the car. Not an official Genesis or Hyundai app.

> **Version 0.1.1.** Both apps were installed and run on the test car in 0.1.0, and the oil, intake, coolant and outside temperatures, the gear and the tyre pressures were seen on its screen; the Bluetooth patch added in 0.1.1, the phone link, USB and wireless update and Wi-Fi have not. The signal decoding was fitted to data captured on a real car. The [G70 guide](docs/G70.md) separates what was checked from what was not.

[Install](#install) · [G70 guide](docs/G70.md) · [Documentation](docs/README.md) · [Security & verification](SECURITY.md) · [Releases](https://github.com/shariest/g70-dashboard/releases/latest)

[MIT licensed](LICENSE). A fork of [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard) (for the Veloster N, MIT) v1.19.1, adapted to the G70.

## Screens

Drawn on a PC by the real screen code (`scripts/g70_screens.py`). Every page gets the same moment of a drive in D, 4th gear, as G70 frames: the battery, outside air, oil and tyre frames were captured on the car, the rest are example values in the same layouts. Where a page had a reading the G70 does not send (calculated power and torque, battery SOC, TCS/ESC/ABS, the four wheel speeds), it shows one the G70 does send.

<table>
<tr><td width="50%"><img src="docs/images/g70/startup.png" alt="Startup" width="100%"><br><b>Startup</b></td><td width="50%"><img src="docs/images/g70/overview.png" alt="Overview" width="100%"><br><b>Overview</b></td></tr>
<tr><td><img src="docs/images/g70/performance.png" alt="Performance, Marble White" width="100%"><br><b>Performance</b> · Marble White</td><td><img src="docs/images/g70/performance-blue.png" alt="Performance, Royal Blue" width="100%"><br><b>Performance</b> · tap the car to change its colour</td></tr>
<tr><td><img src="docs/images/g70/race.png" alt="Race" width="100%"><br><b>Race</b></td><td><img src="docs/images/g70/apex.png" alt="Apex" width="100%"><br><b>Apex</b></td></tr>
<tr><td><img src="docs/images/g70/f1.png" alt="F1" width="100%"><br><b>F1</b></td><td><img src="docs/images/g70/gauges.png" alt="Gauges" width="100%"><br><b>Gauges</b></td></tr>
<tr><td><img src="docs/images/g70/tacho.png" alt="Tacho" width="100%"><br><b>Tacho</b></td><td><img src="docs/images/g70/retro.png" alt="Retro, the VFD style" width="100%"><br><b>Retro</b> · the first of nine styles</td></tr>
<tr><td><img src="docs/images/g70/g70-apex.png" alt="G70 APEX" width="100%"><br><b>G70 APEX</b> · this fork's page</td><td><img src="docs/images/g70/g70-custom.png" alt="CUSTOM with the sample layout" width="100%"><br><b>CUSTOM</b> · a layout sent from the phone (sample)</td></tr>
</table>

A G70 offers 23 screens: the original project's 22, described in its [README](https://github.com/reikop/veloster-n-dashboard#screens), plus this fork's **G70 APEX** and **CUSTOM** ([design and layout format, Korean](docs/DESIGN_ko.md)), less the original's **My Car** (3D): the fork's own G70 model was too rough and was removed, and the original's Veloster N model is not a G70. The car is drawn as a G70 seen from above in one of six factory paints (Marble White, Racing Gray, Titanium Black, Royal Blue, Lapis Blue, Blazing Red); the choice is saved.

## Readings

| State | Readings |
| --- | --- |
| Fitted to data captured on the car | Engine speed, accelerator pedal, coolant temperature, oil temperature, intake air temperature, outside temperature, brake pressure, lateral and longitudinal G, shift lever, current gear, steering angle, steering speed, battery voltage, tyre pressure, intake pressure (boost), road speed |
| Not found yet (left off the screens) | Tyre temperature, fuel level, engine load, drive mode, door and lamp state |

Readings were checked against captures from one car. Performance shows the outside temperature in 0.5 °C steps or “No signal” if unavailable. The intake air temperature has no cluster figure to compare with and read 4–6 °C above an OBD scanner. The road speed reads a little differently from the car; no correction is applied yet. The sign of the G readings and the pedal ratio while driving are unchecked. Evidence and byte positions: [signal map](docs/G70.md). No guessed value is displayed.

## Install

1. Download **one** installer for your device from the [latest release](https://github.com/shariest/g70-dashboard/releases/latest). The dashboard and My Apps are inside it.

   | Device | File |
   | --- | --- |
   | Windows | `g70-installer-windows.zip` |
   | macOS | `g70-installer-mac.zip` |
   | Linux | `g70-installer-linux.zip` |
   | Android phone (OTG) | `g70-installer-android.apk` |

2. In the car, enter engineering mode and switch the USB port to debugging. The [G70 guide](docs/G70.md) shows how, with a picture.
3. Connect the front multibox USB port to the computer with an A-to-A data link and press Install. Without an A-to-A cable, a USB A-to-C cable plus a USB-C (female) to USB-A (male) adapter does the same ([cable, Korean](INSTALL.md#usb-케이블)). The installers install only on a device that is `ik19_kr` with API 17.

Step by step, uninstalling and troubleshooting (Korean): [INSTALL.md](INSTALL.md)

## Using it

- **After starting the car:** when the car has been off for a long while, the dashboard opens by itself again (reported by the test car's user).
- **After pressing MAP or NAV:** once the factory navigation takes the screen, the dashboard does not come back by itself.
- **To bring it back:** with the phone connected to the car over Bluetooth, try **차량 계기판 열기** ("open the car's dashboard") in the **G70 Capture** phone app. It needs dashboard 0.0.8 or later and G70 Capture 1.1 or later (`G70-Capture.apk` from the release, Android 10+), with the car chosen once in the app.

Opening from the phone has not yet been confirmed between a car and a phone. If nothing opens, read the message the app shows. Details: [G70 guide](docs/G70.md#capture-a-drive-on-a-phone).

## Updates

- **Wireless:** connect the phone's Bluetooth tethering, then Dashboard → phone icon → App update.
- **USB stick:** `g70-usb-update.zip` from the release, or make the stick with the USB tool (`g70-usb-tool-windows.zip`, `g70-usb-tool-mac.zip`). [USB update](docs/USB_UPDATE.md)

Both install only bundles for the G70 signed with this fork's key. Neither has been tried on a car.

## Signal research tools

- **G70 Probe** (`apps/g70probe`): records the head unit build, OEM services and raw vehicle data. [How to run it](apps/g70probe/README.md)
- **G70 Capture** (`apps/phone`, `G70-Capture.apk` in the release): stores the raw data the dashboard sends over Bluetooth on an Android phone and sends CUSTOM layouts to the car.

## Documentation

[G70 guide](docs/G70.md) · [Install guide](INSTALL.md) · [All documents](docs/README.md) · [Build and test](docs/BUILD.md) · [Security & verification](SECURITY.md) · [Sources and signing](NOTICE.md)

## Origin and licence

[MIT](LICENSE). The original project is [reikop/veloster-n-dashboard](https://github.com/reikop/veloster-n-dashboard); the parts it took from [sung9155/i30-pd-dashboard](https://github.com/sung9155/i30-pd-dashboard) (MIT) are included as they were. The [G70 guide](docs/G70.md) lists which of the original's names were changed and what the fork left out.
