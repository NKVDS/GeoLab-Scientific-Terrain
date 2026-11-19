# 02 事件机制、连续性、区域合理性与大外貌

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

本章是接手核心。源码基准：2026-09-11，0.2.0。所有数值是当前实现的教学/游戏控制量，不是实测地学常数。

> 新需求已另写[五级因果事件设计v3](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/01-FIVE-SCALE-EVENT-ARCHITECTURE.md)。它补上本文明确缺失的全域拓扑、五级约束与原子模块契约；仍是提案，不改变本文的0.2.0实现事实。

## 1. 用一句话回答“到底怎么生成”

**先有一个全坐标共享的山地基础场；再在每个区域里，按相关潜变量提出一组有因果关系的局部地貌事件；校验后将它们变成高度和地下空隙；区域边缘退回共同基础场，避免硬拼接。**

最重要的限定：当前是“共同底图 + 局部事件群”，不是已经完成“全球地貌拓扑图 + 连续汇水流域求解”。相邻区域不会协商一个共同山口、同一条主脊或同一条流域出口。

## 2. 从玩家选择到方块的完整链路

```text
配置页选择 profile
  └─ FixedBiomeSource + NoiseBasedChunkGenerator(settings)
       └─ noise settings 的 final_density = geolab:horn_peak_height
            └─ RandomState 绑定 regional_seed 噪声
                 └─ HornPeakDensityFunction.mapChildren(visitor.visitNoise)
                      └─ 从三个噪声采样取 seedFingerprint
                           └─ AlpineTerrain + AlpineRegionPlanner

查询一个方块 (x,y,z)
  └─ HornPeakDensityFunction.column(x,z) [线程局部列缓存]
       ├─ AlpineTerrain.hostColumn(x,z)
       │    ├─ 连续基础高度 + 邻域 uplift 插值
       │    ├─ 所属区域 plan 的峰脊/切割/堆积事件
       │    ├─ 湖盆、水位、冰片标记
       │    └─ 局部空隙 + 边缘衰减 + 顶部软限制
       └─ SeepageNetwork.compile(plan, hostSampler) [区域网络缓存]
            └─ 多段独立竖直空隙区间 passages
  └─ Column.density(y) → 岩体 / 空隙
  └─ AlpineSurfaceFeature.place → 水、冰、基岩底层、岩面、局部积雪
```

`hostSampler` 必须调用**不包含网络的** `hostColumn`。如果在 `SeepageNetwork.compile` 里反过来调用完整 `column`，会递归编译自身。

### 种子的重要细节

当前 Planner 构造参数名叫 `worldSeed`，真实运行传入的却是**种子绑定噪声的指纹**，不是直接传入 `ServerLevel.getSeed()`。
`regional_seed` 引用 `geolab:regional_seed`；`mapChildren` 让 MC visitor 注入已初始化噪声；三个采样坐标为 `(17.25,39.5,-81.75)`、`(-213.75,7.25,1021.5)`、`(1024.125,-78.5,3.75)`。
缺少此字段会走旧的单高度函数分支，不执行新区域/水网。测试必须证明噪声 holder 已绑定，不只证明字段存在。

指纹让不同游戏种子影响区域随机数与基础场偏移；但这是散列派生，不保证跨游戏版本噪声实现改变后仍保持相同地形，也不提供无碰撞数学承诺。

## 3. 四个空间层次——不要混为一谈

| 层次 | 尺度/单位 | 当前职责 | 不负责什么 |
| --- | --- | --- | --- |
| 游戏区块 | 16×16 格水平范围 | 实际分块生成、保存与加载 | 决定地貌家族 |
| 区域计划 | 768×768 格，即 48×48 区块 | 选主状态、事件和湖链；缓存计划 | 全球山脉/水系规划 |
| 方向组 | 4×4 区域，即 3072×3072 格 | 共享粗方向，再加局部偏转 | 保证主脊端点相连 |
| 极端配额组 | 5×2 区域，即 3840×1536 格 | 六普通、四极端的数量配额 | 决定流域、气候或可见面积比例 |

此外，基础高度场在约 48–1200 格等多个频率上叠加，它不是另一个“格子层”。

### 负坐标例子

```text
regionX = floorDiv(x, 768)
regionZ = floorDiv(z, 768)

x=-1   → regionX=-1，localX=floorMod(-1,768)=767
x=-768 → regionX=-1，localX=0
x=768  → regionX=1，localX=0
```

不能换成 Java 整数 `/` 与 `%` 后直接使用；负数向零截断会破坏坐标归属和边缘逻辑。

## 4. 区域潜变量：谁真的影响什么

`AlpineRegionPlanner.candidate` 首先从当前候选的随机流取值：

| 变量 | 当前取值 | 消费路径 |
| --- | --- | --- |
| `uplift` | `[0.35,0.95)` | 基准/峰顶设计、邻域抬升修正 |
| `incision` | `[0.20,0.92)` | 冰斗与谷地切割、是否有湖、湖深与湖间降高 |
| `damage` | `[0.10,0.90)` | 崩塌/破脊选择，主脊宽度，与沉积相关 |
| `sediment` | `clamp(0.45*damage + U[0,0.45),0,1)` | 堆积尺度、谷底宽度、湖盆填浅、堵塞类型 |
| `snow` | `[0.15,0.85)` | 湖冰标记及高处稀疏积雪 |
| `jointing` | `[0.10,0.80)` | **记录并检查范围，但当前未被路径/几何实际消费** |

这些不是完整物理过程。例如沉积供给与破碎相关，但没有岩石体积守恒。水路搜索里的 `joints` 是坐标散列成本，不是本表 `jointing` 的消费。

**只有 uplift 做了邻区插值。**damage、incision、snow、variant 等并非都在边界渐变。不能写成“所有区域潜变量都平滑融合”。

## 5. 主家族与二十种状态怎样选

单独 profile 锁定 Family。综合 `typical_landscape` 返回空 Family，再从五个 Family 中等概率抽一个候选主家族；随后按下表细分。候选被拒绝后重抽，所以**最终被接受的家族分布不保证精确均匀**。

| 家族 | 决策规则 | 变体标识 |
| --- | --- | --- |
| HORN | damage > .65 时崩塌，否则三个均匀选择 | `COLLAPSED_SHOULDER` / `INTACT_HORN` / `ASYMMETRIC_HORN` / `TOOTHED_SUMMIT` |
| VALLEY | sediment > .65 时填积，否则三个均匀选择 | `INFILLED_TROUGH` / `BROAD_TROUGH` / `ROCK_BAR_STEPS` / `HANGING_TRIBUTARY` |
| DEBRIS | 连续四个枚举项均匀选择 | `SCREE_APRON` / `DEBRIS_CONE` / `BLOCKFALL` / `RELICT_TONGUE` |
| RIDGE | damage > .65 时缺口，否则三个均匀选择 | `BREACHED_CREST` / `NARROW_ARETE` / `BRANCHING_CREST` / `SADDLE_CHAIN` |
| LAKE | sediment > .60 优先浅盆；否则按 incision > .72、>.50 分深槽/加深，剩下基岩湖 | `SHALLOW_INFILL` / `DEEP_SLOT` / `OVERDEEPENED_BASIN` / `BEDROCK_TARN` |

DEBRIS 使用 `Variant.values()[SCREE_APRON.ordinal()+随机数]`，因此移动枚举顺序有隐藏影响；不能只改名字就认为安全。

每个计划都先放主脊、冰斗切割和谷地。主状态决定额外构件，并不把基础三件套删除。因此“单独岩屑配置”仍有山脊和谷地背景。

## 6. 局部事件坐标系和宿主地形适配

`Frame.point(u,v,y)`：以区域中心为原点，先缩放局部 u/v，再按 heading 旋转，最后加小偏移。这样同一组模板中的脊、谷、堆积和湖保持相对位置，而不是各自随机散落。

- heading 来自同 4×4 区域组的共享随机方向，加 `[-0.25,0.25)` 弧度偏转。
- footprint：普通 `[.72,.98)`、极端 `[.60,.98)`，只缩放水平坐标；**不会自动同比缩放事件 width/depth**。
- 中心偏移有上限，避免整个事件群挤出自己的区域。
- base 原为 `88+24*uplift`。运行时在 Frame 中取 5×3 个宿主地形采样，令 `base=max(48,min(base,hostMinimum-10))`。

这一步解决了早期把湖谷抬成独立人工平台的问题，但它只是 15 点启发式，不是完整地形拟合/最优化。

主要模板：主脊约从 u=-235 到 205，谷轴约从 u=-110 到 250、v=105。HORN 再加两条支脊和多侧冰斗切割。只是骨架约束，最后实际形状还由高度执行器决定。

## 7. Event 数据结构与执行分类

```text
Event(id, kind, causes[], start(x,y,z), end(x,y,z), width, depth)
Plan(key, variant, extreme, latents, heading, events[], attempts, repaired)
```

当前 `id` 由事件列表长度产生，消费代码常用 `events.get(id)`。**它既是因果标识又被当成数组下标**；校验器未完整强制任意外部事件 id 连续，新增加载入口时不能假设它能校验所有非法输入。

width 通常是半宽/影响尺度，depth 通常是高度修正量；它们不是所有 Kind 统一的物理含义。逻辑联通的 width/depth 都是占位值 1，不能改它们来调实际水路宽。

| Kind | 父关系 | 真正如何生效 |
| --- | --- | --- |
| `CREST` | 主脊无父；支脊可指主脊 | `hostColumn` 增加局部脊线起伏 |
| `CIRQUE_CUT` | CREST | 局部下切 |
| `VALLEY` | CIRQUE_CUT | 谷地剖面下切 |
| `TRIBUTARY` | VALLEY | 另一条支谷剖面下切 |
| `ROCK_BAR` | VALLEY | 加高局部岩槛 |
| `COLLAPSE_SCAR` | CREST | 削减局部岩体高度 |
| `DEBRIS_DEPOSIT` | CREST 或 COLLAPSE_SCAR | 局部堆积增高与 cover 标记 |
| `RELICT_DEBRIS_TONGUE` | DEBRIS_DEPOSIT | 舌状堆积修正 |
| `GLACIAL_EXCAVATION` | VALLEY | 记录开挖成因；不单独再切一次地形 |
| `SEDIMENT_INFILL` | GLACIAL_EXCAVATION，可加 DEBRIS_DEPOSIT | 记录填积成因，湖深已在 candidate 算完 |
| `LAKE_BASIN` | 上述开挖、填积 | 湖盆几何、水位和实际冰片标记的主消费点 |
| `SEEPAGE_LINK` | 两湖 | 水网编译入口，不是直线管道 |
| `DEBRIS_SEEPAGE_LINK` | 两湖 + 堆积 | 选择孔隙/坍塌/堵塞水网状态 |
| `BLOCK_VOID` | DEBRIS_DEPOSIT | 有顶板和避湖约束的局部空隙 |
| `SPRING` | DEBRIS_SEEPAGE_LINK | **因果/出口标记，无独立几何执行分支** |
| `SHORE_ICE` | LAKE_BASIN | **记录/修复关联标记**；实际冰计算在 LAKE_BASIN 消费分支 |

因此只增加 `SPRING` 事件不会自动长出泉；当前真实出露来自 `SeepageNetwork.Exposure`，与这个 Kind 不同。

## 8. 事件链实例：有崩塌的湖区

```text
CREST
 ├─ CIRQUE_CUT → VALLEY
 │                 ├─ GLACIAL_EXCAVATION A → SEDIMENT_INFILL A → LAKE A
 │                 └─ GLACIAL_EXCAVATION B → SEDIMENT_INFILL B → LAKE B
 └─ COLLAPSE_SCAR → DEBRIS_DEPOSIT → BLOCK_VOID
                              └──────────────┐
LAKE A + LAKE B + DEBRIS_DEPOSIT ────────────→ DEBRIS_SEEPAGE_LINK
                                              ├─ SPRING 标记
                                              └─ 水网编译：四条主细水路 + 可选交叉
                                                   ├─ 堆积孔隙
                                                   ├─ 堵塞改道
                                                   ├─ 合格汇聚处局部坍塌扩大
                                                   └─ 合格小洼地出露 → 再入地下
```

`collapsed` 条件：主状态为崩塌肩/缺口脊/块石堆积之一，或 damage>.65 且极端。生成疤痕后配套堆积和块石空隙。
是否生成 DEBRIS_SEEPAGE_LINK 还要经过 `canCover` 检查：堆积必须确实靠近**两湖之间暴露地段**，而不是只在区域里任意存在。

湖盆生成条件：主家族 LAKE，或综合 profile 且 incision>.40。其余独立 profile 不生成湖链。
湖数 2–4；湖位沿同一局部谷轴排列，横向带扰动；水位逐个下降。相邻湖之间加逻辑连接，**没有把不同区域的湖组成统一汇水网络**。

湖深不是独立抽签：开挖 `14+30*incision+(extreme?20:0)`，深槽再加 14；浅盆减弱开挖。填积 `6+15*sediment`，浅盆另加 12。两者相减再带少量扰动，限制为至少约 5 格及不穿过所设底界。是“有因果的压缩模型”，不是冰川流动数值模拟。

### 手算一遍：从区域条件到三个湖

下面是**便于理解的假设输入，不是某个真实种子的采样报告**。省略不影响算式的横向扰动：

```text
profile=cirque_lake，key=(-1,0)，extreme=true
uplift=.70，incision=.80，damage=.75，sediment=.60
heading=0，footprint=.80，中心偏移=0
宿主15点采样最小高度=88
湖数=3，各湖扰动取0，width取30
```

1. 区域中心为 `(-384,384)`。Family 固定为 LAKE。sediment=.60 **没有大于** .60，所以不是浅盆；incision=.80>.72，主状态选 DEEP_SLOT。
2. 原 base=`88+24*.70=104.8`，宿主适配后 `max(48,min(104.8,88-10))=78`。
3. 峰顶设计量 summit=`78+80+50*.70+25=218`。这是事件设计值，不是承诺最高方块正好 y=218。
4. damage>.65 且 extreme，虽然主状态是深槽湖，仍会附加崩塌疤痕、堆积和局部空隙。这说明**主状态和子事件不是互斥标签**。
5. 三湖局部 u 为 −100、50、200，v=108。变换后中心 x 为 −464、−344、−224，z=470.4。
6. 湖位为 `base+18-i*(8+5*.8)`，即 96、84、72。
7. 开挖量=`14+30*.8+20+14=72`，填积量=`6+15*.6=15`，深度扰动为0时为57。
8. 底界限制 `depth≤water-10` 后三湖仍为57，湖底中心约39、27、15。实际执行会 floor 水位并离散方块。
9. 邻湖水平间距120，大于 `30+30+10=70`，间距检查通过。接着根据堆积是否真正碰到两湖中间地段选择逻辑 link 类型。
10. 水网编译器不沿 −464→−344→−224 直接挖槽，而是根据这些湖里的实际湿端口与宿主成本搜索细路。

相同主状态可以因底图、潜变量、缩放、候选拒绝和路径成本不同得到不同结果；但这种多样性仍受当前模板和参数范围约束，不是无限形态自由度。

## 9. 候选—验证—修复，实际做了多少“投机”

1. 确定区域 extreme 配额，固定于区域 key，不随候选重试改变。
2. 最多提出 3 个候选；不同 attempt 使用不同盐值。
3. 每个候选检查结构与空间关系；第一份合格即接受。
4. 三份都不合格时对**最后一份**局部 repair：缩小冲突湖半径、限制湖深、同步 SHORE_ICE 宽度。
5. repair 后仍失败则抛异常；没有无限重试，也没有“随便生成平地”的兜底。
6. 合格 Plan 不可变，缓存后复用。

校验器检查：事件量、有限坐标/正宽深、已出现父引用、某些 Kind 的父类型、湖底和湖盆间距、两湖水位方向、堆积与中间地段关系、崩塌有堆积、堆积联通有出口标记。
**不检查**：岩性可溶性、完整水量守恒、所有岩壁稳定性、地貌是否“好看”、地表与地下所有位置是否吻合、邻区拓扑连接。

所谓“投机”是两个层次的有界候选生成（区域计划、水网粗路径），不是一个已被证明比全算更快的 AI 解码器。当前没有对照基准证明加速比；总耗时仍需测量。

## 10. 连续性具体由什么保障

### 10.1 共同基础高度场——宏观起伏的底图

`HornPeakDensityFunction.continuousAlpineHeight` 使用连续插值 value noise、坐标扭曲、多尺度脊谷项。主要尺度：1200/620 宏观与区域、330/185/105 脊谷、92/54 峰冠、86/48 岩面修正。其坐标不按区域切断。

这个函数里仍有名为 `extreme` 的 760 格噪声增强项；它**不是** `Plan.extreme`，其注释说 3:2 不能作为比例证据。真正精确 3:2 只由 `isExtreme` 保证。

### 10.2 邻区 uplift 插值——基础高程不跳

`blendedUplift` 以区域中心为网格采样点，取四个区域计划 uplift，分别用 `smooth(t)=t²(3−2t)` 插值。

```text
foundation = continuousAlpineHeight(x+shiftX,z+shiftZ)
             + 22*(blendedUplift(x,z)-0.60)
```

因此不是“在区域边界平均所有事件”。只平滑了一个基础控制量。

### 10.3 同一 Frame 和共享粗方向——区域内部有关系

同一事件群共享旋转/缩放/偏移，脊、冰斗、谷和堆积不会各自朝随机方向。同 4×4 区域组方向近似一致，有助形成成片外貌。
但**方向组边界可变向**，方向本身没跨组插值，也未连接端点。

### 10.4 事件边缘衰减——局部修正回到共同底图

`hostColumn` 最后取距本区域边缘距离 d：

```text
envelope = smooth(clamp(d / 64, 0, 1))
surface = lerp(foundation, eventModifiedHeight, envelope)
```

边缘 d=0 时局部高度修正为零；到 64 格内侧恢复全部影响。衰减函数端部斜率为零，有利于避免接缝，但这**不是所有空间位置的 C1 连续性证明**：`min/max/abs`、离散 cover、湖岸和显式空隙还有其他边界。

Plan 的 360 格包络只检查 start/end 与 width；执行器部分 reach 实为 width×2.4，所以包络检查不是精确全支持域边界。最后边缘衰减起到了补充保护作用。
水位、地下 spans、材质不会自动跟着这个高度 envelope 一起缩放。当前依靠小范围事件布局和测试限制风险；扩展到区域边缘的湖或洞前必须新增边界测试。

### 10.5 先完整计划，再区块内落地——避免生成顺序决定形状

解析高度和水网由种子/key 计算，Feature 只写当前 16×16 区块。不先读取“旁边区块已经放了什么”来决定水路，因此并行生成顺序不应改变规划结果。
原版水更新、天气和实体活动是生成后的变化，不包含在这个确定性保证中。

## 11. “区域合理”与“大外貌合理”分别保证到哪

| 命题 | 当前状态 |
| --- | --- |
| 一座角峰旁的局部冰斗、谷地和堆积有相关位置 | 已有局部 Frame 和因果约束，仍是模板化启发式 |
| 表面不按 768 格突然切成另一高度 | 共同底图、uplift 插值、64 格衰减；有有限样本接缝测试 |
| 一段谷底有按序高差的湖链 | 已有区域内湖位、水位和网络关系 |
| 数个区域方向类似，远望可形成片状山地 | 部分支持：4×4 方向组 + 连续基础场 |
| 每条主脊跨区域接到下一条主脊 | **没有** |
| 相邻主家族按完整地学相容矩阵选择 | **没有**；综合家族先随机选 |
| 大区域之间遵循全球地质演化或排水出口图 | **没有** |
| 所有生物群系边界与地貌边界对应 | **没有**；综合入口固定 biome |

这就是本版大观的真实来源与边界。今后若要提升全域连续的“顺序大观”，优先补上跨区域锚点、边界契约、流域出口/脊线图，而不是继续加强边缘平均、把全部地形磨平。

## 12. 安全修改这套机制的检查表

- 保留已有 profile/codec 标识，防止存档和配置读不出来。
- 改一个事件：同时检查 candidate → validate → hostColumn/网络消费 → Feature → 对应测试。
- 改排列：保证事件 id 与列表索引仍一致，父因果先出现。
- 改 768 或 64：同步负坐标、包络、缓存、湖/洞边缘测试，不能只改一个常量。
- 改潜变量：搜索字段 getter 的所有调用，确认它真的参与执行而非仅存储。
- 新增“全域”保证：必须新增跨区域验证；不要用局部数十万次采样冒充全球拓扑证明。
