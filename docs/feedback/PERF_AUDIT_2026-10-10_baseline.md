# GeoLab 生成吞吐审计（2026-10-10 baseline）

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

状态：只读审计，未修改任何源文件。审计对象为 **本 worktree `build/v4-fixes`**。
审计方法：源码直读 + Minecraft 26.2 反编译源码交叉核对。**本文件不含任何 JFR/采样器实测数据**，全部结论为结构推算，证据等级逐条标注。

---

## 0. 本文档对既有文档的关系

`docs/feedback/` 下已存在多份相关文档（`CHUNK_THROUGHPUT_2026-10-07.md`、`PERFORMANCE_BRAINSTORM_2026-10-07.md`、`CHUNK_GENERATION_ARCHITECTURE_AUDIT_2026-10-10.md`、`PROOF_COST_RESEARCH_2026-10-07.md`、`COLD_PLANNING_NEXT_2026-10-07.md` 等）。
**本文档写作时未逐篇通读上述文档**，因此可能与其中结论重叠或冲突。在采信本文档结论前，应先与 `CHUNK_THROUGHPUT_2026-10-07.md` 和 `CHUNK_GENERATION_ARCHITECTURE_AUDIT_2026-10-10.md` 对账，避免重复劳动。
本文件的价值在于：它是**唯一一份同时记录了 `src/main` 与 `v4-fixes` 两棵树差异**，并把每方块采样次数换算成绝对数值的文档。

---

## 1. 首要更正：两棵树

审计开始时误将主 checkout 的 `src/main/` 当作审计对象。实际情况：

| | 主 checkout `src/main` | 本 worktree `build/v4-fixes/src/main` |
|---|---|---|
| Java 文件数 | 370 | 412 |
| 是否活跃 | 否（0.3.6-playtest.1 快照） | **是**（`OPEN_GATES_2026-10-05.md` 声明 `active_worktree: build/v4-fixes`） |
| `RegionalPlanningWork` | 不存在 | 存在 |
| `RegionalAlpinePlanSource` | 不存在 | 存在 |
| `RegionalLakePlanSource` | 不存在 | 存在 |
| `ScientificSpatialPublicationFactory` | 不存在 | 存在 |
| `ByteBudgetSingleFlightCache` | 不存在 | 存在 |
| `ChunkColumnSnapshot` / `chunkSnapshot` | 不存在 | 存在 |

**结论：所有性能工作必须以 `build/v4-fixes` 为对象。** 主 checkout 的 `src/main` 是旧架构（无异步、无区域缓存、有全局锁），其性能特征与 v4 无关，不应据其做出任何判断。

> 证据等级：代码直读（目录列举 + grep）。

---

## 2. v4-fixes 实际并发架构

### 2.1 执行器（全部为有界池）

| 执行器 | 核心/最大 | 队列 | 拒绝策略 | 用途 |
|---|---|---|---|---|
| `RegionalPlanningWork.EXECUTOR` | `min(4, cpu-2)` | `ArrayBlockingQueue(32)` | **`AbortPolicy`** | 物理域规划 |
| `RegionalPreparationExecutor.WORKERS` | 2 / 2 | `ArrayBlockingQueue(32)` | **`AbortPolicy`** | 区域 prepare |
| `SnapshotPreparationExecutor.workers` | 构造参数 | 构造参数 | **`AbortPolicy`** | 区块快照 |

`RegionalPlanningWork.java:13-17`：

```java
private static final int WORKERS=Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors()-2));
private static final ThreadPoolExecutor EXECUTOR=new ThreadPoolExecutor(WORKERS,WORKERS,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),task->{var t=new Thread("GeoLab physical domain");t.setDaemon(true);return t;},
        new ThreadPoolExecutor.AbortPolicy());
static {EXECUTOR.allowCoreThreadTimeOut(true);}
```

**无 `CallerRunsPolicy`。** 饱和时抛 `RejectedExecutionException`，由 `submit()` 转成 `failedFuture`（`:23-26`）。设计意图明确写在注释里："Saturation is an observable admission failure, never caller-thread work."

**这意味着：过载不会被静默降级成主线程工作，而是直接失败。** 若飞行时看到 `RegionalPlanPendingException` 或近似异常，那是队列满的表现，不是缺线程。

### 2.2 区域缓存与 single-flight

`ByteBudgetSingleFlightCache<K,V>`（`performance/`）是字节预算 LRU + single-flight 合并 + generation 失效。要点（`:56-107`）：

- `get()` 在 `synchronized(this)` 内查 `ready` → 命中直接返回
- 未命中时若已有 flight 则 `joins++` 并等待该 flight（**合并并发请求，不重复计算**）
- 未命中且无 flight 则成为 leader，`activePreparations++`
- `activePreparations >= maximumFlights` 时 **`rejected++` 并抛 "Concurrent preparation budget exhausted"**（`:93-96`）
- loader 在**调用者线程**上执行（注释 `:12`："loaders run on callers, outside the cache monitor"）

**关键限制：`maximumFlights` 限制了同时进行的准备数。** 若该值远小于 worldgen 实际并发需求，就会出现大量 `rejected`，表现为吞吐上不去但 CPU 没跑满。

> 未取证：`SNAPSHOTS` 实例的 `maximumFlights` 与 `byteBudget` 实际取值。需查其构造处。

### 2.3 区域准备链

`ScientificGenerationBridge.regionForSearch()` / `regionAsync()` → `regions.get/getAsync()` → `prepareRegion(key)`（`:348-361`）：

```java
private ScientificGenerationBridge prepareRegion(SeededV4PlanSource.RegionKey key) {
      try {
        long seed = world.selectionRecipe().seed();
        var plan = seededSource.prepare(seed, key);
        var local = ScientificPlanningLifecycle.planning(...);
        var child = ScientificPublicationBootstrap.preparePublication(seed, identity, local,
                plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges());
        requireCurrentApproval();
        return child;
    } ...
```

每个区域键触发一次完整的 `seededSource.prepare()` → 编译 → 审批 → 发布。这是**区域粒度的重活**，不是区块粒度。

区域支撑范围（`SeededV4PlanSource.java:17`）：

```java
public static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-1024, -512, 2048, 1024);
```

即 **2048 × 1024 = 2 097 152 列**。**一个区域的列数是单个区块（256 列）的 8192 倍。** 区域规划只要触发一次，其成本就远超单区块生成。若飞行路径每进入一个新区域都同步等这个，33 chunks/s 是完全可预期的。

> 证据等级：代码直读（常量 + 调用链）。**未取证**：`supports(region)` 是否真用满 2048×1024，还是按 region 切分。

### 2.4 预取

`ScientificRegionalPrefetch.onTick()`（`:20-46`）每 20 tick 检查一次，由玩家速度外推轨迹：

```java
if (Math.floorMod(server.getTickCount(), 20) != 0) return;
...
var targets = RegionalPrefetchTrajectory.targets(player.getX(), player.getZ(), vx, vz,
        Math.min(64, server.getPlayerList().getViewDistance()) * 16);
...
var key = targets.getFirst();
...
// At most one speculative flight per world
if (prior != null && (!prior.future().isDone() || prior.key().equals(key))) continue;
HINTS.put(bridge, new Hint(key, bridge.prefetchRegion(key)));
```

**这里有两个明确的设计上界，直接限制了飞行时的吞吐：**

1. **每秒最多 1 次预取检查**（`tick % 20 != 0` 直接 return）。
2. **全局最多 1 个 speculative flight**（注释 `:41-42` 明写 "At most one speculative flight per world"）。且 `prior.key().equals(key)` 时**直接跳过**——即当前 hint 与前一个相同就什么都不做。

玩家以鞘翅 + 烟花约 33.5 格/秒飞行时，每秒跨越约 2.1 个区块。而预取**每秒只产生 1 个 hint，且同时只允许 1 个在飞**。若单个区域 prepare 耗时超过 1 秒，预取队列就会持续落后于玩家，所有区块都退化为"到跟前才发现区域没准备好"的同步等待。

> 证据等级：代码直读。**推算**：区域 prepare 耗时未测量，需实测确认是否 > 1s。

### 2.5 NOISE 快照 halo

`prepareNoiseSnapshots()`（`:295-304`）对 `(cx+{0,1}, cz+{0,1})` 四个区块取快照，因为 "26.2 interpolation/flat-cache samples include the positive X/Z corner"。

`withNoiseSnapshots()`（`:306-315`）要求恰好 4 个快照，并在线程局部 `noiseSnapshots` 中钉住。**`chunkSnapshot()` 在 `:200-218` 若处于 pinned 状态，只在这 4 个快照里线性查找**；查不到直接抛 `"Scientific NOISE queried outside its prepared snapshot halo"`（`:211`）。

**这是硬约束：NOISE 阶段只能访问当前区块及 +X/+Z 邻域。** 任何越过 halo 的采样都会抛异常，而不是静默降级。

---

## 3. 每区块密度采样次数（绝对量）

这是把"慢"换算成可比较数字的关键。配置来自 `data/geolab/worldgen/noise_settings/scientific_tall_bare_rock.json`：

```
height=8192, min_y=-2048, size_horizontal=1, size_vertical=2
```

按 Minecraft 26.2 `NoiseSettings`（`getCellWidth() = sizeHorizontal*4`）与 `NoiseChunk`：

| 量 | 值 |
|---|---|
| `cellWidth` | 4 |
| `cellHeight` | 8 |
| `cellCountY` = 8192/8 | 1024 |
| `cellCountXZ` = 16/4 | 4 |
| final_density 网格点 `(4+1)²×(1024+1)` | **25 625** |
| `preliminary_surface_level` 额外调用（最坏） | **17 200** |
| **合计** | **≈ 42 800 次/区块** |

`preliminary_surface_level` 的成本来自 `DensityFunctions.FindTopSurface.compute`，它从 `upperBound` 向下按 `cellHeight` 线性下探：

```java
int topY = Mth.floor(this.upperBound.compute(context) / this.cellHeight) * this.cellHeight;
for (int blockY = topY; blockY >= this.lowerBound; blockY -= this.cellHeight) {
    if (this.density.compute(new DensityFunction.SinglePointContext(context.blockX(), blockY, context.blockZ())) > 0.0)
        return blockY;
}
```

本配置 `lower_bound=-1500`、`upper_bound=4000`、`cell_height=8` → 每列最多 688 次 `density.compute()`，×25 列 = **17 200 次/区块**。且这 25 列中每一列都要走完整个下探循环。

**换算**：33 chunks/s × 42 800 ≈ **140 万次/秒** 的 `final_density.compute()` 调用。

> 证据等级：由配置与 MC 源码推算。**未取证**：实际是否所有网格点都触发（部分分支可能提前返回）。

---

## 4. 记录：主 checkout `src/main` 的问题（仅作历史，与 v4 无关）

第一轮误审计发现，旧树 `src/main` 存在以下特征。**这些在 v4 中均已被 `ChunkColumnSnapshot` / `ByteBudgetSingleFlightCache` / 有界执行器替代，不应作为当前优化目标**，但作为"已修复的问题清单"记录在此：

1. `NativeMetreColumnSource.column()` 每方块调用一次，且在 `synchronized(provider)` 内做 `provider.consume()` → `contractFingerprint()`（SHA-256 全量合约摘要）。
2. 全仓 10 处 `synchronized (provider)`，worldgen 多线程被串行化到一把锁。
3. `HornPeakDensityFunction.compute()` 的 rev-4 分支（`src/main` 版本）在 `:291-294` 直接 return，**跳过了 rev 2/3 的 `ColumnCache`**。
4. `AlpineSurfaceFeature.place()` 在 `:20-27` 每区块遍历整棵 density 树找实例。

v4-fixes 中的 `HornPeakDensityFunction` 已包含 rev-4 快照路径，`ApprovedPlanProvider` 的使用方式也已改变，但**未逐行核对 v4 是否彻底消除了第 1、2 条**。

> 证据等级：主 checkout 代码直读。**未取证**：v4 是否已完全消除同类问题。

---

## 5. 待测量清单（下一步）

以下均**未取证**，是继续分析前应当优先取得的数据：

| 编号 | 待测项 | 方法 | 为什么关键 |
|---|---|---|---|
| M1 | `final_density.compute()` 每秒调用次数与总耗时占比 | JFR `jdk.ExecutionSample` + 计数器 | 确认 §3 的 4.3 万/区块是否真是主成本 |
| M2 | `ByteBudgetSingleFlightCache` 的 `rejected` / `joins` / `activePreparations` 峰值 | 读 `snapshotMetrics()` 与 `regions.metrics()` | 若 `rejected` 高，说明 `maximumFlights` 是瓶颈而非 CPU |
| M3 | 单次区域 prepare 的耗时分布（P50/P99） | 在 `prepareRegion()` 计时 | 若 P99 > 1s，则 §2.4 的"每秒 1 hint"必然落后 |
| M4 | 飞行 30 秒内实际发生的区域 prepare 次数 | 日志计数 | 验证是否存在区域边界反复失效 |
| M5 | `SNAPSHOTS` 的 `maximumFlights` / `byteBudget` 实际值 | 读构造处常量 | 决定 §2.2 的并发上限 |
| M6 | 玩家 33.5 格/s 飞行时视野内区块 ready 延迟分布 | 客户端计时 | 这是最终验收指标，不是服务端吞吐 |

**建议先做 M2 和 M5**——两者都是读常量/读 metrics，成本极低，且能立刻区分"CPU 不够"还是"并发配额不够"。这两个方向的优化手段完全不同。

---

## 6. 明确不在本文档范围内的

- 未做任何代码修改。
- 未运行游戏、未采集 JFR、未做基准测试。
- 未通读 `docs/feedback/` 既有文档（见 §0）。
- 未核对 v4-fixes 中 `HornPeakDensityFunction` 与 `ApprovedPlanProvider` 的逐行实现（见 §4）。
