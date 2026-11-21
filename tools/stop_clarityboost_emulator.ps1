# stop_clarityboost_emulator.ps1
# Safely stop the existing ClarityBoost_AndroidStudio emulator.

$ErrorActionPreference = "Stop"
$adbPath = "C:\\ClarityBoost_AIStudio\\android_sdk\\platform-tools\\adb.exe"
if (!(Test-Path $adbPath)) { exit 1 }

$adbOut = & $adbPath devices
$running = ($adbOut -match "emulator-5554\s+device")
if ($running) {
    Write-Host "Killing emulator-5554..." -ForegroundColor Cyan
    & $adbPath emu kill
    Write-Host "Emulator stopped." -ForegroundColor Green
} else {
    Write-Host "No emulator running." -ForegroundColor Yellow
}
