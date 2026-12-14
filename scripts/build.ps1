<#
.SYNOPSIS
    Build helper for the Duress Unlock Android app.

.DESCRIPTION
    Wraps the Gradle build and adb deployment steps behind a few switches.

.PARAMETER Log
    Stream adb logcat filtered to the app's tags. Runs after any launch, and works on its own
    (no build/launch required) so you can just stream logs.

.PARAMETER NoBuild
    Skip the Gradle build entirely. Use with -Install/-Launch to deploy the existing APK, or with
    -Log to only stream logs, without rebuilding.

.PARAMETER Clean
    Run the Gradle 'clean' task before assembling.

.PARAMETER Release
    Build the release variant (signed with the debug key) instead of debug.

.PARAMETER Install
    Install the freshly built APK on the connected device/emulator via adb.

.PARAMETER Launch
    Launch the settings screen on the connected device/emulator (implies -Install).

.PARAMETER EnableService
    After installing, enable the accessibility service via adb (no trip through Settings).
    Keeps any other accessibility services that are already enabled.

.PARAMETER Preview
    Open the decoy launcher right away (via the settings screen's preview) - handy for UI work.
    Implies -Launch.

.PARAMETER Uninstall
    Uninstall the app from the connected device/emulator. Runs before any build/install.

.PARAMETER Daemon
    Keep the Gradle daemon running after the build. By default the daemon is stopped
    after every invocation to free resources.

.EXAMPLE
    ./scripts/build.ps1 -Install -EnableService -Launch -Log

.EXAMPLE
    # Stream logs without building or launching.
    ./scripts/build.ps1 -Log

.EXAMPLE
    # Reinstall and launch the existing APK without rebuilding.
    ./scripts/build.ps1 -NoBuild -Launch

.EXAMPLE
    ./scripts/build.ps1 -Uninstall
#>
[CmdletBinding()]
param(
    [switch]$Log,
    [switch]$NoBuild,
    [switch]$Clean,
    [switch]$Release,
    [switch]$Install,
    [switch]$Launch,
    [switch]$EnableService,
    [switch]$Preview,
    [switch]$Uninstall,
    [switch]$Daemon
)

$ErrorActionPreference = 'Stop'

# Resolve repo paths relative to this script so it works from any CWD.
$ScriptDir        = Split-Path -Parent $MyInvocation.MyCommand.Path
$RepoRoot         = Split-Path -Parent $ScriptDir
$Gradlew          = Join-Path $RepoRoot 'gradlew.bat'
$ApplicationId    = 'com.duressunlock'
$LauncherActivity = 'com.duressunlock/.settings.SettingsActivity'
$ServiceComponent = 'com.duressunlock/com.duressunlock.service.DuressAccessibilityService'
$Variant          = if ($Release) { 'release' } else { 'debug' }
$ApkPath          = Join-Path $RepoRoot "app\build\outputs\apk\$Variant\app-$Variant.apk"

function Write-Step {
    param([string]$Message)
    Write-Host "==> $Message" -ForegroundColor Green
}

function Invoke-Step {
    param([string]$Exe, [string[]]$Arguments)
    Write-Host "+ $Exe $($Arguments -join ' ')" -ForegroundColor DarkGray
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Command failed (exit $LASTEXITCODE): $Exe $($Arguments -join ' ')"
    }
}

# Resolve adb from PATH or ANDROID_HOME/ANDROID_SDK_ROOT (or the default SDK location).
function Get-Adb {
    $adb = Get-Command adb -ErrorAction SilentlyContinue
    if ($adb) { return $adb.Source }
    foreach ($root in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, "$env:LOCALAPPDATA\Android\Sdk")) {
        if ($root) {
            $candidate = Join-Path $root 'platform-tools\adb.exe'
            if (Test-Path $candidate) { return $candidate }
        }
    }
    throw 'adb not found. Add it to PATH or set ANDROID_HOME / ANDROID_SDK_ROOT.'
}

function Uninstall-App {
    param([string]$Adb)
    $packages = & $Adb shell pm list packages $ApplicationId 2>&1
    if ($packages -notmatch [regex]::Escape("package:$ApplicationId")) {
        Write-Host "$ApplicationId is not installed; nothing to uninstall." -ForegroundColor DarkGray
        return
    }
    Write-Host "+ $Adb uninstall $ApplicationId" -ForegroundColor DarkGray
    $output = & $Adb uninstall $ApplicationId 2>&1
    $output | ForEach-Object { Write-Host $_ }
    if ($output -match 'Success') { return }
    Write-Warning "Standard uninstall failed; retrying per-user removal for $ApplicationId."
    Invoke-Step -Exe $Adb -Arguments @('shell', 'pm', 'uninstall', '--user', '0', $ApplicationId)
}

# Install the APK, recovering from a signature mismatch by uninstalling first.
function Install-Apk {
    param([string]$Adb, [string]$Apk)
    Write-Host "+ $Adb install -r $Apk" -ForegroundColor DarkGray
    $output = & $Adb install -r $Apk 2>&1
    $output | ForEach-Object { Write-Host $_ }
    if ($LASTEXITCODE -eq 0) { return }
    if ($output -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE|signatures do not match') {
        Write-Warning "Signature mismatch with installed $ApplicationId; uninstalling it (app data, including fake data, will be lost) and retrying."
        Invoke-Step -Exe $Adb -Arguments @('uninstall', $ApplicationId)
        Invoke-Step -Exe $Adb -Arguments @('install', '-r', $Apk)
        return
    }
    throw "Command failed (exit $LASTEXITCODE): $Adb install -r $Apk"
}

# Append our service to the enabled accessibility services without dropping others.
function Enable-Service {
    param([string]$Adb)
    $current = (& $Adb shell settings get secure enabled_accessibility_services 2>&1 | Out-String).Trim()
    if ($current -eq 'null') { $current = '' }
    $list = @($current -split ':' | Where-Object { $_ })
    if ($list -notcontains $ServiceComponent) { $list += $ServiceComponent }
    $value = $list -join ':'
    Invoke-Step -Exe $Adb -Arguments @('shell', 'settings', 'put', 'secure', 'enabled_accessibility_services', $value)
    Invoke-Step -Exe $Adb -Arguments @('shell', 'settings', 'put', 'secure', 'accessibility_enabled', '1')
}

# Locate a JDK if JAVA_HOME isn't already set. Prefer Android Studio's bundled JBR.
function Resolve-JavaHome {
    $JavaCandidates = @(
        "$env:PROGRAMFILES\Android\Android Studio\jbr",
        "$env:LOCALAPPDATA\Programs\Android Studio\jbr",
        "$env:PROGRAMFILES\Java\jdk-21*",
        "$env:PROGRAMFILES\Java\jdk-17*",
        "$env:PROGRAMFILES\Microsoft\jdk-21*",
        "$env:PROGRAMFILES\Microsoft\jdk-17*"
    )
    foreach ($pattern in $JavaCandidates) {
        if (-not $pattern) { continue }
        if ($pattern -match '[*?]') {
            $dirs = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                Select-Object -ExpandProperty FullName
        } else {
            $dirs = @($pattern)
        }
        foreach ($dir in $dirs) {
            if (Test-Path (Join-Path $dir 'bin\java.exe')) { return $dir }
        }
    }
    return $null
}

if (-not $env:JAVA_HOME) {
    $detected = Resolve-JavaHome
    if ($detected) {
        $env:JAVA_HOME = $detected
        Write-Host "JAVA_HOME:    $env:JAVA_HOME  (auto-detected)" -ForegroundColor Cyan
    } else {
        Write-Warning 'JAVA_HOME is not set and no JDK was auto-detected; Gradle may fail to find Java.'
    }
} else {
    Write-Host "JAVA_HOME:    $env:JAVA_HOME" -ForegroundColor Cyan
}

if (-not (Test-Path $Gradlew)) {
    throw "gradlew.bat not found at $Gradlew"
}

if ($Preview) { $Launch = $true }
if ($Launch) { $Install = $true }

# Build by default, but not for a bare -Uninstall or -Log. -NoBuild forces it off.
$DoBuild = $Clean -or $Install -or $Launch -or (-not ($Uninstall -or $Log -or $EnableService))
if ($NoBuild) { $DoBuild = $false }

Push-Location $RepoRoot
try {
    if ($Uninstall) {
        $adb = Get-Adb
        Write-Step "Uninstalling $ApplicationId"
        Uninstall-App -Adb $adb
    }

    if ($DoBuild) {
        $GradleTasks = @()
        if ($Clean) { $GradleTasks += 'clean' }
        $GradleTasks += $(if ($Release) { 'assembleRelease' } else { 'assembleDebug' })

        Write-Step "Building: $($GradleTasks -join ', ')"
        Invoke-Step -Exe $Gradlew -Arguments $GradleTasks
        if (-not $Daemon) {
            Write-Step 'Stopping Gradle daemon'
            & $Gradlew --stop
        }
        Write-Host "APK: $ApkPath" -ForegroundColor Cyan
    }

    if ($Install) {
        $adb = Get-Adb
        if (-not (Test-Path $ApkPath)) { throw "APK not found at $ApkPath" }
        Write-Step "Installing $ApkPath"
        Install-Apk -Adb $adb -Apk $ApkPath
    }

    if ($EnableService) {
        $adb = Get-Adb
        Write-Step 'Enabling accessibility service'
        Enable-Service -Adb $adb
    }

    if ($Launch) {
        $adb = Get-Adb
        Write-Step "Launching $LauncherActivity"
        Invoke-Step -Exe $adb -Arguments @('shell', 'am', 'start', '-n', $LauncherActivity)
    }

    if ($Preview) {
        $adb = Get-Adb
        Write-Step 'Opening decoy preview'
        # The settings screen's "Preview decoy" button; poke it via the service directly.
        Invoke-Step -Exe $adb -Arguments @('shell', 'am', 'start', '-n', $LauncherActivity, '--ez', 'preview', 'true')
    }

    if ($Log) {
        $adb = Get-Adb
        Write-Step 'Streaming logcat (Ctrl+C to stop)'
        & $adb logcat -s 'DuressService:*' 'FakeRepo:*' 'AndroidRuntime:E'
    }

    Write-Step 'Done.'
}
finally {
    Pop-Location
}
