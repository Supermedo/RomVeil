<h1 align="center">
  <img src="app/src/main/res/drawable/ic_romveil_logo.png" alt="RomVeil Logo" width="120">
  <br>
  RomVeil
</h1>

<p align="center">
  <b>A typography-centric, premium retro game launcher designed for simplicity and style on Android.</b><br>
  <a href="https://www.romveil.com/">🌎 Visit romveil.com</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84.svg?style=flat-square&logo=android" alt="Platform">
  <img src="https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square" alt="License">
</p>

---
![app-5](https://github.com/user-attachments/assets/ea4e26f7-f168-4196-b747-ed6717ce4d06)
![app-2](https://github.com/user-attachments/assets/96d87fdd-6bfb-43f4-8218-5727bab15bd1)
![app-1](https://github.com/user-attachments/assets/355820c6-c8c1-4811-9aa3-cfc1f005b4a5)


## 🌟 About The App

**RomVeil** is not an emulator itself, but a beautiful **front-end launcher** that brings all your retro games together in one cinematic interface. 

Many emulation front-ends suffer from "grid fatigue"—endless, cluttered screens of squares that feel overwhelming to navigate. **RomVeil was built to fix that.** By taking inspiration from modern, premium streaming services, RomVeil focuses heavily on **elegant typography, glassmorphism, and large, beautiful background art**. It makes your game collection feel like a curated gallery rather than a chaotic file system.

### Why RomVeil?
* **Cinematic Experience:** Games are presented with massive, edge-to-edge background art, clean modern fonts, and smooth blurring effects.
* **No-Fuss Setup:** Just tell RomVeil where your games are. It automatically reads the folder name to figure out what console it is (e.g., "SNES", "Switch", "GameCube") and does the rest.
* **Zero-Click Scraping:** You don't have to manually download box art. RomVeil's background engine silently grabs high-quality covers, release years, and game descriptions from the internet automatically.
* **Play With One Button:** Press "Play." That's it. RomVeil automatically knows exactly how to talk to over 50 different Android emulators, bypassing the complex setup normally required to launch games.

---

## ✨ Features

* **Adaptive Premium UI:** The interface automatically scales perfectly. Whether you are on a compact phone held vertically, a wide tablet, or an Android-based handheld gaming console, the layout adjusts to fit the screen flawlessly.
* **Controller Friendly:** Designed to be used with a physical gamepad. You can navigate the entire application—scrolling through games, changing platforms, and opening settings—using only the D-Pad, bumpers, and face buttons.
* **Smart Emulator Bridge:** RomVeil fixes Android 11+ storage limitations (Scoped Storage) automatically. It perfectly launches standalone emulators (like DuckStation, PPSSPP, Dolphin, Redream) and RetroArch cores without you needing to fiddle with file permissions.
* **Modern Console Support:** Not just for 8-bit games. RomVeil natively supports modern platforms including **Nintendo Switch** (Eden, Yuzu, Sudachi, Uzuy) and **Nintendo 3DS** (Citra, Lime3DS).

### New in this version
* **A redesigned library screen:** blurred cover art behind the list, a cover panel with release year, developer, genre, rating, description and play history, and a highlight colour taken from each game's cover.
* **Sort and discover:** sort by title, recently played, most played, recently added or rating. Press **R2** (or the random button) to jump to a random game.
* **Better search:** matches titles, genres, developers and system names.
* **Favourites filter**, plus filters for each system in your library.
* **Auto-detect systems:** add one folder with a sub-folder per console (for example `snes`, `psx`, `Game Boy Advance`) and RomVeil sorts them out.
* **Multi-disc aware:** `.cue`/`.gdi` games no longer show their `.bin` tracks, and `.m3u` playlists hide the individual discs.
* **More systems:** Master System, Game Gear, Sega CD, PC Engine, Atari 2600 and Neo Geo Pocket.
* **Controller hints** at the bottom of the screen whenever a gamepad is connected.
* **Pick your own cover** with the system photo picker, and reset a game's emulator back to the system default.
* **Cleaner first-run setup** that scans first, then asks for emulators only for the systems you actually have.
* **Discs and cartridges:** the selected game floats on screen as its disc or cartridge, drawn after the real one for each console, with the cover art on the label.
* **Built-in updates:** RomVeil looks for new versions on GitHub and installs them from **Settings → About** (you confirm each install). Automatic checks can be turned off there.
* **Smoother on TV boxes and handhelds:** the blurred background no longer costs anything per frame, scrolling does far less work, and release builds are about a quarter of the old size.

---

## 🎮 Controls

| Button | Action |
| --- | --- |
| D-pad up / down | Move through games (hold to scroll fast) |
| D-pad left / right | Jump to the next / previous letter (or a page when not sorted A–Z) |
| A | Play |
| B | Back |
| X | Search |
| Y | Game options (favourite, rename, cover, emulator, remove) |
| Select | Toggle favourite |
| L1 / R1 | Previous / next system filter (also switches Settings sections) |
| L2 | Change sort order |
| R2 | Random game |
| Start | Settings |

On touch screens: drag the list to scroll, tap a title to select it, tap again to play, and long-press for options.

---

## 🎮 How To Use

1. **Download Emulators:** Install your favorite standalone emulators (like PPSSPP, DuckStation) or RetroArch from the Play Store or GitHub.
2. **Add a Folder:** Open RomVeil and add a folder during setup, or later in Settings → Library → Add folder.
3. **Select Your ROMs:** Pick the folder on your phone containing your game files.
4. **Let It Scrape:** RomVeil will automatically recognize the games and start downloading their cover art.
5. **Play:** Tap a game in the main menu. If you don't have the right emulator installed, RomVeil will instantly offer a button to "GET" it and take you straight to the download page.

---

## 🛠️ For Developers

RomVeil is open source and built using modern Android architecture:
- **Language:** Kotlin
- **UI:** Jetpack Compose natively
- **Architecture:** MVVM, Dagger Hilt, Room Database, Retrofit
- **APIs Used:** ScreenScraper.fr, LibRetro, TheGamesDB, RAWG, MobyGames.

### Building from Source
1. Clone the repository:
   ```bash
   git clone https://github.com/Supermedo/RomVeil.git
   ```
2. Open in Android Studio.
> **Note on Scraper Credentials:** The ScreenScraper developer credentials have been safely extracted. To compile the app, add your own developer credentials to the locally generated `local.properties` file:
> ```properties
> screenscraper.dev.id=your_dev_id
> screenscraper.dev.password=your_dev_password
> ```
> Users can also enter developer credentials and their own scraper keys in **Settings → Artwork**.

### Publishing an update
The app updates itself from this repository's GitHub releases (the repository is set by `UPDATE_REPO` in `app/build.gradle.kts`). For installed copies to pick up a new version:
1. Raise **both** `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build a release APK signed with the **same key** as the previous releases (`./gradlew assembleRelease` with `keystore.properties` in place). Android refuses an update signed with a different key.
3. Create a GitHub release whose **tag is the version** (`v1.0.7` for `versionName = "1.0.7"`) and attach the APK. A `.zip` with the APK inside also works. Drafts and pre-releases are ignored.

The app compares the tag with its own version, downloads the file, and checks it is a newer build of RomVeil signed with the same key before handing it to Android's installer.

> Release builds are shrunk with R8. If you add a library that is used through reflection, add its keep rules to `app/proguard-rules.pro` and try a release build before publishing.

> Google Play does not allow apps to update themselves. Copies installed from Play hide the updater, but a Play build should also drop the `REQUEST_INSTALL_PACKAGES` permission from the manifest.

### Tests
Pure-Kotlin logic (title matching, filename cleanup, folder detection) has JVM unit tests:
```bash
./gradlew testDebugUnitTest
```

## ⚖️ Disclaimer
RomVeil is strictly a frontend launcher. It **does not** include any ROMs, BIOS files, copyrighted materials, or emulator binaries. Users are responsible for supplying their own legally obtained game dumps.
