# P0 独立性能方案调查：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

角色：仅阅读代码、已有日志和 JFR 摘要，独立提出方案。未改产品代码、未运行新构建或性能试验、未部署、未访问用户存档。下面的预期收益是待证伪的假设，不是已经实现的吞吐保证。

## 结论先行

**目前不能承诺达成 200-250 完整新区块/秒。** 默认最终候选短批次为 4.958/秒，需要约 40.3-50.4 倍；早期实验原生快照为 13.812/秒，仍需 14.5-18.1 倍。不要把两者的不同二进制结果混为一次测量。

最值得试的不是继续微调噪声参数，而是改变“深部岩体逐方块写入，再逐方块读回来校验”的实现复杂度，同时保留实际数据校验。推荐三条并行技术线：

1. 原生 NOISE 的区间驱动、统一 section 与一次性混合调色板构造，加上 FEATURES 的 section 级真实内容校验。
2. 冷规划的重复全域扫描、重复审批前编译、snapshot 重建与边界阻塞调查。
3. 真正客户端的发送限速、512-section 解码/光照/建网格和串行 tick 成本调查。服务端 ready-to-send 不等于玩家看见。

优先证明第一条的机会大小，再决定是否进行高风险引擎存储扩展。没有统一 section 的实测占比，不应先设计大型抽象。

## 已核对的事实与证据边界

- 阅读了 `CHUNK_THROUGHPUT_2026-10-07.md`、归档的原生/基线 JFR 摘要和最终默认试验日志。
- 最终默认候选 `0dcc6943...`：128 个目标在 25.8160696 秒可发送，4.958152/秒；其短测 tick P95=1.8311 ms。实际完成指纹比较已由原调查记录，不在本报告重新运行。
- 原生短测 `6cd7a4c9...`：128 个目标在 9.2674537 秒可发送，13.811777/秒；tick P95=50.418 ms。它不是最终二进制的原生复测，且没有客户端。
- 原生 JFR 区间 1695 个执行样本：NOISE=837、FEATURES=336、LIGHT=35、区域采样=57、other=430。主要叶方法样本为原生写循环 495、`validateNativeGeology` 275、`LevelChunkSection.setBlockState` 111、调色板 `copyFrom` 104、`HashMapPalette.idFor` 72。
- 已有试验是批准好的首个区域中的正坐标小批次，没有覆盖首次冷区域边界。308 个 NOISE、240 个 FEATURES 等邻区工作不能当作 128 个目标的纯净成本。
- 环境变量显示 32 个逻辑处理器，JFR 也出现 Worker-Main-1..31。物理核心、CPU 型号、可用内存查询遭到 `Get-CimInstance` 拒绝访问，本报告不猜测其值。没有隔离同机其他负载。
- 原始 future 时长包括排队/依赖等待，执行样本也不是精确 CPU 时间或 wall-time 占比。不能据此直接算出单核耗时或证明加线程会快。

### 一个重要的目标修正

以半径 32 的保守方形边界作几何估计，宽度为 65 个区块：沿轴向飞行需求约 `65 * 33.5 / 16 = 136.09` 新区块/秒；同速斜向约 `65 * 33.5 * sqrt(2) / 16 = 192.47`。这不是实际引擎 tracking-view 计数，最终应从真实可见集合求差。

因此 135 只是轴向近似，200 对斜向并没有大余量。250 的目标有现实意义，不能只做沿 X 方向试验。转向、视距边缘、邻区依赖还会形成突发需求。

同样的方形初始视野上界是 4225 个区块。即使持续 200/秒，纯区块就需要 21.125 秒；250/秒为 16.9 秒，尚未计规划、客户端处理和资源加载。60 秒初次世界门槛必须明确定义是否包含初始整个 32 视野完成，分别记录按钮到可控制和按钮到全视野可见。

## 成本模型：必须达到哪个数量级

设一个新区块已批准岩体平均深度为 D 格。现实现 NOISE 与 FEATURES 地质验证各自至少访问约 `256 * D` 个 voxel。D=3000 的示例意味着一次遍历 768000 个 voxel，200/秒时单遍 1.536 亿次，250/秒时单遍 1.92 亿次；读写两遍还没有算沉积、水、引擎邻区。

这里 D=3000 **是示例，不是本次实测深度**。世界完整包络为 8192，高空 AIR 已有精确跳过，不能再靠削减高度解决。应实测平均已占 section 数 S、真正统一 section 数 U 和岩性区间数 K。

- 当前原生路径数量级约 `O(4096*S + 256*K 的反复二分开销)`，每 voxel 有调色板和计数维护。
- 理想统一 section 路径约 `O(256*S + 4096*(S-U))`，先用区间证明每列的 section 状态，再为非统一 section 构造存储。可进一步用区间边界 sweep 降低 `256*S` 的查找项。
- 地质实际检查由 `O(256*D)` 世界访问变成每 section 一次直接扫描，统一真实 palette 的检查可为常数级；混合 section 仍检查实际内容。
- 若 S=200、U/S=95%，按上述粗模型 voxel 工作约降低 9 倍；若 U/S=80%，只有约 4 倍。分类、锁、计数、边界与客户端会降低端到端收益。这是第一项要测的分布，不是可承诺的倍率。

条件性的 Amdahl 警告：原生 JFR 的 NOISE+FEATURES 样本比例约 69.2%。**如果**它代表可串行累加的成本权重，即使两者全部免费，其余成本也只允许约 3.25 倍、约 44.8/秒。现实并行阶段不满足该严格假设，因此这不是上限证明；它说明仅修这两项而不复测新瓶颈，不能合理宣称会从 13.8 跳到 200。

硬预算：若服务端主线程留一半时间给玩家、实体、网络等，200/秒的新区块串行工作预算约 2.5 ms/块，250/秒约 2 ms/块。若给客户端渲染留一半主线程时间，客户端主线程接入预算同样是这个量级，不能靠后台更快填块掩盖。

## 排序后的可执行方案

| 优先级 | 方案 | 主要收益来源 | 兼容性与不确定性 |
| --- | --- | --- | --- |
| P0-A | 实测统一 section 分布并实现最窄 uniform 快路径 | 消除深部 4096 次写、palette 扩容、逐 voxel 计数 | 可做 v2 内容等价优化；实际 U/S 尚未知 |
| P0-B | 区间 sweep + 预解析 BlockState + 混合 palette 一次构造 | 消除每 voxel `rockAt`、proxy/axis 映射、反复 `idFor`/copyFrom | 可做 v2 等价优化；需精确 MC26.2 存储实现与锁契约 |
| P0-C | 实际 section 级地质验证与批量补写 | 消除 FEATURES 深部 `WorldGenLevel.getBlockState` 重复查询 | 不得用 NOISE 回执代替读实际状态；v2 等价优化 |
| P0-D | 冷规划调用计数、重复扫描和 snapshot 生命周期 | 创建/跨区卡顿；减少重复 geology/seasonal 计算 | 先取证再调预算；保持 v2 区域、候选顺序和结果 |
| P0-E | 真实客户端流式测试与发送/接入成本 | 捕获 ready-to-send 以后的目标失败 | 不动用户游戏；另建受控客户端或经授权实测 |
| P1 | 固定生物群系生成与常量 codec 的精确 fast-path | 512 个 section 的 BIOMES、保存、网络成本 | 仅固定 source、保存内容完全相同；普通世界不影响 |
| P2 | 独立 v3 的分层证据/紧凑存储架构 | 必要时解决仍差一个数量级的问题 | 必须新模型身份、独立批准和迁移策略；高风险 |

### P0-A：先做统一 section，避免过早重写整个填充器

代码：`ScientificNativeChunkFill.java:130` 的 `writeHeightfield`、`:219` 的 `beginSection`、`:244` 的每 voxel `setBlockState`；`NativeMetreColumnSource.java:105` 的 `rockAt`。

做法：

1. 从已冻结的 256 列岩性/占据区间导出 section 计划，区分 exact AIR、统一非 AIR、混合边界。不能由“近似平地”“深部大概是石头”推断统一。
2. 最初快路径仅处理 NOISE 中完全非 AIR、256 列 16 层均同一个精确 BlockState 的 section；AIR 仍不写，其他 section 保留旧路径。沉积/雪占位和海平面语义必须与旧 NOISE 相同。
3. 统一路径保留 section palette 的线程锁、chunk 存储 owner permit、root/child 写 lease、同一包络、准确四种 block/fluid/ticking 计数和最高写入高度。已有块处理要按现有 NOISE 语义，绝不能把含 AIR 的 section 整段替换掉结构。
4. 优先研究同一 `PalettedContainer` 内的受控 Data 替换或引擎级 exact fill helper。**不要**在 `doFill` 中随便替换 `LevelChunkSection` 对象：引擎已经 acquire 旧 section，最后 release 的对象必须一致。也不要调用会再次 acquire 的 `read` 来绕过当前锁。

本地 MC26.2 源确认：`LevelChunkSection.states` 是 final；`setBlockState(...,false)` 仍做 old/new 状态计数；`PalettedContainer` singleton 使用 `ZeroBitStorage`，`onResize` 会对整个旧 storage 做 `copyFrom`。uniform 初值若能直接设为最终岩体，避免 AIR -> 非 AIR 的两值 palette，可同时减少写 CPU 和驻留内存。

**先让统一岩体一项跑起来。** 混合 palette 如 API/锁接入很难，可先保持逐 voxel 混合写，获得最窄可检验收益，再决定后续复杂度。

### P0-B：没有 uniform 也应消除每 voxel 解释

当前 `writeHeightfield` 内部每个 y 都调用 `c.rockAt(y)` 二分并映射材料；`ChunkSectionWriter.write` 每 voxel switch 成 BlockState，玄武岩还有 axis setValue。预解析每个 RockInterval 的最终 BlockState、使用递减 Y 的 interval cursor，保持完全相同 y 边界和顺序。

更强方案是在锁外构造 exact section palette entries 和 packed IDs，锁内检查当前批准/已有数据并提交。palette capacity 一次确定，避免 0->4->5 等扩容复制。混合 section 总仍是 4096 个 ID，但可以去掉 4096 次 HashMap/LinearPalette idFor、流体取值与计数修正，把 state 计数从构造统计一次提交。

不能改动相等判断、NeoForge 对 `isEmpty` 与 `isAir` 的区别、block/fluid ticking 计数、持有的 section 对象或全局 palette state IDs；不能复用可变 palette 对象到多个 section。最终 palette 编码字节允许不同，但解码后的每个方块/生物群系必须一致。

### P0-C：校验真实内容，不再绕 `WorldGenLevel` 每 voxel 查 chunk

代码：`AlpineSurfaceFeature.java:116` 的 `placeNativeMaterials`、`:183` 的 `validateNativeGeology`。目前每列每个岩性区间逐 y 调 `level.getBlockState`，即使原生 NOISE 已经完全写好，FEATURES 仍读深部每个 voxel 一遍。

1. 在 FEATURES 的原有实际 chunk/世界语义下取本 chunk section，按 section 处理；只读实际 palette/storage，不读回先前的预期回执冒充实际数据。
2. 若 section 实际是单值，且本 section 所有待验收岩性位置的预期同一 state，则精确检查一次。实际全 STONE 则标记相应位置需要补写，其他状态则按当前冲突规则拒绝。section 有历史未用 palette 条目时不能仅靠 `maybeHas` 宣告内容相同。
3. 混合 section 解包一次到复用的 4096-ID buffer，对批准区间的实际坐标逐个精确比较；不要采样检查，不要忽略任一编辑。以 chunk-scoped 有界位图表示需补写位置，避免一列某一格不同就把整列的所有深部区间重走。
4. 将补写同样 section 批处理，保持原本的完全预检查发生于材质 mutation 之前。避免边扫描边写导致迟发现冲突时留下新的部分 mutation。

已有短测的 275/1695 叶样本说明这值得优先，不能从该比例保证端到端少 16.2%。原生 NOISE 与 FEATURES 是否有其他 mod 写入的窗口，必须通过真实 conflict 用例测，不能把已持 lease 的历史校验视作永远有效。

### P0-D：首次创建和冷边界不能靠首区域热测证明

证据：最终日志在 `No existing world data` 10:39:45.004 到 recipes loaded 10:40:12.369 之间约 27.4 秒，选择 spawn 到 ready 又约 28.2 秒；mod-load 到 probe-start 为 57.832 秒。前一个长区间的日志无法分解科学规划/资源加载比例，spawn 等待也包含同步规划和 NOISE，不应误称全部是噪声。

重点调查项：

- `ScientificSpatialPublicationFactory.java:107` 首次批准会调用 `preparePublication`，`:create` 又经 `compilePublication` 调 `preparePublication`。`ScientificPublicationBootstrap.java:52` 再调用 `frozen.compile`；`SpatialMetrePlanCompiler.java:310` 完整扫描每个候选表面。source `Prepared` 已缓存不代表 compilation 也缓存。先记实际次数/耗时，才判断重复工作的量。可缓存纯不可变 compilation/proof 结果，实际 provider、world identity、lifecycle、epoch 和批准读/写检查仍重新绑定，不可让上一世界的 live provider 泄漏到本世界。
- `RegionalChecks.java:88` 的 survey 每候选全域扫描且重复 sample、finalSurface/mineralSurface。`RegionalLakePlanSource` 的多 proposal/闭合/最终河流组合会再次 inspect。将纯几何与条件 survey 分解成精确不可变 receipt，以实际几何、环境、材料、water、drainage、控制与版本全部身份为 key。新候选若只换 water，不能复用依赖 water 的季节/液相结论；公共干面事实可复用。不得删任何检查。
- 主发表区域仍为 `[-1024,1024) x [-512,512)`、2048x1024，即 2097152 列。materials-v2 实际含八个完整 512x512 物理 domain；512 不是整个发表区域的尺寸。对 full view 近原点，正 Z 外沿/NOISE +1 halo 已可能触发 `z>=512` 的冷区域，而现 128 目标在 z=128..255 没覆盖。
- `NativeMetreColumnSource.java:130` chunk cache 只有 8 MiB 且 256 条上限。snapshot 估重包括每列 128 字节、interval/deposit/rock/seasonal；256 条不是实际能保留 256 个。需记录 hit/miss、eviction、单 snapshot bytes 和同坐标构建次数。可能在 308 个在途 NOISE 到 FEATURES 之间反复丢失再构建，是否严重目前未证实。
- `ScientificGenerationBridge.java:214` 首区域的 `chunkSnapshotAsync` 在返回 completedFuture 之前同步建 snapshot；名字不代表后台执行。测调用线程/CPU，再决定转入有界执行器，不能只是增加 futures。
- 原生路径不使用插值，却仍经 `prepareNoiseSnapshots` 要求本块和正 X/Z 的四个 snapshot。能力验证提前做完整后，可以创建独立 exact-native preparation scope，只准备必要 snapshot。连续矩形共享 halo 时不是四倍收益，16x8 目标自身需要的 halo 独特坐标是17x9=153而非512；其价值可能在避免无意义的冷边界 region 准备。vanilla 插值路径仍保留四 halo、混合路由仍 fail closed。
- 若 cache 重建实证成立，可保持 NOISE->FEATURES 的短期、字节有界生命周期引用，或按测得工作集调整预算；在 FEATURES/失败/cancel 清理。每次消费仍验证 root/child epoch。不要无界保留 4225 个完整 geology snapshot。

### 冷规划并行与预取：只能辅助，不能当达标

现有 outer region executor=2、physical-domain worker最多4；MC已有大量 worker。直接再加线程会和客户端/存储争 CPU，不是独立容量。方案应测 2/4/6 worker 的总 CPU、峰值 heap、主线程 stall、取消和 deterministic fingerprint，再选生产预算。保持 domain 收据在既定顺序提交以及冲突后原顺序 re-evaluate，不能让并行完成顺序改变水量归属或 v2 结果。

在玩家视野外按速度/方向准备**证据**，不生成航线区块，这种受限 prefetch 允许改善区域 latency；但需要先降低区域总 CPU。若冷区域准备 P99 为 L 秒，边界提前量至少是 `33.5*L + view外沿512 + halo` 格，并受 turn/deadline/内存约束。边界临近时才准备会来不及，拐弯/逆飞必须取消或降优先级。不能用预取热区域的吞吐掩盖实际冷生成成本。

## 客户端与引擎：必须单独跨过去的关

每区块 512 个 section，200/秒即 102400 section/s，250/秒即 128000 section/s。仅 BIOMES 原版每 section 64 次固定源查询就分别是 655.36 万/819.2 万查询/s；固定 bare-rock source 可以精确常量生成，但普通/混合 source 不能跳过。

MC源已读：`PalettedContainer.pack` 对全部 storage 调 `reencodeContents`，即使 singleton 也会构造并遍历4096-ID buffer；`count` 对单 palette 有常数快路径。可以为真实 singleton 的 pack 增加 exact 快路径，返回完全同样的 PackedData、保持锁与 codec。save/reopen 必须核对。当前 JFR pack/save 样本少，优先级低于 NOISE/FEATURES；CPU被省下后它可能上升。

含 AIR 的 palette 可能在全岩体写完后仍保留 unused AIR；若保持4-bit存储，单 section block IDs约2048字节。S=200 的示例原始 block storage约400 KiB/块，250块/s即约100 MiB/s，还没算 packet、NBT、光照和复制。统一 palette 可能显著改变此压力，但目前没有测真实 packet bytes、压缩率、client allocations，不能当成网络瓶颈证据。

必须测：packet构造/压缩/分片 bytes与耗时、实际 send batch throttle/客户端反馈、接收->进入 client chunk、light和mesh完成耗时、GPU/CPU frame P95/P99及可见遗漏。仅调 send throttle 增加包速会把卡顿移给客户端；不能取消反馈或用无界 queue 硬推。

不建议一开始替换光照引擎、把 chunk 分为假完成状态、共享可变 section、或加全域懒 voxel。现 LIGHT 样本35/1695不足以支持先重写；lazy存储对 heightmaps、mod读取、编辑、碰撞、NBT、网络及光照都有新契约，需要独立 v3模型/明确等价定义。减少可见内容、只渲近场LOD替代真实32区块也不满足本次要求。

## 仍差一个数量级时：独立 v3 架构候选

保留完整水量、地质事件、上游/接收者和审批证据，但将“昂贵全域物理证据”与“某个有限展示窗口的紧凑 realization”分离：完整父证据先编译成不可变量化/索引证据，窗口引用确切父版本与 debit ownership，后续只解码批准区间。

这不是按 chunk 随便独立审批，也不能把 512domain 切碎后丢掉父约束。先给现有完整区域建立等价的 compact representation（typed arrays、区间、边界/传输索引），减少反复数学场求值；再论证更小按需发表粒度如何保持完整父 proof 与跨窗口账户。这一新粒度只能属于新材料 v3身份，不能偷偷迁移旧 v2。

如果 full pipeline/client成本实测仍无法达到目标，真实报告距离与最小必要引擎改动。外接更高算力可能改变容量，但本机的接受目标不能用别的机器成绩替代；也不能在硬件尚未取证时建议花钱升级。

## 下一轮最小且可证伪的实验

建议下一步产品实验仅做 P0-A 的完全统一非 AIR section，混合保留旧写法，同时加只在 QA 开启的计数。不要同轮改变模型/地形/水算法/线程数/cache，方便归因。

1. 独立小探针先读已批准 snapshot，统计每 chunk S/U/混合/岩性边界，计划构造 CPU和实际 voxel数。跨3种子、正负坐标、Z=511/512边界、地质省边界；不运行用户世界。
2. 真实引擎 differential：默认基线、当前最终 native候选、uniform-native候选；每次全新 trial/JVM，至少3次，随机顺序，开始/结束JAR SHA写入结果。当前最终 native还未复测，必须先补它。
3. 除方块与四高度图外，比较每 section nonempty/fluid/ticking counts、生物群系、保存关闭重开内容和最终 light data；typed水面/雪、深层边界、已有块/AIR保护、第三方改块、epoch在计划后/lease前撤销、重复 writer和cancel都要测试。
4. 执行成本分开记录 exclusive ThreadMXBean CPU、future wait、每阶段 started/completed、approval耗时、GC/alloc、cache统计。JFR区间跟随目标 ready窗口，但长测应另计全部依赖的 CPU与后台债务。
5. 成功判据：128/128等价、uniform路径确实命中且平均NOISE CPU明显下降、全链路至少显著稳定改善，tick尾延迟不恶化。若 U/S<50% 或分类耗时接近被省写成本，则否定“uniform足够”，切向混合palette和真实section验证，不扩写无收益框架。
6. 然后流式诊断：新世界，32视距、simulation-distance保持用户12、默认模块；以33.5block/s轴向/斜向/随机转向连续进入新区，至少跨多次2048x1024发表边界。不得预生成航线，首窗口之外NOISE必须新执行，分开记录cold/warm evidence而不是old/new chunk混算。
7. 达标负载与游戏需求分开测：自然轴向flight只需求约136/s，不能从“无洞”宣称容量200。增加受控、仍然全新的可见需求或并行QA请求测饱和capacity，但实机正常flight同时单独验无洞与帧时间。以1/5/30秒滑窗展示产出和demand debt，建议至少10分钟，停止注入后报告排空时间，不能靠初始巨大积压短暂刷计数。
8. 真正验收依然是玩家真实可见完成、无虚空/撞隐藏山风险、完整新chunk平均>=200且目标250、卡顿指标和首次创建<=60秒共同满足；不要仅以有server ready event通过。

## 调查命令与取证范围

- `Get-Content`：既有诊断文档、原生JFR摘要、最终日志、产品填充/FEATURES/桥/cache/发表源码。
- `rg -n`：上述方法和行号、地域/编译/审查完整扫描、线程池和传输代码定位。
- PowerShell `System.IO.Compression.ZipFile` 只读本地 `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar` 中 `LevelChunkSection.java` 与 `PalettedContainer.java`，不访问远端，不落地改写源码。
- 有界PowerShell计算：倍率、方形视野几何需求与Amdahl条件模型。
- 唯一失败取证是CIM硬件查询的“拒绝访问”，未升级权限重试；逻辑处理器信息来自当前进程环境变量，RAM/physical CPU仍未知。

报告创建时产品代码可能正在由主代理修改，行号描述针对本次实际读到的快照；本报告不表示后续 v3实现已存在或通过任何运行验收。
