# GeoLab 生成吞吐·独立攻击性审查（2026-10-10）

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

**审查方立场声明**：本文件作者不修改任何代码，仅做独立攻击性审查。不顺着源码注释与设计意图推理，而是专门寻找可提速点与阻塞点。
**审查对象**：`build/v4-fixes/`（活跃工作树）。**不是** 仓库根的 `src/main/`。
**方法**：源码直读 + Minecraft 26.2 反编译源码（`build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`）交叉验证 + 配置 JSON 解析。
**审计快照**：2026-10-10 22:00:58 之后无 Java 源文件变动（75 秒哈希比对确认稳定）。
**本文件不含任何 JFR / 采样器 / 基准实测数据**，所有结论为结构推算或配置推断，逐条标注证据等级。

---

## 0. 结论摘要

| 编号 | 发现 | 等级 | 影响 |
|---|---|---|---|
| **A** | `final_density` 缺少 `minecraft:interpolated` 包装，密度函数按**逐方块**求值而非粗网格 | **P0** | 每区块 2,097,152 次 `compute()`，对比应有的 25,625 次，**冗余 81.8 倍** |
| **B** | `SNAPSHOTS` 快照池硬编码 2 worker，而每区块必然提交 4 个快照 | **P0** | 快照构建串行化，`snapshot_queue_wait` 会堆积 |
| **C** | `ScientificGenerationTelemetry.state()` 是 `static synchronized`，挂在 6 个区块阶段上 | **P1** | 纯观测代码在所有 worldgen 线程间串行 |
| **D** | `ScientificAsyncNoisePreparation.MATERIALS` 是全局 monitor 保护的 WeakHashMap，每区块至少 5 次进出 | **P1** | 所有 worldgen 线程争抢同一把 monitor |
| **E** | `RegionalPlanPendingException` 全仓**零处 catch**，区域未就绪即抛异常 | **P1** | 预取失败从"变慢"变成"区块生成失败" |
| **F** | 区域粒度 2048×1024（8192 区块），预取每秒 1 次、全局 1 个在飞 | **P2** | 预取带宽结构性受限 |

---

## 1. 首要更正：两棵树

审计初期误将仓库根 `src/main/` 当作对象。事实：

| | 仓库根 `src/main` | 本 worktree `build/v4-fixes/src/main` |
|---|---|---|
| Java 文件数 | 370 | 412 |
| 状态 | 旧快照（0.3.6-playtest.1） | **活跃**（`docs/implementation/OPEN_GATES_2026-10-05.md` 声明 `active_worktree: build/v4-fixes`） |
| `HornPeakDensityFunction.compute()` | `:290`，rev4 早退且**无缓存** | `:311`，rev4 走 `nativeSnapshot()`，**有 ThreadLocal 快照缓存** |
| `ColumnCache` | `:59` | `:63` |

**一切性能结论必须以 v4-fixes 为对象。** 仓库根树的 `NativeMetreColumnSource`（每方块 `synchronized(provider)` + SHA-256 全量合约摘要）在 v4 已被 `ChunkColumnSnapshot` 体系替代，**不得作为当前优化目标**。

> 证据等级：代码直读（目录列举 + grep + 行号比对）。

---

## 2. 【P0-A】`final_density` 缺少 `interpolated` 包装 —— 81.8 倍冗余采样

### 2.1 现象

`data/geolab/worldgen/noise_settings/scientific_tall_bare_rock.json`：

```json
"final_density": {
  "base_height": 600, "cell_size": 300, "cirque_count": 4,
  "peak_height": 3600, "variation": 0.85,
  "type": "geolab:horn_peak_height",          // ← 顶层直接是自有函数
  "profile": "seeded-world/v4:...",
  "regional_seed": "geolab:regional_seed",
  "generation_revision": 4
}
```

该文件中 `minecraft:interpolated` 仅出现 3 次（`:109`、`:128`、`:147`），**全部位于 `vein_ridged` / `vein_toggle` 内部**，与 `final_density` 无关。

`preliminary_surface_level`（`:59-75`）内的 `density` 同样是裸的 `geolab:horn_peak_height`。

**该模式覆盖全部 8 个 noise_settings**（`cirque_lake` / `horn_peak` / `horn_peaks` / `ridge_labyrinth` / `scientific_tall_bare_rock` / `talus_rock_glacier` / `typical_landscape` / `u_valley`，以及 `v3/` 子目录）：

```
$ 遍历所有 noise_settings 的 final_density.type
  geolab:horn_peak_height   ← 全部 8 个文件（无例外）
```

对照原版 `data/minecraft/worldgen/noise_settings/overworld.json`：

```
final_density.type = minecraft:min
 └ argument1: minecraft:squeeze
    └ argument: minecraft:interpolated      ← 原版有包装
       └ argument: minecraft:mul ...
```

> 证据等级：配置直读（脚本解析 JSON 输出）。

### 2.2 机制

`NoiseChunk.wrapNew()` 只把 `DensityFunctions.Marker` 转成插值器（`NoiseChunk.java:378-384`）：

```java
protected DensityFunction wrap(DensityFunction function) {
    return this.wrapped.computeIfAbsent(function, this::wrapNew);
}
private DensityFunction wrapNew(DensityFunction function) {
    return switch (function) {
        case DensityFunctions.Marker(DensityFunctions.Marker.Type type, DensityFunction wrapped) -> {
            switch (type) {
                case Interpolated: yield new NoiseChunk.NoiseInterpolator(wrapped);   // ← 只有它免逐点求值
                ...
        case DensityFunctions.HolderHolder(...) -> ...
        default -> function == ... ? ... : function;      // ← GeoLab 走这里，原样返回
    };
}
```

`HornPeakDensityFunction` 实现 `DensityFunction.SimpleFunction`：

```java
// DensityFunction.java:117-120
interface SimpleFunction extends DensityFunction {
    @Override
    default void fillArray(double[] output, DensityFunction.ContextProvider contextProvider) {
        contextProvider.fillAllDirectly(output, this);      // ← 逐点调用 compute()
    }
```

`HornPeakDensityFunction` **没有覆盖 `fillArray`**（已 grep 确认，只有 `compute` / `minValue` / `maxValue` / `codec` / `mapChildren`）。

`NoiseChunk` 构造器把 `finalDensity` 包进 `cacheAllInCell`（`NoiseChunk.java:156-159`）：

```java
DensityFunction fullNoiseValue = DensityFunctions.cacheAllInCell(
        DensityFunctions.add(wrappedRouter.finalDensity(), DensityFunctions.BeardifierMarker.INSTANCE))
    .mapAll(this::wrap);
```

`CacheAllInCell` 持有 `values[cellWidth × cellWidth × cellHeight]`，由 `selectCellYZ` 填充（`:301-309`）：

```java
for (NoiseChunk.CacheAllInCell cellCache : this.cellCaches) {
    cellCache.noiseFiller.fillArray(cellCache.values, this);     // ← 每次 cell 都全量重填
}
```

`noiseFiller` 是 `add(finalDensity, beardifier)`，其 `fillArray` 对 `argument1`（即 `HornPeakDensityFunction`）调用 `fillArray` → `SimpleFunction` 默认实现 → `fillAllDirectly`（`:281-293`）：

```java
public void fillAllDirectly(double[] output, DensityFunction function) {
    this.arrayIndex = 0;
    for (int yInCell = cellHeight - 1; yInCell >= 0; yInCell--)
        for (int xInCell = 0; xInCell < cellWidth; xInCell++)
            for (int zInCell = 0; zInCell < cellWidth; zInCell++) {
                ...
                output[this.arrayIndex++] = function.compute(this);    // ← 真·逐方块
            }
}
```

**结论：每个 cell 无条件重填 128 个值，其中每一个都真实调用 `HornPeakDensityFunction.compute()`。**

> 证据等级：MC 反编译源码直读 + GeoLab 源码 grep。

### 2.3 量化

本配置 `size_horizontal=1`、`size_vertical=2`，经 `QuartPos.toBlock()`（`NoiseSettings.getCellWidth/getCellHeight`）：

| 量 | 计算 | 值 |
|---|---|---|
| `cellWidth` | `1 × 4` | 4 |
| `cellHeight` | `2 × 4` | 8 |
| `cellCountXZ` | `16 / 4` | 4 |
| `cellCountY` | `8192 / 8` | 1024 |
| `fillAllDirectly` 每 cell 求值次数 | `4 × 4 × 8` | 128 |
| cell 总数 | `4 × 4 × 1024` | 16 384 |
| **每区块 `HornPeakDensityFunction.compute()` 调用次数** | `16384 × 128` | **2 097 152** |

**对照有 `interpolated` 时的量级**（`NoiseInterpolator` 只填 `slice[cellCountZ+1][cellCountY+1]`，由 `sliceFillingContextProvider` 按 `cellCountY+1` 点填充，共 `(cellCountXZ+1)²` 次 slice 填充）：

```
(cellCountXZ+1)² × (cellCountY+1) = 5 × 5 × 1025 = 25 625
```

**比率 = 2,097,152 / 25,625 ≈ 81.8 倍。**

### 2.4 为什么这条最可疑

2,097,152 恰好等于区块方块总数（`16 × 16 × 8192`）——即密度场**按每方块求值**。

**单点成本**（`HornPeakDensityFunction.nativeSnapshot` → `ChunkColumnSnapshot.density`）虽然便宜，但非零：

```java
// HornPeakDensityFunction.java:325-333
private ChunkColumnSnapshot nativeSnapshot(int x, int z) {
    var bridge = requireScientificPublication();     // revision 比较 + null 检查
    bridge.approvalFingerprint();                    // ← requireCurrentApproval()：volatile 读
    var cache = columns.get();                       // ← ThreadLocal.get()
    var snapshot = cache.nativeSnapshot;
    if (snapshot == null || !snapshot.contains(x, z)) {   // ← 2 次 floorDiv
        snapshot = bridge.chunkSnapshot(...);
        cache.nativeSnapshot = snapshot;
    }
    return snapshot;
}
```

```java
// ChunkColumnSnapshot.java:200-210
public double density(int x, int y, int z) {
    requireLive();                                   // ← volatile 比较
    requireX(x, z);                                  // ← contains()：2 次 floorDiv
    int index = Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
    if (representation == Representation.HEIGHTFIELD) {
        if (columns[index] == null) return -1;
        return solidTops[index] + 0.5 - y;           // ← 数组读，廉价
    }
    ...
}
```

按单次约 15–25 ns 估：**单区块密度求值 ≈ 31–52 ms**。

**这条给出一个硬上限论证**：目标 200 区块/s、假设 8 个 worldgen 工作线程，则每区块墙钟预算 = `8 / 200 = 40 ms`。**仅密度求值一项就吃掉全部预算**，尚未计入 aquifer、`section.setBlockState`、heightmap 更新、surface、FEATURES。**当前配置在结构上不可能达到 200 区块/s。**

反过来在 33 区块/s 下（每区块墙钟 242 ms），密度占约 17%——**这提示 33/s 可能还有其他主因**，见 §3、§4。两条并不互斥。

> 证据等级：调用次数为**严格推算**（配置 + MC 源码）；单点耗时为**未取证的估算**；"结构上不可能达到 200" 为**推算结论**，依赖线程数假设。

### 2.5 一个重要的语义机会

`ChunkColumnSnapshot.density()` 在 `HEIGHTFIELD` 表示下返回 `solidTops[index] + 0.5 - y` —— **沿 Y 方向严格线性**。

`fillAllDirectly` 的循环顺序是 `yInCell` 外层、`xInCell` 中层、`zInCell` 内层。因此对同一 cell 的 128 次调用中，**同一个 `(x,z)` 列被求值 8 次**（每个 y 一次），而这 8 次结果是同一列上的线性函数值。

**这 8 倍冗余（128 → 16）是 engine 的 cell 填充结构决定的，无法通过配置消除**，但可以在函数内部用一个小型 `(x,z)` 记忆表消掉。当前 `nativeSnapshot()` 只缓存了 `ChunkColumnSnapshot` 对象，**没有缓存"本列已算过的 surface"**。

若改用 `minecraft:interpolated`，Y 方向插值对线性函数**精确无损**；但 X/Z 方向会在 4×4 cell 内对 16 个不同列做三线性混合，**会把 `solidTopY` 抹平最多数个方块**，破坏 `ChunkColumnSnapshot` 的逐列精确占用语义。这条需要与科学约束权衡，不是纯性能改动。

> 证据等级：代码直读 + 语义推理。**未取证**：抹平的实际幅度。

---

## 3. 【P0-B】快照池 2 worker vs 每区块 4 快照

```java
// ScientificGenerationBridge.java:80-81
private static final com.geolab.worldgen.performance.SnapshotPreparationExecutor<SnapshotKey, ChunkColumnSnapshot>
        SNAPSHOTS = new com.geolab.worldgen.performance.SnapshotPreparationExecutor<>(2, 8192);
```

```java
// ScientificGenerationBridge.java:295-304
public CompletableFuture<List<ChunkColumnSnapshot>> prepareNoiseSnapshots(int chunkX, int chunkZ) {
    var futures = new java.util.ArrayList<CompletableFuture<ChunkColumnSnapshot>>(4);
    for (int z = 0; z <= 1; z++) for (int x = 0; x <= 1; x++)
        futures.add(chunkSnapshotAsync(Math.addExact(chunkX, x), Math.addExact(chunkZ, z)));
    return CompletableFuture.allOf(...)...
}
```

**每个区块的 NOISE 阶段必然提交 4 个快照任务，而池只有 2 个线程。** 即每区块需要 2 个串行轮次。

单个快照的构建成本（`NativeMetreColumnSource.chunkSnapshot()`）：

```java
var snapshot = chunks.get(key, generation, () -> {
    int minX = ..., minZ = ...;
    var values = new Column[256];
    for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++)
        values[dz * 16 + dx] = frozenColumn(minX + dx, minZ + dz);   // ← 256 次
    ...
});
```

而 `frozenColumn()` 内部（`NativeMetreColumnSource.java:238-259`）除支持索引查询外，还有：

```java
var rocks = material == null || material.geology().isEmpty() ? List.<RockInterval>of()
        : material.geology().orElseThrow().column(x, z, world.reselectionRecipe().minY(), top);
```

`GeologicalHistory.column()` 用 `TreeSet<Integer>` 收集切面、再经 `GeologicalRayCompiler.boundaries()` 逐侵入体细化（内部还有 `TreeSet<Double>`），**每列一次**。

**因此：每区块 1024 列的地质求解，全部压在 2 个线程上。** 注意 `SNAPSHOTS` 是 `static`，所以**所有维度、所有区块共享这 2 个线程**。

已存在的观测计数器（`SnapshotPreparationExecutor.Metrics`）：`queued`、`pending`、`peakPending`、`queueWaitNanos`、`maximumQueueWaitNanos`、`rejected`——**无需改代码即可验证本条**，只需读 `GEOLAB_PREPARATION_WORKERS` 日志行。

> 证据等级：代码直读。**未取证**：实际 `snapshot_max_queue_wait_ms` 数值。

---

## 4. 【P1-C/D/E】三处全局串行点

### 4.1 telemetry 的静态锁（C）

```java
// ScientificGenerationTelemetry.java:25
private static synchronized State state(ServerLevel level) {
    if (!(level.getLevelData() instanceof TallWorldIdentityAccess identity)
            || identity.geolab$tallIdentity().isEmpty()) return null;
    return LEVELS.computeIfAbsent(level, ignored -> new State());
}
```

`ScientificChunkStageTimingMixin` 对 **6 个阶段**各 wrap 一次（`generateNoise` / `generateSurface` / `generateFeatures` / `initializeLight` / `light` / `full`），每次都调用 `ScientificGenerationTelemetry.stage(...)` → `state(level)`。

**所有 worldgen 线程在这把静态 monitor 上排队，每个区块 6 次。** 这是纯观测代码，却进了最热的路径。同一文件的 `onTick` 也整体 `synchronized (ScientificGenerationTelemetry.class)`。

另注：`LEVELS` 是 `WeakHashMap`，`computeIfAbsent` 内部会做 `expungeStaleEntries`。

> 证据等级：代码直读。

### 4.2 `MATERIALS` 全局 monitor（D）

```java
// ScientificAsyncNoisePreparation.java:25
private static final java.util.Map<ChunkAccess, PreparedChunk> MATERIALS = new java.util.WeakHashMap<>();
```

访问点（`:47`、`:77`、`:85`、`:97`、`:108`）全部在 `synchronized (MATERIALS) { ... }` 内。按每区块流程：

1. `fill()` 完成回调写入（`:47`）
2. `features()` 读取（`:77`）
3. `features()` 写回（`:85`）
4. `materialSnapshot()` 读取（`:97`）——**这是 FEATURES 阶段的逐区块调用**
5. `releaseMaterials()` 移除（`:108`）

`MATERIALS` 是 `static`，**跨维度共享**。`ChunkAccess` 作 key 且 `WeakHashMap` 也意味着 `expungeStaleEntries` 会在每次操作时执行。

> 证据等级：代码直读。

### 4.3 `RegionalPlanPendingException` 零 catch（E）

```java
// ScientificGenerationBridge.java:222-228
public ChunkColumnSnapshot chunkSnapshot(int chunkX, int chunkZ) {
    requireCurrentApproval();
    var pinned = noiseSnapshots.get();
    if (pinned != null) { ... return snapshot; }
    int x = ..., z = ...;
    ScientificGenerationBridge owner = seededSource != null && !SeededV4PlanSource.contains(x, z)
            ? readyRegion(SeededV4PlanSource.regionAt(x, z)).orElseThrow(() ->
                    new RegionalPlanPendingException(SeededV4PlanSource.regionAt(x, z))) : this;
```

`readyRegion()` 用 `regions.getIfReady(...)`（`:66-74`）——**只观察，绝不启动或等待 flight**。

全仓 grep 结果：`RegionalPlanPendingException` **只在 `:68` 定义、`:226` 抛出，零处 catch**。

**这意味着区域未就绪时区块生成不是变慢，而是抛 `IllegalStateException`。** 唯一的提前准备来源是 `ScientificRegionalPrefetch`（见 §5）。若预取未命中且玩家已越过区域边界，该异常会向上冒泡到 MC 的 worldgen。

**未取证**：MC 侧对此异常的处置（区块重试 / 丢弃 / 日志刷屏 / 服务器崩溃）。这是当前最需要实测的一条。

> 证据等级：代码直读（定义与抛出）；**未取证**（异常后果）。

---

## 5. 【P2-F】区域粒度 vs 预取带宽

### 5.1 粒度

```java
// SeededV4PlanSource.java:17
public static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-1024, -512, 2048, 1024);
```

| 量 | 值 |
|---|---|
| 区域尺寸 | 2048 × 1024 方块 |
| 区域列数 | 2 097 152 |
| **区域区块数** | `(2048/16) × (1024/16)` = 128 × 64 = **8192 区块** |

`RegionalLakePlanSource` 把该区域切成 8 个 512×512 物理域（`for (z += 512) for (x += 512)`），提交到 `RegionalPlanningWork` 并**按原序 await**。

### 5.2 预取带宽

```java
// ScientificRegionalPrefetch.java:20-45
public static void onTick(ServerTickEvent.Post event) {
    ...
    if (Math.floorMod(server.getTickCount(), 20) != 0) return;        // ← 每秒 1 次
    ...
    var targets = RegionalPrefetchTrajectory.targets(player.getX(), player.getZ(), vx, vz,
            Math.min(64, server.getPlayerList().getViewDistance()) * 16);
    if (targets.isEmpty()) continue;
    ...
    var key = targets.getFirst();
    var prior = HINTS.get(bridge);
    if (prior != null && (!prior.future().isDone() || prior.key().equals(key))) continue;   // ← 全局 1 个在飞
    HINTS.put(bridge, new Hint(key, bridge.prefetchRegion(key)));
}
```

```java
// RegionalPrefetchTrajectory.java:14-23
double distance = Math.min(4096, speed * 40 + visibleBlocks);
for (double step = 128; step <= distance + 127; step += 128) {
    ...
    if (!current.equals(region)) return List.of(region);      // ← 只返回 1 个目标
}
```

**三个硬上界**：

1. **每秒仅 1 次检查**（`tick % 20`）
2. **全局仅 1 个 speculative flight**，且 `prior.key().equals(key)` 时**直接跳过**
3. **只返回 1 个区域目标**

按玩家速度 33.5 格/秒、视距 32 区块（`visibleBlocks = 512`）：
- 前瞻距离 = `33.5 × 40 + 512` = 1852 方块（未触发 4096 上限）
- 每秒跨越区块数 ≈ `33.5 / 16` ≈ **2.1 区块/秒**
- 对应区域跨越时间 = `2048 / 33.5` ≈ **61 秒**

所以预取提前量（55 秒）与区域跨越时间（61 秒）**量级相当**，没有大余量。若单区域 prepare 耗时接近或超过 55 秒，或玩家速度更高（速度上限 200 格/秒时前瞻 4096 方块 = 20 秒，而区域跨越仅 10 秒），预取必然落后。

**关键限制**：`distance` 上限 4096 意味着**前瞻最多跨 2 个区域**，而只返回 1 个。若玩家 61 秒才过一个区域，理论够；但 `RegionalPlanningWork` 只有 `max(1, min(4, CPU-2))` 个 worker 且是 `AbortPolicy`，8 个 512×512 域要排队。

> 证据等级：代码直读 + 算术推算。**未取证**：单区域真实 prepare 耗时。

### 5.3 Origin 区域特例

`RegionKey(0, 0)` 在三处被特殊处理（`:239`、`:280`、`:347`），**绕过 LRU 缓存**直接返回 root bridge：

```java
if (seededSource == null || region.equals(new SeededV4PlanSource.RegionKey(0, 0)))
    return java.util.Optional.of(this);
```

即出生点所在的 8192 个区块由主 publication 直接服务，超出后才走区域缓存。**代码未说明该非对称设计的理由**，但对"停在出生地附近"的场景可能是隐藏的成本差异来源。

> 证据等级：代码直读。**未取证**：该特例的性能影响。

---

## 6. 值得记录的其他发现

### 6.1 `materials()` 的纯浪费校验

```java
// HornPeakDensityFunction.java:300-303
public java.util.List<ScientificTerrainV3.MaterialLayer> materials(int x, int z) {
    if (generationRevision == ScientificGenerationBridge.GENERATION_REVISION) {
        nativeSnapshot(x, z).columnAt(x, z);      // ← 求值后丢弃
        return List.of(); // substrate/bare rock only; no legacy deposits or snow
    }
```

`columnAt()` 内部执行 `requireHeightfield()` → `requireLive()`（volatile）→ `contains()`（2 次 floorDiv）→ 数组读，然后**结果被丢弃**，返回常量空列表。FEATURES 阶段每列一次，纯冗余。虽然单项成本低于 §2，但属于"可以零成本删除"的浪费。

> 证据等级：代码直读。

### 6.2 `AlpineSurfaceFeature` 每列一次 `getChunk`

```java
// AlpineSurfaceFeature.java:191
var chunk = level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
```

位于 `validateNativeGeology()`，该方法**在 256 列循环内每列调用一次**（`:131`）。虽然同一区块的 `getChunk` 是 map 命中，但 256 次重复查找 + `floorDiv` 是可避免的。

同文件 `:121` 在进入循环前已取过一次 `level.getChunk(...)`，**但该结果没有被复用传递到 `validateNativeGeology`**。

好消息：`:132-141` 的 section 循环已改用 `BitSet` 裁剪工作集（`NativeMaterialSectionWork.needed`），且 `validateNativeGeology` 对零位存储（`bitsPerEntry() == 0`）用单点代表整个 section（`:203-207`），**这两处是有效的优化，应保留**。

> 证据等级：代码直读。

### 6.3 已确认**修复**的旧问题（不要重复优化）

以下问题在 v4-fixes **已解决**，攻击性审查时应主动排除：

| 旧问题（仓库根 `src/main`） | v4-fixes 现状 |
|---|---|
| 每方块 `synchronized(provider)` + SHA-256 全量合约摘要 | 已被 `ChunkColumnSnapshot` + `ApprovalHandle.requireCurrent()`（**一次 volatile 比较**）替代 |
| rev4 分支无列缓存 | `nativeSnapshot()` 有 ThreadLocal `ChunkColumnSnapshot` 缓存（`:325-333`） |
| NOISE 每 Y 路径有锁/哈希 | `ChunkColumnSnapshot.density()` 注释明确 "No lookup, parsing, column construction or monitor acquisition in this Y path" |
| 密度树每区块遍历寻找实例 | 已由 `ScientificAsyncNoisePreparation` 的显式传递替代 |

`ApprovedPlanProvider.ApprovalHandle.requireCurrent()`（`:40-42`）：

```java
public void requireCurrent() {
    if (owner.publication != expected) owner.requireExpected(expected);   // ← volatile 读，快路径无锁
}
```

> 证据等级：代码直读。

---

## 7. 既有文档的过时点（需对账）

`docs/feedback/` 下 Oct 10 的三份审计文档**写于 18:07–18:26**，而源码在 **21:38–22:00** 又被修改。

**已核实的具体不符**：

`ARCHITECTURE_PLANNING_AUDIT_2026-10-10.md:53` 称：

> `RegionalPlanningWork`: ... queue 32, **`CallerRunsPolicy`** ... 饱和物理工作可能在提交者上运行

实际代码（`RegionalPlanningWork.java:16`）：

```java
new ThreadPoolExecutor.AbortPolicy());
```

**全仓 `grep -rn CallerRunsPolicy src/main/java` → 零命中。** 三处执行器（`RegionalPlanningWork`、`RegionalPreparationExecutor`、`SnapshotPreparationExecutor`）全部是 `AbortPolicy`。**结论正好相反**——过载是直接拒绝而非调用者执行。该文档的"最小验证计划"第 2 条建立在这个错误前提上。

另：该文档反复引用的 `ScientificGenerationBridge.region(...)`（其称 `:296-308`）**已不存在**，现为 `readyRegion()`（`:236`，只观察）+ `regionAsync()`（`:278`）。因此其 P1 结论"non-NOISE miss path is a synchronous worldgen barrier"**在当前源码上已不成立**。

**尚未对账**：`CHUNK_THROUGHPUT_2026-10-07.md`、`PERFORMANCE_BRAINSTORM_2026-10-07.md`、`SPEED_NEXT_RESEARCH_2026-10-07.md`、`PROOF_COST_RESEARCH_2026-10-07.md`、`SPECULATIVE_GENERATION_RESEARCH_2026-10-07.md`、`THROUGHPUT_ARCHITECTURE_ASTRA_2026-10-07.md` 等 30 余份文件**本次未通读**。其中可能已包含 §2 的 `interpolated` 结论，**采信本文前应先对账**。

> 证据等级：代码直读 + 文件 mtime 比对。

---

## 8. 建议的验证顺序（不需要改代码的先做）

| 顺序 | 验证项 | 手段 | 判定 |
|---|---|---|---|
| 1 | §2 的 81.8 倍冗余是否为主因 | JFR `jdk.ExecutionSample`，看 `HornPeakDensityFunction.compute` 与 `ChunkColumnSnapshot.density` 占比 | 若占比 > 40%，§2 成立 |
| 2 | §3 快照池是否饱和 | 读日志行 `GEOLAB_PREPARATION_WORKERS` 的 `snapshot_max_queue_wait_ms`、`snapshot_peak_pending`、`snapshot_rejected` | `max_queue_wait` 持续增长即成立 |
| 3 | §5 区域缓存是否反复重建 | 读日志行 `GEOLAB_REGION_CACHE` 的 `loads` / `evictions` / `last_weight_bytes` | `loads` 远大于 `hits` 即成立 |
| 4 | §4.3 异常后果 | 冷启动跨区飞行，观察日志是否出现 `RegionalPlanPendingException` 堆栈及区块是否失败 | 出现即确认为正确性缺陷，优先级高于性能 |
| 5 | 分阶段耗时 | 读 `GEOLAB_CHUNK_STAGE` 的 `mean_ms`（注意 `includes_wait=true`） | 定位剩余瓶颈阶段 |

**已有计数器清单**（无需改代码即可读）：
- `GEOLAB_CHUNK_THROUGHPUT`：`fresh_full_per_second`、`fresh_send_ready_per_second`、`pending`
- `GEOLAB_PREPARATION_WORKERS`：池 active/queued/pending/rejected/queue_wait
- `GEOLAB_REGION_CACHE`：active/entries/retained_bytes/loads/hits/joins/evictions/rejected
- `GEOLAB_CHUNK_STAGE`：各阶段 count / mean_ms

---

## 9. 明确未完成的部分

1. **未采集任何实测数据**（JFR / 基准 / 游戏内计时）。
2. **未通读 `docs/feedback/` 既有 30 余份文档**（见 §7）。
3. **未验证 §2 中"单点 15–25 ns"的估算**，因此 §2.4 的硬上限论证是条件性的。
4. **未确定 `RegionalPlanPendingException` 在 MC 侧的后果**（是否有 catch / 重试 / 崩溃）。
5. **未核对主 publication（`RegionKey(0,0)` 特例）与区域子 publication 的实际准备成本差异**。
6. **未核对客户端侧**（区块 apply / mesh / 光照 / 网络）是否也是瓶颈——33 区块/s 的观测可能是服务端或客户端的较小者。

---

## 附：本文档与既有文档的关系

- 本文档**取代**同目录 `PERF_AUDIT_2026-10-10_baseline.md`（后者基于错误的树、且早于 21:38–22:00 的源码改动）。
- 本文档**不取代** `docs/feedback/` 下 Oct 7 批次的研究文档。
- 本文档的核心增量：**§2 的 `interpolated` 缺失量化**（81.8 倍）+ **§3 的快照池 2-worker 约束** + **§4.3 的异常零 catch**。
