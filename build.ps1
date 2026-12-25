$ErrorActionPreference = 'Stop'

$Root       = Split-Path -Parent $MyInvocation.MyCommand.Path
$RustDir    = Join-Path $Root 'rust-core'
$AndroidDir = Join-Path $Root 'android'
$BuildDir   = Join-Path $Root 'build'
$DistDir    = Join-Path $Root 'dist'

$Sdk        = 'C:\Users\zj\android-sdk'
$BuildTools = "$Sdk\build-tools\35.0.0"
$Platform   = "$Sdk\platforms\android-35\android.jar"
$JavaBin    = 'C:\Users\zj\jdk17\jdk-17.0.12+7\bin'

$Aapt2      = "$BuildTools\aapt2.exe"
$D8         = "$BuildTools\d8.bat"
$Zipalign   = "$BuildTools\zipalign.exe"
$Apksigner  = "$BuildTools\apksigner.bat"
$Javac      = "$JavaBin\javac.exe"
$Keytool    = "$JavaBin\keytool.exe"

Write-Host '[1/6] Building Rust core (Universal 4-ABI: arm64-v8a + armeabi-v7a + x86_64 + x86)...'
Push-Location $RustDir
cargo build --release --target aarch64-linux-android
if ($LASTEXITCODE -ne 0) { throw 'Rust arm64 build failed' }
cargo build --release --target armv7-linux-androideabi
if ($LASTEXITCODE -ne 0) { throw 'Rust armv7 build failed' }
cargo build --release --target x86_64-linux-android
if ($LASTEXITCODE -ne 0) { throw 'Rust x86_64 build failed' }
cargo build --release --target i686-linux-android
if ($LASTEXITCODE -ne 0) { throw 'Rust x86 build failed' }
Pop-Location

$SoArm64 = Join-Path $RustDir 'target\aarch64-linux-android\release\libpure_launcher.so'
$SoArmv7 = Join-Path $RustDir 'target\armv7-linux-androideabi\release\libpure_launcher.so'
$SoX64   = Join-Path $RustDir 'target\x86_64-linux-android\release\libpure_launcher.so'
$SoX86   = Join-Path $RustDir 'target\i686-linux-android\release\libpure_launcher.so'
if (!(Test-Path $SoArm64)) { throw "Missing $SoArm64" }
if (!(Test-Path $SoArmv7)) { throw "Missing $SoArmv7" }
if (!(Test-Path $SoX64))   { throw "Missing $SoX64" }
if (!(Test-Path $SoX86))   { throw "Missing $SoX86" }

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path "$BuildDir\res_compiled", "$BuildDir\gen", "$BuildDir\classes", "$BuildDir\dex", $DistDir | Out-Null

Write-Host '[2/6] Compiling Android resources with aapt2...'
& $Aapt2 compile --dir "$AndroidDir\res" -o "$BuildDir\res_compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }

& $Aapt2 link `
    -o "$BuildDir\base.apk" `
    -I $Platform `
    --manifest "$AndroidDir\AndroidManifest.xml" `
    --java "$BuildDir\gen" `
    -A "$AndroidDir\assets" `
    "$BuildDir\res_compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

Write-Host '[3/6] Compiling Java 8 host bridge (Android 4.1+ compatible)...'
$JavaFiles = @(
    "$BuildDir\gen\com\pure\launcher\R.java",
    "$AndroidDir\src\com\pure\launcher\I18n.java",
    "$AndroidDir\src\com\pure\launcher\RustCore.java",
    "$AndroidDir\src\com\pure\launcher\LauncherView.java",
    "$AndroidDir\src\com\pure\launcher\MainActivity.java"
)
& $Javac --release 8 -encoding UTF-8 -classpath $Platform -d "$BuildDir\classes" @JavaFiles
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

Write-Host '[4/6] Converting classes to Dalvik/ART DEX (min-api 16)...'
$ClassFiles = Get-ChildItem -Path "$BuildDir\classes" -Filter '*.class' -Recurse | Select-Object -ExpandProperty FullName
& $D8 --min-api 16 --lib $Platform --output "$BuildDir\dex" @ClassFiles
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

Write-Host '[5/6] Packaging DEX + Universal 4-ABI Rust libs (arm64-v8a, armeabi-v7a, x86_64, x86)...'
$UnsignedApk = "$BuildDir\unsigned.apk"
Copy-Item "$BuildDir\base.apk" $UnsignedApk -Force

python -c "
import zipfile
apk   = r'$UnsignedApk'
dex   = r'$BuildDir\dex\classes.dex'
so64  = r'$SoArm64'
so32  = r'$SoArmv7'
sox64 = r'$SoX64'
sox86 = r'$SoX86'
with zipfile.ZipFile(apk, 'a', compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write(dex, 'classes.dex')
    # 使用 DEFLATED 压缩以兼顾 Android 4.x 与极限小体积，四架构全量打包 + 纯Java冷门架构兜底
    zf.write(so64,  'lib/arm64-v8a/libpure_launcher.so',   compress_type=zipfile.ZIP_DEFLATED)
    zf.write(so32,  'lib/armeabi-v7a/libpure_launcher.so', compress_type=zipfile.ZIP_DEFLATED)
    zf.write(sox64, 'lib/x86_64/libpure_launcher.so',      compress_type=zipfile.ZIP_DEFLATED)
    zf.write(sox86, 'lib/x86/libpure_launcher.so',         compress_type=zipfile.ZIP_DEFLATED)
"
if ($LASTEXITCODE -ne 0) { throw 'APK packaging failed' }

Write-Host '[6/6] Zipaligning and signing APK (v1 + v2 for Android 4.1 ~ 15)...'
$AlignedApk = "$BuildDir\aligned.apk"
& $Zipalign -f 4 $UnsignedApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

$Keystore = Join-Path $Root 'pure_debug.jks'
if (!(Test-Path $Keystore)) {
    & $Keytool -genkeypair -v -keystore $Keystore -storepass pure1234 -alias purekey -keypass pure1234 -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=PureLauncher,OU=Offline,O=Local,L=Local,S=Local,C=CN'
}

$OutApk = Join-Path $DistDir 'GameDeck.apk'
& $Apksigner sign --min-sdk-version 16 --ks $Keystore --ks-pass pass:pure1234 --key-pass pass:pure1234 --out $OutApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

Write-Host "DONE! Built ultra-light Universal 4-ABI Android 4.1+ APK: $OutApk"
Get-Item $OutApk | Select-Object FullName, @{N='SizeKB';E={[math]::Round($_.Length/1KB,1)}}
