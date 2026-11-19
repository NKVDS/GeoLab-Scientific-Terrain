# 湖盆几何复用：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

范围：V4 区域自然材料实验 v2 的等价性能整治；不是改变地形的历史整体 V3，也不改变水文物理模型。记录开始时间 2026-10-07 13:22:20 +08:00。200-250 完整新区块/秒仍未通过，本轮没有部署。

## 实现

`StaticBasinSolver.PreparedGeometry` 仅由原精确求解器创建，持有不可变 Grid、原最小最大路径 cost/parent、canonical outlet path。不同 WaterBudget 可以复用这次搜索，但每次重新检查批准出口、完整最低逃逸边界、bottom、连通湿区、水位、体积、水量账户及量化水块；求和和遍历顺序保持原样，Result.work 保持原科学工作身份。不接受草案自证、外部证书或概率抽检。

`StagedMetreHydrology.BudgetSeries` 固定同一个冻结 dry/material 对象，懒建最终沉积/雪床面，单盆且拒绝 seed 改变；预算变化仍生成新的完整 Witness/几何关系。每次编译检查取消和支持预算，复用不携带批准或写权限。Series 只在 `RegionalLakePlanSource.lake` 当前候选闭合循环里存活，不保存在最终水体、世界缓存或跨世界 live provider 中。

首次 wet assembler 的原求解仍保留；只有预算确需更新时才创建 series。若更新 k 次，原闭合更新需要 k 次 escape，新更新只需一次；包含初始 wet 求解仍至少两次。k=0 不创建，k=1 没有搜索收益。不能把最多八轮上限当成平均值。

保留数组负担为每格 20 字节（bed 8 + cost 8 + parent 4），不含对象、路径和求解期间临时数组；262144 列约 5 MiB，单盆最大约 20 MiB。这是数组账，不是完整 RSS。候选退出后可释放，未扩大 768 MiB 生产区域缓存预算。

## 首轮验证

13:17:58 的小夹具矩阵成功：11565 项 raw-bit/路径/湿区/量化比较；5×5、17×17、65×65 四种床面，八种预算、临界 nextUp/nextDown、负 origin、随机床面、调用者数组修改、未批准/错误出口与无效输入。

原静态盆地独立阈值洪泛 oracle 3517 项继续通过。原水文回归扩展到 703 项后通过；包括新 witness、全部列、seed/床面改变、出口许可变化、取消和批准撤销。此后又增加沉积床面和不足预算覆盖，需在最终回归中确认。

65×65 的八次预算求解四轮交替顺序中位 wall time：

| 形状 | 八次重新搜索 | 一次搜索八次预算 |
| --- | ---: | ---: |
| 封闭盆 | 9.532 ms | 2.842 ms |
| 开坡 | 5.509 ms | 1.305 ms |
| 平床 ties | 4.643 ms | 0.801 ms |
| 内部鞍部 | 5.872 ms | 1.520 ms |

这是求解器局部短测，不是完整区域 CPU、新世界创建、完整区块或客户端吞吐。默认配方实际更新轮数需 QA 计数。原始 JSON 在 `evidence/P0-20261007/basin-geometry/`，复制后哈希与源一致。

真实冷规划首次复测没有启动：`compileTestJava` 遇到并行岩石接入测试的 `IntactClastIdentity.resolve` 参数接口不一致，七项编译错误。已保留 Gradle problems report，并将修正交给对应子代理；不把这次失败当性能或正确性通过。最终真实规划/集成回归结果另行追加。

## 复现

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifyStaticBasins verifyBasinGeometryReuse verifyMetreHydrology -PbasinReuseRun=<新名>
.\gradlew.bat --no-daemon --no-configuration-cache benchmarkRegionalPlanning -PbenchmarkSeed=73 -PbenchmarkRun=<新名> -PbasinReuseDiagnostics=true -PbenchmarkCrossBoundary=true
```

诊断 `LAKE_GEOMETRY_REUSE` 默认关闭，包含实际 budget_changes、geometry_preparations、retained_array_bytes、stable；它不是批准、世界写入或客户端完成标记。

## 13:37 +08:00：完整回归及真实冷规划

最终集中回归成功：静态盆地 oracle 3517 项、几何复用 11565 项、水文 952 项（含沉积床面、不足预算、取消、seed/出口变化）；旧 section plan 163895 项、legacy/dedicated 地质写块各 805322 项、lake contracts 15584 项、季节覆盖 14 项。另一次误写任务名 `verifyGeologicalSeasonalSnow` 的 Gradle 请求失败，已改为正确的 `verifySeasonalSurfaceCover` 成功重跑；不删失败记录。

实际 `benchmarkRegionalPlanning` 新运行 `basin-reuse-20261007-c` 成功：seed 73、4 GiB、JFR、默认材料 v2、跨正 Z 边界。prepare=66282.966 ms、compile=719.300 ms、81 snapshots=269.025 ms，总计=67271.291 ms；冷边界 `(0,32)`=71400.422 ms。当前耗时比之前约 26 秒的历史快照更差，未做同一机器负载下的交替对照，不能归因或声称加速。

全部 15 条实际闭合诊断均为 budget_changes=1、geometry_preparations=1、retained_array_bytes=5242880、stable=true。因此本次默认配方没有省掉任何逃逸搜索，八次预算微基准不是默认世界的收益。几何复用是已验证的能力，但本次不能作为性能达标成果；下一冷区优先级转向实际环境采样/证明重复成本，而非继续放大八轮假设。

旧身份及结果保持：recipe=`a8480d561c79da68f91da898d9a84f230988b1dd25534d8fab00920e8957f51b`，approval=`d57601acc118520ad7792bcd3795565304e4b36f3db3f231a8757a38a8fb25ca`，高度 checksum=`f62ef4c6ccd76b16`。这些不是完整游戏内容或客户端验收。

原始 stdout 在 `build/planning-basin-reuse-20261007-c.log`，JFR 在 `build/planning-basin-reuse-20261007-c.jfr`；归档副本见 evidence 目录。仍未通过 60 秒真实图形创建、200-250 完整新区块/秒或持续飞行。
