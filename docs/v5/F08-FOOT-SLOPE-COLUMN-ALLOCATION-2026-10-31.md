# F08 坡脚有限列分配契约（2026-10-31）

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

本切片把已有坡脚沉积事务的终端净库存投影为有限米级列，作为后续原生地形写入前的守恒门槛。它没有接入默认 v17/v18 生产生成，也没有改变 F07、S1 历史或可玩外延。

本轮补充了 `SparseFootSlopeNativeProjection`。它接收同一历史重建产生的
`SparseHistoryReconstruction.NativeSamples`，以及显式的 receiver→原生坐标归属，
按每个一米 footprint 的 `bulkSedimentThickness`、`porosity` 和
`solidPerArea` 一致性派生有限列容量，再调用本分配器。样本窗口外/不支持坐标和
零容量列都保留为显式 projection omission；任何坐标被两个 receiver 认领都会拒绝。
adapter 的指纹绑定 transaction、native sample、归属和 allocation 指纹，仍然只重表达
已有沉积，不写入世界。

本轮又加入 `V5S1FootSlopePostprocess` 场景绑定适配层。它从同一 `V5S1Scene`
重新核验 model/mesh、执行 history、TALUS 过程和 frozen reconstruction 身份，再用
终态节点库存构造假设事务；原生样本按 reconstruction 三角形的最大 barycentric 权重
归属给受体，窗口外坐标继续进入 omission。列容量现按同一 frozen field 的完整一米
footprint 积分；receiver 归属采用 footprint 中心的 barycentric 权重，避免以西南角点样本
导致倾斜列错配到相邻控制体。该适配层的
`productionConnected()` 固定为 `false`，不会在 `V5S1NativeChunk` writer 后追加方块，
也不会改变默认 v17/v18 模型身份。

## 输入与规则

- 输入必须是同一 mesh、历史和上下文绑定的 `SparseFootSlopeAccumulation.Result`。
- 只取每个节点的终态减初态后的正净余额；中间输送节点不会因经过一次而重复计量。
- 受体列必须声明唯一列 ID、固体面积和可用高度；列容量为面积乘高度。
- 列按稳定 ID 排序分配，容量不足或没有列时写入显式 omission。
- 所有受体余额都必须满足“沉积 + omission = 请求量”，没有静默丢失。

## 当前验证

本机使用 JDK 25 将三个 F08 测试重新编译到隔离输出目录后运行：

```text
SPARSE_FOOT_SLOPE_ACCUMULATION_OK checks=22 moves=2 deposited=40.0 refusals=0 production_connected=false
SPARSE_FOOT_SLOPE_COLUMN_ALLOCATION_OK checks=16 requested=20.0 deposited=10.0 omitted=10.0 production_connected=false
SPARSE_FOOT_SLOPE_NATIVE_PROJECTION_OK checks=17 deposited=0.32000000000000006 omitted=19.68 production_connected=false
V5_S1_FOOT_SLOPE_POSTPROCESS_OK checks=12 production_connected=false
```

`verifyV5S1FootSlopePostprocess` 已加入 Gradle verification，并由 `check` 依赖。
独立 JDK 编译和运行通过，`git diff --check` 通过。Gradle wrapper 先受本机
`gradle-9.2.1-bin.zip.lck`/native-platform 状态阻塞；改用已解压 Gradle 和全新
`.gradle-play-home` 后，初始化成功但 NeoForge `neoform-runtime:2.0.27` 从
`maven.neoforged.net` 下载超时，因此没有宣称 Gradle `check` 已通过。

## 2026-10-31 footprint 回归

场景适配器现在使用 `sampleNativeFootprints` 完整积分一米方格，并按方格中心确定
receiver ownership；域外 footprint 通过 `UnsupportedFootprintException` 保留为显式
unsupported，而不把物理积分错误吞成零容量。新增回归检查常量厚度场、固体/孔隙分账及
域外支持掩码。直接调用本机 Gradle 9.2.1、`--offline` 与 `.gradle-local-5` 缓存完成：

```text
compileJava compileTestJava verifySparseFootSlopeAccumulation
verifySparseFootSlopeColumnAllocation verifySparseFootSlopeNativeProjection
verifyV5S1FootSlopePostprocess verifyV5S1DebrisFeatureWitness
verifyV5S1DebrisObservation verifyV5S1FiniteBedrockLayer
verifyV5S1Scene verifyV5S1PlayableContinuation
BUILD SUCCESSFUL
```

专项结果：footprint projection `checks=17`、V5 postprocess `checks=12`、witness
`checks=27275`（含 `6362` 条 TALUS receipts）、observation `checks=127`、F07 finite-bedrock `checks=556`、S1 scene
`checks=68598`、playable continuation `checks=622779`。v17 scene 指纹仍为
`8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337`，v18 F07 指纹仍为
`285184ce976bcef772e53486efd763359d1046597672f72109d128df8df77cad`。这些是源码/模型回归，
不证明 Minecraft 客户端新建、渲染、探索性能或 OOM 修复；没有构建新 JAR、部署或启动游戏。

## 下一门槛

生产接入前仍需从有证据的 F08 witness 构造有向路线/来源回执，并证明接收体的可用空间；完整积分出的现有沉积厚度不是空余容量。还需增加集中、并合、分散及无容纳空间的最小几何用例。接线后必须重新进行原生新建/保存/独立重开验证；在此之前，本契约只证明有限投影的账面守恒。
当前场景适配器的列容量已改为完整 footprint 积分；它仍只用于身份、守恒和遗漏回归，不能作为生产体积精度证明。生产接入前还必须让同一 solver 的终态重建、水文和高度图共同消费新的沉积状态。

## 生产接线阻塞（2026-10-31）

本轮没有将 `productionConnected` 改成 `true`，也没有增加一个宣称可玩的 F08 模型版本。`V5S1DebrisFeatureWitness` 已新增 `TalusTransferReceipt`：逐条引用同一 history 的有向 TALUS event，全局 transfer index、epoch/step、from/to、体积及 scene/history/mesh/talus 指纹均进入不可变 receipt 摘要；同一组摘要也进入 witness 指纹。该接口只做执行历史取证，不把 corridor 变成路线，也不授权旧体积再次分配。history 仍没有逐来源 lineage；容量参数仍由调用者输入，现有层厚即使经完整 footprint 积分也只是已占据材料，不是 receiver accommodation。这些都不能用任意正数代替物理证据。native writer 后抬高方块则会绕过 frozen reconstruction、积雪/终水、区块高度图和存档身份，故禁止作为临时接线。

最小可实施接口应是一个显式新版本（例如 `v5-s1-...-f08-v1`），并满足：

1. route/source/capacity 由同一 `sceneFingerprint + historyFingerprint + meshFingerprint + talusFingerprint` 的 witness 构造；列容量来自完整一米 footprint 积分与已声明的可容纳地层/表面上限，不能来自点样本或无界世界高度。
2. solver 将守恒的 F08 move 写入可重放的终态/事件账本；由该终态重新冻结 reconstruction，再计算 snow 与 water。若采用独立 postprocess，则其完整身份及前后账本必须成为新场景身份的一部分，且禁止与旧 v17/v18 存档身份混用。
3. mapper 仅消费新版本冻结后的列；有限支撑外仍返回空/AIR，不能外推。列级输出需对集中、并合、分散和零容量场景验证固体守恒、容量上限、坡向/稳定性及材料/高度变化。
4. `V5S1NativeChunk` 从新版本 mapper 读取这些列，并验证场景与生成器模型身份；旧 v17/v18 的模型字符串、默认选择、scene fingerprint 和既有存档恢复语义保持不变。

下一步的最小内容切片是设计单独的、受 receipt 指纹约束的路线编译契约；它不得将历史 receipt volume 当成新可用库存，也不得从 Corridor 排序或分叉邻接关系猜测 source lineage。receiver accommodation 仍需要独立的有限几何容量证明。只有将经证明的新材料预算、路线、容量一起纳入显式新模型身份，才可重放沉积并重算同一终态 reconstruction、水文、雪与高度图。缺少这些证据前，生产接线仍阻塞，而不是已完成地形内容。

## 2026-10-31 receipt-bound route topology

新增 `V5S1TalusRouteCompiler`，只将同一 witness 的历史 TALUS receipts 编译为不可变事件序列及按有向节点对归组的拓扑边。每一事件仍独立携带原 transfer index、epoch/step、端点、历史测量值和 receipt fingerprint；不会把重复事件体积求和、把下游事件归属给某个崩解源，或转换为 `SparseFootSlopeAccumulation.Route`。结果显式返回 `replayAuthorized=false`、`sourceLineageResolved=false`、`receiverCapacityProven=false`。这是路线拓扑证据前置，不是生产材料路线或可试玩地形。

新增 `verifyV5S1TalusRouteCompiler` 并纳入 `check`；测试验证 identity 绑定、事件保留、确定性指纹、有向边唯一性、receipt 一次且仅一次，以及上述三项能力仍为 false。后续接线仍取决于可复核的物源库存与有限 receiver accommodation 证明。

离线聚焦构建结果：`compileJava compileTestJava verifyV5S1TalusRouteCompiler verifyV5S1DebrisFeatureWitness` 均通过，`BUILD SUCCESSFUL`。路线编译器 `checks=10 events=6362 directed_arcs=454 replay_authorized=false`；同次原 witness 回归 `checks=27275`。未构建新 JAR、未部署、未启动客户端；没有增加可试玩内容或完整验收计数。

随后运行完整 `check`（同一隔离 Gradle 缓存）完成了源码、测试和 `jar` 任务，但在最后的 `downloadAssets` 因离线环境缺少 Java 21 toolchain、Foojay 没有缓存而失败：`Cannot find a Java installation ... languageVersion=21`。这不是路线编译器或其回归失败，也不构成完整 `check` 通过。`check` 生成了未部署的 `build/libs/geolab-0.3.8-playtest.32.jar`，SHA-256 为 `9AFB54422E38A02A87F478981212D7198CCA8B137F6D0D6435AFC295EE00313F`；PCL2 实例仍保持旧 `.32`（SHA `FDDB1047DF1A23CE455A9E4FF95E8221FEA91CAB00D5BCC64E3CA70DFA2819D5`），本轮没有部署或启动客户端。
