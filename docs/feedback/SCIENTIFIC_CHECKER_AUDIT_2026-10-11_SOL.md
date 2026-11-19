# 科学地形检查器独立审计（SOL，2026-10-11）

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

## 结论与证据边界

本次仅审计 `build/v4-fixes` 的当前源代码和设计文档，外层旧 `src` 不作为证据。没有修改实现，没有执行测试、构建、基准、Java/Gradle/JFR、游戏运行或统计抽样。父任务的四轮河流性能取证已经结束，主任务仍在继续精确优化；以下行号对应本次读到的文件状态，并非固定提交的复现证明。

文中 Java 短路径均相对于 `build/v4-fixes/src/main/java/com/geolab/worldgen/`；设计与反馈文档路径相对于 `build/v4-fixes/`。表格中省略包名的类可按同名 Java 文件定位。

当前实现确有受限、执行过的岩石历史、实际整数柱几何、材料来源/运输/出口账、湖泊补给与受限河道求解，并非只按地貌名字放行。最明确的缺陷是继承控制场的方向角按普通标量平均。较大的产品契约风险是“已启用/允许尝试”与“教学主题必须实现的内容”尚未分开：当前 PASS 能证明已选成果的局部账和绑定通过，不能证明完整山地过程或全部声明教学内容已经出现。

`NaturalTerrainField` 明确是继承的虚拟宿主，不是构造造山模拟；不能因其采用平滑随机控制就判定它造假。岩石成因历史和山体起伏成因历史是不同的证据义务。此实现尚不能支持“完整模拟山体的构造形成、长期剥蚀及生态演化”这样的更强声明，但源码中也没有发现它把宿主直接宣称为这种模拟。

## 主要发现

### F1：启用模块与必需教学成果缺少独立完成契约（条件性 P1）

证据链：

- `src/main/java/com/geolab/worldgen/natural/RegionalRecipeCompiler.java:43` 明确 L2 只保存控制事实，不断言可选过程成功；`:63` 的 D4 只要求 `selectedAudits` 非空且全部 accepted。
- `natural/RegionalChecks.java:21` 按实际观察到的成果选择检查：只有实际河流才执行 RUNOFF_CHANNEL，只有实际沉积或源才执行 MATERIAL_SOURCE，只有实际湖泊才执行湖泊检查。
- `natural/RegionalLakePlanSource.java:62` 将正流量 transfer 的编译拒绝记录后不加入已实现流；`:116` 允许继承宿主成为已接受候选；`:120` 山地尝试失败时保留宿主。
- `extension/BuiltInModules.java:24` 显式 `AbsencePolicy.SKIP_WITH_REASON`，必需事实列表为空；`:34` 原生适配器没有类型化 prerequisite facts。现有原生代码仍有程序化的依赖与拒绝，不能据此说它完全没有依赖检查。
- `contract/FrozenTerrainPlan.java:52` 检查必需层 ACTIVE 和 PRESENT facts；`contract/ApprovedTerrainContract.java:30` 将 facts 定义为局部收据引用，`:46` 从编译建立 PASS，并未添加每个声明地貌的成功覆盖义务。

因此，多个可选过程均未成功、只剩继承宿主时，仍可能符合当前局部 PASS 契约。若启用含义只是“允许在条件合适时尝试”，这不是错误；若用户保存的主题承诺完整冰蚀山地、河网或遗迹舌体，则该 PASS 会误被解释为主题完成。不能把普通可选缺席直接判为科学错误，也不能用 `enabled` 偷换 `required`。

建议增加显式的 `OPTIONAL / REQUIRED / DISABLED` 内容义务，并以实际过程、来源、最终几何和接收者事实满足 REQUIRED。正供水但未实现的 transfer 应留在声明的未解决义务中；只有产品契约明确允许省略时，才随原因跳过。禁用模块及其专属依赖不必执行；已启用且实际产生效果的过程必须满足所需物理依赖。不要通过允许凭空造河、放宽守恒或补写成功标签修补完成率。

这不要求每座山同时含全部地貌。必需成果可以定义在独立教学区域、样本族或明确指定的 feature 上，而非强制叠加在每个物理域。当前全部勾选的默认值（`NaturalExtensionRegistry.java:79`、`:93`）也没有改变 SKIP_WITH_REASON 的缺席政策。

### F2：方向角插值存在确定的周期性错误（P2）

`natural/NaturalTerrainField.java:113` 将 `jointStrike` 加权求和，`:121` 对 `windAxis` 同样求和，`:125`、`:126` 除以总权重后返回。方向变量的 0 与 2π 相邻，等权 ε 和 2π−ε 被算成 π，产生反向结果。若节理走向是轴向变量，1° 和 179° 应接近同一轴，普通平均却给出 90°。这是一项数值语义错误，和使用虚拟控制场是否合理无关。

随机方位经普通平均可能集中到角域中部；本轮没有测量实际方向分布或地貌影响程度。确定的是 NaturalTerrainField 的数值语义缺陷，不能仅凭 `metre/SeededV4MountainAssembler.java:339` 有 `sample.jointStrike()` 消费者就证明当前 dedicated/remediation 山顶切削受它影响。

#### F2 影响范围补核：地质生产路径覆盖了宿主走向

`natural/RegionalLakePlanSource.java:25` 在 materials/dedicated/remediation 分支建立 GeologicalEnvironment 并 freeze 为 common。`geology/GeologicalEnvironment.java:57` 先取得继承宿主控制，但 `:60` 明确用 `geology.history(x,z).parent().strikeRadians()` 覆盖 `c.jointStrike()`；`:70` 将自身作为 continuousFields 冻结。`metre/MetreRegionalEnvironment.java:116` 在 continuous 路径直接读该地质 `at()`，`:118` 将已覆盖的走向放入 Sample。山顶 `common.sample()`（`SeededV4MountainAssembler.java:336`）因此收到地质父走向，而不是 NaturalTerrainField 的标量插值走向。再按切后高度读岩石的 `MetreRegionalEnvironment.java:149` 保留的是这个已经覆盖的 Sample 走向。

当前默认 GeologicalField 的四种 seed 模式均由模板提供父方向，未从 NaturalTerrainField 接入走向。`GeologicalHistory.java:244` 的 crossSection 父方向为 0；`:285`–`:286` 的 structured 父方向为 0；`:315` 的 intrusiveSystem 和 `:338` 的 ancientVolcanic 亦为 0。因此当前 dedicated/remediation 山顶使用的是模板父方向 0。F2 的宿主 `jointStrike` 错误被此路径屏蔽，不能据此报告当前地质山顶实际反向或错误偏转。模板父方向与局部变形弱面未充分耦合仍是独立 F4 范围问题。

| 输入/路径 | 是否保留 F2 数值 | 已发现的实际消费者与可作结论 |
| --- | --- | --- |
| dedicated/remediation 的 jointStrike | 否，被 GeologicalEnvironment.at 覆盖 | 山顶切削消费地质父方向；当前模板为 0；不能证明受到 F2 宿主走向污染 |
| 非地质 RegionalAlpineEnvironment 的 jointStrike | 是，`RegionalAlpineEnvironment.java:27` 原样传递 | 山地适配器使用 common.sample 的方向，存在可达消费者；本轮未运行或量化最终切削差异 |
| dedicated/remediation 的 windAxis | 是，`GeologicalEnvironment.java:61` 原样传递；Sample/缓存/接缝继续保留 | 在当前 natural/metre/geology 原生区域源中，只发现传递、保存和比较，没有发现以它计算风积雪、冰动力学、湖冰或侵蚀方向的物理过程 |
| V3 的风雪/湖冰 | 有独立 windAxis 消费者，但不是此输入 | `v3/StaticSnowPlan.java:131`、`:142` 与 `WindSnowTransport.java:69` 等计算风暴露/搬运，`LakeIcePlan.java:82` 计算迎风量；输入来自 V3 自己的 StaticSnowPlan.climate，不能证明 native GeologicalEnvironment 的风向已被消费 |

V3 来源核对：`ScientificTerrainV3.java:289` 通过 `StaticSnowPlan.climate(seed,x,z,atlas.conditions(...).modernSnow())` 建立雪 forcing，`:1205` 同样建立湖冰气候；`:1209` 传给 LakeIcePlan 的 windAxis 来自该气候。`StaticSnowPlan.java:81`–`:85` 自行生成 Climate。当前 `metre/MetreRegionalEnvironment.java:152` 的 Climate 只包含温度、降水、snowSupply，`geology/SeasonalSurfaceCover.java:47`–`:53` 也未读 windAxis。因此“错误风向仍进入地质 Sample”与“错误风向已经改变当前 native 雪/冰地貌”必须分开，后者没有源码消费链证据。

建议分别定义有向风向和无向构造轴：前者采用 sin/cos 圆均值，后者使用双角表示再还原；合向量接近零时输出显式未定向状态或定义稳定的保守策略。同步检查标量查询/导数路径、接缝比较、指纹版本和所有缓存等价测试，不能只改一个返回路径。修复会改变科学模型结果，应独立版本化，不能混入要求 raw-bit 等价的性能缓存补丁。

### F3：雪的时段标签与温度 forcing 不一致或未充分定义（P2）

`geology/SeasonalSurfaceCover.java:12` 声明 `[-180d,0): prior cold season; current water event [0,1h)`；`:48` 却在 final-bed 气候温度上加 `RegionalParentDrainage.WARM_SEASON_OFFSET_C`（15°C），`:52` 用它分配整个 180 天的水量。`geology/CryosphereMaterial.java:26` 在温度非负或坡度超过界限时不留雪。于是基准温度 −5°C 的柱会以 +10°C 处理“前冷季”降水，所有水都不能成为保留雪。

水量账可以闭合，`RegionalChecks.java:63` 也可验证时段字符串、柱数与雪水不重叠，但这些自洽检查不能独立发现 forcing 的时段错配。现有实现确实按最终矿物地形计算并冻结逐柱雪层，不能说它只贴了雪标签。

必须先决定模型语义：若要计算前冷季积雪，应提供独立冷季 forcing；若要计算暖季后残雪，应明确冷季积累与后续融雪/输出的阶段，或将简化模型及 epoch 命名为暖季残雪代理。仅把 +15 删除或仅改字符串，都不能自动证明跨季水量与冰雪过程正确。不要把同一份当前小时降水同时记给湖河和前季雪。

### F4：局部构造方向到地貌方向的耦合存在缺口（P3，范围性）

`geology/GeologicalFrame.java:19` 会变换岩层法向，`:31` 会改变断层损伤区连通孔隙，`:41` 保持历史变换顺序。`geology/GeologicalEnvironment.java:58` 将露头材料的抗蚀性、节理密度、导水率反馈给环境，但 `:60` 使用 `history.parent().strikeRadians()`。补核时 `metre/MetreRegionalEnvironment.java:149` 再按最终高度读露头岩性仍保留 `inherited.jointStrike()`；在此地质路径中该 inherited 值已经是地质父方向，当前模板为 0，而非 NaturalTerrainField 的插值方向。山顶切削使用该样本方向（`SeededV4MountainAssembler.java:339`）。

因此“材料强度已反馈”不能证明“当地褶皱、层理或片理方向已控制全部地貌”。这不证明切削方向必然错误：层理法向不等于节理轴，不能直接互换。建议将 bedding、foliation、joint families 和有效弱面分别定义，选择可用的有证据方向传递给相应过程；未耦合时明确声明地质父方位代理。不要把变形法向硬替换为节理走向。

## 山体、地质与历史来源

| 环节 | 当前直接证据 | 可以支持 | 不能据此支持 |
| --- | --- | --- | --- |
| 大地形宿主 | `NaturalTerrainField.java:6`、`:60`、`:74`：独立 seed 控制和 C2 高度重建；remediation 另有间距/版本 | 连续、有界、可复现的继承教学背景 | 板块运动、造山抬升、均衡补偿或长期河流剥蚀生成该山体 |
| 地质省与岩石来源 | `GeologicalField.java:17`、`:27`：seed 选择四类模板，4096m 省；`GeologicalHistory.java:242`、`:275` | 受限沉积/压实、侵入/冷却、古火山、构造运动学、变质历史 | 全球岩石比例、地质区域统计、真实地体拼合史 |
| 历史检查 | `GeologicalHistory.java:177` 每个历史在构造时执行 GeologicalChecks 并拒绝失败 | 不只是最终材料名字；所有构造出的地质省都有内建历史审计 | 只看 RegionalChecks 四角就断言内部历史完全未审计 |
| 地层与侵入 | `GeologicalChecks.java:14`、`:29`、`:51` 检查年代、压实/胶结固体账、不整合移除、有限岩浆、容纳空间和冷却 | 模板内来源与年代约束 | 完整热力学、矿物相图、流体、潜热或弹性应力模拟 |
| 褶皱/断层 | `GeologicalFrame.java:6`：可逆、保体积运动学 | 共享岩石/contact 查询的受限结构变换 | 构造应力、脆性破坏起始或山脉形成机制 |
| 露头与古剥蚀 | `GeologicalField.java:68` 宿主须低于 paleo surface；`:77` 古移除质量明确为不可花费的历史出口 | 露头兼容性、避免古移除质量重复资助本地沉积 | 该高度差由实际山体剥蚀动力学计算得到 |
| 风化 | `GeologicalField.java:48` 只在继承顶层约 1m 执行晚期风化 | 指定时段和范围内的表层材料代理 | 后来切削的新露头也经历完整长期风化史 |

源码明确限定代理的范围，是优点。`GeologicalField` 的风化在后续局部切削之前，新露头保持新鲜岩石可以符合时序，不能自动列为 bug；若教学目标要求最终全景长期风化外观，则应增加对应时段、来源与物质输出过程。四种地质模式随 seed 选择而不是所有岩性每个区域都出现，适合作为教学样本族，不能据此认证世界比例。

## 气候、水文、冰蚀、沉积与生态

| 领域 | 已执行/检查 | 证据限度与待补义务 |
| --- | --- | --- |
| 气候 | `RegionalAlpineEnvironment.java:22` 固定海平面 6°C 并继承递减率/降水；`RegionalChecks.java:95` 逐柱冷阈值；`:104` 实际液态水柱暖季相态 | 冷阈值很大程度由输入构造保证，证明主题相容而非独立气候验证；降水、风、背风雪分布未获得独立区域校准 |
| 上层径流 | `RegionalParentDrainage.java:48` DAG 累积，湖雨只算一次，回流 credit 重新加入；`:123` 128m 单元、经验径流 forcing | 不是精细分水岭或多年气候径流；一小时清单不能认证完整流域、水循环或全年河流持续性 |
| 米级河道 | `DownhillMetreRoute.java:42` 严格下降、D4 相邻搜索；`MetreSurfaceFlowCompiler.java:158` 横向岸界和容量，Manning/临界代理 | flat、回水、汇流、宽浅散流超出当前求解域；UNKNOWN 是未证明，不是自然不存在 |
| 湖泊 | 最终床面、实际坝控/导水率、完整补给/接收者/溢流收据；`RegionalLakePlanSource.java:175` 有限固定点重算 | 固定点失败是 UNKNOWN；0 量化水体不冒充湖；几何阈值与湖泊景观质量仍需校准与运行验证 |
| 冰蚀山地 | `SeededV4MountainAssembler.java:239` 实际汇集区、谷/冰斗合成；`MetrePeakRidgeObservation.java:73` 绑定实际冰斗及最终整数柱观察 | 冰川方向/范围由虚拟历史处方，未求解多年冰川质量平衡和动态应力；不能由一个古冰标量认证冰川史 |
| 古冰运输 | `MetreAncientIceHistory.java:48` 有序退缩包络，`:65` 实际切除供给；运输潜势和独立 Removal | 包络/势流是允许的受限模型，不等于完整冰川动力学；需标示代理与标定状态 |
| 侵蚀/沉积 | `SeededV4SolidAssembler.java:330` 切前露头抗蚀性和分层侵蚀；`RegionalMaterialClosure.java:14` 实际运输/出口路径，`:41` 精确 source=deposit+received export | 各类地貌出现频率与粒度/风化/搬运参数未得到统计校准；不应将守恒成功解读为所有材料成因都完整 |
| 遗迹舌体 | `RegionalLakePlanSource.java:130` 缺完整湖 receiver account 时 withheld；`RegionalMaterialClosure.java:46` 要求自有接收账 | 当前自然区域路径不保证实现 RELICT_TONGUE；这一 fail-closed 保护应保留，并体现在 REQUIRED 完成义务中 |
| 季节雪 | 不可变逐柱雪 byte、最终矿物面、质量 summary、当前水雪不重叠 | 无侧向风积、厚冰川或孔隙冰；F3 的季节 forcing 尚需澄清 |
| 生态/游戏 | bare-rock biome、单一 alpine_surface feature、山羊生成表；无植被生成证据 | 裸岩范围不要求森林；山羊刷怪表不能证明栖息地/食物/承载量模型；静态 biome 温度不能证明 native 气候已驱动所有游戏系统 |

`docs/design/09-BARE-ROCK-SCOPE-AND-HEIGHT.md:139` 明确不承诺细湿底面植被湿地生态。裸岩主题中无森林不是科学缺陷。若宣称完整山地生态，则需另设土壤、植被、水热、动物栖息地和分布义务。

### 河流拒绝应如何解释

`DownhillMetreRoute` 在有界支撑内搜索严格下降可达图，不是只走一条贪心路径。它不会削山开渠来强迫成功，这是正确约束。连续床面 3m→3m→2m 可以有下降水面/能量坡度，但严格下降床面模型排除了前两个柱之间的路径；这说明求解范围窄，不能说明自然水无法通过。

河道横向半宽 6、最大深度 8、固定粗糙度 0.04 等参数（`RegionalParentDrainage.java:218`）和实际岸界共同约束解；无岸界、超宽流、容量不足、未解析坑洼会拒绝。Manning 的均匀流假设不能代替回水/非均匀流解。[USGS 的 Manning 适用条件说明](https://wwwrcamnl.wr.usgs.gov/sws/fieldmethods/Indirects/rantz.htm)明确水面/能量坡度与床面平行是均匀流条件；[USGS 开渠水面线计算资料](https://pubs.usgs.gov/twri/twri3-a15/html/pdf.html)提供回水曲线这一独立求解问题。这里是依据官方检索摘要的范围核对，没有完整审阅这些资料。

父任务提供的最新诊断是特意按上游高度筛选的 14 个 transfer：memo OFF/ON 等价，1 个成功、13 个 UNKNOWN。早期 seed73 的 7 个 transfer：旧布局 1 成功/6 confined-capacity 拒绝；remediation 为 5 个无严格下坡路径/2 个无岸界拒绝。两组都不是随机或总体样本，不能写成世界河流失败率，更不能由其推出缓存改变科学结果。

真正需评估的是地形类别覆盖：陡槽、宽浅河、阶梯/平床、回水、汇流、坑洼、冰蚀谷和湖出口各自处于可解、明确不支持还是未实现状态。保留拒绝原因，并在 REQUIRED 契约中处理正供水的未实现转移。不要为提升成功率静默修改床面或忽略来水。

### 冰斗、刃脊和角峰

观察器有较好的反标签保护：它读最终整数柱、实际冰斗 ID/面角，角峰需要至少三个包围方向，未靠 “horn” 字符串认证。`MetrePeakRidgeObservation.java:13`、`:33` 同时明确它使用未标定的教学阈值，排除全球 prominence、动态冰和最终游戏块可行走性。

默认山地适配器 `SeededV4MountainAssembler.java:297` 的 cirqueProposal 在 `:319` 首次成功后返回，单次路径至多提供一个冰斗。它不能独自供给角峰三面义务。PEAK_RIDGE 是更广的峰脊观察，不等于必须生成 horn；若用户明确要求角峰，需增加多个真实侵蚀面和供给路径，而不是降低三面条件。缺成功 MOUNTAIN 时 PEAK_RIDGE 会 unavailable（`:122`），并未直接把宿主顶点冒充成果。

科学对照：[美国国家公园管理局冰川地质说明](https://www.nps.gov/glac/learn/nature/glacial-geology.htm)把冰川增长联系到冬季积累超过夏季消融，将刃脊联系到两侧冰川侵蚀、角峰联系到三面或更多方向侵蚀，且区分侵蚀、搬运和冰碛沉积。这支持保留多面与真实运输义务；它不能提供当前数字阈值的标定，也不能单凭最后形态反演唯一历史。

## L1–L7、D0–D5 与最终科学证据

生产路由已从调用点核对，而非只阅读未用框架：`ScientificSpatialPublicationFactory.java:77` 按保存 profile 解析注册 provider，`ScientificPlanSourceRegistry.java:34` 将 regional/material/dedicated/remediation 模型注册为 RegionalAlpinePlanSource；`RegionalAlpinePlanSource.java:81` 实际调用 RegionalRecipeCompiler，`:93` 将材料模型交给 RegionalMaterialsPlanSource；后者 `:16` 在任何模块启用时进入 RegionalLakePlanSource，无模块时仅执行地质露头支撑路径。`ScientificGenerationBridge.java:359` 的实际区域准备从已绑定 source 获取 plan。以上是源码调用链证据，不是本轮运行 trace 证明。

| Feature / 保存控制 | 生产路径中的实际激活 | 是否保证必然出现 |
| --- | --- | --- |
| REGIONAL | 区域模型提供继承宿主与空间支撑；不是一个必然成功的构造历史模块 | 不保证构造造山；主题输入与模型身份已有明确限定 |
| MOUNTAIN | enabled 时尝试 assemble；失败记录原因并保留已接受宿主 | SKIP_WITH_REASON，没有逐域必出地貌契约 |
| PEAK_RIDGE | MOUNTAIN 或 PEAK_RIDGE 开启都会进入山地适配器，但适配器缺成功 MOUNTAIN 时不给 peak 证据 | 必须有实际山地/冰斗依赖才可认定；启用本身不保证成功 |
| DEBRIS / ANCIENT_ICE | 从启用 family 中按域选择一个执行；湖泊可尝试额外冰候选作为替代而非累加源信用 | 不保证两个都出现；条件与完整材料账约束实际成果 |
| RELICT_TONGUE | 区域湖/材料路径因缺完整兼容 receiver account 明确 withheld | 当前路径不保证；若选为 REQUIRED，应 UNKNOWN |
| LAKES | enabled 时对有效替代状态求湖泊，完整 receiver/rebudget 后才采用 | 无可行解则跳过；不保证每个域有湖 |
| FLUVIAL | enabled 才 discover 上层来水，随后对正 transfer 求实际米级河道 | 编译拒绝不进入物理流；启用不保证完整正来水覆盖 |

依据 `RegionalLakePlanSource.java:22`、`:120`–`:158` 和 `SeededV4MountainAssembler.java:85`、`:122`。区域模型、feature 成果和每个条件性过程的依赖是三件不同的事；当前检查不能将它们合并为“所有 feature 都已强制执行”。

| 层/阶段 | 当前区域适配器的实际工作 | 判断 |
| --- | --- | --- |
| L5 / D1 | 保存 recipe、seed、模型/definitions 指纹 | 是选择事实，不是地形结果 |
| L4 / D1 | 计算区域支撑与坐标溢出约束 | 是空间责任，不是大陆/板块推演 |
| L3 / D2 | observation windows、物理域 | 是域布局，不是独立流域成因模型 |
| L2 / D2 | enabled selections 的控制事实 | 不证明对应过程成功 |
| L1 / D3 | opaque exactCompiler 调用现有物理编译 | 真实科学工作大部分在这里；层标签不能代替子过程证据 |
| L6、L7 | regional profile 标为 unavailable | 正确拒绝全球责任，未启用不必执行 |
| D0 | definitions 与 activation declaration | 准入，不是科学真实性总审计 |
| D2 | 完整支撑/工作预算 | 超预算 UNKNOWN，不是物理 REJECT |
| D4 | 当前 selected audits accepted | 已选结果有效性；缺 REQUIRED 主题覆盖（F1） |
| D5 | seed 一致、候选位于声明域、freeze | 冻结身份；不能把输入 fact 升格为完整山体史 |

依据：`RegionalRecipeCompiler.java:37`–`:84`、`ScientificGenerationOptions.java:123`、`contract/ActivationProfile.java`。区域流程用依赖闭包 activate，而非 activateFull；关闭的模块不应被强制启动。通用 work graph 的 unknown/预算/缺 provider 处理与取消传播是执行保障，不等于各科学学科已经提供实现。

设计文档已经提出正确边界：`docs/design/03-IMPLEMENTATION-AND-ACCEPTANCE.md:15` 区分读取/接口/候选/写块/稳定性，`:229` 四视图科学评价不应由一个成功标签代替；`docs/design/04-SCIENCE-AND-EVIDENCE.md:96` 不可从最终形态推唯一历史，`:174`、`:261` 数值阈值/系数未标定；`docs/design/09-BARE-ROCK-SCOPE-AND-HEIGHT.md:17` 以完整独立裸岩主题为目标，`:165` 要求实际启用物理效果有计算。实施契约需要把这些目标分解为可检查的必需成果，而非把 L1–L5 ACTIVE 当作全部完成。

## 检查器可能误报与漏报

证据等级：F2 的周期性数值问题由源码与数学反例直接证实，但该 jointStrike 在当前 dedicated/remediation 山顶路径被覆盖，保留的 windAxis 也未发现进入当前 native 物理过程；不能报告已改变该路径地貌。F3 的 epoch/温度错配直接可见，但正确修复取决于残雪或冷季的设计选择；F1 是源码证实的完成契约范围及条件性声明风险；F4 是方向耦合范围，尚不能定量断言造成多少形态错误。没有独立标定集，因此任何误拒绝率、漏检率、地貌成功率或系统性方向偏差幅度均未测得。

- 误报为科学完成：已有收据/层 ACTIVE/宿主适合冷山主题，被外部解释为全部教学地貌或长期山体史完成；当前检查没有这种覆盖证明。
- 漏报输入语义错误：同一角度/温度 recipe 同时生成和校验，账闭合与 fingerprint 一致不能识别 F2/F3。
- 误判自然不可能：把 SEARCH_EXHAUSTED_UNKNOWN、无严格下降路、无岸界或未实现回水解释为真实自然条件下无水文解。
- 误判地质未检查：只看到 RegionalChecks 四角检查，忽略每个 GeologicalHistory 构造时的完整内建审计。
- 误判代理造假：把明确声明继承宿主、运动学或冰势代理，按未宣称的高精度板块/冰动力学模型要求否定。
- 未证明最终教学形态全部稳定：峰脊/山地过程有自己的实际观察，但总门并未显示在所有沉积、水和季节覆盖组合完成后，对全部声明形态统一独立重观测的覆盖契约。这里是证据缺口，不是已经观察到某个峰被后续组合破坏。

## 修改与验证优先次序（本轮未执行）

1. 先冻结术语：每个主题的允许/必需/禁用成果、继承输入、执行过程和模型不支持范围。为 REQUIRED 绑定完整依赖与实际结果收据，并显示 withheld/UNKNOWN 原因。
2. 分离科学修正与性能修正：方向周期性和季节 forcing 属于版本化模型变更；当前 immutable per-transfer memo 属于等价缓存，验收保持原算法、结果和 raw bits。
3. 增加角度周期性/旋转协变、轴向对称、近零合向量用例；检查所有 fast/scalar/gradient 路径和接缝语义。
4. 雪测试覆盖前冷季积累、暖季残雪语义、最终矿物面、坡度、阶段互斥和水量去向。检查器应使用独立 epoch/forcing 约束，而非只比较固定字符串。
5. 构造材料测试覆盖省内部、最终切削露头、折叠/断层变换和方向消费者；区分岩性属性、层理/片理和节理有效方向。
6. REQUIRED/OPTIONAL/DISABLED 组合测试覆盖正供水被拒绝、缺山地前置、遗迹缺 receiver、全部可选过程跳过，以及必须内容无法实现的 UNKNOWN。禁用模块不得成为无关硬依赖。
7. 河道以类别分层抽样，报告样本框、seed/模型、正供水总数、成功/拒绝原因和未支持类别。不要把特选 14 个 transfer 当总体；若增加平床/回水/更宽流域求解，必须完整重验最终床、接收者和水量。
8. 在全部合成后重观测 REQUIRED 地貌/湖坝/材料/雪，验证同一最终 immutable geometry/material/water fingerprint；再做四视图及游戏 runtime/ticks 验证。

必须保留的保护：严格 source identity/seed/profile/support 边界；原顺序与 exact arithmetic；八个物理域、ordered prefix lake rebudget 与 final rebudget；有限固定点失败 UNKNOWN；量化零湖不冒充水体；源切除必须在最终床中；古移除不能花费；source/deposit/received-export 完整账、湖雨只算一次、return credit、接收者和水守恒；最终床变化后重新求解；未解汇流/回水不得放行；批准冻结和取消/预算传播；REJECT 与 UNKNOWN 的区别。

## 本轮未取证

没有独立执行任何 memo 等价、单元/集成测试或最新冷性能实验；14 个 transfer 结果为父任务提供的诊断，不是本审计重跑。没有启动客户端/服务端、检查四视图、证明 water ticks 或长期地形稳定。`AlpineSurfaceFeature.java:299` 已明确 runtime 稳定性需另验；材料实际读写校验不等于全景科学验收。

官方 NPS 冰川地质页面已打开核对。部分 USGS 页面直接打开曾返回 403/超时，本文仅把明确标注的官方检索摘要用作受限水动力模型范围对照，没有声称全文审阅。没有取得参数标定、真实气候/地质数据、总体地貌覆盖率或生态承载量证据。
