# GeoLab 生成吞吐：审查交接与待测计划（2026-10-11）

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

```yaml
document_role: handoff
audience: 后续执行测试的代理 / 项目所有者
author_scope: 只读审查，未修改任何生成代码
repo_root: C:\Users\aaabb\Desktop\codex\MCmod-Scientific teaching geography system generation module
active_tree: build/v4-fixes
snapshot_time: 2026-10-10 22:00:58 (此后 Java 源无变动，75 秒哈希比对确认)
```

**本文件是交接文档，不是验收报告。** 所有结论标注证据等级：
- **[实测]** 项目已有的 JFR / result.json / 日志中的真实数字，附来源文件
- **[源码]** 代码直读，附 file:line
- **[推算]** 由源码结构与常量计算得出
- **[未取证]** 明确未验证

---

## 0. 用户已确认的关键事实

**用户确认：测到 33 chunks/s 时，JVM 参数中已开启 `-Dgeolab.experimentalNativeFill=true`。**

这一句话把整个问题的靶子改变了，见 §2。下面所有优先级排序都以此为前提。

---

## 1. 先说我犯过的错（下游代理请勿重复）

初审过程中我出过三次错误。写在这里是因为**其中两次的纠正本身就是重要信息**。

### 1.1 审错了树

仓库存在两棵源码树。我最初审计了 `src/main/`（370 个 Java 文件），那是**旧快照**。

| | 仓库根 `src/main` | `build/v4-fixes/src/main` |
|---|---|---|
| Java 文件数 | 370 | **412** |
| 状态 | 旧的 0.3.6-playtest.1 | **活跃**（`OPEN_GATES_2026-10-05.md` 声明 `active_worktree: build/v4-fixes`） |
| `HornPeakDensityFunction.compute()` | `:290`，rev4 早退且**无缓存** | `:311`，rev4 走 `nativeSnapshot()`，**有 ThreadLocal 快照缓存** |

**旧树中那些触目惊心的问题（每方块 `synchronized(provider)` + SHA-256 全量合约摘要、rev4 无列缓存）在 v4-fixes 已不存在**，见 §3.4。

### 1.2 归因错位（最严重）

我在 `PERF_AUDIT_2026-10-10_INDEPENDENT.md` §2 提出"`final_density` 缺 `minecraft:interpolated` 导致 81.8 倍冗余"，并暗示它是 33/s 的主因。

**计算本身成立**（见 §3.3），**但归因错了路径**：

```java
// ScientificNativeChunkFillMixin.java:19-28
@WrapMethod(method = "fillFromNoise")
private CompletableFuture<ChunkAccess> geolab$prepareNoise(...) { ... }

@WrapMethod(method = "doFill")
private ChunkAccess geolab$leasedNativeFill(...) {
    return ScientificAsyncNoisePreparation.doFill(chunk, () -> {
        if (ScientificNativeChunkFill.fillIfApplicable(...)) return chunk;   // ← 直接返回
        return original.call(...);                                            // ← vanilla 路径被跳过
    });
}
```

`fillIfApplicable()` 返回 `true` 时 **vanilla `doFill` 不再执行**，而 `doFill` 正是 `HornPeakDensityFunction.compute()` 被逐方块调用的唯一路径。

**这条纠正来自 `PERF_AUDIT_REVIEW_2026-10-10.md` §1.2，我接受。**

### 1.3 推理过强

我用"`15–25 ns/compute` 估算"推出"200/s 结构上不可能"。这个估算没有测量支撑，且结论还依赖 worldgen worker 数、并行度、缓存命中率等未定参数。**该表述已撤回。**

---

## 2. 战略重构：33/s 是错误的靶子

这是本次审查最重要的结论，也是新增的。

### 2.1 已有实测数字的全貌

来自 `docs/feedback/evidence/P0-20261007/`（脚本提取，非人工誊抄）：

| run | native_enabled | target_ready_per_second |
|---|---|---|
| `baseline-20261007-a` | False | 3.11 |
| `baseline-20261007-b` | False | 3.12 |
| `surface-noop-guarded` | False | 2.92 |
| `surface-noop-20261007-a` | False | 4.56 |
| `surface-noop-safe` | False | 4.96 |
| `uniform-v3-default` | **False** | **5.61** |
| `native-full-20261007-a` | True | 13.81 |
| `dedicated-rock-native` | True | 14.27 |
| `baseline-reuse-native-b` | True | 14.43 |
| `noise-run-native` | True | 17.62 |
| `uniform-v2-native` | True | 31.09 |
| **`uniform-v3-native`** | **True** | **33.10** |

**`uniform-v3-native` = 33.10 精确对应你观测的 33 chunks/s。**

### 2.2 33/s 的口径

`docs/PLAYTEST_0.3.8_5_ZH.md:27` 自述：

> "理论"按 `128/完整耗时` 作**暖区线性外推，假设区域规划已准备**、负载/地史/依赖比例相同且无客户端瓶颈。

以及 `:23`：

> 无玩家服务端 tick **不代表客户端帧时间**。

**所以 33/s 是：服务端、128 目标短批、区域规划成本为零、无客户端。**

### 2.3 真实飞行的口径

来自 `granularity-audit` 代理对 `run-chunk-throughput-probe/trials/long-flight-cold-20261007-a/logs/latest.log` 的读取 **[实测，但我本人未复核该日志]**：

> 96 个新区块 / 91 秒 = **1.05 chunks/s**，中途出现 **50.15 秒零产出窗口**。

### 2.4 保命线是多少

飞行 33.5 格/秒 = `33.5/16` = 2.094 区块/秒。视距 32 区块 → 需要维持的横带宽度 = `2×32+1` = 65 区块。

```
最低要求 = 65 × 2.094 ≈ 136.1 chunks/s
```

**136 是物理保命线；200–250 是 1.5–1.8 倍余量。**

### 2.5 结论

| 口径 | 实测 | 需要 | 差距 |
|---|---|---|---|
| 暖区服务端短批 | 33 /s | — | 参考值 |
| 冷区真实飞行 | 1.05 /s | ~136 /s | **约 130 倍** |

**我们一直在优化 33 那一侧，但悬崖在 1.05 那一侧。**

而且 1.05/s 里含一个 **50 秒零产出窗口**——那是**停滞**而非吞吐不足。停滞的可回收倍率远大于任何微优化。

> **[未取证]** "96 新区块/91秒"的探针设计与"136/s"的口径是否可直接相除。我不确定该探针测的是"完整 65 宽横带"还是"玩家路径上的窄条"。**下游代理应先确认这一点，再做倍率宣称。** 但 50 秒零产出窗口这一事实与口径无关，无论如何都是主因候选。

---

## 3. 已确证事实清单

### 3.1 区域粒度与容量（[源码] + [实测]）

```java
// SeededV4PlanSource.java:17
public static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-1024, -512, 2048, 1024);
```

| 量 | 值 |
|---|---|
| 区域尺寸 | 2048 × 1024 方块 |
| 列数 | 2 097 152 |
| **区块数** | **8 192** |

**区域权重 [实测]**，来自 `latest.log:156,210`：
```
GEOLAB_REGION_CACHE ... retained_bytes=486539264 budget_bytes=805306368 ...
GEOLAB_REGION_CACHE ... retained_bytes=503316480 ... maximum_weight_bytes=503316480
```
观测到 478 150 656 / 482 344 960 / 486 539 264 / 503 316 480 bytes → **456–480 MiB**。

预算 `REGION_CACHE_BYTES = 768 MiB`（`ScientificGenerationBridge.java:78`）。

**算术必然：2 × 480 MiB = 960 MiB > 768 MiB → 任意两个满配区域无法同时驻留 → 跨区域边界必然触发 LRU 驱逐。**

> **[未取证]** 该 `retained_bytes` 是**保守估算权重**（`retainedBytesEstimate()` 按固定布局计费），**不等于真实 heap**。不要用它推断 OOM。

### 3.2 预取（[源码]）

```java
// ScientificRegionalPrefetch.java:20-45
if (Math.floorMod(server.getTickCount(), 20) != 0) return;      // ← 每秒 1 次
...
var key = targets.getFirst();                                    // ← 只用第 1 个目标
if (prior != null && (!prior.future().isDone() || prior.key().equals(key))) continue;   // ← 全局仅 1 个在飞
```

**三个硬上界叠加**：每秒 1 次检查 / 全局 1 个 speculative flight / 只返回第一个跨区目标。

`RegionalPrefetchTrajectory.targets()` 前瞻距离 = `min(4096, speed*40 + visibleBlocks)`。33.5 格/秒 + 视距 512 → **1852 方块**，而区域 X 向宽 **2048**。

**即：视线长度只有区域宽度的 0.904 倍。**

### 3.3 `final_density` 缺 interpolated（[源码] + [推算]）

```json
// scientific_tall_bare_rock.json:30-40
"final_density": { "type": "geolab:horn_peak_height", ... }
```

`NoiseChunk.wrapNew()` 只把 `DensityFunctions.Marker` 转成插值器：

```java
protected DensityFunction wrapNew(DensityFunction function) {
    return switch (function) {
        case DensityFunctions.Marker(DensityFunctions.Marker.Type type, DensityFunction wrapped) -> {
            switch (type) {
                case Interpolated: yield new NoiseChunk.NoiseInterpolator(wrapped);   // ← 仅此免逐点
                ...
        default -> ... : function;                                                    // ← GeoLab 落这里
    };
}
```

`HornPeakDensityFunction implements DensityFunction.SimpleFunction`，**未覆盖 `fillArray`**，默认实现是逐点：

```java
// DensityFunction.java:117-120
interface SimpleFunction extends DensityFunction {
    @Override
    default void fillArray(double[] output, DensityFunction.ContextProvider contextProvider) {
        contextProvider.fillAllDirectly(output, this);
    }
}
```

**量化 [推算]**（`size_horizontal=1, size_vertical=2` → cellWidth=4, cellHeight=8）：

| | 每区块 `compute()` 次数 |
|---|---|
| 有 interpolated | `5 × 5 × 1025` = **25 625** |
| 无（现状） | `16384 cells × 128` = **2 097 152** |
| 比率 | **81.8 倍** |

**覆盖全部 8 个 noise_settings，无例外。**

**⚠ 适用路径：仅 native-off / native-fill 被跳过的回退路径。** 不适用于 33/s 的 native-on 路径。

### 3.4 已修复的旧问题（不要重复优化）

| 旧问题（仓库根 `src/main`） | v4-fixes 现状 |
|---|---|
| 每方块 `synchronized(provider)` + SHA-256 全量合约摘要 | 已被 `ChunkColumnSnapshot` + `ApprovalHandle.requireCurrent()` 替代 |
| rev4 无列缓存 | `nativeSnapshot()` 有 ThreadLocal 缓存（`HornPeakDensityFunction.java:325-333`） |
| NOISE 每 Y 路径有锁/哈希 | `ChunkColumnSnapshot.density()` 注释："No lookup, parsing, column construction or monitor acquisition in this Y path" |

关键实现（`ApprovedPlanProvider.java:40-42`）：
```java
public void requireCurrent() {
    if (owner.publication != expected) owner.requireExpected(expected);   // ← volatile 读，快路径无锁
}
```

### 3.5 质量缺陷：`RegionalPlanPendingException` 零捕获（[源码]）

唯一生产抛出点 `ScientificGenerationBridge.java:222-227`：

```java
var owner = seededSource != null && !SeededV4PlanSource.contains(x, z)
        ? readyRegion(SeededV4PlanSource.regionAt(x, z)).orElseThrow(() ->
                new RegionalPlanPendingException(SeededV4PlanSource.regionAt(x, z))) : this;
```

`readyRegion()` 用 `regions.getIfReady(...)`——**只观察，绝不启动或等待 flight**。

`pending-trace` 代理全仓核实 **[源码]**：
- 构造函数 `private`，全仓仅 4 处命中（定义 + 抛出 + QA 探针 + 单测）
- `grep "exceptionally\|\.handle("` 在 `src/main/java` → **零命中**
- 两个运行时同步消费方 **均无 try/catch**：`ScientificNativeChunkFill.java:121`、`HornPeakDensityFunction.java:331`

**这是正确性风险，优先级高于性能。** 但 `PERF_AUDIT_REVIEW_2026-10-10.md:83` 的边界必须遵守：

> 正确修复方向是让实际消费者在进入同步查询前获得其精确、已批准的区域/快照证据，并保留 fail-closed；**不是在 worldgen 线程中 `join/get` 整个区域。**

> **[未取证]** 该异常冒泡到 MC worldgen 后的处置（重试 / 丢弃区块 / 日志刷屏 / 崩溃）。

---

## 4. 剩余杠杆（按可兑现量级排序）

### 杠杆 1：区域流水线（**最大**）

**问题**：区块要的区域没准备好 → 抛异常 / 不产出 → **零吞吐**。

**已知约束叠加**：
- 区域 = 8192 区块
- 两区域放不下（§3.1）
- 预取每秒 1 次、全局 1 个在飞、只取第一个目标（§3.2）
- 区域准备只有 2 个线程（`RegionalPreparationExecutor`：2 workers, queue 32, **`AbortPolicy`**）
- 物理域只有 `max(1, min(4, CPU-2))` 个 worker（`RegionalPlanningWork.java:13`）

**这不是 CPU 问题，是调度问题。**

**方向**（`PERF_AUDIT_REVIEW_2026-10-10.md:125` 认可）：
> 可以把单目标改为有界的 region demand queue，或提高检查频率/提前量；预取仍只能提交完整的、已批准的区域证据，并保持 region identity、epoch、halo 与取消语义。

**不触碰科学语义**：计划仍精确、仍 fail-closed，只是不再让生成线程饿死。

### 杠杆 2：客户端光照节流（**可能是真正的上限**）

`client-audit` 代理报告 **[源码，但我本人未独立核实]**：

```java
// ScientificClientLightQueueDrain.java:9-10
public static final long BUDGET_NANOS = 2_000_000L;
public static final int MAX_ACTIONS = 128;
```

```java
// ScientificClientLightBudgetMixin.java:25-30
@Inject(method = "pollLightUpdates()V", at = @At("HEAD"), cancellable = true, require = 1)
private void geolab$budgetLightUpdates(CallbackInfo callback) {
    if (!ScientificBlockLightPipeline.scientific((ClientLevel) (Object) this)) return;
    ScientificClientLightQueueDrain.drain(lightUpdateQueue);
    callback.cancel();                                    // ← 整段替换原版
}
```

原版（`ClientLevel.java:289-301`）：
```java
int lightUpdatesPerFrame = size < 1000 ? Math.max(10, size / 10) : size;   // ← ≥1000 时全量排空
```

**按 60 fps 计算上限：`128 × 60 = 7680 动作/秒`。** 若每区块需 1000+ 光照动作 → **客户端上限约 7.7 区块/秒**，远低于服务端 33/s。

**这能解释"停在已加载区域边缘仍持续严重卡顿"。**

> **[未取证]** 该代理结论我未核对源文件。**下游代理必须首先独立复核这一条**——若成立，它改写整个优先级排序。

### 杠杆 3：无损算法项

见 §6 与 §7。小但确定。

### 杠杆 4：锁与生命周期争用

来自 `baseline-20261007-a-jfr-summary.json` **[实测]**：
```json
"java.util.concurrent.locks.AbstractQueuedSynchronizer.signalNext": 168   // 3.16%
```
`AQS.signalNext` 是 monitor 争用的直接信号。对应 §5.3 的三处全局锁。

---

## 5. 新增发现（两份报告都未提及）

### 5.1 `Ap2.fillArray` 在 cell 填充循环中每次分配数组

**这是本次审查新发现的最重要的一条。**

```java
// DensityFunctions.java  Ap2.fillArray
@Override
public void fillArray(double[] output, DensityFunction.ContextProvider contextProvider) {
    this.argument1.fillArray(output, contextProvider);
    switch (this.type) {
        case ADD:
            double[] v2 = new double[output.length];      // ← 每次 cell 分配
            this.argument2.fillArray(v2, contextProvider);
            for (int i = 0; i < output.length; i++) { output[i] += v2[i]; }
            break;
```

而 `NoiseChunk` 构造器把 final_density 包成 ADD：

```java
// NoiseChunk.java:156-159
DensityFunction fullNoiseValue = DensityFunctions.cacheAllInCell(
        DensityFunctions.add(wrappedRouter.finalDensity(), DensityFunctions.BeardifierMarker.INSTANCE))
    .mapAll(this::wrap);
```

`selectCellYZ` 每 cell 调一次 `cellCache.noiseFiller.fillArray(cache.values, this)`：

```java
// NoiseChunk.java:301-309
public void selectCellYZ(int cellYIndex, int cellZIndex) {
    ...
    for (NoiseChunk.CacheAllInCell cellCache : this.cellCaches) {
        cellCache.noiseFiller.fillArray(cellCache.values, this);
    }
```

**量化 [推算]**：

| 量 | 值 |
|---|---|
| 每区块 cell 数 | `4 × 4 × 1024` = 16 384 |
| 每次分配的数组 | `double[128]` ≈ 1040 字节 |
| **每区块分配量** | **≈ 17.0 MB** |
| 33 chunks/s 下 | **≈ 561 MB/s** |

**这是 vanilla 侧的分配，GeoLab 无法直接改**，但它是 native-off 路径 GC 压力的重要来源。
**[未取证]** 未测实际 GC 时间占比。注意 `baseline-20261007-a` JFR 中 `Ap2.fillArray` 仅 25 样本（0.47%），与其分配量不成正比——**说明分配本身廉价，但会推高 GC**。

### 5.2 `find_top_surface` 可闭式求解（O(688) → O(1)）

`preliminary_surface_level` 配置（`scientific_tall_bare_rock.json:59-75`）：
```
upper_bound = 4000, lower_bound = -1500, cell_height = 8
```

`FindTopSurface.compute`：
```java
int topY = Mth.floor(this.upperBound.compute(context) / this.cellHeight) * this.cellHeight;
for (int blockY = topY; blockY >= this.lowerBound; blockY -= this.cellHeight) {
    if (this.density.compute(new DensityFunction.SinglePointContext(context.blockX(), blockY, context.blockZ())) > 0.0)
        return blockY;
}
```

**每列最坏 `(4000-(-1500))/8 + 1 = 688` 次 `compute()`。**

**但我们的密度对 y 严格单调递减**：
```java
// ChunkColumnSnapshot.java:200-210  HEIGHTFIELD 分支
return solidTops[index] + 0.5 - y;
```

`density > 0` ⟺ `y ≤ solidTopY`。所以答案是算术序列中 ≤ `solidTopY` 的最大项：

```
k = ceil((4000 - solidTopY) / 8)
answer = 4000 - 8k
```

**O(688) → O(1)，结果完全相同。这不是近似。**

**若该路径在 native-on 飞行中仍被调用，这是一条纯收益。**（`ARCHITECTURE_ENGINE_AUDIT_2026-10-10.md:9` 指出 STRUCTURE_STARTS 的 `firstOccupied`/`firstFree` 高度查询会走 `getBaseHeight` → 该路径。）

**[未取证]** 未确认 native-on 下该路径的实际调用次数与耗时占比。**必须先测。**

### 5.3 三处全局串行点

**(a) telemetry 静态锁 [源码]**

```java
// ScientificGenerationTelemetry.java:25
private static synchronized State state(ServerLevel level) {
```

`ScientificChunkStageTimingMixin` 对 **6 个阶段**各 wrap 一次（`generateNoise`/`generateSurface`/`generateFeatures`/`initializeLight`/`light`/`full`），每次都调 `state(level)`。**纯观测代码进最热路径，每区块 6 次。**

**(b) `MATERIALS` 全局 monitor [源码]**

```java
// ScientificAsyncNoisePreparation.java:25
private static final java.util.Map<ChunkAccess, PreparedChunk> MATERIALS = new java.util.WeakHashMap<>();
```
访问点 `:47, :77, :85, :97, :108` 全部在 `synchronized (MATERIALS)` 内。**`static`，跨维度共享。**

**(c) 快照池 2 worker [源码]**

```java
// ScientificGenerationBridge.java:80-81
SNAPSHOTS = new com.geolab.worldgen.performance.SnapshotPreparationExecutor<>(2, 8192);
```
而 `prepareNoiseSnapshots()`（`:295-304`）**每区块必然提交 4 个**（halo 的 `(cx+{0,1}, cz+{0,1})`）。

**⚠ 边界（`PERF_AUDIT_REVIEW_2026-10-10.md:67` 正确指出）**："每区块 4 个提交"**不等于**"4 次独立构建"。`SnapshotPreparationExecutor.submit` 按 `SnapshotKey` 合并 in-flight（`joined++`），相邻区块还会共享 halo key。**只有 `peakPending` / `maximumQueueWaitNanos` / `workNanos` / `rejected` 同时显示饱和，才能把 2 worker 定为 P0。**

### 5.4 其他零散浪费

```java
// HornPeakDensityFunction.java:300-303
public java.util.List<ScientificTerrainV3.MaterialLayer> materials(int x, int z) {
    if (generationRevision == ScientificGenerationBridge.GENERATION_REVISION) {
        nativeSnapshot(x, z).columnAt(x, z);      // ← 求值后丢弃
        return List.of();
```

`AlpineSurfaceFeature.java:191` 在 256 列循环内每列调 `level.getChunk(...)`，而同文件 `:121` 已取过一次但结果未复用。

---

## 6. 待测清单（供代理执行）

**按依赖顺序排列。T1–T3 是阻塞性的——不测就无法排优先级。**

### T1 —— 分离 native-on / native-off 的真实 CPU 路径 ★最高优先

**问题**：33/s 路径的 CPU 花在哪里？

**方法**：在**相同 seed / profile / 模块 / JVM / 视距**下，分别采 JFR（native `true` 与 `false`），按**调用栈**分类，而非按方法名。

**必须能区分这 4 条**（`PERF_AUDIT_REVIEW_2026-10-10.md:43-47`）：
1. vanilla NOISE `NoiseChunk` 逐点密度
2. native heightfield 写入（`ScientificNativeChunkFill.writeHeightfield`）
3. 结构阶段同步高度查询
4. FEATURES / 光照 / 序列化 / 客户端应用

**关键栈帧**：`HornPeakDensityFunction.compute`、`ChunkColumnSnapshot.density`、`NoiseChunk.fillAllDirectly`、`DensityFunctions$Ap2.fillArray`、`ScientificNativeChunkFill.writeHeightfield`

**通过条件**：明确各路径样本占比，native-on/off 分开报告。

---

### T2 —— 破解 `uniform-v3-native` 的 74% "other" ★最高优先

**问题**：最快的那个配置里，**74% 的 CPU 样本落在现有分类器无法识别的桶中**。

```json
// uniform-v3-native-20261007-a-jfr-summary.json
"execution_samples": 512,
"categories": { "other": ~74%, "engine_NOISE": 8%, "engine_LIGHT": 7% }
```

对照 `uniform-v3-default`（native=False, 3310 样本）：`native_material_FEATURES=45%, engine_NOISE=43%, other=11%`。

**即：我们认得的所有阶段，在最快的配置里加起来只有 26%。这是最大的盲区。**

**方法**：扩大分类器正则，把 `other` 细分。候选：
- `Worker-Main` 线程池调度 / `CompletableFuture` 回调
- GC 线程
- 序列化（`SerializableChunkData`）
- 网络（`ChunkMap` 发包）
- `ScientificAsyncNoisePreparation` 的 monitor 等待
- 快照构建（`NativeMetreColumnSource.chunkSnapshot` → `frozenColumn` → `GeologicalHistory.column`）
- 未覆盖的 vanilla FEATURES

**通过条件**：`other` 降到 <15%，剩余项逐一有名有姓。

**⚠ 样本量警告**：512 样本过小，结论置信度低。**应重采，目标 ≥5000 样本。**

---

### T3 —— 独立复核客户端光照节流 ★最高优先

**问题**：`client-audit` 代理报告客户端光照被压到 128 动作 / 2 ms，而原版在队列 ≥1000 时全量排空。**若成立，它是真正的上限。**

**我未核实过这三个文件**，必须独立复核：
- `src/main/java/com/geolab/client/model/ScientificClientLightQueueDrain.java`
- `src/main/java/com/geolab/mixin/ScientificClientLightBudgetMixin.java`
- `src/main/java/com/geolab/client/ScientificClientFrameTelemetry.java`

**必须测的量**：
1. 实测每个区块入队多少光照动作（原版计数）
2. 飞行时队列长度的时间序列（是否常态 ≥1000）
3. 客户端 `apply` / `light` / `mesh` 各自的耗时（**独立计时，不与服务端混算**）
4. `budgetStops` / `capStops` 计数器的增长速率

**通过条件**：给出"客户端上限 X 区块/秒"，并与服务端数字对比，确定谁是较小的那个。

---

### T4 —— 快照池是否饱和

**问题**：2 worker 是否真是瓶颈？

**方法**：现有计数器已齐备，**无需改代码**。读日志行：
```
GEOLAB_PREPARATION_WORKERS regional_active=... regional_queued=... regional_completed=...
  snapshot_active=... snapshot_queued=... snapshot_pending=... snapshot_peak_pending=...
  snapshot_submitted=... snapshot_joined=... snapshot_completed=... snapshot_failed=...
  snapshot_rejected=... snapshot_queue_wait_ms=... snapshot_max_queue_wait_ms=... snapshot_work_ms=...
```

**通过条件**：`maximumQueueWaitNanos` / `workNanos` 比值持续升高 **且** `rejected > 0` **且** `peakPending` 触顶 → 判定饱和。**只看 worker 数不算证据。**

**⚠ `PERF_AUDIT_REVIEW_2026-10-10.md:54` 的限定**：continuation/callback 时间**不计入** `workNanos`。

---

### T5 —— 区域生命周期关联

**问题**：是否同 key 反复重建？NOISE → FEATURES 是否丢 owner？

**方法**：读日志行 `GEOLAB_REGION_CACHE`：
```
active=... entries=... retained_bytes=... budget_bytes=... loads=... completed=...
failed=... hits=... joins=... oversized=... evictions=... rejected=...
last_weight_bytes=... maximum_weight_bytes=...
```

**通过条件**：
- `loads` 远大于 `hits` → 反复重建
- `evictions` 随飞行递增 → 跨边界驱逐（§3.1 预言的行为）
- **必须按 region key 关联**，现有日志无 key 标识 —— **这需要新增埋点**

**⚠ 注意**：`active=0` **不证明**没有区域工作。同步 loader 在调用者上执行，被撤销的 loader 在 future 完成前仍占账。见 `PERF_AUDIT_REVIEW_2026-10-10.md:95`。

---

### T6 —— 50 秒零产出窗口的栈 ★高优先

**问题**：真实飞行的 50.15 秒停滞，当时线程在做什么？

**方法**：在长飞试验中，对停滞窗口**采样线程栈**（已有 `ScientificServerStallWatchdog`，检查其是否覆盖此场景）。

**通过条件**：拿到停滞期间 `Worker-Main-*` 与 `Server thread` 的栈分布，判定是：
- 区域规划等待 → 杠杆 1
- 快照队列等待 → 杠杆 4c
- monitor 争用 → 杠杆 4
- 异常重试循环 → §3.5
- 空转 → 其他

---

### T7 —— 无损性差分测试（所有优化前必须建立）

**问题**：如何证明优化不改变产物？

**方法**：固定 seed / profile / chunk 坐标，导出并比对：
1. `ChunkColumnSnapshot` 每列 `solidTopY`（逐值）
2. 区块方块状态（逐体素或哈希）
3. 四类 heightmap
4. 材料分层 / 水的哈希

**通过条件**：优化前后**逐值一致**或规定误差内一致；异常仍 fail-closed。

**这条是"不拿科学性换速度"的可执行保障，应在任何改动前先建立。**

---

### T8 —— `find_top_surface` 调用次数与成本

**问题**：§5.2 的闭式优化是否值得做？

**方法**：计数器统计 `FindTopSurface.compute` 的下探迭代总次数，以及每列平均迭代数。

**通过条件**：若 `688 × 列数` 在实测中占比 >5%，则值得做。

**若 implement**：必须以 T7 证明 `O(1)` 解与逐点扫描**逐值相同**。

---

### T9 —— `Ap2.fillArray` 分配的 GC 影响

**问题**：§5.1 推算的 17 MB/区块 是否真的推高 GC？

**方法**：JFR 中 `jdk.ObjectAllocationSample` + `jdk.GCPhasePause`，按类统计 `double[]`。

**通过条件**：给出 GC 时间占 worldgen 总时间的比例。若 <3%，则此项不重要。

---

### T10 —— 结构阶段同步查询计数

**问题**：`PERF_AUDIT_REVIEW_2026-10-10.md:42` 指出 native-on 仍可能在 STRUCTURE_STARTS 触发 `HornPeakDensityFunction.compute()` 或同步快照读取。

**方法**：统计 `ChunkGenerator.getBaseHeight` / `getBaseColumn` 调用次数，以及它们是否落在 `doFill` 之外。

**通过条件**：量化该路径占比。**`PERF_AUDIT_ENGINE` 文档指出的 RuinedPortal 四角查询、MESA mineshaft 查询是具体候选。**

---

### T11 —— 区域权重的真实 heap

**问题**：456–480 MiB 是估算权重还是真实占用？

**方法**：在 `maximum_weight_bytes` 达到峰值时抓 heap histogram，对比 `ScientificGenerationBridge.retainedBytesEstimate()`。

**通过条件**：给出估算 vs 实测的偏差倍数。**这决定「两区域放不下」是真实约束还是计费假象。**

---

### T12 —— 持续飞行联合验收

**问题**：最终目标是否可达？

**方法**（`PERF_AUDIT_REVIEW_2026-10-10.md:153`）：
> 33.5 格/s、32 区块视距、跨区域连续飞行

**必须同时观测**：FULL / ticking / send-ready 持续前进；**客户端 apply / light / mesh 单独计时**；tick P95/P99；GC；拒绝；停顿取栈。

**通过条件（需用户确认口径）**：
- 服务端 fresh send-ready ≥ 136/s（保命线）或 ≥200/s（目标）
- 客户端可见区块完成速率 ≥ 需要值
- 无永久 pending / 异常刷屏

---

## 7. 无损 vs 有害的边界

### 7.1 无损（可做）

| 项 | 为什么无损 |
|---|---|
| exact `fillArray`（按列缓存 `solidTopY`） | HEIGHTFIELD 下密度对 y 严格线性；同列 8 次重复读取 → 缓存后**结果逐位相同**。**不做 X/Z 插值。** |
| `find_top_surface` 闭式解（§5.2） | 单调函数的最优解有唯一闭式表达 |
| 删除 `materials()` 的无效读取（§5.4） | 求值后丢弃，产物不变 |
| `validateNativeGeology` 复用 chunk 引用（§5.4） | 同一 map 查找 |
| telemetry 去全局锁 | 观测代码，不进生成语义 |
| `MATERIALS` 改并发结构 | 工程问题；**必须保留** `PreparedChunk` 的 bridge/epoch/approval/snapshot live 校验 |
| 快照 worker 数（单因素实验） | 调度参数 |
| 预取队列扩展（§4 杠杆 1） | 调度参数；仍只提交完整已批准证据 |

### 7.2 有害（禁止）

`PERF_AUDIT_REVIEW_2026-10-10.md:136-143` 列出 6 条，我完全同意：

1. **顶层直接套 `minecraft:interpolated`** —— X/Z 三线性插值会抹平 `solidTopY`，改变固体顶部、材料分层与 standing-water 边界。**除非先证明该空间误差可接受，否则禁止。**
2. 用近似高度 / AIR / 默认 PLAINS / 静默 fallback 掩盖区域未 READY
3. 在 worldgen 线程同步 `join/get` 完整区域规划
4. 关闭 approval / live / epoch 校验，或把 revoked snapshot 当作可继续使用
5. 降低 view-distance、减少世界内容、预生成固定航线，冒充达标
6. 把 native-on/off、冷规划/暖缓存、服务端完成/客户端显示混在同一个吞吐数字中

**第 1 条是唯一真正的"科学性 vs 速度"取舍。它已被否决，不需要用户动摇。**

---

## 8. 明确的未取证事项

1. **无任何 JFR / 基准由本次审查亲自采集。** 所有数字来自项目已有证据文件。
2. **未通读 `docs/feedback/` 下 Oct 7 批次 30 余份文档**（`CHUNK_THROUGHPUT_2026-10-07.md`、`PERFORMANCE_BRAINSTORM_2026-10-07.md`、`SPEED_NEXT_RESEARCH_2026-10-07.md`、`PROOF_COST_RESEARCH_2026-10-07.md`、`SPECULATIVE_GENERATION_RESEARCH_2026-10-07.md`、`THROUGHPUT_ARCHITECTURE_ASTRA_2026-10-07.md` 等）。**其中可能已含本文档的部分结论。采信前应先对账。**
3. **未独立核实 `client-audit` 的客户端光照结论**（T3）。
4. **未核实 `granularity-audit` 的 1.05/s 与 50.15 秒窗口**（该代理自述推翻了自己上一轮三个结论，可靠性存疑）。
5. **未确定 `RegionalPlanPendingException` 在 MC 侧的处置**（T6 相关）。
6. **未采信任何 `15–25 ns` 类单点估算** —— 已撤回相关推论。
7. **未核对 `RegionKey(0,0)` 特例**（`ScientificGenerationBridge.java:239,280,347` 三处绕过 LRU）的实际性能影响。

---

## 9. 给用户的直接结论

**关于"排除之后还剩多少空间"：**

1. **靶子错了。** 33/s 是暖区、服务端、规划成本为零的数字。真实飞行是 1.05/s。**差距不是 6 倍，而是约 130 倍，且其中大部分是"停滞"而非"算力不足"。**
2. **保命线是 136 chunks/s**，不是 200。200–250 是 1.5–1.8 倍余量。
3. **最大杠杆是调度而非算力**：区域流水线（区域 8192 区块、两区域放不下、预取每秒 1 个）。
4. **可能存在一个我们尚未看见的上限**：客户端光照 128 动作/2 ms。若成立，服务端优化到 200/s 也不会让玩家看到 200/s。
5. **最大的盲区**：最快的配置里 74% 的 CPU 样本无法归因。

**关于科学性与速度：**

**在当前这份问题清单上，没有任何一条需要你牺牲科学性。**

- 唯一真正的取舍（顶层 `interpolated`）**已被双方否决**
- 其余全部无损：同列去重、等价闭式解、删无效读取、锁与生命周期工程、调度参数
- 复核文件列的 6 条禁止项，没有一条是我们为了速度需要碰的

**关于能不能做到：**

**我无法承诺 200–250 可达**，理由：
- 从 1.05/s 到 136/s 是 130 倍，绝大部分应来自消除停滞；但停滞解除后的**稳态吞吐**取决于那 74% 的 `other` 是什么（**T2 未做之前无法回答**）
- 若客户端光照是硬上限，服务端达标也不等于玩家达标（**T3 未做之前无法回答**）

**但我可以说：目前没有任何证据表明 136/s 不可达。** 已确认的障碍都是调度与冗余，不是物理极限。

---

## 10. 建议执行顺序

```
第 0 步（阻塞）  T7 建立无损性差分基线   ← 任何改动前必须先有
第 1 步（阻塞）  T1 + T2 + T3 三项取证   ← 决定后续全部优先级
第 2 步          T6 停滞栈分析           ← 定位 50 秒窗口
第 3 步          T4 + T5 + T11          ← 区域与快照容量
第 4 步          无损项并行实施（§7.1）
第 5 步          杠杆 1 区域流水线改造
第 6 步          调度单因素实验（快照 worker / 预取参数）
第 7 步          T12 联合验收
```

**T1/T2/T3 未出结果前，任何优先级排序都是猜测。**

---

## 附：相关文档

| 文件 | 关系 |
|---|---|
| `PERF_AUDIT_2026-10-10_INDEPENDENT.md` | 我的初审。**§2 归因错误**（见 §1.2），`§2.4` 与 `§3` 表述需修正 |
| `PERF_AUDIT_REVIEW_2026-10-10.md` | 复核。**纠正了我的 §1.2/§1.3 错误，我接受其裁定** |
| `PERF_AUDIT_2026-10-10_baseline.md` | 我的初初审。**基于错误的树（`src/main`），已被取代** |
| `CHUNK_GENERATION_ARCHITECTURE_AUDIT_2026-10-10.md` | 18:23 写就，源码 21:38–22:00 又有改动 |
| `ARCHITECTURE_PLANNING_AUDIT_2026-10-10.md` | 18:26 写就。**`:53` 的 `CallerRunsPolicy` 已过时**（现为 `AbortPolicy`） |
| `docs/PLAYTEST_0.3.8_5_ZH.md` | 33.10/s 的来源与口径声明 |
| `docs/feedback/evidence/P0-20261007/` | 全部 JFR 与 result.json 原始证据 |
