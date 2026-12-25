package com.pure.launcher;

import android.view.Surface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 零依赖、零 JSON 紧凑协议 Rust 核心桥接层 + Rust 原生 GLESv2 GPU 动态壁纸接口
 */
public final class RustCore {
    public static final boolean NATIVE_AVAILABLE;

    static {
        boolean ok = false;
        try {
            System.loadLibrary("pure_launcher");
            ok = true;
        } catch (Throwable ignored) {
            ok = false;
        }
        NATIVE_AVAILABLE = ok;
    }

    private static native void nativeInit(String dataDir);
    private static native void nativeSyncAppsFlat(String flat);
    private static native void nativeSetGridColumns(int cols);
    private static native String nativeDispatchKey(int keyCode);
    private static native String nativeActivateIndex(int index);
    private static native void nativeSwitchTab(int tab);
    private static native void nativeSetAppFilter(int filter);
    private static native void nativeSetSearchQuery(String query);
    private static native int nativeTogglePin(String pkg);
    private static native int nativeToggleFavorite(String id);
    private static native int nativeAddCustomPlatform(String name, String romDir, String extCsv, String emuPkg, String emuName);
    private static native void nativeRemoveCustomPlatform(String id);
    private static native void nativeSetThemeIndex(int idx);
    private static native void nativeSetHideHints(int hide);
    private static native void nativeSetWallpaperMode(int mode);
    private static native void nativeSetBoolOption(int key, int val);
    private static native String nativeGetStorageRoots();
    private static native int nativeExportConfig(String path);
    private static native int nativeImportConfig(String path);
    private static native int[] nativeGetHeader();
    private static native String nativeGetItemsFlat();

    // Rust 原生 OpenGL ES 2.0 GPU 动态壁纸 (Android 4.1 ~ 12)
    private static native int nativeGlesStart(Surface surface, int w, int h);
    private static native void nativeGlesResize(int w, int h);
    private static native void nativeGlesRender(float time, float depth, int bgDark, int bgMid, int glow, int glowBright);
    private static native void nativeGlesStop();

    // Android 4.1~4.4 极老机 / 冷门架构 (MIPS / RISC-V) 纯 Java 兜底持久化
    private static final List<String[]> fbApps = new ArrayList<>();
    private static final List<String> fbPinned = new ArrayList<>();
    private static int fbTab = 0, fbFilter = 0, fbFocus = 0, fbTheme = 0, fbWp = 2, fbCols = 4;
    private static int fbLang = -1, fbOnboarded = 0, fbPixFont = 0, fbSwapAb = 0, fbSideL = 0;
    private static android.content.SharedPreferences fbPrefs = null;

    public static void init(String dataDir) {
        if (NATIVE_AVAILABLE) nativeInit(dataDir);
    }

    public static void initFallbackPrefs(android.content.Context ctx) {
        if (NATIVE_AVAILABLE || ctx == null) return;
        fbPrefs = ctx.getSharedPreferences("pure_deck_fb", android.content.Context.MODE_PRIVATE);
        fbTheme = fbPrefs.getInt("theme", 0);
        fbWp = fbPrefs.getInt("wp", 2);
        fbLang = fbPrefs.getInt("lang", -1);
        fbOnboarded = fbPrefs.getInt("onboarded", 0);
        fbPixFont = fbPrefs.getInt("pixfont", 0);
        fbSwapAb = fbPrefs.getInt("swap_ab", 0);
        fbSideL = fbPrefs.getInt("side_l", 0);
        String pins = fbPrefs.getString("pins", "");
        fbPinned.clear();
        if (pins != null && !pins.isEmpty()) {
            for (String p : pins.split(",")) if (!p.isEmpty()) fbPinned.add(p);
        }
    }

    private static void saveFb() {
        if (fbPrefs == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fbPinned.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(fbPinned.get(i));
        }
        fbPrefs.edit()
                .putInt("theme", fbTheme).putInt("wp", fbWp).putInt("lang", fbLang)
                .putInt("onboarded", fbOnboarded).putInt("pixfont", fbPixFont)
                .putInt("swap_ab", fbSwapAb).putInt("side_l", fbSideL)
                .putString("pins", sb.toString()).apply();
    }

    public static void syncAppsFlat(String flat) {
        if (NATIVE_AVAILABLE) { nativeSyncAppsFlat(flat); return; }
        fbApps.clear();
        if (flat == null || flat.isEmpty()) return;
        for (String rec : flat.split("\u001e")) {
            String[] p = rec.split("\u001f", -1);
            if (p.length >= 4 && !p[0].isEmpty()) fbApps.add(p);
        }
        Collections.sort(fbApps, (a, b) -> a[1].compareToIgnoreCase(b[1]));
    }

    public static void setGridColumns(int cols) {
        fbCols = Math.max(1, cols);
        if (NATIVE_AVAILABLE) nativeSetGridColumns(fbCols);
    }

    public static String dispatchKey(int keyCode) {
        if (NATIVE_AVAILABLE) return nativeDispatchKey(keyCode);
        if (keyCode == 102) { fbTab = (fbTab + 3) % 4; fbFocus = 0; }
        else if (keyCode == 103) { fbTab = (fbTab + 1) % 4; fbFocus = 0; }
        else if (keyCode == 108) { fbTab = 3; fbFocus = 0; }
        else if (keyCode == 4 || keyCode == 97) { fbTab = 0; fbFocus = 0; }
        return "NONE\u001f\u001f\u001f";
    }

    public static String activateIndex(int index) {
        if (NATIVE_AVAILABLE) return nativeActivateIndex(index);
        if (fbTab == 1 && index >= 0 && index < fbApps.size()) {
            return "LAUNCH_APP\u001f" + fbApps.get(index)[0] + "\u001f\u001f";
        }
        return "NONE\u001f\u001f\u001f";
    }

    public static void switchTab(int tab) {
        if (NATIVE_AVAILABLE) nativeSwitchTab(tab); else { fbTab = tab; fbFocus = 0; }
    }

    public static void setAppFilter(int filter) {
        if (NATIVE_AVAILABLE) nativeSetAppFilter(filter); else { fbFilter = filter; fbFocus = 0; }
    }

    public static void setSearchQuery(String query) {
        if (NATIVE_AVAILABLE) nativeSetSearchQuery(query == null ? "" : query);
    }

    public static int togglePin(String pkg) {
        if (NATIVE_AVAILABLE) return nativeTogglePin(pkg);
        if (pkg == null || pkg.isEmpty()) return 0;
        int res;
        if (fbPinned.contains(pkg)) { fbPinned.remove(pkg); res = 0; }
        else { fbPinned.add(pkg); res = 1; }
        saveFb();
        return res;
    }

    public static int toggleFavorite(String id) {
        return NATIVE_AVAILABLE ? nativeToggleFavorite(id) : 0;
    }

    public static int addCustomPlatform(String name, String romDir, String extCsv, String emuPkg, String emuName) {
        return NATIVE_AVAILABLE ? nativeAddCustomPlatform(name, romDir, extCsv, emuPkg, emuName) : 0;
    }

    public static void removeCustomPlatform(String id) {
        if (NATIVE_AVAILABLE) nativeRemoveCustomPlatform(id);
    }

    public static void setThemeIndex(int idx) {
        fbTheme = idx % 5;
        if (NATIVE_AVAILABLE) nativeSetThemeIndex(fbTheme); else saveFb();
    }

    public static void setHideHints(boolean hide) {
        if (NATIVE_AVAILABLE) nativeSetHideHints(hide ? 1 : 0);
    }

    public static void setWallpaperMode(int mode) {
        fbWp = mode % 5;
        if (NATIVE_AVAILABLE) nativeSetWallpaperMode(fbWp); else saveFb();
    }

    // key: 0=swap_ab, 1=show_hw_stats, 2=kiosk_lock, 3=oled_burnin, 4=deadzone_pct, 5=orientation_mode, 6=sidebar_left, 7=lang_index, 8=onboarded, 9=force_pixel_font
    public static void setOption(int key, int val) {
        if (key == 0) fbSwapAb = val != 0 ? 1 : 0;
        else if (key == 6) fbSideL = val != 0 ? 1 : 0;
        else if (key == 7) fbLang = val;
        else if (key == 8) fbOnboarded = val != 0 ? 1 : 0;
        else if (key == 9) fbPixFont = val != 0 ? 1 : 0;
        if (NATIVE_AVAILABLE) nativeSetBoolOption(key, val); else saveFb();
    }

    public static String[] getStorageRoots() {
        if (!NATIVE_AVAILABLE) return new String[]{"/storage/emulated/0"};
        String raw = nativeGetStorageRoots();
        if (raw == null || raw.isEmpty()) return new String[]{"/storage/emulated/0"};
        return raw.split("\u001f");
    }

    public static boolean exportConfig(String path) {
        return NATIVE_AVAILABLE && nativeExportConfig(path) == 1;
    }

    public static boolean importConfig(String path) {
        return NATIVE_AVAILABLE && nativeImportConfig(path) == 1;
    }

    public static int[] getHeader() {
        if (NATIVE_AVAILABLE) {
            int[] h = nativeGetHeader();
            if (h != null && h.length >= 21) return h;
        }
        return new int[]{fbTab, fbFilter, fbFocus, fbTheme, fbWp, 0, 0, fbApps.size(), 0, 0, fbApps.size(), fbSwapAb, 55, 0, 1, 0, 0, fbSideL, fbLang, fbOnboarded, fbPixFont};
    }

    public static String getItemsFlat() {
        if (NATIVE_AVAILABLE) {
            String s = nativeGetItemsFlat();
            return s != null ? s : "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fbApps.size(); i++) {
            if (i > 0) sb.append('\u001e');
            String[] a = fbApps.get(i);
            sb.append(a[0]).append('\u001f').append(a[1]).append('\u001f').append(a[0]).append('\u001f')
              .append(a[0]).append('\u001f').append("1".equals(a[2]) ? "游戏" : "应用").append("\u001f0\u001fapp");
        }
        return sb.toString();
    }

    public static boolean glesStart(Surface surface, int w, int h) {
        return NATIVE_AVAILABLE && surface != null && nativeGlesStart(surface, w, h) == 1;
    }

    public static void glesResize(int w, int h) {
        if (NATIVE_AVAILABLE) nativeGlesResize(w, h);
    }

    public static void glesRender(float time, float depth, int bgDark, int bgMid, int glow, int glowBright) {
        if (NATIVE_AVAILABLE) nativeGlesRender(time, depth, bgDark, bgMid, glow, glowBright);
    }

    public static void glesStop() {
        if (NATIVE_AVAILABLE) nativeGlesStop();
    }
}
