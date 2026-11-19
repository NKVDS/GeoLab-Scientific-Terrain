# 05 测试、真实运行、发布与排错

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

先阅读 01。以下命令为 PowerShell，从工程根执行；首次设置：

```powershell
$Root = 'C:\Users\aaabb\Desktop\codex\MCmod-Scientific teaching geography system generation module'
Set-Location -LiteralPath $Root
$Java25 = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot'
$Java21 = 'C:\Users\aaabb\AppData\Roaming\.minecraft\runtime\java-runtime-delta'
$JavaPaths = "-Porg.gradle.java.installations.paths=$Java21,$Java25"
```

不要同时启动两个使用同一 run 目录的任务；不要对还被游戏打开的存档编辑 NBT、复制替换或重新生成。

## 1. 测试分层及其证明范围

| 测试/任务 | 实际覆盖 | 不能证明 |
| --- | --- | --- |
| AlpineRegionPlannerTest / verifyRegions | 二十变体可达、家族、种子、负坐标、配额、缓存、并发、拒绝/修复、部分非法因果 | 地形看起来真实、每种事件几何有效 |
| AlpineTerrainTest / verifyTerrain | 解析高度、湖心、界面底界、局部洞顶、区域边界采样 | 它使用合成平滑基础场，不等于全部生产种子的几何证明 |
| AlpineHydrologyTest / verifyHydrology | 细路实际 spans/密度、湖岸局部漏口、出露、深度覆盖 | 原版方块是否被 feature 正确写出、动态压力 |
| SeepageNetworkTest / verifySeepage | 面连通、四主支、交叉接入、地形敏感、上限、特制小洼地出露 | 所有合法 Plan 无异常、全球网络拓扑 |
| runRegionalVerification | 由开发类在 MC 中生成实际区块 | 最终 JAR 与运行类一致 |
| runPackagedVerification | 直接从 mods 加载 JAR；六配置、原生水与顶板等、长时间流体复核 | 每个区块、所有种子、所有显卡/其他模组兼容 |
| 客户端现场检查 | 界面、地貌辨识度、水/冰/空气视觉 | 单凭一张截图证明全部系统 |

测试类是带 main 的可执行程序，不是 JUnit。Gradle 的 test 依赖四套 JavaExec，并设置 failOnNoDiscoveredTests=false。因此看到 JUnit 报告空白不代表这些测试没运行，但必须在日志看到四个 TEST_OK。
`runGameTestServer` 是模板任务，目前不是上述验收的替代入口；没有注册 GameTest 时失败是预期风险。

## 2. 快速本地检查

```powershell
& .\tools\test-regions.ps1
& .\tools\test-seepage.ps1
.\gradlew.bat --no-daemon --no-problems-report build
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
```

两脚本不启动 MC、无需第三方测试框架；它们会在 build 下写 class。完整 build 含 Java 编译、资源处理和四套算法测试。
仅编译可用 compileJava；但“编译成功”不等于新增测试或动态数据注册通过。

## 3. 实际 JAR 验收：从空目录起步

### 3.1 准备独立世界

先关闭已有诊断服务器，不要覆盖其 server.properties。列出 mods 目录，确认没有两个不同版本的 GeoLab JAR；stage 是复制，不会自动移除旧版本。

```powershell
Get-ChildItem "$Root\run-packaged-verification\mods" -ErrorAction SilentlyContinue
$WorldName = 'geolab-v2-validation-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
& .\tools\prepare-runtime-audit.ps1 -Name $WorldName -RunDirectory run-packaged-verification
```

脚本会：

- 创建一个新世界下的 geolabqa 数据包，增加五个只用于验收的维度。
- Overworld 使用综合 profile，五个 QA 维度分别使用独立 profile。
- 生成 server.properties，种子 19870423，地址 127.0.0.1，端口 25580；开发类验收目录对应 25579。
- 关闭 RCON/query，offline 只限本机；**不可复制成公网服务器配置**。
- max-tick-time=-1、pause-when-empty-seconds=0 是长验收专用，不能当生产最佳配置。
- 如果目标已有 level.dat 则拒绝复用；允许重复写尚未生成的准备目录。

诊断会开/关强制加载区块，主动清空若干水格测试回填，最后停止服务器。**只能在可丢弃 QA 世界上运行**。

### 3.2 严格分两步，避免失败准备和启动并行

```powershell
New-Item -ItemType Directory -Path "$Root\build" -Force | Out-Null
.\gradlew.bat --no-daemon --no-problems-report $JavaPaths build *> "$Root\build\handoff-build.log"
if ($LASTEXITCODE -ne 0) { throw 'Do not start runtime audit after a failed build' }

$Log = "$Root\build\handoff-runtime.log"
.\gradlew.bat --no-daemon --no-problems-report $JavaPaths `
    -PauditAllWater=true -PauditTicks=1200 runPackagedVerification *> $Log
$Exit = $LASTEXITCODE
$Text = Get-Content -Raw -LiteralPath $Log
if ($Exit -ne 0 -or $Text -match 'GEOLAB_WORLD_AUDIT_FAILED' -or
    $Text -notmatch 'GEOLAB_WORLD_AUDIT_OK inspected_dimensions=6 live_fluid_ticks=1200') {
    throw 'Runtime acceptance failed or incomplete; inspect log'
}
Select-String -LiteralPath $Log -Pattern 'GEOLAB_LOADED_CODE_SOURCE|GEOLAB_PROFILE_AUDIT_OK|GEOLAB_EXPOSURE_SAMPLE|GEOLAB_WATER_FILL_REPORT|GEOLAB_LIVE_FLUID_AUDIT_OK'
```

**必须检查日志成功标记，而不能只看退出码/BUILD SUCCESSFUL。**历史上 onTick 抛错后服务器仍关闭，Gradle 任务结果可能显示成功。`GEOLAB_WORLD_AUDIT_FAILED` 永远优先于构建成功。

不要在同一命令把不相关的准备 JavaExec 与客户端并排运行，以为命令行顺序就等于执行依赖。当前 packagedClient 已显式依赖 prepareQaClientWorld；新的准备流程也要设依赖或分两步。

### 3.3 诊断到底检查了哪里

auditLevel 扫描区域 key 的 −10..10 方阵，保证综合二十主状态及各独立四状态出现；第一次遇到状态时只核验一个 crest 采样列。
有湖配置采样约 12 个湖（某批循环可到 13 个），部分逻辑连接检查细水路、空气与出露；不会把 441 个区域都完整写成区块。
auditAllWater 针对**被选中网络的整个计划水格**对照，外加出露格，不是对整个世界穷举。日志中的 regions=6 是检查到的网络区域数量，不能与六个维度混为一谈。

onStarted 中静态检查后移除选定水格，调度邻水 tick；onTick 等 200–2400 游戏刻（参数被夹值）后核验；1200 刻目标约一分钟模拟时间，重负载下墙钟更长。
填水检查以水方块为主，允许被明确标记的露天出露处变 ICE；不会把地下空气任意当作正常结冰。

## 4. 日志字段速查

| 标记/字段 | 意义 |
| --- | --- |
| GEOLAB_LOADED_CODE_SOURCE | 实际加载来源必须指向 JAR，不能只是 build/classes |
| PROFILE_AUDIT_OK | 相应 profile 的样本通过 |
| SEEPAGE_SAMPLE branches | 四主支加交叉的条目数，不等于独立地下河数量 |
| chambers | 接受的扩大尝试数，不是拓扑测量的洞室数 |
| open_routes / covered_routes | 历史字段名，现为两类逻辑 seepage link 的采样数量；不表示明渠还存在 |
| EXPOSURE_SAMPLE | 短段出露水格数、入口/回口坐标；可以用于现场定位 |
| planned_water | 纳入本轮逐格检查的计划水格数 |
| source / flowing | 实际源水/流水数；主动扰动后可能有少量流水 |
| missing | 计划水位实际缺水/被不允许材料取代的数量 |
| intentional_air | 计划 AIR 且仍为空气 |
| air_flooded | 计划空气后来被原版水流进入，未必是错误 |
| ice | 明确允许的露天结冰 |
| under_roof_subcube_water | 顶板下液面不足整格的水格，不是缺水 |
| WORLD_AUDIT_OK | 最终运行门槛完成；仍须确认前面没有 FAILED |

## 5. 客户端检查与保存证据

桌面操作先取得用户授权。用户按实体 Esc 中止自动化时立即停，不换工具绕过。
推荐普通独立开发客户端 `runRegionalClient` 手动新建世界，验证六按钮、当前选择回读、创造模式及固定种子。

`runPackagedClient` 则是**硬编码的 QA 快速入口**：

- 加载 `run-packaged-client/mods` 的 JAR，loadedMods=[]。
- 自动打开 `GeoLab-Seepage-QA`；前置 helper 修改该副本 level.dat。
- 副本必须有 `.geolab-qa-copy` 标记；没有则 helper 拒绝。
- helper 设置世界 GameType 和 allowCommands，不一定覆盖已有玩家记录的模式；进入后实际核对。

准备这个副本时只复制已经关闭的 QA 服务器世界：

```powershell
$Source = Join-Path "$Root\run-packaged-verification" $WorldName
$Target = "$Root\run-packaged-client\saves\GeoLab-Seepage-QA"
if (Test-Path -LiteralPath $Target) { throw 'Existing copy: archive it explicitly first; do not overwrite' }
New-Item -ItemType Directory -Path (Split-Path $Target) -Force | Out-Null
Copy-Item -LiteralPath $Source -Destination $Target -Recurse
New-Item -ItemType File -Path (Join-Path $Target '.geolab-qa-copy') | Out-Null
.\gradlew.bat --no-daemon --no-problems-report $JavaPaths runPackagedClient
```

此命令有副作用：复制存档、创建窗口、修改测试副本配置；不是“只读命令”。不要用用户真实世界作 Source。

游戏内仅在测试世界可用：

```text
/gamemode spectator
/time set noon
/gamerule advance_time false
/weather clear 100000
/tp @s <x> <y> <z> <yaw> <pitch>
/effect give @s minecraft:night_vision infinite 0 true
```

这些命令改变测试玩家/时间/天气，不改变产品默认设定；夜视截图必须标注。F2 保存原生截图，F1 隐藏 UI。把坐标、seed、profile、生成版本、是否夜视、渲染距离一起记下，不只交图片。

`locateQaCavities` 可离线读取关闭的 QA 世界。默认硬编码早期 seepage-r1 世界及坐标范围，不是任何世界的通用探洞器：

```powershell
.\gradlew.bat --no-daemon --no-problems-report `
    '-PinspectPoint=geolab-v2-validation-release,-4170,78,-2081' locateQaCavities
```

只用于对应已有 QA 世界，替换参数为本次实际坐标。读到 ICE 和缺水是不同结论。

## 6. 发布流程与脚本局限

当前发行包：`dist\GeoLab-0.2.0-MC26.2-NeoForge.zip`；RC1 另存。**本轮补文档不重打旧包，不改变旧 SHA。**

`package-release.py` 不是完全通用流水线，它固定读取：

- build/release-validation-final.log；
- run-packaged-verification/mods 中同名 JAR；
- RELEASE_0.2.0_ZH.md、ACCEPTANCE_0.2.0.md 和水检查说明；
- 固定截图路径，并取 packaged-client screenshots 排序后的首张湖图。

它检查版本、Java 25 class 主版本 69、biome 数/生物列表/水 feature、JSON、关键类、成功日志、manifest 与 ZIP 回读；拒绝覆盖已有目标目录。
但**日志与 JAR 没有通过不可伪造的 build id 绑定**，截图“第一张”也不是内容核验。不能复制旧日志或旧截图让新包过关。`package-candidate.py` 还硬编码了旧 seepage-r1 测试记录，不拿来打新版。

下一版正确步骤：

1. 保存改前 JAR/版本/哈希、源码快照，确定此次改动范围。
2. 更新 mod_version 和新版本发布/验收文档；检查旧 run/mods 不混入同 modId 的旧 JAR。
3. build 成功后，在**新世界**运行 packaged 验收，完整日志归档，绑定当次 JAR 哈希。
4. 客户端验收新生成区块，选定正确截图，不按文件排序猜测。
5. 调整 packager 的版本文档与日志输入路径，再执行普通 `python`（不要用 `-O`，脚本依赖 assert）。
6. 核对源 JAR=测试 JAR=ZIP 内 JAR，manifest 每文件哈希一致，ZIP testzip 通过。
7. 写明测试日期、机器环境、已知限制；保留旧产物，不覆盖。

参考命令（先完成上述前提，已有目标会拒绝，属于保护）：

```powershell
python .\tools\package-release.py
Get-FileHash -Algorithm SHA256 "$Root\build\libs\geolab-0.2.0.jar"
Get-FileHash -Algorithm SHA256 "$Root\dist\GeoLab-0.2.0-MC26.2-NeoForge.zip"
```

## 7. 排错表

| 症状 | 首先检查 | 不该怎么做 |
| --- | --- | --- |
| Gradle .lck 拒绝访问 | 权限/沙箱、缓存所属用户 | 换工具偷偷写、全删缓存 |
| downloadAssets 找不到 Java 21 | 本机 21 runtime 路径，$JavaPaths | 将游戏编译目标降为 21 |
| HTML problems-report FileAlreadyExists | 可选报告覆盖问题；用 --no-problems-report 重跑 | 宣称算法编译必然有错 |
| test 未发现测试 | 四 JavaExec 是否挂到 test/check，failOnNoDiscoveredTests | 删除实际测试或只看空 JUnit 报告 |
| helper 编译找不到 MC 包 | sourceSets.test 的 main compile/runtime classpath | 把测试工具挪入生产包 |
| There is no current FML Loader | 离线 helper 初始化了要求游戏上下文的类 | 伪造全局加载器 |
| 验收 60 秒不动 | pause-when-empty-seconds，真实进程/日志 | 未检查状态就重启另一个服务器 |
| WORLD_AUDIT_FAILED 但 BUILD SUCCESSFUL | 游戏线程断言、崩溃报告 | 只按 Gradle 退出码发布 |
| 玩家还是生存/无命令 | 世界配置和已有玩家模式、helper 是否先成功 | 当作地形模组随机改模式 |
| 新水路还是旧明渠 | 是否旧存档/旧区块/旧 JAR | 重调新算法 |
| 无高山水 | profile、regional_seed、biome feature、实际 JAR | 只把 aquifers 打开 |
| 水不满 | 计划 AIR、原版 8/9 高度、流水、实际方块、露天冰 | 全量重灌地下 |
| 山重复但没有接缝 | 局部模板/缺全球拓扑，不是单纯插值错误 | 加更强平滑 |

每次缺陷记录至少含：版本与 JAR SHA、世界是否全新、种子、profile、维度、x/y/z、截图/视角、实际方块状态、预期、复现次数、日志路径。

## 8. 证据保留与安全退出

后台命令必须保留进程/session handle；超时先查同一任务，不重复启动。CLI 控制台可输入 stop 时优先正常退出；游戏客户端先保存退出。
需要终止进程时仅针对已验证命令行/run目录的 QA JVM，不按 java.exe 名称批量杀进程。
历史 runtime audit 含关闭服务器行为，普通游戏由 `geolab.runtimeAudit=false` 避免注册；不要把该 JVM 属性加入用户正常启动参数。
