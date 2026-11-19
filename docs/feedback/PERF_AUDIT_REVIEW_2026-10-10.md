# GeoLab 性能独立审查复核（2026-10-10）

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## 0. 审议对象与结论级别

审议对象：

- `build/v4-fixes/docs/feedback/PERF_AUDIT_2026-10-10_INDEPENDENT.md`
- 当前源码快照：`build/v4-fixes/src/main/java/`
- 对照证据：`COLD_PLANNING_NEXT_2026-10-07.md`、`CHUNK_THROUGHPUT_2026-10-07.md`、`CHUNK_GENERATION_ARCHITECTURE_AUDIT_2026-10-10.md`

本文件是技术复核，不是性能验收，也不修改生成代码。`independent` 报告采用了正确的攻击性审查方向，找到了多个真实的结构风险；但其部分结论把“源码上可成立的上界/候选瓶颈”写成了“当前实测路径的主因”，并且混入了已过时的执行器和方法名。当前不能据此宣称 200--250 chunks/s 已不可达，也不能宣称任一修复已经改善实际游戏体验。

**总 verdict：部分采信，需按路径和证据等级重写归因。**

## 1. §2 归因修正：81.8 倍是 vanilla 路径结论，不是 33/s native-on 结论

### 1.1 计算本身

报告给出的 `cellWidth=4`、`cellHeight=8`、高世界高度 8192、每区块 `4*4*1024` 个 cell，以及每 cell `4*4*8=128` 个直接采样，得到：

```text
16 * 16 * 8192 = 2,097,152 次逐方块 compute()
5 * 5 * 1025 = 25,625 次插值粗网格采样
2,097,152 / 25,625 ~= 81.8
```

在 `final_density` 裸挂 `geolab:horn_peak_height`、且 Minecraft `NoiseChunk` 的 vanilla `fillArray` 路径实际执行时，这个数量级推导是成立的。`HornPeakDensityFunction` 没有覆盖 `fillArray`，因此其 `SimpleFunction` 默认实现确实逐点调用 `compute()`。

### 1.2 归因错位

当前 native-on 入口不是“仍然无条件执行同一套 vanilla NoiseChunk 逐体素落块”。

- `ScientificNativeChunkFillMixin` 包装 `fillFromNoise`，先异步准备精确快照；
- 在 `doFill` 中调用 `ScientificNativeChunkFill.fillIfApplicable`；
- `fillIfApplicable` 在精确 V4、8192 高度、4x8 cell、STONE/WATER、无 aquifer/ore veins/blending/beardifier/debug 等条件满足且 world setting 开启时，调用 `writeHeightfield` 并返回 `true`；
- 返回 `true` 后原始 `doFill` 不再执行该 NOISE 落块路径。

因此，`COLD_PLANNING_NEXT_2026-10-07.md` 所记录的 native-off 约 5.61/s 与 native-on 约 31--33/s，不能用同一个 81.8 倍模型直接解释。§2 原结论应改为：

> 81.8 倍是 vanilla/no-native-fill 或 native fill 被跳过时的候选冗余；它不能直接作为 31--33/s native-on 路径的 CPU 归因。

native-on 仍可能在以下路径触发 `HornPeakDensityFunction.compute()` 或同步快照读取：STRUCTURE_STARTS 的高度/列查询、aquifer/blending/不满足 native capability 的回退、调试命令或其他非 `doFill` 消费者。故“native-on 完全没有此成本”也未被证明。必须用与生成路径关联的 JFR 栈或计数器区分：

1. vanilla NOISE `NoiseChunk` 逐点密度；
2. native heightfield 写入；
3. 结构阶段同步高度查询；
4. FEATURES、光照、序列化和客户端应用。

报告中的 `15--25 ns/compute` 是估算，不是测量。用该估算反推“200/s 结构上不可能”还额外依赖 worldgen worker 数、并行度、调用缓存命中率和下游阶段预算，不能作为已证结论。

### 1.3 对科学语义的判断

直接把顶层 `final_density` 包成 `minecraft:interpolated` **不是无损修复**。`ChunkColumnSnapshot` 的 HEIGHTFIELD 密度在 Y 方向对每列严格线性，但 X/Z 方向是逐列 `solidTopY`。三线性插值会改变 cell 内边界，进而改变固体顶部、材料分层和 standing-water 边界。除非先证明允许该空间误差，否则不能以配置替换精确逐列语义。

## 2. A--F 逐项复核

| 项 | 复核 | 证据等级 | 当前结论 |
|---|---|---|---|
| A `interpolated` 缺失 | 调用量推导正确；对 33/s native-on 的直接归因错误 | 源码 + 算术；CPU 占比未测 | P0 仅适用于 native-off/回退路径，native-on 需重新取证 |
| B 快照池 2 worker | `SNAPSHOTS` 确为 2 worker；一个区块请求 4 个 halo key | 源码直读 | 真实容量风险，但是否主瓶颈取决于 `queue_wait`、`joined`、`rejected`、`work_ms` |
| C telemetry 静态锁 | `ScientificGenerationTelemetry.state()` 为 `static synchronized`，六个阶段均可能进入 | 源码直读 | P1 候选；锁区短，尚无停顿占比证据 |
| D `MATERIALS` monitor | `WeakHashMap` 的全局 monitor 读写路径存在 | 源码直读 | P1 候选；应优化争用，不得削弱生命周期校验 |
| E pending exception | `RegionalPlanPendingException` 定义/抛出且无本地 catch | 源码直读；上层处置未测 | 正确性风险成立，后果未证；不能改成同步等待来“修复” |
| F 预取带宽 | 每 20 tick 检查、每 bridge 至多一个 speculative flight、只取第一个目标均成立 | 源码 + 算术 | P2 结构限制；报告“4096 最多跨 2 个区域”不成立 |

### 2.1 B 的限定

“每区块 4 个提交”不等于“每区块 4 次独立构建”。`SnapshotPreparationExecutor.submit` 按 `SnapshotKey` 合并 in-flight 请求，并记录 `joined`；相邻区块还会共享 halo key。只有 `snapshot_peak_pending`、`maximumQueueWaitNanos`、`workNanos` 与 `rejected` 同时显示饱和时，才能把 2 worker 定为 P0。`static` 池跨维度共享这一点是真实的放大因素。

### 2.2 C/D 的边界

这两处锁违反“观测和生命周期管理不得成为 worldgen 热路径串行点”的设计原则，但源码事实不等于事故根因。优化必须保持计数语义、epoch/approval/live 检查和释放时序；不能用删 telemetry、静默放行或无锁弱校验换吞吐。

### 2.3 E 的边界

当前代码有异步 `regionAsync`/`chunkSnapshotAsync`，也有只观察 READY 的 `readyRegion`。因此，旧报告若把所有 non-NOISE miss 概括为“同步 region barrier”是不准确的：

- 已准备路径可以直接读取；
- 异步预备路径在专用执行器上运行；
- `chunkSnapshot()` 在区域未 READY 时 fail-fast 抛出 `RegionalPlanPendingException`；
- 某些 STRUCTURE_STARTS 高度查询仍可能在 NOISE 之前同步调用 `chunkSnapshot()`，但这是“同步消费者 + READY gate/异常”的特定路径，不是所有阶段共用一个同步 loader。

正确修复方向是让实际消费者在进入同步查询前获得其精确、已批准的区域/快照证据，并保留 fail-closed；不是在 worldgen 线程中 `join/get` 整个区域。

### 2.4 F 的算术更正

区域支撑是 `2048 x 1024` 方块。4096 方块的前瞻距离沿 X 方向约为两个区域宽度，沿 Z 方向约为四个区域高度；斜向还可能穿过更多边界。因此不能写成“最多跨 2 个区域”。而且实现只返回第一个跨区目标，故实际限制比距离上限更强。

## 3. 当前报告中的过时源码断言

以下内容必须从原报告的“当前事实”降级为历史/待更新说明：

1. `RegionalPlanningWork` 使用 `CallerRunsPolicy`：当前源码为 `ThreadPoolExecutor.AbortPolicy`。过载会拒绝任务，不会把任务转移到提交者线程。
2. `ScientificGenerationBridge.region(...)`：当前实现为 `readyRegion(...)`、`regionAsync(...)` 和 `requestRegionAsync(...)`。方法名和同步/异步语义不能继续按旧版本引用。
3. “池 active=0 即没有区域工作”：区域 loader、缓存 future、回调和池外同步消费者不是同一计数域，必须用 stage/owner/key 关联日志判断。

这些更正不否定原报告的主要方向，但会改变优先级和验证方法。

## 4. 可在不改变生成效果/科学性的前提下修复

### 4.1 可优先实施的无损项

**(1) native-off exact `fillArray` fast path**

为 HEIGHTFIELD 表示实现 `HornPeakDensityFunction.fillArray` 的精确批量路径，按 `(x,z)` 列缓存 `solidTopY`，再对 cell 内 8 个 Y 值直接计算 `solidTopY + 0.5 - y`。缓存键必须包含 snapshot identity/epoch 和列坐标，非 HEIGHTFIELD、非 rev4、快照失效或非科学 publication 时回退原实现。该优化只消除同一列的重复读取，不做 X/Z 插值，不改变任一密度值、块顶、材料或水文边界；应以固定 seed/chunk 做逐值 differential test。

**(2) 删除已确认的无效重复读取**

`HornPeakDensityFunction.materials()` 在 rev4 中读取 `columnAt(x,z)` 后丢弃结果并返回空列表；FEATURES 每列重复执行。若调用契约允许，应删除该无效读取，保留真正的 owner/live/approval 检查在唯一入口完成。`AlpineSurfaceFeature.validateNativeGeology()` 逐列重复 `level.getChunk(...)` 也可改为复用已取得的 chunk 引用。两项均不改变产物，但必须确认没有隐藏的异常/生命周期副作用。

**(3) telemetry 去全局锁**

将每世界状态改为并发 map 或按世界窄粒度锁，计数器用现有 metrics 的线程安全语义；报告窗口 drain 与 stage 完成不能丢失。观测代码不得阻塞生成线程，也不得因诊断失败改变生成结果。

**(4) `MATERIALS` 按 chunk 生命周期管理**

使用 `ConcurrentHashMap`/按 chunk 分片锁或显式 holder，保留 `PreparedChunk` 的 bridge、epoch、approval、snapshot live 校验。NOISE -> FEATURES 的 owner 交接、失败释放、卸载释放和世界关闭必须有测试。禁止仅通过删锁或弱化 `requireLive` 达到吞吐。

**(5) 快照 worker 单因素实验**

在相同 seed/profile/模块/JVM/JFR 口径下分别测 2、4、CPU 受限值；独立记录 queue wait、joined、rejected、work CPU、分配量、GC、P95/P99。只有当等待下降且尾延迟、堆占用、拒绝率没有恶化，才可选择默认值。不能把加 worker 与其他优化合并后宣称因果。

**(6) 预取队列扩展**

可以把单目标改为有界的 region demand queue，或提高检查频率/提前量；预取仍只能提交完整的、已批准的区域证据，并保持 region identity、epoch、halo 与取消语义。预取不能写方块、不能用 AIR/PLAINS 占位，也不能同步阻塞主 worldgen。

### 4.2 需要实验分支和严格对账的项

- 区域编译/绑定结果 memo：可复用不可变 evidence，但必须按 seed、recipe、contract、approval、epoch 和 world identity 重新绑定，不能把 fresh-world preparation authority 直接转给另一世界。
- NOISE 到 FEATURES 的 snapshot demand ownership：可以保留已准备 snapshot 直到 FEATURES 完成，需新增 in-use/evictable/in-flight 记账，避免 LRU 淘汰后重建。
- STRUCTURE_STARTS 的预备：可在结构入口前异步准备精确区域/快照，但必须保持结构高度查询的精确结果；不得用近似高度替代。
- 分域发布：只有父排水、跨域边界、守恒、全分母和审批证据可闭合时才能拆分；“八个域并行”本身不允许提前发布。

## 5. 不得直接采用的“优化”

以下方案会改变结果、掩盖失败或破坏既有约束，不能作为无损修复合并：

1. 顶层直接套 `minecraft:interpolated`，未证明 X/Z 边界误差可接受；
2. 用近似高度、AIR、默认 PLAINS 或静默 fallback 掩盖区域未 READY；
3. 在 worldgen 线程同步 `join/get` 完整区域规划；
4. 关闭 approval/live/epoch 校验，或把 revoked snapshot 当作可继续使用；
5. 降低 view-distance、减少世界内容、预生成固定航线，冒充达到 200--250/s；
6. 将 native-on 与 native-off、冷规划与暖缓存、服务端完成与客户端显示混在同一个吞吐数字中。

## 6. 最小验证矩阵

| 目标 | 必需观测 | 通过条件 |
|---|---|---|
| §2 路径归因 | JFR 栈：`HornPeakDensityFunction.compute`、`ChunkColumnSnapshot.density`、`ScientificNativeChunkFill.writeHeightfield` | 明确各路径 CPU/样本占比；native-on/off 分开测 |
| 快照池 | `submitted/joined/queue_wait/rejected/work_ms/peak_pending`，按 key 关联 | 证明饱和或排除饱和；不能只看 worker 数 |
| 区域生命周期 | region key、owner、epoch、leader/join/hit/evict、stage、线程 | 证明是否同 key 重建、是否 NOISE->FEATURES 丢 owner |
| 结果无损 | 固定 seed/profile/chunk 的密度、块状态、四类 heightmap、材料/水哈希 | 优化前后逐值或规定误差内一致；异常仍 fail-closed |
| 长距离实时 | 33.5 格/s、32 区块视距、跨区域连续飞行 | FULL/ticking/send-ready 持续前进；客户端 apply/light/mesh 单独计时 |
| 稳定性 | GC、堆、拒绝、P95/P99、停顿取栈 | 无死机/永久 pending/异常刷屏；尾延迟可解释 |

## 7. 对当前验收目标的明确声明

现有材料只证明过特定短批次的 native-on 约 31--33 targets/s，且默认 native fill 曾为关闭；这不是 32 视距持续鞘翅飞行的验收，也不是 200--250 chunks/s 的证明。修复 §2 的 vanilla 路径可以显著改善 native-off/回退模式，但不能自动把 native-on 提升到目标值。快照池、区域生命周期、结构阶段同步消费者、下游光照/序列化/客户端应用仍需分项取证。

因此本轮建议顺序是：

1. 先用 JFR 把 native-on 的真实 CPU 路径与 vanilla 81.8 倍路径分离；
2. 同时做 exact `fillArray`、锁争用和无效读取的无损修复；
3. 再做快照 worker/区域预取/生命周期实验；
4. 最后以服务端阶段、网络、客户端 apply/light/mesh 和持续飞行的联合指标验收 200--250。

**本审议不批准原报告的“81.8 倍直接解释 33/s”表述，也不批准未经实测的“200/s 结构上不可能”表述；批准将其保留为 native-off/回退路径的高优先级候选，并按上述矩阵验证。**
