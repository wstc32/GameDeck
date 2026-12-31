package com.pure.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.WallpaperManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.Settings;
import android.util.LruCache;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements LauncherView.Listener {
    private static final int REQ_PICK_IMAGE = 1001;
    private static final int REQ_PICK_VIDEO = 1002;

    private FrameLayout rootContainer;
    private TextureView videoView;
    private SurfaceView glesSurfaceView;
    private MediaPlayer mediaPlayer;
    private Bitmap customWallpaperBmp;

    private LauncherView launcherView;
    private LruCache<String, Bitmap> iconCache;
    private final Map<String, ResolveInfo> resolveMap = new HashMap<>();
    private final Map<String, Long> pkgUpdateStampMap = new ConcurrentHashMap<>();
    private final Set<String> loadingIcons = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final ExecutorService bgPool = Executors.newFixedThreadPool(3);
    private final ExecutorService executor = bgPool;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean rustReady = false;
    private volatile boolean receiverRegistered = false;
    private volatile boolean batteryReceiverRegistered = false;
    private volatile boolean appsDirty = false;
    private volatile String lastSyncedSysWpKey = "";

    // 启动强制先以低配保底档进门，硬件评估达标后无感自动升档
    private volatile boolean lowEndMode = true;
    private long lastStickMoveMs = 0L;
    private boolean isForeground = false;
    // L1 / R1 / R2 按住状态追踪 (R1/R2+↓ 呼出侧边栏，L1+R1 解除纯游戏机锁)
    private boolean l1Held = false;
    private boolean r1Held = false;
    private boolean r2Held = false;
    private boolean r2AxisHeld = false;
    private long lastModifierKeyMs = 0L;
    private volatile boolean safeBootMode = false;
    private long lastTouchInputMs = 0L;

    private int windowBrightnessPct = 70;

    private final Runnable clockTicker = new Runnable() {
        @Override
        public void run() {
            if (isForeground && launcherView != null) {
                bgPool.execute(MainActivity.this::updateBatteryAsync);
                launcherView.invalidate();
                mainHandler.postDelayed(this, 15_000L);
            }
        }
    };

    private final BroadcastReceiver pkgReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // 无论前台还是后台安装/更新/卸载 App，都立刻清该包旧图标缓存并触发同步！
            String pkg = (intent != null && intent.getData() != null) ? intent.getData().getSchemeSpecificPart() : null;
            if (pkg != null && !pkg.isEmpty()) {
                if (iconCache != null) iconCache.remove(pkg);
                loadingIcons.remove(pkg);
                pkgUpdateStampMap.remove(pkg);
            }
            appsDirty = true;
            reloadAppsAsync();
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String act = intent.getAction();
            if (Intent.ACTION_POWER_CONNECTED.equals(act)) {
                if (launcherView != null) launcherView.setBatteryState(-1, true);
                bgPool.execute(MainActivity.this::updateBatteryAsync);
            } else if (Intent.ACTION_POWER_DISCONNECTED.equals(act)) {
                if (launcherView != null) launcherView.setBatteryState(-1, false);
                bgPool.execute(MainActivity.this::updateBatteryAsync);
            } else if (Intent.ACTION_BATTERY_CHANGED.equals(act)) {
                applyBatteryIntentImmediate(intent);
            }
        }
    };

    private void applyBatteryIntentImmediate(Intent bi) {
        if (bi == null || launcherView == null) return;
        int level = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
        int scale = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
        int pct = (level >= 0 && scale > 0) ? (level * 100) / scale : -1;
        int status = bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
        int plugged = bi.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0);
        boolean charging = (plugged != 0)
                || status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
        launcherView.setBatteryState(pct, charging);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Android 14+ 彻底禁用切回桌面时的系统二次弹出动画，配合 resumeWhilePausing 实现无割裂瞬回桌面
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0);
        }
        // Stage 0 (主线程零阻塞、零 I/O、零 JNI、零 IPC): 直接秒出首帧！
        hideSystemUi();
        checkCrashSafeMode(savedInstanceState);

        lowEndMode = true;
        rebuildIconCache();
        rootContainer = new FrameLayout(this);
        launcherView = new LauncherView(this, this, iconCache);
        launcherView.setLowEndMode(true);
        rootContainer.addView(launcherView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(rootContainer);

        // Stage 1 (分布式并行加载 — 首帧提交后立刻启动 3 路并发线程，先加载看得到的，后加载看不到的):
        final String filesPath = getFilesDir().getAbsolutePath();
        // 通道 A: 并行加载 Rust .so、本地配置与 16x16 像素软解字库 -> 立即刷出用户置顶的首页项或首次欢迎页
        bgPool.execute(() -> {
            I18n.loadPixelFont(MainActivity.this);
            RustCore.initFallbackPrefs(MainActivity.this);
            RustCore.init(filesPath);
            rustReady = true;
            mainHandler.post(() -> {
                if (!isFinishing()) {
                    refreshUi();
                    applyOrientationLock();
                    syncWallpaperRuntime();
                }
            });
        });

        // 通道 B: 并行枚举系统应用列表 (不解码任何图标，仅收集元数据)
        bgPool.execute(this::reloadAppsSync);

        // 通道 C: 异步读取电量 + 注册包变更与实时电量/充电广播 + 硬件档位无感升档
        bgPool.execute(() -> {
            updateBatteryAsync();
            mainHandler.postDelayed(() -> {
                if (!isFinishing() && !receiverRegistered) {
                    IntentFilter filter = new IntentFilter();
                    filter.addAction(Intent.ACTION_PACKAGE_ADDED);
                    filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
                    filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
                    filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
                    filter.addDataScheme("package");
                    if (Build.VERSION.SDK_INT >= 33) {
                        registerReceiver(pkgReceiver, filter, Context.RECEIVER_EXPORTED);
                    } else {
                        registerReceiver(pkgReceiver, filter);
                    }
                    receiverRegistered = true;
                }
                if (!isFinishing() && !batteryReceiverRegistered) {
                    IntentFilter bf = new IntentFilter();
                    bf.addAction(Intent.ACTION_BATTERY_CHANGED);
                    bf.addAction(Intent.ACTION_POWER_CONNECTED);
                    bf.addAction(Intent.ACTION_POWER_DISCONNECTED);
                    Intent sticky;
                    if (Build.VERSION.SDK_INT >= 33) {
                        sticky = registerReceiver(batteryReceiver, bf, Context.RECEIVER_EXPORTED);
                    } else {
                        sticky = registerReceiver(batteryReceiver, bf);
                    }
                    batteryReceiverRegistered = true;
                    if (sticky != null) applyBatteryIntentImmediate(sticky);
                }
            }, 150L);
        });

        mainHandler.postDelayed(this::evaluateAndUpgradeHardwareTier, 500L);
        // 稳定运行 6 秒后清零连崩熔断计数
        mainHandler.postDelayed(() -> {
            if (!isFinishing()) {
                getSharedPreferences("gd_guard", MODE_PRIVATE).edit().putInt("crash_streak", 0).apply();
            }
        }, 6000L);
    }

    /** 连崩熔断安全模式：仅在真实未捕获崩溃（非系统配置重建/正常重启）5 秒内连崩 >= 2 次时才进入纯色安全模式 */
    private void checkCrashSafeMode(Bundle savedInstanceState) {
        try {
            final android.content.SharedPreferences sp = getSharedPreferences("gd_guard", MODE_PRIVATE);
            // 注册未捕获异常记录器，仅记录真正崩溃的时间戳
            final Thread.UncaughtExceptionHandler prevHandler = Thread.getDefaultUncaughtExceptionHandler();
            if (!(prevHandler instanceof CrashGuardHandler)) {
                Thread.setDefaultUncaughtExceptionHandler(new CrashGuardHandler(this, prevHandler));
            }
            if (savedInstanceState != null) {
                // 系统配置变更重建（如壁纸取色/分屏/旋转）不是崩溃，直接放行
                return;
            }
            long now = System.currentTimeMillis();
            long lastCrash = sp.getLong("last_crash_ms", 0L);
            int streak = sp.getInt("crash_streak", 0);
            if (lastCrash > 0L && (now - lastCrash) < 8000L && streak >= 2) {
                safeBootMode = true;
                sp.edit().putInt("crash_streak", 0).putLong("last_crash_ms", 0L).apply();
                bgPool.execute(() -> {
                    RustCore.setWallpaperMode(0);
                    RustCore.setOption(5, 0);
                    RustCore.setOption(2, 0);
                });
                mainHandler.post(() -> Toast.makeText(this, "检测到异常重启，已自动进入纯色安全模式", Toast.LENGTH_LONG).show());
            } else if (lastCrash > 0L && (now - lastCrash) >= 8000L) {
                sp.edit().putInt("crash_streak", 0).putLong("last_crash_ms", 0L).apply();
            }
        } catch (Exception ignored) {}
    }

    private static final class CrashGuardHandler implements Thread.UncaughtExceptionHandler {
        private final Context appCtx;
        private final Thread.UncaughtExceptionHandler prev;
        CrashGuardHandler(Context ctx, Thread.UncaughtExceptionHandler prev) {
            this.appCtx = ctx.getApplicationContext();
            this.prev = prev;
        }
        @Override
        public void uncaughtException(Thread t, Throwable e) {
            try {
                android.content.SharedPreferences sp = appCtx.getSharedPreferences("gd_guard", MODE_PRIVATE);
                long now = System.currentTimeMillis();
                long last = sp.getLong("last_crash_ms", 0L);
                int streak = (last > 0L && (now - last) < 8000L) ? (sp.getInt("crash_streak", 0) + 1) : 1;
                sp.edit().putLong("last_crash_ms", now).putInt("crash_streak", streak).commit();
            } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(t, e);
        }
    }

    private void updateBatteryAsync() {
        try {
            int pct = -1;
            boolean charging = false;
            float tempC = -1f;
            Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bi != null) {
                int level = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) pct = (level * 100) / scale;
                int status = bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                int plugged = bi.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0);
                charging = (plugged != 0)
                        || status == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                        || status == android.os.BatteryManager.BATTERY_STATUS_FULL;
                int t10 = bi.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, -1);
                if (t10 > 0) tempC = t10 / 10f;
            }
            String ramStr = "";
            try {
                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    double freeGb = mi.availMem / (1024.0 * 1024.0 * 1024.0);
                    ramStr = String.format(java.util.Locale.US, "可用 %.1fG", freeGb);
                }
            } catch (Exception ignored) {}

            int volPct = 50;
            try {
                AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
                if (audio != null) {
                    int maxV = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                    volPct = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / maxV;
                }
            } catch (Exception ignored) {}

            // 优先读取真实 CPU/SoC 温度，读不到则回退电池温度，并明确标注“CPU”或“电池”绝不与气温混淆
            String tempStr = "";
            float cpuTemp = readCpuTempCelsius();
            if (cpuTemp > 10f && cpuTemp < 115f) {
                tempStr = String.format(java.util.Locale.US, "CPU %.0f°C  ", cpuTemp);
            } else if (tempC > 0f) {
                tempStr = String.format(java.util.Locale.US, "电池 %.0f°C  ", tempC);
            }

            final int fPct = pct;
            final boolean fCharging = charging;
            final String hw = tempStr + ramStr;
            final int fVol = volPct;
            mainHandler.post(() -> {
                if (launcherView != null) {
                    launcherView.setBatteryState(fPct, fCharging);
                    launcherView.setHwStats(hw, windowBrightnessPct, fVol);
                }
            });
        } catch (Exception ignored) {}
    }

    private static float readCpuTempCelsius() {
        String[] paths = {
                "/sys/class/thermal/thermal_zone0/temp",
                "/sys/class/thermal/thermal_zone1/temp",
                "/sys/devices/virtual/thermal/thermal_zone0/temp"
        };
        for (String p : paths) {
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(p))) {
                String line = br.readLine();
                if (line != null) {
                    float v = Float.parseFloat(line.trim());
                    if (v > 1000f) v /= 1000f;
                    else if (v > 200f) v /= 10f;
                    if (v > 10f && v < 115f) return v;
                }
            } catch (Exception ignored) {}
        }
        return -1f;
    }

    private void applyOrientationLock() {
        if (!rustReady) return;
        // 平板分屏 / 自由小窗模式 或 极小屏儿童手表 (短边 < 280dp) 不强锁横屏，尊重自然方向
        if (Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode()) return;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        if (Math.min(dm.widthPixels, dm.heightPixels) / Math.max(0.5f, dm.density) < 280f) return;
        int[] hdr = RustCore.getHeader();
        int mode = hdr.length >= 14 ? hdr[13] : 0;
        int req = mode == 1 ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : (mode == 2 ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        if (getRequestedOrientation() != req) {
            setRequestedOrientation(req);
        }
    }

    private void evaluateAndUpgradeHardwareTier() {
        if (isFinishing() || isDestroyed() || safeBootMode) return;
        boolean canUpgrade = false;
        try {
            int cores = Runtime.getRuntime().availableProcessors();
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (Build.VERSION.SDK_INT >= 23 && cores >= 4 && am != null) {
                boolean lowRam = am.isLowRamDevice();
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (!lowRam && mi.totalMem > 2_400_000_000L) {
                    canUpgrade = true;
                }
            }
        } catch (Exception ignored) {
        }

        if (canUpgrade && lowEndMode) {
            lowEndMode = false;
            rebuildIconCache();
            if (launcherView != null) {
                launcherView.setLowEndMode(false);
            }
        }
    }

    private void rebuildIconCache() {
        int maxEntries = lowEndMode ? 72 : 180;
        LruCache<String, Bitmap> next = new LruCache<>(maxEntries);
        // 硬件档位无感升档时无损保留已解码图标，彻底杜绝 500ms 时整屏图标闪一下！
        if (iconCache != null) {
            for (Map.Entry<String, Bitmap> entry : iconCache.snapshot().entrySet()) {
                if (entry.getValue() != null && !entry.getValue().isRecycled()) {
                    next.put(entry.getKey(), entry.getValue());
                }
            }
        }
        iconCache = next;
        if (launcherView != null) launcherView.setIconCache(iconCache);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        overridePendingTransition(0, 0);
        hideSystemUi();
        if (launcherView != null) {
            launcherView.closeSidebar();
            launcherView.closeMenu();
            launcherView.closeShortcutPicker();
        }
        if (rustReady && intent != null && intent.hasCategory(Intent.CATEGORY_HOME)) {
            int[] hdr = RustCore.getHeader();
            if (hdr != null && hdr.length > 0 && hdr[0] != 0) {
                RustCore.switchTab(0);
            }
            refreshUi();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isForeground = true;
        hideSystemUi();
        if (launcherView != null) {
            launcherView.setDefaultHomeStatus(isDefaultHomeLauncher());
        }
        if (rustReady) {
            refreshUi();
            syncWallpaperRuntime();
            // 每次回到桌面异步静默核对一次已装应用与更新时间戳，彻底杜绝后台新装 App 不显示或更新后图标不同步！
            appsDirty = false;
            reloadAppsAsync();
            bgPool.execute(this::updateBatteryAsync);
        }
        if (launcherView != null) launcherView.setAnimationActive(true);
        mainHandler.removeCallbacks(clockTicker);
        mainHandler.postDelayed(clockTicker, 30_000L);
    }

    private boolean isDefaultHomeLauncher() {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            // 锁屏解锁或关闭系统弹窗后自动恢复沉浸全屏，防止虚拟导航栏复活挡底栏
            hideSystemUi();
        } else {
            // 失去焦点时立即复位修饰键，防止蓝牙断连或切屏导致 R1/L1 粘连
            l1Held = false; r1Held = false; r2Held = false; r2AxisHeld = false;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        l1Held = false; r1Held = false; r2Held = false; r2AxisHeld = false;
        if (launcherView != null) {
            launcherView.closeSidebar(); // 切入游戏瞬间收起侧边栏，绝不粘游戏
            launcherView.closeShortcutPicker();
            launcherView.setAnimationActive(false);
        }
        releaseVideoWallpaper();
        releaseGlesWallpaper();
    }

    @Override
    protected void onStop() {
        super.onStop();
        isForeground = false;
        if (launcherView != null) launcherView.setAnimationActive(false);
        releaseVideoWallpaper();
        releaseGlesWallpaper();
        mainHandler.removeCallbacks(clockTicker);
        // 仅在系统显式触发 onTrimMemory / onLowMemory 时回收图标缓存与图片壁纸，
        // 避免每次切后台都暴力 GC 与清空图标导致上滑回桌面瞬间闪空白！
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            releaseImageWallpaper();
            purgeMemoryForGame();
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        // 系统告急时自动回落低配档并停止视频壁纸保命
        lowEndMode = true;
        releaseVideoWallpaper();
        if (launcherView != null) launcherView.setLowEndMode(true);
        purgeMemoryForGame();
    }

    @Override
    public void onBackPressed() {
        // 设为默认桌面后，首页按返回键绝不 finish() 退出导致黑屏重建
        if (launcherView != null && (launcherView.isWelcomeOpen() || launcherView.isLangPickerOpen())) {
            launcherView.handleWelcomeOrLangKey(KeyEvent.KEYCODE_BACK);
            return;
        }
        if (launcherView != null && launcherView.isPickerOpen()) {
            launcherView.closeShortcutPicker();
            return;
        }
        if (launcherView != null && launcherView.isSidebarOpen()) {
            launcherView.closeSidebar();
            return;
        }
        if (launcherView != null && launcherView.isMenuOpen()) {
            launcherView.closeMenu();
            return;
        }
        if (rustReady) {
            executeAction(RustCore.dispatchKey(KeyEvent.KEYCODE_BACK));
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        lastTouchInputMs = System.currentTimeMillis();
        return super.dispatchTouchEvent(ev);
    }

    private void purgeMemoryForGame() {
        loadingIcons.clear();
        if (iconCache != null) iconCache.evictAll();
        System.gc();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        isForeground = false;
        mainHandler.removeCallbacks(clockTicker);
        purgeMemoryForGame();
        if (receiverRegistered) {
            try { unregisterReceiver(pkgReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
        if (batteryReceiverRegistered) {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
            batteryReceiverRegistered = false;
        }
        executor.shutdownNow();
    }

    private void hideSystemUi() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            );
        }
    }

    private void reloadAppsAsync() {
        bgPool.execute(this::reloadAppsSync);
    }

    private void reloadAppsSync() {
            PackageManager pm = getPackageManager();
            Intent query = new Intent(Intent.ACTION_MAIN, null);
            query.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);

            StringBuilder flat = new StringBuilder(resolved.size() * 48);
            String selfPkg = getPackageName();
            Map<String, ResolveInfo> newMap = new HashMap<>();
            boolean anyIconInvalidated = false;
            for (ResolveInfo ri : resolved) {
                try {
                    String pkg = ri.activityInfo.packageName;
                    if (selfPkg.equals(pkg)) continue;
                    newMap.put(pkg, ri);

                    ApplicationInfo ai = ri.activityInfo.applicationInfo;
                    // 检测 APK 源路径与修改时间戳：App 后台更新换图标后自动清掉旧图标缓存！
                    long stamp = 0L;
                    if (ai != null && ai.sourceDir != null) {
                        stamp = new File(ai.sourceDir).lastModified() ^ (long) ai.sourceDir.hashCode();
                    }
                    Long prevStamp = pkgUpdateStampMap.put(pkg, stamp);
                    if (prevStamp != null && prevStamp.longValue() != stamp) {
                        if (iconCache != null) iconCache.remove(pkg);
                        loadingIcons.remove(pkg);
                        anyIconInvalidated = true;
                    }

                    CharSequence lbl = ri.loadLabel(pm);
                    String label = lbl != null ? lbl.toString().replace('\u001f', ' ').replace('\u001e', ' ') : pkg;
                    boolean isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    boolean isGame = false;
                    if (Build.VERSION.SDK_INT >= 21) isGame = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
                    if (!isGame && Build.VERSION.SDK_INT >= 26) isGame = (ai.category == ApplicationInfo.CATEGORY_GAME);

                    if (flat.length() > 0) flat.append('\u001e');
                    flat.append(pkg).append('\u001f').append(label).append('\u001f')
                        .append(isGame ? '1' : '0').append('\u001f').append(isSystem ? '1' : '0');
                } catch (Exception ignored) {}
            }

            synchronized (resolveMap) {
                resolveMap.clear();
                resolveMap.putAll(newMap);
            }

            for (int w = 0; w < 100 && !rustReady; w++) {
                try { Thread.sleep(5); } catch (InterruptedException ignored) { break; }
            }
            if (rustReady) {
                RustCore.syncAppsFlat(flat.toString());
                final boolean needIconNotify = anyIconInvalidated;
                mainHandler.post(() -> {
                    if (!isFinishing()) {
                        refreshUi();
                        if (needIconNotify && launcherView != null) launcherView.notifyIconLoaded();
                    }
                });
            }
    }

    @Override
    public void onColumnsAdapted(int cols) {
        RustCore.setGridColumns(cols);
    }

    @Override
    public void onRequestIcon(final String pkg) {
        if (pkg == null || pkg.isEmpty() || !isForeground) return;
        if (iconCache.get(pkg) != null || !loadingIcons.add(pkg)) return;

        float uiS = launcherView != null ? launcherView.getUiScale() : 1.0f;
        // 极限自适应图标分辨率：儿童手表 48px 极省内存，手机 112px，4K/8K 巨幕自动 256px 超清无马赛克
        final int iconPx = lowEndMode ? Math.max(48, Math.min(96, (int) (64 * uiS)))
                : Math.max(64, Math.min(256, (int) (112 * uiS)));

        executor.execute(() -> {
            try {
                if (!isForeground) return;
                Bitmap bmp = loadAppIcon(pkg, iconPx);
                if (bmp != null && isForeground) {
                    iconCache.put(pkg, bmp);
                    mainHandler.post(() -> {
                        // 合并重绘至下一个 VSync，杜绝连续 20 次 invalidate 引起抽屉卡顿！
                        if (isForeground && launcherView != null) launcherView.notifyIconLoaded();
                    });
                }
            } catch (Throwable ignored) {
                // 捕获 OOM 与坏 VectorDrawable 异常，绝不拖垮整个图标线程池
            } finally {
                loadingIcons.remove(pkg);
            }
        });
    }

    private Bitmap loadAppIcon(String pkg, int iconPx) {
        // 0. 本地离线 ROM 封面图直出 (cover:///path/to/cover.png)
        if (pkg.startsWith("cover://")) {
            try {
                String path = pkg.substring(8);
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, opts);
                int sample = 1;
                while ((opts.outWidth / sample) > iconPx * 2) sample *= 2;
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = sample;
                Bitmap b = BitmapFactory.decodeFile(path, opts);
                if (b != null) return b;
            } catch (Exception ignored) {}
            return null;
        }
        // 1. 若用户在 /storage/emulated/0/PureDeck/icons/ 放了自定义覆盖图标则优先加载 (自动降采样防 OOM)
        try {
            File ext = new File(Environment.getExternalStorageDirectory(), "PureDeck/icons/" + pkg + ".png");
            if (ext.isFile()) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(ext.getAbsolutePath(), opts);
                int sample = 1;
                while ((opts.outWidth / sample) > iconPx * 2) sample *= 2;
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = sample;
                Bitmap b = BitmapFactory.decodeFile(ext.getAbsolutePath(), opts);
                if (b != null) return b;
            }
        } catch (Throwable ignored) {}

        // 2. 强制优先提取 APK 内最高密度 (XXXHDPI / 640dpi) 原生图标，解决平板/电视默认只加载低清 hdpi 图标的问题
        ResolveInfo ri;
        synchronized (resolveMap) { ri = resolveMap.get(pkg); }
        if (ri == null) return null;
        try {
            PackageManager pm = getPackageManager();
            Drawable d = loadHighestDensityIcon(pm, ri);
            return drawableToBitmap(d, iconPx);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Drawable loadHighestDensityIcon(PackageManager pm, ResolveInfo ri) {
        try {
            int iconRes = ri.getIconResource();
            if (iconRes != 0 && ri.activityInfo != null && ri.activityInfo.applicationInfo != null) {
                android.content.res.Resources res = pm.getResourcesForApplication(ri.activityInfo.applicationInfo);
                if (Build.VERSION.SDK_INT >= 21) {
                    Drawable hi = res.getDrawableForDensity(iconRes, android.util.DisplayMetrics.DENSITY_XXXHIGH, null);
                    if (hi != null) return hi;
                } else {
                    @SuppressWarnings("deprecation")
                    Drawable hi = res.getDrawableForDensity(iconRes, android.util.DisplayMetrics.DENSITY_XXHIGH);
                    if (hi != null) return hi;
                }
            }
        } catch (Throwable ignored) {}
        return ri.loadIcon(pm);
    }

    private static Bitmap drawableToBitmap(Drawable d, int size) {
        if (d == null) return null;
        int iw = d.getIntrinsicWidth();
        int ih = d.getIntrinsicHeight();
        boolean isRasterLowRes = (d instanceof android.graphics.drawable.BitmapDrawable)
                && iw > 0 && ih > 0 && Math.max(iw, ih) < (int) (size * 0.65f);

        // 先绘制到临时画布以便精确检测是否为异形/透明镂空图标
        Bitmap raw = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas rc = new Canvas(raw);
        if (Build.VERSION.SDK_INT >= 26 && d instanceof android.graphics.drawable.AdaptiveIconDrawable) {
            // Android 8+ 自适应图标：直接满格绘制背景 + 前景，零白边
            d.setBounds(0, 0, size, size);
            d.draw(rc);
        } else if (isRasterLowRes) {
            Bitmap src = ((android.graphics.drawable.BitmapDrawable) d).getBitmap();
            int bgCol = extractSoftBackdropColor(src);
            android.graphics.Paint bp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            bp.setColor(bgCol);
            rc.drawRect(0, 0, size, size, bp);
            int maxDraw = Math.min((int) (size * 0.78f), (int) (Math.max(iw, ih) * 1.45f));
            int drawW = Math.max(24, maxDraw);
            int drawH = Math.max(24, (int) (drawW * ((float) ih / Math.max(1, iw))));
            if (drawH > maxDraw) {
                drawH = maxDraw;
                drawW = Math.max(24, (int) (drawH * ((float) iw / Math.max(1, ih))));
            }
            d.setBounds((size - drawW) / 2, (size - drawH) / 2, (size + drawW) / 2, (size + drawH) / 2);
            d.setFilterBitmap(true);
            d.draw(rc);
        } else {
            d.setBounds(0, 0, size, size);
            d.draw(rc);
        }

        // 检测边缘透明像素比例：若是不规则异形/圆形/镂空图标，自动衬托柔和协调底色并居中缩放，彻底整齐划一
        boolean irregular = hasTransparentPerimeter(raw);
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas oc = new Canvas(out);
        float radius = size * 0.22f;
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(new android.graphics.RectF(0, 0, size, size), radius, radius, android.graphics.Path.Direction.CW);
        oc.clipPath(clip);

        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
        if (irregular) {
            int bg = extractSoftBackdropColor(raw);
            p.setColor(bg);
            oc.drawRect(0, 0, size, size, p);
            float pad = size * 0.11f;
            oc.drawBitmap(raw, null, new android.graphics.RectF(pad, pad, size - pad, size - pad), p);
        } else {
            oc.drawBitmap(raw, 0, 0, p);
        }
        raw.recycle();
        return out;
    }

    /** 采样图标四周边缘，识别圆形/异形/透明镂空图标 */
    private static boolean hasTransparentPerimeter(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w < 8 || h < 8) return false;
        int transparent = 0, total = 0;
        int m = Math.max(1, w / 16);
        int[] xs = {m, w / 4, w / 2, (w * 3) / 4, w - 1 - m};
        int[] ys = {m, h / 4, h / 2, (h * 3) / 4, h - 1 - m};
        for (int x : xs) {
            total += 2;
            if (((bmp.getPixel(x, m) >>> 24) & 0xFF) < 200) transparent++;
            if (((bmp.getPixel(x, h - 1 - m) >>> 24) & 0xFF) < 200) transparent++;
        }
        for (int y : ys) {
            total += 2;
            if (((bmp.getPixel(m, y) >>> 24) & 0xFF) < 200) transparent++;
            if (((bmp.getPixel(w - 1 - m, y) >>> 24) & 0xFF) < 200) transparent++;
        }
        return transparent * 4 >= total; // 边缘 >= 25% 透明即判定为不规则/异形图标
    }

    private static int extractSoftBackdropColor(Bitmap src) {
        if (src == null || src.isRecycled()) return 0xFF182235;
        try {
            int w = src.getWidth(), h = src.getHeight();
            long rSum = 0, gSum = 0, bSum = 0, cnt = 0;
            int stepX = Math.max(1, w / 8), stepY = Math.max(1, h / 8);
            for (int y = 0; y < h; y += stepY) {
                for (int x = 0; x < w; x += stepX) {
                    int px = src.getPixel(x, y);
                    if (((px >>> 24) & 0xFF) < 120) continue;
                    rSum += (px >> 16) & 0xFF;
                    gSum += (px >> 8) & 0xFF;
                    bSum += px & 0xFF;
                    cnt++;
                }
            }
            if (cnt == 0) return 0xFF182235;
            // 降亮度 38% 形成高级柔和深色衬底，突出前景原图标清晰边缘
            int r = (int) ((rSum / cnt) * 0.42f);
            int g = (int) ((gSum / cnt) * 0.42f);
            int b = (int) ((bSum / cnt) * 0.42f);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        } catch (Throwable ignored) {
            return 0xFF182235;
        }
    }

    private void refreshUi() {
        if (!rustReady || launcherView == null) return;
        launcherView.updateStateCompact(RustCore.getHeader(), RustCore.getItemsFlat());
    }

    private void executeAction(String cmdFlat) {
        refreshUi();
        if (cmdFlat == null || cmdFlat.isEmpty()) return;
        String[] parts = cmdFlat.split("\u001f", -1);
        String kind = parts.length > 0 ? parts[0] : "NONE";
        String p1 = parts.length > 1 ? parts[1] : "";
        String p2 = parts.length > 2 ? parts[2] : "";
        String msg = parts.length > 3 ? parts[3] : "";
        switch (kind) {
            case "LAUNCH_APP":
                launchAppDirect(p1);
                break;
            case "ADD_HOME_APP":
                showAddHomeAppDialog();
                break;
            case "ADD_CUSTOM_EMU":
                showAddCustomEmuDialog();
                break;
            case "OPEN_SEARCH":
                onSearchClick();
                break;
            case "LAUNCH_EMU": {
                Intent it = new Intent(Intent.ACTION_VIEW);
                it.setPackage(p1);
                if (!p2.isEmpty()) {
                    it.setData(Uri.parse("file://" + p2));
                    it.putExtra("ROM", p2);
                }
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                purgeMemoryForGame();
                try {
                    startActivity(it);
                } catch (Exception ex) {
                    Intent fallback = getPackageManager().getLaunchIntentForPackage(p1);
                    if (fallback != null) startActivity(fallback);
                    else Toast.makeText(this, "启动模拟器失败: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                }
                break;
            }
            case "RESCAN":
                reloadAppsAsync();
                if (!msg.isEmpty()) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                break;
            case "RELOAD_ICONS":
                rebuildIconCache();
                refreshUi();
                if (!msg.isEmpty()) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                break;
            case "TOAST":
                if (!msg.isEmpty()) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                break;
            default:
                break;
        }
    }

    /**
     * 使用标准桌面专用的 LauncherApps.startMainActivity 拉起应用，
     * 绕过 MIUI / HyperOS / 国产 ROM 的“链式启动拦截弹窗”，API 16~20 自动降级为显式 ComponentName 启动。
     */
    private void launchAppDirect(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        ResolveInfo ri;
        synchronized (resolveMap) {
            ri = resolveMap.get(pkg);
        }
        purgeMemoryForGame();

        if (Build.VERSION.SDK_INT >= 21 && ri != null && ri.activityInfo != null) {
            try {
                LauncherApps la = (LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (la != null) {
                    ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                    la.startMainActivity(cn, Process.myUserHandle(), null, null);
                    return;
                }
            } catch (Exception ignored) {
            }
        }

        try {
            Intent launch;
            if (ri != null && ri.activityInfo != null) {
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            } else {
                launch = getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                }
            }
            if (launch != null) {
                startActivity(launch);
            } else {
                Toast.makeText(this, "无法启动应用: " + pkg, Toast.LENGTH_SHORT).show();
            }
        } catch (Exception ex) {
            Toast.makeText(this, "启动失败: " + ex.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private static boolean isStreamingApp(String pkg, String label) {
        String s = (pkg + " " + label).toLowerCase();
        return s.contains("moonlight") || s.contains("artemis") || s.contains("sunshine")
                || s.contains("limelight") || s.contains("steam") || s.contains("psplay")
                || s.contains("chiaki") || s.contains("parsec") || s.contains("微笑远程");
    }

    private void showAddHomeAppDialog() {
        if (launcherView == null) return;
        // 读取当前已置顶包集合，直接喂给优雅侧滑「编辑快捷方式」面板 (支持真图标 + 连续多选 + 串流置顶)
        java.util.Set<String> pinnedSet = new java.util.HashSet<>();
        String curHome = RustCore.getItemsFlat();
        if (!curHome.isEmpty()) {
            for (String rec : curHome.split("\u001e")) {
                String[] p = rec.split("\u001f", -1);
                if (p.length >= 7 && "app".equals(p[6])) pinnedSet.add(p[3]);
            }
        }

        List<LauncherView.UiItem> all = new ArrayList<>();
        PackageManager pm = getPackageManager();
        synchronized (resolveMap) {
            List<Map.Entry<String, ResolveInfo>> list = new ArrayList<>(resolveMap.entrySet());
            Collections.sort(list, (a, b) -> {
                String la = String.valueOf(a.getValue().loadLabel(pm));
                String lb = String.valueOf(b.getValue().loadLabel(pm));
                boolean sa = isStreamingApp(a.getKey(), la);
                boolean sb = isStreamingApp(b.getKey(), lb);
                if (sa != sb) return sa ? -1 : 1;
                return la.compareToIgnoreCase(lb);
            });
            for (Map.Entry<String, ResolveInfo> entry : list) {
                String pkg = entry.getKey();
                CharSequence l = entry.getValue().loadLabel(pm);
                String lbl = l != null ? l.toString() : pkg;
                LauncherView.UiItem it = new LauncherView.UiItem();
                it.id = pkg;
                it.pkg = pkg;
                it.title = isStreamingApp(pkg, lbl) ? ("[串流] " + lbl) : lbl;
                it.subtitle = pkg;
                it.badge = "";
                it.type = "app";
                it.pinned = pinnedSet.contains(pkg);
                all.add(it);
            }
        }
        if (all.isEmpty()) {
            Toast.makeText(this, "正在扫描应用列表，请稍候...", Toast.LENGTH_SHORT).show();
            return;
        }
        launcherView.openShortcutPicker(all);
    }

    private void showAddCustomEmuDialog() {
        ensureAllFilesPermissionIfNeeded();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, pad / 2);

        final EditText etName = new EditText(this);
        etName.setHint("平台名称 (例如: PSP / Switch / GBA)");
        box.addView(etName);

        final EditText etDir = new EditText(this);
        etDir.setHint("本地/TF卡 ROM 目录");
        etDir.setText("/storage/emulated/0/Roms/");
        box.addView(etDir);

        final Button btnPickRoot = new Button(this);
        btnPickRoot.setText("选择内置存储 / 外置 TF 卡目录");
        btnPickRoot.setOnClickListener(v -> {
            final String[] roots = RustCore.getStorageRoots();
            new AlertDialog.Builder(this)
                    .setTitle("检测到以下本地/外置 TF 卡")
                    .setItems(roots, (d, which) -> etDir.setText(roots[which] + "/Roms/"))
                    .show();
        });
        box.addView(btnPickRoot);

        final EditText etExt = new EditText(this);
        etExt.setHint("文件后缀逗号分隔 (例如: iso,cso，留空扫全部)");
        box.addView(etExt);

        final String[] pickedPkg = {""};
        final String[] pickedName = {"未选择"};
        final Button btnPick = new Button(this);
        btnPick.setText("选择本机已装模拟器 App (必选)");
        btnPick.setOnClickListener(v -> {
            List<String> labels = new ArrayList<>();
            List<String> pkgs = new ArrayList<>();
            PackageManager pm = getPackageManager();
            synchronized (resolveMap) {
                for (Map.Entry<String, ResolveInfo> entry : resolveMap.entrySet()) {
                    pkgs.add(entry.getKey());
                    CharSequence l = entry.getValue().loadLabel(pm);
                    labels.add((l != null ? l.toString() : entry.getKey()) + " (" + entry.getKey() + ")");
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle("选择要绑定的本机模拟器")
                    .setItems(labels.toArray(new String[0]), (d, which) -> {
                        pickedPkg[0] = pkgs.get(which);
                        String rawLbl = labels.get(which);
                        int pIdx = rawLbl.indexOf(" (");
                        pickedName[0] = pIdx > 0 ? rawLbl.substring(0, pIdx) : rawLbl;
                        btnPick.setText("已绑定: " + pickedName[0]);
                    })
                    .show();
        });
        box.addView(btnPick);

        new AlertDialog.Builder(this)
                .setTitle("添加自定义模拟器平台")
                .setView(box)
                .setPositiveButton("保存并扫描", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String dir = etDir.getText().toString().trim();
                    String ext = etExt.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "请填写平台名称", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int cnt = RustCore.addCustomPlatform(name, dir, ext, pickedPkg[0], pickedName[0]);
                    refreshUi();
                    Toast.makeText(this, "已添加 " + name + "，共发现 " + cnt + " 个 ROM", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_L1) l1Held = false;
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R1) r1Held = false;
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) r2Held = false;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (launcherView != null) launcherView.noteUserInteraction();
        long keyNow = System.currentTimeMillis();
        // 蓝牙手柄断连防粘连：修饰键按住超过 3.5 秒自动超时复位
        if ((l1Held || r1Held || r2Held) && (keyNow - lastModifierKeyMs > 3500L)) {
            l1Held = false; r1Held = false; r2Held = false;
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_L1) { l1Held = true; lastModifierKeyMs = keyNow; }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R1) { r1Held = true; lastModifierKeyMs = keyNow; }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R2) { r2Held = true; lastModifierKeyMs = keyNow; }
        // 兼容外接键盘与红外遥控器按键归一化
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) keyCode = KeyEvent.KEYCODE_BACK;
        else if (keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) keyCode = KeyEvent.KEYCODE_DPAD_CENTER;

        // 纯游戏机锁防死锁：手柄同时按 L1 + R1 秒解锁 (无触屏电视/底座也能解！)
        if (launcherView != null && launcherView.isKioskLocked() && l1Held && r1Held) {
            onOptionChange(2, 0);
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            bgPool.execute(this::updateBatteryAsync);
            return super.onKeyDown(keyCode, event);
        }
        // 首次欢迎引导页 / 语言切换弹窗激活时，优先接管手柄方向与 A/B 按键
        if (launcherView != null && (launcherView.isWelcomeOpen() || launcherView.isLangPickerOpen())) {
            if (launcherView.handleWelcomeOrLangKey(keyCode)) return true;
        }
        // 在「手柄调试」页时，拦截所有非系统返回键并实时展示原始 KeyCode 与按键名
        if (launcherView != null && launcherView.isGamepadDebugActive()) {
            String devName = event.getDevice() != null ? event.getDevice().getName() : "未知控制器";
            launcherView.updateGamepadKey(devName, keyCode, KeyEvent.keyCodeToString(keyCode));
            if (keyCode != KeyEvent.KEYCODE_BACK) {
                return true;
            }
        }
        // 组合键: R1 或 R2 + 十字键下 -> 呼出/收起桌内快捷侧边栏
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && (r1Held || r2Held || r2AxisHeld) && launcherView != null) {
            launcherView.toggleSidebar();
            return true;
        }
        // 「编辑快捷方式」侧滑面板打开时优先消费手柄按键
        if (launcherView != null && launcherView.isPickerOpen()) {
            return launcherView.handlePickerKey(keyCode);
        }
        // 侧边栏打开时优先由侧边栏消费手柄方向与确认/返回键
        if (launcherView != null && launcherView.isSidebarOpen()) {
            return launcherView.handleSidebarKey(keyCode);
        }
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) {
            if (launcherView != null && !launcherView.isKioskLocked()) launcherView.toggleMenu();
            return true;
        }
        if (launcherView.isMenuOpen() && (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_BUTTON_B)) {
            launcherView.closeMenu();
            return true;
        }
        executeAction(RustCore.dispatchKey(keyCode));
        return true;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        // 支持 Android-x86 / 电视盒子 / 平板外接鼠标滚轮滚动列表
        if ((event.getSource() & InputDevice.SOURCE_CLASS_POINTER) != 0
                && event.getAction() == MotionEvent.ACTION_SCROLL && launcherView != null) {
            float vs = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (Math.abs(vs) > 0.01f) {
                launcherView.handleMouseWheelScroll(vs);
                return true;
            }
        }
        if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && event.getAction() == MotionEvent.ACTION_MOVE) {
            if (launcherView != null) launcherView.noteUserInteraction();
            float x = event.getAxisValue(MotionEvent.AXIS_X);
            float y = event.getAxisValue(MotionEvent.AXIS_Y);
            float rx = event.getAxisValue(MotionEvent.AXIS_Z);
            float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            float l2 = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
            float r2 = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
            float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
            float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            r2AxisHeld = (r2 > 0.45f);

            if (launcherView != null && launcherView.isGamepadDebugActive()) {
                String devName = event.getDevice() != null ? event.getDevice().getName() : "手柄控制器";
                launcherView.updateGamepadAxes(devName, x, y, rx, ry, l2, r2);
                return true;
            }

            long now = System.currentTimeMillis();
            // 触屏操作后 500ms 屏蔽漂移摇杆轴输入，确保手指随时能点开设置调死区
            if (now - lastTouchInputMs < 500L) return true;
            if (now - lastStickMoveMs < 140) return true;
            float dz = launcherView != null ? (launcherView.getDeadzonePct() / 100f) : 0.55f;
            float dx = Math.abs(hx) > 0.5f ? hx : x;
            float dy = Math.abs(hy) > 0.5f ? hy : y;

            // 兼容十字键映射在 AXIS_HAT_Y 的手柄: R1/R2 + HAT_DOWN 同样触发侧边栏！
            if (hy > 0.55f && (r1Held || r2Held || r2AxisHeld) && launcherView != null) {
                lastStickMoveMs = now + 180;
                launcherView.toggleSidebar();
                return true;
            }

            int key = 0;
            if (dx < -dz) key = KeyEvent.KEYCODE_DPAD_LEFT;
            else if (dx > dz) key = KeyEvent.KEYCODE_DPAD_RIGHT;
            else if (dy < -dz) key = KeyEvent.KEYCODE_DPAD_UP;
            else if (dy > dz) key = KeyEvent.KEYCODE_DPAD_DOWN;

            if (key != 0) {
                lastStickMoveMs = now;
                if (launcherView != null && (launcherView.isWelcomeOpen() || launcherView.isLangPickerOpen())) {
                    launcherView.handleWelcomeOrLangKey(key);
                } else if (launcherView != null && launcherView.isPickerOpen()) {
                    launcherView.handlePickerKey(key);
                } else if (launcherView != null && launcherView.isSidebarOpen()) {
                    launcherView.handleSidebarKey(key);
                } else {
                    executeAction(RustCore.dispatchKey(key));
                }
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public void onTabClick(int tab) { RustCore.switchTab(tab); refreshUi(); }

    @Override
    public void onFilterClick(int filter) { RustCore.setAppFilter(filter); refreshUi(); }

    @Override
    public void onRefreshClick() {
        reloadAppsAsync();
        Toast.makeText(this, "已刷新本地应用", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onOptionChange(int key, int val) {
        RustCore.setOption(key, val);
        refreshUi();
        if (key == 5) applyOrientationLock();
        if (key == 2) {
            int[] hdr = RustCore.getHeader();
            boolean locked = hdr.length >= 16 && hdr[15] != 0;
            if (val == 1 && !locked) {
                Toast.makeText(this, "请先在首页点击 + 添加至少 1 个游戏，再开启游戏机锁", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, locked ? "已开启纯游戏机锁 (点左下角或按 L1+R1 解锁)" : "已解除游戏机锁", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onAdjustBrightness(int deltaPct) {
        windowBrightnessPct = Math.max(10, Math.min(100, windowBrightnessPct + deltaPct));
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = windowBrightnessPct / 100f;
        getWindow().setAttributes(lp);
        bgPool.execute(this::updateBatteryAsync);
    }

    @Override
    public void onAdjustVolume(int deltaPct) {
        try {
            AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (audio != null) {
                int maxV = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                int curV = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                int step = Math.max(1, Math.round(maxV * Math.abs(deltaPct) / 100f));
                int nextV = Math.max(0, Math.min(maxV, curV + (deltaPct > 0 ? step : -step)));
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, nextV, 0);
            }
        } catch (Exception ignored) {}
        bgPool.execute(this::updateBatteryAsync);
    }

    @Override
    public void onCleanBackgroundRam() {
        bgPool.execute(() -> {
            long before = 0, after = 0;
            try {
                ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    before = mi.availMem;
                    String self = getPackageName();
                    synchronized (resolveMap) {
                        for (String pkg : resolveMap.keySet()) {
                            if (!self.equals(pkg)) {
                                try { am.killBackgroundProcesses(pkg); } catch (Exception ignored) {}
                            }
                        }
                    }
                    System.gc();
                    Thread.sleep(250);
                    am.getMemoryInfo(mi);
                    after = mi.availMem;
                }
            } catch (Exception ignored) {}
            final long freedMb = Math.max(0L, (after - before) / (1024L * 1024L));
            updateBatteryAsync();
            mainHandler.post(() -> Toast.makeText(this,
                    freedMb > 0 ? ("已释放约 " + freedMb + " MB 后台内存") : "后台内存已是最佳状态",
                    Toast.LENGTH_SHORT).show());
        });
    }

    @Override
    public void onExportBackup() {
        String path = new File(Environment.getExternalStorageDirectory(), "PureDeck/backup.cfg").getAbsolutePath();
        boolean ok = RustCore.exportConfig(path);
        Toast.makeText(this, ok ? ("已备份至 " + path) : "导出失败，请检查存储权限", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onImportBackup() {
        String path = new File(Environment.getExternalStorageDirectory(), "PureDeck/backup.cfg").getAbsolutePath();
        boolean ok = RustCore.importConfig(path);
        if (ok) {
            refreshUi();
            applyOrientationLock();
            syncWallpaperRuntime();
            Toast.makeText(this, "已从备份恢复全部配置", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "未找到备份文件: " + path, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onThemeDotClick(int themeIndex) { RustCore.setThemeIndex(themeIndex); refreshUi(); }

    @Override
    public void onWallpaperModeClick(int mode) {
        RustCore.setWallpaperMode(mode);
        refreshUi();
        syncWallpaperRuntime();
        if (mode == 1 && !new File(getFilesDir(), "wp_image.jpg").isFile()) {
            onPickImageWallpaper();
        } else if (mode == 3 && !new File(getFilesDir(), "wp_video.mp4").isFile()) {
            onPickVideoWallpaper();
        } else if (mode == 4) {
            Toast.makeText(this, "已切换为系统动态壁纸 / Wallpaper Engine 透传模式", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPickImageWallpaper() {
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("image/*");
        it.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(it, "选择本地图片壁纸"), REQ_PICK_IMAGE);
        } catch (Exception ex) {
            Toast.makeText(this, "无法打开图片选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onPickVideoWallpaper() {
        Intent it = new Intent(Intent.ACTION_GET_CONTENT);
        it.setType("video/*");
        it.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(it, "选择本地视频壁纸 (MP4/WebM)"), REQ_PICK_VIDEO);
        } catch (Exception ex) {
            Toast.makeText(this, "无法打开视频选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onOpenWallpaperEngine() {
        RustCore.setWallpaperMode(4);
        refreshUi();
        syncWallpaperRuntime();
        // 优先直接拉起已安装的 Wallpaper Engine
        Intent we = getPackageManager().getLaunchIntentForPackage("io.wallpaperengine.weclient");
        if (we != null) {
            we.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(we);
            return;
        }
        // 未安装 Wallpaper Engine 则跳转系统动态壁纸选择器
        try {
            startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
        } catch (Exception ex) {
            Toast.makeText(this, "未检测到 Wallpaper Engine，请在系统设置中启用动态壁纸", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == REQ_PICK_IMAGE) {
            executor.execute(() -> {
                File out = new File(getFilesDir(), "wp_image.jpg");
                if (copyUriToFile(uri, out)) {
                    RustCore.setWallpaperMode(1);
                    mainHandler.post(() -> {
                        refreshUi();
                        syncWallpaperRuntime();
                        Toast.makeText(this, "已应用本地图片壁纸", Toast.LENGTH_SHORT).show();
                    });
                }
            });
        } else if (requestCode == REQ_PICK_VIDEO) {
            executor.execute(() -> {
                File out = new File(getFilesDir(), "wp_video.mp4");
                if (copyUriToFile(uri, out)) {
                    RustCore.setWallpaperMode(3);
                    mainHandler.post(() -> {
                        refreshUi();
                        syncWallpaperRuntime();
                        Toast.makeText(this, "已应用本地视频壁纸", Toast.LENGTH_SHORT).show();
                    });
                }
            });
        }
    }

    private boolean copyUriToFile(Uri uri, File dst) {
        try (InputStream is = getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(dst)) {
            if (is == null) return false;
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void syncWallpaperRuntime() {
        int mode = launcherView != null ? launcherView.getWallpaperMode() : 2;
        // 模式 4 (Wallpaper Engine / 系统动态壁纸): 开启 FLAG_SHOW_WALLPAPER 透明透传
        if (mode == 4) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
            getWindow().setBackgroundDrawable(new ColorDrawable(0xFF020714));
            int themeIdx = 0;
            if (rustReady) {
                int[] hdr = RustCore.getHeader();
                if (hdr != null && hdr.length > 3) themeIdx = hdr[3];
            }
            syncSystemWallpaperForGestureSeamless(mode, themeIdx);
        }

        // 模式 1 (本地图片壁纸)
        if (mode == 1) {
            releaseVideoWallpaper();
            releaseGlesWallpaper();
            loadImageWallpaperAsync();
        } else if (mode == 3) {
            releaseImageWallpaper();
            releaseGlesWallpaper();
            startVideoWallpaper();
        } else if (mode == 2 && Build.VERSION.SDK_INT < 33 && RustCore.NATIVE_AVAILABLE && !lowEndMode) {
            // Android 4.1 ~ 12: 启动 Rust 原生 OpenGL ES 2.0 GPU 动态壁纸 SurfaceView
            releaseVideoWallpaper();
            releaseImageWallpaper();
            startGlesWallpaper();
        } else {
            releaseVideoWallpaper();
            releaseGlesWallpaper();
            releaseImageWallpaper();
        }
    }

    private void syncSystemWallpaperForGestureSeamless(final int mode, final int themeIdx) {
        // Android 10+ 全面屏手势上滑回第三方桌面时，QuickStep 会在前 250ms 强制露出系统主屏壁纸；
        // 将主屏系统壁纸静默同步为 GameDeck 同款主题底图（仅 FLAG_SYSTEM，绝不改锁屏），彻底消除“一闪而过的别的壁纸”！
        if (Build.VERSION.SDK_INT < 24 || mode == 4) return;
        final File imgFile = new File(getFilesDir(), "wp_image.jpg");
        final long imgStamp = (mode == 1 && imgFile.isFile()) ? imgFile.lastModified() : 0L;
        final String key = mode + ":" + themeIdx + ":" + imgStamp;
        if (key.equals(lastSyncedSysWpKey)) return;
        android.content.SharedPreferences sp = getSharedPreferences("gd_guard", MODE_PRIVATE);
        if (key.equals(sp.getString("synced_sys_wp_key", ""))) {
            lastSyncedSysWpKey = key;
            return;
        }
        // 先落盘标记再异步写入，彻底防止 Material You 壁纸取色触发配置变更后反复写入死循环！
        lastSyncedSysWpKey = key;
        sp.edit().putString("synced_sys_wp_key", key).apply();

        bgPool.execute(() -> {
            try {
                if (!isDefaultHomeLauncher()) return;
                WallpaperManager wm = WallpaperManager.getInstance(MainActivity.this);
                if (wm == null) return;
                Bitmap bmp = null;
                if (mode == 1 && imgFile.isFile()) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(imgFile.getAbsolutePath(), opts);
                    int sample = 1;
                    while ((opts.outWidth / sample) > 1280 || (opts.outHeight / sample) > 1280) sample *= 2;
                    opts.inJustDecodeBounds = false;
                    opts.inSampleSize = sample;
                    bmp = BitmapFactory.decodeFile(imgFile.getAbsolutePath(), opts);
                }
                if (bmp == null) {
                    int w = 960, h = 600;
                    bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(bmp);
                    int topC, midC, botC;
                    switch (themeIdx) {
                        case 1: topC = 0xFF02110C; midC = 0xFF07261C; botC = 0xFF020C09; break;
                        case 2: topC = 0xFF14040C; midC = 0xFF2B0B1B; botC = 0xFF0D0308; break;
                        case 3: topC = 0xFF0A0D14; midC = 0xFF171E2C; botC = 0xFF07090F; break;
                        case 4: topC = 0xFF140B02; midC = 0xFF2C1907; botC = 0xFF0D0702; break;
                        default: topC = 0xFF020714; midC = 0xFF081B3A; botC = 0xFF020815; break;
                    }
                    android.graphics.Paint p = new android.graphics.Paint();
                    p.setShader(new android.graphics.LinearGradient(
                            0f, 0f, 0f, h,
                            new int[]{topC, midC, botC},
                            new float[]{0f, 0.52f, 1f},
                            android.graphics.Shader.TileMode.CLAMP));
                    c.drawRect(0f, 0f, w, h, p);
                }
                wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM);
                bmp.recycle();
                lastSyncedSysWpKey = key;
            } catch (Throwable ignored) {}
        });
    }

    private void startGlesWallpaper() {
        if (glesSurfaceView != null || !isForeground) return;
        glesSurfaceView = new SurfaceView(this);
        glesSurfaceView.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                int w = glesSurfaceView.getWidth(), h = glesSurfaceView.getHeight();
                if (w > 0 && h > 0 && RustCore.glesStart(holder.getSurface(), w, h)) {
                    if (launcherView != null) launcherView.setGlesWallActive(true);
                }
            }
            @Override
            public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
                RustCore.glesResize(w, h);
            }
            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                if (launcherView != null) launcherView.setGlesWallActive(false);
                RustCore.glesStop();
            }
        });
        rootContainer.addView(glesSurfaceView, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void releaseGlesWallpaper() {
        if (launcherView != null) launcherView.setGlesWallActive(false);
        RustCore.glesStop();
        if (glesSurfaceView != null) {
            rootContainer.removeView(glesSurfaceView);
            glesSurfaceView = null;
        }
    }

    private void loadImageWallpaperAsync() {
        executor.execute(() -> {
            File f = new File(getFilesDir(), "wp_image.jpg");
            if (!f.isFile()) {
                // 图片文件被清掉时自动回落主题底色，绝不黑屏
                mainHandler.post(() -> { if (launcherView != null) launcherView.setWallpaperBitmap(null); });
                return;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            int maxSide = lowEndMode ? 960 : 1920;
            int sample = 1;
            while ((opts.outWidth / sample) > maxSide || (opts.outHeight / sample) > maxSide) sample *= 2;
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = sample;
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            mainHandler.post(() -> {
                if (isForeground && launcherView != null) {
                    customWallpaperBmp = bmp;
                    launcherView.setWallpaperBitmap(bmp);
                }
            });
        });
    }

    private void releaseImageWallpaper() {
        if (launcherView != null) launcherView.setWallpaperBitmap(null);
        if (customWallpaperBmp != null) {
            customWallpaperBmp = null;
        }
    }

    private void startVideoWallpaper() {
        File vid = new File(getFilesDir(), "wp_video.mp4");
        if (!vid.isFile() || !isForeground || safeBootMode) {
            // 视频文件丢失或安全模式下自动回落动态/纯色，防止黑屏卡死
            if (!vid.isFile() && rustReady) {
                RustCore.setWallpaperMode(lowEndMode ? 0 : 2);
                refreshUi();
            }
            return;
        }
        if (videoView != null) return;

        videoView = new TextureView(this);
        videoView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture st, int width, int height) {
                try {
                    mediaPlayer = new MediaPlayer();
                    mediaPlayer.setDataSource(vid.getAbsolutePath());
                    mediaPlayer.setSurface(new Surface(st));
                    mediaPlayer.setLooping(true);
                    mediaPlayer.setVolume(0f, 0f);
                    mediaPlayer.setOnPreparedListener(MediaPlayer::start);
                    mediaPlayer.prepareAsync();
                } catch (Exception ignored) {
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                releaseMediaPlayerOnly();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
        rootContainer.addView(videoView, 0, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void releaseMediaPlayerOnly() {
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Exception ignored) {}
            try { mediaPlayer.release(); } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    private void releaseVideoWallpaper() {
        releaseMediaPlayerOnly();
        if (videoView != null) {
            rootContainer.removeView(videoView);
            videoView = null;
        }
    }

    @Override
    public void onSettingAction(String settingId) {
        if ("set:default_home".equals(settingId)) {
            openDefaultHomePicker();
            return;
        }
        if ("set:all_settings".equals(settingId)) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
            return;
        }
        if ("set:hide_hints".equals(settingId)) {
            int[] h = RustCore.getHeader();
            RustCore.setHideHints(h[5] == 0);
            refreshUi();
            return;
        }
        String flat = RustCore.getItemsFlat();
        if (!flat.isEmpty()) {
            String[] recs = flat.split("\u001e");
            for (int i = 0; i < recs.length; i++) {
                if (recs[i].startsWith(settingId + "\u001f")) {
                    executeAction(RustCore.activateIndex(i));
                    return;
                }
            }
        }
    }

    private void ensureAllFilesPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
            new AlertDialog.Builder(this)
                    .setTitle("需要外置存储访问权限")
                    .setMessage("Android 11+ 扫描本地/TF 卡 ROM 目录需要开启「所有文件访问权限」，是否现在前往开启？")
                    .setPositiveButton("去开启", (d, w) -> {
                        try {
                            Intent it = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                            it.setData(Uri.parse("package:" + getPackageName()));
                            startActivity(it);
                        } catch (Throwable ex) {
                            try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Throwable ignored) {}
                        }
                    })
                    .setNegativeButton("暂不", null)
                    .show();
        }
    }

    /** 4 级兼容默认桌面选择：Android 10+ 原生底部弹窗 -> ACTION_HOME_SETTINGS -> 主屏选择器 -> 系统设置 */
    private void openDefaultHomePicker() {
        // 1. Android 10+ (API 29+) 优先使用 RoleManager 弹窗直选，一步到位
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                        && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 1009);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        // 2. Android 5.0+ 标准默认主屏幕设置页
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                return;
            } catch (Throwable ignored) {}
        }
        // 3. Android 4.x / 魔改 ROM 降级拉起主屏幕选择器
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            startActivity(Intent.createChooser(home, "选择默认桌面"));
            return;
        } catch (Throwable ignored) {}
        // 4. 终极兜底进入系统设置
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Throwable ignored) {
            Toast.makeText(this, "请在系统设置 -> 默认应用中选择 GameDeck", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onClearIconCache() {
        executor.execute(() -> {
            File cacheRoot = getCacheDir();
            if (cacheRoot != null && cacheRoot.isDirectory()) {
                File[] dirs = cacheRoot.listFiles();
                if (dirs != null) {
                    for (File d : dirs) if (d.getName().startsWith("icons_")) deleteRecursive(d);
                }
            }
            mainHandler.post(() -> {
                if (iconCache != null) iconCache.evictAll();
                rebuildIconCache();
                refreshUi();
                Toast.makeText(this, "已清除本地图标缓存", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) for (File c : children) deleteRecursive(c);
        }
        f.delete();
    }

    @Override
    public void onSearchClick() {
        final EditText input = new EditText(this);
        input.setHint("输入应用名或包名关键字...");
        new AlertDialog.Builder(this)
                .setTitle("搜索本地应用")
                .setView(input)
                .setPositiveButton("搜索", (d, w) -> {
                    RustCore.switchTab(1);
                    RustCore.setSearchQuery(input.getText().toString());
                    refreshUi();
                })
                .setNeutralButton("清除", (d, w) -> {
                    RustCore.setSearchQuery("");
                    refreshUi();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    public void onBackEmuClick() { executeAction(RustCore.dispatchKey(KeyEvent.KEYCODE_BACK)); }

    @Override
    public void onItemClick(int index) { executeAction(RustCore.activateIndex(index)); }

    @Override
    public void onItemLongClick(int index, String id, String title, String pkg, String itemType) {
        if ("app".equals(itemType) && !pkg.isEmpty()) {
            String[] opts = {"置顶 / 取消置顶到首页", "收藏 / 取消收藏", "应用详情", "卸载应用"};
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setItems(opts, (d, which) -> {
                        if (which == 0) {
                            int pinned = RustCore.togglePin(pkg);
                            Toast.makeText(this, pinned == 1 ? "已置顶到首页" : "已取消置顶", Toast.LENGTH_SHORT).show();
                            refreshUi();
                        } else if (which == 1) {
                            int fav = RustCore.toggleFavorite(pkg);
                            Toast.makeText(this, fav == 1 ? "已收藏" : "已取消收藏", Toast.LENGTH_SHORT).show();
                            refreshUi();
                        } else if (which == 2) {
                            Intent it = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            it.setData(Uri.parse("package:" + pkg));
                            startActivity(it);
                        } else if (which == 3) {
                            Intent it = new Intent(Intent.ACTION_DELETE);
                            it.setData(Uri.parse("package:" + pkg));
                            startActivity(it);
                        }
                    })
                    .show();
        } else if ("emu_platform".equals(itemType)) {
            new AlertDialog.Builder(this)
                    .setTitle(title)
                    .setMessage("删除这个自定义模拟器平台配置？(不会删除本地 ROM 文件)")
                    .setPositiveButton("删除", (d, w) -> {
                        RustCore.removeCustomPlatform(id);
                        refreshUi();
                    })
                    .setNegativeButton("取消", null)
                    .show();
        } else if ("emu_game".equals(itemType)) {
            int fav = RustCore.toggleFavorite(id);
            Toast.makeText(this, fav == 1 ? "已收藏 ROM" : "已取消收藏", Toast.LENGTH_SHORT).show();
            refreshUi();
        }
    }
}
