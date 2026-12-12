$ErrorActionPreference = 'Stop'
$sdk = Join-Path $env:LOCALAPPDATA 'Programs\AndroidSdk'
$tools = Join-Path $sdk 'build-tools\36.0.0'
$androidJar = Join-Path $sdk 'platforms\android-36\android.jar'
$out = Join-Path $PSScriptRoot 'out'
$assets = Join-Path $out 'assets'
$classes = Join-Path $out 'classes'
New-Item -ItemType Directory -Force -Path $assets,$classes | Out-Null
$html = Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot '..\web-review\index.html')
$needle = "let a=document.createElement('a');a.download='still-artwork.png';a.href=canvas.toDataURL('image/png');a.click()"
if (-not $html.Contains($needle)) { throw 'Download hook could not be located' }
$html = $html.Replace($needle, "if(window.StillAndroid){window.StillAndroid.save(canvas.toDataURL('image/png'))}else{let a=document.createElement('a');a.download='still-artwork.png';a.href=canvas.toDataURL('image/png');a.click()}")
[System.IO.File]::WriteAllText((Join-Path $assets 'index.html'), $html, [System.Text.UTF8Encoding]::new($false))
& "$tools\aapt.exe" package -f -M "$PSScriptRoot\AndroidManifest.xml" -I $androidJar -A $assets -F "$out\unsigned.apk"
if ($LASTEXITCODE -ne 0) { throw 'aapt failed' }
& javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $androidJar -d $classes "$PSScriptRoot\src\com\still\drawing\rebuild\MainActivity.java"
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }
$classFiles = @(Get-ChildItem -LiteralPath $classes -Recurse -Filter '*.class' | ForEach-Object FullName)
& "$tools\d8.bat" --min-api 29 --output $out $classFiles
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }
Push-Location $out
try { & jar uf unsigned.apk classes.dex; if ($LASTEXITCODE -ne 0) { throw 'dex packaging failed' } } finally { Pop-Location }
& "$tools\zipalign.exe" -f 4 "$out\unsigned.apk" "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }
$keyDir = Join-Path $env:LOCALAPPDATA 'StillDrawingTest'
$key = Join-Path $keyDir 'test-signing.jks'
New-Item -ItemType Directory -Force -Path $keyDir | Out-Null
if (-not (Test-Path -LiteralPath $key)) {
  & keytool -genkeypair -keystore $key -storepass android -keypass android -alias still-test -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Still Drawing Test'
  if ($LASTEXITCODE -ne 0) { throw 'test key creation failed' }
}
& "$tools\apksigner.bat" sign --ks $key --ks-key-alias still-test --ks-pass pass:android --key-pass pass:android --out "$out\Still-Drawing-Test.apk" "$out\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed' }
& "$tools\apksigner.bat" verify --verbose "$out\Still-Drawing-Test.apk"
if ($LASTEXITCODE -ne 0) { throw 'APK verification failed' }
