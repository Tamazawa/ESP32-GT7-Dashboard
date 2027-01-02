# GT7 Dashboard for Android

[Slovenščina](#slovenščina)

A live Gran Turismo 7 dashboard on your Android phone or tablet. The app reads telemetry straight from the PlayStation over Wi-Fi. No PC, SimHub or ESP32 needed.

## 👉 [Download GT7-Dashboard.apk](GT7-Dashboard.apk)

<p align="center">
  <img src="dashboards.png" width="900" alt="Dashboard picker with eight themes: Wide, GT3, Classic, Radar, Mono, Endurance, Halo and Delta">
</p>

## Features

- Eight dashboards: Wide, GT3, Classic, Radar, Mono, Endurance, Halo and Delta
- Six backgrounds, or a picture from your phone
- Live delta to your fastest lap in every dashboard, shown after one valid full lap (in a race after the second). Laps that the game does not accept, such as a cut corner in a time trial, are not used
- Full-screen red flash 400 RPM before the rev limit of each car, adjustable from 200 to 1000 RPM or off. The limiter is measured the first time you hold full throttle against it, then remembered for that car
- Optimal shift points: the flash starts when the next gear begins to pull harder, for each gear of your car. Choose **Optimal shift point** under **Revlim flash**, then use every gear for two or three laps and hold full throttle up to the limiter on the straights
- Checks for new versions once a day
- Finds the PS5 by itself, or uses an IP address you enter
- Menus in English and Slovenian
- Demo drive for trying the dashboards without the game

## Installation

You need Android 6.0 or later.

1. Open the APK link above on your phone and download the file.
2. Open the file. If Android asks, allow your browser to install apps.
3. Start the app and choose a language.
4. Connect the phone to the same home network as the PS5.
5. Start Gran Turismo 7 and drive onto the track.

When a new version is available, the app offers to download and install it. You can also check under **About**. Your settings are kept.

## Use

| Action | Result |
| --- | --- |
| Tap the screen | Opens the menu: dashboard, revlim flash, background, language, PS5 address, about and updates, demo drive |
| Swipe left or right | Switches to the next or previous dashboard |

## If the PS5 is not found

- Check that the phone is on Wi-Fi and not on a guest network.
- Turn off any VPN on the phone.
- Enter the PS5 address by hand: tap the screen and choose **PS5 address**. On the console, look under **Settings > Network > Connection Status**.

> **Photosensitivity:** the rev limit alert is a full-screen red flash, kept just under three flashes per second because faster red flashing can trigger seizures. You can turn it off in the menu.

## Building

`build.sh` builds and signs the APK on Debian or Ubuntu. The packages it needs are listed at the top of the script. A build with your own key cannot be installed over the APK from this page. Uninstall that one first.

## Credits

- Dashboard designs are based on [caa1211/esp32-gt7-dashboard](https://github.com/caa1211/esp32-gt7-dashboard) (MIT License).
- The text font is Roboto Condensed, under the [SIL Open Font License](assets/Roboto-OFL.txt).

This is an unofficial app. It is not affiliated with Sony Interactive Entertainment or Polyphony Digital.

---

# Slovenščina

Dashboard za Gran Turismo 7 na telefonu ali tablici Android. Aplikacija bere telemetrijo neposredno s PlayStationa prek Wi-Fi. Računalnika, SimHuba in ESP32 ne potrebuješ.

## 👉 [Prenesi GT7-Dashboard.apk](GT7-Dashboard.apk)

## Kaj omogoča

- Osem dashboardov: Wide, GT3, Classic, Radar, Mono, Endurance, Halo in Delta
- Šest ozadij ali tvoja slika s telefona
- Živa razlika do najhitrejšega kroga v vseh dashboardih, po prvem veljavnem celem krogu (na dirki po drugem). Krogi, ki jih igra ne prizna, npr. sekanje v Time Trialu, se ne upoštevajo
- Rdeče utripanje celega zaslona 400 obratov pred rev limitom vsakega avta, nastavljivo od 200 do 1000 obratov ali izklopljeno. Omejevalnik se izmeri, ko prvič držiš poln plin do konca, nato si ga aplikacija zapomni za ta avto
- Optimalne točke prestavljanja: utripati začne, ko naslednja prestava potegne bolje, za vsako prestavo tvojega avta. V meniju **Revlim utripanje** izberi **Optimalna točka prestavljanja**, nato dva do tri kroge uporabljaj vse prestave in na ravninah drži poln plin do omejevalnika
- Enkrat na dan preveri, ali je na voljo nova verzija
- Samodejno iskanje PS5 ali ročni vnos naslova IP
- Meniji v slovenščini in angleščini
- Demo vožnja za preizkus brez igre

## Namestitev

Potrebuješ Android 6.0 ali novejši.

1. Na telefonu odpri zgornjo povezavo do APK in prenesi datoteko.
2. Odpri datoteko. Če Android vpraša, brskalniku dovoli nameščanje aplikacij.
3. Zaženi aplikacijo in izberi jezik.
4. Telefon poveži v isto domače omrežje kot PS5.
5. Zaženi Gran Turismo 7 in zapelji na progo.

Ko je na voljo nova verzija, ti aplikacija ponudi prenos in namestitev. Preveriš lahko tudi sam v oknu **O aplikaciji**. Nastavitve ostanejo.

## Uporaba

| Dejanje | Kaj se zgodi |
| --- | --- |
| Tapneš zaslon | Odpre se meni: dashboard, revlim utripanje, ozadje, jezik, naslov PS5, o aplikaciji in posodobitve, demo vožnja |
| Podrsaš levo ali desno | Prikaže se naslednji ali prejšnji dashboard |

## Če aplikacija ne najde PS5

- Preveri, ali je telefon povezan na Wi-Fi in ne uporablja omrežja za goste.
- Na telefonu izklopi VPN.
- Naslov PS5 vpiši ročno: tapni zaslon in izberi **Naslov PS5**. Na konzoli ga najdeš v nastavitvah omrežja, pod stanjem povezave.

> **Občutljivost na svetlobo:** opozorilo na rev limitu je rdeče utripanje celega zaslona. Utripne malo manj kot trikrat na sekundo, ker lahko hitrejše rdeče utripanje sproži epileptični napad. V meniju ga lahko izklopiš.
