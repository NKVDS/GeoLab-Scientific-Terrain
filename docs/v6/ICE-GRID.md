# 同一格网里的冰体 / Glacier sampling on a fixed grid

**最厚测点的位置会影响结论。** 种子 50001 中，格网上最厚的一根冰柱有 34 m，所属冰体面积 53,571 m²。最大的命中冰体面积 90,235 m²，四个测点只测到 9、18、22、19 m。追完整个边界后才发现它也有厚达 34 m 的冰柱。只从最厚测点出发会漏掉这条落在实测面积范围内的冰体。

[![同一格网两片冰和六组面积均厚对照 / Selection and thickness](figures/ice-selection-11.png)](figures/ice-selection-11.png)

## 六组预选样本 / Fixed sample

在[原来的六个种子](data/ice-selection-11.csv)上保持气候、地形、采样位置与格式不变。每个格网覆盖 X、Z 各 −1024 至 1024 m，间距 128 m。在 1,734 个位置中有 80 个命中冰块。对所有命中点按实际冰块的六面连通性去重，得到 [47 个完整冰体](data/ice-grid-11.csv)，合计 1,027,714 m² 和 15,301,380 m³。其中包括格网外延续的部分，不能直接除以格网面积求覆盖率。格点之间的冰体仍可能漏掉。

| 种子 | 格网命中点 | 独立冰体 | 落在参照范围的冰体编号 | 均厚差 m |
|---|---:|---:|---|---:|
| 50001 | 21 | 12 | 11 | +2.533 |
| 50002 | 17 | 9 | 2 | +1.801 |
| 88341 | 5 | 4 | 无 | — |
| 63013 | 6 | 5 | 无 | — |
| 71717 | 13 | 7 | 无 | — |
| 52675 | 18 | 10 | 1、5 | +1.832、+4.774 |

按每个格网的最厚测点取一个冰体，只有两处面积适用，平均差 +3.29 m。改为每个命中的完整冰体只计一次，有四处面积适用，平均差 **+2.73 m**，分属三个种子。两种统计有重叠，不能将差值视作已测出的总体偏差。四处都在参照输入误差端点构成的包络中。其余 43 处都小于参照面积下限，没有外推或填零。

The mean residual is model thickness minus the Austrian central curve. At the same grid locations the peak-only calculation uses two bodies and the full calculation uses four. Two eligible bodies belong to one seed. The positive residual persists, but the sample is size-biased and the [reference](ICE-BODIES.md) itself has a 6.40 m median absolute leave-one-out difference. A uniform reduction of ice thickness is poorly constrained. This survey preserves terrain 11, including lake, ice-roof and bedrock geometry.

## 操作与复算 / Reproduce

在项目根目录使用 JDK 25。数值校验和离线图集只需 Python 3.10+ 标准库。静态插图另需 NumPy 和 Matplotlib。请使用新的输出目录。交付版 JAR 支持同样的 `ice-grid`、`ice` 和 `explain` 命令。

```sh
set -e
out=build/ice-grid
mkdir -p "$out"
java tools/V6Model.java survey-jar "$out/GeoLabSurvey.jar"
for seed in 50001 50002 88341 63013 71717 52675; do
  java -jar "$out/GeoLabSurvey.jar" ice-grid "$out/$seed" "$seed" 0 0 --format 11
done
python3 tools/compare_v6_grid.py "$out/six" "$out/50001" "$out/50002" "$out/88341" "$out/63013" "$out/71717" "$out/52675" \
  --check-selection docs/v6/data/ice-selection-11.csv --page
cmp "$out/six/bodies.csv" docs/v6/data/ice-grid-11.csv
python3 tools/plot_v6_grid.py "$out/50001" "$out/six/bodies.csv" "$out/selection.png"
```

离线打开 `build/ice-grid/six/atlas.html`，选种子 50001，交替点“最大面积”和“最厚测点”。点击地图可选最近的实测冰柱，剖面只画该冰体的连续或分离部分。X 滑块依次选择当前行存在的柱。Z 滑块每次移动一米。测点选择规则可在下方表格切换。地图使用真实世界坐标和逐米厚度，纵剖面纵横比例不同。世界海平面 Y = −1024。

The [grid command](../../src/test/java/com/geolab/worldgen/v6/survey/IceGrid.java) accepts an output directory, world seed, centre X and centre Z. Append the usual five climate arguments or use the default Dc, 42.5°, Im-B, w, deeply incised range. It writes a complete component and its external ring only once. The grid summary is published after all requested traces finish. A bounded trace aborts the run. Use a fresh output path after investigating a failure. Body numbers follow the first hit in increasing Z then X order. They are local to each grid.

The [independent reader](../../tools/compare_v6_grid.py) verifies the reported ice volume, joins, external ring, coordinates and measured thickness. It rejects repeated columns, inconsistent probe assignments and a changed original peak. Air and basal water count as voids. The vertical interval ends at the ice surface below any debris cover. The colour scale is shared across the atlas. A disconnected remnant or frozen channel can form a small component, and the presence of connected ice alone does not establish glacier motion.

## 两个补充对照 / Two additional controls

将已有案例 73 和 51338 用同一格网补测，保留上文六组结果。两组增加 578 个采样点、32 个冰柱命中和 16 个完整冰体。[八组数据](data/ice-grid-controls-11.csv)共计 1,720,548 根冰柱、26,534,574 m³ 净冰。种子 51338 的 3 号冰体面积为 206,350 m²，净冰体积为 3,499,403 m³，均厚 16.959 m，参照值 18.496 m，差值 **−1.537 m**。仅取格网最厚点会选到同一世界的 7 号冰体，差值 **+2.616 m**。

八组共 63 个冰体，其中 7 个处于参照面积范围内，分属 5 个种子。按冰体等权，平均差 +2.153 m，中位数 +2.533 m。先按种子取平均再等权，平均差 +2.246 m。仅取峰值的 4 个适用冰体均偏厚，平均差 +3.061 m。选择方法影响偏差方向和大小的判断。两个补充种子来自已有案例，不能充当盲测。保留原有冰厚模型，避免在尚未厘清地形、气候和面积选择影响时统一减薄。

Both controls revisit known sites. In seed 51338, body 3 falls 1.537 m below the central curve while the peak-selected body 7 lies 2.616 m above it. Across eight grids, six of seven in-range bodies have positive residuals, with a mean of +2.153 m. The remaining 56 bodies are excluded from this comparison. The grids miss ice between probes and overrepresent larger bodies. These figures describe the sampled bodies only.

从上文六组格网继续 / Extend the six-grid run above

```sh
for seed in 73 51338; do
  java -jar "$out/GeoLabSurvey.jar" ice-grid "$out/$seed" "$seed" 0 0 --format 11
done
python3 tools/compare_v6_grid.py "$out/all" "$out/50001" "$out/50002" "$out/88341" "$out/63013" "$out/71717" "$out/52675" "$out/73" "$out/51338" --check-selection docs/v6/data/ice-selection-controls-11.csv --page
cmp "$out/all/bodies.csv" docs/v6/data/ice-grid-controls-11.csv
```

[AGPL-3.0-only](../../LICENSE) · [模型与游戏端状态 / Status](README.md)
