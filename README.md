# GameDeck 游戏桌面 (Android Offline Game Desktop)

> **让每一台手机、平板与掌机，都拥有极速、纯净、零广告的主机级游戏桌面。**  
> **Turn any Android phone, tablet, or handheld into a fast, pure offline console-grade game desktop.**

![Universal APK](https://img.shields.io/badge/APK-857%20KB%20Universal-38bdf8?style=flat-square)
![Android](https://img.shields.io/badge/Android-4.1%20~%2015%20(API%2016+)-34d399?style=flat-square)
![Network](https://img.shields.io/badge/Internet%20Permission-ZERO%20(100%25%20Offline)-fb7185?style=flat-square)
![ABI](https://img.shields.io/badge/ABI-arm64%20%7C%20armv7%20%7C%20x86__64%20%7C%20x86%20%7C%20Fallback-f59e0b?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-cbd5e1?style=flat-square)

Website: **https://wstc32.github.io/GameDeck/**

---

## 真机实拍截图 Screenshots (Tablet 1920×1200)

| 首页桌面 Home | 全部应用抽屉 App Drawer |
| :---: | :---: |
| ![Home](docs/screenshots/home.webp) | ![Drawer](docs/screenshots/drawer.webp) |
| **快捷侧边栏 Quick Sidebar** | **首次默认桌面引导 Onboarding** |
| ![Sidebar](docs/screenshots/sidebar.webp) | ![Onboarding](docs/screenshots/onboarding.webp) |

---

## 核心特性 Highlights

- **彻底离线零联网**：安装包不申请 `INTERNET` 权限，零广告、零遥测、零登录。
- **极简裸金属 Rust 内核**：零第三方 Rust 依赖，全 4 架构通用包不到 **900 KB**，启动游戏自动停帧并释放缓存与内存。
- **纯图形化 3 步首次引导**：直观动画演示手势与按键，零门槛 30 秒上手。
- **16 国语言 + 16×16 像素软解字库**：自动检测系统原生字库，精简系统缺字时自动切换内置像素点阵渲染，彻底告别乱码方框。
- **全界面手柄 & 触屏双操控**：120Hz 瀑布流应用抽屉、下拉/组合键 (`R1+↓`) 左/右惯手快捷侧边栏（绝不遮挡游戏）、可视化双摇杆与扳机调试仪、防漂移死区调节、A/B 键位互换。
- **开放本地库与串流优先**：自动优先展示本机串流应用，开放绑定自定义模拟器、外置 TF 卡目录与本地离线封面。

---

## 全架构通用支持（一份 APK 通吃）

| ABI / 架构 | 适用设备 | 运行引擎 |
| --- | --- | --- |
| `arm64-v8a` | 现代智能手机、主流平板、高性能便携游戏机 | Native Rust `.so` + GPU Shaders |
| `armeabi-v7a` | 32 位老手机、入门级国产芯片掌机、Android 4.1–9 旧设备 | Native Rust `.so` + OpenGL ES 2.0 |
| `x86_64` | 64 位 x86 安卓设备与桌面运行环境 | Native Rust `.so` |
| `x86` | 32 位 x86 老平板与轻量运行环境 | Native Rust `.so` |
| `Fallback` | 其他小众架构或精简定制系统 | 内置纯 Java 自动兜底，零闪退 |

---

## 下载与编译 Quick Start

直接前往 **[Releases](https://github.com/wstc32/GameDeck/releases/latest)** 下载通用版 `GameDeck-universal.apk`（无需区分架构，免 Root 安装即用）。

从源码构建：
```powershell
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android
.\build.ps1
```

---

## License

MIT License — see [LICENSE](LICENSE).
