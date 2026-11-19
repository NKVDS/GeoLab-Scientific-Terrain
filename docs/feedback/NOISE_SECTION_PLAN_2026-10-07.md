# 精确 NOISE 区间编译：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

记录时间：2026-10-07 12:40:09 +08:00。当前开发版本为未部署的 `0.3.8-playtest.4`；材料实验 v2 属于 V4 区域自然路线，不是旧整体 V2 生成器。原生填充默认关闭，用户实例没有被替换，200-250 完整新区块/秒仍未通过。

## 已实现的范围

`NativeNoiseSectionPlan` 从已经冻结的 256 列编译精确 NOISE 方块区间；只合并相邻且最终 BlockState 语义相同的区间，原始岩性、物源和地史证据不变。legacy 保留原 STONE/LAVA/WATER/AIR 规则；地质列保留岩体、沉积/雪的 STONE 占位，批准水体仍在 FEATURES 实现。

所有列的完整区间共同证明 section 为 AIR、统一非空气或混合。AIR 不覆盖已有块；统一非空气 section 只解析一次 BlockState；混合 section 使用降序 cursor，避免逐 voxel 的 `rockAt` 二分查找。编译在任何写入之前完成；快照 live 检查、root/child 批准、写 lease、section 锁、存储 owner permit、原版计数和高度图路径保留。

**这不是调色板批量替换。** 统一占用 section 仍执行 4096 次 `setBlockState`，没有替换 section 对象、释放重取引擎锁、跳过 FEATURES 实际岩性核对或减少世界高度。新计划不是批准凭据，也不能给草稿写权限。

## 正确性与包校验

12:31:43 的 Gradle 验证成功：

- 区间/section 精确分类 163895 项；负 Y、四种海平面、legacy/地质列、不同 basalt axis、同方块不同岩性证据、无效支持和逆向 cursor 均覆盖。
- 原生模型 12348 项；真实 ProtoChunk 高度图、已有块及计数 2215936 项；实际转换 NOISE 对照 2097664 项。
- 注册岩石 4268 项、实际岩性核对 3 项、地表保护 13 项、section codec 8201 项。
- 最新产品 JAR 与当前 1542 个编译产品类逐字节一致，64 个 JSON 可解析，无 QA 类；这是结构校验，不是客户端验收。

产品 SHA-256：`71a0b2feba791572b938337e7f8b1a5901acb570d34d229b4aae90a7c1e9d1ad`。引擎 QA 日志归档在 `evidence/P0-20261007/noise-section-plan/section-storage-20261007-123143.log`，SHA-256 `9013a12612ad3ea5878f186aedbbd65093484d239a596c07a10521772fa5dd36`。日志仍有 OSHI/Windows 性能计数器警告，没有更改系统配置。

## 三种子原始调查

默认模块、默认材料实验 v2，独立 JVM；每个 snapshot 的材质流比较交替顺序执行三次，校验流相同。种子 73 另采正/负 Z 冷区域边界。原始 JSON 原样归档，复制后 SHA-256 与源文件核对一致。

| 种子 | 初始准备及批准编译 | 调查区块数 | AIR section | 统一占用 section | 混合 section | 压缩 NOISE runs/区块 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 73 | 26.304 秒 | 6 | 353-362 | 148-156 | 2-3 | 768-776 |
| 74 | 24.432 秒 | 4 | 350-353 | 157-160 | 2 | 768 |
| 75 | 31.460 秒 | 4 | 305-308 | 201-204 | 3-4 | 1024 |

每区块仍有 512 个存储 section。调查中大部分地下 section 的最终方块完全统一，支持继续研究真正的统一调色板路径，但不能据 14 个位置推称所有种子/复杂地史都有同样分布。

每进程首次区间 compile 实测 556.7-571.5 ms，必须计入首次延迟，尚未单独归因。其余位置为约 0.5-16.3 ms。暖位置材质选择通常由约 6-10 ms 降到约 0.4-0.5 ms，但存在首次/JIT和调度波动；这些数字不含世界写入、FEATURES、光照、客户端，不能称为区块吞吐。Windows ThreadMXBean CPU 样本常以 15.625 ms 粒度变化，0 不代表无 CPU 成本。

种子 73 的 `(0,32)`、`(0,-33)` snapshot 冷等待分别为 25.904、23.548 秒。首次准备也仍需 24-31 秒；精确材质选择提速不能解决冷区域求解等待。

原始记录：`evidence/P0-20261007/noise-section-plan/noise-section-plan-s73-20261007-a.json`、`s74`、`s75` 同名文件。

## 下一优先级及独立研究

1. 热区：真正的统一 section 存储快路，保留锁、计数、高度图、已有块和真实材质验证；本批只消除解析，未消除占用 section 的逐 voxel 写入。
2. 冷区：[推测式生成研究](SPECULATIVE_GENERATION_RESEARCH_2026-10-07.md)找到同床面最多八轮重复水文搜索。主代理回读确认 `RegionalLakePlanSource.lake` 反复 compile，`StagedMetreHydrology` 重新建床面，`StaticBasinSolver.solve` 每次重新 escape。优先尝试精确几何一次、预算多次，保持 canonical 路径、双精度顺序和全部闭合检查；八轮是上限，不是已测平均。
3. 冷区：[证明成本研究](PROOF_COST_RESEARCH_2026-10-07.md)建议 byte-bounded 私有整数环境 tile memo，仍完整 survey；不能将 catalogue 已有的惰性计算算成新优化，也不能缓存跨世界 live provider。
4. 观感：[阿斯塔低推理独立审查](TERRAIN_REASONABLENESS_REVIEW_2026-10-07.md)判定两者兼有：直线格网沟、平滑宿主尺度、石英岩砂岩代理是代码本身问题；水流运行交接需真实 tick 取证。加载慢也妨碍整体观察，但不能解释全部。两张局部图片不能证明全世界没有山。

借鉴推测解码的是便宜提议、精确核验、失效依赖重算，不借用概率接受公式。新地形、水系、专用岩石和 fluid 行为归独立材料实验 v3；不静默改变旧 v2。

## 复现

每次使用新 run 名，既有结果拒绝覆盖：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyNativeNoiseSectionPlan verifyScientificNativeChunkFill verifyMinecraftSectionStorage
.\gradlew.bat --no-daemon --no-configuration-cache benchmarkNativeNoiseSectionPlan -PsectionPlanSeed=73 -PsectionPlanRun=<新名称> -PsectionPlanBoundary=true
.\gradlew.bat --no-daemon --no-configuration-cache runChunkThroughputProbe -PthroughputRun=<新名称> -PthroughputNative=true
```

## 12:42:37 +08:00：完整链路复测

隔离服务端 `noise-run-native-20261007-a` 成功结束并保存，显式实验原生开启，默认模块、种子 73、view-distance=32、simulation-distance=10、JFR 开启。128 个目标全部为新 NOISE、FULL、光照完成及 send-ready；耗时 **7.2656771 秒，17.617 个目标/秒**。按实际 BlockState 流和四类最终高度图比较，**128/128 与基线 B 相同**。

这仍是 128 目标短测，不含客户端，也不覆盖持续飞行或完整 32 半径。旧实验原生 13.812/s 属于 `6cd7a4...` 快照，两轮之间还包括邻区保护/岩石注册等变化和不同 JVM/机器负载，不能把全部差值归因于区间编译。默认不开原生，因此 17.617/s 也不是默认或已安装 `.3` 的吞吐。

包含依赖的阶段 future：NOISE 308 项均值 13.490 ms、SURFACE 308 项 0.280 ms、FEATURES 240 项 15.214 ms、INITIALIZE_LIGHT 240 项 27.991 ms、LIGHT 180 项 48.650 ms、FULL 180 项 0.751 ms。均值含排队/依赖，不能相加或取倒数当吞吐。无玩家 tick P95=49.8434 ms、最大=132.7384 ms，仍有压力，不代表用户客户端流畅。mod 加载至目标测量开始约 56.274 秒，包含服务端创建/出生点/首次保存，不是图形创建按钮的精确计时，不能通过 60 秒门槛。

目标测量区间的 JFR 有 998 个执行样本：FEATURES 310、NOISE 238、其他 395、区域采样 31、LIGHT 24。顶层热点为 `validateNativeGeology` 249、`LevelChunkSection.setBlockState` 180、`HashMapPalette.idFor` 72、`PalettedContainer$Data.copyFrom` 39。统计采样不是精确 CPU 时间；支持下一步研究真实内容核验和调色板写入，不支持删掉实际内容检查。

原始结果和摘要已原样复制并核对源/目标 SHA-256：

- `evidence/P0-20261007/throughput/noise-run-native-20261007-a-result.json`：`ecd7a04fa29bf62c98e8addf218ec418ac86afe68378a1dfd8376743f2245661`。
- `evidence/P0-20261007/throughput/noise-run-native-20261007-a-jfr-summary.json`：`3c3ecb43d26e10c7a2f56a8d97f4d4d516efa60645424f398120dd6cce1e5c32`。

JFR、测试存档、完整日志与实测产品留在 `run-chunk-throughput-probe/trials/noise-run-native-20261007-a/`。用户 `.3` 哈希本轮回读仍为 `eb8f195149853aeb2020c384ca70908d097ba933fd214b295927a8ffed42cbb4`，未部署、未修改存档。200-250 门槛和地形/水系/材质不通过结论不变。
