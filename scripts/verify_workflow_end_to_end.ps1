$adb = "C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe"

Write-Host "Starting automated live monitoring of ClarityBoost enhancement pipeline..."

$maxWaitSeconds = 1800 # 30 minutes max
$elapsed = 0

while ($elapsed -lt $maxWaitSeconds) {
    $log = & $adb logcat -d -v time -s ClarityBoostAI
    $completed = $log | Select-String -Pattern "Worker completed"
    if ($completed) {
        Write-Host "SUCCESS: Worker completed detected!"
        Write-Host $completed
        break
    }
    
    $latestTile = $log | Select-String -Pattern "Real-ESRGAN tile inference started" | Select-Object -Last 1
    Write-Host "Elapsed: ${elapsed}s | Current State: $latestTile"
    
    Start-Sleep -Seconds 15
    $elapsed += 15
}

# Allow Compose navigation to settle on ResultScreen
Write-Host "Waiting 5 seconds for navigation to ResultScreen..."
Start-Sleep -Seconds 5

# Step 1: Capture ResultScreen with Before/After slider
Write-Host "Capturing screen18_result_slider.png..."
& $adb exec-out screencap -p > audit_20261020/screen18_result_slider.png
& $adb shell "uiautomator dump /data/local/tmp/ui_screen18.xml"
& $adb pull /data/local/tmp/ui_screen18.xml audit_20261020/ui_screen18.xml

# Step 2: Test Interactive Comparison Slider Drag
Write-Host "Interacting with Before/After slider (drag gesture)..."
& $adb shell "input swipe 160 250 260 250 300"
Start-Sleep -Seconds 1
& $adb exec-out screencap -p > audit_20261020/screen19_slider_dragged.png

# Step 3: Verify Save to Gallery button
Write-Host "Testing 'Saved in Photos / Gallery' button feedback..."
[xml]$xml = Get-Content audit_20261020/ui_screen18.xml
$saveBtn = $xml.SelectSingleNode("//node[contains(@text, 'Saved') or contains(@text, 'Gallery') or contains(@text, 'Download')]")
if ($saveBtn) {
    Write-Host "Found save button: $($saveBtn.text) with bounds $($saveBtn.bounds)"
    $matches = [regex]::Match($saveBtn.bounds, "\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
    if ($matches.Success) {
        $x = ([int]$matches.Groups[1].Value + [int]$matches.Groups[3].Value) / 2
        $y = ([int]$matches.Groups[2].Value + [int]$matches.Groups[4].Value) / 2
        & $adb shell "input tap $x $y"
    }
} else {
    & $adb shell "input tap 160 470"
}
Start-Sleep -Seconds 1

# Step 4: Verify Share button and system share sheet
Write-Host "Testing Share button..."
$shareBtn = $xml.SelectSingleNode("//node[@text='Share']")
if ($shareBtn) {
    Write-Host "Found share button with bounds $($shareBtn.bounds)"
    $matches = [regex]::Match($shareBtn.bounds, "\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
    if ($matches.Success) {
        $x = ([int]$matches.Groups[1].Value + [int]$matches.Groups[3].Value) / 2
        $y = ([int]$matches.Groups[2].Value + [int]$matches.Groups[4].Value) / 2
        & $adb shell "input tap $x $y"
    }
} else {
    & $adb shell "input tap 160 540"
}
Start-Sleep -Seconds 2
Write-Host "Capturing screen20_share_sheet.png..."
& $adb exec-out screencap -p > audit_20261020/screen20_share_sheet.png

# Dismiss share sheet
Write-Host "Dismissing share sheet (BACK keyevent)..."
& $adb shell "input keyevent 4"
Start-Sleep -Seconds 2

# Step 5: Verify History Screen
Write-Host "Navigating to History Screen..."
# On bottom nav: Home [0,536][74,616], Enhance [82,536][156,616], History [164,536][238,616], Profile [246,536][320,616]
# Let's press back to exit ResultScreen to Home first
& $adb shell "input keyevent 4"
Start-Sleep -Seconds 2
# Tap History tab (center: x=201, y=576)
& $adb shell "input tap 201 576"
Start-Sleep -Seconds 2
Write-Host "Capturing screen21_history_screen.png..."
& $adb exec-out screencap -p > audit_20261020/screen21_history_screen.png

# Step 6: Verify Settings Screen
Write-Host "Navigating to Settings Screen..."
# Tap Profile tab (x=283, y=576) or Home -> Settings
& $adb shell "input tap 37 576"
Start-Sleep -Seconds 2
# Tap Settings icon in Home top bar (bounds around [270,30][310,70], center x=290, y=50)
& $adb shell "input tap 290 50"
Start-Sleep -Seconds 2
Write-Host "Capturing screen22_settings_screen.png..."
& $adb exec-out screencap -p > audit_20261020/screen22_settings_screen.png

Write-Host "ALL_PHASE_C_VERIFICATIONS_COMPLETED"
