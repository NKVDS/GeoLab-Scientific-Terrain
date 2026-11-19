# v34 岩性分区的有限可崩解层

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

2026-11-01（Asia/Shanghai）。状态：**固定 seed73 的实际模型与一米映射通过；
显式数值实验，尚未进入预设、归档或原生世界。** 本轮推进 M05/M06/F07 的来源
库存与地形响应，不增加完整验收计数，仍为 `0/79、0/6`。

## 成因与输入边界

[v34 实验入口](../../src/main/java/com/geolab/worldgen/v5/V5S1HeterogeneousFailureLayer.java)
沿用 v26 的初始地形、材料强度、弱带侵蚀/黏聚力、气候、图、边界、四阶段时序和
所有资源上限，只替换每个来源节点的固定绝对层底：

```text
granite susceptible depth = 1 m
sandstone susceptible depth = 4 m
basalY(node) = initialBedrockY(node) - susceptibleDepth(node)
```

岩性直接取现有 `V5S1Lithology.at(seed,x,z)`，不移动材料带、不指定崩塌位置或
源数。1/4 m 是预声明、未校准的继承库存情景，**不是求解出的风化层、断裂深度或
实测岩性规律**。层底在演化前固定，进入 failure 指纹；暖期已切走的岩石先扣除，
干态失稳只能释放剩余库存。释放物仍由真实 dry failure → talus → 后期流水再搬运
→ 末期松散物稳定化产生最终源疤和堆积，没有终态挖坑/堆料后处理。

层底只限制 dry failure；后续流水仍可继续切岩。沉积再分配后的表面差可以超过
单个来源的层厚，不能据此推断来源超支，也不能假设各节点随层厚单调升降。

新身份为 `v5-s1-experimental-heterogeneous-failure-layer-history-v34`，默认 v17、
当前 `.40` 的 v33、既有归档格式与指纹保持不变。当前使用 v26 的雪 v2 数值路径，
不是新的背风雪/原生接线。公共 C1、模型调度及归档读写仍拒绝 v34；实验使用
显式 mesh/plan/failure 的 C1 重载，不暗中开放已有世界迁移。

## 对照结果

固定 `defaultScene(73)`：17×17 角点与 16×16 中心点，16 m 求解间距，256 m
有限域，66,049 个一米采样柱。没有搜索种子、增加事件预算或放宽容差。

| 来源层 | 实际失稳释放量（m³） |
|---|---:|
| 岩性分区 1/4 m 候选 | 16,747.537906 |
| 均匀 1 m 对照 | 2,111.759968 |
| 均匀 4 m 对照 | 23,384.310146 |

均匀 4 m 对照与旧 v26 的初/终节点、全部固体/水 transfer、预算和时序完全相同；
实验身份及指纹不同。候选与两个均匀对照都有真实几何差异，因此不是整体变薄或
仅改变元数据的结果。

| 候选减对照 | 最大绝对基岩差（m） | 最大绝对地表差（m） | 岩顶整数投影变化列 | 地表整数投影变化列 | >1 m 最大连通足迹（列） |
|---|---:|---:|---:|---:|---:|
| 均匀 1 m | 3.858807 | 8.961530 | 7,105 | 10,055 | 8,887 |
| 均匀 4 m / v26 | 3.981446 | 3.964703 | 3,983 | 6,629 | 5,392 |

足迹使用四邻接的一米采样列；计数不等于连续源疤面积或实际三维破裂面。
相对 v26 的最大基岩差位置是有限域坐标 `(120 m,136 m)`，不是已部署的传送点。
以下图直接读取完整配对连续场 TSV，未平滑、未手工绘制地貌；剖面经过该见证点。

![实际连续地形与两个均匀库存对照](evidence/v34-2026-11-01/terrain-comparison.png)

## 保留无效方案的证据

先检验了 `depth=1+3*(weakBand.streamMultiplier-1)` 的 1–4 m 弱带厚度。
该场在输入上确实不同，但 seed73 的有效来源未受其额外厚度影响：释放量、全部
终节点、transfer、连续场和一米映射均与均匀 1 m 对照完全相同，几何差为零。
因此这个方案被拒收，没有因为指纹不同就算作新地貌，也没有移动弱带来追求效果。
它保留为 `INHERITED_BAND` 反向对照。

## 验证与复现

[专项测试](../../src/test/java/com/geolab/worldgen/v5/V5S1HeterogeneousFailureLayerTest.java)
实际运行 **41,633 项**，覆盖四组完整场景：

- 相同初态、边界物理量、强度、release policy 和演化前缀；只有固定层底变化。
- 按 transfer 顺序独立回放逐源切岩；使用干阶段 `before` 再核对暖期后的剩余
  库存，干阶段岩体下降体积等于失稳账，不把最终岩面必须高于层底作为错误条件。
- 四阶段全部 COMPLETE；初态及每阶段前后都有严格下降至有证据出口的路径，
  retained runoff 均为零。最终 primal 与 routing-only 两类边的松散沉积稳定。
- 独立几何固体库存、外部供料及降雨积分闭合；候选固体残差
  `-4.9681e-11 m³`，水残差 `-7.0781e-8 m³`，沿用既有容差。
- 四组场景完整一米映射通过 C2；候选有米级连续变化与连通整数投影差，
  弱带反例的物理输出相同；实验公共准入/归档拒收。

[纯模型入口](../../tools/verify_v5_model.py)从空 class 输出明确编译 **56 份真实
源码**，九组全部通过，无 stub，源码运行期间未变：恢复预检208、prepared29、
F07 556、v26 735、v34 41,633、延拓622,779、雪快照65,601，以及两组实际背风雪/
v33归档检查。v17/v26/v33 的旧字节黄金值和 v33/雪指纹保持一致。

```text
python3 tools/verify_v5_model.py --work-dir work/heterogeneous-layer/reproduce
```

本次完整回执：`work/heterogeneous-layer/final/run-tniwy0jr/results.json`。
导出及绘图（将 `<run-directory>` 替换为纯模型入口输出目录；绘图额外需要
numpy/matplotlib，不是模型编译依赖）：

```text
java -Xmx2g -cp <run-directory>/classes com.geolab.worldgen.v5.V5S1HeterogeneousFailureLayerTest work/heterogeneous-layer/heightfield.tsv
python3 tools/plot_v5_heterogeneous_layer.py work/heterogeneous-layer/heightfield.tsv work/heterogeneous-layer/terrain-comparison.png
```

新增 Gradle 任务 `verifyV5S1HeterogeneousFailureLayer` 并接入 `check`，但本环境只有
Java21、缺少正式 NeoForge 依赖，**没有运行正式 Gradle/Java25 构建、原生区块、
fresh/save/reopen 或客户端**。本结果不证明跨种子/扩域成立，不证明完整源疤/走廊
形态、科学校准或渲染性能。数值检查与独立静态复核通过后，仍需针对明确玩法
入口完成原生和保存重开接线验证，才可考虑试玩模型准入。

当前没有新 `.41` 包、安装、玩家存档操作、提交或推送；历史 `.40` 交付不为本实验
提供运行背书。
