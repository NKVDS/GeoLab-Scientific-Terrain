# GeoLab 0.4.0-v6.8 · 冰蚀岩盆 / Ice-cut basins

本页记录格式 8。当前调查工具的 `survey`、`water`、`locate`、`ice` 和 `explain` 追加 `--format 8` 可复现旧几何。For the current default and updated ice coordinates see [format 11](PLAYTEST-0.4.0-v6.11.md). Append `--format 8` to survey commands to reproduce this page.

[构建配置 / Build](../../gradle.properties) · [AGPL-3.0-only](../../LICENSE) · Java 25 · Minecraft 26.2 · NeoForge 26.2.0.76

| 冰斗湖 / Tarn | 高渗干盆 / Permeable cirque |
|---|---|
| [![实测湖盆剖面](figures/tarn-73.png)](figures/tarn-73.png) | [![同气候下的干盆](figures/dry-cirque-73.png)](figures/dry-cirque-73.png) |

## 复现条件 / Reproduction

新世界选择 `geolab:v6_scientific_terrain`，指定冰川山地，种子 **73**，**Dc、42.5°、Im-B、w、深切峡谷山系**。湿度必须选 Im-B，默认是 Im-C。用 `/geolab status` 核对末尾 `/terrain-8`。在有权限的旁观模式中可用 `/tp @s -420.5 2150 -357.5 0 90` 俯视湖心，或用 `/tp @s -472.5 2159 -884.5 0 90` 对照高渗干盆。坐标来自模型，尚未在游戏中复拍。

Create a designated Glaciated Alpine world with seed **73**, **Dc, 42.5°, Im-B, w, DEEPLY_INCISED_RANGE**. Choose Im-B explicitly. Check for `/terrain-8` in `/geolab status`. The spectator commands above point straight down at a wet and a dry basin. These are model coordinates awaiting native verification. Existing formats 1–7 retain their [versioned routes](../../src/main/java/com/geolab/worldgen/v6/core/V6WorldIdentity.java).

With JDK 25, run the following at the repository root. 在仓库根目录运行，模型验证不需要 Minecraft。

```sh
java tools/V6Model.java verify
java tools/V6Model.java survey
java tools/V6Model.java survey build/plateau 51338 -443 1778 Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU
```

[`survey`](../../src/test/java/com/geolab/worldgen/v6/survey/V6TerrainSurvey.java) 默认在 `build/v6-survey` 输出六处 176 × 176 m 样地，已有输出时另开带序号的目录。自选坐标时参数依次为新目录、种子、X、Z，可再接温度带、纬度、湿度、季节和山系。图中橙线为四邻接地形路径。干盆中的橙线只表示假设蓄满后的可能路径。剖面按测线最近整格回读，纵横比例见图。地形来自模型投影，未使用游戏截图。

The survey writes six 176 × 176 m sheets to a fresh directory. For a custom point, supply an empty output directory, seed, X and Z. Optionally append all five climate and terrain fields as above. The A–B profile follows nearest metre columns. Orange shows a local spillway on rock, hypothetical for dry controls. These images are model projections.

| 文件 / File | 内容 / Contents |
|---|---|
| `sheet.png` | 地形晕渲、剖面、年通量估计 / Hillshade, section and annual estimates |
| `columns.csv` | 逐米坐标、局地侵蚀量、岩性、层顶和水深 / Coordinates, local excavation, rock, heights and water |
| `strata.csv` | 同材质的连续 Y 区间，起止均包含，保留洞穴空气 / Inclusive material runs, including cavity air |
| `section.csv` | 与图中 A–B 对应，测点为零 / Signed distances from the survey point |
| `spillway.csv` | 从岩槛到下游的逐格岩床与最终表面 / Raw rock path and projected surface |
| `survey.properties` | 实际气候、候选洼地及收支 / Resolved climate, site and budgets |

`pre_local_cut_m` 指格式 8 施加局部二次冰蚀前的连续岩床海拔。格式 7 的生成规则不同。The pre-cut height is the inherited format 8 surface before local scour. To convert any `*_y` coordinate to metres above sea level, add 1,024.

## 三维地层剖块 / 3D cutaways

[![主湖岩床、粉砂与水体](figures/section-73.png)](figures/section-73.png)

蓝色为水，橙色为粉砂，深蓝灰色为片岩、浅灰色为板岩，浅米色为石英岩。剖面通过湖心，前缘向北保留 25 排，共 49 × 25 根地形柱。各轴等比例。隐藏 `water` 可见沉积面，再隐藏 `ALLUVIAL_SILT` 可见岩床起伏。该局部模型含水 **2,020 m³**、粉砂 **1,285 m³**，全湖另见下表。

Blue water and ochre silt overlie dark schist, grey slate and pale quartzite. The centre cut keeps 49 × 25 columns at true scale. Toggle the water and silt meshes to inspect buried relief. The cut contains only part of the lake. Colours are diagrammatic. Partial snow uses eighths of a block. Each water cell is shown at its nominal metre height, independent of client fluid rendering.

```sh
python3 tools/verify_v6_section.py build/v6-survey/x-421_z-358
blender --background --factory-startup --python-exit-code 1 --python tools/render_v6_section.py -- build/v6-survey/x-421_z-358 build/lake-section --blend --width 1320 --samples 48
blender --background --factory-startup --python-exit-code 1 --python tools/verify_v6_section.py -- build/v6-survey/x-421_z-358 build/lake-section
```

[导出脚本](../../tools/render_v6_section.py)在 Blender 4.3.2 后台输出 GLB、PNG、JSON 和可选的可编辑场景。可加 `--bounds -34 14 -24 0` 指定相对坐标，顺序为 X 最小、X 最大、Z 最小、Z 最大，含两端。需要空输出目录。以 `section.json` 的 `x, datum_y, z` 为原点，GLB 的 X、Z 对准世界方块中心，Y 从方块底面起算。

The [verification script](../../tools/verify_v6_section.py) checks continuity from Y = −2048 to every column top, surface rock, sediment and surface water. Blender additionally reimports the GLB and compares each material volume and every oriented horizontal face against the exported intervals. The six surveys contain 185,856 columns in 744,844 material runs. The example lake and dry control reimported with 4,998 and 4,484 matching interfaces, respectively. Use a fresh output directory for each cut.

## 独立调查工具 / Standalone survey

[启动器](../../tools/V6Model.java)也能打出独立调查 JAR。它是 Java 25 命令行工具，不要放入 Minecraft 的 `mods` 目录。The standalone Java 25 utility contains its corresponding source and [AGPL-3.0-only license](../../LICENSE) under `source/`. It runs without Gradle or game libraries. Keep it outside the Minecraft instance.

```sh
java tools/V6Model.java survey-jar build/GeoLabSurvey.jar
java -jar build/GeoLabSurvey.jar --help
java -jar build/GeoLabSurvey.jar locate 73 0 0 1024
java -jar build/GeoLabSurvey.jar explain 73 -421 -358
java -jar build/GeoLabSurvey.jar survey build/wet 73 -421 -358
```

在空目录从包内源码复建 / Rebuild in a fresh directory with the survey JAR present.

```sh
jar xf GeoLabSurvey.jar source
cd source
java tools/V6Model.java survey-jar ../rebuilt.jar
```

用相同 JDK 25.0.2 复建后，JAR 和调查输出逐字节相同。图像字体随系统字体而异，CSV 使用原始数值。The clean rebuild matched byte for byte under the same JDK. CSV values are independent of display fonts. A missing Chinese font selects English sheet labels.

## 查找和解释 / Locate and explain

有命令权限时，`/geolab locate tarn 1024` 查找最近的可观测湖面，`/geolab tp tarn 1024` 以干燥岩岸为落点。`/geolab explain -421 -358` 查看湖心的水深、岩槛、年通量和粉砂来源，`/geolab explain -473 -885` 查看干盆成因。检索半径针对水面，落点可以在半径外，仍须位于世界边界内。只包含水面、没有可用岩岸的边界不会返回可传送目标。

The format 8 [tarn search](../../src/main/java/com/geolab/worldgen/v6/carrier/V6TarnSearch.java) checks metre footprints between the 32 m samples. Both `tarn` and `overdeepened_tarn_cirque` select real standing water. Radius applies to the water target. The dry landing may be farther away but must remain inside the border. With the settings above and origin (0.5, 0.5), the [model test](../../src/test/java/com/geolab/worldgen/v6/V6CirqueObservationTest.java) locates water at (−424, −340) and exposed rock at (−423, −340). It exercises the command logic without starting a game server.

## 逐米实测 / Checked metre columns

[回读测试](../../src/test/java/com/geolab/worldgen/v6/V6CirqueProjectionTest.java)通过 [`projectChunkColumns`](../../src/main/java/com/geolab/worldgen/v6/core/V6PipelineEngine.java) 生成 60 个完整区块、15,360 根地形柱。按四邻接重新遍历实际水体，核验岩岸、底泥、水面和出口。Y 为世界方块顶层坐标，真海拔为 Y + 1,024 m。

The test reads the production chunk projection and counts actual material layers. Each cell is 1 m². Water and silt volumes add up to the void below the spill. Annual export is a model estimate. Elevation above sea level is Y + 1,024 m.

| 湖心 x,z / centre | 水位 Y / stage | 面积 m² / area | 水 m³ / water | 粉砂 m³ / silt | 最大水深 m / depth | 出口格数 / path | 年盈余 m³ / surplus |
|---|---:|---:|---:|---:|---:|---:|---:|
| −421, −358 | 2112 | 1056 | 3605 | 2368 | 4 | 57 | 1796.97 |
| −275, −624 | 2042 | 669 | 2522 | 522 | 5 | 42 | 917.67 |
| −509, 1571 | 2125 | 674 | 4136 | 401 | 9 | 33 | 1008.81 |
| −658, 2061 | 2379 | 624 | 2532 | 889 | 5 | 48 | 816.49 |
| −1089, 2120 | 2342 | 1313 | 5423 | 598 | 6 | 30 | 29.09 |

- `(-421,-358)` 湖心岩床顶 Y=2104，粉砂 Y=2105…2108，静水 Y=2109…2112。主湖岩槛下容积 5,973 m³。The centre exposes four metres each of buried silt and water. Variable rock heights lie beneath the flat sediment horizon.
- `(-509,1571)` 水面跨 512 m 主批次分区。`(-658,2061)` 同时跨 2,048 m 预批次分区。The third and fourth lakes cross domain seams. The fourth also crosses a pre-batch tile seam.
- `(-473,-885)` 高渗，空余容积 5,386 m³。`(1238,310)` 年水量亏损，空余容积 2,645 m³。`(775,-752)` 未证实有效出口，容量未知。三者都无地表水。These three dry controls respectively fail permeability, annual balance and local outlet proof. Unknown capacity is kept distinct from measured zero water.

## 反事实检验 / A runoff-sensitive site

[临界湖图](figures/runoff-73.png)的绿色格子是局部供水坡面。`(-1089,2120)` 只有直接降水和岸坡径流时，年收支为 −35.71 m³。50 m² 上游坡面增加了 64.80 m³，净值变为 +29.09 m³。只把估计渗漏量提高 2%，它就会回到负值。这个例子检验模型对供水量的响应，不能据此推断真实地区会常年有湖。

At (−1089, 2120), removing the 50 m² upland contribution changes the annual net from +29.09 to −35.71 m³. Increasing the assumed leakage by 2% also reverses the result. This sensitivity test is conditional on the chosen parameters.

另见[季节蒸发与退水实验](SEASONAL-WATER.md)。The [seasonal calculation](SEASONAL-WATER.md) splits this lake into separate pools and checks the inner saddle.

- 反向追踪从岩槛水位出发，按四邻接最陡坡递推。每个格只计一次。平地、范围外来水、可能分流到外部的并列最低格均不计入。高于冰川平衡线或全年不融的坡面不供水。CSV 的 `local_drainage` 列标明洼地、直接岸坡、上游、出水路径或未计入。
- The pre-cover rock surface determines the steepest D4 route to the reference water stage. All tied steepest receivers must lead to the same footprint. Strict descent excludes flats. A [separate test](../../src/test/java/com/geolab/worldgen/v6/V6CirqueRunoffTest.java) reconstructs the donor set in elevation order from checked rock columns. The survey shows this local bedrock catchment in green. Terrain cover can change the present-day surface path.
- 六个样地共 185,856 根逐米柱。由导出 CSV 重算的基岩汇水格全部一致。改用覆盖层顶高代替岩床时，主湖和高渗干盆各有 2 格不同。Across six surveys, routing on the final top surface instead of bedrock changes two donors at each of the first wet and permeable sites. The other four sites agree.

## 冰川边界 / Glacier margins

[![冰舌消融边界与粒雪补给区的同坐标剖面](figures/ice-contact-51338.png)](figures/ice-contact-51338.png)

[逐米对照数据](figures/ice-contact-51338.csv)的两组剖面都使用种子 **51338**。橙线是本开发分支的 `da9c540`，蓝线是本次修改后的模型，两次均属尚未发布的格式 8。灰色岩床在两个完整样地的 61,952 根柱上逐一相同。对照图中浅蓝色包括冰雪和表面沉积，各图横纵比例不同。

The two profiles compare the same coordinates before and after the change, both in development format 8. Orange traces the earlier surface, blue the new surface. The rock remained unchanged in both windows. The light blue interval includes snow, ice and cover. Axes differ between panels.

| 样地 / window | 相邻坐标 / neighbouring columns | 该处地表落差 / step | 全样地最高落差 / maximum | 大于 15 m 的边数 / pairs above 15 m |
|---|---|---:|---:|---:|
| 消融带 / ablation | X = 504, Z = −664 → −663 | 37 → 6 m | 37 → 13 m | 241 → 0 |
| 粒雪接触 / firn | Z = −1866, X = 1159 → 1160 | 46 → 3 m | 46 → 14 m | 212 → 0 |

```sh
java tools/V6Model.java survey build/margin 51338 466 -678 Dc 43 Im-C w DEEPLY_INCISED_RANGE
java tools/V6Model.java survey build/feeder 51338 1098 -1883 Do 46.5 Im-A f ELEVATED_ALPINE_PLATEAU
```

- [冰厚支持条件](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineIceContact.java)把上游供冰与当地平衡线下的消融作为两个独立限制。供冰指数 0.24…0.26、相对平衡线高程 −620…−530 m 采用五次平滑过渡，对乘积开平方。山脊处逐渐减薄。湿冷粒雪冰斗与谷冰在相同地形场上连续交接。地热接近塌陷阈值时先计入消融，再按实际冰厚决定能否保留洞顶。
- The glacier and its firn feeder share a continuous thickness before metre rounding. Low supply, ablation and crest exposure reduce the ice body. Increasing geothermal flux also weakens the tongue before the collapse boundary. These are parameterized support functions. They do not solve ice flow or conserve glacier volume through time.
- [整区块测量](../../src/test/java/com/geolab/worldgen/v6/modules/alpine/V6IceContactTest.java)比较了 123,200 对相邻格。第一处含冰柱从 5,725 格降至 5,516 格，厚度总和从 115,510 降至 77,772 m。第二处仍有 26,465 根含冰柱，冰面水塘总水量保持 106 m³。15 m 仅为这里的统计门槛。其他区域仍会出现更高的冰崖。
- The comparison covers 123,200 shared edges. Thinning reduces total ice thickness substantially in the first, marginal window. The second retains the 106 m³ of surface water. The 15 m count is a local diagnostic. Larger ice cliffs remain possible elsewhere.

## 冰腔与洞口 / Ice cavities and exits

```sh
java tools/V6Model.java survey build/portal 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE
java tools/V6Model.java explain 51338 462 -676 Dc 43 Im-C w DEEPLY_INCISED_RANGE
java tools/V6Model.java explain 51338 466 -678 Dc 43 Im-C w DEEPLY_INCISED_RANGE
```

[冰腔连通性](../../src/main/java/com/geolab/worldgen/v6/carrier/V6IcePortal.java)从底融水上一格出发，沿六个面查找高于所在柱顶的空气。中心有冰下空腔时，调查参数中记录 `cavity_air`，证实连通时另写 `portal.csv`。游戏内同坐标可用 `/geolab explain 462 -676`。当前验证覆盖模型与命令共用逻辑，游戏加载尚待检查。

| X, Z | 结果 / State | 地形证据 / Evidence |
|---|---|---|
| 462, −676 | OPEN | 水 Y=2427，9 m 冰顶，6 个空气格到达 (464, 2426, −675) / Six air cells to daylight beneath a 9 m roof |
| 466, −678 | ENCLOSED | 旧测试点有冰腔，空气不通室外 / Enclosed cavity at the previous test point |
| 466, −677 | UNRESOLVED | 局部检查越界 / Air extends beyond the search |
| 460, −674 | NO_AIR | 仅底融水 / Basal water only |

The six-face search spans ±20 m horizontally per axis and ±8 m vertically from the base, with a 20,000-visit budget. A one-cell shell distinguishes solid closure from a truncated search. Air continuity alone does not imply a walkable route or a water outlet. The [native fixture](../../src/main/java/com/geolab/worldgen/v6/carrier/V6NativeCarrierRegression.java) now checks the same route in private chunks when the game test runs.

## 地形与守恒边界 / Model and limits

1. [冰蚀](../../src/main/java/com/geolab/worldgen/v6/mainbatch/CirqueErosion.java)在既有峰体开口内选取坡肩，流向受坡降偏转，岩石强度、节理方向和冰蚀供给控制侵蚀。相邻开口共用连续权重。冰蚀只能减去岩石。The shoulder follows an inherited cirque and slope. Joint orientation deflects the trough. This is a bounded parametric reconstruction of erosion.
2. [岩盆](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineCirqueBasin.java)按逐米四邻接最低逃逸高程定水位，仅取湖心连通且严格低于岩槛的区域。必须沿原岩连续平走或下行，至范围边缘至少降低 2 m。在可用路径中先最小化各步相对最陡相邻格少降的累计高差，再选较短路径。岸和出水岩槽不垫高。最多采 12,288 格，湖面上限 4,096 格，路径上限 256 格。The local minimax flood requires a separate nonascending outlet to a lower receiver. Routes first minimize cumulative missed descent relative to the steepest available face, then path length. A failed proof leaves the hollow dry. No downstream river network is implied.
3. 年尺度采用稳态近似。降水、直接岸坡和已证实连通的上游坡面径流为输入，扣除蒸发与渗漏，正余额作为潜在溢流。蒸发为 `0.03 × max(0,T+5)` m/年。将渗透率场解释为 `log10(k / m²)`，以水黏度 0.0015 Pa·s、20 m 岩层及裸岩水头估算达西渗漏。高渗、灰岩、干旱或无法季节解冻的候选不蓄水。The storage test uses an annual steady balance on bare rock. Runoff is restricted to proved donors in the local rock catchment. Silt gets no sealing credit. A positive surplus can leave via the exposed rock sill during high flow. The generated snapshot has a level lake and a dry spillway. Constants are uncalibrated approximations.
4. 粉砂供给取足迹内实际挖蚀整格体积的 1.6%–6.6%，软岩比例较高。从最低处逐层铺满，剩量不入床。沉积厚度随岩面改变，容积耗尽后允许泥滩出露。The fine fraction varies with rock strength. Complete layers settle from the deepest rock upwards. Surplus sediment remains unplaced. A filled basin may lose all standing water. These are volume budgets without compaction or time evolution.

地貌参考包括 [冰川侵蚀和岩盆](https://opentextbc.ca/physicalgeology2ed/chapter/16-3-glacial-erosion/)、[布里恩茨湖湖底调查](https://doi.org/10.1186/s00015-021-00399-1)、[Priority-Flood](https://doi.org/10.1016/j.cageo.2013.04.024) 和 [USGS 湖泊水量收支](https://pubs.usgs.gov/wri/wrir-03-4238/)。布里恩茨的细泥平底用作成因对照。此处的小冰斗湖没有按该湖比例拟合。The Brienz study motivates a distinction between flat sediment and a clipped rock surface. Its geometry and sediment ratios were not transferred to these headwaters.

## 验证范围 / Verification boundary

[独立入口](../../tools/V6Model.java)通过 22 组模型检查，含[格式 1–8 回归](../../src/test/java/com/geolab/worldgen/v6/V6SavedTerrainRegressionTest.java) 27,136 根抽样柱。格式 8 在 361eb53 的调查工具上独立采样 5,632 柱，覆盖湖、冰洞、粒雪和裸岩。完整游戏构建使用 `./gradlew --no-daemon verifyV6All jar` 或 Windows 的 `.\gradlew.bat --no-daemon verifyV6All jar`。当前环境访问 NeoForm Runtime 2.0.27 时收到 HTTP 403。

The JDK-only run passed 22 model checks. Saved-format coverage includes 21,504 columns from formats 1–7 and a further 5,632 from format 8. It excludes the native adapter, Minecraft block registration, NBT, actual server reopening, fluid ticks and client rendering. Full build and native validation remain pending. [V6.7 evidence](PLAYTEST-0.4.0-v6.7.md) covers its own product JAR only.
