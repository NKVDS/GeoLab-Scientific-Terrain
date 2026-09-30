param([string]$Name=('geolab-v3-validation-'+(Get-Date -Format 'yyyyMMdd-HHmmss')), [switch]$ShortOutlet)
$ErrorActionPreference='Stop'
if($ShortOutlet){
    if($Name -notmatch '^geolab-short-outlet-validation-[a-zA-Z0-9-]+$'){throw 'Invalid fresh short-outlet QA world name'}
}elseif($Name -notmatch '^geolab-v3-validation-[a-zA-Z0-9-]+$'){throw 'Invalid fresh V3 audit world name'}
$root=Split-Path $PSScriptRoot -Parent
$run=Join-Path $root $(if($ShortOutlet){'run-short-outlet-verification'}else{'run-scientific-verification'})
$seed=if($ShortOutlet){'-831572445785207772'}else{'19870423'}
$port=if($ShortOutlet){25583}else{25582}
$world=Join-Path $run $Name
if(Test-Path -LiteralPath $world){throw 'Refusing to overwrite a V3 audit world'}
$pack=Join-Path $world 'datapacks/geolabqa'
$dimensions=Join-Path $pack 'data/geolabqa/dimension'
New-Item -ItemType Directory -Path $dimensions -Force|Out-Null
$utf8=[Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText((Join-Path $pack 'pack.mcmeta'),'{"pack":{"description":"GeoLab V3 isolated block audit","min_format":[107,1],"max_format":[107,1]}}',$utf8)
$profiles=@{horn_peak='horn_peak_alpine';u_valley='u_valley_alpine';talus_rock_glacier='talus_rock_glacier';ridge_labyrinth='ridge_labyrinth';cirque_lake='cirque_lake'}
foreach($profile in $profiles.Keys){
    $definition=@{type='minecraft:overworld';generator=@{type='minecraft:noise';biome_source=@{type='minecraft:fixed';biome=('geolab:'+$profiles[$profile])};settings=('geolab:v3/'+$profile)}}
    [IO.File]::WriteAllText((Join-Path $dimensions ($profile+'.json')),($definition|ConvertTo-Json -Depth 10),$utf8)
}
$settings=@"
server-ip=127.0.0.1
server-port=$port
online-mode=false
enable-rcon=false
enable-query=false
level-name=$Name
level-type=geolab:scientific_region_terrain
level-seed=$seed
gamemode=creative
difficulty=peaceful
view-distance=2
simulation-distance=2
max-players=1
max-tick-time=-1
pause-when-empty-seconds=0
motd=GeoLab V3 isolated generation audit
"@
[IO.File]::WriteAllText((Join-Path $run 'server.properties'),$settings,$utf8)
Write-Output "PREPARED_FRESH_SCIENTIFIC_QA_WORLD=$Name"
