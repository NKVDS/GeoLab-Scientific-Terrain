# GeoLab 0.4.0-v6.9 · 谷冰川横断面 / Valley glacier cross-sections

本页的默认值指 V6.9。使用[当前工具](PLAYTEST-0.4.0-v6.11.md)复现时，为未指定格式的测量命令追加 `--format 9`。With the current survey tool, append `--format 9` wherever these examples omit the format.

[格式 9](../../src/main/java/com/geolab/worldgen/v6/core/V6WorldIdentity.java)沿谷壁逐渐减薄冰层。原格式 1 至 8 的未生成区块继续沿用各自规则。种子 73 的冰体中，两版共同覆盖的 **123,887** 根柱下岩床逐柱相同。下图橙线横穿同一位置。在 X = −728，净冰厚从 28 m 降到 12 m。在 X = −688，两版均为 29 m。此处 Z = 171。

The new section changes actual ice blocks, cavities, meltwater and supported cover. In this body the footprint grows 0.31% while ice volume falls 21.04%. The comparison uses separate projections of the same seed and climate. It describes a change of generation rule, not retreat over time.

![谷冰川旧版与新版横剖面和厚度分布 / Common-scale comparison](figures/ice-profile-73.png)

## 复现 / Reproduce

需要 JDK 25，独立工具也可将命令前缀换为 `java -jar GeoLabSurvey.jar`。最后一条绘图命令需要 Matplotlib 和 NumPy。其余 Python 校核使用 3.10+ 标准库。每个输出目录或图片路径均须新建。Use these commands from the source root. Compare the same point, climate and seed across both versions.

```sh
java tools/V6Model.java ice build/ice73-old 73 -655 171 --format 8
java tools/V6Model.java ice build/ice73 73 -655 171
python3 tools/verify_v6_ice.py build/ice73-old build/ice73
python3 tools/compare_v6_ice.py build/ice73-old build/ice73
python3 tools/plot_v6_ice.py build/ice73-old build/ice73 build/ice73.png
```

新世界选择冰川山地、Dc、42.5°、Im-B、w、深切峡谷山系，种子 73。以 `/geolab status` 核实 `/terrain-9`。在有权限的旁观模式查看测线 Z = 171，沿 X 从 −738 走到 −644。用 `/geolab explain -728 171` 检查一处边缘。以上为模型坐标，尚未在游戏中复拍。The independent JAR is an offline survey utility. It cannot be installed as a mod.

## 形成机制 / Geometric model

[厚度计算](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineIceContact.java)取地形骨架的横向距离 d，冰缘半宽 R 为槽谷半宽的 0.84 倍。格式 8 在槽谷半宽的 62% 以内保持同一横向系数。格式 9 采用抛物线谷底上近似水平冰面的理想断面，令相对厚度为 `max(0, 1 − (d/R)²)`。积分得到理想平均厚度为中心的 2/3。这个比例只描述施加局部过程前的横向系数。

[Ice supply, thermal loss and contact with firn](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineMicroforms.java) still act on the section. Local crevasses, runnels, debris insulation, sloping rock, branching and voxel rounding make the final cross-section asymmetric. The formula gives a dimensional shape prior. It does not solve ice flow, impose a flat world-space surface or conserve ice volume between versions. [The confluence calculation](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/GlaciatedAlpineModule.java) uses the same thickness profile.

## 同点比较 / Paired projections

按[连续冰块和完整周界](ICE-BODIES.md)识别冰体，扣除冰下水、空气、表碛和积雪。下表均为 `DEEPLY_INCISED_RANGE`，数值由格式 8 指向格式 9。A separate run with `--format 8` reproduces the old ice. Columns shared between the two footprints have identical bedrock heights. New margins can join or shed components.

| 种子、X、Z / Seed, X, Z | 气候 / Climate | 面积 / m² | 净冰量 / m³ | 均厚 / m | 最厚 / m | 空腔 / m³ |
|---|---|---|---|---|---|---|
| 73, −655, 171 | Dc 42.5 Im-B w | 124749 → 125140 | 2907633 → 2295754 | 23.31 → 18.35 | 35 → 34 | 1181 → 626 |
| 51338, 462, −676 | Dc 42.5 Im-B w | 115944 → 115764 | 2551290 → 2009043 | 22.00 → 17.35 | 37 → 35 | 286 → 178 |
| 51338, 462, −676 | Dc 43 Im-C w | 6579 → 6424 | 93912 → 58464 | 14.27 → 9.10 | 26 → 22 | 157 → 16 |

## 观测资料的约束 / Field comparison

[样本数据](data/austria-small-ice.csv)为 Fischer & Kuhn (2013) [表 3，第 186 页](https://doi.org/10.3189/2013AoG64A108)清单面积小于 0.5 km² 的全部 8 条冰川。保留表中原误差和最大厚度。均厚由探地雷达资料插值后按清单年代订正，最大厚度未作同样订正，故后者不参与拟合。按 [Bahr, Meier & Peckham (1997)](https://doi.org/10.1029/97JB01696) 谷冰川体积与面积的理论指数 1.375，除以面积得到均厚指数 0.375。[脚本](../../tools/compare_v6_ice.py)取各条 `H/A^0.375` 的中位数，面积以 km² 计，均厚以 m 计。经验参照为 `H = 33.4269 × A^0.375`。

Holding out each glacier in turn gives a median absolute difference of **6.40 m**, mean 12.46 m and worst 57.84 m (Lüsener Ferner Berglas, retained). The two larger model bodies differ from the area-conditioned reference by +7.99 and +7.10 m in format 8, versus +3.01 and +2.46 m in format 9. The geothermal body is outside the observed area range of 0.069–0.480 km². The script refuses to extrapolate its reference.

这个小样本参照只用于检验厚度量级。模型冰体的连通边界与实地分冰岭口径不同，年际变化和气候也未配对。拟合系数没有写入世界生成器。两个算例更接近参照值不能证明断面形状已获实地验证。The fitted coefficient is never fed into the generator.

## 冰下通道和水塘 / Air paths and ponds

```sh
java tools/V6Model.java explain 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE --format 8
java tools/V6Model.java survey build/ice-exit 51338 460 -673 Dc 43 Im-C w DEEPLY_INCISED_RANGE
java tools/V6Model.java survey build/ice-pond 51338 1098 -1883 Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU
```

- 旧格式在 (462, −676) 仍有 6 格长的出口。新格式此处冰下只剩一层水。新开口在 (460, −673)，底融水 Y = 2422，上方两格相邻空气通至 (461, 2423, −673)，入口上方有 4 m 冰顶。邻近 (459, −672) 仍有封闭空腔。
- The 176 × 176 m feeder survey retains the pond at (1098, −1883). Standing water in the survey changes from 106 to 104 m³. The maximum adjacent top step rises from 14 to 15 m. The maximum ice-thickness step stays at 9 m. [Both versions are exercised](../../src/test/java/com/geolab/worldgen/v6/modules/alpine/V6IceContactTest.java), including the old six-cell air path.

## 回归与范围 / Coverage and limits

JDK 25 运行 `java tools/V6Model.java verify` 通过 23 组检查，含 27,136 根历史格式参考柱。独立工具在两处 176 × 176 m 样地重读地层和出口。4 个另选种子 73、50001、50002、88341，各用 3 种气候、10 条测线，共 291,840 次柱采样。至少一侧有冰的相邻对中，冰厚跳变超过 15 m 的数量从 11/62,053 变为 5/62,688，地表跳变从 47 变为 43。最大冰厚跳变仍有 23 m，出现在种子 88341 的地热冰区。

The transect comparison covers the same sample coordinates in both formats. Its ice metric uses total ice-layer height, including basal cavities, unlike the net volume survey. Sampled counts include transect intersections. Results leave some sharp margins, especially in geothermal areas. Full NeoForge build, NBT, server reopening, fluid behaviour and client rendering remain unverified. The build environment blocked the official NeoForm Runtime 2.0.27 dependency with HTTP 403.


[格式 8 湖盆对照](PLAYTEST-0.4.0-v6.8.md)及[季节退水试算](SEASONAL-WATER.md)均可用本工具重现。生成器没有把外地湖泊的蒸发量设为世界默认值。冰缘宽度、供冰量及地热响应仍需跨气候检验。The old lake checks remain available. The seasonal evaporation experiment stays separate from the generator.

[构建配置 / Build](../../gradle.properties) · [实时状态 / Status](README.md) · [AGPL-3.0-only](../../LICENSE)

## 固定相机三维剖块 / Matched 3D cuts

从项目根目录用 JDK 25 和 Blender 4.3.2 运行以下命令，输出位置须为空。离线打开 `build/compare.html`，拖动上方分隔线可比较同一角度的两次生成。下方选择 Z 方向任一切面，再沿 X 取样。岩床高度使用世界 Y，净冰厚仅计冰、浮冰和蓝冰，不含积雪、碎屑、水和空腔。

```sh
for v in 8 9; do
  java tools/V6Model.java survey "build/v$v" 73 -705 159 --format "$v"
  blender --background --factory-startup --python-exit-code 1 --python tools/render_v6_section.py -- "build/v$v" "build/block$v" --bounds -39 36 -10 0 --frame-y 1986 2071 --width 1280 --samples 24 --blend
done
blender --background --factory-startup --disable-autoexec --python-exit-code 1 --python tools/compare_v6_sections.py -- build/v8 build/block8 build/v9 build/block9 build/compare.html
```

The [comparison script](../../tools/compare_v6_sections.py) reimports both GLBs, checks their material interfaces against the generated runs and compares the saved cameras and bedrock. Drag the divider in the offline HTML, choose one of 11 slices and probe any column. In the 76 × 11 m cut (X −744…−669, Z 149…159, Y 1986…2071) all 1,474 exposed bedrock intervals matched. Net ice fell from 20,190 to 16,236 m³ (−19.58%). This percentage describes the cut only. The whole connected body has different boundaries and a different volume change.
