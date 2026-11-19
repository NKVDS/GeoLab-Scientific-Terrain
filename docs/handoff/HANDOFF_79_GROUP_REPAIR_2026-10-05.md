# GeoLab 79 组地貌修复交接 — 2026-10-05

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

后续授权及实现已更新：用户明确本期只做高寒高山裸岩区域，局部科学、上级约束和大区比例分层审核，不要求区域先执行完整世界构造/岩浆历史。新增区域模型和检查器首批交接见 [HANDOFF_REGIONAL_ALPINE_2026-10-05.md](HANDOFF_REGIONAL_ALPINE_2026-10-05.md)。本页以下保留原提交 `265068b` 的历史证据，不继承为新区域模型的验收。

## 本次范围

为 79 组修复建立分批方案，记录当前 V4 源码状态，并准备独立推送分支。没有在本次交接中实施 S05/S07 地貌修复，没有构建/部署可玩候选 JAR，也没有把任何 79 组清单项改为通过。

## 原交接时状态（265068b）

- 工作区配套双勾清单：整组证据 `0/79`。这不是“代码 0/79”，历史 V3 局部实块证据可在其原行查阅，但不能继承到新配方。
- 活动模型：`v4-natural-1m-v1`，固定生产种子 `440088799599254137`。
- 生产自然历史：最近记录仍为 `UNKNOWN / WORK_EXHAUSTED`；当前工作树的 v1 直接回执为 1,999,884 个 stage keys、37,925 nodes，不能将失败耗时当完成性能值。固定物理时钟和预算未放松。
- 最终原生落块：从完整历史到精确分数固体、材料库存、整数块、空气/空腔和 Minecraft 水体的共同桥未验证。
- 全量 Gradle：修改后的任务图未重新通过；之前 Gradle 许可审查超时后，采用的定向 Java 证据不能替代 Gradle `check`/`test`。
- 79 组科学留出 DEM、最终形态/跨区、客户端/服务器/保存重开、视距 8/12/32 性能矩阵均未完成。

## 原提交的验证回执

以下保留原交接的直接 Java 25 证据；它们不是本轮区域模型的验证，也不是 Gradle 全图或游戏验收：

- `javac` 重编 `GlobalNaturalHistory`、`GlobalRoutedFluvialHistory`、`RollingBasinHistoryExecutor` 及新增测试：通过。
- `RollingBasinHistoryExecutorTest`：`PASS`。
- `GlobalNaturalHistoryTest fixtures`：`GLOBAL_HISTORY_FIXTURE_OK checks=1552`。
- `GlobalRoutedFluvialHistoryTest fixtures`：`GLOBAL_ROUTED_V2_FIXTURE_OK checks=247`。
- `GlobalHistoryObservationTest`：`GLOBAL_HISTORY_OBSERVATION_OK checks=12432`。
- `SharedNaturalRegionCompilerTest`：`checks=86`；`GlobalFinalHydrologyTest`：`checks=331`；`NaturalNativeIntegrationTest`：`checks=46`。后者仍明确 `continuous_closure=false game_tested=false`。
- 固定生产种子 `440088799599254137`：v1 以 `stageKeys=1999884, globalNodes=37925, logicalWork=30604005` 返回 `UNKNOWN / WORK_EXHAUSTED`；routed-v2 以 `stageKeys=1999841, globalNodes=34974, logicalWork=38759763` 返回同一阻断。两者都没有被升格为通过。
- `GlobalHistoryMultiscaleAuditTest`：按设计以退出码 2 保留细历史预算阻断，输出 `GATE_A_FINE_RESULT status=UNKNOWN`；未计算任何未经证明的端口数值或科学结论。
- 修改后的 Gradle 任务图未重新运行：Wrapper 在用户级 Gradle 缓存锁处被拒绝，之后自动权限审查两次超时；没有清缓存、删锁或使用替代构建器。因此不能写成 Gradle `check`/`test` 通过。

## 建议下一批

计划排序为：生产共同前置 → S05 残脊 + S07 鞍部 → S06 分支脊 + F06 脊顶细节 → 峰体组 → 谷系/冰斗 → 水体/碎屑 → 冰缘/表面组 → 全面实景收口。首批 S05/S07 的理由是共享母脊与分水岭几何、已有局部历史样例、且可用同一连续性和最终形态观察器验证；它们并非零耦合，也并非已经独立可发布。详见 [分批计划](../implementation/79_GROUP_REPAIR_PLAN_2026-10-05.md)。

## 本分支工作树改动清单

本分支以远端 `codex/v4-natural-rebuild-20261005` 的 V4 源码为基线，包含：

- `GlobalNaturalHistory`、`GlobalRoutedFluvialHistory` 的局部依赖剪枝/零扩散面处理改动；
- 新增的 `RollingBasinHistoryExecutor` 与其测试；
- 新增的合成多尺度历史审计测试；
- 本交接和分批计划文档。

其中代码当前属于待验证实现，不应因为写入版本库就称为生产闭合。临时 `.tmp-recon/` 中的重建/推送辅助产物不纳入版本控制。父目录 Git 仓库 `main` 是单独的旧初始快照，具有用户文件改动；本次不把它作为推送历史，不覆盖或清理其中任何改动。

## 接手后的顺序

1. 完成并保留针对本分支改动的定向编译/测试；记录失败也要写入交接，不得套用之前其他 SHA 的通过记录。
2. 对代码 diff 做逐项审阅，尤其核验 history accounting、执行器收据粒度与测试是否会把“合成支持”错误提升为生产证据。
3. 先解决完整生产历史的预算/依赖闭合及最终原生列桥；不得仅加预算、退回旧 sparse compiler 或伪造边界。
4. 闸门解除后从 S05/S07 的共同母脊输入、支持域、观察器、正反例开始；逐组在 `PHASE1_BARE_ROCK_CHECKLIST.md` 保留证据链接与同包身份。
5. 每批完成后报告局部源码/模型通过、生产历史通过、实际方块通过、客户端/发布通过这四种不同层级，不互相代替。

## 推送状态

目标分支：`codex/79-groups-first-batch-20261005`。本文件初稿自身不代表已提交或已推送；交付时由 GitHub 远端 ref 和 SHA 的只读回读确认。
