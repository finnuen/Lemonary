param(
  [switch]$KeepVersion,
  [string]$Version,
  [switch]$Release
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$propsPath = Join-Path $root 'version.properties'

function Read-Props {
  $out = @{ VERSION = '0.1'; VERSION_CODE = 1 }
  if (Test-Path $propsPath) {
    foreach ($line in Get-Content $propsPath) {
      if ($line -match '^\s*VERSION\s*=\s*([0-9]+(?:\.[0-9]+)+)\s*$') { $out.VERSION = $Matches[1] }
      if ($line -match '^\s*VERSION_CODE\s*=\s*([0-9]+)\s*$') { $out.VERSION_CODE = [int]$Matches[1] }
    }
  }
  return $out
}

function Write-Props($v, $code) {
  $text = "VERSION=$v`nVERSION_CODE=$code`n"
  [System.IO.File]::WriteAllText($propsPath, $text, (New-Object System.Text.UTF8Encoding($false)))
}

$props = Read-Props
# NOTE: PowerShell variable names are case-insensitive. The -Version parameter
# and a local named $version are the same variable, which used to make the
# default bump silently keep the old number. Keep "target" separate.
$currentVersion = $props.VERSION
$targetVersion = $currentVersion
$code = [int]$props.VERSION_CODE

if ($Version) {
  if ($Version -notmatch '^[0-9]+(?:\.[0-9]+)+$') {
    throw "-Version must be dotted numbers, for example 0.2 or 1.0.0 (got '$Version')."
  }
  if ($Version -ne $currentVersion) { $targetVersion = $Version; $code += 1 }
} elseif (-not $KeepVersion) {
  $parts = $currentVersion.Split('.')
  $parts[1] = ([int]$parts[1] + 1).ToString()
  $targetVersion = $parts -join '.'
  $code += 1
}

if ($targetVersion -ne $currentVersion) {
  Write-Props $targetVersion $code
  Write-Host "Version: $currentVersion -> $targetVersion"
} else {
  Write-Host "Version: $targetVersion (kept)"
}

if (-not $env:JAVA_HOME) {
  $java = Get-Command java.exe -ErrorAction SilentlyContinue
  if ($java) {
    $env:JAVA_HOME = (Split-Path -Parent (Split-Path -Parent $java.Source))
  } else {
    throw 'JAVA_HOME is not set and no java.exe is on PATH. Install JDK 21 and set JAVA_HOME.'
  }
}

$tasks = if ($Release) {
  @(':app:testDebugUnitTest', ':app:assembleRelease')
} else {
  @(':app:testDebugUnitTest', ':app:assembleDebug')
}

Push-Location $root
try {
  & (Join-Path $root 'gradlew.bat') @tasks '--console=plain' '--no-configuration-cache'
  if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
} finally {
  Pop-Location
}

$apkKind = if ($Release) { 'release' } else { 'debug' }
$apkDir = Join-Path $root "app\build\outputs\apk\$apkKind"
$builtApk = Join-Path $apkDir "Lemonary_v$targetVersion.apk"
if (-not (Test-Path $builtApk)) {
  # Fallback for AGP output-name changes.
  $candidates = Get-ChildItem $apkDir -Filter '*.apk' -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -notlike '*unsigned*' }
  if ($candidates) { $builtApk = $candidates | Sort-Object LastWriteTime -Descending | Select-Object -First 1 -ExpandProperty FullName }
}
if (-not (Test-Path $builtApk)) { throw "Build finished but no $apkKind APK was found in $apkDir." }

$outDir = Join-Path $root 'build'
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$outApk = Join-Path $outDir "Lemonary_v$targetVersion.apk"
Copy-Item -LiteralPath $builtApk -Destination $outApk -Force

if ($Release) {
  $sdkDir = $env:ANDROID_HOME
  if (-not $sdkDir) { $sdkDir = $env:ANDROID_SDK_ROOT }
  $localProps = Join-Path $root 'local.properties'
  if (-not $sdkDir -and (Test-Path $localProps)) {
    foreach ($line in Get-Content $localProps) {
      if ($line -match '^\s*sdk\.dir\s*=\s*(.+)$') {
        $sdkDir = $Matches[1].Trim() -replace '\\:', ':' -replace '\\\\', '\'
      }
    }
  }
  if (-not $sdkDir) { throw 'Android SDK not found; cannot verify the release APK signature.' }
  $buildTools = Join-Path $sdkDir 'build-tools'
  $apksigner = Get-ChildItem $buildTools -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending |
    ForEach-Object { Join-Path $_.FullName 'apksigner.bat' } |
    Where-Object { Test-Path $_ } |
    Select-Object -First 1
  if (-not $apksigner) { throw "apksigner.bat was not found under $buildTools." }
  & $apksigner verify --print-certs $outApk
  if ($LASTEXITCODE -ne 0) { throw 'Release APK signature verification failed.' }
  Write-Host "Signed release APK: $outApk"
} else {
  Write-Host "APK: $outApk"
}
