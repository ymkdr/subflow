param(
    [string]$OutDir = "D:\字幕生成\.tmp-logs",
    [int]$WaitSeconds = 0
)

# Capture SubFlow logs for one reproduction. No Android SDK knowledge needed:
#   powershell -ExecutionPolicy Bypass -File D:\字幕生成\tools\capture-logcat.ps1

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
Read-Host "准备好后按 Enter 开始抓取（会清空旧日志，然后请在手机上生成一条视频）"
& $adb logcat -c | Out-Null
Write-Host "日志已清空。现在在手机上复现问题（生成一条视频即可）。"
if ($WaitSeconds -gt 0) {
    Write-Host ("等待 " + $WaitSeconds + " 秒…")
    Start-Sleep -Seconds $WaitSeconds
} else {
    Read-Host "生成完成后再按 Enter（不要提前按，提前按只会抓到一半日志）"
}

$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$all = Join-Path $OutDir ("subflow-" + $stamp + "-full.txt")
$filtered = Join-Path $OutDir ("subflow-" + $stamp + "-stage.txt")
$log = & $adb logcat -d -v threadtime
$log | Out-File -FilePath $all -Encoding utf8
$log | Select-String -Pattern "stage=|GenerationService|AndroidRuntime|com.subflow.app|FATAL" |
    Out-File -FilePath $filtered -Encoding utf8

$stageCount = ($log | Select-String -Pattern "stage=").Count
if ($stageCount -lt 2) {
    Write-Host ("警告：只抓到 " + $stageCount + " 行 stage=，可能生成还没结束就按了 Enter；请重新跑一次。")
}

Write-Host ""
Write-Host "已保存："
Write-Host "  完整日志：$all"
Write-Host "  重点日志：$filtered"
Write-Host "把重点日志发我即可；崩溃类问题发完整日志。"