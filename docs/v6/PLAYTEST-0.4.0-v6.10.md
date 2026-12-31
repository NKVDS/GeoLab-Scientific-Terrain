# GeoLab 0.4.0-v6.10 · 冰下空腔与冰面响应 / Basal openings and ice cover

本页记录格式 10。使用[当前工具](PLAYTEST-0.4.0-v6.11.md)时，给未指定格式的调查命令追加 `--format 10`。Append `--format 10` to reproduce examples that use the former default.

种子 **88341** 的高地热谷冰在 X = 731、Z = 545 → 546 处有两根相邻柱，岩床都在 Y = 1733。旧规则让一格融水沟的信号乘上整层冰厚，前一柱完全失冰，后一柱冰层高 23 m。[格式 10](../../src/main/java/com/geolab/worldgen/v6/core/V6WorldIdentity.java)将区域热响应、局部开腔与顶板下沉分开。现在冰层高 25 和 26 m，减去 1 和 2 m 的底部水或空气，**两柱净冰均为 24 m**。

At the same location, the rendered surface step falls from 23 m to 1 m. All six paired survey windows retain their bedrock heights and surface rock types. No output height filter was applied. The orange series uses format 9 and the blue series uses format 10. These are separate generations with the same input, not observations of change over time.

![地热、山脊与粒雪的逐米净冰厚 / Paired maps and profiles](figures/ice-support-88341.png)

## 作用尺度及依据 / Scales and evidence

- [谷冰横断面](PLAYTEST-0.4.0-v6.9.md)及区域热减薄保留。新规则沿山脊暴露度 0…0.56 逐步减薄，原范围为 0.32…0.56。[粒雪供给](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/GlaciatedAlpineModule.java)用 X、Z 各 ±12 m 的岩床高差计算 24 m 尺度坡度，避免 4 m 小陡坎控制整层粒雪。积雪、节理、局地诊断与裂隙仍使用原尺度。粒雪的地热响应由 90 至 105 mW/m² 连续过渡。
- [局部开腔](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineBasalMelt.java)只作用于地热塌陷冰川。取原塌陷边缘上升段和融水沟中较强的信号，乘 3 m 得到开腔量 D，不超过可用冰厚 H。局部下沉量取 D × p / (1 + (H / 19 m)²)，p 为原塌陷指数。净冰厚取整 H − D，冰层总高取整 H − 下沉量，两者之差为水与空气共用的洞高。净冰薄于 4 m 时令顶板完全落下，不凭空补冰。此处守恒的是单次局部开腔的厚度账目。
- [Naegeli 等，2014](https://doi.org/10.1111/geoa.12059) 在斯瓦尔巴 Tellbreen 的 Feather Cave 入口记录约 20 m 宽、3 m 高，深入约 125 m 至 A5 时约 10 m 宽、1 m 高。这里以入口高度选取米级开腔尺度。实测对象是冷冰川切割闭合通道，不能据此标定暖底冰川的开腔频率、形状或能量来源。
- The 19 m scale comes from the existing pitting field. The closure fraction is a local hypothesis motivated by the scale dependence of [basal-to-surface transmission](https://doi.org/10.1029/2002JB002107). It is not a solution of the flow equations. Neither 19 m nor the 24 m firn span, ridge response or roof threshold was fitted to that paper.
- [冰底热量](../../src/main/java/com/geolab/worldgen/v6/carrier/V6CommandDiagnostics.java)按 [Katla 研究采用的热量换算](https://www.cambridge.org/core/journals/annals-of-glaciology/article/geothermal-activity-in-the-subglacial-katla-caldera-iceland-19992005-studied-with-radar-altimetry/0975FF6F8E87CB146A3AED2466FABE83)计算，冰密度 910 kg/m³，熔化潜热 335,000 J/kg。若冰已达压力熔点且全部地热用于融冰，105 mW/m² 在 365.25 天内至多融化 **10.87 mm 冰**。这只给出地热分量的上界。区域减薄与局部几何都没有给定持续年数，未求解传热、摩擦、水流热输送和冰流补给。
- The command reports the geothermal contribution in millimetres of ice per year, excluding advection and friction. Field geometry is used only as an analogue. Air connectivity does not demonstrate discharge, and standing water under the ice is not an annual flux.

## 实测与反例 / Paired measurements

[完整 CSV](data/ice-support-windows.csv) 每版有 6 个 176 × 176 m 样地，合计 185,856 根柱。统计左右、前后相邻且至少一柱有冰的格对。冰层总高含底部空腔，净冰厚从实际材质重新累加。15 m 仅供比较，不参与生成。各行显示格式 9 → 10。

| 位置 / site | 种子、X、Z | 最大冰层总高差 m | 净冰厚差 > 15 m 的边数 | 净冰量 m³ |
|---|---|---:|---:|---:|
| 地热谷冰 / warm bed | 88341, 731, 546 | 27 → 6 | 70 → 0 | 842,963 → 864,200 |
| 山脊 / ridge | 73, −934, 569 | 21 → 11 | 76 → 0 | 469,243 → 427,120 |
| 粒雪 / firn | 50002, 221, −847 | 17 → 6 | 4 → 0 | 263,889 → 261,885 |
| 极地 / polar | 88341, 731, 548 | 22 → 5 | 31 → 0 | 635,510 → 654,382 |
| 洞口区 / portal area | 51338, 460, −673 | 6 → 6 | 0 → 0 | 51,998 → 52,108 |
| 冰面水塘 / pond | 51338, 1098, −1883 | 9 → 9 | 0 → 0 | 522,948 → 520,341 |

Across these selected windows the number of steps above 15 m goes from 183/257,057 to 0/257,797 for the gross ice interval, from 181 to 0 for net ice and from 272 to **14** for the surface. The ridge still has a 19 m surface step. The pond retains 104 m³ of standing water. The summed cavity volume rises from 6,573 to 7,707 m³. This remains an uncalibrated response. The samples include two climates on overlapping coordinates and are not a regional volume inventory.

同一种子 51338，原洞口 (460, −673) 现在有 1 m 水和 1 m 空气，但空气已封闭。新洞口 (467, −677) 在 Y = 2421 有融水，Y = 2422 的空气通到 (467, 2422, −676)，上方有 4 m 冰。格式 8 和 9 的旧通道分别保留在相应存档中。[模型检查](../../src/test/java/com/geolab/worldgen/v6/modules/alpine/V6IceContactTest.java)同时验证三版的地层和连通性。

## 复现 / Reproduce

在项目根目录使用 JDK 25，输出到新目录。交付包已含独立测量程序。图表另需 Python 3.10+、NumPy 和 Matplotlib。The independent tool runs the production column pipeline. It cannot be installed as a mod.

```sh
java tools/V6Model.java verify
java tools/V6Model.java survey-jar build/GeoLabSurvey.jar
jar=build/GeoLabSurvey.jar
java -jar "$jar" explain 51338 467 -677 Dc 43 Im-C w DEEPLY_INCISED_RANGE
java -jar "$jar" explain 51338 460 -673 Dc 43 Im-C w DEEPLY_INCISED_RANGE
for v in 9 10; do
  dir="build/support$v"
  for site in 'geo 88341 731 546' 'ridge 73 -934 569' 'firn 50002 221 -847' 'pond 51338 1098 -1883'; do
    set -- $site
    java -jar "$jar" survey "$dir/$1" "$2" "$3" "$4" Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU --format "$v"
  done
  java -jar "$jar" survey "$dir/cold" 88341 731 548 F 71 Im-C f DEEPLY_INCISED_RANGE --format "$v"
  java -jar "$jar" survey "$dir/portal" 51338 460 -673 Dc 43 Im-C w DEEPLY_INCISED_RANGE --format "$v"
  for s in "$dir"/*; do python3 tools/verify_v6_section.py "$s"; done
done
python3 tools/compare_v6_support.py build/support9 build/support10 build/results
java -Xmx1450m -cp "$jar" tools/V6IceTransects.java 9 10 63013 71717 73 50001 50002 88341
```

## 完整冰体与跨种子复测 / Connected bodies and extra seeds

沿[真实冰块的六面连通性](ICE-BODIES.md)追踪，以下 3 处均补查了一圈非成员柱。独立读回 CSV 再算体积，参考曲线与[格式 9 的八个奥地利小冰体](PLAYTEST-0.4.0-v6.9.md)保持一致。按两处 Im-B 的实际面积比较，平均厚度与外部参照值之差略有增加。结果支持局部形态改进，未显示整体冰厚标定精度提高。

| 种子、起点、气候 / start | 面积 m² · 9 → 10 | 净冰体积 m³ · 9 → 10 | 模型均厚减参考值 m · 9 → 10 |
|---|---:|---:|---:|
| 73, −655, 171, Dc Im-B | 125,140 → 125,034 | 2,295,754 → 2,298,273 | +3.013 → +3.053 |
| 51338, 462, −676, Dc Im-B | 115,764 → 113,989 | 2,009,043 → 1,985,822 | +2.463 → +2.616 |
| 51338, 462, −676, Dc Im-C | 6,424 → 6,386 | 58,464 → 58,520 | 超出参照范围 / outside range |

```sh
java -jar build/GeoLabSurvey.jar ice build/body73 73 -655 171
java -jar build/GeoLabSurvey.jar ice build/body51338 51338 462 -676
java -jar build/GeoLabSurvey.jar ice build/bodyWarm 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE
python3 tools/compare_v6_ice.py build/body73 build/body51338 build/bodyWarm
```

[跨种子测线](data/ice-support-transects.csv)在 3 种气候各跑 10 条测线，每版共 437,760 次采样，交点重计。旧 4 种子（73、50001、50002、88341）格式 9 统计和 b3ff815 完全相符。另选 63013、71717，在调整地形后才加入。新两种子的 145,920 次采样中，冰层总高差超过 15 m 的边数从 2/34,034 降到 0/33,715，地表落差超过 15 m 从 21 对降至 9 对。

The [paired transect run](../../tools/V6IceTransects.java) checks matching rock height and type at each sample. Across **all six seeds**, gross and net steps above 15 m each fall from 7/96,722 to 0/95,849. Maximum gross thickness step drops from 23 to 13 m. Surface steps above 15 m fall from 64 to 26 but the largest is still 23 m. Samples containing ice fall from 96,109 to 95,260. Changes to the footprint affect the denominator. These diagnostics do not guarantee a global slope limit.

### 三维切片 / Matched sections

[固定相机比较](../../tools/compare_v6_sections.py)在 Blender 4.3.2 重新导入两版 GLB，核对 5,814 和 6,948 个有向材质界面。49 × 12 m 剖块的 1,043 段岩床一致。这里特意切过旧版深缺口，局部净冰量从 7,595 增至 14,538 m³。整个地热样地的增幅只有约 2.52%。Open the resulting HTML offline, drag the divider and select X = 731, Z = 545. The two models use an identical camera and world frame.

```sh
for v in 9 10; do
  blender --background --factory-startup --python-exit-code 1 --python tools/render_v6_section.py -- "build/support$v/geo" "build/block$v" --bounds -25 23 -12 -1 --frame-y 1683 1787 --width 1280 --samples 20 --blend
done
blender --background --factory-startup --disable-autoexec --python-exit-code 1 --python tools/compare_v6_sections.py -- build/support9/geo build/block9 build/support10/geo build/block10 build/compare.html
```

完整 NeoForge 构建、NBT、真实游戏中的重开与流体、客户端视觉和飞行性能仍待验证。The official NeoForm Runtime dependency returned HTTP 403 in this environment. Native checks remain pending.

[构建 / Build](../../gradle.properties) · [实时状态 / Status](README.md) · [AGPL-3.0-only](../../LICENSE)
