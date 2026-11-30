param(
    [string]$BuildRoot = "C:\subflow",
    [string]$EvidenceDir = "",
    [string[]]$Tests = @("long30", "realtime-ml", "realtime-zh"),
    [switch]$SkipBuild,
    [switch]$KeepMedia,
    [switch]$KeepTestApk,
    [int]$SampleSeconds = 5
)

# SF-501: on-device baseline for Phase 5.
#
# Runs the real GenerationService (30-min H.264/AAC video) and the real
# realtime caption path (LiveCaptionEngine + SF-403 live overlay, 10 min,
# paced at 200 ms chunks) through instrumentation. While the test runs, this
# script samples PSS, battery level/current and CPU/SOC/skin temperature over
# adb every few seconds, then writes CSV + JSON into docs/evidence/sf501/.
#
# It never runs connectedDebugAndroidTest (that uninstalls the app).
# It only installs the debug APK with -r, the test APK, and pushes source
# media into the app external files dir. App private data is not touched.

# adb prints to stderr for ordinary "not found" checks; keep going.
$ErrorActionPreference = "Continue"
$invariant = [System.Globalization.CultureInfo]::InvariantCulture

# Paths are derived from the script location so this file stays pure ASCII
# (Windows PowerShell 5.1 reads BOM-less scripts as ANSI; Chinese paths break).
# Allow "-Tests realtime-ml,realtime-zh" (a single string when invoked via -File).
if ($Tests.Count -eq 1 -and $Tests[0] -like '*,*') {
    $Tests = $Tests[0].Split(',') | ForEach-Object { $_.Trim() }
}

$repoRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($EvidenceDir)) {
    $EvidenceDir = Join-Path $repoRoot "docs\evidence\sf501"
}

function Find-Adb {
    $candidates = @(
        (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"),
        "D:\platform-tools\adb.exe",
        "C:\platform-tools\adb.exe"
    )
    foreach ($candidate in $candidates) {
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "adb not found. Install Android platform-tools or add adb to PATH."
}

$adb = Find-Adb
# No-param wrapper: forwards every argument, including -r / -c style switches.
function A { & $adb @args }

function Parse-Battery {
    param([string]$Text)
    $state = @{ Level = $null; TemperatureC = $null; CurrentMa = $null; ChargeUah = $null; Usb = $null; Status = $null }
    foreach ($line in ($Text -split "`n")) {
        if ($line -match '^\s*level:\s*(\d+)') { $state.Level = [int]$matches[1] }
        elseif ($line -match '^\s*temperature:\s*(\d+)') { $state.TemperatureC = [double]$matches[1] / 10.0 }
        elseif ($line -match 'Battery current\s*:\s*(-?\d+)') { $state.CurrentMa = [int]$matches[1] }
        elseif ($line -match '^\s*Charge counter:\s*(\d+)') { $state.ChargeUah = [long]$matches[1] }
        elseif ($line -match '^\s*USB powered:\s*(\w+)') { $state.Usb = $matches[1] }
        elseif ($line -match '^\s*status:\s*(\d+)') { $state.Status = [int]$matches[1] }
    }
    return $state
}

function Parse-Thermal {
    param([string]$Text)
    $temps = @{}
    $inHal = $false
    foreach ($line in ($Text -split "`n")) {
        if ($line -match 'Current temperatures from HAL:') { $inHal = $true; continue }
        if ($inHal -and $line -match 'Current cooling devices') { break }
        if ($inHal -and $line -match 'mValue=(-?[\d.]+), mType=\d+, mName=(\w+)') {
            $temps[$matches[2]] = [double]::Parse($matches[1], $invariant)
        }
    }
    $status = $null
    if ($Text -match 'Thermal Status:\s*(\d+)') { $status = [int]$matches[1] }
    return @{ Temps = $temps; Status = $status }
}

function Parse-Pss {
    param([string]$Text)
    foreach ($line in ($Text -split "`n")) {
        if ($line -match '^\s*TOTAL\s+(\d+)') { return [long]$matches[1] }
    }
    return $null
}

function Get-Snapshot {
    $batteryText = (A shell dumpsys battery) -join "`n"
    $thermalText = (A shell dumpsys thermalservice) -join "`n"
    $memText = (A shell dumpsys meminfo com.subflow.app) -join "`n"
    $battery = Parse-Battery $batteryText
    $thermal = Parse-Thermal $thermalText
    $temps = $thermal.Temps
    return [pscustomobject]@{
        BatteryLevel = $battery.Level
        BatteryTempC = $battery.TemperatureC
        BatteryCurrentMa = $battery.CurrentMa
        ChargeUah = $battery.ChargeUah
        Usb = $battery.Usb
        CpuTempC = $temps['CPU']
        SocTempC = $temps['SOC']
        GpuTempC = $temps['GPU']
        SkinTempC = $temps['SKIN']
        PaTempC = $temps['POWER_AMPLIFIER']
        ThermalStatus = $thermal.Status
        PssKb = (Parse-Pss $memText)
    }
}

function Read-Gfxinfo {
    $text = (A shell dumpsys gfxinfo com.subflow.app) -join "`n"
    $stats = [ordered]@{}
    foreach ($key in @('Total frames rendered', 'Janky frames', 'Number Missed Vsync', 'Number Slow UI thread', 'Number Slow issue draw commands')) {
        if ($text -match ($key + ':\s*(\d+)')) { $stats[$key] = [int]$matches[1] }
    }
    foreach ($pct in @('50th percentile', '90th percentile', '95th percentile', '99th percentile')) {
        if ($text -match ([regex]::Escape($pct) + ':\s*(\d+)ms')) { $stats[$pct] = [int]$matches[1] }
    }
    return $stats
}

$apk = Join-Path $BuildRoot "app\build\outputs\apk\debug\app-debug.apk"
$testApk = Join-Path $BuildRoot "app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk"
$deviceDir = "/sdcard/Android/data/com.subflow.app/files"
$rawDir = Join-Path $EvidenceDir "raw"
New-Item -ItemType Directory -Force $rawDir | Out-Null

$devices = (A devices) -join "`n"
if ($devices -notmatch "\tdevice") { throw "No authorized device. Check USB debugging." }

if (-not $SkipBuild) {
    Write-Host "==> Building debug + androidTest APKs" -ForegroundColor Cyan
    Push-Location $BuildRoot
    try {
        & .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
        if ($LASTEXITCODE -ne 0) { throw "gradle failed: $LASTEXITCODE" }
    } finally { Pop-Location }
}
if (-not (Test-Path $apk)) { throw "APK missing: $apk" }
if (-not (Test-Path $testApk)) { throw "Test APK missing: $testApk" }

# Bigger runtime log buffer: a 30-min run otherwise rotates stage= lines away.
A logcat -G 16M | Out-Null

Write-Host "==> Installing app (-r keeps data) and test APK" -ForegroundColor Cyan
A install -r $apk | Out-Host
if ($LASTEXITCODE -ne 0) { throw "app install failed" }
A install -r -t $testApk | Out-Host
if ($LASTEXITCODE -ne 0) { throw "test APK install failed" }

A shell mkdir -p $deviceDir | Out-Null
$mediaDir = Join-Path $repoRoot ".tmp-sf501"
foreach ($media in @(@{ Name = 'long30.mp4'; Path = (Join-Path $mediaDir 'long30.mp4') }, @{ Name = 'long10.wav'; Path = (Join-Path $mediaDir 'long10.wav') })) {
    $local = Get-Item $media.Path
    $remoteSize = (A shell ("if [ -f '" + $deviceDir + "/" + $media.Name + "' ]; then stat -c %s '" + $deviceDir + "/" + $media.Name + "'; fi")) -join ""
    if ($remoteSize.Trim() -eq [string]$local.Length) {
        Write-Host ("    " + $media.Name + " already on device")
    } else {
        Write-Host ("    pushing " + $media.Name + " (" + [math]::Round($local.Length / 1MB, 1) + " MB)")
        A push $media.Path ("$deviceDir/" + $media.Name) | Out-Host
    }
}

$configs = @{
    'long30'      = @{ Method = 'long30VideoBaseline'; Json = 'sf501-long30.json'; MaxSeconds = 900; Gfx = $false }
    'realtime-ml' = @{ Method = 'realtime10Multilingual'; Json = 'sf501-realtime10-multilingual.json'; MaxSeconds = 780; Gfx = $true }
    'realtime-zh' = @{ Method = 'realtime10Chinese'; Json = 'sf501-realtime10-zh.json'; MaxSeconds = 780; Gfx = $true }
}

$summary = [ordered]@{
    generatedAt = (Get-Date).ToString('o')
    device = (A shell getprop ro.product.model) -join ''
    android = (A shell getprop ro.build.version.release) -join ''
    sdk = (A shell getprop ro.build.version.sdk) -join ''
    apkBytes = (Get-Item $apk).Length
    appVersion = ((A shell dumpsys package com.subflow.app) -join "`n")
    tests = @()
}
$summary.appVersion = ($summary.appVersion -split "`n" | Select-String 'versionName=' | Select-Object -First 1).ToString().Trim()

foreach ($name in $Tests) {
    if (-not $configs.ContainsKey($name)) { throw "Unknown test: $name" }
    $cfg = $configs[$name]
    Write-Host ""
    Write-Host "==> $name ($($cfg.Method))" -ForegroundColor Cyan
    A shell am force-stop com.subflow.app | Out-Null
    Start-Sleep -Seconds 3
    A logcat -c | Out-Null

    $samples = New-Object System.Collections.Generic.List[object]
    $gfxLast = $null
    $sampleIndex = 0
    $startedAt = Get-Date
    $instrumentOut = Join-Path $rawDir ($name + '-instrument.txt')
    $instrumentErr = Join-Path $rawDir ($name + '-instrument.err.txt')
    $arguments = @('shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
        ('com.subflow.app.Sf501BaselineTest#' + $cfg.Method),
        'com.subflow.app.test/androidx.test.runner.AndroidJUnitRunner')
    $process = Start-Process -FilePath $adb -ArgumentList $arguments -RedirectStandardOutput $instrumentOut -RedirectStandardError $instrumentErr -PassThru -WindowStyle Hidden

    while (-not $process.HasExited) {
        $elapsed = ((Get-Date) - $startedAt).TotalSeconds
        if ($elapsed -gt $cfg.MaxSeconds) {
            Write-Warning "timeout after $($cfg.MaxSeconds)s; stopping instrumentation"
            try { $process.Kill() } catch { }
            break
        }
        try {
            $snap = Get-Snapshot
            $samples.Add([pscustomobject]@{
                t_sec = [math]::Round($elapsed, 1)
                pss_kb = $snap.PssKb
                battery_level = $snap.BatteryLevel
                battery_temp_c = $snap.BatteryTempC
                battery_current_ma = $snap.BatteryCurrentMa
                charge_uah = $snap.ChargeUah
                cpu_temp_c = $snap.CpuTempC
                soc_temp_c = $snap.SocTempC
                gpu_temp_c = $snap.GpuTempC
                skin_temp_c = $snap.SkinTempC
                pa_temp_c = $snap.PaTempC
                thermal_status = $snap.ThermalStatus
            })
            Write-Host ("    t=" + [math]::Round($elapsed) + "s pss=" + $snap.PssKb + "KB cpu=" + $snap.CpuTempC + "C batt=" + $snap.BatteryLevel + "%")
        } catch {
            Write-Warning ("sample failed: " + $_.Exception.Message)
        }
        $sampleIndex++
        if ($cfg.Gfx -and ($sampleIndex % 3 -eq 0)) {
            # gfxinfo only while the app process is alive; profile dies with it.
            try {
                $candidate = Read-Gfxinfo
                if ($candidate.Count -gt 0) { $gfxLast = $candidate }
            } catch { }
        }
        Start-Sleep -Seconds $SampleSeconds
    }
    $process.WaitForExit()
    $elapsedTotal = ((Get-Date) - $startedAt).TotalSeconds

    $csv = Join-Path $rawDir ($name + '-samples.csv')
    $samples | Export-Csv -NoTypeInformation -Encoding UTF8 -Path $csv

    $jsonLocal = Join-Path $rawDir $cfg.Json
    A pull ($deviceDir + '/' + $cfg.Json) $jsonLocal | Out-Null
    $result = $null
    if (Test-Path $jsonLocal) { $result = Get-Content $jsonLocal -Raw | ConvertFrom-Json }

    if ($cfg.Gfx -and $null -ne $gfxLast) {
        ($gfxLast.GetEnumerator() | ForEach-Object { $_.Key + ': ' + $_.Value }) -join "`n" |
            Out-File (Join-Path $rawDir ($name + '-gfxinfo.txt')) -Encoding utf8
    }

    $log = (A logcat -d -v threadtime) -join "`n"
    ($log -split "`n" | Select-String -Pattern 'Sf501|stage=|GenerationService|LongBench|AndroidRuntime|FATAL|live captions') |
        Out-File (Join-Path $rawDir ($name + '-logcat.txt')) -Encoding utf8

    $instrumentText = Get-Content $instrumentOut -Raw -ErrorAction SilentlyContinue
    $passed = $instrumentText -match 'OK \(1 test\)'
    $tempValues = $samples | Where-Object { $null -ne $_.cpu_temp_c }
    $batteryValues = $samples | Where-Object { $null -ne $_.battery_level }
    $currentValues = $samples | Where-Object { $null -ne $_.battery_current_ma }
    $pssValues = $samples | Where-Object { $null -ne $_.pss_kb }

    $entry = [ordered]@{
        name = $name
        method = $cfg.Method
        passed = $passed
        wallSeconds = [math]::Round($elapsedTotal, 1)
        samples = $samples.Count
        pssPeakKbExternal = if ($pssValues) { ($pssValues | Measure-Object pss_kb -Maximum).Maximum } else { $null }
        cpuTempStartC = ($tempValues | Select-Object -First 1).cpu_temp_c
        cpuTempMaxC = if ($tempValues) { ($tempValues | Measure-Object cpu_temp_c -Maximum).Maximum } else { $null }
        cpuTempEndC = ($tempValues | Select-Object -Last 1).cpu_temp_c
        socTempMaxC = if ($tempValues) { ($tempValues | Measure-Object soc_temp_c -Maximum).Maximum } else { $null }
        skinTempMaxC = if ($tempValues) { ($tempValues | Measure-Object skin_temp_c -Maximum).Maximum } else { $null }
        batteryTempMaxC = if ($tempValues) { ($tempValues | Measure-Object battery_temp_c -Maximum).Maximum } else { $null }
        batteryLevelStart = ($batteryValues | Select-Object -First 1).battery_level
        batteryLevelEnd = ($batteryValues | Select-Object -Last 1).battery_level
        batteryCurrentAvgMa = if ($currentValues) { [math]::Round(($currentValues | Measure-Object battery_current_ma -Average).Average, 1) } else { $null }
        chargeDeltaUah = if ($samples.Count -gt 1) { $samples[0].charge_uah - $samples[$samples.Count - 1].charge_uah } else { $null }
        chargeAvgMa = if ($samples.Count -gt 1 -and $elapsedTotal -gt 0) { [math]::Round((($samples[0].charge_uah - $samples[$samples.Count - 1].charge_uah) / 1000.0) / ($elapsedTotal / 3600.0), 1) } else { $null }
        result = if ($null -ne $result) { [pscustomobject]@{
            elapsedMs = $result.elapsedMs
            cpuMs = $result.cpuMs
            cues = $result.cues
            language = $result.language
            model = $result.model
            videoBytes = $result.videoBytes
            audioMs = $result.audioMs
            initMs = $result.initMs
            chunksSubmitted = $result.chunksSubmitted
            chunksDropped = $result.chunksDropped
            decodeAvgMs = $result.decodeAvgMs
            decodeMaxMs = $result.decodeMaxMs
            updates = $result.updates
            finals = $result.finals
            firstTextMs = $result.firstTextMs
            maxLatencyMs = $result.maxLatencyMs
            avgLatencyMs = $result.avgLatencyMs
        } } else { $null }
    }
    if ($cfg.Gfx -and (Test-Path (Join-Path $rawDir ($name + '-gfxinfo.txt')))) {
        $entry.gfxinfo = (Get-Content (Join-Path $rawDir ($name + '-gfxinfo.txt')) -Raw)
    }
    $summary.tests += [pscustomobject]$entry
    Write-Host ("    passed=" + $passed + " wall=" + [math]::Round($elapsedTotal, 1) + "s")
}

# Depth 6 is enough; embedding the raw PSS sample arrays here made
# ConvertTo-Json churn for minutes and it never finished (2026-11-30).
$summary | ConvertTo-Json -Depth 6 | Out-File (Join-Path $EvidenceDir 'summary.json') -Encoding utf8

if (-not $KeepMedia) {
    Write-Host "==> Removing pushed test media from device" -ForegroundColor Cyan
    A shell rm -f ($deviceDir + '/long30.mp4') | Out-Null
    A shell rm -f ($deviceDir + '/long10.wav') | Out-Null
}
if (-not $KeepTestApk) {
    Write-Host "==> Uninstalling test APK only (app data untouched)" -ForegroundColor Cyan
    A uninstall com.subflow.app.test | Out-Null
}

Write-Host ""
Write-Host "==== SF-501 baseline summary ====" -ForegroundColor Green
foreach ($t in $summary.tests) {
    Write-Host ("  {0}: passed={1} wall={2}s pssPeak={3}KB cpuTempMax={4}C battery {5}%->{6}%" -f $t.name, $t.passed, $t.wallSeconds, $t.pssPeakKbExternal, $t.cpuTempMaxC, $t.batteryLevelStart, $t.batteryLevelEnd)
}
Write-Host ("Evidence: " + $EvidenceDir)
exit 0