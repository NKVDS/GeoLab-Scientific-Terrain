# 冰体逐米追踪 / Connected ice survey

在冰面、积雪或表碛正下方找到冰层，按真实方块的面接触追踪到边缘。命令只测量指定点所属的连通冰体。轨迹可以跨多个区块和生成域。没有认定同一冰体必然属于一条运动冰川。

Run from the repository root with JDK 25. The [standalone utility](PLAYTEST-0.4.0-v6.8.md) accepts the same arguments after `java -jar GeoLabSurvey.jar`. Use new output paths. The last example is a smaller geothermal body with cavities under the ice.

```sh
java tools/V6Model.java ice build/ice73 73 -655 171
java tools/V6Model.java ice build/ice51338 51338 462 -676
java tools/V6Model.java ice build/portal51338 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE
python3 tools/verify_v6_ice.py build/ice73 build/ice51338 build/portal51338
```

默认运行[格式 11](PLAYTEST-0.4.0-v6.11.md)。复现下表时请给上述三条 Java 命令分别追加 `--format 8`。The default is format 11. Add `--format 8` to each Java invocation to obtain the baseline below.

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

## 格式 11 的采样与误差 / Sampling and uncertainty

[同一格网的所有命中冰体与交互剖面 / All grid hits and cross-sections](ICE-GRID.md)

[六个新种子](data/ice-selection-11.csv)使用相同 Dc、42.5°、Im-B、w 和深切山地。每个种子在 X、Z 各 −1024 至 1024 m、间隔 128 m 的 289 个格点选出净冰最厚的第一个点，按 Z 和 X 递增。选点先于追踪，冰体范围不受采样格网限制。较大片、局地厚冰更可能入选。六次追踪都闭合。与原来三处合并见[净冰与参考值](data/ice-envelope-11.csv)。

The eight [Austrian observations](PLAYTEST-0.4.0-v6.9.md) give a central mean-thickness coefficient of 33.4269 for area in km² raised to 0.375. Taking the reported mean thickness minus its uncertainty and area plus its uncertainty for each glacier gives the lowest possible median coefficient, 25.0958. Reversing both signs gives 48.8304. Checking all 65,536 combinations of the sixteen input endpoints yields the same extrema. This is a sensitivity envelope with no assigned coverage probability. The observations describe other glaciers.

九处中只有四处在 0.069–0.480 km² 的观测面积范围内。种子 50002、51338、73、52675 的均厚分别比中心曲线高 1.801、2.616、3.053、4.774 m，仍在输入误差端点形成的包络内。参考数据本身的留一绝对误差中位数为 6.401 m。其余五处拒绝外推。样本偏向厚冰，这些结果不足以支持把所有生成冰厚统一调低。

在新目录复现，使用 JDK 25 和 Python 3.10+。Run at the project root. If a survey fails, keep the incomplete result separate and inspect the reported limit.

```sh
set -e
out=build/ice11
mkdir -p "$out"
java tools/V6Model.java survey-jar "$out/model.jar"
java -cp "$out/model.jar" tools/V6IceSample.java 50001 50002 88341 63013 71717 52675 > "$out/selection.csv"
cmp "$out/selection.csv" docs/v6/data/ice-selection-11.csv
while IFS=, read -r seed fmt samples hits x z depth; do
  if test "$seed" = seed || test "$depth" = 0; then continue; fi
  java -jar "$out/model.jar" ice "$out/new-$seed" "$seed" "$x" "$z" --format "$fmt"
done < "$out/selection.csv"
java -jar "$out/model.jar" ice "$out/base-1" 51338 462 -676 --format 11
java -jar "$out/model.jar" ice "$out/base-2" 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE --format 11
java -jar "$out/model.jar" ice "$out/base-3" 73 -655 171 --format 11
python3 tools/assess_v6_ice.py "$out/assessment.csv" "$out"/base-* "$out"/new-*
cmp "$out/assessment.csv" docs/v6/data/ice-envelope-11.csv
```
