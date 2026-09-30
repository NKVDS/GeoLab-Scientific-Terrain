$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Push-Location $root
try {
    $javac = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot\bin\javac.exe'
    $java = Join-Path (Split-Path $javac) 'java.exe'
    if (-not (Test-Path -LiteralPath $javac)) {
        $javac = (Get-Command javac -ErrorAction Stop).Source
        $java = (Get-Command java -ErrorAction Stop).Source
    }
    $output = Join-Path $root 'build/region-tests'
    New-Item -ItemType Directory -Path $output -Force | Out-Null
    & $javac -encoding UTF-8 -d $output 'src/main/java/com/geolab/worldgen/AlpineRegionPlanner.java' 'src/main/java/com/geolab/worldgen/SeepageNetwork.java' 'src/main/java/com/geolab/worldgen/AlpineTerrain.java' 'src/test/java/com/geolab/worldgen/AlpineRegionPlannerTest.java' 'src/test/java/com/geolab/worldgen/AlpineTerrainTest.java' 'src/test/java/com/geolab/worldgen/AlpineHydrologyTest.java'
    if ($LASTEXITCODE -ne 0) { throw 'Region test compilation failed' }
    & $java -cp $output 'com.geolab.worldgen.AlpineRegionPlannerTest'
    if ($LASTEXITCODE -ne 0) { throw 'Region test failed' }
    & $java -cp $output 'com.geolab.worldgen.AlpineTerrainTest'
    if ($LASTEXITCODE -ne 0) { throw 'Geometry test failed' }
    & $java -cp $output 'com.geolab.worldgen.AlpineHydrologyTest'
    if ($LASTEXITCODE -ne 0) { throw 'Hydrology test failed' }
} finally { Pop-Location }
