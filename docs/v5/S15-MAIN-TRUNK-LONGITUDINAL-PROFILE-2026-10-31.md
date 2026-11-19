# S15 v22 主槽谷纵剖最小切片

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

v22 identity: `v5-s1-inherited-open-hollow-main-trunk-sill-chain-history-v22`.

本切片在 v21 弯曲主槽谷的同一有限网格、材料、历史和东侧出口上，加入独立的有界纵向剖面。`V5S1InheritedMainProfile` 只返回主槽中心线附近的非负降低量：seed 确定地选择 2–4 个有序浅盆中心，并对中心间距作有界抖动；盆地相对连续浅切槽更深，浅切槽表示盆间岩槛。端点值和一阶趋势均归零。最大降低为 1.5 m，绝不抬高 v21 初始基岩，也不改变拓扑、边界或材料参数。

该实现不调用 v3 `ValleyLongProfile`，也不复用其支谷逻辑。v17-v21 的模型与 NBT 身份仍被接受；v22 finite/playable identity 独立序列化，playable preset 指向 v22。专项 `verifyV5S1MainTrunkProfile` 检查端点连续、有界只减、东出口零库存排水、归档往返和身份兼容。

这是可玩生成链的最小工程切片，不是实测河谷校准或完整地貌验收；没有启动 Minecraft 或修改现有存档。
