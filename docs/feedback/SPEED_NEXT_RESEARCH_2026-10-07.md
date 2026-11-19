# playtest.5 后续速度研究：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：终端子代理只读研究。唯一新增文件为本文；未修改产品、构建、部署、启动游戏或访问用户存档。依据冻结的 `.5` 证据与阅读时源码；主代理正在修改产品，因此当前源码不能冒充冻结 `.5` 的全部代码。目标不变：8192 高度、32 视距、33.5 m/s、新区块完整生成与光照、至少 200/s，目标 250/s，同时解决真实首次创建和客户端卡顿。

## 结论与排序

**现在仍不能承诺 200-250/s。** `.5` 同二进制短批次的新岩石 v3：原生关闭 5.6096/s，显式原生 33.1032/s。实验原生相对关闭路径本轮约 5.90 倍，但还需要约 6.04-7.55 倍才能达目标；默认关闭路径则差约 35.65-44.57 倍。这些不是稳定倍率或飞行能力。

优先级应从“写块更快”转向 **不让已经压缩的内容在后续阶段反复展开，同时减掉冷规划重复求值，并查明光照串行队列与客户端反馈的限制**。单独继续微调 NOISE 不足以合理解释剩余六倍差距。默认湖盆仅一轮，本文不再将几何复用列为默认加速方案。

| 顺序 | 下一方案 | 证据 / 可行性 | 预计收益边界 |
| --- | --- | --- | --- |
| 0 | 将已验证原生能力做成明确保存的兼容选择，完成保存重开/编辑/结构兼容验收 | `.5` 同二进制完整目标差异最大；当前源码已有 worldChoice 接线，可能由主代理推进 | 让用户能够真正使用已测路径；不是新增算法收益，也不等于自动达到 33/s |
| 1 | 精确 singleton pack + mixed palette 映射缓存 | 最新 JFR 的两大叶热点实际都在后台 NBT 保存，不是地质或网络解码；引擎切入点窄 | 明确消除大数组/重复 palette 查找；端到端倍率须测，不能称六倍 |
| 2 | 冷规划 exact integer control tile + 不可变事实 DAG | host 创建、adopt、调查、气候/材料反复调用同一场；最新冷边界约 71 秒 | 可能大幅降低冷区等待；重复率与 CPU 权重尚未测，不能报倍数 |
| 3 | 光照源 full-section 批量赋值、边界事件仍精确 | 当前 sources 每 voxel 查 DataLayer、写 nibble、标记邻 section；串行 light executor 已取证 | 降低关键串行服务时间的潜力大于其全机样本占比所暗示；先测独占 CPU/队列 |
| 4 | 固定 biome 的精确常量填充 + NOISE 区间事件扫描 | 每块 512 section；现均按 64 biome 点、256 列逐 section 分类 | 小而可靠的补充；最新分别仅 6、15 个叶样本，不宜当主方案 |
| 5 | 渲染/接包沿用稀疏证据、保持完整世界和编辑语义 | 客户端批次反馈公式与 8192 高度的 section 网格已有源码证据；Sodium 实际路径未测 | 独立客户端门槛，不可用 server-ready 代替，也不可用 LOD 偷换 32 区块内容 |

排序 1 是最适合立刻做单因素差分的窄实验；排序 2 和 3 是值得并行研究但分别测量的原理级工作。改变线程数、延迟保存、把实验默认打开不能与这些实验混在一起归因。

## 一、最新证据改变了什么

冻结产品 SHA-256：`153138cfaf30c70012359313c6e703a6bfa72ae1d2f93996d82c3ee3f8f66fc6`。本次依据 `UNIFORM_SECTION_2026-10-07.md` 与 `evidence/P0-20261007/uniform-section/` 的结果/JFR摘要：

- v3 原生：128 新目标、3866.6996 ms、33.1032/s，tick P95=67.4456 ms，max=120.7093 ms。
- v2 原生：31.0882/s，128/128 最终方块及四高度图 hash 与基线一致。
- v3 原生关闭：5.6096/s，与 v3 原生的最终内容 hash 相同。
- 128 目标带出 308 次 NOISE、240 次 FEATURES、180 次 LIGHT 完成事件。NOISE/目标约 2.406，LIGHT/目标约 1.406，但这是有限矩形的邻区开销，不是恒定放大率；有在途依赖在计时后完成。
- 原生 v3 的 512 个执行样本：NOISE 39、FEATURES 28、LIGHT 37、区域场 29、其他 379。剩余瓶颈不能继续按旧的逐 voxel 写/验占比估计。
- 大部分目标首次 ready 约 3.32-3.82 秒，集中在批次尾部；这支持调查流水线/光照排队，但不证明只有某个阶段负责。

新增取证：只读现有 `throughput.jfr` 的栈，`LinearPalette.valueFor -> reencodeContents -> pack -> SerializableChunkData.write:488 -> CompletableFuture.AsyncSupply`；`ZeroBitStorage.unpack` 也是这条链。前者 53、后者 43 个叶样本与既有摘要一致。`SerializableChunkData.java:488` 存 block_states，489 才是 biomes，所以这两热点不是“固定 biome 查询”或“客户端网络包”。本次按 14:08:13-16 秒粗窗口查看栈用于定位调用者，正式总数沿用已归档精确窗口摘要，不另发新的基准数值。

本地 26.2 引擎源码确认 `ChunkMap.save:772` 将 `data::write` 放到 `Util.backgroundExecutor()`。它与生成、light 的后台工作竞争资源；优化保存可以帮助生成，但 **关掉保存或把积压移到测量窗口后不算解决**。需记录停止需求后的排空时间与保存债务。

条件性成本警告：仅把上述 96/512=18.75% 叶样本当成可加成本、全部免费，Amdahl 算例也只有约 1.23 倍、33.1 变 40.7/s。并行 critical path 不满足该简单假设，这不是硬上限；它只说明“修两个 pack 热点就达到 200”的承诺没有依据。

## 二、方案1：精确保存快路，不把 singleton 重新展开

本地 `PalettedContainer.java:227-269` 在 acquire/release 之间总是分配 `int[storage.getSize()]`，调用 unpack，逐 ID 重新编码，再决定是否需要磁盘 bits。即使真实 bits=0，最终输出只有一个 palette 项和空的 LongStream，这个数组/扫描仍发生。

### 1A：真实零位存储的 O(1) pack

在引擎原锁内读取实际 Data、确认 bits=0，按当前 Strategy/codec 规则返回同一个 value 的单项 entries、相同 bitsOnDisc 与空 values。不能依赖 generator 的 uniform 标记，也不能对非零位但“貌似统一”的容器直接通过。普通世界可先保留原入口，仅科学精确适用容器启用。

`SerializableChunkData.copyOf:383-392` 对高度范围内所有 512 个真实 section 都复制，而不是只保存地表；AIR 的单值 block palette 同样进入 pack。一次完整保存的 block ID 临时数组合计 `512*4096*4=8 MiB`，biome ID 数组另约 128 KiB。若每个新块恰保存一次，200/250 块每秒分别意味着仅 block buffer 约 1.56/1.95 GiB/s 临时分配。这是当前源码的条件算例，不是已测分配率；保存次数、实际零位占比、GC 与后台债务必须取证。

### 1B：mixed 的 first-seen ID 映射

`reencodeContents` 目前只缓存上一 ID；交替岩性或列边界重复 ID 会再次 `oldPalette.valueFor` 和 `newPalette.idFor`。可用有界 `oldId -> newId` 表，仍按原 voxel 顺序第一次见到某 ID 时插入新 palette，此后复用映射。不能按 old palette 顺序预注册，否则会改变磁盘 palette/ID 顺序；也不能把未使用的 AIR 留到输出中。未知/非法 ID 保持原错误语义，global palette 或非内建实现先 fallback。

这仍需 O(N) 读/重编码，但昂贵映射次数降到实际不同 ID 数 K，而不是连续 run 数。先不引入共享 live palette 或跨 mutation 缓存，避免编辑后输出陈旧数据。缓存 PackedData 的 LongStream 会有一次消费/生命周期风险；此轮应直接返回新结果，不做这种缓存。

### 可证伪实验 A

只改 1A，mixed 暂时原路。真实引擎 fixture：AIR、全部 NoiseMaterial、单一自定义岩石、biome、同 value 但带 unused entries 的非零位容器、空缺/错误 ID、负 section、锁重入及释放后再次 acquire。比较 PackedData entries 顺序、bits、values、codec/NBT 结果和保存重开 BlockState/biome/light/四高度图。

然后同 `.5` 口径交替 baseline/candidate，至少三个独立 JVM/新 trial，保持模型/原生开关/线程/堆不变。QA记录：pack 调用数、bits=0 命中、所避免 int[] 字节、NBT CPU、alloc/GC、后台队列、完整 ready/s、tick 尾部和停注后的保存排空。负载包括 seed73 的简单区和地质复杂区。

若 zero 命中高却总体 CPU/吞吐没有稳定改变，说明它不是 critical path 或保存争用不是主限制；保留窄收益，不扩写缓存体系。若只是 ready 变快但写盘债务持续上涨，同样不通过。1A 通过后单独试 1B，不能把两者和调线程叠加成一个不可归因结果。

## 三、方案2：冷规划的 exact tile 与证明依赖 DAG

冷区与暖区必须分开：最新湖盆报告显示 prepare=66.283 秒、冷边界=71.400 秒，15 条预算诊断均只有一轮，湖盆复用没有省搜索。较早四种子规划矩阵约 24-34 秒，与新轮机器状态/二进制不同，不能声称退化来自复用。所有这些均非真实 GUI 创建秒数。

71.4 秒内玩家以33.5 m/s 可前进约2392格；仅提前8区块约3.82秒明显不够。发表区域为2048x1024，不是一个512物理domain；不能把256/512窗口缩小并丢掉共同父水文、物源和完整支持。预取只隐藏延迟，不降低CPU需求，无法解决持续进入冷区域的积压。

具体重复读点：

- `MetreRegionalEnvironment.hostPatch:158-160` 逐列 height，随后 `adopt:171-175` 又逐列精确核对 height。
- `sampleAtHeight:125-129` 先 sample，再调用 climateAt；`RegionalAlpineEnvironment` 未重写 climateAt，所以默认又调用完整 at。
- `NaturalTerrainField.at` 的每次 sampleControls 重做 site 几何、Math.hypot、12 个分量，residual 另扫描同类邻域；现 site cache 只避免建 Site，不缓存某坐标最终 Control。
- `survey/RegionalChecks/witness/compile` 的同不可变输入事实仍可重复查询。这不授权删掉 checker。

原理级方案：将整型 `(x,z)` 的原精确 Control/标量冻结到小 tile，按完整 field fingerprint、seed、版本、坐标绑定。查询仍执行取消/支持/所有权检查，非整数、半格地质、不同 process bed 或环境走原逻辑。不插值、不降采样、不用近似 hypot、不改变加法顺序。跨域共享只允许已证明同一个绝对不可变场；RegionalAlpineEnvironment 的 drainage fingerprint 等完整依赖必须加入，不能只拿 seed 做 key。

先缓存最底层纯 NaturalTerrainField.at，或完整 RegionalAlpineEnvironment.at 中经审查的不可变结果；不要缓存随 y/暴露状态变化的 material sample。用 typed primitive arrays 与 byte-bounded eviction，避免每格 HashMap 对象。12 double 的一张512x512全图仅原始载荷就24MiB，多域并发容易逼近数百MiB；先用64x64 tile约384KiB载荷，测真正工作集，不无界保留整世界。

更进一步把原推测报告的 DAG 落在 **“相同坐标/相同依赖的事实只精确求值一次”**，而不是再花心思预测盆地：ControlProof、HostIdentity、Dry/Material/Climate 事实互相引用，water变化只使依赖water的消费者失效。缓存纯事实不是批准，旧epoch/provider/write lease不能继承。取消checkpoint不能被高速缓存绕过。

可证伪实验 B：仅 QA 计数每种字段调用与唯一整型坐标数、各消费者、独占 CPU和heap；先不改产品。若 `calls/unique` 近1 或这些方法不足冷 CPU 的重要比例，否定“大 memo 能救冷区”。确认重复后做 byte-bounded exact tile 单因素实验，四种子、正负坐标/发表边界/省界、禁用/清空/随机淘汰、并发取消。所有 Control raw bits、recipe/approval/checksum、候选顺序和完整父收据与原路相同，才可以复用。

另一个更小特化：`NaturalTerrainField.sample/residualField` 为 height-only 也算导数；可把不被使用的导数累加移到 gradient 路径，value 的 site 顺序/weighted/sum不变。先确认热点和 JIT是否已消除，别把源码上少几行乘法当实测收益。

## 四、方案3：光照的写入范围与传播边界分离

这是比“多加 worker”更有原则的实时方案，但风险高于 pack。

`ThreadedLevelLightEngine:178-203` 用一个 consecutiveExecutor 排入 runUpdate，再 PRE_UPDATE、runLightUpdates、POST_UPDATE；LIGHT future平均79ms、INITIALIZE_LIGHT平均38.6ms **包含等待**，不是每块CPU。一个串行光照线程占全机样本小，仍可能决定吞吐和首次ready。先测每任务独占CPU、排队、runUpdate批次、来源扫描/传播量，再决定优化比重。

`ScientificSkyLightPipeline.sources:60-110` 对真实存储中的每个source voxel构造node，查layer、setSky，并维护传播方向。`ScientificSkyLightStorageMixin.setSky:56-67` 每次又求可写DataLayer并将邻section加入affected集合。已经有 enable/fillSkyIfEmpty，但 source pass依旧做每格写入与标记。

最窄改法：仅对**实际同一 layer 的整个 section 全属于source区**（256列lowest均不高于section底、layer存在）时，按DataLayer原写语义一次填15，affected邻section集合做等价union一次；传播队列仍按原 section/z/x/y顺序保留精确 DOWN/水平条件。完整section赋值由O(4096次map/nibble/affected维护)变为一次layer操作，queue事件按实际边界条件生成。部分section、屋顶/洞、动态检查仍原路。

不能退回早先“碰到15就停”的maintainColumn shortcut；代码注释已说明它丢失预置屋顶旁的横向入光。也不能凭heightfield猜掉所有天空队列，不能省掉非空section登记。DataLayer copy-on-write、可见/更新map交换、边界dirty标记和缺失层语义必须相同；可能需要保留原queue顺序，不能先随意并行整个光照图。

可证伪实验 C：QA比较原/候选在空柱、水平地表、相邻高山、预置屋顶/悬空桥、缺失layer中间gap、负Y、跨chunk/section、加入/移除遮挡、启停光照、保存重开后每个light nibble与传播完成状态。统计完整source section命中、setSky/affected操作数、光照独占CPU和排队P99。若命中低或CPU不降，则不要以“光照future等79ms”为由继续大改。

若仍查出真正串行服务时间超过5ms/最终新块（还要计邻区与玩家任务），200/s就不可能由仅新增NOISE worker补足。并行光照域需要明确跨域依赖/合并屏障，属于更高风险独立架构实验，不应现在直接替换引擎。

## 五、补充特化与客户端门槛

固定biome：本地 `ChunkAccess.fillBiomesFromNoise:455-465` 遍历512 section，`LevelChunkSection:197-209` 每section64次查询/写。只有真实固定source且不会被resolver/结构/混合源改变时，才可用同Holder单值容器赋值。200/250块每秒对应655万/819万次查询，未计邻区；这是操作量，不是该热点已占多数CPU。

NOISE分类：`NativeNoiseSectionPlan` 构造目前512 section逐一检查256列，约131072次 interval检查/块。可按每列run的section边界事件更新覆盖材质计数，只有边界section逐列精确验证，非边界section按全256列cover证明同值。这是 exact sweep，而不是copy中心列；复杂history仍原路。最新15样本，先测分类CPU再做。

**新增客户端反馈预算证据**：本地 `ChunkBatchSizeCalculator.getDesiredChunksPerTick` 返回 `7,000,000 / aggregatedNanosPerChunk`。对按quota发送的非memory连接，在20TPS、稳定足量需求下，接入200/250块每秒需要反馈平均达到10/12.5块每tick，即该wall计时平均约不高于0.70/0.56ms每块。初始aggregated=2ms会请求3.5块/tick，但它自适应，不是恒定70/s上限。该wall批次计时包含批次到达间隔/主线程处理等，不等于独占mesh CPU；memory连接的发送分支另见下一段。

`PlayerChunkSender` 对正常非memory连接按quota选择，客户端反馈被clamp到0.01..64块/tick；200/250本身并未超过该源码上界。不要盲目提高发送配额或取消ACK保护。其memoryConnection分支可以收集所有pending，不一定受正常单批quota截断，本机集成服务端反而可能产生大批接入突发，必须实际测连接类型。

包路径与NBT分开：`ClientboundLevelChunkPacketData` 网络发送调用section.write，而上述ZeroBitStorage.unpack热点在NBT pack，所以“修pack”不自动修client packet。必须测packet构造/压缩/分片bytes、client接收->chunk安装->light->mesh、batch反馈、帧P95/P99和可见完成延迟。

客户端压缩/稀疏原则：对没有可见面且被**实际内容与邻居**证明完全遮挡的内部solid section，以及实际AIR section，保持完整BlockState/碰撞/查询/编辑语义，但不为其反复建立无用渲染工作。不是减少视距、降低高度或用LOD替代真实区块。打开洞/放灯/改块后必须通过原dirty与邻区依赖恢复工作，不能用永久生成标记隐藏后来的编辑。

原版 `RotatingSectionStorage` 构造为 `(2r+1)^2 * (maxY-minY+1)`；若实际renderer传入32半径和512高度，会创建2163200个Node/Value。**用户装有Sodium/Iris，本文未启动客户端，没有证明该原版网格是实际瓶颈**。先核对生效渲染器/垂直工作集/内存，不直接修改它或假定两百万mesh正在渲染。

## 六、真正冲击目标的测量闭环

1. 每轮只改一个假设，产品SHA、模型、原生实际应用、线程、堆和负载记录齐全；至少baseline/candidate交替三轮，多种子/复杂地史。NOISE、proof或NBT微基准不能替代完整吞吐。
2. 冷规划按未准备域单列：按钮->可控制、按钮->完整32视野、区域首次prepare/approve、CPU、取消、peak heap、边界最长停顿。不能只用51-53秒mod加载至QA起点通过60秒GUI创建。
3. 流式新需求持续至少跨多次2048x1024发表边界，轴向/斜向/转弯，保持用户simulation-distance=12。记1/5/30秒ready产出、demand debt、后台保存/规划/光照债务，停注后测排空，不能只看128块末批平均。
4. 暖区和冷区分别归因；实际飞行轴向只产生约136/s需求，无洞不证明容量200。能力饱和QA与真实玩家33.5m/s飞行验收分别保留，同时记录实际客户端可见/碰撞与帧时间。
5. 判定失败的条件明确：内容或科学见证变了、缓存跨错依赖、旧epoch放行、tick/帧尾部恶化、队列长期上涨、只延迟保存、客户端未可见，均不能宣布达标。

核心路线不是寻找一个神奇六倍按钮，而是对 **field/proof -> frozen intervals -> section storage -> light boundaries -> NBT/packet -> client render** 全链路使用各自能验证的紧凑表示，只有真实边界或变化处展开精确工作。既有推测解码类比在这里仍是“便宜提议/精确核验/失效闭包”，概率接受与近似世界不适用。每一项都允许被上述实验否定；目前只有候选方案，没有200/s实现证据。

## 取证与限制

- 只读上述反馈文档、归档JSON、QA源码、产品源码和本地 `minecraft-patched-26.2.0.76-sources.jar`；只读取隔离QA的现有JFR，没有新运行基准或访问用户世界。
- JFR一次尝试 `print --json | Out-String | ConvertFrom-Json` 失败，输出为 `Out-String: Insufficient memory to continue the execution of the program.`；未改JVM/系统配置，未把失败当取证成功。改为流式文本逐事件仅保留目标栈，随后读取成功，shell会话已结束。该失败反映研究脚本把完整JFR文本聚合到内存，不证明产品发生OOM。
- 所有量化倍率、分配量、反馈阈值均为基于列明证据的条件计算；没有测得新的运行速度、缓存命中或客户端成本。本文未浏览外部网页，工程API依据本地实际26.2源码，不拿其他Minecraft版本当实际签名。
- 记忆注册表对GeoLab/Scientific Terrain检索无命中；未据旧记忆推断仓库事实。
