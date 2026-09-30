param([string]$Name = ('geolab-v2-validation-' + (Get-Date -Format 'yyyyMMdd-HHmmss')),
      [ValidateSet('run-regional-verification', 'run-packaged-verification')][string]$RunDirectory = 'run-regional-verification')
$ErrorActionPreference = 'Stop'
if ($Name -notmatch '^geolab-v2-validation-[a-zA-Z0-9-]+$') { throw 'Invalid QA world name' }
$root = Split-Path $PSScriptRoot -Parent
$run = Join-Path $root $RunDirectory
$port = if ($RunDirectory -eq 'run-packaged-verification') { 25580 } else { 25579 }
$world = Join-Path $run $Name
if (Test-Path -LiteralPath (Join-Path $world 'level.dat')) { throw 'Refusing to reuse an existing generated world' }
$pack = Join-Path $world 'datapacks/geolabqa'
$dimensions = Join-Path $pack 'data/geolabqa/dimension'
New-Item -ItemType Directory -Path $dimensions -Force | Out-Null
$utf8 = [Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText((Join-Path $pack 'pack.mcmeta'), '{"pack":{"description":"GeoLab isolated profile QA","min_format":[107,1],"max_format":[107,1]}}', $utf8)
$profiles = @{horn_peak='horn_peak_alpine';u_valley='u_valley_alpine';talus_rock_glacier='talus_rock_glacier';ridge_labyrinth='ridge_labyrinth';cirque_lake='cirque_lake'}
foreach ($profile in $profiles.Keys) {
    $definition = @{type='minecraft:overworld';generator=@{type='minecraft:noise';biome_source=@{type='minecraft:fixed';biome=('geolab:'+$profiles[$profile])};settings=('geolab:'+$profile)}}
    [IO.File]::WriteAllText((Join-Path $dimensions ($profile+'.json')), ($definition | ConvertTo-Json -Depth 10), $utf8)
}
$settings = @"
server-ip=127.0.0.1
server-port=$port
online-mode=false
enable-rcon=false
enable-query=false
level-name=$Name
level-type=geolab:scientific_region_terrain
level-seed=19870423
gamemode=creative
difficulty=peaceful
view-distance=8
simulation-distance=4
max-players=1
max-tick-time=-1
pause-when-empty-seconds=0
motd=GeoLab isolated automated verification
"@
[IO.File]::WriteAllText((Join-Path $run 'server.properties'), $settings, $utf8)
Write-Output "PREPARED_FRESH_QA_WORLD=$Name"
