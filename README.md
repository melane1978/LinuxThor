# LinuxThor

A lightweight, Linux-themed dual-screen Android gaming frontend and home launcher purpose-built for the **AYN Thor** (and compatible dual-screen Android handhelds).

## Features

- **Dual-Screen Architecture**
  - **Top Display (6.0" 1080p):** Clean Linux Desktop with Tux wallpaper, live Linux telemetry bar (battery, RAM, storage, clock), a centered **Top 5 pinned apps** mini-dock, and Carousel or Grid game browsing. Stays on your Desktop even while adjusting Settings on the bottom screen.
  - **Bottom Display (3.92" Touch Command Deck):** 6 quick-access Pods (`Desktop`, `Consoles`, `Favs`, `Recent`, `Search`, `Settings`), console switcher, full Android app drawer, and live boxart/settings controls.
  - **Single-Screen Mode:** Optional toggle for single-display handhelds or docked use.
- **Unified Dual-Screen Gamepad Controls**
  - D-pad, analog sticks, `A/B/X/Y`, `L1/R1`, `Start`, and `Select` work seamlessly regardless of whether the top or bottom display has touch focus.
  - `B` / Back cleanly navigates menus without dismissing the bottom display or accidentally closing the launcher.
- **Bulk Boxart Scraper + Bundled MAME Catalog**
  - One-tap **Download All Boxart** (or per-console sync) in `Settings → Library & System` with live progress, stop control, and 7-day cached Libretro thumbnail indexes.
  - Includes a bundled **9,472-entry MAME shortname-to-title catalog** so arcade ROMs display proper titles and match boxart automatically.
  - Region-prioritized, fuzzy token-set matching with `Named_Snaps` fallback and automatic retry.
- **Future-Proof Emulator & Platform Support**
  - **23 built-in platforms** with direct launchers for standalone emulators (**Azahar**, **melonDS**, **Dolphin**, **PPSSPP**, **NetherSX2 / AetherSX2**, **DuckStation**, **Cemu**) and **RetroArch 64-bit** cores.
  - **In-app `+ Bind Installed App`** picker in `Settings → Emulators` to link any newly installed Android emulator to any console without updating the app.
  - **Custom JSON config** (`/storage/emulated/0/ROMs/linuxthor_custom.json`) for defining custom platforms, custom Android Intent extras, or new RetroArch cores with one-tap `Reload JSON`.
- **Linux Aesthetics & Customization**
  - Default Tux *"LINUX OS // THOR EDITION"* wallpaper plus 5 Linux-inspired themes (Arch, Ubuntu, Mint, Terminal, Nord), Solid OLED / Glass surfaces, silent-by-default UI with optional click sounds, haptics, and background music.
- **Low Resource Footprint**
  - ~0% CPU when idle, bounded bitmap memory cache, and automatically releases the bottom presentation while a game is running.

## Supported Built-in Platforms

`NES`, `SNES`, `N64`, `GameCube`, `Wii`, `Game Boy`, `Game Boy Color`, `Game Boy Advance`, `Nintendo DS`, `Nintendo 3DS`, `Nintendo Switch`, `Sega Master System`, `Mega Drive / Genesis`, `Sega Saturn`, `Dreamcast`, `PS1`, `PS2`, `PS3`, `PSP`, `MAME / Arcade`, `Neo Geo`, `PC Engine`, `DOS` — plus any custom platform defined in `linuxthor_custom.json`.

## Custom Emulators (`linuxthor_custom.json`)

LinuxThor automatically creates a template at `/storage/emulated/0/ROMs/linuxthor_custom.json` (editable directly on the device) so you can add future emulators or platforms at any time:

```json
{
  "customPlatforms": [
    {
      "id": "vita",
      "shortName": "VITA",
      "displayName": "PlayStation Vita",
      "folderAliases": ["vita", "psvita"],
      "extensions": ["vpk", "zip"],
      "libretroSystem": "Sony - PlayStation Vita"
    }
  ],
  "customEmulators": [
    {
      "id": "custom_ps3",
      "name": "RPCS3 Android",
      "platformId": "ps3",
      "packageName": "net.rpcs3.android",
      "activityClass": "net.rpcs3.android.MainActivity",
      "intentAction": "android.intent.action.VIEW",
      "romExtraKey": "bootPath"
    }
  ]
}
```

After editing, tap **Reload JSON** in `Settings → Emulators`.

## Installation

1. Download the latest `LinuxThor-v1.0.0-release.apk` from [Releases](https://github.com/melane1978/LinuxThor/releases).
2. Install it directly on your device or via ADB:
   ```bash
   adb install -r LinuxThor-v1.0.0-release.apk
   ```
3. Grant **All Files Access** when prompted so LinuxThor can scan your ROM folders (e.g. `/storage/emulated/0/ROMs` or SD card).
4. *(Optional)* Set LinuxThor as your **Default Home App** in `Settings → Library & System → Default Home App`.

## Building from Source

### Requirements
- **JDK 17**
- **Android SDK** (compileSdk 36, minSdk 30, targetSdk 35)

### Build & Test
```bash
./gradlew assembleRelease testDebugUnitTest
```

The release APK is generated at `app/build/outputs/apk/release/app-release.apk`.

### Optional Release Signing
To sign release builds with your own key, create a `keystore.properties` file in the project root (ignored by git):

```properties
storeFile=/path/to/your-release.jks
storePassword=your-store-password
keyAlias=your-alias
keyPassword=your-key-password
```

If `keystore.properties` is omitted, Gradle safely falls back to the local debug signing key so anyone can build and test locally.

## Tech Stack

- **Kotlin** & **Jetpack Compose (Material 3)**
- **Android `Presentation` API** for native dual-display rendering
- **`kotlinx.serialization`** for settings and custom emulator configs
- **R8** code & resource shrinking for release builds
