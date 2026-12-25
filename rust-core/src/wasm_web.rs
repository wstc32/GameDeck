//! WebAssembly live interactive preview engine for GameDeck official website.
//! Reuses the exact same GLSL starlight-wave shader math and state machine logic
//! as the Android native Rust core, with zero external crates.

const WEB_FRAG_SRC: &[u8] = b"#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform vec2 uRes;
uniform float uTime;
uniform float uDepth;
uniform vec3 uBgDark;
uniform vec3 uBgMid;
uniform vec3 uGlow;
uniform vec3 uGlowBright;
float hash21(vec2 p){ p=fract(p*vec2(0.1031,0.1030)); p+=dot(p,p.yx+33.33); return fract((p.x+p.y)*p.x); }
float ign(vec2 xy){ return fract(52.9829189*fract(dot(xy,vec2(0.06711056,0.00583715)))); }
void main(){
  vec2 uv = vec2(gl_FragCoord.x/uRes.x, 1.0 - gl_FragCoord.y/uRes.y);
  float aspect = uRes.x / max(uRes.y, 1.0);
  float zoom = 1.0 + 0.14 * uDepth;
  vec2 p = (uv - vec2(0.5, 0.56)) / zoom + vec2(0.5, 0.56 + 0.10 * uDepth);
  vec3 col = mix(uBgDark, uBgMid, smoothstep(0.0,0.72,p.y)*(1.0-smoothstep(0.76,1.05,p.y)));
  col += uGlow * (exp(-length((uv-vec2(0.14,0.14))*vec2(1.4,1.8))*2.1)*0.22);
  col += uGlow * (exp(-length((p-vec2(0.5,0.74))*vec2(1.1,2.8))*2.6)*0.32);
  float arch = -sin(clamp(p.x,0.0,1.0)*3.14159)*0.09*uDepth;
  float boost = 1.0 + 0.48*uDepth;
  float pxScale = clamp(uRes.y / 720.0, 0.75, 2.8);
  for(int i=0;i<6;i++){
    float fi = float(i);
    float y0 = 0.58 + fi*0.048 + arch;
    float wv = sin(p.x*(3.8+fi*0.36)+uTime*(0.55+fi*0.09)+fi*1.15)*(0.034*boost)
             + cos(p.x*7.4-uTime*(0.35+fi*0.05)+fi*1.8)*(0.011*boost);
    float d = abs(p.y - (y0 + wv));
    float halo = 0.045 / (1.0 + (d*95.0)*(d*95.0));
    float core = 0.58 / (1.0 + (d*340.0*pxScale)*(d*340.0*pxScale));
    col += uGlow*halo + mix(uGlowBright,vec3(1.0),0.42)*core;
  }
  vec2 grid = vec2(p.x*13.0*aspect + uTime*0.35, p.y*13.0);
  vec2 id = floor(grid);
  vec2 gv = fract(grid) - 0.5;
  float rnd = hash21(id);
  if(rnd > 0.75){
    vec2 offs = vec2(fract(rnd*17.3)-0.5, fract(rnd*31.7)-0.5)*0.36;
    float dist = length(gv - offs);
    float tw = 0.50 + 0.50*sin(uTime*2.2 + rnd*25.0);
    float h = smoothstep(0.30, 0.0, dist);
    col += mix(uGlowBright,vec3(1.0),0.72)*(smoothstep(0.075,0.0,dist)*tw + h*h*0.22*tw);
  }
  col += (ign(gl_FragCoord.xy) - 0.5) / 255.0;
  gl_FragColor = vec4(clamp(col,0.0,1.0), 1.0);
}";

// 5 official GameDeck themes matching Android T_BG_DARK / T_BG_SEC / T_GLOW / T_GLOW_B
static THEMES: [[u32; 4]; 5] = [
    [0x020714, 0x0F2D63, 0x38BDF8, 0xBAE6FD],
    [0x030F0B, 0x0E4230, 0x34D399, 0xA7F3D0],
    [0x120407, 0x521220, 0xFB7185, 0xFECDD3],
    [0x0A0B0E, 0x2B2F38, 0xCBD5E1, 0xF8FAFC],
    [0x120A03, 0x4F2B0D, 0xF59E0B, 0xFDE68A],
];

struct WebState {
    tab: i32,          // 0=Home, 1=Drawer
    focus: i32,        // Home 0..5, Drawer 0..7
    theme: i32,        // 0..4
    sidebar: i32,      // 0=Closed, 1=Open
    sidebar_left: i32, // 0=Right, 1=Left
    brightness: i32,   // 10..100
    volume: i32,       // 0..100
    depth: f32,        // 0.0..1.0 animated camera depth
    sidebar_anim: f32, // 0.0..1.0 animated sidebar slide
    drawer_anim: f32,  // 0.0..1.0 animated drawer reveal
    focus_anim: f32,   // 0.0..1.0 animated focus spring
    time_sec: f32,
}

static mut STATE: WebState = WebState {
    tab: 0,
    focus: 1,
    theme: 0,
    sidebar: 0,
    sidebar_left: 0,
    brightness: 80,
    volume: 65,
    depth: 0.0,
    sidebar_anim: 0.0,
    drawer_anim: 0.0,
    focus_anim: 1.0,
    time_sec: 0.0,
};

#[no_mangle]
pub extern "C" fn wasm_frag_ptr() -> *const u8 {
    WEB_FRAG_SRC.as_ptr()
}

#[no_mangle]
pub extern "C" fn wasm_frag_len() -> usize {
    WEB_FRAG_SRC.len()
}

#[no_mangle]
pub unsafe extern "C" fn wasm_tick(dt: f32) {
    let dt_c = dt.clamp(0.0, 0.05);
    STATE.time_sec += dt_c * 0.95;
    let target_depth = if STATE.tab != 0 { 1.0 } else { 0.0 };
    STATE.depth += (target_depth - STATE.depth) * (1.0 - (-dt_c * 8.5).exp());
    let target_sb = if STATE.sidebar != 0 { 1.0 } else { 0.0 };
    STATE.sidebar_anim += (target_sb - STATE.sidebar_anim) * (1.0 - (-dt_c * 14.0).exp());
    let target_dr = if STATE.tab == 1 { 1.0 } else { 0.0 };
    STATE.drawer_anim += (target_dr - STATE.drawer_anim) * (1.0 - (-dt_c * 12.0).exp());
    STATE.focus_anim += (1.0 - STATE.focus_anim) * (1.0 - (-dt_c * 16.0).exp());
}

#[no_mangle]
pub unsafe extern "C" fn wasm_set_tab(t: i32) {
    let nt = if t == 1 { 1 } else { 0 };
    if STATE.tab != nt {
        STATE.tab = nt;
        STATE.sidebar = 0;
        STATE.focus = if nt == 0 { 1 } else { 0 };
        STATE.focus_anim = 0.25;
    }
}

#[no_mangle]
pub unsafe extern "C" fn wasm_set_focus(idx: i32) {
    let max_i = if STATE.tab == 0 { 5 } else { 7 };
    let clamped = idx.clamp(0, max_i);
    if STATE.focus != clamped {
        STATE.focus = clamped;
        STATE.focus_anim = 0.25;
    }
}

#[no_mangle]
pub unsafe extern "C" fn wasm_set_theme(idx: i32) {
    STATE.theme = idx.rem_euclid(5);
}

#[no_mangle]
pub unsafe extern "C" fn wasm_toggle_sidebar() {
    STATE.sidebar = if STATE.sidebar == 0 { 1 } else { 0 };
}

#[no_mangle]
pub unsafe extern "C" fn wasm_toggle_sidebar_side() {
    STATE.sidebar_left = if STATE.sidebar_left == 0 { 1 } else { 0 };
}

#[no_mangle]
pub unsafe extern "C" fn wasm_adj_brightness(delta: i32) {
    STATE.brightness = (STATE.brightness + delta).clamp(20, 100);
}

#[no_mangle]
pub unsafe extern "C" fn wasm_adj_volume(delta: i32) {
    STATE.volume = (STATE.volume + delta).clamp(0, 100);
}

/// Action codes: 1=Left, 2=Right, 3=Up, 4=Down, 5=Confirm, 6=Back, 7=ToggleSidebar
#[no_mangle]
pub unsafe extern "C" fn wasm_input(code: i32) {
    match code {
        1 => {
            if STATE.focus > 0 {
                STATE.focus -= 1;
                STATE.focus_anim = 0.25;
            }
        }
        2 => {
            let max_i = if STATE.tab == 0 { 5 } else { 7 };
            if STATE.focus < max_i {
                STATE.focus += 1;
                STATE.focus_anim = 0.25;
            }
        }
        3 => {
            if STATE.tab == 0 {
                wasm_set_tab(1);
            } else if STATE.focus >= 4 {
                STATE.focus -= 4;
            } else {
                wasm_set_tab(0);
            }
        }
        4 => {
            if STATE.tab == 0 {
                wasm_toggle_sidebar();
            } else if STATE.focus + 4 <= 7 {
                STATE.focus += 4;
            }
        }
        5 => {
            if STATE.tab == 0 && STATE.focus == 5 {
                wasm_set_tab(1);
            } else if STATE.tab == 0 && STATE.focus == 0 {
                wasm_toggle_sidebar();
            }
        }
        6 => {
            if STATE.sidebar != 0 {
                STATE.sidebar = 0;
            } else if STATE.tab != 0 {
                wasm_set_tab(0);
            }
        }
        7 => wasm_toggle_sidebar(),
        _ => {}
    }
}

#[no_mangle] pub unsafe extern "C" fn wasm_get_tab() -> i32 { STATE.tab }
#[no_mangle] pub unsafe extern "C" fn wasm_get_focus() -> i32 { STATE.focus }
#[no_mangle] pub unsafe extern "C" fn wasm_get_theme() -> i32 { STATE.theme }
#[no_mangle] pub unsafe extern "C" fn wasm_get_sidebar() -> i32 { STATE.sidebar }
#[no_mangle] pub unsafe extern "C" fn wasm_get_sidebar_left() -> i32 { STATE.sidebar_left }
#[no_mangle] pub unsafe extern "C" fn wasm_get_brightness() -> i32 { STATE.brightness }
#[no_mangle] pub unsafe extern "C" fn wasm_get_volume() -> i32 { STATE.volume }
#[no_mangle] pub unsafe extern "C" fn wasm_get_time() -> f32 { STATE.time_sec }
#[no_mangle] pub unsafe extern "C" fn wasm_get_depth() -> f32 { STATE.depth }
#[no_mangle] pub unsafe extern "C" fn wasm_get_sidebar_anim() -> f32 { STATE.sidebar_anim }
#[no_mangle] pub unsafe extern "C" fn wasm_get_drawer_anim() -> f32 { STATE.drawer_anim }
#[no_mangle] pub unsafe extern "C" fn wasm_get_focus_anim() -> f32 { STATE.focus_anim }

#[no_mangle]
pub unsafe extern "C" fn wasm_get_theme_color(slot: i32) -> u32 {
    let t = (STATE.theme as usize) % 5;
    let s = (slot as usize) % 4;
    THEMES[t][s]
}
