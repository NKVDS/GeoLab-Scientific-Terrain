# GeoLab performance evidence and next-target decision - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## 0. Decision / scope

**第一优化目标：cold physical-domain planning CPU，尤其精确环境场的重复求值及 catchment/material validation 的执行成本。** 本轮零产出窗口中，physical-domain workers 持续计算，regional-preparation workers 等待这些结果，snapshot pool 空闲。将此解释为“不是 CPU，只是调度”与新证据不符。有界预取和 region 生命周期仍需改进，但不能替代降低 cold planning 成本。

本轮只添加隔离 QA 埋点、QA Gradle 开关及离线分析工具；未改生产生成算法、未默认开启实验缓存、未发布/安装新包。所有 trial 使用同一生产 JAR；整数场缓存是先前代码中已有的 opt-in，本轮通过 QA 参数做单因素对照。

| Identity | Value |
|---|---|
| Active tree | `build/v4-fixes`; root `src/main` 不参与本轮 |
| Product | `GeoLab 0.3.8-playtest.9` |
| Product SHA-256 | `ab4229955847fcf07cbbaae7c03453815edf8c15bc72a888d4c81c95bed9a480` |
| Engine | Minecraft 26.2 / NeoForge 26.2.0.76 / Java 25 |
| Probe JVM | `-Xmx6G`; JFR `settings=profile,dumponexit=true`，所有六轮启用相同记录配置 |
| World | seed 73; terrain-remediation recipe; dedicated rocks; singleton pack |
| Workload | fresh 128 target chunks, 16 x 8; actual MC dependency stages through send-ready |
| Cold origin | chunk `(56,24)`; 跨 region 边界，非全路径/全世界 |
| Warm origin | chunk `(8,8)`; root region 已在 startup 准备，目标方块仍首次生成 |
| Exclusions | 无玩家、无客户端、无鞘翅飞行、无完整 32-radius coverage 验收 |

`view_distance=32` 不改变固定 128-target 探针的覆盖口径。straight-flight 的 `65 * 33.5 / 16 = 136.09/s` 是轴向稳态 frontier 近似；初始 65 x 65 为 4225 chunks，斜飞、转向、依赖区块额外消耗。不能用本轮短批吞吐与该近似直接宣称验收倍率；用户目标仍是完整生成 200-250/s。

## 1. Trial results [fresh measurement]

每行 128 fresh / 128 send-ready；`failure=null`；停服后 128 target MCA payload 的坐标、FULL/light-correct、section envelope 校验通过。`s` 从 target request 开始至最后 target send-ready；不含 root planning/startup、不含其后的 hash 遍历与停服保存。

| Run suffix (`perf-...-20261011-...`) | Native | Integer memo | Target elapsed s | Target ready/s | Execution samples | Planning samples % | GC pause / interval % |
|---|---:|---:|---:|---:|---:|---:|---:|
| cold-a | on | off | 54.0700 | 2.3673 | 16093 | 96.626 | 3.792 |
| cold-b | on | off | 52.8151 | 2.4235 | 15291 | 96.410 | 3.462 |
| warm-native-a | on | off | 2.9648 | 43.1727 | 346 | 4.335 | 6.474 |
| warm-vanilla-a | off | off | 26.7164 | 4.7911 | 3457 | 0.116 | 1.366 |
| cold-memo-a | on | on | 40.4609 | 3.1635 | 12208 | 96.134 | 3.428 |
| cold-memo-b | on | on | 39.3192 | 3.2554 | 12053 | 96.474 | 3.700 |

Cold baseline mean 53.44255s -> memo mean 39.89004s：**elapsed -25.359%，pooled throughput +33.975%（2.3951 -> 3.2088/s）**。两组各 n=2，固定顺序、非随机化，系统其他负载未受控；这是可重复收益证据，不是统计置信区间或最终吞吐预测。

Startup 另列，避免将第一世界生成藏到“暖区速度”之外：

| Run | Mod-load -> target start s | Server `Done` interval s |
|---|---:|---:|
| cold-a | 42.6887 | 22.300 |
| cold-b | 43.3653 | 22.311 |
| warm-native-a | 42.5922 | 22.105 |
| warm-vanilla-a | 72.2901 | 40.281 |
| cold-memo-a | 39.7848 | 20.514 |
| cold-memo-b | 37.4476 | 19.089 |

这两列起点不同，不可相加，也不等于玩家创建世界至可操作的总时延。root construction 发生于 target interval 之前；初次生成的优化必须同时覆盖 root planning 和 spawn dependencies。

## 2. Cold stall attribution [JFR + live thread snapshots + counters]

Cold-b 的 15291 execution samples：regional planning 14742；其中 `GeoLab physical domain` 13720，`GeoLab regional preparation` 1007。Cold-a/memo-a/memo-b 均重复约 96% planning 的形态。分类按 ordered full stack，保留原始 stacks/inclusive 方法表；这是 active CPU sample fraction，**不是 wall-time fraction**。

停滞窗口现场栈：physical-domain workers 为 RUNNABLE，执行 terrain/geology/catchment survey；regional-preparation workers 在 `RegionalPlanningWork.await -> RegionalLakePlanSource.diagnose` 中 TIMED_WAITING。Cold-a 零输出窗口的日志同时显示 regional_active=2，snapshot_active/queued/pending=0，submitted=completed=205 且不再变化，累计 snapshot_work=1312.8766ms。**该窗口没有可供 snapshot pool 消费的工作，增 snapshot workers 不解决主因。**

Region key 埋点（begin/end 各一次）使区域缓存假说可证伪：

| Key | cold-b region elapsed s | memo-a s | memo-b s |
|---|---:|---:|---:|
| `(-1,0)` startup | 21.1942 | 19.3126 | 17.9610 |
| `(0,1)` | 20.6855 | 17.4595 | 28.8176 |
| `(1,0)` | 36.1070 | 29.0706 | 18.2435 |
| `(1,1)` | 29.9480 | 20.9465 | 20.0577 |

并行 region duration 不可累加为 trial elapsed。局部时序变化明显，应看 batch repeat 和关键路径；这几轮均未出现同 key 重建。LRU eviction 存在，**不证明 thrash**，长飞/折返/多玩家仍待测。

### 2.1 Memo coverage and residual cost

既有 `PlanningIntegerFieldMemo` 缓存 11 个 raw-double 字段，64 x 64 tiles、512 x 512 domain scope，24 MiB/domain 与 96 MiB/global byte-accounting budget。环境身份/整数坐标/域范围不匹配、预算不足等情况走原始计算，scope close 释放预算；不复用 revoked approval，也不改变 candidate 顺序/科学判据。

基础测试 `PLANNING_INTEGER_FIELD_MEMO_OK checks=579039`、独立 compact/oracle 测试 `PLANNING_INTEGER_FIELD_MEMO_COMPACT_OK checks=87330` 通过。并发预算测试 peakScopes=2、peakWeight=12288、retained=0。生产 trial stdout 代表样本的 global peak weight=62789120 bytes、peak_parallel_scopes=4（约 59.88 MiB 的**计费权重**，不是 retained heap），见 `evidence/PERF-20261011/memo-stdout-observations.md`。

Memo-b residual inclusive samples（会重叠，禁止加总）：

| Method | Inclusive samples / 12053 |
|---|---:|
| `NaturalTerrainField.at` | 7249 |
| `NaturalTerrainField.sampleControls` | 6763 |
| `GeologicalEnvironment.parentAt` | 6274 |
| `GeologicalEnvironment.climateAt` | 4784 |
| `StrictMath.hypot` | 4650 |
| `RegionalLakePlanSource.lake` | 4540 |
| `SeededV4WetAssembler.selectClosedCatchment` | 4015 |
| `MaterialRunoff.discharge` | 3382 |
| `SeasonalSurfaceCover.derive` | 3211 |
| `MaterialRunoff.permeability` | 2542 |
| `MetreRegionalEnvironment.sampleAtHeight` | 2504 |

实际链包含 `selectClosedCatchment -> discharge -> permeability -> sampleAtHeight -> climateAt -> parentAt -> NaturalTerrainField.at`，以及 `GeologicalField.weather -> parentAt`。**整数 sample memo 不覆盖全部任意高度的 climate/weather 求值。** 下一轮应在生产算式不变的前提下拆分并复用精确 coordinate/seed/profile 对应的 parent/control/climate 字段，测调用次数、重复率和真实 CPU 成本；不能把整个区域的气候/地质强行归一化。

## 3. Native-on/off, warm path and allocation

Warm-native 分类：storage 127/346（36.705%），scheduling 67，native NOISE 50，LIGHT 20，FEATURES 19。`SerializableChunkData.write` inclusive=80、`CompoundTag.store`=68；`PalettedContainer.reencodeContents` 仅 2 samples，先前 singleton fastpath 已改变历史瓶颈，不能据旧报告重复修改。

对历史 `uniform-v3-native-20261007-a` 用新 full-stack classifier 重分：storage=240/512（46.875%），scheduling=109，LIGHT=40，native NOISE=39；原“74% other”大量是 serialization/task plumbing。**历史仅 512，当前仅 346，当前暖区 >=5000 samples 的 T2 门槛未达成。** storage 是明确候选，尚不足以决定它一定是下一最大瓶颈，更不足以量化 200/s 可达性。

Warm-native allocation sample weight 包含 `NativeNoiseSectionPlan.Run` 约 221.4 MB、biome `PalettedContainer.Data` 约 209.5 MB 等。这是统计估计，不是精确分配总量/存活对象/retained heap。后续优先考虑直接 runs emission、immutable 单值 palette 复用等精确策略，但须先扩大 warm workload 与验证 active/retained lifetime。

Warm-off：FEATURES=1998，vanilla NOISE=1145，storage=131/3457；**1874 stacks truncated（54.2%）**，路径占比有明显归因限制。`Ap2.fillArray` 下 `double[]` allocation statistical weight 约 5.292 GB；GC pause 0.36492s / 26.71644s = 1.366%。大量分配已被证实，但“因此 GC 是主要墙钟瓶颈”未被证实。native-on cold GC 约 3.5-3.8%，不能用禁用 GC/盲目加堆代替规划优化。

JFR duration 统计按 event start 落在 `[started_at, finished_at)` 选取，不裁剪跨界 duration；GC 比例是该口径的 pause/interval 估计。ThreadPark duration 可跨界、可多线程重叠，禁止累加成 interval occupancy；AQS execution sample 也不等于 JavaMonitorEnter contention。

## 4. Output invariance and contract coverage

5 对 comparison，每对 128 symmetric target keys；semantic block/height hashes、canonical snapshot block/height hashes、sampled SKY/BLOCK light hashes均 **0 differences**：cold-a/b，warm native/off，cold-b/memo-a，cold-b/memo-b，memo-a/b。

Canonical block-state traversal 覆盖全部 section/voxel（含岩石 axis 与水状态）；4 类 heightmap 逐列纳入 hash。光照是稳定 3 x 3 columns、Y step=8 的样本，非所有 light nibble 的完全证明。结果字段虽名为 `save_reopen_chunk_snapshots`，本轮内容 hash 来自停服前的 canonical runtime snapshots；停服后另作 MCA structural/payload 检验，**本轮没有重新启动这些存档做 reopen 全量内容差分**。聚合字段采用 `canonical_snapshot_block_height_differences` 避免混淆。

额外已通过的检查：

- `verifyRegionalCompletionStarvation`（4 scenarios）；`verifySnapshotPreparationExecutor`（38 checks / 6 scenarios）；`verifyClientLightQueueDrain`（1155 checks，合成队列）；`verifyChunkColumnSnapshot`（2690 assertions）。
- `verifyMinecraftSectionStorage`：real MC runtime option 117、saved router 8、dedicated palette 4316、uniform storage 1133838、singleton pack 86499、heightmap 2215936、async NOISE 2097664，以及 FEATURES transfer、cross-region exact query、geology 48、surface no-op 13、section storage 8201 等。

这建立了有用的精确差分和 failure/cancellation 合约基线，**不等于所有 seed/module/完整科学 receipts 均获证明**。后续 production 优化必须增加多 seed、负坐标/边界/任意高度、raw-bit 字段差分、receipt/evidence、epoch revoke/cancel/halo tests；保留 fail-closed。

## 5. Handoff corrections affecting priority

| Handoff assertion | Current evidence / disposition |
|---|---|
| `long-flight-cold` 是真实飞行 1.05/s，故存在 130x 玩家差距 | 名称误导：固定 128-target server probe，无 player/client；旧 JFR=0 bytes、无完整 result，不能作 flight acceptance。新 cold probes 已取到零产出线程栈，但不恢复旧窗口的未知状态。 |
| 最大杠杆只在调度、不在 CPU | 本轮约 96% active samples 在区域规划；physical workers RUNNABLE，regional futures await，snapshot idle。cold CPU first。 |
| 光照 128 actions/frame -> 7.7 chunks/s | MC chunk-with-light packet 入队的是 1 Runnable，内部处理多个 sections；不能假设 1000 actions/chunk。standalone light update/removal 也会入队。7.7/s 推算撤销。 |
| 2ms budget 严格限制光照所有工作 | cooperative action-boundary budget，不能中断单 Runnable；其后的 light-engine/mesh 工作不在此 budget 内。仍需 live client 分项计时。 |
| `getBaseHeight -> FindTopSurface` | 两条不同路径；前者经 `iterateNoiseColumn`。本轮 getBaseHeight/getBaseColumn/FindTopSurface 累计 calls 全为 0；当前 preset `possible_structure_sets=0`。不先做未被调用的闭式优化。 |
| 缺 interpolated 导致 native-on 81.8x 冗余 | 只适用于 vanilla/fallback；native-on 的 doFill 已绕过。顶层 X/Z interpolation 改 metre geometry，禁止用作本次无损加速。 |
| `rejected>0` 且 queue 触顶是 saturation 必要条件 | 过强：持续 queue/wait/service/completion 关系足以判定，未拒绝不表示未饱和；本轮 cold 窗口 snapshot 空闲已排除该池。 |
| loads >> hits 即 same-key 重建 | 错；必须 keyed lifecycle。cold-b/memo-a/memo-b 每 key 一次，短批无重复重建证据。 |
| 456-480 MiB 就是真实 retained heap | byte estimate/计费权重；768 MiB LRU 只能容纳一个此重量 child，但 root `(0,0)` 绕过该 LRU，inflight/pinned owners 也须另算。heap histogram 无法证明 owner retained size；需要 heap dump/dominator。 |
| AQS.signalNext 是 monitor contention 证据 | 错；需 JavaMonitorEnter/等待归属/实际锁链，不以 execution symbol 单独判断。 |
| finish 后 6-10s stall watchdog 表明生产停顿 | 栈在 QA `contentHash`/snapshot 遍历，位于 timed interval 之外；不能混入生产吞吐。 |

历史客户端日志独立聚合：27 drain windows，15562 completed，3530 budget stops，capStops=0、failures=0；27 queue observations，max=179、16 个 zero。5s window 中出现 completed=521/462/682/1000 等，不支持“长期 >=1000 队列”和固定每区块动作倍率。后段 queue 可为 0 而 frame P95 仍达 89.8ms；仅据此不能证明 light queue 是帧率根因。

## 6. T1-T12 execution ledger

| Test | Status | Evidence / remaining gate |
|---|---|---|
| T1 native on/off full-stack attribution | Server DONE; client PARTIAL | 同 SHA/profile 的 cold/warm 六轮 JFR；当前无 client apply/light/mesh。 |
| T2 historical other / >=5000 warm samples | PARTIAL | 历史 full-stack 重分完成；current warm only 346，不能宣布完成大样本暖区归因。 |
| T3 client light drain | PARTIAL | patched MC source、历史 telemetry、1155 contract checks；缺 live per-chunk count/分项计时/飞行时间序列。 |
| T4 snapshot saturation | Cold DONE | zero-output snapshot idle；warm 未做 worker 单因素 saturation 实验。 |
| T5 region keyed lifecycle | Short-probe DONE; long-run PARTIAL | keys begin/end each once；NOISE/FEATURES owner 与长飞/折返 retained lifecycle 尚需关联。 |
| T6 zero-output stacks | New reproduction DONE | 每 15s bounded live thread/JFR；旧零字节 JFR 不可还原。 |
| T7 exact differential | Baseline DONE; broad acceptance PARTIAL | 128-chunk comparisons + contracts；多 seed/完整 receipts/all-light/reopen 尚未覆盖。 |
| T8 top-surface cost | Current preset DONE | all calls=0；无必要测迭代成本，未来支持 structures 再启用。 |
| T9 allocation/GC | DONE with limits | scoped samples/pause；off truncated stacks、weights 不能当 exact allocation/retained。 |
| T10 synchronous structure height queries | Current preset DONE | counters=0、possible_structure_sets=0；不外推其他 preset。 |
| T11 estimated weight vs owner retained heap | DEFERRED | 此阶段无 memory/OOM 主因证据；histogram 不满足 retained ownership 证明，未抓 heap dump。 |
| T12 continuous flight joint acceptance | NOT RUN | 无 33.5m/s、32-radius 实际客户端验收，不能承诺 200-250/s 或流畅性。 |

T2/T3/T11/T12 的剩余证据仍重要，但不会推翻本轮 cold planning CPU 的直接证据；不需要等待全套 GUI 飞行测试才开始对该已证实热点做精确优化。

## 7. Next optimization order and gates

1. **Cold physical-domain exact field reuse。** 对 parent/control/climate/weather/sampleAtHeight 建调用计数与 scope-local 精确复用；优先消除重复 terrain/control/hypot 求值，保留浮点运算顺序/raw bits、环境身份、seed/profile/domain lifetime、candidate 顺序与完整 catchment/conservation 证据。每个改动先通过字段/receipt 差分，再用相同 cold 边界 workload repeat；integer memo 不自动变生产默认。
2. **Bounded demand/prefetch/lifecycle。** 在第一项测得的 region latency 上设计 demand-first 有界请求/取消、提前量与 owner pinning；不能以更大并行度掩盖持续 CPU 饱和，也不能在 worldgen 同步 join 全区域或静默 AIR fallback。按 key 验证跨边界/折返不会失 owner 或反复构建。
3. **Warm service path。** 扩大 fresh workload，保持 warm planning 排除条件，取得 >=5000 usable samples；再对 serialization/native run emission/biome allocations/LIGHT 分别做单因素优化。不得把旧 singleton 问题或 absent height-query 作为新 P0。
4. **Live client + continuous flight。** 独立记录 packet apply/light-engine/mesh、fresh FULL/send-ready/ticking、tick P95/P99、frame P95/P99、GC、pending/failures；32-radius、33.5m/s、跨 region/斜飞/折返。用户的可玩验收仍以这一层为准。

无损提速路线已获得正向实测，**但没有证据支持现在承诺 200-250/s**。完整科学检测不得跳过，禁止降低视距/内容/精度或预生成固定路线冒充达标。

## 8. Reproduction and artifact map

所有命令在 active tree 执行；runtime QA 必须 `--no-configuration-cache`。Gradle 输出已分别报告 BUILD SUCCESSFUL，六轮服务端均停服保存完成。

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyRegionalCompletionStarvation verifySnapshotPreparationExecutor verifyClientLightQueueDrain verifyChunkColumnSnapshot verifyMinecraftSectionStorage

# 每次使用新的 trial name；QA 拒绝覆盖已有世界。
.\gradlew.bat --no-daemon --no-configuration-cache runChunkThroughputProbe -PthroughputRun=perf-cold-20261011-a -PthroughputNative=true -PthroughputWorldNative=true -PthroughputDedicatedRocks=true -PthroughputRemediation=true -PthroughputOriginX=56 -PthroughputOriginZ=24 -PthroughputEvidence=true -PthroughputDeadlineSeconds=180

# Cold repeat: run suffix b。Warm: origin 8,8。
# Warm vanilla: both Native and WorldNative=false。
# Memo: add -PthroughputIntegerMemo=true, independent cold-memo run name。
.\gradlew.bat --no-daemon --no-configuration-cache verifyPlanningIntegerFieldMemo verifyPlanningIntegerFieldMemoCompact
.\tools\summarize-perf-evidence.ps1 -AnalyzeJfr
```

| Artifact | Contents |
|---|---|
| `docs/feedback/evidence/PERF-20261011/summary.json` | 六轮指标、keyed regions、5 对差分、历史客户端聚合 |
| `docs/feedback/evidence/PERF-20261011/current/<trial>/` | scoped categories/threads/inclusive_methods/stacks/5s bins/alloc weights/durations；scope 含区间、samples/truncation |
| `docs/feedback/evidence/PERF-20261011/full-stack-v2/` | 修正分类器后的历史 JFR 归因；之前的分析产物保留供核对 |
| `run-chunk-throughput-probe/trials/<trial>/throughput-result.json` | 原始 result；生产 SHA、区块 snapshots/hashes、全部 dependency stages |
| `run-chunk-throughput-probe/trials/<trial>/throughput.jfr` | 完整原始 JFR |
| `run-chunk-throughput-probe/trials/<cold-trial>/perf-evidence/` | 每 15s bounded live JFR/thread JSON，最多 12 次 |
| `run-chunk-throughput-probe/trials/<trial>/logs/latest.log` | region begin/end、5s counters、startup、停服保存 |
| `run-materials-section-verification/logs/latest.log` | real MC engine invariance checks |
| `tools/PerfEvidenceJfr.java` / `tools/summarize-perf-evidence.ps1` | 可重跑的离线取证/聚合工具 |

CPU hardware metadata 查询被系统拒绝，未继续请求额外权限；报告不填写未经确认的硬件规格。当前工作树大量既有修改保留，未回滚、未做 commit。
