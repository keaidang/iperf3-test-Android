# Pure iPerf3

[简体中文](README.md) | **English**

[![Release](https://img.shields.io/github/v/release/keaidang/iperf3-test-Android?label=Release)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![APK Size](https://img.shields.io/badge/APK-~1.37%20MB-brightgreen.svg)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![License](https://img.shields.io/badge/License-Apache--2.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84.svg?logo=android&logoColor=white)](https://github.com/keaidang/iperf3-test-Android/releases/latest)
[![iPerf3](https://img.shields.io/badge/iPerf3-3.21-orange.svg)](https://github.com/esnet/iperf)

**Pure iPerf3** is an **ultra-tiny, effortless, clean, open-source** Android network bandwidth testing tool powered by [`esnet/iperf`](https://github.com/esnet/iperf) (v3.21), built directly from source with the Android NDK.

- **Ultra-Tiny (~1.37 MB Universal APK)**: Ships native `esnet/iperf` v3.21 binaries for all 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) alongside a modern Jetpack Compose Material 3 UI. R8 code and resource shrinking cuts the APK size by **~87%** (from ~11.15 MB down to **~1.37 MB**)—fast to download, negligible storage footprint, zero bloat.
- **Effortless One-Screen Workflow**: Skip arcane command-line flags—enter an IP/port, toggle Client or Server, and tap to test. Works seamlessly on touchscreens and Android TV remotes (with high-contrast D-pad focus borders), plus a one-tap English/Chinese toggle.
- **Full-Featured, Pure Open Source**: Supports **Client and Server modes**, **Upload / Download testing**, **TCP / UDP with custom UDP bandwidth limits**, **1–64 parallel threads**, **1–120s duration control**, **real-time speed charts**, and **local test history with per-second intervals**. Zero ads, zero tracking, no background daemons, and F-Droid Reproducible Builds ready.

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/client-tcp.jpg" width="200" alt="Client TCP Mode" /><br /><sub><b>Client · TCP</b></sub></td>
    <td align="center"><img src="docs/screenshots/client-udp.jpg" width="200" alt="Client UDP Bandwidth Limit" /><br /><sub><b>Client · UDP Limit</b></sub></td>
    <td align="center"><img src="docs/screenshots/server-config.jpg" width="200" alt="Server Listen Mode" /><br /><sub><b>Server · Listen</b></sub></td>
    <td align="center"><img src="docs/screenshots/live-monitor.jpg" width="200" alt="Live Bandwidth Monitor" /><br /><sub><b>Live Monitor</b></sub></td>
  </tr>
</table>

---

## Features

- **Ultra-Light & Android TV Ready**: Universal 4-ABI APK is only **~1.37 MB** with R8 shrinking enabled; every button, tab, chip, text field, slider, and history card features high-contrast focus borders for easy D-pad remote navigation.
- **Client Mode**: Connect to any remote `iperf3` server with configurable host/IP, port (default `5201`), and direction (Upload / Download).
- **Server Mode**: Turn your Android phone or TV into an `iperf3` listener accepting TCP / UDP tests from other devices on a custom port.
- **TCP / UDP & Custom UDP Limit**: Switch freely between TCP and UDP; override iPerf3's default 1 Mbps UDP cap (`0` for unlimited, or values like `10M`, `100M`, `1G`).
- **Parallel Threads**: Scale from `1` to `64` concurrent streams for gigabit and multi-gigabit LAN benchmarking.
- **Adjustable Duration**: Fine-tune test duration from `1s` to `120s` in `1s` steps (default `10s`).
- **Real-time Chart & Dashboard**: Live current, average, minimum, and peak throughput (Mbps), dynamic Canvas chart, and per-second interval table.
- **Local History & Interval Details**: Persisted locally via Room; tap any record to inspect average/peak/min speeds and scrollable per-second intervals.
- **Clear Error Diagnostics**: Distinguishes immediate handshake drops (e.g., unopened server behind proxy/port forwarding) from mid-test disconnects, plus clear hints for refused connections, timeouts, DNS errors, busy servers, non-iPerf3 ports, and empty host input.
- **Bilingual UI**: Follows system locale automatically, with a quick **简体中文 / English** switcher in the top bar.
- **Clean & F-Droid Friendly**: Zero ads, zero tracking, no unused Google/Firebase dependencies, and source-built native `iperf3`.

---

## Download

Get the latest `app-release.apk` from [GitHub Releases](https://github.com/keaidang/iperf3-test-Android/releases/latest).

- **APK Size**: **~1.37 MB** universal APK (all 4 ABIs, R8 enabled)
- **Minimum OS**: Android 7.0 (API 24)
- **ABIs**: `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`
- **Verification**: F-Droid Reproducible Builds supported

---

## Quick Start

### Client Mode (Phone/TV → PC, NAS, or Router)

1. Start an `iperf3` server on the target device:
   ```bash
   iperf3 -s -p 5201
   ```
2. Open Pure iPerf3, stay on the **Client** tab, and enter the server IP/hostname and port.
3. Choose Upload/Download, TCP/UDP (with optional UDP limit), thread count, and duration, then tap **Start Test**.

### Server Mode (PC/Other Device → Phone/TV)

1. Open Pure iPerf3, switch to the **Server** tab, set the listen port (default `5201`), and tap **Start Listener**.
2. Run the test from another device:
   ```bash
   iperf3 -c <device-ip> -p 5201
   ```

---

## Architecture

| Layer | Implementation |
| --- | --- |
| UI Framework | Jetpack Compose + Material 3 (high-contrast TV focus highlights) |
| Architecture | MVVM + Kotlin Coroutines / StateFlow |
| Storage | Room (SQLite) v4 |
| Core Engine | Upstream [`esnet/iperf`](https://github.com/esnet/iperf) v3.21 git submodule, compiled via Android NDK 27 + CMake into `libiperf3.so` (16 KB page-size aligned) |
| Size & Build | R8 code & resource shrinking (~1.37 MB universal APK) + deterministic CMake/Gradle reproducible builds |
| Compatibility | `android:extractNativeLibs="true"` + explicit private `TMPDIR` / `TEMP` / `TMP` injection for full Android 7–16 compatibility (including Android ≤ 12) |

---

## Build from Source

### Prerequisites

- **JDK 17 / 21**
- **Android SDK** (API 36)
- **Android NDK** `27.3.13750724` and **CMake** `3.22.1`
- `sdk.dir` configured in `local.properties`

### Clone (with submodule)

```bash
git clone --recursive https://github.com/keaidang/iperf3-test-Android.git
cd iperf3-test-Android
```

### Build Debug APK

```powershell
# Windows (PowerShell / CMD)
.\gradlew.bat assembleDebug
```

```bash
# Linux / macOS
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Signed Release APK

Create `keystore.properties` in the project root (or provide `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` via environment variables):

```properties
storeFile=path/to/your-release.jks
storePassword=your-store-password
keyAlias=your-key-alias
keyPassword=your-key-password
```

Then run:

```powershell
# Windows (PowerShell / CMD)
.\gradlew.bat assembleRelease
```

```bash
# Linux / macOS
./gradlew assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk`

---

## License

- **Pure iPerf3 (Android app & wrapper)**: [Apache License 2.0](LICENSE)
- **iPerf3 core engine**: **3-Clause BSD License**, copyright [ESnet / esnet/iperf](https://github.com/esnet/iperf) contributors.
