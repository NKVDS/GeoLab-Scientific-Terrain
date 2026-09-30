$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$javac = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\javac.exe'
$java = Join-Path (Split-Path $javac) 'java.exe'
$output = Join-Path $root 'build/seepage-tests'
New-Item -ItemType Directory -Path $output -Force | Out-Null
Push-Location $root
try {
    & $javac -encoding UTF-8 -d $output 'src/main/java/com/geolab/worldgen/AlpineRegionPlanner.java' 'src/main/java/com/geolab/worldgen/SeepageNetwork.java' 'src/test/java/com/geolab/worldgen/SeepageNetworkTest.java'
    if ($LASTEXITCODE -ne 0) { throw 'Seepage test compilation failed' }
    & $java -cp $output 'com.geolab.worldgen.SeepageNetworkTest'
    if ($LASTEXITCODE -ne 0) { throw 'Seepage test failed' }
} finally { Pop-Location }
