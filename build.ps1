$ErrorActionPreference = 'Stop'

$projectRoot = $PSScriptRoot
Push-Location $projectRoot
try {
    & "$projectRoot\gradlew.bat" assembleDebug assembleRelease --no-daemon --console=plain
    if ($LASTEXITCODE -ne 0) { throw "APK build failed." }

    # On Chinese Windows paths, Gradle's forked TestWorker @argfile uses ANSI codepage;
    # mounting the same folder via subst runs tests in-place without moving any files.
    $drive = 'Z:'
    $usedDrive = $false
    if (-not (Test-Path "$drive\")) {
        cmd /c "subst $drive `"$projectRoot`""
        $usedDrive = $true
    }
    try {
        if ($usedDrive) { Push-Location "$drive\" }
        & ".\gradlew.bat" testDebugUnitTest --no-daemon --console=plain
        if ($LASTEXITCODE -ne 0) { throw "Unit tests failed." }
    } finally {
        if ($usedDrive) {
            Pop-Location
            cmd /c "subst $drive /D"
        }
    }

    $outDir = Join-Path $projectRoot 'outputs'
    New-Item -ItemType Directory -Path $outDir -Force | Out-Null
    Copy-Item (Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk') (Join-Path $outDir '随身百宝箱-v1.1.0-debug.apk') -Force
    Copy-Item (Join-Path $projectRoot 'app\build\outputs\apk\release\app-release.apk') (Join-Path $outDir '随身百宝箱-v1.1.0-release.apk') -Force
    Write-Output "Built APKs in $outDir"
} finally {
    Pop-Location
}
