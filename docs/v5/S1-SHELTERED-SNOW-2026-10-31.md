# S1 有限上风遮蔽雪试验

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

状态：v33 数值场景与 v3 单次风暴雪模型已通过专项、真实无窗口专服新建/保存/独立 JVM 重开，并随 `.40` 安装至原 PCL2 实例。客户端观察仍 pending。F30/F31 **部分实现、未验收**；完整验收仍为 `0/79`、`0/6`。

## 身份与范围

- 场景模型：`v5-s1-inherited-finite-source-fill-sheltered-snow-history-v33`。
- 雪模型：`v5-s1-finite-storm-snow-v3-upwind-shelter`，显式 `compileSheltered` 入口；v2 `compile` 及其身份仍独立保留。
- v33 使用 v26 的有限来源填积地形和物理历史，重新绑定场景身份后计算 v3 雪。逐格遮蔽诊断属于 v3 结果并绑定其指纹。
- 本模型是未校准的有限事件闭合，不是风场求解，也不是对 Winstral、Elder 和 Davis（2002）[Spatial Snow Modeling of Wind-Redistributed Snow Using Terrain-Based Parameters](https://journals.ametsoc.org/view/journals/hydr/3/5/1525-7541_2002_003_0524_ssmowr_2_0_co_2.xml) 的扇区指标或回归模型的复现。上风最大坡角只提供指标类别上的启发；这里的单射线、短 fetch 和质量守恒输送是本项目自己的近似。

## 有限事件计算

在一米网格的单元中心采样最终地表高程。每个单元沿风行进方向的反方向，仅追踪**一条**上风射线；整数距离步进后将坐标取整，重复命中的格子跳过。实际水平距离 `hypot(dx,dz)` 必须不超过 `fetchMetres`，而输入 fetch 上限为 32 m；超出有限域不外推。

对每个有效上风样本计算 `atan2(upwindHeight - currentHeight, hypot(dx,dz))`，取其带符号最大值作为遮蔽角 `shelter`；没有有效样本时为零。正值表示该射线上存在高于当前单元的上风地形，负值不被强制改成零。

原有供体可移动比例乘以 `1 - clamp(max(shelter, 0) / atan(0.5))`，其中 `clamp` 限制到 `[0,1]`。沿风向查找接收单元时，必须同时满足：接收单元 `shelter > atan(0.05)`、局部坡度 `< 0.7`、供体地表高于接收单元超过 `0.25 m`。v3 不再要求 v2 的局部风向坡度条件；这一选择允许较缓的背风凹槽成为候选接收区。没有增加降水、可移动比例、密度或 fetch 参数上限。

供体只能花费本次降雪一次，接收的雪不再次作为供体。移动量在有限域边界输出、域内接收或未解决悬留之间记账；随后对本地及接收库存施加有限温度指数融雪。保留的雪水当量按给定密度转换为原生整数雪层，超过层数上限或不足一层的深度保留为 `remainder`，不凭空消失。降水、雨、融雪、边界输出、悬留和保留库存闭合；原生层体积加 remainder 也与保留雪水当量闭合。单元数、工作量和取消检查均受限，v3 的额外射线与诊断工作计入预算。

## 已验证的数值结果

最终源码已重新编译运行 `verifyV5S1ShelteredSnow verifyV5S1ShelteredSnowScene verifyV5S1Snow verifyV5S1Scene verifyTallWorldContract verifyTallWorldRecipeGate verifyV5S1ProductionAdmission jar materialsSectionQaJar`，全部通过。固定场景为 seed 73 的 v26 对照与 v33，使用相同开发 forcing；以下不是现场观测或客户端结果。

| 项目 | 结果 |
| --- | --- |
| v2 对照与 v3 原生层数不同的单元 | 10,341 |
| 层数增加的最大四连通分量 | 3,000 单元 |
| `bare_exposed` | 20,816 单元 |
| 旧雪模型回归 | 65,601 checks |
| 默认场景回归 | 68,598 checks |
| contract / recipe / admission | 25 / 27 / 65 checks |

确定性指纹：

```text
v33 scene  a7ef52032aae4ee8eac9f08c663e79d8706f2cca571a45c3289aae950879815e
v3 snow    9a1ee8986066629d85e23ab42c54d8aa2f302ed7b4e1288ec2b05a889663db39
old snow   fb2163b62448c1ff5ceadc974661c3cecd943e4cde2f829b12e957cbe4275a6b
default    8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337
```

v33 的 C1 额外要求精确 development forcing；绑定正确 history/finalField、但降水为零的伪造雪快照必须被 C1 和归档写入共同拒绝。该限制不扩大到旧 v26/v2。专项还覆盖反向风解析角、取整后实际距离上限、重复样本、正融雪、独立的边界输出/悬留、取消和工作量边界。

上述计数和指纹只支持该固定输入及数值回归，不证明对其他地形、气象事件或种子的泛化。模型不模拟持续天气、再搬运接收雪、雪崩、压实或完整能量平衡，也不提供实测雪深精度保证。

## 原生世界与交付

trial `run-v5-s1-world-verification/trials/playtest40-sheltered-snow-20261031-a` 的 `fresh.properties`、`reopen.properties` 均为 `actual_world=true client=false`，同一 `.40` 包完成新建、保存及独立 JVM 重开。原生见证是四列增雪和一列邻近裸地；逐层核对全高方块及 v26/v33 相同底岩。四个增雪点分别为 `(-112,65)`、`(-113,65)`、`(-111,65)`、`(-112,66)`，均由零层变为一层；裸地 `(-112,64)` 保持零层。没有人工铺雪制造见证。

3000 m² 是快照计算的最大四连通增雪范围，不是全部 3000 列均经原生抽查。重开时，该雪探针在自身首次 `getChunk` 前直接检查保存的 FULL 区块；不声称整个重开进程此前从未加载这些区块。fresh/reopen 的 `sheltered-snow-sites-*.tsv` 逐字相同，SHA-256 `ba0cf150d0cfa26f5046625e95aa3117d99a907ebae9a15e5445ded16676f972`。

`.40` 产品 SHA-256 `915EDF45FDC878D1F5CDCC781141DBDE20509A49CDBA5CE40388E602A64D53EF`，原 PCL2 实例唯一活动 GeoLab 已回读匹配；实际 Sodium/Iris 无窗口类检查通过。安装、入口与复跑命令见 [.40 试玩说明](PLAYTEST-40-2026-10-31.md)。客户端可见性、GPU、FPS、长飞、OOM 和用户当前崩溃根因未验证；F30/F31 的其余内容与完整验收继续保留。
