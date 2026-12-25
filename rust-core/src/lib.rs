#![allow(non_snake_case)]

#[cfg(target_arch = "wasm32")]
mod wasm_web;

#[cfg(not(target_arch = "wasm32"))]
mod emu;
#[cfg(not(target_arch = "wasm32"))]
mod gles_wall;
#[cfg(not(target_arch = "wasm32"))]
mod jni_raw;
#[cfg(not(target_arch = "wasm32"))]
mod model;
#[cfg(not(target_arch = "wasm32"))]
mod state;

#[cfg(not(target_arch = "wasm32"))]
use jni_raw::{ints_to_jintarray, jstr_to_string, str_to_jstr, JClass, JInt, JIntArray, JNIEnv, JObject, JString};
#[cfg(not(target_arch = "wasm32"))]
use model::{ActionCommand, AppFilter, NavTab};
#[cfg(not(target_arch = "wasm32"))]
use state::LauncherEngine;
#[cfg(not(target_arch = "wasm32"))]
use std::sync::{Mutex, OnceLock};

#[cfg(not(target_arch = "wasm32"))]
static ENGINE: OnceLock<Mutex<LauncherEngine>> = OnceLock::new();

#[cfg(not(target_arch = "wasm32"))]
mod android_exports {
use super::*;

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeInit(
    env: JNIEnv,
    _cls: JClass,
    data_dir: JString,
) {
    let dir = jstr_to_string(env, data_dir);
    let eng = LauncherEngine::new(dir);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { *g = eng; }
    } else {
        let _ = ENGINE.set(Mutex::new(eng));
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSyncAppsFlat(
    env: JNIEnv,
    _cls: JClass,
    flat: JString,
) {
    let s = jstr_to_string(env, flat);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.sync_apps_flat(&s); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetGridColumns(
    _env: JNIEnv,
    _cls: JClass,
    cols: JInt,
) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.grid_columns = cols.max(1) as usize; }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeDispatchKey(
    env: JNIEnv,
    _cls: JClass,
    key_code: JInt,
) -> JString {
    let cmd = ENGINE.get()
        .and_then(|l| l.lock().ok())
        .map(|mut g| g.dispatch_key(key_code))
        .unwrap_or_else(ActionCommand::none);
    str_to_jstr(env, &cmd.encode())
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeActivateIndex(
    env: JNIEnv,
    _cls: JClass,
    index: JInt,
) -> JString {
    let cmd = ENGINE.get()
        .and_then(|l| l.lock().ok())
        .map(|mut g| g.activate_index(index.max(0) as usize))
        .unwrap_or_else(ActionCommand::none);
    str_to_jstr(env, &cmd.encode())
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSwitchTab(_env: JNIEnv, _cls: JClass, tab: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.switch_tab(NavTab::from_i32(tab)); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetAppFilter(_env: JNIEnv, _cls: JClass, f: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.app_filter = AppFilter::from_i32(f); g.focus_index = 0; }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetSearchQuery(env: JNIEnv, _cls: JClass, q: JString) {
    let s = jstr_to_string(env, q);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.search_query = s.trim().to_string(); g.focus_index = 0; }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeTogglePin(env: JNIEnv, _cls: JClass, pkg: JString) -> JInt {
    let p = jstr_to_string(env, pkg);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { return if g.toggle_pin(&p) { 1 } else { 0 }; }
    }
    0
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeToggleFavorite(env: JNIEnv, _cls: JClass, id: JString) -> JInt {
    let s = jstr_to_string(env, id);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { return if g.toggle_favorite(&s) { 1 } else { 0 }; }
    }
    0
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeAddCustomPlatform(
    env: JNIEnv, _cls: JClass,
    name: JString, rom_dir: JString, ext_csv: JString, emu_pkg: JString, emu_name: JString,
) -> JInt {
    let (n, r, e, p, en) = (
        jstr_to_string(env, name), jstr_to_string(env, rom_dir), jstr_to_string(env, ext_csv),
        jstr_to_string(env, emu_pkg), jstr_to_string(env, emu_name),
    );
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { return g.add_custom_platform(n, r, e, p, en) as JInt; }
    }
    0
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeRemoveCustomPlatform(env: JNIEnv, _cls: JClass, id: JString) {
    let pid = jstr_to_string(env, id);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.remove_custom_platform(&pid); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetThemeIndex(_env: JNIEnv, _cls: JClass, idx: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.config.theme_index = (idx.max(0) as usize) % 5; g.save_config(); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetHideHints(_env: JNIEnv, _cls: JClass, hide: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.config.hide_hints = hide != 0; g.save_config(); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetWallpaperMode(_env: JNIEnv, _cls: JClass, mode: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { g.config.wallpaper_mode = (mode.max(0) as usize) % 5; g.save_config(); }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeSetBoolOption(_env: JNIEnv, _cls: JClass, key: JInt, val: JInt) {
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() {
            let b = val != 0;
            match key {
                0 => g.config.swap_ab = b,
                1 => g.config.show_hw_stats = b,
                2 => {
                    // 防空屏死锁：首页尚未添加任何应用时禁止开启纯游戏机锁
                    if b && g.config.pinned_packages.is_empty() {
                        g.config.kiosk_lock = false;
                    } else {
                        g.config.kiosk_lock = b;
                        if b { g.active_tab = NavTab::Home; g.focus_index = 0; }
                    }
                }
                3 => g.config.oled_burnin = b,
                4 => g.config.deadzone_pct = (val as usize).clamp(15, 75),
                5 => g.config.orientation_mode = (val.max(0) as usize) % 3,
                6 => g.config.sidebar_left = b,
                7 => g.config.lang_index = if val < 0 { -1 } else { val % 16 },
                8 => g.config.onboarded = b,
                9 => g.config.force_pixel_font = b,
                _ => {}
            }
            g.save_config();
        }
    }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGetStorageRoots(env: JNIEnv, _cls: JClass) -> JString {
    let roots = emu::discover_storage_roots().join("\x1f");
    str_to_jstr(env, &roots)
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeExportConfig(env: JNIEnv, _cls: JClass, path: JString) -> JInt {
    let p = jstr_to_string(env, path);
    if let Some(lock) = ENGINE.get() {
        if let Ok(g) = lock.lock() { return if g.export_backup(&p) { 1 } else { 0 }; }
    }
    0
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeImportConfig(env: JNIEnv, _cls: JClass, path: JString) -> JInt {
    let p = jstr_to_string(env, path);
    if let Some(lock) = ENGINE.get() {
        if let Ok(mut g) = lock.lock() { return if g.import_backup(&p) { 1 } else { 0 }; }
    }
    0
}

/// 零 JSON 紧凑状态头 int[21]
#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGetHeader(env: JNIEnv, _cls: JClass) -> JIntArray {
    let hdr = ENGINE.get()
        .and_then(|l| l.lock().ok())
        .map(|g| g.header_ints())
        .unwrap_or([0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 55, 0, 1, 0, 0, 0, -1, 0, 0]);
    ints_to_jintarray(env, &hdr)
}

/// 零 JSON 扁平定界列表 (\x1e / \x1f)
#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGetItemsFlat(env: JNIEnv, _cls: JClass) -> JString {
    let flat = ENGINE.get()
        .and_then(|l| l.lock().ok())
        .map(|g| g.encode_items_flat())
        .unwrap_or_default();
    str_to_jstr(env, &flat)
}

// ---- Rust 原生 OpenGL ES 2.0 GPU 动态壁纸 JNI 导出 (Android 4.1 ~ 12) ----
#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGlesStart(
    env: JNIEnv, _cls: JClass, surface: JObject, w: JInt, h: JInt,
) -> JInt {
    if gles_wall::start(env, surface, w, h) { 1 } else { 0 }
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGlesResize(_env: JNIEnv, _cls: JClass, w: JInt, h: JInt) {
    gles_wall::resize(w, h);
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGlesRender(
    _env: JNIEnv, _cls: JClass, time: f32, depth: f32, bg_dark: JInt, bg_mid: JInt, glow: JInt, glow_b: JInt,
) {
    gles_wall::render(time, depth, bg_dark, bg_mid, glow, glow_b);
}

#[no_mangle]
pub unsafe extern "C" fn Java_com_pure_launcher_RustCore_nativeGlesStop(_env: JNIEnv, _cls: JClass) {
    gles_wall::stop();
}
}
