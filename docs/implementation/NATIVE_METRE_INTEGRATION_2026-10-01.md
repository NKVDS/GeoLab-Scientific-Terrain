# 2026-10-01：原生V4地形接线增量

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

基线：`NKVDS/GeoLab-Scientific-Terrain`，`5d526749783540bad8ffa27c8d9ec4aea71a7f29`。只修改源码、定向测试和状态文档；等待用户允许推送。模组版本、既有JAR、实例和存档没有变化。

## 本轮实际推进

| 方向 | 已改代码 | 尚不能据此宣称 |
| --- | --- | --- |
| 悬谷纵剖 | `MetreValleyGrade`的规范化节点由真实原生谷段的床面、长度和汇流口消费；不再需要旧V3教学窗路径 | 最终实体地形存在悬谷、瀑布或可步行通路 |
| 岩槛阶梯纵剖 | 同一谷网接收多段纵剖提案；提案参与地形指纹，保留共享端点和逐列侵蚀核算 | 所有阶梯经过后续侵蚀/沉积后仍暴露 |
| 谷地后冰斗切削 | `onFrozenSubstrate`复用冻结谷面，保留原始宿主；最终移除量计入同一独立侵蚀库存 | 冰斗本身、开放/干/有湖变体的完整游戏验收 |
| 水体 | 最终批准列的四邻域同水位连通体、体积和最深点进入目录；不闭合支持明确标注边界受限 | 所有积水都是冰斗湖、流体tick稳定、成因目录已齐全 |
| 沉积体 | 目录读取实际沉积区间、来源、几何关系与材料代理；峰顶/鞍部读取最终沉积后的顶面 | 黏土代理自动证明淤填，安山岩/圆石代理自动证明岩屑锥或冰碛 |

`MetreCatchmentCompiler.Compiled.withGrades`和`MaskedCompiled.withGrades`不重新读取宿主/环境，也不改变原流域面积、mask、真实外部出口或水预算权限；传入纵剖必须引用同一冻结流域证据。现有`SpatialMetrePlanCompiler`仍负责整个候选集合的材料与空间核算。

## 创建、发布和消费入口

1. 上游真实`PlanSource.prepare(seed)`提供`Frozen`、全部候选几何和明确的观测预算。
2. `ScientificSpatialPublicationFactory.recipeForFreshWorld`提供该空间配方；客户端和专用服务器创建时，经`attachFreshPlanning`冻结同种子的实际配方标记。
3. 既有ChunkMap回调对所有密度节点预检；工厂只读取实际level data，不访问正在构造的chunkSource。
4. `ScientificPublicationBootstrap.compilePublication`检查实际世界身份、种子、配方、原生列、材料/水体以及观测目录，准备完成后才提升fresh PLANNING标记。
5. Bridge消费同一批准的最终列与目录。撤销后列读取和目录搜索都停止；异步定位/传送回到服务器线程后再次验证。

**上游真实全域PlanSource尚未完成，本工厂没有自动安装。** 不用固定测试谷骨架、虚构补给或旧V3地形填补缺口。此链路是可调用的接入增量，尚不是新建世界可玩的完整生产链。

目录支持`/geolab locate`和`/geolab tp`的以下标签：`summit`、`col`、`standing_water`、`enclosed_water`、`bedrock_pool`、`deposited_body`、`deposit_clay`、`deposit_cobblestone`、`deposit_andesite`、`deposit_coarse_dirt`。无显式半径时，原生目录选用不超过8192且完全位于已观测支持内的整数半径；显式半径允许1–32768，越过已观测支持仍拒绝。未实现的`horn`、`cirque`等原生分类不报告不存在。

这是一份**已登记观测点**目录：最小峰顶起伏阈值、有限支持边界与过程形体未识别的限制仍有效，不能把“未登记”解释为现实/游戏地貌绝不存在。

## 本环境验证

Java运行时为17.0.20，缺少Java25和Minecraft/NeoForge依赖缓存。使用自带`jdk.compiler`模块编译43个纯Java源码/测试的临时兼容副本。7个既有文件的`getFirst`、`getLast`、`List.reversed`只在临时副本中等价改写；产品源码、Java25目标和依赖版本未降级。这不是Java25/NeoForge构建证据。

| 定向入口 | 结果 |
| --- | --- |
| `NativeMetreTerrainIntegrationTest` | PASS，34断言；纵剖/冰斗/供料/最终列/目录/实际配方/撤销/边界的有限合成父级 |
| `MetreCatchmentMaskedCompilerTest` | PASS，258断言；含纵剖不改真实mask和出口、不授予水预算 |
| `ApprovedMetreCatalogueTest` | PASS，11断言；含未实现分类不得报告不存在 |
| `SpatialMetrePlanCompilerTest` | PASS |
| `NativeMetreColumnSourceTest` | PASS，33断言 |
| `MetreSummitTopologyTest` | PASS，12断言 |
| `StagedMetrePatchTest` | PASS，26断言 |
| `StagedMetreHydrologyTest` | PASS，32断言 |

修改后的Java源码另外经过JDK语法解析；没有Minecraft类型解析。`git diff --check`通过。首次新集成夹具的冰斗底高于已形成的谷面，正确没有额外切削；调低该测试夹具底部后验证组合移除量。此调整没有改生产参数。

Windows Java25环境接续时可执行有界验证：

```powershell
.\gradlew.bat --no-daemon --no-problems-report compileJava compileTestJava verifyNativeMetreTerrainIntegration verifyMetreCatchmentMaskedCompiler verifyApprovedMetreCatalogue verifySpatialMetrePlanCompiler verifyNativeMetreColumnSource verifyMetreSummitTopology verifyStagedMetrePatch verifyMetreHydrology
```

## 仍需接续

- 完整真实父级/空间manifest和候选几何的生产PlanSource。现有有限支持不会自动延伸至世界其他区块。
- 对新纵剖和冰斗组合重解最终水文、出口、沉积；不得平移旧水面或按需求补库存。
- 有界真实水体/沉积落块探针，再连接对应地学判定，推进79组。不能把本轮通用观测标签计作这些内容组完成。
- 同一最终产物的FML、方块/水体、流体tick、保存、客户端/性能验收。

原始宿主逐列冻结新增约8字节/列的数组负担；目录水/沉积连通体调查使用有界临时列映射，结束后不保留整域重复缓存。大域成本未做性能实测。旧存档迁移继续不在本期范围。
