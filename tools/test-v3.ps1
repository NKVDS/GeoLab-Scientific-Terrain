$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$javac = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\javac.exe'
if (-not (Test-Path -LiteralPath $javac)) { $javac = (Get-Command javac -ErrorAction Stop).Source }
$java = Join-Path (Split-Path $javac) 'java.exe'
$output = Join-Path $root 'build/v3-tests'
New-Item -ItemType Directory -Path $output -Force | Out-Null
Push-Location $root
try {
    $sources = @((Get-ChildItem -LiteralPath 'src/main/java/com/geolab/worldgen/v3' -Filter '*.java' -Recurse -File).FullName)
    $tests = @((Get-ChildItem -LiteralPath 'src/test/java/com/geolab/worldgen/v3' -Filter '*Test.java' -Recurse -File).FullName)
    & $javac -encoding UTF-8 -d $output @sources @tests
    if ($LASTEXITCODE -ne 0) { throw 'v3 test compilation failed' }
    foreach ($test in $tests) {
        $class = 'com.geolab.worldgen.v3.' + [IO.Path]::GetFileNameWithoutExtension($test)
        & $java -cp $output $class
        if ($LASTEXITCODE -ne 0) { throw "v3 test failed: $class" }
    }
} finally { Pop-Location }
