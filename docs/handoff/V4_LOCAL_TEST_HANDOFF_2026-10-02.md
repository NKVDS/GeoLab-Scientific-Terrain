# GeoLab V4 本地测试与阶段暂停交接（2026-10-02）

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

- 状态：SAFE_STOPPED；按用户要求，代码推送后暂停新增开发，将本地测试交给用户。
- 仓库：[NKVDS/GeoLab-Scientific-Terrain](https://github.com/NKVDS/GeoLab-Scientific-Terrain)，私有仓库，主分支为 `main`。
- 本次代码提交：[151f7e348c26592c4ef655cb375ff7d0e7821521](https://github.com/NKVDS/GeoLab-Scientific-Terrain/commit/151f7e348c26592c4ef655cb375ff7d0e7821521)。
- 代码父提交：`aa803aa892a02109b07987f3a83afa8cab233b89`（流水、出入口与F19批次）。
- 本文和回归记录在代码提交之后以独立文档提交保存；拉取最新 `main` 即包含两者。测试时记录自己实际的完整HEAD，不把版本字符串当作唯一身份。
- 最后代码动作：11个路径快进推送，远端路径blob SHA逐一核对一致；未强推、未改版本、未制作或发布新JAR。
- 当前没有仍在运行或排队的本任务构建、测试、推送或开发进程。此前验证均已结束，不需要终止其他程序。

## 1. 当前实际到哪一步

V4原生米级模块已有共同环境、区域组织、谷地/山地、峰与脊、碎屑、冰斗底面/湖盆/岸、流水/出入口，以及本次古冰沉积与残舌的可调用编译、候选与批准接线。专门内容批次累计涉及45个必做地貌ID，**不等于45组游戏验收通过**。79组的正式双勾选仍为0/79、0/79；它统计整组证据，不能解释为所有代码都没写过。

| 本次ID | 实际新增机制与基本变体 |
| --- | --- |
| S30 岩屑冰川残舌 | 独立碎屑源、受限接收谷、过去冻土蠕动历史；完整、破碎端、局部压实塌陷、供水溪沟再切 |
| S31 冰碛物覆盖 | 薄/片/厚与露底共存；显式连续轮廓最后量化，与堤形分开 |
| S32 冰碛地貌 | 实际侧缘、终端与退缩冰缘约束；断续及多阶段保存 |
| F10 冰川漂砾 | 独立古冰切削库存、冰内搬运、来源岩性代理、最终露出；拒绝普通崩落源改标签 |
| F11 小冰碛残堤/切口 | 父冰缘和保存历史、独立供水切口、下游移交与能力预算 |
| F36 残舌表面 | 真实材料高度的非周期脊槽/前缘；碎端、压实、再切直接改变表面 |

物量、路径、历史和材料改变进入实际事件依赖；压实保留固体借记，切走材料须有当前接收路径，最终材料床重新求解水文。S32“残留中碛来源专门细分”仍为候选；本批没有实现活动冰体或实时地貌演化。

**当前最影响游戏测试的缺口：完整生产PlanSource尚未安装。** `ScientificSpatialPublicationFactory.PlanSource`和工厂接缝存在，但未有完整生产来源安装到`ScientificChunkMapRuntimeBinder.install`。无工厂时binder返回`NOT_CONFIGURED`，revision 4采样仍拒绝没有批准的publication。因此：
- 可以在本地完整编译并运行原生编译/批准/列读取测试。
- 可以检查模组加载和普通世界隔离。
- 不能承诺现在新建科学世界就会自动出现上述全部内容。被阻断时保留日志并登记为生产接入缺口。
- 不以取消守卫、旧V3回退、伪批准或手工摆块替代V4内容验收。完整生产来源是后续正式工作，须在恢复开发时另定范围。

## 2. 版本与共同高程

以下取自本次仓库源码与配置，不要求接手时更新依赖。

| 项目 | 当前固定值 |
| --- | --- |
| Minecraft | Java 26.2 |
| 加载器 | NeoForge 26.2.0.76 |
| 编译工具链 | JDK 25；云端Java17仅用于临时纯逻辑兼容副本 |
| Gradle Wrapper | 9.2.1 |
| ModDevGradle | 2.0.146 |
| mod_id / mod_version | geolab / 0.3.6-playtest.1 |
| V4承载 | 8192格，1米/格；世界Y=-2048..6143 |
| 海平面 | 世界Y=-1024，对应海拔0米 |
| 自然包络 | 世界Y=-1500..4000，对应海拔-476..5024米 |

这次没有版本递增；不同源码构建出来的JAR可能同名。高程是共同包络，不保证当前已生成全球海洋或每类地貌。新内容检查共同环境和自然包络；不能沿用早期文档的海平面Y=0或旧下界。

## 3. Windows拉取与工具链

在一个新目录拉取，避免与历史桌面父仓库、旧模组工程或测试存档混用。私有仓库需要使用有访问权的GitHub账户认证。

```powershell
git clone --branch main https://github.com/NKVDS/GeoLab-Scientific-Terrain.git
Set-Location .\GeoLab-Scientific-Terrain
git branch --show-current
git status --short
git log -2 --oneline
git rev-parse HEAD
git switch -c local-v4-test-20261002
```

核对最近历史包含上面的代码提交及其后的交接提交。若已有本地克隆，先查看其分支与未提交改动，再决定怎样更新；不要用强制重置覆盖自己代码。

使用实际安装的JDK 25目录，下面路径需要按本机调整：

```powershell
$Java25 = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot'
$env:JAVA_HOME = $Java25
$env:Path = "$Java25\bin;$env:Path"
java -version
javac -version
.\gradlew.bat --version
```

确认Java、javac和Gradle工具链为25。首次可能下载Gradle、NeoForge与Minecraft依赖及游戏资源。历史资源下载任务曾另需Java21；只在报错确实要求时提供其实际安装路径，模组目标仍为25。不要把云端兼容副本的集合替换带回仓库。

## 4. 建议的本地验证顺序与命令

先在同一个PowerShell会话创建独立日志目录：

```powershell
$QaDir = Join-Path $PWD ('build\qa-local\' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Force -Path $QaDir | Out-Null
git rev-parse HEAD | Set-Content (Join-Path $QaDir 'commit.txt')
git status --short | Set-Content (Join-Path $QaDir 'worktree.txt')
java -version *>&1 | Set-Content (Join-Path $QaDir 'java.txt')
.\gradlew.bat --version *>&1 | Set-Content (Join-Path $QaDir 'gradle.txt')
```

### A. 完整主源码与测试源码类型编译

```powershell
.\gradlew.bat --no-daemon --console=plain compileJava compileTestJava *>&1 |
    Tee-Object -FilePath (Join-Path $QaDir 'compile.log')
if ($LASTEXITCODE -ne 0) { throw '源码编译失败，先处理第一个真实编译错误' }
```

这是本地第一优先：云端原始源码只做过语法解析，不能代替Minecraft/NeoForge类路径下的Java25类型编译。

### B. 八个内容/共同环境批次

```powershell
$NativeTasks = @(
    'verifyNativeMetreAncientIceBatch',
    'verifyNativeMetreFluvialBatch',
    'verifyNativeMetreLakeBatch',
    'verifyNativeMetreRegionalOrganisation',
    'verifyNativeMetreRegionalEnvironment',
    'verifyNativeMetrePeakRidgeBatch',
    'verifyNativeMetreDebrisBatch',
    'verifyNativeMetreMountainBatch'
)
& .\gradlew.bat --no-daemon --console=plain @NativeTasks *>&1 |
    Tee-Object -FilePath (Join-Path $QaDir 'native-batches.log')
if ($LASTEXITCODE -ne 0) { throw '原生批次回归失败，保留完整日志' }
```

这些任务名均已从`build.gradle`核对。当前新品内容任务没有全部挂入`check`；只跑`build`不能声称八批都跑过。测试中的`synthetic=true`或`actual_chunks=false`是证据边界，成功不等于游戏已经生成。

### C. 其余十三组：完整复跑云端21组范围

```powershell
$ContractTasks = @(
    'verifyMetreCatchmentMaskedCompiler',
    'verifyNativeMetreTerrainIntegration',
    'verifyMetreValleyPrototype',
    'verifyMetreCatchmentCompiler',
    'verifyMetreCatchmentDiscovery',
    'verifySpatialMetrePlanCompiler',
    'verifyNativeMetreColumnSource',
    'verifyApprovedMetreCatalogue',
    'verifyMetreSummitTopology',
    'verifyStagedMetrePatch',
    'verifyMetreHydrology',
    'verifyStaticBasins',
    'verifyBlockWaterRealization'
)
& .\gradlew.bat --no-daemon --console=plain @ContractTasks *>&1 |
    Tee-Object -FilePath (Join-Path $QaDir 'contracts.log')
if ($LASTEXITCODE -ne 0) { throw '核心合同回归失败，保留完整日志' }
```

### D. 完整检查、构建与JAR身份

```powershell
.\gradlew.bat --no-daemon --console=plain check build *>&1 |
    Tee-Object -FilePath (Join-Path $QaDir 'full-build.log')
if ($LASTEXITCODE -ne 0) { throw '完整构建或检查失败，不使用失败产物继续验收' }
Get-ChildItem .\build\libs\*.jar
Get-FileHash .\build\libs\geolab-0.3.6-playtest.1.jar -Algorithm SHA256 |
    Format-List | Out-String | Set-Content (Join-Path $QaDir 'jar-sha256.txt')
```

在独立PCL2测试实例使用MC26.2、NeoForge26.2.0.76和Java25，放入刚刚成功构建的主JAR。核对旧GeoLab包未同时加载，记录实际文件名与SHA-256。完整`check`含较多历史合同检查，可能比定向八批耗时长；失败先定位当前报错，不通过换依赖或跳过守卫掩盖它。

开发启动可用仓库的`runClient`或`runRegionalClient`任务；它加载开发类，不能取代实际主JAR加载测试。`runPackagedClient`带历史快速入世界参数，首次本地测试优先使用独立PCL2实例。游戏使用新世界，旧存档迁移不在本阶段范围。

## 5. 大量测试应覆盖什么

| 层次 | 建议检查 | 证据或当前限制 |
| --- | --- | --- |
| 环境/加载 | JDK、映射/API类型编译、Mixin、资源/codec、实际JAR加载 | 完整日志、JAR哈希、加载器版本；云端未验收 |
| 普通世界对照 | 创建、生成、移动/碰撞、光照、保存重开；普通世界身份隔离 | 使用独立新世界；异常不能笼统归因于8192 |
| 科学入口 | 当前生产工厂未安装时，阻断状态及明确错误；无旧V3回退 | 当前预期存在的接入缺口，不能算新地貌运行成功 |
| 原生形体/高程 | 正负Y、共同海平面、自然包络、非周期轮廓、脊槽/前缘、变体和缺席对照 | 先依托上面的原生测试；生产接通后补真实坐标、断面和截图 |
| 古冰沉积 | 冰期嵌套、错冰期/错冰缘拒绝、逐列实际源量、搬运越过局部基岩起伏、覆盖露底、漂砾露出 | 检查来源和路径，不只检查外形标签 |
| 残舌重改 | 冻土蠕动历史、实际谷侧/坡向；压实不丢固体、不抬高；真正前端破碎；有水切、无水不切 | 超库存、超含冰预算、闭洼/逆坡接收、能力不足均应拒绝 |
| 水/材料 | 同一最终材料床、切削前诊断身份、最终水文重算、沉积/移交守恒 | 旧床水文和重复记账应失败 |
| 选取/读取 | 有限空间3:2、候选完整支持、种子/批准指纹；撤销后立即阻断列读取 | 当前合成有限域通过，不能外推全域生产覆盖 |
| 高世界运行 | 上下界、负Y及跨section的存档/重开、网络、光照、碰撞、渲染、区块接缝 | 通用承载证据与地貌专属证据分别记录；生产来源接通后才能整体验收 |
| 性能/稳定 | 多种子、区块生成耗时、堆内存/GC、重开可复现；调查窗口、halo及工作预算 | 先保留冻结预算；超预算拒绝是测试结果，不直接扩大上限掩盖问题 |

规模由小窗口扩大到513×513和区域公里级调查，留意逐米内存及完整halo支持。现有区域合成调查读过1,006,009个样本；这不是已测的游戏FPS或全世界性能。较复杂的回水、湿盆越坎移沙、全域历史/供料、自动岩性与冻结过程参数仍非本批完整实现。

`/geolab list`可查看已有命令目标，但并非每个新增地貌都有专门目录目标；无法定位某个新ID不直接等于其编译器没有实现。当前科学入口无批准时，目录也会明确拒绝。

每条问题至少保留：实际HEAD及本地改动、Java/NeoForge版本、JAR SHA-256、种子/配方、维度与坐标、触发步骤、预期与实际、完整日志/崩溃报告；形体问题附截图或截面。79组只在本行完整正反例及同包证据成立后改勾选。

## 6. 云端已经做过的验证

- 84个纯Java输入，在Java17临时兼容副本中编译；只替换既有Java21+集合API，原仓库目标为Java25。
- 最后一轮21组纯逻辑回归全部退出0；新增古冰/残舌组6,525断言。
- 本批7个原始Java文件语法解析通过（未做完整类型解析）。
- 本批11路径补丁从精确远端父基线应用，逐字节一致；推送后11个远端路径blob SHA核对一致。
- 原始输出见[21组纯逻辑回归记录](V4_PURE_REGRESSION_2026-10-02.txt)。日志中的合成地形、占据列及有限批准不是Minecraft运行地块。
- 未在云端运行Java25/NeoForge全构建、实际客户端/服务器、主JAR安装、79组验收或版本发布。历史构建和历史包哈希不能继承到本次源码。

## 7. 读哪些文件与恢复顺序

| 入口 | 用途 |
| --- | --- |
| [唯一总账](../implementation/STATUS_0.3.0.md) | 最新暂停状态、已推送批次和历史证据 |
| [79组双勾清单](../implementation/PHASE1_BARE_ROCK_CHECKLIST.md) | 每个必做ID、候选及后续项；未勾不代表未写代码 |
| [本批逐项说明](../implementation/NATIVE_METRE_ANCIENT_ICE_BATCH_2026-10-02.md) | 六项变体、文件改动、科学主来源和代理简化边界 |
| [流水批次](../implementation/NATIVE_METRE_FLUVIAL_BATCH_2026-10-02.md) | 出入口、沟床/跌水、F19和水沙约束 |
| [湖盆/岸批次](../implementation/NATIVE_METRE_LAKE_BASIN_BATCH_2026-10-01.md) | 冰斗底面、湖盆/岸及所纳入候选 |
| [区域组织](../implementation/NATIVE_METRE_REGIONAL_ORGANISATION_2026-10-01.md) / [共同环境](../implementation/NATIVE_METRE_REGIONAL_ENVIRONMENT_2026-10-01.md) | 冻结环境、逐米调查、实际mask和事件DAG |
| [高度决定](../implementation/V4_VERTICAL_DATUM_DECISION_2026-10-01.md) | 8192固定承载、海平面、自然与建造余量 |

新增主类在`src/main/java/com/geolab/worldgen/metre/`：
`MetreDepositProfiles`、`MetreAncientIceHistory`、`MetreInheritedDepositCompiler`、
`MetreRelictTongueCompiler`、`MetreDepositReworking`；
事件在`MetreGenerationEvents`，定向夹具在`NativeMetreAncientIceBatchTest`。
生产接缝见`ScientificSpatialPublicationFactory`、`ScientificChunkMapRuntimeBinder`、
`ScientificPublicationBootstrap`和`ScientificGenerationBridge`。

旧README及旧handoff含历史日期、电脑绝对路径和过时状态；以本交接及总账顶部为当前入口。远端`main`是本地测试基线，云端临时工作区的合成Git快照不是上游提交历史；本地请直接克隆仓库。

**恢复的第一个动作**：在本地固定测试分支和HEAD，按4.A运行`compileJava compileTestJava`并保留日志；之后执行八批及十三组回归。发现问题先按相同HEAD复现并报告。大量测试结束后，再由用户决定修复范围、生产PlanSource接入和下一批内容；当前暂停不自动启动新工作或发布。

