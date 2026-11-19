# GeoLab 科学地表与地下材料改造：本地测试与代理交接

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

日期：2026-10-06。本文面向第一次接触项目的人或代理；不需要先读聊天记录。**现在接手的任务是验证已实现的新材料路线，定位实际游戏缺陷并形成证据，而不是重新开发整个世界。**

## 1. 三分钟了解项目和当前状态

GeoLab 是 Minecraft Java 26.2 / NeoForge 的科学教学地形模组。本期只开发“高寒 → 高山 → 裸岩”专题：山地、古冰蚀、碎屑、流水与小湖等共享上级区域架构。用户要求地形和材料具有可检查的现实成因，不接受纯粹好看的随机噪声或随机换石头。

此前旧 V4/全球自然模型的完整生产历史长期被预算和历史闭合门槛阻断。用户要求先在所选专题内组合局部检查器，继承上级环境、方向和物量约束，不把完整全球构造历史作为每个小湖的前置。由此建立了独立的区域 V1/V2/V3 路线；本轮在该基础上增加**独立的科学材料实验 v2**。历史路线留在仓库内，因此看到“V4”或同一个版本号不能判断正在测哪条路线。

本轮材料改造已经完成代码交付和正式自动门禁，全部使用原版方块。母岩具有三维单元、形成事件、层序/岩体几何、热/结构依据和物性；侵蚀读取实际切到的岩石，搬运沉积消耗实际料源，再重算最终湖床、坝体、降水和雪层。它不是把地下统一换成花岗岩或安山岩。

**完成边界：前五批代码与正式门禁已通过；第六批代码、耦合和正式门禁已通过，但其实际游戏验收尚未完成，整批及整个改造不能登记为整体验收完成。**没有新增本期客户端、流体/重力 tick、完整世界保存重开或性能验收。79 组的整组游戏证据仍为 0/79，不能用这次基础改造替它们打勾；这也不表示 79 组都没有代码。

## 2. 唯一实际分支、仓库和经过验证的版本

| 项目 | 本次实际值 |
| --- | --- |
| 仓库 | https://github.com/NKVDS/GeoLab-Scientific-Terrain |
| 使用中的分支 | `codex/79-groups-first-batch-20261005` |
| 本文编写前已读回的分支头 | `b69302fe4fe0af0768f25c7fe85c59db458e702e`，材料交付记录提交 |
| 完整正式 CI 通过的代码提交 | `f241965951fb56951bab63b01162d8ee5038b44b` |
| 成功的工作流 | [Regional water contracts / 37463649237](https://github.com/NKVDS/GeoLab-Scientific-Terrain/actions/runs/37463649237)，job `112269153906` |
| 本轮产品版本字符串 | `0.3.8-playtest.1`；它沿用现有版本号，必须另外记录 Git SHA 和 JAR SHA-256 |
| 新材料模型 ID | `v4-regional-alpine-geological-materials-1m-experiment-v2` |
| 当前地质配方指纹版本 | `regional-geological-materials-experiment-v7` |

本文及首页的发布提交会使分支头继续前进；**最终拿到的交接提交应以本地 `git rev-parse HEAD` 和远端分支为准**，不要把表中的编写前分支头当成要求回退的目标。自上述成功代码提交至本文交付，后续提交只更新文档/证据，生产源码、资源和构建脚本保持相同。后续代理若改代码，要重新取得其自己的验证记录。

`codex/v4-natural-rebuild-20261005` 是历史来源分支，`main` 也不是本次交付分支。2026-10-05 自然重建文档、旧 0.2.x/0.3.x 分发包和旧交接中的“当前/最新”都属于当时的历史语境。

### 本地取得分支

首次克隆（私有仓库需要已有的 GitHub 访问权限）：

```powershell
git clone --branch codex/79-groups-first-batch-20261005 --single-branch https://github.com/NKVDS/GeoLab-Scientific-Terrain.git GeoLab-Scientific-Terrain
cd GeoLab-Scientific-Terrain
git status --short --branch
git rev-parse HEAD
```

已有工作树：

```powershell
git rev-parse --show-toplevel
git status --short --branch
git fetch origin
git switch codex/79-groups-first-batch-20261005
git pull --ff-only origin codex/79-groups-first-batch-20261005
git rev-parse HEAD
git rev-parse origin/codex/79-groups-first-batch-20261005
```

如果尚无本地分支，在 fetch 后用 `git switch --track origin/codex/79-groups-first-batch-20261005`。若有未提交改动、分支分歧或切换失败，先检查并保存实际改动，不执行强制重置、清理或强推。

## 3. 阅读顺序和需求权威

1. **本文**：当前身份、代码交付、可复现测试入口和实际游戏待办。
2. [已批准的科学材料方案](../implementation/SCIENTIFIC_SURFACE_SUBSURFACE_MATERIALS_PLAN_2026-10-06.md)：需求、六批范围、科学来源和验收要求。
3. [材料实施记录](../implementation/MATERIALS_IMPLEMENTATION_2026-10-06.md)：实际参数、每批进展、失败及修正过程。
4. [第六批正式证据](../implementation/evidence/2026-10-06-materials-batch6-java25.txt)及[首次真实 section 检查点](../implementation/evidence/2026-10-06-materials-batch6-section-checkpoint.txt)：成功与失败分别保留。
5. [此前区域湖泊交接](HANDOFF_REGIONAL_ALPINE_LAKES_2026-10-06.md)：父水账、实际接收、完整物理域及旧 V3 的背景；其“下一批材料”已由本轮实现更新。
6. [79 组清单](../implementation/PHASE1_BARE_ROCK_CHECKLIST.md)：长期内容范围和逐组证据；历史包的阻断不能覆盖本轮通过的区域模型门禁，也不能反过来继承旧包游戏证据。

判断实现事实时，以**对应提交的源码、资源、构建脚本及同版本实际证据**为准。批准方案表示应达到的目标，不表示每项都已验收；历史说明不能覆盖新结果。发现矛盾要写明是哪条路线、哪次提交、哪个验收层级，不能用“所有测试已通过”消除差异。

### 用户已经确定的约束

- 全部采用原版方块，尽量绝不注册新方块；原版不足时明确代理语义，不能虚构精确矿物/岩石表达。
- 1 方块 = 1 米，8192 垂向承载固定。本源码的实际合同是 `Y=-2048..6143`，海平面 `Y=-1024`，自然地表包络 `Y=-1500..4000`；不能沿用旧说明中的 -64，也不能擅自改海平面为 0。
- 检查器负责本地科学性以及与上级地形/气候/方向/预算相容。高寒高山裸岩专题只运行相关组合；没有侵入事件的地方不强查岩浆冷却史，也不能在沙漠父域里凭局部条件凭空生成高寒地貌。
- 世界层将来再组合各专题检查器并审核跨区，常见与罕见约 3:2 是可浮动的展示软目标，不是每个局部域或岩石颜色的硬配额。
- 用户关闭模块的选择须保留。科学豁免与“不科学”提醒弹窗是已记录的后续需求，本轮未实现；不要静默开回用户禁用内容，也不要把现有失败改成通用豁免。
- 长期主界面目标是左侧“气候区 → 地形区 → 具体表面/专题”的三级列表，复选框移到单独二级设置页面。目前只开放高寒/高山/裸岩。本轮只加了实验材料入口，**尚未完成这次完整界面改造**。
- 实际科学关系优先：未知条件返回 UNKNOWN/撤回候选，不补造料源、热源、水量或历史；不能为了能出图而跳过批准、降低断言或换掉失败的固定场景。
- 此前已授权按材料六批持续实施并逐批验证推送。本次是在代码交付后提供本地测试交接；未授权部署到用户现有实例、覆盖存档或把实验包宣布为正式发布。

## 4. 现在的代码究竟实现了什么

| 批次 | 交付内容 | 不能扩大解释的边界 |
| --- | --- | --- |
| 1 | 完整三维母岩、有限层序/岩脉、地质材料身份、批准列及原版落块 | 不是整个世界的构造/地幔演化 |
| 2 | 实际侵蚀不整合、可逆褶皱、断层位移/损伤及独立区域变质背景 | 不是完整构造力学或变质矿物反应求解 |
| 3 | 分期岩脉、岩床、有限球形岩株、共享有限岩浆与显热扩散 | 未实现围岩同化、捕获、潜热或流体反应 |
| 4 | 独立古地表、分期玄武质熔岩、热灰流/冷降灰、实际冷却和后期埋藏 | 静态有限铺展；不生成现今 LAVA，不代表活动火山 |
| 5 | 实际移除原岩、扣孔隙的颗粒信用、四档粒级、原岩端元额度、有限风化及前期雪水 | 不是按收料需求生成物料；不是厚有机土或完整古后冰期风化 |
| 6 | 分层侵蚀耗功、实际材料汇流、最终雪层、坝体与三维湖底导水、父水预算、配置兼容和真实 MC section 回归 | 游戏/存档/流体/重力/性能仍待验收 |

同一真实单元可以共享原版方块，但语义、历史、密度、孔隙、导水、抗蚀与结构仍独立。当前典型代理：砂质层→砂岩，泥质层→石头，碳酸盐/大理岩代理→方解石，片岩代理→深板岩，花岗质侵入体→花岗岩，古玄武质流→玄武岩，流底角砾→圆石，固结灰层→凝灰岩。原版深板岩不按固定 Y=0 以下统一铺设；石英岩等代理也不冒称原版有专属岩性方块。

`GeologicalMaterial.Lithology` 中注册/声明的类型不等于当前模板已经具备其全部成因生产实例。特别是黑曜石、所有中性/酸性喷出、精确变质矿物组合，不能只因枚举存在就登记已完成。

沉积表达按实际来源与粒级分配：砂/砂砾/矿物基质代理/原岩漂砾等。粗土代理不声称是富有机质土；实际黏土矿物未知时不能把来源端元直接当成现有黏土。完整原岩漂砾保留其单元，质量采用该单元的实际颗粒密度；混合碎屑才使用混合密度。

### 最容易被误改的科学与工程边界

- 地质历史来自绝对 4096 米索引，不能按 chunk 或发布域重新抽材质。区域发布支持域为 2048×1024 米，包含完整 512 米物理过程域；物理对象和来源不能被记账条带剪碎后重复领料。
- 移除体积先扣实际孔隙，再按明确粒级产率和原岩单元核对。向下取整的零头是储备；分配的取整安全余量最多 1m³/粒级或单元，不是新信用。不足时撤回整笔提案并恢复库存，余料走已有可核查外送。
- 同一岩层的不同风化状态须按单元 ID 汇总库存，纯漂砾端元只借记一次。不能按状态记录数量重复花钱，也不能把少量花岗岩来源当成全体漂砾来源。
- 古冰侵蚀和其直接继承料源读取晚期出露风化前的原岩；今天的冻融不能反向改变数万年前的取料。
- 表层风化是有限先存出露年代理，须有实际湿裂隙和冻后融；一直很冷或无水时不自动弱化。它不制造新黏土、孔隙或颗粒。
- 季节雪使用与当前雨分开的前期 180 日水输入，冻结每列 1 字节层数并绑定最终矿物面。1–7 层雪厚度为层数/8 米，占据一个体素不等于 1m³ 雪。低温但孔隙未饱和不强生地下冰；未实现现代活动冰川或实时季节演化。
- 湖坝读取实际沉积导水证据；湖底采用有限三维规定 Darcy 路径，穿过实际沉积/母岩再接到实际当地接收端。它不是完整含水层或地下水位 PDE。父预算、降水独占、最终水床与接收身份仍须闭合；跨区缺失接收依赖保持 UNKNOWN。
- 材料汇流及部分热、结构、粒级参数是明确未校准的教学代理。参数单位正确和账闭合不等于已经野外校准，也不等于坝体长期管涌稳定性认证。
- NOISE/SURFACE 写入仍受批准、租约和精确冲突检查。只能接受已批准目标或允许的精确 STONE 占位；不能放宽成“任意自然方块都可覆盖”。

## 5. 代码地图：从配置追到实际方块

下列路径都相对于仓库根目录，不依赖原代理的临时目录。

| 要解决的问题 | 先读的路径/符号 |
| --- | --- |
| 选了哪个模型，保存配置是否串线 | `src/main/java/com/geolab/worldgen/ScientificGenerationOptions.java`，`isRegionalAlpineMaterials / decode / fromProfile` |
| GUI 入口和模块设置如何保留模型 | `client/ScientificTerrainPresetScreen.java`，`client/model/ScientificTerrainSelectionModel.java`，`client/GeoLabClientEvents.java` |
| 世界 profile 如何选择生成器 | `worldgen/ScientificSpatialPublicationFactory.java`，`resolve / bindRegions`；`worldgen/ScientificGenerationBridge.java` |
| 区域材料的干/湿生产路由 | `worldgen/natural/RegionalAlpinePlanSource.java`、`RegionalMaterialsPlanSource.java`、`RegionalLakePlanSource.java` |
| 共用地形/气候与三维地质 | `worldgen/geology/GeologicalEnvironment.java`、`GeologicalField.java`、`GeologicalHistory.java`、`GeologicalMaterial.java` |
| 层序、形变、变质与古喷出 | `GeologicalFrame.java`、`RegionalMetamorphism.java`、`PaleoVolcanicSection.java`、`GeologicalRayCompiler.java` |
| 出露风化、实际料源、分配与粒级 | `SurfaceWeathering.java`、`SourcedRockInventory.java`、`SedimentAllocation.java`、`SedimentMaterial.java` |
| 侵蚀功、材料汇流和季节雪 | `GeologicalErosion.java`、`MaterialRunoff.java`、`CryosphereMaterial.java`、`SeasonalSurfaceCover.java` |
| 材料账、最终水床和接收 | `worldgen/metre/SpatialMetreMaterialLedger.java`；`worldgen/natural/RegionalMaterialClosure.java`、`RegionalLakeClosure.java`、`GeologicalHydraulics.java` |
| 科学/上级约束审核 | `worldgen/geology/GeologicalChecks.java`；`worldgen/natural/RegionalChecks.java`、`RegionalTerrainValidator.java` |
| 批准列、快照与实际落块 | `worldgen/metre/NativeMetreColumnSource.java`、`ChunkColumnSnapshot.java`、`NativeSnowBlockWriter.java`；`worldgen/NativeRockBlockStates.java`、`AlpineSurfaceFeature.java`；`mixin/ScientificNativeChunkFillMixin.java` |
| 8192 准入、旧世界隔离与保存身份 | `worldgen/height/TallWorldSpec.java`、`TallWorldProductionAdmission.java`、`TallWorldEngineGate.java`、`TallWorldRuntimeGate.java` |
| 真实 MC section QA | `src/materialsQa/java/com/geolab/qa/materials/`、`build.gradle` 的 `verifyMinecraftSectionStorage` |
| 整域固定场景联测 | `src/test/java/com/geolab/worldgen/geology/RegionalGeologicalCouplingTest.java` |
| 自动门禁的准确任务清单 | `.github/workflows/regional-water.yml` |

表内省略 `src/main/java/com/geolab/` 前缀的 Java 路径均位于该目录。链路是：**配置 model/profile → 对应区域 source → 共用环境/地史 → 实际侵蚀与颗粒库存 → 沉积/雪/水床重编译 → 局部与父约束审核 → 冻结批准与原生列 → NOISE/SURFACE 方块写入**。先确认身份，再追中间结果和实际方块，不能在最后渲染步骤随意换一种石头。

## 6. 构建和正式自动验证

### 环境与产物

固定依赖：Java 25，Minecraft 26.2，NeoForge 26.2.0.76，Gradle wrapper 9.2.1，ModDevGradle 2.0.146。以 `gradle.properties`、`build.gradle` 和 wrapper 为准，不需要先升级版本；不要用 Java 17 临时兼容副本替代正式验证。

Windows/PowerShell 在仓库根目录：

```powershell
java -version
.\gradlew.bat --version
.\gradlew.bat --no-daemon compileJava compileTestJava jar
Get-FileHash .\build\libs\geolab-0.3.8-playtest.1.jar -Algorithm SHA256
```

普通产品包是 `build/libs/geolab-0.3.8-playtest.1.jar`。`dist/` 的旧包没有因本轮源码推送自动更新，不能直接拿旧分发包测试新材质。产品仍用旧版本字符串，所以本地记录必须包含 Git SHA、JAR SHA-256、MC/NeoForge/Java 版本和启动实例。

QA 包是 `build/qa-harness/geolab-materials-qa-1.jar` 或旧 tall QA 包；**不要把这些伴随包装入正常试玩实例**。材料 QA 会在加载完成后测试独立 section 并主动退出，不是可玩模组。普通产品 JAR 不包含 QA 源码集。

### 严格复现本轮工作流

先执行正式 NeoForge 引导的区块存储门禁：

```powershell
.\gradlew.bat --no-daemon compileJava compileTestJava verifyMinecraftSectionStorage
```

再执行与成功工作流相同的区域和材料任务：

```powershell
.\gradlew.bat --no-daemon compileJava compileTestJava verifyScientificGenerationOptions verifyGeologicalCrossSection verifyGeologicalStructure verifyIntrusiveSystem verifyPaleoVolcanicSection verifyScientificSedimentMaterial verifySurfaceMaterialPhysics verifySeasonalSurfaceCover verifyMaterialPhysicalCoupling verifyRegionalGeologicalCoupling verifyGeologicalSectionWrite verifyRegionalGeologicalPublication verifyScientificNativeChunkFill verifyRegionalTerrainAdmission verifyRegionalPublicationRouting verifyRegionalWaterContracts verifyRegionalLakeContracts verifyNativeMetreLakeBatch verifyNativeMetreAncientIceBatch verifyMetreHydrology verifyRegionalAlpineNative verifyRegionalAlpineRiverOnly verifyRegionalAlpineDryV2 jar
```

这两条是 **Regional water contracts 指定门禁**，不是整仓库 `check` 的所有门槛，也不是全世界生产或图形客户端验收。全局自然历史的生产门槛仍有独立未完成项，不能因本轮区域路线通过就宣布它通过，更不能删掉旧门槛使 `check` 变绿。

Linux 可用 `./gradlew` 替代 Windows wrapper；正式 CI 用 `java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain` 调用同一 wrapper。首次运行需要下载 Gradle/NeoForge/Minecraft 开发依赖，下载失败属于环境问题，要保留具体原因。

区块门禁日志在 `run-materials-section-verification/logs/latest.log`，预期同时出现 `MC_SECTION_STORAGE_OK` 和带当前产品 SHA 的 `GEOLAB_MATERIALS_SECTION_LAUNCH_OK`。旧日志会保留为 `.prior`，不能拿它当本次通过。不要以普通 JavaExec 直接调用 Blocks/SharedConstants；正式 NeoForge/FML 引导是这次修复的必要部分。

### 已有成功证据具体意味着什么

| 门禁 | 已核对的成功结果 | 证据层级 |
| --- | --- | --- |
| 地质剖面/结构/侵入/古喷出 | 29275 / 41013 / 142962 / 101296 项检查 | 纯模型与独立几何/账核对 |
| 颗粒、粒级、同单元多状态与密度 | 116 项；57600m³ 移除占据、56817m³ 整数颗粒信用 | 来源/库存模型 |
| 表层物性、冻结季节雪、物性侵蚀/汇流 | 33 / 14 / 7 项 | 静态物性与水量模型 |
| 整域材料—水文联测 | 种子 73，区域(0,0)，8 域、23 沉积体、6 湖，48 项断言 | 实际生产 source 和批准列；`actual_game=false` |
| 真实 MC 存储 | 8201 项，2 种母岩，1–7 层雪，实际 LevelChunkSection / BlockState / palette codec 恢复 | 正式产品+隔离 FML 引导；`world_started=false` |
| 旧路线合同 | 区域水文/湖泊/古冰、禁用组合、工厂路由与批准列门禁成功 | 对应合同/夹具，不是旧/新存档完整重开 |
| 配置兼容 | global、区域 V1/V2/V3、材料实验 v2 往返；实验 v1 拒绝静默迁移 | 序列化与工厂身份 |

本次 CI 产品 SHA-256：
`e8c894eaddedf7eb4f7604ce1619932d88d8948667369a92ea8c5beed46b3567`。
这是**该 CI 产物**的身份；本地重新构建要计算自己的 SHA，若不一致，先检查构建内容/环境，不允许把 CI 日志冒充本地 JAR 的游戏证据。CI artifact 留存 7 天，源码和摘录证据持久在仓库内；无需等待旧 artifact 才能本地构建。

## 7. 本地实际游戏测试：正确入口和可复现场景

### 7.1 安装/启动

用独立测试实例运行 Minecraft 26.2 + NeoForge 26.2.0.76 + 本次新编译的普通产品 JAR。使用现有 PCL2 等启动器时，让接手者确认实际 Java 25 和实例 `mods` 中的产品哈希；不要覆盖用户正在使用的正式实例或现有存档。开发者也可用 `.\gradlew.bat --no-daemon runClient` 启动源码开发客户端，但这种结果应标为开发环境，不能冒充打包产品验收。

新建世界，世界类型选择翻译名**“科学的区域地形”**（预设 ID `geolab:scientific_region_terrain`），进入其自定义配置页，**显式选择“科学材质（实验）”**并完成配置，再创建新世界。只选“高寒高山裸岩”走旧区域 V3；直接保留预设 JSON 的默认 profile 也不等于选了新材料模型。不要在已有世界里改 model/profile 或 height。

启动日志应出现 `Selected scientific terrain model=...`，其中 model 必须为：
`v4-regional-alpine-geological-materials-1m-experiment-v2`。
同时保存 optionsFingerprint/profile 和种子。找不到这条或创建被拒绝，要检查具体选择及准入日志，不凭画面推断模型身份。

8192 平台沿用已有 `TallWorldProductionAdmission` 的 r22 引擎能力报告，当前指纹相符时提供 H1b 能力；它**不认证这轮新材料的客户端和存档结果**。材料入口依旧执行平台、世界身份及生成器准入。若显示“当前游戏环境暂时无法创建此地形”，记录实际产品、settings、missing capabilities 等原因，不能让门禁直接返回 true。现有 tall QA 的豁免伴随包和旧 init 脚本不是本轮材料验收的替代入口。

### 7.2 建议先测的两个场景

**A：与正式模型联测尽量相同的固定场景。**新材料模型，种子 `73`，只选 `ANCIENT_ICE / DEBRIS / LAKES / FLUVIAL`，不设置私有参数/变体。这是 `RegionalGeologicalCouplingTest` 的实际组合；它有 8 域/23 沉积体/6 湖的模型证据。区域 key(0,0) 的真实范围是：
`X=-1024..1023`，`Z=-512..511`（2048×1024 米）。
“区域(0,0)”不是从世界坐标(0,0)开始向正方向扩张。邻发布域边界在 X=1024、Z=512；内部 512 米物理域、16 米 chunk 和 4096 米地质索引各有不同边界，不能混用。

这些数量不是已观测游戏方块，也不是任何配置或任何种子都必须生成同样数量的承诺。必须在实际世界验证 source→批准→方块的桥。默认全模块场景与该固定组合分开记，不能把两者日志混在一起。

**B：完整菜单默认模块及四种地质背景。**保持新材料模型，使用 `73、74、75、76` 分别新建世界；当前 `GeologicalField.modeForSeed` 按 `floorMod(seed,4)` 选择：73 区域变质，74 古喷出，75 多期侵入，76 沉积结构。这是当前公开模板选择，非真实世界的频率校准。记录每个世界的实际 profile/设置和观测坐标；某处是否露头还取决于实际剥蚀和地形，不能要求每个出生点都看到所有单元。

另做一次可选过程全部关闭的材料场景，核对仍有地质母岩、没有偷开水体或沉积过程；用户禁用提示弹窗还没实现，勿将其缺失误判为本轮回归。

### 7.3 需要补齐的实际验收矩阵

| 项目 | 实际操作/需要保存的观察 | 当前证据缺口 |
| --- | --- | --- |
| 地表与岩壁 | 对露头截图并读实际方块；确认连续岩体，不是均匀石头或 chunk 换皮 | 未取得本轮客户端回执 |
| 地下剖面 | 同一位置沿 X 和 Z 两个方向观察剖面，关联单元、层界、切穿/覆盖关系与形成事件 | 尚无本期实际剖面图/方块清单 |
| 地质实例 | 沉积、变质、侵入、古喷出、来源覆盖与雪层；条件性特征要记录保留/侵蚀/低于分辨率状态 | 不能只靠模型测试登记可见特征 |
| 接缝/负坐标 | 邻 chunk、邻发布域、负 X/Z 及负 Y；同一岩体和批准/水床身份不能跳变或截断 | 纯回归已有部分核对，游戏层未取得 |
| 湖床/坝体/流水 | 读取实际底质和坝体，与最终水位、接收及材料指纹对应；等待实际原版 fluid tick | 模型静态闭合不能替代流体运行 |
| 砂/砂砾/雪 | 在实际承托和局部邻更新后观察重力、雪层状态和水雪相斥 | 尚无真实 tick/承托稳定证据 |
| 玩家修改保护 | 在测试世界改动已生成内容，重载/请求相邻区域后检查原位置；分清本来就会坍落的重力块 | 夹具冲突拒绝不能替代玩家实测 |
| 保存与重开 | 同一 JAR、同一世界正常退出后重开；比较坐标、blockstate、层数、母岩/沉积/水体及模型身份 | palette codec 测试不等于完整存档重开 |
| 普通/旧路线隔离 | 独立新普通世界和旧路线测试；旧实验 v1 用原构建备份处理，不迁移到 v2 | 序列化测试通过，仍缺本轮游戏回执 |
| 性能 | 首次规划、重复/邻区读取、内存峰值、每列区间数量与并发稳定；记录视距/机器/JAR | 未测实际客户端性能，不填猜测值 |

请先建立不可混淆的最小证据，再扩大跑图。截图能说明外貌但不能代替方块和身份核对；有关系数据却看不到的亚米尺度接触边，不登记为“玩家已经能看到”。正常流体/重力导致变动时要保留更新前后状态，先判断批准静态形态与原版运行之间的问题，不凭截图立即放宽科学账。

## 8. 失败时从哪里查，以及接下来怎么推进

先确认 `Git SHA → 产品 SHA → model/profile → seed → coordinates → stage`。保存测试实例 `logs/latest.log`、`crash-reports/` 中本次异常（如果产生）、实际输出和对应截图。编译失败和世界创建失败分别记录；程序退出码为 0 也不能覆盖日志中的失败。

| 症状 | 优先排查 | 禁止的“修复” |
| --- | --- | --- |
| 页面无实验按钮/选了也全走旧路线 | 是否旧 JAR、重复产品包、正确预设；`ScientificTerrainSelectionModel` 与实际 profile 日志 | 改默认世界 profile 或给旧存档静默迁移 |
| 创建前准入拒绝 | 世界预设/height/recipe 指纹、能力、definitions 和具体 missing | QA 豁免、关闭隔离或通用放行 |
| 区域计划 UNKNOWN 或候选被撤回 | `RegionalChecks`、source/grain debit、最终床/降水独占/接收依赖，完整 withheld 原因 | 放松库存、水账、上级边界或改失败种子 |
| NOISE/SURFACE 落块冲突 | 实际批准列、精确 blockstate、写入阶段/租约、STONE 占位与玩家修改 | 扩大成任意“自然块”可覆写 |
| 模型通过但游戏不一致 | 沿源→冻结批准→snapshot→实际写入逐段比较；核对真实方块更新 | 用纯模型或老 JAR 的通过日志结案 |
| `verifyMinecraftSectionStorage` 失败 | 本次 FML 引导、独立 QA 包、当前产品 SHA 和新日志；不得混入 test 输出产生 split package | 裸 JavaExec、关闭配置缓存、忽略退出码或沿用旧日志 |
| `check` 的全局历史门禁失败 | 识别全球路线的既有预算/依赖缺口，与本材料门禁分开记录 | 删除世界门禁来宣称全项目通过 |

`geolab.materialsPlanningDiagnostics` 是显式开启的整域诊断属性，耦合测试本身会启用并输出 `COUPLING_DIAGNOSTIC / COUPLING_WITHHELD`；记录实际 withheld，而不是将所有拒绝当程序崩溃。并非每个候选都必须发布，跨区接收缺失仍可能被合法撤回。

建议接手顺序：
1. 拉取正确分支，检查工作树，记录基线和构建产品哈希。
2. 重现两个正式门禁，再启动打包产品并确认新材料模型身份。
3. 优先做固定种子 73 的 source→实际方块核对、双向地下剖面及流体/重力测试。
4. 取得同包保存重开回执，再扩大到四背景、边界/负坐标、禁用组合及性能。
5. 发现实际缺陷，保留原失败场景和证据，针对原因修复，跑相应门禁并更新实施记录。
6. 只有同包、同模型、真实坐标/状态和必要正反例均齐全时，才推进相应游戏验收；79 组仍须各自满足整组边界。
7. 材料验收收口后，继续已记录的主配置三级列表/二级设置和所选检查器组合细化；不擅自启动全世界、成矿、活动火山、完整含水层或额外地貌。

提交用真实远端祖先，避免强推或丢掉未下载的历史/二进制文件。该 CI 会在本分支 `src/**`、`build.gradle` 或工作流自身变更时触发；文档提交不触发新代码 CI。需要提交代码时，给出修改原因、实际行为、验证范围、风险和仍待验收项，不能只说“测试通过”。

## 9. 测试报告最少要留下什么

建议另存为 `docs/implementation/evidence/<日期>-materials-gameplay-<run-id>.md`，原始日志/截图/数据绑定相同 run-id，保留失败记录。不要提交完整试玩存档、临时构建缓存或用户机器敏感信息。

每份报告至少包含：
- 日期、分支、完整 Git SHA、产品/伴随包哈希、MC/NeoForge/Java、打包或开发启动方式。
- seed、模型 ID、完整配置/profile/definitions、世界名、实际坐标及所处发布域。
- 每项验证的操作、期望依据、实际 blockstate/物量/水床、截图或数据路径、PASS/FAIL/UNKNOWN。
- 首次运行、正常保存停止、同包重开后的对照；流体/重力更新前后分别保存。
- 启用视距/模拟距离、机器和耗时/内存的实际测量；未测项明确写未测。
- 本轮修复是否改变配方/指纹和兼容性，CI 链接，以及哪些结论仍不能据此作出。

本轮前代理取得的是远端正式 Java25/NeoForge CI 证据。其本地执行工作区报告 offline，无法开展图形游戏、真实 fluid/gravity tick 和完整存档重开，因此本文不冒充已经完成这些测试。现在将仓库交到有本地环境的人/代理手中，正是为了补齐这一层。
