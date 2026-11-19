# 推测式生成与精确验证：2026-10-07 独立研究

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：重新审查生成器/采样器制度与推测解码类比，只读研究。本文没有改变产品、模型、设计08或用户世界，没有运行新构建/基准。它承接前一份性能报告，但重点是改变计算与证明的组织，不重复 section 写入细节。

## 决定性结论

用户提出的类比有价值，但真正值得迁移的是 **便宜提议、便宜且可靠的批量验证、只重算失效依赖**，不是语言模型的接受概率算法。

最先建议两项原则级实验：

1. 将水文求解拆成 **一次精确床面/最小溢出证明 + 多次预算实例化**，避免闭合迭代重复做完整 Dijkstra 和床面重建。这是已找到明确代码切入点、可以先保持 v2 完全等价的方案。
2. 将不可变几何/物源/季节/角色的验证拆成 dependency-scoped 证明 DAG：一个对象的同一谓词只精确计算一次；水头或父收据变化只重算真的依赖它的证明。不能把字符串摘要当作未经检查的自证。

第二梯队才是由保守上下界证明大片区域的某个结果恒定、以及便宜草案提供可在线性时间检查的解。没有证明 checker 比 generator 便宜，先草拟后全部重算只会变慢。

**当前仍不能保证 200-250 完整新区块/秒。** 这些主要减少创建/跨区规划和反复求解，已批准区域内的方块写入、实际材质核验、光照、网络和客户端仍要独立优化/验收。

## 一、原制度允许什么，实际代码实现了什么

`docs/design/08-CONSTRAINED-EXHIBIT-PLANNING.md:244` 明确要求：

```text
PREPARED -> REALIZATION_VERIFIED -> APPROVED -> COMMITTED
```

前两态只在纯函数采样器/暂存体素中执行，不写真实世界、不发布生产缓存、不消费持久物料账。真实角色、完整资源与边界依赖、关键方块/路径/可见见证必须在批准前成立。失败只排除已证失效的候选上下文；累计工作不能因缓存淘汰/线程/重试清零。COMMITTED 逐区块，不是整个父域一次原子写完。

因此可以让草案非常大胆，只要它不越过批准门槛。但不能先显示一座近似山给玩家，再异步换成经过科学核验的另一座；这违背了既有制度和用户的无空洞/无突然撞山要求。

**状态机是设计契约，不能误报成目前已有四个完整运行时状态。** 实际 `ApprovedPlan.java:17` 只有 APPROVED；`ApprovedPlanProvider` 的文案明确 realization 未认证。`ApprovedPlanConsumptionGate` 返回 COMMITTED 只证明调用了批准后的 seam；`ApprovedMetreColumnGenerator` 自己也说明 callback 成功不等于世界方块证明。实际 Minecraft FEATURES 还有真实材质冲突核验。未来新 proof kernel 必须明确计划证明、世界写入完成和客户端可见三个不同事实。

当前 `ExhibitSelection` 区分 `EXHIBIT_40_PERCENT` 与 `PRODUCTION_NATURAL`。设计08的精确3:2与四态要求不能被默认为当前 regional-materials 默认配方已经全部实现。优化要保留所针对配方的既有模式；不能为了投机接受率把自然模式改成概率配额，也不能宣布抽象 proof 通过就是设计08全合同通过。

## 二、类比成立与不成立的地方

Leviathan 等的原始推测解码把小模型的多 token 草案交给目标模型并行检查，并用修正采样保持目标分布；其延迟分析假定额外并行计算不会同比拉长目标调用，且明确分析拒绝造成的额外运算。这里借鉴的是提出与核验的解耦、批量 amortization，不借用其分布等价或模型实测倍数。[原论文，ICML 2023](https://proceedings.mlr.press/v202/leviathan23a/leviathan23a.pdf)

本模组不是自动回归语言模型：

- 方块通常由 seed、冻结场、岩性/沉积/水区间确定，没有可直接代入的 p/q token 分布。
- 邻区物源/水文有真实耦合，但它们是依赖图与账户，不是 token prefix。一个方案被拒绝不表示其后所有互不依赖区块都必须丢弃；另一方面也不能只回滚一个局部格子而保留依赖它的河流。
- 200/秒阶段已有多 worker 并发，并不天然存在大量空闲算力。草案+全量 target 重算会增加 CPU和堆压力，可能让用户更卡。
- 科学合法的草案不一定等于旧 seed 世界。只证明它满足“坡度合理、资源闭合”，无法把另一套几何当作旧 v2 的等价优化。

需要分别定义两种 verifier：

1. **等价 verifier**：草案输出逐项等于当前确定性配方的输出，或由可信规则证明相等。可优化 v2，但必须保留双精度、边界、候选顺序、资源求和顺序、指纹与最终区块内容。
2. **合同 verifier**：某个不同候选满足同一科学合同。这可以成为新材料 v3 的候选生成方法，必须新 model/algorithm/排序/预算身份、重新验收观感，不得静默替换旧 v2。

无论哪种，误判通过必须为零。草案的“95% 置信度”只可影响预测/调度，绝不能代替 proof。

## 三、优先级方案

| 排序 | 原理级方案 | 从哪里省掉工作 | 先保持 v2 的做法 |
| --- | --- | --- | --- |
| 1 | 水文几何证据与预算分离 | 相同床面/seed每轮不再建 grid和跑最小溢出搜索 | 缓存原精确 Escape/parent/path，预算部分按原顺序算 |
| 2 | 不可变证明 factoring + specialization | 多层 sampler/checker反复调查相同候选 | typed不可变receipt，完整依赖键；实际批准/epoch照旧 |
| 3 | 草案解携带可线性核验的图证明 | O(E log V)搜索可能变成 O(E)检查 | 先只从精确求解得到proof并复用；预测proof单独试验 |
| 4 | 保守区间界 + 自适应细化 | 稳定区域不用完整解析场/历史逐点重复 | 证明当前输出相等；未证部分回原精确算法 |
| 5 | correction/rejection依赖复用 | 父收据冲突不重做不依赖它的host/solid | 保留原候选尝试顺序与失效闭包 |
| 6 | 新 v3 多相草案/专业化生成器 | 便宜筛掉不可能提案，并只实现必要精确闭包 | 新身份，合同证明，不能拿它宣称v2等价 |

### 方案1：水文“几何一次，预算多次”

直接代码证据：

- `RegionalLakePlanSource.java` 的 `lake` 最多8轮更新 floor/dam预算，每轮调用 `StagedMetreHydrology.compile`。
- `StagedMetreHydrology.java:123` 的 compileBasins 每次重建相同床面数组和 Grid。
- `StaticBasinSolver.java:194` 的 solve 每次调用 `escape(grid, seed)`。`:258` 是按 cost/index排序的 Dijkstra式最小最大路径搜索，遍历整个 grid。
- escape只依赖床面、邻接和seed，不依赖 netRecharge/leakConductance/receivingHead。批准 outlet mask只在escape之后核对；bottom选择同样只依赖escape和seed床面。

拆成拟议的内部接口：

```java
VerifiedBasinGeometry geometry = prepareExactGeometry(finalBed, seedCell);
BudgetRealization realization = solveBudget(geometry, approvedOutlets, budget);
```

`VerifiedBasinGeometry` 保留原精确 cost[]、parent[]、spill、canonical出口/path、bottom和完整床面身份；同一沉积/雪后床面重复预算实例化，不再调用escape。approvedOutlets变化重新核验所有最低边界，不复用旧的“边界已批准”结论。bed/material/seed/grid/tie规则变化则 geometry全部失效。

这是真正省掉算法搜索，不只是移动时机。一个候选经历m轮预算时，原成本 `m*(G+B)` 可变为 `G+m*B`，G是建床面/escape，B是连通湿区/体积/量化/预算检查。m=8只是程序上限，不是已测平均值；若G占一轮80%，条件收益为 `8/(0.8+8*0.2)=3.33` 倍该局部操作，若通常只1轮则几乎无收益。创建全过程还有其他成本。

**仍保留** connectedWater、精确湿区边界、groundwater/surface分账、receiver与母流域 rebudget、量化水体、最终床面绑定和现有固定点终止条件。不能用静态碗形公式替代真实逃逸/连通性。

后续可以进一步缓存从同一个bottom到各点的最小最大可达成本，让改变水头时按阈值决定湿区。可是原 connectedWater使用严格/非严格比较、量化与volume按cell索引累加；任何前缀排序求和都可能改变旧双精度结果。先只复用escape，不立即替换这些细节。

### 方案2：证明 DAG，而不是每层都重新生成证据

当前可见重复链：

```text
共同场 -> hostPatch -> dry/solid -> materials/seasonal -> water
             |            |              |               |
          adopt复核     RegionalChecks   witness capture  closure
                           \              |             /
                         SpatialMetrePlanCompiler.compile
                                      |
                         ApprovedPlan.requireResult
```

`MetreRegionalEnvironment.hostPatch/adopt` 采样host后再次验证host一致；`RegionalChecks.survey`、`NaturalLandformWitness.capture`、`SpatialMetrePlanCompiler.compile` 均扫描最终几何/材料，部分事实相同、部分有额外依赖。不能简单删任何一个观察器，但可以将事实和推导规则分开。

建议不可变 typed节点：HostIdentityProof、DryEnvelopeProof、MineralSurfaceProof、SeasonalPhaseProof、MaterialStockProof、BasinGeometryProof、WaterBudgetProof、RoleWitnessProof、CompositionProof。每个节点记录它实际证明的谓词、完整输入身份/版本/支持域、精确测量数据和可信检查器版本，不能只存 `passed=true`。

例：更换水头不使DryEnvelopeProof失效，但使WetOccupancy、snow-water互斥、receiver、water预算与覆盖证明失效。更换古冰供源不必重算没有依赖它的共同host，却会使有该source lineage的solid/deposit/水控制证据失效。物源共享仍在父层联合检查，局部proof不能自动相加成为全域批准。

三种信任情况必须区别：

1. 同一进程、私有构造器、可信检查器由真实不可变输入创建的token，可在上下文相同下重用。
2. 重开世界的缓存receipt，要重新检查其序列化数据/身份与精确checker规则；读取到摘要不是已经验证proof。
3. 外部/草案提交的证书完全视为不可信，producer不能自己宣布checker已通过。Hash只能绑定数据，不能证明物源、连通性或数学规则正确。

证明携带思想借鉴PCC的“生产者提供证据、消费者检查既定政策”分工；本模组的typedreceipt目前不是形式化PCC，也不能借论文宣称科学正确。[Necula官方研究概览](https://people.eecs.berkeley.edu/~necula/pcc.html)

还有一个具体重复：`ApprovedPlan.approve:62` 先 requireResult，随后 `approveWithWitnessRecords:81` 再requireResult；`:124` 每次都重新 `ExhibitSelection.solve(contract)`。在先solve再approve的调用链，一个合同可能被求解3次。不能把任意feasible result代替确定性canonical结果；可增加只由内部精确solve签发的短期VerifiedSelection token，旧公开入口仍验证未经信任的result。token绑定完整合同/候选/排序/预算，不能跨provider批准epoch当作写权限。

### 方案3：让草案提供“答案+证明”，checker不重走搜索

水文最小溢出图是比神经网络草案更具体的起点。草案可猜一套cost与parent树；精确verifier检查邻接局部不变量，而非重新跑优先队列。

对于有限连通grid、source s、床面h、最小最大路径cost c，足够的证据形式是：

- `c[s]=h[s]`，每个 c有限且 `c[v]>=h[v]`。
- parent为真实邻接边、无环且所有点最终到s；每个非s点满足 `c[v]=max(c[parent[v]],h[v])`。
- 对所有有向邻接边u->v检查 `c[v] <= max(c[u],h[v])`。

树给出cost可达到的路径上界；逐边不等式从s沿任意路径归纳给出该路径cost不小于c，二者合起来证明精确minimax。检查是O(V+E)，搜索则维护优先队列；这里的收益来自便宜可检验证书，不是概率接受。必须按程序double语义与边界比较定义规则、拒绝NaN/Inf/越界parent，不能只验出口一条路径而漏更低出口。

**兼容限制很重要**：这些规则证明minimax值，不证明parent树恰好是旧Dijkstra的canonical tie结果。旧Witness可能含具体outletPath；同值不同路径也会改指纹。因此v2第一阶段只复用旧精确solver创建的geometry，保留原parent/path。任意草案树若不能证明canonical等价，应走原solver；改path规范属于独立新v3算法身份。

拒绝后的修正可保留已证有效且依赖未变的子证明，但不能默认“80%边已过就只改20%”。改一条cost/parent会影响所有相关edge不等式和树可达性，修正闭包要显式重验。最小实验先拒绝整个不合法证书，再用原精确solver，不做复杂动态修正。

### 方案4：coherent上下界，而不是“四角像一样就批准”

目标是以一次界计算覆盖一个tile中的全部点，然后只对UNKNOWN部分细化。它近于sound abstract interpretation，而不是降低采样分辨率。抽象解释可以对具体程序性质给出保守结论；宽界会导致UNKNOWN，但不能把不确定项当通过。[Cousot，动态区间分析](https://cs.nyu.edu/~pcousot/COUSOTpapers/ISOLA2021.shtml)

可从最窄的语义开始：

- 已冻结heightfield，若整个tile的solidTop下界高于当前section顶、且岩性/proxy/axis在该section被证明同一，批量处理该section；这是realization等价优化，不修改物理场。
- analytic geology中用sheet/box/sphere边界与fold/fault区间界，证明一个tile不与任何会改变查询结果的边界相交。`GeologicalRayCompiler` 已经将8192点的历史回放转为纵向边界；可尝试将该证明从单ray提升为xy范围，但不能只复制中心列。
- 对某教学判据的最终relief/库存/暖季温度给上下界；若完整支持域的界足以证明通过/失败，则不再作同一谓词逐点的重复查询。对路径、连通和水量，仅高度min/max通常不够，必须保留相应拓扑/账户证明。

量化特别敏感：连续高度界 [L,U] 若 `floor(L)=floor(U)`，只证明整数solidTop相同；**不证明旧host/surface双精度相同、不证明侵蚀体积与旧几何指纹相同**。旧 `StagedMetrePatch.sampleFinalDry` 将每一列两项double进入digest，故不能用块状态相同就替换这份科学见证。

材料也不只是proxy：同BlockState不同origin/结构/渗透率可能影响物源和水文。若只优化已经批准的voxel实现，可以证明BlockState等价；若想替代规划采样，必须证明所有下游使用的typed属性与来源、雪/风化条件相同。

保守浮点界须覆盖每个具体运算和误差：fold的sin跨极值、fault跨平面、sphere相切、岩性contact reach、半格 `ceil(y-.5)`、baseline Math近似误差都不能遗漏。不能一律给最终值加一个nextUp就宣称sound；Java Math各方法精度契约不同。[JDK25 Math官方契约](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Math.html)

首版可以只支持无fold/无fault/无contact/无weathering、同province的简单沉积层；其他路径明确UNKNOWN并回原算法。这样的模型特化优先于一次支持全部历史。代表性测试必须覆盖实际默认四种mode，不能拿简单横层命中率推称复杂世界都快。

### 方案5：纠正只重做失效闭包，拒绝原因可复用但不可泛化作弊

`RegionalLakePlanSource` 已并行prepareDomain，然后按固定顺序逐个将closure加入父预算；冲突时整个domain再次prepareDomain。这正是“推测工作已做，但后验父约束拒绝”的现成场景。

可将prepareDomain产生的host、mountain、solid、eligible alternatives各自保存为未发布的纯证明节点。父收据变化只重做lake父预算兼容/替代选择与依赖它的water闭合，不重复生成与previousReceipts完全无关的host/solid。必须先从实际代码证明依赖，不能靠函数名猜。

拒绝证据记录 `(candidate, exactContext, failingPredicate, necessaryDependencies, witness)`：库存不足可在同source/同需求与供应单调下降的明示条件下复用；床面或供源变化则不能复用。某方案与另一湖共享rain cell冲突不能全局禁止该湖形；一处薄通路失败不能禁止整个地貌家族。cache淘汰仍保留累计尝试/工作身份。

增量计算研究支持由数据/控制依赖确定重算闭包的思路，并指出其收益取决于变化局部性；本方案先做显式immutable DAG，不引入完整自调整语言运行时，也不借论文宣称必然渐进提速。[Acar等原研究](https://www.cs.cmu.edu/~blelloch/papers/ABBHT09.pdf)

若父雨量归属或水路拓扑改变影响大半个域，闭包自然很大，必须接受真实重算成本或升级共同父事务，不能为了快把依赖halo截小。共享物源的准确冲突检查仍要在批准前统一完成。

### 方案6：多相专业化草案，是否改变世界必须单列

有意义的multi-phase不是“简化山先落世界”，而是：

```text
既定合法候选全集/顺序
 -> cheap contradiction filter (only PROVEN_FALSE skips)
 -> exact reusable parent/geometry facts
 -> typed process/deposition/hydrology candidate
 -> final witness + coupled composition verification
 -> APPROVED publication
 -> exact section realization + actual world verification
 -> full engine/client completion
```

cheap filter只在能证明候选不可能通过时跳过，否则保留原精确候选。例：严格物源下界已经大于可用库存；支持域完全在已冻结适用高度带之外；已证出入口不可能在封闭支持域内；必需历史节点确实不存在。不能把“粗图没有看见湖/鞍部”当成证明不存在。

按model、immutable模块选项、能力和数据representation编译专门checker/kernel，静态去掉被证明无输入的分支；不得关闭默认模块、改物理阈值或绕过强约束。新增算子必须重新声明依赖和checker，未支持路径fail closed，不能复用旧的universal passed标记。

若新v3允许便宜草案生成不同但合法几何，则草案候选ID/顺序/合法域/预算/矫正规则进入保存配方，最终见证仍精确。只优化批大小或proof评估顺序，可以按运行压力调整，**前提是**不改变canonical结果与累计工作语义；在线命中率不能改变候选取舍、物源归属或世界几何。

## 四、接受率与成本，不套语言模型公式

对一个必定最终有输出的tile/区块，定义：

```text
B = 原精确准备/验证成本（不含不变的世界提交部分）
D = 草案成本
V = 草案证书的精确检查成本
a = 实测不用fallback的比例，不是生成概率
F = 失败后仍需的精确fallback成本（扣除可证明复用部分）
T = D + V + (1-a)*F
获益当且仅当 T < B
```

若 F=B，则 `a > (D+V)/B` 才有净CPU收益。归一化示例 D=.02B、V=.08B，a=.95时T=.15B，即本操作6.67倍；a=.70时2.5倍；a=.10时恰好无收益。若V≈B，即使a=1也通常变慢。这里a=.95只是算例，尚未测到任何接受率。

若是“拒绝候选后必须再试，不能直接fallback产出”的搜索，每个最终合法候选的费用需计所有失败proposal、所有依赖重算和有限池耗尽；独立同分布近似下才可能写成 `(D+V)/a`。本项目候选确定性、有耦合，优先报告实际 `累计CPU/最终精确产物数`，不用几何分布冒充事实。

批量b的决策应比较 `D(b)+V(b)+fallback(b)+proof bytes+queue debt` 与 exact b成本。地质边界可能导致一个大tile多数UNKNOWN，拆小能提高a，但分类/proof对象数和缓存增长；在内部冻结proof事实后合并连续tile可摊薄开销。以确定性空间/语义边界优先细化，不能按玩家轨迹让世界变形。

CPU节省与wall latency分开测。批准命中率99%不表示每秒200区块，慢的1%若恰在前方整个区域阻塞，玩家仍撞隐藏山。还需失败尾部P95/P99、跨区域最长停顿、未批准debt以及真实完成吞吐。

## 五、下一步最小可执行实验

建议主代理完成当前section调查后，先做 **纯QA的BasinGeometry分离探针**，不引入neural draft，不改默认模型、profile或用户mods。

实验实现边界：在 `StaticBasinSolver` 内部增加私有几何准备/预算实例化分离；保留现solve入口和原语义。QA允许得到internal geometry；未检查外部证书不能构造它。先将escape/token全来自旧精确算法，后续再增加草案证书接口。

固定小fixture矩阵：

- 5x5、17x17、65x65床面：封闭盆、开谷、两个内部鞍部、相同最低多个出口、边界漏报、平床ties。
- 同一bed/seed上依次8个预算：零recharge、零conductance、低head、刚越过bottom、刚到spill、漏导率变化。随机顺序执行只是验证，不影响canonical结果。
- 负坐标origin、半格附近床面、`Math.nextDown/nextUp`触临界值、非finite与溢出输入。
- exact original solve与factored solve比较 **所有** state、spill/head/volume/groundwater/surface、bottom/outlet、ordered path、wet bitset、quantized columns/firstAir/waterBlocks；double字段用raw bits比较，不只误差接近。
- cache key突变：一格bed变化、material fingerprint变化、seed变化、approvedOutlet变化。前3者拒绝旧geometry；outlet变化复核边界，结果不沿用旧批准。

建议QA记录每fixture的escape次数、bed构建次数、累计visited/work、wall与线程CPU、proof bytes。旧路径8轮应escape8次，新路径同bed仅1次。没有lake多轮的配方也要列出，避免只展示最佳8轮案例。

拟议新task名为 `verifySpeculativeBasinProof`（**目前不存在，不要当成已可运行命令**）。完成该QA接线后可按下面顺序执行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifySpeculativeBasinProof
.\gradlew.bat --no-daemon --no-configuration-cache verifyMinecraftSectionStorage
# 再以全新 trial 名称复测既有完整区块任务；记录实际JAR SHA与原生开关。
```

在这个最小实验通过后，才试O(E)的untrusted cost+parent certificate核验。先用原solver输出作为合法证书，逐个注入降低spill、隐藏出口、cycle、断边、wrong parent、NaN和错误context，必须全部拒绝；合法但不同tie路径要标明“minimax有效、旧canonical等价未证”，不能直接放入v2。

第三步是planning重算闭包QA：某父receipt拒绝一domain时，观察host/solid没有重新计算，但所有water/receiver/stock-dependent结果重新验证，最终candidate/approval/old指纹与全量原路径一致。对每个claimed reuse edge做移除/变值故障注入，确认被标记的消费者实际失效。

完整性能归因必须额外测 **新世界创建和第一次冷区域准备**；已有JFR的区块窗口故意不含大部分规划，不能用它证明本研究的收益。最后仍按32视距、33.5格/秒、默认模块、真实客户端和200-250完整新区块/秒要求验收，不降级到只测proof吞吐。

## 六、失败/取消与对抗门槛

- Draft/verified temporary caches独立于production publication，PREPARED never-authorizes；生成入口不能误读草案。
- budget exhausted/cancel -> UNKNOWN或取消，不是科学不成立；未完成proof不批准。取消的running任务保留其实际在途占用，直到真正结束，避免清标记后超并发。
- Revocation后即使纯math proof还可复用，旧provider/epoch/writelease不可复用；批准和实际每次写入的root/child权限仍实时核验。
- 拒绝与修正发生在未提交的父事务内，先前玩家区块/编辑不回滚；真实mutation失败则按REALIZATION_MISMATCH冻结，不“自动补普通”。
- 对抗输入：低出口藏在tile中心、薄鞍部/断层穿角、fold极值在四角之外、water与snow重叠一格、同proxy不同source/axis、父资源双花、同值不同canonical path、正负省界、过时receipt、错checker版本、forged passed字符串、循环proof DAG。
- 固定工作、顺序、哈希和版本在配方中，不能让快电脑多试几轮而选不同世界；批处理改变浮点加法顺序也必须证明等价。
- Checker错误比draft错误严重：draft可低命中，checker不能漏一格。测试不能证明所有数学规则sound，正式规则应附局部推导和受限适用域，支持不了则UNKNOWN。

## 来源与取证

本次只读：设计08状态/粗筛/失败契约；StagedMetrePatch与Hydrology、StaticBasinSolver、RegionalLakePlanSource/RegionalChecks、NaturalLandformWitness、MetreRegionalEnvironment、GeologicalHistory/Frame/RayCompiler/Field/Checks、ApprovedPlan/Provider/ConsumptionGate、ExhibitSelection。用 `Get-Content` 和 `rg -n` 定位源码；未运行CPU密集构建/基准。

外部仅使用上文已直接引用的一手论文/作者页面和JDK官方文档；查询并读到了原始推测解码的并发假设、成本分析和采样步骤。没有套用未验证的第三方加速倍数。本文的water certificate推导和具体cache/阶段方案是针对本代码的独立推论，尚无实现/实测背书。

产品正在由主代理修改，本次读到的字段/行号以当时文件为准。本文不声称新v3、四态journaling、formal PCC或200/秒方案已经实现。
