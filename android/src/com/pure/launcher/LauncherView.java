package com.pure.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.DisplayCutout;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.widget.OverScroller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * PureDeck 独立掌机桌面渲染引擎:
 *  - 细腻如星辰的三层微粒 + 全主题色联动光河 (零跨主题蓝色残留)
 *  - 去色单色高级手柄按键徽章 HUD
 *  - 实色不透明 PS5 风格方图标 + 聚焦平滑放大动画
 *  - 自动识别异形屏/折角屏安全留白 (上下左右防遮挡)
 *  - PS4/PSP 式丝滑弹性过渡动画 (抽屉滑升/菜单缩放/OverScroller 惯性跟手滚动)
 *  - 根据屏幕真实宽高与 PPI 自动适配列数与尺寸
 */
public class LauncherView extends View {
    public interface Listener {
        void onTabClick(int tab);
        void onFilterClick(int filter);
        void onSearchClick();
        void onRefreshClick();
        void onBackEmuClick();
        void onItemClick(int index);
        void onItemLongClick(int index, String id, String title, String pkg, String itemType);
        void onRequestIcon(String pkg);
        void onThemeDotClick(int themeIndex);
        void onWallpaperModeClick(int mode);
        void onPickImageWallpaper();
        void onPickVideoWallpaper();
        void onOpenWallpaperEngine();
        void onSettingAction(String settingId);
        void onClearIconCache();
        void onColumnsAdapted(int cols);
        void onOptionChange(int key, int val);
        void onAdjustBrightness(int deltaPct);
        void onAdjustVolume(int deltaPct);
        void onCleanBackgroundRam();
        void onExportBackup();
        void onImportBackup();
    }

    private final Listener listener;
    private LruCache<String, Bitmap> iconCache;

    // 自动硬件性能档位 (启动默认 true 低配保底，硬件检测达标后静默升档 false)
    private boolean lowEndMode = true;

    private int activeTab = 0; // 0=Home, 1=Apps, 2=Emulators, 3=Settings
    private int appFilter = 0;
    private int focusIndex = 0;
    private int themeIndex = 0;
    private int wallpaperMode = 2; // 0=纯色, 1=图片, 2=动态流光, 3=视频, 4=WE/系统动态壁纸
    private Bitmap wallpaperBitmap = null;
    private boolean hideHints = false;
    private boolean showSysApps = false;
    private boolean hasSelectedPlatform = false;
    private boolean swapAb = false;
    private int deadzonePct = 55;
    private int orientationMode = 0; // 0=自动横屏, 1=左横屏, 2=右横屏
    private boolean showHwStats = true;
    private boolean kioskLock = false;
    private boolean oledBurnin = false;
    private boolean sidebarLeft = false; // false=右侧滑出, true=左侧滑出
    private int langIndex = -1;          // -1=跟随系统, 0..15=16国语言
    private boolean onboarded = true;    // 收到 Rust hdr[19]==0 时自动拉起首次欢迎页
    private boolean forcePixelFont = false;
    private boolean welcomeOpen = false;
    private int welcomeStep = 0;         // 0=默认桌面防跳过引导, 1=地球仪选语言, 2=图形化手势教学, 3=色球与壁纸所见即所得
    private int welcomeFocus = 0;
    private boolean isDefaultHome = false;
    private boolean welcomeSkipConfirm = false;
    private boolean langPickerOpen = false;
    private int langPickerFocus = 0;
    private final List<RectF> welcomeLangRects = new ArrayList<>();
    private final List<RectF> welcomeThemeRects = new ArrayList<>();
    private final List<RectF> welcomeWpRects = new ArrayList<>();
    private final RectF welcomeNextBtn = new RectF();
    private final RectF welcomePrevBtn = new RectF();
    private final RectF welcomeSetHomeBtn = new RectF();
    private final RectF welcomeConfirmSkipBtn = new RectF();
    private final RectF welcomeCancelSkipBtn = new RectF();
    private final RectF welcomeSideToggleRect = new RectF();
    private final RectF welcomeAbToggleRect = new RectF();
    private final RectF langPickerPanelRect = new RectF();
    private final List<RectF> langPickerGridRects = new ArrayList<>();
    private final RectF langClipRect = new RectF();
    private float langScrollY = 0f, maxLangScrollY = 0f;
    private final RectF settingsPanelRect = new RectF();
    private float settingsScrollY = 0f, maxSettingsScrollY = 0f;
    private boolean sidebarOpen = false;
    private float sidebarAnim = 0f;      // 0=关闭, 1=展开
    private int sidebarFocus = 0;        // 0=亮度, 1=音量, 2=横屏方向, 3=壁纸模式, 4=清后台, 5=手柄调试, 6=系统设置
    private final RectF sidebarPanelRect = new RectF();
    private final RectF sbBrightMinus = new RectF(), sbBrightPlus = new RectF();
    private final RectF sbVolMinus = new RectF(), sbVolPlus = new RectF();
    private final List<RectF> sbRowRects = new ArrayList<>();
    private final List<RectF> sidebarSideRects = new ArrayList<>();

    // 一级「+」优雅侧滑「编辑快捷方式」抽屉 (复刻参考图暗黑圆角玻璃列表 + 真图标 + 连续多选)
    private boolean pickerOpen = false;
    private float pickerAnim = 0f;
    private float pickerScrollY = 0f, maxPickerScrollY = 0f;
    private int pickerFocus = 0;
    private final RectF pickerPanelRect = new RectF();
    private final List<UiItem> pickerApps = new ArrayList<>();
    private final List<RectF> pickerRowRects = new ArrayList<>();
    private String hwStatsText = "";
    private int brightnessPct = 70;
    private int volumePct = 50;
    private long lastUserInputMs = android.os.SystemClock.uptimeMillis();

    // 手柄调试仪实时遥测数据
    private float gpLx = 0f, gpLy = 0f, gpRx = 0f, gpRy = 0f, gpL2 = 0f, gpR2 = 0f;
    private String gpDeviceName = "等待手柄按键或摇杆输入...";
    private String gpLastKeyLabel = "暂无按键";
    private int gpLastKeyCode = 0;
    private int totalApps = 0;
    private int totalRoms = 0;
    private String searchQuery = "";
    private int gridColumns = 4;

    // 异形屏/折角屏四边安全留白 (px) + 大平板/电视/矮屏全局自适配缩放系数
    private float safeTopPx = 0f, safeBottomPx = 0f, safeLeftPx = 0f, safeRightPx = 0f;
    private float uiScale = 1.0f;

    // 丝滑过渡动效状态 (VSync 120Hz 锁帧 + 瀑布流错峰入场)
    private boolean menuOpen = false;
    private float menuAnim = 0f;       // 0=关闭, 1=展开
    private float drawerAnim = 1f;     // 页面/抽屉滑入过渡 0->1
    private long waterfallStartMs = 0L;// 抽屉瀑布流错峰入场起始时间
    private float drawerDepth = 0f;    // 背景空间纵深联动: 0=首页平缓, 1=进抽屉光河曲度上升+视角拉近
    private float focusScaleAnim = 1f; // 首页焦点切换弹动
    private int settingCategory = 0;   // 0=主题与外观, 1=掌机与系统, 2=手柄调试, 3=应用与模拟器

    private boolean dynamicWallpaper = true;
    private boolean animActive = false;
    private volatile boolean iconDirty = false;
    private long animStartMs = android.os.SystemClock.uptimeMillis();
    private final Runnable frameTicker = new Runnable() {
        @Override
        public void run() {
            if (!animActive) return;
            long now = android.os.SystemClock.uptimeMillis();
            boolean waterfallActive = (activeTab == 1 || activeTab == 2) && (now - waterfallStartMs) < 520L;
            boolean needMore = (wallpaperMode == 2) || waterfallActive || welcomeOpen;

            float targetMenu = menuOpen ? 1f : 0f;
            if (Math.abs(menuAnim - targetMenu) > 0.006f) {
                menuAnim += (targetMenu - menuAnim) * 0.24f;
                needMore = true;
            } else {
                menuAnim = targetMenu;
            }

            float targetSb = sidebarOpen ? 1f : 0f;
            if (Math.abs(sidebarAnim - targetSb) > 0.006f) {
                sidebarAnim += (targetSb - sidebarAnim) * 0.26f;
                needMore = true;
            } else {
                sidebarAnim = targetSb;
            }

            float targetPk = pickerOpen ? 1f : 0f;
            if (Math.abs(pickerAnim - targetPk) > 0.006f) {
                pickerAnim += (targetPk - pickerAnim) * 0.26f;
                needMore = true;
            } else {
                pickerAnim = targetPk;
            }

            float targetDepth = (activeTab != 0 || menuOpen) ? 1f : 0f;
            if (Math.abs(drawerDepth - targetDepth) > 0.005f) {
                drawerDepth += (targetDepth - drawerDepth) * 0.14f;
                needMore = true;
            } else {
                drawerDepth = targetDepth;
            }

            if (drawerAnim < 0.994f) {
                drawerAnim += (1f - drawerAnim) * 0.22f;
                needMore = true;
            } else {
                drawerAnim = 1f;
            }

            if (focusScaleAnim < 0.994f) {
                focusScaleAnim += (1f - focusScaleAnim) * 0.26f;
                needMore = true;
            } else {
                focusScaleAnim = 1f;
            }

            if (!isPullingToClose && drawerPullOffset > 0.5f) {
                drawerPullOffset *= 0.72f;
                if (drawerPullOffset < 0.5f) drawerPullOffset = 0f;
                needMore = true;
            }

            if (scroller.computeScrollOffset()) {
                if (langPickerOpen || (welcomeOpen && welcomeStep == 1)) {
                    langScrollY = Math.max(0f, Math.min(maxLangScrollY, scroller.getCurrY()));
                } else if (pickerOpen) {
                    pickerScrollY = Math.max(0f, Math.min(maxPickerScrollY, scroller.getCurrY()));
                } else if (activeTab == 0) {
                    homeScrollX = Math.max(0f, Math.min(maxHomeScrollX, scroller.getCurrX()));
                } else if (activeTab == 3) {
                    settingsScrollY = Math.max(0f, Math.min(maxSettingsScrollY, scroller.getCurrY()));
                } else {
                    scrollY = Math.max(0f, Math.min(maxScrollY, scroller.getCurrY()));
                }
                needMore = true;
            }

            if (activeTab == 0 && !isDragging && scroller.isFinished() && Math.abs(homeScrollX - targetHomeScrollX) > 0.8f) {
                homeScrollX += (targetHomeScrollX - homeScrollX) * 0.22f;
                needMore = true;
            }

            if (iconDirty) {
                iconDirty = false;
                needMore = true;
            }

            invalidate();
            if (needMore) {
                boolean interacting = !scroller.isFinished()
                        || waterfallActive
                        || (welcomeOpen && (welcomeStep == 0 || welcomeStep == 2))
                        || Math.abs(menuAnim - targetMenu) > 0.008f
                        || Math.abs(sidebarAnim - targetSb) > 0.008f
                        || Math.abs(pickerAnim - targetPk) > 0.008f
                        || Math.abs(drawerDepth - targetDepth) > 0.008f
                        || drawerAnim < 0.99f
                        || focusScaleAnim < 0.99f
                        || isDragging;
                if (interacting) {
                    // 严格同步硬件 VSync (60/90/120Hz 满帧丝滑，零撕裂！)
                    postOnAnimation(this);
                } else {
                    postDelayed(this, lowEndMode ? 66L : 33L);
                }
            }
        }
    };

    /** 图标异步解码完成后的合并刷新入口，避免连环 invalidate 阻塞主线程 */
    public void notifyIconLoaded() {
        iconDirty = true;
        if (animActive) {
            removeCallbacks(frameTicker);
            postOnAnimation(frameTicker);
        }
    }

    // 主题色彩 (全通道联动，彻底消除跨主题蓝色残留)
    private int bgDark = 0xFF020714;
    private int bgPrimary = 0xFF07142E;
    private int bgSecondary = 0xFF0F2D63;
    private int glowRgb = 0x0038BDF8;
    private int glowBright = 0x00BAE6FD;
    private int cardBg = 0xFF172338;
    private int cardFocus = 0xFF213454;

    public static final class UiItem {
        public String id, title, subtitle, pkg, badge, type;
        public boolean pinned, fav;
        public CharSequence cachedEllipTitle;
        public float cachedEllipW = -1f;
    }

    // 5 套零分配静态主题色表 (消除每帧 JSON 主题解析)
    private static final int[] T_BG_DARK   = {0xFF020714, 0xFF030F0B, 0xFF120407, 0xFF0A0B0E, 0xFF120A03};
    private static final int[] T_BG_PRI    = {0xFF07142E, 0xFF072118, 0xFF26090F, 0xFF16181D, 0xFF261507};
    private static final int[] T_BG_SEC    = {0xFF0F2D63, 0xFF0E4230, 0xFF521220, 0xFF2B2F38, 0xFF4F2B0D};
    private static final int[] T_GLOW      = {0x0038BDF8, 0x0034D399, 0x00FB7185, 0x00CBD5E1, 0x00F59E0B};
    private static final int[] T_GLOW_B    = {0x00BAE6FD, 0x00A7F3D0, 0x00FECDD3, 0x00F8FAFC, 0x00FDE68A};
    private static final int[] T_CARD      = {0xFF172338, 0xFF142B23, 0xFF2E141A, 0xFF22252C, 0xFF2E1E11};
    private static final int[] T_CARD_FOC  = {0xFF213454, 0xFF1E4235, 0xFF471E27, 0xFF333842, 0xFF472E19};

    private boolean glesWallActive = false;

    public void setGlesWallActive(boolean active) {
        this.glesWallActive = active;
        invalidate();
    }

    public int getThemeBgDark() { return bgDark; }
    public int getThemeBgSec() { return bgSecondary; }
    public int getThemeGlow() { return glowRgb; }
    public int getThemeGlowBright() { return glowBright; }
    public float getDrawerDepth() { return drawerDepth; }
    public float getAnimTimeSec() { return (android.os.SystemClock.uptimeMillis() - animStartMs) * 0.00095f; }

    private final List<UiItem> items = new ArrayList<>();
    private final List<RectF> cardRects = new ArrayList<>();
    private final List<RectF> topTabRects = new ArrayList<>();
    private final List<RectF> filterRects = new ArrayList<>();
    private final List<RectF> menuItemRects = new ArrayList<>();
    private final List<RectF> settingCatRects = new ArrayList<>();
    private final List<RectF> themeDotRects = new ArrayList<>();
    private final List<RectF> wpModeRects = new ArrayList<>();
    private final List<RectF> orientRects = new ArrayList<>();
    private final List<RectF> deadzoneRects = new ArrayList<>();
    private final List<RectF> rightRowRects = new ArrayList<>();
    private final List<String> rightRowIds = new ArrayList<>();
    private final RectF brightMinusRect = new RectF(), brightPlusRect = new RectF();
    private final RectF volMinusRect = new RectF(), volPlusRect = new RectF();

    private final RectF menuBtnRect = new RectF();
    private final RectF drawerHandleRect = new RectF();
    private final RectF searchBtnRect = new RectF();
    private final RectF refreshBtnRect = new RectF();
    private final RectF backBtnRect = new RectF();
    private final RectF defaultHomeBtnRect = new RectF();
    private final RectF sysSettingBtnRect = new RectF();
    private final RectF alphaBarRect = new RectF();

    private final Paint wallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path wavePath1 = new Path();
    private final Path ribbonPath = new Path();
    private final RectF tmpRect = new RectF();
    private final Rect srcRect = new Rect();
    private LinearGradient bgGradient;
    private RadialGradient topLeftGlow;
    private RadialGradient horizonGlow;
    private LinearGradient ribbonGrad;
    private int lastBgW = 0, lastBgH = 0, lastBgC1 = 0, lastBgC2 = 0, lastGlow = -1;

    // Android 13+ (API 33+) 原生 GPU RuntimeShader (AGSL) + 实时帧率哨兵 (弱 GPU 自动切极速轻量光河)
    private Object gpuRuntimeShader = null;
    private boolean gpuShaderInitTried = false;
    private boolean agslAutoDisabled = false;
    private boolean motionWallFrozen = false; // Level 0 极古董机自动冻结动态层保 60fps
    private long lastFrameTickMs = 0L;
    private int slowFrameStreak = 0;
    private Bitmap bgStaticCache = null;
    private Bitmap waveLayerA = null;         // 远景舒朗轻纱 + 独立细光丝 (960x240)
    private Bitmap waveLayerB = null;         // 近景飘逸单波高光丝 (960x240，与 A 反向视差零粘连)
    private int lastStaticW = 0, lastStaticH = 0, lastStaticTheme = -1;
    // 根根分明光纤级 AGSL 着色器：极低底雾 + 7 根独立纤细锐利光丝，绝不糊成一团
    private static final String AGSL_STAR_WAVE =
            "uniform float2 uRes;\n" +
            "uniform float uTime;\n" +
            "uniform float uDepth;\n" +
            "uniform float3 uBgDark;\n" +
            "uniform float3 uBgMid;\n" +
            "uniform float3 uGlow;\n" +
            "uniform float3 uGlowBright;\n" +
            "float hash21(float2 p) {\n" +
            "  p = fract(p * float2(0.1031, 0.1030));\n" +
            "  p += dot(p, p.yx + 33.33);\n" +
            "  return fract((p.x + p.y) * p.x);\n" +
            "}\n" +
            "float ign(float2 xy) {\n" +
            "  return fract(52.9829189 * fract(dot(xy, float2(0.06711056, 0.00583715))));\n" +
            "}\n" +
            "half4 main(float2 fragCoord) {\n" +
            "  float2 uv = fragCoord / uRes;\n" +
            "  float aspect = uRes.x / max(uRes.y, 1.0);\n" +
            "  float zoom = 1.0 + 0.14 * uDepth;\n" +
            "  float2 p = (uv - float2(0.5, 0.56)) / zoom + float2(0.5, 0.56 + 0.10 * uDepth);\n" +
            "  float gradY = smoothstep(0.0, 0.72, p.y) * (1.0 - smoothstep(0.76, 1.05, p.y));\n" +
            "  float3 col = mix(uBgDark, uBgMid, gradY);\n" +
            "  float2 dtl = (uv - float2(0.14, 0.14)) * float2(1.4, 1.8);\n" +
            "  col += uGlow * (0.16 / (1.0 + dot(dtl, dtl) * 5.5));\n" +
            "  float2 dhz = (p - float2(0.5, 0.74)) * float2(1.1, 3.0);\n" +
            "  col += uGlow * (0.20 / (1.0 + dot(dhz, dhz) * 7.5));\n" +
            "  float arch = -sin(clamp(p.x, 0.0, 1.0) * 3.14159) * 0.09 * uDepth;\n" +
            "  float boost = 1.0 + 0.45 * uDepth;\n" +
            "  float pxScale = clamp(uRes.y / 720.0, 0.75, 2.8);\n" +
            "  for (int i = 0; i < 6; i++) {\n" +
            "    float fi = float(i);\n" +
            "    float y0 = 0.58 + fi * 0.048 + arch;\n" +
            "    float wv = sin(p.x * (3.8 + fi * 0.36) + uTime * (0.55 + fi * 0.09) + fi * 1.15) * (0.034 * boost)\n" +
            "             + cos(p.x * 7.4 - uTime * (0.35 + fi * 0.05) + fi * 1.8) * (0.011 * boost);\n" +
            "    float d = abs(p.y - (y0 + wv));\n" +
            "    float halo = 0.045 / (1.0 + (d * 95.0) * (d * 95.0));\n" +
            "    float core = 0.58 / (1.0 + (d * 340.0 * pxScale) * (d * 340.0 * pxScale));\n" +
            "    col += uGlow * halo + mix(uGlowBright, float3(1.0), 0.42) * core;\n" +
            "  }\n" +
            "  float2 starUv = float2(p.x * 13.0 * aspect + uTime * 0.35, p.y * 13.0);\n" +
            "  float2 id = floor(starUv);\n" +
            "  float2 gv = fract(starUv) - 0.5;\n" +
            "  float rnd = hash21(id);\n" +
            "  if (rnd > 0.75) {\n" +
            "    float2 offs = float2(fract(rnd * 17.3) - 0.5, fract(rnd * 31.7) - 0.5) * 0.36;\n" +
            "    float dist = length(gv - offs);\n" +
            "    float tw = 0.50 + 0.50 * sin(uTime * 2.2 + rnd * 25.0);\n" +
            "    float h = smoothstep(0.24, 0.0, dist);\n" +
            "    col += mix(uGlowBright, float3(1.0), 0.75) * (smoothstep(0.068, 0.0, dist) * tw + h * h * 0.14 * tw);\n" +
            "  }\n" +
            "  col += (ign(fragCoord) - 0.5) / 255.0;\n" +
            "  return half4(clamp(col, 0.0, 1.0), 1.0);\n" +
            "}";

    // 细腻如星辰的 84 颗微粒 (最大不超过 1.7dp，彻底告别大圆饼) — 0 GC
    private static final int PARTICLE_COUNT = 84;
    private final float[] pU = new float[PARTICLE_COUNT];
    private final float[] pBand = new float[PARTICLE_COUNT];
    private final float[] pSpeed = new float[PARTICLE_COUNT];
    private final float[] pSize = new float[PARTICLE_COUNT];
    private final float[] pPhase = new float[PARTICLE_COUNT];
    private final int[] pLayer = new int[PARTICLE_COUNT]; // 0=高空微星, 1=光河星尘, 2=近景细光点

    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private static final String[] WEEK_DAYS = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
    private static final String[] ALPHA_INDEX = {"#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"};
    private static final int[] THEME_DOT_COLORS = {0xFF38BDF8, 0xFF34D399, 0xFFFB7185, 0xFFCBD5E1, 0xFFF59E0B};
    private static final String[] THEME_DOT_NAMES = {"星海蓝", "极光绿", "熔岩红", "钛金灰", "琥珀橙"};
    private static final String[] WP_MODE_NAMES = {"纯色", "图片", "动态流光", "视频", "WE壁纸"};
    private static final String[] FILTER_NAMES = {"全部", "游戏", "应用", "收藏"};
    private static final String[] MENU_LABELS = {"桌面主页", "全部应用", "本地模拟器", "应用设置"};
    private static final String[] SETTING_CATS = {"主题与外观", "掌机与系统", "手柄调试", "应用与模拟器"};
    private static final String[] ORIENT_NAMES = {"自动横屏", "左横屏", "右横屏"};
    private static final int[] DEADZONE_VALS = {25, 40, 55, 70};

    private int cachedBattery = 100;
    private boolean cachedCharging = false;

    public void setBatteryPercent(int pct) {
        setBatteryState(pct, cachedCharging);
    }

    public void setBatteryState(int pct, boolean charging) {
        boolean changed = false;
        if (pct >= 0 && pct <= 100 && pct != cachedBattery) {
            cachedBattery = pct;
            changed = true;
        }
        if (charging != cachedCharging) {
            cachedCharging = charging;
            changed = true;
        }
        if (changed) invalidate();
    }

    public void setHwStats(String text, int bright, int vol) {
        this.hwStatsText = text != null ? text : "";
        this.brightnessPct = bright;
        this.volumePct = vol;
        invalidate();
    }

    public boolean isGamepadDebugActive() {
        return activeTab == 3 && settingCategory == 2 && !menuOpen;
    }

    public int getDeadzonePct() { return deadzonePct; }
    public boolean isKioskLocked() { return kioskLock; }

    public void noteUserInteraction() {
        lastUserInputMs = android.os.SystemClock.uptimeMillis();
    }

    public void updateGamepadAxes(String devName, float lx, float ly, float rx, float ry, float l2, float r2) {
        if (devName != null && !devName.isEmpty()) this.gpDeviceName = devName;
        this.gpLx = lx; this.gpLy = ly; this.gpRx = rx; this.gpRy = ry;
        this.gpL2 = l2; this.gpR2 = r2;
        if (isGamepadDebugActive()) invalidate();
    }

    public void updateGamepadKey(String devName, int keyCode, String keyLabel) {
        if (devName != null && !devName.isEmpty()) this.gpDeviceName = devName;
        this.gpLastKeyCode = keyCode;
        this.gpLastKeyLabel = keyLabel;
        if (isGamepadDebugActive()) invalidate();
    }

    // 物理惯性滚动
    private final OverScroller scroller;
    private VelocityTracker velocityTracker;
    private final int minFlingVel;
    private final int maxFlingVel;

    private float homeScrollX = 0f, targetHomeScrollX = 0f, maxHomeScrollX = 0f;
    private float scrollY = 0f, maxScrollY = 0f;
    private float touchDownX = 0f, touchDownY = 0f, lastTouchX = 0f, lastTouchY = 0f;
    private boolean isDragging = false, longPressFired = false;

    // 抽屉顶部下拉退出实时跟手偏移 & 双指/三指捏合手势
    private float drawerPullOffset = 0f;
    private boolean isPullingToClose = false;
    private boolean isPinching = false;
    private float pinchStartSpan = 0f;
    private boolean pinchTriggered = false;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isDragging && !menuOpen && activeTab != 3) {
                int hit = hitTestCard(touchDownX, touchDownY);
                if (hit >= 0 && hit < items.size()) {
                    longPressFired = true;
                    UiItem it = items.get(hit);
                    listener.onItemLongClick(hit, it.id, it.title, it.pkg, it.type);
                }
            }
        }
    };

    public LauncherView(Context ctx, Listener listener, LruCache<String, Bitmap> iconCache) {
        super(ctx);
        this.listener = listener;
        this.iconCache = iconCache;
        this.scroller = new OverScroller(ctx);
        ViewConfiguration vc = ViewConfiguration.get(ctx);
        this.minFlingVel = vc.getScaledMinimumFlingVelocity();
        this.maxFlingVel = vc.getScaledMaximumFlingVelocity();
        initParticles();
        I18n.setLanguage(I18n.detectSystemLangIndex(), textPaint);
        // 零阻塞、零 JSON 首屏初始数据：1ms 内画出纯净首页(设置 + 加号)
        UiItem s = new UiItem();
        s.id = "home:settings"; s.title = I18n.t(I18n.K_TAB_SETTINGS); s.subtitle = ""; s.pkg = ""; s.badge = I18n.t(I18n.K_TAB_SETTINGS); s.type = "home_settings";
        UiItem a = new UiItem();
        a.id = "home:add_app"; a.title = I18n.t(I18n.K_ADD_APP); a.subtitle = ""; a.pkg = ""; a.badge = "+"; a.type = "home_add";
        items.add(s);
        items.add(a);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    private void initParticles() {
        long seed = 0x5DEECE66DL;
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            seed = (seed * 1103515245L + 12345L) & 0x7FFFFFFFL;
            pU[i] = (seed % 1000) / 1000.0f;
            seed = (seed * 1103515245L + 12345L) & 0x7FFFFFFFL;
            pBand[i] = ((seed % 1000) / 1000.0f) * 2.0f - 1.0f;
            seed = (seed * 1103515245L + 12345L) & 0x7FFFFFFFL;
            pPhase[i] = ((seed % 628) / 100.0f);
            if (i < 22) {
                pLayer[i] = 0; // 高空细微星辰
                pSpeed[i] = 0.008f + (i % 5) * 0.003f;
                pSize[i] = 0.55f + (i % 3) * 0.22f;
            } else if (i < 70) {
                pLayer[i] = 1; // 光河密集细星尘
                pSpeed[i] = 0.022f + (i % 7) * 0.005f;
                pSize[i] = 0.50f + (i % 4) * 0.20f;
            } else {
                pLayer[i] = 2; // 近景柔和细光点 (最大仅 1.65dp，绝不夸张)
                pSpeed[i] = 0.042f + (i % 4) * 0.009f;
                pSize[i] = 1.05f + (i % 3) * 0.30f;
            }
        }
    }

    public void setWallpaperBitmap(Bitmap bmp) {
        this.wallpaperBitmap = bmp;
        invalidate();
    }

    public int getWallpaperMode() {
        return wallpaperMode;
    }

    public void setLowEndMode(boolean lowEnd) {
        this.lowEndMode = lowEnd;
        paint.setAntiAlias(!lowEnd);
        paint.setFilterBitmap(!lowEnd);
        wallPaint.setAntiAlias(!lowEnd);
        wallPaint.setDither(true);
        invalidate();
    }

    public void setIconCache(LruCache<String, Bitmap> cache) {
        this.iconCache = cache;
    }

    public boolean isMenuOpen() { return menuOpen; }
    public boolean isSidebarOpen() { return sidebarOpen; }
    public boolean isPickerOpen() { return pickerOpen; }
    public boolean isWelcomeOpen() { return welcomeOpen; }
    public boolean isLangPickerOpen() { return langPickerOpen; }

    public void setDefaultHomeStatus(boolean isDef) {
        if (this.isDefaultHome != isDef) {
            this.isDefaultHome = isDef;
            if (isDef) this.welcomeSkipConfirm = false;
            invalidate();
        }
    }

    public void openWelcomeWizard() {
        welcomeStep = 0;
        welcomeSkipConfirm = false;
        welcomeFocus = I18n.getLanguage();
        welcomeOpen = true;
        langPickerOpen = false;
        menuOpen = false;
        sidebarOpen = false;
        pickerOpen = false;
        kickAnimation();
    }

    public void finishWelcomeWizard() {
        welcomeOpen = false;
        onboarded = true;
        listener.onOptionChange(8, 1);
        invalidate();
    }

    public boolean handleWelcomeOrLangKey(int keyCode) {
        if (langPickerOpen) {
            switch (keyCode) {
                case android.view.KeyEvent.KEYCODE_BACK:
                case android.view.KeyEvent.KEYCODE_BUTTON_B:
                    langPickerOpen = false;
                    invalidate();
                    return true;
                case android.view.KeyEvent.KEYCODE_DPAD_LEFT:
                    if (langPickerFocus > 0) { langPickerFocus--; invalidate(); }
                    return true;
                case android.view.KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (langPickerFocus + 1 < I18n.LANG_COUNT) { langPickerFocus++; invalidate(); }
                    return true;
                case android.view.KeyEvent.KEYCODE_DPAD_UP:
                    if (langPickerFocus >= 4) { langPickerFocus -= 4; invalidate(); }
                    return true;
                case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                    if (langPickerFocus + 4 < I18n.LANG_COUNT) { langPickerFocus += 4; invalidate(); }
                    return true;
                case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
                case android.view.KeyEvent.KEYCODE_ENTER:
                case android.view.KeyEvent.KEYCODE_BUTTON_A:
                    selectLanguage(langPickerFocus);
                    langPickerOpen = false;
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }
        if (!welcomeOpen) return false;
        if (welcomeSkipConfirm) {
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK || keyCode == android.view.KeyEvent.KEYCODE_BUTTON_B) {
                welcomeSkipConfirm = false;
                invalidate();
            } else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || keyCode == android.view.KeyEvent.KEYCODE_ENTER || keyCode == android.view.KeyEvent.KEYCODE_BUTTON_A) {
                welcomeSkipConfirm = false;
                listener.onSettingAction("set:default_home");
                invalidate();
            }
            return true;
        }
        switch (keyCode) {
            case android.view.KeyEvent.KEYCODE_BACK:
            case android.view.KeyEvent.KEYCODE_BUTTON_B:
                if (welcomeStep > 0) { welcomeStep--; invalidate(); }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_LEFT:
                if (welcomeStep == 1 && welcomeFocus > 0) {
                    welcomeFocus--;
                    selectLanguage(welcomeFocus);
                } else if (welcomeStep == 3) {
                    listener.onThemeDotClick((themeIndex + 4) % 5);
                }
                invalidate();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_RIGHT:
                if (welcomeStep == 1 && welcomeFocus + 1 < I18n.LANG_COUNT) {
                    welcomeFocus++;
                    selectLanguage(welcomeFocus);
                } else if (welcomeStep == 3) {
                    listener.onThemeDotClick((themeIndex + 1) % 5);
                }
                invalidate();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_UP:
                if (welcomeStep == 1 && welcomeFocus >= 4) {
                    welcomeFocus -= 4;
                    selectLanguage(welcomeFocus);
                    invalidate();
                } else if (welcomeStep == 2) {
                    listener.onOptionChange(6, sidebarLeft ? 0 : 1);
                }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                if (welcomeStep == 1 && welcomeFocus + 4 < I18n.LANG_COUNT) {
                    welcomeFocus += 4;
                    selectLanguage(welcomeFocus);
                    invalidate();
                } else if (welcomeStep == 2) {
                    listener.onOptionChange(0, swapAb ? 0 : 1);
                }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
            case android.view.KeyEvent.KEYCODE_ENTER:
            case android.view.KeyEvent.KEYCODE_BUTTON_A:
                if (welcomeStep == 0) {
                    if (isDefaultHome) {
                        welcomeStep = 1;
                        kickAnimation();
                    } else {
                        // 心急猛按 A 键时，优先引导去设置默认桌面，绝不直接跳过
                        listener.onSettingAction("set:default_home");
                    }
                } else if (welcomeStep < 3) {
                    welcomeStep++;
                    kickAnimation();
                } else {
                    finishWelcomeWizard();
                }
                return true;
            default:
                return true;
        }
    }

    private void selectLanguage(int idx) {
        langIndex = Math.max(0, Math.min(I18n.LANG_COUNT - 1, idx));
        I18n.setLanguage(langIndex, textPaint);
        listener.onOptionChange(7, langIndex);
        invalidate();
    }

    public void openShortcutPicker(List<UiItem> allApps) {
        pickerApps.clear();
        if (allApps != null) pickerApps.addAll(allApps);
        pickerScrollY = 0f;
        pickerFocus = 0;
        sidebarOpen = false;
        menuOpen = false;
        pickerOpen = true;
        kickAnimation();
    }

    public void closeShortcutPicker() {
        if (pickerOpen) {
            pickerOpen = false;
            kickAnimation();
        }
    }

    public boolean handlePickerKey(int keyCode) {
        if (!pickerOpen) return false;
        int len = pickerApps.size();
        switch (keyCode) {
            case android.view.KeyEvent.KEYCODE_BACK:
            case android.view.KeyEvent.KEYCODE_BUTTON_B:
                closeShortcutPicker();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_UP:
                if (len > 0 && pickerFocus > 0) {
                    pickerFocus--;
                    ensurePickerFocusVisible();
                    invalidate();
                }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                if (len > 0 && pickerFocus + 1 < len) {
                    pickerFocus++;
                    ensurePickerFocusVisible();
                    invalidate();
                }
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
            case android.view.KeyEvent.KEYCODE_ENTER:
            case android.view.KeyEvent.KEYCODE_BUTTON_A:
                togglePickerItem(pickerFocus);
                return true;
            default:
                return true;
        }
    }

    private void ensurePickerFocusVisible() {
        float rowStep = dp(52);
        float top = pickerFocus * rowStep;
        float bot = top + dp(46);
        float viewH = Math.max(dp(120), pickerPanelRect.height() - dp(70));
        if (top < pickerScrollY) pickerScrollY = Math.max(0f, top - dp(8));
        else if (bot > pickerScrollY + viewH) pickerScrollY = Math.min(maxPickerScrollY, bot - viewH + dp(10));
    }

    private void togglePickerItem(int idx) {
        if (idx < 0 || idx >= pickerApps.size()) return;
        UiItem it = pickerApps.get(idx);
        int pinned = RustCore.togglePin(it.pkg);
        it.pinned = (pinned == 1);
        listener.onTabClick(0); // 实时同步首页快捷图标条
        invalidate();
    }

    public void toggleSidebar() {
        if (kioskLock) return;
        sidebarOpen = !sidebarOpen;
        if (sidebarOpen) {
            menuOpen = false;
            sidebarFocus = 0;
        }
        kickAnimation();
    }

    public void closeSidebar() {
        if (sidebarOpen) {
            sidebarOpen = false;
            kickAnimation();
        }
    }

    /** 手柄在侧边快捷栏内的直接导航 (上下选行、左右调亮度音量、A确认、B关闭) */
    public boolean handleSidebarKey(int keyCode) {
        if (!sidebarOpen) return false;
        switch (keyCode) {
            case android.view.KeyEvent.KEYCODE_BACK:
            case android.view.KeyEvent.KEYCODE_BUTTON_B:
                closeSidebar();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_UP:
                sidebarFocus = (sidebarFocus + 6) % 7;
                invalidate();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                sidebarFocus = (sidebarFocus + 1) % 7;
                invalidate();
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_LEFT:
                if (sidebarFocus == 0) listener.onAdjustBrightness(-10);
                else if (sidebarFocus == 1) listener.onAdjustVolume(-10);
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_RIGHT:
                if (sidebarFocus == 0) listener.onAdjustBrightness(10);
                else if (sidebarFocus == 1) listener.onAdjustVolume(10);
                return true;
            case android.view.KeyEvent.KEYCODE_DPAD_CENTER:
            case android.view.KeyEvent.KEYCODE_ENTER:
            case android.view.KeyEvent.KEYCODE_BUTTON_A:
                triggerSidebarRow(sidebarFocus);
                return true;
            default:
                return true;
        }
    }

    private void triggerSidebarRow(int row) {
        switch (row) {
            case 0: listener.onAdjustBrightness(10); break;
            case 1: listener.onAdjustVolume(10); break;
            case 2: listener.onOptionChange(5, (orientationMode + 1) % 3); break;
            case 3: listener.onWallpaperModeClick((wallpaperMode + 1) % 5); break;
            case 4: listener.onCleanBackgroundRam(); break;
            case 5:
                closeSidebar();
                settingCategory = 2;
                listener.onTabClick(3);
                break;
            case 6:
                closeSidebar();
                listener.onSettingAction("set:all_settings");
                break;
        }
    }

    public void toggleMenu() {
        menuOpen = !menuOpen;
        kickAnimation();
    }

    public void closeMenu() {
        if (menuOpen) {
            menuOpen = false;
            kickAnimation();
        }
    }

    public void setAnimationActive(boolean active) {
        this.animActive = active;
        removeCallbacks(frameTicker);
        if (active) {
            post(frameTicker);
        }
    }

    private void kickAnimation() {
        if (!animActive) return;
        removeCallbacks(frameTicker);
        postOnAnimation(frameTicker);
    }

    public void toggleDynamicWallpaper() {
        dynamicWallpaper = !dynamicWallpaper;
        kickAnimation();
        invalidate();
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        updateSafeInsets(insets);
        return super.onApplyWindowInsets(insets);
    }

    private void updateSafeInsets(WindowInsets insets) {
        float cTop = 0, cBot = 0, cLeft = 0, cRight = 0;
        if (Build.VERSION.SDK_INT >= 28 && insets != null) {
            DisplayCutout dc = insets.getDisplayCutout();
            if (dc != null) {
                cTop = dc.getSafeInsetTop();
                cBot = dc.getSafeInsetBottom();
                cLeft = dc.getSafeInsetLeft();
                cRight = dc.getSafeInsetRight();
            }
        }
        int w = getWidth(), h = getHeight();
        // 圆形表盘 (儿童/智能手表): 自动按内接正方形公式 (1 - sqrt(2)/2)/2 ≈ 0.1464 内收，绝不切角！
        float roundPad = 0f;
        if (Build.VERSION.SDK_INT >= 23 && getResources().getConfiguration().isScreenRound() && w > 0 && h > 0) {
            roundPad = Math.min(w, h) * 0.1464f;
        }
        // 超宽电影院荧幕 / 32:9 带鱼屏 (宽高比 > 2.35): 自动增加舒适视觉护边，防止 UI 拉扯过宽
        float cinemaSidePad = 0f;
        if (w > 0 && h > 0 && ((float) w / h) > 2.35f) {
            cinemaSidePad = (w - h * 2.25f) * 0.35f;
        }
        // 为圆角折角屏/挖孔屏/圆形表盘/影院巨幕动态计算四边安全留白
        safeTopPx = Math.max(Math.max(cTop, roundPad), dp(14));
        safeBottomPx = Math.max(Math.max(cBot, roundPad), dp(10));
        safeLeftPx = Math.max(Math.max(cLeft, Math.max(roundPad, cinemaSidePad)), dp(26));
        safeRightPx = Math.max(Math.max(cRight, Math.max(roundPad, cinemaSidePad)), dp(26));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // 连续物理比例自适应：从 240px 儿童手表 (0.42x) 到 4K/8K 电影院巨幕 (6.0x) 全覆盖
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        float shortDp = Math.min(w, h) / density;
        if (shortDp < 365f) {
            uiScale = Math.max(0.42f, shortDp / 380f);
        } else if (shortDp > 440f) {
            uiScale = Math.min(6.0f, shortDp / 400f);
        } else {
            uiScale = 1.0f;
        }
        updateSafeInsets(null);
        // 按缩放后的有效宽 dp 适配列数：手表 1~2 列、手机 3~4 列、平板/影院巨幕 4~6 列
        float effWidthDp = (w / density) / uiScale;
        int cols = effWidthDp < 240f ? 1
                : (effWidthDp < 420f ? 2
                : (effWidthDp < 540f ? 3
                : (effWidthDp < 860f ? 4
                : (effWidthDp < 1180f ? 5 : 6))));
        if (cols != gridColumns) {
            gridColumns = cols;
            listener.onColumnsAdapted(cols);
        }
    }

    public float getUiScale() { return uiScale; }

    /**
     * 零 JSON 紧凑状态更新: 直接接收 Rust int[11] 头 + \x1e/\x1f 扁平列表
     */
    public void updateStateCompact(int[] hdr, String flatItems) {
        if (hdr == null || hdr.length < 11) return;
        int prevTab = activeTab;
        int prevFocus = focusIndex;
        activeTab = hdr[0];
        appFilter = hdr[1];
        focusIndex = hdr[2];
        themeIndex = Math.max(0, Math.min(4, hdr[3]));
        wallpaperMode = Math.max(0, Math.min(4, hdr[4]));
        hideHints = hdr[5] != 0;
        showSysApps = hdr[6] != 0;
        totalApps = hdr[7];
        totalRoms = hdr[8];
        hasSelectedPlatform = hdr[9] != 0;
        if (hdr.length >= 17) {
            swapAb = hdr[11] != 0;
            deadzonePct = hdr[12];
            orientationMode = hdr[13];
            showHwStats = hdr[14] != 0;
            kioskLock = hdr[15] != 0;
            oledBurnin = hdr[16] != 0;
        }
        if (hdr.length >= 18) {
            sidebarLeft = hdr[17] != 0;
        }
        if (hdr.length >= 21) {
            langIndex = hdr[18];
            boolean nextOnboarded = hdr[19] != 0;
            forcePixelFont = hdr[20] != 0;
            I18n.setForcePixelFont(forcePixelFont);
            int effectiveLang = (langIndex < 0) ? I18n.detectSystemLangIndex() : langIndex;
            I18n.setLanguage(effectiveLang, textPaint);
            if (!nextOnboarded && !welcomeOpen && onboarded) {
                // 首次启动：自动拉起 Switch 风格纯图形化欢迎引导页
                onboarded = false;
                welcomeStep = 0;
                welcomeFocus = effectiveLang;
                welcomeOpen = true;
                kickAnimation();
            } else {
                onboarded = nextOnboarded;
            }
        }

        if (prevTab != activeTab) {
            scroller.forceFinished(true);
            scrollY = 0f;
            settingsScrollY = 0f;
            homeScrollX = 0f;
            targetHomeScrollX = 0f;
            drawerAnim = 0f;
            if (activeTab == 1 || activeTab == 2) {
                waterfallStartMs = android.os.SystemClock.uptimeMillis();
            }
            kickAnimation();
        } else if (prevFocus != focusIndex && activeTab == 0) {
            focusScaleAnim = 0.25f;
            kickAnimation();
        }

        bgDark = T_BG_DARK[themeIndex];
        bgPrimary = T_BG_PRI[themeIndex];
        bgSecondary = T_BG_SEC[themeIndex];
        glowRgb = T_GLOW[themeIndex];
        glowBright = T_GLOW_B[themeIndex];
        cardBg = T_CARD[themeIndex];
        cardFocus = T_CARD_FOC[themeIndex];

        items.clear();
        if (flatItems != null && !flatItems.isEmpty()) {
            int start = 0;
            int len = flatItems.length();
            while (start < len) {
                int end = flatItems.indexOf('\u001e', start);
                if (end < 0) end = len;
                parseFlatItem(flatItems, start, end);
                start = end + 1;
            }
        }
        if (prevTab != activeTab || prevFocus != focusIndex) {
            ensureFocusVisible();
        }
        invalidate();
    }

    private void parseFlatItem(String s, int from, int to) {
        int p1 = s.indexOf('\u001f', from); if (p1 < 0 || p1 > to) return;
        int p2 = s.indexOf('\u001f', p1 + 1); if (p2 < 0 || p2 > to) return;
        int p3 = s.indexOf('\u001f', p2 + 1); if (p3 < 0 || p3 > to) return;
        int p4 = s.indexOf('\u001f', p3 + 1); if (p4 < 0 || p4 > to) return;
        int p5 = s.indexOf('\u001f', p4 + 1); if (p5 < 0 || p5 > to) return;
        int p6 = s.indexOf('\u001f', p5 + 1); if (p6 < 0 || p6 > to) return;
        UiItem it = new UiItem();
        it.id = s.substring(from, p1);
        it.title = s.substring(p1 + 1, p2);
        it.subtitle = s.substring(p2 + 1, p3);
        it.pkg = s.substring(p3 + 1, p4);
        it.badge = s.substring(p4 + 1, p5);
        int flags = (p6 > p5 + 1) ? (s.charAt(p5 + 1) - '0') : 0;
        it.pinned = (flags & 1) != 0;
        it.fav = (flags & 2) != 0;
        it.type = s.substring(p6 + 1, to);
        items.add(it);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density * uiScale;
    }

    /** 支持 Android-x86 / 电视盒子 / 平板外接鼠标滚轮丝滑滚动 */
    public void handleMouseWheelScroll(float vscroll) {
        float delta = -vscroll * dp(54);
        if (langPickerOpen || (welcomeOpen && welcomeStep == 1)) {
            langScrollY = Math.max(0f, Math.min(maxLangScrollY, langScrollY + delta));
            invalidate();
        } else if (pickerOpen) {
            pickerScrollY = Math.max(0f, Math.min(maxPickerScrollY, pickerScrollY + delta));
            invalidate();
        } else if (activeTab == 0 && !welcomeOpen && !menuOpen && !sidebarOpen) {
            homeScrollX = Math.max(0f, Math.min(maxHomeScrollX, homeScrollX + delta));
            targetHomeScrollX = homeScrollX;
            invalidate();
        } else if (activeTab == 3 && !welcomeOpen && !menuOpen && !sidebarOpen) {
            settingsScrollY = Math.max(0f, Math.min(maxSettingsScrollY, settingsScrollY + delta));
            invalidate();
        } else if ((activeTab == 1 || activeTab == 2) && !welcomeOpen && !menuOpen && !sidebarOpen) {
            scrollY = Math.max(0f, Math.min(maxScrollY, scrollY + delta));
            invalidate();
        }
    }

    private void ensureFocusVisible() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || items.isEmpty()) return;

        if (activeTab == 0) {
            float smallSz = dp(64), focusSz = dp(90), gap = dp(14);
            float left = safeLeftPx + focusIndex * (smallSz + gap);
            float right = left + focusSz;
            if (left < targetHomeScrollX + safeLeftPx) {
                targetHomeScrollX = Math.max(0f, left - safeLeftPx);
                kickAnimation();
            } else if (right > targetHomeScrollX + w - safeRightPx) {
                targetHomeScrollX = Math.max(0f, right - w + safeRightPx);
                kickAnimation();
            }
        } else if (activeTab == 1 || activeTab == 2) {
            float tileH = dp(60), gap = dp(10);
            int row = focusIndex / Math.max(1, gridColumns);
            float top = row * (tileH + gap);
            float bottom = top + tileH;
            float viewH = h - safeTopPx - safeBottomPx - dp(72);
            if (top < scrollY) scrollY = Math.max(0f, top - dp(8));
            else if (bottom > scrollY + viewH) scrollY = Math.max(0f, bottom - viewH + dp(16));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // 1. 全主题色联动细腻光河 + 星辰动态壁纸
        drawWallpaper(canvas, w, h);

        // 2. 左侧缩放菜单抽屉丝滑动画 (menuAnim 0 -> 1)
        if (menuAnim > 0.005f) {
            drawAnimatedMenuOverlay(canvas, w, h, menuAnim);
            return;
        }

        // 3. 页面/抽屉滑升过渡动画 + 顶部下拉退出实时跟手位移
        float slideOffsetY = 0f;
        if (drawerAnim < 0.995f) {
            float ease = 1f - (1f - drawerAnim) * (1f - drawerAnim);
            slideOffsetY += (1f - ease) * dp(44);
        }
        if (activeTab == 1 && drawerPullOffset > 0.5f) {
            slideOffsetY += drawerPullOffset;
        }
        if (slideOffsetY > 0.5f) {
            canvas.save();
            canvas.translate(0, slideOffsetY);
            drawMainScene(canvas, w, h, false);
            canvas.restore();
        } else {
            drawMainScene(canvas, w, h, false);
        }

        // 4. 桌内快捷侧边栏覆盖层 (支持左出/右出惯手适配，仅存在于桌面 Activity 内，绝不粘游戏)
        if (sidebarAnim > 0.005f) {
            drawQuickSidebarOverlay(canvas, w, h, sidebarAnim);
        }

        // 5. 一级「+」优雅侧滑「编辑快捷方式」面板 (暗黑玻璃圆角 + 真实图标 + 连续多选)
        if (pickerAnim > 0.005f) {
            drawShortcutPickerOverlay(canvas, w, h, pickerAnim);
        }

        // 6. 设置页 16 国语言大网格浮层
        if (langPickerOpen) {
            drawLangPickerOverlay(canvas, w, h);
        }

        // 7. 任天堂 Switch 风格首次启动纯图形化欢迎引导页 (零识字门槛)
        if (welcomeOpen) {
            drawWelcomeOverlay(canvas, w, h);
        }
    }

    private void drawWallpaper(Canvas canvas, int w, int h) {
        // 模式 3 (本地视频壁纸) / 模式 4 (Wallpaper Engine / 系统动态壁纸): 保持背景透明，直接透出底层视频或 WE！
        if (wallpaperMode == 3 || wallpaperMode == 4) {
            // 仅叠加极轻微暗角层确保文字清晰可读，进抽屉时略微加深
            int veilAlpha = (int) (36 + 70 * drawerDepth);
            wallPaint.reset();
            wallPaint.setStyle(Paint.Style.FILL);
            wallPaint.setColor((veilAlpha << 24) | 0x050A14);
            canvas.drawRect(0, 0, w, h, wallPaint);
            return;
        }

        // 模式 0 (低配纯色极简): 0 动画计算、0 纹理内存，直接绘纯色底
        if (wallpaperMode == 0) {
            wallPaint.reset();
            wallPaint.setStyle(Paint.Style.FILL);
            wallPaint.setColor(bgPrimary);
            canvas.drawRect(0, 0, w, h, wallPaint);
            return;
        }

        // 模式 1 (本地图片壁纸): 居中裁切铺满 + 进抽屉平滑缩放景深
        if (wallpaperMode == 1) {
            wallPaint.reset();
            wallPaint.setFilterBitmap(!lowEndMode);
            wallPaint.setStyle(Paint.Style.FILL);
            if (wallpaperBitmap != null && !wallpaperBitmap.isRecycled()) {
                float bw = wallpaperBitmap.getWidth();
                float bh = wallpaperBitmap.getHeight();
                float scale = Math.max(w / bw, h / bh) * (1.0f + 0.08f * drawerDepth);
                float dw = bw * scale, dh = bh * scale;
                float left = (w - dw) * 0.5f, top = (h - dh) * 0.5f;
                srcRect.set(0, 0, (int) bw, (int) bh);
                tmpRect.set(left, top, left + dw, top + dh);
                canvas.drawBitmap(wallpaperBitmap, srcRect, tmpRect, wallPaint);
                int veilAlpha = (int) (55 + 65 * drawerDepth);
                wallPaint.setColor((veilAlpha << 24) | 0x050A14);
                canvas.drawRect(0, 0, w, h, wallPaint);
            } else {
                wallPaint.setColor(bgPrimary);
                canvas.drawRect(0, 0, w, h, wallPaint);
            }
            return;
        }

        // 模式 2 (高配动态星辰流光壁纸):
        //   - Android 13+: 原生 Skia-Vulkan RuntimeShader (同 RenderPass 0 拷贝 1 DrawCall)
        //   - Android 4.1~12: 底层 Rust OpenGL ES 2.0 SurfaceView 活跃时直接透出并驱动 GPU 渲染
        if (Build.VERSION.SDK_INT >= 33 && !lowEndMode && !agslAutoDisabled && drawWallpaperGpuShader(canvas, w, h)) {
            long nowMs = android.os.SystemClock.uptimeMillis();
            if (lastFrameTickMs > 0L) {
                long dt = nowMs - lastFrameTickMs;
                // 实时帧率哨兵 Level 2 -> Level 1：只要实测帧耗时 > 22ms (< 45 FPS)，立刻无感切入零 Path 硬件贴图光河！
                if (dt > 22L && dt < 500L) {
                    if (++slowFrameStreak >= 4) {
                        agslAutoDisabled = true;
                        slowFrameStreak = 0;
                    }
                } else if (dt <= 19L) {
                    slowFrameStreak = 0;
                }
            }
            lastFrameTickMs = nowMs;
            return;
        }
        if (glesWallActive) {
            RustCore.glesRender(getAnimTimeSec(), drawerDepth, bgDark, bgSecondary, glowRgb, glowBright);
            return;
        }

        // 预渲染静态深空底图 (480p) + 双层独立高分无缝丝绸光丝纹理 (960x240)：
        // 彻底告别粗面条粘连，疏朗飘逸且保持零 SW Path Mask 满帧 60 FPS！
        if (bgStaticCache == null || bgStaticCache.isRecycled()
                || waveLayerA == null || waveLayerA.isRecycled()
                || waveLayerB == null || waveLayerB.isRecycled()
                || lastStaticTheme != themeIndex || lastStaticW != w || lastStaticH != h) {
            rebuildWallpaperTextures(w, h);
        }

        wallPaint.reset();
        wallPaint.setAntiAlias(false);
        wallPaint.setFilterBitmap(true);
        wallPaint.setDither(true);
        wallPaint.setStyle(Paint.Style.FILL);
        wallPaint.setAlpha(255);

        if (bgStaticCache != null && !bgStaticCache.isRecycled()) {
            srcRect.set(0, 0, bgStaticCache.getWidth(), bgStaticCache.getHeight());
            tmpRect.set(0, 0, w, h);
            canvas.drawBitmap(bgStaticCache, srcRect, tmpRect, wallPaint);
        } else {
            wallPaint.setColor(bgPrimary);
            canvas.drawRect(0, 0, w, h, wallPaint);
        }

        // Level 0 极古董机自动冻结动态层，保底 < 2ms 满帧
        if (motionWallFrozen) return;

        // 监测 Level 1 实际帧率：若在极端古董单核机上仍 > 34ms，自动降级至 Level 0 静态保命
        long nowMs = android.os.SystemClock.uptimeMillis();
        if (lastFrameTickMs > 0L && (isDragging || !scroller.isFinished())) {
            long dt = nowMs - lastFrameTickMs;
            if (dt > 34L && dt < 400L) {
                if (++slowFrameStreak >= 10) motionWallFrozen = true;
            } else if (dt <= 24L) {
                slowFrameStreak = 0;
            }
        }
        lastFrameTickMs = nowMs;

        // 进抽屉景深联动: 视角平滑拉近 + 光河整体抬升 (纯 GPU 矩阵变换，零 Path 重建)
        float depth = drawerDepth;
        float zoom = 1.0f + 0.14f * depth;
        float liftY = -h * 0.12f * depth;

        canvas.save();
        canvas.scale(zoom, zoom, w * 0.5f, h * 0.55f);
        canvas.translate(0f, liftY);

        float t = dynamicWallpaper ? (((nowMs - animStartMs) * 0.00088f) % 628.3185f) : 1.4f;

        // 2. 双层独立反向视差丝绸流光 (各自独立轻纱 + 纤细单边高光丝，疏朗飘逸绝不粘连！)
        if (waveLayerA != null && !waveLayerA.isRecycled() && waveLayerB != null && !waveLayerB.isRecycled()) {
            int bw = waveLayerA.getWidth(), bh = waveLayerA.getHeight();
            srcRect.set(0, 0, bw, bh);
            float stripH = h * 0.46f;
            float baseTop = h * 0.46f;

            // 远景层 A: 缓慢向左飘逸
            float offA = ((t * 0.042f) % 1.0f) * w;
            wallPaint.setAlpha(215);
            tmpRect.set(-offA, baseTop, w - offA, baseTop + stripH);
            canvas.drawBitmap(waveLayerA, srcRect, tmpRect, wallPaint);
            tmpRect.set(w - offA, baseTop, w * 2f - offA, baseTop + stripH);
            canvas.drawBitmap(waveLayerA, srcRect, tmpRect, wallPaint);

            // 近景层 B: 反向缓慢向右轻盈交错，垂直错开留出通透空气感
            float offB = ((1.0f - (t * 0.068f % 1.0f)) % 1.0f) * w;
            float topB = baseTop + h * 0.055f;
            wallPaint.setAlpha(205);
            tmpRect.set(-offB, topB, w - offB, topB + stripH * 0.94f);
            canvas.drawBitmap(waveLayerB, srcRect, tmpRect, wallPaint);
            tmpRect.set(w - offB, topB, w * 2f - offB, topB + stripH * 0.94f);
            canvas.drawBitmap(waveLayerB, srcRect, tmpRect, wallPaint);
            wallPaint.setAlpha(255);
        }

        // 3. 细腻星辰微粒 (轻量硬件实心圆，无 Path 光栅化)
        wallPaint.setAntiAlias(true);
        wallPaint.setStyle(Paint.Style.FILL);
        int pLimit = (lowEndMode || agslAutoDisabled) ? 26 : 52;
        for (int i = 0; i < pLimit; i++) {
            float u = (pU[i] + t * pSpeed[i]) % 1.0f;
            float px = u * w;
            float py = h * (0.14f + (pBand[i] * 0.5f + 0.5f) * 0.74f) + (float) Math.sin(t * 0.9f + pPhase[i]) * dp(5);
            float twinkle = 0.40f + 0.60f * (float) Math.sin(t * 2.1f + pPhase[i] * 2.2f);
            float rad = dp(pSize[i] * 0.95f);
            int starRgb = (i % 3 == 0) ? 0xFFFFFF : ((i % 3 == 1) ? glowBright : glowRgb);
            wallPaint.setColor(((int) (185 * twinkle) << 24) | starRgb);
            canvas.drawCircle(px, py, rad, wallPaint);
        }
        canvas.restore();
    }

    /** 一次性离屏预渲染：深空双光源底图 + 周期无缝丝绸光河纹理 (切换主题才重建一次，平时 0 CPU 开销) */
    private void rebuildWallpaperTextures(int w, int h) {
        int cw = 480, ch = Math.max(180, (int) (480f * h / Math.max(1, w)));
        try {
            if (bgStaticCache != null && !bgStaticCache.isRecycled()) bgStaticCache.recycle();
            bgStaticCache = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(bgStaticCache);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            bp.setShader(new LinearGradient(0, 0, 0, ch,
                    new int[]{bgDark, bgPrimary, bgSecondary, bgDark},
                    new float[]{0f, 0.36f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            bc.drawRect(0, 0, cw, ch, bp);
            bp.setShader(new RadialGradient(cw * 0.14f, ch * 0.14f, Math.max(cw, ch) * 0.55f,
                    new int[]{(0x42 << 24) | glowRgb, (0x14 << 24) | glowRgb, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            bc.drawRect(0, 0, cw, ch, bp);
            bp.setShader(new RadialGradient(cw * 0.50f, ch * 0.74f, cw * 0.48f,
                    new int[]{(0x5C << 24) | glowRgb, (0x24 << 24) | glowRgb, 0x00000000},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            bc.drawRect(0, 0, cw, ch, bp);

            // 预渲染两张独立 1280x280 超清「根根分明」光纤曲线纹理 (彻底去掉发白雾带，保留清晰深空缝隙！)
            int sw = 1280, sh = 280;
            if (waveLayerA != null && !waveLayerA.isRecycled()) waveLayerA.recycle();
            if (waveLayerB != null && !waveLayerB.isRecycled()) waveLayerB.recycle();
            waveLayerA = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
            waveLayerB = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);

            // 层 A: 4 根清晰疏朗、间距分明的纤细光纤丝
            Canvas ca = new Canvas(waveLayerA);
            drawCrispFiberLine(ca, sw, sh, sh * 0.24f, sh * 0.11f, sh * 0.028f, 0.00f, 1.05f, 0xA8);
            drawCrispFiberLine(ca, sw, sh, sh * 0.42f, sh * 0.13f, sh * 0.032f, 1.45f, 1.35f, 0xDC);
            drawCrispFiberLine(ca, sw, sh, sh * 0.62f, sh * 0.10f, sh * 0.025f, 2.95f, 0.95f, 0x8E);
            drawCrispFiberLine(ca, sw, sh, sh * 0.80f, sh * 0.09f, sh * 0.022f, 4.40f, 1.15f, 0xB4);

            // 层 B: 3 根反向交错飘动的晶莹主光丝，与层 A 交织出根根分明的立体层次
            Canvas cb = new Canvas(waveLayerB);
            drawCrispFiberLine(cb, sw, sh, sh * 0.32f, sh * 0.14f, sh * 0.034f, 0.85f, 1.25f, 0xC8);
            drawCrispFiberLine(cb, sw, sh, sh * 0.54f, sh * 0.15f, sh * 0.038f, 2.65f, 1.50f, 0xEE);
            drawCrispFiberLine(cb, sw, sh, sh * 0.74f, sh * 0.11f, sh * 0.026f, 4.95f, 1.00f, 0x98);

            lastStaticW = w; lastStaticH = h; lastStaticTheme = themeIndex;
        } catch (Throwable ignored) {
            bgStaticCache = null;
            waveLayerA = null;
            waveLayerB = null;
        }
    }

    /** 绘制单根「根根分明」晶莹光纤曲线：仅 2px 窄主题光晕 + 1px 锐利白芯，零脏雾粘连 */
    private void drawCrispFiberLine(Canvas c, int sw, int sh, float yBase, float amp1, float amp2,
                                    float phase, float corePx, int alpha) {
        Paint wp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        wp.setStyle(Paint.Style.STROKE);
        wp.setStrokeCap(Paint.Cap.ROUND);
        wp.setStrokeJoin(Paint.Join.ROUND);

        Path curve = new Path();
        int steps = 128;
        for (int i = 0; i <= steps; i++) {
            float u = (float) i / steps;
            float x = u * sw;
            float y = yBase + (float) Math.sin(u * 6.283185f + phase) * amp1
                    + (float) Math.cos(u * 12.56637f - phase * 0.75f) * amp2;
            if (i == 0) curve.moveTo(x, y); else curve.lineTo(x, y);
        }

        // 1. 极窄柔和主题色微晕 (宽度克制，绝不漫过相邻线条)
        wp.setStrokeWidth(corePx * 3.0f);
        wp.setColor(((alpha / 6) << 24) | glowRgb);
        c.drawPath(curve, wp);

        // 2. 清晰主题色亮线
        wp.setStrokeWidth(corePx * 1.35f);
        wp.setColor(((alpha * 3 / 4) << 24) | glowBright);
        c.drawPath(curve, wp);

        // 3. 极细纯白高光丝芯 (根根分明的关键！)
        wp.setStrokeWidth(Math.max(0.75f, corePx * 0.62f));
        wp.setColor((alpha << 24) | 0xFFFFFF);
        c.drawPath(curve, wp);
    }

    @SuppressWarnings("NewApi")
    private boolean drawWallpaperGpuShader(Canvas canvas, int w, int h) {
        try {
            if (!gpuShaderInitTried) {
                gpuShaderInitTried = true;
                gpuRuntimeShader = new android.graphics.RuntimeShader(AGSL_STAR_WAVE);
            }
            if (!(gpuRuntimeShader instanceof android.graphics.RuntimeShader)) return false;
            android.graphics.RuntimeShader sh = (android.graphics.RuntimeShader) gpuRuntimeShader;
            float t = dynamicWallpaper ? (((android.os.SystemClock.uptimeMillis() - animStartMs) * 0.00095f) % 628.3185f) : 1.4f;
            sh.setFloatUniform("uRes", (float) w, (float) h);
            sh.setFloatUniform("uTime", t);
            sh.setFloatUniform("uDepth", drawerDepth);
            sh.setFloatUniform("uBgDark", ((bgDark >> 16) & 0xFF) / 255f, ((bgDark >> 8) & 0xFF) / 255f, (bgDark & 0xFF) / 255f);
            sh.setFloatUniform("uBgMid", ((bgSecondary >> 16) & 0xFF) / 255f, ((bgSecondary >> 8) & 0xFF) / 255f, (bgSecondary & 0xFF) / 255f);
            sh.setFloatUniform("uGlow", ((glowRgb >> 16) & 0xFF) / 255f, ((glowRgb >> 8) & 0xFF) / 255f, (glowRgb & 0xFF) / 255f);
            sh.setFloatUniform("uGlowBright", ((glowBright >> 16) & 0xFF) / 255f, ((glowBright >> 8) & 0xFF) / 255f, (glowBright & 0xFF) / 255f);

            wallPaint.reset();
            wallPaint.setDither(true);
            wallPaint.setShader(sh);
            canvas.drawRect(0, 0, w, h, wallPaint);
            wallPaint.setShader(null);
            return true;
        } catch (Throwable ignored) {
            gpuRuntimeShader = null;
            return false;
        }
    }

    private void drawMainScene(Canvas canvas, int w, int h, boolean isPreview) {
        drawTopSystemStatus(canvas, w);
        switch (activeTab) {
            case 0: drawHomePage(canvas, w, h, isPreview); break;
            case 1: drawAppDrawerPage(canvas, w, h, isPreview); break;
            case 2: drawEmulatorPage(canvas, w, h, isPreview); break;
            case 3: drawSettingsPage(canvas, w, h, isPreview); break;
        }
    }

    // 安全留白下移内收后的状态栏 (绝不被圆角/折角屏遮挡)
    private void drawTopSystemStatus(Canvas canvas, int w) {
        float y = safeTopPx + dp(10);
        String timeStr = timeFmt.format(new Date());
        int bat = getBatteryPercent();

        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(11));
        textPaint.setColor(0xD8FFFFFF);
        canvas.drawText(timeStr, safeLeftPx, y, textPaint);

        if (showHwStats && !hwStatsText.isEmpty() && (w - safeLeftPx - safeRightPx) >= dp(240)) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(10));
            textPaint.setColor(0x99FFFFFF);
            canvas.drawText(hwStatsText, safeLeftPx + dp(46), y, textPaint);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(11));
            textPaint.setColor(0xD8FFFFFF);
        }

        String batTxt = bat + "%";
        float bw = textPaint.measureText(batTxt);
        float rx = w - safeRightPx;
        textPaint.setColor(cachedCharging ? 0xFF6EE7B7 : 0xD8FFFFFF);
        canvas.drawText(batTxt, rx - bw, y, textPaint);

        float bRight = rx - bw - dp(6);
        float bLeft = bRight - dp(18);
        float bTop = y - dp(8);
        float bBot = y + dp(1);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(cachedCharging ? 0xFF6EE7B7 : 0xCCFFFFFF);
        tmpRect.set(bLeft, bTop, bRight - dp(2), bBot);
        canvas.drawRoundRect(tmpRect, dp(2), dp(2), paint);
        paint.setStyle(Paint.Style.FILL);
        float fillW = (tmpRect.width() - dp(3)) * (bat / 100f);
        paint.setColor(cachedCharging ? 0xFF34D399 : (bat <= 20 ? 0xFFEF4444 : 0xCCFFFFFF));
        canvas.drawRect(bLeft + dp(1.5f), bTop + dp(1.5f), bLeft + dp(1.5f) + fillW, bBot - dp(1.5f), paint);
        paint.setColor(cachedCharging ? 0xFF6EE7B7 : 0xCCFFFFFF);
        canvas.drawRect(bRight - dp(2), bTop + dp(2.5f), bRight, bBot - dp(2.5f), paint);

        // 充电实时闪电图标 (插拔电源毫秒级响应)
        if (cachedCharging) {
            float bx = bLeft - dp(6.5f);
            float by = (bTop + bBot) * 0.5f;
            Path bolt = new Path();
            bolt.moveTo(bx + dp(1.2f), by - dp(4.8f));
            bolt.lineTo(bx - dp(2.4f), by + dp(0.4f));
            bolt.lineTo(bx + dp(0.2f), by + dp(0.4f));
            bolt.lineTo(bx - dp(1.2f), by + dp(4.8f));
            bolt.lineTo(bx + dp(2.5f), by - dp(0.5f));
            bolt.lineTo(bx - dp(0.1f), by - dp(0.5f));
            bolt.close();
            paint.setColor(0xFF34D399);
            canvas.drawPath(bolt, paint);
        }
    }

    // ==================== 1. 首页 ====================
    private void drawHomePage(Canvas canvas, int w, int h, boolean isPreview) {
        float navY = safeTopPx + dp(34);
        if (!isPreview) topTabRects.clear();
        String[] homeTabs = {I18n.t(I18n.K_TAB_HOME), I18n.t(I18n.K_TAB_EMU)};
        int[] homeTabIds = {0, 2};
        float tx = safeLeftPx;
        for (int i = 0; i < homeTabs.length; i++) {
            boolean sel = (activeTab == homeTabIds[i]);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(14));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0x99FFFFFF);
            float tw = I18n.measureText(homeTabs[i], textPaint);
            I18n.drawText(canvas, homeTabs[i], tx, navY + dp(3), textPaint);
            if (sel) {
                paint.setColor(0xFFFFFFFF);
                tmpRect.set(tx + tw / 2f - dp(7), navY + dp(9), tx + tw / 2f + dp(7), navY + dp(12.2f));
                canvas.drawRoundRect(tmpRect, dp(2), dp(2), paint);
            }
            if (!isPreview) topTabRects.add(new RectF(tx - dp(8), navY - dp(16), tx + tw + dp(8), navY + dp(16)));
            tx += tw + dp(24);
        }

        float iconY = navY - dp(1);
        float srX = w - safeRightPx - dp(10);
        if (!isPreview) searchBtnRect.set(srX - dp(16), iconY - dp(16), srX + dp(16), iconY + dp(16));
        drawSearchIcon(canvas, srX, iconY);

        float rfX = srX - dp(38);
        if (!isPreview) refreshBtnRect.set(rfX - dp(16), iconY - dp(16), rfX + dp(16), iconY + dp(16));
        drawRefreshIcon(canvas, rfX, iconY);

        // 中央超大时钟 + 日期星期 (开启 OLED 防烧屏且静止超过 2 分钟时自动缓慢像素微移 + 柔暗护屏)
        Date now = new Date();
        String bigTime = timeFmt.format(now);
        Calendar cal = Calendar.getInstance();
        String dateLine = dateFmt.format(now) + " " + WEEK_DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1];

        long idleMs = android.os.SystemClock.uptimeMillis() - lastUserInputMs;
        float burnShiftX = 0f, burnShiftY = 0f;
        int clockColor = 0xFFFFFFFF;
        if (oledBurnin && idleMs > 120_000L) {
            float phase = (idleMs / 15_000f);
            burnShiftX = (float) Math.sin(phase) * dp(18);
            burnShiftY = (float) Math.cos(phase * 0.7f) * dp(10);
            clockColor = 0xAAFFFFFF;
        }

        // 中央时钟 + 日期：基于顶栏与底部聚焦图标之间的真实可用中空区动态居中与自适应字号，绝不撞车！
        float baseBottom = h - safeBottomPx - dp(44);
        float midTop = navY + dp(20);
        float midBot = baseBottom - dp(112);
        float midH = Math.max(dp(44), midBot - midTop);
        float clockSz = Math.min(dp(56), Math.max(dp(28), midH * 0.44f));
        float clockY = midTop + midH * 0.50f + clockSz * 0.24f + burnShiftY;

        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(clockSz);
        textPaint.setColor(clockColor);
        float btW = textPaint.measureText(bigTime);
        canvas.drawText(bigTime, (w - btW) / 2f + burnShiftX, clockY, textPaint);

        if (midH >= dp(62)) {
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(Math.min(dp(12.5f), clockSz * 0.25f));
            textPaint.setColor(0xCCFFFFFF);
            float dlW = textPaint.measureText(dateLine);
            canvas.drawText(dateLine, (w - dlW) / 2f + burnShiftX, clockY + dp(22), textPaint);
        }

        // 底部 PS5 风格实色方图标横排 (带安全区裁切、超前预取、精准滚动与横向滚动微条，放 50 个图标也稳如泰山)
        float smallSz = dp(64);
        float focusSz = smallSz + (dp(90) - smallSz) * focusScaleAnim;
        float gap = dp(14);
        float stripLeft = safeLeftPx;
        float stripRight = w - safeRightPx;

        float totalStripW = safeLeftPx + safeRightPx + dp(20)
                + Math.max(0, items.size() - 1) * (smallSz + gap)
                + (items.isEmpty() ? 0 : dp(90));
        maxHomeScrollX = Math.max(0f, totalStripW - w);
        if (homeScrollX > maxHomeScrollX) homeScrollX = maxHomeScrollX;
        if (homeScrollX < 0f) homeScrollX = 0f;
        if (targetHomeScrollX > maxHomeScrollX) targetHomeScrollX = maxHomeScrollX;

        if (!isPreview) cardRects.clear();
        canvas.save();
        canvas.clipRect(stripLeft - dp(6), baseBottom - dp(112), stripRight + dp(6), baseBottom + dp(10));
        float curX = stripLeft - homeScrollX;
        float prefetchSpan = (smallSz + gap) * 2.2f;
        for (int i = 0; i < items.size(); i++) {
            boolean focused = (i == focusIndex && !isPreview);
            float sz = focused ? focusSz : smallSz;
            float top = baseBottom - sz;
            RectF r = new RectF(curX, top, curX + sz, baseBottom);
            if (!isPreview) cardRects.add(r);
            curX += sz + gap;

            UiItem it = items.get(i);
            // 左右各超前预取 2 格图标，放多图标快速横滑零白块
            if (r.right >= stripLeft - prefetchSpan && r.left <= stripRight + prefetchSpan) {
                if (!it.pkg.isEmpty() && iconCache != null && iconCache.get(it.pkg) == null) {
                    listener.onRequestIcon(it.pkg);
                }
            }
            if (r.right < stripLeft - dp(8) || r.left > stripRight + dp(8)) continue;
            drawPs5SolidSquareIcon(canvas, r, it, focused);
            // 空首页轻引导：尚未固定任何游戏时，给「+」按钮加一圈柔和脉冲提示，加完第 1 个游戏自动永久消失
            if (!isPreview && "home_add".equals(it.type) && items.size() <= 2 && !kioskLock) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(getAnimTimeSec() * 3.2f);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.0f));
                paint.setColor((((int) (0x45 + 0x95 * pulse)) << 24) | glowBright);
                float pad = dp(3.5f + 2.5f * pulse);
                canvas.drawRoundRect(new RectF(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad), dp(18), dp(18), paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        canvas.restore();

        // 一级放多图标超出单屏时，底部显示精致横向滚动微条
        if (maxHomeScrollX > dp(8) && !isPreview) {
            float barW = Math.min(dp(140), (stripRight - stripLeft) * 0.35f);
            float barL = (w - barW) * 0.5f;
            float barY = baseBottom + dp(5);
            paint.setColor(0x22FFFFFF);
            canvas.drawRoundRect(new RectF(barL, barY, barL + barW, barY + dp(2.6f)), dp(1.3f), dp(1.3f), paint);
            float thumbW = Math.max(dp(24), barW * ((stripRight - stripLeft) / Math.max(1f, totalStripW)));
            float thumbL = barL + (barW - thumbW) * (homeScrollX / maxHomeScrollX);
            paint.setColor(0x99FFFFFF);
            canvas.drawRoundRect(new RectF(thumbL, barY, thumbL + thumbW, barY + dp(2.6f)), dp(1.3f), dp(1.3f), paint);
        }

        if (!items.isEmpty() && focusIndex >= 0 && focusIndex < items.size() && focusIndex < cardRects.size()) {
            RectF fr = cardRects.get(focusIndex);
            // 仅当焦点卡片在屏幕可见区内时绘制悬浮标题，并按真实宽度防止右边界溢出
            if (fr.right >= stripLeft && fr.left <= stripRight) {
                String fTitle = items.get(focusIndex).title;
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(dp(14.5f));
                textPaint.setColor(0xF5FFFFFF);
                float maxTitleW = Math.min(dp(240), stripRight - stripLeft);
                String ellip = TextUtils.ellipsize(fTitle, textPaint, maxTitleW, TextUtils.TruncateAt.END).toString();
                float tw = I18n.measureText(ellip, textPaint);
                float titleX = Math.max(stripLeft, Math.min(stripRight - tw, fr.left));
                I18n.drawText(canvas, ellip, titleX, fr.top - dp(12), textPaint);
            }
        }

        // 底部三段 HUD (儿童锁模式下隐藏抽屉与菜单，仅保留左下角解锁入口)
        float botY = h - safeBottomPx - dp(14);
        if (kioskLock) {
            RectF mb = new RectF(safeLeftPx, botY - dp(13), safeLeftPx + dp(116), botY + dp(13));
            if (!isPreview) menuBtnRect.set(mb);
            paint.setColor(0x88050A14);
            canvas.drawRoundRect(mb, dp(13), dp(13), paint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(0xCCFFFFFF);
            canvas.drawText("游戏锁 · 点击解锁", mb.left + dp(12), mb.centerY() + dp(3.8f), textPaint);
            if (!isPreview) drawerHandleRect.setEmpty();
            return;
        }

        RectF mb = new RectF(safeLeftPx, botY - dp(13), safeLeftPx + dp(68), botY + dp(13));
        if (!isPreview) menuBtnRect.set(mb);
        paint.setColor(0x88050A14);
        canvas.drawRoundRect(mb, dp(13), dp(13), paint);
        drawMenuButtonBadge(canvas, mb.left + dp(14), mb.centerY());
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xEEFFFFFF);
        I18n.drawText(canvas, I18n.t(I18n.K_MENU_BTN), mb.left + dp(28), mb.centerY() + dp(4), textPaint);

        RectF dh = new RectF(w / 2f - dp(32), botY - dp(10), w / 2f + dp(32), botY + dp(10));
        if (!isPreview) drawerHandleRect.set(dh);
        paint.setColor(0x701E293B);
        canvas.drawRoundRect(dh, dp(10), dp(10), paint);
        drawDotsIcon(canvas, dh.centerX() - dp(4.5f), dh.centerY(), dp(8.5f));
        Path tri = new Path();
        tri.moveTo(w / 2f, dh.top - dp(6.5f));
        tri.lineTo(w / 2f - dp(3.8f), dh.top - dp(2));
        tri.lineTo(w / 2f + dp(3.8f), dh.top - dp(2));
        tri.close();
        paint.setColor(0xBBFFFFFF);
        canvas.drawPath(tri, paint);

        // 窄屏/方屏防底栏撞车：仅在右侧有足够空间时显示完整 4 键提示，否则精简为 2 键
        if (!hideHints) {
            float availHintW = (w * 0.5f - dp(42)) - safeRightPx;
            if (availHintW >= dp(185)) {
                drawMonochromeGamepadHintBar(canvas, w - safeRightPx, botY,
                        new String[]{"A", "X", "Y", "R1+↓"},
                        new String[]{I18n.t(I18n.K_HINT_LAUNCH), I18n.t(I18n.K_HINT_PIN), I18n.t(I18n.K_HINT_SEARCH), I18n.t(I18n.K_HINT_SIDEBAR)});
            } else if (availHintW >= dp(96)) {
                drawMonochromeGamepadHintBar(canvas, w - safeRightPx, botY,
                        new String[]{"A", "R1+↓"},
                        new String[]{I18n.t(I18n.K_HINT_LAUNCH), I18n.t(I18n.K_HINT_SIDEBAR)});
            }
        }
    }

    // ==================== 2. 全部应用抽屉 (跟手惯性滚动 + 自动列数) ====================
    private void drawAppDrawerPage(Canvas canvas, int w, int h, boolean isPreview) {
        float navY = safeTopPx + dp(34);
        if (!isPreview) backBtnRect.set(safeLeftPx - dp(6), navY - dp(14), safeLeftPx + dp(26), navY + dp(14));
        drawDotsIcon(canvas, safeLeftPx, navY - dp(1), dp(13));

        if (!isPreview) filterRects.clear();
        String[] filterLabels = {I18n.t(I18n.K_FILTER_ALL), I18n.t(I18n.K_FILTER_GAMES), I18n.t(I18n.K_FILTER_APPS), I18n.t(I18n.K_FILTER_FAV)};
        float fx = safeLeftPx + dp(38);
        for (int i = 0; i < filterLabels.length; i++) {
            boolean sel = (i == appFilter);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(14));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0x88FFFFFF);
            float tw = I18n.measureText(filterLabels[i], textPaint);
            I18n.drawText(canvas, filterLabels[i], fx, navY + dp(3), textPaint);
            if (sel) {
                paint.setColor(0xFFFFFFFF);
                tmpRect.set(fx + tw / 2f - dp(7), navY + dp(8), fx + tw / 2f + dp(7), navY + dp(11.5f));
                canvas.drawRoundRect(tmpRect, dp(2), dp(2), paint);
            }
            if (!isPreview) filterRects.add(new RectF(fx - dp(6), navY - dp(15), fx + tw + dp(6), navY + dp(15)));
            fx += tw + dp(20);
        }

        float srX = w - safeRightPx - dp(10);
        if (!isPreview) searchBtnRect.set(srX - dp(16), navY - dp(16), srX + dp(16), navY + dp(16));
        drawSearchIcon(canvas, srX, navY - dp(1));

        // 右侧 A-Z 索引条 (实色不透明深色胶囊，去掉半透明发糊)
        float alphaW = dp(18);
        float alphaRight = w - safeRightPx + dp(4);
        float alphaLeft = alphaRight - alphaW;
        float cTop = navY + dp(24);
        float cBot = h - safeBottomPx - dp(6);
        if (!isPreview) alphaBarRect.set(alphaLeft, cTop, alphaRight, cBot);
        paint.setColor(0xFF0E1626);
        canvas.drawRoundRect(alphaBarRect, dp(9), dp(9), paint);
        float stepY = (cBot - cTop - dp(8)) / ALPHA_INDEX.length;
        int alphaStride = stepY < dp(8.5f) ? 2 : 1; // 极矮屏自动隔项抽稀显示，绝不重叠糊成一团
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(7.5f));
        textPaint.setColor(0xAAFFFFFF);
        for (int i = 0; i < ALPHA_INDEX.length; i += alphaStride) {
            float ay = cTop + dp(9) + i * stepY;
            float aw = textPaint.measureText(ALPHA_INDEX[i]);
            canvas.drawText(ALPHA_INDEX[i], alphaLeft + (alphaW - aw) / 2f, ay, textPaint);
        }

        canvas.save();
        canvas.clipRect(0, cTop, alphaLeft - dp(6), cBot);

        int cols = Math.max(1, gridColumns);
        float leftMargin = safeLeftPx + dp(24);
        float rightMargin = (w - alphaLeft) + dp(12);
        float gap = dp(10);
        float tileW = (w - leftMargin - rightMargin - gap * (cols - 1)) / cols;
        float tileH = dp(60);

        int totalRows = (items.size() + cols - 1) / cols;
        maxScrollY = Math.max(0f, dp(12) + totalRows * (tileH + gap) - (cBot - cTop));
        if (scrollY > maxScrollY) scrollY = maxScrollY;
        if (scrollY < 0f) scrollY = 0f;

        if (!isPreview) cardRects.clear();
        if (items.isEmpty()) {
            // 空状态清晰提示 (如收藏为空或搜索无结果，避免空白让用户以为卡死)
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(13.5f));
            textPaint.setColor(0x88FFFFFF);
            String emptyTxt = searchQuery.isEmpty() ? "—" : ("No Match: " + searchQuery);
            canvas.drawText(emptyTxt, (leftMargin + alphaLeft) * 0.5f - textPaint.measureText(emptyTxt) * 0.5f, (cTop + cBot) * 0.5f, textPaint);
        }
        String lastLetter = "";
        long wfElapsed = android.os.SystemClock.uptimeMillis() - waterfallStartMs;
        float prefetchTop = cTop - (tileH + gap) * 2f;
        float prefetchBot = cBot + (tileH + gap) * 2f;

        for (int i = 0; i < items.size(); i++) {
            int r = i / cols;
            int c = i % cols;
            float left = leftMargin + c * (tileW + gap);
            float top = cTop + dp(4) + r * (tileH + gap) - scrollY;
            RectF rect = new RectF(left, top, left + tileW, top + tileH);
            if (!isPreview) cardRects.add(rect);

            // 超前预取上下 2 行图标，滑到哪直接秒出零白块！
            if (rect.bottom < prefetchTop || rect.top > prefetchBot) continue;
            UiItem it = items.get(i);
            if (!it.pkg.isEmpty() && iconCache != null && iconCache.get(it.pkg) == null) {
                listener.onRequestIcon(it.pkg);
            }
            if (rect.bottom < cTop || rect.top > cBot) continue;

            // 丝滑瀑布流错峰入场 (按行与列阶梯错峰 26ms，Cubic-Out 柔滑上浮)
            float wfY = 0f;
            int wfAlpha = 255;
            if (!isPreview && wfElapsed < 520L) {
                int visOrder = Math.min(18, r * 2 + c);
                float localT = (wfElapsed - visOrder * 24f) / 240f;
                if (localT <= 0f) {
                    continue;
                } else if (localT < 1f) {
                    float inv = 1f - localT;
                    float ease = 1f - inv * inv * inv; // Cubic-Out
                    wfY = (1f - ease) * dp(28);
                    wfAlpha = (int) (255 * ease);
                }
            }

            if (c == 0) {
                String letter = firstIndexLetter(it.title);
                if (!letter.equals(lastLetter)) {
                    lastLetter = letter;
                    textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                    textPaint.setTextSize(dp(12));
                    textPaint.setColor(((int) (0xCC * (wfAlpha / 255f)) << 24) | 0xFFFFFF);
                    canvas.drawText(letter, safeLeftPx, rect.centerY() + dp(4) + wfY, textPaint);
                }
            }

            if (wfY > 0.1f || wfAlpha < 255) {
                RectF shifted = new RectF(rect.left, rect.top + wfY, rect.right, rect.bottom + wfY);
                drawHorizontalAppTile(canvas, shifted, it, i == focusIndex && !isPreview, wfAlpha);
            } else {
                drawHorizontalAppTile(canvas, rect, it, i == focusIndex && !isPreview, 255);
            }
        }
        canvas.restore();
        // 底部统一手柄提示栏 (应用抽屉)
        if (!hideHints && !isPreview) {
            drawMonochromeGamepadHintBar(canvas, w - safeRightPx, h - safeBottomPx - dp(12),
                    new String[]{"A", "B", "X", "Y"},
                    new String[]{I18n.t(I18n.K_HINT_LAUNCH), I18n.t(I18n.K_HINT_BACK), I18n.t(I18n.K_HINT_PIN), I18n.t(I18n.K_FILTER_ALL)});
        }
    }

    // ==================== 3. 开放式自定义模拟器页 ====================
    private void drawEmulatorPage(Canvas canvas, int w, int h, boolean isPreview) {
        float navY = safeTopPx + dp(34);
        if (!isPreview) topTabRects.clear();
        String[] homeTabs = {I18n.t(I18n.K_TAB_HOME), I18n.t(I18n.K_TAB_EMU)};
        int[] homeTabIds = {0, 2};
        float tx = safeLeftPx;
        for (int i = 0; i < homeTabs.length; i++) {
            boolean sel = (activeTab == homeTabIds[i]);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(14));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0x99FFFFFF);
            float tw = I18n.measureText(homeTabs[i], textPaint);
            I18n.drawText(canvas, homeTabs[i], tx, navY + dp(3), textPaint);
            if (sel) {
                paint.setColor(0xFFFFFFFF);
                tmpRect.set(tx + tw / 2f - dp(7), navY + dp(9), tx + tw / 2f + dp(7), navY + dp(12.2f));
                canvas.drawRoundRect(tmpRect, dp(2), dp(2), paint);
            }
            if (!isPreview) topTabRects.add(new RectF(tx - dp(8), navY - dp(16), tx + tw + dp(8), navY + dp(16)));
            tx += tw + dp(24);
        }

        if (hasSelectedPlatform) {
            String bLbl = "< 返回自定义平台";
            textPaint.setTextSize(dp(12));
            float bw = textPaint.measureText(bLbl) + dp(20);
            RectF br = new RectF(w - safeRightPx - bw, navY - dp(13), w - safeRightPx, navY + dp(13));
            if (!isPreview) backBtnRect.set(br);
            paint.setColor(0x44FFFFFF);
            canvas.drawRoundRect(br, dp(13), dp(13), paint);
            textPaint.setColor(0xFFFFFFFF);
            canvas.drawText(bLbl, br.left + dp(10), br.centerY() + dp(4), textPaint);
        } else if (!isPreview) {
            backBtnRect.setEmpty();
        }

        float cTop = navY + dp(26);
        float cBot = h - safeBottomPx - dp(38);
        canvas.save();
        canvas.clipRect(0, cTop, w, cBot);

        int cols = Math.max(1, gridColumns);
        float gap = dp(12);
        float tileW = (w - safeLeftPx - safeRightPx - gap * (cols - 1)) / cols;
        float tileH = dp(66);
        int totalRows = (items.size() + cols - 1) / cols;
        maxScrollY = Math.max(0f, dp(16) + totalRows * (tileH + gap) - (cBot - cTop));
        if (scrollY > maxScrollY) scrollY = maxScrollY;
        if (scrollY < 0f) scrollY = 0f;

        if (!isPreview) cardRects.clear();
        for (int i = 0; i < items.size(); i++) {
            int r = i / cols;
            int c = i % cols;
            RectF rect = new RectF(safeLeftPx + c * (tileW + gap), cTop + dp(4) + r * (tileH + gap) - scrollY,
                    safeLeftPx + c * (tileW + gap) + tileW, cTop + dp(4) + r * (tileH + gap) - scrollY + tileH);
            if (!isPreview) cardRects.add(rect);
            if (rect.bottom < cTop || rect.top > cBot) continue;
            drawHorizontalAppTile(canvas, rect, items.get(i), i == focusIndex && !isPreview);
        }
        canvas.restore();

        float botY = h - safeBottomPx - dp(14);
        RectF mb = new RectF(safeLeftPx, botY - dp(13), safeLeftPx + dp(68), botY + dp(13));
        if (!isPreview) menuBtnRect.set(mb);
        paint.setColor(0x88050A14);
        canvas.drawRoundRect(mb, dp(13), dp(13), paint);
        drawMenuButtonBadge(canvas, mb.left + dp(14), mb.centerY());
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xEEFFFFFF);
        canvas.drawText("菜单", mb.left + dp(28), mb.centerY() + dp(4), textPaint);

        if (!hideHints && !isPreview) {
            drawMonochromeGamepadHintBar(canvas, w - safeRightPx, botY,
                    new String[]{"A", "B", "R1+↓"}, new String[]{"进入", "返回", "快捷栏"});
        }
    }

    // ==================== 4. 极简自适配设置页 (已去掉 4:3 与低配手动开关) ====================
    private void drawSettingsPage(Canvas canvas, int w, int h, boolean isPreview) {
        float leftW = safeLeftPx + Math.min(dp(146), w * 0.25f);
        float btnL = safeLeftPx;
        float btnR = leftW - dp(12);
        float botEdge = h - safeBottomPx - dp(6);
        RectF bMenu = new RectF(btnL, botEdge - dp(26), Math.min(btnR, btnL + dp(72)), botEdge);
        RectF bSys = new RectF(btnL, bMenu.top - dp(38), btnR, bMenu.top - dp(10));
        RectF bHome = new RectF(btnL, bSys.top - dp(36), btnR, bSys.top - dp(8));

        // 左侧分类高度自适应可用空间，绝不与左下角按钮重叠
        float catStartY = safeTopPx + dp(40);
        float catAvailH = Math.max(dp(96), bHome.top - dp(8) - catStartY);
        float catStep = Math.min(dp(40), catAvailH / 4f);
        float catY = catStartY;
        String[] catNames = {I18n.t(I18n.K_CAT_THEME), I18n.t(I18n.K_CAT_HANDHELD), I18n.t(I18n.K_CAT_GAMEPAD), I18n.t(I18n.K_CAT_APP_EMU)};
        if (!isPreview) settingCatRects.clear();
        for (int i = 0; i < catNames.length; i++) {
            boolean sel = (i == settingCategory);
            RectF cr = new RectF(safeLeftPx, catY, leftW - dp(8), catY + Math.min(dp(34), catStep - dp(2)));
            if (!isPreview) settingCatRects.add(cr);
            if (sel) {
                paint.setColor(0xFFFFFFFF);
                canvas.drawRoundRect(new RectF(cr.left, cr.centerY() - dp(8), cr.left + dp(3), cr.centerY() + dp(8)), dp(1.5f), dp(1.5f), paint);
            }
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(13));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0x99FFFFFF);
            String ellCat = TextUtils.ellipsize(catNames[i], textPaint, Math.max(dp(40), cr.width() - dp(18)), TextUtils.TruncateAt.END).toString();
            I18n.drawText(canvas, ellCat, cr.left + dp(14), cr.centerY() + dp(4.5f), textPaint);
            catY += catStep;
        }
        if (!isPreview) {
            menuBtnRect.set(bMenu);
            sysSettingBtnRect.set(bSys);
            defaultHomeBtnRect.set(bHome);
        }

        paint.setColor(0x55FFFFFF);
        canvas.drawRoundRect(bHome, dp(15), dp(15), paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xFFFFFFFF);
        String lblDefHome = TextUtils.ellipsize(I18n.t(I18n.K_SET_DEFAULT_HOME), textPaint, Math.max(dp(40), bHome.width() - dp(14)), TextUtils.TruncateAt.END).toString();
        float htw = I18n.measureText(lblDefHome, textPaint);
        I18n.drawText(canvas, lblDefHome, bHome.centerX() - htw / 2f, bHome.centerY() + dp(4), textPaint);

        paint.setColor(0x38FFFFFF);
        canvas.drawRoundRect(bSys, dp(15), dp(15), paint);
        String lblSysSet = TextUtils.ellipsize(I18n.t(I18n.K_SET_SYS_SETTINGS), textPaint, Math.max(dp(40), bSys.width() - dp(14)), TextUtils.TruncateAt.END).toString();
        float stw = I18n.measureText(lblSysSet, textPaint);
        I18n.drawText(canvas, lblSysSet, bSys.centerX() - stw / 2f, bSys.centerY() + dp(4), textPaint);

        paint.setColor(0x88050A14);
        canvas.drawRoundRect(bMenu, dp(13), dp(13), paint);
        drawMenuButtonBadge(canvas, bMenu.left + dp(14), bMenu.centerY());
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(11.5f));
        I18n.drawText(canvas, I18n.t(I18n.K_MENU_BTN), bMenu.left + dp(28), bMenu.centerY() + dp(4), textPaint);

        // 右侧玻璃设置面板
        float panelL = leftW + dp(10);
        float panelR = w - safeRightPx;
        float panelT = safeTopPx + dp(52);
        float panelB = botEdge;
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(15));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, catNames[settingCategory], panelL + dp(4), panelT - dp(10), textPaint);

        RectF panel = new RectF(panelL, panelT, panelR, panelB);
        if (!isPreview) settingsPanelRect.set(panel);
        paint.setColor(0x55060C18);
        canvas.drawRoundRect(panel, dp(14), dp(14), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(panel, dp(14), dp(14), paint);
        paint.setStyle(Paint.Style.FILL);

        if (!isPreview) {
            themeDotRects.clear();
            wpModeRects.clear();
            orientRects.clear();
            sidebarSideRects.clear();
            deadzoneRects.clear();
            rightRowRects.clear();
            rightRowIds.clear();
            brightMinusRect.setEmpty(); brightPlusRect.setEmpty();
            volMinusRect.setEmpty(); volPlusRect.setEmpty();
        }

        // 右侧设置面板支持丝滑上下滚动，任何矮屏/大屏/多设置项永不截断隐藏！
        canvas.save();
        canvas.clipRect(panel.left + dp(2), panel.top + dp(4), panel.right - dp(2), panel.bottom - dp(4));

        float rx = panelL + dp(20);
        float rr = panelR - dp(22);
        float ryStart = panelT + dp(10) - settingsScrollY;
        float ry = ryStart;

        if (settingCategory == 0) {
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(0xFFFFFFFF);
            canvas.drawText("主题色", rx, ry + dp(22), textPaint);

            float dotR = dp(8.5f), dotGap = dp(32);
            float dotStart = rr - (THEME_DOT_COLORS.length - 1) * dotGap - dotR;
            for (int i = 0; i < THEME_DOT_COLORS.length; i++) {
                float cx = dotStart + i * dotGap;
                float cy = ry + dp(18);
                if (!isPreview) themeDotRects.add(new RectF(cx - dp(15), cy - dp(15), cx + dp(15), cy + dp(15)));
                if (i == themeIndex) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.6f));
                    paint.setColor(0xFFFFFFFF);
                    canvas.drawCircle(cx, cy, dotR + dp(3.5f), paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                paint.setColor(THEME_DOT_COLORS[i]);
                canvas.drawCircle(cx, cy, dotR, paint);
            }
            ry += dp(40);
            drawDivider(canvas, rx, rr, ry);

            // 行2: 壁纸模式 (低配: 纯色/图片 | 高配: 动态流光/视频/WE壁纸)
            ry += dp(6);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(0xFFFFFFFF);
            canvas.drawText("壁纸模式", rx, ry + dp(21), textPaint);
            float wpW = dp(58), wpGap = dp(6);
            float wx = rr - (WP_MODE_NAMES.length * wpW + (WP_MODE_NAMES.length - 1) * wpGap);
            for (int i = 0; i < WP_MODE_NAMES.length; i++) {
                RectF pr = new RectF(wx, ry + dp(4), wx + wpW, ry + dp(30));
                if (!isPreview) wpModeRects.add(pr);
                paint.setColor(i == wallpaperMode ? 0xF0FFFFFF : 0x33FFFFFF);
                canvas.drawRoundRect(pr, dp(13), dp(13), paint);
                textPaint.setTypeface(i == wallpaperMode ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                textPaint.setTextSize(dp(10.5f));
                textPaint.setColor(i == wallpaperMode ? 0xFF0A101C : 0xDDFFFFFF);
                float pw = textPaint.measureText(WP_MODE_NAMES[i]);
                canvas.drawText(WP_MODE_NAMES[i], pr.centerX() - pw / 2f, pr.centerY() + dp(3.8f), textPaint);
                wx += wpW + wpGap;
            }
            ry += dp(38);

            // 行2.5: 对应壁纸入口按钮 (选图片 / 选视频 / 打开 Wallpaper Engine)
            if (wallpaperMode == 1) {
                drawActionRow(canvas, rx, rr, ry, "本地静态图片壁纸 (低配推荐)", "从相册或本地存储选择背景图", "选择图片", "wp:pick_image", isPreview);
            } else if (wallpaperMode == 3) {
                drawActionRow(canvas, rx, rr, ry, "本地视频壁纸 (高配专属)", "支持 MP4/WebM 静音循环，退后台自动释放", "选择视频", "wp:pick_video", isPreview);
            } else if (wallpaperMode == 4) {
                drawActionRow(canvas, rx, rr, ry, "Wallpaper Engine / 系统动态壁纸", "直接透出 Wallpaper Engine 或系统动态壁纸", "打开 WE", "wp:open_we", isPreview);
            } else if (wallpaperMode == 0) {
                drawActionRow(canvas, rx, rr, ry, "极速纯色壁纸 (超低配推荐)", "零 GPU/显存开销，跟随上方主题色", "切换图片", "wp:pick_image", isPreview);
            } else {
                drawActionRow(canvas, rx, rr, ry, "内置动态星辰流光 (高配默认)", "PSP/PS5 风格细腻光河，退后台自动停帧", "选视频/WE", "wp:open_we", isPreview);
            }
            ry += dp(54);
            drawDivider(canvas, rx, rr, ry);

            ry += dp(4);
            // 行3: 界面语言 (左侧固定全球通用地球仪图标 + 右侧永久带 A/文 标识，切错外语 1 秒找回中文)
            String engineTag = I18n.isUsingPixelFont() ? "Pixel 16px" : "Vector";
            drawGlobeIcon(canvas, rx + dp(8), ry + dp(25), dp(7.5f));
            drawActionRow(canvas, rx + dp(22), rr, ry, I18n.t(I18n.K_SET_LANGUAGE),
                    I18n.langName(I18n.getLanguage()) + " · " + engineTag,
                    "A/文", "local:pick_lang", isPreview);
            ry += dp(50);
            drawDivider(canvas, rx, rr, ry);

            // 行4: 强制像素点阵软解开关
            ry += dp(2);
            drawToggleRow(canvas, rx, rr, ry, I18n.t(I18n.K_PIX_MODE_LABEL),
                    forcePixelFont ? "Pixel 16x16" : "Auto (Vector -> Pixel)",
                    forcePixelFont, "opt:pix_font", isPreview);
            ry += dp(48);
            drawDivider(canvas, rx, rr, ry);

            // 行5: 隐藏底部按键提示 + 重看欢迎引导 (面板可滚动，永不截断隐藏)
            ry += dp(2);
            drawToggleRow(canvas, rx, rr, ry, I18n.t(I18n.K_SET_HIDE_HINTS), "", hideHints, "set:hide_hints", isPreview);
            ry += dp(48);
            drawDivider(canvas, rx, rr, ry);
            ry += dp(2);
            drawActionRow(canvas, rx, rr, ry, I18n.t(I18n.K_WELCOME_TITLE), "Visual Guide", "GO", "local:open_welcome", isPreview);
            ry += dp(56);

        } else if (settingCategory == 1) {
            // 掌机与系统: 方向锁 / 亮度与音量 / 状态栏硬件监控 / 一键清后台 / OLED防烧屏 / 儿童锁
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(0xFFFFFFFF);
            canvas.drawText("横屏方向锁 (夹手柄防倒转)", rx, ry + dp(20), textPaint);
            float ow = dp(64), og = dp(6);
            float ox = rr - (ORIENT_NAMES.length * ow + (ORIENT_NAMES.length - 1) * og);
            for (int i = 0; i < ORIENT_NAMES.length; i++) {
                RectF r = new RectF(ox, ry + dp(4), ox + ow, ry + dp(28));
                if (!isPreview) orientRects.add(r);
                paint.setColor(i == orientationMode ? 0xF0FFFFFF : 0x33FFFFFF);
                canvas.drawRoundRect(r, dp(12), dp(12), paint);
                textPaint.setTypeface(i == orientationMode ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                textPaint.setTextSize(dp(10.5f));
                textPaint.setColor(i == orientationMode ? 0xFF0A101C : 0xDDFFFFFF);
                float tw = textPaint.measureText(ORIENT_NAMES[i]);
                canvas.drawText(ORIENT_NAMES[i], r.centerX() - tw / 2f, r.centerY() + dp(3.6f), textPaint);
                ox += ow + og;
            }
            ry += dp(36);
            drawDivider(canvas, rx, rr, ry);

            // 快捷侧边栏方向 (适配左右惯手)
            ry += dp(6);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(12.5f));
            textPaint.setColor(0xFFFFFFFF);
            canvas.drawText("快捷侧边栏方向 (下拉 / R1+下)", rx, ry + dp(20), textPaint);
            String[] sideNames = {"右侧滑出", "左侧滑出"};
            float sw = dp(68), sg = dp(6);
            float sx = rr - (2 * sw + sg);
            for (int i = 0; i < 2; i++) {
                RectF r = new RectF(sx, ry + dp(4), sx + sw, ry + dp(28));
                if (!isPreview) sidebarSideRects.add(r);
                boolean sel = (i == (sidebarLeft ? 1 : 0));
                paint.setColor(sel ? 0xF0FFFFFF : 0x33FFFFFF);
                canvas.drawRoundRect(r, dp(12), dp(12), paint);
                textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                textPaint.setTextSize(dp(10.5f));
                textPaint.setColor(sel ? 0xFF0A101C : 0xDDFFFFFF);
                float tw = textPaint.measureText(sideNames[i]);
                canvas.drawText(sideNames[i], r.centerX() - tw / 2f, r.centerY() + dp(3.6f), textPaint);
                sx += sw + sg;
            }
            ry += dp(36);
            drawDivider(canvas, rx, rr, ry);

            // 亮度 & 音量快捷步进控制条
            ry += dp(6);
            drawStepperPair(canvas, rx, rr, ry, "亮度 " + brightnessPct + "%", brightMinusRect, brightPlusRect,
                    "音量 " + volumePct + "%", volMinusRect, volPlusRect, isPreview);
            ry += dp(36);
            drawDivider(canvas, rx, rr, ry);

            ry += dp(4);
            drawToggleRow(canvas, rx, rr, ry, "状态栏显示温度与剩余内存", "零耗电读取本地电池温度与 Free RAM", showHwStats, "opt:hw_stats", isPreview);
            ry += dp(46);
            drawDivider(canvas, rx, rr, ry);

            ry += dp(4);
            drawActionRow(canvas, rx, rr, ry, "开游戏前一键清理后台内存", "释放闲置缓存进程，腾出更多 RAM", "立即清理", "local:clean_ram", isPreview);
            ry += dp(48);
            drawDivider(canvas, rx, rr, ry);

            ry += dp(4);
            drawToggleRow(canvas, rx, rr, ry, "OLED 老手机防烧屏 / 纯游戏机锁", "防烧屏微移: " + (oledBurnin ? "开" : "关") + "  (点击切换防烧屏，侧边栏可随时调常用项)", oledBurnin, "opt:oled", isPreview);
            ry += dp(46);
            drawDivider(canvas, rx, rr, ry);

            ry += dp(4);
            drawToggleRow(canvas, rx, rr, ry, "纯游戏机锁 (儿童防误触)", "隐藏抽屉/加号/设置，仅留首页置顶游戏", kioskLock, "opt:kiosk", isPreview);
            ry += dp(56);

        } else if (settingCategory == 2) {
            // 专业可视化手柄调试面板
            drawGamepadDebugPanel(canvas, rx, rr, ry, panelB - dp(12), isPreview);
            ry += dp(220);

        } else {
            drawToggleRow(canvas, rx, rr, ry, "显示系统应用", "在全部应用抽屉中显示系统组件", showSysApps, "set:sys_apps", isPreview);
            ry += dp(50);
            drawDivider(canvas, rx, rr, ry);
            ry += dp(4);
            drawActionRow(canvas, rx, rr, ry, "重新扫描本地应用与自定义 ROM", "已发现 " + totalApps + " 应用 / " + totalRoms + " ROM", "立即扫描", "set:rescan_roms", isPreview);
            ry += dp(52);
            drawDivider(canvas, rx, rr, ry);
            ry += dp(4);
            drawActionRow(canvas, rx, rr, ry, "配置一键导出备份", "备份至 /PureDeck/backup.cfg (多机同步)", "导出配置", "local:export_cfg", isPreview);
            ry += dp(52);
            drawDivider(canvas, rx, rr, ry);
            ry += dp(4);
            drawActionRow(canvas, rx, rr, ry, "配置一键导入恢复", "从 /PureDeck/backup.cfg 秒还原全部设置", "导入配置", "local:import_cfg", isPreview);
            ry += dp(54);
            drawDivider(canvas, rx, rr, ry);
            ry += dp(10);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(11.5f));
            textPaint.setColor(0xCCFFFFFF);
            String modeDesc = lowEndMode ? "低配省内存档" : "高配GPU加速档";
            canvas.drawText("GameDeck v2.2 · " + modeDesc + " · " + gridColumns + "列自适配 · 零依赖裸Rust内核", rx, ry + dp(12), textPaint);
            ry += dp(32);
        }
        canvas.restore();

        float contentH = (ry - ryStart) + dp(24);
        maxSettingsScrollY = Math.max(0f, contentH - panel.height());
        if (settingsScrollY > maxSettingsScrollY) settingsScrollY = maxSettingsScrollY;
        if (settingsScrollY < 0f) settingsScrollY = 0f;
        if (maxSettingsScrollY > dp(4) && !isPreview) {
            float sbX = panel.right - dp(7);
            float sbTop = panel.top + dp(14);
            float sbH = panel.height() - dp(28);
            paint.setColor(0x1EFFFFFF);
            canvas.drawRoundRect(new RectF(sbX, sbTop, sbX + dp(3), sbTop + sbH), dp(1.5f), dp(1.5f), paint);
            float th = Math.max(dp(24), sbH * (panel.height() / Math.max(panel.height(), contentH)));
            float ty = sbTop + (sbH - th) * (settingsScrollY / maxSettingsScrollY);
            paint.setColor(0x88FFFFFF);
            canvas.drawRoundRect(new RectF(sbX, ty, sbX + dp(3), ty + th), dp(1.5f), dp(1.5f), paint);
        }
        if (!hideHints && !isPreview) {
            drawMonochromeGamepadHintBar(canvas, panelR, botEdge - dp(14),
                    new String[]{"A", "B", "L1/R1"}, new String[]{"确认", "返回", "切页"});
        }
    }

    // ==================== 5. 丝滑缩放菜单抽屉 (menuAnim 0 -> 1) ====================
    private void drawAnimatedMenuOverlay(Canvas canvas, int w, int h, float progress) {
        float ease = 1f - (1f - progress) * (1f - progress);

        // 左侧菜单从左侧滑入
        canvas.save();
        canvas.translate(-(1f - ease) * dp(120), 0);
        drawTopSystemStatus(canvas, w);

        menuItemRects.clear();
        float my = safeTopPx + dp(58);
        float ml = safeLeftPx;
        float mr = safeLeftPx + dp(148);
        for (int i = 0; i < MENU_LABELS.length; i++) {
            boolean sel = (i == activeTab);
            RectF r = new RectF(ml, my, mr, my + dp(40));
            menuItemRects.add(r);
            if (sel) {
                paint.setColor(0x38FFFFFF);
                canvas.drawRoundRect(r, dp(20), dp(20), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.4f));
                paint.setColor(0xDDFFFFFF);
                canvas.drawRoundRect(r, dp(20), dp(20), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(14));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0xAAFFFFFF);
            float tw = textPaint.measureText(MENU_LABELS[i]);
            canvas.drawText(MENU_LABELS[i], r.centerX() - tw / 2f, r.centerY() + dp(5), textPaint);
            my += dp(48);
        }
        canvas.restore();

        // 右侧主界面从全屏平滑缩放到 0.66x 预览框
        float scale = 1f - 0.34f * ease;
        float targetLeft = safeLeftPx + dp(176);
        float pl = targetLeft * ease;
        float ph = h * scale;
        float pt = ((h - ph) / 2f + dp(4)) * ease;
        float pw = w * scale;
        RectF previewRect = new RectF(pl, pt, pl + pw, pt + ph);

        canvas.save();
        Path clip = new Path();
        clip.addRoundRect(previewRect, dp(14) * ease, dp(14) * ease, Path.Direction.CW);
        canvas.clipPath(clip);
        canvas.translate(pl, pt);
        canvas.scale(scale, scale);
        drawWallpaper(canvas, w, h);
        drawMainScene(canvas, w, h, true);
        canvas.restore();

        if (ease > 0.1f) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            paint.setColor(((int) (0x55 * ease) << 24) | 0xFFFFFF);
            canvas.drawRoundRect(previewRect, dp(14) * ease, dp(14) * ease, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        drawMonochromeGamepadHintBar(canvas, w - safeRightPx, h - safeBottomPx - dp(14),
                new String[]{"A", "B"}, new String[]{"确认", "收起菜单"});
    }

    // ==================== 首页方图标 (默认直接展示纯净原版图标，无多余半透明背景) ====================
    private void drawPs5SolidSquareIcon(Canvas canvas, RectF rect, UiItem item, boolean focused) {
        String pkg = item.pkg;
        String itemType = item.type;

        if (focused) {
            float gap = dp(4.0f);
            tmpRect.set(rect.left - gap, rect.top - gap, rect.right + gap, rect.bottom + gap);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2.0f));
            paint.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), paint);
            paint.setStyle(Paint.Style.FILL);
        }

        paint.setAlpha(255);
        if ("home_settings".equals(itemType)) {
            paint.setColor(0xFF1A2438);
            canvas.drawRoundRect(rect, dp(14), dp(14), paint);
            drawGearIcon(canvas, rect.centerX(), rect.centerY(), rect.width() * 0.24f);
            return;
        }
        if ("home_add".equals(itemType)) {
            paint.setColor(0xFF1A2438);
            canvas.drawRoundRect(rect, dp(14), dp(14), paint);
            // 居中实心白圆内加号 (复刻参考图右侧加号磁贴)
            float cr = rect.width() * 0.22f;
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(rect.centerX(), rect.centerY(), cr, paint);
            paint.setStrokeWidth(dp(2.6f));
            paint.setColor(0xFF1A2438);
            float arm = cr * 0.52f;
            canvas.drawLine(rect.centerX() - arm, rect.centerY(), rect.centerX() + arm, rect.centerY(), paint);
            canvas.drawLine(rect.centerX(), rect.centerY() - arm, rect.centerX(), rect.centerY() + arm, paint);
            return;
        }

        Bitmap bmp = null;
        if (!pkg.isEmpty() && iconCache != null) {
            bmp = iconCache.get(pkg);
            if (bmp == null) listener.onRequestIcon(pkg);
        }
        if (bmp != null && !bmp.isRecycled()) {
            // 直接绘制纯净原版图标，不强行加额外底板背景
            srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
            canvas.drawBitmap(bmp, srcRect, rect, paint);
        } else {
            paint.setColor(0xFF1A2438);
            canvas.drawRoundRect(rect, dp(14), dp(14), paint);
        }
    }

    private void drawGearIcon(Canvas canvas, float cx, float cy, float r) {
        // 标准机械实心 8 齿齿轮 (带梯形齿轮齿 + 镂空中心轴承孔)
        Path gear = new Path();
        int teeth = 8;
        float rOuter = r * 1.18f;
        float rRoot = r * 0.84f;
        double step = (Math.PI * 2.0) / teeth;
        for (int i = 0; i < teeth; i++) {
            double a0 = i * step;
            double a1 = a0 + step * 0.16;
            double a2 = a0 + step * 0.34;
            double a3 = a0 + step * 0.62;
            double a4 = a0 + step * 0.80;
            float x0 = cx + (float) (Math.cos(a0) * rRoot), y0 = cy + (float) (Math.sin(a0) * rRoot);
            float x1 = cx + (float) (Math.cos(a1) * rOuter), y1 = cy + (float) (Math.sin(a1) * rOuter);
            float x2 = cx + (float) (Math.cos(a2) * rOuter), y2 = cy + (float) (Math.sin(a2) * rOuter);
            float x3 = cx + (float) (Math.cos(a3) * rRoot), y3 = cy + (float) (Math.sin(a3) * rRoot);
            float x4 = cx + (float) (Math.cos(a4) * rRoot), y4 = cy + (float) (Math.sin(a4) * rRoot);
            if (i == 0) gear.moveTo(x0, y0);
            else gear.lineTo(x0, y0);
            gear.lineTo(x1, y1);
            gear.lineTo(x2, y2);
            gear.lineTo(x3, y3);
            gear.lineTo(x4, y4);
        }
        gear.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawPath(gear, paint);
        // 中心轴承孔
        paint.setColor(0xFF1A2438);
        canvas.drawCircle(cx, cy, r * 0.36f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(cx, cy, r * 0.36f, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ==================== Switch / Ultrahand 风格实心反色手柄按键 HUD (小屏高清晰、零花哨) ====================
    private void drawMonochromeGamepadHintBar(Canvas canvas, float rightX, float centerY, String[] keys, String[] labels) {
        float padX = dp(11), itemGap = dp(12), r = dp(7.6f);
        float[] badgeW = new float[keys.length];

        float totalW = padX * 2;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].length() <= 1) {
                badgeW[i] = r * 2;
            } else {
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(dp(8.4f));
                badgeW[i] = textPaint.measureText(keys[i]) + dp(9);
            }
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(11.0f));
            totalW += badgeW[i] + dp(5) + textPaint.measureText(labels[i]);
            if (i + 1 < keys.length) totalW += itemGap;
        }
        RectF bar = new RectF(rightX - totalW, centerY - dp(12.5f), rightX, centerY + dp(12.5f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x99060910);
        canvas.drawRoundRect(bar, dp(12.5f), dp(12.5f), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.8f));
        paint.setColor(0x26FFFFFF);
        canvas.drawRoundRect(bar, dp(12.5f), dp(12.5f), paint);
        paint.setStyle(Paint.Style.FILL);

        float cx = bar.left + padX;
        for (int i = 0; i < keys.length; i++) {
            float bw = badgeW[i];
            // Switch 经典实心纯白微圆/胶囊 + 深色反色粗体按键字
            paint.setColor(0xE8FFFFFF);
            if (keys[i].length() <= 1) {
                canvas.drawCircle(cx + r, centerY, r, paint);
            } else {
                tmpRect.set(cx, centerY - r, cx + bw, centerY + r);
                canvas.drawRoundRect(tmpRect, r, r, paint);
            }

            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(keys[i].length() <= 1 ? 9.0f : 8.2f));
            textPaint.setColor(0xFF070A12);
            float kw = textPaint.measureText(keys[i]);
            canvas.drawText(keys[i], cx + (bw - kw) / 2f, centerY + dp(3.0f), textPaint);

            cx += bw + dp(5);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(11.0f));
            textPaint.setColor(0xE0FFFFFF);
            canvas.drawText(labels[i], cx, centerY + dp(3.8f), textPaint);
            cx += textPaint.measureText(labels[i]) + itemGap;
        }
    }

    private void drawMenuButtonBadge(Canvas canvas, float cx, float cy) {
        float r = dp(8.2f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(0xCCFFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        float hw = dp(4.0f);
        canvas.drawLine(cx - hw, cy - dp(2.6f), cx + hw, cy - dp(2.6f), paint);
        canvas.drawLine(cx - hw, cy, cx + hw, cy, paint);
        canvas.drawLine(cx - hw, cy + dp(2.6f), cx + hw, cy + dp(2.6f), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // ==================== 抽屉与模拟器实色质感横向磁贴 ====================
    private void drawHorizontalAppTile(Canvas canvas, RectF rect, UiItem item, boolean focused) {
        drawHorizontalAppTile(canvas, rect, item, focused, 255);
    }

    private void drawHorizontalAppTile(Canvas canvas, RectF rect, UiItem item, boolean focused, int alpha) {
        String title = item.title;
        String subtitle = item.subtitle;
        String pkg = item.pkg;
        String badge = item.badge;
        String itemType = item.type;

        paint.setStyle(Paint.Style.FILL);
        // 100% 实色不透明卡片底 (瀑布入场阶段平滑渐变至 255)
        paint.setColor((alpha << 24) | ((focused ? cardFocus : cardBg) & 0x00FFFFFF));
        canvas.drawRoundRect(rect, dp(12), dp(12), paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(focused ? dp(1.8f) : dp(0.9f));
        int borderA = (int) ((focused ? 0xFF : 0x26) * (alpha / 255f));
        paint.setColor((borderA << 24) | 0xFFFFFF);
        canvas.drawRoundRect(rect, dp(12), dp(12), paint);
        paint.setStyle(Paint.Style.FILL);

        float iconSz = rect.height() - dp(14);
        float iconR = rect.right - dp(8);
        float iconL = iconR - iconSz;
        float iconT = rect.centerY() - iconSz / 2f;

        Bitmap bmp = null;
        if (!pkg.isEmpty() && iconCache != null) {
            bmp = iconCache.get(pkg);
            if (bmp == null) listener.onRequestIcon(pkg);
        }
        if (bmp != null && !bmp.isRecycled()) {
            iconPaint.setAlpha(alpha);
            iconPaint.setFilterBitmap(!lowEndMode);
            srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
            tmpRect.set(iconL, iconT, iconR, iconT + iconSz);
            canvas.drawBitmap(bmp, srcRect, tmpRect, iconPaint);
            iconPaint.setAlpha(255);
        } else {
            // 柔和卡片同色微亮骨架占位，避免加载瞬间从死黑块跳变引起视觉闪烁
            tmpRect.set(iconL, iconT, iconR, iconT + iconSz);
            paint.setColor((((int) (0x24 * (alpha / 255f))) << 24) | 0xFFFFFF);
            canvas.drawRoundRect(tmpRect, dp(10), dp(10), paint);
            if ("emu_add".equals(itemType)) {
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(dp(18));
                textPaint.setColor((alpha << 24) | 0xFFFFFF);
                float tw = textPaint.measureText("+");
                canvas.drawText("+", tmpRect.centerX() - tw / 2f, tmpRect.centerY() + dp(5), textPaint);
            }
        }

        float maxTextW = Math.max(dp(24), iconL - rect.left - dp(16));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12.5f));
        textPaint.setColor((alpha << 24) | 0xFFFFFF);
        // 缓存截断文本，滚动期间零重复测量，绘制提速 70%
        if (item.cachedEllipTitle == null || Math.abs(item.cachedEllipW - maxTextW) > 1f) {
            item.cachedEllipTitle = TextUtils.ellipsize(title, textPaint, maxTextW, TextUtils.TruncateAt.END);
            item.cachedEllipW = maxTextW;
        }
        CharSequence t = item.cachedEllipTitle;
        if ("emu_platform".equals(itemType) || "emu_game".equals(itemType) || "emu_add".equals(itemType)) {
            canvas.drawText(t, 0, t.length(), rect.left + dp(10), rect.top + dp(25), textPaint);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(10));
            textPaint.setColor((((int) (0xAA * (alpha / 255f))) << 24) | 0xFFFFFF);
            CharSequence s = TextUtils.ellipsize(subtitle, textPaint, maxTextW, TextUtils.TruncateAt.END);
            canvas.drawText(s, 0, s.length(), rect.left + dp(10), rect.top + dp(45), textPaint);
        } else {
            canvas.drawText(t, 0, t.length(), rect.left + dp(10), rect.top + dp(25), textPaint);
            if (item.pinned) {
                textPaint.setTypeface(Typeface.DEFAULT);
                textPaint.setTextSize(dp(9.5f));
                textPaint.setColor((((int) (0xAA * (alpha / 255f))) << 24) | 0xFFFFFF);
                canvas.drawText("已置顶", rect.left + dp(10), rect.bottom - dp(10), textPaint);
            }
        }
    }

    private void drawStepperPair(Canvas canvas, float rx, float rr, float ry,
                                 String lbl1, RectF m1, RectF p1,
                                 String lbl2, RectF m2, RectF p2, boolean isPreview) {
        float mid = (rx + rr) * 0.5f;
        drawSingleStepper(canvas, rx, mid - dp(10), ry, lbl1, m1, p1, isPreview);
        drawSingleStepper(canvas, mid + dp(10), rr, ry, lbl2, m2, p2, isPreview);
    }

    private void drawSingleStepper(Canvas canvas, float l, float r, float y, String lbl, RectF minusR, RectF plusR, boolean isPreview) {
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12));
        textPaint.setColor(0xFFFFFFFF);
        canvas.drawText(lbl, l, y + dp(19), textPaint);
        float bw = dp(28), bh = dp(24);
        RectF pr = new RectF(r - bw, y + dp(3), r, y + dp(3) + bh);
        RectF mr = new RectF(pr.left - dp(6) - bw, y + dp(3), pr.left - dp(6), y + dp(3) + bh);
        if (!isPreview) { minusR.set(mr); plusR.set(pr); }
        paint.setColor(0x38FFFFFF);
        canvas.drawRoundRect(mr, dp(8), dp(8), paint);
        canvas.drawRoundRect(pr, dp(8), dp(8), paint);
        textPaint.setTextSize(dp(14));
        canvas.drawText("-", mr.centerX() - dp(3), mr.centerY() + dp(5), textPaint);
        canvas.drawText("+", pr.centerX() - dp(4), pr.centerY() + dp(5), textPaint);
    }

    private void drawGamepadDebugPanel(Canvas canvas, float rx, float rr, float ry, float maxY, boolean isPreview) {
        // 顶部设备与最新键值遥测栏
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12.5f));
        textPaint.setColor(0xFFFFFFFF);
        canvas.drawText("已连接设备: " + gpDeviceName, rx, ry + dp(16), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xDDFFFFFF);
        String keyInfo = "最近按键: " + gpLastKeyLabel + (gpLastKeyCode > 0 ? ("  (KeyCode=" + gpLastKeyCode + ")") : "");
        canvas.drawText(keyInfo, rx, ry + dp(34), textPaint);

        // 双摇杆实时矢量圆盘 + 死区环 + L2/R2 线性扳机条
        float stickY = ry + dp(88);
        float stickR = dp(38);
        float lCx = rx + stickR + dp(10);
        float rCx = lCx + stickR * 2 + dp(44);
        drawStickDial(canvas, lCx, stickY, stickR, gpLx, gpLy, "左摇杆 L");
        drawStickDial(canvas, rCx, stickY, stickR, gpRx, gpRy, "右摇杆 R");

        // 右侧 L2 / R2 线性扳机进度条
        float trigL = rCx + stickR + dp(28);
        float trigW = Math.max(dp(80), rr - trigL);
        drawTriggerBar(canvas, trigL, stickY - dp(24), trigW, "L2 扳机", gpL2);
        drawTriggerBar(canvas, trigL, stickY + dp(8), trigW, "R2 扳机", gpR2);

        float ctrlY = stickY + stickR + dp(26);
        drawDivider(canvas, rx, rr, ctrlY);
        ctrlY += dp(6);

        // 摇杆防漂移死区选择胶囊
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12.5f));
        textPaint.setColor(0xFFFFFFFF);
        canvas.drawText("摇杆防漂移死区", rx, ctrlY + dp(20), textPaint);
        float dw = dp(54), dg = dp(6);
        float dx = rr - (DEADZONE_VALS.length * dw + (DEADZONE_VALS.length - 1) * dg);
        for (int i = 0; i < DEADZONE_VALS.length; i++) {
            RectF r = new RectF(dx, ctrlY + dp(4), dx + dw, ctrlY + dp(28));
            if (!isPreview) deadzoneRects.add(r);
            boolean sel = (deadzonePct == DEADZONE_VALS[i]);
            paint.setColor(sel ? 0xF0FFFFFF : 0x33FFFFFF);
            canvas.drawRoundRect(r, dp(12), dp(12), paint);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(sel ? 0xFF0A101C : 0xDDFFFFFF);
            String t = DEADZONE_VALS[i] + "%";
            canvas.drawText(t, r.centerX() - textPaint.measureText(t) / 2f, r.centerY() + dp(3.6f), textPaint);
            dx += dw + dg;
        }
        ctrlY += dp(36);
        drawDivider(canvas, rx, rr, ctrlY);
        ctrlY += dp(4);

        if (ctrlY + dp(44) <= maxY + dp(12)) {
            drawToggleRow(canvas, rx, rr, ctrlY, "A / B 确认与返回键互换", "一键切换 Switch / Xbox 确认布局", swapAb, "opt:swap_ab", isPreview);
        }
    }

    private void drawStickDial(Canvas canvas, float cx, float cy, float r, float ax, float ay, String title) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF101828);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(0x66FFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        // 死区圆环
        paint.setColor((0x66 << 24) | glowRgb);
        canvas.drawCircle(cx, cy, r * (deadzonePct / 100f), paint);
        // 十字准线
        paint.setColor(0x30FFFFFF);
        canvas.drawLine(cx - r, cy, cx + r, cy, paint);
        canvas.drawLine(cx, cy - r, cx, cy + r, paint);
        // 实时摇杆亮点
        float px = cx + Math.max(-1f, Math.min(1f, ax)) * (r - dp(4));
        float py = cy + Math.max(-1f, Math.min(1f, ay)) * (r - dp(4));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(px, py, dp(4.5f), paint);
        // 标题与坐标读数
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor(0xBBFFFFFF);
        String txt = String.format(Locale.US, "%s (%.2f, %.2f)", title, ax, ay);
        canvas.drawText(txt, cx - textPaint.measureText(txt) / 2f, cy + r + dp(14), textPaint);
    }

    private void drawTriggerBar(Canvas canvas, float x, float y, float w, String label, float val) {
        float clamped = Math.max(0f, Math.min(1f, val));
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(10));
        textPaint.setColor(0xCCFFFFFF);
        canvas.drawText(label + "  " + (int) (clamped * 100) + "%", x, y, textPaint);
        RectF bg = new RectF(x, y + dp(5), x + w, y + dp(15));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33FFFFFF);
        canvas.drawRoundRect(bg, dp(5), dp(5), paint);
        if (clamped > 0.01f) {
            RectF fg = new RectF(x, y + dp(5), x + w * clamped, y + dp(15));
            paint.setColor((0xFF << 24) | glowRgb);
            canvas.drawRoundRect(fg, dp(5), dp(5), paint);
        }
    }

    // ==================== 一级「+」优雅侧滑「编辑快捷方式」面板 ====================
    private void drawShortcutPickerOverlay(Canvas canvas, int w, int h, float progress) {
        float ease = 1f - (1f - progress) * (1f - progress);
        // 左侧背景柔暗遮罩，突出右侧面板
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(((int) (0xA8 * ease) << 24) | 0x02050C);
        canvas.drawRect(0, 0, w, h, paint);

        float panelW = Math.min(dp(316), w * 0.46f);
        float top = safeTopPx + dp(4);
        float bot = h - safeBottomPx - dp(4);
        float left;
        if (sidebarLeft) {
            float targetL = safeLeftPx * 0.5f;
            left = -panelW + (panelW + targetL) * ease;
        } else {
            float targetL = w - safeRightPx * 0.5f - panelW;
            left = w - (w - targetL) * ease;
        }
        pickerPanelRect.set(left, top, left + panelW, bot);

        // 暗黑磨砂圆角卡片 + 精致细白描边 (1:1 复刻参考图)
        paint.setColor(0xF2060911);
        canvas.drawRoundRect(pickerPanelRect, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(0x40FFFFFF);
        canvas.drawRoundRect(pickerPanelRect, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.FILL);

        // 顶部标题: 精致小图标 + 编辑快捷方式
        float headerY = top + dp(32);
        drawGearIcon(canvas, left + dp(26), headerY - dp(4), dp(7.0f));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(15));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, I18n.t(I18n.K_EDIT_SHORTCUTS), left + dp(42), headerY + dp(1), textPaint);

        // 可丝滑滚动的应用列表
        float listTop = top + dp(52);
        float listBot = bot - dp(12);
        float rowH = dp(46);
        float rowGap = dp(6);
        float rowStep = rowH + rowGap;
        maxPickerScrollY = Math.max(0f, pickerApps.size() * rowStep - (listBot - listTop) + dp(8));
        if (pickerScrollY > maxPickerScrollY) pickerScrollY = maxPickerScrollY;
        if (pickerScrollY < 0f) pickerScrollY = 0f;

        canvas.save();
        canvas.clipRect(left + dp(10), listTop, left + panelW - dp(10), listBot);
        pickerRowRects.clear();

        float rowL = left + dp(14);
        float rowR = left + panelW - dp(14);
        for (int i = 0; i < pickerApps.size(); i++) {
            float rt = listTop + i * rowStep - pickerScrollY;
            RectF r = new RectF(rowL, rt, rowR, rt + rowH);
            pickerRowRects.add(r);
            if (r.bottom < listTop || r.top > listBot) continue;

            UiItem it = pickerApps.get(i);
            boolean focused = (i == pickerFocus);
            if (focused) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x28FFFFFF);
                canvas.drawRoundRect(r, dp(12), dp(12), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.5f));
                paint.setColor(0xE6FFFFFF);
                canvas.drawRoundRect(r, dp(12), dp(12), paint);
                paint.setStyle(Paint.Style.FILL);
            }

            // 左侧高清真实应用图标 (满不透明度)
            float iconSz = dp(32);
            float iconL = r.left + dp(10);
            float iconT = r.centerY() - iconSz / 2f;
            Bitmap bmp = (!it.pkg.isEmpty() && iconCache != null) ? iconCache.get(it.pkg) : null;
            if (bmp == null && !it.pkg.isEmpty()) listener.onRequestIcon(it.pkg);
            if (bmp != null && !bmp.isRecycled()) {
                iconPaint.setAlpha(255);
                iconPaint.setFilterBitmap(!lowEndMode);
                srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
                tmpRect.set(iconL, iconT, iconL + iconSz, iconT + iconSz);
                canvas.drawBitmap(bmp, srcRect, tmpRect, iconPaint);
            } else {
                paint.setColor(0xFF1A2438);
                tmpRect.set(iconL, iconT, iconL + iconSz, iconT + iconSz);
                canvas.drawRoundRect(tmpRect, dp(8), dp(8), paint);
            }

            // 中间清晰应用名
            float textL = iconL + iconSz + dp(12);
            float maxTW = Math.max(dp(40), r.right - textL - dp(34));
            textPaint.setTypeface(focused ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(13));
            textPaint.setColor(0xF5FFFFFF);
            CharSequence ell = TextUtils.ellipsize(it.title, textPaint, maxTW, TextUtils.TruncateAt.END);
            canvas.drawText(ell, 0, ell.length(), textL, r.centerY() + dp(4.5f), textPaint);

            // 右侧已添加状态徽标 (实心白圆打勾 / 空心微环)
            float cx = r.right - dp(18);
            float cy = r.centerY();
            if (it.pinned) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFFFFF);
                canvas.drawCircle(cx, cy, dp(7.5f), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.8f));
                paint.setColor(0xFF060911);
                Path chk = new Path();
                chk.moveTo(cx - dp(3.2f), cy);
                chk.lineTo(cx - dp(0.6f), cy + dp(2.6f));
                chk.lineTo(cx + dp(3.6f), cy - dp(2.5f));
                canvas.drawPath(chk, paint);
                paint.setStyle(Paint.Style.FILL);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.2f));
                paint.setColor(0x38FFFFFF);
                canvas.drawCircle(cx, cy, dp(7.0f), paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        canvas.restore();
        // 底部统一手柄提示
        drawMonochromeGamepadHintBar(canvas, left + panelW - dp(14), bot - dp(16),
                new String[]{"A", "B"}, new String[]{"勾选/移除", "关闭"});
    }

    // ==================== Ultrahand / Tesla 极客质感贴边通高侧边栏 (左出 / 右出惯手适配，不粘游戏) ====================
    private void drawQuickSidebarOverlay(Canvas canvas, int w, int h, float progress) {
        float ease = 1f - (1f - progress) * (1f - progress);
        // 轻微暗化主桌面，突出侧栏本身
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(((int) (0x66 * ease) << 24) | 0x020408);
        canvas.drawRect(0, 0, w, h, paint);

        // 贴边通高设计 (从 y=0 贯通到 y=h，极客 Tesla / Ultrahand 质感)
        float panelW = Math.min(dp(276), w * 0.40f);
        float left = sidebarLeft
                ? (-panelW + panelW * ease)
                : (w - panelW * ease);
        sidebarPanelRect.set(left, 0, left + panelW, h);

        // 深邃碳黑半透明通高面板
        paint.setColor(0xE6090B10);
        canvas.drawRect(sidebarPanelRect, paint);
        // 内侧边缘 1dp 锐利分割亮线
        float edgeX = sidebarLeft ? (left + panelW) : left;
        paint.setColor(0x38FFFFFF);
        canvas.drawRect(edgeX - dp(0.6f), 0, edgeX + dp(0.6f), h, paint);

        float padL = left + (sidebarLeft ? Math.max(dp(16), safeLeftPx * 0.65f) : dp(16));
        float padR = left + panelW - (sidebarLeft ? dp(16) : Math.max(dp(16), safeRightPx * 0.65f));
        float curY = Math.max(dp(18), safeTopPx + dp(4));

        // 顶部 Ultrahand 双列极客信息头: 左 Brand+版本 / 右 星期时间+温控RAM电量
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(15));
        textPaint.setColor((0xFF << 24) | glowBright);
        canvas.drawText("GameDeck", padL, curY + dp(12), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(9.0f));
        textPaint.setColor(0x88FFFFFF);
        canvas.drawText("v2.1 · OFFLINE", padL, curY + dp(25), textPaint);

        // 右侧第一行: 星期 + 时间
        Calendar cal = Calendar.getInstance();
        String wkTime = WEEK_DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + timeFmt.format(new Date());
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(0xE6FFFFFF);
        canvas.drawText(wkTime, padR - textPaint.measureText(wkTime), curY + dp(11), textPaint);

        // 右侧第二行: 温度 / 可用RAM / 电量 (主题色微亮小字)
        String statLine = (hwStatsText.isEmpty() ? "" : (hwStatsText + " ")) + cachedBattery + "%";
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(9.5f));
        textPaint.setColor((0xEE << 24) | glowBright);
        canvas.drawText(statLine, padR - textPaint.measureText(statLine), curY + dp(24), textPaint);

        curY += dp(34);
        paint.setColor(0x30FFFFFF);
        canvas.drawRect(padL, curY, padR, curY + dp(1), paint);
        curY += dp(8);

        sbRowRects.clear();
        // 行 0: 亮度滑条 (Tesla 风格细进度条 + -/+ 点击区)
        RectF r0 = new RectF(padL - dp(4), curY, padR + dp(4), curY + dp(38));
        sbRowRects.add(r0);
        drawTeslaSliderRow(canvas, r0, "屏幕亮度", brightnessPct, sbBrightMinus, sbBrightPlus, sidebarFocus == 0);
        curY += dp(42);

        // 行 1: 媒体音量滑条
        RectF r1 = new RectF(padL - dp(4), curY, padR + dp(4), curY + dp(38));
        sbRowRects.add(r1);
        drawTeslaSliderRow(canvas, r1, "媒体音量", volumePct, sbVolMinus, sbVolPlus, sidebarFocus == 1);
        curY += dp(44);

        paint.setColor(0x22FFFFFF);
        canvas.drawRect(padL, curY, padR, curY + dp(1), paint);
        curY += dp(6);

        // 行 2~6: Ultrahand 经典极简功能列表 (细分割线 + 青色/主题色方框高亮 + 右侧 ▸)
        String[][] quickRows = {
                {"横屏方向", ORIENT_NAMES[orientationMode % 3]},
                {"壁纸模式", WP_MODE_NAMES[wallpaperMode % 5]},
                {"释放后台内存", "清理"},
                {"手柄调试仪", "▸"},
                {"安卓系统设置", "▸"}
        };
        for (int i = 0; i < quickRows.length; i++) {
            int rowIdx = i + 2;
            RectF r = new RectF(padL - dp(4), curY, padR + dp(4), curY + dp(34));
            sbRowRects.add(r);
            boolean focused = (sidebarFocus == rowIdx);
            if (focused) {
                drawSidebarFocusBg(canvas, r);
            } else if (i > 0) {
                paint.setColor(0x16FFFFFF);
                canvas.drawRect(padL, r.top, padR, r.top + dp(0.8f), paint);
            }
            textPaint.setTypeface(focused ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(12));
            textPaint.setColor(focused ? 0xFFFFFFFF : 0xD8FFFFFF);
            canvas.drawText(quickRows[i][0], padL + dp(6), r.centerY() + dp(4.2f), textPaint);

            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(11));
            textPaint.setColor(focused ? ((0xFF << 24) | glowBright) : 0x99FFFFFF);
            String val = quickRows[i][1];
            canvas.drawText(val, padR - dp(6) - textPaint.measureText(val), r.centerY() + dp(4), textPaint);
            curY += dp(36);
        }

        // 底部 Switch / Tesla 经典独立底栏 (细横线 + 实心反色按键提示)
        float footerTop = h - Math.max(dp(34), safeBottomPx + dp(28));
        paint.setColor(0x2EFFFFFF);
        canvas.drawRect(padL, footerTop, padR, footerTop + dp(1), paint);
        drawInlineSwitchHints(canvas, padL, footerTop + dp(17),
                new String[]{"B", "A", "◀▶"}, new String[]{"返回", "确定", "调节"});
    }

    private void drawTeslaSliderRow(Canvas canvas, RectF r, String label, int pct, RectF minusR, RectF plusR, boolean focused) {
        if (focused) drawSidebarFocusBg(canvas, r);
        float innerL = r.left + dp(8);
        float innerR = r.right - dp(8);
        textPaint.setTypeface(focused ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        textPaint.setTextSize(dp(11.2f));
        textPaint.setColor(0xEEFFFFFF);
        canvas.drawText(label, innerL, r.top + dp(15), textPaint);

        String pctStr = pct + "%";
        textPaint.setColor((0xFF << 24) | glowBright);
        canvas.drawText(pctStr, innerR - textPaint.measureText(pctStr), r.top + dp(15), textPaint);

        // 细长现代进度滑条 + 左右触控热区
        float barY = r.top + dp(26);
        float barH = dp(4);
        RectF bg = new RectF(innerL, barY, innerR, barY + barH);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x28FFFFFF);
        canvas.drawRoundRect(bg, dp(2), dp(2), paint);
        float frac = Math.max(0f, Math.min(1f, pct / 100f));
        RectF fg = new RectF(innerL, barY, innerL + bg.width() * frac, barY + barH);
        paint.setColor((0xFF << 24) | glowRgb);
        canvas.drawRoundRect(fg, dp(2), dp(2), paint);
        // 滑块小白点
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(fg.right, barY + barH / 2f, dp(4.2f), paint);

        // 左半区点减、右半区点加，触屏盲点超顺手
        float midX = r.centerX();
        minusR.set(r.left, r.top, midX, r.bottom);
        plusR.set(midX, r.top, r.right, r.bottom);
    }

    private void drawSidebarFocusBg(Canvas canvas, RectF r) {
        // Tesla / Switch 经典外发光主题色细方框
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((0x18 << 24) | glowRgb);
        canvas.drawRoundRect(r, dp(4), dp(4), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.8f));
        paint.setColor((0xFF << 24) | glowBright);
        canvas.drawRoundRect(r, dp(4), dp(4), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawInlineSwitchHints(Canvas canvas, float startX, float cy, String[] keys, String[] labels) {
        float cx = startX;
        float r = dp(7.2f);
        for (int i = 0; i < keys.length; i++) {
            float bw;
            if (keys[i].length() <= 1) {
                bw = r * 2;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xE6FFFFFF);
                canvas.drawCircle(cx + r, cy, r, paint);
            } else {
                textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                textPaint.setTextSize(dp(8.0f));
                bw = textPaint.measureText(keys[i]) + dp(8);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xE6FFFFFF);
                tmpRect.set(cx, cy - r, cx + bw, cy + r);
                canvas.drawRoundRect(tmpRect, r, r, paint);
            }
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(keys[i].length() <= 1 ? 8.8f : 7.8f));
            textPaint.setColor(0xFF090B10);
            float kw = textPaint.measureText(keys[i]);
            canvas.drawText(keys[i], cx + (bw - kw) / 2f, cy + dp(3.0f), textPaint);

            cx += bw + dp(5);
            textPaint.setTypeface(Typeface.DEFAULT);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(0xDDFFFFFF);
            canvas.drawText(labels[i], cx, cy + dp(3.6f), textPaint);
            cx += textPaint.measureText(labels[i]) + dp(12);
        }
    }

    private void drawToggleRow(Canvas canvas, float rx, float rr, float ry, String title, String sub, boolean checked, String id, boolean isPreview) {
        RectF row = new RectF(rx, ry, rr, ry + dp(50));
        if (!isPreview) { rightRowRects.add(row); rightRowIds.add(id); }
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(13));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, title, rx, ry + dp(21), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(0x99FFFFFF);
        I18n.drawText(canvas, sub, rx, ry + dp(39), textPaint);

        float swW = dp(42), swH = dp(22);
        RectF sw = new RectF(rr - swW, ry + dp(14), rr, ry + dp(14) + swH);
        paint.setColor(checked ? ((0xFF << 24) | glowRgb) : 0x44FFFFFF);
        canvas.drawRoundRect(sw, swH / 2f, swH / 2f, paint);
        float knobX = checked ? (sw.right - swH / 2f) : (sw.left + swH / 2f);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(knobX, sw.centerY(), swH / 2f - dp(3), paint);
    }

    private void drawActionRow(Canvas canvas, float rx, float rr, float ry, String title, String sub, String btnText, String id, boolean isPreview) {
        RectF row = new RectF(rx, ry, rr, ry + dp(54));
        if (!isPreview) { rightRowRects.add(row); rightRowIds.add(id); }
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(13));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, title, rx, ry + dp(22), textPaint);
        textPaint.setTypeface(Typeface.DEFAULT);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(0x99FFFFFF);
        I18n.drawText(canvas, sub, rx, ry + dp(40), textPaint);

        RectF btn = new RectF(rr - dp(84), ry + dp(12), rr, ry + dp(42));
        paint.setColor(0x44FFFFFF);
        canvas.drawRoundRect(btn, dp(15), dp(15), paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xFFFFFFFF);
        float bw = I18n.measureText(btnText, textPaint);
        I18n.drawText(canvas, btnText, btn.centerX() - bw / 2f, btn.centerY() + dp(4), textPaint);
    }

    private void drawDivider(Canvas canvas, float x1, float x2, float y) {
        paint.setColor(0x22FFFFFF);
        canvas.drawRect(x1, y, x2, y + dp(1), paint);
    }

    private void drawDotsIcon(Canvas canvas, float x, float cy, float size) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xE6FFFFFF);
        float r = size * 0.14f, step = size * 0.42f, top = cy - step;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 3; col++)
                canvas.drawCircle(x + col * step, top + row * step, r, paint);
    }

    private void drawSearchIcon(Canvas canvas, float cx, float cy) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.8f));
        paint.setColor(0xE6FFFFFF);
        canvas.drawCircle(cx - dp(2), cy - dp(2), dp(6), paint);
        canvas.drawLine(cx + dp(2.5f), cy + dp(2.5f), cx + dp(7.5f), cy + dp(7.5f), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawRefreshIcon(Canvas canvas, float cx, float cy) {
        float rad = dp(7.0f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.9f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xE6FFFFFF);
        tmpRect.set(cx - rad, cy - rad, cx + rad, cy + rad);
        canvas.drawArc(tmpRect, 35, 290, false, paint);
        float ax = cx + rad * 0.88f, ay = cy - rad * 0.45f;
        Path arrow = new Path();
        arrow.moveTo(ax, ay - dp(4.8f));
        arrow.lineTo(ax, ay);
        arrow.lineTo(ax - dp(4.8f), ay);
        canvas.drawPath(arrow, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static String firstIndexLetter(String s) {
        if (s == null || s.isEmpty()) return "#";
        char c = Character.toUpperCase(s.charAt(0));
        return (c >= 'A' && c <= 'Z') ? String.valueOf(c) : "#";
    }

    private int getBatteryPercent() {
        return cachedBattery;
    }

    private int hitTestCard(float x, float y) {
        for (int i = 0; i < cardRects.size(); i++)
            if (cardRects.get(i).contains(x, y)) return i;
        return -1;
    }

    private static float calcPointerSpan(MotionEvent e) {
        int count = e.getPointerCount();
        if (count < 2) return 0f;
        float cx = 0f, cy = 0f;
        for (int i = 0; i < count; i++) { cx += e.getX(i); cy += e.getY(i); }
        cx /= count; cy /= count;
        float sum = 0f;
        for (int i = 0; i < count; i++) {
            float dx = e.getX(i) - cx, dy = e.getY(i) - cy;
            sum += (float) Math.sqrt(dx * dx + dy * dy);
        }
        return (sum / count) * 2.0f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(e);

        int action = e.getActionMasked();
        noteUserInteraction();
        float x = e.getX(), y = e.getY();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                touchDownX = x; touchDownY = y;
                lastTouchX = x; lastTouchY = y;
                isDragging = false;
                isPullingToClose = false;
                isPinching = false;
                pinchTriggered = false;
                longPressFired = false;
                if (!welcomeOpen && !langPickerOpen && !pickerOpen && !sidebarOpen) {
                    postDelayed(longPressRunnable, 550);
                }
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                // 双指或三指触摸：仅在主界面生效，欢迎页/弹窗激活时绝不穿透
                if (e.getPointerCount() >= 2 && !welcomeOpen && !langPickerOpen && !pickerOpen && !sidebarOpen) {
                    removeCallbacks(longPressRunnable);
                    isPinching = true;
                    isDragging = true;
                    pinchTriggered = false;
                    pinchStartSpan = calcPointerSpan(e);
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isPinching && e.getPointerCount() >= 2) {
                    if (!pinchTriggered && pinchStartSpan > dp(20)) {
                        float curSpan = calcPointerSpan(e);
                        float delta = curSpan - pinchStartSpan;
                        if (!menuOpen && (delta < -dp(42) || curSpan < pinchStartSpan * 0.78f)) {
                            // 双指/三指合并 -> 哗一下呼出缩放菜单
                            pinchTriggered = true;
                            toggleMenu();
                        } else if (menuOpen && (delta > dp(42) || curSpan > pinchStartSpan * 1.25f)) {
                            // 双指/三指张开 -> 哗一下弹回全屏
                            pinchTriggered = true;
                            closeMenu();
                        }
                    }
                    return true;
                }

                float dx = x - lastTouchX, dy = y - lastTouchY;
                if (Math.abs(x - touchDownX) > dp(8) || Math.abs(y - touchDownY) > dp(8)) {
                    isDragging = true;
                    removeCallbacks(longPressRunnable);
                }
                if (isDragging && (langPickerOpen || (welcomeOpen && welcomeStep == 1))) {
                    langScrollY = Math.max(0f, Math.min(maxLangScrollY, langScrollY - dy));
                    invalidate();
                    lastTouchX = x; lastTouchY = y;
                    return true;
                }
                if (isDragging && welcomeOpen) {
                    // 欢迎页其余步骤完全吞掉拖拽，绝不穿透到底层首页
                    lastTouchX = x; lastTouchY = y;
                    return true;
                }
                if (isDragging && pickerOpen) {
                    pickerScrollY = Math.max(0f, Math.min(maxPickerScrollY, pickerScrollY - dy));
                    invalidate();
                    lastTouchX = x; lastTouchY = y;
                    return true;
                }
                if (isDragging && !menuOpen && !sidebarOpen && !welcomeOpen && !langPickerOpen && !pickerOpen) {
                    if (activeTab == 0) {
                        if (Math.abs(x - touchDownX) >= Math.abs(y - touchDownY)) {
                            homeScrollX = Math.max(0f, Math.min(maxHomeScrollX, homeScrollX - dx));
                            targetHomeScrollX = homeScrollX;
                            invalidate();
                        }
                    } else if (activeTab == 1) {
                        // 应用抽屉在顶部继续下拉 -> 跟手下拉准备退出回首页！
                        if (scrollY <= 1f && (dy > 0 || isPullingToClose)) {
                            isPullingToClose = true;
                            drawerPullOffset = Math.max(0f, drawerPullOffset + dy * 0.65f);
                            // 背景景深随之实时回落
                            drawerDepth = Math.max(0f, 1f - drawerPullOffset / dp(140));
                            invalidate();
                        } else {
                            scrollY = Math.max(0f, Math.min(maxScrollY, scrollY - dy));
                            invalidate();
                        }
                    } else if (activeTab == 2) {
                        scrollY = Math.max(0f, Math.min(maxScrollY, scrollY - dy));
                        invalidate();
                    } else if (activeTab == 3 && maxSettingsScrollY > 0f) {
                        settingsScrollY = Math.max(0f, Math.min(maxSettingsScrollY, settingsScrollY - dy));
                        invalidate();
                    }
                    lastTouchX = x; lastTouchY = y;
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerCount() <= 2) {
                    isPinching = false;
                }
                return true;

            case MotionEvent.ACTION_UP:
                removeCallbacks(longPressRunnable);
                if (pinchTriggered) {
                    isPinching = false;
                    recycleVelocity();
                    return true;
                }
                if (isPullingToClose) {
                    isPullingToClose = false;
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                    float vy = velocityTracker.getYVelocity();
                    if (drawerPullOffset > dp(68) || vy > dp(600)) {
                        // 达到阈值 -> 流畅退回首页！
                        drawerPullOffset = 0f;
                        recycleVelocity();
                        listener.onTabClick(0);
                        return true;
                    } else {
                        // 未达阈值 -> 弹性回弹回抽屉顶部
                        kickAnimation();
                        recycleVelocity();
                        return true;
                    }
                }
                if (isDragging && (langPickerOpen || (welcomeOpen && welcomeStep == 1))) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                    int vy = (int) velocityTracker.getYVelocity();
                    if (Math.abs(vy) > minFlingVel && maxLangScrollY > 0f) {
                        scroller.fling(0, (int) langScrollY, 0, -vy, 0, 0, 0, (int) maxLangScrollY);
                        kickAnimation();
                    }
                    recycleVelocity();
                    return true;
                }
                if (isDragging && welcomeOpen) {
                    recycleVelocity();
                    return true;
                }
                if (isDragging && pickerOpen) {
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                    int vy = (int) velocityTracker.getYVelocity();
                    if (Math.abs(vy) > minFlingVel) {
                        scroller.fling(0, (int) pickerScrollY, 0, -vy, 0, 0, 0, (int) maxPickerScrollY);
                        kickAnimation();
                    }
                    recycleVelocity();
                    return true;
                }
                if (isDragging && !menuOpen && !sidebarOpen && !welcomeOpen && !langPickerOpen && !pickerOpen) {
                    if (activeTab == 0 && (touchDownY - y) > dp(65) && Math.abs(touchDownY - y) > Math.abs(touchDownX - x)) {
                        recycleVelocity();
                        listener.onTabClick(1);
                        return true;
                    }
                    // 一级菜单(首页)触屏下拉 -> 呼出掌机快捷侧边栏！
                    if (activeTab == 0 && (y - touchDownY) > dp(65) && Math.abs(y - touchDownY) > Math.abs(touchDownX - x)) {
                        recycleVelocity();
                        toggleSidebar();
                        return true;
                    }
                    velocityTracker.computeCurrentVelocity(1000, maxFlingVel);
                    if (activeTab == 0) {
                        int vx = (int) velocityTracker.getXVelocity();
                        if (Math.abs(vx) > minFlingVel) {
                            scroller.fling((int) homeScrollX, 0, -vx, 0, 0, (int) maxHomeScrollX, 0, 0);
                            targetHomeScrollX = scroller.getFinalX();
                            kickAnimation();
                        }
                    } else if (activeTab == 1 || activeTab == 2) {
                        int vy = (int) velocityTracker.getYVelocity();
                        if (Math.abs(vy) > minFlingVel) {
                            scroller.fling(0, (int) scrollY, 0, -vy, 0, 0, 0, (int) maxScrollY);
                            kickAnimation();
                        }
                    } else if (activeTab == 3 && maxSettingsScrollY > 0f) {
                        int vy = (int) velocityTracker.getYVelocity();
                        if (Math.abs(vy) > minFlingVel) {
                            scroller.fling(0, (int) settingsScrollY, 0, -vy, 0, 0, 0, (int) maxSettingsScrollY);
                            kickAnimation();
                        }
                    }
                } else if (!longPressFired) {
                    handleTap(x, y);
                }
                recycleVelocity();
                return true;

            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressRunnable);
                isPullingToClose = false;
                isPinching = false;
                kickAnimation();
                recycleVelocity();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void recycleVelocity() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    private void handleTap(float x, float y) {
        if (welcomeOpen) {
            if (welcomeSkipConfirm) {
                if (!welcomeCancelSkipBtn.isEmpty() && welcomeCancelSkipBtn.contains(x, y)) {
                    welcomeSkipConfirm = false;
                    listener.onSettingAction("set:default_home");
                    invalidate();
                    return;
                }
                if (!welcomeConfirmSkipBtn.isEmpty() && welcomeConfirmSkipBtn.contains(x, y)) {
                    welcomeSkipConfirm = false;
                    welcomeStep = 1;
                    kickAnimation();
                    return;
                }
                welcomeSkipConfirm = false;
                invalidate();
                return;
            }
            if (welcomeStep == 0) {
                if (!welcomeSetHomeBtn.isEmpty() && welcomeSetHomeBtn.contains(x, y)) {
                    listener.onSettingAction("set:default_home");
                    return;
                }
            } else if (welcomeStep == 1) {
                if (langClipRect.contains(x, y)) {
                    for (int i = 0; i < welcomeLangRects.size(); i++) {
                        if (welcomeLangRects.get(i).contains(x, y)) {
                            welcomeFocus = i;
                            selectLanguage(i);
                            return;
                        }
                    }
                }
            } else if (welcomeStep == 2) {
                if (!welcomeSideToggleRect.isEmpty() && welcomeSideToggleRect.contains(x, y)) {
                    listener.onOptionChange(6, sidebarLeft ? 0 : 1);
                    return;
                }
                if (!welcomeAbToggleRect.isEmpty() && welcomeAbToggleRect.contains(x, y)) {
                    listener.onOptionChange(0, swapAb ? 0 : 1);
                    return;
                }
            } else if (welcomeStep == 3) {
                for (int i = 0; i < welcomeThemeRects.size(); i++) {
                    if (welcomeThemeRects.get(i).contains(x, y)) {
                        listener.onThemeDotClick(i);
                        return;
                    }
                }
                for (int i = 0; i < welcomeWpRects.size(); i++) {
                    if (welcomeWpRects.get(i).contains(x, y)) {
                        listener.onWallpaperModeClick(i);
                        return;
                    }
                }
            }
            if (!welcomePrevBtn.isEmpty() && welcomePrevBtn.contains(x, y) && welcomeStep > 0) {
                welcomeStep--;
                kickAnimation();
                return;
            }
            if (!welcomeNextBtn.isEmpty() && welcomeNextBtn.contains(x, y)) {
                if (welcomeStep == 0) {
                    if (isDefaultHome) {
                        welcomeStep = 1;
                        kickAnimation();
                    } else {
                        // 未设默认桌面：必须二次确认才放行，防止心急误跳
                        welcomeSkipConfirm = true;
                        invalidate();
                    }
                } else if (welcomeStep < 3) {
                    welcomeStep++;
                    kickAnimation();
                } else {
                    finishWelcomeWizard();
                }
                return;
            }
            return;
        }
        if (langPickerOpen) {
            if (!langPickerPanelRect.contains(x, y)) {
                langPickerOpen = false;
                invalidate();
                return;
            }
            if (langClipRect.contains(x, y)) {
                for (int i = 0; i < langPickerGridRects.size(); i++) {
                    if (langPickerGridRects.get(i).contains(x, y)) {
                        selectLanguage(i);
                        langPickerOpen = false;
                        invalidate();
                        return;
                    }
                }
            }
            return;
        }
        if (pickerOpen) {
            if (!pickerPanelRect.contains(x, y)) {
                closeShortcutPicker();
                return;
            }
            for (int i = 0; i < pickerRowRects.size(); i++) {
                if (pickerRowRects.get(i).contains(x, y)) {
                    pickerFocus = i;
                    togglePickerItem(i);
                    return;
                }
            }
            return;
        }
        if (sidebarOpen) {
            if (!sidebarPanelRect.contains(x, y)) {
                closeSidebar();
                return;
            }
            if (!sbBrightMinus.isEmpty() && sbBrightMinus.contains(x, y)) { listener.onAdjustBrightness(-10); return; }
            if (!sbBrightPlus.isEmpty() && sbBrightPlus.contains(x, y)) { listener.onAdjustBrightness(10); return; }
            if (!sbVolMinus.isEmpty() && sbVolMinus.contains(x, y)) { listener.onAdjustVolume(-10); return; }
            if (!sbVolPlus.isEmpty() && sbVolPlus.contains(x, y)) { listener.onAdjustVolume(10); return; }
            for (int i = 0; i < sbRowRects.size(); i++) {
                if (sbRowRects.get(i).contains(x, y)) {
                    sidebarFocus = i;
                    triggerSidebarRow(i);
                    invalidate();
                    return;
                }
            }
            return;
        }
        if (menuOpen) {
            for (int i = 0; i < menuItemRects.size(); i++) {
                if (menuItemRects.get(i).contains(x, y)) {
                    menuOpen = false;
                    listener.onTabClick(i);
                    kickAnimation();
                    return;
                }
            }
            closeMenu();
            return;
        }

        if ((activeTab == 0 || activeTab == 2 || activeTab == 3) && menuBtnRect.contains(x, y)) {
            if (kioskLock) {
                listener.onOptionChange(2, 0);
                return;
            }
            toggleMenu();
            return;
        }

        if (activeTab == 0) {
            if (drawerHandleRect.contains(x, y)) { listener.onTabClick(1); return; }
            if (searchBtnRect.contains(x, y)) { listener.onSearchClick(); return; }
            if (refreshBtnRect.contains(x, y)) { listener.onRefreshClick(); return; }
            int[] tabIds = {0, 2};
            for (int i = 0; i < topTabRects.size() && i < tabIds.length; i++)
                if (topTabRects.get(i).contains(x, y)) { listener.onTabClick(tabIds[i]); return; }
            int hit = hitTestCard(x, y);
            if (hit >= 0) listener.onItemClick(hit);
            return;
        }

        if (activeTab == 1) {
            if (backBtnRect.contains(x, y)) { listener.onTabClick(0); return; }
            if (searchBtnRect.contains(x, y)) { listener.onSearchClick(); return; }
            for (int i = 0; i < filterRects.size(); i++)
                if (filterRects.get(i).contains(x, y)) { listener.onFilterClick(i); return; }
            if (alphaBarRect.contains(x, y) && !items.isEmpty()) {
                float ratio = (y - alphaBarRect.top) / Math.max(1f, alphaBarRect.height());
                int idx = Math.max(0, Math.min(ALPHA_INDEX.length - 1, (int) (ratio * ALPHA_INDEX.length)));
                String target = ALPHA_INDEX[idx];
                int cols = Math.max(1, gridColumns);
                for (int i = 0; i < items.size(); i++) {
                    if (firstIndexLetter(items.get(i).title).compareTo(target) >= 0) {
                        scrollY = Math.min(maxScrollY, (i / cols) * dp(70));
                        invalidate();
                        return;
                    }
                }
                return;
            }
            int hit = hitTestCard(x, y);
            if (hit >= 0) listener.onItemClick(hit);
            return;
        }

        if (activeTab == 2) {
            int[] tabIds = {0, 2};
            for (int i = 0; i < topTabRects.size() && i < tabIds.length; i++)
                if (topTabRects.get(i).contains(x, y)) { listener.onTabClick(tabIds[i]); return; }
            if (!backBtnRect.isEmpty() && backBtnRect.contains(x, y)) { listener.onBackEmuClick(); return; }
            int hit = hitTestCard(x, y);
            if (hit >= 0) listener.onItemClick(hit);
            return;
        }

        if (activeTab == 3) {
            for (int i = 0; i < settingCatRects.size(); i++)
                if (settingCatRects.get(i).contains(x, y)) { settingCategory = i; settingsScrollY = 0f; invalidate(); return; }
            if (defaultHomeBtnRect.contains(x, y)) { listener.onSettingAction("set:default_home"); return; }
            if (sysSettingBtnRect.contains(x, y)) { listener.onSettingAction("set:all_settings"); return; }
            if (!settingsPanelRect.contains(x, y)) return;
            for (int i = 0; i < themeDotRects.size(); i++)
                if (themeDotRects.get(i).contains(x, y)) { listener.onThemeDotClick(i); return; }
            for (int i = 0; i < wpModeRects.size(); i++)
                if (wpModeRects.get(i).contains(x, y)) { listener.onWallpaperModeClick(i); return; }
            for (int i = 0; i < orientRects.size(); i++)
                if (orientRects.get(i).contains(x, y)) { listener.onOptionChange(5, i); return; }
            for (int i = 0; i < sidebarSideRects.size(); i++)
                if (sidebarSideRects.get(i).contains(x, y)) { listener.onOptionChange(6, i); return; }
            for (int i = 0; i < deadzoneRects.size(); i++)
                if (deadzoneRects.get(i).contains(x, y)) { listener.onOptionChange(4, DEADZONE_VALS[i]); return; }
            if (!brightMinusRect.isEmpty() && brightMinusRect.contains(x, y)) { listener.onAdjustBrightness(-10); return; }
            if (!brightPlusRect.isEmpty() && brightPlusRect.contains(x, y)) { listener.onAdjustBrightness(10); return; }
            if (!volMinusRect.isEmpty() && volMinusRect.contains(x, y)) { listener.onAdjustVolume(-10); return; }
            if (!volPlusRect.isEmpty() && volPlusRect.contains(x, y)) { listener.onAdjustVolume(10); return; }
            for (int i = 0; i < rightRowRects.size() && i < rightRowIds.size(); i++) {
                if (rightRowRects.get(i).contains(x, y)) {
                    String id = rightRowIds.get(i);
                    if ("local:clear_cache".equals(id)) listener.onClearIconCache();
                    else if ("local:pick_lang".equals(id)) {
                        langPickerFocus = I18n.getLanguage();
                        langPickerOpen = true;
                        invalidate();
                    }
                    else if ("local:open_welcome".equals(id)) openWelcomeWizard();
                    else if ("opt:pix_font".equals(id)) listener.onOptionChange(9, forcePixelFont ? 0 : 1);
                    else if ("local:clean_ram".equals(id)) listener.onCleanBackgroundRam();
                    else if ("local:export_cfg".equals(id)) listener.onExportBackup();
                    else if ("local:import_cfg".equals(id)) listener.onImportBackup();
                    else if ("opt:swap_ab".equals(id)) listener.onOptionChange(0, swapAb ? 0 : 1);
                    else if ("opt:hw_stats".equals(id)) listener.onOptionChange(1, showHwStats ? 0 : 1);
                    else if ("opt:kiosk".equals(id)) listener.onOptionChange(2, kioskLock ? 0 : 1);
                    else if ("opt:oled".equals(id)) listener.onOptionChange(3, oledBurnin ? 0 : 1);
                    else if ("wp:pick_image".equals(id)) listener.onPickImageWallpaper();
                    else if ("wp:pick_video".equals(id)) listener.onPickVideoWallpaper();
                    else if ("wp:open_we".equals(id)) listener.onOpenWallpaperEngine();
                    else listener.onSettingAction(id);
                    return;
                }
            }
        }
    }

    // ==================== 16 国语言大网格选择浮层 (支持原生矢量 & 像素软解实时预览) ====================
    private void drawLangPickerOverlay(Canvas canvas, int w, int h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xC202060F);
        canvas.drawRect(0, 0, w, h, paint);

        float pw = Math.min(dp(540), w - safeLeftPx - safeRightPx - dp(16));
        float ph = Math.min(dp(292), h - safeTopPx - safeBottomPx - dp(16));
        float pl = (w - pw) * 0.5f, pt = (h - ph) * 0.5f;
        langPickerPanelRect.set(pl, pt, pl + pw, pt + ph);

        paint.setColor(0xF5080D18);
        canvas.drawRoundRect(langPickerPanelRect, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(0x44FFFFFF);
        canvas.drawRoundRect(langPickerPanelRect, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.FILL);

        drawGlobeIcon(canvas, pl + dp(26), pt + dp(28), dp(10));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(15));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, I18n.t(I18n.K_SET_LANGUAGE), pl + dp(44), pt + dp(33), textPaint);

        String engBadge = I18n.isUsingPixelFont() ? "Pixel 16x16" : "Native Vector";
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(10));
        float ebW = textPaint.measureText(engBadge) + dp(18);
        RectF ebR = new RectF(pl + pw - dp(18) - ebW, pt + dp(16), pl + pw - dp(18), pt + dp(36));
        paint.setColor(I18n.isUsingPixelFont() ? 0x33F59E0B : 0x3334D399);
        canvas.drawRoundRect(ebR, dp(10), dp(10), paint);
        paint.setColor(I18n.isUsingPixelFont() ? 0xFFF59E0B : 0xFF34D399);
        canvas.drawCircle(ebR.left + dp(8), ebR.centerY(), dp(3), paint);
        textPaint.setColor(0xEEFFFFFF);
        canvas.drawText(engBadge, ebR.left + dp(15), ebR.centerY() + dp(3.5f), textPaint);

        drawLangGrid(canvas, pl + dp(16), pt + dp(52), pw - dp(32), ph - dp(68), langPickerFocus, langPickerGridRects);
    }

    private void drawLangGrid(Canvas canvas, float gx, float gy, float gw, float gh, int focusIdx, List<RectF> outRects) {
        outRects.clear();
        langClipRect.set(gx, gy, gx + gw, gy + gh);
        int cols = 2;
        int rows = (I18n.LANG_COUNT + cols - 1) / cols;
        float gapX = dp(10), gapY = dp(8);
        float sbW = dp(6);
        float cw = (gw - sbW - dp(6) - gapX * (cols - 1)) / cols;
        float ch = dp(44);
        float totalH = rows * ch + (rows - 1) * gapY;
        maxLangScrollY = Math.max(0f, totalH - gh + dp(4));
        if (langScrollY > maxLangScrollY) langScrollY = maxLangScrollY;
        if (langScrollY < 0f) langScrollY = 0f;

        canvas.save();
        canvas.clipRect(langClipRect);
        int curLang = I18n.getLanguage();
        for (int i = 0; i < I18n.LANG_COUNT; i++) {
            int r = i / cols, c = i % cols;
            float l = gx + c * (cw + gapX);
            float t = gy + r * (ch + gapY) - langScrollY;
            RectF cell = new RectF(l, t, l + cw, t + ch);
            outRects.add(cell);
            if (cell.bottom < gy || cell.top > gy + gh) continue;
            boolean sel = (i == curLang);
            boolean foc = (i == focusIdx);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(sel ? ((0x38 << 24) | glowRgb) : (foc ? 0x28FFFFFF : 0x16FFFFFF));
            canvas.drawRoundRect(cell, dp(12), dp(12), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sel ? dp(1.8f) : dp(0.9f));
            paint.setColor(sel ? ((0xFF << 24) | glowBright) : (foc ? 0xAAFFFFFF : 0x26FFFFFF));
            canvas.drawRoundRect(cell, dp(12), dp(12), paint);
            paint.setStyle(Paint.Style.FILL);

            String nm = I18n.langName(i);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(13f));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0xE0FFFFFF);
            float tw = I18n.measureText(nm, textPaint);
            I18n.drawText(canvas, nm, cell.centerX() - tw * 0.5f, cell.centerY() + dp(4.5f), textPaint);
        }
        canvas.restore();

        // 右侧精致滚动指示条 (提示可丝滑上下滑动)
        if (maxLangScrollY > 1f) {
            float barX = gx + gw - sbW;
            paint.setColor(0x20FFFFFF);
            canvas.drawRoundRect(new RectF(barX, gy, barX + dp(3.5f), gy + gh), dp(2), dp(2), paint);
            float thumbH = Math.max(dp(26), gh * (gh / Math.max(gh, totalH)));
            float thumbY = gy + (gh - thumbH) * (langScrollY / maxLangScrollY);
            paint.setColor(0xAAFFFFFF);
            canvas.drawRoundRect(new RectF(barX, thumbY, barX + dp(3.5f), thumbY + thumbH), dp(2), dp(2), paint);
        }
    }

    // ==================== 任天堂 Switch 风格纯图形化首次欢迎引导页 (零识字门槛) ====================
    private void drawWelcomeOverlay(Canvas canvas, int w, int h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x9E02060F);
        canvas.drawRect(0, 0, w, h, paint);

        float cardW = Math.min(dp(600), w - safeLeftPx - safeRightPx - dp(12));
        float cardH = Math.min(dp(324), h - safeTopPx - safeBottomPx - dp(12));
        float cl = (w - cardW) * 0.5f;
        float ct = (h - cardH) * 0.5f;
        float cr = cl + cardW;
        float cb = ct + cardH;

        RectF card = new RectF(cl, ct, cr, cb);
        paint.setColor(0xEB070C17);
        canvas.drawRoundRect(card, dp(22), dp(22), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.3f));
        paint.setColor(0x40FFFFFF);
        canvas.drawRoundRect(card, dp(22), dp(22), paint);
        paint.setStyle(Paint.Style.FILL);

        // 顶部栏: 左侧图标 + 标题 | 中间 4 步进度圆点 | 右侧字体引擎徽章
        float headY = ct + dp(28);
        if (welcomeStep == 0) drawHomeHouseIcon(canvas, cl + dp(28), headY, dp(10.5f), isDefaultHome);
        else if (welcomeStep == 1) drawGlobeIcon(canvas, cl + dp(28), headY, dp(10.5f));
        else if (welcomeStep == 2) drawGamepadMiniIcon(canvas, cl + dp(28), headY, dp(11));
        else drawPaletteMiniIcon(canvas, cl + dp(28), headY, dp(10));

        String headTitle = welcomeStep == 0 ? I18n.t(I18n.K_SET_DEFAULT_HOME)
                : (welcomeStep == 1 ? I18n.t(I18n.K_WELCOME_TITLE)
                : (welcomeStep == 2 ? I18n.t(I18n.K_WELCOME_STEP2) : I18n.t(I18n.K_WELCOME_STEP3)));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(15.5f));
        textPaint.setColor(0xFFFFFFFF);
        I18n.drawText(canvas, headTitle, cl + dp(48), headY + dp(5), textPaint);

        // 4 步进度胶囊点
        float dotCx = (cl + cr) * 0.5f;
        for (int i = 0; i < 4; i++) {
            float dx = dotCx + (i - 1.5f) * dp(18);
            paint.setColor(i == welcomeStep ? ((0xFF << 24) | glowBright) : (i < welcomeStep ? 0xAAFFFFFF : 0x33FFFFFF));
            if (i == welcomeStep) {
                canvas.drawRoundRect(new RectF(dx - dp(8), headY - dp(3.5f), dx + dp(8), headY + dp(3.5f)), dp(3.5f), dp(3.5f), paint);
            } else {
                canvas.drawCircle(dx, headY, dp(3.5f), paint);
            }
        }

        // 右侧字体引擎状态指示 (直观展示原生矢量 vs 16x16 软解)
        String engLbl = I18n.isUsingPixelFont() ? "Pixel 16px" : "Vector";
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(9.5f));
        float ew = textPaint.measureText(engLbl) + dp(18);
        RectF er = new RectF(cr - dp(18) - ew, headY - dp(10), cr - dp(18), headY + dp(10));
        paint.setColor(I18n.isUsingPixelFont() ? 0x33F59E0B : 0x3334D399);
        canvas.drawRoundRect(er, dp(10), dp(10), paint);
        paint.setColor(I18n.isUsingPixelFont() ? 0xFFF59E0B : 0xFF34D399);
        canvas.drawCircle(er.left + dp(8), er.centerY(), dp(3), paint);
        textPaint.setColor(0xEEFFFFFF);
        canvas.drawText(engLbl, er.left + dp(14), er.centerY() + dp(3.4f), textPaint);

        float bodyT = ct + dp(52);
        float bodyB = cb - dp(54);
        float bodyL = cl + dp(18);
        float bodyW = cardW - dp(36);
        float bodyH = bodyB - bodyT;

        welcomeLangRects.clear();
        welcomeThemeRects.clear();
        welcomeWpRects.clear();
        welcomeSetHomeBtn.setEmpty();
        welcomeSideToggleRect.setEmpty();
        welcomeAbToggleRect.setEmpty();

        if (welcomeStep == 0) {
            drawWelcomeDefaultHomeStep(canvas, bodyL, bodyT, bodyW, bodyH);
        } else if (welcomeStep == 1) {
            drawLangGrid(canvas, bodyL, bodyT, bodyW, bodyH, welcomeFocus, welcomeLangRects);
        } else if (welcomeStep == 2) {
            drawWelcomeVisualGestures(canvas, bodyL, bodyT, bodyW, bodyH);
        } else {
            drawWelcomeVisualTheme(canvas, bodyL, bodyT, bodyW, bodyH);
        }

        // 底部导航栏: 左侧返回 + 右侧主按钮 (Step 0 未设默认桌面时显示弱化「暂不设置」，点击弹二次防误跳确认)
        float footCy = cb - dp(27);
        if (welcomeStep > 0) {
            welcomePrevBtn.set(cl + dp(18), footCy - dp(17), cl + dp(94), footCy + dp(17));
            paint.setColor(0x28FFFFFF);
            canvas.drawRoundRect(welcomePrevBtn, dp(17), dp(17), paint);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextSize(dp(12));
            textPaint.setColor(0xDDFFFFFF);
            String prevLbl = "◀  B";
            canvas.drawText(prevLbl, welcomePrevBtn.centerX() - textPaint.measureText(prevLbl) * 0.5f, footCy + dp(4.2f), textPaint);
        } else {
            welcomePrevBtn.setEmpty();
        }

        boolean isWeakSkip = (welcomeStep == 0 && !isDefaultHome);
        String nextLbl = isWeakSkip ? I18n.t(I18n.K_HOME_SKIP)
                : (welcomeStep < 3 ? I18n.t(I18n.K_WELCOME_NEXT) + "  ▶" : "✔  " + I18n.t(I18n.K_WELCOME_START));
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(isWeakSkip ? 12f : 13f));
        float nw = Math.max(dp(116), I18n.measureText(nextLbl, textPaint) + dp(38));
        welcomeNextBtn.set(cr - dp(18) - nw, footCy - dp(18), cr - dp(18), footCy + dp(18));
        paint.setColor(isWeakSkip ? 0x22FFFFFF : ((0xFF << 24) | glowRgb));
        canvas.drawRoundRect(welcomeNextBtn, dp(18), dp(18), paint);
        textPaint.setColor(isWeakSkip ? 0xAAFFFFFF : 0xFF040914);
        float ntw = I18n.measureText(nextLbl, textPaint);
        I18n.drawText(canvas, nextLbl, welcomeNextBtn.centerX() - ntw * 0.5f, footCy + dp(4.5f), textPaint);

        // 二次防误跳确认浮层
        if (welcomeSkipConfirm) {
            drawWelcomeSkipConfirmDialog(canvas, cl, ct, cardW, cardH);
        }
    }

    /** Step 0: 一上来强制引导设置默认桌面，带脉冲图标与实时检测回显 */
    private void drawWelcomeDefaultHomeStep(Canvas canvas, float bx, float by, float bw, float bh) {
        float cx = bx + bw * 0.5f;
        float iconY = by + bh * 0.30f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(getAnimTimeSec() * 3.0f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor((((int) (0x18 + 0x1A * pulse)) << 24) | (isDefaultHome ? 0x34D399 : glowRgb));
        canvas.drawCircle(cx, iconY, dp(34 + 4 * pulse), paint);
        paint.setColor(isDefaultHome ? 0xFF10B981 : ((0x44 << 24) | glowRgb));
        canvas.drawCircle(cx, iconY, dp(26), paint);
        drawHomeHouseIcon(canvas, cx, iconY, dp(14), isDefaultHome);

        String sub = isDefaultHome ? ("✔  " + I18n.t(I18n.K_SET_DEFAULT_HOME)) : I18n.t(I18n.K_HOME_STEP_SUB);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(13));
        textPaint.setColor(isDefaultHome ? 0xFF6EE7B7 : 0xE6FFFFFF);
        float sw = I18n.measureText(sub, textPaint);
        I18n.drawText(canvas, sub, cx - sw * 0.5f, by + bh * 0.60f, textPaint);

        // 醒目大号「设为默认桌面」主按钮
        String btnTxt = I18n.t(I18n.K_SET_DEFAULT_HOME);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(14));
        float btnW = Math.max(dp(200), I18n.measureText(btnTxt, textPaint) + dp(56));
        float btnY = by + bh * 0.78f;
        welcomeSetHomeBtn.set(cx - btnW * 0.5f, btnY - dp(21), cx + btnW * 0.5f, btnY + dp(21));
        paint.setColor(isDefaultHome ? 0x3310B981 : ((0xFF << 24) | glowRgb));
        canvas.drawRoundRect(welcomeSetHomeBtn, dp(21), dp(21), paint);
        textPaint.setColor(isDefaultHome ? 0xFFA7F3D0 : 0xFF040914);
        float btw = I18n.measureText(btnTxt, textPaint);
        I18n.drawText(canvas, btnTxt, cx - btw * 0.5f, btnY + dp(5), textPaint);
    }

    /** 未设默认桌面点击「暂不设置」时的二次防误跳确认卡片 */
    private void drawWelcomeSkipConfirmDialog(Canvas canvas, float cl, float ct, float cw, float ch) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xD202060F);
        canvas.drawRoundRect(new RectF(cl, ct, cl + cw, ct + ch), dp(22), dp(22), paint);

        float dw = Math.min(dp(390), cw - dp(48));
        float dh = dp(156);
        float dl = cl + (cw - dw) * 0.5f;
        float dt = ct + (ch - dh) * 0.5f;
        RectF box = new RectF(dl, dt, dl + dw, dt + dh);
        paint.setColor(0xFF0D1526);
        canvas.drawRoundRect(box, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.5f));
        paint.setColor(0xFFF59E0B);
        canvas.drawRoundRect(box, dp(18), dp(18), paint);
        paint.setStyle(Paint.Style.FILL);

        // 顶部警告圆标 !
        float cx = box.centerX();
        paint.setColor(0x33F59E0B);
        canvas.drawCircle(cx, dt + dp(28), dp(15), paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(16));
        textPaint.setColor(0xFFFBBF24);
        canvas.drawText("!", cx - textPaint.measureText("!") * 0.5f, dt + dp(34), textPaint);

        String warn = I18n.t(I18n.K_HOME_WARN);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12.2f));
        textPaint.setColor(0xFFFFFFFF);
        float ww = I18n.measureText(warn, textPaint);
        if (ww <= dw - dp(28)) {
            I18n.drawText(canvas, warn, cx - ww * 0.5f, dt + dp(72), textPaint);
        } else {
            int mid = warn.length() / 2;
            String l1 = warn.substring(0, mid), l2 = warn.substring(mid);
            I18n.drawText(canvas, l1, cx - I18n.measureText(l1, textPaint) * 0.5f, dt + dp(64), textPaint);
            I18n.drawText(canvas, l2, cx - I18n.measureText(l2, textPaint) * 0.5f, dt + dp(82), textPaint);
        }

        // 左: 次要「确认暂不设置」 | 右: 高亮「设为默认桌面」
        float btnY = box.bottom - dp(32);
        float halfW = (dw - dp(40)) * 0.5f;
        welcomeConfirmSkipBtn.set(dl + dp(14), btnY - dp(18), dl + dp(14) + halfW, btnY + dp(18));
        welcomeCancelSkipBtn.set(dl + dw - dp(14) - halfW, btnY - dp(18), dl + dw - dp(14), btnY + dp(18));

        paint.setColor(0x28FFFFFF);
        canvas.drawRoundRect(welcomeConfirmSkipBtn, dp(18), dp(18), paint);
        textPaint.setTextSize(dp(11.5f));
        textPaint.setColor(0xCCFFFFFF);
        String cSkip = I18n.t(I18n.K_HOME_CONFIRM_SKIP);
        I18n.drawText(canvas, cSkip, welcomeConfirmSkipBtn.centerX() - I18n.measureText(cSkip, textPaint) * 0.5f, btnY + dp(4), textPaint);

        paint.setColor((0xFF << 24) | glowRgb);
        canvas.drawRoundRect(welcomeCancelSkipBtn, dp(18), dp(18), paint);
        textPaint.setColor(0xFF040914);
        String goSet = I18n.t(I18n.K_SET_DEFAULT_HOME);
        I18n.drawText(canvas, goSet, welcomeCancelSkipBtn.centerX() - I18n.measureText(goSet, textPaint) * 0.5f, btnY + dp(4), textPaint);
    }

    private void drawHomeHouseIcon(Canvas canvas, float cx, float cy, float r, boolean done) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.0f));
        paint.setColor(done ? 0xFFFFFFFF : ((0xFF << 24) | glowBright));
        Path roof = new Path();
        roof.moveTo(cx - r, cy - r * 0.05f);
        roof.lineTo(cx, cy - r * 0.92f);
        roof.lineTo(cx + r, cy - r * 0.05f);
        canvas.drawPath(roof, paint);
        canvas.drawRoundRect(new RectF(cx - r * 0.68f, cy - r * 0.08f, cx + r * 0.68f, cy + r * 0.85f), dp(2.5f), dp(2.5f), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Step 1: 3 张 Switch 风格纯图形动态教学卡片 (不识字也能看懂整个启动器操作！) */
    private void drawWelcomeVisualGestures(Canvas canvas, float bx, float by, float bw, float bh) {
        float gap = dp(12);
        float cw = (bw - gap * 2f) / 3f;
        float t = getAnimTimeSec();
        float cycle = t % 1.8f;
        float prog = Math.min(1f, cycle / 1.15f);
        float ease = 1f - (1f - prog) * (1f - prog);

        // ---- 卡片 1: 上滑 -> 全部应用 ----
        RectF c1 = new RectF(bx, by, bx + cw, by + bh);
        drawGlassDemoCard(canvas, c1);
        RectF scr1 = drawMiniHandheldOutline(canvas, c1.centerX(), c1.top + bh * 0.40f, cw * 0.68f, bh * 0.46f);
        // 屏幕内 4 个小应用方块随上滑浮现
        float rise = (1f - ease) * dp(10);
        float sq = dp(8);
        for (int i = 0; i < 4; i++) {
            float sx = scr1.left + dp(8) + i * (sq + dp(4.5f));
            float sy = scr1.bottom - dp(14) + rise;
            paint.setColor((((int) (0x44 + 0xBB * ease)) << 24) | (THEME_DOT_COLORS[i % 5] & 0x00FFFFFF));
            canvas.drawRoundRect(new RectF(sx, sy, sx + sq, sy + sq), dp(2.2f), dp(2.2f), paint);
        }
        // 上滑发光圆点 + 箭头尾迹
        float dot1Y = scr1.bottom - dp(6) - ease * (scr1.height() * 0.62f);
        paint.setColor((0x55 << 24) | glowBright);
        canvas.drawRect(scr1.centerX() - dp(1.2f), dot1Y, scr1.centerX() + dp(1.2f), scr1.bottom - dp(6), paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(scr1.centerX(), dot1Y, dp(4.2f), paint);
        // 底部大符号 + 极短标签
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(12));
        textPaint.setColor(0xFFFFFFFF);
        String l1 = "▲  " + I18n.t(I18n.K_TAB_APPS);
        I18n.drawText(canvas, l1, c1.centerX() - I18n.measureText(l1, textPaint) * 0.5f, c1.bottom - dp(16), textPaint);

        // ---- 卡片 2: 下滑 / R1+↓ -> 快捷侧边栏 (可一键切换左右惯手，动画实时翻转！) ----
        RectF c2 = new RectF(bx + cw + gap, by, bx + cw * 2 + gap, by + bh);
        drawGlassDemoCard(canvas, c2);
        RectF scr2 = drawMiniHandheldOutline(canvas, c2.centerX(), c2.top + bh * 0.40f, cw * 0.68f, bh * 0.46f);
        // 侧边栏按当前 sidebarLeft 方向滑出
        float sbW = scr2.width() * 0.34f * ease;
        paint.setColor((0xCC << 24) | glowRgb);
        if (sidebarLeft) {
            canvas.drawRoundRect(new RectF(scr2.left, scr2.top, scr2.left + sbW, scr2.bottom), dp(3), dp(3), paint);
        } else {
            canvas.drawRoundRect(new RectF(scr2.right - sbW, scr2.top, scr2.right, scr2.bottom), dp(3), dp(3), paint);
        }
        float dot2Y = scr2.top + dp(6) + ease * (scr2.height() * 0.58f);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(scr2.centerX(), dot2Y, dp(4.0f), paint);
        // 可点击的「左/右惯手」纯图形切换胶囊
        welcomeSideToggleRect.set(c2.left + dp(12), c2.bottom - dp(34), c2.right - dp(12), c2.bottom - dp(8));
        paint.setColor(0x28FFFFFF);
        canvas.drawRoundRect(welcomeSideToggleRect, dp(13), dp(13), paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(11));
        textPaint.setColor((0xFF << 24) | glowBright);
        String s2 = (sidebarLeft ? "◀▌ " : " ▐▶ ") + "R1+↓";
        canvas.drawText(s2, welcomeSideToggleRect.centerX() - textPaint.measureText(s2) * 0.5f, welcomeSideToggleRect.centerY() + dp(4), textPaint);

        // ---- 卡片 3: 双指捏合菜单 + 菱形四键 Xbox/Switch A-B 可视化切换 ----
        RectF c3 = new RectF(bx + (cw + gap) * 2, by, bx + bw, by + bh);
        drawGlassDemoCard(canvas, c3);
        // 上半区: 双指捏合圆点动画
        float pCy = c3.top + bh * 0.25f;
        float spread = dp(24) * (1f - ease * 0.68f);
        paint.setColor(0x44FFFFFF);
        canvas.drawCircle(c3.centerX() - spread, pCy, dp(7.5f), paint);
        canvas.drawCircle(c3.centerX() + spread, pCy, dp(7.5f), paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawCircle(c3.centerX() - spread, pCy, dp(3.8f), paint);
        canvas.drawCircle(c3.centerX() + spread, pCy, dp(3.8f), paint);
        // 下半区: 菱形四键手柄图标 (绿色高亮「确认」键位: Xbox 下键 A vs Switch 右键 B)
        float dCx = c3.centerX(), dCy = c3.top + bh * 0.62f, dR = dp(16), btnR = dp(6.2f);
        // Y(上), X(左), B(右), A(下)
        drawDiamondBtn(canvas, dCx, dCy - dR, btnR, "Y", false);
        drawDiamondBtn(canvas, dCx - dR, dCy, btnR, "X", false);
        drawDiamondBtn(canvas, dCx + dR, dCy, btnR, "B", swapAb);
        drawDiamondBtn(canvas, dCx, dCy + dR, btnR, "A", !swapAb);
        welcomeAbToggleRect.set(c3.left + dp(12), c3.bottom - dp(34), c3.right - dp(12), c3.bottom - dp(8));
        paint.setColor(0x28FFFFFF);
        canvas.drawRoundRect(welcomeAbToggleRect, dp(13), dp(13), paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(10.5f));
        textPaint.setColor(0xFFFFFFFF);
        String abLbl = swapAb ? "Switch (B=OK)" : "Xbox (A=OK)";
        canvas.drawText(abLbl, welcomeAbToggleRect.centerX() - textPaint.measureText(abLbl) * 0.5f, welcomeAbToggleRect.centerY() + dp(3.8f), textPaint);
    }

    /** Step 2: 所见即所得色球 + 纯图标化壁纸模式卡片 */
    private void drawWelcomeVisualTheme(Canvas canvas, float bx, float by, float bw, float bh) {
        // 上排: 5 颗超大号发光色球 (点一下背后全屏动态流光立刻变色)
        float ballY = by + bh * 0.25f;
        float ballR = dp(18);
        float gap = Math.min(dp(72), bw / 5.5f);
        float startX = bx + bw * 0.5f - gap * 2f;
        for (int i = 0; i < THEME_DOT_COLORS.length; i++) {
            float cx = startX + i * gap;
            welcomeThemeRects.add(new RectF(cx - dp(26), ballY - dp(26), cx + dp(26), ballY + dp(26)));
            if (i == themeIndex) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2.4f));
                paint.setColor(0xFFFFFFFF);
                canvas.drawCircle(cx, ballY, ballR + dp(5), paint);
                paint.setStyle(Paint.Style.FILL);
            }
            paint.setColor(THEME_DOT_COLORS[i]);
            canvas.drawCircle(cx, ballY, ballR, paint);
        }

        // 下排: 5 张纯图形图标壁纸卡 (纯色块 / 山峰太阳 / 双波浪 / 播放三角 / 星光魔方)
        float wpGap = dp(10);
        float wpW = (bw - wpGap * 4f) / 5f;
        float wpT = by + bh * 0.50f;
        float wpB = by + bh - dp(6);
        int[] wpKeys = {I18n.K_WP_SOLID, I18n.K_WP_IMAGE, I18n.K_WP_DYNAMIC, I18n.K_WP_VIDEO, I18n.K_WP_WE};
        for (int i = 0; i < 5; i++) {
            float l = bx + i * (wpW + wpGap);
            RectF r = new RectF(l, wpT, l + wpW, wpB);
            welcomeWpRects.add(r);
            boolean sel = (i == wallpaperMode);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(sel ? ((0x38 << 24) | glowRgb) : 0x18FFFFFF);
            canvas.drawRoundRect(r, dp(12), dp(12), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sel ? dp(1.8f) : dp(0.9f));
            paint.setColor(sel ? ((0xFF << 24) | glowBright) : 0x26FFFFFF);
            canvas.drawRoundRect(r, dp(12), dp(12), paint);
            paint.setStyle(Paint.Style.FILL);

            float icx = r.centerX(), icy = r.top + r.height() * 0.40f;
            drawWallpaperModeIcon(canvas, icx, icy, i, sel);

            String wl = I18n.t(wpKeys[i]);
            textPaint.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            textPaint.setTextSize(dp(10.5f));
            textPaint.setColor(sel ? 0xFFFFFFFF : 0xCCFFFFFF);
            I18n.drawText(canvas, wl, r.centerX() - I18n.measureText(wl, textPaint) * 0.5f, r.bottom - dp(10), textPaint);
        }
    }

    private void drawGlassDemoCard(Canvas canvas, RectF r) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x18FFFFFF);
        canvas.drawRoundRect(r, dp(14), dp(14), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1f));
        paint.setColor(0x28FFFFFF);
        canvas.drawRoundRect(r, dp(14), dp(14), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private RectF drawMiniHandheldOutline(Canvas canvas, float cx, float cy, float w, float h) {
        RectF body = new RectF(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF131D30);
        canvas.drawRoundRect(body, dp(10), dp(10), paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.4f));
        paint.setColor(0x77FFFFFF);
        canvas.drawRoundRect(body, dp(10), dp(10), paint);
        paint.setStyle(Paint.Style.FILL);
        // 左右 Joy-Con 小圆点装饰
        paint.setColor(0x55FFFFFF);
        canvas.drawCircle(body.left + dp(6), cy - dp(5), dp(2.2f), paint);
        canvas.drawCircle(body.right - dp(6), cy + dp(5), dp(2.2f), paint);
        RectF scr = new RectF(body.left + dp(12), body.top + dp(5), body.right - dp(12), body.bottom - dp(5));
        paint.setColor(0xFF060C18);
        canvas.drawRoundRect(scr, dp(4), dp(4), paint);
        return scr;
    }

    private void drawDiamondBtn(Canvas canvas, float cx, float cy, float r, String lbl, boolean isConfirm) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(isConfirm ? 0xFF34D399 : 0x33FFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        textPaint.setTextSize(dp(8.5f));
        textPaint.setColor(isConfirm ? 0xFF04100C : 0xDDFFFFFF);
        canvas.drawText(lbl, cx - textPaint.measureText(lbl) * 0.5f, cy + dp(3), textPaint);
    }

    private void drawGlobeIcon(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.5f));
        paint.setColor((0xFF << 24) | glowBright);
        canvas.drawCircle(cx, cy, r, paint);
        canvas.drawOval(new RectF(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r), paint);
        canvas.drawLine(cx - r, cy, cx + r, cy, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawGamepadMiniIcon(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.6f));
        paint.setColor((0xFF << 24) | glowBright);
        canvas.drawRoundRect(new RectF(cx - r, cy - r * 0.62f, cx + r, cy + r * 0.62f), dp(5), dp(5), paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx - r * 0.45f, cy, dp(2.2f), paint);
        canvas.drawCircle(cx + r * 0.45f, cy - dp(1.8f), dp(1.5f), paint);
        canvas.drawCircle(cx + r * 0.45f, cy + dp(1.8f), dp(1.5f), paint);
    }

    private void drawPaletteMiniIcon(Canvas canvas, float cx, float cy, float r) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.6f));
        paint.setColor((0xFF << 24) | glowBright);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF38BDF8); canvas.drawCircle(cx - r * 0.35f, cy - r * 0.2f, dp(2.2f), paint);
        paint.setColor(0xFF34D399); canvas.drawCircle(cx + r * 0.35f, cy - r * 0.2f, dp(2.2f), paint);
        paint.setColor(0xFFFB7185); canvas.drawCircle(cx, cy + r * 0.35f, dp(2.2f), paint);
    }

    private void drawWallpaperModeIcon(Canvas canvas, float cx, float cy, int mode, boolean sel) {
        int col = sel ? 0xFFFFFFFF : 0xCCFFFFFF;
        paint.setColor(col);
        if (mode == 0) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(new RectF(cx - dp(10), cy - dp(7), cx + dp(10), cy + dp(7)), dp(3), dp(3), paint);
        } else if (mode == 1) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.4f));
            canvas.drawRoundRect(new RectF(cx - dp(11), cy - dp(8), cx + dp(11), cy + dp(8)), dp(3), dp(3), paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx - dp(5), cy - dp(3), dp(2.0f), paint);
            Path m = new Path();
            m.moveTo(cx - dp(8), cy + dp(6)); m.lineTo(cx - dp(1), cy - dp(1));
            m.lineTo(cx + dp(3), cy + dp(3)); m.lineTo(cx + dp(6), cy); m.lineTo(cx + dp(9), cy + dp(6)); m.close();
            canvas.drawPath(m, paint);
        } else if (mode == 2) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.8f));
            Path wv = new Path();
            wv.moveTo(cx - dp(12), cy + dp(2));
            wv.quadTo(cx - dp(6), cy - dp(6), cx, cy);
            wv.quadTo(cx + dp(6), cy + dp(6), cx + dp(12), cy - dp(2));
            canvas.drawPath(wv, paint);
            paint.setStyle(Paint.Style.FILL);
        } else if (mode == 3) {
            paint.setStyle(Paint.Style.FILL);
            Path play = new Path();
            play.moveTo(cx - dp(5), cy - dp(7)); play.lineTo(cx + dp(8), cy); play.lineTo(cx - dp(5), cy + dp(7)); play.close();
            canvas.drawPath(play, paint);
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            canvas.drawCircle(cx, cy, dp(8), paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, dp(3), paint);
        }
    }
}
