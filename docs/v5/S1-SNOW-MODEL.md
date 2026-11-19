# S1 有限雪事件模型

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

状态：**已接入有限静态试验模型和水雪耦合；未校准，未验收客户端。** 本文描述 `v5-s1-finite-storm-snow-v2-solar-horizon` 的固定默认配方。改动配方、方程、顺序或量化语义必须升级模型身份，旧试验存档不自动迁移。

## 事件边界与先后

输入是已冻结终态 PL 地形，不重放地质时期降雨。模型在终态地面每个完整 `1 m²` footprint 中心取一次线性插值高程，形成一次有限强迫事件；先判雪/雨相态，再对该次降雪做一次有限方向搬运，最后做一次度日融雪和原生层量化。接收的雪不会在同一事件内再次捐出。没有季节循环、后续天气、冰川、雪崩、压实、雪温/冷含量、液态持水、再冻结或能量平衡。

每格温度为：

```text
Tstorm = -4 C + (-0.0065 K/m) * (z_ground - 1000 m)
snowFraction = clamp((2 C - Tstorm) / 2 C, 0, 1)
SWE_snow = 0.06 m * snowFraction
SWE_rain = 0.06 m - SWE_snow
```

本默认配方把同一 `60 mm` 事件施加到所有完整 footprint，不是观测降水场；高程只改变相态。融雪温度按 `Tthaw = -2 C - 0.0065 K/m * (z_ground - 1000 m)`，温度指数融量先按 `max(Tthaw, 0) * 2 days * 0.003 m SWE/(K day)` 计算，再乘有限地形日照因子，最后由每格可用 SWE 上限截断。

地形日照因子是一个确定、有限的几何近似。太阳方位/高度和 `24 m` 地平线搜索距离为强迫输入；每个 footprint 用相邻高程差估计坡面法线，并把坡面直射入射量按同坡度平面归一化、截断到 `[0,1]`。沿太阳方位每米取最近网格样本，计算最高视线仰角；若它达到太阳高度角，直射项降至 `0.15`，否则为 `1`。该小底值仅是未分解漫射光的代理，不是观测比例。参数、搜索半径和逐格 `solarExposure` 均绑定结果指纹；工作预算显式计入地平线采样。这个分离的坡向入射与地形遮挡结构符合地形太阳辐射工具的常用建模组成，但这里没有大气、季节/昼长积分、反射、积雪反照率、短波/长波能量平衡或校准，因此不能解释为真实日照时数或融雪预测。参考：[ArcGIS Pro solar radiation analysis](https://pro.arcgis.com/en/pro-app/3.5/tool-reference/spatial-analyst/understanding-solar-radiation-analysis.htm)、[GRASS GIS `r.sun`](https://grass.osgeo.org/grass-stable/manuals/r.sun.html)、[GRASS GIS `r.horizon`](https://grass.osgeo.org/grass-stable/manuals/r.horizon.html)。

风搬运是**未校准、确定性的教学近似**，不是雪漂移物理或地形参数化：下风单位方向由一个方位角给出；移动率为 `0.6 * clamp(0.5 + directionalSlope + slope/2, 0, 1)`。有限 `16 m` 搜索中，第一个满足逆风坡度小于 `-0.05`、总坡度小于 `0.7`、相对供体低至少 `0.25 m` 的 footprint 接收移动量。离开有限域的记边界输出；域内 fetch 耗尽仍未落下的记悬移余量。供体仅花费自己的本地降雪，任何水/雪质量不得静默创造或丢弃。

## 物质量账与原生投影

SWE 使用 `m³ water equivalent` 账本，因为 footprint 面积为 `1 m²`。必须满足：

```text
precipitation SWE = rain + melt + boundary wind export + suspended + retained SWE
retained SWE = (realized snow volume + unrepresented depth volume) * density / 1000
```

默认密度为 `300 kg/m³`。雪深由 `depth = retained SWE * 1000 / density` 得到；投影只向下量化为 `floor(min(8, depth * 8))` 个原版雪层，每层 `1/8 m`，最多 8 层。小于一层的余量、超过 8 层上限的部分均留在 `unrepresentedSnowCubicMetres`，不会补足为可见方块。此误差账不代表连续雪深仍存在于 MC 世界。

雪存在时原生 `WORLD_SURFACE_WG` 增至雪方块上方，`OCEAN_FLOOR_WG` 仍指地表实体地面；雪层计入静态块列签名、独立 C2、出生点避雪搜索和场景/保存身份。首个正雪原生与真实世界样本必须同时对照裸地。

暖控制产生的雨相水和融水按 PL 线性基函数的实际足迹积分映射至终态水文。每个单位方形足迹先裁剪到方格内四个中心—角点扇形三角形，再在各交多边形上积分该三角形三个线性重心基函数，分别分配到中心及相邻角节点，最后按节点汇总为有限 `WaterReceipt` 一次性输入 `SparseFinalHydrology`。这不是把单位足迹整体按固定 1/3、1/6 分配；只有均匀覆盖整个求解方格时，汇总比例才对应全方格对偶面积比例。风输出、悬移雪和保留固态雪不计入液态水输入。2026-10-24 边界复核后，非出口外缘只能支持终态 PL 边较低端点以下的 containment head，不能视作高水墙。当前暖控制的液态水触及未支持外缘，结果为 `BOUNDARY_UNKNOWN`，原生计划以 `WATER_UNKNOWN` 拒绝；旧版本“全部出口排出”的数值不再作为当前实现的闭合证据。

这完成的是一次静态有限事件的水量耦合，不包含事件历时内的流量过程、入渗、蒸发、液态持水/再冻结或季节反馈；默认冷配方仍不产生雨/融水，因此不会凭空改变默认干态。正水量闭合不等于已形成湖泊、岸冰或原生水方块，也不代表参数经过观测校准或客户端验收。

静态气候策略是禁止未计划的过程，不是每 tick 恢复：管理群系的 `Biome.shouldSnow`/`shouldFreeze` 返回阻止结果，管理区域 `SnowLayerBlock.randomTick` 被取消。玩家放置、破坏和其他方块交互不因此禁用；验证应确认移除后保存重开仍缺失，而非后台补回。

## 依据、误差与验证边界

OGGM 官方 temperature-index 文档说明固态降水分相、正积温融雪等**模型类别**；本实现不是该模型的校准/复现，也没有从其借用任何实测参数：[OGGM monthly temperature-index model](https://docs.oggm.org/en/v1.6.2/mass-balance-monthly.html)。USACE HEC-HMS 参考资料将 SWE 与平均雪密度、雪深通过质量连续关系连接，并列出风硬化雪的密度示例；这支持转换公式与量纲，不证明本场景默认 `300 kg/m³` 或方位风规则现实准确：[HEC-HMS Snow Properties](https://www.hec.usace.army.mil/confluence/hmsdocs/hmstrm/snow-accumulation-and-melt/snow-properties)。

独立平面测试对线性融雪、雪雨二分、无风守恒、边界风输出、层数取整和余量做解析量对照；隆起地形反事实验证方位反转会改变同一单元遮阴/融量，均为有限模型逻辑检查，不是山地雪深或辐射观测校准。真实打包服存档、随机 tick、玩家编辑及客户端渲染/性能仍分开验收并如实报告。
