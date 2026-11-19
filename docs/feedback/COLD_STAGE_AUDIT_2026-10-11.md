# Cold regional stage audit - 2026-10-11

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## 1. Decision

当前最适合先实施的低风险优化是 **parent river compile 的 immutable host 精确复用**，不是删除全区域 join、增加 worker 或削减科学判据。独立两轮实际 MC 冷区取证均显示：domain candidates 全部完成之后，owner 仍有 3.85-7.05 s 的串行尾部，几乎全部为 parent river compile；该 compile 的 execution samples 中 94.24%/94.43% 位于 `hostPatch`，46.60%/47.17% 位于其中的 `adopt` host revalidation。

最大总 CPU 项则为 lake catchment material/climate grid，约 28.4%；它是第二优化目标。优先级依据是串行发布路径、可消除的重复计算和等价性证明成本，不能只按总 CPU 排序。

本轮只增加默认关闭的阶段取证及分析工具，**尚未实现上述河流复用优化**。阶段取证的目的已完成：从笼统的 planning 热点定位到具体重复求值及发布尾部。完整 200-250 可见新区块/s、32 视距、33.5 block/s 持续飞行和客户端流畅性均未通过。

## 2. Controls and actual outputs

Active tree: `build/v4-fixes`; root `src/` 不属于本轮实现。MC 26.2 / NeoForge 26.2.0.76 / Java 25 / Xmx6G / seed 73；固定 128 fresh targets，origin (56,24)。native、world-native、dedicated rocks、remediation 均 ON；integer memo 使用生产默认 ON，exposure memo OFF，planning trace ON。独立 server trials，无 player/client；不与基准并行运行 CPU-heavy analysis。

两个 trial 的实际产品 SHA256 相同，且与本轮候选 `build/libs/geolab-0.3.8-playtest.9.jar` 一致：

`3acd6e708670a8550f0c2a5df5bedde29ed53d7581276e8f94e685949257cd16`

| Trial | Timed target elapsed s | Target send-ready/s | Fresh / ready | Failure | Acceptance |
|---|---:|---:|---:|---|---|
| perf-stages-cold-20261011-a | 28.0125613 | 4.5693787 | 128 / 128 | null | false |
| perf-stages-cold-20261011-b | 26.3630948 | 4.8552722 | 128 / 128 | null | false |

二者相对历史 `perf-cold-20261011-b`：128 symmetric target keys，semantic/canonical blocks + 四类 heightmaps + sampled light 差异均为 0；停服后 MCA payload 校验通过。抽样光照及固定目标一致性不等于全部世界/所有种子证明，亦未做全量 save-reopen。

本轮两次都是 traced diagnostic runs；未隔离 trace overhead，不能把它们与先前 OFF trials 的速度差说成优化收益或性能回退。候选已构建，未安装进用户 mods。

## 3. Owner timeline and publication tail

每轮两个 startup owners 与目标计时窗口不重叠，以下仅列三个 target-overlapping owners。owner wall spans 是完整 span，不裁剪到目标窗口。

| Region | A owner wall s | A tail after last candidate s | B owner wall s | B tail after last candidate s |
|---|---:|---:|---:|---:|
| (1,0) | 23.0438258 | 6.8006477 | 19.1609917 | 4.8360074 |
| (0,1) | 14.9225619 | 7.0503964 | 12.9737589 | 6.3729651 |
| (1,1) | 12.2052025 | 4.0637262 | 10.8120419 | 3.8537041 |

对应 parent-river-compile wall：A 6.7998723/7.0494227/4.0628033 s，B 4.8350140/6.3715957/3.8527328 s，几乎覆盖全部尾部。ordered settlement、final rebudget、freeze 均很小；本轮没有 `conflict-domain-rerun` span。不能把当前等待主因归到 conflict rerun。

(1,0) 最大 domain queue delay 为 A 12.2746364 s / B 11.1360754 s，显示共享固定执行池存在排队。queue 不等于 local compute；这些数据不证明 deadlock 或必须扩 worker。八域当前均有实际候选任务，尚未改成按 chunk dependency closure 发布。

## 4. Exclusive CPU attribution

下表聚合上述三个完整 owners。exclusive CPU = span current-thread CPU - direct same-thread child CPU；**不扣异步子任务 CPU**，避免把父线程等待或其他线程计算错误相减。A 总量 97.875 s，B 83.328125 s。

| Stage | A exclusive CPU s | A share | B exclusive CPU s | B share |
|---|---:|---:|---:|---:|
| catchment-material-climate-grid | 27.796875 | 28.40% | 23.703125 | 28.45% |
| domain host-patch | 23.015625 | 23.52% | 18.640625 | 22.37% |
| parent-river-compile | 16.562500 | 16.92% | 14.078125 | 16.89% |
| solid-assemble | 8.937500 | 9.13% | 6.656250 | 7.99% |
| alternative-ice-assemble | 4.687500 | 4.79% | 4.171875 | 5.01% |
| scientific-checks | 4.656250 | 4.76% | 3.812500 | 4.58% |
| catchment-priority-flood | 3.250000 | 3.32% | 3.375000 | 4.05% |

24 initial domains 对应 34 catchment scans，额外 scans 来自现有 alternative 路径；不是 34 个初始 domain，也不是已观察到的 conflict rerun。其他 stage 在 machine-readable summary 中保留。

Windows current-thread CPU 分辨率约 15.625 ms；小 stage 可能为 0 或略大于 wall。inclusive wall、不同 owner、异步 spans 有重叠，不能相加当玩家等待时间；CPU share 不能直接转为吞吐提升比例。

## 5. Target-window JFR cross-check

只使用 target epoch interval 内 execution samples；不以未裁剪 duration events 归因 target latency。A 8190 samples，其中 planning 7673 (93.687%)；B 7290，其中 planning 6672 (91.523%)。截断 stacks 分别 21/20。native fill 42/72 samples，light 49/42；当前 cold workload 的 active CPU 明确以 planning 为主。

| Conditional stack subgroup | A samples | B samples |
|---|---:|---:|
| RegionalParentDrainage.compile | 1249 | 1096 |
| compile -> MetreRegionalEnvironment.hostPatch | 1177 | 1035 |
| compile -> MetreRegionalEnvironment.adopt | 582 | 517 |
| compile -> DownhillMetreRoute.survey | 33 | 26 |
| MaterialRunoff.permeability | 1870 | 1652 |
| permeability -> GeologicalField.weather | 1112 | 982 |
| permeability -> MetreRegionalEnvironment.sampleUncached | 0 | 0 |

subgroups 有包含/重叠关系，不可相加。river host / river all = 94.24%/94.43%；river revalidation / river all = 46.60%/47.17%。零 uncached inherited subgroup 表示本轮未采样到，不等于静态不可达；它与 integer memo 生效日志一致。日志所示域 exposure byteLimit=0、262144 first misses、约 533056 height hits、climateFallbacks=0。

## 6. P0: exact river host reuse

源码定位：

- [RegionalParentDrainage.java](../../src/main/java/com/geolab/worldgen/natural/RegionalParentDrainage.java):208-216：每 transfer 冻结独立 `RegionalAlpineEnvironment`，之后 `common.hostPatch`；随后保留 warm-season liquid gate、supply、routed flow solve。
- [MetreRegionalEnvironment.java](../../src/main/java/com/geolab/worldgen/metre/MetreRegionalEnvironment.java):171-189：hostPatch 完整逐列求 height，`adopt(checkHost=true)` 又完整逐列求相同 height，逐值确认 host lineage。
- 同文件 :111-113：memo eligibility 当前只允许 grid 或 `GeologicalEnvironment`；river 使用 `RegionalAlpineEnvironment`，且 compile 内无短生命周期 memo scope，故不能复用已经算出的整数高度。

建议首个实现：对已证明 immutable 的 `RegionalAlpineEnvironment` 增加精确 memo eligibility，在每 transfer solve 周围建立短生命周期 scope。优先复用 integer host/必要 climate，保持原 sample 算式及 raw bits、support、source identity、seed/profile 隔离；不允许任意 `ContinuousFields` 自动进入缓存。

不删除 `adopt` 第二轮校验：它仍逐列执行原比较，只把重复求值变成同一冻结来源的精确读取。路由、真实液态判据、source credits、receiver、材料、水量守恒、receipts、批准和取消/fail-closed 不变。缓存满或无资格时按原精确路径计算；24 MiB/domain、96 MiB/global 预算不变，不增加 heap/worker。scope 必须在异常/取消时释放，嵌套 scope 恢复原 context。

收益假说：若相关 support 容量允许缓存且命中充分，第二轮 expensive field evaluation 大部分可避免，直接缩短河流串行尾部。不能承诺整个 compile 减半，更不能由约 47% river revalidation samples 推导整体区块吞吐翻倍；保留的循环、首次扫描、缓存代价、固定池排队与其他 planning 都仍存在。

验收：先做 raw-bit/foreign-source/support/预算/取消回归及 river receipts 等价；再同 SHA、同 cold targets 运行受控 memo OFF/ON 对照，验证 target elapsed、river wall、零 ready 窗口、memo peak/fallback；全部 128 输出与保存 payload 校验通过才考虑默认开启及部署。

## 7. P1/P2 and architecture boundary

P1：catchment grid 与 host scalar dependencies 精确复用。入口为 `SeededV4WetAssembler` catchment scan、`MaterialRunoff.permeability`、`MetreRegionalEnvironment.sampleAtHeight`、`GeologicalField.weather`。permeability-weather samples 指向半格位置的实际 geology/weathering/climate，已不是 inherited Sample 的重复大头。纯 direct-permeability accessor 可能减少对象/字段工作，但不能未经证据称主要收益；保留 sediment/mineral/final-surface selection、weathering、warm-season gate 和浮点运算顺序。此前 half-coordinate exposure cache 四轮没有收益，默认 OFF，不能盲目重开。

P2：按声明激活层和 demand/closure 调度。现有 opaque D3 + activation contract 不等于已物理拆分八域计算；本轮只添加 span evidence，未声称已实现 typed stage adapter 或 partial publication。后续必须证明 source-credit/water-transfer/halo/approval closure，保持 ordered lake prefix/conflict alternatives、all-receipt digest、frozen inventory 与 epoch 身份。只允许跳过未激活且无依赖的工作，不删 join、不返回第一个完成域、不用粗插值冒充科学证据。closure 若仍覆盖全 region，应优化复用而非虚称模块化本身带来速度收益。

之后补长距离 cache ownership/pinned/evictable/折返重建取证，以及真实客户端 apply/light/mesh/tick/frame/实体更新验收。当前 server cold-batch 指标不能替代持续飞行。

## 8. Evidence and reproduction

原始 result/JFR/world/product：`run-chunk-throughput-probe/trials/perf-stages-cold-20261011-{a,b}/`。捕获 stdout、spans CSV、summary JSON、JFR analyses：[REGIONAL-STAGES-20261011](evidence/REGIONAL-STAGES-20261011/)。

`RegionalPlanningTrace` 默认 OFF (`geolab.regionalPlanningTrace`)；记录 owner/span/parent/domain/thread、monotonic wall、current-thread CPU、async queue，单 owner 最多 1024 rows + 一个 truncation marker。disabled singleton 不可变，异步 capture/restore context；`closed` 只表示 scope 结束，不等于科学验收。

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache runChunkThroughputProbe `
  -PthroughputRun=<new-unique-id> `
  -PthroughputNative=true -PthroughputWorldNative=true `
  -PthroughputDedicatedRocks=true -PthroughputRemediation=true `
  -PthroughputOriginX=56 -PthroughputOriginZ=24 `
  -PthroughputEvidence=true -PthroughputDeadlineSeconds=180 `
  -PthroughputIntegerMemo=default -PthroughputExposureMemo=false `
  -PthroughputPlanningTrace=true

powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/summarize-regional-stages.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File tools/summarize-regional-stages.ps1 `
  -Run perf-stages-cold-20261011-b -LogName cold-b-gradle.log
```

summarizer 校验 complete targets、effective switches、symmetric baseline keys、content、row cap、parent nesting、8 domains/owner 和 duplicate IDs；JFR interval 必须匹配。启动 OSHI Perflib 错误为既有告警且未阻止 server 继续。target 完成后的 watchdog warnings 栈落在 QA snapshot/hash collection，不属于 target timed interval，不归因为生产生成卡死。

最终校验通过：`verifyRegionalPlanningTrace` 27 checks；`verifyPlanningCancellation` active-thread-stop/isolated/next-work；`verifyRegionalPreparationCancellation` actual-default-source/reader-isolated/retry/published=false；`jar` 和 `git diff --check`。最终 JAR SHA 与两轮实际产品一致。检查结果在反馈执行续记中归档。阶段定位结论可进入优化实现阶段，玩家验收要求保持不变。
