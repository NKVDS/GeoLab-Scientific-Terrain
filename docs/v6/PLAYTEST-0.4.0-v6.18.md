# GeoLab 0.4.0-v6.18 高山高寒体系纠偏与验收

本次工作以 6.17 的四张截图为反例，复查范围从区域构造到方块落地。新世界使用 `/terrain-18`。旧世界保留各自的生成规则，重开原存档不能看到新版地形。区域骨架已经改变，同种子同坐标也可能从河谷变成山坡。项目规则见[总纲的判断树约定](README.md)。

## 可以直接复查的地点

新建指定高山高寒世界，种子 `-5468045178781649767`，温带海洋性 `Do`，45°，`Im-A`，全年湿 `f`，深切山系 `DEEPLY_INCISED_RANGE`。下表坐标为 X、Z。识别用 G 或 `/geolab survey`，定位地表用 `/geolab surface`。

| 坐标 | 建议观察的关系 |
|---|---|
| 801, -1239 | 受限汇口。支谷从西北侧进入干流，留意岸坡和冰缘能否截断来水 |
| 1912, -1874 | 较开阔的汇口。看沉积、植被和裸露岩床如何沿两岸交替 |
| 549, -3699 | 旧候选冰舌曾横断融水槽。复查河床沿程是否下降，冰缘是否仍压住明水 |
| 5085, -1776 | 第二处冰缘接触。复查上下游水面、冰下是否真有通道 |
| -256, 1222 | 原存档最后位置附近。6.18 已改变这里的山谷位置，不能用它证明旧河口接通 |

![同种子两处汇口的实际生成柱平面图](figures/junctions-18.png)

每幅 288 米见方，正北朝上。深蓝为水，浅蓝为有冰的柱，白色为雪，绿色为部分土壤和植物，灰色为裸露岩床。图由 [V6RangePlate](../../tools/V6RangePlate.java) 逐米读取地表柱绘制。图中冰色也可能代表碎屑下有冰。游戏客户端的材质、透视、远景与运动效果还需另验。

## 四个阶段的职责

| 阶段 | 此次实装与检查 |
|---|---|
| PG 预生成 | [区域构造](../../src/main/java/com/geolab/worldgen/v6/prebatch/RegionalLandscape.java)和[谷系](../../src/main/java/com/geolab/worldgen/v6/prebatch/CatchmentRelief.java)按相关场的高低点组织分水岭及受水低地。结合地壳起伏、岩性、节理和坡面空间选择支谷，允许候选两侧都不成立 |
| PC 预检查 | [V6PreChecker](../../src/main/java/com/geolab/worldgen/v6/prebatch/V6PreChecker.java)在冻结前核对分水岭、下游坡向、供水侧高程、支谷长度与汇口落点。保留无现代冰川的气候情形 |
| MG 主生成 | [AlpineReach](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineReach.java)先判汇水和物源，再用谷床、下游水位及两侧地形复判出水、冰缘、沉积和保水。接回[局地溪流](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineStreamSurvey.java)与[雪、土壤和植被](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/GlaciatedAlpineModule.java) |
| MC 主检查 | [V6FluvialGate](../../src/main/java/com/geolab/worldgen/v6/mainbatch/V6FluvialGate.java)检查成柱后的滩面、植物支撑及漏报的沉积障碍。汇口所在区块按冻结骨架反查实际来水，用水平四邻接追踪平流和逐格下降。检查器驳回矛盾，保留坐标和规则编号 |

多次判断使用新取得的地形和物质证据，沿固定的因果顺序执行。局部空间搜索有界。未引入地貌时间步积分。下述尺度和阈值是模型假设，仍需用跨条件样本校验。

## 复查结论

| 系统 | 纠偏结果 | 仍有的限制 |
|---|---|---|
| 构造、主岭、山峰与冰斗 | 以岩体支撑、侵蚀面、冰斗开口及节理方向影响连接和峰冠。区域谷床减少重复切割 | 构造相关长度、候选采样格网和峰型族仍存在，缺少与真实 DEM 的统计拟合 |
| 冰雪、冰川、冰碛和冰水沉积 | 分开判断现代冰舌与历史冰缘。裂隙随冰厚和坡折变化。退缩空间、物源、基岩阻挡和冲刷共同限制冰碛。冰体退缩时复查冰腔、表面积水和碎屑 | 供冰和消融用代理量。不能由一处有冰推断存在冰下河，亦未模拟逐年冰川演进 |
| 主支谷、源头与汇口 | 分水岭附近仅计入实际展开的汇水空间。结合坡降、气候、融雪和岩性判定来水等级。复查水位与实际床面相交的位置。汇口不再引入上游较高的干流水位 | 追踪到区域低地。跨盆地外泄及通海去向需要另外的区域证据 |
| 侵蚀、沉积与河岸 | 受限段允许岩床直接接岸。有受淹空间、细料及缓坡才允许形成滩地。分汊检查两个低槽及其间的出露物。落差处按接收断面限制水位，只在有支持的槽内处理一格量化误差 | 方块化斜岸和局部偏直的冰缘仍可见。洪水可达面属于分级估计 |
| 局地溪流、潜流与渗出 | 有泉只证明供水。持续流水另需受水体或透水终点。裂隙水检查岩顶与邻壁。出露处按相连缓坡判断湿润范围 | 短沟仍有调查预算。调查不足时可能只留下季节性痕迹。没有证明各处地下水连成同一含水层 |
| 湖盆、低水位与冰封湖 | [湖岸判断](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineLakeTree.java)按实际沉积顶面及湿润、蒸发、渗漏和冻结条件选择水位。[连通检查](../../src/main/java/com/geolab/worldgen/v6/modules/alpine/AlpineCirqueBasin.java)防止低水面越过干岩坎 | 分池后主洼地以外的独立补给尚未分别求证。出口只证明已调查的地段 |
| 土壤、植被与识别 | 分开处理岩床、风化缓坡、活动沙砾和湿润滩面，按积雪、冻土、坡度和稳定性约束植被。识别可查来水依据与接收坐标 | 有限植物和物质种类。地表识别依据还需结合玩家实景核对 |
| 出生、兼容与性能 | 观景位在原四域内补查真实地形高点，保留净空、侧向轮廓和视线检查。历史版本单独回放 | 地面出生对照的 20 个观景点都面向坡面，未命中命名峰顶。仍需客户端目视和飞行压力测试 |

河源与汇水、坡降之间的关系参照 [Montgomery 与 Dietrich 的河源调查](https://www.nature.com/articles/336232a0)。谷地约束与河型分类参照 [Buffington 与 Montgomery 的综述](https://www.fs.usda.gov/rm/pubs_other/rmrs_2013_buffington_j001.pdf)。地下水交换参照 [USGS 地表水与地下水相互作用](https://pubs.usgs.gov/circ/circ1139/htdocs/natural_processes_of_ground.htm)。关于冰川运动和冰碛保存，见 NSIDC 的[冰川过程](https://nsidc.org/learn/parts-cryosphere/glaciers/science-glaciers)及[冰川地貌](https://nsidc.org/learn/parts-cryosphere/glaciers/why-glaciers-matter)。这些资料支持判据方向，未校准本模组的具体数值。

## 验收记录

[逐米检查](../../tools/V6ContactAudit.java)在上述种子抽取一段主谷及四条支谷，共 14,841 个断面。首个明水位置按各自调查起点计，单位为米。湿宽种数统计断面内有水柱数的不同取值，汇口附近可能同时含有两个河槽。

| 路径 | 断面数 | 首次明水 | 有水断面 | 湿宽种数 | 首次出露后干断面 | 低岸异常 |
|---|---:|---:|---:|---:|---:|---:|
| 主谷 | 5,934 | 98 | 5,836 | 35 | 0 | 0 |
| 支谷 801 | 2,753 | 140 | 2,613 | 15 | 0 | 0 |
| 支谷 1912 | 1,723 | 85 | 1,638 | 19 | 0 | 0 |
| 支谷 3930 | 2,672 | 160 | 2,512 | 17 | 0 | 0 |
| 支谷 4968 | 1,759 | 123 | 1,636 | 17 | 0 | 0 |

- 五条路径的相邻水面追踪均无断链。1912 支谷前 80 米的全宽断面保留 160 个冰柱，分布于 40 个无明水断面。另查 21 个种子共 90 个候选汇口。无流水来端或受冰覆盖的接收端单独处理，候选数不能当作已证实的湿汇口数。
- 8 个种子的结构抽样中，分水岭至低地跨度为 5,933 至 19,306 米。横向调查有 18 个左侧、21 个右侧和 11 个缺席候选。另用种子 3 和 121 的缓支谷复查原来在汇口前抬高一格的问题。
- [跨气候抽样](../../tools/V6HydrographyAudit.java)为 7 种气候与 3 类地貌各取 16 × 16 个区块，共 1,376,256 柱。命中流水 4,233 柱，静水 3,163 柱，水迹 1,873 柱，角峰或刃脊 54,410 柱。未检出低岸、静水错层、锐峰植被和孤立流水。固定窗口未命中裂隙水或冰封湖。
- [专项正反例](../../src/test/java/com/geolab/worldgen/v6/modules/alpine/V6CatchmentJudgmentTest.java)还覆盖人造沉积堵口、天然岩坎、等水位连通、逆坡阻断、干岩坎隔水、透水阶地及无水对照。种子 53184 的断块山地原窗口变为干床，沿谷追查到分水岭下游 216 米处出水。
- 种子 73，`Do / 45 / Im-A / f / DEEPLY_INCISED_RANGE`，X=-676、Z=-860，裂隙水 Y=1190，基岩顶面 Y=1195。核对了水层上下方和四侧岩壁。同种子 `F / 71 / Im-B / f / FAULT_BLOCK_ESCARPMENT`，X=-370、Z=-1719，冰封湖面积 316 平方米，容量中有 316 立方米等效蓄水，方块顶面为冰，无地表出流。
- 格式 1 至 17 回放共 156,160 柱。格式 17 以修改前制品为基准，19,456 柱摘要为 `a50904e680ec8e3ecba3a8ac5cc3aae170d429e3b95e8de79a7395edb2b2fd76`。地面和空中视点各 20 组通过。
- 隔离 NeoForge 服务器新建和独立重开格式 18 存档，回读 640 个方块状态。另在种子 `-3788939384591287680` 的温带海洋性世界，从 (394,417) 到 (445,467) 验证支谷汇入干流。200 次原生流体更新前后水格由 3,221 增到 3,291，新增 70 格位于既有湿柱。干涸柱、越岸、越界、悬空均为 0。406 株植物通过检查。动态样本只测新建阶段。
- 开发期间同一 64 区块的两轮对照，6.17 首次生成 1,281.9 和 648.0 毫秒，反向复读 324.7 和 272.0 毫秒。6.18 分别为 1,196.8 和 954.7 毫秒、211.6 和 189.6 毫秒。首次耗时有波动，样本不足以推断整体性能提升。此项测于最后一次冰缘调整前。

## 复现

在仓库根目录使用 JDK 25。CSV 输出路径需要尚未存在，原生服务器每轮换用独立运行标识。两套原生测试分别验证保存重开和动态流体。

```powershell
.\gradlew.bat --offline --console=plain verifyV6All jar --continue --max-workers=3
java -Xmx1600m -cp build/classes/java/main tools/V6ContactAudit.java
java -Xmx1550m -cp build/classes/java/main tools/V6ContactAudit.java -5468045178781649767 73 51338 50001 3 121 300 202612 -3788939384591287680 53173 53175 2026 777 424242 5177 66666 1234 5678 10241 93 389
java -Xmx1500m -cp build/classes/java/main tools/V6HydrographyAudit.java build/check18.csv 18 16
java -Xmx1700m -cp build/classes/java/main tools/V6RangeAudit.java benchmark
java -Xmx1400m -cp build/classes/java/main tools/V6RangePlate.java build/junctions-18.png 657 -1383 -5468045178781649767 1768 -2018
.\gradlew.bat --offline --no-configuration-cache --max-workers=2 -I tools/qa-v6-native-world.init.gradle -Pv6NativeRunId=check18-world -Pv6NativeHeapMiB=2048 -Pv6NativeCarrierProbe=true verifyV6NativeWorld
.\gradlew.bat --offline --no-configuration-cache --max-workers=2 -I tools/qa-v6-native-world.init.gradle -Pv6NativeRunId=check18-fluid -Pv6NativeHeapMiB=2048 -Pv6NativeProfile=fluid -Pv6NativeSeed=-3788939384591287680 verifyV6NativeFluid
```

本地开发制品为 `build/libs/geolab-0.4.0-v6.18.jar`，SHA-256 为 `c9d472fe29ef5c30bc2486bf42882617d00fff0ac796891eda7177ed186ee68d`。
