param(
    [switch]$Test,
    [string]$AsciiRoot = "C:\subflow"
)

$source = Split-Path -Parent $MyInvocation.MyCommand.Path
$work = $source

# AGP 9.5's unit-test worker cannot load classes from a non-ASCII project path.
if ($source -match '[^\x00-\x7F]') {
    if (-not (Test-Path $AsciiRoot)) {
        New-Item -ItemType Junction -Path $AsciiRoot -Target $source | Out-Null
    }
    $work = $AsciiRoot
}

Push-Location $work
try {
    & .\gradlew.bat :app:assembleDebug --console=plain
    if ($Test) {
        & .\gradlew.bat :app:testDebugUnitTest --console=plain
    }
} finally {
    Pop-Location
}
