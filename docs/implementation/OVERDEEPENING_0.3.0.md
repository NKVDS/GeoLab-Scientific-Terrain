# 过深盆地：宽幅冰蚀事件与三种静态形态

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

日期：2026-09-12。**r3同包check/科学服/气候服通过并完成各自保存，19F1FFDE候选已归档。不是最终发布或客户端观感验收。**

## 同包r3结果

session95112终止退出0，14m4s；构建/双服SHA256一致：`19F1FFDE3B56547DFCE24ECFE129C58BAFE20C94D81FE2D588771614E633AD1F`。科学19:50:04通过、19:51:31最终保存；气候19:52:25通过、19:52:30最终保存。日志`build/overdeepening-runtime-r3.log`、`build/overdeepening-scientific-r3.log`、`build/overdeepening-climate-r3.log`；归档`build/verified-candidates/geolab-0.3.0-overdeepening-19F1FFDE-not-release.jar`。

实际形态：FLOW_ELONGATED owner(-1,-3)122柱/27暴露低点；ASYMMETRIC owner(2,-3)183柱/24低点；BROAD owner(2,-3)175柱/34低点；另1覆盖下结构及1普通湿湖反例，共645固体柱。普通湖名义盆底117、实际裂隙支撑111、名义水深26/局部水深32、7水体素，完整声明段及240tick稳定检查通过，不改地形或出口高度。专项TP(-714.5,123.05,-2162.5)和位置包通过，但仍是锚点起点而非客户端全链路。

日志门槛七family加盆底分类/`--basin-opening`以及独立单服保存全部通过，14项工具单测通过。六配置240tick及气候对照数据见STATUS。日志仍有系统计数器/SystemReport问题；参数剖面图不等于客户端观感，用户实例未部署。以下r1/r2失败与修正记录保留用于追溯。

## 独立过程而非深水改名

上一F26D分类工作包发现普通冰斗通常高于父谷下游参照，仅有水深不等于生成过深结构。本模块增加`geolab:broad_glacial_overdeepening`，在已接受冰斗/支谷路线之后、沉积与水文之前执行。L3/LANDFORM、PROCESS、phase4，只写BEDROCK。模块不读湖面、不添加水、不抬高坝体。

来源：设计04第16节实际读取的DOVE摘要/引言，支持过深结构与河流基准、古冰蚀、后期填充的区别。以下所有公式/阈值是**未经实测标定的教学代理**，不声称重建了冰压、侵蚀速率或古河流纵剖。

## 父事实、私有形态、输出

- 父事实：已接受Cut、对应Outlet（起点必须一致）、古冰代理、岩体抗蚀代理；沿Outlet指向下游确定有向轴。
- 深度：`22 + 46 * ancientIce * (1 - .55 * resistance)`格。它不依赖最终标签是否能通过，开挖仍不能达到下游参照时直接缺席，不能继续挖直到命中。
- `Shape`私有参数：沿流长度、横流宽度、深度与非对称系数；别的地貌无需持有这些变量。
- 三种形态：BROAD宽盆（近圆内盆）、FLOW_ELONGATED（横向窄于纵向但仍为宽幅盆底，不是裂隙槽）、ASYMMETRIC（顺流两端侵蚀强度不同）。形态本身的枚举不等于最终可见结果。
- 形体在父冰斗内紧支撑，边缘以三次衰减归零；保护已被无关低谷移除的宿主，且不切到Y=-48以下。无运行时变化。
- Candidate保存完整一格柱采样，构造器核对范围、数量、顺序、非有限值和冰/岩参数与深度的一致性。Accepted重新核对开挖总量、至少16个低于父谷参照的柱，不能伪造体积或重复采样。

## 生产组合

ScientificTerrainV3增加有界overdeepeningPlans缓存。每owner至多前两个受水文管理的冰斗参与；体积读取glacialBedBeforeSlots，不读取物源计划，避免材料生成递归。低古冰直接空计划。独立形态随机流不重抽区域骨架或现代雪量；选择权重cirque_lake为0.72、其它配置0.28，只在地学代理准入后使用，不强制配额。

最终glacialBed在同一宿主上提交宽盆侵蚀。已被宽盆占有的冰斗不再叠加原窄槽，也不输出旧窄槽目标，以免两次记账或让宽盆冒充狭槽；其它冰斗的窄槽继续存在。原CirqueFloorIncision生产测试增加了这种父地貌被替代分支，未删除独立窄槽的物理验收。

观测使用独立BasinMorphologyObservation：真正低于参照且连成宽幅的岩石面才能输出过深标记。生产新事件与最终岩面逐柱相符才提供冰蚀来源位图；后期沉积保留底层成因，但实际湖泊标签仍要求有水。水文求解对最终表面重新运行，沉积与地下裂隙照常读新宿主。

开挖账是完整支撑内实际删除量。原MaterialLedger只记其中owner裁剪的保守物源子集，其余冰蚀物不凭空在本地变成堆积。这不是全流域泥沙动力学闭合。相邻/同owner支撑若重叠，最终取最大侵蚀，不允许下游消费原始重复量；已有25owner逐柱体积一致性验证无重复，但完整世界/新种子组合仍需继续回归。

## 当前已完成的证据

- `build/overdeepening-unit-r2.log`：361项断言通过。三形态、冰弱/未选/无法到达基准反例、平滑边界、较低宿主、独立事件顺序、来源与预算篡改、错误有向轴等。
- `build/overdeepening-production-r2.log`：session75289终止退出0。seed19870423、有限9×9Atlas内25owner，21计划、17有水可见过深结构，三形态全部出现；17普通湖、8窄槽目标保留；67263开挖柱的最终glacialBed与单一事件逐格相等，总体积与低点计数吻合。
- 新ScientificRuntimeAudit已加入三形态实际固体低点/水、普通湖反例与overdeepened_basin专项TP。首次整套运行失败，见下一节；修正后37入口纯回归session36022与隔离JARcheck/双服务器session54933正在执行，日志`build/overdeepening-regression-r2.log`和`build/overdeepening-runtime-r2.log`。
- 日志工具新增OVERDEEPENING family，必须有三种形态、反例、专名TP；工具13项单元测试通过。这不是游戏验收本身。

## 组合回归失败及根因修正

首次纯回归session73752与Gradle/session14723均已终止退出1，`overdeepening-regression-r1.log`/`overdeepening-runtime-r1.log`保留。不是一次成功构建；首次科学服务器日志另存`overdeepening-scientific-failed-r1.log`。气候服务器未在该失败运行中完成新世界审计，不能拿上次latest.log冒充本次通过。

1. ScientificRelictTest：有限49owner的遗留舌从1变0。独立`RelictRegressionProbe`分别读取归档F26D与修改后类，确认旧路线各点glacialBed没有变化，但上游普通堆积/占位组合改变，返回的第一个talus供料候选不再满足遗留舌根体条件。旧relictCandidate只检查这一个，失败就放弃整个owner。
   - 修正：同一个有限源区/距离搜索接受消费者校验器；候选不满足遗留舌根体、热历史、路径和材料时继续原搜索，不抬高温度/供料，不强制放置、不扩测试域。普通talus默认校验器保持原先行为。
   - `overdeepening-relict-fix-r1.log` session55893退出0：原49owner重新有1可见/48缺席，正例owner(0,-2)、120柱/5关键点、固体3498.08；仍需完整同包回归，不保证旧坐标不变。
2. 实际JAR审计报“No visibly exposed, broad, below-reference actual floor”。`OverdeepeningAuditProbe`准确复现其采样：owner(-3,-3)BROAD有164采样柱、39个低基岩点被沉积覆盖，露底0、当前表面凹深9.842。分类认为过深成因仍存在是正确的；错在审计把成因和露底状态混为一谈。
   - 修正：实际读取覆盖层下的岩石块和来源材料层，单独记录BURIED_OK，但不能代替三种露底形态。三种露底、湿普通湖反例、覆盖下基岩结构及专名TP都必须过门槛。没有降低露底形态原来的16采样柱/3低点/10格起伏要求。
   - 只读普查日志`overdeepening-audit-census-r1.log` session88732退出0，不是实际方块证据。新方块链路仍以r2结果为准。

## 剖面图回读

`tools/OverdeepeningPreview.java`与`tools/render-basin-sections.py`已生成`build/overdeepening-sections.csv/png`，session55388退出0，PNG实际目视检查。

图显示新增宽幅冰蚀低于独立下游参照、边缘回接原始冰斗床；三个示例分别来自(-1,-2)cut1、(-2,-1)cut1、(-1,-2)cut0。图中湖水沿最终盆地求解，不因侵蚀深度而抬升。

**限制不能省略：**这不是游戏截图；一条纵剖不能验证拉长型的横向宽度，也不是最小出口的完整二维路线。仍看得到参数化内盆及原始相对平坦的冰斗床/下游岩槛，不能把“未增高地形”自动等同用户要求的自然外观；真实客户端与整体岩槛尺度观感仍待验收。

## 尚需

r2已经终止：session36022纯回归退出0；session54933 Gradle退出0但科学审计报错，不能认证候选7251。已归档科学失败与气候通过日志。对保存世界的只读方块解码证实普通湿湖锚点(-2251,-2225)名义地表Y117被声明的112～118含水裂隙切开，真实支撑Y111为stone，详见`build/basin-anchor-saved-r2.log`。新审计明确验证完整水段和其下支撑，保留名义地表、不改变出口高程检查；10项新定向测试通过，完整新包结果仍待核验。

r3同包回归已通过，详情见顶部。继续完整任务中的残舌细分、冰缘/雪缘微地貌、湖冰、指令全链路、跨区块/加载顺序、客户端/性能与最终用户实例替换。当前用户实例仍未部署。
