# 精确整数环境 memo 最小实验：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

终端性能子代理仅修改本实验文件和 `MetreRegionalEnvironment` 的采样入口；没有修改地形、GeologicalEnvironment、NaturalTerrainField、RegionalLakePlanSource、版本、Gradle配置或部署。当前仅提供domain scope，**未接入生产prepareDomain，未声称cold提速或200-250达标**。

## 实现

- `PlanningIntegerFieldMemo.open(environment,bounds)` 以当前线程私有scope关联完整冻结environment对象及fingerprint、绝对support。仅不可变grid控制或当前final GeologicalEnvironment允许开scope，任意其它ContinuousFields拒绝，避免缓存外部可变源。
- 原`sample`入口的取消、finite、完整environment支持检查均在memo前执行。精确整数、非负零且在scope内才缓存；半格/nextUp整数/负零/不同environment/scope外原函数回退。不使用epsilon或floor近似，不改变地形、配方指纹、求值顺序和survey覆盖。
- 懒建64x64 tile，11字段以raw-bit `long[]`保存并按原顺序重建Sample，presence bitset独立；异常没有presence，下一读仍原始失败。无LRU、无跨domain/world持久缓存，未缓存取消或判定。
- 保守准入：scope索引4096bytes，tile364KiB，包含360448bytes字段与512bytes存在位图，并为数组头/对象/HashMap节点留余量。domain最多24MiB，进程共享96MiB，reserve原子检查后才分配；拒绝只精确回退。额外调用Sample对象不留存，不属于缓存retained估重。这是硬**保守权重**上限，不是JVM RSS精确保证。
- `close`检查线程与LIFO顺序、恢复前scope、先清引用再归还实际reserve，重复close幂等。cancel由原checkpoint抛出，try-with-resources真正退出后释放，不抢先归还仍运行工作。
- 每scope提供attempts/hits/misses/foreign/nonInteger/outside/byteLimit/uncached/tiles/retained/peak/closed计数，不做每列原子/计时。全局当前与peak bytes、active scopes和peak parallel scopes可读；scope开/关计数在共享budget锁内，命中不加全局锁。计数为实验基础，不代表独占CPU测量。

支持检查：`sampleUncached`仅同包内部oracle及memo调用，实际public sample始终先执行原检查。原函数插值/连续表达式未改写。该memo不带批准epoch，原因是它只存同一不变父字段值，不是live authority；任何实际publication/快照/写lease的root/child检查仍不可删减。

## 独立执行验证

遵守不并发运行Gradle限制，采用本地Java25，仅编译这两个product文件及纯测试到独立 `build/integer-memo-standalone`，复用已有product依赖class；**不是完整新产品构建**，没有改 `build/classes/java/main`。

```powershell
javac -cp build/classes/java/main -d build/integer-memo-standalone src/main/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemo.java src/main/java/com/geolab/worldgen/metre/MetreRegionalEnvironment.java src/test/java/com/geolab/worldgen/metre/PlanningIntegerFieldMemoTest.java
java -cp 'build/integer-memo-standalone;build/classes/java/main' com.geolab.worldgen.metre.PlanningIntegerFieldMemoTest
```

最终结果：`PLANNING_INTEGER_FIELD_MEMO_OK checks=579039`。包括130x129负坐标、unaligned tile的三遍11字段raw-bit差分；种子72..75四种默认地质模式17x17真实环境的两遍差分；fingerprint不变；半格/nextUp整数/负零/foreign/valid-scope外与invalid-environment支持；嵌套scope恢复、反序/跨线程close拒绝；domain/global/零预算拒绝；ambiguous-angle原失败两次不缓存；命中前取消与finally归还；两个worker同时争一个tile的全局准入与结果一致；未知可变ContinuousFields拒绝。

并发夹具真实输出：`PLANNING_INTEGER_FIELD_MEMO_CONCURRENCY peak_scopes=2 peak_weight_bytes=380928 retained_weight_bytes=0`。它证明两scope和一个tile争用时硬weight准入/释放；不是整域或用户游戏的RSS/heap峰值，真实512域峰值与GC未测。

定向 `git diff --check` 无输出。full Gradle regression/新包/实际区域diagnose/完整区块/客户端没有运行；需父代理统一安排。

## 给父代理的接线建议

在 `prepareDomain` 最外部包围本次host创建、各assembler/inspect/lake替代（含所有早退/异常）即可：

```java
var support = new StagedMetrePatch.Bounds(x,z,512,512);
try (var memo = PlanningIntegerFieldMemo.open(common,support)) {
    // 原完整prepareDomain内容保持、顺序与检查不变。
    // 返回前QA可读 memo.statistics()，close后retained变零。
}
```

不要在executor submit外开启scope：线程局部不传播，worker内才开。final combined-flow inspect位于domain外，本次不会受益；rebudget冲突重prepareDomain是新scope，不偷偷复用旧候选。QA开关先off/on单变量，默认不启用直到完整region raw-bit/身份差分与coldCPU改善证明。未知未来环境源需要先独立纯性审查，不能添加任意“immutable=true”绕过。

父代理可新增QA task直接运行 `com.geolab.worldgen.metre.PlanningIntegerFieldMemoTest`。next实验按照 `COLD_PLANNING_NEXT_2026-10-07.md` 的计数与cold交替进程方案，完整diagnostics/Audit、dry/material/water/event/receipt、contract/approval、全部snapshot字段一致。并行workerCPU/GC与scope实际命中、cap拒绝必须报告，不能从579039正确性检查推出速度。

## 用户严重持续卡顿反馈的约束

memo未开新线程或线程池，scope仅在现有执行线程运行，因此不会自身提高计算并行度；但新tile一次分配约361KiB实际数组，多个原有domain同时miss可能造成分配突发、GC或同客户端抢内存带宽。96MiB retained上限不能限制每秒累计allocated bytes，也不能保证低帧尾延迟；大量短scope关闭再分配仍可能抖动。

父代理接线后必须同时输出 `globalRetainedBytes/globalPeakRetainedBytes/globalActiveScopes/globalPeakParallelScopes`，每scope `statistics()`，整段allocated bytes/GC pause、worker CPU、tick与真实frame P95/P99。尤其不能因为memo使domain更快，就同时提高RegionalPlanningWork或region executor并行数。默认仍最多4worker且CallerRuns可能额外运行；byte准入跨所有scope生效，但整体线程池突发并未被本实验解决。

若节约CPU而GC/frame尾延迟恶化，先停用memo实验，不声称“生成更快就修好卡顿”。不要用新缓存预算加上现有region/snapshot/JFR等预算却只展示96MiB；完整峰值应包含现有缓存、候选、临时solver和client堆。用户当前持续卡顿原因没有在本子任务取证。

## 风险与未验证

- Sample重建仍会分配对象；scope HashMap/boxed key与ThreadLocal查询会有开销。虽然裸字段避免逐点对象retain，真实cold净收益未测。
- 24/96MiB是保守retained权重；非典型JVM对象布局及暂时分配/RSS另测。CallerRuns更多活跃scope共享同一准入，不按线程数假设安全。
- 本次没涵盖整512/2048区域所有科学候选与water闭合完整差分；只能证明所列局部采样与预算fixture。生产接线后仍完整verify。
- 直接新增采样入口意味着无scope时多一次ThreadLocal查询；当前实验scope未自动生产启用，产品全回归仍由父代理执行。
- 原生正式化、singleton pack/NBT与client方案仍是独立路线；memo不解决热区生成/序列化，不是200-250完整新区块/s保证。
