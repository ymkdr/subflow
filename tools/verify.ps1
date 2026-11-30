param(
    [string]$BuildRoot = "C:\subflow",
    [switch]$SkipAssemble
)

# SF-505: one command that gates a change: JVM tests + lint + (optionally) APK.
# Deliberately does NOT run connected tests: they uninstall the app and wipe
# user data (see docs/13-测试与质量手册.md, 2026-11-30 incident).
$ErrorActionPreference = "Stop"

if (-not (Test-Path $BuildRoot)) {
    Write-Error "Build root not found: $BuildRoot. Create the junctions first (see docs/08)."
}

$tasks = @(":app:testDebugUnitTest", ":app:lintDebug")
if (-not $SkipAssemble) { $tasks += ":app:assembleDebug" }

Write-Host "==> Running: $($tasks -join " ")" -ForegroundColor Cyan
Push-Location $BuildRoot
try {
    & .\gradlew.bat @tasks --console=plain
    $gradleExit = $LASTEXITCODE
} finally {
    Pop-Location
}

if ($gradleExit -ne 0) {
    Write-Host "FAILED: gradle exited $gradleExit" -ForegroundColor Red
    exit $gradleExit
}

$results = Join-Path $BuildRoot "app\build\test-results\testDebugUnitTest\*.xml"
$tests = 0
$failures = 0
Get-ChildItem $results -ErrorAction SilentlyContinue | ForEach-Object {
    [xml]$doc = Get-Content $_.FullName
    $tests += [int]$doc.testsuite.tests
    $failures += [int]$doc.testsuite.failures
}

$apk = Join-Path $BuildRoot "app\build\outputs\apk\debug\app-debug.apk"
Write-Host ""
Write-Host "==== verify summary ====" -ForegroundColor Green
Write-Host ("JVM tests : {0} run, {1} failed" -f $tests, $failures)
if (Test-Path $apk) {
    Write-Host ("APK       : {0} ({1:N1} MB)" -f $apk, ((Get-Item $apk).Length / 1MB))
}
Write-Host "lint      : passed (see app/build/reports/lint-results-debug.html)"
Write-Host "connected : intentionally not run (would uninstall the app)"

if ($failures -gt 0 -or $tests -eq 0) { exit 1 }
exit 0
