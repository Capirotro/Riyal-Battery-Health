# Riyal Battery Health

**By KyotoByte**

A 100% free, ad-free, open-source Android battery health monitor powered by a **native Rust core** (`libriyal_core.so`), featuring **Liquid Glass** & **Minimalist** UI modes, dual-cell (2S) SuperVOOC/PD wattage detection, and an **inbuilt GitHub Releases updater**.

> Latest Release: **v1.0** — [Download APK from Releases](https://github.com/Capirotro/Riyal-Battery-Health/releases)

---

## Features (All Unlocked Free)

### Health & Accuracy
- **Real Battery Health (multi-method):** Combines Manual calibration, `dumpsys battery` full capacity / OEM ASOC, Full Discharge Capacity Test, true **at-100% Charge Counter** readings (counts trickle charge added after 100% and ignores tiny re-plugs at 99–100%), Charge Sessions, and Live Counter with an explicit **Confidence** level (`High` / `Medium` / `Approximate` / `Collecting`).
- **Dual-Cell (2S) Auto-Detection:** Corrects halved wattage and halved `charge_counter` readings on dual-cell fast-charge devices (OnePlus, OPPO, realme, iQOO, vivo).
- **Real vs. Settings Comparison:** Side-by-side comparison against the % shown in your phone's Settings.
- **Battery Care Score (0–100):** Tracks daily time plugged in at 100%, warm/high-temp exposure (≥38 °C), and deep discharges (≤15%).
- **OS & App Cycle Counting:** Shows both OS-reported cycles and partial-charge app-counted cycles.
- **Share Health Card (PNG):** Generates a high-resolution `1080×1350` summary card locally via `Canvas` + `FileProvider`.

### Charging & Tests
- **Live Power Flow & Graphs:** Native Rust EMA-filtered Watts, Current, Temperature, and Cell Voltage sparklines.
- **15s Charger Speed Test:** Samples unsmoothed `rawPowerWatts` every 500 ms (30 readings) with quick `Auto / 1S / 2S` switching and honest CV-taper (>80%), thermal-limit (≥38 °C), and screen-on cap notes.
- **Full Discharge Capacity Test:** Guided test (start ≥70%, unplug down to ~15%), persisted across restarts, feeds directly into Overall Health.
- **Battery Life Test (Fixed Brightness):** Locks brightness at 25% / 50% / 75% / 100% (with **Modify System Settings**) and restores your previous setting automatically when stopped.
- **Charge History:** Tracks start/end %, peak/avg watts, gained mAh, peak temp, and top apps, with single-session delete.

### Usage & Network
- **Screen-On / Screen-Off Breakdown:** Separate duration, `%` drained, and `%/hr` rate for both Screen-On and Screen-Off.
- **Wi-Fi & Mobile Data (On / Off):** Tracks **`On • Wi-Fi`**, **`On • Mobile`**, **`Off • Wi-Fi`**, and **`Off • Mobile`** times.
- **Data Used (MB / GB):** Exact 24h Wi-Fi & Mobile totals via `NetworkStatsManager` (with Usage Access) plus reboot-safe `TrafficStats` deltas since last unplug.
- **Deep Sleep & Avg SOT / 100%:** Tracks true deep sleep via `SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()`.
- **Overnight & Idle Drain:** Detects overnight unplug sessions including for late sleepers (≥180 min unplugged or ≥120 min screen-off).
- **6 Home-Screen Widgets:** Battery Health, Temperature, Power (W), Voltage, Status Strip, and Active Apps (Glass / Solid toggle).

### Advanced & UI
- **Shizuku + Wireless ADB Pairing:** Checks whether **Developer Options** is ON before posting the Wireless Debugging pairing notification.
- **Liquid Glass & Minimalist UI:** Toggle between dual-tone frosted **Liquid Glass** and clean flat **Minimalist** UI, with `Dark`, `AMOLED`, `Light`, and `System` themes.
- **Inbuilt App Updater:** Manually checks GitHub Releases (`Capirotro/Riyal-Battery-Health`), downloads the release APK with progress, and opens Android's package installer.
- **Offline Crash Log Viewer:** Local-only crash stack trace capture inside **Battery Info** (only shown if a crash occurs).

---

## Privacy

- **Zero ads, zero tracking, zero analytics, zero accounts, zero billing.**
- All battery data stays locally on your device.
- `INTERNET` permission is used **only** when you manually tap **Check for Updates** (GitHub Releases API).

---

## Building From Source

### Requirements
- JDK 21, Gradle 8.8+, Android SDK (API 35)
- Rust (`rustc` + Android targets: `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`, `i686-linux-android`)
- Android NDK `28.2.13676358`

### 1. Test & Build Native Rust Core
```bash
cargo test --manifest-path riyal-core/Cargo.toml

NDK_BIN="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
for pair in \
  "aarch64-linux-android:aarch64-linux-android26-clang:arm64-v8a" \
  "armv7-linux-androideabi:armv7a-linux-androideabi26-clang:armeabi-v7a" \
  "x86_64-linux-android:x86_64-linux-android26-clang:x86_64" \
  "i686-linux-android:i686-linux-android26-clang:x86"; do
  IFS=: read -r TARGET CLANG ABI <<< "$pair"
  cargo build --release --manifest-path riyal-core/Cargo.toml --target "$TARGET"
  "$NDK_BIN/$CLANG" -shared -O3 -fPIC -Wl,-z,max-page-size=16384 \
    riyal-core/jni_bridge.c \
    "riyal-core/target/$TARGET/release/libriyal_core.a" \
    -o "app/src/main/jniLibs/$ABI/libriyal_core.so" \
    -llog -lm
  "$NDK_BIN/llvm-strip" --strip-unneeded "app/src/main/jniLibs/$ABI/libriyal_core.so"
done
```

### 2. Build Release APKs (Universal + ABI Splits)
```bash
gradle assembleRelease --no-daemon
```
Outputs in `app/build/outputs/apk/release/`:
- `app-universal-release.apk` (all 4 ABIs)
- `app-arm64-v8a-release.apk`
- `app-armeabi-v7a-release.apk`
- `app-x86_64-release.apk`
- `app-x86-release.apk`

---

## Credits

- Created & maintained by **KyotoByte**
- Source: https://github.com/Capirotro/Riyal-Battery-Health
