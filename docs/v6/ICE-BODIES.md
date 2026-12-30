# 冰体逐米追踪 / Connected ice survey

在冰面、积雪或表碛正下方找到冰层，按真实方块的面接触追踪到边缘。命令只测量指定点所属的连通冰体。轨迹可以跨多个区块和生成域。没有认定同一冰体必然属于一条运动冰川。

Run from the repository root with JDK 25. The [standalone utility](PLAYTEST-0.4.0-v6.8.md) accepts the same arguments after `java -jar GeoLabSurvey.jar`. Use new output paths. The last example is a smaller geothermal body with cavities under the ice.

```sh
java tools/V6Model.java ice build/ice73 73 -655 171
java tools/V6Model.java ice build/ice51338 51338 462 -676
java tools/V6Model.java ice build/portal51338 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE
python3 tools/verify_v6_ice.py build/ice73 build/ice51338 build/portal51338
```

默认运行[格式 10](PLAYTEST-0.4.0-v6.10.md)。复现下表时请给上述三条 Java 命令分别追加 `--format 8`。The default is format 10. Add `--format 8` to each Java invocation to obtain the baseline below.

## 格式 8 基线 / Format 8 baseline

| 种子 / Seed | X, Z | 气候 / Climate | 面积 / m² | 净冰量 / m³ | 均厚 / m | 最厚 / m | 冰下空腔 / m³ |
|---|---|---|---:|---:|---:|---:|---:|
| 73 | −655, 171 | Dc 42.5 Im-B w | 124749 | 2907633 | 23.31 | 35 | 1181 |
| 51338 | 462, −676 | Dc 42.5 Im-B w | 115944 | 2551290 | 22.00 | 37 | 286 |
| 51338 | 462, −676 | Dc 43 Im-C w | 6579 | 93912 | 14.27 | 26 | 157 |

[追踪程序](../../src/test/java/com/geolab/worldgen/v6/survey/IceBody.java)逐区块读取经主检查器验证的地形。每柱的净冰层从 `ground_y + cavity_m + 1` 到 `upper_y`，含两端。上下界间逐米核对蓝冰、普通冰或密实冰材质。两柱须水平共边且至少有一个相同高度的冰格才连通。接触角、地表重叠投影和空腔水均不构成冰桥。

Each column has one contiguous interval of physical ice. Count every occupied metre once. Exclude supraglacial debris, snow, basal water and air. The ground under debris-mantled ice is the actual substrate beneath its core. A component can cross an ice divide or include a disconnected-from-flow remnant. There is no velocity criterion.

- `ice.csv` 列出所有连通冰柱。All member columns, sorted by Z then X.
- `margin.csv` 记录四邻中不属于该冰体的每一柱。The complete one-cell perimeter, including holes and separate ice at other elevations.
- `ice.properties` 记录存档格式、气候、面积和净体积。Metadata and checked chunk count. Divide volume by plan area to obtain mean thickness.
- [独立核查](../../tools/verify_v6_ice.py)沿垂向区间重建连通性并检查周界有无缺口。The Python 3.10+ check uses only the standard library. [Regression tests](../../src/test/java/com/geolab/worldgen/v6/survey/IceBodyTest.java) include a one-layer contact, a cavity, a diagonal, boundary truncation and a second start point.

单次上限 600,000 根冰柱和 6,000 个区块。触及限制仍有未决范围时停止，不发布部分体积。A survey fails without a total if it would exceed these limits or cross the world boundary. No automatic extrapolation is applied to large ice fields.

## 参考尺度 / Observational scale

Fischer 与 Kuhn 在奥地利测量 64 条冰川。按 [原文表 3，第 186 页](https://doi.org/10.3189/2013AoG64A108)，取清单面积小于 0.5 km² 的 8 条，面积 0.069–0.480 km²，平均厚度 10–79 m。最小的两条 Grinner Ferner 和 Schwarzmilzferner 分别为 11 ± 8 和 12 ± 9 m。Nillkees 面积为 0.159 ± 0.008 km²，均厚 22 ± 6 m。第三处游戏冰体小于整个参照范围。

In this study GPR measurements from 1995–2010 were interpolated and adjusted to the glacier inventory for mean thickness. The published maximum remained at the survey epoch. Inventory divides and the six-face criterion above differ. These are independent scale references with considerable uncertainty. The two game seeds do not replicate an Austrian glacier, and the data do not establish an optimal transverse profile.

[实时状态 / Status](README.md) · [AGPL-3.0-only](../../LICENSE)
