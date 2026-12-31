$modules = @("1.21.8", "1.21.9", "1.21.10", "1.21.11", "universal", "26.1", "26.2", "26.3", "26.4")

foreach ($m in $modules) {
    Write-Host "Cleaning $m..." -ForegroundColor Yellow
    Push-Location "apiary-$m"
    & .\gradlew.bat clean -q
    Pop-Location
}

if (Test-Path "built-mods") {
    Remove-Item "built-mods\*.jar" -Force
}

Write-Host "All build output cleaned" -ForegroundColor Green
