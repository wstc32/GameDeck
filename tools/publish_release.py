import hashlib, json, os, shutil, subprocess, sys, urllib.error, urllib.request, zipfile

ROOT = r"C:\Users\zj\.gemini\antigravity\scratch\pure-levelup-launcher"
RUST_TGT = os.path.join(ROOT, "rust-core", "target")
BUILD_DIR = os.path.join(ROOT, "build")
REL_DIR = os.path.join(ROOT, "dist", "release")
KEYSTORE = os.path.join(ROOT, "pure_debug.jks")
BT = r"C:\Users\zj\android-sdk\build-tools\35.0.0"
REPO = "wstc32/GameDeck"

tag = sys.argv[1] if len(sys.argv) > 1 else subprocess.check_output(
    ["git", "describe", "--tags", "--abbrev=0"], cwd=ROOT, text=True
).strip()

os.makedirs(REL_DIR, exist_ok=True)
so_map = {
    "arm64-v8a":   os.path.join(RUST_TGT, "aarch64-linux-android", "release", "libpure_launcher.so"),
    "armeabi-v7a": os.path.join(RUST_TGT, "armv7-linux-androideabi", "release", "libpure_launcher.so"),
    "x86_64":      os.path.join(RUST_TGT, "x86_64-linux-android", "release", "libpure_launcher.so"),
    "x86":         os.path.join(RUST_TGT, "i686-linux-android", "release", "libpure_launcher.so"),
}
variants = [
    ("universal",   list(so_map.keys())),
    ("arm64-v8a",   ["arm64-v8a"]),
    ("armeabi-v7a", ["armeabi-v7a"]),
    ("x86_64",      ["x86_64"]),
    ("x86",         ["x86"]),
]

base_apk = os.path.join(BUILD_DIR, "base.apk")
dex_file = os.path.join(BUILD_DIR, "dex", "classes.dex")
if not (os.path.isfile(base_apk) and os.path.isfile(dex_file)):
    raise SystemExit("Run build.ps1 first to generate build/base.apk and classes.dex")

assets = []
sha_lines = []
for name, abis in variants:
    unsigned = os.path.join(BUILD_DIR, f"unsigned-{name}.apk")
    aligned  = os.path.join(BUILD_DIR, f"aligned-{name}.apk")
    final    = os.path.join(REL_DIR, f"GameDeck-{name}.apk")
    shutil.copyfile(base_apk, unsigned)
    with zipfile.ZipFile(unsigned, "a", compression=zipfile.ZIP_DEFLATED) as zf:
        zf.write(dex_file, "classes.dex")
        for abi in abis:
            zf.write(so_map[abi], f"lib/{abi}/libpure_launcher.so")
    subprocess.run([os.path.join(BT, "zipalign.exe"), "-f", "4", unsigned, aligned], check=True)
    subprocess.run([
        os.path.join(BT, "apksigner.bat"), "sign", "--min-sdk-version", "16",
        "--ks", KEYSTORE, "--ks-pass", "pass:pure1234", "--key-pass", "pass:pure1234",
        "--out", final, aligned
    ], check=True)
    h = hashlib.sha256(open(final, "rb").read()).hexdigest()
    sha_lines.append(f"{h}  GameDeck-{name}.apk")
    assets.append(final)
    print(f"BUILT: GameDeck-{name}.apk ({os.path.getsize(final)/1024:.1f} KB)")

sha_path = os.path.join(REL_DIR, "SHA256SUMS.txt")
with open(sha_path, "w", encoding="utf-8", newline="\n") as f:
    f.write("\n".join(sha_lines) + "\n")
assets.append(sha_path)

# Read saved token from Windows Credential Manager (never stored in repo)
p = subprocess.run(
    ["git", "credential", "fill"],
    input="protocol=https\nhost=github.com\nusername=wstc32\n\n",
    text=True, capture_output=True, check=True,
)
tok = [l.split("=", 1)[1].strip() for l in p.stdout.splitlines() if l.startswith("password=")][0]
hdr = {
    "Authorization": f"Bearer {tok}",
    "Accept": "application/vnd.github+json",
    "X-GitHub-Api-Version": "2022-11-28",
    "User-Agent": "GameDeck-Releaser",
}

def gh_json(method, path, payload=None):
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    h2 = dict(hdr)
    if data is not None:
        h2["Content-Type"] = "application/json"
    req = urllib.request.Request(f"https://api.github.com{path}", data=data, headers=h2, method=method)
    try:
        with urllib.request.urlopen(req, timeout=25) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode("utf-8", "ignore") or "{}")

body_md = f"""## GameDeck {tag} — Universal & Per-ABI Releases (Android 4.1 ~ 15)

**Recommended / 推荐绝大多数用户直接下载：**
- **`GameDeck-universal.apk`**: All 4 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) + pure-Java fallback in one tiny APK (~865 KB).

**Ultra-mini per-architecture builds / 分架构超迷你版 (~300 KB)：**
- `GameDeck-arm64-v8a.apk`: Modern 64-bit phones, tablets & handhelds
- `GameDeck-armeabi-v7a.apk`: 32-bit legacy phones & Android 4.1–9 budget handhelds
- `GameDeck-x86_64.apk`: 64-bit x86 Android / PC emulators
- `GameDeck-x86.apk`: 32-bit Intel legacy tablets

Source code archives (`Source code.zip` / `Source code.tar.gz`) are automatically attached below.
"""

st, rel = gh_json("GET", f"/repos/{REPO}/releases/tags/{tag}")
if st != 200:
    st, rel = gh_json("POST", f"/repos/{REPO}/releases", {
        "tag_name": tag,
        "name": f"GameDeck {tag}",
        "body": body_md,
        "draft": False,
        "prerelease": False,
    })
    if st not in (200, 201):
        raise SystemExit(f"Create release failed: {st} {rel}")

rel_id = rel["id"]
existing = {a["name"]: a["id"] for a in rel.get("assets", [])}
for path in assets:
    fname = os.path.basename(path)
    if fname in existing:
        gh_json("DELETE", f"/repos/{REPO}/releases/assets/{existing[fname]}")
    raw = open(path, "rb").read()
    ctype = "application/vnd.android.package-archive" if fname.endswith(".apk") else "text/plain"
    up_url = f"https://uploads.github.com/repos/{REPO}/releases/{rel_id}/assets?name={fname}"
    req = urllib.request.Request(up_url, data=raw, headers={**hdr, "Content-Type": ctype}, method="POST")
    with urllib.request.urlopen(req, timeout=60) as r:
        print(f"UPLOADED: {fname} (HTTP {r.status})")

print("RELEASE_URL:", rel.get("html_url"))
