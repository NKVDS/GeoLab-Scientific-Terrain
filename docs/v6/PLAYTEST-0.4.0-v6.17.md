# GeoLab 6.17 高山山系、谷地和植被

Minecraft Java 26.2，NeoForge 26.2.0.76，Java 25。地形格式 17 用于新建世界。原存档保持原格式，包括以后打开的新区块。无需删除旧世界。

## 同地点对照

选择高山高寒，深切山系 `DEEPLY_INCISED_RANGE`。种子 `-3788939384591287680`，Dc，北纬 43°，全年湿型 f。保持这些设置不变，只改湿润度。用 `/geolab surface 4618 -6674` 前往汇口。以 (4474,-6818) 为西北角，在 288 × 288 米窗口统计实际投影柱。

| 湿润度 | 流水柱 | 湿土柱 | 地表植物柱 |
|---|---:|---:|---:|
| Im-A | 3531 | 4948 | 6130 |
| Im-D_E | 211 | 0 | 1198 |

湿润时主支谷交汇，低缓细粒滩地发育湿土和灌草斑块。较干时仍能看到河床。窗口里的流水数包含周边沟谷，不能换算为流量。对照图由模型方块着色，比例和光照相同。

另用同种子、同山系，Do，北纬 45°，Im-A，f。查看 (4791,-9163) 的草本、(4797,-9153) 的矮灌丛和 (4798,-9157) 的湿生草本。按 G 或使用 `/geolab explain` 查对应层位和上游条件。

## 生成依据

- 区域低地、两侧隆起、分水鞍部和支谷汇口按同一组世界坐标控制。主谷纵剖面在分水岭和低地之间连续变化，支谷从实际汇口取得下游基准。先确定谷底与松散沉积，再根据补给等级决定明水或季节床。局地 128 米格网继续服务坡面支沟。
- 来水分干涸、季节来水、小溪、溪流、汇流河段。两条同级稳定支流合并可升一级，不把多个年水量相加当作瞬时流量。分级和空间尺度属于生成参数。低水位根据底床透水性、融季、热量、湿润度与坡面汇水条件判断。只有在岩槛下游找到透水路径和较低的低渗接触，才允许从这条路径推断渗水带。真实湖泊也存在其他水位控制因素，可对照 [USGS 地表水和地下水交换](https://pubs.usgs.gov/circ/circ1139/htdocs/natural_processes_of_ground.htm)。
- 峰冠节理切口、倾斜岩层肩部、双侧侵蚀的鞍口、复合冰斗中的岩肋与上级洼地，以及窄谷侧碛和开阔谷地丘状堆积，都改变几何或堆积厚度。参见[冰斗形态与朝向](https://www.antarcticglaciers.org/glacial-geology/glacial-landforms/glacial-erosional-landforms/cirques/)。
- 土层稳定、热量、水分、积雪和风暴露共同约束短草、旱草、矮灌木、蕨与苔藓。用原版植物表达生活型，未按物种模拟。多年冻结条件下，细粒沉积足够厚才在活动层下表达土冰。可对照 [NPS 高山矮柳记录](https://home.nps.gov/articles/000/little-willows-at-great-heights.htm)。

## 证据范围

四种子、12 段主谷和 60 条支谷的 209,813 个横断面检查谷底可容水空间、两侧低岸与纵向连接。此项独立于实际供水判定。再在上述 Do 世界逐米走查 10,595 个横断面，每断面 29 柱，合计 307,255 柱。沿轴向从 Z=-9822 至 772 有面相接、等高或下降的连续水路。窗口内每行命中 3 至 29 个区域水格，含侧汊，29 为窗口上限。沿轴投影长度与河道实际弯曲长度有差别。

隔离服在 Do 世界 (3089,-745) 至 (3072,-698) 的河段运行 200 刻。边界上一格水发生在既有湿柱上方，且同高相邻位置已有水，列作河内跌级变化。另行检查新增越岸水柱、端点外溢、无支撑水、干断和原生植被存活。固定坐标的 6.16 湖冰、冰洞和地下水等样本仍由原格式回放。

局地小溪的追踪仍限于 184 米和 288 步。区域主谷目前可终止在山间构造低地，尚未实现跨山系流域一直出海的全部过程。真实河道迁移、三维区域地下水流、逐年冰川运动和群落演替不在本次静态构型内。未运行本版图形客户端、光影或远景模组。

## 复查命令

在仓库根目录运行，图表和 CSV 请选择新路径。

```powershell
.\gradlew.bat --offline verifyV6All jar
java -cp build/libs/geolab-0.4.0-v6.17.jar tools/V6RangeAudit.java
java -cp build/libs/geolab-0.4.0-v6.17.jar tools/V6RangeAudit.java benchmark
java -cp build/libs/geolab-0.4.0-v6.17.jar tools/V6RangePlate.java build/pair.png 4474 -6818
java -cp build/libs/geolab-0.4.0-v6.17.jar tools/V6HydrographyAudit.java build/climates.csv 17 16
java -cp "build/classes/java/main;build/classes/java/test" com.geolab.worldgen.v6.modules.alpine.V6RangeNetworkTest 11000
```
