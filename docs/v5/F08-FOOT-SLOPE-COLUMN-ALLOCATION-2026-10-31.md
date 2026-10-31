# F08 坡脚有限列分配契约（2026-10-31）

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
归属给受体，窗口外坐标继续进入 omission。该适配层的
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
SPARSE_FOOT_SLOPE_NATIVE_PROJECTION_OK checks=13 deposited=0.32000000000000006 omitted=19.68 production_connected=false
V5_S1_FOOT_SLOPE_POSTPROCESS_OK checks=12 production_connected=false
```

`verifyV5S1FootSlopePostprocess` 已加入 Gradle verification，并由 `check` 依赖。
独立 JDK 编译和运行通过，`git diff --check` 通过。Gradle wrapper 先受本机
`gradle-9.2.1-bin.zip.lck`/native-platform 状态阻塞；改用已解压 Gradle 和全新
`.gradle-play-home` 后，初始化成功但 NeoForge `neoform-runtime:2.0.27` 从
`maven.neoforged.net` 下载超时，因此没有宣称 Gradle `check` 已通过。

## 下一门槛

生产接入前仍需从已有 F08 witness 提供受体列容量和源—路径回执，并增加集中、并合、分散及无容纳空间的最小几何用例。接线后必须重新进行原生新建/保存/独立重开验证；在此之前，本契约只证明有限投影的账面守恒。
当前场景适配器使用 `sampleNative` 的米级点样本而非完整 footprint 积分；它只用于身份、守恒和遗漏回归，不能作为生产体积精度证明。生产接入前还必须让同一 solver 的终态重建、水文和高度图共同消费新的沉积状态。

## 生产接线阻塞（2026-10-31）

本轮没有将 `productionConnected` 改成 `true`，也没有增加一个宣称可玩的 F08 模型版本。现有代码没有从同一场景 witness 生成且受审查的 F08 route、donor stock 与 receiver capacity 契约：`V5S1DebrisFeatureWitness` 的 TALUS/失败路径和接收候选不是新增沉积容积的证明；现有容量参数是调用者输入，不能用任意正数代替地形证据。native writer 后抬高方块则会绕过 frozen reconstruction、积雪/终水、区块高度图和存档身份，故禁止作为临时接线。

最小可实施接口应是一个显式新版本（例如 `v5-s1-...-f08-v1`），并满足：

1. route/source/capacity 由同一 `sceneFingerprint + historyFingerprint + meshFingerprint + talusFingerprint` 的 witness 构造；列容量来自完整一米 footprint 积分与已声明的可容纳地层/表面上限，不能来自点样本或无界世界高度。
2. solver 将守恒的 F08 move 写入可重放的终态/事件账本；由该终态重新冻结 reconstruction，再计算 snow 与 water。若采用独立 postprocess，则其完整身份及前后账本必须成为新场景身份的一部分，且禁止与旧 v17/v18 存档身份混用。
3. mapper 仅消费新版本冻结后的列；有限支撑外仍返回空/AIR，不能外推。列级输出需对集中、并合、分散和零容量场景验证固体守恒、容量上限、坡向/稳定性及材料/高度变化。
4. `V5S1NativeChunk` 从新版本 mapper 读取这些列，并验证场景与生成器模型身份；旧 v17/v18 的模型字符串、默认选择、scene fingerprint 和既有存档恢复语义保持不变。

当前可继续的最小工程切片是先实现并审计上述 scene-bound route/capacity witness 与精确 footprint 聚合，再将其作为新模型版的 solver 输入。缺少这项证据前，本轮结论是生产接线阻塞，而不是已完成地形内容。
