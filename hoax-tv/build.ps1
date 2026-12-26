param(
    [string]$SDK,
    [string]$JDK = $env:JAVA_HOME,
    [string]$Android18 = $env:ANDROID_18_JAR
)

$ErrorActionPreference = 'Stop'
if (-not $JDK) { $JDK = 'C:\Program Files\Java\jdk-17' }
$bin = Join-Path $JDK 'bin'
$roots = if ($SDK) { @($SDK) } else {
    @($env:ANDROID_SDK, $env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, (Join-Path $PSScriptRoot '..\sdk')) |
        Where-Object { $_ }
}
$bt = $null
foreach ($root in $roots) {
    foreach ($version in @('34.0.0','30.0.3')) {
        $candidate = Join-Path $root "build-tools\$version"
        if (Test-Path -LiteralPath "$candidate\aapt2.exe") {
            $bt = (Resolve-Path -LiteralPath $candidate).Path
            break
        }
    }
    if ($bt) { break }
}
if (-not $bt) { throw 'Android Build Tools 34.0.0 or 30.0.3 required. Pass -SDK <path>.' }
if (-not $Android18) {
    $candidates = @()
    foreach ($root in $roots) { $candidates += Join-Path $root 'platforms\android-18\android.jar' }
    $Android18 = $candidates | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
}
if (-not $Android18) { throw 'Set ANDROID_18_JAR to the Android 4.3 platform android.jar.' }
$android = (Resolve-Path -LiteralPath $Android18).Path
Write-Host "Build tools: $bt"
Write-Host "API 18: $android"

function Invoke-HoaxTVTool($Exe) {
    & $Exe @args
    if ($LASTEXITCODE -ne 0) { throw "Build failed ($LASTEXITCODE) at $Exe" }
}

$oldTemp = $env:TEMP
$oldTmp = $env:TMP
$oldOptions = $env:JAVA_TOOL_OPTIONS
Push-Location $PSScriptRoot
try {
    [xml]$manifest = Get-Content -LiteralPath AndroidManifest.xml -Encoding UTF8 -Raw
    $ns = 'http://schemas.android.com/apk/res/android'
    $version = $manifest.DocumentElement.GetAttribute('versionName', $ns)
    if ($version -notmatch '^[0-9]+\.[0-9]+\.[0-9]+$') { throw 'Expected versionName x.y.z' }
    $uses = $manifest.DocumentElement.SelectSingleNode('uses-sdk')
    if ($uses.GetAttribute('minSdkVersion',$ns) -ne '18' -or $uses.GetAttribute('targetSdkVersion',$ns) -ne '19') {
        throw 'Expected minSdkVersion 18 and targetSdkVersion 19.'
    }
    $apk = "build\Hoax-TV-v$version.apk"
    $work = 'build\' + [guid]::NewGuid().ToString('N')
    New-Item -ItemType Directory -Path "$work\obj","$work\dex","$work\tests","$work\tool","$work\gen" | Out-Null
    $env:TEMP = (Resolve-Path $work).Path
    $env:TMP = $env:TEMP
    $env:JAVA_TOOL_OPTIONS = '-Xmx192m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC'

    Copy-Item -Recurse -LiteralPath res -Destination "$work\res"
    New-Item -ItemType Directory -Path "$work\res\drawable-xxhdpi" -Force | Out-Null
    Invoke-HoaxTVTool "$bin\javac.exe" -encoding UTF-8 -d "$work\tool" tools\Icon.java
    Invoke-HoaxTVTool "$bin\java.exe" "-Djava.awt.headless=true" -cp "$work\tool" Icon "$work\res\drawable-xxhdpi\ic_tv.png"
    Invoke-HoaxTVTool "$bt\aapt2.exe" compile --dir "$work\res" -o "$work\res.zip"
    Invoke-HoaxTVTool "$bt\aapt2.exe" link -I $android --manifest AndroidManifest.xml -o "$work\base.apk" --java "$work\gen" "$work\res.zip"

    $files = @(Get-ChildItem -Path src,"$work\gen" -Recurse -Filter *.java -File | ForEach-Object { $_.FullName })
    Invoke-HoaxTVTool "$bin\javac.exe" -encoding UTF-8 -source 7 -target 7 "-Xlint:-options" -bootclasspath $android -d "$work\obj" @files
    Write-Host 'Android 4.3 resource and Java compilation passed'
    $tests = @(Get-ChildItem -Path tests -Recurse -Filter *.java -File)
    if ($tests.Count) {
        $sources = @($tests | ForEach-Object { $_.FullName })
        $cp = "$work\tests;$work\obj;$android"
        Invoke-HoaxTVTool "$bin\javac.exe" -encoding UTF-8 -cp $cp -d "$work\tests" @sources
        foreach ($test in $tests) {
            if ($test.BaseName -notmatch '(Test|Checks)$') { continue }
            Invoke-HoaxTVTool "$bin\java.exe" -ea -cp $cp "cn.hoax.tv.$($test.BaseName)"
            Write-Host "$($test.BaseName) passed"
        }
    }

    # Only application classes enter the dex file.
    $classes = @(Get-ChildItem -Path "$work\obj" -Recurse -Filter *.class -File | ForEach-Object { $_.FullName })
    Invoke-HoaxTVTool "$bin\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 18 --lib $android --output "$work\dex" @classes
    Invoke-HoaxTVTool "$bin\jar.exe" uf "$work\base.apk" -C "$work\dex" classes.dex
    Invoke-HoaxTVTool "$bt\zipalign.exe" -f 4 "$work\base.apk" "$work\aligned.apk"

    # The update key stays local and survives deletion of the build directory.
    $key = 'signing\tv.keystore'
    $pass = 'signing\tv.pass'
    if (-not (Test-Path -LiteralPath signing)) {
        New-Item -ItemType Directory -Path signing | Out-Null
        $bytes = New-Object byte[] 32
        $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        [IO.File]::WriteAllText((Join-Path $PSScriptRoot $pass), [Convert]::ToBase64String($bytes), [Text.Encoding]::ASCII)
        Invoke-HoaxTVTool "$bin\keytool.exe" -genkeypair -keystore $key -alias hoaxtv '-storepass:file' $pass '-keypass:file' $pass -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Hoax TV'
    }
    if (-not (Test-Path -LiteralPath $key) -or -not (Test-Path -LiteralPath $pass)) {
        throw 'Local TV signing files incomplete. Restore the signing directory to preserve update compatibility.'
    }
    Invoke-HoaxTVTool "$bin\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-key-alias hoaxtv --ks-pass "file:$pass" --v1-signing-enabled true --v4-signing-enabled false --out "$work\signed.apk" "$work\aligned.apk"
    Invoke-HoaxTVTool "$bin\java.exe" -jar "$bt\lib\apksigner.jar" verify --min-sdk-version 18 --verbose "$work\signed.apk"
    Invoke-HoaxTVTool "$bt\zipalign.exe" -c 4 "$work\signed.apk"
    Invoke-HoaxTVTool "$bt\aapt2.exe" dump badging "$work\signed.apk"
    Copy-Item -LiteralPath "$work\signed.apk" -Destination $apk
    Get-Item -LiteralPath $apk | Select-Object FullName, Length
} finally {
    $env:TEMP = $oldTemp
    $env:TMP = $oldTmp
    $env:JAVA_TOOL_OPTIONS = $oldOptions
    Pop-Location
}
