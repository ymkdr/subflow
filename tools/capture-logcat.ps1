#Requires -Version 5.1
param(
    [string]$OutDir = "D:\字幕生成\.tmp-logs",
    [int]$TimeoutSeconds = 600,
    [int]$AfterAsrSeconds = 20
)

# Auto-capture: run this script once, then generate subtitles on the phone.
# No second Enter is needed; the script stops itself when it sees
# stage=translate, or shortly after stage=asr when translation is skipped.

$ErrorActionPreference = "Stop"
$candidates = @(
    (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"),
    "D:\platform-tools\adb.exe",
    "C:\platform-tools\adb.exe"
)
$adb = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $adb) {
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { $adb = $cmd.Source }
}
if (-not $adb) {
    Write-Host "没找到 adb。请把 platform-tools 解压到 D:\platform-tools，或把 android-sdk\platform-tools 加入 PATH。"
    exit 1
}

$devices = & $adb devices
if (-not ($devices -match "\tdevice")) {
    Write-Host "没有已授权的设备。请检查 USB 调试和手机上的授权弹窗。"
    Write-Host $devices
    exit 1
}

New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$raw = Join-Path $OutDir ("subflow-" + $stamp + "-raw.txt")
$all = Join-Path $OutDir ("subflow-" + $stamp + "-full.txt")
$filtered = Join-Path $OutDir ("subflow-" + $stamp + "-stage.txt")

& $adb logcat -c | Out-Null
Write-Host "日志已清空。现在去手机上生成一条字幕；脚本会自动等待，不用再按任何键。"
Write-Host ("生成完成后会自动停止（最多等 " + $TimeoutSeconds + " 秒）。")

$proc = Start-Process -FilePath $adb -ArgumentList @("logcat", "-v", "threadtime") `
    -RedirectStandardOutput $raw -NoNewWindow -PassThru

$sawAsr = $false
$asrSeenAt = 0
$stopped = $false
for ($i = 0; $i -lt $TimeoutSeconds; $i++) {
    Start-Sleep -Seconds 1
    $text = ""
    try { $text = Get-Content -LiteralPath $raw -Raw -ErrorAction SilentlyContinue } catch { }
    if ($text -match "stage=translate") { $stopped = $true; break }
    if ($text -match "stage=asr") {
        if (-not $sawAsr) { $sawAsr = $true; $asrSeenAt = $i }
        elseif ($i -ge ($asrSeenAt + $AfterAsrSeconds)) { $stopped = $true; break }
    }
}

if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue }
Start-Sleep -Milliseconds 500

$log = @()
try { $log = Get-Content -LiteralPath $raw -ErrorAction SilentlyContinue } catch { }
$log | Out-File -FilePath $all -Encoding utf8
$log | Select-String -Pattern "stage=|GenerationService|AndroidRuntime|com.subflow.app|FATAL" |
    Out-File -FilePath $filtered -Encoding utf8

$stageLines = $log | Select-String -Pattern "stage="
Write-Host ""
Write-Host "已保存："
Write-Host "  完整日志：$all"
Write-Host "  重点日志：$filtered"
if ($stageLines) {
    Write-Host ""
    Write-Host "本次耗时："
    $stageLines | ForEach-Object { Write-Host ("  " + $_.Line) }
} else {
    Write-Host ""
    Write-Host "警告：没有抓到 stage= 行。可能脚本启动前生成已经结束；请先运行脚本，再去手机生成。"
}
Write-Host "把上面三步耗时发我即可；崩溃/闪退发完整日志。"