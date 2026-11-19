# Cold planning: exact field reuse and runtime evidence (2026-10-11)

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## 0. Disposition

冷区存在可消除的重复计算，已完成生产实现、精确回归与真实 Minecraft 冷区复测。最终同 JAR 对照：memo OFF 51.2138s；无 memo JVM 参数的默认 ON 两轮 23.2095s / 29.6127s，mean 26.4111s，elapsed -48.430%，pooled target throughput 2.4993 -> 4.8465/s (+93.910%)。这是固定 128-target server diagnostic，不是完整 32-radius 玩家飞行验收。200–250 完整可见区块/s 未达成。

结论不是“只需调线程”：cold physical-domain CPU 与 whole-region publication barrier 共同造成长等待。缓存降低 CPU，不解除整区批准前的发布屏障；新的默认 ON 复测仍有连续零 send-ready 窗口。

产品候选 `0.3.8-playtest.9` 已构建，未安装至用户 mods、未发布、未改用户存档/启动参数。前一轮 [PERF_EVIDENCE_2026-10-11.md](PERF_EVIDENCE_2026-10-11.md) 是优化前取证，里面的“未默认开启”是该轮历史状态；本文记录后续变更。

## 1. Root cause and change boundary

请求一个 cold chunk，当前 source 可能先准备 2048 x 1024 regional support：2,097,152 columns、8 个 512 x 512 physical domains，再执行区域编译/校验/批准。区域拥有 8192 个 chunk footprint 不等于这些区块已走完 MC FULL/light/send-ready。首个可见 chunk 不应被理解成只做 256 次简单高度查询。

前轮 JFR 约 96% active execution samples 在区域规划；zero-output 时 physical workers RUNNABLE、regional workers await、snapshot pool idle。精确整数 sample memo 原先仅保存 11 个 Sample 字段，未覆盖任意高度气候查询：

```text
selectClosedCatchment -> discharge/permeability -> sampleAtHeight
  -> climateAt -> parentAt -> NaturalTerrainField.at
material weather -> parentAt(integer / half-metre coordinates)
```

一槽 parent memo 被 half-coordinate weather 访问驱逐，随后整数 climate 重算 parent。只缓存地面温度也无法安全恢复 sea-level temperature：逆运算会改变 double rounding。重复计算与有序完整调查属于不同问题；本次只复用纯字段计算，所有 survey、candidate 顺序、证据和批准流程继续执行。

| Production location | Change / invariant |
|---|---|
| `GeologicalEnvironment.java` | parent ThreadLocal 一槽改为固定 4-entry ring；raw x/z bits 键；实例隔离 seed/profile；hit 也执行 cancellation checkpoint。material memo 保持原逻辑。 |
| `NaturalTerrainField.java` | `residualField(x,z,gradient)`：value-only 调用跳过 derivative/gx/gz 累积；value 加法、kernel、`Math.hypot` 和需要 gradient 的算式/顺序保持。 |
| `PlanningIntegerFieldMemo.java` | 原 11 Sample 字段扩为 13：新增原始 sea temperature 和 lapse；precipitation/snow 复用原字段。64 x 64 tile constant/raw-long dense promotion，独立 climate-present bitmap，不量化、不插值。 |
| `MetreRegionalEnvironment.java` | sample miss 捕获 GeologicalEnvironment 原始 Control；`climateAtHeight` 使用原始 sea temperature/lapse 算式；`sampleAtHeight` 保留 at() 的 lapse 语义。未来任意 ContinuousFields 的 at()/climateAt() 可不同，走原 API，不擅自互换。 |
| `RegionalLakePlanSource.java` | 仅 regional alpine materials 的 domain 内启用 scope；try-with-resources 释放。科学调查、lake closure、receipt 顺序和全区域 publication 未变。 |

memo admission 仍是 24 MiB/domain、96 MiB/global；13 字段共享原预算，没有调大 cap。环境对象/fingerprint、整数坐标、scope bounds 不匹配或预算不足均走原始计算；负零不合并到正零，fractional/half-metre 不强制整数化。sample miss 前清除临时 Control，写入检查 raw coordinate identity，close 清除引用并释放预算。memo 不持有 approval authority，不替代 halo/epoch/revocation/fail-closed。

`PlanningIntegerFieldMemo.enabled()` 无参数默认 true；`-Dgeolab.experimentalPlanningIntegerMemo=false` 保留为诊断 OFF。正常玩家无需增加 JVM 参数。本次没有增加世界配方标识或改变模型，仍沿用 V4 自然派生的现有整治/材质模型。

## 2. Measurement identity

- Active tree: `build/v4-fixes`；根 `src/main` 为旧树，本轮不使用。
- Engine: Minecraft 26.2 / NeoForge 26.2.0.76 / Java 25；`-Xmx6G`；各轮同 JFR profile 配置。
- World: seed 73，terrain remediation + dedicated rocks + singleton pack；native fill / world native ON。
- Workload: 128 全新目标，16 x 8，origin chunk (56,24)，跨冷区边界；MC 实际 dependencies 至 send-ready。
- Target interval: request -> 最后目标 send-ready；不含 startup、随后 canonical snapshot 遍历及停服保存。
- `view_distance=32` 是 server 设置，不意味着探针请求并验证完整 65 x 65 coverage。无客户端、无玩家、无鞘翅/光追帧时间证据。
- 固定顺序非随机化；最终 ON n=2、OFF n=1，后台负载未完全受控。第二次 ON 比第一次慢约 27.6%，不能将最优轮当作稳定保证。

| JAR identity | SHA-256 |
|---|---|
| Historical baseline / 11-field memo | `ab4229955847fcf07cbbaae7c03453815edf8c15bc72a888d4c81c95bed9a480` |
| Parent4 + value-only derivative, memo OFF | `39ac3a568651357ea6cb5e8c28e646a7baaab19d505a4c44dbf92125c41393ad` |
| Extended climate memo opt-in | `c7570c12a523c6755cf7dbe9fe15bd58c45c692e2984e58a405ddc6c849fe82a` |
| Final default ON / diagnostic OFF | `0b060241228c9812fbb76cd45ce64717c416426f76a685290d16bd690a58e3dc` |

Final artifact: `build/libs/geolab-0.3.8-playtest.9.jar`；本轮回读 SHA 与三轮 runtime identity 相同。

## 3. Throughput and first startup

run 名称均位于 `run-chunk-throughput-probe/trials/`。每轮 128 fresh / 128 ready、failure=null、stop 后 target MCA payload 校验通过。

| Run | Memo | Target elapsed s | Ready/s |
|---|---|---:|---:|
| `perf-cold-20261011-a` | OFF (historical) | 54.0700 | 2.3673 |
| `perf-cold-20261011-b` | OFF (historical) | 52.8151 | 2.4235 |
| `perf-cold-memo-20261011-a` | 11-field ON | 40.4609 | 3.1635 |
| `perf-cold-memo-20261011-b` | 11-field ON | 39.3192 | 3.2554 |
| `perf-cold-parent4-20261011-a` | OFF | 51.5642 | 2.4823 |
| `perf-cold-climate-20261011-a` | 13-field ON | 23.8131 | 5.3752 |
| `perf-cold-climate-20261011-b` | 13-field ON | 24.0357 | 5.3254 |
| `perf-cold-default-20261011-a` | default ON, no memo JVM property | 23.2095 | 5.5150 |
| `perf-cold-final-off-20261011-a` | final same JAR OFF | 51.2138 | 2.4993 |
| `perf-cold-default-20261011-b` | default ON, no memo JVM property | 29.6127 | 4.3225 |

11-field mean 39.8900s；13-field opt-in mean 23.9244s (-40.024%)，但构建不同，不能把全部收益单独归因某个小改动。parent4/value-only 无 memo 的单轮相对历史 mean 仅约 -3.5%，不是强独立性能结论。最可信的当前配置对照是 final 同 SHA：OFF 51.2138s -> default mean 26.4111s (-48.430%)。相对历史 OFF mean 53.4426s 为 -50.580%。

startup 独立列出，不混入 target throughput：

| Final run | startup region (-1,0) elapsed s | Server Done interval s | Mod-load -> target start s |
|---|---:|---:|---:|
| default-a | 10.0179 | 11.244 | 22.9212 |
| OFF-a | 21.2528 | 22.279 | 41.9884 |
| default-b | 14.0473 | 15.255 | 29.1611 |

三列不同起点且有包含关系，禁止相加。default 两轮均改善此路径，但不等于已经测到客户端“点击创建世界 -> 可操作”的总时延。

## 4. Residual CPU / memory evidence

| Final run | Execution samples | Truncated | Planning samples / % | GC pause s / interval % |
|---|---:|---:|---:|---:|
| default-a | 6436 | 13 | 5903 / 91.718% | 1.1954 / 5.150% |
| OFF-a | 14824 | 15 | 14254 / 96.155% | 1.7859 / 3.487% |
| default-b | 8659 | 26 | 8125 / 93.833% | 1.4094 / 4.759% |

这是 execution CPU sample fraction，不是 wall-time fraction。GC duration 按 event start 落于 target interval 计数，未裁剪跨界 duration。ThreadPark 可跨界且跨线程重叠，不能累加当 occupancy。

inclusive method samples 会重叠，禁止加总；sample count 不是调用次数。相同最终 JAR 的剩余栈：

| Method | OFF-a | default-a | default-b |
|---|---:|---:|---:|
| `NaturalTerrainField.at` | 6224 | 1897 | 2586 |
| `GeologicalEnvironment.parentAt` | 6133 | 1270 | 1746 |
| `GeologicalEnvironment.climateAt` | 2074 | 4 | 10 |
| `StrictMath.hypot` | 3954 | 1318 | 1802 |
| `MetreRegionalEnvironment.hostPatch` | 2950 | 2239 | 2977 |
| `SeededV4WetAssembler.selectClosedCatchment` | 3049 | 2022 | 2737 |
| `MetreRegionalEnvironment.climateAtHeight` | 2319 | 202 | 340 |

climate path 的重复 parent 求值显著减少；host 构造、一次不可避免的 ground/geology 求值、catchment survey 与 river/区域编译仍在关键路径。GC pause 不是主要长等待解释；增堆或更多线程不能替代降低这些计算。

domain stdout 的代表样本：262144 sample misses/domain；sample hits 约 1.86–2.91M、climate hits 约 1.57–3.15M；这些是 memo counters。已观察样本 byteLimit=0、climateFallbacks=0，global peak weight=71194112 bytes (67.896 MiB)，peak parallel scopes=4。权重不等于 retained heap；没有 heap dump/dominator 证据。数字来自 Gradle 捕获的 System.out，不能假装全部存在 Minecraft latest.log。

final default-b 日志在 09:56:09 后多个窗口 FULL/send-ready=0，regional active>0 而 snapshot active/queued/pending=0；09:56:33 最后 region 完成后目标才全部 ready。whole-region barrier 未解除。stop 前 hash 遍历触发的 watchdog 栈位于 QA `SavedWorldReopenProof.snapshot`，发生在 timed finish 后，不当作生产生成停顿。

## 5. Correctness / cancellation receipt

最终生产源码的针对性 Gradle 检查已全部 exit 0：

| Task | Receipt |
|---|---|
| `verifyPlanningIntegerFieldMemo` | 579039 checks；并发 peakScopes=2、peakWeight=12288、retained=0 |
| `verifyPlanningIntegerFieldMemoCompact` | 91239 checks；独立 oracle、13-field climate raw bits、预算/fallback、默认 ON/OFF/ON、任意 provider at()/climateAt() 差异 |
| `verifyGeologicalSamplingEquivalence` | 4332 checks；4-entry hit/eviction、4 seeds、两种尺度、hit cancellation |
| `verifyNaturalTerrainFieldEquivalence` | 178294 checks；独立保留原 evaluator、16 seeds、remediation 1024 与 legacy 4096 spacing、负数/小数/signed zero/大坐标、value/gradient raw bits |
| `verifyPlanningCancellation` | active_thread_stop=true、isolated=true、next_work=true |
| `verifyRegionalPreparationCancellation` | actual_default_source=true、reader_isolated=true、retry=true、published=false |

6 个新增 trial 各自对 historical cold-b 比较 128 symmetric target keys：semantic block/height、canonical 全 section/voxel block states + 四类 heightmap、sampled SKY/BLOCK light 均 0 differences。岩石 axis、水状态随 block state 纳入 canonical hash。光照仅抽样，不是全部 light nibble 证明。

`save_reopen_chunk_snapshots` 字段名为历史名称：实际 snapshot 在 runtime、停服前采集；stop 后另验 MCA FULL/light-correct、坐标/section/payload。没有再次启动每份存档做 reopen 全量差分。不能声称所有 seed/module/科学 receipt 均获穷尽证明；本次不更改这些生产流程，配合多 seed 原始字段等价和真实结果差分约束回归。

## 6. Next priority

1. **继续降低 cold CPU**：对 host sampling、weather half-coordinate parent reuse、catchment candidate/survey、regional river/recipe compile 做独立纯计算复用；仅缓存 immutable inputs 的精确结果，不改变 candidate order/operation order/receipt。用 keyed call counters + JFR + 同 JAR OFF/ON 验证，不按 inclusive 表直接猜收益。
2. **解除无关域阻塞，但保留科学依赖**：依据存档声明的 modules/work graph，明确 physical domain、halo、ordered upstream water/receiver accounts、regional approval 的依赖闭包。只有证明 chunk 所需完整 closure 后才能局部发布；不能删 lake conservation/全域证据后称“按需生成”。先建立 domain-level exact evidence reuse，再讨论 publication contract 重构。
3. **长时有界 lifecycle / prefetch 证据**：补 per-key owners、inflight/pinned/evictable、折返重建与 peak retained lifetime；现有短批每 key 一次不能证明无长距离 thrash。单纯加 LRU budget/线程不作为本轮结论。
4. **持续飞行 + 客户端验收**：扩大暖区 sample、完整视野 frontier、多冷区长飞和停下恢复；测 server ready、client apply/light/mesh、frame P95、队列排空和实体更新。保留 32 视距、33.5 blocks/s、200–250 完整可见新区块/s 门槛。

本轮证明“不降低现有输出的缓存能将当前冷区等待近乎减半”，没有证明微优化足以达成目标；冷区批次 mean 4.8465/s 与先前 warm 43.1727/s 口径不同，两者均不可外推成玩家持续飞行速度。

## 7. Reproduction / artifacts

最终三轮仅 run id / memo override 不同。default 实际省略 JVM memo property，QA 默认 OFF 保留历史可复现性，不能省略 `throughputIntegerMemo=default` 后误称测试了生产默认：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runChunkThroughputProbe `
  -PthroughputRun=perf-cold-default-20261011-b `
  -PthroughputNative=true -PthroughputWorldNative=true `
  -PthroughputDedicatedRocks=true -PthroughputRemediation=true `
  -PthroughputOriginX=56 -PthroughputOriginZ=24 `
  -PthroughputEvidence=true -PthroughputDeadlineSeconds=180 `
  -PthroughputIntegerMemo=default
```

OFF 对照使用 `perf-cold-final-off-20261011-a` / `-PthroughputIntegerMemo=false`。重跑应使用新 run id，保留已归档证据。

机器可读汇总/6 对差分：[`evidence/COLD-OPT-20261011/summary.json`](evidence/COLD-OPT-20261011/summary.json)。各 run 子目录含 interval scope、categories、threads、inclusive methods、stacks、events、durations、allocation sample weights 和 bins；原始 JFR/result/latest.log 位于对应 trial。分析命令在所有 benchmark 停止后执行：

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/summarize-cold-optimization.ps1 -AnalyzeJfr
```

工具校验每 trial 的 fresh/ready/save/failure、目标 key 集合、内容不变性和 final ON/OFF 同 SHA；已有 JFR analysis 只在 interval 相同情况下复用。运行期 bench 未并发另一轮 CPU-heavy 测试/JFR 分析；OFF-a 的 Gradle 启动阶段有一次约 3 秒的失败分析尝试，未完成分析，未进入 timed target interval。记录此偏差，不当作随机化控制。
