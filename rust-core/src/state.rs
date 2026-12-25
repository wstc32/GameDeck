use crate::emu;
use crate::model::*;
use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};

pub const KEYCODE_DPAD_UP: i32 = 19;
pub const KEYCODE_DPAD_DOWN: i32 = 20;
pub const KEYCODE_DPAD_LEFT: i32 = 21;
pub const KEYCODE_DPAD_RIGHT: i32 = 22;
pub const KEYCODE_DPAD_CENTER: i32 = 23;
pub const KEYCODE_ENTER: i32 = 66;
pub const KEYCODE_BACK: i32 = 4;
pub const KEYCODE_BUTTON_A: i32 = 96;
pub const KEYCODE_BUTTON_B: i32 = 97;
pub const KEYCODE_BUTTON_X: i32 = 99;
pub const KEYCODE_BUTTON_Y: i32 = 100;
pub const KEYCODE_BUTTON_L1: i32 = 102;
pub const KEYCODE_BUTTON_R1: i32 = 103;
pub const KEYCODE_BUTTON_START: i32 = 108;

pub struct LauncherEngine {
    pub data_dir: PathBuf,
    pub config: PersistentConfig,
    pub apps: Vec<AppEntry>,
    pub emu_games: Vec<EmuGame>,
    pub active_tab: NavTab,
    pub app_filter: AppFilter,
    pub search_query: String,
    pub selected_platform: Option<String>,
    pub focus_index: usize,
    pub grid_columns: usize,
}

impl LauncherEngine {
    pub fn new(data_dir: String) -> Self {
        let dir = PathBuf::from(&data_dir);
        let config = Self::load_config_from(&Self::cfg_path(&dir));
        Self {
            data_dir: dir,
            config,
            apps: Vec::new(),
            emu_games: Vec::new(),
            active_tab: NavTab::Home,
            app_filter: AppFilter::All,
            search_query: String::new(),
            selected_platform: None,
            focus_index: 0,
            grid_columns: 4,
        }
    }

    fn cfg_path(dir: &PathBuf) -> PathBuf {
        dir.join("pure_deck.cfg")
    }

    fn load_config_from(path: &Path) -> PersistentConfig {
        let mut cfg = PersistentConfig::default();
        let Ok(txt) = fs::read_to_string(path) else { return cfg; };
        for line in txt.lines() {
            let Some((k, v)) = line.split_once('=') else { continue; };
            match k {
                "theme" => cfg.theme_index = v.parse().unwrap_or(0) % 5,
                "wp" => cfg.wallpaper_mode = v.parse().unwrap_or(2) % 5,
                "sys" => cfg.show_system_apps = v == "1",
                "hints" => cfg.hide_hints = v == "1",
                "swap_ab" => cfg.swap_ab = v == "1",
                "dz" => cfg.deadzone_pct = v.parse::<usize>().unwrap_or(55).clamp(15, 75),
                "orient" => cfg.orientation_mode = v.parse().unwrap_or(0) % 3,
                "hw" => cfg.show_hw_stats = v == "1",
                "kiosk" => cfg.kiosk_lock = v == "1",
                "oled" => cfg.oled_burnin = v == "1",
                "side_l" => cfg.sidebar_left = v == "1",
                "lang" => cfg.lang_index = v.parse::<i32>().unwrap_or(-1).clamp(-1, 15),
                "onboarded" => cfg.onboarded = v == "1",
                "pixfont" => cfg.force_pixel_font = v == "1",
                "pin" => if !v.is_empty() { cfg.pinned_packages.push(v.to_string()); },
                "rec" => if !v.is_empty() { cfg.recent_packages.push(v.to_string()); },
                "fav" => if !v.is_empty() { cfg.favorite_ids.insert(v.to_string()); },
                "emu" => {
                    let parts: Vec<&str> = v.split('\x1f').collect();
                    if parts.len() >= 6 {
                        let exts = parts[3].split(',').filter(|s| !s.is_empty()).map(|s| s.to_string()).collect();
                        cfg.custom_platforms.push(CustomEmuPlatform {
                            id: parts[0].into(),
                            name: parts[1].into(),
                            rom_dir: parts[2].into(),
                            extensions: exts,
                            emulator_pkg: parts[4].into(),
                            emulator_name: parts[5].into(),
                        });
                    }
                }
                _ => {}
            }
        }
        cfg
    }

    fn serialize_config(&self) -> String {
        let mut out = String::with_capacity(640);
        out.push_str(&format!(
            "theme={}\nwp={}\nsys={}\nhints={}\nswap_ab={}\ndz={}\norient={}\nhw={}\nkiosk={}\noled={}\nside_l={}\nlang={}\nonboarded={}\npixfont={}\n",
            self.config.theme_index % 5,
            self.config.wallpaper_mode % 5,
            if self.config.show_system_apps { 1 } else { 0 },
            if self.config.hide_hints { 1 } else { 0 },
            if self.config.swap_ab { 1 } else { 0 },
            self.config.deadzone_pct,
            self.config.orientation_mode % 3,
            if self.config.show_hw_stats { 1 } else { 0 },
            if self.config.kiosk_lock { 1 } else { 0 },
            if self.config.oled_burnin { 1 } else { 0 },
            if self.config.sidebar_left { 1 } else { 0 },
            self.config.lang_index,
            if self.config.onboarded { 1 } else { 0 },
            if self.config.force_pixel_font { 1 } else { 0 },
        ));
        for p in &self.config.pinned_packages { out.push_str("pin="); out.push_str(p); out.push('\n'); }
        for r in &self.config.recent_packages { out.push_str("rec="); out.push_str(r); out.push('\n'); }
        for f in &self.config.favorite_ids { out.push_str("fav="); out.push_str(f); out.push('\n'); }
        for e in &self.config.custom_platforms {
            out.push_str("emu=");
            out.push_str(&e.id); out.push('\x1f');
            out.push_str(&e.name); out.push('\x1f');
            out.push_str(&e.rom_dir); out.push('\x1f');
            out.push_str(&e.extensions.join(",")); out.push('\x1f');
            out.push_str(&e.emulator_pkg); out.push('\x1f');
            out.push_str(&e.emulator_name); out.push('\n');
        }
        out
    }

    pub fn save_config(&self) {
        let _ = fs::create_dir_all(&self.data_dir);
        let _ = fs::write(Self::cfg_path(&self.data_dir), self.serialize_config());
    }

    pub fn export_backup(&self, dst_path: &str) -> bool {
        let p = Path::new(dst_path);
        if let Some(parent) = p.parent() {
            let _ = fs::create_dir_all(parent);
        }
        fs::write(p, self.serialize_config()).is_ok()
    }

    pub fn import_backup(&mut self, src_path: &str) -> bool {
        let p = Path::new(src_path);
        if !p.is_file() {
            return false;
        }
        self.config = Self::load_config_from(p);
        self.save_config();
        self.rescan_roms();
        true
    }

    pub fn sync_apps_flat(&mut self, flat: &str) {
        self.apps.clear();
        for rec in flat.split('\x1e') {
            if rec.is_empty() { continue; }
            let mut it = rec.split('\x1f');
            let pkg = it.next().unwrap_or("");
            let lbl = it.next().unwrap_or(pkg);
            let is_game = it.next().unwrap_or("0") == "1";
            let is_sys = it.next().unwrap_or("0") == "1";
            if !pkg.is_empty() {
                self.apps.push(AppEntry {
                    package_name: pkg.to_string(),
                    label: lbl.to_string(),
                    is_game,
                    is_system: is_sys,
                });
            }
        }
        self.apps.sort_by(|a, b| a.label.to_lowercase().cmp(&b.label.to_lowercase()));
        // 自动清理已被卸载的首页置顶残余，防止幽灵空图标
        if !self.apps.is_empty() && !self.config.pinned_packages.is_empty() {
            let before = self.config.pinned_packages.len();
            self.config.pinned_packages.retain(|p| self.apps.iter().any(|a| &a.package_name == p));
            if self.config.pinned_packages.len() != before {
                self.save_config();
            }
        }
        self.clamp_focus();
    }

    pub fn add_custom_platform(&mut self, name: String, rom_dir: String, ext_csv: String, emu_pkg: String, emu_name: String) -> usize {
        let extensions: Vec<String> = ext_csv
            .split(|c| c == ',' || c == ' ' || c == ';')
            .map(|s| s.trim().trim_start_matches('.').to_lowercase())
            .filter(|s| !s.is_empty())
            .collect();
        let id = format!("plat_{}", self.config.custom_platforms.len() + 1);
        self.config.custom_platforms.push(CustomEmuPlatform {
            id, name: name.trim().into(), rom_dir: rom_dir.trim().into(),
            extensions, emulator_pkg: emu_pkg.trim().into(), emulator_name: emu_name.trim().into(),
        });
        self.save_config();
        self.rescan_roms()
    }

    pub fn remove_custom_platform(&mut self, id: &str) {
        self.config.custom_platforms.retain(|p| p.id != id);
        if self.selected_platform.as_deref() == Some(id) { self.selected_platform = None; }
        self.save_config();
        self.rescan_roms();
    }

    pub fn rescan_roms(&mut self) -> usize {
        self.emu_games = emu::scan_custom_platforms(&self.config.custom_platforms);
        self.clamp_focus();
        self.emu_games.len()
    }

    pub fn switch_tab(&mut self, tab: NavTab) {
        if self.config.kiosk_lock && tab != NavTab::Home {
            return;
        }
        self.active_tab = tab;
        self.selected_platform = None;
        self.focus_index = 0;
        if tab == NavTab::Emulators && self.emu_games.is_empty() && !self.config.custom_platforms.is_empty() {
            self.rescan_roms();
        }
    }

    pub fn toggle_pin(&mut self, pkg: &str) -> bool {
        if let Some(pos) = self.config.pinned_packages.iter().position(|x| x == pkg) {
            self.config.pinned_packages.remove(pos);
            self.save_config();
            false
        } else {
            self.config.pinned_packages.push(pkg.to_string());
            self.save_config();
            true
        }
    }

    pub fn toggle_favorite(&mut self, id: &str) -> bool {
        let added = if self.config.favorite_ids.contains(id) {
            self.config.favorite_ids.remove(id);
            false
        } else {
            self.config.favorite_ids.insert(id.to_string());
            true
        };
        self.save_config();
        added
    }

    fn record_recent(&mut self, pkg: &str) {
        self.config.recent_packages.retain(|x| x != pkg);
        self.config.recent_packages.insert(0, pkg.to_string());
        if self.config.recent_packages.len() > 24 { self.config.recent_packages.truncate(24); }
        self.save_config();
    }

    pub fn build_current_items(&self) -> Vec<UiItem> {
        match self.active_tab {
            NavTab::Home => {
                let mut items = Vec::with_capacity(self.config.pinned_packages.len() + 2);
                // 纯游戏机锁开启时，隐藏设置与加号，仅留已置顶的游戏
                if !self.config.kiosk_lock {
                    items.push(UiItem {
                        id: "home:settings".into(), title: "设置".into(), subtitle: String::new(),
                        package_name: String::new(), badge: "设置".into(),
                        is_pinned: false, is_favorite: false, item_type: "home_settings",
                    });
                }
                for pkg in &self.config.pinned_packages {
                    if let Some(app) = self.apps.iter().find(|a| &a.package_name == pkg) {
                        items.push(self.app_to_ui(app, "快捷"));
                    }
                }
                if !self.config.kiosk_lock {
                    items.push(UiItem {
                        id: "home:add_app".into(), title: "添加应用".into(), subtitle: String::new(),
                        package_name: String::new(), badge: "+".into(),
                        is_pinned: false, is_favorite: false, item_type: "home_add",
                    });
                }
                items
            }
            NavTab::Apps => {
                let q = self.search_query.to_lowercase();
                self.apps.iter()
                    .filter(|a| self.config.show_system_apps || !a.is_system)
                    .filter(|a| match self.app_filter {
                        AppFilter::All => true,
                        AppFilter::Games => a.is_game,
                        AppFilter::Apps => !a.is_game,
                        AppFilter::Favorites => self.config.favorite_ids.contains(&a.package_name),
                    })
                    .filter(|a| q.is_empty() || a.label.to_lowercase().contains(&q) || a.package_name.to_lowercase().contains(&q))
                    .map(|a| self.app_to_ui(a, if a.is_game { "游戏" } else { "应用" }))
                    .collect()
            }
            NavTab::Emulators => {
                if let Some(ref pid) = self.selected_platform {
                    return self.emu_games.iter().filter(|g| &g.platform_id == pid).map(|g| UiItem {
                        id: g.id.clone(), title: g.title.clone(), subtitle: g.platform_name.clone(),
                        package_name: g.cover_path.clone(), // cover:// 本地离线封面直传
                        badge: "ROM".into(),
                        is_pinned: false, is_favorite: self.config.favorite_ids.contains(&g.id),
                        item_type: "emu_game",
                    }).collect();
                }
                let mut counts: HashMap<&str, usize> = HashMap::new();
                for g in &self.emu_games { *counts.entry(g.platform_id.as_str()).or_insert(0) += 1; }
                let mut out: Vec<UiItem> = self.config.custom_platforms.iter().map(|p| {
                    let cnt = *counts.get(p.id.as_str()).unwrap_or(&0);
                    UiItem {
                        id: p.id.clone(), title: p.name.clone(),
                        subtitle: format!("{} · {} 个 ROM", p.emulator_name, cnt),
                        package_name: p.emulator_pkg.clone(), badge: "自定义".into(),
                        is_pinned: false, is_favorite: false, item_type: "emu_platform",
                    }
                }).collect();
                out.push(UiItem {
                    id: "emu:add_custom".into(), title: "+ 添加自定义模拟器".into(),
                    subtitle: "支持内置存储与外置 TF 卡自由绑定".into(),
                    package_name: String::new(), badge: "+".into(),
                    is_pinned: false, is_favorite: false, item_type: "emu_add",
                });
                out
            }
            NavTab::Settings => vec![
                UiItem { id: "set:sys_apps".into(), title: "显示系统应用".into(), subtitle: String::new(), package_name: String::new(), badge: "应用".into(), is_pinned: false, is_favorite: false, item_type: "setting" },
                UiItem { id: "set:rescan_roms".into(), title: "重新扫描".into(), subtitle: String::new(), package_name: String::new(), badge: "本地".into(), is_pinned: false, is_favorite: false, item_type: "setting" },
            ],
        }
    }

    fn app_to_ui(&self, app: &AppEntry, badge: &str) -> UiItem {
        UiItem {
            id: app.package_name.clone(), title: app.label.clone(), subtitle: app.package_name.clone(),
            package_name: app.package_name.clone(), badge: badge.into(),
            is_pinned: self.config.pinned_packages.contains(&app.package_name),
            is_favorite: self.config.favorite_ids.contains(&app.package_name),
            item_type: "app",
        }
    }

    fn clamp_focus(&mut self) {
        let len = self.build_current_items().len();
        if len == 0 { self.focus_index = 0; }
        else if self.focus_index >= len { self.focus_index = len - 1; }
    }

    pub fn dispatch_key(&mut self, mut key_code: i32) -> ActionCommand {
        // 支持 Switch / Xbox 确认与返回键互换
        if self.config.swap_ab {
            if key_code == KEYCODE_BUTTON_A { key_code = KEYCODE_BUTTON_B; }
            else if key_code == KEYCODE_BUTTON_B { key_code = KEYCODE_BUTTON_A; }
        }

        let items = self.build_current_items();
        let len = items.len();
        let cols = match self.active_tab { NavTab::Home => 100, NavTab::Settings => 1, _ => self.grid_columns.max(1) };

        match key_code {
            KEYCODE_BUTTON_L1 => { self.switch_tab(NavTab::from_i32(((self.active_tab as i32) + 3) % 4)); ActionCommand::none() }
            KEYCODE_BUTTON_R1 => { self.switch_tab(NavTab::from_i32(((self.active_tab as i32) + 1) % 4)); ActionCommand::none() }
            KEYCODE_BUTTON_START => { self.switch_tab(NavTab::Settings); ActionCommand::none() }
            KEYCODE_DPAD_LEFT => { if len > 0 && self.focus_index > 0 { self.focus_index -= 1; } ActionCommand::none() }
            KEYCODE_DPAD_RIGHT => { if len > 0 && self.focus_index + 1 < len { self.focus_index += 1; } ActionCommand::none() }
            KEYCODE_DPAD_UP => { if len > 0 && self.focus_index >= cols { self.focus_index -= cols; } ActionCommand::none() }
            KEYCODE_DPAD_DOWN => { if len > 0 { self.focus_index = (self.focus_index + cols).min(len - 1); } ActionCommand::none() }
            KEYCODE_BACK | KEYCODE_BUTTON_B => {
                if self.active_tab == NavTab::Emulators && self.selected_platform.is_some() {
                    self.selected_platform = None; self.focus_index = 0;
                } else if !self.search_query.is_empty() {
                    self.search_query.clear(); self.focus_index = 0;
                } else if self.active_tab != NavTab::Home {
                    self.switch_tab(NavTab::Home);
                }
                ActionCommand::none()
            }
            KEYCODE_DPAD_CENTER | KEYCODE_ENTER | KEYCODE_BUTTON_A => self.activate_index(self.focus_index),
            KEYCODE_BUTTON_X => {
                if !self.config.kiosk_lock {
                    if let Some(item) = items.get(self.focus_index) {
                        if item.item_type == "app" {
                            let pinned = self.toggle_pin(&item.package_name);
                            return ActionCommand::toast(if pinned { format!("已添加: {}", item.title) } else { format!("已移除: {}", item.title) });
                        }
                    }
                }
                ActionCommand::none()
            }
            KEYCODE_BUTTON_Y => match self.active_tab {
                NavTab::Apps => { self.app_filter = AppFilter::from_i32(((self.app_filter as i32) + 1) % 4); self.focus_index = 0; ActionCommand::none() }
                NavTab::Home if !self.config.kiosk_lock => ActionCommand { kind: "OPEN_SEARCH", p1: String::new(), p2: String::new(), msg: String::new() },
                _ => ActionCommand::none(),
            },
            _ => ActionCommand::none(),
        }
    }

    pub fn activate_index(&mut self, index: usize) -> ActionCommand {
        let items = self.build_current_items();
        let Some(item) = items.get(index).cloned() else { return ActionCommand::none(); };
        self.focus_index = index;
        match item.item_type {
            "home_settings" => { self.switch_tab(NavTab::Settings); ActionCommand::none() }
            "home_add" => ActionCommand { kind: "ADD_HOME_APP", p1: String::new(), p2: String::new(), msg: String::new() },
            "emu_add" => ActionCommand { kind: "ADD_CUSTOM_EMU", p1: String::new(), p2: String::new(), msg: String::new() },
            "emu_platform" => { self.selected_platform = Some(item.id); self.focus_index = 0; ActionCommand::none() }
            "app" => {
                self.record_recent(&item.package_name);
                ActionCommand { kind: "LAUNCH_APP", p1: item.package_name, p2: String::new(), msg: item.title }
            }
            "emu_game" => {
                if let Some(g) = self.emu_games.iter().find(|x| x.id == item.id).cloned() {
                    if let Some(p) = self.config.custom_platforms.iter().find(|x| x.id == g.platform_id).cloned() {
                        return emu::build_custom_launch_command(&g, &p);
                    }
                }
                ActionCommand::toast("ROM 关联配置不存在".into())
            }
            "setting" => match item.id.as_str() {
                "set:sys_apps" => {
                    self.config.show_system_apps = !self.config.show_system_apps;
                    self.save_config();
                    ActionCommand::toast(if self.config.show_system_apps { "已显示系统应用".into() } else { "已隐藏系统应用".into() })
                }
                "set:rescan_roms" => {
                    let cnt = self.rescan_roms();
                    ActionCommand { kind: "RESCAN", p1: String::new(), p2: String::new(), msg: format!("已重新扫描，发现 {} 个 ROM", cnt) }
                }
                _ => ActionCommand::none(),
            },
            _ => ActionCommand::none(),
        }
    }

    /// 紧凑 int[21] 状态头 (零 JSON 序列化，纳秒级跨 JNI)
    pub fn header_ints(&self) -> [i32; 21] {
        let items_len = self.build_current_items().len();
        [
            self.active_tab as i32,
            self.app_filter as i32,
            if items_len == 0 { 0 } else { self.focus_index.min(items_len - 1) as i32 },
            (self.config.theme_index % 5) as i32,
            (self.config.wallpaper_mode % 5) as i32,
            if self.config.hide_hints { 1 } else { 0 },
            if self.config.show_system_apps { 1 } else { 0 },
            self.apps.len() as i32,
            self.emu_games.len() as i32,
            if self.selected_platform.is_some() { 1 } else { 0 },
            items_len as i32,
            if self.config.swap_ab { 1 } else { 0 },
            self.config.deadzone_pct as i32,
            (self.config.orientation_mode % 3) as i32,
            if self.config.show_hw_stats { 1 } else { 0 },
            if self.config.kiosk_lock { 1 } else { 0 },
            if self.config.oled_burnin { 1 } else { 0 },
            if self.config.sidebar_left { 1 } else { 0 },
            self.config.lang_index,
            if self.config.onboarded { 1 } else { 0 },
            if self.config.force_pixel_font { 1 } else { 0 },
        ]
    }

    pub fn encode_items_flat(&self) -> String {
        let items = self.build_current_items();
        let mut out = String::with_capacity(items.len() * 64);
        for (i, it) in items.iter().enumerate() {
            if i > 0 { out.push('\x1e'); }
            out.push_str(&it.id); out.push('\x1f');
            out.push_str(&it.title); out.push('\x1f');
            out.push_str(&it.subtitle); out.push('\x1f');
            out.push_str(&it.package_name); out.push('\x1f');
            out.push_str(&it.badge); out.push('\x1f');
            let flags = (if it.is_pinned { 1 } else { 0 }) | (if it.is_favorite { 2 } else { 0 });
            out.push((b'0' + flags) as char); out.push('\x1f');
            out.push_str(it.item_type);
        }
        out
    }
}
