# JDK-only checks for both APKs. No Android SDK, device, network or media playback.
[CmdletBinding()]
param([string]$Jdk = $env:JAVA_HOME)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$javac = if ($Jdk) { Join-Path $Jdk 'bin\javac.exe' } else { 'javac.exe' }
$java = if ($Jdk) { Join-Path $Jdk 'bin\java.exe' } else { 'java.exe' }
$sourcePath = (Join-Path $root 'launcher\app\src\main\java') + ';' + (Join-Path $root 'hoax-tv\src')
$testDirs = @((Join-Path $root 'launcher\app\src\test\java'), (Join-Path $root 'hoax-tv\tests'))
$tests = @(Get-ChildItem -LiteralPath $testDirs -File -Recurse -Filter '*.java' | Sort-Object FullName)
if (!$tests.Count) { throw 'No tests found' }

$temp = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$folder = 'nisa-tests-' + [guid]::NewGuid().ToString('N')
$out = (New-Item -Path (Join-Path $temp $folder) -ItemType Directory).FullName
try {
    $sources = @($tests | ForEach-Object { $_.FullName })
    & $javac -encoding UTF-8 -source 7 -target 7 '-Xlint:-options' -sourcepath $sourcePath -d $out @sources
    if ($LASTEXITCODE) { throw 'Could not compile local tests' }
    foreach ($test in $tests) {
        $source = Get-Content -LiteralPath $test.FullName -Encoding UTF8 -Raw
        if ($source -notmatch '(?m)^package\s+([\w.]+);') { throw "Missing package in $test" }
        $class = $Matches[1] + '.' + $test.BaseName
        & $java -ea -Xmx48m -cp $out $class
        if ($LASTEXITCODE) { throw "Test failure in $class" }
    }
    "Passed $($tests.Count) suites"
} finally {
    $full = (Resolve-Path -LiteralPath $out).ProviderPath
    if ($full -eq (Join-Path $temp $folder) -and (Split-Path $full -Leaf) -eq $folder) {
        Remove-Item -LiteralPath $full -Recurse -Force
    }
}
