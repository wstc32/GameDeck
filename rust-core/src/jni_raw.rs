#![allow(non_snake_case, dead_code)]
use core::ffi::{c_char, c_void};

pub type JNIEnv = *const *const JNINativeInterface;
pub type JObject = *mut c_void;
pub type JClass = JObject;
pub type JString = JObject;
pub type JIntArray = JObject;
pub type JInt = i32;
pub type JSize = i32;
pub type JBoolean = u8;

// 仅保留我们需要用到的 JNI 函数表槽位 (标准 JNI 1.6 固定偏移，Android 4.1 ~ 15 恒定不变)
#[repr(C)]
pub struct JNINativeInterface {
    pub _pad0: [*const c_void; 167],
    // slot 167: NewStringUTF
    pub NewStringUTF: unsafe extern "C" fn(env: JNIEnv, utf: *const c_char) -> JString,
    pub _pad1: [*const c_void; 1],
    // slot 169: GetStringUTFChars
    pub GetStringUTFChars: unsafe extern "C" fn(env: JNIEnv, s: JString, is_copy: *mut JBoolean) -> *const c_char,
    // slot 170: ReleaseStringUTFChars
    pub ReleaseStringUTFChars: unsafe extern "C" fn(env: JNIEnv, s: JString, chars: *const c_char),
    pub _pad2: [*const c_void; 8],
    // slot 179: NewIntArray
    pub NewIntArray: unsafe extern "C" fn(env: JNIEnv, len: JSize) -> JIntArray,
    pub _pad3: [*const c_void; 31],
    // slot 211: SetIntArrayRegion
    pub SetIntArrayRegion: unsafe extern "C" fn(env: JNIEnv, arr: JIntArray, start: JSize, len: JSize, buf: *const JInt),
}

pub unsafe fn jstr_to_string(env: JNIEnv, s: JString) -> String {
    if env.is_null() || s.is_null() {
        return String::new();
    }
    let fns = &**env;
    let ptr = (fns.GetStringUTFChars)(env, s, core::ptr::null_mut());
    if ptr.is_null() {
        return String::new();
    }
    let mut len = 0usize;
    while *ptr.add(len) != 0 {
        len += 1;
    }
    let bytes = core::slice::from_raw_parts(ptr as *const u8, len);
    let out = String::from_utf8_lossy(bytes).into_owned();
    (fns.ReleaseStringUTFChars)(env, s, ptr);
    out
}

pub unsafe fn str_to_jstr(env: JNIEnv, s: &str) -> JString {
    if env.is_null() {
        return core::ptr::null_mut();
    }
    let mut buf = Vec::with_capacity(s.len() + 1);
    for &b in s.as_bytes() {
        buf.push(if b == 0 { b' ' } else { b });
    }
    buf.push(0);
    let fns = &**env;
    (fns.NewStringUTF)(env, buf.as_ptr() as *const c_char)
}

pub unsafe fn ints_to_jintarray(env: JNIEnv, data: &[i32]) -> JIntArray {
    if env.is_null() {
        return core::ptr::null_mut();
    }
    let fns = &**env;
    let arr = (fns.NewIntArray)(env, data.len() as JSize);
    if !arr.is_null() && !data.is_empty() {
        (fns.SetIntArrayRegion)(env, arr, 0, data.len() as JSize, data.as_ptr());
    }
    arr
}

pub fn _assert_offsets() {
    // 编译期槽位校验：确保与 JNI 规范 100% 对齐
    let _ = core::mem::offset_of!(JNINativeInterface, NewStringUTF);
    let _ = core::mem::offset_of!(JNINativeInterface, GetStringUTFChars);
    let _ = core::mem::offset_of!(JNINativeInterface, ReleaseStringUTFChars);
    let _ = core::mem::offset_of!(JNINativeInterface, NewIntArray);
    let _ = core::mem::offset_of!(JNINativeInterface, SetIntArrayRegion);
}

const _: () = {
    let p = core::mem::size_of::<*const c_void>();
    assert!(core::mem::offset_of!(JNINativeInterface, NewStringUTF) == 167 * p);
    assert!(core::mem::offset_of!(JNINativeInterface, GetStringUTFChars) == 169 * p);
    assert!(core::mem::offset_of!(JNINativeInterface, ReleaseStringUTFChars) == 170 * p);
    assert!(core::mem::offset_of!(JNINativeInterface, NewIntArray) == 179 * p);
    assert!(core::mem::offset_of!(JNINativeInterface, SetIntArrayRegion) == 211 * p);
};
