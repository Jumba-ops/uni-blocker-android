# Tests the rules and builds build\uni-blocker.apk (the app file for the phone).
$ErrorActionPreference = 'Stop'
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$tools = "$sdk\build-tools\36.0.0"
$android = "$sdk\platforms\android-35\android.jar"
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$bin = "$env:JAVA_HOME\bin"
$key = "$env:USERPROFILE\.android\debug.keystore"
Set-Location $PSScriptRoot
function Test-Step($name) { if ($LASTEXITCODE -ne 0) { throw "$name failed" } }

if (Test-Path build) { Remove-Item build -Recurse -Force }
New-Item -ItemType Directory build\classes, build\test, build\dex, build\gen | Out-Null

& "$bin\javac.exe" --release 11 -encoding UTF-8 -Xlint:-options -d build\test src\com\wordblocker\app\Rules.java test\RulesTest.java; Test-Step 'Test build'
& "$bin\java.exe" -cp build\test com.wordblocker.app.RulesTest; Test-Step 'Rule tests'

& "$tools\aapt2.exe" compile --dir res -o build\res.zip; Test-Step 'Resources'
& "$tools\aapt2.exe" link -o build\raw.apk -I $android --manifest AndroidManifest.xml --min-sdk-version 29 --target-sdk-version 34 --version-code 5 --version-name 0.5 --java build\gen build\res.zip; Test-Step 'Packing'
$src = (Get-ChildItem src, build\gen -Recurse -Filter *.java).FullName
& "$bin\javac.exe" --release 11 -encoding UTF-8 -Xlint:-options -classpath $android -d build\classes $src; Test-Step 'App build'
& "$bin\jar.exe" cf build\classes.jar -C build\classes .; Test-Step 'Class file'
& "$tools\d8.bat" --release --lib $android --min-api 29 --output build\dex build\classes.jar; Test-Step 'Android code'
& "$bin\jar.exe" uf0 build\raw.apk -C build\dex classes.dex; Test-Step 'Adding code'
& "$tools\zipalign.exe" -f 4 build\raw.apk build\aligned.apk; Test-Step 'Aligning'
if (-not (Test-Path $key)) {
    & "$bin\keytool.exe" -genkeypair -keystore $key -storepass android -keypass android -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA -validity 10000; Test-Step 'Test key'
}
& "$tools\apksigner.bat" sign --ks $key --ks-pass pass:android --out build\uni-blocker.apk build\aligned.apk; Test-Step 'Signing'
"Built: $PSScriptRoot\build\uni-blocker.apk"
