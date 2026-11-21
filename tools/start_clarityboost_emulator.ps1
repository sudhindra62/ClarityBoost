# ClarityBoost existing emulator startup script
# IMPORTANT:
# - Reuses ONLY the existing ClarityBoost_AndroidStudio AVD.
# - Does NOT create an AVD.
# - Does NOT download an SDK/system image.
# - Does NOT modify emulator configuration.

$ErrorActionPreference = 'Stop'

$projectSdk  = 'C:\ClarityBoost_AIStudio\android_sdk'
$emulator    = Join-Path $projectSdk 'emulator\emulator.exe'
$adb         = Join-Path $projectSdk 'platform-tools\adb.exe'
$avdName     = 'ClarityBoost_AndroidStudio'
$avdPath     = 'D:\ClarityBoost_AVD\ClarityBoost_AndroidStudio.avd'
$configPath  = Join-Path $avdPath 'config.ini'
$serial      = 'emulator-5554'

$env:ANDROID_SDK_ROOT = $projectSdk
$env:ANDROID_HOME = $projectSdk

Write-Host '=== ClarityBoost Existing Emulator ===' -ForegroundColor Cyan

# Verify required resources.
foreach ($path in @(
    $projectSdk,
    $emulator,
    $adb,
    $avdPath,
    $configPath
)) {
    if (!(Test-Path -LiteralPath $path)) {
        throw "Required component not found: $path"
    }
}

Write-Host "SDK: $projectSdk"
Write-Host "AVD: $avdName"
Write-Host "AVD path: $avdPath"
Write-Host "ADB: $adb"
Write-Host "Emulator: $emulator"

# Check whether the existing emulator is already boot-complete.
$running = $false

try {
    $boot = (& $adb -s $serial shell getprop sys.boot_completed 2>$null).Trim()

    if ($boot -eq '1') {
        $running = $true
    }
}
catch {
    $running = $false
}

if ($running) {
    Write-Host "[PASS] $serial is already running and boot-complete." -ForegroundColor Green
}
else {
    Write-Host "[+] Starting existing AVD: $avdName" -ForegroundColor Yellow

    # Existing AVD only. No avdmanager/sdmanager operations.
    Start-Process -FilePath $emulator `
        -ArgumentList @(
            '-avd',
            $avdName,
            '-no-snapshot',
            '-gpu',
            'auto'
        ) `
        -WindowStyle Hidden

    Start-Sleep -Seconds 3
}

Write-Host "`n=== WAITING FOR BOOT ===" -ForegroundColor Cyan

$maxWait = 300
$elapsed = 0
$boot = ''

while ($elapsed -lt $maxWait) {
    try {
        $boot = (& $adb -s $serial shell getprop sys.boot_completed 2>$null).Trim()

        if ($boot -eq '1') {
            break
        }
    }
    catch {
        # Emulator may still be starting.
    }

    Start-Sleep -Seconds 2
    $elapsed += 2

    if (($elapsed % 20) -eq 0) {
        Write-Host "Waiting... ${elapsed}s"
    }
}

if ($boot -ne '1') {
    throw "Timeout waiting for $serial boot completion."
}

Write-Host "[PASS] $serial boot-complete. sys.boot_completed=$boot" -ForegroundColor Green

Write-Host "`n=== ADB DEVICES ===" -ForegroundColor Cyan

$devices = & $adb devices
$devices

$deviceLine = $devices | Where-Object {
    $_ -match '^\s*emulator-5554\s+device\s*$'
}

if (-not $deviceLine) {
    throw "ADB did not report $serial as device."
}

Write-Host "[PASS] ADB reports $serial as device." -ForegroundColor Green

Write-Host "`n=== DEVICE INFORMATION ===" -ForegroundColor Cyan

$apiLevel = (& $adb -s $serial shell getprop ro.build.version.sdk).Trim()
$androidRelease = (& $adb -s $serial shell getprop ro.build.version.release).Trim()
$model = (& $adb -s $serial shell getprop ro.product.model).Trim()

Write-Host "AVD Name: $avdName"
Write-Host "AVD Path: $avdPath"
Write-Host "Android Release: $androidRelease"
Write-Host "API Level: $apiLevel"
Write-Host "Device Model: $model"
Write-Host "Serial: $serial"
Write-Host "Boot Status: $boot"

Write-Host "`n=== EXISTING EMULATOR VERIFICATION COMPLETE ===" -ForegroundColor Green

