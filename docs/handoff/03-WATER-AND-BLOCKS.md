# 03 湖盆、渗漏网络、出露与实际方块

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

源码入口：`AlpineRegionPlanner`、`AlpineTerrain`、`SeepageNetwork`、`AlpineSurfaceFeature`。先读 02，理解 Plan 是什么。

> 新设计已将“先盆地/真实出口，再求水位，禁止为水造墙”列为核心规则，详见[v3总体设计第8节](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/01-FIVE-SCALE-EVENT-ARCHITECTURE.md)。下文仍描述当前实现，包括会主动抬岸的路径；本轮未修复代码。

## 1. 四个对象必须分开

| 对象 | 含义 |
| --- | --- |
| LAKE_BASIN | 一座湖盆的位置、宽度、开挖/填积后的深度与水位 |
| SEEPAGE_LINK / DEBRIS_SEEPAGE_LINK | “这两座湖需要连接”的逻辑请求，不是管道中心线 |
| SeepageNetwork.Result | 实际细体素路径、交叉、扩大空隙、出露及每列 spans |
| Column | 一个 x/z 上地面、水位、块石洞隙、材质及多层水网区间 |

`Plan.SPRING` 和 `Exposure.spring` 不是一回事：前者是历史出口因果标记；后者真的连接已有地表小洼地。

## 2. 湖盆如何变成形状

候选给每座湖分配中心、半宽、深度和比上一座低的水位。`hostColumn` 将 x/z 转成相对 heading 的 along/across：

```text
irregular = 1 + 0.085*sin(along/21 + across/25)
r = hypot(along, across/0.72) / (width*irregular)
level = floor(lake.start.y)
bed = level - depth * max(0,1-r²)^0.85
```

- r<1：使用湖底高度，记录 waterLevel=level。
- 1≤r<1.55：根据 level+3 及外侧上升剖面抬高不足的湖岸，衰减混合。
- 后一湖的岸部操作不会盖掉先前已分配的水体。

所以它不是正圆，但仍属于“带扰动的椭圆型盆地”公式，不是完整侵蚀模拟自然涌现。
“不筑人工渠岸”指新增的**出露小洼地与水路**，不表示主湖盆完全不修改岸部。

`waterLevel` 指首个空气层，不是最高水方块 y。填水范围：

```text
floor(waterBottom)+1 ≤ y ≤ ceil(waterLevel)-1
```

底 45.2、水位 73 时，水方块是 y=46…72。y=73 为空气不能判为漏填。

## 3. 为什么不能再用连线挖隧道

旧实现用两湖连线产生等宽槽，覆盖处抬高地面作顶板，只把明渠变成暗渠，仍像施工产物；用户明确否定。
现实现保留两湖逻辑关系，但每个 link 提出四条不同细路径，之后有条件地加交叉。路径宿主来自 `hostColumn`，**不能修改宿主高度来迁就管道**。

## 4. 水网编译完整过程

### 4.1 选择状态

| 条件（按优先顺序） | Style |
| --- | --- |
| link 无第三个堆积父因果 | FRACTURED_SEEPAGE：裂隙渗漏 |
| 有堆积父且 sediment>.62 | BLOCKED_REROUTED：堵塞改道 |
| 有堆积父、未命中上条、且 plan.extreme | COLLAPSED_COLLECTOR：坍塌汇流 |
| 剩下有堆积父的情况 | TALUS_INTERSTICES：堆积孔隙 |

这是建模规则，不是自然概率统计；jointing 当前未参与。

### 4.2 找湿入口/出口

`port` 在朝另一湖的岸侧内圈挑点，四条主支方向偏移；最多四次向湖心缩回，确保点真在水里。端口 y=floor(湖位)−3。仍找不到则抛异常，不在湖外凭空放水。

### 4.3 低分辨率代价搜索

- GRID=6，8 邻域，A* 风格优先队列，启发式系数 .35。
- 端点包围盒加 36 格边界，失败后缩为 18 格再试一次。
- 每次最多展开 4096 节点；网格总数超过此值也拒绝。
- 代价考虑覆盖厚度、散列裂隙成本、碎屑 cover、已用路线惩罚、堵塞区。
- 堵塞态在两端中点附近保留约 15 格禁穿核心、22 格邻域附加惩罚。
- 两次失败抛异常，不回退成直线渠道。

这里的裂隙通达性来自坐标/种子散列，不是真实节理测量。生产适配器用 `cover != ROCK` 近似 Host.debris，不是完整岩性分类。

### 4.4 细化为面连通体素

`refine` 对粗点微扰 x/z，按下降名义水头与覆盖层设置 y；`stitch` 每步只改变一个轴，相邻水格曼哈顿距离为 1。再去掉回头折返环路。
路径可以在水头以下先下后上，**水体素 y 并非都单调下降**；名义水头和通路高程不同，也没有求解真实压力。

“一格宽”是基础体素分辨率，不代表每个截面永远单格；支路重合、换层和扩大区可更宽，端部可有竖向细井段。

### 4.5 交叉、坍塌与堵塞

非堵塞态寻找相邻主支中部近点，添加短交叉；交叉两端必须落在已有主路。
坍塌扩大要求：另一支路在 8 格曼哈顿距离内、宿主为碎屑、不是湖水、覆盖足够、扩大后保留顶板。
每条 link 最多 5 次局部扩大记录，半径 2–4 格，扰动椭球壳形成断面，底部留部分岩块。下部标 WATER，上部标 AIR；原有水路优先保留。没有扩大记录就降回 TALUS_INTERSTICES。

`chambers` 是接受的扩大尝试数，**不是实际独立三维空腔数量**；扩大段可以重叠。

### 4.6 压缩为多层列区间

Map<Voxel,Fill> 按 x/z 分组，将连续同 Fill 的 y 压成 Span(minY,maxY,fill)。

```text
同一列：WATER 43 / 岩体 44..46 / AIR 47..49 / 岩体 50 / WATER 51..52
```

不能只保留最低/最高 y，否则会删掉中间岩层变成大竖井。`Column.hasWater()` 只指湖盆水；地下应查 passages/networkWaterAt。

## 5. 地下—明水—再入地下的出露

`proposeExposure` 在主水路中段查找候选，最多 24 次尝试：

1. 位于碎屑宿主，非已有湖。
2. 地下有间隔，上游名义水头高于出露水位、下游湖低于它。
3. 在 floor(surface)+1 水平面上四邻域泛洪，寻找既有浅洼地。
4. 超出 ±5 格范围、超过 40 水体素、太深、无围岸或进入其他湖时拒绝。
5. 至少 3 水格，能找到另一主路体素作回流口，两个口位置不同。
6. 只填已有地表空气并打开两根细口，不挖地表长渠、不为水造墙。

Exposure(feed,spring,sink,returnPoint,surfaceWater,mouths) 显式关联两层。
这只是有条件的**含水小洼地/短明水段**，不保证玩家能在地表追踪整条湖链。原版源水静态表达出露，并没有模拟水压推动喷泉或动态水量平衡。

## 6. 密度与方块分工

Column.density：y≤−60 保持实体；通常 surface−y；块石空隙扣空；spans 内给负密度。不论 Fill 是 AIR 还是 WATER，首先都生成空隙，**密度不直接写水**。

AlpineSurfaceFeature.place：

1. 从服务器绑定密度中找同一个 HornPeakDensityFunction。
2. 只写当前 16×16 区块。
3. y=−64…−62 放原版 BEDROCK。
4. 湖盆区间在负密度、实际空气处填源水。
5. 指定岸冰/碎冰位置将表层水换 ICE。
6. WATER spans 只把空气换源水，AIR spans 不填。
7. 出露水安排一次原版流体更新。
8. 解析地表 top 仍为 STONE 时换表面材料，高处可放雪。

若其他 feature 抢先修改了方块，非空气/非 STONE 会跳过；因此计划正确不等于实际方块正确。
ROCK 主要石头/少量安山岩；SCREE 为砾石/安山岩；BLOCKS、RELICT_DEBRIS 为圆石/安山岩。雪是雪层，冰是静态方块，不会真实漂流。

## 7. “没填满”三分法

1. 计划 AIR：坍塌上部有意留空，不算漏填。
2. 实际源水但顶板下细缝：本地 MC 26.2 `FlowingFluid.getOwnHeight=amount/9`，源水 amount=8；上方同种流体时高度=1，渲染还受邻格影响。
3. 计划 WATER，实际空气/石头：继续查漏填、覆写、切割。

露天可能结 ICE，流水高度也可低于源水。不要每 tick 重灌所有空腔，那会掩盖问题并破坏玩家编辑。

## 8. 含水层与全局液面

当前七份 noise settings 均 aquifers_enabled=false、sea_level=−54。主要高山湖由独立计划水位/feature 填。
关闭原版 aquifer **不等于不能生成水**，仍有全局 fluid picker。高山湖不靠全局抬高海平面。
preliminary_surface_level 已使用自定义密度 find_top_surface。重新启用 aquifer 可能引入不匹配的水/岩隔板，必须重验。

## 9. 缓存、性能与范围

- Planner：默认 256 个计划，访问序 LRU，同步锁内首次编译。
- Terrain：24 个网络 Result，同步编译；可能出现锁竞争。
- Density：每线程缓存最近区块 256 列，换区块清空；总内存与工作线程数量有关。
- 水网上限 24000 carved 体素/Plan；每 link 后检查，不代表所有临时集合和峰值内存也被此值严格限制。
- 4096 是每次粗搜索上限，不是每区域总量；每 link 四主支，每支最多两次。
- 端口、搜索或预算失败会抛异常，不是任意输入都安全退化的系统。

规划不读已生成邻区块，避免区块生成顺序决定路径。但 spans 属于当前区域的输出，全支持域边缘没有完整形式化证明；扩大搜索范围/事件偏移前必须增加跨区域水路验证。
