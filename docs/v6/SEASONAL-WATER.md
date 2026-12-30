# 冰斗湖退水实验 / Tarn storage under seasonal evaporation

在种子 73 的临界湖，满池需要的日蒸发上限为 **0.451 mm**。把夏季参考值换为 **1.694 mm**，原有 5,423 m³ 湖水中有 3,399 m³ 能靠大池自身的年收支维持。若大池的盈余全数越过内鞍部，小池还可保有 521 m³。另四处对照湖仍可蓄满。实验固定[格式 8 的地形](PLAYTEST-0.4.0-v6.8.md)、粉砂与渗透率，仅读取已有的满池投影。

The critical basin separates into two pools when the water level falls one metre. At least **85.47%** of the large pool's annual surplus must reach the smaller pool to support its 521 m³ stage. This experiment leaves all world generation and saved formats unchanged.

![同一地形的原湖、各池独立和允许鞍部输水三种水深 / Three depth maps on one bed](figures/water-73.png)

每次运行都生成 `water.png`。橙色为原来被水覆盖的湖底，红圈为输水路径。水深色标与比例尺在三幅图中一致。All maps use the same scale and depth colours. Orange marks exposed bed. A ring identifies the transfer path when present.

## 复现 / Reproduce

在仓库根目录使用 JDK 25 和 Python 3.10+。使用独立调查工具时将 `java tools/V6Model.java` 换为 `java -jar GeoLabSurvey.jar`。每次指定新目录。Use fresh output paths and the default climate Dc 42.5 Im-B w DEEPLY_INCISED_RANGE.

```sh
java tools/V6Model.java water build/lake-balance 73 -1089 2120
java tools/V6Model.java water build/lake-control 73 -421 -358
python3 tools/verify_v6_water.py build/lake-balance build/lake-control
```

| X, Z | 原满池年余量 / Default m³/yr | 季节蒸发下满池年余量 / Seasonal m³/yr | 原容积 / Original m³ | 分池独立 / Direct m³ | 允许输水 / Routed m³ |
|---|---:|---:|---:|---:|---:|
| −1089, 2120 | +29.09 | −269.80 | 5423 | 3399 | 3920 |
| −421, −358 | +1796.97 | +1549.07 | 3605 | 3605 | 3605 |
| −275, −624 | +917.67 | +762.99 | 2522 | 2522 | 2522 |
| −509, 1571 | +1008.81 | +866.25 | 4136 | 4136 | 4136 |
| −658, 2061 | +816.49 | +668.75 | 2532 | 2532 | 2532 |

- [逐列回读](../../src/test/java/com/geolab/worldgen/v6/survey/WaterStudy.java)生成 `storage.csv`，含岩面、沉积顶、气候、岩石渗透率和三种水深。每格面积为 1 m²。水下岩面至沉积顶之间的厚度不随退水而改变。
- `pools.csv` records every D4 component at every integer stage, including annual fluxes, storage and both selections. `saddle.csv` appears only for a proved transfer. `water.properties` records the original world, forcing and results. A zero thaw period gives an undefined threshold (`NaN`).
- [独立校核程序](../../tools/verify_v6_water.py)从单元表沿扫描线合并连通水体，用反正弦重算融期，校验逐层库容、通量、输水和逐格结果。It takes the full-stage runoff as input. Its upstream routing is [tested separately](../../src/test/java/com/geolab/worldgen/v6/V6CirqueRunoffTest.java).

## 数据与留出误差 / Evidence and holdout

[Hood, Roy & Hayashi (2006), Table 1](https://doi.org/10.1029/2006GL026611)（[原文第 4 页](https://www.gwfnet.net/sites/ip3/download/publications/Hood_et_al_GRL_33_2006.pdf#page=4)）给出加拿大 Lake O’Hara 在 2005 年 7、8、9 月的蒸发估计 62、43、63 mm。6 月记录不完整。用 7、8 月的 62 天求日均值 105/62 mm。保留 9 月检验，得 50.81 mm，比表中低 12.19 mm（19.35%）。该文 §3 的 Priestley–Taylor 估计依赖净辐射、气温和热储量变化。未计平流热损失可能造成高估。

The reference is a 0.26 km² alpine lake with a 42 m maximum depth and important groundwater inputs. Its published evaporation is an energy-based estimate. The held-out September discrepancy and the scale difference preclude claims of validated evaporation rates for these much smaller generated tarns. No observed groundwater flux was transferred.

## 水量核算 / Water accounting

[计算程序](../../src/test/java/com/geolab/worldgen/v6/survey/V6SeasonalLake.java)以水面海拔 `Y + 1024` m 校正年均温 T。年温为振幅 A 的正弦曲线。季节跨越零度时，正温天数为 `365.25 × acos(−T/A) / π`。水面蒸发为逐列正温天数乘参考日蒸发量。正温天数仅近似开阔水期。尚未计算融冰潜热、湖水热惯性、地下水补给和储水跨年变化。

For every integer water level, include cells whose sediment surface is strictly lower. Sum their depths for storage. Subtract evaporation and the [existing saturated leakage estimate](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineCirqueBasin.java) from annual precipitation and proven runoff. At the outlet, retain the existing bank and upland contributions. Below it those paths have no proven receiving pool, so omit them. Select the highest nonnegative balance for each separate component, never counting a lower subset twice.

临界湖的外槛 Y=2342。大池在 Y=2341 有 +790.52 m³/年盈余。小池同高时缺 839.64 m³/年，降到 Y=2340 后缺 675.65 m³/年。由大池水面经 (−1081, 2107) 的内槛到达小池，沿途水头不升高。只在外槛下 1 m 刚好分成两池且路径成立时才试算单次输水。假设无损时，两池相抵后余量为 +114.88 m³/年。此余量不代表向外排水量。

“Direct” uses no transfer. “Routed” tests lossless delivery at one proved internal saddle, without reusing the surplus. Multiway splits are unresolved. Storage is a supportable whole-metre scenario. A positive residual below a sill may instead raise the level fractionally. Zero means no supported metre of water in this calculation. Sub-metre ponds, time to fill or drain and flow capacity through the saddle remain unknown.

[回归测试 / Regression tests](../../src/test/java/com/geolab/worldgen/v6/survey/V6SeasonalLakeTest.java) · [实时状态 / Status](README.md) · [AGPL-3.0-only](../../LICENSE)
