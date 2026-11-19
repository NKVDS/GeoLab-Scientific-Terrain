# playtest.6 严重卡顿：2026-10-07 只读取证与下一实验

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：父代理明确授权读取的用户实例 `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/logs/latest.log`、本地产品源码及实际26.2引擎sources.jar。未启动游戏、未访问存档、未改实例配置/线程参数、未运行Gradle或性能试验。本文新增研究记录；配套singleton pack实现由父代理另外集中编译与验证。源码是阅读时状态，不保证等同于冻结安装包的每一行。日志文件可被之后启动覆盖，以下行号与时间只指本次读取。

## 结论

用户说“卡得要死”与实际生成产出不足一致，但**仍不能把客户端掉帧唯一归因于某个算法、GC、GPU或磁盘**。日志已证实实际原生fill生效，不是用户忘开原生路径；仍出现三轮约5秒的零FULL/零send-ready窗口、在途lineage增长、退出前约57秒排空。200-250完整新chunk/s没有达到，真实客户端可见/帧时间也没有取证。

最值得下一步检验的假设是：**冷区域依赖形成生成闸门，完成时非async continuation在同一个完成线程上突发执行大量snapshot与引擎提交；同时规划/生成/保存/mesh竞争有限CPU，且积压没有在停止需求时迅速排空。** 这不是已经测出的唯一根因。应先补隔离调度证据，再做单因素有界continuation实验，而不是再次增加线程或只继续微调写块。

## 一、日志直接证据

- `latest.log:37` 加载的是 `geolab-0.3.8-playtest.6.jar`。`:113` 模型为V4材料v3、8192高度、nativeFill=true；`:117` 在15:41:40.588实际记录 `SCIENTIFIC_NATIVE_FILL_APPLIED`，线程Worker-Main-14，source=world_setting。名称/日志不是JAR哈希证明。
- `:76,85-87` CPU报告32逻辑处理器Ryzen9 8945HX，实际OpenGL renderer为RTX5070Ti Laptop。`:71` shaders关闭。Sodium日志记录10个chunk worker。驱动workaround存在，但没有帧或GPU时间，不能据此说显卡造成卡顿。
- 下表的send-ready是服务端满足发送条件，不是客户端收到、mesh完成或已可见。所有窗口均打印rendered=false、acceptance=false。

| 窗口结束时间 | fresh send-ready/s | pending | 日志行 |
| --- | ---: | ---: | ---: |
| 15:41:45.512 | 51.153 | 248 | 144 |
| 15:41:50.557 | 94.116 | 384 | 151 |
| 15:42:00.606 | 80.480 | 532 | 165 |
| 15:42:20.708 | 67.575 | 767 | 196 |
| 15:42:31.057 | 12.256 | 780 | 210 |
| 15:42:36.105 | 2.179 | 808 | 217 |
| 15:42:41.790 | 0 | 808 | 224 |
| 15:42:46.805 | 0 | 808 | 225 |
| 15:42:51.808 | 0 | 808 | 226 |
| 15:42:57.228 | 24.539 | 842 | 227 |
| 15:43:02.230 | 42.985 | 888 | 235 |
| 15:43:40.273 | 9.587 | 937 | 284 |

三轮零产出窗口分别5.685、5.015、5.003秒，合计15.703秒，FULL也为零，其间没有完成阶段统计行。但Server thread仍按窗口打印telemetry，因此不是已证明“一次连续15秒stop-the-world”或“一次连续15秒服务端主线程阻塞”。阶段计时都明确includes_wait=true，仅统计已完成future；不能把stage平均wall时间当独占CPU，零完成也不等于没有规划CPU活动。

`ChunkGenerationMetrics:22-54` 的pending是generating+awaitingReady，两者跟踪fresh NOISE lineage。它不是Executor队列长度、不是网络pending，也不是全部玩家需求。成功FULL迁移、send-ready移除、失败移除；当前未见unload/cancel未报失败时的专用清理，所以937不能直接当937个仍必须执行的任务。它增长仍提示查需求债务，但下一探针应单列有效需求、取消lineage与实际队列。

### 退出等待应正确归因

`:308` 15:43:46.261 `Saving worlds`，`:309` 15:44:43.071才出现此次最终 `Saving chunks ... overworld`，间隔56.810秒。实际26.2 `MinecraftServer.java:657-676` 在这两条日志之间先循环 `chunkMap.hasWork()`，每轮deactivateTicketsOnClosing、tick并waitUntilNextTick，之后才调用saveAllChunks。

因此，这是**最终flush之前排空未完成区块工作约57秒**，不能自动命名为“磁盘保存或NBT编码57秒”。先前已有自动保存；hasWork也可能包含I/O或待卸载工作，故也不能断言完全没有保存成本。`:311` 15:44:44.785打印end维度保存，最终完成记录随后出现；本次未逐子项测量排空原因。

## 二、阅读时源码的调度风险

1. `ScientificGenerationBridge:214-219` 初始区域直接在调用线程执行snapshotFrom再返回completedFuture；其他区域用regionAsync(...).thenApply(snapshotFrom)。这不是天然每步都在独立后台线程。
2. `prepareNoiseSnapshots:244-249` 申请本块及positive X/Z共四个halo snapshot，allOf(...).thenApply；原生路径也经过该前置等待。halo跨冷区域时可能等区域批准，但是否此现场触发、具体冷域边界与耗时未记录。
3. `ScientificAsyncNoisePreparation:30-41` 用非async thenCompose调用engineFill.get。`ByteBudgetSingleFlightCache:175` 在锁/flight槽/context释放后执行future.complete(value)。CompletableFuture的非async依赖可能内联到完成线程，多个读者共享冷域flight可在一次完成时集中执行snapshot和后续提交。锁已释放，不能错误归因为“缓存monitor锁内展开”；应测complete本身耗时、执行线程及扇出。
4. `NativeMetreColumnSource:272` 每个snapshot同步构建256列，受8MiB snapshot缓存预算限制。当前没有实际miss/build CPU/逐出/重复build计数，不能声称缓存抖动已证实。
5. `RegionalPreparationExecutor` 是2 worker/32队列/AbortPolicy，**不是CallerRuns**。`RegionalPlanningWork` 是至多4 worker/32队列/CallerRunsPolicy，队满可在提交线程计算域；未测实际callerRuns次数和线程，不能说已经跑到Server/Render thread。outer与physical域池故意分开，不能简单合并成同池等待造成死锁。
6. `ScientificRegionalPrefetch` 每20 tick最多一个hint/bridge，调用异步get，不join。不能将它说成“onTick同步执行冷域全部规划”；非async cache命中后的短批准校验与实际completion展开应另分。
7. 实际引擎`Util.java:230-249` 默认后台上界为availableProcessors-1；此硬件若无覆盖为31，加自有2+4、Sodium10，以及render/server/IO/GC。**源码上限相加不是同时runnable线程实测**，但纯加worker可能争抢CPU。`ChunkMap.java:770-778` copyOf在调用处执行、data::write进入相同Util.backgroundExecutor，保存也竞争生成资源。既有`.5` JFR的singleton pack热点属于NBT后台编码，优化它有根据，不能声称足以解决现场卡顿。
8. 引擎light是consecutiveExecutor串行更新，可能形成关键队列；实际`PlayerChunkSender:89-111` 对memoryConnection不按正常maxBatchSize截断全部pending，集成连接可能形成客户端收包突发。实际connection、每批大小、client接收/mesh/frame均未观测，不能据源码当成已发生的根因。

未见GC暂停/堆占用/OOM/CPU exclusive tick或frame计时；日志缺席并不排除GC、内存带宽、I/O、驱动或客户端网格分配。

## 三、父代理可执行的下一步

### P0：隔离记录调度与债务，不改用户启动参数

复用隔离新世界QA、固定产品SHA与模型/原生生效marker，暖区和连续跨冷区分别运行。与用户现场只比较趋势，不能把QA平均替代实际飞行：

- 记录region请求/开始/完成/批准、outer/physical池active与queue、callerRuns次数及线程、future.complete的wall/CPU与下游扇出、snapshot命中/miss/build CPU与线程。
- 每秒采服务端tick wall与exclusive CPU、有效新区块需求、NOISE/light待执行与在途、activeChunkWrites/待卸载、save copyOf/encode/write耗时；阶段完成仍单独统计。
- JFR限定隔离进程，记录线程CPU、allocation、GC pause、park/monitor、I/O；真实客户端另需frame P95/P99、主线程chunk接入/mesh任务/批次大小与垂直工作集。没有桌面控制授权不接管用户游戏，不读取无关窗口。
- 停止新需求，分别记录deactivate tickets、hasWork排空、最终flush、存储关闭时间。把停止之后的债务算入验收，不能延期保存来制造漂亮窗口。

### P1：单因素“有界snapshot continuation”实验

若P0证明完成线程突发或主线程同步snapshot成本突出，最窄候选是对snapshot构建和后续engine提交使用显式有界executor，替换相应非async continuation；**不是给所有thenApply无条件加Async，也不是使用无界默认common pool**。

需同时设计：

- 有界任务/字节预算、有限worker、无Server/Render CallerRuns。队列满时需异步可恢复接纳/共享flight，不能阻塞主线程抢信号量、无限排队、静默drop或把拒绝变成world生成失败。
- 避免本池任务等待同池后继；保留原引擎自身执行器与section/threading contract，engineFill只提交不在错误线程直接写palette。continuation executor不是第二个随意并行写区块的引擎。
- Approval/epoch检查与immutable snapshot所有权保留；取消读者不能取消共享leader；取消后实际未结束的工作不能提前归还active/byte槽。异常精确传播，不跨世界复用旧批准。
- 冷闸门仍可能存在，拆continuation只能改善调度公平性/突发，不能减少规划总CPU。必要的下一原理优化仍是exact控制tile/不可变事实DAG，详见COLD_PLANNING_NEXT报告，不能用预测近似替换科学结果。

baseline/candidate至少三轮交替，完整BlockState/biome/高度图/light一致，内容不减；记录1/5/30秒fresh send-ready、首次32视距可控制/可见时延、tick/frame尾部、GC与停止排空。若吞吐下降/尾部未改善/队列持续增长，拒绝候选，不为得到“不卡”偷偷限速或减视距。CPU竞争证实后才在隔离QA做worker预算矩阵，用户实例max.bg.threads、Sodium配置不在本次修改范围。

### P2：保留精确存储优化，但不要冒充主修复

本次实际ZeroBitStorage singleton pack候选维持原pack锁和finally，只消掉确定不被后续读取的int数组/扫描，mixed原路；详情SINGLETON_PACK报告。它尚未编译/注册/运行，默认关闭。必须先通过实际FML差分、真实保存重开和同口径吞吐，不能根据8MiB/块的条件分配算例宣布200/s或说客户端问题已修。

## 验收底线

目标仍是8192完整世界、32视距、33.5m/s烟花鞘翅持续飞行，至少200、目标250完整新chunk/s，并保持客户端可见/碰撞与交互流畅。轴向自然需求约136/s的“没有空洞”不证明200/s容量；服务端send-ready也不证明玩家看到。冷区、保存与渲染门槛都需分别通过。当前只完成源码/日志证据与候选设计，没有实测新收益，也没有达到目标。
