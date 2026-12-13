# LinuxThor

A lightweight, Linux-themed dual-screen Android gaming frontend and home launcher purpose-built for the **AYN Thor** (and compatible dual-screen Android handhelds).

## Features

- **Dual-Screen Architecture & App Multitasking**
  - **Top Display (6.0" 1080p):** Clean Linux Desktop with Tux wallpaper, live telemetry bar (battery, RAM, storage, clock), a centered **Top 5 pinned apps** mini-dock, and Carousel or Grid game browsing.
  - **Bottom Display (3.92" `SECONDARY_HOME` Command Deck):** 6 quick-access Pods (`Desktop`, `Consoles`, `Favs`, `Recent`, `Search`, `Settings`), console switcher, full Android app drawer, and live settings controls.
  - **Now Playing Companion:** While a game runs on the top display, the bottom display automatically switches to *Now Playing* with **OLED Sleep**, **Apps** (open Chrome, YouTube, Spotify, guides, etc. on the bottom screen mid-game), **Game Menu**, **Quick Save / Load**, and **Close Game**.
  - **Run Two Apps Side-by-Side:** Use the `Open on: [ Top ] [ Bottom ]` toggle on the Desktop pod to launch any installed Android app onto either display simultaneously.
  - **Native Dual-Screen Emulators:** Seamless support for dual-screen systems (**3DS / Azahar**, **NDS / melonDS**, **Wii U / Cemu**) plus an optional **Single-Screen Mode**.
- **Built-in Thor Engine (Zero-Setup Emulation)**
  - Powered by **LibretroDroid** with **8 bundled `arm64-v8a` Libretro cores** — play retro consoles out of the box with no external emulator setup required.
  - Automatic SRAM saves, one-tap **Quick Save / Quick Load**, unified AYN Thor gamepad mapping (with optional Nintendo/Xbox ABXY toggle), and a dedicated bottom-screen **Game Menu** button (no accidental `L3+R3` triggers).
  - Built-in online core update checker in `Settings → Emulators`.
- **Standalone Emulators & Future-Proof Extensibility**
  - **23 built-in platforms** with direct launchers for **Azahar**, **melonDS**, **Dolphin**, **PPSSPP**, **NetherSX2 / AetherSX2**, **DuckStation**, **Cemu**, and **RetroArch 64-bit**.
  - Case-accurate Android SAF URI resolution and automatic stale-session cleanup for **PS2 (NetherSX2 / AetherSX2)** and **PS1 (DuckStation)**.
  - Smart **Bind Core / App** picker in `Settings → Emulators` showing built-in Thor Engine cores and detected emulator apps (with a `Show all apps` toggle).
  - **Custom JSON config** (`/storage/emulated/0/Roms/linuxthor_custom.json`) for defining custom platforms, custom Android Intent extras, or additional cores with one-tap `Reload JSON`.
- **First-Run Setup, Smart Library & Boxart**
  - One-tap **Create Default Platform Folders** for brand-new devices.
  - **Smart ROM Deduplication** automatically collapses duplicate dumps (e.g. `.z64`/`.v64` or multiple regions) while keeping the highest-quality verified copy.
  - **Bulk Boxart Scraper + Bundled MAME Catalog:** One-tap **Download All Boxart** (or per-console sync) with a bundled **9,472-entry MAME shortname catalog**, hack-suffix & subtitle matching, `Named_Boxarts` / `Named_Titles` / `Named_Snaps` fallback, and local boxart folder detection.
  - **In-App Updater:** Check and install new GitHub Releases directly from `Settings → Library & System`.
- **Linux Aesthetics & Low Footprint**
  - 6 built-in Linux themes (**Linux OS // Thor**, **Bazzite**, **Terminal / Matrix**, **KDE / Fedora**, **Ubuntu**, **Tux Gold**), Solid OLED / Glass surfaces, silent-by-default UI with optional click sounds, haptics, and background music.
  - ~0% CPU when idle and bounded bitmap memory caching.

## Built-in Thor Engine Cores

| Platform | Bundled Core | Notes |
|---|---|---|
| **GBA** | `mGBA` | Auto-extracts `.zip`, SRAM & Quick Save/Load |
| **SNES** | `Snes9x` | Full gamepad + D-pad/analog fallback |
| **NES** | `FCEUmm` | Broad mapper & ROM hack compatibility |
| **GB / GBC** | `Gambatte` | Cycle-accurate Game Boy & Game Boy Color |
| **Mega Drive** | `Genesis Plus GX` | Genesis / Mega Drive support |
| **N64** | `Mupen64Plus-Next` | Independent analog stick & D-pad |
| **Arcade (MAME / FBNeo)** | `FinalBurn Neo` + `MAME 2003-Plus` | Reads `.zip` sets directly (`Select` = Coin, `Start` = 1P) |

## Supported Built-in Platforms

`NES`, `SNES`, `N64`, `GameCube`, `Wii`, `Wii U`, `Game Boy`, `Game Boy Color`, `Game Boy Advance`, `Nintendo DS`, `Nintendo 3DS`, `Nintendo Switch`, `Mega Drive / Genesis`, `Sega CD`, `Sega Saturn`, `Dreamcast`, `PS1`, `PS2`, `PS3`, `PSP`, `MAME / Arcade`, `PC Engine CD`, `3DO`, `DOS` — plus any custom platform defined in `linuxthor_custom.json`.

## Installation

1. Download the latest `app-release.apk` from [Releases](https://github.com/melane1978/LinuxThor/releases).
2. Install it directly on your device or via ADB:
   ```bash
   adb install -r app-release.apk
   ```
3. Grant **All Files Access** when prompted so LinuxThor can scan your ROM folders (e.g. `/storage/emulated/0/Roms` or microSD card).
4. *(New device?)* Tap **Create Default Platform Folders** in `Settings → Library & System` to scaffold your ROM folders in one tap.
5. *(Optional)* Set LinuxThor as your **Default Home App** in `Settings → Library & System → Default Home App`.

## Custom Emulators (`linuxthor_custom.json`)

LinuxThor automatically creates a template at `<your-roms-folder>/linuxthor_custom.json` (editable directly on the device) so you can add future emulators or platforms at any time:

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

## Building from Source

### Requirements
- **JDK 17**
- **Android SDK** (`compileSdk 36`, `minSdk 30`, `targetSdk 35`)

### Fetch Cores, Test & Build
The 8 bundled Libretro `.so` cores are gitignored and downloaded via script before building:

```bash
./scripts/update_libretro_cores.sh
./gradlew testDebugUnitTest assembleRelease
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
- **Android `SECONDARY_HOME` (`SecondaryActivity`)** for native dual-screen launcher & multitasking
- **LibretroDroid** for built-in zero-setup emulation
- **`kotlinx.serialization`** for settings and custom emulator configs
- **R8** code & resource shrinking for release builds
