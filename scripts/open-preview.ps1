param([string]$Avd = 'GlassShowcase_API_35', [int]$Port = 5570)

$ErrorActionPreference = 'Stop'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$emulator = Join-Path $sdk 'emulator\emulator.exe'
$serial = "emulator-$Port"
if ($Avd -notmatch '^[\w.-]+$' -or $Port -lt 5554 -or $Port -gt 5682 -or $Port % 2) {
    throw 'Invalid preview AVD or port'
}
if ((& $emulator -list-avds) -notcontains $Avd) { throw "AVD not found: $Avd" }
if (-not ((& $adb devices) -match "^$serial\s")) {
    # Use the Windows OpenGL driver. SwiftShader exited during the full-screen sweep on this host.
    Start-Process -FilePath $emulator -ArgumentList @('-avd', $Avd, '-port', $Port,
        '-no-snapshot', '-no-boot-anim', '-gpu', 'host', '-feature', '-Vulkan')
}
$deadline = (Get-Date).AddMinutes(3)
while ((Get-Date) -lt $deadline) {
    if ((& $adb devices) -match "^$serial\s+device") {
        if ((& $adb -s $serial shell getprop sys.boot_completed) -eq '1') {
            $name = & $adb -s $serial emu avd name | Select-Object -First 1
            if ($name.Trim() -ne $Avd) { throw "$serial belongs to another AVD" }
            & $adb -s $serial shell am start -W -n com.glasscomponents.android/.demo.MainActivity
            if ($LASTEXITCODE) { throw 'Install the showcase APK first' }
            return
        }
    }
    Start-Sleep -Seconds 2
}
throw "Preview did not boot: $serial"
