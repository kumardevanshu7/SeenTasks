param(
  [Parameter(Mandatory = $true)][string]$VersionName,
  [string]$Notes = "Bug fixes and improvements"
)

$ErrorActionPreference = "Stop"
$repoRoot = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $PSScriptRoot "app\build.gradle.kts"
$content = Get-Content $gradleFile -Raw

if ($content -match 'versionCode\s*=\s*(\d+)') {
  $newCode = [int]$Matches[1] + 1
} else {
  throw "Could not find versionCode in $gradleFile"
}

$content = $content -replace 'versionCode\s*=\s*\d+', "versionCode = $newCode"
$content = $content -replace 'versionName\s*=\s*"[^"]+"', "versionName = `"$VersionName`""
Set-Content -Path $gradleFile -Value $content -NoNewline

$gradle = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists" -Recurse -Filter "gradle.bat" |
  Where-Object { $_.FullName -match "gradle-9" } |
  Select-Object -First 1 -ExpandProperty FullName
if (-not $gradle) { throw "Gradle 9 executable not found in wrapper cache." }

Push-Location $PSScriptRoot
try { & $gradle assembleRelease --no-daemon --console=plain }
finally { Pop-Location }

$builtApk = Get-ChildItem (Join-Path $PSScriptRoot "app\build\outputs\apk\release") -Filter "*.apk" |
  Select-Object -First 1 -ExpandProperty FullName
if (-not $builtApk) { throw "Release APK output not found." }

Copy-Item $builtApk (Join-Path $repoRoot "apk\seen-1hr.apk") -Force
Copy-Item $builtApk (Join-Path $repoRoot "public\apk\seen-1hr.apk") -Force

$manifest = @{
  versionCode = $newCode
  versionName = $VersionName
  apkUrl      = "https://raw.githubusercontent.com/kumardevanshu7/SeenTasks/main/public/apk/seen-1hr.apk"
  notes       = $Notes
  updatedAt   = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
} | ConvertTo-Json

Set-Content -Path (Join-Path $repoRoot "apk\version.json") -Value $manifest
Set-Content -Path (Join-Path $repoRoot "public\apk\version.json") -Value $manifest

Write-Host "Built Seen 1hr v$VersionName (code $newCode) -> apk\ & public\apk\. Push to GitHub to deliver OTA."
