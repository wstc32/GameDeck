use std::collections::HashSet;

#[derive(Clone)]
pub struct AppEntry {
    pub package_name: String,
    pub label: String,
    pub is_game: bool,
    pub is_system: bool,
}

#[derive(Clone)]
pub struct CustomEmuPlatform {
    pub id: String,
    pub name: String,
    pub rom_dir: String,
    pub extensions: Vec<String>,
    pub emulator_pkg: String,
    pub emulator_name: String,
}

#[derive(Clone)]
pub struct EmuGame {
    pub id: String,
    pub title: String,
    pub rom_path: String,
    pub cover_path: String,
    pub platform_id: String,
    pub platform_name: String,
}

#[derive(Clone, Copy, PartialEq, Eq)]
#[repr(i32)]
pub enum NavTab {
    Home = 0,
    Apps = 1,
    Emulators = 2,
    Settings = 3,
}

impl NavTab {
    pub fn from_i32(v: i32) -> Self {
        match v {
            0 => NavTab::Home,
            1 => NavTab::Apps,
            2 => NavTab::Emulators,
            3 => NavTab::Settings,
            _ => NavTab::Home,
        }
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
#[repr(i32)]
pub enum AppFilter {
    All = 0,
    Games = 1,
    Apps = 2,
    Favorites = 3,
}

impl AppFilter {
    pub fn from_i32(v: i32) -> Self {
        match v {
            0 => AppFilter::All,
            1 => AppFilter::Games,
            2 => AppFilter::Apps,
            3 => AppFilter::Favorites,
            _ => AppFilter::All,
        }
    }
}

#[derive(Clone)]
pub struct PersistentConfig {
    pub pinned_packages: Vec<String>,
    pub recent_packages: Vec<String>,
    pub favorite_ids: HashSet<String>,
    pub custom_platforms: Vec<CustomEmuPlatform>,
    pub theme_index: usize,
    pub show_system_apps: bool,
    pub hide_hints: bool,
    pub wallpaper_mode: usize,   // 0=纯色, 1=图片, 2=动态流光, 3=视频, 4=WE
    pub swap_ab: bool,           // Switch/Xbox A-B 确认返回键互换
    pub deadzone_pct: usize,     // 摇杆防漂移死区百分比 (25/40/55/70)
    pub orientation_mode: usize, // 0=自动横屏, 1=左横屏, 2=右横屏
    pub show_hw_stats: bool,     // 状态栏显示温度与剩余RAM
    pub kiosk_lock: bool,        // 纯游戏机锁/儿童模式
    pub oled_burnin: bool,       // OLED 防烧屏微移时钟
    pub sidebar_left: bool,      // 快捷侧边栏方向: false=右侧滑出(默认), true=左侧滑出
    pub lang_index: i32,         // 语言索引: -1=跟随系统, 0..15=16国语言
    pub onboarded: bool,         // 是否已完成首次启动欢迎引导
    pub force_pixel_font: bool,  // 强制软解像素点阵字库渲染
}

impl Default for PersistentConfig {
    fn default() -> Self {
        Self {
            pinned_packages: Vec::new(),
            recent_packages: Vec::new(),
            favorite_ids: HashSet::new(),
            custom_platforms: Vec::new(),
            theme_index: 0,
            show_system_apps: false,
            hide_hints: false,
            wallpaper_mode: 2,
            swap_ab: false,
            deadzone_pct: 55,
            orientation_mode: 0,
            show_hw_stats: true,
            kiosk_lock: false,
            oled_burnin: false,
            sidebar_left: false,
            lang_index: -1,
            onboarded: false,
            force_pixel_font: false,
        }
    }
}

#[derive(Clone)]
pub struct UiItem {
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub package_name: String,
    pub badge: String,
    pub is_pinned: bool,
    pub is_favorite: bool,
    pub item_type: &'static str,
}

pub struct ActionCommand {
    pub kind: &'static str,
    pub p1: String,
    pub p2: String,
    pub msg: String,
}

impl ActionCommand {
    pub fn none() -> Self {
        Self { kind: "NONE", p1: String::new(), p2: String::new(), msg: String::new() }
    }
    pub fn toast(m: String) -> Self {
        Self { kind: "TOAST", p1: String::new(), p2: String::new(), msg: m }
    }
    pub fn encode(&self) -> String {
        let mut s = String::with_capacity(self.kind.len() + self.p1.len() + self.p2.len() + self.msg.len() + 4);
        s.push_str(self.kind);
        s.push('\x1f');
        s.push_str(&self.p1);
        s.push('\x1f');
        s.push_str(&self.p2);
        s.push('\x1f');
        s.push_str(&self.msg);
        s
    }
}
