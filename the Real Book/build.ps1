$ErrorActionPreference = "Stop"

New-Item -ItemType Directory -Force -Path out | Out-Null
New-Item -ItemType Directory -Force -Path out-test | Out-Null

$srcFiles = Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName }
Write-Host "Compiling Java sources..." -ForegroundColor Cyan
javac -d out $srcFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$testFiles = Get-ChildItem -Recurse -Filter *.java tests | ForEach-Object { $_.FullName }
Write-Host "Compiling Java integration tests..." -ForegroundColor Cyan
javac -cp out -d out-test $testFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "Running PlatformTest..." -ForegroundColor Green
java -cp "out;out-test" com.therealbook.PlatformTest
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
