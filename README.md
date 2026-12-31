
# ESP32 GT7 Dashboard with full-screen shift alert

> Unofficial fork of [caa1211/esp32-gt7-dashboard](https://github.com/caa1211/esp32-gt7-dashboard) 2.0.2. The dashboard, its seven themes and the documentation below are the original author's work.

## 👉 [Open the web installer](https://tamazawa.github.io/ESP32-GT7-Dashboard/)

### 💾 [Download the Windows installer](https://github.com/Tamazawa/ESP32-GT7-Dashboard/releases)

## What this fork adds

- **Full-screen shift alert in every theme.** The whole screen flashes red from the car's alert RPM until you shift up. It stays off while braking or coasting.
- **More screen sizes**, listed below.
- **WIDE theme**, a native 800x480 layout for the 4.3, 5 and 7-inch boards.
- **Less memory use.** A theme's memory is released when you switch to another theme.

<p align="center">
  <img src="photos/shift-alert.png" width="900" alt="GT3 theme on a 2.8-inch screen and WIDE theme on a 7-inch screen, each next to its red shift alert">
</p>

On the 2.4 to 3.5-inch boards the alert shows a large gear and the speed, because these boards have no memory for recolouring a whole theme. On the 4.3 to 7-inch boards the theme stays visible and turns red.

> **Photosensitivity:** the alert is a full-screen red flash. Its rate is kept just under three flashes per second, because faster red flashing can trigger seizures. Keep that limit if you change `SHIFT_FLASH_HALF_MS` in `src/dashboard/ShiftAlert.inc`.

## Boards

| Screen | Board | PlatformIO environment | Status |
| --- | --- | --- | --- |
| 2.4" | ESP32-2432S024 | `esp32-2432s024` | Tested only in emulator |
| 2.8" ILI9341 | ESP32-2432S028 | `esp32` | Working ✅ |
| 2.8" ST7789 | ESP32-2432S028 | `esp32-st7789` | Working ✅ |
| 3.2" | ESP32-2432S032 | `esp32-2432s032` | Tested only in emulator |
| 3.5" | ESP32-3248S035 | `esp32-3248s035` | Tested only in emulator |
| 4.3" | ESP32-8048S043 | `esp32s3-8048s043` | Tested only in emulator |
| 5" | ESP32-8048S050 | `esp32s3-8048s050` | Tested only in emulator |
| 7" | ESP32-8048S070 | `esp32s3-8048s070` | Tested only in emulator |

Every build starts in [Espressif's emulator](https://github.com/espressif/esp-emulator). Both 2.8-inch 2.1.0 builds are also confirmed on real boards. The other sizes are tested only in the emulator. On those boards the display colours, orientation and touch are unverified. Please open an issue with your board name and a photo if something is wrong.

The 4.3, 5 and 7-inch builds expect the capacitive (C) version with a GT911 touch controller. The 2.4, 3.2 and 3.5-inch builds detect resistive or capacitive touch at start-up.

---

# Original documentation

[Original README](https://github.com/caa1211/esp32-gt7-dashboard) | [繁體中文](README.zh-TW.md)

## Credits

- [caa1211/esp32-gt7-dashboard](https://github.com/caa1211/esp32-gt7-dashboard): original project. [Support the author on Ko-fi](https://ko-fi.com/caa1211)
- [SIMHUB ESP32 SUNTON Screen](https://github.com/1achy/https---github.com-1achy-SIMHUB-ESP32---SUNTON-screen)
- [gt7-udp](https://github.com/MacManley/gt7-udp)
- [WiFiManager](https://github.com/tzapu/WiFiManager)

## License

This project is released under the MIT License.

