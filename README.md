# Smart Wifi

[🇧🇷 Português](README.pt-BR.md) · 🇺🇸 English

An Android app that automatically switches between your home's two Wi-Fi networks, the **2.4 GHz** one and the **5 GHz** one, depending on signal strength:

- when the **5 GHz** signal (faster) gets weak, it moves to **2.4 GHz** (reaches farther);
- when 5 GHz becomes good again, it **returns to 5 GHz**.

On its own, Android tends to stay on the network it is already connected to ("good enough"), even when the other band is much better. Smart Wifi fixes that.

> **Status: test version.** Used on a Galaxy S21 FE, S23 Ultra and S26 (Samsung, One UI). Not published on any app store.

> **Language note:** the app has English and Brazilian Portuguese screens. The family installation guide (`docs/guia-familia.md`) is in Portuguese only; the rest of the documentation is in English (this README also exists in Portuguese: [README.pt-BR.md](README.pt-BR.md)). Some log lines quoted in the technical document are shown as the app writes them, in Portuguese.

## How it works

Since Android 10, a regular app cannot switch networks directly (`enableNetwork()`, `reconnect()` and similar calls always fail). What Android does allow is the **network suggestion API** (`WifiNetworkSuggestion`): the app provides the networks, the password and a **priority**, and the system decides.

The app uses it like this:

1. The user registers the pair of networks (with **different** names, for example `home` and `home5G`).
2. A **foreground service** monitors the signal **only while the screen is on**.
3. A rule decides when to switch bands (in `rules/Decider`, plain, testable Kotlin):
   - it leaves 5 GHz when the signal stays below **-75 dBm** for 6 s, **provided the pair's 2.4 GHz network shows up in the scan at -80 dBm or better** (otherwise it stays on 5 GHz, to avoid ending up with no Wi-Fi);
   - it returns to 5 GHz when the signal seen in a scan reaches **-65 dBm** or better for 6 s;
   - it enforces a minimum of 60 s between switches (hysteresis, to avoid flip-flopping).
4. To switch, the app resubmits the suggestions with the priority inverted. Android reconnects on the preferred band within a few seconds (there is a drop of 4 to 5 s).

The thresholds and waiting times can be adjusted on the **Advanced** screen.

## Screens

- **Language:** English or Brazilian Portuguese. The first screen asks which one (or "Automatic", which follows the phone's language); it can be changed later with the **Language / Idioma** button on the dashboard. Texts live in `res/values/strings.xml` (English) and `res/values-pt-rBR/strings.xml`. The log stays in Portuguese on purpose, because the in-app analyzer reads it.
- **First use:** permissions, network setup, final settings (automatic switching, battery, saved networks, Samsung "Smart Wi-Fi").
- **Networks:** once saved, it shows only the names; passwords are never shown again, and there are buttons to change the name and the password of each network.
- **Dashboard:** a card for each network in the pair, colored by signal: green (good), yellow (fair), red (poor; on 5 GHz this is the point where the app moves to 2.4 GHz). It shows the connected network, the link speed, where the internet is going out and the last switch. When the app notices something in its own history (for example, returns to 5 GHz that fail at a weak signal), a **Suggestions** card appears with Apply, Ignore and Undo; nothing changes on its own. The analyzer also points out drops concentrated on one mesh point or always at the same time of day. If Android stops the service without the app asking, the dashboard shows a notice with the Samsung steps (unrestricted battery and apps that never sleep).
- **Advanced:** technical panel, log, manual test buttons and threshold settings.

## Requirements

- Android **12** (API 31) or newer.
- A router (or mesh) with **two networks with different names**, one on each band.
- Tested on **Samsung** phones. Other brands should work, but this has not been verified.

## Known limitations

- **Saved networks get in the way.** The app cannot forget networks saved in Android (the system blocks it). With saved networks of the same name, Android ignores the app's suggestions, so you have to forget them in the Wi-Fi settings. The app detects this case and warns on the dashboard.
- Samsung's **"Smart Wi-Fi"** (switching to mobile data when Wi-Fi is poor) sends the internet to mobile data. It has to be turned off.
- Switching happens only **while the screen is on**.
- After the phone **restarts**, the service does not come back by itself: the app shows a notification asking you to open it.
- The **network passwords** are stored **encrypted** on the device (AES-256-GCM, with an Android Keystore key that never leaves it) and **excluded from backup**. The network names are stored as plain text. The log files are also excluded from backup.
- The release build (signed, without R8 optimization) was tested on one device with the full flow. The first version, with R8 turned on, crashed on startup, which is why it is turned off.

## Privacy

The app has **no internet permission**: nothing leaves the phone. The location permission is required by Android for any app to read Wi-Fi network names and signal; the app does not use GPS and does not store your position.

## Installing

- **Download:** the signed APK is on the [Releases page](https://github.com/felipeschwartz/smartwifi/releases/latest) (requires Android 12 or later).
- For people who will **use** it: [`docs/guia-familia.md`](docs/guia-familia.md) (APK installation, first use and phone settings; in Portuguese).
- For whoever **distributes** the APK: [`docs/distribuir-apk.md`](docs/distribuir-apk.md).

## Building

Requirements: a recent Android Studio with the Android SDK installed, and a phone with USB debugging turned on (or an emulator).

```bash
git clone https://github.com/felipeschwartz/smartwifi.git
```

Open the folder in Android Studio, wait for Gradle to sync and run it on the device. The project uses Kotlin, Jetpack Compose, `minSdk` 31 and `targetSdk` 37. Avoid cloning into synchronized folders (OneDrive, Dropbox), because Gradle generates many files.

The unit tests (the decision rule, the log analyzer, the encryption and the texts of both languages) are plain unit tests and run from Android Studio or with `./gradlew test`. The screen tests (`app/src/androidTest`) need a phone or emulator: right-click the folder > Run.

## Structure

```
app/src/main/java/top/felipeschwartz/smartwifi/
├── rules/     band-switching decider and killed-service detection (plain Kotlin, with tests)
├── analysis/  log analyzer that produces the suggestions (plain Kotlin, with tests)
├── wifi/      network reading, scanning and sending the suggestions
├── service/   foreground service and the reminder after a restart
├── i18n/      language choice and application
├── ui/        screens (Jetpack Compose)
└── AppLog.kt  in-memory and on-disk log
docs/          family guide (in Portuguese) and APK distribution
viabilidade-tecnica-android.md   technical analysis, decisions and test results
```

## Documentation

[`viabilidade-tecnica-android.md`](viabilidade-tecnica-android.md) gathers Android's restrictions, the design decisions and the results measured in the tests, with official sources.

## License

All rights reserved. See the [LICENSE](LICENSE) file. The code is visible for reference only and may not be copied, modified or distributed without written permission.
