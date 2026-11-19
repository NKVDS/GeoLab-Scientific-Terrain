# P0 科学规划与验证成本独立调查：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：只读当前代码、设计08、既有完整区块诊断和性能调查；只新增本文。没有改产品、构建、部署、运行性能测试、访问用户游戏或存档。所有收益是待测假设，不宣称达到 200-250 完整新区块/秒。

## 结论

生成器/采样器制度可以继续发展，但关键不是让便宜生成器自证正确，而是把**昂贵、不可变、已经完整检查的事实**从每一次候选、审批和列观察中提取出来。推荐顺序：

1. 给冷区域建立精确成本账，优先消除共同环境、候选 survey 和审批前纯编译的重复计算。
2. 把“只需要地表/水/沉积的观察”与“完整地下岩性列展开”分离，保持相同观察结果和旧身份。
3. 在新材料实验 v3 中探索完整父证据先认证、子 tile 按依赖精确验证、候选失败仅丢弃私有草稿的分层体系。

**材料实验 v2/v3 不是整体旧 V2/V3 生成器。** 当前默认材料实验 v2 属于 V4 区域自然路线。本文兼容优化不得改变 v2 的区域划分、确定性候选顺序、最终方块/水雪/地质事件和审批语义。改变物理算法、粒度/归属、候选集合或表现的方案仅供独立材料实验 v3。

本线主要影响首次创建及跨冷区域，不替代父代理正在实现的 section 填充。既有原生短批次只有 13.812 可发送目标块/秒，默认最终旧快照只有 4.958；两者均无客户端。不能靠消除规划重复就推断 200 可实现。

## 直接代码证据

以下是本次直接读到的静态事实，不是 profiler 已确认的成本比例。代码可能由父代理继续修改，行号针对调查时快照。

| 位置 | 已确认事实 | 待测问题 |
| --- | --- | --- |
| `RegionalMaterialsPlanSource.diagnose` | 默认启用任意模块时进入 `RegionalLakePlanSource`；不是只跑无模块简化材料路径 | QA 必须保持默认全部模块 |
| `RegionalLakePlanSource.diagnose/prepareDomain` | 每发表区域 2048x1024 列；八个完整 512x512 物理 domain 并行试算，按既定提交顺序处理；预算冲突重走原顺序替代 | 全域累计候选数、重试 CPU、被丢弃的工作多少 |
| `RegionalChecks.inspect/survey` | 每次 inspect 全列执行 `e.sample`、干面/矿物面/最终面、边界/保护走廊、季节水相检查；继承、山、固体、湖、组合河流均可能 inspect | 相同环境/相同干面在多次 inspect 中重复次数 |
| `GeologicalEnvironment.at` | 已有线程局部**单坐标** memo，使用 double raw bits；`at` 调 `sampleExposed`、岩性属性/地史 | 完整后续扫描不能命中上一轮最后一坐标 memo；昂贵比例未测 |
| `MetreRegionalEnvironment.hostPatch/adopt` | host 构造已经读完整高度；adopt(checkHost=true) 再逐列核对同一环境高度 | 可共享实际产生的精确 host survey，不能删除独立绑定义务 |
| `SeasonalSurfaceCover` | 构造扫描冻存雪层 bytes；`at(x,z)` **重新 derive** 气候、坡度、预算，再和冻存层数比较 | 注释“queries read frozen layer bytes”不意味着完整 Receipt 不重算 |
| `SpatialMetrePlanCompiler.Frozen.compile` | 再扫描全部最终表面/水面，重复对 erosion source 重叠列比较；最后构造 contract、solve 和 live provider | 实际同 Prepared 被 compile 几次；哪部分可成为纯不可变产物 |
| `ScientificSpatialPublicationFactory/ScientificPublicationBootstrap` | fresh approval 与 runtime create 都可调用 preparePublication -> frozen.compile；source 只缓存 Prepared 不等于缓存编译 | 静态入口存在不证明实际每个世界必定重复，要记调用路径 |
| `RegionalChecks.DAM_CONTROL` | 即便给出 controls Receipt，仍 observe 实际水/材料/源再比较；LAKE_RECHARGE 有闭合 Receipt 时已经复用独立 topographic accounting | 已经复用的闭合不要重写成“尚无回执”；controls 是否有稳定重复输入 |
| `NativeMetreColumnSource.frozenColumn` | 完整 Column 构造总会展开 rocks 与 seasonal Receipt，即使调用者只读 solidTopY | 观察器付出的非必要岩性/季节派生成本 |
| `ApprovedMetreCatalogue.bind` | summit topology 仅需 solidTopY，却调用完整 source.column；body observation 为每列建立 Position->完整 Column HashMap | 全域 N 列大临时对象图、完整岩性解析是否成为创建/定位热点 |
| `MetreSurfaceBodyObservation.fingerprint` | 已有 body 身份包含每成员完整 Column.toString，里面有 rocks/seasonal/approval | v2 不能简单移除这些字段后声称身份等价 |
| `ObservationIndex/ScientificGenerationBridge.bind` | catalogue **已经惰性**；构造只检查预算/绑定。search、observations、eventTree 会实际触发 catalogue | 不应建议“把 catalogue 改惰性”作为新优化；须追踪谁触发它 |

关键依据：

- [RegionalChecks.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalChecks.java:88>)
- [RegionalLakePlanSource.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalLakePlanSource.java:19>)
- [GeologicalEnvironment.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/geology/GeologicalEnvironment.java:29>)
- [SeasonalSurfaceCover.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/geology/SeasonalSurfaceCover.java:55>)
- [SpatialMetrePlanCompiler.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/SpatialMetrePlanCompiler.java:271>)
- [ApprovedMetreCatalogue.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/ApprovedMetreCatalogue.java:98>)
- [ObservationIndex.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/ObservationIndex.java:46>)
- [MetreSurfaceBodyObservation.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/MetreSurfaceBodyObservation.java:119>)
- [ScientificPublicationBootstrap.java](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/ScientificPublicationBootstrap.java:70>)

## 优先方案与实际节约项

### A. 同一纯事实只求值一次，仍检查每一列

最小 v2 等价方案：为一次确定的 region/domain evaluation 建立字节有界、私有的整数坐标环境 tile。缓存 `Sample` 的精确字段或 primitive arrays，首读仍调用现有 `sample`，后续完全重复坐标不重放场/地史；double 非整数入口、超出 tile、不同 source/fingerprint 一律原函数。每个候选仍完整 survey，失败/UNKNOWN/reasons/checks 的判定顺序不变。

缓存命中也保留原 `sample` 的取消 checkpoint、坐标/支持检查；不能因为命中而延迟撤销或取消。`GeologicalEnvironment` 的现有 memo 以 double raw bits 区分坐标，新整数快路不得把 `-0.0`、非整数或半格查询未经证明合并成相同输入。

这是公用计算缓存，不是批准 receipt。公开不可变后可以更进一步把 Facts 分为独立依赖：

| 事实 | 必须绑定的输入 | 可以复用的情况 |
| --- | --- | --- |
| 共同场/climate/host | 环境对象、完整版本/seed/datum、坐标语义、bounds | 所有候选共用同一冻结父环境 |
| host一致、cut范围、changed/boundary | 环境、dry、父cut allowance、保护走廊、矿物面 | 仅 water 改变且矿物面完全不变 |
| 矿物/雪面与自然包络 | dry、材料、季节 recipe/epoch、natural envelope | 全部这些输入相同 |
| drainage node 未改 | 矿物面、parent graph/node配置 | 换 drainage 时必须重新确认依赖 |
| snow-liquid排斥、暖季液相 | 季节面、水占据、环境/高度气候 | water 改变不能复用 |
| 源扣款/最终移除 | source list/patch/资源身份、dry、material demand、event lineage | 不受无关水形态变化影响；父 stock 变化不允许借用结算结论 |
| dam/receiver/水量闭合 | exact final bed/material、water组件/escape、source/solid历史、parent transfers | 仅相同完整依赖才复用；单独 dry fingerprint 不足 |

实现 receipt 必须是受限 verifier 产生的不可变类型，不能让 candidate generator 用 `accepted=true` 构造。命中要对照全部输入对象/内容身份与 verifier version。hash 只是绑定，**不是“这份事实经过计算”本身的证明**。拒绝和 UNKNOWN 也可缓存完整原因，不允许将失败转换成便宜成功。

阶段融合必须保留独立逻辑义务。可以在同一完整遍历中算多组 facts，不能由“构造器声称通过”取代 verifier 对不同最终输入的核验。v2 的浮点累加、错误原因顺序和旧 hash 字节不能被并行 reduction 悄悄改变。

### B. PureApprovalArtifact 与 LiveAuthority 分离

当前 Compilation 包含 `ApprovedPlanProvider`，直接跨世界缓存整个 Compilation 会复用 live authority。建议内部提取纯产物：完整候选池、精确调查摘要、contract、求解结果、selected witnessRecords、批准内容；cache key 为 Frozen 实例/版本与有序候选全集、classifier身份、criteria、sources、依赖。

每次真正 publish 都新建 provider，并重新检查 actual world identity/lifecycle/pending marker、root与child epoch。纯结论可以复用，批准读锁、withWriteLease、撤销检查和世界 owner 不能复用。取消/超预算的“未完成 artifact”不能入成功缓存，active slot 到真正退出后才归还。

收益来自整个相同候选表面/水面 survey、source overlap、selection 重算少一次，而不是把所有审批省掉。先测 factory 入口，若 compile 实际每世界只有一次，本项无启动收益。

保存文件的 checksum/依赖 hash 只能查损坏/错版本。用户或外部 mod 能改文件时，自行重算 hash 并不能使 forged receipt 成为可信批准；没有独立可验证证书之前，保存加载仍重新做精确审查。不要用本机“签名标签”代替真实信任链。

### C. ObservationProjection：少展开不相关地下内容

为已批准 binding 增加审批保护下的只读投影：`solidTop, substrateTop, waterFirstAir, deposit membership/source`。summit topology 完全使用这个精确投影，不展开岩性或 seasonal 完整 receipt；高程仍来自同一 dry/material/冻结snow。

body 先用紧凑 row-major arrays/位图完整调查 N 列、确定同等连通体；只对实际 wet/deposited 成员展开旧完整 Column，按原坐标排序生成旧 `Column.toString` 指纹。这样不改变 v2 body身份、anchor tie、censored/retained/labels/volume。全部 N 列完整岩性展开降为成员并集 B 列，收益约 `(N-B)*C_full_column`，primitive arrays 还可避免 N 个 Position/HashMap节点。不是只观察稀疏采样点。

两个边界：如果 body 很多覆盖绝大多数列则收益很低；旧 body fingerprint 仍要完整 rocks/seasonal，不能声称这些是冗余就删掉。投影也必须真实 bind approved plan 并执行 live approval；它不给写许可，撤销后不能以旧数组继续返回已批准定位结果。新的简化 body 身份只能属于新材料 v3/明确版本。

### D. 紧凑父证据、tile依赖和精确增量验证

更长期的材料 v3 路线：完整父域先认证 immutable evidence DAG，每节点明确所有读取范围、父端口、物源/水量 owner；子候选只提供 patch delta 与输出，不带自批标签。cheap generator 提议，exact verifier 检查变动及其传播闭包，收据复用未变节点。支持表示采用 tile arrays/列区间/有序位图，保持绝对坐标和1米采样；tile是存储/调查单元，不是湖泊或山体成因墙。

若候选由真正不可变共享 tile 与少量新 tile 构成，unchanged 部分的对象同一性可证明数据未变；如果只是 generator 提供 changed mask，必须独立核验 mask 覆盖全部变化，否则仍完整比较。第一次完整父审查不可省。source真实移除、材料预算、lake escape/catchment连通与observer role必须沿实际依赖重验。

对地质区间，当前 `GeologicalHistory.column` 已使用 ray boundary 分割而非逐y遍历，不要把“从逐体素改区间”误称此处新方案。新增机会是跨候选/观察复用相同 ray compilation、提前认证纯 history，以及对 tile 内解析支持给出 conservative interval bounds。只有能证明 tile 内无结构/接触/层界变化时可整 tile 认证；接触壳、断层、风化顶、热变质阈值附近回到原 exact 列解析。

区域发表粒度改变必须独立材料 v3。可以先保持 v2 2048x1024发表和512物理域，仅改变内部表示；不能以32/64tile批准局部湖再把外部集水截断。地貌连通、最终normal/special和可达见证不能由 tile 局部真推出全父域真。

## 投机执行：允许的是私有证据草稿，不是先发世界再补审查

本项目可借鉴“cheap proposal + expensive exact acceptance”的工程分工，但不像token概率接受：科学预算/连接/角色要求必须确定性成立，概率抽检不能批准。正确路径：

`冻结父输入 -> cheap候选/保守粗筛 -> 私有realization -> 精确verifier -> 有序资源结算 -> 原子批准 -> 带live lease落块`

- 粗筛只准排除**已证明不可能**的候选；粗筛预算耗尽是 UNKNOWN，不能当不可能继续偷偷换候选。如果跳过旧排序中一个可能成功的候选，v2结果会改变。
- 可提前计算相邻候选的纯 facts，顺序仍按旧候选序决定最终接受；并行最快完成者不能优先抢rain/source库存。
- 拒绝只回滚私有草稿与临时reservations；不得修改已发玩家区块、玩家编辑、已审批域，也不能让玩家先看近似山再替换。
- speculative reservoir采用有界字节/CPU/deadline，可取消无需求候选；取消检查在完整扫描中保持，不持批准锁等待future。
- adaptive只能调整预算/调度/预取深度，或选择等价执行方式；不能随负载改地质阈值、3:2要求、检查覆盖或模块。新v3改变可行候选策略必须有冻结版本。

保守成本模型：每步固定序首候选 exact 成本 `V`、草稿成本 `D`、被复用的验证成本 `S`，本步成功概率 `p`（仅用于性能统计，不参与科学判定）。平均收益要求 `S > D + (1-p)*W + C_binding`，其中 W 为失败/无需求草稿浪费。若生成器仍构建全部2M列且 verifier 又全扫，所谓投机很可能只增加 CPU。

## 跨域归属与增量账

`RegionalParentDrainage.rebudget` 已通过绝对 rain列去重检查防止两湖同时拥有同一雨水；按 receipt fingerprint 排序汇总 withdrawals/returns，再重建父drainage。可把每份receipt变成不可变足迹索引，快速精确检测集合交叉；但通过不重叠检查不等于flow可供、receiver闭合或内部可实现。

v2可缓存相同**有序完整receipt列表**的rebudget结果，或维护持久有序集合但按原顺序重算受影响节点，必须保持旧双精度求和次序/指纹。不能把并行锁抢占先后作为owner。v3可设计typed credit owner与一次reservation/settlement，但必须同时证明所有上游/下游传播和失败时无双花；只保存边界数值相同不足以证明内部存在解。

## 成本与验收模型

- 200/250目标分别要求每秒至少51200/64000新水平列，但这是完全区块最低列速，不含512sections、邻依赖、网络和客户端。
- 单发表区域 A=2097152列，相当于8192水平区块的计划支持；一次只请求少数边缘块也可能付整域 CPU。不能以“已认证8192块”冒充已生成8192FULL块。
- domain n=262144；若 k 次 survey 单列共同场成本为 c_e，其余候选成本为 c_f，基线约 `k*n*(c_e+c_f)`；精确环境缓存约 `n*c_e+k*n*c_f+cache_cost`。k=5且c_e占80%的**示例**最多约2.78倍survey收益，不是实测，不能推出全链路2.78倍。
- 13.812旧原生短测到200仍约14.48倍。即使规划完全免费，热区NOISE/FEATURES/client成本仍存在。必须以冷域、热域分别统计的总CPU、wall P95/P99、峰值临时bytes和GC判定，而非只看等待future。
- 若冷region服务时间为 L，在view外沿前预取最少需考虑 `view范围+33.5*L+halo`，但证据预取不降低总CPU，转向会增加废工。不得预生成飞行航线或热身全部world后宣称达标。
- 初创分别记按钮到可控制、到32视野完整可见；最终保持真实客户端33.5持续轴向/斜向/转向、多冷边界、完整新chunk>=200目标250、无可见空洞、帧/tick尾延迟和<=60秒联合验收。

## 必须攻击的反例

1. water改了但复用旧snow/liquid fact；dry相同但material floor conductivity改了仍用旧dam；任何一种应拒绝receipt。
2. environment seed/recipe/datum/geology版本不同，整数x与x+.5混用；单点memo不能由“附近”命中。
3. 两域各自局部通过却重复花同一rain/source；两个匹配边界但内部无解；receipt索引必须拒绝或UNKNOWN。
4. generator改mask外一列、隐藏侵入体窄壳/断层；delta verifier不能只看mask。
5. shallow observer省rock后改变旧body hash；primitive遍历改变坐标tie/浮点顺序；差分必须包括观察目录和批准身份。
6. root或child epoch在草稿后/lease前撤销、相同seed另一个world、缓存清空重建、负坐标、并发反向提交；旧收据不是许可。
7. producer与verifier同一错误函数使hash完全一致：数值公式仍需要独立原oracle/反例，不接受标签、几角检查或若干spotcheck证明所有列。
8. 保存receipt被修改后重新hash；有hash不能直接当受信任审查证书。

## 单一可证伪的下一实验

**建议先做 A 的“region-private integer environment tile memo”差分实验，不同轮同时改partition、lake算法、candidate顺序、worker数或审批粒度。** 保留完整RegionChecks扫描作为原oracle；只使重复 `environment.sample(x,z)` 返回同一精确Sample。

1. QA记录一次cold diagnose每阶段 exclusive ThreadMXBean CPU、共同场/地质曝光调用次数、总survey列数、candidate/rebudget重试与临时bytes；调用者有等待时单独记wait。基线与memo同JVM配置但独立冷进程至少三轮。
2. 种子至少跨现有四种地质模式，正负坐标/4096地质省界/512物理域边界/2048x1024发表界；全部默认模块，至少一个lake与combined flow场景。没有合格lake时不能装成已覆盖。
3. 缓存预算明确。例如域内一个262144列完整11double Sample的裸数组约22MiB，还没有头部/索引；4并行域约88MiB。采用byte上限和fallback，不无界驻留，不降低调查覆盖。不同epoch不复用许可。
4. 对照完整diagnostics、每Audit/verdict/checks/reasons、所有最终dry/material/water/event/receipt指纹、contract/approval、实际256列snapshot，必须完全一致。字段bitwise比，不用近似容差把语义变化藏起来。
5. 预设成功闸门：cache实际命中并显著降低共同场调用；cold diagnose median CPU至少减少20%且P95 wall无退化、临时峰值满足预算。20%是实验决策阈值，不是性能承诺。若c_e很小或memo查找/内存成本抵消，结束这条实现，不扩写receipt框架。
6. 只有通过后才把相同共享纯事实进一步封为不可变receipt；最终完整区块与客户端另测，不由规划差分通过宣布吞吐达标。

本报告没有测新的独占CPU、缓存命中、候选次数或客户端，也未证明任何方案能达200-250。成本计数/实验仍需父代理落实；当前交付是代码驱动的研究方案与严格边界。
