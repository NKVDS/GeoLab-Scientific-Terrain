# 综合配置的有限目录普查（不是发布/实际方块验收）

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

日期：2026-09-12。本文件分为**最新去模板化源码普查**和**此前实际JAR普查**。前者不是新JAR证据，两者不得混用。

## 最新：碎屑路径修复r7源码的同域复查

- 同一工具、seed19870423、生产完整Atlas、typical_landscape配置和原49owner域，classpath为`build/talus-rework-r6-tests`（与r7当前生产源码一致；r7只增强测试）。session12084退出0，日志`build/talus-rework-catalog-r7.log`。
- 710目标/38标签，142跨owner锚点，最大偏移1。按CONTENT_COVERAGE的原20行再次程序化核对：`REQUIRED_COUNT=20 OBSERVED_LABELS=38 MISSING=`。原20计数与下表r9全部一致，但**不表示几何未改动**。
- 文本对照仅两条标签的最近样本锚点改变：debris_cone由(-1263,178.079,-1349)改为(-1292,200.276,-1430)；scree_apron由(-1970,203.056,-1306)改为(-1973,204.150,-1304)，坐标顺序X/Y/Z。位置变化源于同一生成域中的候选/接收体变化；没有另找更好看的owner。
- 这不是新JAR、客户端或完整目标验收，也不能替代受限Atlas上talus_rock_glacier的专项9锥/1裙结果；两个测试域/配置不能混用。无地下联通反例依旧未在本有限域出现。

## 前一轮：去模板化r9源码的同域复查

- 仍用同一`ScientificCatalogCensus`、seed19870423、生产完整Atlas、`typical_landscape 3`和49owner范围，没有扩大域或改变权重凑结果。
- 直接调用当前生产类的`targets`，classpath为工具目录＋`build/v3-tests`，**不是读取19F1FFDE旧JAR，也不是另一套模拟器**。
- session7076退出0；日志`build/cirque-rework-catalog-r9.log`。710个不同目标、38种标签，142个跨owner锚点，最大偏移1。
- 按CONTENT_COVERAGE原20行程序化逐名对照，`REQUIRED_COUNT=20 OBSERVED_LABELS=38 MISSING=`。证明这一有限域内仍可索引，不证明地貌全部实现或视觉全部合格。
- 羊背石改为最终保留观测后本域7个，而非对所有原始丘体候选发布专名；真实材料有来源的漂砾88个。两类不再强制配对。
- `no_subsurface_connection`本域仍未观测到。不能把缺前提、预算不足或未计划路径改标为已证实无连接。

| 原20主变体 | r9本域不同目标数量 |
|---|---:|
| intact_horn | 7 |
| asymmetric_horn | 11 |
| toothed_summit | 3 |
| collapsed_shoulder | 4 |
| broad_trough | 68 |
| rock_bar_steps | 10 |
| hanging_tributary | 17 |
| infilled_trough | 15 |
| scree_apron | 1 |
| debris_cone | 4 |
| blockfall | 4 |
| relict_tongue | 1 |
| narrow_arete | 58 |
| branching_crest | 1 |
| saddle_chain | 9 |
| breached_crest | 15 |
| shallow_infill | 1 |
| bedrock_tarn | 38 |
| overdeepened_basin | 11 |
| deep_slot | 13 |

## 历史：19F1FFDE实际候选JAR

以下原始记录读取实际候选JAR，而非另写模拟器。候选SHA256：`19F1FFDE3B56547DFCE24ECFE129C58BAFE20C94D81FE2D588771614E633AD1F`。不包含本轮盆形、独立岩块和沉积历史份额改动。

## 范围与证据

- 工具：`tools/ScientificCatalogCensus.java`；命令参数`typical_landscape 3`。
- seed19870423，生产完整世界Atlas，综合配置，owner坐标X/Z均为-3到3，共49个768格单元；不是小型测试Atlas，也没有改生成权重或补摆地貌。
- 实际调用JAR的`ScientificTerrainV3.targets`，得到751个不同目标、38种标签；165个目标锚点跨越其父owner边界，最大偏移1个owner，与现有最近查询的1格邻域索引假设相符。这个有限域证据不证明全世界最大偏移。
- session28598已终止退出0；原始日志`build/catalog-census-typical-r1.log`。
- **原20种主变体在本次有限域中全部有观测标签。**不是说每个owner都有全部变体，不是20个独立标签就证明20种科学形体全部验收。

## 原20种变体数量

| 指令target | 本域不同目标数量 |
| --- | ---: |
| intact_horn | 12 |
| asymmetric_horn | 14 |
| toothed_summit | 9 |
| collapsed_shoulder | 6 |
| broad_trough | 67 |
| rock_bar_steps | 2 |
| hanging_tributary | 13 |
| infilled_trough | 15 |
| scree_apron | 1 |
| debris_cone | 4 |
| blockfall | 6 |
| relict_tongue | 2 |
| narrow_arete | 58 |
| branching_crest | 1 |
| saddle_chain | 11 |
| breached_crest | 15 |
| shallow_infill | 2 |
| bedrock_tarn | 48 |
| overdeepened_basin | 11 |
| deep_slot | 13 |

目标允许多标签，例如同一角峰可同时偏斜和齿状；不可把计数相加当独立地貌总数。实际落点还需检查水体、碰撞、边界、旧区块不匹配等。

## 接下来可复现的检查锚点

下列是本域内离(0,0)最近的对应观测锚点，不声称已证明生产全局最近或已执行TP。坐标仅用于同种子、同配置、同一JAR的QA；不是面向任意世界的固定传送表。

| target | X / Z | 距原点约（格） |
| --- | --- | ---: |
| rock_bar_steps | -199.843 / 1072.600 | 1091.058 |
| hanging_tributary | 472.357 / -513.627 | 697.807 |
| infilled_trough | 395 / 531 | 661.805 |
| shallow_infill | 165 / -551 | 575.175 |
| intact_horn | -610.453 / 92.261 | 617.386 |
| scree_apron | -1970 / -1306 | 2363.585 |
| relict_tongue | 904 / 1915 | 2117.650 |

## 不可被此普查代替的工作

1. 用户接受的20项之外微地貌、反例及多轴细分仍见设计06和CONTENT_COVERAGE，不能把本表变成缩减交付范围的理由。
2. 本域出现干/湿裂隙，但未出现`no_subsurface_connection`。源码只在明确`NO_ROUTE`时输出此名，`fractures=null`可能是前置条件不成立或水体量化后撤销，不得直接改称“已证明无连接”。该目录项还要做来源/可达性检查，不能通过删掉名称或把未知改成无连接解决。
3. `/geolab list`和Tab目前仍为静态目录；本次只消除了“综合配置是否连20个基本名字都没有”的不确定性，不证明权限、补全、异步执行、取消/断线或旧区块安全。
4. 查询次序、更多种子、完整配置、跨区块落块及客户端观感/性能未由此普查验证。
