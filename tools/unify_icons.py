#!/usr/bin/env python3
"""
Pure LevelUp 第三方图标风格统一化批处理脚本 (纯离线)
功能:
  1. 批量把任意没见过的第三方 App 图标统一为掌机风格圆角超椭圆徽章
  2. 支持 4 种风格预设: handheld / monochrome / retro / glass
  3. 支持 3 种来源:
     - 本地目录 (--input <dir>)
     - 单个 APK 提取 (--apk <file.apk>)
     - 直接从已连接手机 ADB 提取未适配的第三方 App 图标 (--from-device)
  4. 支持生成处理前后对比拼图 (--preview <out.png>) 及一键推送到手机 (--push-device)
"""

import argparse
import colorsys
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path
from typing import List, Optional, Tuple

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

DEFAULT_ADB = r"C:\platform-tools\adb.exe"
DEFAULT_AAPT2 = r"C:\Users\zj\android-sdk\build-tools\35.0.0\aapt2.exe"
DEVICE_ICON_DIR = "/storage/emulated/0/PureDeck/icons"


def make_squircle_mask(size: int, power: float = 4.2, inset: float = 0.0) -> np.ndarray:
    """生成抗锯齿超椭圆 (Squircle) 掩膜，值域 [0.0, 1.0]。"""
    coords = np.linspace(-1.0, 1.0, size, dtype=np.float32)
    yy, xx = np.meshgrid(coords, coords, indexing="ij")
    scale = 1.0 - (2.0 * inset / max(size, 1))
    dist = (np.abs(xx / scale) ** power + np.abs(yy / scale) ** power) ** (1.0 / power)
    aa = 2.0 / size
    mask = np.clip((1.0 - dist) / aa + 0.5, 0.0, 1.0)
    return mask


def detect_and_strip_flat_background(rgba: np.ndarray) -> np.ndarray:
    """
    检测图标是否为白底/纯色方块底，若是则基于四角连通区域柔和剥离外围纯色底，
    保留中心主体，避免白底方块在暗色掌机桌面上显得突兀。
    """
    h, w, _ = rgba.shape
    alpha = rgba[:, :, 3]
    corners = np.array([
        rgba[0, 0],
        rgba[0, w - 1],
        rgba[h - 1, 0],
        rgba[h - 1, w - 1],
    ], dtype=np.float32)

    # 四角大多透明，说明原本就是异形/圆角图标，不需要去白底
    if np.mean(corners[:, 3]) < 180:
        return rgba

    # 判断四角颜色是否接近且偏亮(纯白/浅灰底)
    rgb_corners = corners[:, :3]
    bg_color = np.median(rgb_corners, axis=0)
    corner_diff = np.max(np.linalg.norm(rgb_corners - bg_color, axis=1))
    brightness = float(np.mean(bg_color))
    if corner_diff > 28 or brightness < 215:
        return rgba

    # 仅剥离与边缘连通的纯白/浅灰像素 (BFS Flood Fill)
    rgb = rgba[:, :, :3].astype(np.float32)
    dist = np.linalg.norm(rgb - bg_color, axis=2)
    is_bg_cand = (dist < 34.0) & (alpha > 180)

    visited = np.zeros((h, w), dtype=bool)
    queue: List[Tuple[int, int]] = []
    for x in range(w):
        if is_bg_cand[0, x]:
            visited[0, x] = True
            queue.append((0, x))
        if is_bg_cand[h - 1, x] and not visited[h - 1, x]:
            visited[h - 1, x] = True
            queue.append((h - 1, x))
    for y in range(h):
        if is_bg_cand[y, 0] and not visited[y, 0]:
            visited[y, 0] = True
            queue.append((y, 0))
        if is_bg_cand[y, w - 1] and not visited[y, w - 1]:
            visited[y, w - 1] = True
            queue.append((y, w - 1))

    idx = 0
    while idx < len(queue):
        cy, cx = queue[idx]
        idx += 1
        for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx] and is_bg_cand[ny, nx]:
                visited[ny, nx] = True
                queue.append((ny, nx))

    # 防止误删几乎整张图(如纯白极简图标)
    removed_ratio = float(np.mean(visited))
    if removed_ratio > 0.88 or removed_ratio < 0.05:
        return rgba

    out = rgba.copy()
    out[visited, 3] = 0
    return out


def extract_dominant_hue(rgba: np.ndarray) -> Tuple[float, float]:
    """提取前景有效像素的主色相 H (0..1) 和饱和度 S (0..1)。"""
    mask = rgba[:, :, 3] > 80
    if not np.any(mask):
        return 0.56, 0.55  # 默认科技蓝

    pixels = rgba[mask][:, :3].astype(np.float32) / 255.0
    # 采样加速
    if len(pixels) > 4096:
        step = len(pixels) // 4096
        pixels = pixels[::step]

    r, g, b = pixels[:, 0], pixels[:, 1], pixels[:, 2]
    maxc = np.maximum(np.maximum(r, g), b)
    minc = np.minimum(np.minimum(r, g), b)
    delta = maxc - minc
    sat = np.where(maxc > 1e-5, delta / np.maximum(maxc, 1e-5), 0.0)
    val = maxc

    # 过滤掉纯白、纯黑和低饱和灰像素
    colorful = (sat > 0.18) & (val > 0.15) & (val < 0.96)
    if np.sum(colorful) < 12:
        return 0.56, 0.35

    r, g, b = r[colorful], g[colorful], b[colorful]
    maxc, delta = maxc[colorful], delta[colorful]
    sat_c = sat[colorful]

    hue = np.zeros_like(maxc)
    m_r = maxc == r
    m_g = (maxc == g) & (~m_r)
    m_b = (~m_r) & (~m_g)
    hue[m_r] = ((g[m_r] - b[m_r]) / delta[m_r]) % 6.0
    hue[m_g] = ((b[m_g] - r[m_g]) / delta[m_g]) + 2.0
    hue[m_b] = ((r[m_b] - g[m_b]) / delta[m_b]) + 4.0
    hue = (hue / 6.0) % 1.0

    # 36 个色相桶加权直方图
    bins = 36
    hist, _ = np.histogram(hue, bins=bins, range=(0.0, 1.0), weights=sat_c)
    best_bin = int(np.argmax(hist))
    best_h = (best_bin + 0.5) / bins
    best_s = float(np.clip(np.median(sat_c), 0.35, 0.85))
    return best_h, best_s


def crop_and_fit_foreground(img: Image.Image, target_size: int, fill_ratio: float = 0.66) -> Image.Image:
    """裁剪透明边距并将前景等比居中缩放到统一安全区。"""
    rgba = np.array(img.convert("RGBA"))
    rgba = detect_and_strip_flat_background(rgba)

    alpha = rgba[:, :, 3]
    ys, xs = np.where(alpha > 20)
    if len(xs) > 0 and len(ys) > 0:
        x0, x1 = int(xs.min()), int(xs.max()) + 1
        y0, y1 = int(ys.min()), int(ys.max()) + 1
        cropped = Image.fromarray(rgba[y0:y1, x0:x1], mode="RGBA")
    else:
        cropped = Image.fromarray(rgba, mode="RGBA")

    cw, ch = cropped.size
    box = max(1, int(round(target_size * fill_ratio)))
    scale = min(box / max(cw, 1), box / max(ch, 1))
    nw, nh = max(1, int(round(cw * scale))), max(1, int(round(ch * scale)))
    resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)

    canvas = Image.new("RGBA", (target_size, target_size), (0, 0, 0, 0))
    ox = (target_size - nw) // 2
    oy = (target_size - nh) // 2
    canvas.paste(resized, (ox, oy), resized)
    return canvas


def unify_icon(
    img: Image.Image,
    size: int = 192,
    style: str = "handheld",
) -> Image.Image:
    """将任意第三方图标转换为风格统一的掌机桌面图标。"""
    src_rgba = np.array(img.convert("RGBA"))
    hue, sat = extract_dominant_hue(src_rgba)
    fg = crop_and_fit_foreground(img, size, fill_ratio=0.66)
    fg_arr = np.array(fg, dtype=np.float32)

    coords = np.linspace(-1.0, 1.0, size, dtype=np.float32)
    yy, xx = np.meshgrid(coords, coords, indexing="ij")
    rad = np.sqrt((xx * 0.9) ** 2 + ((yy + 0.35) * 0.9) ** 2)
    rad_norm = np.clip(rad / 1.45, 0.0, 1.0)

    if style == "monochrome":
        # 赛博单色暗蓝卡片 + 主题高亮前景
        c_top = np.array([28.0, 38.0, 56.0], dtype=np.float32)
        c_bot = np.array([14.0, 18.0, 27.0], dtype=np.float32)
        bg_rgb = c_top * (1.0 - rad_norm[:, :, None]) + c_bot * rad_norm[:, :, None]

        # 前景转为统一浅青高亮剪影
        lum = (0.299 * fg_arr[:, :, 0] + 0.587 * fg_arr[:, :, 1] + 0.114 * fg_arr[:, :, 2]) / 255.0
        tone = np.clip(0.55 + 0.45 * lum, 0.0, 1.0)
        fg_arr[:, :, 0] = 56.0 + 185.0 * tone
        fg_arr[:, :, 1] = 189.0 + 58.0 * tone
        fg_arr[:, :, 2] = 248.0 * np.clip(0.85 + 0.15 * tone, 0.0, 1.0)
        border_rgb = np.array([56.0, 189.0, 248.0], dtype=np.float32)
        border_alpha = 0.55

    elif style == "retro":
        # 复古掌机暖暗绿底 + 微降饱和胶片感
        c_top = np.array([42.0, 58.0, 48.0], dtype=np.float32)
        c_bot = np.array([20.0, 29.0, 23.0], dtype=np.float32)
        bg_rgb = c_top * (1.0 - rad_norm[:, :, None]) + c_bot * rad_norm[:, :, None]

        gray = (0.299 * fg_arr[:, :, 0] + 0.587 * fg_arr[:, :, 1] + 0.114 * fg_arr[:, :, 2])[:, :, None]
        fg_arr[:, :, :3] = fg_arr[:, :, :3] * 0.72 + gray * 0.28
        fg_arr[:, :, 1] = np.clip(fg_arr[:, :, 1] * 1.05, 0, 255)
        border_rgb = np.array([74.0, 222.0, 128.0], dtype=np.float32)
        border_alpha = 0.45

    elif style == "glass":
        # 暗色液态磨砂玻璃 + 斜向高光
        tr, tg, tb = colorsys.hsv_to_rgb(hue, sat * 0.42, 0.28)
        br, bg, bb = colorsys.hsv_to_rgb(hue, sat * 0.35, 0.11)
        c_top = np.array([tr * 255, tg * 255, tb * 255], dtype=np.float32)
        c_bot = np.array([br * 255, bg * 255, bb * 255], dtype=np.float32)
        bg_rgb = c_top * (1.0 - rad_norm[:, :, None]) + c_bot * rad_norm[:, :, None]
        sheen = np.clip(1.0 - np.abs(xx + yy + 0.55) * 2.2, 0.0, 1.0) * 32.0
        bg_rgb = np.clip(bg_rgb + sheen[:, :, None], 0, 255)
        border_rgb = np.array([226.0, 232.0, 240.0], dtype=np.float32)
        border_alpha = 0.42

    else:
        # handheld (默认): 掌机主色暗调微光渐变底 + 质感内高光
        tr, tg, tb = colorsys.hsv_to_rgb(hue, min(0.55, sat * 0.65), 0.32)
        br, bg, bb = colorsys.hsv_to_rgb(hue, min(0.45, sat * 0.50), 0.12)
        c_top = np.array([tr * 255, tg * 255, tb * 255], dtype=np.float32)
        c_bot = np.array([br * 255, bg * 255, bb * 255], dtype=np.float32)
        bg_rgb = c_top * (1.0 - rad_norm[:, :, None]) + c_bot * rad_norm[:, :, None]
        ar, ag, ab = colorsys.hsv_to_rgb(hue, min(0.65, sat * 0.75), 0.88)
        border_rgb = np.array([ar * 255, ag * 255, ab * 255], dtype=np.float32)
        border_alpha = 0.48

    # 前景柔和投影
    shadow_alpha = Image.fromarray(fg_arr[:, :, 3].astype(np.uint8), mode="L").filter(
        ImageFilter.GaussianBlur(radius=max(2, size // 36))
    )
    shadow_arr = np.roll(np.array(shadow_alpha, dtype=np.float32) / 255.0, shift=max(2, size // 48), axis=0)
    bg_rgb = bg_rgb * (1.0 - 0.38 * shadow_arr[:, :, None])

    # 合成前景到统一底板
    fg_a = (fg_arr[:, :, 3] / 255.0)[:, :, None]
    comp_rgb = fg_arr[:, :, :3] * fg_a + bg_rgb * (1.0 - fg_a)

    # 超椭圆外轮廓 + 顶部内高光描边
    outer_mask = make_squircle_mask(size, power=4.2, inset=1.0)
    inner_mask = make_squircle_mask(size, power=4.2, inset=max(2.5, size * 0.022))
    ring = np.clip(outer_mask - inner_mask, 0.0, 1.0)
    top_weight = np.clip(0.85 - yy * 0.35, 0.25, 1.0)
    ring_a = (ring * border_alpha * top_weight)[:, :, None]
    comp_rgb = comp_rgb * (1.0 - ring_a) + border_rgb * ring_a

    out = np.zeros((size, size, 4), dtype=np.uint8)
    out[:, :, :3] = np.clip(comp_rgb, 0, 255).astype(np.uint8)
    out[:, :, 3] = np.clip(outer_mask * 255.0, 0, 255).astype(np.uint8)
    return Image.fromarray(out, mode="RGBA")


def extract_icon_from_apk(apk_path: Path, aapt2: str) -> Tuple[Optional[str], Optional[Image.Image]]:
    """从 APK 解析包名及最高分辨率的位图应用图标。"""
    pkg_name = None
    icon_candidates: List[str] = []
    if os.path.exists(aapt2):
        try:
            proc = subprocess.run(
                [aapt2, "dump", "badging", str(apk_path)],
                capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15
            )
            for line in proc.stdout.splitlines():
                if line.startswith("package:"):
                    m = re.search(r"name='([^']+)'", line)
                    if m:
                        pkg_name = m.group(1)
                elif line.startswith("application-icon-"):
                    m = re.search(r":'([^']+)'", line)
                    if m:
                        icon_candidates.append(m.group(1))
                elif line.startswith("application:"):
                    m = re.search(r"icon='([^']+)'", line)
                    if m:
                        icon_candidates.append(m.group(1))
        except Exception:
            pass

    with zipfile.ZipFile(apk_path) as zf:
        names = set(zf.namelist())
        # 优先取高分辨率 PNG/WebP 图标
        for cand in reversed(icon_candidates):
            if cand in names and cand.lower().endswith((".png", ".webp", ".jpg")):
                try:
                    with zf.open(cand) as f:
                        return pkg_name, Image.open(f).convert("RGBA")
                except Exception:
                    continue

        # 若 icon 指向 Adaptive Icon (.xml)，用 aapt2 dump xmltree + resources 解析真实前景图
        if os.path.exists(aapt2):
            xml_cands = [c for c in reversed(icon_candidates) if c in names and c.lower().endswith(".xml")]
            for xml_cand in xml_cands:
                try:
                    xt = subprocess.run(
                        [aapt2, "dump", "xmltree", str(apk_path), "--file", xml_cand],
                        capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=10
                    ).stdout
                    res_ids = re.findall(r"@(0x[0-9a-fA-F]{8})", xt)
                    if res_ids:
                        rd = subprocess.run(
                            [aapt2, "dump", "resources", str(apk_path)],
                            capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=15
                        ).stdout
                        for rid in res_ids:
                            idx = rd.find(f"resource {rid}")
                            if idx != -1:
                                block = rd[idx:idx + 1200]
                                paths = re.findall(r"\((res/[^)\s]+\.(?:png|webp|jpg))\)", block, re.I)
                                for p in reversed(paths):
                                    if p in names:
                                        with zf.open(p) as f:
                                            return pkg_name, Image.open(f).convert("RGBA")
                except Exception:
                    continue

        # 兜底扫描 mipmap/drawable 里的 ic_launcher*.png
        fallback = [
            n for n in names
            if re.search(r"res/(mipmap|drawable).*(ic_launcher|app_icon|logo).*\.(png|webp)$", n, re.I)
            and "round" not in n.lower()
        ]
        fallback.sort(key=lambda s: ("xxxhdpi" in s, "xxhdpi" in s, "xhdpi" in s, len(s)), reverse=True)
        for cand in fallback:
            try:
                with zf.open(cand) as f:
                    return pkg_name, Image.open(f).convert("RGBA")
            except Exception:
                continue
    return pkg_name, None


def build_preview_sheet(pairs: List[Tuple[str, Image.Image, Image.Image]], out_path: Path, cell: int = 128) -> None:
    """生成左右对比拼图 (原图标 -> 统一风格图标)。"""
    if not pairs:
        return
    cols = min(4, len(pairs))
    rows = (len(pairs) + cols - 1) // cols
    pair_w = cell * 2 + 44
    pair_h = cell + 42
    sheet = Image.new("RGBA", (cols * pair_w + 24, rows * pair_h + 24), (14, 17, 23, 255))
    draw = ImageDraw.Draw(sheet)

    for idx, (label, orig, unified) in enumerate(pairs):
        r, c = divmod(idx, cols)
        x = 12 + c * pair_w
        y = 12 + r * pair_h
        o = orig.convert("RGBA").resize((cell, cell), Image.Resampling.LANCZOS)
        u = unified.convert("RGBA").resize((cell, cell), Image.Resampling.LANCZOS)
        sheet.paste(o, (x, y), o)
        draw.text((x + cell + 12, y + cell // 2 - 6), "->", fill=(148, 163, 184, 255))
        sheet.paste(u, (x + cell + 30, y), u)
        short_lbl = label[:26]
        draw.text((x + 4, y + cell + 8), short_lbl, fill=(226, 232, 240, 255))

    out_path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out_path)
    print(f"[Preview] Saved comparison sheet: {out_path}")


def process_from_device(
    adb: str,
    aapt2: str,
    out_dir: Path,
    size: int,
    style: str,
    force: bool,
    limit: int,
    push_device: bool,
    preview_pairs: list,
) -> int:
    """直接通过 ADB 拉取手机中尚未适配的第三方 App 图标并统一风格。"""
    proc = subprocess.run([adb, "shell", "pm", "list", "packages", "-3"], capture_output=True, text=True)
    if proc.returncode != 0:
        print(f"[Error] ADB 不可用或未连接设备: {proc.stderr.strip()}")
        return 0

    pkgs = [line.replace("package:", "").strip() for line in proc.stdout.splitlines() if line.startswith("package:")]
    if limit > 0:
        pkgs = pkgs[:limit]

    count = 0
    with tempfile.TemporaryDirectory() as tmpdir:
        for pkg in pkgs:
            out_file = out_dir / f"{pkg}.png"
            if out_file.exists() and not force:
                continue

            p_res = subprocess.run([adb, "shell", "pm", "path", pkg], capture_output=True, text=True)
            apk_remote = None
            for line in p_res.stdout.splitlines():
                if line.startswith("package:") and line.strip().endswith(".apk"):
                    apk_remote = line.replace("package:", "").strip()
                    if "base.apk" in apk_remote:
                        break
            if not apk_remote:
                continue

            local_apk = Path(tmpdir) / f"{pkg}.apk"
            pull = subprocess.run([adb, "pull", apk_remote, str(local_apk)], capture_output=True, text=True)
            if pull.returncode != 0 or not local_apk.exists():
                continue

            _, orig_img = extract_icon_from_apk(local_apk, aapt2)
            local_apk.unlink(missing_ok=True)
            if orig_img is None:
                continue

            unified = unify_icon(orig_img, size=size, style=style)
            unified.save(out_file)
            count += 1
            print(f"[OK] {pkg} -> {out_file.name}")
            if len(preview_pairs) < 12:
                preview_pairs.append((pkg, orig_img, unified))

    if push_device and count > 0:
        subprocess.run([adb, "shell", "mkdir", "-p", DEVICE_ICON_DIR], check=False)
        subprocess.run([adb, "push", str(out_dir) + "/.", DEVICE_ICON_DIR], check=False)
        print(f"[Push] 已推送 {count} 个统一风格图标到手机 {DEVICE_ICON_DIR}")

    return count


def main() -> int:
    parser = argparse.ArgumentParser(description="Pure LevelUp 第三方图标风格统一化脚本")
    parser.add_argument("--input", type=str, help="待处理的本地图标目录 (.png/.jpg/.webp)")
    parser.add_argument("--apk", type=str, help="从指定 APK 提取并统一图标")
    parser.add_argument("--from-device", action="store_true", help="通过 ADB 自动提取手机中未适配的三方 App 图标")
    parser.add_argument("--output", type=str, required=True, help="输出统一风格图标的目录")
    parser.add_argument("--style", choices=["handheld", "monochrome", "retro", "glass"], default="handheld", help="统一风格预设")
    parser.add_argument("--size", type=int, default=192, help="输出图标边长(像素)")
    parser.add_argument("--force", action="store_true", help="强制覆盖已存在的输出图标")
    parser.add_argument("--limit", type=int, default=0, help="从设备提取时的最大数量(0为不限)")
    parser.add_argument("--push-device", action="store_true", help="处理后通过 ADB 推送到手机 /storage/emulated/0/PureLevelUp/icons")
    parser.add_argument("--preview", type=str, help="可选：输出处理前后对比拼图路径")
    parser.add_argument("--adb", type=str, default=DEFAULT_ADB, help="adb.exe 路径")
    parser.add_argument("--aapt2", type=str, default=DEFAULT_AAPT2, help="aapt2.exe 路径")
    args = parser.parse_args()

    out_dir = Path(args.output)
    out_dir.mkdir(parents=True, exist_ok=True)
    preview_pairs: List[Tuple[str, Image.Image, Image.Image]] = []
    processed = 0

    if args.input:
        in_dir = Path(args.input)
        for f in sorted(in_dir.iterdir()):
            if f.suffix.lower() not in (".png", ".jpg", ".jpeg", ".webp"):
                continue
            out_file = out_dir / f"{f.stem}.png"
            if out_file.exists() and not args.force:
                continue
            orig = Image.open(f).convert("RGBA")
            unified = unify_icon(orig, size=args.size, style=args.style)
            unified.save(out_file)
            processed += 1
            print(f"[OK] {f.name} -> {out_file.name}")
            if len(preview_pairs) < 12:
                preview_pairs.append((f.stem, orig, unified))

    if args.apk:
        apk_path = Path(args.apk)
        pkg, orig = extract_icon_from_apk(apk_path, args.aapt2)
        if orig is not None:
            name = pkg or apk_path.stem
            out_file = out_dir / f"{name}.png"
            unified = unify_icon(orig, size=args.size, style=args.style)
            unified.save(out_file)
            processed += 1
            print(f"[OK] APK {name} -> {out_file.name}")
            preview_pairs.append((name, orig, unified))
        else:
            print(f"[Warn] 未能在 {apk_path} 中找到位图图标")

    if args.from_device:
        processed += process_from_device(
            adb=args.adb,
            aapt2=args.aapt2,
            out_dir=out_dir,
            size=args.size,
            style=args.style,
            force=args.force,
            limit=args.limit,
            push_device=args.push_device,
            preview_pairs=preview_pairs,
        )

    if args.preview and preview_pairs:
        build_preview_sheet(preview_pairs, Path(args.preview))

    print(f"完成: 共统一处理 {processed} 个图标 (风格={args.style}, 尺寸={args.size}x{args.size})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
