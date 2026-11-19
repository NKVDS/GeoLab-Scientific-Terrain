> [!NOTE]
> **历史调研归档（2026-11-13 标注）**：本文为 V4 时期的调研，不构成现行指令。现行规范见 **[V5 总纲](../v5/README.md)**。

**GeoLab 0.3.8 / V4 全模块：地形真实性与区块性能调查**

调查日期：2026-10-03。对象是玩家刚创建的最新版本世界。

当前生成规则的米制坐标、部分物质与水量约束有科学意义，但其实际输出不能视作经过验证的真实山地模型。已经确认两个直接原因：区域底形的高度变化相对于水平尺度过大；局部山谷被矩形边界硬截断，产生原生山谷中不存在的巨大高差。整体过陡已在玩家存档的完整出生区块中验证。区块慢也有独立的代码和实际 JAR 微基准证据，主要来自每体素重复查询二维柱、共享锁、同步全区域规划及目录扫描，再被 8192 高度和 32 视距放大。

这次是调查与论证，没有实施地形规则或性能修复。

实际安装包是 [geolab-0.3.8-playtest.1.jar](<C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/geolab-0.3.8-playtest.1.jar>)，SHA-256 为 `c13fee309a0d087a08913e268a5a387ee2122422ed13d843b1fd9918b0a961ec`。它与 [v4-fixes 的构建产物](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/build/libs/geolab-0.3.8-playtest.1.jar>) 的哈希一致。本文源码定位全部指向该工作树；项目根目录 main 中的旧 0.3.6 不作为本次玩家版本的依据。

实际存档为 `C:\Users\aaabb\Desktop\.minecraft\versions\26.2-NeoForge_26.2.0.76\saves\新的世界 (9)`，种子为 **440088799599254137**。读取其 `data/minecraft/world_gen_settings.dat` 得到 revision 4 和全部八个模块的 profile；`level.dat` 确认 `geolab:scientific_region_terrain`、minY=-2048、高度8192、规划状态 APPROVED。实际 JAR 重算得到10个选中计划、10个 binding，所有导出的候选底形均被选中；重算批准指纹与存档中的 `f1f65dd7b66996f1c8da7b658e2fd4cb44b27327b9a8a0d5d41b1dc644d58287` 完全一致。

| 证据 | 本次直接完成的工作 | 能支持的范围 |
|---|---|---|
| 玩家日志与存档元数据 | 读取实际版本、seed、profile、世界高度、视距及卡顿记录 | 确认调查对应正在玩的版本与世界 |
| 安装 JAR 的地形计算 | 导出 origin region 全部2,097,152根柱，包含沉积后的最终固体表面；核对选中计划和批准指纹 | 这个 seed、这个区域的产品模型输出 |
| 已保存方块 | 读取出生区块全部256根柱，及若干其他已保存位置；未生成缺失区块 | 模型与实际落块的局部一致性 |
| 分阶段重建 | 同 JAR、同 seed，分别读取原始底形、未截断山谷、合并山谷、冰斗、峰脊与最终固体表面 | 定位巨大高差第一次出现的生成步骤 |
| 性能微基准 | 实际 JAR 运行区域准备、批准/目录和密度读取；测累计线程分配量 | 这些函数的成本；不是游戏完整 FPS/MSPT 测试 |

**一格一米解决的是采样单位。地形是否合理，还取决于高宽比例、坡度、曲率、排水网络、岩性和过程之间的联系。** USGS 的一米 DEM 规范把“一米”定义为水平栅格尺寸，并另外讨论裸地高程数据及产品质量；它并不意味着任意填入该栅格的高度都是合理地形。这一对程序化地形的推论来自分辨率与形态的区别。[USGS 1-Meter Digital Elevation Model specification](https://pubs.usgs.gov/publication/tm11B7)

可以把一幅地图的像素做得很小，同时把100米宽的山画成1500米高。每个像素仍符合比例尺，山的整体比例却已改变。对高度场，坡度由高度差除以水平距离决定；把方块尺寸固定为1米不会自动限制这个比值。

当前 V4 的区域控制高度来自 [SeededV4PlanSource.java:50](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/SeededV4PlanSource.java:50>)：

```
控制点 Y = 700 + 1800 × ridge(seed, x, z)
ridge 的随机格点间距 = 128 米
环境控制点间距 = 16 米，之后双线性插值到一米柱
```

这里的 `ridge` 实际是随机格点值的平滑插值，不是由流域分水岭或构造走向形成的山脊网络。`1800/128 = 14.0625` 是高度幅度与随机格距之比；1800米是可用幅度，并非每一对格点都实际相差1800米。若以独立均匀随机值作理论参照，相邻值的平均绝对差为1/3，对应约600米高差在128米内变化，割线坡度约78°。实际 seed 的完整测量比这个理论参照更有证明力。

本次使用一米中心差分计算坡度：X方向取 `(h(x+1,z)-h(x-1,z))/2`，Z方向同理，二者平方和开根号后取反正切。排除区域最外一圈，内部样本数量为 `(2048-2)×(1024-2)=2,091,012`。面积统计按水平投影栅格计，不是按陡坡实际表面积加权。海拔按产品基准 `Y+1024` 计算。

| 指标 | 未经局部改造的区域底形 | 最终固体表面，含沉积 |
|---|---:|---:|
| 高程Y范围 | 703.386–2497.701米 | 703.386–2497.701米 |
| 相对海平面的海拔范围 | 1727.386–3521.701米 | 1727.386–3521.701米 |
| 坡度中位数 | 81.738° | **81.709°** |
| 坡度大于60°的水平面积比例 | 92.320% | **91.861%** |
| 相邻一米柱的最大高差 | 20.333米 | **1441.457米** |

最终表面只有16,591根柱与底形不同，占0.7911%；**99.2089%的固体表面仍是原始噪声底形**。湖水会改变视觉和可见水面，但不改变这项固体地表统计。把最终地表按产品规则取整后，坡度中位数仍为81.808°。因此整体陡峭在连续高度阶段就已存在，方块取整只产生很小的统计差异。

81.7°意味着该处梯度量级约为每水平1米升降6.9米。真实山地可以有接近垂直的岩壁，单独一处陡坡不能证明不合理；问题是这种坡度占据大面积，并且来自固定高宽比的随机底形。自然山地的坡度分布还受丘坡、谷头、冲积/基岩河谷等不同过程控制，不能用一个统一的“允许坡度”概括。Montgomery的研究正是用坡度—汇水面积关系区分这些过程域；本次没有把某个坡度阈值当成所有山地的硬上限。[Montgomery 2001, Slope distributions, threshold hillslopes, and steady-state topography](https://ajsonline.org/article/88259-slope-distributions-threshold-hillslopes-and-steady-state-topography.pdf)

尺度的作用也可直接做几何论证：对于同一局部形状，若把水平长度扩大8倍，或把高度起伏缩小至1/8，81.7°会变为约40.6°，计算为 `atan(tan(81.7°)/8)`。方块仍然可以是一米。这个例子说明应校准高宽比例，不是建议直接把某个参数统一乘8，也不是对另一个生成区域的实测预测。

下面的总览来自实际安装 JAR。三维面板的X、Z、Y使用相同米制比例，显示出生点附近512米见方范围。它是模型诊断图，不是游戏截图，也不是现实 DEM。

![区域地形、坡度和真实比例诊断](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/v4-landscape-diagnostics.png>)

还有一个独立的网格形态因素。[MetreRegionalEnvironment.java:80](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/MetreRegionalEnvironment.java:80>) 使用16米双线性插值。实际底形沿X方向的二阶差分，在非16米控制网格线上平均绝对值仅 `2.84e-13`，而网格线上约为1.496。这意味着沿坐标轴的16米段内高度是线性的，坡度变化集中在网格线；它会强化折面和轴向规律。双线性曲面一般不是整块平面，因此这里不把它描述为“每16米一个完全平面”。改变插值可缓和这种感觉，但不会消除1800米幅度/128米格距造成的过陡。

**局部巨大断崖已经定位到矩形合并。** [SeededV4MountainAssembler.java:188](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/SeededV4MountainAssembler.java:188>) 在每条slot内最多尝试四个202×330米发现窗口，从真实汇水掩膜内选出一个完整矩形。随后 [同文件:414](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/SeededV4MountainAssembler.java:414>) 在矩形内使用山谷，在矩形外立即恢复原先底形，没有要求边界上的切削量归零。

本种子的slot3中，山谷实际改造支持域是 `X=-389..-342，Z=-252..-205`，正好48×48=2304根柱。分阶段重建得到：

| 位置 | 原始底形Y | 未裁剪原生山谷Y | 合并山谷Y | 冰斗后、峰脊后、最终固体Y |
|---|---:|---:|---:|---:|
| (-342,-252) | 2234.579 | 796.398 | 796.398 | 796.398 |
| (-341,-252) | 2237.855 | 796.581 | **2237.855** | 2237.855 |

原始底形在这一步只差3.275米，未裁剪山谷只差0.183米；合并后却差1441.457米。这个巨大高差第一次出现在VALLEY合并，后面的冰斗、峰脊和沉积都保留了它。因此可以明确认定：这是局部支持域硬截断产生的几何伪影。为改造矩形计算出一份正确的挖方体积，也不能使这种人工边界成为合理的自然谷壁。

![山谷硬截断与剖面](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/v4-valley-boundary.png>)

**这处最大断崖的区块尚未存在于玩家存档中，不能声称玩家已看见这一处。** 它是该已批准产品模型在同seed下的确定输出。已经落块的出生区块 `(8,3)`、`X=128..143，Z=48..63` 状态为 `minecraft:full`；全部256根柱的最高非流体方块Y都等于模型的 `floor(finalSurfaceY)`，没有差异。这个完整区块的196个内部坡度样本，中位数为81.808°，全部大于60°。它独立验证了正在玩的世界确实使用这套过陡底形。其他部分抽查区块还处于carvers或initialize_light等阶段，未用这些半成品证明最终水体正确。

完整数据在 [saved-world-validation.json](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/saved-world-validation.json>)，阶段数据在 [stage-trace.log](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/stage-trace.log>)。

八项模块的“勾选”表示允许参与生成，不保证每一项在每个区域都有成功结果。本次实际模块日志和重跑结果一致：

| 模块 | 本区域实际交付/通过编译的上下文 | 科学与形态解释 |
|---|---|---|
| REGIONAL | 生成整个区域的底形 | 128米噪声格距与1800米幅度主导整体轮廓 |
| MOUNTAIN | 9个slot的山地上下文 | 有真实地形上的汇水发现，但局部矩形合并破坏连续性 |
| PEAK_RIDGE | 9个slot的峰脊上下文 | 局部切削对整体底形影响有限；计数不等于9座经现实校准的山峰 |
| LAKES | 9个slot有量化静水 | 总计113,371根湿柱；静态预算不证明整个自然排水网络成立 |
| ANCIENT_ICE | 3个slot | 使用明确声明的虚拟历史和沉积模型，不是实地古冰川重建 |
| DEBRIS | 0 | 实际提案报出 `NO_ROUTE_IN_SUPPORT` |
| RELICT_TONGUE | 0 | 多个供料路径提案均报出 `NO_ROUTE_IN_SUPPORT` |
| FLUVIAL | 0 | 没有完整下坡出口路径，或出口段被判 `UNCONFINED_SECTION` |

这些数是成功slot/context的计数，不能直接解释为湖、峰、冰斗的实际数量。完整提案拒绝原因保存在 [module-diagnostics.log](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/module-diagnostics.log>)。部分山谷尝试还报出 `SEARCH_EXHAUSTED_UNKNOWN`，其含义是计算预算内没有完成求解，不能据此认定自然界不存在对应地形。

[SeededV4SolidAssembler.java:165](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/SeededV4SolidAssembler.java:165>) 又把2048米宽的区域分成10条204/205米宽、1024米长的带状slot，用seed偏移的循环顺序分配碎屑、古冰、残留冰舌或裸基底。在全开配置下四类按slot循环，而不是先依据地质、冰川历史和输沙通道发现过程域。这是明显的教学内容布局代理。约束失败时会保留底形，所以不能宣称每条带一定出现可见接缝；但自然地理分布的首要决定因素不应是固定条带编号。

尺度校准也需要从局部公式扩展到完整地貌。当前冰斗提案的新增下切参数约2–6米、半径参数约4–8米；这个半径是无界碗形公式的尺度，不是最终冰斗边界半径，不能直接把它叫作8–16米直径的冰斗。重建slot3时，一次冰斗新增切削只改变451根柱，但这也不是包含既有谷底、头壁与出口的完整冰斗面积。真实对照资料中，Evans与Cox对9个区域1593个冰斗统计的总体中位长度约625米、宽656米、起伏310米；作者明确提醒样本不代表全球。这些数据应作为选定山地区域的校准参照，而非所有冰斗的尺寸下限。必须用一致的地貌边界定义来比较当前最终地形。[Evans & Cox 2015, Size and shape of glacial cirques](https://www.geomorphometry.org/uploads/pdf/pdf2015/EvansCox2015geomorphometry.pdf)

当前岩石抗性0.7、节理密度0.4、走向0.2、渗透参数0.3、古冰强度0.8等基本控制在全域取常数。温度仍随海拔按递减率变化，但这些常量没有构成具有区域差异的岩性、构造与气候历史。常数和静态代理本身可以用于科学模型；问题是其适用场景、参数来源与外部校准尚不足以支持“真实自然地形”的结论。古冰历史独立于现代温度是合理建模选择，不应以今天温暖为由否定古冰，也不应把seed生成的虚拟年代表当作测量事实。

水文部分值得保留的是最终固体表面上的盆地计算、量化水位和独立供水约束。[SeededV4WetAssembler.java:517](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/SeededV4WetAssembler.java:517>) 明确将模式降雨体积除以时间，转为稳态入流率交给静态求解器。因此本次没有证据支持“湖在一小时内凭空灌满”的指控。真正已经观察到的问题是这个seed没有交付通过约束的河流网络；局部盆地和水位预算不能替代区域尺度的上下游联系。

噪声和静态形态代理都可以成为有用的统计模型，不必在游戏中逐年模拟百万年的地质过程。可靠的替代方法应保持宏观起伏、汇水拓扑、山脊与局部形态的联系，并在真实数据上检验输出。例如Cordonnier等人的地形生成工作把抬升、汇水面积和坡度参与的河流侵蚀结合在一起，反复建立排水图，再用地貌核构造细节；它展示的是这种跨尺度联系，而不是证明必须照搬论文算法。[Cordonnier et al. 2016](https://onlinelibrary.wiley.com/doi/10.1111/cgf.12820)

外部文献的证据范围：Evans–Cox四页论文已读取；USGS规范的定义使用官方出版记录；Montgomery与Cordonnier使用出版方/作者机构的原始来源索引和摘要，全文PDF打开未成功，本次不主张逐条复核其所有公式或实验。没有下载并计算现实山地 DEM，也没有完成多seed、跨区域的统计校准。因此可以确定当前规则的具体缺陷，尚不能给出“改成某组参数就完全真实”的验收承诺。

**性能子代理按要求以高推理强度完成了独立审计。** 下表直接来自已安装 JAR、玩家seed、独立Java进程。分配量是线程累计新建对象的字节数，不是常驻内存；10GiB累计分配不意味着同时占用了10GiB。

| 阶段 | 测量耗时 | 累计分配量 |
|---|---:|---:|
| origin region准备，2,097,152根柱 | 11.279秒 | 10,224.5 MiB |
| 准备后合同/选择编译 | 164毫秒 | 408.5 MiB |
| 发布并建立完整地貌目录 | 2.182秒 | 1,701.1 MiB |
| 8192高区块的密度读取循环，三次 | 94.8 / 83.0 / 94.9毫秒 | 每次约352 MiB |
| 同样读取模式、384高 | 3.962毫秒 | 16.5 MiB |
| 四线程读取四个8192高区块 | 541.5毫秒 | 四线程合计1,408 MiB |
| 探针内256列缓存对照，相同checksum | 25.8毫秒 | 0.045 MiB |

主要热路径在 [HornPeakDensityFunction.java:298](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/HornPeakDensityFunction.java:298>)：V4密度每个三维体素调用 `isVoid(x,z)` 和 `column(x,z)`，没有使用旧分支的256柱缓存。而 [NativeMetreColumnSource.java:175](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/metre/NativeMetreColumnSource.java:175>) 在每次查询中持同一provider锁，检查批准状态、查slot、查询材料/水文并构造Column等对象。柱的几何与Y无关，同一柱却被反复解析；8192×16×16就是2,097,152次读取。四线程微基准没有得到相应吞吐增长，但没有真实游戏JFR锁等待数据，不能把该组计时当作稳定的并行倍率。

第一根柱还可能承担整个区域的同步工作。[ScientificGenerationBridge.java:173](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/v4-fixes/src/main/java/com/geolab/worldgen/ScientificGenerationBridge.java:173>) 在持桥锁期间准备区域，随后建立全量目录；区域水平覆盖相当于8192个16×16区块。非anchor缓存只保留六个区域，驱逐后可能重新准备。目录观察又遍历完整二维表面并使用大量对象与HashMap。区域边界会触发这种机制，但玩家这份日志只记录origin region完成，不能声称已经从该日志证明一次实际跨域冻结。

8192高配置有512个16高section，普通384高为24个，高度遍历量相差21.33倍。实际噪声配置没有给V4 final_density添加插值包装，Minecraft的填充循环仍遍历整个垂直cell跨度。玩家日志还确认视距32；按方形包围范围估算，65²=4225个区块位置，相比视距10的21²=441约9.58倍。实际集合受距离形状和生成状态依赖影响，不能宣称必定同时加载4225块，也不能把21.33与9.58相乘当作实测游戏减速倍率。

另一项次级浪费是表层、每水格/材料格/基岩格的授权重复进入 `requireWorld`，为固定规格重算SHA-256并格式化指纹。独立微基准10万次约209毫秒、累计分配1,144MiB；这项在游戏总耗时中的占比尚未测。批准与撤销检查应保留，但固定不变的规格指纹可以缓存。

实际玩家日志记录出生区准备 `30661 ms`；视距改为32后，18:26:25关闭光影，18:27:36仍记录服务器落后5442毫秒/108tick。因此光影可增加客户端成本，却不足以解释全部区块生成问题。微基准各阶段和这30.661秒来自不同测量，不能据此精确拆分这次游戏等待。密度微基准也不包括实际落块、heightmap、光照、网络、存盘、Sodium网格或GPU工作；天空光、显卡和磁盘的具体占比仍需游戏内profile。

性能审计的源码逐项定位、采样栈、复跑命令和全部限制，见 [PERFORMANCE_REPORT.md](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/performance/PERFORMANCE_REPORT.md>) 与 [实际JAR基准日志](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/performance/v4-actual-jar-probe.log>)。缓存对照未实施产品所需的撤销检查，且有JIT/执行顺序影响，只用于证明重复柱计算可以被消除，不能作为已实现优化的速度承诺。

建议按以下顺序推进，前两项地形问题与性能问题都应视为优先工作：

1. **校准区域底形的高宽比例，并修复局部边界。** 选定具体的目标山地类型，以同分辨率真实DEM检验坡度、局部起伏、曲率、山脊间距和坡度—汇水面积关系。山谷支持域需覆盖实际作用范围，或明确采用过程内的闭合边界条件；拒绝未闭合提案。仅在最后把断崖“磨圆”会改变挖方、物料及水文见证，必须重新计算这些证据。
2. **V4每区块取得256根不可变柱，再处理所有Y。** 在生成任务和写入边界检查廉价的批准epoch/撤销状态，缓存固定规格指纹；不要删除审批保护来换速度。验证同seed的固体、水、材料输出与原包一致，以及撤销后不会继续写入。
3. **分离宏观规划、局部一米求解、区块实现与地貌目录。** 同一区域用同一个future去重，预算内异步预取；不持全局桥锁编译。完整目录按需或后台构建。二维高度场可按section批量处理深层均质岩石与高空空气，避免完整解析每个体素。
4. **让过程域来自共享环境与实际拓扑。** 用岩性、供料、历史冰场和排水路径决定地貌分布，校准完整峰/冰斗/谷形；固定条带轮换应作为明确的教学布局选项。对本seed的运输与出口拒绝原因作专项验收，区分工作预算耗尽、范围不足与物理不成立。
5. **在独立新世界做受控验收。** 固定JAR、seed、profile与视距，测生成阶段p50/p95、chunk/s、主线程tick、分配率/GC，并测试跨域和缓存返程。随后再根据JFR或同类实际profile决定光照、客户端等优化。临时将视距降到8–12可以减少任务量，但不会修复地形或柱读取架构。

所有本次脚本都只读玩家世界。新增报告与探针写在项目的研究目录；没有改生产源码、部署JAR、游戏设置或存档。早期探针使用产品默认日志配置时，在项目根目录ignored `logs/` 产生过探针日志；后续已指定研究目录的仅控制台日志配置，没有修改或清理玩家实例日志。

可复核的研究产物包括 [完整统计JSON](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/landscape-statistics.json>)、[地形导出探针](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/V4LandscapeProbe.java>)、[分阶段探针](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/V4StageTrace.java>)、[模块诊断探针](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/V4ModuleDiagnostics.java>)、[只读存档检查](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/check_saved_world.py>) 和 [统计/制图脚本](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/science/analyse_landscape.py>)。

复跑Java探针时，classpath需要把上述实际安装JAR放在 [runtime-classpath.txt](<C:/Users/aaabb/Desktop/codex/MCmod-Scientific teaching geography system generation module/build/science-performance-audit-20261003/performance/runtime-classpath.txt>) 前面；JDK25、`-Xmx4G`，并设置 `-Dlog4j2.configurationFile=build/science-performance-audit-20261003/performance/log4j2-audit.xml`。`V4LandscapeProbe` 参数为种子与输出目录；`V4StageTrace` 和 `V4ModuleDiagnostics` 参数为种子。统计脚本参数为导出的 `region_0_0.bin` 与输出目录；存档脚本参数为存档目录、该二进制与输出目录。输出包含 `CODE_SOURCE`，可确认没有误用旧代码。
