$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
Push-Location $projectRoot
try {
    & (Join-Path $projectRoot 'gradlew.bat') :app:assembleDebug --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Debug build failed.' }

    $gradleCache = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else {
        Join-Path ([Environment]::GetFolderPath('UserProfile')) '.gradle'
    }
    $stdlib = Get-ChildItem (Join-Path $gradleCache 'caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.2.20') -Recurse -Filter 'kotlin-stdlib-2.2.20.jar' |
        Select-Object -First 1
    if (-not $stdlib) { throw 'Kotlin standard library was not found after the build.' }
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else {
        (Get-Command java -ErrorAction Stop).Source
    }
    $classes = Join-Path $projectRoot 'app/build/tmp/kotlin-classes/debug'
    $classPath = $classes + [IO.Path]::PathSeparator + $stdlib.FullName
    foreach ($check in @('RangeChecks.java', 'HauntChecks.java')) {
        & $java --class-path $classPath (Join-Path $projectRoot "scripts/checks/$check")
        if ($LASTEXITCODE -ne 0) { throw "Simulation check failed: $check" }
    }
} finally {
    Pop-Location
}
