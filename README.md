<div align="center">

# GameDeck 游戏桌面

**280 KB 超迷你 · 0 联网权限 · 零依赖裸金属 Rust 安卓游戏桌面 (Android 4.1 ~ 15)**

让任何淘汰老手机、旧平板、低配国产掌机、电视盒子与 Android-x86 设备秒变 60 帧丝滑主机级游戏桌面。

[![Universal APK](https://img.shields.io/badge/通用全架构%20APK-865%20KB-38bdf8?style=for-the-badge)](https://github.com/wstc32/GameDeck/releases/latest)
[![Single ABI](https://img.shields.io/badge/单架构极简版-280%20KB-34d399?style=for-the-badge)](https://github.com/wstc32/GameDeck/releases/latest)
[![Android](https://img.shields.io/badge/Android-4.1%20~%2015-a78bfa?style=for-the-badge)](#全架构通用支持)
[![Offline](https://img.shields.io/badge/联网权限-ZERO%20纯单机-fb7185?style=for-the-badge)](#为什么选择-gamedeck实测对比)
[![License](https://img.shields.io/badge/License-MIT-cbd5e1?style=for-the-badge)](LICENSE)

[**网页直接试玩 (Rust WASM)**](https://wstc32.github.io/GameDeck/) · [**下载最新版 APK**](https://github.com/wstc32/GameDeck/releases/latest) · [**English README**](README_EN.md)

</div>

---

## 真机实拍截图 (1920×1200 平板实测)

| 首页桌面 Home | 120Hz 瀑布流应用抽屉 |
| :---: | :---: |
| ![Home](docs/screenshots/home.webp) | ![Drawer](docs/screenshots/drawer.webp) |
| **掌机快捷侧边栏 (左/右惯手)** | **首次默认桌面防误跳引导** |
| ![Sidebar](docs/screenshots/sidebar.webp) | ![Onboarding](docs/screenshots/onboarding.webp) |

---

## 为什么选择 GameDeck？（实测对比）

市面上常见的安卓游戏前端动辄 80–150 MB、强联网弹广告，在低配掌机或旧平板上极易卡顿掉帧。**GameDeck** 采用**零第三方依赖 Rust 内核**与**3 级实时帧率自适应渲染引擎**，实测在紫光展锐 T606（单核 Mali-G57 MC1）1920×1200 平板上仅需 `8ms` GPU 耗时、稳跑 60 FPS：

| 核心指标 | **GameDeck** | 传统商业游戏桌面 |
| --- | --- | --- |
| **单架构极简包体积** | **280 KB – 297 KB** | 60 MB – 150 MB |
| **全 4 架构通用包体积** | **865 KB** | > 120 MB / 需手动区分 |
| **联网权限与广告** | **0 (系统级无 INTERNET 权限)** | 广告、遥测、强制登录 |
| **最低兼容系统** | **Android 4.1 (API 16)** | Android 8.0 – 10.0+ |
| **旗舰真机冷启动** | **158 ms** | 800 ms – 2500 ms |
| **1920×1200 单核弱 GPU 帧耗时** | **8 ms (60 FPS，0 SW Path Mask)** | 30 ms – 110 ms |
| **总 GPU 显存占用** | **3.41 MB** | 40 MB – 180 MB |

---

## 核心特性 Highlights

- **系统级彻底离线**：安装包不申请 `INTERNET` 权限，零广告、零遥测、零登录、零后台常驻服务。
- **3 级实时帧率自适应渲染闭环**：旗舰 GPU 走根根分明光纤级 AGSL / Rust GLESv2 着色器；中低配单核 GPU 自动切换 `0 B` CPU Path 光栅化双层 `1280×280` 无缝光纤纹理（`8ms` 稳 60 FPS）；超古董 512MB 内存老机自动冻结静态底图保命。
- **游戏优先内存让路**：启动游戏瞬间停帧释放显存与图标缓存，把 100% 性能留给游戏。
- **16 国语言 + 16×16 像素软解字库**：自动检测系统原生字库，精简系统缺字时自动切换内置 `10.3 KB` 像素点阵字库渲染，彻底告别乱码方框；设置页带全球通用地球仪 + `A/文` 防迷路标识。
- **全图标统一圆角矩形 + 大屏防糊引擎**：强制提取 `XXXHDPI` 高清图标，低清 `48px` 老游戏图标自动取色柔和衬底居中防硬拉马赛克，所有方形/圆形/异形图标统一裁切为精致圆角矩形。
- **零门槛 4 步图形化首次引导**：首屏引导设为默认桌面（带防心急跳过二次确认）、可滚动 16 国语言列表、动态手势教学与实时主题预览。
- **全外设与极限屏幕兼容**：支持手柄（含 `AXIS_HAT` 轴与 `L1+R1` 解除游戏机锁）、键盘/遥控器、鼠标滚轮；屏幕从 `240×240` 圆形手表到 `4K/8K` 巨幕连续等比缩放。

---

## 全架构通用支持

前往 **[Releases](https://github.com/wstc32/GameDeck/releases/latest)** 直接下载（同时提供 `SHA256SUMS.txt` 与源码压缩包）：

| 安装包 | 体积 | 适用设备 |
| --- | --- | --- |
| **`GameDeck-universal.apk`** | `865 KB` | **推荐小白直接装**：全 4 架构 + 冷门架构 Java 兜底 |
| `GameDeck-arm64-v8a.apk` | `297 KB` | 现代 64 位智能手机、平板、高性能掌机 |
| `GameDeck-armeabi-v7a.apk` | `281 KB` | 32 位老手机、入门国产芯片掌机、Android 4.1–9 |
| `GameDeck-x86_64.apk` | `305 KB` | 64 位 Android-x86、PC 模拟器、桌面容器 |
| `GameDeck-x86.apk` | `325 KB` | 32 位 Intel 老平板 |

---

## 从源码编译 Build from Source

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android wasm32-unknown-unknown
.\build.ps1
```

---

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=wstc32/GameDeck&type=Date)](https://star-history.com/#wstc32/GameDeck&Date)

## License

MIT License — see [LICENSE](LICENSE).
