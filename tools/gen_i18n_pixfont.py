#!/usr/bin/env python3
"""
GameDeck 多语言字典与 16x16 1-bit 软解像素点阵字库生成器 (纯离线)
生成:
  1. android/assets/pixfont.bin  — 紧凑二进制像素点阵字库 (Header + Sorted Codepoints + 32B/char 1-bit bitmap)
  2. android/src/com/pure/launcher/I18n.java — 16国语言表 + 自动Locale匹配 + 系统字库缺失检测 + 像素软解渲染器
"""

import os
import struct
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT_BIN = ROOT / "android" / "assets" / "pixfont.bin"
OUT_JAVA = ROOT / "android" / "src" / "com" / "pure" / "launcher" / "I18n.java"

# 16 种语言定义: (code, native_name, strings_dict)
KEYS = [
    "tab_home", "tab_apps", "tab_emu", "tab_settings",
    "menu_btn", "add_app", "edit_shortcuts", "quick_sidebar",
    "filter_all", "filter_games", "filter_apps", "filter_fav",
    "cat_theme", "cat_handheld", "cat_gamepad", "cat_app_emu",
    "set_default_home", "set_sys_settings", "set_theme", "set_wallpaper",
    "set_language", "set_hide_hints", "set_orient", "set_sidebar_side",
    "set_hw_stats", "set_clean_ram", "set_oled", "set_kiosk",
    "set_sys_apps", "set_rescan", "set_export", "set_import",
    "wp_solid", "wp_image", "wp_dynamic", "wp_video", "wp_we",
    "hint_launch", "hint_pin", "hint_search", "hint_sidebar", "hint_back", "hint_ok",
    "welcome_title", "welcome_sub", "welcome_step2", "welcome_step3",
    "welcome_next", "welcome_start", "welcome_gesture", "pix_mode_label",
]

LANGS = [
    ("zh-CN", "简体中文", {
        "tab_home": "首页", "tab_apps": "全部应用", "tab_emu": "模拟器", "tab_settings": "设置",
        "menu_btn": "菜单", "add_app": "添加应用", "edit_shortcuts": "编辑快捷方式", "quick_sidebar": "掌机快捷栏",
        "filter_all": "全部", "filter_games": "游戏", "filter_apps": "应用", "filter_fav": "收藏",
        "cat_theme": "主题与外观", "cat_handheld": "掌机与系统", "cat_gamepad": "手柄调试", "cat_app_emu": "应用与模拟器",
        "set_default_home": "设置默认桌面", "set_sys_settings": "进入系统设置", "set_theme": "主题色", "set_wallpaper": "壁纸模式",
        "set_language": "界面语言", "set_hide_hints": "隐藏底部按键提示", "set_orient": "横屏方向锁", "set_sidebar_side": "侧边栏方向",
        "set_hw_stats": "状态栏温控与内存", "set_clean_ram": "一键清理后台内存", "set_oled": "OLED 防烧屏微移", "set_kiosk": "纯游戏机锁",
        "set_sys_apps": "显示系统应用", "set_rescan": "重新扫描应用与ROM", "set_export": "导出配置备份", "set_import": "导入配置恢复",
        "wp_solid": "纯色", "wp_image": "图片", "wp_dynamic": "动态", "wp_video": "视频", "wp_we": "WE壁纸",
        "hint_launch": "启动", "hint_pin": "置顶", "hint_search": "搜索", "hint_sidebar": "快捷栏", "hint_back": "返回", "hint_ok": "确认",
        "welcome_title": "欢迎使用 GameDeck", "welcome_sub": "零联网 · 极速启动 · 专为掌机与老设备打造",
        "welcome_step2": "操控与惯手设置", "welcome_step3": "外观与壁纸初设",
        "welcome_next": "下一步", "welcome_start": "开始使用",
        "welcome_gesture": "上滑抽屉 · 下滑/R1+↓快捷栏 · 双指捏合菜单", "pix_mode_label": "字体渲染模式",
    }),
    ("zh-TW", "繁體中文", {
        "tab_home": "首頁", "tab_apps": "全部應用", "tab_emu": "模擬器", "tab_settings": "設定",
        "menu_btn": "選單", "add_app": "新增應用", "edit_shortcuts": "編輯捷徑", "quick_sidebar": "掌機快捷列",
        "filter_all": "全部", "filter_games": "遊戲", "filter_apps": "應用", "filter_fav": "收藏",
        "cat_theme": "主題與外觀", "cat_handheld": "掌機與系統", "cat_gamepad": "手把除錯", "cat_app_emu": "應用與模擬器",
        "set_default_home": "設為預設桌面", "set_sys_settings": "進入系統設定", "set_theme": "主題色", "set_wallpaper": "桌布模式",
        "set_language": "介面語言", "set_hide_hints": "隱藏底部按鍵提示", "set_orient": "橫向螢幕鎖定", "set_sidebar_side": "側邊欄方向",
        "set_hw_stats": "狀態列溫度與記憶體", "set_clean_ram": "一鍵清理背景記憶體", "set_oled": "OLED 防烙印微移", "set_kiosk": "純遊戲機鎖定",
        "set_sys_apps": "顯示系統應用", "set_rescan": "重新掃描應用與ROM", "set_export": "匯出設定備份", "set_import": "匯入設定還原",
        "wp_solid": "純色", "wp_image": "圖片", "wp_dynamic": "動態", "wp_video": "影片", "wp_we": "WE桌布",
        "hint_launch": "啟動", "hint_pin": "置頂", "hint_search": "搜尋", "hint_sidebar": "快捷列", "hint_back": "返回", "hint_ok": "確認",
        "welcome_title": "歡迎使用 GameDeck", "welcome_sub": "零聯網 · 極速啟動 · 專為掌機與舊裝置打造",
        "welcome_step2": "操控與慣用手設定", "welcome_step3": "外觀與桌布初設",
        "welcome_next": "下一步", "welcome_start": "開始使用",
        "welcome_gesture": "上滑抽屜 · 下滑/R1+↓快捷列 · 雙指捏合選單", "pix_mode_label": "字型渲染模式",
    }),
    ("en", "English", {
        "tab_home": "Home", "tab_apps": "All Apps", "tab_emu": "Emulators", "tab_settings": "Settings",
        "menu_btn": "Menu", "add_app": "Add App", "edit_shortcuts": "Edit Shortcuts", "quick_sidebar": "Quick Bar",
        "filter_all": "All", "filter_games": "Games", "filter_apps": "Apps", "filter_fav": "Fav",
        "cat_theme": "Appearance", "cat_handheld": "System", "cat_gamepad": "Gamepad", "cat_app_emu": "Apps & Emu",
        "set_default_home": "Default Home", "set_sys_settings": "Android Settings", "set_theme": "Theme", "set_wallpaper": "Wallpaper",
        "set_language": "Language", "set_hide_hints": "Hide Button Hints", "set_orient": "Orientation Lock", "set_sidebar_side": "Sidebar Side",
        "set_hw_stats": "Status Temp & RAM", "set_clean_ram": "Clean Background RAM", "set_oled": "OLED Burn-in Shift", "set_kiosk": "Kiosk Game Lock",
        "set_sys_apps": "Show System Apps", "set_rescan": "Rescan Apps & ROMs", "set_export": "Export Backup", "set_import": "Import Backup",
        "wp_solid": "Solid", "wp_image": "Image", "wp_dynamic": "Wave", "wp_video": "Video", "wp_we": "Live WP",
        "hint_launch": "Launch", "hint_pin": "Pin", "hint_search": "Search", "hint_sidebar": "QuickBar", "hint_back": "Back", "hint_ok": "OK",
        "welcome_title": "Welcome to GameDeck", "welcome_sub": "Offline · Ultra-fast · Built for Handhelds",
        "welcome_step2": "Controls & Handedness", "welcome_step3": "Theme & Wallpaper",
        "welcome_next": "Next", "welcome_start": "Get Started",
        "welcome_gesture": "Swipe Up: Apps · Down/R1+Down: QuickBar · Pinch: Menu", "pix_mode_label": "Font Engine",
    }),
    ("ja", "日本語", {
        "tab_home": "ホーム", "tab_apps": "アプリ", "tab_emu": "エミュ", "tab_settings": "設定",
        "menu_btn": "メニュー", "add_app": "追加", "edit_shortcuts": "ショートカット編集", "quick_sidebar": "クイックバー",
        "filter_all": "すべて", "filter_games": "ゲーム", "filter_apps": "アプリ", "filter_fav": "お気に入り",
        "cat_theme": "外観とテーマ", "cat_handheld": "本体とシステム", "cat_gamepad": "コントローラー", "cat_app_emu": "アプリとエミュ",
        "set_default_home": "標準ホームに設定", "set_sys_settings": "Android 設定", "set_theme": "テーマ色", "set_wallpaper": "壁紙モード",
        "set_language": "表示言語", "set_hide_hints": "ボタン表示を隠す", "set_orient": "横画面ロック", "set_sidebar_side": "サイドバー位置",
        "set_hw_stats": "温度とメモリ表示", "set_clean_ram": "メモリ解放", "set_oled": "OLED 焼き付き防止", "set_kiosk": "ゲーム専用ロック",
        "set_sys_apps": "システムアプリ表示", "set_rescan": "再スキャン", "set_export": "設定を保存", "set_import": "設定を復元",
        "wp_solid": "単色", "wp_image": "画像", "wp_dynamic": "動的", "wp_video": "動画", "wp_we": "ライブ",
        "hint_launch": "起動", "hint_pin": "固定", "hint_search": "検索", "hint_sidebar": "クイック", "hint_back": "戻る", "hint_ok": "決定",
        "welcome_title": "GameDeck へようこそ", "welcome_sub": "完全オフライン · 高速起動 · 携帯機向けホーム",
        "welcome_step2": "操作と利き手設定", "welcome_step3": "テーマと壁紙",
        "welcome_next": "次へ", "welcome_start": "はじめる",
        "welcome_gesture": "上スワイプ:アプリ · 下/R1+↓:クイック · ピンチ:メニュー", "pix_mode_label": "フォント描画",
    }),
    ("ko", "한국어", {
        "tab_home": "홈", "tab_apps": "모든 앱", "tab_emu": "에뮬레이터", "tab_settings": "설정",
        "menu_btn": "메뉴", "add_app": "앱 추가", "edit_shortcuts": "바로가기 편집", "quick_sidebar": "퀵 사이드바",
        "filter_all": "전체", "filter_games": "게임", "filter_apps": "앱", "filter_fav": "즐겨찾기",
        "cat_theme": "테마 및 외관", "cat_handheld": "기기 및 시스템", "cat_gamepad": "게임패드 테스트", "cat_app_emu": "앱 및 에뮬",
        "set_default_home": "기본 홈 설정", "set_sys_settings": "시스템 설정", "set_theme": "테마 색상", "set_wallpaper": "배경화면 모드",
        "set_language": "표시 언어", "set_hide_hints": "하단 버튼 숨기기", "set_orient": "가로 방향 고정", "set_sidebar_side": "사이드바 위치",
        "set_hw_stats": "온도 및 메모리 표시", "set_clean_ram": "백그라운드 정리", "set_oled": "OLED 번인 방지", "set_kiosk": "게임기 잠금",
        "set_sys_apps": "시스템 앱 표시", "set_rescan": "다시 스캔", "set_export": "설정 내보내기", "set_import": "설정 가져오기",
        "wp_solid": "단색", "wp_image": "이미지", "wp_dynamic": "동적", "wp_video": "비디오", "wp_we": "라이브",
        "hint_launch": "실행", "hint_pin": "고정", "hint_search": "검색", "hint_sidebar": "퀵바", "hint_back": "뒤로", "hint_ok": "확인",
        "welcome_title": "GameDeck 환영합니다", "welcome_sub": "오프라인 · 초고속 · 휴대용 게임기 전용 홈",
        "welcome_step2": "조작 및 방향 설정", "welcome_step3": "테마 및 배경화면",
        "welcome_next": "다음", "welcome_start": "시작하기",
        "welcome_gesture": "위로: 앱 · 아래/R1+↓: 퀵바 · 핀치: 메뉴", "pix_mode_label": "글꼴 렌더링",
    }),
    ("ru", "Русский", {
        "tab_home": "Главная", "tab_apps": "Приложения", "tab_emu": "Эмуляторы", "tab_settings": "Настройки",
        "menu_btn": "Меню", "add_app": "Добавить", "edit_shortcuts": "Ярлыки", "quick_sidebar": "Быстрая панель",
        "filter_all": "Все", "filter_games": "Игры", "filter_apps": "Прог.", "filter_fav": "Избр.",
        "cat_theme": "Внешний вид", "cat_handheld": "Система", "cat_gamepad": "Геймпад", "cat_app_emu": "Прил. и эмул.",
        "set_default_home": "Главный экран", "set_sys_settings": "Настройки Android", "set_theme": "Цвет темы", "set_wallpaper": "Обои",
        "set_language": "Язык", "set_hide_hints": "Скрыть подсказки", "set_orient": "Ориентация", "set_sidebar_side": "Сторона панели",
        "set_hw_stats": "Темп. и ОЗУ", "set_clean_ram": "Очистить ОЗУ", "set_oled": "Защита OLED", "set_kiosk": "Игровой замок",
        "set_sys_apps": "Системные прил.", "set_rescan": "Сканировать", "set_export": "Экспорт", "set_import": "Импорт",
        "wp_solid": "Цвет", "wp_image": "Фото", "wp_dynamic": "Волны", "wp_video": "Видео", "wp_we": "Живые",
        "hint_launch": "Запуск", "hint_pin": "Закр.", "hint_search": "Поиск", "hint_sidebar": "Панель", "hint_back": "Назад", "hint_ok": "ОК",
        "welcome_title": "Добро пожаловать", "welcome_sub": "Офлайн · Быстрый старт · Для портативных консолей",
        "welcome_step2": "Управление", "welcome_step3": "Тема и обои",
        "welcome_next": "Далее", "welcome_start": "Начать",
        "welcome_gesture": "Вверх: Прил. · Вниз/R1+↓: Панель · Щипок: Меню", "pix_mode_label": "Рендер шрифта",
    }),
    ("es", "Español", {
        "tab_home": "Inicio", "tab_apps": "Apps", "tab_emu": "Emuladores", "tab_settings": "Ajustes",
        "menu_btn": "Menú", "add_app": "Añadir", "edit_shortcuts": "Editar accesos", "quick_sidebar": "Barra rápida",
        "filter_all": "Todo", "filter_games": "Juegos", "filter_apps": "Apps", "filter_fav": "Fav",
        "cat_theme": "Apariencia", "cat_handheld": "Sistema", "cat_gamepad": "Mando", "cat_app_emu": "Apps y Emu",
        "set_default_home": "Inicio por defecto", "set_sys_settings": "Ajustes Android", "set_theme": "Tema", "set_wallpaper": "Fondo",
        "set_language": "Idioma", "set_hide_hints": "Ocultar guía", "set_orient": "Orientación", "set_sidebar_side": "Lado de barra",
        "set_hw_stats": "Temp y RAM", "set_clean_ram": "Limpiar RAM", "set_oled": "Protección OLED", "set_kiosk": "Modo consola",
        "set_sys_apps": "Apps sistema", "set_rescan": "Reescanear", "set_export": "Exportar", "set_import": "Importar",
        "wp_solid": "Sólido", "wp_image": "Imagen", "wp_dynamic": "Ondas", "wp_video": "Video", "wp_we": "Vivo",
        "hint_launch": "Abrir", "hint_pin": "Fijar", "hint_search": "Buscar", "hint_sidebar": "Barra", "hint_back": "Atrás", "hint_ok": "OK",
        "welcome_title": "Bienvenido a GameDeck", "welcome_sub": "Sin conexión · Ultrarrápido · Para consolas portátiles",
        "welcome_step2": "Controles y lado", "welcome_step3": "Tema y fondo",
        "welcome_next": "Siguiente", "welcome_start": "Empezar",
        "welcome_gesture": "Arriba: Apps · Abajo/R1+↓: Barra · Pellizco: Menú", "pix_mode_label": "Motor de fuente",
    }),
    ("fr", "Français", {
        "tab_home": "Accueil", "tab_apps": "Apps", "tab_emu": "Émulateurs", "tab_settings": "Paramètres",
        "menu_btn": "Menu", "add_app": "Ajouter", "edit_shortcuts": "Raccourcis", "quick_sidebar": "Barre rapide",
        "filter_all": "Tout", "filter_games": "Jeux", "filter_apps": "Apps", "filter_fav": "Fav",
        "cat_theme": "Apparence", "cat_handheld": "Système", "cat_gamepad": "Manette", "cat_app_emu": "Apps & Ému",
        "set_default_home": "Accueil par défaut", "set_sys_settings": "Paramètres Android", "set_theme": "Thème", "set_wallpaper": "Fond",
        "set_language": "Langue", "set_hide_hints": "Masquer l'aide", "set_orient": "Orientation", "set_sidebar_side": "Côté barre",
        "set_hw_stats": "Temp & RAM", "set_clean_ram": "Nettoyer RAM", "set_oled": "Protection OLED", "set_kiosk": "Verrou jeu",
        "set_sys_apps": "Apps système", "set_rescan": "Actualiser", "set_export": "Exporter", "set_import": "Importer",
        "wp_solid": "Uni", "wp_image": "Image", "wp_dynamic": "Ondes", "wp_video": "Vidéo", "wp_we": "Animé",
        "hint_launch": "Lancer", "hint_pin": "Épingler", "hint_search": "Chercher", "hint_sidebar": "Barre", "hint_back": "Retour", "hint_ok": "OK",
        "welcome_title": "Bienvenue sur GameDeck", "welcome_sub": "Hors-ligne · Ultra-rapide · Pour consoles portables",
        "welcome_step2": "Contrôles", "welcome_step3": "Thème et fond",
        "welcome_next": "Suivant", "welcome_start": "Démarrer",
        "welcome_gesture": "Haut: Apps · Bas/R1+↓: Barre · Pincer: Menu", "pix_mode_label": "Moteur police",
    }),
    ("de", "Deutsch", {
        "tab_home": "Start", "tab_apps": "Apps", "tab_emu": "Emulatoren", "tab_settings": "Optionen",
        "menu_btn": "Menü", "add_app": "Hinzufügen", "edit_shortcuts": "Verknüpfungen", "quick_sidebar": "Schnellleiste",
        "filter_all": "Alle", "filter_games": "Spiele", "filter_apps": "Apps", "filter_fav": "Fav",
        "cat_theme": "Design", "cat_handheld": "System", "cat_gamepad": "Gamepad", "cat_app_emu": "Apps & Emu",
        "set_default_home": "Standard-Launcher", "set_sys_settings": "Android-System", "set_theme": "Farbe", "set_wallpaper": "Hintergrund",
        "set_language": "Sprache", "set_hide_hints": "Hinweise aus", "set_orient": "Ausrichtung", "set_sidebar_side": "Leistenseite",
        "set_hw_stats": "Temp & RAM", "set_clean_ram": "RAM leeren", "set_oled": "OLED-Schutz", "set_kiosk": "Spielmodus",
        "set_sys_apps": "System-Apps", "set_rescan": "Neu scannen", "set_export": "Export", "set_import": "Import",
        "wp_solid": "Farbe", "wp_image": "Bild", "wp_dynamic": "Wellen", "wp_video": "Video", "wp_we": "Live",
        "hint_launch": "Start", "hint_pin": "Pin", "hint_search": "Suche", "hint_sidebar": "Leiste", "hint_back": "Zurück", "hint_ok": "OK",
        "welcome_title": "Willkommen bei GameDeck", "welcome_sub": "Offline · Ultraschnell · Für Handhelds",
        "welcome_step2": "Steuerung", "welcome_step3": "Design & Hintergrund",
        "welcome_next": "Weiter", "welcome_start": "Loslegen",
        "welcome_gesture": "Hoch: Apps · Runter/R1+↓: Leiste · Pinch: Menü", "pix_mode_label": "Schrift-Engine",
    }),
    ("pt", "Português", {
        "tab_home": "Início", "tab_apps": "Apps", "tab_emu": "Emuladores", "tab_settings": "Ajustes",
        "menu_btn": "Menu", "add_app": "Adicionar", "edit_shortcuts": "Editar atalhos", "quick_sidebar": "Barra rápida",
        "filter_all": "Tudo", "filter_games": "Jogos", "filter_apps": "Apps", "filter_fav": "Fav",
        "cat_theme": "Aparência", "cat_handheld": "Sistema", "cat_gamepad": "Controle", "cat_app_emu": "Apps e Emu",
        "set_default_home": "Tela padrão", "set_sys_settings": "Config. Android", "set_theme": "Tema", "set_wallpaper": "Papel parede",
        "set_language": "Idioma", "set_hide_hints": "Ocultar dicas", "set_orient": "Orientação", "set_sidebar_side": "Lado barra",
        "set_hw_stats": "Temp e RAM", "set_clean_ram": "Limpar RAM", "set_oled": "Proteção OLED", "set_kiosk": "Trava jogo",
        "set_sys_apps": "Apps sistema", "set_rescan": "Reescanear", "set_export": "Exportar", "set_import": "Importar",
        "wp_solid": "Sólido", "wp_image": "Imagem", "wp_dynamic": "Ondas", "wp_video": "Vídeo", "wp_we": "Vivo",
        "hint_launch": "Abrir", "hint_pin": "Fixar", "hint_search": "Buscar", "hint_sidebar": "Barra", "hint_back": "Voltar", "hint_ok": "OK",
        "welcome_title": "Bem-vindo ao GameDeck", "welcome_sub": "Offline · Ultrarrápido · Para portáteis",
        "welcome_step2": "Controles", "welcome_step3": "Tema e fundo",
        "welcome_next": "Próximo", "welcome_start": "Começar",
        "welcome_gesture": "Cima: Apps · Baixo/R1+↓: Barra · Pinça: Menu", "pix_mode_label": "Motor fonte",
    }),
    ("it", "Italiano", {
        "tab_home": "Home", "tab_apps": "App", "tab_emu": "Emulatori", "tab_settings": "Opzioni",
        "menu_btn": "Menu", "add_app": "Aggiungi", "edit_shortcuts": "Scorciatoie", "quick_sidebar": "Barra rapida",
        "filter_all": "Tutte", "filter_games": "Giochi", "filter_apps": "App", "filter_fav": "Pref.",
        "cat_theme": "Aspetto", "cat_handheld": "Sistema", "cat_gamepad": "Gamepad", "cat_app_emu": "App & Emu",
        "set_default_home": "Home predefinita", "set_sys_settings": "Impost. Android", "set_theme": "Tema", "set_wallpaper": "Sfondo",
        "set_language": "Lingua", "set_hide_hints": "Nascondi tasti", "set_orient": "Orientamento", "set_sidebar_side": "Lato barra",
        "set_hw_stats": "Temp e RAM", "set_clean_ram": "Pulisci RAM", "set_oled": "Salva OLED", "set_kiosk": "Blocco giochi",
        "set_sys_apps": "App sistema", "set_rescan": "Riscansiona", "set_export": "Esporta", "set_import": "Importa",
        "wp_solid": "Tinta", "wp_image": "Foto", "wp_dynamic": "Onde", "wp_video": "Video", "wp_we": "Live",
        "hint_launch": "Avvia", "hint_pin": "Fissa", "hint_search": "Cerca", "hint_sidebar": "Barra", "hint_back": "Indietro", "hint_ok": "OK",
        "welcome_title": "Benvenuto in GameDeck", "welcome_sub": "Offline · Ultraveloce · Per console portatili",
        "welcome_step2": "Controlli", "welcome_step3": "Tema e sfondo",
        "welcome_next": "Avanti", "welcome_start": "Inizia",
        "welcome_gesture": "Su: App · Giù/R1+↓: Barra · Pinch: Menu", "pix_mode_label": "Motore font",
    }),
    ("tr", "Türkçe", {
        "tab_home": "Ana Ekran", "tab_apps": "Uygulamalar", "tab_emu": "Emülatörler", "tab_settings": "Ayarlar",
        "menu_btn": "Menü", "add_app": "Ekle", "edit_shortcuts": "Kısayollar", "quick_sidebar": "Hızlı Menü",
        "filter_all": "Tümü", "filter_games": "Oyun", "filter_apps": "Uyg.", "filter_fav": "Fav",
        "cat_theme": "Görünüm", "cat_handheld": "Sistem", "cat_gamepad": "Oyun Kolu", "cat_app_emu": "Uyg. & Emu",
        "set_default_home": "Varsayılan Ev", "set_sys_settings": "Android Ayarları", "set_theme": "Tema", "set_wallpaper": "Duvar Kağıdı",
        "set_language": "Dil", "set_hide_hints": "İpuçlarını Gizle", "set_orient": "Yön Kilidi", "set_sidebar_side": "Kenar Yönü",
        "set_hw_stats": "Sıcaklık & RAM", "set_clean_ram": "RAM Temizle", "set_oled": "OLED Koruma", "set_kiosk": "Oyun Kilidi",
        "set_sys_apps": "Sistem Uyg.", "set_rescan": "Tara", "set_export": "Dışa Aktar", "set_import": "İçe Aktar",
        "wp_solid": "Düz", "wp_image": "Resim", "wp_dynamic": "Dalga", "wp_video": "Video", "wp_we": "Canlı",
        "hint_launch": "Başlat", "hint_pin": "Sabitle", "hint_search": "Ara", "hint_sidebar": "Hızlı", "hint_back": "Geri", "hint_ok": "Tamam",
        "welcome_title": "GameDeck Hoş Geldiniz", "welcome_sub": "Çevrimdışı · Ultra Hızlı · El Konsolları İçin",
        "welcome_step2": "Kontroller", "welcome_step3": "Tema & Duvar Kağıdı",
        "welcome_next": "İleri", "welcome_start": "Başla",
        "welcome_gesture": "Yukarı: Uyg · Aşağı/R1+↓: Hızlı · Kıstır: Menü", "pix_mode_label": "Yazı Motoru",
    }),
    ("vi", "Tiếng Việt", {
        "tab_home": "Trang chủ", "tab_apps": "Ứng dụng", "tab_emu": "Giả lập", "tab_settings": "Cài đặt",
        "menu_btn": "Menu", "add_app": "Thêm", "edit_shortcuts": "Sửa lối tắt", "quick_sidebar": "Thanh nhanh",
        "filter_all": "Tất cả", "filter_games": "Game", "filter_apps": "App", "filter_fav": "Thích",
        "cat_theme": "Giao diện", "cat_handheld": "Hệ thống", "cat_gamepad": "Tay cầm", "cat_app_emu": "App & Emu",
        "set_default_home": "Màn hình chính", "set_sys_settings": "Cài đặt Android", "set_theme": "Chủ đề", "set_wallpaper": "Hình nền",
        "set_language": "Ngôn ngữ", "set_hide_hints": "Ẩn gợi ý phím", "set_orient": "Khóa xoay ngang", "set_sidebar_side": "Vị trí thanh",
        "set_hw_stats": "Nhiệt & RAM", "set_clean_ram": "Dọn RAM", "set_oled": "Chống lưu ảnh", "set_kiosk": "Khóa máy game",
        "set_sys_apps": "App hệ thống", "set_rescan": "Quét lại", "set_export": "Sao lưu", "set_import": "Khôi phục",
        "wp_solid": "Màu", "wp_image": "Ảnh", "wp_dynamic": "Sóng", "wp_video": "Video", "wp_we": "Động",
        "hint_launch": "Mở", "hint_pin": "Ghim", "hint_search": "Tìm", "hint_sidebar": "Nhanh", "hint_back": "Quay lại", "hint_ok": "Chọn",
        "welcome_title": "Chào mừng GameDeck", "welcome_sub": "Ngoại tuyến · Siêu nhẹ · Dành cho máy chơi game",
        "welcome_step2": "Điều khiển", "welcome_step3": "Chủ đề & Hình nền",
        "welcome_next": "Tiếp", "welcome_start": "Bắt đầu",
        "welcome_gesture": "Vuốt lên: App · Xuống/R1+↓: Thanh nhanh · Chụm: Menu", "pix_mode_label": "Bộ dựng chữ",
    }),
    ("th", "ไทย", {
        "tab_home": "หน้าหลัก", "tab_apps": "แอปทั้งหมด", "tab_emu": "อีมูเลเตอร์", "tab_settings": "ตั้งค่า",
        "menu_btn": "เมนู", "add_app": "เพิ่มแอป", "edit_shortcuts": "แก้ไขทางลัด", "quick_sidebar": "แถบด่วน",
        "filter_all": "ทั้งหมด", "filter_games": "เกม", "filter_apps": "แอป", "filter_fav": "โปรด",
        "cat_theme": "ธีมและภาพ", "cat_handheld": "ระบบเครื่อง", "cat_gamepad": "ทดสอบจอย", "cat_app_emu": "แอปและอีมู",
        "set_default_home": "ตั้งเป็นหน้าหลัก", "set_sys_settings": "ตั้งค่า Android", "set_theme": "สีธีม", "set_wallpaper": "วอลเปเปอร์",
        "set_language": "ภาษา", "set_hide_hints": "ซ่อนปุ่มแนะนำ", "set_orient": "ล็อกแนวนอน", "set_sidebar_side": "ด้านแถบด่วน",
        "set_hw_stats": "อุณหภูมิและแรม", "set_clean_ram": "ล้างแรม", "set_oled": "กันจอเบิร์น OLED", "set_kiosk": "โหมดล็อกเกม",
        "set_sys_apps": "แสดงแอประบบ", "set_rescan": "สแกนใหม่", "set_export": "สำรองค่า", "set_import": "กู้คืนค่า",
        "wp_solid": "สีพื้น", "wp_image": "รูปภาพ", "wp_dynamic": "คลื่น", "wp_video": "วิดีโอ", "wp_we": "ไลฟ์",
        "hint_launch": "เปิด", "hint_pin": "ปักหมุด", "hint_search": "ค้นหา", "hint_sidebar": "แถบด่วน", "hint_back": "กลับ", "hint_ok": "ตกลง",
        "welcome_title": "ยินดีต้อนรับสู่ GameDeck", "welcome_sub": "ออฟไลน์ · เร็วสุดขีด · เพื่อเครื่องเกมพกพา",
        "welcome_step2": "ตั้งค่าการควบคุม", "welcome_step3": "ธีมและวอลเปเปอร์",
        "welcome_next": "ถัดไป", "welcome_start": "เริ่มใช้งาน",
        "welcome_gesture": "ปัดขึ้น: แอป · ปัดลง/R1+↓: แถบด่วน · บีบนิ้ว: เมนู", "pix_mode_label": "ระบบฟอนต์",
    }),
    ("ar", "العربية", {
        "tab_home": "الرئيسية", "tab_apps": "التطبيقات", "tab_emu": "المحاكيات", "tab_settings": "الإعدادات",
        "menu_btn": "القائمة", "add_app": "إضافة", "edit_shortcuts": "الاختصارات", "quick_sidebar": "الشريط السريع",
        "filter_all": "الكل", "filter_games": "ألعاب", "filter_apps": "تطبيقات", "filter_fav": "المفضلة",
        "cat_theme": "المظهر", "cat_handheld": "النظام", "cat_gamepad": "يد التحكم", "cat_app_emu": "التطبيقات",
        "set_default_home": "الواجهة الافتراضية", "set_sys_settings": "إعدادات أندرويد", "set_theme": "اللون", "set_wallpaper": "الخلفية",
        "set_language": "اللغة", "set_hide_hints": "إخفاء الأزرار", "set_orient": "قفل الاتجاه", "set_sidebar_side": "جهة الشريط",
        "set_hw_stats": "الحرارة والذاكرة", "set_clean_ram": "تنظيف الذاكرة", "set_oled": "حماية OLED", "set_kiosk": "قفل الألعاب",
        "set_sys_apps": "تطبيقات النظام", "set_rescan": "إعادة الفحص", "set_export": "تصدير", "set_import": "استيراد",
        "wp_solid": "لون", "wp_image": "صورة", "wp_dynamic": "موجات", "wp_video": "فيديو", "wp_we": "متحرك",
        "hint_launch": "تشغيل", "hint_pin": "تثبيت", "hint_search": "بحث", "hint_sidebar": "سريع", "hint_back": "رجوع", "hint_ok": "تأكيد",
        "welcome_title": "مرحبا في GameDeck", "welcome_sub": "بدون إنترنت · سريع جدا · لأجهزة الألعاب",
        "welcome_step2": "التحكم والاتجاه", "welcome_step3": "المظهر والخلفية",
        "welcome_next": "التالي", "welcome_start": "ابدأ الآن",
        "welcome_gesture": "أعلى: التطبيقات · أسفل/R1+↓: شريط سريع", "pix_mode_label": "محرك الخط",
    }),
    ("id", "Indonesia", {
        "tab_home": "Beranda", "tab_apps": "Aplikasi", "tab_emu": "Emulator", "tab_settings": "Setelan",
        "menu_btn": "Menu", "add_app": "Tambah", "edit_shortcuts": "Edit Pintasan", "quick_sidebar": "Bilah Cepat",
        "filter_all": "Semua", "filter_games": "Game", "filter_apps": "App", "filter_fav": "Fav",
        "cat_theme": "Tampilan", "cat_handheld": "Sistem", "cat_gamepad": "Gamepad", "cat_app_emu": "App & Emu",
        "set_default_home": "Beranda Utama", "set_sys_settings": "Setelan Android", "set_theme": "Tema", "set_wallpaper": "Wallpaper",
        "set_language": "Bahasa", "set_hide_hints": "Sembunyi Tombol", "set_orient": "Kunci Lanskap", "set_sidebar_side": "Sisi Bilah",
        "set_hw_stats": "Suhu & RAM", "set_clean_ram": "Bersihkan RAM", "set_oled": "Anti Burn-in", "set_kiosk": "Kunci Game",
        "set_sys_apps": "App Sistem", "set_rescan": "Pindai Ulang", "set_export": "Ekspor", "set_import": "Impor",
        "wp_solid": "Polos", "wp_image": "Gambar", "wp_dynamic": "Ombak", "wp_video": "Video", "wp_we": "Live",
        "hint_launch": "Buka", "hint_pin": "Semat", "hint_search": "Cari", "hint_sidebar": "Cepat", "hint_back": "Kembali", "hint_ok": "OK",
        "welcome_title": "Selamat Datang", "welcome_sub": "Offline · Super Cepat · Untuk Konsol Handheld",
        "welcome_step2": "Kontrol & Sisi", "welcome_step3": "Tema & Wallpaper",
        "welcome_next": "Lanjut", "welcome_start": "Mulai",
        "welcome_gesture": "Geser Atas: App · Bawah/R1+↓: Cepat · Cubit: Menu", "pix_mode_label": "Mesin Font",
    }),
]


def load_win_fonts():
    font_dir = Path(r"C:\Windows\Fonts")
    candidates = [
        ("cjk", ["msyh.ttc", "simhei.ttf"]),
        ("jp", ["meiryo.ttc", "msgothic.ttc", "yugothm.ttc", "msyh.ttc"]),
        ("kr", ["malgun.ttf", "gulim.ttc"]),
        ("th", ["leelawui.ttf", "tahoma.ttf", "angsana.ttc"]),
        ("ar", ["segoeui.ttf", "tahoma.ttf", "arial.ttf"]),
        ("lat", ["segoeui.ttf", "arial.ttf", "msyh.ttc"]),
    ]
    loaded = {}
    for key, names in candidates:
        for fn in names:
            p = font_dir / fn
            if p.exists():
                try:
                    loaded[key] = ImageFont.truetype(str(p), 14)
                    break
                except Exception:
                    pass
    return loaded


def pick_font_for_cp(cp: int, fonts: dict):
    if 0xAC00 <= cp <= 0xD7AF or 0x1100 <= cp <= 0x11FF:
        return fonts.get("kr") or fonts.get("cjk")
    if 0x3040 <= cp <= 0x30FF or 0x31F0 <= cp <= 0x31FF:
        return fonts.get("jp") or fonts.get("cjk")
    if 0x0E00 <= cp <= 0x0E7F:
        return fonts.get("th") or fonts.get("lat")
    if 0x0600 <= cp <= 0x06FF or 0xFB50 <= cp <= 0xFEFF:
        return fonts.get("ar") or fonts.get("lat")
    if 0x4E00 <= cp <= 0x9FFF:
        return fonts.get("cjk") or fonts.get("jp")
    return fonts.get("lat") or fonts.get("cjk")


def rasterize_16x16(ch: str, font) -> bytes:
    img = Image.new("L", (16, 16), 0)
    draw = ImageDraw.Draw(img)
    bbox = draw.textbbox((0, 0), ch, font=font)
    w = max(1, bbox[2] - bbox[0])
    h = max(1, bbox[3] - bbox[1])
    ox = (16 - w) // 2 - bbox[0]
    oy = (16 - h) // 2 - bbox[1]
    draw.text((ox, oy), ch, fill=255, font=font)
    px = img.load()
    bits = bytearray(32)
    for y in range(16):
        b0 = 0
        b1 = 0
        for x in range(8):
            if px[x, y] >= 96:
                b0 |= (1 << (7 - x))
            if px[x + 8, y] >= 96:
                b1 |= (1 << (7 - x))
        bits[y * 2] = b0
        bits[y * 2 + 1] = b1
    return bytes(bits)


def build_pixfont(chars: set):
    fonts = load_win_fonts()
    cps = sorted(ord(c) for c in chars if ord(c) >= 0x20)
    OUT_BIN.parent.mkdir(parents=True, exist_ok=True)
    with open(OUT_BIN, "wb") as f:
        # Header: magic "PXF1" + count(u32) + glyph_size(u8=16)
        f.write(b"PXF1")
        f.write(struct.pack("<IB", len(cps), 16))
        for cp in cps:
            f.write(struct.pack("<I", cp))
        for cp in cps:
            ch = chr(cp)
            font = pick_font_for_cp(cp, fonts)
            f.write(rasterize_16x16(ch, font))
    print(f"Generated {OUT_BIN}: {len(cps)} glyphs, {OUT_BIN.stat().st_size} bytes")


def esc_java(s: str) -> str:
    return s.replace("\\", "\\\\").replace('"', '\\"')


def build_java():
    lines = [
        "package com.pure.launcher;",
        "",
        "import android.content.Context;",
        "import android.graphics.Canvas;",
        "import android.graphics.Paint;",
        "import android.os.Build;",
        "import android.text.TextPaint;",
        "",
        "import java.io.ByteArrayOutputStream;",
        "import java.io.InputStream;",
        "import java.util.Locale;",
        "",
        "/**",
        " * 16 国语言字典 + 软解像素点阵字库引擎 (pixfont.bin)",
        " * - 优先检测系统原生矢量字库是否支持当前语言字符",
        " * - 若系统字库阉割/缺失 (如仅含中英字库的设备切换至日/韩/俄/泰/阿文)，自动切换 16x16 软解像素点阵渲染，永不出现豆腐块",
        " */",
        "public final class I18n {",
        f"    public static final int LANG_COUNT = {len(LANGS)};",
    ]

    for idx, k in enumerate(KEYS):
        lines.append(f"    public static final int K_{k.upper()} = {idx};")

    codes = ", ".join(f'"{c}"' for c, _, _ in LANGS)
    names = ", ".join(f'"{esc_java(n)}"' for _, n, _ in LANGS)
    lines.append(f"    public static final String[] LANG_CODES = {{{codes}}};")
    lines.append(f"    public static final String[] LANG_NAMES = {{{names}}};")

    lines.append("    private static final String[][] TABLE = {")
    for _, _, d in LANGS:
        row = ", ".join(f'"{esc_java(d[k])}"' for k in KEYS)
        lines.append(f"        {{{row}}},")
    lines.append("    };")

    lines.append("""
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

    public static String t(int key) {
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
""")

    OUT_JAVA.write_text("\n".join(lines), encoding="utf-8")
    print(f"Generated {OUT_JAVA}: {len(LANGS)} languages, {len(KEYS)} keys")


def main():
    chars = set("0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz+-/:.%()[]°<>·▾▸◀▶↓ ")
    for _, name, d in LANGS:
        chars.update(name)
        for v in d.values():
            chars.update(v)
    build_pixfont(chars)
    build_java()


if __name__ == "__main__":
    main()
