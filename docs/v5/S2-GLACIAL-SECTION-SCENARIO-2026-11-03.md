# S2 显式古冰横断面诊断编排阶段

> **S2 阶段档案（2026-11-13 对齐说明）**：本文为 S2 演进切片，凡与 **[V5 总纲](README.md)** 冲突之处，均以总纲为准。

## 本阶段范围

新增 `S2GlacialSectionScenario`，只把现有纯模型按顺序连接：显式 `Profile` → `S2IceSectionMesh.build` → 新建 `S2IceSectionFlow.Plan` 并求解 → 仅在流结果为 `COMPLETE` 时调用 `S2IceErosionLedger.evaluate`。不修改既有生产类，不连接 Minecraft 世界生成或地形写入。

调用方必须传入冰面、床面坐标、壁面约束、beta、Glen A、沿流驱动力、迭代和工作预算、容差、各床边可侵蚀库存、侵蚀系数、时长、沉积/输出分配、剖面证据与流证据。编排器不推断冰是否存在，不根据海拔、气候、谷形自动补冰，不替调用方分配库存，也不校准系数。

## 原子结果与边界

不可变 `Result` 保留输入剖面及其来源证据、显式流证据。成功时同时发布网格指纹、完整流结果和完整侵蚀账本；失败时三者全部为 `null`，不泄漏部分网格、速度或账本。既有结果内部列表均通过不可变复制封装。

无效参数和零驱动力返回 `REJECTED`。非完成流按原状态返回 `WORK_BUDGET`、`SWEEP_BUDGET`、`UNSUPPORTED_RANGE` 或 `CANCELLED`，不运行侵蚀账本。取消检查覆盖建网前后、求流后、账本内部及最终发布前；线程中断也返回 `CANCELLED`，保留中断标记。

这仍是未校准、单位沿流宽度的显式横断面诊断，不是古冰存在证据、冰量演化、完整冰川侵蚀地貌或世界内运行验证。`COMPLETE` 表示现有有限预算数值求解满足其收敛合同，不表示输入来源获得独立认证。

## 专项验证

执行 `python tools/verify_s2_model.py --only S2GlacialSectionScenarioTest`：通过 **51 checks**。仅执行本阶段专项主程序；编译现有纯 S2 源码以检查兼容性，没有重复运行昂贵的既有完整测试集。

专项包括显式合成 V 形高寒剖面成功路径、重复求解确定性、剖面证据和几何配对、有限库存与固体守恒、零驱动力拒绝、工作/迭代预算不完成、非法参数、缺失库存、立即/求流中取消、线程中断及结果列表不可变。首轮默认沙箱创建临时 `classes` 目录遇到 `WinError 5`；获准在沙箱外运行相同命令后通过。

证据：`work/s2-model/run-su16ad4k/results.json`，包含源码前后 SHA-256、编译/专项执行退出码和 `minecraft_tested: false`。Gradle 新增 `verifyS2GlacialSectionScenario` 并接入 `check`；本阶段未执行完整 Gradle 或 Minecraft 客户端。
