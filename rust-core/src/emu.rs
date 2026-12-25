use crate::model::{ActionCommand, CustomEmuPlatform, EmuGame};
use std::collections::HashSet;
use std::fs;
use std::path::{Path, PathBuf};

/// 自动发现内置存储与所有挂载的外置 TF / SD 卡根目录
pub fn discover_storage_roots() -> Vec<String> {
    let mut roots = Vec::new();
    let primary = "/storage/emulated/0";
    if Path::new(primary).is_dir() {
        roots.push(primary.to_string());
    }
    if let Ok(entries) = fs::read_dir("/storage") {
        for e in entries.flatten() {
            let p = e.path();
            let Some(name) = p.file_name().and_then(|s| s.to_str()) else { continue; };
            if name == "emulated" || name == "self" || name.starts_with('.') {
                continue;
            }
            if p.is_dir() {
                roots.push(p.to_string_lossy().into_owned());
            }
        }
    }
    if roots.is_empty() {
        roots.push(primary.to_string());
    }
    roots
}

pub fn scan_custom_platforms(platforms: &[CustomEmuPlatform]) -> Vec<EmuGame> {
    let mut results = Vec::new();
    let mut seen_paths = HashSet::new();
    for p in platforms {
        let dir = Path::new(&p.rom_dir);
        if dir.is_dir() {
            scan_dir(dir, p, &mut seen_paths, &mut results, 0);
        }
    }
    results.sort_by(|a, b| a.title.to_lowercase().cmp(&b.title.to_lowercase()));
    results
}

fn find_local_cover(rom_path: &Path, stem: &str) -> String {
    let Some(parent) = rom_path.parent() else { return String::new(); };
    let candidates: [PathBuf; 4] = [
        parent.join(format!("{}.png", stem)),
        parent.join(format!("{}.jpg", stem)),
        parent.join("covers").join(format!("{}.png", stem)),
        parent.join("covers").join(format!("{}.jpg", stem)),
    ];
    for c in candidates {
        if c.is_file() {
            return format!("cover://{}", c.to_string_lossy());
        }
    }
    String::new()
}

fn scan_dir(
    dir: &Path,
    platform: &CustomEmuPlatform,
    seen: &mut HashSet<String>,
    out: &mut Vec<EmuGame>,
    depth: usize,
) {
    if depth > 2 {
        return;
    }
    let Ok(entries) = fs::read_dir(dir) else { return; };
    for entry in entries.flatten() {
        let path = entry.path();
        if path.is_dir() {
            let name = path.file_name().and_then(|s| s.to_str()).unwrap_or("");
            if name.eq_ignore_ascii_case("covers") || name.eq_ignore_ascii_case("media") {
                continue;
            }
            scan_dir(&path, platform, seen, out, depth + 1);
            continue;
        }
        let ext_low = path.extension().and_then(|s| s.to_str()).unwrap_or("").to_lowercase();
        if matches!(ext_low.as_str(), "png" | "jpg" | "jpeg" | "webp" | "txt" | "xml" | "json") {
            continue;
        }
        if !platform.extensions.is_empty() && !platform.extensions.iter().any(|e| e == &ext_low) {
            continue;
        }
        let rom_path = path.to_string_lossy().into_owned();
        if !seen.insert(rom_path.clone()) {
            continue;
        }
        let title = path.file_stem().and_then(|s| s.to_str()).unwrap_or("ROM").to_string();
        let cover_path = find_local_cover(&path, &title);
        out.push(EmuGame {
            id: format!("emu:{}:{}", platform.id, rom_path),
            title,
            rom_path,
            cover_path,
            platform_id: platform.id.clone(),
            platform_name: platform.name.clone(),
        });
    }
}

pub fn build_custom_launch_command(game: &EmuGame, platform: &CustomEmuPlatform) -> ActionCommand {
    if platform.emulator_pkg.trim().is_empty() {
        return ActionCommand::toast("该平台未绑定模拟器 App，请长按重新配置".into());
    }
    ActionCommand {
        kind: "LAUNCH_EMU",
        p1: platform.emulator_pkg.clone(),
        p2: game.rom_path.clone(),
        msg: format!("启动 {}", game.title),
    }
}
