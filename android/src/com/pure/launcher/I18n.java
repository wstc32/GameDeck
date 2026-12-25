package com.pure.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.text.TextPaint;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * 16 国语言字典 + 软解像素点阵字库引擎 (pixfont.bin)
 * - 优先检测系统原生矢量字库是否支持当前语言字符
 * - 若系统字库阉割/缺失 (如仅含中英字库的设备切换至日/韩/俄/泰/阿文)，自动切换 16x16 软解像素点阵渲染，永不出现豆腐块
 */
public final class I18n {
    public static final int LANG_COUNT = 16;
    public static final int K_TAB_HOME = 0;
    public static final int K_TAB_APPS = 1;
    public static final int K_TAB_EMU = 2;
    public static final int K_TAB_SETTINGS = 3;
    public static final int K_MENU_BTN = 4;
    public static final int K_ADD_APP = 5;
    public static final int K_EDIT_SHORTCUTS = 6;
    public static final int K_QUICK_SIDEBAR = 7;
    public static final int K_FILTER_ALL = 8;
    public static final int K_FILTER_GAMES = 9;
    public static final int K_FILTER_APPS = 10;
    public static final int K_FILTER_FAV = 11;
    public static final int K_CAT_THEME = 12;
    public static final int K_CAT_HANDHELD = 13;
    public static final int K_CAT_GAMEPAD = 14;
    public static final int K_CAT_APP_EMU = 15;
    public static final int K_SET_DEFAULT_HOME = 16;
    public static final int K_SET_SYS_SETTINGS = 17;
    public static final int K_SET_THEME = 18;
    public static final int K_SET_WALLPAPER = 19;
    public static final int K_SET_LANGUAGE = 20;
    public static final int K_SET_HIDE_HINTS = 21;
    public static final int K_SET_ORIENT = 22;
    public static final int K_SET_SIDEBAR_SIDE = 23;
    public static final int K_SET_HW_STATS = 24;
    public static final int K_SET_CLEAN_RAM = 25;
    public static final int K_SET_OLED = 26;
    public static final int K_SET_KIOSK = 27;
    public static final int K_SET_SYS_APPS = 28;
    public static final int K_SET_RESCAN = 29;
    public static final int K_SET_EXPORT = 30;
    public static final int K_SET_IMPORT = 31;
    public static final int K_WP_SOLID = 32;
    public static final int K_WP_IMAGE = 33;
    public static final int K_WP_DYNAMIC = 34;
    public static final int K_WP_VIDEO = 35;
    public static final int K_WP_WE = 36;
    public static final int K_HINT_LAUNCH = 37;
    public static final int K_HINT_PIN = 38;
    public static final int K_HINT_SEARCH = 39;
    public static final int K_HINT_SIDEBAR = 40;
    public static final int K_HINT_BACK = 41;
    public static final int K_HINT_OK = 42;
    public static final int K_WELCOME_TITLE = 43;
    public static final int K_WELCOME_SUB = 44;
    public static final int K_WELCOME_STEP2 = 45;
    public static final int K_WELCOME_STEP3 = 46;
    public static final int K_WELCOME_NEXT = 47;
    public static final int K_WELCOME_START = 48;
    public static final int K_WELCOME_GESTURE = 49;
    public static final int K_PIX_MODE_LABEL = 50;
    public static final int K_HOME_STEP_SUB = 51;
    public static final int K_HOME_SKIP = 52;
    public static final int K_HOME_WARN = 53;
    public static final int K_HOME_CONFIRM_SKIP = 54;
    public static final String[] LANG_CODES = {"zh-CN", "zh-TW", "en", "ja", "ko", "ru", "es", "fr", "de", "pt", "it", "tr", "vi", "th", "ar", "id"};
    public static final String[] LANG_NAMES = {"简体中文", "繁體中文", "English", "日本語", "한국어", "Русский", "Español", "Français", "Deutsch", "Português", "Italiano", "Türkçe", "Tiếng Việt", "ไทย", "العربية", "Indonesia"};
    private static final String[][] TABLE = {
        {"首页", "全部应用", "模拟器", "设置", "菜单", "添加应用", "编辑快捷方式", "掌机快捷栏", "全部", "游戏", "应用", "收藏", "主题与外观", "掌机与系统", "手柄调试", "应用与模拟器", "设置默认桌面", "进入系统设置", "主题色", "壁纸模式", "界面语言", "隐藏底部按键提示", "横屏方向锁", "侧边栏方向", "状态栏温控与内存", "一键清理后台内存", "OLED 防烧屏微移", "纯游戏机锁", "显示系统应用", "重新扫描应用与ROM", "导出配置备份", "导入配置恢复", "纯色", "图片", "动态", "视频", "WE壁纸", "启动", "置顶", "搜索", "快捷栏", "返回", "确认", "欢迎使用 GameDeck", "零联网 · 极速启动 · 专为掌机与老设备打造", "操控与惯手设置", "外观与壁纸初设", "下一步", "开始使用", "上滑抽屉 · 下滑/R1+↓快捷栏 · 双指捏合菜单", "字体渲染模式"},
        {"首頁", "全部應用", "模擬器", "設定", "選單", "新增應用", "編輯捷徑", "掌機快捷列", "全部", "遊戲", "應用", "收藏", "主題與外觀", "掌機與系統", "手把除錯", "應用與模擬器", "設為預設桌面", "進入系統設定", "主題色", "桌布模式", "介面語言", "隱藏底部按鍵提示", "橫向螢幕鎖定", "側邊欄方向", "狀態列溫度與記憶體", "一鍵清理背景記憶體", "OLED 防烙印微移", "純遊戲機鎖定", "顯示系統應用", "重新掃描應用與ROM", "匯出設定備份", "匯入設定還原", "純色", "圖片", "動態", "影片", "WE桌布", "啟動", "置頂", "搜尋", "快捷列", "返回", "確認", "歡迎使用 GameDeck", "零聯網 · 極速啟動 · 專為掌機與舊裝置打造", "操控與慣用手設定", "外觀與桌布初設", "下一步", "開始使用", "上滑抽屜 · 下滑/R1+↓快捷列 · 雙指捏合選單", "字型渲染模式"},
        {"Home", "All Apps", "Emulators", "Settings", "Menu", "Add App", "Edit Shortcuts", "Quick Bar", "All", "Games", "Apps", "Fav", "Appearance", "System", "Gamepad", "Apps & Emu", "Default Home", "Android Settings", "Theme", "Wallpaper", "Language", "Hide Button Hints", "Orientation Lock", "Sidebar Side", "Status Temp & RAM", "Clean Background RAM", "OLED Burn-in Shift", "Kiosk Game Lock", "Show System Apps", "Rescan Apps & ROMs", "Export Backup", "Import Backup", "Solid", "Image", "Wave", "Video", "Live WP", "Launch", "Pin", "Search", "QuickBar", "Back", "OK", "Welcome to GameDeck", "Offline · Ultra-fast · Built for Handhelds", "Controls & Handedness", "Theme & Wallpaper", "Next", "Get Started", "Swipe Up: Apps · Down/R1+Down: QuickBar · Pinch: Menu", "Font Engine"},
        {"ホーム", "アプリ", "エミュ", "設定", "メニュー", "追加", "ショートカット編集", "クイックバー", "すべて", "ゲーム", "アプリ", "お気に入り", "外観とテーマ", "本体とシステム", "コントローラー", "アプリとエミュ", "標準ホームに設定", "Android 設定", "テーマ色", "壁紙モード", "表示言語", "ボタン表示を隠す", "横画面ロック", "サイドバー位置", "温度とメモリ表示", "メモリ解放", "OLED 焼き付き防止", "ゲーム専用ロック", "システムアプリ表示", "再スキャン", "設定を保存", "設定を復元", "単色", "画像", "動的", "動画", "ライブ", "起動", "固定", "検索", "クイック", "戻る", "決定", "GameDeck へようこそ", "完全オフライン · 高速起動 · 携帯機向けホーム", "操作と利き手設定", "テーマと壁紙", "次へ", "はじめる", "上スワイプ:アプリ · 下/R1+↓:クイック · ピンチ:メニュー", "フォント描画"},
        {"홈", "모든 앱", "에뮬레이터", "설정", "메뉴", "앱 추가", "바로가기 편집", "퀵 사이드바", "전체", "게임", "앱", "즐겨찾기", "테마 및 외관", "기기 및 시스템", "게임패드 테스트", "앱 및 에뮬", "기본 홈 설정", "시스템 설정", "테마 색상", "배경화면 모드", "표시 언어", "하단 버튼 숨기기", "가로 방향 고정", "사이드바 위치", "온도 및 메모리 표시", "백그라운드 정리", "OLED 번인 방지", "게임기 잠금", "시스템 앱 표시", "다시 스캔", "설정 내보내기", "설정 가져오기", "단색", "이미지", "동적", "비디오", "라이브", "실행", "고정", "검색", "퀵바", "뒤로", "확인", "GameDeck 환영합니다", "오프라인 · 초고속 · 휴대용 게임기 전용 홈", "조작 및 방향 설정", "테마 및 배경화면", "다음", "시작하기", "위로: 앱 · 아래/R1+↓: 퀵바 · 핀치: 메뉴", "글꼴 렌더링"},
        {"Главная", "Приложения", "Эмуляторы", "Настройки", "Меню", "Добавить", "Ярлыки", "Быстрая панель", "Все", "Игры", "Прог.", "Избр.", "Внешний вид", "Система", "Геймпад", "Прил. и эмул.", "Главный экран", "Настройки Android", "Цвет темы", "Обои", "Язык", "Скрыть подсказки", "Ориентация", "Сторона панели", "Темп. и ОЗУ", "Очистить ОЗУ", "Защита OLED", "Игровой замок", "Системные прил.", "Сканировать", "Экспорт", "Импорт", "Цвет", "Фото", "Волны", "Видео", "Живые", "Запуск", "Закр.", "Поиск", "Панель", "Назад", "ОК", "Добро пожаловать", "Офлайн · Быстрый старт · Для портативных консолей", "Управление", "Тема и обои", "Далее", "Начать", "Вверх: Прил. · Вниз/R1+↓: Панель · Щипок: Меню", "Рендер шрифта"},
        {"Inicio", "Apps", "Emuladores", "Ajustes", "Menú", "Añadir", "Editar accesos", "Barra rápida", "Todo", "Juegos", "Apps", "Fav", "Apariencia", "Sistema", "Mando", "Apps y Emu", "Inicio por defecto", "Ajustes Android", "Tema", "Fondo", "Idioma", "Ocultar guía", "Orientación", "Lado de barra", "Temp y RAM", "Limpiar RAM", "Protección OLED", "Modo consola", "Apps sistema", "Reescanear", "Exportar", "Importar", "Sólido", "Imagen", "Ondas", "Video", "Vivo", "Abrir", "Fijar", "Buscar", "Barra", "Atrás", "OK", "Bienvenido a GameDeck", "Sin conexión · Ultrarrápido · Para consolas portátiles", "Controles y lado", "Tema y fondo", "Siguiente", "Empezar", "Arriba: Apps · Abajo/R1+↓: Barra · Pellizco: Menú", "Motor de fuente"},
        {"Accueil", "Apps", "Émulateurs", "Paramètres", "Menu", "Ajouter", "Raccourcis", "Barre rapide", "Tout", "Jeux", "Apps", "Fav", "Apparence", "Système", "Manette", "Apps & Ému", "Accueil par défaut", "Paramètres Android", "Thème", "Fond", "Langue", "Masquer l'aide", "Orientation", "Côté barre", "Temp & RAM", "Nettoyer RAM", "Protection OLED", "Verrou jeu", "Apps système", "Actualiser", "Exporter", "Importer", "Uni", "Image", "Ondes", "Vidéo", "Animé", "Lancer", "Épingler", "Chercher", "Barre", "Retour", "OK", "Bienvenue sur GameDeck", "Hors-ligne · Ultra-rapide · Pour consoles portables", "Contrôles", "Thème et fond", "Suivant", "Démarrer", "Haut: Apps · Bas/R1+↓: Barre · Pincer: Menu", "Moteur police"},
        {"Start", "Apps", "Emulatoren", "Optionen", "Menü", "Hinzufügen", "Verknüpfungen", "Schnellleiste", "Alle", "Spiele", "Apps", "Fav", "Design", "System", "Gamepad", "Apps & Emu", "Standard-Launcher", "Android-System", "Farbe", "Hintergrund", "Sprache", "Hinweise aus", "Ausrichtung", "Leistenseite", "Temp & RAM", "RAM leeren", "OLED-Schutz", "Spielmodus", "System-Apps", "Neu scannen", "Export", "Import", "Farbe", "Bild", "Wellen", "Video", "Live", "Start", "Pin", "Suche", "Leiste", "Zurück", "OK", "Willkommen bei GameDeck", "Offline · Ultraschnell · Für Handhelds", "Steuerung", "Design & Hintergrund", "Weiter", "Loslegen", "Hoch: Apps · Runter/R1+↓: Leiste · Pinch: Menü", "Schrift-Engine"},
        {"Início", "Apps", "Emuladores", "Ajustes", "Menu", "Adicionar", "Editar atalhos", "Barra rápida", "Tudo", "Jogos", "Apps", "Fav", "Aparência", "Sistema", "Controle", "Apps e Emu", "Tela padrão", "Config. Android", "Tema", "Papel parede", "Idioma", "Ocultar dicas", "Orientação", "Lado barra", "Temp e RAM", "Limpar RAM", "Proteção OLED", "Trava jogo", "Apps sistema", "Reescanear", "Exportar", "Importar", "Sólido", "Imagem", "Ondas", "Vídeo", "Vivo", "Abrir", "Fixar", "Buscar", "Barra", "Voltar", "OK", "Bem-vindo ao GameDeck", "Offline · Ultrarrápido · Para portáteis", "Controles", "Tema e fundo", "Próximo", "Começar", "Cima: Apps · Baixo/R1+↓: Barra · Pinça: Menu", "Motor fonte"},
        {"Home", "App", "Emulatori", "Opzioni", "Menu", "Aggiungi", "Scorciatoie", "Barra rapida", "Tutte", "Giochi", "App", "Pref.", "Aspetto", "Sistema", "Gamepad", "App & Emu", "Home predefinita", "Impost. Android", "Tema", "Sfondo", "Lingua", "Nascondi tasti", "Orientamento", "Lato barra", "Temp e RAM", "Pulisci RAM", "Salva OLED", "Blocco giochi", "App sistema", "Riscansiona", "Esporta", "Importa", "Tinta", "Foto", "Onde", "Video", "Live", "Avvia", "Fissa", "Cerca", "Barra", "Indietro", "OK", "Benvenuto in GameDeck", "Offline · Ultraveloce · Per console portatili", "Controlli", "Tema e sfondo", "Avanti", "Inizia", "Su: App · Giù/R1+↓: Barra · Pinch: Menu", "Motore font"},
        {"Ana Ekran", "Uygulamalar", "Emülatörler", "Ayarlar", "Menü", "Ekle", "Kısayollar", "Hızlı Menü", "Tümü", "Oyun", "Uyg.", "Fav", "Görünüm", "Sistem", "Oyun Kolu", "Uyg. & Emu", "Varsayılan Ev", "Android Ayarları", "Tema", "Duvar Kağıdı", "Dil", "İpuçlarını Gizle", "Yön Kilidi", "Kenar Yönü", "Sıcaklık & RAM", "RAM Temizle", "OLED Koruma", "Oyun Kilidi", "Sistem Uyg.", "Tara", "Dışa Aktar", "İçe Aktar", "Düz", "Resim", "Dalga", "Video", "Canlı", "Başlat", "Sabitle", "Ara", "Hızlı", "Geri", "Tamam", "GameDeck Hoş Geldiniz", "Çevrimdışı · Ultra Hızlı · El Konsolları İçin", "Kontroller", "Tema & Duvar Kağıdı", "İleri", "Başla", "Yukarı: Uyg · Aşağı/R1+↓: Hızlı · Kıstır: Menü", "Yazı Motoru"},
        {"Trang chủ", "Ứng dụng", "Giả lập", "Cài đặt", "Menu", "Thêm", "Sửa lối tắt", "Thanh nhanh", "Tất cả", "Game", "App", "Thích", "Giao diện", "Hệ thống", "Tay cầm", "App & Emu", "Màn hình chính", "Cài đặt Android", "Chủ đề", "Hình nền", "Ngôn ngữ", "Ẩn gợi ý phím", "Khóa xoay ngang", "Vị trí thanh", "Nhiệt & RAM", "Dọn RAM", "Chống lưu ảnh", "Khóa máy game", "App hệ thống", "Quét lại", "Sao lưu", "Khôi phục", "Màu", "Ảnh", "Sóng", "Video", "Động", "Mở", "Ghim", "Tìm", "Nhanh", "Quay lại", "Chọn", "Chào mừng GameDeck", "Ngoại tuyến · Siêu nhẹ · Dành cho máy chơi game", "Điều khiển", "Chủ đề & Hình nền", "Tiếp", "Bắt đầu", "Vuốt lên: App · Xuống/R1+↓: Thanh nhanh · Chụm: Menu", "Bộ dựng chữ"},
        {"หน้าหลัก", "แอปทั้งหมด", "อีมูเลเตอร์", "ตั้งค่า", "เมนู", "เพิ่มแอป", "แก้ไขทางลัด", "แถบด่วน", "ทั้งหมด", "เกม", "แอป", "โปรด", "ธีมและภาพ", "ระบบเครื่อง", "ทดสอบจอย", "แอปและอีมู", "ตั้งเป็นหน้าหลัก", "ตั้งค่า Android", "สีธีม", "วอลเปเปอร์", "ภาษา", "ซ่อนปุ่มแนะนำ", "ล็อกแนวนอน", "ด้านแถบด่วน", "อุณหภูมิและแรม", "ล้างแรม", "กันจอเบิร์น OLED", "โหมดล็อกเกม", "แสดงแอประบบ", "สแกนใหม่", "สำรองค่า", "กู้คืนค่า", "สีพื้น", "รูปภาพ", "คลื่น", "วิดีโอ", "ไลฟ์", "เปิด", "ปักหมุด", "ค้นหา", "แถบด่วน", "กลับ", "ตกลง", "ยินดีต้อนรับสู่ GameDeck", "ออฟไลน์ · เร็วสุดขีด · เพื่อเครื่องเกมพกพา", "ตั้งค่าการควบคุม", "ธีมและวอลเปเปอร์", "ถัดไป", "เริ่มใช้งาน", "ปัดขึ้น: แอป · ปัดลง/R1+↓: แถบด่วน · บีบนิ้ว: เมนู", "ระบบฟอนต์"},
        {"الرئيسية", "التطبيقات", "المحاكيات", "الإعدادات", "القائمة", "إضافة", "الاختصارات", "الشريط السريع", "الكل", "ألعاب", "تطبيقات", "المفضلة", "المظهر", "النظام", "يد التحكم", "التطبيقات", "الواجهة الافتراضية", "إعدادات أندرويد", "اللون", "الخلفية", "اللغة", "إخفاء الأزرار", "قفل الاتجاه", "جهة الشريط", "الحرارة والذاكرة", "تنظيف الذاكرة", "حماية OLED", "قفل الألعاب", "تطبيقات النظام", "إعادة الفحص", "تصدير", "استيراد", "لون", "صورة", "موجات", "فيديو", "متحرك", "تشغيل", "تثبيت", "بحث", "سريع", "رجوع", "تأكيد", "مرحبا في GameDeck", "بدون إنترنت · سريع جدا · لأجهزة الألعاب", "التحكم والاتجاه", "المظهر والخلفية", "التالي", "ابدأ الآن", "أعلى: التطبيقات · أسفل/R1+↓: شريط سريع", "محرك الخط"},
        {"Beranda", "Aplikasi", "Emulator", "Setelan", "Menu", "Tambah", "Edit Pintasan", "Bilah Cepat", "Semua", "Game", "App", "Fav", "Tampilan", "Sistem", "Gamepad", "App & Emu", "Beranda Utama", "Setelan Android", "Tema", "Wallpaper", "Bahasa", "Sembunyi Tombol", "Kunci Lanskap", "Sisi Bilah", "Suhu & RAM", "Bersihkan RAM", "Anti Burn-in", "Kunci Game", "App Sistem", "Pindai Ulang", "Ekspor", "Impor", "Polos", "Gambar", "Ombak", "Video", "Live", "Buka", "Semat", "Cari", "Cepat", "Kembali", "OK", "Selamat Datang", "Offline · Super Cepat · Untuk Konsol Handheld", "Kontrol & Sisi", "Tema & Wallpaper", "Lanjut", "Mulai", "Geser Atas: App · Bawah/R1+↓: Cepat · Cubit: Menu", "Mesin Font"},
    };

    // 软解 16x16 1-bit 像素字库缓存
    private static int[] glyphCps = null;
    private static byte[] glyphData = null;
    private static int currentLang = 0;
    private static boolean usePixelFont = false;
    private static boolean forcePixelFont = false;
    private static final Paint pixPaint = new Paint();

    public static void loadPixelFont(Context ctx) {
        if (glyphCps != null) return;
        try (InputStream is = ctx.getAssets().open("pixfont.bin");
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            byte[] raw = bos.toByteArray();
            if (raw.length < 9 || raw[0] != 'P' || raw[1] != 'X' || raw[2] != 'F') return;
            int count = (raw[4] & 0xFF) | ((raw[5] & 0xFF) << 8) | ((raw[6] & 0xFF) << 16) | ((raw[7] & 0xFF) << 24);
            int off = 9;
            int[] cps = new int[count];
            for (int i = 0; i < count; i++) {
                cps[i] = (raw[off] & 0xFF) | ((raw[off + 1] & 0xFF) << 8)
                        | ((raw[off + 2] & 0xFF) << 16) | ((raw[off + 3] & 0xFF) << 24);
                off += 4;
            }
            byte[] data = new byte[count * 32];
            System.arraycopy(raw, off, data, 0, Math.min(data.length, raw.length - off));
            glyphCps = cps;
            glyphData = data;
        } catch (Exception ignored) {
        }
    }

    public static int detectSystemLangIndex() {
        Locale loc = Locale.getDefault();
        String lang = loc.getLanguage().toLowerCase(Locale.US);
        String country = loc.getCountry().toUpperCase(Locale.US);
        if ("zh".equals(lang)) {
            return ("TW".equals(country) || "HK".equals(country) || "MO".equals(country)) ? 1 : 0;
        }
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equals(lang)) return i;
        }
        return 2; // English fallback
    }

    public static void setLanguage(int langIdx, TextPaint probePaint) {
        currentLang = Math.max(0, Math.min(LANG_COUNT - 1, langIdx));
        recheckFontFallback(probePaint);
    }

    public static int getLanguage() { return currentLang; }
    public static boolean isUsingPixelFont() { return usePixelFont || forcePixelFont; }
    public static void setForcePixelFont(boolean force) { forcePixelFont = force; }
    public static boolean isForcePixelFont() { return forcePixelFont; }

    /**
     * 检测系统原生矢量字库是否完整支持当前语言；缺字时自动切入像素点阵软解模式
     */
    public static void recheckFontFallback(TextPaint p) {
        if (forcePixelFont) {
            usePixelFont = true;
            return;
        }
        if (p == null) {
            usePixelFont = false;
            return;
        }
        String sample = TABLE[currentLang][K_WELCOME_TITLE] + TABLE[currentLang][K_CAT_THEME] + TABLE[currentLang][K_QUICK_SIDEBAR];
        boolean missing = false;
        if (Build.VERSION.SDK_INT >= 23) {
            for (int i = 0; i < sample.length(); i++) {
                char ch = sample.charAt(i);
                if (ch <= 0x20) continue;
                if (!p.hasGlyph(String.valueOf(ch))) {
                    missing = true;
                    break;
                }
            }
        }
        usePixelFont = missing;
    }

    private static final String[][] EXTRA_HOME = {
        {"按下 Home 键直达游戏桌面，不退回原系统", "暂不设置", "未设为默认桌面，按 Home 键将退回原桌面，确定跳过？", "确认暂不设置"},
        {"按下 Home 鍵直達遊戲桌面，不退回原系統", "暫不設定", "未設為預設桌面，按 Home 鍵將退回原桌面，確定跳過？", "確認暫不設定"},
        {"Press Home to return straight to GameDeck", "Skip", "Not set as default Home yet. Press Home will exit. Skip anyway?", "Confirm Skip"},
        {"ホームボタンでいつでも GameDeck に戻れます", "あとで", "標準ホーム未設定です。本当にスキップしますか？", "設定せず進む"},
        {"홈 버튼으로 언제든 GameDeck으로 돌아옵니다", "나중에", "기본 홈이 설정되지 않았습니다. 정말 건너뛸까요?", "건너뛰기 확인"},
        {"Кнопка Домой сразу откроет GameDeck", "Позже", "Главный экран не выбран. Пропустить?", "Подтвердить"},
        {"Pulsa Inicio para volver siempre a GameDeck", "Omitir", "No es el inicio predeterminado. ¿Seguro que omites?", "Confirmar"},
        {"Le bouton Accueil ramène toujours sur GameDeck", "Ignorer", "Non défini par défaut. Ignorer quand même ?", "Confirmer"},
        {"Home-Taste öffnet immer direkt GameDeck", "Später", "Noch kein Standard-Launcher. Wirklich überspringen?", "Bestätigen"},
        {"Botão Início sempre abre o GameDeck", "Pular", "Ainda não é a tela padrão. Pular mesmo assim?", "Confirmar"},
        {"Il tasto Home riporta sempre a GameDeck", "Salta", "Non è la Home predefinita. Saltare comunque?", "Conferma"},
        {"Ana Ekran tuşu doğrudan GameDeck açar", "Geç", "Varsayılan seçilmedi. Yine de geçilsin mi?", "Onayla"},
        {"Nhấn Home để quay lại GameDeck ngay lập tức", "Bỏ qua", "Chưa đặt làm màn hình chính. Vẫn bỏ qua?", "Xác nhận"},
        {"กดปุ่มโฮมเพื่อกลับมาหน้า GameDeck ทันที", "ข้าม", "ยังไม่ได้ตั้งเป็นหน้าหลัก ยืนยันข้ามหรือไม่?", "ยืนยันข้าม"},
        {"زر الرئيسية يعيدك مباشرة إلى GameDeck", "تخطي", "لم يتم تعيينه كواجهة افتراضية. تأكيد التخطي؟", "تأكيد"},
        {"Tombol Home langsung kembali ke GameDeck", "Lewati", "Belum diatur sebagai beranda utama. Yakin lewati?", "Konfirmasi"},
    };

    public static String t(int key) {
        if (key >= 51 && key <= 54) {
            return EXTRA_HOME[currentLang][key - 51];
        }
        if (key < 0 || key >= TABLE[0].length) return "";
        return TABLE[currentLang][key];
    }

    public static String langName(int idx) {
        return LANG_NAMES[Math.max(0, Math.min(LANG_COUNT - 1, idx))];
    }

    public static float measureText(String text, TextPaint tp) {
        if (text == null || text.isEmpty()) return 0f;
        if (!isUsingPixelFont() || glyphCps == null) {
            return tp.measureText(text);
        }
        float cell = tp.getTextSize();
        float total = 0f;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            total += (ch < 0x80) ? (cell * 0.58f) : (cell * 0.96f);
        }
        return total;
    }

    /**
     * 智能双路绘制：原生矢量字库完整时走硬件矢量渲染；缺字库或开启复古软解时走 16x16 像素点阵绘制
     */
    public static void drawText(Canvas canvas, String text, float x, float baselineY, TextPaint tp) {
        if (text == null || text.isEmpty()) return;
        if (!isUsingPixelFont() || glyphCps == null) {
            canvas.drawText(text, x, baselineY, tp);
            return;
        }
        float size = tp.getTextSize();
        float px = Math.max(1.0f, size / 16.0f);
        float topY = baselineY - size * 0.84f;
        float curX = x;
        pixPaint.setColor(tp.getColor());
        pixPaint.setStyle(Paint.Style.FILL);
        pixPaint.setAntiAlias(false);

        for (int i = 0; i < text.length(); i++) {
            int cp = text.charAt(i);
            if (cp == ' ') {
                curX += size * 0.40f;
                continue;
            }
            int idx = binarySearch(cp);
            if (idx < 0) {
                // 未收录的极少数字符(如动态数字/包名)回退原生绘制
                String s = String.valueOf((char) cp);
                canvas.drawText(s, curX, baselineY, tp);
                curX += tp.measureText(s);
                continue;
            }
            int base = idx * 32;
            for (int row = 0; row < 16; row++) {
                int b0 = glyphData[base + row * 2] & 0xFF;
                int b1 = glyphData[base + row * 2 + 1] & 0xFF;
                if (b0 == 0 && b1 == 0) continue;
                int rowBits = (b0 << 8) | b1;
                float ry = topY + row * px;
                for (int col = 0; col < 16; col++) {
                    if (((rowBits >> (15 - col)) & 1) != 0) {
                        canvas.drawRect(curX + col * px, ry, curX + (col + 1) * px + 0.35f, ry + px + 0.35f, pixPaint);
                    }
                }
            }
            curX += (cp < 0x80) ? (size * 0.58f) : (size * 0.96f);
        }
    }

    private static int binarySearch(int cp) {
        int lo = 0, hi = glyphCps.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int v = glyphCps[mid];
            if (v == cp) return mid;
            if (v < cp) lo = mid + 1;
            else hi = mid - 1;
        }
        return -1;
    }
}
