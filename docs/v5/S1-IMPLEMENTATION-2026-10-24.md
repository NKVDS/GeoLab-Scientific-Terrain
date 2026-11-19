# V5 S1 首批实施记录：有限演化与原生存储原型

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

日期：2026-10-24。状态：**S1 实施中，未完成最小可用场景验收，不是玩家发布包。**

最新产品为 `.13`，保存修复证据见第30节，新增无窗口原生渲染对象诊断见第31节及 [反馈调查](PLAYABLE-FEEDBACK-2026-10-25.md)。本记录按批次追加，早期“本批”“当前包”和启动/默认入口说明仅描述对应批次，不代表最新状态。

## 1. 分支与范围

实施工作树：`build/v4-fixes`；工作分支：`codex/v5-s1-minimal-scene-20261024`，从 `8cf47656ee3d4860bdf0195c42f805ad8063b479` 建立。没有在外层旧 `main` 上实施，没有提交或推送，也没有移动原 `codex/local-world-creation-ui-fix-20261006` 分支。

原有未提交修改、V5 七份设计文档和历史证据保留。本批只添加 V5 有限场景实现、针对性测试、隔离 QA 入口和本记录；不更改包版本、不安装候选包、不打开或迁移玩家存档，不放宽高世界准入。

## 2. 当前实际链路

| 职责 | 实现及证据边界 |
|---|---|
| G1 | `V5S1SceneGenerator` 明示继承谷地、降雨时段、有限控制体和出口，调用独立的 `SparseLandscapeEvolution` 有限体积内核；没有调用 V4 assembler、区域拼装或发布入口 |
| C1 | 绑定模型、请求、网格和时序指纹；逐节点绑定初态及终态；检查实际剥蚀、沉积固体、移动库存、出口物量和水量预算；未支持的滞水拒绝通过 |
| 冻结状态 | `V5S1Scene` 保存不可变终态列和实际执行历史；G2 查询不逐块或逐区块重演历史 |
| G2 | `V5S1BlockMapper` 在冻结的中心扇形 PL 三角形上查询，再按一米取整；`V5S1NativeChunk` 写入真实 `ProtoChunk`、原生 section palettes 和 WG 高度图，完整高度为 Y=-2048..6143 |
| C2 | 独立四角权重检查完整映射；原生检查逐块读取完整 8192 高度、材料与高度图；移除表面方块会被拒绝 |
| C3 | `V5S1FinalWater` 为冻结终态逐一提供 64 条外部三角边证据；默认历史保留水为零时完成干态，单独有来源的有限现代库存可求解，缺边界证据则拒绝；现已接入保守整米水体计划，但尚未发布到完整原生区块 |
| 回读 | `V5S1Archive` 保存有版本的输入配方及预期历史指纹；读取 level.dat 时**重建一次 G1** 并核对指纹，再由实际 Anvil 区块回读保存方块。不是直接反序列化冻结历史 |
| 世界接入 | 注册 `geolab:v5_s1_finite` ChunkGenerator；独立 V5 身份先于 ServerLevel 构建恢复，禁止和 V4 planning 混用；不绕过现有高世界准入 |
| 客户端接线 | 同一综合入口在显式开发启动中选择 S1；异步准备不改活动生成器或存档对象，提交复核种子和对象身份；仍待真实客户端操作/可视验收 |

最初的原生 chunk QA 是隔离对象；随后已增加真实专用服务器新建和独立 JVM 重开。level.dat、Anvil、全高方块、出生点、世界边界和部分光照均有真实世界证据。**未执行真实客户端游戏窗口或玩家操作；客户端类加载成功不等于可视验收。**默认产品预设保持 V4 噪声生成器，测试专服通过 QA-only preset override 选择 V5，不将未完成的 S1 静默替换为产品默认。

## 3. 模型、尺度与假设

默认输入为 seed=73，17×17 角点和 16×16 中心点，求解间距 16m，继承基准 Y=1000，降雨 0.8m/年，持续 1000 年。东侧中心一个出口，外部床面为 Y=990；其余所有外侧面显式无通量。中心扇形 PL 三角形共 1024 个，正余切内边 1024 条，边界和零余切边另以 544 条 routing edge 保留。每个三角形的重心控制体精确覆盖 65,536m²；G2 查询范围仅为节点凸包内 X/Z=0..256m，共 66,049 根整米列。**控制体核算域与节点间发布域不同，不把求解总库存直接称为方块域总库存。**

继承谷地明确为设定初态，而非本次计算形成：沿 x 使用种子控制的二次起伏，沿 z 使用横谷二次起伏。演化只执行暖雨时段的流功率侵蚀及有限供给的搬运/沉积，未计算抬升、冰川或谷地前史。

当前内核采用 `E=K sqrt(Q) S`、`Q` 单位 m³/s、`E` 单位 m/年；K 按继承岩性取花岗岩 0.18、砂岩 0.42（旧均一参数为 0.3），搬运浓度参数 0.00001，径流系数 0.55，孔隙率 0.35。自模型版本 `v5-s1-coupled-sediment-diffusion-history-v5` 起，坡面扩散系数为 `0.03 m²/年`，只搬运降雨侵蚀已经产生的松散沉积物；无降雨/物源时转移为零，不包含风化、崩落或新碎屑源。上述数值均为**未校准的开发情景参数，不是已通过现实校准的高山环境参数**；岩性名称不构成其抗蚀参数现实适用性的证据。只有降雨时序不等于已经有温度/雪冰适用性的气候证据。先前扩散系数为零的版本属于历史批次，不代表当前模型。

每次求解上限：2113 节点、6500 条 primal edge、2000 步、1000 万工作访问、20 年最大步长；默认场景实际使用 545 个节点。取消和不完整结果不得发布。求解网格与一方块一米的输出尺度分开，不改变既定尺度。

当前 `V5S1Lithology` 使用种子旋转、横向连续的有限继承岩性带，在花岗岩与砂岩之间分派材料；同一场决定各初始节点的流功率抗蚀参数及 G2 原生基岩方块，沉积继续用砂砾代理。它已替换旧的 Y<1050 砂岩、其上石头的水平分派，不是逐列随机表皮。岩性场模型为 `v5-s1-inherited-lithology-bands-v1`，历史模型为 `v5-s1-conservative-pl-lithology-snow-history-v4`。这仅是两种继承材料的有限接线，没有求解地层形成史、节理组、结构弱带、材料导水差异或粒径分选，也不构成 W03/R07 的完整验收。

### 当前默认场景观测（v4 继承岩性带批次）

| 指标 | 当前结果 |
|---|---:|
| 实际剥蚀岩体 | 1387.9181767205564 m³ |
| 最终沉积固体库存 | 1222.8930303853458 m³ |
| 出域固体 | 165.0251463352128 m³ |
| 最大节点沉积层厚度 | 0.17002749257744923 m |
| G2 表面为沉积代理的整米列 | 1966 / 66049 |
| 输入配方归档 | 175 bytes |
| 科学历史指纹 | `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a` |

一米方块无法直接表示约 0.170m 的薄层。分别向下取整岩顶和地表会令部分薄层显示为一格砂砾，另一些不显示；C2 当前只约束逐列高程误差小于一米，**没有证明体素沉积体积精确保守，也没有完成可见性科学验收**。不人为加厚沉积来制造“已可见”的结论。下方历史批次保留其原始参数、指纹和结果，不能混作本节当前岩性带结果。

当前径流是过程中的水通量，不是现代积水几何。默认场景水账为降雨 `52,428,800m³`、非径流 `23,592,960m³`、径流和出口导出各约 `28,835,840m³`、保留径流为 `0m³`，残差约 `-8.2e-8m³`。本批新增 `V5S1FinalWater`，用 `SparseFinalHydrology` 对实际终态三角网逐边闭合：默认场景得到完整干态；测试另行注入有来源、有限的现代库存时全部从出口导出，**没有形成湖泊或静态水面**，删去出口边证据则返回 `UNKNOWN`。S1 入口现在通过同一结果指纹调用 `SparseFinalWaterVoxelPlan`，只生成完全包含的整米水体意图，并把连续体积和未表示余量写入账目；水体 footprint 使用 256×256 个单位单元，不能把固体 G2 的 257×257 节点列误作水单元。它仍不是完整原生区块水方块、稳定水口、入渗/蒸发或材料耦合验收；不能把上述历史降雨通量直接当作湖泊。

## 4. 验证方式

在上述工作树运行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1NativeStorage verifySparseLandscapeEvolution verifyPlanningCancellation verifyScientificGenerationOptions
```

- 纯场景测试：重复历史、不同种子实际分化、零雨对照、完整域映射、打乱查询顺序、取消、输入/初态冒用、破坏高度/重复列、越界和归档版本/指纹/截断/尾随字节/大小预算。
- 复用内核与取消回归、既有科学选项回归分别运行；未运行全仓库 `check` 和全量旧 QA 矩阵。
- 原生 QA 使用实际构建的 product JAR 和独立 QA JAR；启动前逐字节核对两包与隔离目录唯一 JAR 集合，FML 内再次核对产品 SHA-256。不把开发 classpath 通过冒称成打包产品通过。
- 两个独立 JVM 分别创建/写出和回读，检查 (0,7)、(15,7)、(15,8) 三个 chunk；每轮读取 6,291,456 个方块，全部 512 section 使用显式整数 Y 地址。每个 chunk 的破坏对照均被拒绝。
- 证据位于 `run-v5-s1-native-verification/v5-s1-evidence/` 与该隔离目录 `logs/`；重跑先将前轮证据与日志重命名保留。成功标记区分 `reopen=false/true`，并明确 `actual_world=false client=false`。
- Gradle 可能输出 Gradle 10 弃用警告；FML/OSHI 可能输出 Windows 性能计数器告警，不据此修改系统。

### 2026-10-24 验证回执（v1 历史批次，保留作审计对照）

以下数值来自中心节点改造前的 v1 三角剖分；它们不再是当前默认场景的结果，也不应被用于恢复或迁移 v2 世界。

- 上述组合命令：`BUILD SUCCESSFUL in 38s`，19 个任务；进程 exit=0。
- 纯场景：`V5_S1_SCENE_OK checks=66072`，其中 66,049 次为打乱顺序后的逐列一致性断言，其余 23 次为场景与反例断言；不把该数当作独立科学基准数量。
- 内核：`SPARSE_LANDSCAPE_EVOLUTION_TEST_OK checks=150`；取消：`active_thread_stop=true isolated=true next_work=true`；既有科学选项/准入/兼容三组标记均通过。
- 新建原生输出日志：`logs/latest.52408088797400.prior`，本地时间 09:44:16；`reopen=false source_rebuilt=false`。独立 JVM 回读日志：`logs/latest.log`，09:44:25；`reopen=true source_rebuilt=true`。
- 两轮均为 `reads=6291456 chunks=3 full_height=8192 gravel_surface_columns=26 actual_world=false client=false`。
- 候选 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256：`db73e80974dc7d67e189db8223e5dc3cdba1dc76b191852ea5060b7e67d06133`。构建后文件散列与两次 FML 内的 `V5_S1_PACKAGED_OK` 一致。
- `git diff --check` 通过；`main` 仍为 `5d526749783540bad8ffa27c8d9ec4aea71a7f29`，原开发分支仍为 `8cf47656ee3d4860bdf0195c42f805ad8063b479`，V5 分支 HEAD 尚未新增提交。

构建候选不代表发布或安装。上述动态路径属于本轮本地证据，后续重跑可能轮转；版本化摘要保留本次观测范围。

### 2026-10-24 v2 拓扑修正与当前回执

v1 的每格两三角形剖分在角点处造成物理图断开，并且三角形重心控制体总面积错误。当前实现固定为 `v5-s1-conservative-pl-history-v2`：17×17 角点加 16×16 中心点（545 节点），每格四个中心扇形三角形（1024 三角形），正余切内边 1024 条，边界/零余切边 544 条 `RoutingEdge`。`V5S1Checks` 仍要求完整三角网、边界和物理历史一致，不通过削弱校验迁就旧历史；`V5S1ChunkGenerator` 对 v1 模型明确拒绝，不做自动迁移。

当前纯场景回执：

```text
V5_S1_SCENE_OK checks=66078
fingerprint=881f2c04df789805ce6a56521ef132d191cf7d77aaa35ba072fe27c1eb94e553
nodes=545 metreColumns=66049 cut=1401.9745764650909 sediment=1237.346063368333 export=164.62851309675324
sedimentColumns=1893 maxSedimentThickness=0.1570285014046403 archiveBytes=160
```

组合回归命令为：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifySparseLandscapeEvolution verifySparseHistoryReconstruction verifyPlanningCancellation
```

当前真实专服同包新建/保存/独立 JVM 重开回执（最新隔离批次 `world-20261024-g`）为：

```text
V5_S1_IDENTITY_OK checks=34 actual_primary_level_data=true registry_codec=true
V5_S1_WORLD_OK reopen=true actual_world=true client=false chunks=6 block_reads=12582912
history=881f2c04df789805ce6a56521ef132d191cf7d77aaa35ba072fe27c1eb94e553
V5_S1_WORLD_SAVED reopen=true
product_sha256=3ed7835d1f4149f20eadfe8531a901ffa67160bb665fb94063ed055772dd9cbf
```

这证明的是打包 JAR、真实专用服务器、level.dat/Anvil 保存和重开一致性；`client=false`，仍未证明真实客户端窗口、玩家操作、渲染、水体或雪冰可视验收。

### 2026-10-24 v3 地形遮阴与有限雪事件回执

雪事件模型从 `v5-s1-finite-storm-snow-v1` 升级为 `v5-s1-finite-storm-snow-v2-solar-horizon`。融雪继续使用有限温度指数上限，但再乘逐格坡面太阳入射与有界地平线遮挡代理；太阳参数、地形诊断进入冻结指纹，地平线查询计入工作预算。平面解析、丘陵遮阴、太阳方位反转、守恒、场景耦合回归通过：`verifyV5S1Scene verifyV5S1Snow`，`V5_S1_SCENE_OK checks=66363`、`V5_S1_SNOW_OK checks=65601`。这只证明实现的受限逻辑一致，不是观测校准或日照/融雪预测。

本次同包隔离专服批次 `world-20261024-v5-solar-horizon` 新建、保存并由独立 JVM 重开成功：

```text
V5_S1_IDENTITY_OK checks=35 actual_primary_level_data=true registry_codec=true
V5_S1_WORLD_OK reopen=false actual_world=true client=false chunks=7 block_reads=14680064
V5_S1_WORLD_OK reopen=true actual_world=true client=false chunks=7 block_reads=14680064
history=7727f22e5c0917f1d940378ddd169745e6f2194267ad00d00be91049a91b2c92
product_sha256=bece8c861be4950a3d532554123c33f8800ca7b1fbc4a4ef8602aed944d7c0f5
```

原始回执在 `run-v5-s1-world-verification/trials/world-20261024-v5-solar-horizon/{fresh,reopen}.properties`。这仍是 `client=false` 的专服证据。没有执行客户端 UI 或玩家探索；客户端可视/操作、完整水体、校准和性能验收仍未通过。

### 2026-10-24 最终水计划绑定与干态生成回执

`V5S1ChunkGenerator` 现在在冻结场景准备期实际编译最终水计划，并只接受父场景指纹、最终几何指纹和完整 unit-footprint 范围都匹配的计划。只有完整水立方数量为正时才把计划交给 `V5S1NativeChunk`；写入逐立方拒绝与基岩、沉积或静态雪重叠。默认 S1 的开口谷地没有经证明的现代蓄水来源，因此计划为零水，保留深层统一岩石写入快路径，绝不以空计划伪装湖泊。

隔离批次 `world-20261024-v5-water-bound-final` 对当前包完成 fresh 与独立 JVM reopen：

```text
actual_world=true
client=false
reopen=false/true
block_reads=14680064
history=7727f22e5c0917f1d940378ddd169745e6f2194267ad00d00be91049a91b2c92
product_sha256=60fc1c08055b13b7d28f427938d5f232b22ace1b74796b2df0a37462469d0922
```

回执在 `run-v5-s1-world-verification/trials/world-20261024-v5-water-bound-final/{fresh,reopen}.properties`。这证明的是零水计划接线的服务端加载、区块生成、保存与重开，不是正蓄水、水方块、湖岸、岸冰、流体稳定性、客户端渲染或第一部分内容验收。

## 5. 下一步与未完成项

1. V5 独立身份、创建/恢复和反例拒绝已接线；继续验证客户端开发入口的真实创建、取消和重开，不以编译/类变换代替操作验收。
2. 完成现代水体及出口的科学模型与完整原生表示，确定暖期/无冰适用范围，补参数与分辨率基准；继续处理整米水体余量的库存和可见性偏差，并接入区块保存/重开与客户端验证。
3. 专服真实创建、生成未到 NOISE 的范围和保存重开已验证；继续客户端可见与操作，并测完整链路时延、主线程及资源预算。当前局部测试时间不是世界吞吐。
4. 原 79/9/3 范围、L1-L7 职责、普通/特殊 3:2 按区域计划数的要求保持不变，当前单场景不代表目录覆盖或比例验收。

S1 仍未完成；S2-S4 未实施。首批产物是可复现的有限因果演化及真实世界生命周期原型，而非完整 V5 场景。[逐项台账](PART1-IMPLEMENTATION-LEDGER.md)保留 79 项基本内容及 G01-G06 的缺口，当前没有通过完整内容验收的项目。

## 5.1 真实世界续批证据

此前成功批次为 `world-20261024-b`，产品 SHA-256 `da28684a1a892027f3013e1182cc42870df3b712d7d7dccde30c1129734ff18e`。其新建和独立 JVM 重开均逐块读取 12,582,912 个真实方块；玩家式钻石块修改保留；重开前目标 chunk(-8,7) 尚未达到 NOISE，重开后正常生成到 FULL。此批 `client=false`。失败批次 a 保留，原因为 QA 错把新版本维度存储路径当作旧根目录 `region/`，不是方块生成失败。

续批 `world-20261024-c` 同样成功，产品 SHA-256 `bc29eff85ed4cd18c29eba11f8e5045e3409ad52a073d0b3f5af127d184f71ba`。每轮增加 31 项真实 transformed PrimaryLevelData/注册表 codec 检查，涵盖未准备生成器、取消/准入撤销、种子和对象变更、重复提交、V4/V5 冲突、缺少/损坏 NBT 身份、保存恢复不符、错误 biome、普通世界对照与模型版本拒绝。

真实世界读样本为 (0,0)、(-8,-8)、(7,0)、(8,0)、(8,8)、(9,0)，覆盖完整、部分和域外空区块。真实世界范围为 X/Z=-128..128，边界设为 240、中心 (0.5,0.5)，可达区离有限域外缘至少八米。保存检查使用 26.2 `DimensionType.getStorageFolder`：`dimensions/minecraft/overworld/region/`，不假定旧文件布局。NBT 输入限为 16MiB。

八组针对性回归及产品/QA 编译已通过（59s）：`verifyFreshWorldPreparation`、`verifyTallWorldAdmission`、`verifyOrdinaryWorldIsolation`、`verifyTallWorldRecipeGate`、`verifyTallWorldEngineGate`、`verifyTallTransportSavedClientContract`、`verifyTallWorldSectionNbt`、`verifyTallWorldTransportScope`。没有运行全仓库 `check`。

客户端开发启动命令为 `./gradlew.bat --no-daemon runV5S1DevelopmentClient`，使用独立 `run-v5-s1-development-client` 目录。同一综合专题配置显示“V5 S1 开发场景（有限域；第一部分未完成）”，并禁用不适用于此配方的 V4 模块配置；正常 `runClient` 不带开发开关。打开已有 V5 配置再应用不会默默换回噪声生成器；数据包替换所选 V5 生成器时在创建前报错。此命令目前只完成编译和启动配置检查，没有宣称实际客户端运行通过。

### 最终同包续批 e

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runTallClientClassProbe verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-e
```

- `BUILD SUCCESSFUL in 1m 17s`，20 个任务，exit=0。
- 最终 JAR SHA-256：`0ccdd589ae59d744fad6b5da9aae23b1b775f14b371a1fe77975619a919ebd9e`；磁盘文件散列、客户端分发类探针和两次真实专服内散列一致。
- `V5_S1_CLIENT_CLASS_OK creation_hook=true game_window=false actual_world=false rendering=false`：实际 transformed CreateWorldScreen 带 V5 准备字段，加载创建/配置/准备屏幕；不是游戏窗口或 GPU 验证。
- 新建及独立 JVM 重开每轮 `V5_S1_IDENTITY_OK checks=33`，在续批 c 的基础上增加 V5 隐藏在普通维度类型和额外维度下的拒绝检查；两轮均 `block_reads=12582912 chunks=6`，保存回执均写入成功。
- 证据目录 `run-v5-s1-world-verification/trials/world-20261024-e/` 的 `fresh.properties`、`reopen.properties` 和保留日志；客户端类探针位于 `run-tall-client-class-probe/logs/`。续批 d 为同逻辑、换行规范化前的包，仍保留，不与最终散列混用。
- 换行规范化只涉及新增 mixin 注册行；最后 `git diff --check` 通过。范围台账核对为 79 个本期原 ID 精确一致、6 项配套；语言包和 mixin JSON 均解析成功。

本批未创建提交、未推送、未安装玩家包，也未操作玩家存档。水体、雪冰、古冰及完整内容链的缺口不因这些工程回归而消失。

### 5.2 有限现代水体适配批次

本批新增 `V5S1FinalWater`，只在 V5 S1 的实际 1024 个 PL 三角形上工作。它从最终三角形外缘生成 64 条 `BoundarySupport`：东侧出口只选择一个实际穿出边，其余外缘按有限干态的头部封闭证据处理；没有把 `NO_FLUX` 历史端口自动当成现代水文墙。默认场景不导入历史降雨库存，因此回执为 `COMPLETE`、湖数为 0、出口现代水量为 0。新增的 S1 `compile` 入口把明确的 `WaterReceipt`、水文结果指纹、终态几何指纹和边界证据一起传入 `SparseFinalWaterVoxelPlan`；计划只保留逐 footprint 完全包含的整米水柱，连续体积、整米数量和未表示余量分别记账，不进行补水或截断。

`V5S1SceneTest` 还用独立来源账目注入 `1,000,000m³` 现代有限库存，核对库存闭合、S1 水文/几何绑定、256×256 水 footprint 的整米量化和未表示余量，并移除出口边证据验证水文结果为 `UNKNOWN`。实测蓄水为 `0m³`、出口为 `1,000,000m³`、残差为 `0m³`；水体计划及余量都为零，导出水不能再成为局部方块。此前“闭合静态水面”的描述已据账目纠正。这证明的是有限库存、边界证据和保守体素计划的求解拒绝/闭合行为，不是 S1 正蓄水、湖泊内容目录、完整区块水方块发布、客户端渲染或雪冰完成证据。

焦点验证：

```text
V5_S1_SCENE_OK checks=66086
fingerprint=881f2c04df789805ce6a56521ef132d191cf7d77aaa35ba072fe27c1eb94e553
```

### 5.3 S1 水体量化入口与干态原生层回读

本批实现 `V5S1FinalWater.solve(scene, receipts)` 和 `compile(scene, receipts, bounds, limits)`。现代库存必须显式传入，沿用通用内核的输入预算、来源去重、历史重放拒绝、指纹绑定和取消。没有改变 G1、默认世界配方、归档版本或 V5 历史指纹。水体整米 footprint 为 `[x,x+1] × [z,z+1]`，完整有限域仅支持 X/Z=0..255 的 65,536 个单元；X/Z=256 的固体节点不能作为完整水单元，测试保留了该拒绝对照。

本批命令均在本记录第 1 节的 V5 工作树及分支运行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1NativeStorage
.\gradlew.bat --no-daemon --no-configuration-cache verifySparseFinalHydrology verifySparseFinalWaterVoxelPlan verifySparseFinalWaterNativeLayer
```

- S1 组合命令 `BUILD SUCCESSFUL in 47s`；`V5_S1_SCENE_OK checks=66099`。新增反例包括缺出口证据、边界节点误作水单元、列/工作预算、外来场景库存、重复来源和遍历中取消；检查数量包含逐列断言，不代表独立科学基准数量。
- `V5_S1_WATER_PLAN_OK cells=65536 stored_m3=0.0 exported_m3=1000000.0 cubes=0 unrepresented_m3=0.0`。这是开口谷地的完整导出对照；当前 S1 没有正蓄水测试，不把零水计划通过说成已生成湖泊。
- `V5S1NativeProbe` 在新建和独立 JVM 回读两轮均给出 `V5_S1_WATER_NATIVE_OK`：原生水层使用 (0,7) footprint，在 section Y=-128、62、383 逐块读取 12,288 个方块，全为空气且流体计数为零，计划指纹为 `634e4125bceb4ee3fabd442fd36bbbab1c3ad7f3a95293c56520b0c94b9e8fab`；NBT 保存为 `run-v5-s1-native-verification/v5-s1-evidence/water-layer.nbt`。这是脱离世界的水层，**不是完整区块水体、真实世界水体保存重开或客户端证据**。
- 同一批的既有固体原生检查每轮仍为 `reads=6291456 chunks=3 full_height=8192`。新建日志为 `run-v5-s1-native-verification/logs/latest.59561869150100.prior`，回读日志为同目录 `latest.log`。打包产品磁盘和两轮 FML 内 SHA-256 一致：`09387dc273e8d90c1571aad988ce6cb635b6c95e6657a55919e33ae104ada475`。
- 通用组合命令 `BUILD SUCCESSFUL in 1m 42s`：水文 `checks=182`、体素计划 `checks=186`、原生水层 `checks=151644`。它们包含正蓄水、正余量、体素预算、真实 source-fluid、计数和二进制 NBT 的独立试验夹具；其正水量证据不属于 S1 当前开口谷地。
- 初次沙箱调用被用户级 Gradle wrapper `.lck` 权限拦截，重试在获准的权限下运行。水单元范围和“必有蓄水”的两处测试假设经失败账目定位后已修正；没有改地形、加坝或放宽通用支持检查来制造通过。

仍未完成：有科学来源的 S1 正蓄水场景、与固体兼容的完整水区块、稳定出口及流体行为、真实世界水体保存重开、客户端可视与操作、雪冰及 79 项完整验收。本批未运行全仓库 `check`，未提交、推送、安装候选包或操作玩家存档。

## 6. 调查依据

实际构建栈仍为 MC 26.2、NeoForge 26.2.0.76、ModDevGradle 2.0.146、Java 25、Gradle 9.2.1、包版本 0.3.8-playtest.10。MC 接口以本工作树 `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar` 为准，检查过 ChunkGenerator、FlatLevelSource、ChunkStatusTasks、ProtoChunk、section 与 heightmap；旧版教程不作为接口权威。

- [NeoForged 26.2 迁移说明](https://docs.neoforged.net/primer/docs/26.2/)
- [Landlab stream-power/FASTSCAPE 模型说明](https://landlab.readthedocs.io/en/latest/generated/api/landlab.components.stream_power.fastscape_stream_power.html)

外部资料用于核对模型类别与假设，不构成此场景参数的现实校准证据。

## 7. 真实世界雪层重开探针断言修正（2026-10-24）

调查 snow-d / snow-f 的服务端日志后，最初的 `V5 actual snow/climate mismatch` 不能证明生成器漏写雪：snow-f 在失败位置读到空气，但对应 `fresh.properties` 时间早于该轮日志，是旧回执。使用全新目录 `world-20261024-snow-g` 重跑后，新建世界正例通过，随后重开阶段在相同位置失败。诊断显示重开区块下方为石头、`getBaseColumn` 预测一层雪；原因是探针在 fresh 阶段按设计移除雪并保存，却在 reopen 阶段仍先无条件断言雪必须存在，之后又断言该位置必须为空气，测试前置条件自相矛盾，**不是已观察到的生成缺陷**。

修正 `V5S1WorldProbe` 为生命周期分支断言：新建轮要求真实雪层及正确层数；重开轮要求玩家移除后的空气状态；两轮都要求管理气候禁用自然降雪/冻结。保留真实区块完整高度回读、区块状态/高度图、光照、玩家方块编辑、重开后新 chunk 生成检查，不改科学拒绝条件。

在全新试验目录 `run-v5-s1-world-verification/trials/world-20261024-snow-h/` 执行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-snow-h
```

- `BUILD SUCCESSFUL in 51s`。fresh 与独立 JVM reopen 均输出 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK`、`V5_S1_WORLD_SAVED`，每轮 `block_reads=14680064`、`chunks=7`；保存历史指纹均为 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9`。
- fresh 收据 `next_chunk_before_noise=true`；重开收据 `next_chunk_status=minecraft:full`。两轮产品包 SHA-256 一致：`55c265a4c5f81a0584e035a4b153f1618f49bc858754ec7fa9315397c9c6006e`。客户端仍未启动 (`client=false`)。
- 第一次沙箱启动再度被 Gradle 用户级 `.lck` 权限拦截；获准后实际完整命令成功。保留 snow-f / snow-g 失败日志与世界，不覆盖历史证据。

这关闭的是 S1 服务端原生固体/雪层新建与独立进程重开探针这一工程回归，不代表完整 V5 第1部分验收。雪模型未校准；仅完成单次暖事件液态水到终态水文的静态耦合，事件历时/季节水文反馈、正蓄水湖泊见证、完整水区块与客户端创建/可视/操作仍未完成；79 项总账及其配套条件不可据此标记完成。未运行全仓库 `check`，未提交、推送、安装玩家包或访问玩家存档。

## 8. 台账同步与雪模型针对性复验（2026-10-24）

复核权威范围表和实施台账后，确认坡面雪斑 F30、少雪暴露面 F31 已有有限风雪事件实现及 S1 真实存档证据，但缺少阴影/沟槽机制、观测校准、跨区域共享规则和客户端可视验收。因此将台账从“未实施”修正为“部分、未验收”，不增加已完成数；E2 证据指针更新至 `world-20261024-snow-h`，计数采用原始实施记录第 7 节的七区块、14,680,064 次读取和 35 项身份检查。

本次在当前 V5 分支执行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Snow
```

结果：`BUILD SUCCESSFUL`；`V5_S1_SNOW_OK checks=65595 snow_cells=28193 bare_cells=37343`。同一配方下实际雪/裸地和反向风分布对照通过，守恒账残差约 `4.0e-9 m³`；输出仍明确 `calibrated=false client=false`。这只是计算/投影模型回归，不替代真实客户端或现实雪深校准。未提交或推送。

## 9. 单次雪事件液态水耦合（2026-10-24）

暖事件中的雨相水和融水此前只进入雪质量账，没有接入终态水量。现由 `V5S1FinalWater` 依据四扇形 PL 网格的重心对偶面积权重，把每个 1m² footprint 的液态量三分之一分给中心节点、六分之一分给四个角节点，再按节点汇总成绑定雪事件、场景和终态几何指纹的 `WaterReceipt`，交给 `SparseFinalHydrology`；固态保留量、悬移量和风出域量不作为水输入。默认冷场景的雨/融水仍为零，外加来源回执仍走原接口。

针对性回归新增一个融雪控制，要求自动导入量与雪账雨+融水完全一致，终态蓄水+有证据出口量守恒，且每项收据绑定其雪事件和场景。默认 16m 网格下，每个对偶控制体从正好 256 个完整 1m² footprint 汇总。上一轮实现使用较粗的中心/角点权重，记录为 222 个非零收据；该数量已由下方对偶面积权重修正后的回归取代，不能当作当前结果。该暖控制显示当前开口谷能守恒排水，但**没有正蓄水湖**。该项只验证一次静态有限事件；不证明事件时间过程、入渗/蒸发、原生水方块、现实参数校准或客户端可视，也不复用暖雨地质历史的降雨库存。

耦合后的打包产品还完成了隔离专服 fresh + 独立 JVM reopen：`verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-hydrology-coupled`。产品 SHA-256 为 `a5df54f1ccae46f48ecbf0524b4e94983de78a4c15c23bfabd973331d2d693c0`；两轮均 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064`、`V5_S1_WORLD_SAVED`。这证明当前专用服务器 QA 配方的新建/存档/独立进程重开工程路径通过，不代表真实客户端创建或交互已验收。

## 10. 全局方形控制体几何门禁（2026-10-24）

为后续古冰过程接入先锁定生产拓扑，不把当前 S1 的 PL 重心网格当作冰川控制体。新增 `GlobalSquareGlacierStencilTest`，覆盖负坐标/区域接缝的规范面身份、每个全局单元固定 `h²` 面积、四个基数邻接、中心距与面宽一致、固定 SW-NE 观测对角线的 triangle/3 面积分配、旋转/镜像邻接不变量，以及不可表示的最小 long 邻居键显式拒绝。该测试只证明几何契约，不宣称冰川动力学已实现。

本批命令：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyGlobalSquareGlacierStencil verifyGlobalNaturalHistoryFixtures verifyV5S1Scene verifyV5S1Snow
```

结果：`BUILD SUCCESSFUL`；`GLOBAL_SQUARE_GLACIER_STENCIL_OK checks=1390`、`GLOBAL_HISTORY_FIXTURE_OK checks=3250`、`V5_S1_SCENE_OK checks=66103`、`V5_S1_SNOW_OK checks=65595`。首次运行发现的是测试自身将半格中心错误地按整数镜像的问题，修正后复跑通过；没有修改生产地形或放宽模型边界。全仓库 `check`、古冰动力学接入、完整湖/水方块、客户端可视和 79 项验收仍未完成。

### 2026-10-24 对偶权重修正后的回归与打包复验

此前代码注释和本节记录曾声称每个 1m² footprint 使用实际几何权重，但当时实现仍固定以 1/3、1/6 分到中心与四角；这是文档/源码不一致。现已改为把单位方形裁剪到四个扇形 PL 三角形，并对各三角形内的线性重心基函数积分后分配给中心/角节点。新增局部角落、对角旋转对称与权重闭合断言。每个足迹仍单位面积，故输入总量不变，汇总收据为 477 个非零节点；水文来源执行指纹已包含新的路由模型版本，避免把新旧空间分配作为相同执行身份。

回归命令：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifySparseLandscapeEvolution verifySparseHistoryReconstruction verifyPlanningCancellation
```

之前记录的 `checks=66103` 结果不验证本次积分修正；本次当前源码复跑为 `BUILD SUCCESSFUL`、`V5_S1_SCENE_OK checks=66107`，回执 `receipts=477 liquid_input_m3=173.17585520822578 stored_m3=0.0 exported_m3=173.17585520822578 residual_m3=0.0`。这只验证几何分配与现有场景/水量回归，不是客户端验收。仍是开口谷排水，不是蓄水湖。

修正后使用唯一隔离 run ID `world-20261024-dualweights` 执行 `verifyV5S1WorldStorage`。同一打包产品 SHA-256 `2a82f261dffc084f4e49a56e5f4f9922900d4ebd9f771a3511520e1d02dacbf5` 已由 QA 启动日志、fresh/reopen 回执和构建产物交叉核对。fresh 与独立 JVM reopen 均为 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064`、`V5_S1_WORLD_SAVED`，最终历史指纹均为 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9`。这是当前源代码包的专服新建、存档与重开工程证据；未验证客户端操作/可视、真实参数校准或水方块/静态湖呈现。

### 2026-10-24 静态雪冰随机刻保护与同包重开

扩展隔离专服探针：在 V5 受管群系真实雪样本与临时冰块上，反射调用 Minecraft 实际 `SnowLayerBlock.randomTick` / `IceBlock.randomTick` 入口，确认执行后原生雪/冰方块保留；实际 `Biome.shouldSnow` / `shouldFreeze` 继续为 false。重开轮同时确认 fresh 轮移除的雪仍为空气，保护策略不会把静态生成误做成运行时恢复器。夹具块在完整生成区块扫描之后才放置，不污染原生地形逐方块比较。

当前源码产品 `d1212c6ff6bf4c397fba615f7b43fe2860263fa9733df70c6608aeb00183ff02` 在唯一隔离目录 `run-v5-s1-world-verification/trials/world-20261024-v5-randomtick-hook/` 通过：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-v5-randomtick-hook
```

结果 `BUILD SUCCESSFUL`。fresh/reopen 各 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064`、`V5_S1_WORLD_SAVED`，历史指纹为 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9`，两轮均由 QA 启动日志确认同一产品 SHA。之前两次尝试的临时高亮夹具未通过：在高海拔位置区块光照读数仍为 0；其中一次还因夹具在全区块扫描前写入，造成扫描污染。修正后的探针移除光照阈值前置、把临时块放到扫描后，并直接执行受管群系真实随机刻入口后通过。失败只说明夹具不成立，不据此推断生产逻辑回归。

这只给静态气候随机刻保护增加服务端工程证据：不证明形成了水面、岸冰/局部冰斑/开放水对照，也不证明灯光下材质表现或客户端视觉验收。客户端仍未启动；全仓 `check`、科学校准、正蓄水/原生水体及 79 项验收均未完成。未操作玩家存档，未提交或推送。

### 2026-10-24 continuation-b 当前分支复验

在 `codex/v5-s1-minimal-scene-20261024` 工作树运行以下针对性任务；没有切换或提交分支：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runTallClientClassProbe verifyV5S1Scene verifyV5S1Snow
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-continuation-b
```

- 两条命令均 `BUILD SUCCESSFUL`。客户端分发类探针为 `V5_S1_CLIENT_CLASS_OK creation_hook=true game_window=false actual_world=false rendering=false`；这不是实际游戏窗口验收。
- 场景回执 `V5_S1_SCENE_OK checks=66103`，历史指纹 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9`；雪模型 `checks=65595`，仍为 `calibrated=false client=false`。雪水账 `receipts=477 liquid_input_m3=173.17585520822578 stored_m3=0.0 exported_m3=173.17585520822607 residual_m3=0.0`，没有正蓄水湖。
- 隔离专服 fresh 与独立 JVM reopen 均为 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064`、`V5_S1_WORLD_SAVED`；最终历史指纹与产品 SHA-256 分别为 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9` 和 `2a82f261dffc084f4e49a56e5f4f9922900d4ebd9f771a3511520e1d02dacbf5`。构建产物散列与两次 FML 启动日志一致。原生日志及 fresh/reopen properties 保存在 `run-v5-s1-world-verification/trials/world-20261024-continuation-b/`。
- 服务器运行时出现 OSHI/Windows 性能计数器信息采集告警及 Minecraft 命令歧义告警；任务仍以 exit=0 完成，未据此改动系统或项目配置。

本次仅重新验证已有实现，没有补齐水体、校准或客户端验收；全仓库 `check` 未运行，也没有安装玩家包、操作玩家存档、提交或推送。

## 11. 古冰内核适用性复核（2026-10-24）

为推进 W04/R06/M04 和冰蚀—冰流内容链，检查了 `SparseGlacialHistory` 及 `SparseLandscapeEvolution` 的过程入口，并运行专用回归：

```powershell
.\gradlew.bat --no-daemon verifySparseGlacialHistory
```

结果为 `BUILD SUCCESSFUL`、`SPARSE_GLACIAL_HISTORY_OK assertions=221`。此结果只验证既有稀疏冰川算子和物量账的代码回归，不是 V5 集成或现实校准。该内核明确采用有边界的浅冰近似；冰初态须绑定来源指纹，边界须有冰分水岭或有限供冰/接收证据，冰川床侵蚀为调用方校准的经验近似，不含冰下水文、冰川热状态、冰碛搬运等缺失机制。通用 `SparseLandscapeEvolution.Epoch` 仍明确拒绝 `GLACIER`，V5 S1 当前只运行有限暖雨侵蚀；本次没有放宽该拒绝。

这个接入门槛与官方模型说明一致：OGGM 将冰流与质量连续方程、温度指数质量平衡分开处理，融化敏感度需要按冰川校准；NSIDC 也将冰川状态联系到积累与消融，并记录野外质量平衡观测。参考：[OGGM 冰流模型](https://docs.oggm.org/en/latest/ice-dynamics.html)、[OGGM 质量平衡模型](https://docs.oggm.org/en/v1.5.1/mass-balance.html)、[NSIDC 冰川科学](https://nsidc.org/learn/parts-cryosphere/glaciers/science-glaciers)、[NSIDC 全球冰川质量平衡观测集](https://nsidc.org/data/g10002/versions/1)。这些来源支持模型分工与需校准的边界，不支持把任意初始冰厚、强迫或侵蚀参数当作现实场景。

**接入决定：暂不把该内核接到 S1 默认生成链。** 当前 S1 没有与其同域、绑定同一终态几何的独立冰体初始观测/继承库存、冰边界证据或经观测约束的气候历史；合成暖雨谷不提供这些输入。下一批可执行工作应先为一个明示的古冰场景建立可追溯的初始状态、边界和独立基准，再实现独立的 V5 冰川历史与终态地形重建、物质/水雪耦合及对照；若仅有合成测试输入，只计求解器工程回归，不计本期内容验收。既有引擎回归见台账 E4。

## 12. 请求域到世界坐标的有限投影（2026-10-24）

此前 `V5S1ChunkGenerator.column` 将世界坐标硬编码为 `[-128,128]` 并加 128，等同于只支持默认 256m 方域；投影逻辑无法按其他网格尺寸映射。现由 `V5S1BlockMapper.worldColumn` 按请求宽深、网格间距计算准确的米制支持范围，并以其中心映射到 Minecraft 世界坐标；域外继续明确返回空值，不做外推。默认 17x17、16m 网格保持原有 `[-128,128]` 行为。注意：V5 S1 生命周期仍只准入默认请求，因此非默认尺寸目前是映射器级回归，不代表游戏创建流程已开放自定义域。

验证命令：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene
```

结果：`BUILD SUCCESSFUL`、`V5_S1_SCENE_OK checks=66105`。新增断言覆盖默认边界兼容、9x11/8m 非默认请求的东西/南边界和域外 void；场景指纹仍为 `366cd811aabc330aec06a915c97c1ed016fdb63ff287e3097c34c0d6e9fa68d9`。`git diff --check` 通过。此回归仅证明有限域坐标映射和既有 S1 场景契约；未证明游戏内视觉/交互、完整原生区块发布、古冰内容或 79 项验收。全仓库 `check` 仍在早前进程中运行，结果待其结束后核实。

本轮获得的用户授权仅限新建测试世界；桌面控制工具对读取 Minecraft 界面状态仍返回策略拒绝，因为尚未得到单独的屏幕/桌面控制授权。因此本轮没有启动或操作客户端，也没有修改任何玩家存档。若后续取得桌面控制明确授权，再按全新隔离测试世界验证创建、探索、保存和重开。

## 13. 足迹积分与当前包新世界重开（2026-10-24）

修正雪水从单位 footprint 到 PL 对偶节点的分配：足迹与四个扇形三角形精确裁剪，在线性片内积分各顶点的重心基函数。回执执行指纹带有独立路由模型版本。更新 `S1-SNOW-MODEL.md` 中旧的固定 1/3、1/6 错误描述；增加角落局部权重、相反角旋转对称及完整 16×16 方格每一单位足迹权重非负/总和闭合检查。

验证：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1Snow
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-plintegral-continuation
```

两条命令均 `BUILD SUCCESSFUL`。几何/耦合回归 `V5_S1_SCENE_OK checks=66363`、雪模型 `V5_S1_SNOW_OK checks=65595`；雪水液态输入和出口均为 `173.17585520822578 m³`、残差 0。当前源码包 fresh 与独立 JVM reopen 均为 `V5_S1_IDENTITY_OK checks=35`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064` 和 `V5_S1_WORLD_SAVED`；产品 SHA-256 `d1212c6ff6bf4c397fba615f7b43fe2860263fa9733df70c6608aeb00183ff02`，历史指纹不变。属性回执在 `run-v5-s1-world-verification/trials/world-20261024-plintegral-continuation/{fresh,reopen}.properties`，原生日志在同目录 `logs/`。

证据只说明此包在隔离专服可加载、生成七个指定全高区块、保存及独立进程重开；`client=false`，不是客户端操作/视觉证据，也不证明开放域性能、正水原生方块、参数校准或 79 项内容完成。`verifyV5S1Scene` 的早期失败已在本节记录的最终成功前修复；全仓 `check` 此前通过，但早于本次几何源码修改，未视作本次回归证据。没有安装玩家包、操作玩家存档、提交或推送。

## 14. 有限继承岩性带与当前包复验（2026-10-24）

`V5S1Lithology` 将有限继承材料场接到初始节点的抗蚀参数和 G2 基岩投影：花岗岩 K=0.18，砂岩 K=0.42。方向和偏移由种子确定，横向带宽尺度为 48m，不按海拔重新覆皮；沉积仍是砂砾代理。`V5S1BlockColumn` 携带岩性，C1 核对实际初态参数，C2 拒绝被冒用的岩性列。纯场景回归覆盖两种材料实际出现、节点参数接线、种子分化、伪造列拒绝和重复历史；原生探针读取真实方块，而不是仅检查材料枚举或标签。

场景历史模型升级为 `v5-s1-conservative-pl-lithology-snow-history-v4`。专服身份回归增加旧 `v5-s1-conservative-pl-snow-history-v3` 拒绝用例，不把旧存档身份悄悄解释成新模型。原生 BlockState 仅在方块实现路径访问 Minecraft 注册表，纯场景构建不依赖注册表初始化。

验证入口：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1Snow
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1NativeStorage
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-v5-lithology-bands-r2
```

当前场景/雪模型再次执行结果为 `BUILD SUCCESSFUL`、`V5_S1_SCENE_OK checks=66914`、`V5_S1_SNOW_OK checks=65601`，545 个求解节点、66,049 根整米列。当前固体库存及指纹见第 3 节。暖雪事件液态水对偶汇总有 463 项回执，输入 `138.93989804694823m³`、出口 `138.93989804694831m³`、报告残差 `0m³`；默认开口谷仍无正蓄水。

当前打包产品 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `61b786fdd4b4c23a09c12405aefa9832db6945e3c969af5b7458d5508aec4214`；磁盘产物与下述两类 FML 内回执一致：

- 脱离世界的原生 NBT 检查：`run-v5-s1-native-verification/logs/latest.73069549703800.prior` 为新建轮、`latest.log` 为重开轮。各 `V5_S1_NATIVE_OK reads=6291456 chunks=3 full_height=8192`，143 根花岗岩及 625 根砂岩基岩列，18 根砂砾表面列；`actual_world=false client=false`。独立水层仍为零水方块，不证明完整原生水体。
- 隔离真实专服：`run-v5-s1-world-verification/trials/world-20261024-v5-lithology-bands-r2/{fresh,reopen}.properties`；对应日志为其 `logs/latest.73109583094700.prior` 和 `logs/latest.log`。两轮均 `V5_S1_IDENTITY_OK checks=36`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064`、`V5_S1_WORLD_SAVED`，各见证 811 根花岗岩及 230 根砂岩基岩列。fresh 的后续目标区块尚未达到 NOISE，独立 JVM reopen 后达到 `minecraft:full`。

两类探针及场景回归的历史指纹均为 `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`。第 13 节的旧包及更早批次保留作历史证据，不再作为当前岩性带源码包证明；当前台账 E1/E2 已同步。

这仅证明两种有限继承材料的抗蚀参数接线、C1/C2 和服务端原生生成/存储一致性，不是现实地质校准、材料导水差异、破碎机制、节理组、结构弱带或完整材料接触链验收。W03、R07、F37 均保持“部分，未验收”，第一部分仍为 0/79 完整验收；未降低范围权威 07 的要求。客户端创建/探索/可视、正水体、古冰接入及完整性能预算仍未验收。本次未重跑全仓 `check`，早期结果不替代当前针对性回归；未提交、推送、安装玩家包或操作玩家存档。

## 15. 原生水状态比较路径与当前包重开（2026-10-24）

`V5S1NativeChunk.WaterSource` 增加受同一冻结场景、最终几何和水计划约束的单点状态查询；`V5S1ChunkGenerator.expectedState` 对已绑定水计划和干态固体使用同一入口。隔离世界探针不再手写“仅固体”的期望公式，而逐个方块比较该绑定状态，仍单独检查玩家移除雪、保存编辑、原生高度图、材料和雪层。这是为后续正水方块实现建立的 C2 路径，不是为当前零水计划伪造水体。

曾尝试把一个小型继承岩盆直接加入同一暖雨历史。`verifyV5S1Scene` 在 C1 处以 `ponding requires unsupported lake hydraulics` 拒绝：当前流功率内核只能将这种滞水记为未支持库存，不能把它静默转成现代湖位。因此该尝试已完整撤回，未改模型身份、存档格式、世界预设或当前场景；没有把继承地形降低为“已形成的冰斗湖”。正水体需先接入受支持的现代水量和出口/渗漏边界，再以新身份、新隔离世界验证。

对当前源码执行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1Snow
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1NativeStorage verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-v5-state-path-r3
```

两条命令均为 `BUILD SUCCESSFUL`。当前产品 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `1c0613206d4ad441b24e5ccd4263f9ce78bd9a0cf1998037405e67c97584d8c3`，与原生 QA 的 `V5_S1_PACKAGED_OK` 以及隔离专服两次 `V5_S1_WORLD_PACKAGE_OK` 一致。场景回归为 `V5_S1_SCENE_OK checks=66914`，雪回归为 `V5_S1_SNOW_OK checks=65601`，历史指纹仍为 `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`。

原生回读日志 `run-v5-s1-native-verification/logs/latest.log` 记录 `V5_S1_NATIVE_OK reopen=true reads=6291456 chunks=3 full_height=8192`。隔离专服 `run-v5-s1-world-verification/trials/world-20261024-v5-state-path-r3/` 完成 fresh 和独立 JVM reopen；两轮各有 `V5_S1_IDENTITY_OK checks=36`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064` 与 `V5_S1_WORLD_SAVED`。fresh 回执显示后续目标区块仍为 `minecraft:structure_starts`，reopen 后达到 `minecraft:full`。这证明当前包在实际服务端加载后可生成、保存并继续生成未访问区块；没有证明客户端视觉、玩家探索、正水方块或第1部分完整内容。

## 16. 水状态高度图路径复验（2026-10-24）

`WaterSource` 现在提供与冻结场景和终态水计划绑定的逐点 `stateAt` 查询，以及纳入水体的 `highestOccupiedY`。`V5S1ChunkGenerator.getBaseColumn` 通过同一 `expectedState` 读取每个状态；`getBaseHeight` 也读取该绑定状态，并保留高度图谓词的区别：非不透明水面可作为地表，要求不透明方块的查询继续取固体床面。当前默认开口谷的完整单位方块水计划仍为零，因此本轮没有生成水方块；该路径是为后续经支持的正水计划建立的 C2/高度图接线。

本轮首先重跑：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1Snow
```

结果为 `BUILD SUCCESSFUL`。场景回执 `V5_S1_SCENE_OK checks=66914`，雪回执 `V5_S1_SNOW_OK checks=65601`；场景历史指纹仍为 `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`。

随后，对本次源码包已经完成的隔离原生与专服新建/重开回读进行交叉核对。产品 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `b05050ced92442c84a5197d438a41fd82e00cc7b81c8e297799fba1f9b79ae17`，与 `run-v5-s1-native-verification/logs/latest.log` 的 `V5_S1_PACKAGED_OK` 一致。原生 reopen 回读 `V5_S1_NATIVE_OK reopen=true reads=6291456 chunks=3 full_height=8192`，并记录 143 根花岗岩和 625 根砂岩基岩列。

隔离专服回执位于 `run-v5-s1-world-verification/trials/world-20261024-v5-water-base-path-r4/`。fresh 与独立 JVM reopen 均为 `actual_world=true client=false`、`block_reads=14680064`、历史指纹同上和相同产品 SHA；fresh 的未访问目标区块处于 `minecraft:structure_starts`，reopen 后为 `minecraft:full`。

这些证据只覆盖绑定状态、原生高度图/存储与服务端保存重开的一致性。它们不构成客户端创建、探索、视觉或交互证据；本轮未启动客户端、未创建或修改任何玩家存档、未提交或推送。更重要的是，零水计划不是基岩湖、局部湖冰、出入口或水文内容的实现证据，古冰同域初态及第一部分 79 项的完整验收状态不变。

## 17. 当前工作树针对性回归与 continuation-c 新世界重开（2026-10-24）

在 `codex/v5-s1-minimal-scene-20261024` 工作树以 Gradle 9.2.1 重跑：

```powershell
gradle --no-daemon --no-configuration-cache verifyV5S1Scene verifyV5S1Snow verifyV5S2PaleoGlacier
gradle --no-daemon --no-configuration-cache verifyV5S1NativeStorage verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-continuation-c
```

两条命令均 `BUILD SUCCESSFUL`。场景回归 `V5_S1_SCENE_OK checks=66914`，历史指纹 `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`；雪回归 `checks=65601 calibrated=false client=false`；有限合成 S2 古冰夹具 `V5_S2_PALEO_GLACIER_OK checks=7`，不代表现实校准或接入 S1。默认暖雪事件进入水量求解器的液态水为 `138.93989804694823 m3`，连续储水 `0.0 m3`、出口 `138.93989804694831 m3`、残差 `0.0 m3`，仍是开口排水对照而非湖泊。

当前产品 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `031f69338001d04243e63ac959e0eec4dff282bbe4d3c4ea8ab5f7aba2149e8a`。原生 QA fresh 与独立 JVM reopen 均读取 3 个全高区块、6,291,456 个方块，日志记录 `V5_S1_NATIVE_OK` 与同一 `V5_S1_PACKAGED_OK` SHA。隔离专服 run `run-v5-s1-world-verification/trials/world-20261024-continuation-c/` fresh 与独立 JVM reopen 均为 `V5_S1_IDENTITY_OK checks=36`、`V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064` 和 `V5_S1_WORLD_SAVED`；两轮均与上述产品 SHA、场景指纹一致。fresh 轮目标未访问区块为 `minecraft:structure_starts`，重开后生成到 `minecraft:full`。

这些是隔离专服和原生存储层工程证据，不是玩家客户端新建/探索/视觉验收，也不证明正水方块、湖泊、同域古冰现实输入或完整第一部分。用户授权仅限新测试世界；客户端窗口未出现在可用桌面应用清单，故没有通过界面操作建世界。本轮没有打开或修改玩家存档，没有提交或推送；第一部分仍为 `0/79`、配套 `0/6`。

## 18. 最终水边界有限证据修正（2026-10-24）

代码复核发现 `V5S1FinalWater` 曾将全部非出口外缘边声明为可挡水到 6143m；这没有终态几何或域外水文支持。现在每条非出口边仅按最终 PL 边较低端点高程提供有限 containment head，不把无流历史边界当现代水墙。场景回归逐边检查该上界，并注入足以超过真实地形边界的有限水量，确认返回 `BOUNDARY_UNKNOWN`、原生水计划拒绝；暖雪事件亦触及未闭合外缘而返回同一 UNKNOWN，不能称作已闭合排水。

最终复跑 `verifyV5S1Scene` 为 `BUILD SUCCESSFUL`、`V5_S1_SCENE_OK checks=66918`。计划器身份/预算/取消回归使用显式合成封闭边界控制，仅覆盖计划器契约，不构成 S1 地形证据。

本次未重建产品包，也未复验客户端、服务端或原生高度图；第17节哈希和隔离重开回执对应修正前源码。第一部分仍为 `0/79`、配套 `0/6`。用户授权的新测试世界操作未执行：桌面应用清单没有 Minecraft 客户端窗口。未打开或修改玩家存档，未提交或推送。

## 19. 边界修正包原生与专服验证（2026-10-24）

为关闭上一节所列服务端证据缺口，先更新原生 QA 探针：默认无水 S1 干态仍验证零方块水；独立的有限现代水收据若遇未支持周界必须得到 `WATER_UNKNOWN/BOUNDARY_UNKNOWN`，不得再把旧“全部出口”假设当通过条件。随后运行：

```powershell
gradle --no-daemon --no-configuration-cache verifyV5S1NativeStorage verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-boundary-fix-r2
```

结果 `BUILD SUCCESSFUL`。新包 `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `4e6548f78ce5124abae0e1256e1a2d0e0b4df81cf810d7e00346ca2767c865e6`；原生 QA fresh/reopen 均加载 GeoLab、`V5_S1_NATIVE_OK` 各读 6,291,456 个方块（3 全高区块），水夹具回执为 `finite_receipt_rejected=WATER_UNKNOWN boundary_reason=BOUNDARY_UNKNOWN`，干态三段原生存储读取 12,288 个方块且立方水计数为 0。

隔离专服在 `run-v5-s1-world-verification/trials/world-20261024-boundary-fix-r2/` 新建并保存测试世界，再由独立 JVM 重开。fresh/reopen 回执均含同一包 SHA 与历史指纹；各检查 36 项真实存档身份、7 个全高区块、14,680,064 次读取，`actual_world=true client=false`。fresh 未访问目标区块为 `minecraft:structure_starts`，重开后达到 `minecraft:full`。这是当前边界修正包的加载、固体/雪/岩性生成和服务端存档重开证据；不等于客户端视觉验收，也不声称正水体或湖泊已实现。客户端应用仍未出现在桌面应用清单，本轮没有使用坐标或替代界面手段；玩家存档未动，未提交或推送。79 项与 G01–G06 仍未完成。

该次边界修正的首轮场景回归为 `V5_S1_SCENE_OK checks=66906`，随后逐边上限与边界外溢负例复验为上文记录的 `checks=66918`，历史场景指纹保持 `8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a`。第19节进一步记录了修正后包的原生与隔离专服 fresh/reopen 证据。边界真实性仍只是局部进展，不代表水系统或湖泊完成；W05/G01 及 79 项范围仍未验收。本轮未提交、推送，也未触碰玩家存档。

## 20. 真实开发客户端新建、渲染和保存重开（2026-10-24）

本轮在同一 V5 分支运行 `runV5S1DevelopmentClient`，通过真实 UI 选择 Scientific Region Terrain、确认有限 S1 开发场景并新建 `V5-DEV-TEST-20261024`。存档仅位于 `run-v5-s1-development-client/saves/V5-DEV-TEST-20261024`；未打开或修改玩家存档。创建后观察到岩谷、浅色岩性带及灰色接触斑块，F3 出生坐标为 `4.500 / 1044.000000 / 10.500`。随后保存返回标题，从世界列表重开同一测试世界，地形与坐标一致，再次保存并正常退出；日志记录两次所有维度保存及客户端 `Stopping!`，Gradle 最终 `BUILD SUCCESSFUL`。

实际客户端为 Minecraft 26.2 / NeoForge 26.2.0.76，运行 Java 25.0.2。资产任务需要 Java 21；默认 JDK 25 导致下载 JDK 21 的网络探测失败，改用本机既有 `.minecraft/runtime/java-runtime-delta`（Microsoft OpenJDK 21.0.7）作为本次进程 `JAVA_HOME` 后启动成功，未修改构建配置或安装运行时。

```powershell
$env:JAVA_HOME="$env:APPDATA\.minecraft\runtime\java-runtime-delta"
$env:PATH="$env:JAVA_HOME\bin;$env:PATH"
$env:GRADLE_USER_HOME='.gradle-local'
.\.gradle-local\wrapper\dists\gradle-9.2.1-bin\2t0n5ozlw9xmuyvbp7dnzaxug\gradle-9.2.1\bin\gradle.bat --no-daemon --no-configuration-cache runV5S1DevelopmentClient
```

原始截图为 `run-v5-s1-development-client/screenshots/2026-10-24_21.14.04.png`（初次 F3）、`2026-10-24_21.14.33.png`（岩谷）、`2026-10-24_21.17.39.png`（重开 F3）。这些截图和本轮 `latest.log` 已复制到 `build/v5-evidence/client-20261024/`，避免后续启动覆盖日志。初次保存于 21:15:02 完成，重开保存于 21:18:12 完成，客户端于 21:21:02 正常退出。

该证据只覆盖当前源码/开发类路径客户端、出生点渲染与同一客户端 JVM 内重新启动集成服务端；不是第19节 JAR 的同包客户端验证，也不是独立客户端 JVM 重开。瞬时 FPS 和含暂停样本的遥测不作为性能验收；尚未核验完整探索路线、雪斑分布、正水体或现实校准。此前各节“没有客户端窗口”的表述保留为历史记录，当前客户端门槛以本节为准。第一部分仍为 `0/79`、配套 `0/6`，未提交或推送。

## 21. 可玩外延适配器（2026-10-24）

用户确认有限世界可以保留，但最终目标是可探索世界。为避免把有限 S1 的域外空值直接暴露给玩家，本轮增加独立的 `V5S1PlayableChunkGenerator`：

- 中心 `[-128,128]` 的默认 S1 支持仍由冻结历史、雪和岩性列提供；有限 `V5S1ChunkGenerator` 行为不变。
- 可玩模式通过 `runV5S1PlayableDevelopmentClient`/`geolab.v5S1Playable=true` 选择。域外由 `V5S1PlayableContinuation` 按世界种子、边界列和连续低频场求值，生成有实体支撑的干地形；同一坐标重复查询相同，边界第一列与 S1 相邻，不再设置 240m 世界边界。
- 适配器的域外高度/岩性不是已经批准的 S1 科学库存，不进入 `/geolab locate` 的 S1 候选清单，也不计入 79 项完成数。水、古冰、材料省域和其余专题仍未在外延中宣称完成。

纯回归：

```text
verifyV5S1PlayableContinuation verifyV5S1Scene
BUILD SUCCESSFUL
V5_S1_PLAYABLE_CONTINUATION_OK checks=18 finite_support_preserved=true outer_columns_deterministic=true hard_boundary=false scientific_inventory_excludes_outer=true
V5_S1_SCENE_OK checks=66926
```

本轮尝试启动 `runV5S1PlayableDevelopmentClient`，与此前两次客户端启动一样，日志只到资源加载/纹理初始化，桌面应用清单没有 Minecraft 窗口，因而没有创建、探索、保存或重开可玩测试世界。不能把这次启动当成客户端验收；失败原因和日志保留在 `run-v5-s1-playable-development-client/logs/latest.log`。有限开发世界 `V5-DEV-TEST-20261024` 和之前证据均保留。第一部分仍为 `0/79`，配套为 `0/6`，未提交、推送或安装玩家包。

随后对新增代码执行打包有限回归：

```text
verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-playable-adapter-finite-regression
BUILD SUCCESSFUL
V5_S1_WORLD_PACKAGE_OK sha256=064c27af87e49f27ee0a6864a4a2db063a2e2fb052f2aeee84cb882cfaf737ee
fresh/reopen: V5_S1_IDENTITY_OK checks=36
fresh/reopen: V5_S1_WORLD_OK actual_world=true client=false chunks=7 block_reads=14680064
fresh/reopen: V5_S1_OBSERVATION_WORLD_OK (fresh located_labels=3; reopen removed_snow_rejected=true)
```

该批次只回归有限模式，证明新增注册和边界策略没有破坏旧 S1 存档路径；不把可玩适配器本身计为已完成客户端验收。

## 22. 客户端启动与 PCL2 边界说明（2026-10-24）

本轮使用的是项目 Gradle 的 NeoForge 开发客户端，不是 PCL2：

```text
runV5S1DevelopmentClient       -> run-v5-s1-development-client
runV5S1PlayableDevelopmentClient -> run-v5-s1-playable-development-client
Minecraft 26.2 / NeoForge 26.2.0.76
```

资源和开发依赖使用项目 `.gradle-local` 缓存；Gradle 进程的 Java 21 复用了 `%APPDATA%\\.minecraft\\runtime\\java-runtime-delta`，游戏日志显示 Java 25.0.2。独立运行目录的 `options.txt` 是 `lang:en_us`，所以英文界面和首次配置不会继承 PCL2 的语言/设置。这些证据不证明 PCL2 当前实例配置；也没有打开或修改玩家存档。相同 Minecraft/NeoForge/模组/JAR 与身份下，生成逻辑应一致，但最终 PCL2 交付仍需以打包 JAR 的新测试世界做一次独立验收。

## 23. 可玩客户端复试（2026-10-24）

在保留上述边界的前提下再次运行 `runV5S1PlayableDevelopmentClient`。本次日志确认客户端进程加载了 GeoLab、Minecraft 26.2、NeoForge 26.2.0.76、OpenGL/NVIDIA 后端及全部纹理图集；桌面应用清单仍没有 Minecraft 可操作窗口，日志停在资源加载末尾。因没有可操作窗口，本次没有创建、探索、保存或重开可玩测试世界，随后已结束后台客户端进程。该复试不是客户端验收，也没有访问或修改玩家存档；日志保留在 `run-v5-s1-playable-development-client/logs/latest.log`。可玩外延当前仍只有纯逻辑回归和有限模式存档回归证据。

## 24. 可玩预设接线与隔离专服验证（2026-10-24）

为使可玩模式不依赖开发 JVM 属性，新增显式世界预设 `geolab:scientific_region_terrain_playable`。它使用已注册的 `geolab:v5_s1_playable` ChunkGenerator；客户端预设编辑器、创建身份拦截器和专服创建入口均接受该 ID，但保存的高世界契约仍规范化为 `geolab:scientific_region_terrain`。有限 S1 预设/生成器未移除，仍作为冻结验证夹具。

本轮先在隔离专服发现并修正两项接线错误：预设 JSON 的模型字符串落后于当前 `V5S1SceneGenerator.MODEL_VERSION`；专服维度准入把可玩别名直接传给了只接受规范 ID 的 `TallWorldAdmission`。修正后使用唯一 run ID `world-20261024-playable-preset-r3` 执行当前源码的真实打包 fresh + 独立 JVM reopen：

```text
verifyV5S1PlayableContinuation verifyV5S1Scene
BUILD SUCCESSFUL
V5_S1_PLAYABLE_CONTINUATION_OK checks=3244 ... hard_boundary=false ... alpine_feature_families=4 snow_columns=1106
V5_S1_SCENE_OK checks=66926 fingerprint=8148b2f0f5e1c6cd7cd0d4f145354caf23e1d20c599eeabfb875f1090ba93e6a

verifyV5S1WorldStorage -Pv5WorldRun=world-20261024-playable-preset-r3 -Pv5WorldPlayable=true
BUILD SUCCESSFUL
fresh/reopen: V5_S1_IDENTITY_OK checks=36
fresh/reopen: V5_S1_WORLD_OK actual_world=true client=false playable=true chunks=9 block_reads=18874368
fresh/reopen: V5_S1_WORLD_SAVED
product_sha256=8e251e69459fc1af7dc83f922fc23e0669664cc7ff856a2356e2fc81e09fe5f1
```

探针读取了中心冻结域、边界相邻域和两个远域区块；可玩模式世界边界大于 100000 格，不再使用有限模式的 240 格边界。该回归证明预设注册、实际区块落块、连续外域、保存与独立进程重开均可工作；`client=false`，所以仍不是 PCL2/客户端视觉验收，也不把 79 项或 6 项配套内容标记为完成。失败的 `r1` 只保留为诊断，不作为成功证据。没有安装玩家包、读取玩家存档、提交或推送。

## 25. 坡面沉积物耦合与可玩包重开（2026-10-25）

S1 场景模型升级为 `v5-s1-coupled-sediment-diffusion-history-v5`。暖雨期把 `STREAM_EROSION` 与 `HILLSLOPE_DIFFUSION` 放入同一历史演化；扩散只重新分配已有松散沉积物，不创造物质，也不代表坡面风化或崩塌。系数 `0.03 m²/年` 是工程情景参数，尚无地貌观测校准。新增干态反例要求在无雨、无侵蚀物源时坡面转移严格为零。当前实现和对照回归不将其解释为自然界普适参数。

针对性回归 `verifyV5S1Scene`、`verifyV5S1Snow`、`verifyV5S1PlayableContinuation`、`verifyV5S2PaleoGlacier` 均通过；场景 `checks=66931`，历史指纹 `b6fc3a51bf5e3f789dcd8918a066fb1e40e5995021defa45fdbd1a304a325290`，实际坡面转移 `74937.5290130806 m³`、50,176 项面间转移，干态无转移对照通过。雪回归仍是未校准逻辑回归；S2 古冰仍为独立合成夹具，不代表接入 S1。

当前 JAR `build/libs/geolab-0.3.8-playtest.10.jar` SHA-256 为 `ed4ad394122dbbe3042f4bf541139873d73abdb7898a43d6895900d0234c89f7`。同包隔离可玩世界 `world-20261025-diffusion-playable-r1` fresh 与独立 JVM reopen 均成功；分别检查 9/10 个全高区块、18,874,368/20,971,520 次方块读取。远端 `(64,-48)` fresh 后从 EMPTY 保存，reopen 后生成至 FULL；生成身份包含当前场景模型及临时外延模型。回执见 `run-v5-s1-world-verification/trials/world-20261025-diffusion-playable-r1/{fresh,reopen}.properties`。这是实际隔离专服世界证据，`client=false`，不替代客户端或 PCL2 验收；外延仍为临时解析干地形，不进入 S1 科学库存。

随后运行 `v5S1PlayableClientVerification`，以项目 Gradle/NeoForge 开发客户端加载该打包 JAR，独立目录为 `run-v5-s1-client-verification-20261025`；没有使用 PCL2，也没有打开玩家实例。客户端实际出现 Minecraft 26.2 / NeoForge 26.2 窗口，界面为英文并显示首次启动欢迎页；日志确认 GeoLab 和 `geolab` 资源已加载。英文来自新运行目录的独立选项/默认语言，不是改动 PCL2 语言设置。用户此前只授权新建、探索、保存重开测试世界；但桌面控制器拒绝了在“New World”设置页点击标签的坐标操作，理由是无法排除触及已有世界。本轮未尝试绕过该拒绝，也未创建或打开任何世界；随后从该新建表单正常关闭客户端，日志记录 `Stopping!` 且 Gradle `BUILD SUCCESSFUL`。因此本次不能记为可玩客户端验收。若之后明确授权继续，只能从当前空白新建世界流程开展，不得进入已有世界。

本轮仍未接触玩家存档或 PCL2 设置，未提交或推送。当前第一部分验收台账仍为 `0/79` 基本项、`0/6` 配套项；科学校准、完整专题路线、正水体、真实外延成因和游戏性能仍未验收。

## 26. 普通入口收敛与续批可玩专服重开（2026-10-25）

普通世界预设标签 `data/minecraft/tags/worldgen/world_preset/normal.json` 现在只列 `geolab:scientific_region_terrain_playable`，并在中英文名称中明确显示为“V5 S1 可玩原型”。有限 S1 生成器、配置和专用 QA 覆盖仍保留；本改动只收敛新建普通世界时的默认入口，没有迁移或改写旧存档，也没有把 S1 原型称为完整第一部分。

在当前 `codex/v5-s1-minimal-scene-20261024` worktree、Gradle 9.2.1 上运行；Gradle 启动 JVM 显式使用 MC 随附 Java 21，项目 Java toolchain 配置为 25：

```text
verifyV5S1PlayableContinuation verifyV5S1Scene
BUILD SUCCESSFUL
V5_S1_PLAYABLE_CONTINUATION_OK checks=3244 finite_support_preserved=true outer_columns_deterministic=true hard_boundary=false alpine_feature_families=4 snow_columns=1106 scientific_inventory_excludes_outer=true
V5_S1_SCENE_OK checks=66931 fingerprint=b6fc3a51bf5e3f789dcd8918a066fb1e40e5995021defa45fdbd1a304a325290

verifyV5S1WorldStorage -Pv5WorldRun=world-20261025-playable-resume-r1 -Pv5WorldPlayable=true
BUILD SUCCESSFUL
fresh/reopen: V5_S1_IDENTITY_OK checks=51
fresh/reopen: V5_S1_WORLD_OK actual_world=true client=false playable=true
fresh chunks=9 reads=18874368; reopen chunks=10 reads=20971520
next_chunk=(64,-48): EMPTY before save, FULL after independent JVM reopen
product_sha256=8cb3a967ca2ab8043082e8f1bc14a4964e15d56beee33bfd1bbb7f1590980dd0
```

原始回执位于 `run-v5-s1-world-verification/trials/world-20261025-playable-resume-r1/{fresh,reopen}.properties`。这是当前打包 JAR 的隔离专服创建、保存、独立 JVM 重开与远域续生成证据，`client=false`，不证明 PCL2、客户端视觉/操作或现实校准。退出保存期间记录一次约 5 秒等待告警；该批吞吐输出标记 `rendered=false acceptance=false`，没有性能验收。外延仍为临时解析干地形，不进入 79 项科学库存。第一部分台账保持 `0/79`、`0/6`；未操作玩家存档、未切分支、提交或推送。

## 27. 实玩断崖与 OOM 反馈修复原型（2026-10-25）

用户自行实玩后反馈：初始生成快，出生山谷外围出现孤立高台式陡降，远处没有同级高山；缓坡、小丘和积雪相对可信，但探索一段距离后降至约 5–6 FPS，保存退出时堆内存溢出。按本次明确边界，调查只读取项目日志、固定版本源码和离线数据，运行有预算的无窗口夹具；没有启动有窗口游戏或操作桌面。原测试世界 `run-v5-s1-client-verification-20261025/saves/V5-PLAYABLE-TEST-20261025` 保留，不重开、迁移或修改。完整调查见 [PLAYABLE-FEEDBACK-2026-10-25.md](PLAYABLE-FEEDBACK-2026-10-25.md)。

断崖确有生成错误：中心继承场景以 Y=1000 为出口基准，旧解析外延却按绝对 Y=166 计算，再用 192m 过渡。现在外延使用相同出口基准，过渡扩为 768m，模型升级为 `v5-s1-provisional-analytic-continuation-v2`。全过渡回归覆盖 40 条射线、角点、1536m 长度和多个种子/基准，修复前反例失败、修复后通过；五组采样的整数最大步长为 1 格/米，不能据此推导全局坡度或科学校准。有限模式保留，旧 v1 可玩生成器拒绝自动迁移，后续客户端复测需另建测试世界。

原日志在 12:31:43 记录 3714 个客户端区块，堆使用 8,070,901,216 / 8,405,385,216 字节，5.619 秒采样中 GC 占 4857ms；保存开始后 IO worker 与渲染线程先后报 `Java heap space`。这证明堆耗尽，没有唯一定位累计保留的来源。固定 26.2 源码另确认两条可收敛路径：本地连接的区块发送可绕过配额，保存/卸载路径可无限积压高区块快照。新增限定于注册的 8192 格科学高世界的发送与 IO mixin：发送批次最多 8 个且遵守原生配额，余项重新入队；活动写入达 8 时，在复制下一个脏区块快照前等待原生 IO 排空。普通维度维持原生行为。有界写入会引入同步等待，不等于总堆或帧时已有上限。

当前修复包为 `build/libs/geolab-0.3.8-playtest.11.jar`，SHA-256 为 `29fae188da8225772756c02b3a215ce29aec7cea59ac1c4439a1cfa1a2107ba7`。包内元数据、两项 mixin 注册及字节码、外延 v2 预设均回读通过，产品不含独立 QA 类。场景身份为 `v5-s1-cover-limited-regolith-history-v6`，历史指纹 `55c3330c8031228e7d12540ee00887cd8a229aa060b29f09524fc7da172cc61f`。纯回归通过：外延 617659 项、场景 66933 项、雪 65601 项（`calibrated=false`）。这些回归后仅规范了预设 JSON 两处换行；以下保存重开与类加载检查均使用上述最终 SHA。

无窗口复验将游戏堆限制为 2 GiB、可见处理器为 2 个，Gradle 堆为 1.5 GiB，任务串行且不重复下载资产：

| 夹具 | 当前同包结果 | 证据范围 |
|---|---|---|
| 可玩专服 `feedback11-playable-rc-20261025` | fresh/reopen 各读 9/10 全高区块、18874368/20971520 方块 | 真实新测试世界，独立 JVM 重开，远端 `(64,-48)` 从 EMPTY 保存后生成至 FULL |
| 原生发送集合 | 每轮 173322 项，最大批次 8，无丢失/重复，普通世界对照通过 | 经过 mixin 的原生集合夹具；`actual_network_send=false` |
| 保存压力 | 两轮各 16 个脏区块，峰值 8，触发等待，flush 后活动数 0 | 实际延迟 IOWorker；首次排空后才写入金块，独立 JVM 重开逐一验证 16 处修改 |
| 有限专服 `feedback11-finite-rc-20261025` | fresh/reopen 各读 7/8 全高区块、14680064/16777216 方块 | 保留有限身份；退出后峰值不超过 8、活动写入 0；不含延迟压力夹具 |
| 客户端发行类加载 | `GEOLAB_TALL_CLIENT_CLASS_PROBE_OK classes=12` | 无窗口 `clientData`；不证明客户端世界、渲染或 FPS |

两轮专服 Gradle 均 `BUILD SUCCESSFUL`，产品 SHA 与 fresh/reopen 回执相符。原始日志、回执和包检查见 [证据索引](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)。可玩 fresh 退出仍在 13:24:55 记录约 10 秒保存等待，13:24:57 保存完成；有限 fresh 亦有约 5 秒等待。因此这版只是保存内存压力与地形基准修复原型，不是发布候选，也没有证明长期探索不再 OOM。

另一个确认的结构性压力是客户端渲染：32 区块视距与 512 个垂直分段会预创建 `65 * 65 * 512 = 2163200` 个渲染分段，移动时还要遍历。未测得这些对象的堆占用、GPU 成本或实际帧时，不能把该计算冒充唯一 OOM 原因。本轮不修改玩家视距，不重写未经运行验证的渲染器；后续优先测量并处理这条路径。外延仍为临时解析适配器，坡面/积雪的视觉认可不替代现实校准，科学验收仍为 `0/79`、配套 `0/6`。当前分支和基线提交未变，没有切分支、提交或推送。

## 28. 渲染存储窗口与同包无窗口复验（2026-10-25）

继续遵守用户不启动有窗口游戏、不操作桌面的要求。固定版本 `RotatingSectionStorage` 源码显示，`ViewArea` 与 `SectionUpdateTracker` 各自按完整世界高度预分配；原生遮挡遍历的垂直范围则受相机视距限制。新增 `ScientificRenderSectionStorage`，用跟随相机的垂直循环窗口替代这两处存储，保留完整世界 min/max/height 元数据供 Octree 定位使用；重叠对象保持身份，新进入的分段调用原生重置语义，迭代仍覆盖所有已分配对象以供释放。这是有界预分配，不是稀疏按需分配。

挂钩只在构造参数匹配科学高世界 section 上下界时替换；其他高度维持原生存储。同样上下界的其他模组维度也会命中，不能将该选择说成按维度键隔离。32 区块视距下，每套条目由 `65 * 65 * 512 = 2163200` 降为 `65 * 65 * 65 = 274625`，少 87.3%；条目计数不等于堆字节节省，更不等于实测帧率。

当前包 `build/libs/geolab-0.3.8-playtest.12.jar`，SHA-256 `a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`。包回读通过元数据、发送/IO/渲染窗口三项 mixin 注册及字节码、窗口存储与内部 Window 类、外延 v2 预设及零独立 QA mod/类条目。产品仍包含主源码中的运行探针，不能泛称“没有测试类”。场景/历史身份与第27节相同；生成逻辑未因渲染存储改动而变化。

以下检查均使用该最终 SHA，Gradle 串行、最多两个 worker，游戏堆 2 GiB、可见处理器 2，Gradle 堆 1.5 GiB；专服均为独立测试目录、回环地址/随机端口及 `--nogui`。

| 检查 | 结果与边界 |
|---|---|
| `runTallClientClassProbe` | `BUILD SUCCESSFUL in 26s`；3853879 项存储检查，实际变换后的 tracker 构造挂钩通过，ViewArea 类变换通过，原有 12 类检查通过；`game_window=false` |
| 可玩 `feedback12-playable-final-20261025` | `BUILD SUCCESSFUL in 1m 18s`；fresh/reopen 为 9/10 个全高区块、18874368/20971520 次读取，各 51 项身份检查；远域从 EMPTY 到 FULL |
| 可玩发送/保存 | 各 173322 项发送集合检查；延迟真实 IOWorker，16 个脏区块，峰值 8、等待 1 次、flush 后 0；独立 JVM 重开验证全部 16 处修改 |
| 有限 `feedback12-finite-final-20261025` | `BUILD SUCCESSFUL in 1m 1s`；fresh/reopen 为 7/8 个全高区块、14680064/16777216 次读取，各 51 项身份/173322 项发送集合检查；有限身份保留，退出后活动写入 0；不运行延迟压力夹具 |

存储探针覆盖边界、域外相机、传送、无别名、迭代/释放覆盖、脏状态重入与重叠对象身份；单轴移动一段重置 4225 个值。渲染部分使用无 GPU 的渲染值夹具，没有实际构造 ViewArea、创建 GPU 或显示世界；该证据不能替代客户端渲染、帧率与长期飞行。可玩 fresh 从 14:20:33 开始保存至 14:20:42 完成，中间仍有保存容量等待告警；有限 fresh 保存退出约 5 秒。因此尚不能称保存顺畅或 OOM 已修复，生成缓存等其他累计保留路径也未被排除。

同包回执、独立进程日志、客户端日志、包检查和 SHA 清单已归档至 [证据索引](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)。断崖修正不等于现实地貌校准，外延仍为临时解析场。实际渲染、持续探索、网络发送、完整科学内容及性能验收均未完成；台账保持 `0/79`、`0/6`。原反馈世界保留；未启动有窗口游戏、操作桌面、修改玩家设置、切分支、提交或推送。

## 29. 有界探索、原生卸载与独立进程回读（2026-10-25）

按用户本轮反馈继续排查累计内存。检查当前 V5 生成器、原生映射和解析外延，未发现按坐标不断增长的缓存；生成器仅保存一个冻结场景和可选水计划。这是代码检查结论，不代表 Minecraft 原生层或客户端没有保留。此次只扩展独立 QA 和 Gradle 开关 `-Pv5WorldExploration=true`，没有改动产品生成或运行代码，`.12` 包 SHA 仍为 `a28009ba95ead803ae947685c52c7e9fdd3c842e7ef17c2b909e7ec634155ab4`。

`verifyV5S1WorldStorage -Pv5WorldRun=exploration-native-20261025-a -Pv5WorldPlayable=true -Pv5WorldExploration=true` 在 1m 53s 内通过。游戏堆 2 GiB、两个可见处理器、Gradle 堆 1.5 GiB、任务串行，运行固定新建测试目录中的无窗口专服。先完成原有全高、身份、发送和延迟 IO 检查，再分八批访问 64 个远域 FULL 区块，每批显式保存并等待正常原生 tick 卸载；不额外调用卸载 tick，也不手动移除票据。首次写入的 64 处绿宝石标记均由独立 JVM 重开后回读验证。每批所有已访问目标均退出 `getChunkNow`，可见 holder 为 0、活动写入为 0，退出亦为 0。最大六个 drain tick 包含五次连续不存在检查，不能当作实玩卸载时延。

首次生成的八批回收请求后堆采样约 338–339 MiB，没有随批次持续增长；重开为约 166–196 MiB。最终批次采样中已回收的弱引用为 fresh 56/64、reopen 64/64；停止后回执为 61/64、64/64，未把残留引用推断为泄漏或指定未测得的原因。GC 请求是建议操作，非强制保证；未请求 GC 的基线堆不能与后续采样直接比较。整轮 holder 峰值 2831/3335 包含初始夹具和中间邻区块，不是 FULL 区块驻留数。首次批次 flush 为 5660ms，后续为 1859–2214ms；保存性能仍存在明显缺口。

这只证明小规模、逐批显式保存后的服务端卸载与部分对象回收，不能替代 3714 个客户端区块同时驻留、连续飞行、实际渲染/GPU 或 FPS 测试，亦不证明原 OOM 已消除。本轮原始进程日志、回执、八批 TSV、命令与哈希见 [探索证据](../feedback/evidence/V5-PLAYABLE-OOM-20261025/exploration-native-20261025-a/RUN.md)。没有启动有窗口游戏、操作桌面、修改原世界或玩家设置；分支/HEAD 不变，未提交或推送。科学验收仍为 `0/79`、`0/6`。

## 30. 连续访问、原生保存容量通知与 .13 同包回归（2026-10-25）

新增 QA-only `-Pv5WorldStreaming=true`，要求同时启用可玩探索夹具。每批访问八个远域 FULL 区块，经两次正常 tick 后继续下一批，不逐批 flush、join IO 或请求 GC；最终等待所有目标退出 `getChunkNow` 且活动写入为零连续五次。初始一次 flush 仅隔离前序夹具。未改动产品的 `.12` 基线 `streaming-native-20261025-a` 在 1m 42s 内通过，独立 JVM 回读全部 64 处绿宝石和前序 16 处金块。峰值采样堆 fresh/reopen 为 1868038144/1246232576 字节，最终 drain 93/48 tick；这些稀疏采样不是保留堆或泄漏证据。

当前产品 `build/libs/geolab-0.3.8-playtest.13.jar`，SHA-256 `8833450c3955ac63ded3b1deda19bac9804d6e3a02ab9e4e5f831d46064aac56`。继续保留八个活动原生写入上限，只将满额等待从整条 `synchronize(false)` barrier 改为任一原生写入完成后释放一个槽。锁与轮换 future 防丢通知；等待时不泵服务端任务，避免重入保存突破上限。固定 26.2 的 `lambda$save$0` 在成功/已处理失败路径减计数后通知，mixin 原生运行已验证。最终 flush 仍等待全部写入。这仍是同步背压，不能保证 tick 平滑；未实施推迟卸载，以免将积压转移为持有完整区块的无界队列。地形生成与历史身份未变化。

`.13` 的 `streaming-slot-20261025-a` 在 2m 23s 内通过（含编译，不是对照性能计时）。两轮实际延迟 IOWorker 压力夹具均达到峰值八、等待八次、在仍有其他写入时恢复八次，flush/退出后为零；独立 JVM 核对全部 16 处金块和 64 处绿宝石。连续访问逐批 flush/GC 请求均为零。峰值采样堆 1902641152/1485970880 字节，最终采样堆 1502609408/1189895968 字节，最终 drain 162/46 tick；最大单批同步访问 596/412ms。fresh drain 比基线更长，仍有服务端落后告警，不能宣称节省堆、帧率改善或保存顺畅。

同一 `.13` 包另在 1m 23s 内完成有限 fresh/reopen（7/8 全高区块、14680064/16777216 次读取、有限身份保留、退出写入零）、无窗口客户端类/存储验证（12 类、3853879 项）、外延/场景/雪回归（617659/66933/65601 项，雪仍未校准）。包回读确认版本、三项相关 mixin/字节码、容量 future、存储 Window、外延 v2 与独立 QA 排除。独立 QA 不在产品中，主源码运行探针仍在，不能泛称无测试代码。

命令、回执、原始日志、TSV 与新旧包分开的哈希见 [更新后的证据索引](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)。无窗口夹具均限制两个可见处理器、2 GiB 游戏堆、1.5 GiB Gradle 堆并串行运行。未启动有窗口游戏、操作桌面、改动玩家存档/设置、切分支、提交或推送。完整客户端累计驻留/渲染/网络和原 OOM 仍未复现；科学验收仍为 `0/79`、`0/6`。

## 31. 无窗口原生渲染对象分配诊断（2026-10-25）

本批仅扩展独立 `clientHooksQa` 与 Gradle 验证门槛；产品源码、版本和 `.13` 包 SHA 均未变化。新增夹具实际构造固定版本的 `RenderSection`，以仅填充锁和空 GPU buffer map 的 dispatcher 执行原生 CPU 构造、坐标重置与网格 close。未调用会分配 GPU 的 dispatcher 构造器，未创建 ViewArea、Minecraft 单例、窗口或世界。CPU 网格验证重叠保留、水平离开窗口的释放/复用、垂直重叠保留、传送释放及旧网格不重复 close；不代表 GPU 资源或异步编译任务生命周期验收。

`runTallClientClassProbe` 在 29 秒通过，新增 20 项检查及原 12 类/3853879 项窗口检查均通过。当前线程累计分配计数：原生全高 radius=8 构造 147968 个 section、33906632 字节；窗口 radius=8 为 4913 个、884608 字节；窗口 radius=16/32 为 35937/274625 个、6468792/49432632 字节。连续横移 32 个 section 不再构造 RenderSection，但原生 AABB 更新仍有分配，窗口 radius=32 合计 8654336 字节。未创建原生全高 radius=32，不外推其节省字节，也不把累计分配当作保留堆或 FPS。

决定保留窗口存储改动；当前证据不足以将原先约 8 GiB 堆耗尽归因于渲染元数据，更不能证明长期飞行 OOM 已消除。方法、原始日志、独立 QA JAR/源文件与哈希见 [分配诊断证据](../feedback/evidence/V5-PLAYABLE-OOM-20261025/native-render-allocation-20261025-a/RUN.md)。本轮继续限制两个处理器、2 GiB 测试堆、1.5 GiB Gradle 堆及串行运行。未操作桌面、玩家存档/设置或启动器，未切分支、提交、推送；有限原型保留，验收仍为 `0/79`、`0/6`。

## 32. 区块内部重复方块数组与 .14 同包回归（2026-10-25）

当前修复原型为 `build/libs/geolab-0.3.8-playtest.14.jar`，SHA-256 `4989620532f5e5abbd28cc38626ea815a4b8387c307c948f088a5dc742847349`。在 V5 生成后和科学高维度原生整区块收包后，对同一区块的相同打包方块数组共享不可变载荷；容器、调色板、锁保持独立，修改和可变原始数组导出前复制。没有全局池，不变更地形、线格式或存档生成身份。原生序列化会触发保守分离，磁盘重载未新增压缩挂钩，已导出或修改的数组后续刷新不保证重新共享。

刻意覆盖岩性边界的九个区块中，首次收包的方块数组载荷合计从 1646592 降至 47104 字节，减少 97.1%；仅为该样本数组载荷，不能外推为整机堆、客户端总内存或 FPS 改善。原生整区块读包和刷新共18次，逐方块/群系比对、原生复制后独立修改、原始数组别名、超过四位的调色板扩容及普通维度对照通过。测试使用独立 LevelChunk 和真实服务端上下文，不发布到世界缓存，没有真实网络投递或客户端世界。

同一 `.14` 包通过可玩 fresh/独立 JVM reopen（9/10 全高区块）、两轮实际延迟 IO 压力（各16处修改、八个活动写入上限、八次部分恢复，重开逐一核对），以及有限 fresh/reopen（7/8全高区块、有限身份保留、退出写入零）。客户端发行类变换包括新增收包挂钩，通过原12类、3853879项窗口和20项原生CPU渲染分配检查。外延/场景/雪回归为617659/66933/65601项，雪未校准。有限/客户端/纯逻辑合并任务1m31s通过；不是性能基准。

详细方法、限制、回执、原始日志、QA与生产源码、包回读及哈希见 [当前证据索引](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)。保存仍需数秒，不认证顺畅；`.13` 的连续访问结果不能作为 `.14` 同包证据。没有启动窗口、操作桌面、修改原世界/设置、切分支、提交或推送。实际GPU渲染、持续玩家飞行、总保留堆和原OOM消除仍未验证；完整科学验收保持 `0/79`、`0/6`。

## 33. 原生读盘共享补齐与 .15 同包回归（2026-10-25）

新增回归先在不改生产代码的 `.14` 包上复现：独立 JVM 重开到区块 `[-8,-8]` 时，序列化前仍有 `415744` 字节内容相同却各自分配的方块数组；Gradle 预期失败，服务端正常保存退出，未生成成功 reopen 回执。失败日志、fresh 回执与精确 QA JAR 见 [基线证据](../feedback/evidence/V5-PLAYABLE-OOM-20261025/loaded-baseline-20261025-a/RUN.md)。没有通过放宽断言掩盖遗漏。

修复包 `build/libs/geolab-0.3.8-playtest.15.jar`，SHA-256 `c80cdeda4cf68bdf8cbbdea4227831aa1916c190064044d7a9a54f26f08a6bd0`。新增 `ScientificLoadedChunkStorageMixin` 在 `SerializableChunkData.read` RETURN、原生发布前复用区块内共享，仅限实际 V5 生成器与注册科学高维度，公共方法再核验精确高度。固定源码的 FULL 返回 ImposterProtoChunk，其 `getSections()` 暴露包装区块；proto 返回自身。独立原生 NBT 控制覆盖 FULL/proto、普通 Nether 不变、修改/复制及原始导出别名隔离；实际读盘由独立 JVM 回归另行证明。地形、历史、生成身份和存储格式不变，无全局池。

`.15` 可玩 fresh/reopen 与无逐批 flush/GC 的64目标连续访问在1m55s通过；9/10全高区块、18874368/20971520次读取，16金块与64绿宝石全部独立重开核对。两轮实际延迟IO压力峰值八、部分恢复八次，flush/退出活动写入为零。九个边界采样区块序列化前方块数组 fresh/reopen 均为47104字节、重复载荷零，旧包reopen为1646592；线字节仍1733165/1686297。序列化仍触发保守分离，已导出/修改的独占数组不保证重新共享，不能称持久压缩或总堆减少。

连续访问峰值采样堆1895825408/1318584320字节，最终采样1460666368/1201668096；最终drain为146/36tick，最大同步批次663/341ms。fresh仍有服务端落后告警，保存约五秒，不认证堆改善、流畅保存或FPS。无玩家、真实网络和GPU的有界专服夹具不能证明原长飞OOM消除。

同包有限fresh/reopen（7/8全高区块、14680064/16777216次读取、有限身份保留、退出写入零）、无窗口客户端（12类、3853879项窗口和20项原生CPU渲染检查）及外延/场景/雪（617659/66933/65601项，雪未校准）合并1m24s通过。包回读确认版本、公共读盘mixin/字节码、存储类及独立QA排除；主源码运行探针仍存在。[证据与哈希](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)区分失败基线和成功包。全程两个可见处理器、2GiB游戏堆、1.5GiB Gradle堆并串行；未打开窗口、操作桌面、玩家存档/设置或启动器，未切分支、提交、推送。可玩外延仍是临时解析场，科学验收仍为 `0/79`、`0/6`。

## 35. 终端干态碎屑重力调整与 .17 同包回归（2026-10-26）

新增 `SparseTalusRelaxation`，对精确绑定的稀疏网格 primal edges 执行有界、准静态、封闭外缘的库存搬运。单边搬运量显式考虑两端控制体面积及孔隙度，只转移既有固体，不挖新基岩、不制造物源、不越界输出；`TALUS` 转移进入逐节点物质核算。256 sweep 内未稳定或工作/算术失败返回 UNKNOWN，不发布失败 trial。1e-7m 薄层留在账内。S1 的0.7坡降和容差未校准；图边稳定不等于三角连续坡度界或方向无关的连续模型。摘要中的 hillslope volume 仍只指线性扩散，talus须单独读转移账。

曾尝试暖雨与准静态重力同时执行，小尺寸(seed75、9x11、8m)场景触发已存在的未支持湖泊水力保护并返回拒绝；没有删水或放松检查。因终态水路尚未闭合，当前版本改为先执行原暖雨前缀，再增加雨量为零的 `terminal-dry-debris-adjustment` 阶段。这只是阶段分离近似，不是湿碎屑耦合、崩落/运移物理或完整第一部分因果史。该负向诊断原始输出未归档，非复现验收证据。详细方程、源项截断、边界和科学缺口见[模型说明](S1-TALUS-RELAXATION-2026-10-26.md)。

S1 对有覆盖生产显式允许不高于1e-12m/年源项截断，不切基岩、不记沉积；最多2000年对应单节点忽略源项深度上界2e-9m，不是非线性末态误差界。该参数进入身份指纹；旧构造函数仍严格拒绝不可表示的正生产。

当前包 `build/libs/geolab-0.3.8-playtest.17.jar`，SHA-256 `3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`，历史指纹 `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7`。纯求解/场景/雪/外延/S2回归通过：Landscape236、S1场景67482、snow65601（calibrated=false）、continuation617659、S2合成古冰9；共享 chronology/history reconstruction/final water/rock 回归另行通过（包括 process131、reconstruction work11743250、hydrology182、water transfer120、voxel187、rock provenance11、identity reuse12672）。初始共享 diffusion fixture 失败日志保留；修正夹具后第二轮通过，不把失败记录覆盖为成功。

真实隔离专服同包新建和独立 JVM 重开均通过。可玩 fresh/reopen各扫描9/10全高样区块，18874368/20971520读取；有限fresh/reopen各扫描7/8区块，14680064/16777216读取。额外的重力方块见证在两模式 fresh 和 reopen各读取86个改变高度列，回执 `gravity_changed_columns=86`。可玩层另通过16处延迟IO修改独立重开、64,-48区块 EMPTY→FULL；新版本本轮没有运行64目标连续探索。无窗口类转换/客户端探针通过，但无游戏窗口、GPU、玩家客户端实际世界或帧率验证。原始Gradle日志、fresh/reopen服务器日志、回执、section TSV及精确包见[证据索引](../feedback/evidence/V5-TALUS-20261026/README.md)。

这证明本包的有限与可玩场景确实写出并重开了重力改变后的原生区块，不证明该地貌符合现实、物质过程闭合于外部自然域、外延完整或适合发布。长飞帧率/内存、保存顺畅、客户端渲染、参数校准、真实湖泊/湿碎屑与79项基本内容/6项配套均未完成，验收仍为 `0/79`、`0/6`。全程未开窗口或操作桌面/玩家存档/启动器；分支与HEAD未变，未提交或推送。

## 37. M06/F08 最小输送—壁脚见证切片（2026-10-27）

没有新增崩落或锥体过程。`V5S1DebrisFeatureWitness` 绑定场景、历史、网格和 TALUS 构成模型指纹，只读取 `terminal-dry-debris-adjustment` 中的既有 `TALUS` transfers。它按源/受体累计固体量，建立有界无向连通走廊，并仅把“正 TALUS 净输入、最终有沉积库存、处于主 TALUS 稳定判据内、且已映射到有限 GRAVEL/Sediment footprint”的受体标为 `candidateApronOrWallFoot`。这是真实物料账见证，不是锥、坡裙、崩落源疤、离散块石或 runout 实现；S27 只能保持 candidate/partial。

C1 拒绝外部固体输入、终端外缘输出、缺少唯一完整终端 epoch、foreign mesh/talus fingerprint、无 TALUS transfer、负/非有限 transfer，以及超过 1,000,000 笔 transfer 的工作。每一笔 TALUS 只计一次；终端前后节点沉积差必须与受体减源闭合；主边稳定检查与 `V5S1Checks` 使用相同的“有松散沉积库存才约束”规则。C2 在候选节点对应的有限控制体 footprint 内扫描实际一米列，确认已有 GRAVEL 投影，而不是用外延解析 `Feature.TALUS` 冒充生产结果。

`verifyV5S1DebrisFeatureWitness` 通过：`V5_S1_DEBRIS_WITNESS_OK checks=7 candidates=69 corridors=9 talus_transfers=1324`，最终 fingerprint `78d6458376d63c14d55dae17cb63300713505cf835adebfcd7068833dc7bfd93`。首轮错误实现曾把所有边无条件当作松散物稳定约束，暴露并修正为与 C1 一致；随后单列整数映射又暴露中心控制体不等于单列，改为在对应半控制体范围内核对真实 GRAVEL，并显式区分 ledger receiver 与 native projection omission。失败日志保留在同目录，最终日志为当前通过证据。

这只推进 M06/F08 的有限 witness，未改变可玩外延、湿态水文或方块写入器，也不增加完整 Part1 完成率。性能方面仍保留 `.17` 长程探索的近2GiB峰值与服务器落后告警，不把这条内容切片宣称为性能修复或发布能力。

## 36. .17 有界连续探索与独立重开补测（2026-10-27）

保持第35节 `.17` 产品及 SHA-256 `3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`，只在新建隔离QA世界运行无窗口专服。`verifyV5S1WorldStorage -Pv5WorldRun=v5-talus-exploration-20261027-a -Pv5WorldPlayable=true -Pv5WorldExploration=true -Pv5WorldStreaming=true` 在2m5s通过；限制两个可见处理器、2GiB游戏堆、1.5GiB Gradle堆且串行，不逐批 flush 或请求GC。第35节“没有运行64目标连续探索”仅指10月26日批次，本节补足当前产品的受测服务端探索路径。

fresh/reopen各完成八批、64目标，最终目标驻留及活动写入均零，保存快照峰值八。重开验证64处探索编辑和16处保存压力编辑；两轮也均核对86个重力改变列。峰值采样堆2094006272/1201668096字节，最终1203240960/911736832字节；最大卸载等待154/168tick，最大同步访问批次670/618ms。回执时弱引用回收32/64和0/64只是观察值，目标卸载不证明所有堆引用已释放。

两轮均有服务器落后告警：3282ms/65tick和5325ms/106tick。首次峰值堆接近2GiB上限；有界运行未发生OOM不能证明保留堆改善或原客户端OOM消除。系统报告还出现Windows Perflib查询错误及OSHI进程详情空指针，故进程RSS遥测未获验证。该专服夹具不覆盖GPU、真实客户端飞行、网络或FPS，不与旧`.13`非受控运行作性能改进对比，也不作为发布验收。

完整命令、逐批堆/存储采样、fresh/reopen回执和原始日志见[同包探索证据](../feedback/evidence/V5-TALUS-20261027/RUN.md)。未改生产代码、切分支、提交、推送，未打开有窗口游戏或操作桌面/玩家存档；验收仍为 `0/79`、`0/6`。

## 34. 只读发包保留共享与 .16 同包回归（2026-10-25）

固定 26.2 源码显示 `PalettedContainer.Data.getSerializedSize/write` 都调用可变原始数组导出，触发共享包装的保守分离。新增回归先在未修改的 `.15` 上失败：`Native size query detached shared payload`。服务端正常保存退出，未把失败当成功新建/重开；精确 QA 和失败日志见 [基线](../feedback/evidence/V5-PLAYABLE-OOM-20261025/wire-share-baseline-20261025-a/RUN.md)。

修复包 `build/libs/geolab-0.3.8-playtest.16.jar`，SHA-256 `0919ce978690f0ad61d3b77be29b62b3efd29d15736ed6e7da9f06a7b8c39799`。新增公共 `ScientificPackedSerializationMixin` 只处理已有 Shared 包装；大小查询读内部数组长度，写包逐个复制 long 值到原生缓冲，不导出数组引用。保留原生 bits/palette/payload 顺序和外围容器锁；普通原生存储走原方法。可变导出/修改仍先分离。无全局池，不改变地形、历史、生成身份或存储格式。

`.16` 可玩新建/独立 JVM 重开与 64 目标无逐批 flush/GC 连续访问在2m通过；9/10全高区块、18874368/20971520次读取，16金块和64绿宝石全部独立回读。八轮原生大小查询/写包保持源、同伴、复制体的 backing 身份，与共享前原生线字节逐字节相同，随后修改复制体不影响源。原有 FULL/proto/普通维度、raw 导出、palette resize 对照继续通过。九个边界采样区块在发包前、发包后、保存复制和原生全区块接收后的方块数组载荷均为47104字节，相同却独立载荷为零；旧 `.15` 发包后为1646592字节。独立 section 读取在全区块整理前仍为1646592，线字节仍1733165/1686297。已导出/修改的独占数组不保证重新共享。

连续访问峰值采样堆1942487040/1334238624字节，最终1441792000/1111040480；最终drain132/37tick，最大同步批次644/371ms，退出后弱引用各32个已回收。两轮延迟IO峰值八、部分恢复八次，flush/退出写入零。fresh仍有落后告警，16:27:04至16:27:09保存约五秒。上述载荷账不是保留堆或受控性能对比，不能证明FPS改善、保存顺畅或原OOM消除。

同包有限新建/重开7/8全高区块、14680064/16777216次读取，身份保留、退出写入零；无窗口客户端确认两个发包挂钩变换，12类、3853879项窗口与20项原生CPU渲染检查通过；外延/场景/雪617659/66933/65601项通过，雪未校准。合并任务1m33s通过。原始进程日志、回执、TSV、精确QA、相关源码及包回读见 [证据索引](../feedback/evidence/V5-PLAYABLE-OOM-20261025/README.md)；本轮没有保存完整Gradle终端日志，不补造原始记录。全程两个可见处理器、2GiB游戏堆、1.5GiB Gradle堆且串行，无窗口/GPU/玩家客户端飞行。未操作桌面、原世界/玩家设置或启动器，未切分支、提交或推送。科学模型仍未校准，可玩外延仍是临时解析场；验收保持 `0/79`、`0/6`。


## 38. 受体坐标、定位及真实重开门禁接线（2026-10-27）

以远端 V5 `cdf79f72` 为起点，在独立 `codex/v5-generation-chain-20261027` 推进已有 TALUS 链。witness-v2 将69个受体候选绑定为确定一米列观察点，按冻结三角网格最大重心权重确定控制体点归属，共边以节点ID稳定决策；0个投影遗漏、9条走廊、1324笔转移。归属回归排除8060处邻控制体砂砾列。该点归属不表示整格砂砾物源单一，也不是锥裙或崩落形态验收。

新增现有 `/geolab locate debris_receiver` 的有限站点搜索，后台仅准备一次见证，取消进入编译；服务器线程以显式场景绑定见证检查目标原生砂砾及覆盖状态，不重编整套见证。QA新增现场清单、逐列砂砾/基岩接触读取、修改拒绝并恢复、已存FULL检查和独立JVM重开清单/摘要一致门禁，已进入 `verifyV5S1WorldStorage`。

Java25/Gradle9.2.1可用，正式依赖解析被 `maven.neoforged.net` HTTP403阻断，尚未进行完整MC编译或新增真实世界门禁。覆盖层编译本轮纯Java observer/search及测试，以历史 `.17` JAR供其他依赖：witness360、搜索26、S1场景67482、雪65601、外延622779、S2合成夹具9通过；原历史指纹保持 `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7`。Gradle新增任务帮助配置通过。初次场景回归旧oracle错误假定所有标签都是裸岩列，修正为原三列标签和独立站点oracle后通过，失败记录保留。

没有新JAR、部署或玩家存档修改；实际现场、重开、客户端和科学校准不能据覆盖层通过而登记完成。当前0/79、0/6不变。后续先正式编译并在新测试ID验证有限/可玩两模式现场与重开，不展开源疤、锥裙、湿态耦合等新前置。详见[本地交接](HANDOFF-GENERATION-CHAIN-2026-10-27.md)与[本轮证据](../feedback/evidence/V5-DEBRIS-SITES-20261027/README.md)。
