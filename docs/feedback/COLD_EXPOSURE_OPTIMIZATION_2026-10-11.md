# Cold planning follow-up: exact reuse, negative benchmark, next dependency boundary

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

归档：2026-10-11 +08:00。工作树：`build/v4-fixes`；版本 `0.3.8-playtest.9`，未部署。

## 1. Decision / product identity

半格 exposure-climate memo **未获得端到端性能收益，默认 OFF**；保留为诊断实验，不要求用户配置 JVM 参数。已有 integer/climate memo 默认 ON。保留 scalar height hit：直接读取已缓存的 groundY，避免为纯高度查询重建 11-field Sample；miss 保持原 eager sample/climate population。

| Artifact | SHA256 | Evidence |
|---|---|---|
| 四轮同包 ON/OFF 实验 | `218ab76970e90a94aa47343a9782b1812c1949081742aba146c157242860ffef` | 各 trial `mods/geolab-0.3.8-playtest.9.jar`；真实 MC 四轮测量/内容差分 |
| 最终默认 OFF 候选 | `727ddfd3b363c76b97033cffaebf1f36e96b3588a1fd9343f923046641d3e47f` | `build/libs/geolab-0.3.8-playtest.9.jar`；最终生产源码回归/构建通过 |

四轮结束后仅修改生产 exposure property 默认值 true -> false；没有改变算式或 OFF 路径。最终 SHA 未另做真实 MC trial，不将前一 SHA 的测量伪装为此 SHA 的实测。两轮 ON 使用 `throughputExposureMemo=default`；由于默认值已更改，复现实验必须显式传 `true`。

## 2. Implementation / invariants

- `MetreRegionalEnvironment.height`：原 cancellation、finite、support validation 后调用 scalar memo；同 environment identity、exact integer、scope bounds、tile presence 全部满足才读取 field 0；signed zero/非整数/外部坐标继续原 fallback。未改变首次 sample 的求值顺序。
- `GeologicalEnvironment`：原 weather input arithmetic 移入 `exposureClimateUncached`。实验复用只保存 `groundAltitudeMetres - 1024`、`seaTemperature - lapse * groundAltitudeMetres`、`precipitation` 三个 immutable double；不缓存 weathered material、湖泊候选、动态几何或批准。
- `PlanningIntegerFieldMemo`：exact half-integer x/z，geology instance identity，floor cell 落于当前 domain；64x64 tile、raw long bits、constant -> dense promotion、presence bits；不插值/量化、不用 integer 高度近似半格高度。index、tile、dense arrays 全部计入原预算；拒绝 admission/promotion 时原计算，保留旧值；close 释放并恢复外层 scope。
- 同一 **24 MiB/domain、96 MiB/global** 预算；不增线程/堆，不改种子、profile、模块选择、候选顺序、汇流加法顺序、credits、receipt conservation、epoch、halo、cancellation、fail-closed。

## 3. Same-JAR actual MC evidence

MC26.2 / NeoForge26.2.0.76 / Java25 / Xmx6G / JFR profile；seed73；native/worldNative、remediation、dedicated rocks、singleton packing；integer memo ON。目标固定 16x8=128 个全新区块，origin chunk (56,24)，含多个 cold region。顺序 OFF-a / ON-a / ON-b / OFF-b，串行独立 JVM，未随机化，无并行 CPU-heavy 测试/分析。

| Run suffix | exposure | target elapsed s | target send-ready/s | tick P95 ms |
|---|---|---:|---:|---:|
| off-a | OFF | 24.3130668 | 5.264659 | 1.5746 |
| on-a | ON | 24.7128532 | 5.179491 | 1.5644 |
| on-b | ON | 25.3116629 | 5.056957 | 2.0484 |
| off-b | OFF | 24.6152579 | 5.200027 | 2.0594 |

OFF mean 24.46416235s，pooled 5.232143/s；ON mean 25.01225805s，pooled 5.117491/s。ON elapsed +2.2404%，throughput -2.1913%。n=2/2 且非随机化：不能声称已证明普遍退化幅度，但足以拒绝“命中多所以默认开启”的假设。scalar height 在四轮均启用，因此此 contrast **不测量 scalar height 的独立收益**；与上一轮不同 SHA 的均值比较也不能归因于 scalar change。

每轮 stdout 40 domain counter rows，含启动阶段和目标阶段，不能标成 timed interval only：

| Counter / weight | OFF each | ON each |
|---|---:|---:|
| exposure hits | 0 | 4,212,816 |
| exposure misses | 0 | 10,481,660 |
| exposure fallbacks | 25,223,436 | 10,561,720 |
| scalar height hits | 21,322,240 | 21,322,240 |
| maximum domain weight bytes | 19,111,808 | 25,164,736 |
| global peak weight bytes | 71,194,112 | 97,063,680 |

global peak 67.896 -> 92.567 MiB；仍有界，但更占预算。多数无后续 half-centre 重访的 domain 仍先填充大量缓存；缓存维护/写入/原 memo 预算竞争存在成本。后者是机制解释，未单独隔离证明哪项成本支配；不能把额外重量直接当 retained heap 或 OOM 证据。

四轮全部 fresh=128、ready=128、failure=null，stop 后目标 MCA payload 校验通过。各自对 `perf-cold-20261011-b` 的 symmetric 128 target keys：semantic block/height、canonical 全 voxel/section block states + 四类 heightmap、sampled SKY/BLOCK light **0 differences**。岩石 axis、水状态属于 canonical block state。snapshot 在 stop 前采集，随后验证 MCA；未再次启动各存档做全量 reopen，光照也不是全 nibble 等价证明。

## 4. JFR / barrier evidence

分析 interval严格取每 trial started_at <= event start < finished_at；scope 校验通过。执行采样不是 wall-time，inclusive methods 会重叠，不允许相加或当调用次数。

| Run | samples / truncated | regional planning samples / % | GC phase pause s |
|---|---|---|---:|
| off-a | 6499 / 15 | 5934 / 91.306% | 1.4632379 |
| on-a | 6621 / 12 | 6009 / 90.757% | 1.2586675 |
| on-b | 6882 / 18 | 6225 / 90.453% | 1.2264760 |
| off-b | 6893 / 15 | 6320 / 91.687% | 1.3778141 |

GC duration 以 event start 归属区间，未裁剪跨界 duration；不可简单认作精确停顿 occupancy。规划仍占约90%–92% active samples。hostPatch、height miss/sampleUncached、NaturalTerrainField、selectClosedCatchment 为剩余主要栈；新增 half cache没有转移主要负担。stop 前 QA snapshot/hash 扫描触发 watchdog，但在 timed finish **之后**，不能当生产生成冻结。

真实日志仍可见 FULL/send-ready=0，regional active>0，而 snapshot active/queued/pending=0 的窗口；region 完成后目标继续 ready。证明 barrier 仍存在，不证明某区域永久不生成或 repeated-key thrash。

## 5. Final regression receipt

最终默认 OFF 生产源码执行下列 Gradle tasks，全部 exit0：

| Task | Receipt |
|---|---|
| verifyPlanningIntegerFieldMemo | 579039 checks；concurrency peakScopes2、peakWeight12288、retained0 |
| verifyPlanningIntegerFieldMemoCompact | 144790 checks；independent original raw-bit oracle、height scalar/fallback、4 seeds x 两种 remediation、half climate/实际 weathered rock、tiny/full/zero budget、foreign identity、cancel hit、release；默认 OFF 与显式 ON/OFF |
| verifyGeologicalSamplingEquivalence | 4332 checks |
| verifyPlanningCancellation | active_thread_stop / isolated / next_work=true |
| verifyRegionalPreparationCancellation | actual_default_source / reader_isolated / retry=true，published=false |
| jar / git diff --check | passed |

上一轮 natural terrain 178294 raw-bit checks 没有本轮重跑；该 evaluator 本轮没有再修改。当前候选未安装，未声称32视距客户端/持续鞘翅/200–250完整可见新区块/s达标。

## 6. Next work: expose exact domain dependencies before partial publication

已核对源码：`RegionalRecipeCompiler.prepare` 在 D3 的单个 `regional-plan` component 中调用 `exactCompiler.get()`。前面的 saved recipe/layer/module activation 是准入与控制事实，**没有拆开 physical compilation**。需要向下拆任务；只改 L1–L7 开关不能降低该 barrier。

当前材料路线（有模块时）如下：

```text
saved recipe + support + parent drainage + immutable common geology
    -> 8 x prepareDomain(512x512) [parallel]
    -> consume domains in original order
       -> rebudget(prefix receipts); conflict -> ordered alternative re-evaluation
    -> rebudget(all accepted lake receipts)
    -> compile/verifies(parent transfers)
    -> project rivers into each geometry; inspect/requireAccepted each state
    -> freeze(all slots/sources/dependency digest)
    -> regional diagnostics / exact gate / frozen identity gate
    -> region publication -> chunk snapshot -> native fill -> LIGHT/FULL/send-ready
```

### 6.1 First implementation boundary

先把既有执行路径抽为有类型的阶段证据，不改变调用/候选/结算顺序：`ParentFacts`、`DomainCandidateEvidence`、`OrderedLakeSettlement`、`ParentRiverEvidence`、`FinalDomainEvidence`、`RegionalApproval`。在现有 region single-flight owner/epoch 内记录 stage/domain/key/dependencies/start/finish/cancel 关联；区分 local compute、await other domain、ordered conflict rerun、freeze/approval。记录必须有界，不能每 voxel 打日志。

本阶段要求传统整域 compiler 与分阶段 adapter 在相同完整输入上逐域比较 geometry/water/material/source/audit/receipt fingerprints，以及最终 chunk hash；取消/失败继续 withheld，不发布局部产物。这样先取得哪些 domain 真正必要的证据，再改调度。避免先引入第二套近似生成器。

### 6.2 Dependency and activation classification

| Stage | Safe reuse / activation rule | Remaining dependency |
|---|---|---|
| Parent facts / immutable host controls | 按存档声明、seed/profile/definitions、完整support identity 精确复用 | parent drainage、coordinate support、geological identity |
| Local mountain/solid candidate | 未选模块不执行；已选模块保持原精确判断/候选顺序 | 实际 source/transport/deposit/receiver 及 halo，不假定每个512域独立 |
| Lake selection / settlement | 可复用纯 survey evidence；不可复用脱离 prefix credits 的最终选择 | 原 ordered receipt prefix、parent water credits、冲突 alternatives |
| Parent rivers / projection | 只跳过有证据证明无连接的 transfer | rebudgeted discharge、上下游 receiver、完整路径和投影 |
| Final audit / freeze / publication | 每项科学义务独立追踪 accepted/unknown；未解析不得授权写入 | 全部实际 source credits、domain/halo closure、批准身份/epoch |

若某模块未激活且不存在依赖，应不产生该模块任务/前置survey。若依赖确实跨域，则 closure 仍可能扩大到整区域；**不能承诺所有存档都可单域即时发布**。全部世界声明仍须激活完整必要层，不能以禁水文或删验收换速度。

### 6.3 Publication change gate / benefit hypothesis

只有能精确界定某 chunk 的 source-credit/water-transfer/halo/approval 依赖闭包后，才尝试按 closure 发布。目前 all-receipt digest/frozen slot inventory、ordered lake conflict fallback、全域批准均需要适配；不能直接删 allOf/join 或提前返回第一完成域。

收益机制：在 closure 小于整个region时，首个chunk等待从“最慢无关域 + 全域后处理”缩小到“自身closure + 必要批准”；总CPU也可能因未请求域不施工而降低。若closure仍是全域，只能靠证据复用减少计算，不能声称拆图本身加速。数值收益须以 stage timeline、time-to-first-ready、零ready最长窗口、whole-frontier throughput 实测，而不是以8192 chunk footprints除规划时长当完成区块速度。

接着补长距离 lifecycle：per-key owner/inflight/pinned/evictable、折返重建次数和 retained lifetime；随后32视距/33.5格每秒飞行客户端 apply/light/mesh/frame与实体更新验收。当前约5.23目标send-ready/s只是固定cold批次口径，远低于目标且不能外推成玩家飞行速度。

## 7. Reproduction / evidence

四轮 run ID 为 `perf-cold-exposure-{off,on}-20261011-{a,b}`。原始 result/JFR/world/product 位于 `run-chunk-throughput-probe/trials/<run>/`；捕获stdout、interval分析、[summary.json](evidence/COLD-EXPOSURE-20261011/summary.json)位于 `docs/feedback/evidence/COLD-EXPOSURE-20261011/`。

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runChunkThroughputProbe `
  -PthroughputRun=<new-unique-run-id> `
  -PthroughputNative=true -PthroughputWorldNative=true `
  -PthroughputDedicatedRocks=true -PthroughputRemediation=true `
  -PthroughputOriginX=56 -PthroughputOriginZ=24 `
  -PthroughputEvidence=true -PthroughputDeadlineSeconds=180 `
  -PthroughputIntegerMemo=default -PthroughputExposureMemo=true
```

OFF改最后一项为false；当前production default也是OFF。QA参数仅用于测试，不要求用户修改启动配置。所有benchmark结束后运行 `powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/summarize-cold-exposure.ps1 -AnalyzeJfr`。脚本校验同SHA、完整目标、effective开关、stop后payload、symmetric keys和内容一致性；JFR已有分析只在interval匹配时复用。汇总允许尚未生成的run缺席，引用四轮结论前必须确认trial count=4。
