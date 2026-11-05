# V5 云端计划推进与验证边界

2026-11-05 角峰继续推进：[多侧共享岩石账与候选负结果](S2-SHARED-ROCK-AND-HORN-GAP-2026-11-05.md)。
真实 seed73 有限搜索扩至 6 个分散高点、48 次调查，仍无三向候选，详细评估调用为 0，
专项以失败退出；不降低标准、不把几何搜索当古冰证据。新增共享岩石数值结算，复核原
横断面冰蚀账后对同一声明库存限额分配；空间映射仍须调用者提供，尚无后壁退缩、
真实多侧岩体映射或角峰。共享账 127 项定向检查通过；未运行全套或 Minecraft。
默认生成与已安装 `.43` 不变，候选搜索的失败和共享账的通过分别记录。

2026-11-05 19:32 性能修复进展：[`.43` 实包与安装回执](S2-GENERATION-PERFORMANCE-2026-11-05.md)。
完整编译、隔离 Minecraft 新世界/保存/重开已通过。47 区块 fresh 为 1,756 ms，
重开 305 ms；目标区块摘要与 `.41` 相同。另一次 JFR 下四线程冷 9 区块 741.763 ms，
53 项结果等价检查通过，默认采样门槛下没有记录到 monitor-enter 事件。
`.43` 已替换原实例 `.42`，旧包已备份，另三个模组哈希不变；未完成图形客户端入世验收。
角峰继续推进多侧候选排水轴的真实来源与剖面验证，尚不宣称冰斗或角峰生成完成。

2026-11-05 S2 冷生成并行度修正：[生成性能修复与回执](S2-GENERATION-PERFORMANCE-2026-11-05.md)。
`.42` 已修复缓存容量过小引发的历史反复重算；本轮再把落石、流水、积雪的整块计算
移出共享缓存锁内，同一块保持单次计算、不同块可并行，活动构建有界。325 项地形历史
检查及与 `.41` 的 53 项逐位结果对照通过。当时 Gradle `compileJava` 因共享问题报告重名退出；
后续完整编译与服务端验证已补齐，见上方更新，客户端冷启动提速仍未证实。
随后回到角峰，先验证同一继承场的多向候选排水轴剖面，不把同一条轴上的站点冒充多侧冰斗。

2026-11-05 角峰前置更新：[连续共享节点岩床演化](S2-ICE-BED-EVOLUTION-2026-11-05.md)。
将逐边冰蚀体积各半集总至共享节点与双控制宽度，使剖面相邻段连续且全体移除体积守恒；
132 项定向检查通过。逐边空间分布不保真，冰体积/冰面未重映射，尚无自然多侧冰川证据，
不接入默认地形；`.42` 安装与生成性能结果不变。下一步先找同一真实种子山体的多侧冰斗几何，
禁止从季节雪量直接推断古冰。

2026-11-05 角峰路线续推：[冰蚀体积到岩床变化](S2-ICE-BED-EVOLUTION-2026-11-05.md)。
补上已完成冰流和有限岩石账到实际剖面岩床坐标的单步保守更新；复用冰流，不重算求解器。
这是有限体积岩床，不是连续重网格、岩壁后退或完整多侧角峰，也未改变 `.42` 世界生成。
后续必须接通共同山体的冰量历史、岩壁后退、碎屑位置与重求解反馈；不能以本切片替代角峰目标。

2026-11-05 `.42` S2 性能修复：[生成性能修复与回执](PLAYTEST-42-2026-11-05.md)。
`.41` 的 47 区块 fresh 批次为 46,266 ms；有界紧凑落石/流水缓存修正后的 `.42`
为 2,000 ms，同存档独立重开为 353 ms，世界任务 `BUILD SUCCESSFUL`。两阶段目标
区块语义摘要与 `.41` 相同，47 区块均为 FULL，但详细方块/高度/光照核对仅覆盖
目标区块，不能扩写为全部 47 区块逐方块等价。公式、历史与 v8 模型身份未改。
以隔离 `.41` JAR 为参考的 53 项缓存等价专项和 `testClasses` 已通过，但未运行整仓
完整测试套件。`.42` 已安装到原固定实例，唯一活动 GeoLab 哈希回读一致，另外三个
活动模组不变；仍未完成 GUI、长飞、FPS/内存、冷并发或淘汰测量。该工程性能修复
与完整 S2 科学验收分开记录。

2026-11-05 雪源追踪续推：[搬运积雪来源历史](S2-TRANSPORTED-SNOW-LAYER-HISTORY-2026-11-05.md)。
雪在格点间搬运、融化或流出分析域后，仍能追溯最初来源，并核对每份来源的水量。
采用显式的均匀混合记账约定，不模拟真实雪层顺序、粒雪或成冰；消融季末计数不是雪龄。
定向纯模型专项通过 **71 项检查**，证据为 `work/s2-model/run-r0rpxpis/results.json`。
检查发现并修正边界点与 `(0,0)` 格点混淆及 Java 同名方法调用错误。
未运行整套 Gradle、Minecraft 或部署；尚未改变游戏地形，不构成冰川或谷地来源证明。

2026-11-03 冰量输运续推：[S2 短直谷段冰量交换](S2-ICE-REACH-TRANSPORT-2026-11-03.md)。在明确两端封闭、恒床横断面的实验链上，按冰面高差求冰流并共享界面通量更新库存与冰面；267 项专项通过。不是自然弯谷/支谷汇合或长期稳定性证明，未改变默认地形或产生新试玩包。

2026-11-03 谷段几何续推：[S2 谷段冰量与横断面几何](S2-ICE-SECTION-STORAGE-2026-11-03.md)。在明确的短谷段棱柱近似下，按实际折线床形积分容积并由库存求横向冰面；拒绝超容量、分离冰体及未覆盖谷轴的结果。101 项专项通过，未取得自然山地成功闭合、沿谷输运或游戏内地形改变的证据。

2026-11-03 空间源汇续推：[S2 冰量历史的空间支持](S2-SPATIAL-ICE-HISTORY-2026-11-03.md)。显式冷暖历史对应同一种子山体的互不重叠格网，保留逐格冰/水收支与逐期汇总；预算不改变完成结果。该步骤不改变游戏地形，不能以表面库存代替冰面几何、沿谷输运或古冰侵蚀；专项结果见链接文档。

2026-11-03 表面源汇续推：[S2 显式表面冰量历史](S2-SURFACE-ICE-HISTORY-2026-11-03.md)。新增逐时段降雪、降雨、有限融化及冰/水当量收支，153 项专项通过。它提供冰量历史的显式源汇，不推断冰川存在，不改变默认地形；空间支持、沿谷输运及游戏内验证仍待接入。

2026-11-03 最新：[S2 有限干态岩石释放 v6](S2-FINITE-DRY-RELEASE-V6-2026-11-03.md)。本轮只补上有限来源崩落及真实源疤/堆积账，保留 v5 历史和旧模型身份。新增专项与本机源码编译通过；自然种子正事件、原生运行及角峰仍未验收。未提交或推送。

2026-11-02最新编程推进：[已有地形的连续物源观察站](OBSERVABLE-DEBRIS-CORRIDOR-2026-11-02.md)。
纯模型逐源示踪、时序搬运链和两个实际命令入口已接线，十四组回归通过；不改变
G1或存档身份，不以云端MC环境为前提。历史各轮结果及其边界保留如下。

最新三项连续推进见 [v36 扩域排水、规范配方与双模式入口](V36-THREE-TASK-COMPLETION-2026-11-01.md)：
297,919项扩域检查、13项精确干态检查及十二组实际模型回归通过，原生专用探针
和回执门禁已接线但未运行。源码交付分支`codex/v5-plan-progress-20261101`包含
本页历次续推；正式游戏构建、安装和完整验收仍缺。

最新场景续推见 [v35 来源层与背风雪接线](V35-SCENE-INTEGRATION-2026-11-01.md)：
规范模型、真实归档重建、finite/playable预设及客户端/专服创建门禁已接线；专项
71,071项和十组实际模型回归通过，原生7列fresh/save/reopen任务已准备但未执行。
没有新试玩安装或完整验收；下述各轮记录保留原验证边界。

最新地形续推见 [v34 岩性分区来源层](HETEROGENEOUS-FAILURE-LAYER-2026-11-01.md)：
已有真实四阶段、逐源账和一米映射证据，九组纯模型回归通过；它是独立未校准
实验，不改变本文各历史轮次的结果，不代表原生/客户端通过或新的试玩交付。

日期：2026-11-01（Asia/Shanghai）。基线为远端
`codex/v5-generation-chain-20261027` 的
`582893cffb4e4db5ecf6ab02c80cdf8b0b896daa`。本地最初的 `8cf4765` 是旧快照，
已核对远端并在独立工作分支 `codex/v5-plan-progress-20261101` 续推。
执行依据为[最新交接](HANDOFF-2026-11-01.md)和
[06 开发与验收](06-DELIVERY-AND-ACCEPTANCE.md)。不恢复 V4 因果迁移为主线。

## 已完成的源码工作

1. **生成器准备状态一次发布。**
   [V5S1ChunkGenerator](../../src/main/java/com/geolab/worldgen/v5/V5S1ChunkGenerator.java)
   原来先写 `scene`、后绑定 `water`；后者失败或取消时，生成器已显示 prepared，
   后续 `prepare()` 会跳过失败步骤。现在用不可变 `BoundState(scene, water)`，
   绑定成功并经过末尾取消检查后才作一次 volatile 发布。
   direct prepare、fresh commit 和 saved restore 共用这一规则；同身份重复 restore
   保留原完整 owner。消费者读取完整状态。
2. **水与静态雪的冲突先拒绝。**
   [V5S1NativeChunk](../../src/main/java/com/geolab/worldgen/v5/V5S1NativeChunk.java)
   原先先返回雪，导致同一 Y 的水/雪重叠漏检。现在先检查水与岩石、沉积或雪的
   重叠，并在第一次原生 section 写入前检查所有已取得柱的水区间。
3. **有限水源不覆盖可玩延拓地形。**
   水源只在其实际 plan 的半开 XZ 支持域内覆盖 solid 查询；域外继续使用生成器
   已取得的实际列。此前非空有限水源会令域外 `expectedState` 返回空气，或让
   `getBaseHeight` 取得错误高度，与实际 fill 不一致。当前 `.40` 冷事件无现代水，
   这不是其用户崩溃原因的证据，也没有开放新的正水场景。

[身份 QA](../../src/materialsQa/java/com/geolab/qa/materials/V5S1IdentityProbe.java)
新增真实绑定路径内的取消、未准备状态、元数据未盖章、干净重试、原生查询一致性
及重复 restore 保留控制；
[原生 QA](../../src/materialsQa/java/com/geolab/qa/materials/V5S1NativeProbe.java)
新增水/岩、沉积、雪冲突及半开水区间正反例。
这些新 Minecraft QA 控制尚未在正式 bootstrap 中执行。

上述修改没有改变科学模型公式、既有模型/归档/生成身份、默认配方或版本号。
它们是源码修正，未构建 `.41`，未部署、提交或推送；当前交付仍是交接记录中的 `.40`。

## 计划文档与崩溃取证

[已实现内容证据映射](IMPLEMENTED-CONTENT-EVIDENCE-2026-11-01.md)落实 S3/G05
已实现切片的形成条件、现代判据、观察点、C1/G2/C2 和历史同包保存重开证据，
分别列出 v33 背风雪、v26 有限来源、v24 填积、v23 悬谷及主支谷前置。
没有把历史结果当成本轮新测试，也没有将未实现 ID 删除或升档。

新增[本地取证工具](../../tools/collect_v5_runtime_evidence.py)，只读取明确实例中的
GeoLab 命名 JAR、`logs/latest.log` 和最新 crash report，记录哈希、模组元数据、
时间与有界文本摘录。报告标明缺失、多包、旧日志和读取期间变化；不推断已载入包、
崩溃根因或修复状态。不会访问玩家存档、启动游戏、安装或发送报告。

在实际失败实例运行，输出使用实例外的一个新文件：

```text
python tools/collect_v5_runtime_evidence.py --instance "<实例目录>" --output "<实例外报告路径>.json"
```

需要 Python 3.11+。它按文件名发现 GeoLab，不能识别任意改名 JAR；有限摘录可能
不含完整异常上下文。报告中的时间先后只比较观察到的文件时间，不证明同一次启动。
当前云环境没有实际失败日志或玩家实例，因而尚未取得新的崩溃证据。

## 首轮验证

- 新取证工具的 8 项 Python 测试通过：缺失、多包、哈希/元数据、最新崩溃选择、
  有界摘录、常见凭据参数脱敏、坏包、元数据大小限制及替换竞态均有控制。
- 修改的 4 个 Java 文件通过 Java compiler API 的语法解析。
  这是语法检查，不解析 Minecraft 类型，也不证明 Mixin 或运行行为。
- 从空 class 输出目录明确编译未修改的模型源码子集后，原有
  `SparseLandscapeEvolutionTest` 的 531 项检查及临时合成背风雪样例的 36 项检查通过。
  后者覆盖平面/山脊解析遮蔽、反向风、有限库存、融雪、边界、预算和取消；无 stub。
  两者只验证模型内核，不执行实际 v33 场景或本次修改的 Minecraft 适配器。
- 独立静态复核覆盖状态发布、取消/重试、重复 restore、子类列查询、序列化 getter、
  水/雪冲突及原生写入前检查；`git diff --check` 通过。
- 内容映射的 56 个本地链接存在，所列四个历史产品 SHA 与各自交付记录一致。

正式 Java25/NeoForge 类型编译、上述新 QA 执行、同包 fresh/save/reopen 与客户端
检查仍待运行。本环境只有 Java21，未带正式依赖缓存；原始 V5 场景编译因缺少
Minecraft/Mojang 类型失败。Gradle wrapper 的初次下载也未成功，不能把任何局部
内核运行记为正式产品构建通过。历史 `.40` 回执不为本次修改背书。

## 继续推进：实际模型回归与创建元数据提交

在用户要求继续后，选择先验证当前模型及修正已确认的创建流程缺口，未增加未验收
的地貌或新试玩包。

**岩性与原生映射分离。** `V5S1Lithology` 保留原有枚举、物性参数、带场与选择公式；
仅将 `nativeState()` 的 Minecraft 注册表访问移入现有 `V5S1NativeChunk.rockState()`。
GRANITE/SANDSTONE 对应保持一致，全部 7 个生产/QA 调用点已更新。这样实际 V5
场景、雪和归档检查可独立编译，不必给模型提供 Minecraft stub。

新增[模型验证入口](../../tools/verify_v5_model.py)：

```text
python tools/verify_v5_model.py
```

需要带 compiler module 的 Java21 或更新版本，可用 `--java` 指定可执行文件、
`--work-dir` 指定证据目录、`--timeout-seconds` 设置每条命令的上限。每次新建空 class
输出目录，记录源码哈希、完整命令和各项退出码；编译失败则不运行测试。

最终命令明确编译 52 份真实源码、使用空 classpath 和 `-implicit:none`，六组实际测试
编译和运行均退出 0，运行期间所列源码哈希无变化：

| 实际测试 | 结果 |
| --- | --- |
| `V5S1FiniteBedrockLayerTest` | 556 项检查通过，包含 v18 终态水文/完整 footprint 编译 |
| `V5S1FiniteSourceFillTest` | 735 项检查通过 |
| `V5S1PlayableContinuationTest` | 622779 项检查通过 |
| `V5S1SnowSnapshotTest` | 65601 项检查通过 |
| `V5S1ShelteredSnowTest` | 背风雪数值与实际历史控制通过；该测试不输出总数 |
| `V5S1ShelteredSnowSceneTest` | 实际 v33/v26、C1/C2、归档重建及错误 forcing 拒绝通过 |

实际 v33 场景指纹仍为
`a7ef52032aae4ee8eac9f08c663e79d8706f2cca571a45c3289aae950879815e`，雪指纹仍为
`9a1ee8986066629d85e23ab42c54d8aa2f302ed7b4e1288ec2b05a889663db39`，
与历史 `.40` 记录一致。上述数值检查不是实际 Minecraft 世界运行。

证据在 `work/next-v5-verification/durable-run/run-o2kapyhd/results.json`，
`passed=true`。初次六组运行的 F07 因遗漏运行时 class 失败，以及隐式生成 class 的
广域编译失败均保留；最终只显式补入三份原始运行时源码即通过，没有删除断言或
使用失败编译残留 class。缺失 Java 的拒绝控制也通过。

**创建元数据提交修正。** 发现 `PrimaryLevelData.createTag(null)` 已发生但尚未 parse
的 fresh 数据仍能通过旧 lifecycle 预检，随后先发布 generator、盖 tall 身份，才在
V5 attach 时因 `saveStarted` 拒绝，形成不能重试的部分状态。现在：

1. 生成器先在本地完成完整 scene/water 绑定。
2. `V5S1WorldAccess.geolab$commitFreshV5World` 在首个字段写入前检查 fresh/unsaved、
   C1、模型与生成身份、能力准入和取消，并构造 tall 元数据。
3. 元数据尾段只写 tall、scene、generation 三个字段；成功返回后才发布已完成的
   generator `BoundState`，其间没有求解或取消回调。

同时，独立的 tall identify 入口也拒绝首次保存之后盖章。该提交序列遵循现有
ServerLevel 创建前、单一创建线程的调用约束，不是通用跨线程事务。
新身份 QA 覆盖已序列化 fresh 数据拒绝、所有身份与 generator 保持未提交、同一个
Prepared 对真正 fresh 数据重试，以及真实元数据校验路径内取消。

这部分与 Mixin、新接口及原生方块映射的正式类型编译/执行仍未验证。独立静态复核
未发现阻塞问题；11 个修改 Java 文件语法解析及 `git diff --check` 通过。
`V5S1SceneTest` 本身包含真实 native 水源绑定控制，未列入上述独立模型套件，仍需
正式门禁执行；没有为了取得纯模型通过而删除这些控制。

正式构建的 NeoForge Maven 域返回当前网络策略的 HTTP 403，依赖缓存与 Java25
也未齐备；没有绕过该限制。新创建/原生探针及实际 fresh/save/reopen、客户端、
当前用户崩溃和科学校准继续未验收。版本号、默认配方、模型/存档身份与安装包未改。

## 高价值续推：保存配方与缓存驻留

[保存配方复用与列缓存所有权](SAVE-AND-CACHE-2026-11-01.md)记录本批源码：冻结场景
在创建/重开时准备小型配方，保存时防御复制；列缓存改用弱场景引用。三份旧格式
golden 相同，七组实际模型回归通过，新 prepared archive 专项 29 项通过。
局部 189 字节配方的重复验证/编码成本可避免，尚无完整保存延迟或 OOM 修复证据；
新的 NBT/列缓存 QA 待正式执行。前述六组回归为上一批记录，本批已扩至七组。

## 继续推进：恢复输入前置拒绝

[存档恢复预检](ARCHIVE-PREFLIGHT-2026-11-01.md)修正了损坏指纹、外层模式/模型
错配及已知不兼容元数据先重建后拒绝的问题。新专项208项、八组实际模型回归通过，
旧格式golden不变；合法格式指纹仍完整重建并核对。Minecraft/NBT新tripwire待正式
执行，legacy边界、科学C1与UNKNOWN未放宽。本批未生成或部署新包。

## 仍需推进

### S2：接入高寒谷段的气候源汇（2026-11-03）

新增一阶耦合算子 `S2IceReachClimateStep`：对调用者声明的平面降水支持面积，
先从库存和横断面求期初冰面，再计算冷段积雪、暖段降雨与库存受限融化，最后
把期末库存送入封闭短直谷段输冰。期长从年严格换算为秒；逐段冰量、雨雪和
密度换算均需闭合，任何气候/几何/输运失败都原子拒绝。

本步验证为人工两段高寒裸岩 V 谷的 98 项纯模型检查，未运行 Minecraft，也不
认证支持面积来源的现实真实性。先气候后输冰的顺序误差、固定支持面积、即时
雪转冰、无径流/再冻结，以及恒床谷段限制均已记录在
[S2-ICE-REACH-CLIMATE-STEP-2026-11-03.md](S2-ICE-REACH-CLIMATE-STEP-2026-11-03.md)。

### S2：沿程变化横断面的输冰前置

新增独立 `S2VariableIceReachTransport`，各谷段保留自己的横断面、床底、中心坐标和
断面指纹。界面坡度从实际中心距计算，而不是用库存控制长度代替；共享通量仍只算
一次。先用手工下倾 V 谷验证。它为真实继承轴接入补齐接口，但本步还没有把真实
D8 轴或种子剖面送进输冰，也没有处理支流汇合、降雪面积分配或地形侵蚀写回。

科学限制与定向结果见
[S2-VARIABLE-SECTION-ICE-TRANSPORT-2026-11-03.md](S2-VARIABLE-SECTION-ICE-TRANSPORT-2026-11-03.md)。

### S2：季节积雪与已有冰分开记账

新增 `S2SeasonalSnowIceHistory`：雪按水当量单独保留，消融先融雪、雪耗尽后才融
已有冰，区间末雪量跨季保存但不自动变为粒雪或冰。使用调用方明确声明的固定平面
支持和未校准气候情景，不用排水汇水面积冒充降雪面积。定向测试通过 238 项检查；
记录、来源及限制见
[S2-SEASONAL-SNOW-ICE-HISTORY-2026-11-05.md](S2-SEASONAL-SNOW-ICE-HISTORY-2026-11-05.md)。

新增 `S2SpatialSeasonalSnowIceHistory`，将调用方显式选择的不重叠格网单元绑定到
种子继承地形中点，并逐格保存季节雪水当量与冰量账本、核对共享季节顺序与全局水量。
定向专项通过 465 项检查，含 seed 73 的 64 格高低点人工气候对照；范围及限制见
[S2-SPATIAL-SEASONAL-SNOW-ICE-HISTORY-2026-11-05.md](S2-SPATIAL-SEASONAL-SNOW-ICE-HISTORY-2026-11-05.md)。

新增独立 `S2SnowLayerHistory`，在不改旧气候账本的前提下把每期降雪记作一层，按
新雪先融、再融旧雪记录分层融化，并为仍存留的雪层计数明确标记的消融季末。
初始雪保持来源/年龄未知；不将留雪转换为粒雪或冰。它尚未接入种子格网和输冰，
也不改变地形。定向纯模型专项通过 143 项检查；未运行 Gradle、Minecraft 或世界生成。
范围与科学边界见
[S2-SNOW-LAYER-HISTORY-2026-11-05.md](S2-SNOW-LAYER-HISTORY-2026-11-05.md)。

新增 `S2SpatialSnowLayerHistory`，把已完成的逐格季节账本与雪层来源、分层融化和
明确消融季末计数相连，保留种子床面、坐标、面积与原有全局水量汇总。各格共用一个
雪层操作上限，任一格失败时不返回半套历史。定向纯模型专项通过 161 项检查；未运行
Gradle、Minecraft 或世界生成。不推断积雪/冰川范围、不将留雪变成冰，也不写回地形。
实现及边界见
[S2-SPATIAL-SNOW-LAYER-HISTORY-2026-11-05.md](S2-SPATIAL-SNOW-LAYER-HISTORY-2026-11-05.md)。

新增 `S2SpatialSnowSourceHistory`：复用 seed-bound 季节结果中的气候强迫，
从原始初始雪/冰重算；每期按整期降雪、调用方有序搬运、先雪后冰融化顺序记账。
显式风搬雪、雪崩搬雪与边界输入/输出分别留回执，并核对逐格/全域水当量；
超支、坏输入、预算或取消均不交付半结果。首次定向命令在沙箱内创建
`work/s2-model/run-2jbe_4so/classes` 时遇到 `PermissionError: [WinError 5]`，尚未编译；
经批准在沙箱外重试一次后，`python tools/verify_s2_model.py --only
S2SpatialSnowSourceHistoryTest` 通过 **256 项检查**，记录位于
`work/s2-model/run-_ocu97xy/results.json`。
未运行 Gradle、Minecraft 或世界生成。未选真实地区，雪量、风和雪崩均未校准；
不证明裸岩山地有冰川、不生成古冰谷、不自动推断谷地来源，也不改游戏地形。
范围见 [S2-SPATIAL-SNOW-SOURCE-HISTORY-2026-11-05.md](S2-SPATIAL-SNOW-SOURCE-HISTORY-2026-11-05.md)。

真实气候场、留雪范围与冰川存在判定仍未接入；本步没有地形
侵蚀写回或游戏内生成证据。

2026-11-05 继续推进：将坡面重力搬雪与搬运积雪来源历史接通。公开生产评估器先
按 seed 73 的继承基岩完成完整 3x3 格网搬运，再用生成事件独立重放均匀混合来源，
要求两份源账完全相同后才发布组合指纹。真实种子专项通过 **216 项检查**，实际观察到
内部重力搬运、分析域边界流出、多跳来源保留、雪/冰收支闭合、输入顺序不影响结果、
预算与取消的原子失败。极小容量情景曾因相减后的浮点余量被拒绝；当前容量检查改为
带容差的上限约束，但这不证明原有等式就是失败根因。通过的专项使用较大的显式人工
容量；极小容量下的数值可靠性仍未解决，这些参数也不是自然参数校准。
这仍是水当量来源记账，不是物理雪层、雪龄、雪崩、冰川或谷地成因；还没有把结果写入
Minecraft 方块，也没有新的可玩包或进游戏画面证据。重力仍采样继承基岩，不应把它解释
为可见 v7 碎石/流水表面已经发生了同一搬运。见
[S2-GRAVITATIONAL-SNOW-PROVENANCE-2026-11-05.md](S2-GRAVITATIONAL-SNOW-PROVENANCE-2026-11-05.md)。

2026-11-05 新增当前 v7 连续地表接线：`S2RunoffGravitationalSnowRedistribution`
使用与游戏生成器相同的种子继承地形、落石、流水链，以基岩高度加覆盖厚度计算坡面，
不使用取整后的方块顶面。分析域与外邻点必须能精确采样，拒绝半格坐标和越界坐标。
新专项通过 **26 项**，受影响的原搬雪专项复用编译结果通过 **211 项**；新专项报告
`work/s2-model/run-jhw4hmmz/results.json` 已回读为通过。沙箱内创建/读取输出受限，
经批准在沙箱外执行成功。气候源账中的继承床面仍与搬雪的 v7 坡面分开标记；
没有重算气候、改变旧世界身份、生成雪方块、构建可玩包或运行 Minecraft。
下一步优先设计可写入世界的积雪结果，明确气候输入与跨区块一致性后接入新区块，
而不是把本步的搬雪自动解释成冰川或冰蚀谷。细节与限制见上述来源集成文档。

2026-11-05 可见季节积雪增量：新增独立 v8 身份，在 v7 连续地面上计算两轮
冷暖季降雪、坡面搬运与融雪。采用固定步数、同步搬运及完整邻域，避免生成顺序
改变区块接缝；旧 v1-v7 身份保留。原生接线投影整块雪与薄雪层，模型专项通过
325 项，报告 `work/s2-model/run-47nb7qrx/results.json` 已回读 `passed: true`。
旧流水回归复用类文件通过 4711 项；原生编译和隔离 FML 探针通过：seed73 的
(25,25) 区块共 232 列薄雪、24 列裸地，98304 个方块位置、基础列、两种高度图
与独立计算结果一致，破坏对照被拒绝，旧身份往返通过。该处没有整块雪见证。
`.41` 同哈希产品随后通过真实 S2 预设新建、保存及独立进程重开；直接回读磁盘
区块、持久化种子及 v8 生成身份，98304 方块/1024 高度/256 光照读数逐阶段通过。
试验 `s2-snow-world-20261105-b` 的薄雪见证为 (400,118,400)，两阶段区块语义摘要
一致。已部署原固定测试实例，`.40` 备份且其他模组保持原哈希，见
[.41 试玩交付](PLAYTEST-41-2026-11-05.md)。气候、持雪容量与显示密度是显式
未校准参数，不能宣称已经形成冰川、角峰或完成历史地形。见
[可见积雪说明](S2-VISIBLE-SEASONAL-SNOW-2026-11-05.md)。

已准备 `S2SpatialGravitationalSnowRedistribution` 静态增量：要求调用方显式给出
坡度触发与持雪容量曲线参数，在至少 3x3 的完整规则格网上采样同 seed 基岩中心
及真实 8 邻域；按高程顺序把超容量雪以坡降权重搬向低邻点，对分析域外承接点
显式记录 `BOUNDARY_OUTPUT`，洼地和平地不造出口。内部事件使用
`GRAVITATIONAL_RELOCATION`，不冒称雪崩。域外输出只是所选分析域边界账，不是
谷口或真实路径。逐期独立递推后，把全部有序
事件交 `S2SpatialSnowSourceHistory` 重算并核对雪/冰收支。test-only U/V 谷与闭合
洼地高度场专项通过 **203 项纯模型检查**；账本扩展回归通过 **268 项**。检查从真实
S2 纯 Java 源码编译运行，不是 Gradle、Minecraft 或世界生成验证。参数、地形和
气候未校准；没有雪层稳定性、雪崩动力或真实路径计算，本步不是雪崩预警，
API 不检验海拔、裸岩覆盖或气候是否属于高寒区，不能认证输入区为真实高寒裸岩；
降雪和消融也是调用方给定的显式情景，不是能量平衡预测。
不推断真实冰川/谷地、不改 Minecraft terrain，也不处理压实、雪密度演化、风搬雪、
夹带或层年龄。边界见
[S2-SPATIAL-GRAVITATIONAL-SNOW-REDISTRIBUTION-2026-11-05.md](S2-SPATIAL-GRAVITATIONAL-SNOW-REDISTRIBUTION-2026-11-05.md)。

先取得真实失败启动日志/崩溃报告和包身份，再决定相应崩溃修正与下一份可玩增量。
正式环境应重跑受影响的 identity/native 探针，以及当前 v33、旧模型身份、创建、
保存和独立 JVM 重开控制；仍不能开放已拒收的山脊、谷肩或湿耦合候选。

可在具备 Java25 与正式依赖的隔离环境执行下列受影响门禁；这些命令不是本轮通过记录，
运行世界测试须使用新的 run ID：

```text
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon compileJava compileTestJava materialsQaClasses verifyV5S1Scene verifyV5S1Snow verifyV5S1ShelteredSnow verifyV5S1ShelteredSnowScene verifyV5S1ProductionAdmission
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon --no-configuration-cache verifyV5S1NativeStorage
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon --no-configuration-cache verifyV5S1WorldStorage -Pv5WorldRun=<new-id> -Pv5WorldPlayable=true -Pv5WorldShelteredSnow=true
```

S1 的科学校准、客户端画面、完整路线和长飞/FPS/OOM；S2 的真实共享边界；
S3 的其余内容及全部正反见证仍未完成。第一部分完整验收保持 **0/79、0/6**。
本轮静态修正不构成用户当前崩溃已修复、完整 V5 已完成或性能目标已达到的结论。
