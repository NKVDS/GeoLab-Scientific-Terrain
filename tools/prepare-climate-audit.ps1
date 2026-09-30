param([string]$Name = ('geolab-climate-validation-' + (Get-Date -Format 'yyyyMMdd-HHmmss')))
$ErrorActionPreference = 'Stop'
if ($Name -notmatch '^geolab-climate-validation-[a-zA-Z0-9-]+$') { throw 'Invalid isolated climate QA name' }
$root = Split-Path $PSScriptRoot -Parent
$run = Join-Path $root 'run-static-climate-verification'
$world = Join-Path $run $Name
if (Test-Path -LiteralPath $world) { throw 'Refusing to reuse climate QA world' }
$dimensions = Join-Path $world 'datapacks/geolabqa/data/geolabqa/dimension'
New-Item -ItemType Directory -Path $dimensions -Force | Out-Null
$utf8 = [Text.UTF8Encoding]::new($false)
$pack = Join-Path $world 'datapacks/geolabqa'
[IO.File]::WriteAllText((Join-Path $pack 'pack.mcmeta'), '{"pack":{"description":"GeoLab static climate isolation QA","min_format":[107,1],"max_format":[107,1]}}', $utf8)
$profiles = @{horn_peak='horn_peak_alpine';u_valley='u_valley_alpine';talus_rock_glacier='talus_rock_glacier';ridge_labyrinth='ridge_labyrinth';cirque_lake='cirque_lake'}
foreach ($profile in $profiles.Keys) {
    # Audit the shipped V3 generator in every managed profile, not the legacy
    # V2 aliases. Keep the vanilla cold control below genuinely vanilla.
    $definition = @{type='minecraft:overworld';generator=@{type='minecraft:noise';biome_source=@{type='minecraft:fixed';biome=('geolab:'+$profiles[$profile])};settings=('geolab:v3/'+$profile)}}
    [IO.File]::WriteAllText((Join-Path $dimensions ($profile+'.json')), ($definition | ConvertTo-Json -Depth 10), $utf8)
}
$control = @{type='minecraft:overworld';generator=@{type='minecraft:noise';biome_source=@{type='minecraft:fixed';biome='minecraft:snowy_plains'};settings='minecraft:overworld'}}
[IO.File]::WriteAllText((Join-Path $dimensions 'climate_control.json'), ($control | ConvertTo-Json -Depth 10), $utf8)
$settings = @"
server-ip=127.0.0.1
server-port=25581
online-mode=false
enable-rcon=false
enable-query=false
level-name=$Name
level-type=geolab:scientific_region_terrain
level-seed=19870423
gamemode=creative
difficulty=peaceful
view-distance=2
simulation-distance=2
max-players=1
max-tick-time=-1
pause-when-empty-seconds=0
motd=GeoLab isolated static climate regression
"@
[IO.File]::WriteAllText((Join-Path $run 'server.properties'), $settings, $utf8)
# This directory is exclusively for NeoForge's Gradle development-server run.
# Target-version Eula.java handles IS_RUNNING_IN_IDE itself; do not create or
# accept an EULA file on behalf of the user for a standalone production server.
Write-Output "PREPARED_FRESH_CLIMATE_QA_WORLD=$Name"
