#![allow(non_snake_case, non_camel_case_types, dead_code)]
//! 零依赖 Rust 原生 OpenGL ES 2.0 GPU 动态壁纸渲染器 (Android 4.1 ~ 12 专用)
//! Android 13+ 由系统原生 Skia-Vulkan RuntimeShader 同 Pass 零拷贝渲染；
//! Android 4.1 ~ 12 由本模块动态 dlopen(libEGL + libGLESv2 + libandroid) 直驱 GPU 片段着色器，
//! 整屏动态星辰光河仅 1 次 GPU DrawCall，彻底解放老旧 ARMv7 芯片 CPU！

use crate::jni_raw::{JNIEnv, JObject};
use core::ffi::{c_char, c_float, c_int, c_uint, c_void};
use std::sync::Mutex;

type EGLDisplay = *mut c_void;
type EGLConfig = *mut c_void;
type EGLSurface = *mut c_void;
type EGLContext = *mut c_void;
type ANativeWindow = *mut c_void;

const RTLD_NOW: c_int = 2;
const EGL_DEFAULT_DISPLAY: *mut c_void = core::ptr::null_mut();
const EGL_NO_DISPLAY: EGLDisplay = core::ptr::null_mut();
const EGL_NO_SURFACE: EGLSurface = core::ptr::null_mut();
const EGL_NO_CONTEXT: EGLContext = core::ptr::null_mut();
const EGL_NONE: c_int = 0x3038;
const EGL_SURFACE_TYPE: c_int = 0x3033;
const EGL_WINDOW_BIT: c_int = 0x0004;
const EGL_RENDERABLE_TYPE: c_int = 0x3040;
const EGL_OPENGL_ES2_BIT: c_int = 0x0004;
const EGL_RED_SIZE: c_int = 0x3024;
const EGL_GREEN_SIZE: c_int = 0x3023;
const EGL_BLUE_SIZE: c_int = 0x3022;
const EGL_CONTEXT_CLIENT_VERSION: c_int = 0x3098;

const GL_VERTEX_SHADER: c_uint = 0x8B31;
const GL_FRAGMENT_SHADER: c_uint = 0x8B30;
const GL_FLOAT: c_uint = 0x1406;
const GL_TRIANGLE_STRIP: c_uint = 0x0005;

extern "C" {
    fn dlopen(filename: *const c_char, flag: c_int) -> *mut c_void;
    fn dlsym(handle: *mut c_void, symbol: *const c_char) -> *mut c_void;
}

struct GlApi {
    anative_from_surface: unsafe extern "C" fn(JNIEnv, JObject) -> ANativeWindow,
    anative_release: unsafe extern "C" fn(ANativeWindow),

    eglGetDisplay: unsafe extern "C" fn(*mut c_void) -> EGLDisplay,
    eglInitialize: unsafe extern "C" fn(EGLDisplay, *mut c_int, *mut c_int) -> c_uint,
    eglChooseConfig: unsafe extern "C" fn(EGLDisplay, *const c_int, *mut EGLConfig, c_int, *mut c_int) -> c_uint,
    eglCreateWindowSurface: unsafe extern "C" fn(EGLDisplay, EGLConfig, ANativeWindow, *const c_int) -> EGLSurface,
    eglCreateContext: unsafe extern "C" fn(EGLDisplay, EGLConfig, EGLContext, *const c_int) -> EGLContext,
    eglMakeCurrent: unsafe extern "C" fn(EGLDisplay, EGLSurface, EGLSurface, EGLContext) -> c_uint,
    eglSwapBuffers: unsafe extern "C" fn(EGLDisplay, EGLSurface) -> c_uint,
    eglDestroySurface: unsafe extern "C" fn(EGLDisplay, EGLSurface) -> c_uint,
    eglDestroyContext: unsafe extern "C" fn(EGLDisplay, EGLContext) -> c_uint,
    eglTerminate: unsafe extern "C" fn(EGLDisplay) -> c_uint,

    glViewport: unsafe extern "C" fn(c_int, c_int, c_int, c_int),
    glCreateShader: unsafe extern "C" fn(c_uint) -> c_uint,
    glShaderSource: unsafe extern "C" fn(c_uint, c_int, *const *const c_char, *const c_int),
    glCompileShader: unsafe extern "C" fn(c_uint),
    glCreateProgram: unsafe extern "C" fn() -> c_uint,
    glAttachShader: unsafe extern "C" fn(c_uint, c_uint),
    glLinkProgram: unsafe extern "C" fn(c_uint),
    glUseProgram: unsafe extern "C" fn(c_uint),
    glGetAttribLocation: unsafe extern "C" fn(c_uint, *const c_char) -> c_int,
    glGetUniformLocation: unsafe extern "C" fn(c_uint, *const c_char) -> c_int,
    glEnableVertexAttribArray: unsafe extern "C" fn(c_uint),
    glVertexAttribPointer: unsafe extern "C" fn(c_uint, c_int, c_uint, u8, c_int, *const c_void),
    glUniform1f: unsafe extern "C" fn(c_int, c_float),
    glUniform2f: unsafe extern "C" fn(c_int, c_float, c_float),
    glUniform3f: unsafe extern "C" fn(c_int, c_float, c_float, c_float),
    glDrawArrays: unsafe extern "C" fn(c_uint, c_int, c_int),
}

unsafe fn load_sym<T>(lib: *mut c_void, name: &[u8]) -> Option<T> {
    let p = dlsym(lib, name.as_ptr() as *const c_char);
    if p.is_null() { None } else { Some(core::mem::transmute_copy(&p)) }
}

unsafe fn load_api() -> Option<GlApi> {
    let lib_and = dlopen(b"libandroid.so\0".as_ptr() as *const c_char, RTLD_NOW);
    let lib_egl = dlopen(b"libEGL.so\0".as_ptr() as *const c_char, RTLD_NOW);
    let lib_gl = dlopen(b"libGLESv2.so\0".as_ptr() as *const c_char, RTLD_NOW);
    if lib_and.is_null() || lib_egl.is_null() || lib_gl.is_null() {
        return None;
    }
    Some(GlApi {
        anative_from_surface: load_sym(lib_and, b"ANativeWindow_fromSurface\0")?,
        anative_release: load_sym(lib_and, b"ANativeWindow_release\0")?,
        eglGetDisplay: load_sym(lib_egl, b"eglGetDisplay\0")?,
        eglInitialize: load_sym(lib_egl, b"eglInitialize\0")?,
        eglChooseConfig: load_sym(lib_egl, b"eglChooseConfig\0")?,
        eglCreateWindowSurface: load_sym(lib_egl, b"eglCreateWindowSurface\0")?,
        eglCreateContext: load_sym(lib_egl, b"eglCreateContext\0")?,
        eglMakeCurrent: load_sym(lib_egl, b"eglMakeCurrent\0")?,
        eglSwapBuffers: load_sym(lib_egl, b"eglSwapBuffers\0")?,
        eglDestroySurface: load_sym(lib_egl, b"eglDestroySurface\0")?,
        eglDestroyContext: load_sym(lib_egl, b"eglDestroyContext\0")?,
        eglTerminate: load_sym(lib_egl, b"eglTerminate\0")?,
        glViewport: load_sym(lib_gl, b"glViewport\0")?,
        glCreateShader: load_sym(lib_gl, b"glCreateShader\0")?,
        glShaderSource: load_sym(lib_gl, b"glShaderSource\0")?,
        glCompileShader: load_sym(lib_gl, b"glCompileShader\0")?,
        glCreateProgram: load_sym(lib_gl, b"glCreateProgram\0")?,
        glAttachShader: load_sym(lib_gl, b"glAttachShader\0")?,
        glLinkProgram: load_sym(lib_gl, b"glLinkProgram\0")?,
        glUseProgram: load_sym(lib_gl, b"glUseProgram\0")?,
        glGetAttribLocation: load_sym(lib_gl, b"glGetAttribLocation\0")?,
        glGetUniformLocation: load_sym(lib_gl, b"glGetUniformLocation\0")?,
        glEnableVertexAttribArray: load_sym(lib_gl, b"glEnableVertexAttribArray\0")?,
        glVertexAttribPointer: load_sym(lib_gl, b"glVertexAttribPointer\0")?,
        glUniform1f: load_sym(lib_gl, b"glUniform1f\0")?,
        glUniform2f: load_sym(lib_gl, b"glUniform2f\0")?,
        glUniform3f: load_sym(lib_gl, b"glUniform3f\0")?,
        glDrawArrays: load_sym(lib_gl, b"glDrawArrays\0")?,
    })
}

const VERT_SRC: &[u8] = b"attribute vec2 aPos; void main(){ gl_Position = vec4(aPos, 0.0, 1.0); }\0";
const FRAG_SRC: &[u8] = b"#ifdef GL_FRAGMENT_PRECISION_HIGH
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
}\0";

struct GlState {
    api: GlApi,
    win: ANativeWindow,
    dpy: EGLDisplay,
    surf: EGLSurface,
    ctx: EGLContext,
    prog: c_uint,
    w: c_int,
    h: c_int,
    u_res: c_int,
    u_time: c_int,
    u_depth: c_int,
    u_bg_dark: c_int,
    u_bg_mid: c_int,
    u_glow: c_int,
    u_glow_b: c_int,
}

unsafe impl Send for GlState {}

static GL_STATE: Mutex<Option<GlState>> = Mutex::new(None);
static QUAD: [c_float; 8] = [-1.0, -1.0, 1.0, -1.0, -1.0, 1.0, 1.0, 1.0];

pub unsafe fn start(env: JNIEnv, surface: JObject, w: c_int, h: c_int) -> bool {
    stop();
    let Some(api) = load_api() else { return false; };
    let win = (api.anative_from_surface)(env, surface);
    if win.is_null() { return false; }

    let dpy = (api.eglGetDisplay)(EGL_DEFAULT_DISPLAY);
    if dpy == EGL_NO_DISPLAY || (api.eglInitialize)(dpy, core::ptr::null_mut(), core::ptr::null_mut()) == 0 {
        (api.anative_release)(win);
        return false;
    }

    let attribs = [
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
        EGL_NONE,
    ];
    let mut cfg: EGLConfig = core::ptr::null_mut();
    let mut num: c_int = 0;
    if (api.eglChooseConfig)(dpy, attribs.as_ptr(), &mut cfg, 1, &mut num) == 0 || num == 0 {
        (api.eglTerminate)(dpy);
        (api.anative_release)(win);
        return false;
    }

    let surf = (api.eglCreateWindowSurface)(dpy, cfg, win, core::ptr::null());
    let ctx_attr = [EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE];
    let ctx = (api.eglCreateContext)(dpy, cfg, EGL_NO_CONTEXT, ctx_attr.as_ptr());
    if surf == EGL_NO_SURFACE || ctx == EGL_NO_CONTEXT || (api.eglMakeCurrent)(dpy, surf, surf, ctx) == 0 {
        if surf != EGL_NO_SURFACE { (api.eglDestroySurface)(dpy, surf); }
        if ctx != EGL_NO_CONTEXT { (api.eglDestroyContext)(dpy, ctx); }
        (api.eglTerminate)(dpy);
        (api.anative_release)(win);
        return false;
    }

    let vs = (api.glCreateShader)(GL_VERTEX_SHADER);
    let vp = VERT_SRC.as_ptr() as *const c_char;
    (api.glShaderSource)(vs, 1, &vp, core::ptr::null());
    (api.glCompileShader)(vs);

    let fs = (api.glCreateShader)(GL_FRAGMENT_SHADER);
    let fp = FRAG_SRC.as_ptr() as *const c_char;
    (api.glShaderSource)(fs, 1, &fp, core::ptr::null());
    (api.glCompileShader)(fs);

    let prog = (api.glCreateProgram)();
    (api.glAttachShader)(prog, vs);
    (api.glAttachShader)(prog, fs);
    (api.glLinkProgram)(prog);
    (api.glUseProgram)(prog);

    let pos_loc = (api.glGetAttribLocation)(prog, b"aPos\0".as_ptr() as *const c_char);
    if pos_loc >= 0 {
        (api.glEnableVertexAttribArray)(pos_loc as c_uint);
        (api.glVertexAttribPointer)(pos_loc as c_uint, 2, GL_FLOAT, 0, 0, QUAD.as_ptr() as *const c_void);
    }

    let st = GlState {
        u_res: (api.glGetUniformLocation)(prog, b"uRes\0".as_ptr() as *const c_char),
        u_time: (api.glGetUniformLocation)(prog, b"uTime\0".as_ptr() as *const c_char),
        u_depth: (api.glGetUniformLocation)(prog, b"uDepth\0".as_ptr() as *const c_char),
        u_bg_dark: (api.glGetUniformLocation)(prog, b"uBgDark\0".as_ptr() as *const c_char),
        u_bg_mid: (api.glGetUniformLocation)(prog, b"uBgMid\0".as_ptr() as *const c_char),
        u_glow: (api.glGetUniformLocation)(prog, b"uGlow\0".as_ptr() as *const c_char),
        u_glow_b: (api.glGetUniformLocation)(prog, b"uGlowBright\0".as_ptr() as *const c_char),
        api, win, dpy, surf, ctx, prog, w, h,
    };
    (st.api.glViewport)(0, 0, w, h);
    if let Ok(mut g) = GL_STATE.lock() { *g = Some(st); }
    true
}

pub unsafe fn resize(w: c_int, h: c_int) {
    if let Ok(mut g) = GL_STATE.lock() {
        if let Some(ref mut st) = *g {
            st.w = w; st.h = h;
            (st.api.glViewport)(0, 0, w, h);
        }
    }
}

pub unsafe fn render(time: f32, depth: f32, bg_dark: i32, bg_mid: i32, glow: i32, glow_b: i32) {
    if let Ok(g) = GL_STATE.lock() {
        if let Some(ref st) = *g {
            let rgb = |c: i32| (
                ((c >> 16) & 0xFF) as f32 / 255.0,
                ((c >> 8) & 0xFF) as f32 / 255.0,
                (c & 0xFF) as f32 / 255.0,
            );
            (st.api.glUseProgram)(st.prog);
            (st.api.glUniform2f)(st.u_res, st.w as f32, st.h as f32);
            (st.api.glUniform1f)(st.u_time, time);
            (st.api.glUniform1f)(st.u_depth, depth);
            let d = rgb(bg_dark); (st.api.glUniform3f)(st.u_bg_dark, d.0, d.1, d.2);
            let m = rgb(bg_mid); (st.api.glUniform3f)(st.u_bg_mid, m.0, m.1, m.2);
            let gl = rgb(glow); (st.api.glUniform3f)(st.u_glow, gl.0, gl.1, gl.2);
            let gb = rgb(glow_b); (st.api.glUniform3f)(st.u_glow_b, gb.0, gb.1, gb.2);
            (st.api.glDrawArrays)(GL_TRIANGLE_STRIP, 0, 4);
            (st.api.eglSwapBuffers)(st.dpy, st.surf);
        }
    }
}

pub unsafe fn stop() {
    if let Ok(mut g) = GL_STATE.lock() {
        if let Some(st) = g.take() {
            (st.api.eglMakeCurrent)(st.dpy, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
            (st.api.eglDestroySurface)(st.dpy, st.surf);
            (st.api.eglDestroyContext)(st.dpy, st.ctx);
            (st.api.eglTerminate)(st.dpy);
            (st.api.anative_release)(st.win);
        }
    }
}
