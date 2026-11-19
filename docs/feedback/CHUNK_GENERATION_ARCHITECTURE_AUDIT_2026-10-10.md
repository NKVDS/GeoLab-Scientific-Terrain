# GeoLab 区块生成深层架构审计

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

整理时间：2026-10-10 18:19:40 +08:00。关联反馈：FB-0017；故障背景：FB-0015、FB-0016。

## 审计结论与范围

**源码确认存在可能阻塞生成调度的架构路径。最优先的是：同步消费者可以触发完整区域准备，而异步快照只覆盖 NOISE。其次是全区域发布屏障，以及区域缓存与区块消费生命周期不一致。** 这些机制足以解释为什么暖区填充较快却仍可能在冷区域停顿；现有日志尚不能将某一次故障唯一归因到其中一条路径。

本次审计针对实际开发目录 `build/v4-fixes`，不是工作区根目录的旧源码。核对对象包括当前 GeoLab 源码、锁定的 MC26.2/NeoForge 原生源码，以及已保存的运行证据。生成器仍是 V4 自然路线下的区域材料/地形整治分支；材料实验子版本不能当作旧整体 V2/V3 生成器。

| 对象 | 当前身份与证据边界 |
| --- | --- |
| 已安装包 | `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/geolab-0.3.8-playtest.8.jar`；本次回读 SHA256：`9ac0480657c68c176104f3b5d4e0db4261e9b8e5426667914c5d0e31360a9220` |
| 未部署候选 | `build/libs/geolab-0.3.8-playtest.9.jar`；本次回读 SHA256：`b35e7bbdbcd4bbd51e9e0a73a4948aaec7c4697286d360b5d1efe3d59edf3dbb` |
| 原生源码 | `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`；下文原生文件行号均指此归档中的源码 |
| 方法 | 主代理复查关键源码、调度器、日志及哈希；两名既有代理分别审查原生引擎链路与区域准备链路 |
| 本轮执行范围 | 文档整理与只读审计；未改生产代码、未构建或部署、未启动游戏/新性能实验、未操作用户存档或 JVM 参数 |

独立报告：[原生引擎/传输/客户端审计](ARCHITECTURE_ENGINE_AUDIT_2026-10-10.md)、[区域规划/缓存/发布审计](ARCHITECTURE_PLANNING_AUDIT_2026-10-10.md)。主代理回读后修正第二份报告的 byte/MiB 换算、缓存 flight 上限与工作线程上限表述。

## 从请求到可见的完整链路

必须分别观察“区块生成完成”“允许发送”“客户端已应用”“实际显示”。一个里程碑通过，不代表后续里程碑完成。

```mermaid
flowchart TD
    A[玩家位置/视距产生区块请求] --> B[Ticket / Holder / 磁盘读取]
    B --> C[STRUCTURE_STARTS / REFERENCES / BIOMES]
    C --> D[NOISE 异步准备四个快照]
    C -. 结构高度同步查询 .-> R[区域准备与发布]
    D --> R
    R --> S[256 列快照]
    S --> N[原生 NOISE 填充]
    N --> U[SURFACE / CARVERS]
    U --> F[FEATURES 材料/雪/水]
    F -. 同步重新取快照 .-> R
    F --> L[INITIALIZE_LIGHT / LIGHT / SPAWN]
    L --> H[FULL / 邻区依赖 / ticking / send-ready]
    H --> P[序列化 / 批次发送]
    P --> Q[客户端解包与区块应用]
    Q --> V[光照队列 / 光传播 / mesh / GPU]
    V --> W[玩家看见完整地形]
```

### 逐阶段检查

表中“调用线程”指当前进入该方法的线程；并不代表整个阶段全部在同一线程执行。异步 future 的总耗时也不等于独占 CPU 时间。

| 步骤 | 主要代码与输入/输出 | 执行位置及等待 | 检查结果与缺口 |
| --- | --- | --- | --- |
| 0. 首次创建世界 | `ScientificFreshWorldPreparation:17-40` -> `ScientificChunkMapRuntimeBinder.attachFreshPlanning` -> factory 的 recipe/approve；选择 seed/profile，形成科学批准标记 | 创建预备工作中执行；区域规划与编译先于正式世界生成 | 创建结果保留标记，没有保留已编译 bridge；正式世界绑定可能再编译，详见 F4 |
| 1. 需求与磁盘 | 原生 `ServerChunkCache`、`ChunkMap`、holder/status future；磁盘已有区块走 loading pyramid，新区块走 generation pyramid | ticket/holder 建立、I/O 与 future 依赖；`ServerChunkCache:148-173` 的同步取块还可能跨线程 join 或主线程 managed-block | 不能把磁盘加载与新区块生成混在一个速度数字中；没有发现本轮证据证明 I/O 为主因 |
| 2. 调度与依赖 | `ChunkMap:190-194,630-670` -> `ChunkGenerationTask.runUntilWait` -> `GenerationChunkHolder.applyStep` -> `ChunkStep.apply:21-27` -> `task.doWork` | worldgen 使用 ConsecutiveExecutor；阶段先执行方法，再获得其返回 future；返回未完成 future 后让出入口，完成后重调度 | 同步准备发生在返回 future 之前时，会占住入口；异步阶段的 CPU 可以在其他工作线程执行 |
| 3. STRUCTURE_STARTS | `ChunkStatusTasks:40-57` -> `ChunkGenerator.createStructures` -> structure/jigsaw 高度或列查询 -> `NoiseBasedChunkGenerator.iterateNoiseColumn` -> Horn | 结构生成入口同步执行；某些结构查询最终密度 | **F1：可在 NOISE 预备之前走同步 region/snapshot。** 命中次数、结构类型与实际等待时间未量化 |
| 4. STRUCTURE_REFERENCES | 原生阶段创建邻区结构引用；`ChunkPyramid:14` 声明 STRUCTURE_STARTS 半径 8 的阶段依赖 | 等待所需邻区状态，再执行引用生成 | 依赖半径不是“所有邻区都生成 FULL”；未发现本轮证据证明引用扫描自身为热点 |
| 5. BIOMES | `ChunkStatusTasks.generateBiomes` / generator 的 biome 创建，输出区块 biome 数据 | 原生异步工作及前置结构依赖 | 未发现 GeoLab 新增同步区域规划入口的证据；耗时占比未取证 |
| 6. NOISE 预备 | `ScientificNativeChunkFillMixin:18-26` -> `ScientificAsyncNoisePreparation.fill:17-40` -> bridge `prepareNoiseSnapshots:258-266` | 为中心、+X、+Z、+X+Z 准备四个插值 halo 快照；区域与快照各有专用池 | **只解决 NOISE 的准备。** aquifer/blending 等不满足预备入口条件时走原生路径；不能把这一入口视作所有消费者的统一准备 |
| 7. NOISE 落块 | `doFill` -> `withNoiseSnapshots` -> `ScientificNativeChunkFill.fillIfApplicable`；快照的列/区间形成 section 计划，写方块与高度图 | 原生 NOISE 工作线程；palette 已获取后执行实际填充 | 已跳过 AIR-only section，统一 section 有批量快路，混合 section 仍有逐体素写；不是完全未优化的逐格全高度算法 |
| 8. SURFACE | 原生 surface 阶段；`ScientificSurfaceNoOpMixin` 对满足条件的科学路由跳过重复表面构建 | 同步阶段入口；依赖 NOISE 和相关 biome | 条件跳过不能泛化至普通世界；冷日志所选窗口仅约 0.23 ms/完成阶段，不支持先优化这里 |
| 9. CARVERS | 原生洞穴雕刻阶段及其邻区结构依赖 | 阶段同步调用，实际行为取决于科学 biome/carver 配置 | 必须按实际所选 profile 计时；现有材料不能将其认定为主阻塞 |
| 10. FEATURES | 原生 decoration -> placed/configured feature -> `AlpineSurfaceFeature.placeNativeMaterials:116-175`；验证 256 列，补充沉积、地质、雪、水 | 原生同步调用；第 120 行重新取 snapshot；验证/section 写入均在方法返回之前 | **F1/F3：NOISE scope 已结束，可重新同步等待区域。** 地质统一 palette 已有验证快路；冷日志 FEATURES 墙钟耗时高，尚未分离等待与实际工作 |
| 11. INITIALIZE_LIGHT | 原生 `ThreadedLevelLightEngine:140-157` 初始化 section 光照状态 | 每区块检查 512 个 section；科学天空光实现参与后续传播 | 已有 `.8` 空天空/相同值快路；初始化耗时与完整光传播必须分开 |
| 12. LIGHT | 原生异步 light future 与邻区 INITIALIZE_LIGHT 依赖；PRE/update/POST 工作 | 独立 light 执行器；原生动作批量上限不是毫秒预算 | 没有确认死锁；每区块 514 个 light section 的规模仍需单独测量 |
| 13. SPAWN / FULL | spawn 后，FULL 的实体/方块实体后处理、tick 注册；`ChunkStatusTasks:179-215` | FULL 转换明确进入主执行器 | FULL 完成不等于可以发送，也不等于实体已按目标等级 ticking |
| 14. 可访问/可 tick/可发送 | `ChunkHolder` 状态提升及 `ChunkMap:679-711,1303-1309`；邻区 FULL、sendSync 和光照依赖 | accessible/ticking/send-ready 为不同 future；block ticking 需 3×3 FULL，entity ticking 需 5×5 FULL | 长距离尾迹与实体更新异常需核对这些里程碑，不能直接认定物品/纹理资源错误 |
| 15. 序列化与发送 | `PlayerChunkSender:50-107`；`ClientboundLevelChunkPacketData:36-46,69-87` 生成 payload | 服务端同步构包后发送；单人 memory connection 可以收集全部当前 ready 候选 | 初始约 9 块/tick **不是单人硬上限**；包按区块数调节，没有完整 bytes/section 帧成本预算 |
| 16. 客户端应用 | `ClientPacketListener:852-893` -> `LevelChunk:531-541` 读 section、安装状态 | 客户端主线程同步读 512 section，随后排入复合光照动作 | 2 ms 科学光照队列预算没有覆盖初始区块应用；尚无分项 CPU 取证 |
| 17. 光传播与显示 | 科学 FIFO 队列 -> `ClientLevel:513-518` 光引擎 -> renderer 的 mesh 编译/上传 -> GPU | 2 ms/128 action 协作式预算只在完整 action 之间检查；mesh 可有后台及主线程工作 | ACK 不等后续 light/mesh/GPU；Iris/Sodium 路径须按实际渲染器审查，不能用原生 fallback 结论替代 |
| 18. 保存与卸载 | 原生保存链路，GeoLab singleton palette/NBT 快路，holder 与缓存释放 | 与生成/发送可能重叠；退出时保存另计 | 已有保存验证不证明持续飞行时保存无成本；卸载后的区域/快照实际存活堆未测 |

FULL 的累积原生依赖达到半径 11，所以一个任务使用 23×23 holder 范围。各环最低状态为 `[SPAWN, INITIALIZE_LIGHT, CARVERS, BIOMES, STRUCTURE_STARTS×8]`，**不是 529 个 FULL 区块**。重叠任务共享状态 future。完整推导和原生 archive entry/行号见引擎独立报告。

## 区域准备内部步骤

当前材料路线为 `RegionalAlpinePlanSource.evaluate` -> `RegionalMaterialsPlanSource.diagnose` -> 有启用模块时 `RegionalLakePlanSource.diagnose`。没有启用模块时有独立的纯地质路线，不应强行套用下面的湖盆过程。

| 步骤 | 代码位置 | 检查结果 |
| --- | --- | --- |
| 区域定位 | `NaturalMetrePlanSource:34,60-62`；`SeededV4PlanSource:17` | 单区域支撑为 2048×1024，2,097,152 列，覆盖 8,192 个区块足迹；请求一个快照并不只准备这 256 列 |
| 父排水与共同环境 | `RegionalLakePlanSource:19-27` -> `RegionalParentDrainage.discover` -> Geological/Alpine environment freeze | 在域并行任务前准备；共享基准和父水量是后续正确性依赖，其独占 CPU 与耗时未分项 |
| 八个物理域 | `RegionalLakePlanSource:31-36,100-151` | 每域 512×512；宿主 -> 山体 -> 碎屑/古冰候选 -> 湖候选；各阶段通过 inspect 后才接受，失败记录 withheld |
| 湖盆闭合 | `RegionalLakePlanSource:156-183` | 最多 8 次控制/预算稳定性迭代；已有 `BudgetSeries` 几何复用，不能说每次预算都全量重建；实际迭代数未测 |
| 合并域结果 | `RegionalLakePlanSource:38-54` | 按提交顺序等待；父预算冲突时在调用线程重新评估该域。这个条件分支未在现有日志单独计数 |
| 全区域串行尾部 | `RegionalLakePlanSource:55-79` | 重算父预算、编译河流转移、投影河床/水、验证组合几何，然后才组成最终候选 |
| 冻结与编译 | `RegionalLakePlanSource:80-84` -> `ScientificPublicationBootstrap:70` -> `SpatialMetrePlanCompiler.Frozen.compile:271-365` | 最终分类使用已有精确审计回执；编译仍逐候选支撑列检查、构建合同、求解与批准，无编译结果 memo |
| 发布与快照 | `ScientificGenerationBridge.prepareRegion:311-320` -> bind -> publication -> `NativeMetreColumnSource.chunkSnapshot:272-309` | 整区域证据与批准完成后才返回 child，再构建/获取 256 列快照；没有边完成边发布一个域的现有入口 |

这里存在真实的**全区域发布屏障**。八个域使用工作池，不代表八个域完成后能各自立即供区块消费；还需通过共享预算与完整编译。拆分发布必须先明确跨域证据闭合条件，不能直接删去共同父约束或把域边界当防水墙。

## 执行器、缓存与生命周期

| 层 | 配置/持有对象 | 检查结果 |
| --- | --- | --- |
| 外层区域异步池 | `RegionalPreparationExecutor:11-16`：2 workers、queue 32、AbortPolicy | 只统计提交到此池的工作；同步 `region()` loader 不在此池，所以 active=0 不能证明全部区域工作停止 |
| 物理域池 | `RegionalPlanningWork:12-15`：max(1,min(4,CPU-2)) workers、queue 32、CallerRunsPolicy | 与外层池分开，没有证明同池嵌套死锁；饱和时任务可在提交者执行。`await` 每 25 ms 检查取消，但调用者仍等待 |
| 快照池 | bridge `60-63`、`SnapshotPreparationExecutor`：2 workers、queue 8192，按 root/owner/坐标合并 | 单独隔离快照工作；work 耗时不含完成回调，active 包括回调。计数完成不等于区块后续阶段完成 |
| 区域 LRU | bridge `58-63`：768 MiB；最多 16 active flights，**不是最多 16 ready entries** | ready 容量由字节预算控制；single-flight 只合并同时在途请求，淘汰后下次请求可以重新加载 |
| source 诊断缓存 | `RegionalAlpinePlanSource:19-21,49-77`：最后一个 `(seed,region)` 诊断 + in-flight map | 不是多个已完成区域的持久缓存；可以省重复物理准备，不能保证每次编译都复用 |
| 子 source 快照缓存 | `NativeMetreColumnSource:130-132`：每 source 8 MiB | 列快照被淘汰后可能重建；区域淘汰与快照持有关系是两套生命周期 |
| 非 LRU 持有者 | anchor bridge、在途任务、`ChunkColumnSnapshot.owner:19,41,83-93`、Horn ThreadLocal `61-68,325-334` | snapshot 强持有 source；移除 LRU 引用不会销毁/撤销 source。总实际 heap 不受单个 retained_bytes 指标完整描述 |
| 写入权限 | `ApprovedPlanProvider:43-49` 共享 read lock；bridge `280-287`；`SectionWritePermits` | 不是所有区块共享一个独占写锁；section permit 冲突拒绝，不阻塞等待。不得在 lease 内准备区域或 join；本次没有锁死证据 |

区域权重包含 source 的 8 MiB 快照预算、每 binding 的 1 MiB 与逐列估算，还包含 128 MiB 目录预留（`ObservationIndex:8`）。这些是**保守记账权重，不是实测 JVM 对象大小**。日志的 478,150,656-503,316,480 bytes 等于 456-480 MiB；任意两个这样大小的区域都超过 768 MiB。

因此确认了容量压力和淘汰机制；尚未证明同一个区域 key 被反复重建，尚未测得两个同 key owner 实际共存的 retained heap，也不能据此宣布 OOM。

## 按优先级的发现

### F1：异步准备没有覆盖所有消费者

`ScientificGenerationBridge.chunkSnapshot:191-207` 在 NOISE scope 外会调用同步 `region:296-308`；`ByteBudgetSingleFlightCache.get:65-95` 的 leader 在调用线程加载，follower 在 `await:229-230` join。源码确认两个入口：结构高度/列查询可以在 NOISE 之前触发 Horn；FEATURES 第 120 行在 NOISE 之后重取 snapshot。

原生 `ChunkStep:24` 先执行 `task.doWork`，`ChunkMap:666-668` 只能在它返回后拿 future 重调度。**阶段名是异步或使用 future，都不能让这段同步准备自动让出调度器。** `.8/.9` 的 Horn、native fill mixin 与 bridge 关键同步方法已做字节码/哈希对照，该路径也存在于已安装 `.8`，不是只在候选源码里出现。

下一步优先在结构阶段入口之前显式准备实际需要的精确区域/快照，并把快照与对应 owner 的消费资格交接至 FEATURES。同步消费者应消费已准备的精确数据。不能以近似结构高度、AIR 占位或未批准数据替代；也不能简单在 NOISE 之前等待，因为结构入口早于 NOISE。

### F2：区块级需求等待整区域证据与编译

16×16 的区块快照 miss 可能先等待 2048×1024 整区域。域并行、精确噪声 memo 与填充快路都没有移除最后的整区域 gate。父预算冲突又有串行域重评估。

下一步把父历史、域闭合回执、发布与逐列采样成本分开计量；优先复用同身份不可变证据和编译结果。若确需分域发布，要先建立完整依赖与撤销模型，保留守恒、边界闭合、全分母和批准条件。

### F3：LRU 淘汰与 NOISE 到 FEATURES 的消费生命周期不一致

NOISE scope 在工作结束时移除（bridge `269-277`），FEATURES 后续再按 key 取；缓存按大小淘汰，却没有按整个区块流水线保留 demand owner。旧 snapshot 仍可合法持有 source，LRU 已经不计这个外部引用。

下一步建立需求持有/释放机制，显式统计 anchor、in-use、evictable、prefetch、in-flight 的权重。预取不能淘汰仍被后续阶段需要的 demand 证据；取消、失败、卸载和世界关闭必须释放。单纯提高缓存/JVM 内存不能解决所有权与阶段重取问题。

### F4：首次创建与正式世界绑定重复编译/绑定

factory `recipeForFreshWorld:99-100`、`approveFreshPlanning:111-117`、`create:133-138` 都进入 prepare；批准路径与正式 create 都进入 publication 编译。`ScientificFreshWorldPreparation.Prepared:30-40` 只携带 seed/profile/lifecycle 标记，runtime binder `98-115` 没有已绑定 bridge 时重新 create。

确认是重复编译/绑定边界，**不是已证明三次完整物理重规划**；source 缓存可能复用同一个 prepared 几何。改造应复用不可变已编译证据，同时对实际世界 identity、recipe、contract、epoch 安全重绑定，不能将创建预备 authority 直接套到别的世界。

### F5：8192 高世界仍有昂贵的下游包络工作

`TallWorldSpec:26-28` 定义 minY=-2048、height=8192，即 512 section/514 light section。已优化填充、保存和部分光照，不会自动消除序列化、客户端同步 section 应用、光照与 mesh 工作。

原生 renderer 在 r=32 时分配 `(65²×512)=2,163,200` 个纵向记录；不是 216 万个已编译 mesh。空 section palette 是紧凑数据，不是 512 个满数组。需测真实有效 section、payload、客户端 apply/light/mesh/GPU 耗时，避免用错误的数据规模解释事故或贸然降低科学世界高度。

## 现有运行证据能说明什么

| 证据 | 直接观察 | 能说明与不能说明 |
| --- | --- | --- |
| FB-0016 已安装 `.8` 长距离事故 | 后期多个窗口 FULL/send-ready=0，pending=1146；客户端仍产帧，light queue=0；尾迹/大片未显示场景 | 优先追查完整区块上游与 ticking 依赖；未证明纹理缺失、OOM、永久停止、某个具体锁或 region key 故障 |
| `.9` 已保存暖区短测 | `long-flight-repair-20261007-b/throughput-result.json`：128 fresh NOISE/128 send-ready，2.7096404 s，47.2387 targets/s；tick P95/max=49.8842/71.0039 ms；保存 payload 验证 true；acceptance=false | 只覆盖暖区域服务端 128 目标；没有客户端、连续飞行或 32 视距证明，更没有达到 200-250 |
| `.9` 中断冷测 18:07:43，log:233-238 | FULL/send-ready=0、pending=301；region pool active/queued=0；snapshots 387/387、pending=0；cache active=1、loads=7/completed=6/evictions=5、entries=1；FEATURES 完成 5 次、总 16088.0885 ms、includes_wait=true | 快照工作完成后整体仍可停在后续路径，且有池外 cache 工作线索；没有 per-key/thread/stack，不证明 same-key replay 或 FEATURES 全部为 region 等待 |

冷测快照 work 总计 986.5814 ms，最大 queue wait 235.0817 ms。它不包括整个区域准备或回调，不能拿这个数字称“冷生成只花一秒”。该冷测没有完整成功结果，本轮不把它转写成通过。

本次没有相同高度/模块/依赖配置下的原版对照。因此不能把问题定性成 MC26.2 原生性能回退，也不能从普通原版体验推导此科学高世界的绝对吞吐。

## 最小下一步取证与判别

先补足关联信息，才能逐个证实或排除上述阻塞；不要继续只累计一个“区块/秒”数。

| 观测点 | 最小字段 | 能判别的问题 |
| --- | --- | --- |
| 区域 cache | region key、root/owner identity、epoch、hit/miss/leader/join/evict、开始/结束、stage、thread；限量记录，不逐方块打印 | loads 是不同区域还是同 key 重建；loader 是否在 worldgen 串行线程 |
| 区域内部 | 父准备、每域、预算冲突重评估次数、河流尾部、compile/bind 的 wall 与 CPU；队列等待另记 | 慢在 CPU、等待、串行尾部、重复编译中的哪一项 |
| 区块交接 | STRUCTURE_STARTS、NOISE、FEATURES 持有的 snapshot/owner identity 与取得/释放原因 | NOISE 到 FEATURES 是否丢失已准备数据，淘汰后是否重建 |
| 下游里程碑 | request、阶段入队/实际执行/Future完成、FULL、ticking、send-ready、发送 | 请求/依赖/执行/光照/主线程哪段没有进展 |
| 客户端 | packet bytes/section、apply、单个 light action、light engine、mesh/upload 与帧时间 | 流畅性损失与上游断供是否是两个不同瓶颈 |
| 有限停顿取栈 | 同一时间的 worldgen/区域/域/light/主线程栈，配 heap/GC/CPU 采样 | 排除“池 active=0 就没工作”或“耗时高就是 CPU 高”的误判 |

判别标准：没有重复 key，就不能归因缓存反复重建；没有 FEATURES 的 region 等待栈，就应继续检查其验证/写入或其他依赖；如果 send-ready 持续前进而客户端显示不动，则转查应用/光照/renderer。先用最小冷跨区场景得到可关联链，再扩到用户要求的 32 视距、33.5 格/秒持续飞行及 200-250 完整可见区块/秒。

## 本轮交付状态

逐阶段源码审计、两份独立报告回读、既有证据核对和反馈归档已完成。F1-F5 是有源码依据的改造优先级；事故唯一根因、实时速度达标及修复效果均尚未证实。本轮保留现有二进制与生产源码基线，便于接下来对具体阻塞路径实施和验证改造。
