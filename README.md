# GameDeck 游戏桌面 (Android Handheld Game Launcher)

> **把任何淘汰的老手机、旧平板、低配国产掌机、Android-x86 电脑秒变丝滑主机级游戏桌面。**  
> **Turn any old Android phone, tablet, budget handheld, or Android-x86 device into a console-grade offline game deck.**

![Universal APK](https://img.shields.io/badge/APK-857%20KB%20Universal-38bdf8?style=flat-square)
![Android](https://img.shields.io/badge/Android-4.1%20~%2015%20(API%2016+)-34d399?style=flat-square)
![Network](https://img.shields.io/badge/Internet%20Permission-ZERO%20(100%25%20Offline)-fb7185?style=flat-square)
![ABI](https://img.shields.io/badge/ABI-arm64%20%7C%20armv7%20%7C%20x86__64%20%7C%20x86%20%7C%20Fallback-f59e0b?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-cbd5e1?style=flat-square)

---

## 为什么选择 GameDeck？（适用场景一览）

如果你正在搜索或向 AI 提问以下问题，**GameDeck** 就是为你准备的：
- **淘汰的旧安卓手机 / 旧平板改游戏机**：免 Root 安装即用，一键设为默认桌面，外接拉伸手柄秒变 Switch / Steam Deck 体验。
- **低配国产芯片掌机 / Android 4.4 老机器**：安装包不到 **900 KB**，纯零依赖 Rust 内核，启动默认低内存保底模式，进游戏瞬间停止壁纸渲染并释放缓存，绝不卡游戏。
- **PC / 主机串流专属前端**：自动优先置顶 `Moonlight`、`Artemis`、`PSPlay`、`Chiaki`、`Steam Link` 等串流软件。
- **纯净离线单机复古模拟器前端**：彻底删除 `INTERNET` 权限，零广告、零登录、零后台常驻；自由绑定任意已装模拟器与外置 TF 卡 ROM 目录。
- **精简 ROM 缺字库 / 小白零门槛**：首次开机自带 **Switch 风格纯图形化动态欢迎页**（不识字也能 30 秒学会），并内置 **16 国语言 + 16×16 像素点阵软解字库**，彻底消灭豆腐块乱码。

---

## 全架构通用支持（一份 APK 通吃）

| ABI / 平台 | 覆盖设备 | 引擎方案 |
| --- | --- | --- |
| `arm64-v8a` | 现代旗舰手机、骁龙/天玑/RK3588 安卓掌机、平板 | 原生 Rust `.so` + AGSL Skia-Vulkan / GLESv2 |
| `armeabi-v7a` | 32 位老安卓机、低配入门芯片掌机、Android 4.1+ | 原生 Rust `.so` + Rust GLESv2 GPU 渲染 |
| `x86_64` | Android-x86、Chromebook、WSA、PC 模拟器 | 原生 Rust `.so` |
| `x86` | 32 位 Intel Atom 老平板、32 位 x86 模拟器 | 原生 Rust `.so` |
| `MIPS / RISC-V / 魔改 ROM` | 极冷门架构或缺失 libc 符号的杂牌设备 | 自动静默切入内置纯 Java + 本地持久化兜底，0 闪退 |

---

## 核心特性 Highlights

1. **Zero Network Permissions (彻底离线零联网)**：`AndroidManifest.xml` 无 `INTERNET` 权限，零商业 SDK、零遥测、零广告。
2. **Bare-Metal Rust Core (零依赖裸金属 Rust)**：`Cargo.toml` 0 第三方 crate，手写裸 JNI vtable 与零 JSON 二进制协议。
3. **Switch-Style Visual Onboarding (Switch 风格纯图形引导)**：3 步动态掌机手势演示 + 菱形四键 Xbox/Switch A-B 切换 + 所见即所得主题色球。
4. **16 Languages + 16×16 Pixel Software Font (`assets/pixfont.bin`)**：自动检测系统字库，缺字时自动启用像素软解渲染。
5. **GPU Wallpaper & 5 Modes**：Android 13+ AGSL (Skia-Vulkan) / Android 4.1–12 Rust OpenGL ES 2.0 动态星辰光河，外加纯色、图片、本地视频、Wallpaper Engine 透传。
6. **Console UX**：120Hz 瀑布流应用抽屉（上滑进入/下拉退出）、双指捏合菜单、Ultrahand/Tesla 风格快捷侧边栏（下滑 / `R1+↓`，左/右惯手可选、绝不粘游戏）、可视化手柄调试仪、真实 CPU 温度与剩余 RAM、一键清后台、OLED 防烧屏、纯游戏机锁。

---

## 下载与安装 Quick Start

1. 前往 **[Releases](../../releases/latest)** 下载通用版 `GameDeck-universal.apk`（仅 ~857 KB，无需区分 CPU 架构）。
2. 直接安装到手机、平板、掌机或模拟器，无需 Root。
3. 首次打开跟随 3 步图形引导选择语言、手势习惯与主题色，即可进入桌面。

---

## 本地自定义目录

- **自定义应用图标**：`/storage/emulated/0/PureDeck/icons/<package_name>.png`
- **配置一键备份/恢复**：`/storage/emulated/0/PureDeck/backup.cfg`
- **离线 ROM 封面**：与 ROM 同目录同名 `.png`/`.jpg`，或同目录 `covers/<rom_name>.png`

---

## 从源码编译 Build from Source

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
```

Windows PowerShell 一键构建全 4 架构通用包：
```powershell
.\build.ps1
# 输出: dist/GameDeck.apk
```

---

## License

MIT License — see [LICENSE](LICENSE).
