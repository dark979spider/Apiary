$jarNames = [ordered]@{
    "1.21.8"    = "mc1.21.8"
    "1.21.9"    = "mc1.21.9"
    "1.21.10"   = "mc1.21.10"
    "1.21.11"   = "mc1.21.11"
    "universal" = "UNIVERSAL-mc1.21.8-1.21.11"
    "26.1"      = "mc26.1-26.1.2"
    "26.2"      = "mc26.2"
    "26.3"      = "mc26.3"
    "26.4"      = "mc26.4-26.4.1"
}

$version = (Select-String -Path "apiary-universal\gradle.properties" -Pattern "^mod_version=(.+)$").Matches.Groups[1].Value
Write-Host "Building Apiary $version" -ForegroundColor Cyan

& .\sync-sources.ps1

$outputDir = "built-mods"
New-Item -ItemType Directory -Path $outputDir -Force | Out-Null

$failed = @()
foreach ($m in $jarNames.Keys) {
    Write-Host "Building $m..." -ForegroundColor Yellow
    Push-Location "apiary-$m"
    & .\gradlew.bat build -q
    $ok = $LASTEXITCODE -eq 0
    Pop-Location

    $jar = "apiary-$m\build\libs\apiary-$version.jar"
    if ($ok -and (Test-Path $jar)) {
        Copy-Item $jar "$outputDir\apiary-$version-$($jarNames[$m]).jar" -Force
    } else {
        Write-Host "Build failed for $m" -ForegroundColor Red
        $failed += $m
    }
}

if ($failed.Count -eq 0) {
    Write-Host "All builds succeeded" -ForegroundColor Green
} else {
    Write-Host "Failed: $($failed -join ', ')" -ForegroundColor Red
}

Get-ChildItem $outputDir -Filter "apiary-$version-*.jar" | ForEach-Object {
    Write-Host "  $($_.Name)" -ForegroundColor Gray
}
