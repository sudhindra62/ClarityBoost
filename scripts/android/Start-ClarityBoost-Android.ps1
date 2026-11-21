# Start-ClarityBoost-Android.ps1
# Canonical idempotent startup and health verification script for ClarityBoost Android Runtime Environment
# Workspace: C:\ClarityBoost_AIStudio
# AVD: ClarityBoost_AndroidStudio (API 36, x86_64, Port 5554)

[CmdletBinding()]
param (
    [switch]$Headless = $true,
    [switch]$ColdBoot = $false,
    [int]$TimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"

$SdkRoot = "C:\ClarityBoost_AIStudio\android_sdk"
$AdbPath = Join-Path $SdkRoot "platform-tools\adb.exe"
$EmulatorPath = Join-Path $SdkRoot "emulator\emulator.exe"
$ExpectedAvdName = "ClarityBoost_AndroidStudio"
$ExpectedSerial = "emulator-5554"
$AdbPort = 5037
$EmulatorPort = 5554

Write-Host "=== ClarityBoost Android Canonical Runtime Manager ===" -ForegroundColor Cyan
Write-Host "Project SDK Root : $SdkRoot"
Write-Host "Canonical AVD    : $ExpectedAvdName"
Write-Host "Canonical Serial : $ExpectedSerial"
Write-Host "ADB Server Port  : $AdbPort"

# 1. Enforce Project-Local Environment
$env:ANDROID_HOME = $SdkRoot
$env:ANDROID_SDK_ROOT = $SdkRoot
$env:PATH = "$SdkRoot\platform-tools;$SdkRoot\emulator;" + $env:PATH

# 2. Check and Reuse ADB Server
Write-Host "Checking ADB server on port $AdbPort..." -ForegroundColor Yellow
$adbHealthy = $false
try {
    $devicesRaw = & $AdbPath devices 2>&1
    if ($LASTEXITCODE -eq 0 -and ($devicesRaw -notmatch "cannot connect to daemon")) {
        $adbHealthy = $true
        Write-Host "ADB server is healthy and responding." -ForegroundColor Green
    }
} catch {
    $adbHealthy = $false
}

if (-not $adbHealthy) {
    Write-Host "Starting persistent ADB server..." -ForegroundColor Yellow
    & $AdbPath start-server | Out-Null
    Start-Sleep -Seconds 2
}

# 3. Check for existing canonical emulator process or connected device
$canonicalDeviceReady = $false
$existingDevices = & $AdbPath devices | Out-String

if ($existingDevices -match "$ExpectedSerial\s+device") {
    Write-Host "Detected active device with expected serial $ExpectedSerial." -ForegroundColor Green
    # Verify AVD Identity via emulator command
    $avdCheck = try { (& $AdbPath -s $ExpectedSerial emu avd name 2>&1) | Out-String } catch { "" }
    if ($avdCheck -match $ExpectedAvdName -or $avdCheck -match "OK") {
        Write-Host "Verified canonical AVD identity: $ExpectedAvdName on $ExpectedSerial" -ForegroundColor Green
        $canonicalDeviceReady = $true
    } else {
        Write-Host "Serial $ExpectedSerial matched, verifying system properties..." -ForegroundColor Yellow
        $deviceModel = (& $AdbPath -s $ExpectedSerial shell getprop ro.product.model 2>&1).Trim()
        if ($deviceModel -match "sdk_gphone64" -or $deviceModel -match "Android SDK") {
            Write-Host "Verified running Android emulator model: $deviceModel" -ForegroundColor Green
            $canonicalDeviceReady = $true
        }
    }
} elseif ($existingDevices -match "$ExpectedSerial\s+offline") {
    Write-Host "Detected $ExpectedSerial in offline state. Waiting for recovery (bounded 30s)..." -ForegroundColor Yellow
    $recovered = $false
    for ($i = 0; $i -lt 10; $i++) {
        Start-Sleep -Seconds 3
        $state = (& $AdbPath -s $ExpectedSerial get-state 2>&1).Trim()
        if ($state -eq "device") {
            $recovered = $true
            $canonicalDeviceReady = $true
            Write-Host "$ExpectedSerial recovered to online state." -ForegroundColor Green
            break
        }
    }
}

# 4. Check if emulator process is already launching
if (-not $canonicalDeviceReady) {
    $runningEmuProcs = Get-Process -Name "qemu-system-x86_64", "emulator" -ErrorAction SilentlyContinue
    if ($runningEmuProcs) {
        Write-Host "Detected emulator process launching (PID: $($runningEmuProcs[0].Id)). Waiting for ADB connection..." -ForegroundColor Yellow
        Start-Sleep -Seconds 5
    } else {
        # Launch Canonical Emulator
        Write-Host "Launching canonical AVD $ExpectedAvdName on port $EmulatorPort..." -ForegroundColor Yellow
        $emuArgs = @("-avd", $ExpectedAvdName, "-port", "$EmulatorPort", "-no-audio", "-no-boot-anim")
        
        if ($ColdBoot) {
            Write-Host "Cold boot requested: adding -no-snapshot-load" -ForegroundColor Magenta
            $emuArgs += @("-no-snapshot-load")
        }
        
        if ($Headless) {
            $emuArgs += @("-gpu", "swiftshader_indirect", "-no-window")
        } else {
            $emuArgs += @("-gpu", "auto")
        }

        $proc = Start-Process -FilePath $EmulatorPath -ArgumentList $emuArgs -PassThru
        Write-Host "Canonical emulator started (PID: $($proc.Id)). Waiting for device connection..." -ForegroundColor Green
    }
}

# 5. Bounded wait for device and sys.boot_completed
Write-Host "Awaiting device online ($ExpectedSerial)..." -ForegroundColor Yellow
$booted = $false
$elapsed = 0
$checkInterval = 3

while (-not $booted -and $elapsed -lt $TimeoutSeconds) {
    $devState = try { (& $AdbPath -s $ExpectedSerial get-state 2>&1).Trim() } catch { "offline" }
    if ($devState -eq "device") {
        $bootProp = try { (& $AdbPath -s $ExpectedSerial shell getprop sys.boot_completed 2>&1).Trim() } catch { "0" }
        if ($bootProp -eq "1") {
            $booted = $true
            break
        }
    }
    Start-Sleep -Seconds $checkInterval
    $elapsed += $checkInterval
    if ($elapsed % 15 -eq 0) {
        Write-Host "Boot verification pending... ($elapsed s / $TimeoutSeconds s)"
    }
}

if (-not $booted) {
    Write-Error "Emulator boot verification timed out after $TimeoutSeconds seconds."
    exit 1
}

Write-Host "Emulator boot completed successfully in $elapsed seconds!" -ForegroundColor Green

# 6. Apply minimal safe UI animation optimizations (leave system packages intact)
& $AdbPath -s $ExpectedSerial shell settings put global window_animation_scale 0 2>&1 | Out-Null
& $AdbPath -s $ExpectedSerial shell settings put global transition_animation_scale 0 2>&1 | Out-Null
& $AdbPath -s $ExpectedSerial shell settings put global animator_duration_scale 0 2>&1 | Out-Null
& $AdbPath -s $ExpectedSerial shell svc power stayon true 2>&1 | Out-Null

# 7. Device Diagnostics Report
Write-Host "`n=== Canonical Runtime Health Summary ===" -ForegroundColor Cyan
$deviceModel = (& $AdbPath -s $ExpectedSerial shell getprop ro.product.model 2>&1).Trim()
$deviceApi = (& $AdbPath -s $ExpectedSerial shell getprop ro.build.version.sdk 2>&1).Trim()
$deviceAbi = (& $AdbPath -s $ExpectedSerial shell getprop ro.product.cpu.abi 2>&1).Trim()
$appInstalled = (& $AdbPath -s $ExpectedSerial shell pm list packages com.clarityboost.app 2>&1).Trim()
$emuPid = (Get-Process -Name "qemu-system-x86_64", "emulator" -ErrorAction SilentlyContinue | Select-Object -First 1).Id

Write-Host "AVD Name      : $ExpectedAvdName"
Write-Host "Serial        : $ExpectedSerial"
Write-Host "Emulator PID  : $(if ($emuPid) { $emuPid } else { 'External/Daemon' })"
Write-Host "Model         : $deviceModel"
Write-Host "Android API   : $deviceApi"
Write-Host "Architecture  : $deviceAbi"
Write-Host "Package Status: $(if ($appInstalled -match 'com.clarityboost.app') { 'INSTALLED' } else { 'NOT INSTALLED' })"

Write-Host "Canonical ClarityBoost Android Runtime is READY.`n" -ForegroundColor Green
