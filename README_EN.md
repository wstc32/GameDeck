<div align="center">

# GameDeck

**Ultra-lightweight (280 KB), 100% Offline, Bare-Metal Rust Game Desktop for Android 4.1 – 15**

Turn any phone, tablet, budget handheld, TV box, or Android-x86 device into a fast, distraction-free console-style game launcher.

[![Universal APK](https://img.shields.io/badge/Universal%20APK-865%20KB-38bdf8?style=for-the-badge)](https://github.com/wstc32/GameDeck/releases/latest)
[![Single ABI](https://img.shields.io/badge/Per--ABI%20APK-280%20KB-34d399?style=for-the-badge)](https://github.com/wstc32/GameDeck/releases/latest)
[![Android](https://img.shields.io/badge/Android-4.1%20~%2015-a78bfa?style=for-the-badge)](#universal-architecture-support)
[![Offline](https://img.shields.io/badge/Internet%20Permission-ZERO-fb7185?style=for-the-badge)](#why-gamedeck)
[![License](https://img.shields.io/badge/License-MIT-cbd5e1?style=for-the-badge)](LICENSE)

[**Live Rust WASM Interactive Demo**](https://wstc32.github.io/GameDeck/) · [**Download Latest Release**](https://github.com/wstc32/GameDeck/releases/latest) · [**简体中文**](README.md)

</div>

---

## Real Device Screenshots (1920×1200 Tablet)

| Home Desktop | 120Hz Waterfall App Drawer |
| :---: | :---: |
| ![Home](docs/screenshots/home.webp) | ![Drawer](docs/screenshots/drawer.webp) |
| **Quick Sidebar (Left / Right Handed)** | **Visual First-Launch Onboarding** |
| ![Sidebar](docs/screenshots/sidebar.webp) | ![Onboarding](docs/screenshots/onboarding.webp) |

---

## Why GameDeck? (Verified Benchmarks)

Most Android game frontends weigh 60–150 MB, demand network/account permissions, and lag on budget chips. **GameDeck** is written with a **zero-dependency Rust core** (`0` crates in `Cargo.toml`) and a 3-tier auto-FPS rendering engine.

| Metric | **GameDeck** | Typical Game Launchers |
| --- | --- | --- |
| **Single-ABI APK Size** | **280 KB – 297 KB** | 60 MB – 150 MB |
| **Universal 4-ABI APK** | **865 KB** | > 120 MB / split only |
| **Internet Permission & Ads** | **0 (OS-enforced offline)** | Ads, telemetry, login |
| **Min Android Version** | **Android 4.1 (API 16)** | Android 8.0 – 10.0+ |
| **Cold Start (Flagship)** | **158 ms** | 800 ms – 2500 ms |
| **GPU Frame Time (Mali-G57 MC1, 1920×1200)** | **8 ms (60 FPS)** | 30 ms – 110 ms |
| **Total GPU Memory** | **3.41 MB** | 40 MB – 180 MB |

---

## Core Features

- **100% Offline by Design**: Zero `INTERNET` permission in `AndroidManifest.xml`. Zero ads, zero tracking, zero background services.
- **3-Tier Auto-FPS Engine**: Flagship GPUs run razor-sharp optical-fiber AGSL / Rust GLESv2 shaders; entry-level GPUs automatically switch to `0 B` SW-Path-Mask pre-rendered silk layers (`8 ms` GPU at 1920×1200); ultra-legacy 512MB RAM devices auto-freeze to `< 2 ms` static cache.
- **Game-First Memory Purge**: Halts shaders and evicts caches the instant a game launches so 100% of RAM goes to your game.
- **16 Languages + 16×16 Pixel Software Font Fallback**: Automatically renders with the built-in 10.3 KB pixel font (`assets/pixfont.bin`) whenever a stripped ROM lacks native system glyphs—zero tofu boxes.
- **Visual Zero-Literacy Onboarding**: 4-step graphical guide starting with default Home setup (with skip-confirmation safeguard), scrollable 16-language selector, animated gesture guide, and live theme/wallpaper preview.
- **Uniform Rounded-Rectangle Icon Engine**: Extracts `DENSITY_XXXHIGH` assets on tablets/TVs, prevents upscaling blur on legacy 48px icons, and normalizes square, circular, and irregular icons cleanly.
- **Full Controller, Keyboard & Mouse Support**: D-Pad, analog sticks, `AXIS_HAT_X/Y`, mouse wheel (`AXIS_VSCROLL`), visual dual-stick & trigger debugger, drift deadzone tuner, A/B confirm-key swap, and `R1/R2 + Down` quick sidebar (never overlays games).
- **Extreme Display Continuum**: Adapts smoothly from 240×240 round smartwatches (`isScreenRound()`) to 4K/8K ultra-wide displays.

---

## Universal Architecture Support

Download from **[GitHub Releases](https://github.com/wstc32/GameDeck/releases/latest)** (includes `SHA256SUMS.txt` and source archives):

| Package | Size | Target Devices |
| --- | --- | --- |
| **`GameDeck-universal.apk`** | `865 KB` | **Recommended**: All 4 ABIs + pure-Java fallback |
| `GameDeck-arm64-v8a.apk` | `297 KB` | Modern 64-bit phones, tablets & handhelds |
| `GameDeck-armeabi-v7a.apk` | `281 KB` | 32-bit legacy phones, budget handhelds, Android 4.1–9 |
| `GameDeck-x86_64.apk` | `305 KB` | 64-bit Android-x86, Chromebook, PC containers |
| `GameDeck-x86.apk` | `325 KB` | 32-bit Intel legacy tablets |
| Built-in Java Fallback | Included | MIPS / RISC-V / stripped custom ROMs (zero crashes) |

---

## Build from Source

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android wasm32-unknown-unknown
```

```powershell
# Build Universal 4-ABI Android 4.1+ APK
.\build.ps1
```

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=wstc32/GameDeck&type=Date)](https://star-history.com/#wstc32/GameDeck&Date)

## License

MIT License — see [LICENSE](LICENSE).
