
# ESP32 GT7 Dashboard with full-screen shift alert

> Unofficial fork of [caa1211/esp32-gt7-dashboard](https://github.com/caa1211/esp32-gt7-dashboard) 2.0.2. The dashboard, its original themes and the linked documentation are the original author's work.

## 👉 [Open the web installer](https://tamazawa.github.io/ESP32-GT7-Dashboard/)

### 💾 [Download the Windows installer](https://github.com/Tamazawa/ESP32-GT7-Dashboard/releases)

### 📱 [Android app](android/README.md)

## What this fork adds

- **Full-screen shift alert in every theme.** The whole screen flashes red from 400 RPM below the rev limit of the car you drive until you shift up. Change the distance under **SETTINGS**, **REVLIM FLASH**, from 200 to 1000 RPM, let the game decide, or turn the alert off. The rev limiter is measured the first time you hold full throttle against it and remembered for that car, because the maximum sent by the game is too high for some cars. It stays off while braking or coasting. With SimHub, the alert RPM comes from SimHub.
- **Optimal shift points.** Choose **OPTIMAL SHIFT** under **REVLIM FLASH** and the screen flashes when the next gear starts to pull harder, for each gear of the car you drive. The dashboard measures the power curve while you drive: use every gear for two or three laps and hold full throttle up to the limiter on the straights. Until a gear is measured, the flash starts 400 RPM before the limiter. **SHIFT POINTS** shows the results.
- **Updates over Wi-Fi.** Choose **DEVICE SETTINGS**, **CHECK FOR UPDATE**. Version 2.2.0 itself must be installed once by USB, with the web installer or the Windows installer.
- **More screen sizes**, listed below.
- **Backgrounds.** Six pictures that work with every theme. Tap the screen and choose **BACKGROUND**.
- **Live delta in every theme.** You see the difference to your fastest lap while you drive, not only after the lap.
- **DELTA theme** on every screen size. It shows a very large live difference to your fastest lap, on green when you are ahead and red when you are behind.
- **HALO theme** on every screen size. The RPM bar runs around the edge of the whole screen and meets at the top when it is time to shift, so you can read it with peripheral vision. Brake and throttle sliders with percentages sit beside the gear.
- **WIDE theme**, a native 800x480 layout for the 4.3, 5 and 7-inch boards.
- **Less memory use.** A theme's memory is released when you switch to another theme.

<p align="center">
  <img src="photos/shift-alert.png" width="900" alt="GT3 theme on a 2.8-inch screen and WIDE theme on a 7-inch screen, each next to its red shift alert">
</p>

<p align="center">
  <img src="photos/delta.png" width="900" alt="DELTA theme on a 2.8-inch screen, ahead of and behind the fastest lap">
</p>

GT7 does not send a live delta, so the dashboard works it out. It remembers the track position and time of your fastest full lap since you chose the car, and compares you at the same point of the track. Laps that the game does not accept, for example with a cut corner in a time trial, are not used. The value appears after one valid full lap (in a race after the second lap), and a restart of the board clears it. With SimHub, the themes show the last lap against the best lap instead.

<p align="center">
  <img src="photos/halo.png" width="900" alt="HALO theme on a 2.8-inch screen and on a 7-inch screen">
</p>

On the 2.4 to 3.5-inch boards the alert shows a large gear and the speed, because these boards have no memory for recolouring a whole theme. On the 4.3 to 7-inch boards the theme stays visible and turns red.

> **Photosensitivity:** the alert is a full-screen red flash. Its rate is kept just under three flashes per second, because faster red flashing can trigger seizures. You can turn the alert off under **SETTINGS**. Keep that limit if you change `SHIFT_FLASH_HALF_MS` in `src/dashboard/ShiftAlert.inc`.

<p align="center">
  <img src="photos/backgrounds.png" width="900" alt="Six backgrounds: sunset, night city, carbon, headlights, flag and tunnel">
</p>

The pictures were drawn for this project and are not taken from the game. To add your own, see `tools/genbackgrounds.py`.

The original RETRO and POCKET themes are not included in this fork.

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

Every build starts in [Espressif's emulator](https://github.com/espressif/esp-emulator). Both 2.8-inch boards are also confirmed on real hardware with version 2.1.0. The shift points and the updates over Wi-Fi, new since 2.2.0, have only been tested in the emulator on ESP32. The other sizes are tested only in the emulator. On those boards the display colours, orientation and touch are unverified. Please open an issue with your board name and a photo if something is wrong.

The 4.3, 5 and 7-inch builds expect the capacitive (C) version with a GT911 touch controller. The 2.4, 3.2 and 3.5-inch builds detect resistive or capacitive touch at start-up.

---

# Original documentation

[Original README](https://github.com/caa1211/esp32-gt7-dashboard) | [繁體中文](README.zh-TW.md)

## Credits

- [caa1211/esp32-gt7-dashboard](https://github.com/caa1211/esp32-gt7-dashboard): original project. [Support the author on Ko-fi](https://ko-fi.com/caa1211)
- [theRTB/GT7ShiftTone](https://github.com/theRTB/GT7ShiftTone): its measured power curves were used to check the shift points, and it showed that GT7 sends wrong gear ratios for some cars
- [SIMHUB ESP32 SUNTON Screen](https://github.com/1achy/https---github.com-1achy-SIMHUB-ESP32---SUNTON-screen)
- [gt7-udp](https://github.com/MacManley/gt7-udp)
- [WiFiManager](https://github.com/tzapu/WiFiManager)

## License

This project is released under the MIT License.

