# V5 已实现切片的成因、定位与证据映射

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

日期：2026-11-01。用途：落实 [06 开发与验收](06-DELIVERY-AND-ACCEPTANCE.md)第 3 节与 [07 首期范围](07-PART1-ALPINE-BARE-ROCK-SCOPE.md)第 7 节要求的内容映射，为 G05 提供最小教学说明。本文整理当前源码和既有交付记录，**没有新增模型、运行 Minecraft、重跑历史测试或验收任何内容**。第一部分完整验收仍为 **0/79、0/6**；各 ID 的状态仍以[实施台账](PART1-IMPLEMENTATION-LEDGER.md)为准。

最新版本及崩溃调查边界见 [11 月 1 日交接](HANDOFF-2026-11-01.md)。当前交付为 `.40`，v33；下述 `.37`—`.39` 的同包证据分别属于各自产品，不能合并成 `.40` 的新测试结果。以下坐标是历史记录的 seed73 创造测试世界观察点，不是已验证的步行路线或安全出生点。本轮未访问玩家存档、部署或启动客户端。

## 1. 共用状态、尺度与方块表达

默认有限输入由 [V5S1SceneRequest](../../src/main/java/com/geolab/worldgen/v5/V5S1SceneRequest.java)定义：seed73、17×17 角节点及格心节点、16 m 求解间距、256 m×256 m 支持域、东边中央出口。求解网格不等于方块尺度；G2 按 1 格＝1 m 查询冻结的分片线性场。居中世界坐标与局部模型坐标由 [V5S1BlockMapper.worldColumn](../../src/main/java/com/geolab/worldgen/v5/V5S1BlockMapper.java)转换。8192 格承载、局部求解域和临时可玩外延是不同范围。

| 职责 | 当前实现及检查对象 | 证据边界 |
|---|---|---|
| G1 初态→历史→现代场 | [V5S1SceneGenerator](../../src/main/java/com/geolab/worldgen/v5/V5S1SceneGenerator.java)选择明确模型与继承初态，执行共用 [SparseLandscapeEvolution](../../src/main/java/com/geolab/worldgen/natural/SparseLandscapeEvolution.java)，再冻结历史重建和雪快照 | 初态的槽谷、岩槛和悬谷代理不因此变为已求解的冰川成因 |
| C1 科学/能力与数值门禁 | [V5S1Checks.requireC1](../../src/main/java/com/geolab/worldgen/v5/V5S1Checks.java)：核对模型/mesh/plan、岩性和输沙参数、逐节点来源与库存、固定层底、全域水/固体收支、连续场积分、碎屑稳定及无未支持历史积水；v33 另核对雪版本和 development forcing | 守恒与拒收支持所声明模型的内部正确性，不替代现实标定；UNKNOWN 不算成功 |
| G2 按需映射/原生写入 | [V5S1BlockMapper](../../src/main/java/com/geolab/worldgen/v5/V5S1BlockMapper.java)、[V5S1NativeChunk](../../src/main/java/com/geolab/worldgen/v5/V5S1NativeChunk.java)及有限/可玩 chunk generator 读取冻结场 | 没有按区块重演 G1；可玩外域的解析延拓不计入有限场景科学证据 |
| C2 输出核对 | `V5S1Checks.requireC2` 用独立三角形权重核对米级高度、雪层和岩性；`V5S1NativeChunk.requireC2` 读取实际 ProtoChunk 方块/雪层/高度图；下文各 world probe 另外读取真实 ServerLevel 与保存区块 | mapped-column 检查、detached native 检查、实际专服 fresh/reopen 各自有范围；均不等于客户端渲染或完整路线验收 |
| 保存身份 | [V5S1Archive](../../src/main/java/com/geolab/worldgen/v5/V5S1Archive.java)、[V5S1WorldNbt](../../src/main/java/com/geolab/worldgen/v5/V5S1WorldNbt.java)、[V5S1WorldLifecycle](../../src/main/java/com/geolab/worldgen/v5/V5S1WorldLifecycle.java)绑定模型、世界模式、种子及冻结历史 | 不迁移其他模型世界；本轮没有重开或改写玩家存档 |

有限场景当前只用 `geolab:alpine_bare_rock`。岩性由 [V5S1Lithology](../../src/main/java/com/geolab/worldgen/v5/V5S1Lithology.java)的继承带场决定，表达为 `minecraft:granite` / `minecraft:sandstone`；沉积粗略表达为 `minecraft:gravel`，有限雪为 `minecraft:snow` 层，空域为 `minecraft:air`。岩性实际影响侵蚀、风化、强度和扩散参数，但参数仍是工程情景。GRAVEL 不证明粒级、层理或独占颗粒来源。其余五个既有 biome 的资源存在性不算 V5 内容完成。

## 2. v33 背风雪与少雪对照：F30/F31，关联 R05/W04

**形成条件与过程。** [背风雪模型](S1-SHELTERED-SNOW-2026-10-31.md)在 v26 数值地形/物理历史上使用独立 v33 身份；同一次有限风暴只给供体一次降雪库存。v3 沿一条上风射线测有界遮蔽，限制供体移动与背风接收，再计算有限融雪。fetch≤32 m；接收雪不再次成为供体；输出、悬留、保留与整数雪层余量均记账。它借鉴地形遮蔽指标类别，未复现论文扇区指标，亦不是风场或完整能量平衡模型。

**现代判据与定位。** 以同输入 v26/v2 为对照，底岩保持一致，比较原生雪层变化和邻近裸地。历史 `.40` 在 `/tp @s -112 1191 65` 下方，岩顶 Y=1186，雪由 0→1 层；`(-112,64)` 岩顶 Y=1187、仍为裸地。另外三列 `(-113,65)`、`(-111,65)`、`(-112,66)` 也有增雪。10341 个层数变化单元、最大连片 3000 m² 是计算足迹；原生核对覆盖上述五列，不能称已抽查整片。

**代码与反例。** G1 为 `V5S1SceneGenerator.generateShelteredSnow` → [V5S1SnowSnapshot.compileSheltered](../../src/main/java/com/geolab/worldgen/v5/V5S1SnowSnapshot.java)。C1 要求 v33 对应 v3、绑定实际 history/finalField 和精确可重建 forcing；[V5S1ShelteredSnowSceneTest](../../src/test/java/com/geolab/worldgen/v5/V5S1ShelteredSnowSceneTest.java)含错误 forcing 被 C1/archive 拒绝，[V5S1ShelteredSnowTest](../../src/test/java/com/geolab/worldgen/v5/V5S1ShelteredSnowTest.java)含反向风、实际距离、重复样本、工作预算和取消。[V5S1ShelteredSnowWorldProbe](../../src/materialsQa/java/com/geolab/qa/materials/V5S1ShelteredSnowWorldProbe.java)核对同地形对照、增雪/裸地全高原生列和重开清单。

**既有集成证据。** [.40 记录](PLAYTEST-40-2026-10-31.md)，trial `playtest40-sheltered-snow-20261031-a`：同包无窗口专服 fresh/save/独立 JVM reopen、16 处保存编辑读回；五列雪清单两轮一致。Sodium/Iris 检查为无窗口类/共享存储检查。

**仍缺。** F30 的阴坡/沟槽完整变体、F31 的跨区域共同规则、观测标定和客户端实际可见性未验收；当前冷事件雨/融雪均为零，不能证明正液态雪水已完整接入现代水文。F33 湖面冰、持续天气、雪崩和压实不由该切片证明。

## 3. v26 有限崩解来源：F07/M05，关联 M06/F08

**形成条件与过程。** [.39 物理边界](PLAYTEST-39-2026-10-31.md)保持 v24 初始几何、材料、强度、降雨、输沙及四阶段历史，只组合既有 [F07 固定绝对层底](F07-FINITE-BEDROCK-LAYER-2026-10-31.md)：每节点初始岩面减 4 m。4 m 未经现实标定，只限制累计干态崩解释放，不限制后续流水下切或风化；没有外部供料或终态抬岩补丁。

**现代判据与定位。** 同输入 v24 与禁用崩解控制分开使用：前者测有限层保留量，后者测实际释放响应。历史 `/tp @s -115 1193 -56` 处砂岩顶 Y=1188，相对 v24 连续保留约 0.620 m 岩体，整数岩顶多 1 格；此处崩解深度插值约 2.410 m。源区 48 个节点的 PL 切深积分与其释放账一致。11072 m² 支持三角形并集包含渐薄区，不是独立实测的完整锐利源疤。

**代码与反例。** `V5S1SceneGenerator.generateExperimentalFiniteSourceFill`、`dryFailure(..., true, true)` 调用 [SparseDryBedrockSlopeFailure](../../src/main/java/com/geolab/worldgen/natural/SparseDryBedrockSlopeFailure.java)。C1 按逐节点累计 dry-failure transfer 检查固定层库存；[V5S1FiniteSourceFillTest](../../src/test/java/com/geolab/worldgen/v5/V5S1FiniteSourceFillTest.java)对比 v24、无崩解和 archive roundtrip。[V5S1FiniteSourceFillWorldProbe](../../src/materialsQa/java/com/geolab/qa/materials/V5S1FiniteSourceFillWorldProbe.java)绑定连续岩面保留和全高原生材质差异；[V5S1FailureWorldProbe](../../src/materialsQa/java/com/geolab/qa/materials/V5S1FailureWorldProbe.java)负责既有源/受体与反事实原生核对。

**既有集成证据。** `.39` trial `playtest39-finite-source-fill-20261031-b` 同包 fresh/save/独立 JVM reopen，五列短剖面清单一致、16 处保存编辑读回。36 个可见源点、21 个受体点为该次实际见证；2212 次 source omissions 继续保留，`debris_control` 在有界搜索中 absent，不能补成正例。

**仍缺。** 完整集中/分散/少供料源群、实际破裂形态、块石轨迹与锥裙判据、科学强度/层厚标定未完成。均匀混合被动示踪不是体素独占物源；没有新增 F08 writer，F07/M05/M06/F08 均维持部分。

## 4. v24 谷底填积：S17，关联 W03/M06/F08

**形成条件与过程。** [S17 模型记录](S17-VALLEY-FLOOR-FILL-2026-10-31.md)从精确 v23 初态出发，仅改变有界主谷 transport concentration 及一致出口容量。浓度 `1e-5..2e-4` 由继承主槽、下游位置与继承坡度代理决定；不是观测水沙定律。沉积来自风化、基岩剥离、坡面/talus 和流水转移的共同库存，未在终态补 GRAVEL。

**现代判据与定位。** 对照 v23 检查同点连续厚度、整数覆盖和实际材质；另以同 v24 初态的零输送容量历史检查因果收支。历史 `/tp @s 93 1008 0` 处沉积厚度约 0.848→1.304 m，增厚约 0.456 m，Y=1003 实际为 GRAVEL、v23 为一层雪。必须区分床岩量化差和真实沉积增厚。1150 m² 是增厚≥5 cm 的一米采样连片，268 个 native 候选不是面积或全部原生抽查。

**代码与反例。** `V5S1SceneGenerator.generateValleyFloorFill` / `withValleyFillTransport` 与 [V5S1ValleyFillTransport](../../src/main/java/com/geolab/worldgen/v5/V5S1ValleyFillTransport.java)使用共用演化库存。C1 核对模型规定的浓度及逐节点/全局库存；[V5S1ValleyFillTest](../../src/test/java/com/geolab/worldgen/v5/V5S1ValleyFillTest.java)分别核对总、mobile、沉积三本账及零容量控制；[V5S1ValleyFillWorldProbe](../../src/materialsQa/java/com/geolab/qa/materials/V5S1ValleyFillWorldProbe.java)将连续增厚、整数覆盖增层、GRAVEL 差异与实际保存列绑定。

**既有集成证据。** [.38 记录](PLAYTEST-38-2026-10-31.md)，trial `playtest38-valley-fill-20261031-a` 同包无窗口专服 fresh/save/独立 JVM reopen，选点全高列和两轮清单一致、16 处编辑读回。区域收支记录支持混合来源填积，不能把全部新增厚度归于流水；累计沉积包括再卷吸/再沉积，不是净新产物。

**仍缺。** 完整薄/部分/厚填积谷、扇状挤占、真实颗粒混合、粒级/层理、洪水与河床迁移及客户端观察未完成；不据本切片宣布 S17 或 F08 完成。

## 5. v23 单支悬谷口：S16/M03，关联 S13

**形成条件与过程。** [S16 范围记录](S16-SINGLE-HANGING-VALLEY-MOUTH-2026-10-31.md)在 v22 初态中，对既有北侧支谷→汇口→主槽添加有限、平滑、只减高差的剖面；最大允许降低 4 m，按现有下坡余量缩放并保留至少 0.1 m 相邻下降余量。之后仍执行相同演化。此为明确声明的继承几何，不是冰川差异侵蚀求解形成的完整悬谷。

**现代判据与定位。** 比较精确 v22，同一汇口处有连续高差、有限边缘且路径不反坡。历史 `/tp @s -34 1096 50` 处实际固体表面 Y=1092，v22 为 Y=1097；Y=1093 实际空气/对照砂岩。最大初态降低约 3.991 m，整数差可达 5 格；不能把方块差直接解释为 5 m 物理侵蚀。

**代码与反例。** [V5S1InheritedHangingValley](../../src/main/java/com/geolab/worldgen/v5/V5S1InheritedHangingValley.java)、`V5S1SceneGenerator.generateHangingValley` 和共用 C1/C2；[V5S1HangingValleyTest](../../src/test/java/com/geolab/worldgen/v5/V5S1HangingValleyTest.java)覆盖 v22 对照、跨汇口连续、平滑边界、不反坡、排水和归档。浅坡方向错误曾先复现后修正，不能删除该反例。[V5S1HangingValleyWorldProbe](../../src/materialsQa/java/com/geolab/qa/materials/V5S1HangingValleyWorldProbe.java)核对全高原生列与独立重开。

**既有集成证据。** [.37 记录](PLAYTEST-37-2026-10-31.md)，完整成功 trial 为 `playtest37-hanging-valley-20261031-f`；此前 c/d/e 不算全门禁成功。f 完成同包 fresh/save/独立 JVM reopen、悬谷两轮列清单一致和 16 处编辑读回。

**仍缺。** 明显/轻微/近连续汇口全变体、完整主支谷网络、冰川成因/科学校准与客户端观察均未完成；没有水体、瀑布或 F08 新写入。S16/M03 继续部分。

## 6. 继承主支谷与岩槛：M03/S13/S15/F04 的已有前置

| 切片 | 初态/过程与现代判据 | 源码和控制 | 定位与集成证据限制 |
|---|---|---|---|
| v19 变量支谷宽度 | 在未切侧沟的同网格参考面上严格下降累计控制体面积，按有界对数映射取 1.5–3 格支撑半径；不是演化后流量宽度定律 | [继承支流](../../src/main/java/com/geolab/worldgen/v5/V5S1InheritedTributaries.java)、[变量宽度专项](../../src/test/java/com/geolab/worldgen/v5/V5S1VariableTributaryWidthTest.java)、[模型说明](S1-V19-VARIABLE-TRIBUTARY-WIDTH-2026-10-31.md)；参考面洼点或面积不闭合即拒收 | 不新增未经原生核对的坐标；[.33](PLAYTEST-33-2026-10-31.md)的交付记录不等于本轮客户端验证 |
| v20 二级支沟、v21 弯曲主槽 | 在既有支沟增加一条浅分支；主槽汇口至东出口横向偏移≤1.25 求解格且两端归零。均属继承情景几何 | [二级支沟专项](../../src/test/java/com/geolab/worldgen/v5/V5S1SecondOrderTributaryTest.java)、[弯槽专项](../../src/test/java/com/geolab/worldgen/v5/V5S1CurvedCentralTrunkTest.java)；[v20](S1-V20-SECOND-ORDER-TRIBUTARY-2026-10-31.md)/[v21](S1-V21-CURVED-CENTRAL-TRUNK-2026-10-31.md)记录 | 后续切片沿用这些机制，但不能借后续包历史推断本轮所有主支谷都已原生抽查或 M03/S13 完成 |
| v22 主槽串盆/岩槛纵剖 | [有界继承剖面](S15-MAIN-TRUNK-LONGITUDINAL-PROFILE-2026-10-31.md)以 seed 选择 2–4 个浅盆，最大只减 1.5 m，端点连续且有东出口 | [V5S1InheritedMainProfile](../../src/main/java/com/geolab/worldgen/v5/V5S1InheritedMainProfile.java)、[纵剖专项](../../src/test/java/com/geolab/worldgen/v5/V5S1MainTrunkProfileTest.java)；不是自动支持全部域尺寸 | [.36](PLAYTEST-36-2026-10-31.md)为历史交付；[扩域基线](S07-BUFFERED-DOMAIN-BASELINE-2026-10-31.md)已证明旧 v22/v26 在 33×33 域可初态堵塞，不能推广为完整排水保证 |
| v16/v17 继承岩槛/开放浅凹，及后失稳再搬运 | 有界继承形体经共享历史演化；再搬运比较同前史控制和真实 transfer，不把浅凹称为湖或冰斗 | [岩槛 helper](../../src/main/java/com/geolab/worldgen/v5/V5S1InheritedRockSill.java)、[浅凹 helper](../../src/main/java/com/geolab/worldgen/v5/V5S1InheritedOpenHollow.java)、[再搬运专项](../../src/test/java/com/geolab/worldgen/v5/V5S1PostFailureReworkingTest.java)及各 world probe | [.30](PLAYTEST-30-2026-10-30.md)历史 `/tp @s 36 1019 4` 岩槛、`/tp @s -30 1073 -32` 浅凹；`.40` 记录既有探针继续通过，不将旧数值坐标差异自动转为 `.40` 结果 |

上述片段不证明冰斗群、真实冰蚀槽谷、完整谷肩或山结/鞍部。S07 的 v27–v32、S14 谷肩与 facet talus 候选已有明确拒收记录，不作为已实现可玩内容。S2 古冰原生分辨率试验和单盆湿耦合仍是受限原型，不提供本表湖泊、冰碛或岸冰正例。

## 7. 定位方式、历史包身份与后续缺口

现有 [V5S1ObservationSearch](../../src/main/java/com/geolab/worldgen/v5/V5S1ObservationSearch.java)提供 `snow`、`bare_rock`、`material_contact`、`debris_receiver`、`debris_uplift`、`debris_control` 的有限候选搜索；[V5S1LiveObservation](../../src/main/java/com/geolab/worldgen/v5/V5S1LiveObservation.java)负责实际列核对。标签不等于已验收地貌目录，候选、absent、omission 和修改后拒绝必须分开。固定 `/tp` 仅用于对应历史模型/seed；本文不新增安全落点、步行连接或 79 项全量目录承诺。

| 历史产品 | 对应模型/切片 | SHA-256；具体 trial/结果以上述交付文档为准 |
|---|---|---|
| `.40` 当前交付 | v33 背风雪，含 v26 数值地形/历史 | `915EDF45FDC878D1F5CDCC781141DBDE20509A49CDBA5CE40388E602A64D53EF` |
| `.39` 历史交付 | v26 有限来源与填积 | `C140726DF642ABDFF4E38113220D68DF39B95BE25165F24A24A526581AC7359E` |
| `.38` 历史交付 | v24 谷底局部填积 | `1BE3ADD6F871CE78C320BAF65BDC321EA7955F3EF6C5F02082AD3D4783C2DCF2` |
| `.37` 历史交付 | v23 单支悬谷口 | `F6DCFCF377DE5859AE9547F0FB744E15F4D32ED6D281612216F38175EF1BDD5D` |

本轮证据仅为源码和文档静态回读及本文本地链接校验；没有新 MC/Gradle 通过结果。原始 `run-*` 日志、trial 目录和产品包不随远端源码检查点完整携带，本文引用的是已保存的开发记录，不把缺失原始产物说成当前工作区已复核。

G05 仍缺完整 79 项的可定位成因链、适用场景集合和独立科学校准；G04/G06 仍缺同包客户端可视、完整可操作路线、取消/断线/隔离与性能矩阵。普通/特殊 3:2 继续按指定封闭核算域的**区域计划数**，本表的行数、采样面积、方块数或观察点数不参与该核算。没有把其他未实现 ID 删除、合并或升档。新崩溃须先取得实际失败日志与包身份，不能由旧 Sodium 报告或静态推断宣称已修复。
