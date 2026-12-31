# GeoLab 0.4.0-v6.11 · 冰缘薄冰 / Glacier margins

在种子 **50002**，Do、46.5°、Im-A、f、高海拔高原，观察 **(285, −853)**。岩床顶始终在 Y = 1836，上面有 1 m 冰碛。格式 10 在 Y = 1838–1840 填了 3 m 冰。平面图上四周也有冰，逐米切开才看出各柱高度互相错开。格式 11 在这里露出冰碛。两版分别从同一基础场生成。

At this firn margin the old ice has no shared face with the adjacent columns. The new surface exposes till at Y = 1837. In the interactive section, select X = 285 and Z = −853 to inspect the two runs. The 12 × 6 m cutaway contains 249 and 204 m³ of ice respectively. This deliberately selected detail shows a much larger fractional change than the complete surveys.

[![两处冰缘平面图与逐米剖面 / Two maps and cross-sections](figures/ice-margins.png)](figures/ice-margins.png)

## 判断依据 / Model and evidence

- [生成器](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/GlaciatedAlpineModule.java)在连续冰厚、开腔和河道计算后，按最终整米高度判断侧向接触。只检查谷冰、消融舌、表碛冰川、地热塌陷冰川、粒雪冰斗和悬挂冰斗中厚度 1–4 m、无水面、无空腔的候选柱，避开顶部限高区。5 m 是模型中水塘承托与最小空腔加冰顶的起点。
- 比较四个正交邻柱。共用一格高的冰面即可保留，角接触、空气、水和表碛均不能代替冰。若没有邻冰支撑且至少一侧岩床在 1 m 水平距离内下降 2 m 或更多，则不保留该柱的常年冰。沿用积雪规则的坡度比 1.32，以整米岩床计算时首次超过它的落差为 2 m。季节积雪仍单独计算。
- Neighbours use unfiltered primary projections. A probe cannot recursively erode another probe. A mutually connected pair therefore survives regardless of chunk order. The rule estimates local retention in a static world. It does not solve ice stress, avalanche runout, redistribution, meltwater routing or annual mass balance. The 2,057 m³ difference between realizations is **not** a runoff flux.
- 瑞士阿尔卑斯山[陡峭冻岩坡积雪研究](https://www.sciencedirect.com/science/article/pii/S0165232X16304268)在 50°–65° 的岩壁上调查了 27 个积雪剖面，发现坡向差异。它提示陡坡仍可能持雪。研究对象是积雪，未给出这里的薄冰厚度或坡降阈值。The Swiss snow profiles motivate caution about a slope-only cutoff. The geometric thresholds remain modeling assumptions.

## 六组对照 / Matched windows

每版共 185,856 根柱。下面将 176 × 176 m 的样地内部与边界分开。前两列为内部独立冰柱数。边界一列为框边另行确认消失的冰柱数。体积差包含两部分。全部结果见 [CSV](data/ice-margin-windows.csv)。

| 样地 / site | 内部 10 | 内部 11 | 边界减少 | 净冰减少 m³ |
|---|---:|---:|---:|---:|
| 地热 / geo | 29 | 0 | 8 | 42 |
| 山脊 / ridge | 254 | 18 | 8 | 319 |
| 粒雪 / firn | 466 | 21 | 15 | 543 |
| 极地 / cold | 92 | 5 | 3 | 112 |
| 洞口区 / portal | 584 | 14 | 2 | 844 |
| 冰面水塘 / pond | 226 | 47 | 1 | 197 |
| **合计** | **1,651** | **105** | **37** | **2,057** |

[Python 复核](../../tools/compare_v6_margins.py)逐列读取 `strata.csv`，根据实际冰材质重新求出接触区间，检查 246,993 对相邻冰柱，包括跨区块的 15,540 对。没有一对断开。六个样地的岩床、沉积、冰下水和空腔对应材质未变。净冰总量 2,780,036 → 2,777,979 m³，下降 0.074%。空腔仍为 7,707 m³，冰面水塘仍为 104 m³。地热和极地样地有重叠坐标，合计仅用于模型比较。

[边界复测](../../tools/V6MarginEdges.java)逐版回读 4,200 个边界柱，必要时越出窗口，逐格查验冰材质。37 根消失的边缘冰柱均无外部接触，另有 5 根边界孤冰保留。把最小下坡落差从 1 增加到 2、3、4 m，在同一批格式 10 内部候选柱中分别选中 1,644、1,546、1,236、622 根。这是阈值敏感性统计，不能证明哪个值最符合实地。

[回归测试](../../src/test/java/com/geolab/worldgen/v6/modules/alpine/V6IceContactTest.java)还检查种子 73 的同一高原气候。X = −950 → −949、Z = 533，岩床顶 Y = 2241 → 2259，两根 4 m 孤冰退去，**18 m 岩坎仍在**。在 (−1018, 490) 保留 1 m 遮蔽残冰，(−1016, 495) 靠相邻区块的冰支撑。种子 51338 的 [Y = 2422 出口](PLAYTEST-0.4.0-v6.10.md)仍然连通。

The three [complete connected bodies](ICE-BODIES.md) at seeds 73 and 51338 have byte-identical `ice.csv` membership and thickness in formats 10 and 11. Their volumes remain 2,298,273, 1,985,822 and 58,520 m³. Mean thickness still exceeds the Austrian comparison by 3.053 and 2.616 m for the two larger bodies. The smallest body falls outside that comparison range. This change addresses disconnected margins only.

## 复现 / Reproduce

在源码根目录使用 JDK 25 和新输出目录。Python 3.10+ 可执行数值复核，绘图另需 NumPy 与 Matplotlib。The Java survey uses the production terrain pipeline. The standalone JAR cannot be installed as a mod.

```sh
java tools/V6Model.java verify
java tools/V6Model.java survey-jar build/GeoLabSurvey.jar
jar=build/GeoLabSurvey.jar
for v in 10 11; do
  dir="build/margins$v"
  java -jar "$jar" explain 50002 285 -853 Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU --format "$v"
  for site in 'geo 88341 731 546' 'ridge 73 -934 569' 'firn 50002 221 -847' 'pond 51338 1098 -1883'; do
    set -- $site
    java -jar "$jar" survey "$dir/$1" "$2" "$3" "$4" Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU --format "$v"
  done
  java -jar "$jar" survey "$dir/cold" 88341 731 548 F 71 Im-C f DEEPLY_INCISED_RANGE --format "$v"
  java -jar "$jar" survey "$dir/portal" 51338 460 -673 Dc 43 Im-C w DEEPLY_INCISED_RANGE --format "$v"
  for s in "$dir"/*; do python3 tools/verify_v6_section.py "$s"; done
done
python3 tools/compare_v6_margins.py build/margins10 build/margins11 build/measured --plot
cmp docs/v6/data/ice-margin-windows.csv build/measured/margins.csv
java -cp "$jar" tools/V6MarginEdges.java build/margins10 build/margins11
```

两版剖块用相同正交相机。Blender 4.3.2 重新导入 GLB，核对 546 和 494 个有向材质界面以及共同的 108 个岩床段。The comparison uses the same vertical datum and scale for both cuts.

```sh
for v in 10 11; do
  blender --background --factory-startup --python-exit-code 1 --python tools/render_v6_section.py -- \
    "build/margins$v/firn" "build/block$v" --bounds 58 69 -9 -4 --frame-y 1805 1863 --width 1024 --samples 10 --blend
done
blender --background --factory-startup --disable-autoexec --python-exit-code 1 --python tools/compare_v6_sections.py -- \
  build/margins10/firn build/block10 build/margins11/firn build/block11 build/compare.html
```

历史格式 1–10 共 44,544 根柱回放一致。三维对照页在离线 Chromium 156 中回读 72 根柱，测试了 1366 与 390 像素宽度、分界线两端和 (285, −853) 处的 3 → 0 m 变化。NeoForm Runtime 2.0.27 官方仓库在本环境返回 HTTP 403，完整 NeoForge 构建、NBT、实际运行、重开、流体行为与飞行性能仍待验证。Native checks and in-game validation remain pending.

[构建 / Build](../../gradle.properties) · [状态 / Status](README.md) · [AGPL-3.0-only](../../LICENSE)
