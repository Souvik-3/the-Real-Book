$ErrorActionPreference = "Stop"

New-Item -ItemType Directory -Force -Path out | Out-Null
$srcFiles = Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName }
javac -d out $srcFiles
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

java -cp out com.therealbook.Main
