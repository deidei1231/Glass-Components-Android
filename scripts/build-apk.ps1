param(
    [string]$OutputDir = 'D:\apk\glass-components-android',
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$output = [IO.Path]::GetFullPath($OutputDir)
$temp = Join-Path $output 'tmp'
New-Item -ItemType Directory -Path $temp -Force | Out-Null
$previousTemp = $env:TEMP
$previousTmp = $env:TMP
try {
    $env:TEMP = $temp
    $env:TMP = $temp
    $gradleArgs = @(
        ':app:assembleDebug'
        '--project-cache-dir', (Join-Path $output 'project-cache')
        "-Pglass.buildOutput=$output"
    )
    if ($Offline) { $gradleArgs += '--offline' }
    Push-Location -LiteralPath $repo
    try {
        & .\gradlew.bat @gradleArgs
        if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
    $apkDir = Join-Path $output 'build\outputs\apk\debug'
    $metadata = Get-Content -LiteralPath (Join-Path $apkDir 'output-metadata.json') -Raw | ConvertFrom-Json
    $element = $metadata.elements[0]
    $archive = Join-Path $output "GlassComponents-$($element.versionName)-vc$($element.versionCode)-debug.apk"
    Copy-Item -LiteralPath (Join-Path $apkDir $element.outputFile) -Destination $archive -Force
    Get-FileHash -LiteralPath $archive -Algorithm SHA256
} finally {
    $env:TEMP = $previousTemp
    $env:TMP = $previousTmp
}
