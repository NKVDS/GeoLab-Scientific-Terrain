# 冷区域精确采样缓存下一实验：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：终端子代理只读最新 `.5` 报告、源码、现有证据和本地26.2引擎sources.jar。仅新增本文，未改产品、构建、部署、运行性能试验或访问用户游戏/存档。材料实验v2/v3均属于V4区域自然路线，不是历史整体V2/V3。

## 最新证据改变了什么

`.5` 同二进制小批次：旧材料v2显式原生31.0882目标块/s、新岩石v3显式原生33.1032、v3原生关闭5.6096；仍非完整32半径/真实客户端/持续飞行。原生v3区间JFR512样本，NOISE39、FEATURES28，热点转到LinearPalette读取、ZeroBitStorage展开、序列化/天空光。不能再把逐voxel岩性核验说成原生首要热点，也不能把33.1当默认部署速度。

冷规划仍是独立瓶颈。前一真实种子73材料v2测得prepare66.283秒、compile0.719秒、81snapshots0.269秒，首次正Z边界71.400秒；机器负载未隔离，非`.5`同包受控对照。全部15条lake闭合只有一次budget更新，湖盆复用没有减少搜索。本轮`.5`没有改共同环境求值/重复survey，所以**精确整数memo仍值得做最小实验，但收益未证实**。

结论：三条线组合推进，而不是继续单押一种技巧。

1. 冷区：精确环境调用计数与domain-private integer tile memo。
2. 热区：正式原生资格/不适用路径和保存重开/客户端扩大验证，不能仅修改boolean默认值。
3. 原生已快后：真正singleton `PalettedContainer.pack` 恒定成本路径、固定biome精确生成、light/客户端排队取证。

依据：[.5测量](UNIFORM_SECTION_2026-10-07.md)、[实际冷规划](BASIN_GEOMETRY_REUSE_2026-10-07.md)、[前轮证明成本调查](PROOF_COST_RESEARCH_2026-10-07.md)。本文只回读这些证据，不重新验证当时构建/部署。

## 为什么memo仍有真实机会

`MetreRegionalEnvironment.sample(x,z)` 对continuousFields调用`GeologicalEnvironment.at`，后者解析parent环境、`geology.sampleExposed`、岩性属性和history；当前memo只保留每线程最后一个坐标。完整扫描结束后的下一完整扫描不复用上一轮所有点。

同一`prepareDomain`包含hostPatch构建、adopt完整host核对、继承inspect、mountain/solid/lake替代inspect；每次`RegionalChecks.survey`又读共同环境。`sampleAtHeight`需要的inherited sample也重走该入口。这给同一512x512支持域内完全相同整数坐标提供重复纯函数复用机会。cache只是返回同样Sample，每一次检查仍执行。

不能保证这些机会占整个66秒大部分。构造物理候选、全域snow、history.column、湖闭合和共享parent图仍花CPU；只缓存`sample`不自动省这些。`climateAtHeight`的continuous路径直接读`climateAt`，不经过`sample`；完整rocks列也不经过它。最小实验刻意不扩大这两个缓存，以便归因。

`RegionalPlanningWork`全局worker最多4，但有`CallerRunsPolicy`，不能把“至多4个任务活跃”作为内存安全依据。另有region外层并发；缓存必须有实际全局byte准入，不以线程数估算代替。

源码：

- [MetreRegionalEnvironment.sample](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/MetreRegionalEnvironment.java:106>)
- [GeologicalEnvironment.at](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/geology/GeologicalEnvironment.java:29>)
- [RegionalChecks.survey](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/natural/RegionalChecks.java:88>)
- [RegionalPlanningWork](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/performance/RegionalPlanningWork.java:13>)

## 最小实现草图

暂用内部`PlanningIntegerFieldMemo`，不改变common environment指纹，不增加批准来源，不改变model ID。仅在`RegionalLakePlanSource.prepareDomain`使用try-with-resources开启domain scope，线程局部栈持有exact environment对象、seed/version fingerprint、整数bounds和私有cache。`close`恢复原scope并释放byte准入；异常/取消亦执行。不得把cache塞进最终Prepared、world持久化或live provider。

`MetreRegionalEnvironment.sample`保持原checkpoint、finite、support validation在缓存入口前，抽出原始求值函数；满足scope完全相同environment对象/指纹、整数坐标且在scope内时才缓存。其他情况执行原函数。命中也保留取消检查，不持批准锁等待/分配。

坐标key必须exact，不能用`floor`把x+.5合并。`-0.0`与`+0.0`在现有raw-bit memo是不同输入，最小版本让负零回退，不冒充它与整数0相同。非整数、越界、其他环境、不同datum/版本或前一scope全部回退。不能用接近整数的epsilon。

每64x64 tile存11个`double[]`与presence bitset（Sample现有11double字段），row-major明确绝对origin。 miss调用原函数一次，按原raw bits保存；hit重建相同Sample。不缓存异常/UNKNOWN，不将未填数组0当实际Sample，不改变每个候选完整survey。

该方案缓存的是已经求出的值，不是survey verdict，也不给世界写权限。sample仍纯函数的契约要由差分确认，不能将任意未来可变fields放入memo。首先只为当前已冻结连续地质环境启用；其他ContinuousFields默认回退。

不用LRU保留几个tile作为首版：完整raster下一遍很容易在容量不足时把上次末端tile逐个逐出，净命中近零。首版采用一次domain scope内懒分配、无淘汰；达到cap后未缓存点直接原函数。这样行为确定且容易计数，也不改变输出。

### 明确字节上限

- 64x64 tile有效数据`4096*11*8=360448`bytes，presence512bytes；不含数组头/对象头。
- 512x512共有64tile，裸数组约22.03125MiB，11数组/tile的头部和索引另计。512域建议cap **24MiB retained**，以保守数组/对象头估重逐分配准入，而不是事后检查。
- 全进程cap建议 **96MiB retained**，并计所有活跃region/domain scope；准入失败只回退原函数。不是每region96MiB。CallerRuns、retry、同时两region都不能突破。
- global scope申请/数组bytes的归还发生于scope实际close，不在cancel消息到达时抢先归还；running任务仍占槽。统计peak retained与allocated bytes/GC，24/96MiB为待调实验预算，不是实测RSS保证。
- cache成功只保留11double，不retain每点Sample对象；hit会新建Sample，仍可能有allocation成本。不能在未测之前认为它免GC。需要时才研究consumer读取primitive的后续方案。

domain scope只改善域内阶段重复。后面的final combined-flow inspect发生在domain worker结束后，首版不保留cache到那时，因此该段不受益。冲突重prepareDomain也是新scope重新首读，不伪装成全region一次求值。报告必须列出这些miss范围。

## 调用计数与基准计划

在QA开启时做低扰动、worker-local计数，结束再合并；不要给每列打System.nanoTime或原子计数。阶段CPU在整段范围计，Windows ThreadMXBean的粗粒度0不表示免费。异步worker的CPU必须单独计并求和，caller await不算独占CPU。

必须字段：

| 分类 | 记录 |
| --- | --- |
| 调用 | sample attempted、eligible整数、hit、miss、fallback(noninteger/negativeZero/foreign/outside/byteCap)、真实uncached calls |
| 昂贵叶 | GeologicalEnvironment.at、sampleExposed、history.sample、climateAt（只计现路径不缓存）、raw geology.column |
| survey | inherited/mountain/solid/lake/combined phases、完整visited列、inspect次数、CHECKS与最终audit身份 |
| 规划 | domain开始/结束、候选数、lake budget_changes、rebudget conflict/reprepare、准备/compile分开wall与各workerCPU |
| 缓存 | tile创建/slots命中、cap拒绝、peak retained/allocated、scope数/close/取消、hit重建Sample数 |
| 全链路 | wait、GC pause/allocated bytes、JFR所含窗口与JAR SHA，source Prepared hit与真正compile次数 |

已有`RegionalPlanningBenchmark`仅分prepare/compile/81snapshot/边界wall。新增计数不能把历史路径扩大为假proof吞吐。日志里旧`ahead8_at_40mps_budget_ms=3200`是历史诊断口径，用户现在速度33.5、view32；报告新实验应按当前验收配置，不引用3200ms当可接受cold latency。

### 唯一实验变量与差分

1. 同一二进制QA开关memo off/on；相同seed/profile/默认模块/thread/heap/JFR；冷JVM，交替顺序至少3轮。先取当前`.5` baseline，不拿旧66秒与本轮空载快测做因果比较。
2. 种子覆盖default四地质模式、含实际湖/combined flow，正负坐标、省界4096、domain512、发表2048x1024和Z=511/512。某场景未出现湖就明确未覆盖，不关闭默认模块强求速度。
3. 全Audit/verdict/reasons/checks、dry heights与hosts rawbits、material/water/source/controls/closure/event fingerprint、ordered candidate选择、world/contract/approval、snapshot每列全字段均exact equal。旧v2配方身份和批准身份必须不变。
4. 构造scope嵌套恢复、两环境同seed不同fields、负零/半格/nextUp整数、超界、cap拒绝、异常、取消/退出释放、CallerRuns并发计数等夹具；cap拒绝不得改结果或取消响应。
5. 成功闸门：总survey列数相同，真共同场调用明显减少；cold准备median CPU至少减少20%，P95 wall不退化，峰值retained<=96MiB、GC/tick不过预算。20%是是否值得继续的预设阈值，未实测。若cpu/缓存收益很小，停止该缓存方向，再分析各叶，不扩写庞大receipt架构。
6. 再做新完整chunk试验包含实际冷边界；最后真实客户端创建、32视距、33.5平飞/斜飞/转向、默认全部模块、每秒200目标250与帧/tick尾延迟验收。全部原地质/water检查、epoch与lease不因memo省略。

## 原生正式化与序列化怎样组合

### 原生：先证明资格，再解除实验门槛

当前入口严格检查exact Horn V4最终density、8192包络、cell4x8、STONE/WATER与sea=-1024、无aquifer/ore veins/blending/beardifier/debug、同profile及同bridge；实验明确开启时不支持会fail closed。当前`geolab.experimentalNativeFill`默认false。因此部署`.5`本身不等于获得31-33/s。

正式化最小路线是recipe capability契约和自动选择已认证适用路径，保留显式diagnostic override；不能将boolean true直接当产品发布。结构地形调整、混合router、第三方修改、旧存档blending等必须有受控退回vanilla+实际scientific FEATURES的正确性，或先期明确拒绝，不静默丢结构。

先补同包多模式/种子/边界/存档关闭重开，shader/Sodium及真实客户端加载，已有方块保护/实际核验/光照四maps；原生之所以快必须由APPLIED事件和QA计数证明，不凭配置。water/snow仍按审批FEATURES落块，不能把原生sea全局fluid当最终湖水。

这可以把适用默认路径从本批5.61转入31-33量级，但这是条件性的短批次比较，不是6倍可保证倍率，也不足200。根据33.1032，200/250还差约6.04/7.55倍，需要实测不断定位。

### 精确singleton pack是明确的新机会

本次直接读取本地`minecraft-patched-26.2.0.76-sources.jar`中`PalettedContainer`：

- `pack(strategy)`行227-246不区分zero-bit，先调用`reencodeContents`。
- `reencodeContents`行252-269分配`int[storage.getSize()]`、`storage.unpack`并遍历整个buffer；4096-block singleton也付这一遍，最后才得到empty disc values。
- `write(FriendlyByteBuf)`行173-181走`Data.write`；后者行334-337直接写bits、palette和raw longs，**不调用pack/reencode**。因此save/NBT pack优化不能直接宣称同样降低网络packet编码；客户端byte吞吐仍独立量测。

可实验：在容器原acquire/release内部、实际storage bits0且合法singleton时，取真实唯一palette值，按传入strategy求disc配置，返回与原算法完全相同单entry与Optional.empty及bits；不从生成器标记推断singleton，不cache mutable container旧pack结果，不对非zero存储使用maybeHas。

需要block/biome不同entryCount/strategy、AIR/实心/液体singleton、mixed原路、NBT语义与save-reopen、容器edit/resize并发锁、mod默认值/registrycodec差分。不要减少section数量或跳512高度包络，允许码流表现与原语义完全同等才发布。

额外核对`SerializableChunkData.copyOf`行383-392：`hasSection`仅检查sectionIndex在实际数组范围内，**没有hasOnlyAir过滤**；范围内AIR也复制section。`write`行484-489对非null section编码block_states和biomes。因此在正常light section范围覆盖存储数组时，不能指望AIR天然免NBT pack。

规模示例：若512section全singleton，单block-state pack重编码总分配约8MiB `int[]`/chunk（不含heads），200/s即约1.56GiB/s数组分配；这只是示例，不是实际生成保存速率。必须统计实际pack calls/bits0/entryCount/alloc、每个chunk被保存的频率和light范围。不能把512*4096直接当目前pack样本事实。

`.5` v3 JFR ZeroBitStorage.unpack43/512样本、pack11、SerializableChunkData.write16支持小实验，但没有完整stack说明所有unpack都来自pack。保存热区可能构成NOISE之后串行/worker压力；仅去pack不必然将33提升到200。最小配套计数：pack调用按entryCount/bits、实际buffer bytes、save queue age、exclusiveCPU、packet构造与压缩bytes独立计。

固定bare-rock biome的精确常量生成可减少512section*64旧查询，必须检查实际source固定/保存邻区语义与biomecodec，不对普通world套用。light当前37/512样本，不足以先重写lighting；接收->client chunk->light/mesh完成以及frame队列取证优先。

## 不能绕过的容量模型

持续完成率是冷证据、NOISE/FEATURES/lighting、save/network和客户端容量的瓶颈及突发队列共同结果，不是各优化倍率相乘。memo减少coldCPU/尾延迟；native让热区少重复material写；singleton pack少临时展开/保存开销。三者互补但仍可能被client和主线程卡住。

以整发表支持2097152列说明：它相当8192水平chunk的证据。200/250完整chunk/s最低需要51200/64000新列/s，但不得将一次批准8192列支持块当生成8192FULL。沿Z每1024m边界在33.5m/s约30.57s遇到一次，真实view/halo和斜向可能并发准备更多region；71.4s旧cold latency即使预取也危险。不能预生成航线或降低视距弥补。

达到200后仅200块/s的串行新块工作若占主线程一半，也最多2.5ms/块；250对应2ms。客户端同样要给渲染/输入留余量。默认启动、原生饱和短测、冷区首miss、持续client各自报告1/5/30秒滑窗产出和demand debt；测试停止后的排空时间应披露，不能靠累积巨大queue刷短时完成数。

## 当前未验证项与建议顺序

先做memo唯一变量的cold成本/等价实验；与此同时可以独立补原生资格与singleton pack differential，但不能同轮混成一次因果性能宣称。下一次完整链路保持同包原生on/off、冷边界与真实client分别给出数据。

本文没有新CPU/命中率/实际pack频次/packetbytes/客户端试验；仅证实代码入口和既有证据口径。24/96MiB、20%及后续收益都是实验设计参数。200-250、真实GUI首次创建<=60s和全部地形反馈仍未通过。
