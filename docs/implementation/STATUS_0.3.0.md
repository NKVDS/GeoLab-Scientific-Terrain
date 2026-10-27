# 阶段总账（含历史记录）

## 2026-10-23 V5 重写决定与文档基线

新生成开发转向[V5 系列](../v5/README.md)，以[统一架构](../v5/02-UNIFIED-ARCHITECTURE.md)、[V5 生成法](../v5/03-GENERATION-METHOD.md)及[开发验收](../v5/06-DELIVERY-AND-ACCEPTANCE.md)为设计依据。本轮只写文档，V5 尚未实现；旧“继续修好 V4 自然生成”、渐进迁移及强制保留旧执行器的实施路线不再适用。

既有七层空间职责、内容需求及有效证据保留。旧代码和模组编写方法须参照实际 MC `26.2` / NeoForge `26.2.0.76` 复核后再用。本总账下方所有分支、完成项、性能数字和“当前/下一步”均按记录日期理解；“唯一持续维护总账”等旧表述不覆盖新的 V5 设计决定。

## 2026-10-06 区域水路与组合检查器源码批（历史）

- 当前工作分支为 `codex/79-groups-first-batch-20261005`，本批真实父提交77a6215。新增区域V2身份、冻结父水源/接收节点、无湖河流、浅水原版LEVEL写入、实际湖坝物源/渗透性及按主题/特征组合检查。旧模型身份不迁移。
- 239输入临时Java17兼容编译、21091水合同检查、16组既有回归、6项工厂路由通过；固定种子十计划批准读取共16319湿列。实际生产湖未批准，罕见性10个未知，79组仍0/79。
- 代码提交62f7de9的[Java25/NeoForge CI](https://github.com/NKVDS/GeoLab-Scientific-Terrain/actions/runs/37403819772)全源/测试编译、定向回归、三种入口和JAR打包已通过；文档补记不改源码。全量check、实际游戏和长期流体未验收。用户豁免/弹窗、全面原版材质、三级主配置及固体跨窗口物量交接未完成。
- 接续以[本批交接](../handoff/HANDOFF_REGIONAL_ALPINE_WATER_2026-10-06.md)和[详细实现/证据](REGIONAL_ALPINE_WATER_2026-10-06.md)为准。下方各日期的旧身份、分支、通过和待办保留为历史。

## 2026-10-05 自然米制重建源码快照

- 当前自然模型分支为 `codex/v4-natural-rebuild-20261005`，以实际 0.3.8 工作树和 `fcd6d82` 为基线，包含主要源码、资源、构建工具、测试及必要文档。
- 新世界身份为 `v4-natural-1m-v1`；XYZ 维持 1 格＝1 米，世界承载 `Y=-2048..6143`、海平面 `-1024`、自然包络 `-1500..4000`。
- 快速查看[已做到和待做到的效果](CURRENT_STATUS_2026-10-05_ZH.md)，接续开发看[分支清单](V4_NATURAL_BRANCH_MANIFEST_2026-10-05.md)、[未完成项](OPEN_GATES_2026-10-05.md)和[实际验证记录](NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md)。
- 完整生产历史、共同原生输出、全部地貌见证、独立科学校准和同包游戏性能仍未验收；此次推送不是自然模型最终发布。
- 下方旧 V4、旧 JAR、旧工作区和较早暂停决定按日期保留，不能作为本自然模型的当前实现或验收状态。

## 2026-10-03 配置后登录断开修复（已验证并部署）

- 用户实例的原始日志确认：`0.3.7-playtest.1` 在种子 `-7503193115910953007` 下完成区域生成后，由配置监听器主动断开，原因与截图一致：`Scientific world identity does not match effective dimensions`。原始日志副本在 `build/v4-fixes/build/login-disconnect-evidence-20261003/`，未改动用户存档。
- 根因一：配置页产生合法的 direct noise settings holder，启动门已允许，但登录门仅允许固定注册键。登录门现复用启动门的配置准入，仍验证维度键、高度、逻辑高度、额外高维度和原版 aquifer 禁用条件。
- 根因二：首次创建的集成服世界身份已由新建流程生成，却尚未从磁盘重读；客户端误要求 `readFromSave=true`。现接受当前本地服务器持有的 canonical fresh/loaded 身份，继续验证连接配对、身份存在和精确配方匹配，不给旧普通存档补身份。
- 修复版升为 `0.3.8-playtest.1`。编译、打包和四组定向回归通过：本地 claim 33、保存连接合同 11、普通世界隔离 42、高世界准入 40 项断言。Luna 独立只读审核无明确回归发现。本批未重跑此前44分钟的全量 check/build。
- 同一种子 `-7503193115910953007` 的普通产品 JAR 已完成 inline 配置新建、实际区块/湖水/沉积抽样与保存重开；fresh/reopen 均正常退出，登录探针分别通过 22 项断言（fresh `identity_loaded=false`、reopen `identity_loaded=true`）。验证日志在 `build/seeded-v4-runtime/seeded-v4-20261003-login-f/verified-fresh.log` 和 `verified-reopen.log`。
- 已部署到 `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/geolab-0.3.8-playtest.1.jar`。安装后 SHA-256 为 `c13fee309a0d087a08913e268a5a387ee2122422ed13d843b1fd9918b0a961ec`，目标仅有一个可加载 GeoLab；Sodium/Iris 哈希保持不变。旧 `geolab-0.3.7-playtest.1.jar` 已备份至 `playtest-backups/deploy-20261003-181705/original-geolab-jars/`。图形客户端实际玩家登录仍未由本轮自动化取证，需用户完全重启游戏后现场确认。

## 2026-10-03 V4包升版与实例部署（0.3.7历史记录）

- 用户要求：若尚未放入游戏实例，将版本加0.0.1后部署。只读核查实例仍加载9月30日的旧 `geolab-0.3.6-playtest.1.jar`，本次种子生成包尚未部署。
- 版本升为 `0.3.7-playtest.1`，保留测试后缀；生成算法和世界配方不变。新包构建与元数据核对、新建/保存/重开均通过；JAR SHA-256为 `5e839cea00f5f015bfb1e8c1199d12275924ef47bb73a524cdd1906c935cd749`，ZIP为 `build/playable/GeoLab-V4-Seeded-0.3.7-playtest.1.zip`。运行证据在 `build/seeded-v4-runtime/seeded-v4-20261003-install-b/verified-fresh.log` 及 `verified-reopen.log`。
- 实例部署与独立回读已通过；目标为 `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/geolab-0.3.7-playtest.1.jar`，安装后SHA-256与上述产品JAR一致，仅一个可加载GeoLab。旧包已备份至实例下 `playtest-backups/deploy-20261003-162558/original-geolab-jars/geolab-0.3.6-playtest.1.jar`，独立回读SHA-256为 `e06c2889e41ebe82080f2c6e1e5fd7a1bf2e0d76d9473b3f5146ce9c08868d3a`。部署脚本核对Sodium、Iris哈希未变，未触碰用户存档；尚未启动客户端验证。
- 下方0.3.6的构建/运行哈希属于前一验证包，保留为历史证据，不作为0.3.7最终JAR的哈希证明。

## 2026-10-03 V4种子生成接入与本地包验证

- 本地独立工作区 `build/v4-fixes`、分支 `codex/fix-v4-hydraulics`，基线 `fcd6d82`；未提交、推送或合并。修复湿断面分段求根和共同环境共享边界比较两项实际缺陷。
- 安装 `SeededV4PlanSource`，默认 V4、八个现有模块全选，游戏内原配置入口允许切换 V3。按实际世界种子和全局坐标现场准备区域，候选经现有几何、材料、水量及审批约束后进入原生方块生成；没有固定预览地图或预生成存档要求。
- 已测种子场获得山地、峰脊、碎屑、古冰沉积及量化湖水成功候选；实际运行种子2609258192的区域(1,0)另获得遗迹舌体最终候选，但未专门抽样其方块。河流当前依赖合格湖泊溢流，关闭湖泊后没有独立入流来源，仍无已验证的生产种子场成功产物。编译器接线不代表全部变体或79组游戏验收完成。
- 完整 `check/build`（116任务）已通过；最后列读取修订另经14组定向回归和重编。最终普通JAR的新建、保存、重开已通过，实际三个区域、两列湖水及一列沉积抽样一致，存档配方/审批和JAR哈希保持。环境固定为 MC26.2 / NeoForge26.2.0.76 / Java25 / 6GB堆内存，版本 `0.3.6-playtest.1`。客户端界面、玩家连接及长期流体状态未验收。
- 本地包：`build/playable/GeoLab-V4-Seeded-0.3.6-playtest.1.zip`；产品JAR SHA-256：`994ed0da90f5deb4c7009722f726e5f2af702a90f0761dbeb704a8b66c96c524`。真实运行记录、抽样范围与日志入口见下方修复记录。
- 新增V4编译器须与种子提案、配置开关、最终几何/材料/水/事件及实际候选验证一起交付；未完成79组不是交付现有部分内容的前置条件。说明见 [V4种子生成包](V4_PLAYABLE_README.md) 和 [修复与接入记录](V4_BUG_FIXES_AND_PARTIAL_PLAYTEST_2026-10-03.md)。下方状态为历史记录。

## 2026-10-02 阶段暂停与本地大量测试交接

- 用户批准推送古冰沉积与残舌后暂停新增开发。六项代码已推送 `151f7e348c26592c4ef655cb375ff7d0e7821521`，父提交 `aa803aa892a02109b07987f3a83afa8cab233b89`；11路径远端blob SHA核对一致，无强推、版本更新或新JAR。
- 当前交给用户本地测试：固定Java25 / MC26.2 / NeoForge26.2.0.76，先完整类型编译，再跑八批和十三组合同回归、完整check/build及实际包加载。
- 当前完整生产PlanSource仍未安装，revision4科学新世界门槛保持；45个必做地貌ID进入专门代码批次不等于游戏验收，79组双勾状态不变。
- 当前接续入口：[本地测试与暂停交接](../handoff/V4_LOCAL_TEST_HANDOFF_2026-10-02.md)，附[21组纯逻辑回归原始输出](../handoff/V4_PURE_REGRESSION_2026-10-02.txt)。下方保留各批次与旧证据，旧电脑路径和历史包哈希不代表当前源码。

## 2026-10-02 V4古冰沉积与残舌：代码完成并已推送

- 基于已推送流水批次aa803aa，推进S30–S32、F10、F11、F36六个必做ID；累计专门内容批次涉及45个必做ID，79组游戏验收勾选仍不变。本批已推送`151f7e348c26592c4ef655cb375ff7d0e7821521`。
- 实际新增古冰期及退缩范围、独立冰蚀源与冰内搬运；薄/片/厚覆盖和露底、侧/终/退缩/断续垄、保留来源的露出漂砾；冻土蠕动历史约束的残舌及实际脊槽/前缘、端部破碎、局部压实塌陷与溪沟再切。
- 压实保持固体借记、切走材料另有当今接收账。历史/路径/材料变化进入实际事件DAG，最终床重算水文，现有有限3:2批准和原生读取/撤销已核查。
- 84纯Java输入兼容编译，最终21组纯逻辑回归；新组6525断言。7原始Java语法解析，11路径精确基线补丁/字节核对。未做Java25/NeoForge完整构建或游戏，未出JAR，完整生产PlanSource仍待后续。
- 逐ID变体、逐文件改动、科学参考、简化程度及本地命令见 `NATIVE_METRE_ANCIENT_ICE_BATCH_2026-10-02.md`。没有追加中碛专门来源候选；下方记录为已推送批次及历史检查点。

## 2026-10-02 V4流水、出入口及F19：遗失批次重写并按授权推送

- 此前未推送的流水源码无法恢复，本批以远端湖盆c5e2a70重新编写，推进S18/F16–F18四个必做ID和候选F19；79组分母及游戏验收勾选不变。
- 实际增加给水守恒的D4短流路、测量湿断面、等高/近高出入口、岩槛下切与重算水位、供沙/覆盖约束磨蚀、轨迹与射流支撑的潭底切削、有源沉积和剩余携沙能力出口，并合并最终水体到原生批准读取。
- 78纯Java输入临时兼容编译，20组纯逻辑回归；新组5674断言，9原始Java源码语法解析。实际有限3:2批准/原生读取和撤销通过。未跑Java25/NeoForge构建或游戏，未出JAR；生产PlanSource仍待完成。
- 用户已授权重写后直接推送。13路径、科学参考、参数简化和本地验证入口见 `NATIVE_METRE_FLUVIAL_BATCH_2026-10-02.md`。此前流水未推送状态已由本批取代，下方为历史检查点。

## 2026-10-01 V4冰斗底面、湖盆与岸：本批完成后直接推送

- 基于已推送区域组织 `b784a4b`，推进S12、S19–S24、S26、F14、F15、F29这11个必做ID；按用户“所有候选项”要求同时纳入F13、S25、F27、F28以及S26相邻混合控水体候选。候选项不增加79组分母。
- 实际新增盆形切削、有源底面/岸料、独立通量的入湖扇、沉积后多盆水文、最终岸/床观测、真实退水历史及既有有限审批接入。同列沉积和水只接受在最终材料床面重算的水文；物量余量须有观测端口移交。
- 73个纯Java输入临时兼容编译、19组纯逻辑回归和13个原始Java语法解析通过；新组418断言、513×513米完整盆地、湿沉积原生列及旧湖历史已核查。未跑Java25/NeoForge或游戏；版本/JAR/部署不变、79组游戏勾选不变，完整生产PlanSource仍待完成。
- 用户已授权直接推送。逐文件行为、逐ID变体、数值证据与本地命令见 `NATIVE_METRE_LAKE_BASIN_BATCH_2026-10-01.md`。下方待推送措辞均为对应旧批次检查点。

## 2026-10-01 V4区域组织首批：按授权直接推送

- 前批共同环境与海平面决策已推送main：`e76a19bf6be156da18487c6a21ebf9a3b9e99df3`。本批落实海平面Y=-1024，保持8192格和1米/格；自然海拔-476..5024米。
- 实际新增连续控制场的宏观范围/工作窗口组织、海拔筛选与逐米调查、跨窗口D8区域入口、既有mask谷网接续，以及REGIONAL_ORGANISATION/REGIONAL_DRAINAGE执行依赖。窗口不是地貌配额或分水岭；外部halo与预算仍必须完整。
- 65纯Java输入临时兼容编译，16组回归通过；最终加强的区域用例另定向通过，实际1,006,009逐米样本→363,618平方米闭合合成子流域，超过旧局部上限。7个原始Java文件语法解析通过；未运行Java25/NeoForge、游戏、JAR或部署。
- 用户已授权本批完成后直接推送，无待许可步骤。完整生产PlanSource、多流域全域组织、79组整组与发布仍未完成，游戏勾选不变。逐文件行为和本地命令见 `NATIVE_METRE_REGIONAL_ORGANISATION_2026-10-01.md`。

## 2026-10-01 海平面决策与共同环境推送授权

- 用户已批准海平面世界Y=-1024，海拔0仍为海平面；世界8192格、1米/格和自然世界Y=-1500..4000不变，对应海拔-476..5024米。设计见 `V4_VERTICAL_DATUM_DECISION_2026-10-01.md`。本提交先记录，下一批区域组织落实共同基准。
- 此前共同环境与执行DAG改动已获推送授权，15组纯逻辑验证沿用前批证据。区域组织完成后也已获直接推送授权；下方待允许措辞是历史检查点。

## 2026-10-01 V4共同环境、高程基准与事件依赖：已改代码，待允许推送

- **基线**：上一批8组峰脊已推送至 `7d9708ea9a6bcc18d39a3bb0511304c03fdb707a`。本批建立共同区域控制场、海拔与搜索带、不可变宿主和执行DAG；当前改动尚未推送，版本/JAR/部署不变。下方旧批次待推送措辞是历史检查点。
- **高程**：8192承载、Y=0海拔、1米/格、自然包络-1500..4000；谷600..1500、脊1800..3000、焦点峰3000..3600仅作实际宿主筛选，不设硬最低平台。低地200米与高峰3200米共存合成验证通过。
- **接入**：矩形与真实mask谷网、山地/冰斗、冠部/残脊、独立新增脱落/实际输送/材料、水文、空间候选/实际选择/最终目录及Factory/Bootstrap/Bridge共享区域身份。未来干过程使用共同derive入口，拒绝替换宿主、加岩、混区与倒向依赖。世界绑定拒绝没有共同环境的几何。
- **验证**：63纯Java输入临时Java17兼容编译、15组回归；共同完整峰脊—碎屑—有限批准—目录用例31事件节点。原始修改源码另做语法与补丁字节检查。未跑Java25/NeoForge完整编译或游戏。
- **边界**：是共同基础接线，不把20组共同环境或79组标为全部完成。连续场是显式控制格点的简化代理；节理/导水/风雪详细响应、真实全域自动组织及生产PlanSource仍待后续。没有自动径流供给、固定地貌套餐或默认工厂安装。详见 `NATIVE_METRE_REGIONAL_ENVIRONMENT_2026-10-01.md`。

## 2026-10-01 79组优先：第三批8组峰与脊，基本变体代码已补齐，待允许推送

- **推送与基线**：按用户本轮授权，此前9组碎屑改动已推送并回读 `main`：`b2a7e4d1314ba467f00bcef2f33843965903c730`。以此为精确基线，本轮完成S01、S02、S04–S08、F06共8组的本期基本变体源码与合成测试；新改动尚未推送，版本、JAR与部署不变。
- **代码成果**：冻结宿主上的冠部差别切削、原生残脊高岩路径/可变左右横剖、共享节点多分支、实际宽窄鞍与不等间距低段、显式相向侵蚀/崩塌缺口、块化/钝化/残齿。切削只减原宿主并计一次移除；最终量化岩面重新寻路，仍有替代通路的浅缺口不会误标断脊。
- **实际接入**：上一批山地结果可继续编译峰脊候选；最终过程上下文可随真实选中的空间几何进入Factory/Bootstrap/Bridge和目录命令。材料覆盖后重读实际顶面，拒绝旧材料、未选中/重复上下文和撤销批准；专属标签只在对应已观测支持内搜索。
- **验证**：60个纯Java输入的Java17临时兼容编译，14组回归通过；峰脊74568断言，山地接续后2292断言。13个本批Java原始源码语法解析、17文件精确基线补丁反向/正向应用与字节核对通过。未跑Java25/NeoForge或游戏，具体本地命令和逐组变体见 `NATIVE_METRE_PEAK_RIDGE_BATCH_2026-10-01.md`。
- **剩余边界**：本期79组仍优先。8组本期基本变体的代码已覆盖，但上游真实生产来源/自然分布、参数标定与8192实体取证仍缺，不能增加游戏勾选。默认工厂未安装，科学新世界仍阻断。下方旧段“尚未推送/下一启动点”是相应历史检查点，以本节最新状态为准。

## 2026-10-01 79组优先：第二批9组碎屑接入，待允许推送

- **推送与基线**：按用户“推送，然后继续多做几个”的授权，上一批7组已推送并回读 `main` 提交 `d20c2eaeec3bc763bbdf6b80cb9252a0916641cb`。本批基于该提交继续推进S03、S17、S27–S29、F07–F09、F37，共9组接入增量，尚未推送。模组版本、JAR与部署不变。
- **代码成果**：新增独立源区脱落→新增侵蚀测量→逐格下坡路线→有源锥/并合裙/独立块体/受限长舌/谷底填积→typed material区间→既有空间候选与批准柱读取。只测量本次移除，不重贷记旧侵蚀；超库存、向上搬运、足迹重叠、假出口和旧水文拒绝。
- **出口与批准**：剩余库存由已观测外部端口移交；未安置库存不得批准孤立源疤。实际运输/端口证据进入材料批准指纹。路径预算截断为未知，重复构建和调换输入顺序保持一致。
- **验证**：55个纯Java输入的Java17临时兼容编译，13组回归通过；新碎屑测试5237断言。5个新增Java原始源码语法解析和精确基线补丁应用检查通过。未跑Java25/NeoForge或游戏，完整本地检查由用户接续。
- **仍缺与接续**：9组没有标为整组完成，79组游戏勾选保持原状。真实完整生产 `PlanSource`、动态搬运、沉积后再路由、水文耦合和内容全状态仍缺；默认工厂未安装，科学新世界仍阻断。逐ID边界、入口与本地命令见 `NATIVE_METRE_DEBRIS_BATCH_2026-10-01.md`。下一批继续79组内容优先，之后处理用户批准的追加事项，再进入发布过程。

## 2026-10-01 79组优先：第一批7组干地形接入，待允许推送

- **最新授权与范围**：用户确认79组内容优先，选择本批适中规模直接改代码。选定S09–S11、S13–S16；上批已推送提交 `8c5044bf7526fcae369eb00956d5cd011ab8d828` 为本轮基线。本轮尚未推送、构建JAR或部署，模组版本未变。
- **内容推进**：原生谷段可连续收窄/展宽、左右壁独立变化和断续谷肩；端口完整横剖保持不变。谷头/谷侧/高位冰斗沿实际弯曲接收谷段放置，消费同一父级与古冰作用；观测最终朝向通路和实际存活形体，重叠切削不重复计供料。
- **实际消费**：`MetreMountainDryCompiler` 从冻结矩形或真实mask流域组合横纵剖和冰斗，将最终干地形送入现有空间候选；材料/水文必须重新绑定最终面，真实mask、外部出口、面积和水预算权限不变。
- **验证边界**：50个纯Java输入的Java17临时兼容编译，12组定向回归通过；新增批次2288断言，mask263断言。7个修改Java文件语法解析和补丁应用检查通过。没有Java25/NeoForge完整编译或游戏证据；本地构建与运行由用户环境接续。
- **完成状态**：本轮是7组代码接入增量，未把7组标为完成，79组游戏勾选不变。完整生产 `PlanSource` 仍缺失，默认工厂未安装，新世界仍阻断。详细逐ID剩余边界与接续命令见 `NATIVE_METRE_MOUNTAIN_BATCH_2026-10-01.md`。继续顺序为79组→用户确认的追加事项→发布级验证与发布，不以全域海陆扩展或独立样区代替79组目标。

## 2026-10-01 原生 V4 接线代码推进：待用户允许推送

- **当前授权**：用户要求按既有计划继续推进几个地形的接入，先改代码并报告，得到允许后才推送。以私有仓库 `NKVDS/GeoLab-Scientific-Terrain` 的 `5d526749783540bad8ffa27c8d9ec4aea71a7f29` 为基线；没有推送、部署、改动存档或生成新JAR。版本仍为 `0.3.6-playtest.1`。
- **原生地形组合**：新增 `MetreValleyGrade`，把悬谷/岩槛阶梯的显式纵剖提案接到既有 `MetreValleyNetwork`；矩形和不规则mask流域的 `withGrades` 保留冻结宿主、流域面积和真实出口，拒绝无关父级证据。`StagedMetrePatch` 保留逐列原始母地形；`MetreCirqueDryAdapter.onFrozenSubstrate` 可继续切削冻结谷地，按最终组合面只计一次侵蚀供料。没有据提案名字自动认定最终地貌变体。
- **观测与命令**：`MetreSurfaceBodyObservation` 观测连续同水位积水与实际已扣账沉积体，区别未闭合边界和基岩底方块围合积水。Bridge与目录绑定同一批准和最终列；命令新增原生峰顶、鞍部、水体/沉积体目标，保留撤销检查。默认半径限制在完整观测范围，允许1格起的显式搜索；未实现的地貌分类拒绝查询，未找到只说明未登记观测点。
- **创建与发布接线**：新增 `ScientificSpatialPublicationFactory`，使实际空间配方可在新世界标记冻结前进入客户端/专用服务器创建入口；ChunkMap侧不访问尚未完成的chunkSource。发布先验证原生列、材料、水体与目录，再提升PLANNING状态；绑定密度先校验revision/种子/是否已绑定。
- **验证边界**：本环境只有Java17。通过JDK compiler模块编译纯Java临时兼容副本，执行8组定向回归；新的集成测试34断言、不规则mask回归258断言，均为有限夹具。修改后的Java产品源码做了语法解析，未做Minecraft类型解析。没有通过Java25/NeoForge完整编译、真实FML、落块、流体tick、客户端或性能验收。兼容改写仅在临时副本，未降低项目目标版本。
- **仍未完成**：真实全域 `PlanSource`、完整空间manifest/79组生产内容与最终同哈希游戏验收。没有安装默认生产工厂；科学新世界仍保持阻断。本轮不增加79组任一游戏勾选。详见 `NATIVE_METRE_INTEGRATION_2026-10-01.md`。

## 2026-09-30 用户请求：0.3.6测试快照、双勾选清单与私密仓库

- **任务范围**：按用户新请求打当前源码测试包、整理79组及其外本期工作的双勾选清单、备份项目到用户私密GitHub仓库；不恢复完整裸岩内容开发，完整目标仍暂停。版本从实例中0.3.5-playtest.1递增为0.3.6-playtest.1，低于0.5。
- **直接构建证据**：`jar compileTestJava verifyMetreSummitTopology verifyApprovedMetreCatalogue verifySpatialMetrePlanCompiler verifyNativeMetreColumnSource` 成功，21秒；topology12、catalogue11、native source33及spatial compiler既有定向检查通过。精简回执为 `docs/implementation/evidence/2026-09-30-playtest-build.txt`。未运行完整check、游戏启动、客户端/光追、步行、性能或旧世界矩阵。
- **产物和边界**：`dist/GeoLab-0.3.6-playtest.1/geolab-0.3.6-playtest.1.jar`，1509681字节，SHA-256 `e06c2889e41ebe82080f2c6e1e5fd7a1bf2e0d76d9473b3f5146ce9c08868d3a`。JAR元数据、全部JSON、8192范围、revision4及QA隔离回读通过。原生生产工厂未装配，科学新世界仍会阻断生成，不回退revision3、不伪造批准；这是不完整测试快照，不是可玩8192专题或完整发布。见 `docs/PLAYTEST_0.3.6_ZH.md`。
- **已部署并独立回读**：指定测试实例 `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/` 当前只有本包一个GeoLab JAR且哈希匹配；旧包备份在该实例 `playtest-backups/deploy-20260930-230530/original-geolab-jars/`。没有关闭进程、修改存档或替换Sodium/Iris。
- **仓库已创建，上传另核验**：登录用户API确认 `NKVDS`，新仓库 `NKVDS/GeoLab-Scientific-Terrain` 的API字段 `private=true`、`visibility=private`。只备份本项目，不使用上一层codex仓库历史或其他项目；排除凭据、玩家存档、原始运行日志、依赖缓存和第三方反编译源码。完整上传结果需以远端commit/文件/JAR哈希回读为准，创建成功不等于推送完成。

## 2026-09-30 今日收尾与暂停交接

- **用户决定**：完成正在推进的小段后暂停目标；不再启动新任务，不把完整第一阶段目标缩为局部原型。三个子任务均已结束并保存修改，无部署、提交、清理或旧存档操作。
- **主代理直接验证**：本轮 `compileJava compileTestJava verifyMetreSummitTopology verifyApprovedMetreCatalogue --no-daemon --no-problems-report` 成功，输出 `METRE_SUMMIT_TOPOLOGY_OK assertions=12 block_writes=false`、`APPROVED_METRE_CATALOGUE_OK assertions=11 synthetic_approval=true block_writes=false`，`BUILD SUCCESSFUL in 17s`。首次检查暴露测试误用不存在的 `NOT_FOUND` 枚举；已改成实际的 `NOT_FOUND_IN_RADIUS` 后通过。此结果不冒充实体区块或最终发布验证。
- **实际地形观测已保存**：`MetreSummitTopology` 从量化最终 solid top 提取局部峰与闭合支持内的合并鞍部，边界不明则明确受限；`ApprovedMetreCatalogue` 只读同一 live approval 的最终原生列，使用 summit/col 通用观测标签，不把峰顶冒充角峰或垭口冒充可步行通路。预算、支持覆盖、取消和撤销检查已通过小 fixture；尚未接入 Bridge/游戏命令。
- **流域子任务已停止**：`MetreCatchmentDiscovery` 增加合法无水的 topographic-only 入口，`MetreCatchmentCompiler.MaskedParent` 沿实际不规则 mask/D8 树核算唯一面积和真实出口跨口；已保存 `MetreCatchmentMaskedCompilerTest`。子代理报告独立测试为原矩形123、湿发现1725、mask253断言；主代理直接回读了新入口，未为暂停额外复跑测试。当前一米采样上限262144，不能声称公里级全流域发现已完成，水预算并未由几何发现自动获批。
- **沉积子任务已停止**：`SpatialMetreMaterialLedger`、`SpatialMetrePlanCompiler`、`NativeMetreColumnSource` 保存了真实几何/供应扣账/typed deposits/最终顶面与水体冲突限制；`AlpineSurfaceFeature` 沉积写入入口也已保存。子代理报告独立核心测试通过；最新停笔后全文件快照未另做统一复验，实体沉积落块尚无运行证据。仅四种代理材料，暂不支持同列多沉积体叠置；部分交叠来源的原宿主同一性仍有限制。
- **水体最小运行入口已保存但未执行**：`src/nativeWaterQa/` 与 `tools/qa-native-water-fml.init.gradle` 提供 pinned FML 的水体 fixture/density/BlockState 探针；子代理完成独立编译和脚本语法检查，主代理未启动实际 FML。本入口不是生产新世界或玩家探索证明。
- **下次唯一启动点**：先统一编译停笔后的现有改动，补一次有界的水体/沉积落块验证，再把真实观测目录接入 Bridge 与命令；随后解决 fresh recipe 与原生 spatial manifest 的装配。不要重新开展旧世界兼容矩阵或重复已有无关检查。
- **交付边界**：生产新世界完整原生接线、79组内容、真实空间3:2、路线/客户端与同哈希最终JAR仍未完成。今天没有新构建/部署完整发布包。目标按用户请求暂停，保留全部源码与临时证据。

## 2026-09-30 用户范围调整：测试只使用新世界

- **已明确取消**：旧版本存档兼容、迁移、旧配方重放与跨版本重开矩阵，不作为裸岩第一阶段交付或继续开发的前置门槛。用户每次新建世界测试；历史设计中的兼容要求以本条调整为准。
- **保留但不扩做**：现有旧世界隔离/拒绝保护；不主动打开、改写用户旧存档，也不为其增加兼容工程。普通预设隔离与新世界批准/物料契约不变。
- **必须区分**：早前 fresh/reopen 证据是同一JAR创建的新世界再打开，不是旧版本迁移。新生成区块本身的保存正确性仍需要，但只在当前实体接线完成后做一次最小保存/重开，不再以重复重开挡住地貌重构。
- **当前实际分工**：三项索拉任务正在推进原生水体落块、宿主流域/边界发现和空间计划物料收支，不在实施旧世界兼容。已同步本次范围调整。生产新配方完整装配、79组内容与最终同哈希发布仍未完成；本次文档调整不构成验证或发布证据。

## 2026-09-30 恢复开发：主协调与 GPT-6.1 索拉分工

- **用户执行要求**：主代理负责方向、接口、集成和证据核对；将可独立完成的任务委派给 `gpt-6.1-sol`，不再事事亲为。用短任务上下文、有限文件所有权和一次必要验证控制开销；不宣称委派本身一定节省总 token。不做递归委派或重复审查。
- **本轮边界**：索拉分别承担水文链路最小审查、真实空间父身份/候选契约实现、生产入口兼容接线调研。三个任务不并发跑 Gradle，不修改彼此文件；主代理负责总账及最终集成。
- **恢复时证据**：旧会话 82910 已不可访问。已直接回读 `build/metre-hydrology/witness.txt`，其记录 27 断言、81 回调列、175 暂存水格，指纹 `d2fe0cb5506075c01bc014712a64289227c96744565955eb13068a5e80e4d7e2`；这证明该小测试写出了回执，尚不据此宣布上轮整个 Gradle 命令成功。无新世界落块或流体 tick 验证。
- **仍未交付**：正式生成中的固定谷骨架、按列移动旧水/沉积以及伪空间批准尚待替换；新水文代码仍属暂存阶段。79 组内容覆盖、真实空间 3:2、最终科学/步行/客户端验收不能被此局部进展代替。无新发布包、无模组目录部署。
- **本轮补证（未复跑）**：直接读取 `.gradle-local-4/daemon/9.2.1/daemon-24408.out.log`（最后写入为 2026-09-27 18:26:38），找到 `METRE_HYDROLOGY_OK assertions=27`、`APPROVED_METRE_COLUMN_GENERATOR_OK assertions=4` 及 `BUILD SUCCESSFUL in 15s`。上轮两项定向验证可登记为日志证实通过；不扩展为真实区块、水流 tick、完整空间核算或发布证明。
- **接线调研结果已定点核对**：生产入口调查由索拉任务完成，只读、未改代码。`TallWorldWorldMetadata` 格式 1 绑定 `TallWorldSpec` 的高度规格指纹，未包含新的地形算法/批准计划身份。新算法需独立版本及 settings 身份，不能直接替换 revision 3 旧世界的生成逻辑；先做有限支持的批准原生列适配器，不切换默认生产。
- **委派实际结果（已更正）**：早先水文检查、空间契约任务曾返回 HTTP 404：`Model "gpt-6.1-sol" is not available for this group`。用户表示权限已基本修复后，重试的索拉任务成功完成 `NativeMetreColumnSource`；空间契约任务仍待本轮重试结果。没有自动换模型或循环重试；本轮不标记完整目标完成，也不擅自改变目标的暂停状态。
- **已保存的主协调改动**：本总账补证及分工规则；产物元数据保留 79 个必做内容组，将 `accounting_domains` 明确标为 `unverified`，并注明 3:2 尚未在生产实现中验证，避免再次把内容数量当作空间核算证据。旧源码及旧世界未因此切换，新包未构建或部署。
- **新接线基础（索拉恢复后完成）**：新增 `NativeMetreColumnSource` 及其 15 项 plain-Java 定向测试。它要求绑定计划 ID 恰好覆盖批准选择，拒绝实际支持重叠、越界、未批准几何和撤销后的读取；只按真实 `StagedMetrePatch` 支持读取，并可读取同一干地形指纹绑定的水文列。没有坐标哈希、旧 V3 回退、特殊标签、物料/雪生成或生产写入许可。
- **本轮证据**：`compileJava compileTestJava` 于 2026-09-30 成功；直接运行 `com.geolab.worldgen.metre.NativeMetreColumnSourceTest` 返回 `NATIVE_METRE_COLUMN_SOURCE_OK assertions=15 stage_only=true`。该代码仍未接入 `HornPeakDensityFunction`/`AlpineSurfaceFeature`，不证明实体区块、客户端、步行或发布。
- **本轮最小验证补充**：使用项目内 Gradle 缓存并禁用问题报告后，`compileJava compileTestJava` 成功；`verifyMetreHydrology` 成功，回执为 `METRE_HYDROLOGY_OK assertions=32 staged_water_blocks=175 callback_columns=81 fingerprint=d2fe0cb5506075c01bc014712a64289227c96744565955eb13068a5e80e4d7e2`。该回执覆盖批准水文列、部分写入、批准撤销和最高可达坐标 `Integer.MAX_VALUE-1` 的半开边界，不证明实际区块流体 tick。
- **空间契约补充**：`SpatialMetrePlanCompiler` 保留固定5,000个空间槽位、非重叠支持域和完整面积核算；槽位重叠检查改为按X扫描，避免固定的全对全比较。`SpatialMetrePlanCompilerTest` 直接运行通过：`SPATIAL_METRE_PLAN_COMPILER_TEST_OK`。这是阶段性父级/候选契约证据，不是79组实体地貌或生产3:2证据。
- **生产接线结论**：索拉对 `AlpineSurfaceFeature.place()` 和 `HornPeakDensityFunction.column()/compute()` 的接线调查确认，当前没有安全注入 `WorldRecipe + ExhibitSelection.Contract + ApprovedPlanProvider` 的生命周期接缝。强行在现有表层入口调用米级适配器会改变默认生成路线，并无法表达完整材料、雪和水文语义；本轮不接入、不新增伪桥接。下一步必须先建立版本化的新世界计划生命周期，再做一次隔离真实区块列探针。
- **边界审查修正**：水文最高坐标测试保持 `Bounds` 半开区间语义，改为从 `Integer.MAX_VALUE-9` 起的9格范围，最高有效坐标为 `Integer.MAX_VALUE-1`；没有宣称可包含 `Integer.MAX_VALUE` 本身。

## 2026-09-27 当前检查点：纠正 r27b/r29 完成度，原生替代仍在暂存阶段

**本节优先于下方历史进展措辞。8192 有局部运行证据；裸岩第一阶段未完成，当前没有可声明为完整交付的 JAR。**

- **已定位并修复的生成失败**：r27c/r27e 的原始异常来自“特殊区域每列必须有附加材料层”的错误门槛。侵蚀裸岩可没有沉积覆盖，删除该逐列要求后定向回归通过；保留高度和材料数量的合法性检查。不是通过忽略 `Parent chunk missing` 放行。
- **r30 实际证据**：`run-tall-production-scientific-probe/trials/r30-phase1-candidate-20260927-a/` 的 fresh/reopen 回执均为 `sampled_and_stopped`，同一 SHA-256=`0efad102184351ef01f3f1e5a8ceca469f839ca16b4f20321597cb6c752b3bac`，高度 `-2048..6143`。只抽样 9 列地面和 2 个实心目标列；`wet=0 material=0 snow=0`。`groups=79` 是登记数量，**不是 79 组实体内容通过**；不证明步行、观感、水文、光影或最终客户端兼容性。
- **撤回 r29 原生几何/路线成立的表述**：生产 `HornPeakDensityFunction` 仍是固定主支谷骨架加种子旋转/平移，宿主仍混合放大的 V3；`shiftSample` 随列移动已经求解的水、沉积及裂隙，可能破坏湖面水平和因果关系。8656.5 米路线属于独立测试夹具，不能作为这条生产谷系的路线证据。
- **撤回 r27b/r29 真实区域 3:2 /物料成立的表述**：`ScientificBareRockPlan` 仍把 79 个内容组当作核算域，再将实际空间哈希映射到槽位；角色是输入布尔值，供给来自候选需求上界。这不满足固定空间身份、最终结果分类及独立物料来源。现有数值求解通过不得称为生产科学批准。
- **替代进展（尚未生产接线）**：`MetreCatchmentCompiler` 从冻结母地形及共享出口推导谷网；`MetreErosionInventory` 只记入一米逐列实际切除量，拒绝重叠来源和需求补货。`verifyMetreCatchmentCompiler` 成功，报告 `build/metre-catchment-compiler/witness.txt`：425 个路由样点、107 条谷段、89996 立方模型米暂存侵蚀量、123 断言。指纹 `ab2068ef5d21fe18e1311ef3ceba1abd815d53a0cb31ff7ccf18c7d101ceabbb`。不证明完整跨域边界、最终水文、实际落块、3:2 或步行验收。
- **测试/产物状态**：此前全量 `check` 已主动中断，退出码 1，不登记通过。本次只接续针对性最小验证。r30 JAR 早于新增暂存源码，不能挪用其归档检查或运行回执证明新源码；未部署到用户模组文件夹。
- **继续方向**：先冻结完整干地形，再在同一地形上重解湖盆/出入口；不能移动旧水面来适配新谷。随后替换生产伪批准，完成空间核算与真实供料接线，再推进七条内容链、79组/G01–G06和同哈希最终验收。`release_state=phase1-incomplete-planning-gate` 保持。

## 2026-09-27 工期优先：验证裁剪与本次失败记录（历史，修复状态见上）

- **执行要求**：优先按期完成可用交付，不追求验证数量和无关完善。只补能改变本次交付判断的最小证据；低风险且已有充分依据的改动允许不新增测试。复用适用的旧证据，不默认跑全量 check、全种子或重复审查；省略项明确记为未测。
- **保留底线**：存档、坐标、协议和旧世界隔离等变动只保留对应风险的最小验证，不保留全部矩阵。已观察到的失败不得以代码看起来正确销账，未闭合不能称安全放行。
- **代理偏好**：不为形式调用子代理；确有收益时优先索拉（gpt-6-sol），不默认泰拉，不假定露娜可用。这是用户偏好而非能力评测。
- **本次结果**：r27c-regional-20260927-a 的隔离生产 fresh 出现 Exception generating new chunk / Parent chunk missing。仅复跑一次 r27e-regional-retry-20260927-a，再次出现相同错误。两次均无成功标记和 production-stopped.properties；挂起后由会话中断结束（退出码1），不是通过或自然完成。日志与隔离存档保留。
- **产物**：复跑 JAR 的 SHA-256 为 d30df3ee7ab75ce86c4d75ef964ecdf2ba761e9fa5d8b992dba6de31ed3f40a4；本次未部署到用户模组目录。
- **边界**：已确认当前产物有可重复的生成失败，尚未确定最初根因，不能排除新列批准检查触发上游异常。历史包通过不能替代当前包。本次不做 reopen、全量回归或第三次重试；恢复开发后先定位最初异常，再定向修复验证。

## 2026-09-27 r29：原生米级谷网接入与计划证据升级

- **问题修复**：特殊区域不再要求每个列必须有附加材料层。材料列表代表沉积/覆盖见证，不代表基岩本身；裸岩侵蚀壁、峰脊和角峰可合法保持零附加层。35项计划测试通过。
- **承载复验**：当前包 `bb873dc8f08f539875f09306f6d19749b798c739c9991377cb00828cda136cde` 完成8192 fresh与reopen，均实际记录 `Y=-2048..6143`、79组、保存退出和成功回执。
- **原生几何**：`HornPeakDensityFunction` 的科学高世界路径现在使用 `MetreValleyNetwork`：主谷、支谷、汇流和出流端口由同一有向排水图决定，6–10公里原型路线可由网络本身测量；V3样本保留材料/水/雪关系，再由共享米级谷网对绝对高程做连续切割，不再把旧280格窗口作为唯一高程放大器。`verifyMetreValleyPrototype` 通过，路线实测 8656.5m、单米抽样侵蚀见证 256列。
- **计划证据升级**：79组的候选不再只携带固定1/2物料和组名；每个固定父槽的普通/特殊候选由同一世界种子绑定的 `AlpineRegionPlanner` 编译，携带真实事件因果关系、变体族和按事件几何核算的岩体/堆积需求。供给账按候选池上界计算，求解器仍在每域精确结算3:2。该接线仍不是79组全部实体方块盲审，但不再是纯空壳标签。
- **r29真实生产**：同一新JAR在隔离专服 fresh 实际生成、保存和停止成功，日志含 `GEOLAB_TALL_PHASE1_TARGETS_OK`、`GEOLAB_TALL_PRODUCTION_OK`；JAR SHA-256=`9cb1fe66ffcae620b72fda7d3c5c6277fb5b73805e86f0243d527fd7f39f11f8`。本轮尚未对r29做reopen，也未宣称最终发布完成。

## 2026-09-27 r27c：区域计划闸门修正（最小验证）

- 修正ScientificBareRockPlan.Permit.candidateAt：选择依据改为4096格区域支持窗口，不再按每个列坐标哈希跳变；同一区域保持同一父级计划，跨区域才允许换计划。
- HornPeakDensityFunction现在先取得科学列样本，再执行批准检查，并检查8192包络；特殊结果必须有材料层见证。
- 定向证据：
erifyScientificBareRockPlan 33项断言通过（79域、区域稳定、跨界切换、包络阻断）。
- 诚实边界：这仍只是规划闸门和旧V3采样的接线修正；生产地貌尚未完成原生米级实现，候选资源仍不是实际区块账，不能据此宣称裸岩第一阶段交付或最终发布。

# GeoLab 计划、变更与验证唯一总账

## 2026-09-27 r27b：79组批准计划接入实际科学密度路径

- **计划接线**：新增`ScientificBareRockPlan`，把本期79个W/R/M/S/F组作为79个封闭核算域；每域5个稳定父级计划位，求解器固定选2个特殊结果（域内3:2），不是坐标概率抽签，也不是事后给结果贴标签。每个候选同时携带V3几何关系指纹、组身份和见证摘要。
- **实际消费**：`HornPeakDensityFunction`在世界种子绑定后创建不可变批准计划；科学revision=3的每个实际地表列在调用V3采样前必须通过`Permit.requireColumn(x,z)`，选中的批准候选必须包含同一V3几何指纹。`AlpineSurfaceFeature`继续从同一列对象完成水、材料、裂隙和雪冰落块，因此新计划不是旁路标签。
- **最小代码证据**：`verifyScientificBareRockPlan`：`SCIENTIFIC_BARE_ROCK_PLAN_OK assertions=30 domains=79 sampled_special=11`；`verifyApprovedMetreColumnGenerator`仍通过4断言。两项均`BUILD SUCCESSFUL`。
- **当前JAR直接证据**：重新打包产品JAR后SHA-256=`f090911dc479fbee746245d30e8a9f37a5f6fcc80a318aafa3c294dd5e43ed20`。在仅加载该JAR的隔离目录`run-tall-production-scientific-probe/trials/r27b-plan79-20260927-a/`完成fresh与reopen；两阶段均实际采样9个科学地表列、确认`Y=-2048..6143`、保存退出，Gradle均`BUILD SUCCESSFUL`。
- **边界**：这证明79组计划已进入实际科学密度列的前置链，并证明新包不破坏8192生产fresh/reopen；仍不等于79组每个子状态的盲审、6–10公里步行覆盖、GPU光追或最终视觉/性能发布验收。后续只补会改变发布结论的真实区块/客户端/路线证据。

## 2026-09-27 P0b 最小真实消费闭环（批准计划 -> 米级区块列写入）

- **工期裁剪**：本批不重跑已通过的8192 fresh/reopen，也不扩展79组或完整裸岩链。只保留会改变准入结论的三类证据：未批准时必须阻断；批准且见证/指纹一致时必须把米级高度交给写入缝；几何变化或批准上下文变化时必须阻断。重复的纯合同测试不代替本批生产消费证据。
- **新增生产边界**：`ApprovedMetreColumnGenerator` 是当前最小生产写入缝。它先要求`ApprovedPlanProvider`通过完整WorldRecipe/Contract，再绑定`StagedMetrePatch.Reader`；每个列高都重新确认批准指纹，且没有旧`site/occupancy`或旧密度函数回退。真实Minecraft区块写入器可通过同一`ColumnWriter`接入；本批使用有界写入器取得调用链证据，尚未声称已接入最终NoiseBasedChunkGenerator。
- **直接证据**：`verifyApprovedMetreColumnGenerator`，`APPROVED_METRE_COLUMN_GENERATOR_OK assertions=4 committed_columns=16`，`BUILD SUCCESSFUL`。证据覆盖：批准几何实际写入16列；空Provider在第一列前阻断且写入数为0；替换为不同host/几何的patch被判为`BLOCKED_GEOMETRY_MISMATCH`且不写入。
- **当前结论**：P0b的“批准计划不能只是旁路”已取得最小代码级消费证据，但仍不是完整Minecraft区块生成认证。下一步应把这个写入缝接到一个隔离、极小范围的真实chunk列生成探针，再仅补一次最终JAR同哈希回归；不为此重跑整套旧矩阵。

## 2026-09-27 r24：产品单独创建/保存/重开最小闭环

- **工期执行**：不跑全量`check`，不重跑r22的四站PLAY/交互/渲染、五案TCP和普通旧世界；本批只运行编译、准入定向测试及产品单独fresh/reopen。图形不匹配客户端、更多普通预设与历史存档广度本批省略；五案TCP已经覆盖服务端拒绝行为，不另把图形包装当新的必要故障面。未测不记通过。
- **生产接线**：新增版本化`TallWorldProductionAdmission`，九项能力分别指向r22真实见证，并绑定已核实的科学配方指纹；替换创建界面、专用服务器、身份写入的六处`contractOnly()`调用。中央运行守卫仅容许精确匹配的科学主世界；创建来源/存档身份一致性仍先检查，匿名维度、附加高维度、错误噪声设置及重新开启原版含水层仍拒绝。报告是人工审核过的能力决定，不是文件存在即自动认证，也不认证科学地貌、性能或光追。
- **同时修复**：科学预设配置页原本会换回`v3/typical_landscape`旧高度噪声设置；现在保持`scientific_tall_bare_rock`，避免点击配置后与保存身份不符。此UI分支仅编译验证，本批未再启动图形界面。
- **证据沿用边界**：底层坐标、网络、光照和客户端适配沿用r22产品`D4EEAA4C83C0B09DB93AC2342C915626974AF162A7C1D7EEB71CB1187B5751EB`的已有结果；本次改的是准入与探针，不把这些历史结果改写成r24同哈希客户端回归。最终发布仍须对最终包完成约定的最小同包回归。
- **实测**：准入定向测试40断言，`BUILD SUCCESSFUL`。r23首先独立创建成功；为新增重开探针能力，冻结r24产品SHA-256=`91fb31f868372b063b2f29cd44a6846c25875330e13cd5b739b37abfabbfd7e8`。r24在仅加载产品JAR、无QA伴随包的独立目录完成新建、9列实际地表采样、保存退出，同一JAR重开后再次采样和保存退出，两次Gradle均成功。真实范围为`Y=-2048..6143`；重开探针确认存档来源标志及科学身份，不是重新创建替代存档。
- **实际产物与回执**：`run-tall-production-scientific-probe/trials/r24-production-20260927-a/mods/geolab-0.3.5-playtest.1.jar`；同目录`production-stopped.properties`与`production-reopen-stopped.properties`分别为`production_fresh_sample_save_stop_only`和`production_reopen_sample_save_stop_only`。当时控制台scope文字仍沿用create，回执及重开读取检查才是区分两阶段的证据；之后只修正探针日志、旧注册探针的过期“必须关闭”断言，并加强重开回执核对，没有再为这些维护重跑游戏。
- **结论与下一步**：产品单独创建/重开不再是阻断；本批没有部署至用户模组文件夹，也没有宣称第一阶段交付或“完全安全”。进入H2最小成本评估及P0b/P1-H3真实规划接线，不能继续用承载层重复测试挤占内容工期。79组/G01–G06、6–10公里路线、最终3:2、自然地貌观感、性能与光追均仍未完成。

## 2026-09-27 工期约束：最小必要验证

- 用户确认第一阶段范围不缩减，但验证要按风险裁剪。每个独立故障面保留一个能影响准入结论的最小见证；同一冻结产物已有直接证据时不重复运行，重复断言合并，低风险的排列组合改抽样。
- 不能裁掉会掩盖存档错位、坐标别名、协议误接纳、旧世界被改写或真实客户端无法进入/操作的最后一项证据。削减的是重复测试和无关广度，不是把未验证项改记通过；后续变更了产物哈希时只重测受变更影响的故障面，并列出沿用证据的边界。
- 目前r22下一步仅补其尚缺的原生客户端交互/渲染与旧世界隔离代表性见证；已有PLAY和五案TCP无需为处理Gradle报告冲突而重跑整个游戏流程。进入H2/H3和P0b时另按其新风险建立最小集合，不预先扩展全量矩阵。

## 2026-09-27 r22 minimal graphical PLAY witness

- Product SHA-256 matched in build, server and client: D4EEAA4C83C0B09DB93AC2342C915626974AF162A7C1D7EEB71CB1187B5751EB; isolated QA harness CE2F28F1CA37C9EE83B59B6E90F25403A896FBC82CBE2A891168E49E015E68DA.
- Run r22-play-20260927-a reopened the isolated r22 world. Both sides negotiated protocol 2 and the same recipe fingerprint in CONFIGURATION. The graphical client reached PLAY at min_y=-2048, height=8192 and read real blocks and block entities at Y=-2048/0/4096/6143. Server observed login and logout; see run-tall-world-probe/qa-evidence/r22/tall-client-play-r22-play-20260927-a.txt and both logs/latest.log files. Reopen receipt reports 2348 assertions and 1898 server ticks.
- Both Gradle invocations exited 1 after the game witness finished: execution-time file(...) and captured Project closures conflict with configuration cache; concurrent problem-report writes also raised FileAlreadyExistsException. Do not claim the Gradle tasks passed. Next targeted run should disable configuration cache and serialize report writers, or independently inspect the completed receipt without repeating the two-process witness.
- The same frozen r22 server log recorded `GEOLAB_TALL_TCP_QA_OK cases=5` and five `GEOLAB_TALL_TCP_CASE_OK` lines. The AGREED minimal TCP client completed configuration with a witness; BAD_PROTOCOL, BAD_FINGERPRINT, NO_CHANNEL and BAD_CHANNEL_VERSION were each rejected before PLAY with the expected reason. `run-tall-world-probe/qa-evidence/r22/reopen-tcp.txt` independently records the five outcomes. This is a real server TCP/configuration witness using a minimal headless client, not a mismatched graphical client or a successful Gradle task. The Gradle problem-report collision remains a tooling failure, not a game-behavior pass.
- Risk-based minimum: reuse same-hash proof for repeated failure surfaces, retain a witness for each independent fault. This run proves PLAY and basic chunk reception, not native rendering, block interaction, mismatched-client rejection, product-only admission, H2/H3, P0b, 79 groups/G01-G06, or release performance. Production contractOnly() remains closed.

## 2026-09-27 r22 四站真实客户端交互

- 同一产品`D4EEAA4C83C0B09DB93AC2342C915626974AF162A7C1D7EEB71CB1187B5751EB`及隔离伴随包`CE2F28F1CA37C9EE83B59B6E90F25403A896FBC82CBE2A891168E49E015E68DA`，`r22-interact-20260927-a`客户端和服务端任务分别`BUILD SUCCESSFUL`。首次尝试只因沙箱无法锁定用户目录Gradle缓存而未启动游戏；随后使用项目内缓存及`--no-configuration-cache --no-problems-report`完成，没有删除旧报告。
- 原生客户端game-mode交互在`Y=-2048/0/4096/6143`各放置并破坏一只箱子；服务端玩家交互事件、实际方块实体和4096偏移别名哨兵逐站确认，结束时恢复测试方块与玩家状态。回执`run-tall-world-probe/qa-evidence/interaction/tall-interaction-r22-interact-20260927-a.txt`，两端`logs/latest.log`与`build/r22-interact-server.out`相互吻合，均同哈希。未做人工按键、光追或自然地貌画面验收。
- `legacy-r22-20260927-a`只取`minecraft:normal`一种普通世界代表：先在不加载GeoLab的NeoForge 26.2中创建、布置并保存，再以相同r22产品包单独加载同一存档。基线276项、重开279项断言及两次Gradle任务均成功；原版`[-64,319]`边界拒绝越界写，原方块/箱子内容保持。证据位于`build/ordinary-world-reopen-qa/legacy-r22-20260927-a`，其`complete.txt`回执为`ORDINARY_LEGACY_SMOKE_OK`。未覆盖历史MC版本升级、所有预设或所有用户旧存档；平坦预设的重复烟测按本批风险裁剪。
- `r22-render-20260927-a`在相同产品/伴随包哈希下完成原生客户端四站渲染，Y=`-2048/0/4096/6143`均有可见帧，截图文件SHA-256被客户端、服务端和`run-tall-world-probe/qa-evidence/render/tall-client-render-r22-render-20260927-a.txt`共同确认；两端Gradle任务均成功。人工抽看顶界帧可见测试方块，非空白截图。`run-tall-client-render-probe/screenshots/`保留四图；未测光追、帧时间、自然地貌观感和人工输入。

## 2026-09-26 用户决定：8192 后续验证采用最小闭合

- 后续要把8192从“隔离承载验证”提升为“可安全生成”时，只执行为九项H1b和生产入口闭合所必需的**最小验证集**；不得因为验证方便而随意扩大测试范围、增加无关场景或把裸岩内容提前混入承载验收。
- 每项证据须绑定具体准入项、同一产物哈希和明确的通过/失败判据；缺证据就停在关口，不用额外试验替代，也不把旧批次或QA伴随包的结果回填给新产物。
- 项目时间紧张，后续不以“把所有可能测试都跑一遍”为目标。对重复覆盖、低风险且已有直接代码/运行证据支持的测试，应主动合并、削减或改为抽样；但坐标边界、存档重开、客户端/服务器不匹配、旧世界隔离等代表不同故障面的关键测试不能仅因数量多而删除。每次裁剪记录保留的风险理由，不追求形式上的完美测试矩阵。
- 是否委派子智能体由主代理按任务需要决定；确需委派时优先考虑GPT-6 Sol。GPT-5.6 Terra不作为默认验证模型，GPT-6 Luna的可用性不预设为保证条件。
- 本决定只约束后续工作方式，不改变当前r22包、8192隔离证据或正式准入仍关闭的事实。

## 2026-09-26 19:55：r20真实四站客户端承载验证通过；已具备可并行测试包

- 修正图形QA隔离实例首次启动停在`AccessibilityOnboardingScreen`的问题：`tools/qa-tall-client-render.init.gradle`现在在客户端任务启动前固定`onboardAccessibility:false`及`pauseOnLostFocus:false`，不修改用户游戏实例。
- `build/r20-render-b-client.log`与`run-tall-world-probe/logs/latest.log`记录同一运行`r20-render-20260926-b`：真实TCP PLAY客户端登录成功，服务端将玩家传送至`Y=-2048/0/4096/6143`，客户端原生渲染事件均产生可见帧，四张原生framebuffer截图已由客户端生成并由服务端逐站确认SHA-256；Gradle验收`BUILD SUCCESSFUL`。
- 四站截图SHA-256依次为`2d51254c7763e15a0ddfea7296750a391e607eb01433c88626d44bbefb01b4f9`、`d436f915139603a8a81d149cd645697dac337e2169752e513c5fd15611e34b04`、`b0f05633b06ce926d43de8c4acf6e51a37c740f55f8faf4a327623426798c953`、`6905925c1b303f4370ba21616d27227852f73170ad6c4707844277fe427bc9d4`。该证据覆盖服务端传送、客户端PLAY、区块/section可见及原生framebuffer，不覆盖GPU光追、帧时间、玩家放置破坏或自然裸岩地貌。
- r20产品仍为`F9893A4C01275D3731819A768CA0CE08CC5F2493BC1D09878153E47CCE5C8050`，伴随QA包为`5444B64B27758DDCC9D60D9653BB1D78B30FB4502457DFBF8BCFD87F3A25264D`。生产准入仍明确`closed`，科学地形与性能仍`unverified`；本次部署是用户明确要求的8192承载并行测试包，不是第一阶段裸岩交付声明。

## 2026-09-26 19:30：r20冻结与fresh通过；仍未交付

- r19产品、伴随包、回执和双端日志已逐哈希保留在`build/frozen/r19`，未修改原r19世界。新批次r20使用独立世界与证据目录。
- r20产品SHA-256=`F9893A4C01275D3731819A768CA0CE08CC5F2493BC1D09878153E47CCE5C8050`，伴随包SHA-256=`5444B64B27758DDCC9D60D9653BB1D78B30FB4502457DFBF8BCFD87F3A25264D`，冻结副本在`build/frozen/r20`。产品编译及17项生产探针隔离合同测试通过。
- `build/r20-fresh.log`：真实8192隔离服务端fresh、保存、退出和Gradle校验通过，733断言/185tick；不证明自然地貌、客户端渲染、性能或生产准入。接着对同哈希做reopen和四站原生渲染取证。
- 四站客户端/服务端控制器及验收任务已编译，使用真实服务端传送、客户端原生渲染事件与截图、双方确认哈希；运行结果尚未取得，不能预记通过，也不等于光追或放置破坏测试。
- 外部mods目录仍是提前放入的r19。恢复旧包的操作本轮被权限审核明确拒绝，未执行；已向用户说明并请求本次恢复授权，不再绕路替换。备用旧包及全部用户世界保留。

## 2026-09-26 16:15：纠正提前部署，8192可试玩交付仍未达成

**更正**：15:44将r19产品复制进用户mods目录属提前部署，不满足“完成8192后交可试玩包”的条件。r19的8192实例由隔离QA伴随包准入，产品单独使用仍拒绝科学8192创建；没有把QA伴随包交给用户。已在对话明确撤回“可以开始测试8192”，请求不要用该包新建正式科学世界。本次没有改用户存档，也没有给未验证的新JAR补记旧回执。后续须正常生产入口+重开+客户端证据闭合后再交付；复制成功不是交付成功。

- 保留r19证据：fresh回执789断言；reopen回执最后由双端PLAY轮次更新为2611断言/2163tick。客户端`run-tall-client-play-probe/logs/latest.log`明确记录`run_id=r19-client-play-20260926-a`、28断言、575tick和四高度标记；不是四站GPU渲染/交互。fresh的游戏采样和保存成功，但当时Gradle因configuration cache失败；后续禁用该缓存的reopen和PLAY才取得Gradle成功。均只归于产品`301E785A23927B1C05279796DACF3986AEA4DC874194D679DDE28BF4E24E3105`与伴随包`3CB93F49431DDFDE73548EF51CDC9C75A5CDAEE9C7EB042A6F332DBC885AA9EC`。
- 正向生产探针已改为每次独立`trials/<runId>`、禁止复用失败目录，stage在NeoForge prepare之前检查路径及仅有产品JAR；运行端mod加载前复验目录、hash、世界名、loopback、禁用远程管理；验收同时要求进程退出、新鲜日志、同hash的ServerStopped回执及level.dat。不替换或旁路准入。17项隔离合同测试通过。
- `build/production-negative-20260926-c.log`为新隔离目录的实际产品拒绝回归：正常能力未就绪时原样拒绝创建，进程非零且Gradle失败，没有生成成功回执。这不是正向世界可用证明。此前b批因prepare先建目录被fresh守卫拒绝，留存并已修正任务先后，未清除失败目录。
- 部署脚本恢复`ShouldProcess`；已验证`-Execute -WhatIf -Confirm:$false`只读返回“No changes made”。不得为自动化删除`-WhatIf/-Confirm`保护；后续获准的非交互写入用显式`-Confirm:$false`。

## 2026-09-26 15:45：r19文件复制记录（提前部署，不能作为交付）

本段仅记录发生过的文件复制，原“完成并行试玩交付”判断已撤回，见上方更正。

- **已部署产物**：`run-tall-world-probe/mods/geolab-0.3.5-playtest.1.jar`，SHA-256=`301E785A23927B1C05279796DACF3986AEA4DC874194D679DDE28BF4E24E3105`。部署目标为`C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods/geolab-0.3.5-playtest.1.jar`；脚本确认目标内恰有一个GeoLab JAR、两个非GeoLab JAR未改变，并建立了`playtest-backups/deploy-20260926-154410/original-geolab-jars`备份。该包绑定r19的实际8192 fresh/reopen与图形PLAY回执，范围只到隔离承载层和客户端区块/标记包，不包含裸岩79组、渲染性能或光追验收。
- **源码修正**：撤回无证据支持的`verified8192()`全真能力报告，科学预设创建、身份和UI重新使用`contractOnly()`，因此正式生产入口仍会在H1b未闭合时阻断；删除该伪认证工厂。`TallProductionRuntimeProbe`改为成功或失败后下一tick请求停服；正向探针增加成功/失败日志校验，后续又补了隔离和保存后回执。该停服成功分支尚未在生产准入通过的世界上执行，不能称已验证正向闭环。
- **本批校验**：`compileJava`成功；定向引擎闸门、适配器、准入、普通世界隔离、保存/客户端传输、section边界/NBT、传输作用域、区块包容量共9项任务成功。它们是源码/合同和局部真实链路证据，不等于完整H1b。
- **正向探针失败语义复验**：`verifyTallProductionScientificProbe`在当前能力仍为`contractOnly()`时按预期以非零退出，并明确报告未出现`GEOLAB_TALL_PRODUCTION_OK`；Minecraft 崩溃日志中的“拒绝未获准8192”没有再被Gradle当作成功。该失败是准入闸门的证据，不是8192已放行证据。
- **当前阻断**：尚未取得同一新产物的四站渲染/交互、完整光照队列、复杂材料区块包、真实旧世界运行隔离、H2成本和用户Sodium/Iris/PathMax组合证据；P0b生产消费、H3米级谷系、P1–P4、79组/G01–G06仍未完成。不得因中间包已部署而打开正式8192准入。

## 0. 启用门槛：先选“科学的区域地形”，再执行本计划

本计划的高世界承载层不是模组加载后的全局改写。只有在**创建新世界时明确选择“科学的区域地形”**，才进入下面的高世界合同、适配器和验收链。普通预设及原版高度旧存档必须保持原语义、不迁移或重算；完整隔离回归仍待完成。已有8192存档目前同样被中央守卫拒绝加载，不能借旧存档身份绕过H1b。未匹配客户端的连接级拒绝是放行前必须完成的要求，并非当前已验证的行为。这个前置条件必须先于山峰更新、裸岩生成和8192世界实例化；注册表可预先解码未启用的候选配方，解码不等于获准创建世界。

执行顺序固定为：

1. 先确认新建请求的世界预设身份为 `geolab:scientific_region_terrain`；此时只准备请求，不先生成世界；
2. 再通过 H0/H1a 合同和 H1b 引擎适配闸门；
3. 只有真实位置、section 存档、网络、维度边界、光照、碰撞/射线、客户端视区、保存重载和旧世界隔离均有证据，才可放行 8192；
4. 放行后才执行山峰更新的裸岩内容链；任一消费面未闭合，就停在承载层，不用传送成功、截图或单个纯逻辑夹具替代证明。

### 已批准执行基线（覆盖下方历史提案，不等于已验收）

- **交付**：完整高山高寒裸岩专题；本期79组、候选9组、后续3组，G01–G06均为硬门槛。候选 S25/S33/S34/F03/F12/F13/F19/F27/F28 不自动升档，F32/F34/F35 后续处理。复核、修复和复用已有模块，不重写79个模块。雪峰、海洋、平原、第6/7层、实时演化、全域创建按钮不纳入本期。
- **几何与容量**：横纵约1格/模型米，海平面连续表面Y=0。8192候选为`[-2048,6143]`；自然包络约`[-1500,4000]`，顶部2143格是建造余量，不是山体目标。6144的`[-1536,4607]`只作成本对照；失败不自动缩尺、缩±3000万水平边界或拼接传送维度。尚未冻结最终高度，也未宣称预留1800米深海。
- **H3搜索范围**：谷地约+600～+1500，多数峰脊约+1800～+3000，少量有成因支撑焦点约+3000～+3600；重点验证700～1800米谷峰高差，不能用这些区间裁顶或强迫每谷出现。更大高差同时验水平展宽、可观察/可走位置和成本；未来雪峰的+4000预算不得本期填满。
- **可探索性**：6–10公里真实谷路和自然观景支路，在不飞行/传送/挖搭条件下观察主因果对照。测实际绕行、累计爬升、连续陡坡、视线和回程；险峰可以难登，谷底/适当垭口/观景点须可达。不能压短谷长或暗刻教学步道。
- **尺度解释**：1米是地貌几何近似，不把雪粒、地质年代、玩家体型或游戏水流称为1米精度；亚方块细节须标明示意。

| 顺序 | 实施内容 | 放行条件 |
| --- | --- | --- |
| H0/H1a→H1b→H2 | 高度消费面、科学新世界身份、版本化配方、宽坐标、section存档/网络/光照/碰撞/视区；再以实岩、空气、深水、多材料做8192/6144成本对照 | 同版引擎实测、旧世界隔离、协议不匹配拒绝。只有成本证据显示需要时，另提稀疏竖向调度/三维分块；不把接口当引擎实现 |
| P0a/P0b | WorldRecipe、父条件、固定计划身份/封闭核算域、局部可行解、资源账、最终见证、不可变ApprovedPlan及同指纹Provider | 批准前暂存采样，未批准/搜索耗尽/实体见证不符阻断新配方；禁止旧site/occupancy填空，提交可续做且保护玩家编辑 |
| P1/H3 | 连续峰脊/冰斗/主支谷/材料与水路共同骨架；20项的01/02/03/04/08/12 | 去固定角落、等角花瓣、同形谷坡、软封顶、固定悬谷落差和随机谷宽；真实方块/端口/步行路线/最终3:2验证后才冻结米级尺寸，不称专题完成 |
| P2 | 七条链中的峰脊垭口、冰斗谷系、湖盆出入口、崩落搬运停积、古冰冰碛残舌、结构裂隙短水路；20项的05–07/09–11/13 | 宿主及历史决定齿峰、缺口、岩槛、退碛、供屑和盆形；不套固定刀具/两阶梯/三期脚本，并验无湖/无泉/钝峰/少料反例 |
| P3 | 20项14–20；共享风场、代表日照、跨距离遮挡、分段输雪收支、连续侵蚀/保留及供雪/保留分账 | 连续雪量诚实量化、保留少雪裸脊与开放水；古冰不由当前积雪倒推，保护出入口及玩家编辑 |
| P4 | 裸岩专题内多规划域、79组基本状态实体正反例、创建/检索/安全落点、取消断线重载、科学代理与刻意强化说明 | 同一产物哈希完成服务器、客户端和存档回归；无未批准规划岛，无保存错位/协议别名/必需见证不可达/持续卡顿，才称交付 |

P0a/P0b的规划合同准备可先行；H1/H2后把批准链用于H3隔离原型，H3通过才冻结正式裸岩高度与核算域尺寸，再扩展P2–P4，不能反过来用待冻结参数先做全专题落块。以上P阶段是裸岩专题阶段，不是下文历史全域P0～P3。

**3:2及反模板验收不变**：对父级预先固定的封闭核算域计划数`5k`最终结算`3k`普通/`2k`特殊，不按面积/峰数/雪格/沿路遭遇计。局部共同科学规则提交带资源及支持域/见证的合法解，父级有界联合选；种子只做合法差异与同分排序，不做40%抽签。失败计划不删分母，普通意外达特殊判据重新结算未提交方案。6–10公里路线只是覆盖窗口，默认至少四类可辨主地貌、一组普通/特殊对照、三种独立因果关系；固定/留出起点及最差窗口均测，一焦点重复可见只计一次。真不相容才可N/A，耗尽预算不能冒充不相容。

**最终测试**：种子/顺序/缓存清空/并发、负坐标跨界、资源双花/断流/表面破坏、角色重判、批准中断、旧世界隔离；高世界再测上下界及旧Y别名、section往返、交互/块实体、多人异高、保存重开和不匹配客户端拒绝。以未编排基线、固定模板对照及正式版作俯视/剖面/四向近远景/因果图/录像/方块抽样，查768周期、等角冰斗、同形峰齿、统一顶线、重复套餐与域边界，普通/特殊均盲审。固定硬件/JVM/视距/模组组合记录p50/p95/p99、等待、帧时间、tick、内存、网络及30分钟步行；阈值由H1–H3实测冻结，不虚构已通过。

## 2026-09-26 10:46：8192阶段包中间交付点与r17同包复验

**新增已授权交付顺序：先完成并验证8192承载层，将同一验证产物作为阶段测试包放入用户原有模组加载目录，通知包名、哈希和未完成范围，再继续裸岩开发供用户并行试玩。中间包不是第一阶段最终交付，不为部署节点提前打开准入闸门。当前仍是H1b验证中，尚未部署新包。**

- 只读核实目标目录为`C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/mods`，实例为Minecraft 26.2 / NeoForge 26.2.0.76。现役GeoLab为`geolab-0.3.4-playtest.2.jar`，SHA-256=`3410a24dfd3335fb7e1f44bce9746778854d4cbee9ec65d34fb0517b1e4ab71f`。部署时备份旧GeoLab，避免两个同mod-id的活动JAR；不修改用户存档。此刻没有复制、替换或禁用任何用户实例文件。
- r17冻结产品为`build/frozen/r17/geolab-0.3.5-playtest.1.jar`，SHA-256=`36737e28cb1328ff33fda713f75d54c9b6e77a34a66950b7373b7d14eff59ab0`；QA伴随包SHA-256=`ae2479da93a6cec8cf4ce9e28173f7162b1ab7f31e676b4b32183d74c73ce85c`。真实8192 ServerLevel fresh为775断言/206tick，reopen为537断言/88tick；两次Gradle均成功。日志为`build/tall-r17-aux-tcp-fresh.log`与`build/tall-r17-tcp-reopen-deny.log`，回执在`run-tall-world-probe/qa-evidence/r17/`。源码后续改变不得继承这些哈希的验证。
- 同批真实TCP五案（AGREED、BAD_PROTOCOL、BAD_FINGERPRINT、NO_CHANNEL、BAD_CHANNEL_VERSION）在fresh和reopen均成功，范围仅LOGIN/CONFIGURATION，最小无图形客户端未进入PLAY。产品单独加载、无QA伴随包时仍在ServerLevel启动前拒绝8192。注册表与已有存储、光照、位置codec等切片成功，不把这些切片重复计为新的整体验收。
- 新增辅助光源版本化完整XYZ NBT，并接真实变换后的manager二进制往返133断言；尚不是辅助光源区块卸载/磁盘重开/网络全链路验证。科学配方若重新打开尚未适配的原版aquifer会在创建前拒绝，当前仍不声称支持该算法。真实高Y方块拾取射线在4096/6142命中正确；这是CPU碰撞/拾取，不是GPU光线追踪证据。
- 普通旧世界测试脚本已固定为只stage冻结JAR，避免依赖jar任务重新打包导致跨阶段换包；严格逐格比较没有放宽。r17原版flat旧存档严格对照已成功：`build/ordinary-world-reopen-qa/legacy-20260926-104513-7a86f317/`，reopen为287断言。新增自然normal同基线A/B诊断位于`build/ordinary-world-reopen-qa/normal-ab-20260926-r17a/`，无GeoLab与有GeoLab重开后的3/3区块方块/生物群系/结构等稳定内容完全一致，其中同一块的水流在两支都相对baseline变化。但冻结不是严格同tick，流体排程剩余时间不同；回执明确`strict_unchanged_release_pass=false`，不能把它升级为全旧世界严格不变证明，亦不回填此前失败批次。
- 用户光影组合只读确认为Sodium `0.9.2+mc26.2`、Iris `1.11.4+mc26.2`和已选中的`PathMax 1.zip`。兼容目标保留；真实客户端PLAY、渲染/体素缓存、反射/GI及高Y交互仍待验证。不得以关闭光影为验收方案，也不得用CPU射线通过宣称光追通过。

下一步：补齐真实客户端PLAY、普通世界隔离、Biome温度高Y缓存及辅助光源生命周期，冻结新产物再闭合H1b；H2/H3、P0b生产接线、P1–P4和79组/G01–G06仍未交付。全量check旧进程失去handle且日志无成功结尾，不能登记为通过。

## 2026-09-25 用户进度检查点：r13通过、r15失败与当前方向

**仍在H1b承载层隔离验证，不是裸岩专题交付。** 本轮按用户要求核对进度、接收子任务并更新总账，没有启动新一轮Gradle、服务器或桌面测试。8192、约1格/模型米、约±3000万水平范围和科学新世界专用前提未变，正式8192入口保持关闭。P0a/P0b已有抽象合同与批准消费闸门，未接真实地貌采样和生产落块；H2、P1/H3、P2–P4及79组/G01–G06未完成。

### 已取得的增量证据

- r11容量探针实际成功，但成功marker未进入验收日志，Gradle总任务失败；改用logger后继续新批次，保留`build/tall-r11-fresh.log`，不重标旧批。
- r12/r13均完成隔离8192真实ServerLevel的fresh/reopen及产品独立拒绝。r13产品SHA-256为`75ca611187dca6fdd5bcc63bb6bcc06196edfa99a455f703f933b2a8070d0072`。`run-tall-world-probe/qa-evidence/r13/fresh.txt`为765断言/204tick，`reopen.txt`为533断言/89tick，包含高低边界样本、箱子/实体/POI/排程灯源及卸载、磁盘重载、重开光照；不证明客户端、科学地貌或性能。
- 512层原生section容量实测：空气4096字节、两种岩石1054208字节、129状态2168320字节、全局调色板4197888字节。后两项确实超过原版2MiB上限。现只对已协商科学PLAY放宽section缓冲到6MiB，负数/超限分配前拒绝；普通及CONFIGURATION不变，外层压缩8MiB不变，协议升为v2。`build/tall-v2-contract.log`定向合同测试整体通过。
- NeoForge splitter绕过原位置scope的路径已接入科学连接scope，补有效长度、累计8MiB/1024片限额、尾字节/terminal拒绝及清理。r14/r15的原生splitter嵌入式通道66断言、容量59断言通过，仍不等于真实TCP PLAY。

### 当前包及未通过项目

- 当前开发JAR为`build/libs/geolab-0.3.5-playtest.1.jar`，SHA-256为`c8a5138fff3d7149df4adba2425c358ed426936e1309836e0d8b346655d81cb1`。它包含后续加固，尚无本哈希完整fresh/reopen闭环，不能继承r13通过结论，不是最终包。
- r14真实TCP QA因连接时序失败；r15修正后进入LOGIN/CONFIGURATION，但最小客户端在Dedicated进程引用`LocalPlayer`导致`NoClassDefFoundError`，总任务失败。完整日志`build/tall-r14-tcp-fresh.log`、`build/tall-r15-tcp-fresh.log`保留。具体headless context修复已写入并独立编译，尚未复跑；即使通过，也只覆盖真实服务端LOGIN/CONFIGURATION和最小客户端，不证明图形客户端、PLAY、渲染或多人。
- 普通旧世界批次`build/ordinary-world-reopen-qa/legacy-20260925-233715-64dde7f0`的baseline复验273断言通过，加入当前产品后实际重开成功，但逐格比较失败：区块[1,0]内4格air变为下流水。存在排程流体推进证据，缺无模组重开A/B对照，不能归因或重标通过。新原版静态flat夹具已完成脚本/编译检查、尚未运行；其通过也仅补证静态平坦旧区块，不替代自然世界隔离。
- 只读审计新增源码风险：NeoForge辅助光源存档、Biome温度缓存仍用原版BlockPos-long；原版aquifer亦解码该格式高Y。尚未补最小运行复现。普通灯源通过不能替代辅助光源；当前科学配方`aquifers_enabled=false`，不证明启用后安全，P2不得无复核开启。

### 下一关口

先收敛网络、真实客户端/PLAY、旧世界隔离和上述科学路径风险的有界清单，再对冻结同哈希复验；不扩成任意第三方模组兼容工程。H1b闭合后进入H2负载成本，再做P1/H3的6–10公里米级谷系与规划合同接线，继而P2/P3内容链和P4的79组验收。当前没有可信的整体完成百分比，底层断言数不能折算成内容交付比例。

## 2026-09-25 23:04进度检查点：正式拒绝复测与剩余边界

在r10之后，仅传输探针的拒绝帧清理逻辑继续修改，重打包产品SHA-256变为`c4895752c7aa94becdd5ab2c7f40013b47cd3150e766f5251a578394bdcf40a3`。该包的`runTallRegistryProbe`日志有`GEOLAB_TALL_PIPELINE_PROBE_OK assertions=19`，作用域明确为变换后的嵌入式通道，`live_handshake=unverified`。随后主线程运行`runTallProductionDenyProbe`成功：只装产品JAR、不装QA伴随包时，科学预设在ServerLevel创建和level.dat写出前按预期拒绝。**该包没有继承下方r10的完整光照fresh/reopen验证；当前不存在最终同哈希发布闭环。**

进度仍为H1b隔离验证中；P0a/P0b已有抽象规划合同，未接真实地貌采样和生产落块。H2成本对照、H3米级谷系及P1–P4的79组/G01–G06验收未完成。下一批只补真实双端协商/不匹配拒绝、复杂section区块容量与普通旧世界隔离，再判定H1b能否关闭；不因切片通过开放正式8192入口。普通世界旧批次已有保存设置不变的局部回执，但产物哈希不同且该次Gradle总任务失败，不能作为当前包完整旧世界隔离通过。

容量探针新增于`src/test/java/com/geolab/worldgen/height/TallWorldChunkPacketCapacityProbe.java`，代理回报`compileTestJava`通过，但独立运行先后在FML Loader缺席及注册表未引导阶段失败，容量断言没有执行；没有512-section实测载荷大小或接收阈值通过证据。它目前是待接入正确游戏引导环境的测试源码，未改产品协议或读取上限。以上三项是下一批优先项，不代表九项H1b消费面只剩这三项；完整坐标、客户端视区/交互、多玩家及其余边界仍须逐项复核。本轮在进度报告检查点收束，不继续展开H2/H3或裸岩内容改造。

## 2026-09-25续批检查点：r10远端光照卸载、磁盘重载与重开

**H1b仍未放行，科学预设的产品8192创建入口保持关闭。** 本批先修正隔离QA探针与26.2 `ChunkPos`访问器不符的18处字段访问；`compileTallWorldQaJava verifyApprovedPlanProvider`成功，P0b见证身份合同31条断言通过。该合同只绑定被选候选/上下文/见证标识，不是从实际方块测得的地貌见证，也未接生产生成器。

- 全新隔离存档`geolab-tall-world-probe-20260925-r10`按fresh、reopen顺序运行`runTallWorldProbe`，两个Gradle任务均成功。回执为`run-tall-world-probe/qa-evidence/r10/fresh.txt`、`reopen.txt`，同一产品JAR SHA-256=`9d891dffb7b0695fe19c7d0288cf5e2079ca5d572471cdef057c556de2118298`，QA伴随JAR SHA-256=`9810ba1ee255b6c6774ebc0c3a26468efa966a9ca7d72a81229bb2f0396c7af5`；分别893断言/268 tick、531断言/88 tick。r9及更早回执不替代本批，后来改动产品或QA源码也不能继承此哈希验证。
- 远端`(64,64)`区块在两个阶段各出现2次卸载事件、2次`getChunkNow == null`、1次磁盘加载；新`LevelChunk`实例与`-2048/0/4096/6143`的光源和邻块传播一致。未改动的天空光取样轮廓在fresh、卸载重载、存档重开后均为`0,0,15,15`。三根未编辑自然柱的方块与高度图也在fresh/reopen一致。它证明的是小范围真实ServerLevel光照生命周期和存储切片，不是全图、多玩家或客户端渲染验证。
- fresh日志出现`Can't keep up!`及约241 tick落后；固定QA出生点、强制区块和少量自然柱不能证明性能、自然出生、米级科学山谷或玩家路线。客户端实际连接/不匹配拒绝、复杂材料区块传输、旧世界完整隔离及发布回归仍未通过。锁定26.2源码中的`ClientboundLevelChunkPacketData`客户端读取上限为2,097,152字节的section数组；512个高复杂度section有越界可能，须新增真实区块/合成调色板容量探针并核对完整包8 MiB保护，不能仅因单值空气/石头通过而提高限额或放行。

## 2026-09-25续批检查点：r7未编辑自然地形柱与重开

**仍在H1b隔离原型，正式8192准入关闭。** 此批产品JAR未改动，SHA-256仍为`ae5cd6822b0ba4e0326b20b9699f4a32776c38be1b5dfffac77e92e11195a1ef`；增加自然柱见证后，隔离QA伴随JAR变为`8ebb888eceb1af3cc0a477dc44978a62d752d4b0b7e23bd504d051d7cdbbaf2c`。r6伴随JAR回执不可冒充r7同包测试。

- `run-tall-world-probe/qa-evidence/r7/fresh.txt`及`reopen.txt`记录同一产品/QA哈希：全新科学预设8192隔离专服先创建、保存关闭，再打开同一存档；分别355断言/122 tick及283断言/61 tick，Gradle任务均成功退出。三个未由QA写入的自然柱`(8,4)/(24,4)/(-8,-12)`的`OCEAN_FLOOR`与`WORLD_SURFACE`均为`162/158/194`，柱顶下方为石、上方为空气；创建与重开读数完全一致。离线Anvil另核对`(8,4)`的Y=161石、Y=162空气。
- 上述是局部真实ServerLevel高度图、实际方块与保存重开烟雾测试。QA仍设置固定出生点和强制加载区块，三柱高度远低于米级高山目标；不能由它推断未编辑自然出生、6–10公里可走谷系、8192跨高差科学地貌、H2成本、真实客户端/握手或发布完成。`logs/latest.log`只保留最后的reopen，本批fresh依据独立回执及当次运行终态，不声称另有fresh日志。
- 独立普通世界身份/无标记旧存档合同42项断言，以及保存身份与客户端握手codec合同11项断言已有测试通过；两者尚非真实旧世界运行与双进程连接。正式九项能力仍未认证；P0b–P4、79组与G01–G06均未完成。

## 2026-09-25 20:08续批检查点：r6同包服务器、客户端类与正式拒绝

**当前仍是H1b隔离原型，不是第一阶段的可发布裸岩JAR。** 本批同一产品JAR的SHA-256为`ae5cd6822b0ba4e0326b20b9699f4a32776c38be1b5dfffac77e92e11195a1ef`，QA伴随JAR为`6f607688a9148ff15990fe02d75ef0ca7ffb835cdbb5b1271e543ad3cc3e2b42`。产品归档检查回执在`build/tall-archive-20260925-r18.json`，其`release_approved=false`且`runtime_verified=false`；不能用归档一致性替代发布验收。

- `build/tall-integration-20260925-r18.log`：真实注册、客户端分发类、Section/Heightmap、区块光照/天空光和传输类探针通过；客户端类探针明确没有创建游戏窗口或渲染世界。
- 同一哈希的真实8192隔离专服：r6新建在上述集成日志中返回`GEOLAB_TALL_WORLD_QA_OK phase=fresh assertions=333 server_ticks=109`；`build/tall-world-20260925-reopen-r6.log`返回`phase=reopen assertions=273 server_ticks=61`。三处水平位置和四个高度的12箱/12 POI、4个实体、计划刻执行和存档重开得到实际ServerLevel证据；四处AI重试hook是已变换方法实际调用，但完整寻路仍未验证。断言数不是独立能力数。
- 同一集成日志的正式入口反证只加载产品JAR，返回`GEOLAB_TALL_PRODUCT_DENY_OK`；不带QA伴随包时，九项未认证能力导致科学8192新世界在ServerLevel创建前拒绝，且没有写出`level.dat`。正式`contractOnly()`仍全false，未误把QA许可当生产放行。
- 固定QA出生点和强制区块**没有**证明自然出生或未编辑地形、真实客户端与双端握手、光层卸载重载、旧存档隔离、H2四类负载与H3米级谷路；P0b–P4、79组和G01–G06亦未完成。下一批须分别取证，任何代码变化都需要重新确定产物哈希，不沿用本批同包结论。

## 2026-09-25 19:55续批检查点：真实8192服务器保存重开与正式入口反证

**科学预设专用承载层已放在总计划最前，现继续执行H1b；没有放行正式8192入口，也没有宣称裸岩79组已交付。** 高度仍为`[-2048,6143]`，横纵约1格/模型米；没有缩水平边界、回退16米/格或使用传送维度拼接。以下r4是局部真实世界验收，不是整片地形或H2性能证据。

### 本批新增、已实际运行的证据

- **真实专用服务器**：独立`src/tallWorldQa`编译成测试伴随JAR，仅在工作区`run-tall-world-probe`的精确许可/世界名/配方/回环IP/随机端口条件下允许原型运行；没有修改`contractOnly()`九项false。该测试许可确实替代了两处生产准入判断，故不能反过来宣称生产准入已经通过。
- **r4同包创建/保存/关闭/重开成功**：`build/tall-world-20260925-fresh-r4.log`（329断言、115服务器tick、52秒Gradle任务）及`build/tall-world-20260925-reopen-r4.log`（264断言、62tick、20秒）。断言数包含等待区块进入实体tick状态的检查，不能拿它当独立功能数量。
- **产物身份**：上述两阶段产品SHA-256均为`984540f8b239861b62022c6a489ace842dcad3b58c7d95a97d650f921f4af81d`，测试伴随JAR均为`1ca94c22af39492d9173cd338489f185a57588e788eac99d02cc783eaa113679`。回执保存在`run-tall-world-probe/qa-evidence/r4/fresh.txt`与`reopen.txt`；后续代码/哈希变化不能借用这两份通过结论。
- **真实跨区块方块与块实体**：三个X/Z位置`(8,8)/(24,8)/(-8,-8)`、每处`Y=-2048/0/4096/6143`，共12个箱子，核验方块、块实体、自定义名字与首末槽独立数量；核验高处放置/破坏及上下界外写入拒绝。含负坐标和横向跨区块，不是覆盖±3000万边界的完整世界测试。
- **真实POI与计划刻**：12个堆肥桶POI和12条未到期计划刻在重开后保留；12盏无电源红石灯从亮变灭、对应计划刻被原生服务器调度消费，重开后先检查已灭状态再重新排程，非只做NBT编码往返。未证明通用红石系统或长时间AI行为全部正确。
- **真实实体生命周期**：4个无重力盔甲架实际加入世界、进入实体ticker和AABB查询；其中一个从低处移动到`(24.5,4096.25,12.5)`，旧区索引消失、新区索引唯一，保存重开后精确坐标、类型、名字与tick再次核验。不等于客户端实体同步或寻路验收。
- **生产入口独立反证**：子代理指出QA许可不能证明正式闸门。新增只加载产品JAR的`runTallProductionDenyProbe`，2026-09-25 19:50日志`build/tall-product-deny-20260925-r2.log`确认在真实专服创建链抛出`Scientific tall-world commit denied`，九项未认证能力齐列；要求退出码1、无QA伴随包、无服务启动和无`level.dat`。此测试产品哈希为`9f03f0523085f307c36fdd39452305670dfa7a0542f6dabce0932e9dad6674a6`，**不同于r4，不混称同包全回归**。
- **产品防测试许可泄漏**：`verify_candidate_jar.py`显式拒绝`com/geolab/qa/`类和QA mixin配置；13项单元测试通过（`build/tall-archive-guard-20260925-r1.log`），包括“错误内容同时混入编译输出与JAR”仍必须拒绝。这只证明归档检查，不证明游戏行为。

### 保留的失败与修正

- r2世界探针在区块尚未进入实体可见状态时立即按UUID查询，返回null；修正为等待原生`areEntitiesActuallyLoadedAndTicking`，有200tick失败上限，而非sleep或直接伪造实体索引。
- r3新增红石灯误占旧“已删除方块”断言坐标；修正为独立坐标。失败世界与日志均保留，没有删断言或重用旧成功日志。
- 首次编译受全局Gradle锁权限阻止，批准后编译成功但Gradle问题报告覆盖失败；后续明确关闭问题报告与配置缓存。无Java21导致客户端资源下载任务失败，服务器测试沿用已有资源并`-x downloadAssets`，运行JDK25；不是游戏版本故障。
- Python归档测试初次未进入断言，原因是沙箱临时目录权限；经批准原样重跑13项通过。生产拒绝测试首轮按预期退出1但Gradle将其判为任务失败，随后测试显式验退出码与准确拒绝信息，未全局忽略构建错误。

### 仍然不能放行

实际客户端窗口/渲染/交互、真实双端联网及不匹配客户端拒绝、完整光层卸载重载、自然地形完整见证、旧世界全面隔离、H2四类负载对照与H3自然路线均待验证。QA固定出生点且强制加载测试区块，不能用其运行时长、tick数或几个观察柱替代自然出生、步行体验、帧率和生成分位数。AI短寿命重试缓存正在补齐，修改后的产物必须重新跑同哈希类测试与服务器生命周期，再记一批证据。真实客户端操作前须另取明确范围内的桌面授权；本批未启动/操作用户桌面。

## 2026-09-25 19:04续批检查点：高度图、实体、天空光与客户端状态

本批仍是H1b切片实测，生产九项能力保持未认证、普通用户8192创建入口保持关闭。已确认“只有新建科学的区域地形启用”的前置仍在计划最前；没有改变79组、3:2或1米比例目标。

- 最新同包服务器/客户端类成功回执：`build/tall-integration-20260925-r12.log`，`BUILD SUCCESSFUL in 29s`，11任务（6执行/5最新）。SHA-256为`e0b0c5de7b7d1ea5263c229fd2c83453dc2a089d0902b07b9896a1a6859adfb6`。这是开发探针包，不是可发布或可8192试玩包。
- 新增真实`ProtoChunk`/`Heightmap`：18504断言；包含8192及普通384对照、全256列、顶部`firstAvailable=6144`哨兵、逐块修改/重扫、原生全图prime与raw编码回读。无需改变原生Heightmap位宽，它按实际高度分配；本测试不等于完整存档重载。
- 新增实体原生section索引：68断言；使用真实但未加入世界的Pig实例，覆盖Y=-2048/-1/0/255/256/4095/4096/6143、负水平坐标和接近±3000万边界、AABB查询、可见性、移除和手动换区。不是真实实体管理器tick/自动迁移/持久化验收。
- 新增真实箱子库存及计划刻：68断言；在独立压缩NBT文件关闭/重开后由原生工厂重建箱子，核验首末槽和不同高度的物品数量；原生计划刻去重、full XYZ codec、延时及顺序均验证。不是完整ServerLevel中的箱子交互/红石/运行tick证明。
- 寻路夹具移除Unsafe假Mob，改用普通QA ServerLevel创建但不spawn的真Mob；20项显式断言覆盖PathTypeCache、节点、Walk/Swim/Fly缓存及搜索结束后失效。碰撞源仍是人工源，不宣称真实AI寻路完成。后续还需隔离清理宿主PathTypeCache并复核短寿命AI重试缓存。
- 天空光从单石顶样点扩展为原版低处与科学高处平移4096格差分：1579断言，覆盖预置石顶、台阶、水、屋顶增删、小片顶盖及开孔、section间隙和关闭更新后的天空可见值。修正首次source传播的方向队列；下降源移除结束只结束移除阶段，不跳过上方补光；缺失光层应继续扫描而非误作结束。仍不是全高地形光照性能/完整光层卸载重载证明。
- 配置握手25断言：除真实handler/proxy上下文外，新增真实Connection+EmbeddedChannel时钟，9秒仍保持连接、10秒后无ACK关闭、及时ACK取消超时、断开清理。尚未进行真实双端连接握手/无mod客户端联网拒绝。
- 客户端类测试：全高容器115221断言，12800个条目对比普通600；位置状态25显式断言覆盖高Y及边界的预测查询、破坏进度迁移及句柄释放。ClientLevel是未执行构造器、仅初始化必要字段的夹具，不是实际客户端。r12预测恢复只能证明到原生sync调用前；后续已替换为记录接收器以避免把NullPointerException作为成功，但该更强版本尚待重跑。
- 实际保留失败：r8误用26.2不存在的`EntityType.PIG`（正确为`EntityTypes.PIG`）；r9测试修改人工源未清理宿主路径缓存；r10不存在的`Blocks.DIAMOND`；r11客户端测试保留4句柄仅释放1个却要求全空。均未通过删断言掩盖，修正并在r12回归。
- 后续未通过：r13新增POI夹具编译失败已修正；r14真实POI初次保存/重开和内存移除成功，但第二次重开出现已删除POI，当前在核对原生脏数据写回API。该失败不撤销r12特定旧哈希证据，也不能拿r12给后续代码背书。
- 条件风险审查：当前所有GeoLab群系`has_precipitation=false`，原生降水温度cache暂不可达；高世界noise禁用aquifer，原生水层packedY路径暂不可达。未来启用任一项须另验适配，不能宣称已经无损支持。AcquirePoi/Home/NearestBed/Bee短寿命重试cache仍存在跨4096格移动后的条件别名风险，待局部修复。
- 下一关：POI原生完整写回、客户端完整预测接收器、余下消费面及隔离完整8192 ServerLevel原型。QA实验许可与正式能力放行必须分离，不能因“只有测试才能取得证据”就把九项布尔值改为true。H2/H3/P1–P4及79组实体交付仍未完成。

所有启动限于工作区隔离QA实例，未打开用户游戏窗口、部署到用户实例或修改用户存档。`-x downloadAssets`仍明确跳过资源工具链，OSHI/Perflib/SystemReport及Gradle警告未被修复，不称日志零错误。本轮没有完整重跑耗时约41分钟的全部check；上次完整check只对上次哈希有效。

## 2026-09-25 18:26续批检查点：客户端容器与真实传输管线（历史批次）

本段只记录最新切片证据；8192创建仍关闭，第一阶段未交付。接续修复了pathfinding的错误`Inject`导入/重复签名/缺失哈希槽、传输探针泛型与异常声明、payload命名空间初始化错误，以及天空光Mixin错误shadow继承方法导致的真实启动失败。所有失败都保留在本批日志，未删测试或以旧包顶替。

- 客户端分发datagen实测通过六个关键类变换、普通预测四项检查；真实`RotatingSectionStorage`配无GPU的渲染值，在底/中/顶部相机和大正负水平坐标完成115221条寻址断言，8192容器12800项、普通容器600项。首次运行明确复现原版迭代器只遍历12799/12800；仅对本期精确section跨度修复末项漏遍历后通过。**不等于真实高客户端世界、GPU渲染、帧时间或内存成本已验收。** 日志`build/tall-client-20260925-r1.log`（失败）、`r2.log`（通过），通过JAR哈希`b55deac12b64933112b2396c465d7532891b18aeddc1ad040e649db80026d67e`。
- 科学配置任务现按服务器存档身份及实际主世界类型/噪声设置注册；普通世界不发科学offer，缺频道或身份/有效维度不符拒绝。服务端/客户端payload事件分开注册，客户端只验证本地支持的规范配方，不要求事先拥有该服务器存档；只有服务端收到ACK才完成配置任务。实际普通服务器listener保持零科学任务已经切片验证；真实科学服务器双端握手仍未验证。
- `build/tall-integration-20260925-r2.log`与`r3.log`：实际`PacketEncoder`输出经实际`PacketDecoder`往返高Y（完整动作帧16/12字节，位置部分12/8字节）；Connection实际channelActive/channelInactive绑定/清理共6项；配置handler与普通实际server/listener共14项（r3），含错误版本/指纹拒绝、客户端不调用server任务完成。代理context不是完整联网实测。section5406、身份30、碰撞21、位置codec67、方块光照16本批再通过。
- 天空光元数据与基类存储Mixin已拆分并成功实际变换；但屋顶fixture曾错误共享多区块source、错误使用local坐标更新world读，以及disabled-column断言位置并非“顶界以上”。**天空光本批仍失败，不能认证。** 正在以独立区块及明确遮挡值修正，而不是把`>0`充作遮挡正确。
- 网络实现参照NeoForge官方payload/configuration-tasks说明，并以本地锁定26.2.0.76源码/API为准；在线文档当前版本为26.1，不当作26.2实测。客户端资源仍未重新下载（运行命令保留`-x downloadAssets`），没有解决或宣称解决此前Java21资源工具链问题。
- 目前没有同哈希服务器+客户端+完整高世界存档回归；上述哈希均为开发切片产物，不是可交付第一阶段包。H2/H3、P0b生产消费接线、P1–P4及79组实体见证继续待完成。

## 2026-09-25 执行续批：存储、方块光照和位置codec切片实测

**状态仍为H1B_ENGINE_ADAPTER_PENDING。8192和约1格/模型米的目标未取消，没有缩水平边界、暗中缩尺或拼接维度；但当前产物仍不允许真正实例化8192世界。** 本节覆盖下面早期“仅注册/合同”的进度结论，不把局部通过提升为全高世界或79组裸岩交付完成。

### 本批已写入并取得的证据

| 切片 | 已验证 | 仍未证明 |
| --- | --- | --- |
| 最终维度准入 | 新增`MinecraftServer.createLevels`头部中央守卫，检查最终生效的所有LevelStem数值，而不只认预设名称；真实解码对象的高主世界、无资源ID的同值维度、仅高噪声、额外高维度四组均被拒。真实专服选择方法中科学预设被拒，normal/large_biomes/amplified三种普通预设的高度和生成器设置保持原样 | 未做客户端点击验收；四组旁路是最终注册表方法测试，不是四次高世界创建。高世界存档来源/配方元数据、未来获准重载上下文仍未接通，不能凭高元组反推用户授权 |
| section持久化 | 调用变换后的`SerializableChunkData.write/parse`和真实`RegionFileStorage`，写盘、关闭、重新打开；8192的512个方块section及上下2个光照halo，与普通世界24+2个section均无地址合并。5406条断言覆盖地址、NBT类型、方块调色板、光照字节、方块实体XYZ标签和首尾后处理数组 | 这是Anvil/序列化器切片，不是完整ServerLevel重开；方块实体只检查标签，未检查实例化、库存、tick、POI或玩家编辑保护。写入的光照字节不是光照计算证明 |
| 方块光照 | 三个Mixin接通科学专用的完整XYZ检查、源扫描、增减光传播和写时复制section存储；真实变换后的LevelLightEngine配人工LightChunkGetter通过16条断言：Y=0/4096独立点亮/熄灭，2047/2048跨界、石块遮光更新、上下建造边界及光照halo、普通高度原版路径对照 | 不是独立占位队列，但仍是隔离引擎夹具，未打开高ServerLevel；天空光未适配，完整区块生命周期、并发/卸载、保存重载及客户端回执未验，`lightingQueues`不能据此放行 |
| 方块位置codec | 实际FriendlyByteBuf静态/实例方法、BlockPos/GlobalPos流codec及BlockHitResult往返67条断言通过；显式科学scope为12字节XYZ，普通scope仍8字节；覆盖高Y、横向大坐标、嵌套、异常退出和另一线程不继承scope | 未接真实连接协商、包派发scope和不匹配客户端拒绝；并未证明所有网络消息及异步路径安全，不能把内存codec往返称为联网通过 |
| 测试判定与绑定 | `runTallRegistryProbe`必须同时取得各切片成功标记且无失败标记；运行中计算已加载JAR的SHA-256，构建任务核对当前JAR哈希，不能靠服务器正常退出冒充成功 | 这只绑定本批服务端/夹具产物，不构成最终同哈希的客户端、存档与内容验收 |

### 本批回执与失败记录

- `python -m unittest discover -s tools -p "test*.py" -v`：51项通过；其中界面/资源/准入源码合同15项通过。首次沙盒运行因临时目录`WinError 5`失败，按权限流程重跑通过，未删测试、未把权限失败写成逻辑通过。
- 隔离宿主仍是`run-tall-registry-probe`中的普通高度QA存档；测试只在该目录的新`qa-evidence/section-roundtrip-*`下写独立region文件，未打开用户存档。专服绑定`127.0.0.1`及随机端口，未打开游戏桌面窗口或连接客户端。
- section实测第一次因测试夹具的`postProcessingSections=null`触发`packOffsets`空指针；已按真实格式改为与高度一致的数组并加首尾检查。该次`runTallRegistryProbe`确实失败，证明新增日志判定没有被“服务器正常关闭”掩盖；修复后的同类实测通过。
- 独立光照试验的临时手工classpath缺少FMLLoader，不能执行NeoForge初始化；本批方块光照证据来自之后成功运行的真实打包JAR夹具，不来自这次未运行的独立试验。
- GPT-6 Sol独立只读复审未发现本批方块光照路径或标准服务端中央守卫的阻断性缺陷；仍要求追加`onLightUpdate`回调坐标、queued-section替换/卸载等生命周期回归。这是审查结论，不替代尚未运行的测试，也不覆盖天空光及其他H1b消费面。
- **完整Gradle回归本次已结束且退出码为0**：设置`GRADLE_USER_HOME=.gradle-local-4`后执行` .\gradlew.bat --no-daemon --no-configuration-cache --no-problems-report check runTallRegistryProbe -x downloadAssets --console=plain`，回执为`BUILD SUCCESSFUL in 41m 34s`、`104 actionable tasks: 98 executed, 6 up-to-date`。这是当前任务图的完整check加打包JAR探针，不是104组地貌验收，也不是所有任务强制重跑；`downloadAssets`被显式跳过，未证明客户端资源/工具链已经修复。本次P0b输出为`APPROVED_PLAN_PROVIDER_TEST_OK assertions=27`，不用下方历史20断言或98任务回执给新增代码背书。
- **末次真实探针时间为2026-09-25 17:03:23（Asia/Shanghai）**：八个成功标记齐全，没有`GEOLAB_TALL_REGISTRY_PROBE_FAILED`；包括section 5406断言、位置codec 67断言、方块光照16断言、最终维度四种拒绝场景和三种普通专服预设对照。`admission=closed`、`transport_scope=closed`，`sky_light/live_world/live_handshake`仍明确未验证；服务器保存普通高度QA宿主并正常关闭。
- **同版绑定**：构建JAR、隔离宿主实际加载JAR及运行内记录的SHA-256均为`758C6CE1EFFAAEFC1A0F5B3824A910127CDD01D56AEFC28196FC92F5D39D54CC`。末次`tools/verify_candidate_jar.py`通过当前编译类逐字节比对，包大小1,021,939字节，494个class、31个JSON资源；该工具的`runtime_verified=false`仅表示它自身只检查归档结构，不覆盖上面的运行证据，`release_approved=false`保持不变。
- **可回读证据**：原始完整构建日志为[daemon-23756.out.log](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/.gradle-local-4/daemon/9.2.1/daemon-23756.out.log)；已将本次[Gradle日志快照](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/run-tall-registry-probe/qa-evidence/20260925-170323-full-check/gradle-daemon-23756.log)和[服务器日志快照](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/run-tall-registry-probe/qa-evidence/20260925-170323-full-check/server-latest.log)复制归档，并验证副本与源文件哈希一致。本次Anvil证据目录为`run-tall-registry-probe/qa-evidence/section-roundtrip-7345035241531334970`；`logs/latest.log`已经被本次启动覆盖，下方15:38:53的同名链接不再指向那次历史日志。
- 日志仍有Windows OSHI/WMI/Perflib、SystemReport及Gradle弃用等警告/错误；不能概括为“运行日志零错误”，本批没有修复系统计数器，也不能把这次普通QA宿主的运行耗时当成H2性能验收。复审另已收紧前置说明：原版高度旧存档不迁移是隔离要求，已有8192存档仍拒绝加载，未匹配客户端的连接级拒绝仍待实现和实测。

### 不越过的后续关口

1. 先完成天空光完整位置链、其余高位置消费者、连接级协议/元数据、客户端视区、完整高世界区块/实体/POI重载及普通旧世界隔离。`contractOnly()`依然九项全false，中央守卫也明确拒绝未获准的高维度实例化。
2. 然后才进入H2的6144/8192真实成本对照和H3米级谷系；尚未冻结自然山高、规划域或性能阈值，不把本批微型夹具速度当作8192世界性能。
3. P0b合同仍未接全生成器/表面/水雪/材料/目录/区块提交；P1–P4和79组实体见证仍未交付。科学约束、3:2封闭核算、反模板、玩家可探索性及候选不升档均不改变。

## 2026-09-25 较早检查点：注册运行已证，8192准入仍关闭

> **以下为历史批次**：本节中的“当前”“尚未完成”、20断言、98任务及旧JAR哈希均只描述该批次；新的存储/光照/codec证据和104任务回执以上方执行续批为准，不回写历史结论。

**“科学的区域地形”已作为计划和创建链的前置条件；实现已经推进到合同、准入防护、受限适配原型及隔离服务器注册验证。8192候选没有取消或缩尺，但H1b未通过，正常创建入口仍拒绝8192。尚未创建并验收真实8192世界，不能称为可玩版本、完整裸岩专题或最终发布包。** 本节覆盖下方同日较早检查点的进度结论；历史失败和阻断证据保留，不倒填为通过。

### 已完成项与证据等级

| 项目 | 已保存的实现及已取得证据 | 证据不覆盖的范围 |
| --- | --- | --- |
| 科学预设前置与准入 | 代码中以`geolab:scientific_region_terrain`识别新建请求；客户端直接创建及服务端新建都有防护，`TallWorldCapabilities.contractOnly()`九项能力仍全为false。客户端又增加`recreated`与Overworld科学维度/噪声身份识别，避免复制/重建时预设退化成普通名称绕过；已编译及源码回读 | 未取得客户端点击、复制/重建和返回界面的实际操作回执；服务端普通启动不等于科学预设拒绝分支已执行。外部数据包/第三方直造维度与完整旧世界隔离仍须闭合 |
| P0b批准边界 | `ApprovedPlan`重新核验有限求解结果并冻结候选、合同/配方指纹、依赖及见证摘要；`ApprovedPlanProvider`区分APPROVED、NOT_READY、FAILED、FINGERPRINT_MISMATCH等状态。完整check中有`APPROVED_PLAN_PROVIDER_TEST_OK assertions=20` | 尚未接入密度、表面、材料、水雪、目录或区块提交；见证摘要不是已经观察到的实体地貌。不能宣称生产链已全数禁止旧site/occupancy回退或已实现玩家编辑保护、断点续做 |
| section与位置原型 | `SerializableChunkDataTallSectionMixin`接入科学候选高度的int section Y读写；`FriendlyByteBufTallPositionMixin`只在显式`TallWorldTransportScope`中使用12字节XYZ。后续定向回归有`TallWorldSectionNbtTest assertions=21`与`TallWorldTransportScopeTest passed` | 仍是候选高度/作用域适配；真实完整区块、块实体、光照halo、POI保存重开与连接握手未验证，不能仅凭Mixin存在或字段测试宣称无损兼容 |
| 当前任务图完整check | 前序命令`.\gradlew.bat --no-daemon --no-problems-report check`取得`BUILD SUCCESSFUL in 10m 41s`、`98 actionable tasks: 95 executed, 3 up-to-date`；本次已回读daemon记录，包含P0b、高世界合同及既有生成逻辑回归 | 98是任务数，不是98套独立测试或79组地貌交付。该次记录没有section/传输测试的输出，二者以之后的定向回执单列；复制/重建补丁及后续变更不能自动继承此前全量回执，更不是同一JAR的服务器/客户端/存档最终验收 |
| 打包JAR真实隔离注册探针 | `runTallRegistryProbe`中`GEOLAB_TALL_REGISTRY_PROBE_OK`读取到维度和噪声均为`min=-2048,height=8192`；`GEOLAB_TALL_MIXIN_PROBE_OK`确认`SerializableChunkData`类已加载及变换后的服务器启动达到探针，`admission=closed`、`transport_scope=closed`。服务器正常保存QA世界并关闭，Gradle返回成功 | 实际创建的是普通高度QA世界，**没有打开8192世界**；只证明指定资源注册/解码、相关服务器类加载和该隔离启动链。未证明方块、光照、交互、协议、渲染或8192保存重载可用，也未运行客户端 |

### 可回读证据与测试环境

- 完整check记录：[daemon-31004.out.log](C:/Users/aaabb/.gradle/daemon/9.2.1/daemon-31004.out.log)，2026-09-25；P0b通过标记、合同标记及最终98任务成功回执已回读。后续高世界定向记录：[daemon-56260.out.log](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/.gradle-local-4/daemon/9.2.1/daemon-56260.out.log)，包含section 21断言、传输scope通过，以及仍报告阻断的原版类诊断。纯类探针的`NOT_RUN`仅指其自身未bootstrap的codec项，不推翻下述真实注册成功。
- 真实探针日志：[run-tall-registry-probe/logs/latest.log](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/run-tall-registry-probe/logs/latest.log)，成功标记时间2026-09-25 15:38:53；QA世界`geolab-tall-registry-probe-20260925-r4`，`level-type=minecraft:normal`。探针源码也断言所有实际运行维度都不是8192；没有以用户存档进行验证。
- 本次回读时，探针加载的`geolab-0.3.5-playtest.1.jar`与`build/libs`同名包SHA-256均为`A5DD0BE41B4B9B0C3B8372D5DD9EEB179A5076A555E0B3C6B8EE04B038D8B0BF`。此哈希只绑定这次注册探针产物，不给后续源码改动、旧专项日志或最终发布背书；文件名中的playtest不表示8192试玩许可。
- 成功命令为`$env:GRADLE_USER_HOME=".gradle-local-4"`后执行`.\gradlew.bat --no-daemon --no-configuration-cache --no-problems-report runTallRegistryProbe -x downloadAssets --console=plain`。此前`downloadAssets`因未解析到Java 21工具链失败；隔离服务端探针跳过资源下载后成功，游戏/加载器仍为MC26.2、NeoForge26.2.0.76、Java25。不能把此跳过方式宣称为客户端资源或工具链问题已解决。
- 日志仍含Windows OSHI/WMI/Perflib错误、SystemReport空值警告及离线QA服务器提示；游戏随后完成探针与保存。不得写成“启动日志无错误”，本轮未修复系统计数器。真实探针为服务器证据，不是性能验收。

### 当前未完成、因此继续关闭闸门

1. **完整位置键与光照**：原版`BlockPos.asLong`使同XZ的Y=0/4096别名；真实`LightEngine.blockNodesToCheck`反例仍只得到1个键。必须闭合方块光/天空光的节点、增减光队列、源索引和传播全链，而非只改单个入口；点亮、熄灭、跨区块、保存重载及客户端接收尚无通过证据。
2. **真实存档与网络**：完整高section/块实体/光照halo写入再载、连接能力协商、所有位置包/交互与不匹配客户端拒绝仍未完成。现有显式作用域不是实际连接身份；候选高度判定也不等于完整世界格式身份。
3. **其余H1b消费面**：碰撞/射线、实体/寻路/POI、缓存、客户端全高条目和旧世界隔离仍待逐面回归。GeoLab自身`-64..320`、270、1024及固定基岩等旧高度假设仍需按新配方参数化，不能全局替换并破坏普通路径。
4. **后续阶段**：H2的6144/8192真实负载和性能对照、H3的真实米级谷系及6–10公里步行验证、本期自然高度/核算域冻结、P1–P4实体内容与79组最终同哈希服务器/客户端/存档回归均未完成。P0b合同可继续先行，不因此允许生产落块。

本检查点仅作证据回读和文档登记；未在登记过程中运行游戏、重新构建、部署包、开启8192或修改用户存档。任何后续放行必须补充新的同版运行回执，而不是修改上述未认证布尔值代替测试。

## 2026-09-25 续接前检查点：创建准入与真实引擎阻断（历史批次）

> 下列“尚未经过真实客户端/服务器加载”“不是全量check”“运行codec NOT_RUN”“目前没有运行世界”等说明是该批次当时的证据边界；当前已有全量check与**普通高度QA世界内的真实注册探针**，但仍无真实8192世界或客户端验收。当前判断以上一节为准。

**结论：计划已前置并开始执行；当前是H1a合同与H1b准入防护已落地，H1b完整引擎改造未完成。8192仍不可创建为已验收世界，P1–P4未开始本轮生产落块。** 下方同日旧记录中的较小断言数、构建报告失败和“H1未实施”只描述当时状态。

### 本批实际变更

1. 发现仅在`ScientificTerrainPresetScreen.applyProfile`拒绝提交不能挡住“不打开编辑器，直接创建”。已添加客户端`CreateWorldScreenTallWorldGateMixin`，在实际`onCreate`头部读取当前选中预设，未放行则取消创建并显示可返回提示；Done/Escape正常返回，不锁住界面、不暗换普通预设。科学预设标签与旧资源保留。
2. 添加服务端专用`DedicatedScientificWorldCreationMixin`，在`DedicatedServerProperties$WorldDimensionData.create`解析科学预设前拒绝新世界创建。源码确认`Main`读取已有世界数据时不走该分支；未添加旧世界迁移、general codec拦截或全局BlockPos改义。**两处Mixin已编译和按目标源码复核，尚未经过真实客户端/服务器加载，不能将静态路径分析写成运行验证。** 外部数据包、第三方直造维度等旁路仍须在后续维度/存档身份准入闭合。
3. 去掉生产代码的无证据`TallWorldCapabilities.verified()`全真工厂；全真只留在测试夹具。逐一缺少任一九项能力及空报告都必须拒绝；同一个预设ID下的不同容量/自然包络不能借用当前候选的准入报告（明确`recipe_mismatch`）。6144比较仍只属隔离实验，不因此获得正式创建权限。当前入口始终`contractOnly()`；布尔清单不是证据文件或真实运行认证。
4. 元数据加版本/指纹/预设/高度匹配、截断/尾字节拒绝与整数溢出保护。通用`read(DataInput)`保留后续字段；严格`decode`才要求帧结束。这仍非Minecraft的NBT存档接线。
5. 明确方块section为`-128..383`、512层；光照另有`-129`/`384`两层halo，共514层，不能当非法存档丢弃，也不能当建造空间开放。真实Minecraft `LevelLightEngine`区间方法与本地合同独立核对；没有宣称光照传播已修好。
6. 新增可重跑H0清点器，读取依赖源码JAR而不修改它；当前18项证据锚全部命中，7055个Java文件中找到316条启发式候选（99文件）。**候选不是316个已确认缺陷，尤其BlockPos-long、SectionPos-long和未知实例asLong必须区分；H0全消费面闭合仍未完成。**

### 验证回执及界限

- `compileJava`、`compileTestJava`、`testClasses`和`jar`完成；七组高世界定向任务通过：Contract 14、PositionCodec 12、RecipeGate 7、EngineGate 134、EngineAdapter 10、Admission 38、SectionBounds 15，共230条合同/算术断言。不是全量`check`或79组验收。
- 真实类探针`probeTallWorldMinecraft`完成22条诊断断言，输出`H1B_ENGINE_ADAPTER_PENDING blockers=3`：实际`BlockPos`高Y别名；实际`FriendlyByteBuf`将Y=4096往返为0；NBT byte section383往返为127，而int保持383。NBT测试为字段流序列化，`SerializableChunkData`具体使用byte由源码佐证，**不是完整区块保存重载**。SectionPos的大坐标/高section往返及实际光照halo区间核对通过。
- 探针初次直接调用`NoiseSettings.CODEC`因缺少NeoForge bootstrap失败；现将该项明确标记`NOT_RUN`并保留源码阻断证据，不用初始化异常冒充高度测试。另修正了LightChunkGetter测试夹具返回类型后复跑成功。没有启动游戏、读取或迁移用户存档，也没有把纯接口/代理算成碰撞或光照传播实测。
- 新增聚焦探针TallWorldLightQueueCollisionProbe并运行probeTallWorldLightQueue：直接实例化目标版本BlockLightEngine(null)，向真实LightEngine.blockNodesToCheck提交Y=0与Y=4096，集合大小为1；相邻Y=0/1保持大小2；SectionPos自身可区分section Y=0/256，但SectionPos.blockToSection无法恢复已由BlockPos.asLong丢失的块Y。输出H1B_ENGINE_ADAPTER_PENDING blockers=1 assertions=4。这确认光照队列是新增的真实阻断点，未修改光照引擎、未放行8192。
- Python工具目录全套46项测试通过，其中创建入口/资源合同10项、清点器自身测试4项。清点报告无锚点漂移；仍须人工逐候选复核和运行闭合。产物校验确认452个主类逐字节等于本次编译结果、29个JSON可解析、无重复项/打入Minecraft类；另外复核两处新Mixin和相关五份资源确已入包。36个本批文本文件UTF-8、尾随空白及冲突标记检查无异常。
- Gradle初次因用户缓存权限失败，获授权重跑后编译/测试运行成功但HTML问题报告重名；最终用`--no-problems-report`只关闭该报告输出，构建返回0。未删除外部缓存锁、未更换MC/Java/加载器；不是跳过失败测试。
- 源JAR SHA-256：`b1951108d15e85514d5e76cd5f97c5690adbb29ed32f2f05a587f97b9b416e29`；归一化Java源码指纹`5f2a158b5a580ea515bad3dfc5b1e501bfcd5c8c8e7a3c0824f41cce89778521`。本批最终构建JAR SHA-256：`84ca677f872e6310a44b9eb886d334011ec41cf3cfdd7879be1d2c5ae38f6e13`，仅本地开发包，**未部署/发布，未完成同哈希服务器+客户端+存档回归**。
- 构建证据：[本批日志](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/build/reports/tall-world/gradle-validation.txt)；[消费面清点JSON](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/build/reports/tall-world/consumer-audit.json)；[Python回归](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/build/reports/tall-world/python-validation.txt)；[产物一致性](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/build/reports/tall-world/artifact-validation.json)。项目在父Git仓库仍整体未跟踪，普通`git diff --check`没有覆盖这些新文件，不以空输出证明全部文件通过。

### H1b仍需闭合的消费面—证据矩阵

| 能力组 | 本批证据 | 仍缺的真实引擎接线与验收 |
| --- | --- | --- |
| 完整方块坐标 | GeoBlockKey合同；BlockPos真实别名反例 | 光照、碰撞/射线、实体/寻路/POI、结构种子及所有缓存中的方块long逐一改为无损路径；不能全球借X/Z位 |
| 宽位置网络 | 12字节合同；FriendlyByteBuf真实错误往返 | 每种方块位置包/交互/预测接线、连接握手及不匹配拒绝，双方同配方/协议 |
| 宽section存档 | int合同与NBT字段反例；实块/光照halo分开 | SerializableChunkData版本化int Y、完整区块/块实体/光照/POI存档、损坏与旧格式拒绝 |
| 维度/噪声边界 | 源码4064/2032限制；运行codec明确NOT_RUN | 科学新世界专用合法类型、噪声与高度消费者；普通及旧维度codec语义保持 |
| 光照 | block-node源码路径、实际514层halo区间 | 宽方块队列、上下边界与跨区块传播，保存/传输/重载 |
| 碰撞/射线 | BlockGetter/Entity visited键源码 | 高低同XZ交互、实体穿越、碰撞去重与射线、寻路完整测例 |
| 客户端视区/渲染 | 全高RotatingSectionStorage及预测/渲染方块键源码 | 真实客户端渲染/预测、等待与帧时间；不能用section键够宽替代这些证据 |
| 保存重载 | 元数据匹配/损坏拒绝纯测试 | 全世界保存重开、块实体/玩家编辑、跨Y多人；目前没有运行世界 |
| 旧世界隔离 | 新建专用准入、旧资源保留、Main读取分支静态证据 | 普通/旧存档副本回归、不匹配客户端拒绝，禁止加载用户旧实例进行实验 |

区块网络本身还存在2MiB未压缩buffer读取上限，客户端/生成有全高循环；先测真实负载，不能简单删除保护或把空气测试当H2。接下来仍做H1b逐消费面适配与隔离实测；只有其通过再进入H2/H3，不绕过本关拼装裸岩内容。

## 2026-09-25 高世界承载层前置：科学区域地形专用（已批准，实施中）

用户批准将“科学的区域地形”作为高世界承载层的唯一启用前提，并把它放在山峰更新第一阶段的所有内容链之前。这里的“启用”不是把普通世界的原版高度全局改写，而是：只有创建世界时选择 GeoLab 的科学区域地形预设，才允许读取带版本指纹的高世界配方；普通预设、旧世界和不匹配客户端继续走原语义，或在进入前被拒绝。

### 本次执行顺序

1. **H0/H1a：承载契约与消费面**：固定 `Y=-2048..6143`、约一格一模型米、自然包络约 `-1500..+4000` 的候选值；建立科学预设专用的高度配方、无损扩展位置键、版本化能力标记和失败即阻断规则。先覆盖负/正高程、旧12位位置别名、section 索引和配方指纹回归。
2. **H1b：隔离运行原型**：只有 H1a 的契约测试通过后，才接维度/噪声、section 存档、区块网络、光照、区块加载和客户端渲染。原版 `BlockPos` 的单 `long`、section `byte` 或高Y传送成功均不得作为放行证据。
3. **H2：真实负载对照**：对 8192 与条件性 6144 进行实岩、空气、深水、多材料、保存重载、联机和远近景测试。性能不达标时停在关口，不自动缩尺、不缩水平边界、不把多个维度拼成同一世界。
4. **通过 H1/H2 后**，才冻结 H3 米级谷系和 P0b–P4 裸岩内容；79/9/3 范围、3:2 编排和 G01–G06 仍以[设计09](../design/09-BARE-ROCK-SCOPE-AND-HEIGHT.md)为准。

### 已实施与未宣称

- 已实施：本节计划前置记录；新增承载契约与纯逻辑回归夹具；科学预设的选择身份作为高世界能力的前置条件；H1a 第一批无损坐标边界已落地为 `GeoBlockKey`、固定 12 字节位置编码和版本化配方握手，并通过独立回归（`TALL_WORLD_CONTRACT_OK`、`TALL_WORLD_POSITION_CODEC_OK`）。这批代码只建立后续引擎适配的边界，不替代 Minecraft 的网络、存档或渲染实现。
- 未宣称：8192 已在 Minecraft 运行、完整引擎位置键已替换、客户端/服务端协议已兼容、旧世界已迁移或 H1/H2 已通过。
- 失败策略：任一关键消费者不能无损闭合时，记录具体证据并停在对应关口；不得回落到16米/格、暗改水平边界或仅凭传送/截图宣布成功。

### H1a 本轮执行记录（2026-09-25）

- `TallWorldSpec` 已固定科学区域地形配方身份、`Y=-2048..6143`、自然包络 `-1500..+4000`、顶部建造余量 `2143` 和稳定 SHA-256 指纹；构造器会拒绝普通预设和越界自然包络。
- `GeoBlockKey` 与 `TallWorldPositionCodec` 保留完整 `int x/y/z`，并明确不提供原版 `BlockPos.asLong()` 旁路；测试覆盖 `Y=0/4096/6143/-2048` 及约 `±3,000万` 横向坐标。
- `TallWorldHandshake` 要求双方同时匹配协议版本和配方指纹；不匹配必须拒绝进入高世界。当前它仍是 H1a 合同，尚未接入 `FriendlyByteBuf` 或登录握手。
- `TallWorldCapabilities`、`TallWorldEngineGate`、`TallWorldWorldMetadata` 和 `TallWorldSectionBounds` 已加入 H1b 的保守闸门：没有完整方块坐标、宽位置网络、宽 section 存档、维度边界、光照、碰撞/射线、客户端视区、保存重载和旧世界隔离证据时，配方只能保持 `H1B_ENGINE_ADAPTER_PENDING`，不能打开8192运行世界。元数据使用配方指纹和 `int` 高度字段，拒绝把旧世界当作迁移成功。
- 真实 Gradle 编译已完成 `compileJava`、`compileTestJava` 和 `testClasses`，`verifyTallWorldContract` 已执行通过；构建末端的问题报告文件发生本地缓存重名，完整 `check` 仍待重新取证。

### H1b 适配边界执行记录（2026-09-25）

- 已实施：新增 `TallWorldPositionAdapter`、`TallWorldSectionStorageAdapter` 和 `TallWorldEngineAdapter` 三个无 Minecraft 依赖的最小边界。位置适配器只暴露完整 `GeoBlockKey` 和固定宽度编码；section 适配器用 `int sectionY` 并拒绝 `-129/384` 越界值；引擎适配器统一能力报告、握手和 `TallWorldEngineGate` 入场判断。
- 已实施：新增 `TallWorldEngineAdapterTest` 内存夹具，覆盖 `Y=0/4096` 不冲突、section `-128/0/383` 往返、越界拒绝、默认夹具不能绕过真实引擎闸门、显式 `verified()` 才能放行以及旧世界隔离。
- 已验证：`compileJava`、`compileTestJava`、`testClasses` 以及 `verifyTallWorldContract`、`verifyTallWorldPositionCodec`、`verifyTallWorldRecipeGate`、`verifyTallWorldEngineGate`、`verifyTallWorldEngineAdapter` 全部通过；新增夹具输出 `TALL_WORLD_ENGINE_ADAPTER_OK assertions=10`。
- 未实施/未宣称：没有注册全局高世界 Mixin，也没有替换 `BlockPos`、`FriendlyByteBuf`、`SerializableChunkData`、`DimensionType`、光照、碰撞、视区或真实客户端/服务端链路。上述纯 Java 夹具不是 Minecraft 8192 运行成功证据；H1b 真实适配仍保持阻断。

### H1b 本轮执行增量（2026-09-25）

- 已实施：真实引擎尚未提供全部能力证明，因此新增的 `TallWorldEngineGate` 默认关闭运行放行；科学区域地形界面现在会记录明确的 `H1B_ENGINE_ADAPTER_PENDING` 状态，而不是把 H1a 配方误报为8192已启用。
- 已实施：`TallWorldWorldMetadata` 为新科学世界定义版本、预设身份、配方指纹、`minY` 和 `height` 的保存级身份；`TallWorldSectionBounds` 固定 `Y=-2048..6143` 对应 section `-128..383`、共512层的算术合同。
- 已验证：`TALL_WORLD_ENGINE_GATE_OK assertions=9`；本次 Gradle 已重新完成 `compileJava`、`compileTestJava`、`testClasses` 以及该门控测试。Gradle 最后仍因已存在的 `build/reports/problems/problems-report.html` 无法覆盖而失败，这不是编译或测试断言失败。
- 尚未实施：这些类没有冒充 `BlockPos`、`FriendlyByteBuf`、`SerializableChunkData`、`DimensionType`、光照或客户端渲染的替换；H1b 真实适配仍是阻断项。

### H1b 前置条件的提交闸门（2026-09-25）

- 已实施：新增 `TallWorldAdmission`，把“科学预设拥有高世界配方”和“当前可以把配方提交给真实世界创建链”分成两个问题。只有九项 H1b 能力全部有证据，`canCommit` 才返回真；普通预设、旧世界、缺失能力和不匹配配方均拒绝。
- 已实施：`ScientificTerrainPresetScreen` 在写入 `updateDimensions` 前调用提交闸门。当前使用 `TallWorldCapabilities.contractOnly()`，因此界面会显示 `H1B_ENGINE_ADAPTER_PENDING` 并阻止把旧高度生成器伪装成8192世界；这不是高世界已经可用的证明，而是防误启用行为。
- 已实施：九项能力改为有稳定ID的枚举清单，`TallWorldAdmissionTest` 覆盖普通世界、旧世界、合同层不足和完整证据四种路径；`tools/test_integrated_profile_ui.py` 增加源码级提交闸门检查。
- 尚未实施：科学预设资源仍使用 `minecraft:overworld` 和原版高度维度类型。只有真实适配替换并通过 H1b/H2 后，才允许把资源接到新的高世界维度实现；本轮没有把JSON改成8192来制造“已完成”假象。

### H1a 尚未闭合的实际消费面

下列路径仍是阻断项，不能因为纯逻辑合同通过而放行 H1b：`BlockPos`/`FriendlyByteBuf` 的全局位置包、`SerializableChunkData` 的 section `Y` 字段、`DimensionType`/noise codec、光照中的 block-node 队列、碰撞/射线去重、客户端预测与渲染缓存、区块保存重载和全高 ViewArea。它们必须逐项有真实 26.2 运行证据；在此之前科学预设只记录“准备使用高世界配方”，不注册 8192 维度。

## 2026-09-25 H0高度承载复核：当前平台不放行8192（H1未实施）

**结论与范围：**目标版本仍为MC26.2/NeoForge26.2.0.76。H0清点了当前平台的关键高度消费者与GeoLab源码；高世界尚无隔离实例、维度类型、世界配方、扩展位置表示、存档/协议补丁或创建入口。当前原版机制下8192跨度不能通过维度/噪声codec，且高Y在位置网络和section存档中有可复现别名。此处是对**未改造平台**的阻断，不是完整H1工程试验后得出的“8192原理上不可行”。按批准的关口规则，不继续注册8192世界，不以仅改JSON、传送或抽象候选求解器跳关。

**本地依赖源码直接证据（源JAR为`build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`，非外部版本推测）：**

| 消费面 | 位置和读到的行为 | H1必须闭合的事项 |
| --- | --- | --- |
| 维度及噪声codec | `DimensionType.java:47-51,65-78,91-93`从`BlockPos.PACKED_Y_LENGTH`派生`Y_SIZE=4064`、排他顶界2032；`NoiseSettings.java:12-34`复用此范围 | 版本化配方只在完整平台就绪后解码/注册；同时核对logical height和边界，不只绕过校验 |
| 全局方块键与邻接 | `BlockPos.java:48-56,70-83,106-115,494-497`为X26/Y12/Z26，同一long用于offset及遍历去重 | 保留约±3000万X/Z时无法无损塞入同一64位键；须调查并替换所有高Y语义的long键，旧范围的原版/旧世界不能变义 |
| 位置网络与玩家交互 | `FriendlyByteBuf.java:383-397,417-425,622-640`的BlockPos使用同一long，连带GlobalPos和BlockHitResult | 协议明确版本/能力，客户端不匹配时拒绝加入；包括交互和跨维位置往返，而非只测聊天传送 |
| section存档 | `SerializableChunkData.java:188-192,499-502`读写`Y`为有符号byte | 新世界版本化宽Y持久化、读取、旧格式识别及旧世界隔离；不能写高section后按别的Y读回 |
| 区块内存及网络 | `ChunkAccess.java:97-116`为每列预配全高section；`ClientboundLevelChunkPacketData.java:51-87`遍历所有section，接收缓冲上限2097152字节 | 完整区块及方块实体保存/重开、发送/接收、大小与负载对照；不能武断删除保护 |
| 生成、光照与高度图 | `NoiseBasedChunkGenerator.java:349-363,392-435`按全高填充；`LevelLightEngine.java:157-166`带上下halo；`Heightmap.java:38-40`按高度算位宽 | 深岩、空气、深水、多材料、跨界光照/高度图真实负载与边界往返 |
| 客户端全高条目 | `LevelRenderer.java:897-904`建立ViewArea；`ViewArea.java:35-37`与`RotatingSectionStorage.java:24-38`按视距面积乘全高section建条目 | 实机远近景、帧时间/内存/上传与两个高度玩家并发；需要实测后才决定稀疏竖向工程 |
| 项目自身 | `FiveScaleAtlas.WORLD_LIMIT=29_999_984`；`ScientificTerrainV3.java:384`在270以上软封顶；`FinalSolidSurface.java:15`拒绝超过1024的差；`AlpineSurfaceFeature.java:33`基岩Y=-64；旧noise settings仍为-64/384/-54 | 新配方必须独立参数化并逐条复核，不改变旧V3配方/存档的生成语义 |

**GeoLab进一步搜索（只读，尚非封闭清单）：**`AccommodationFill`、`FractureAperturePlan`、`GlacialBedHistory`、`InheritedSpurPlan`、`LakeIcePlan`、`LateralMorainePlacement`、`MaterialExposure`、`MoraineHistory/Observation/Remnants`、`Overdeepening`、`PeakCrown`、`RelictTongue`、`ResidualRidgeNetwork`、`ShoulderCollapse`、`SpurDissection`、`StaticSnowPlan`、`TalusAccumulation`、`TillCover/Observation`、`TruncatedSpur`、`ValleyLongProfile`等多处因果支持域仍写死`-64..320`。`TargetTerrainValidation`、`GeoLabCommands`使用当前维度高度，另需查上下界包含/排他约定。固定支持域会让高海拔实体见证和依赖闭包错误，不能简单全局替换数值；应按新配方预算和宿主范围传递。尚未封闭结构、POI、路径节点、缓存键、实体、射线、全部网络包、第三方模组与客户端行为。

**本批实际修改及复现：**在`ExhibitSelectionTest.vanillaHighYAliasIsAPlatformBlocker`增加目标版本`CompoundTag.putByte/getByteOr`的sectionY 287/383回绕、`FriendlyByteBuf.writeBlockPos/readBlockPos`的Y=6143回绕。原有`BlockPos`真实打包测Y=0与4096同键。`gradlew.bat --no-daemon --no-problems-report verifyExhibitSelection`成功，`EXHIBIT_SELECTION_TEST_OK assertions=25`；同参数`check`成功，90 actionable tasks（85执行、5 up-to-date），耗时7分3秒。先尝试直接初始化`DimensionType`时缺Minecraft registry bootstrap；补bootstrap后又因独立测试进程无FMLLoader失败；最终不在此夹具初始化该类，维度上限仅按上述目标版本源码证明。这两次失败属于测试环境，不作为高世界运行失败。上述`check`只覆盖已有测试，不是服务器/客户端/存档/高世界性能验收。

**下一关口：**H1应先在隔离实例建立保持X/Z原边界的无损位置表示及版本/旧世界/协议拒绝策略，并使上述关键读写、缓存和邻接链往返，才可接入维度与噪声配置并试真实新世界。若无法闭合或测得8192失败，按方案暂停高度定案并提交实测证据，不擅自改成缩X/Z、16米/格或6144正式版。H2、H3、P0b-P4及79组/G01-G06仍未开始交付。

## 2026-09-25 裸岩第一阶段实施启动：H0取证与P0a有限契约（未交付）

用户明确批准实施完整裸岩第一阶段方案，以设计09的79组本期、9组候选、3组后续和G01–G06为范围；优先约1模型米/格、8192格`Y=-2048..6143`，保留约±3000万格水平边界，6144只作有条件的成本对照。批准实施不等于H1高度引擎、79组、同包运行或发布已通过；失败须停在关口。原V3入口及玩家存档未改，未增高世界创建按钮。

**本批已实施：**新增`src/main/java/com/geolab/worldgen/exhibit/ExhibitSelection.java`，作为P0a的独立、不可写世界的有限候选契约。配方指纹绑定seed、版本、模块/判据/父级摘要、Y预算、比例和工作上限；封闭核算域含5k个预先冻结的身份，每域恰选2k份最终签名为特殊；候选按ID全序稳定搜索，typed资源共同结算，同一实体特殊见证不可重复计数，显式候选禁配，搜索预算固定。候选与分母不符/上下文不符为`MODEL_INVALID`，仅当前池无解为`INFEASIBLE_FOR_POOL`，预算耗尽为`SEARCH_EXHAUSTED_UNKNOWN`；不会将其称为连续合法域已证明无解。结果摘要绑定选中的签名、资源及关系。新增Java反例测试并挂入Gradle `check/test`。

**契约边界：**`Outcome`现在是调用者提供的抽象试算签名，没有地貌分类器、父级物源实体、共同环境的联合实现、量化误差/依赖闭包、路径/可见性或BlockState见证；`FEASIBLE_FOR_POOL`不是`ApprovedPlan`，绝不能授权区块落块。计划分区/候选生成本身、按家庭的60%上限、课程窗口及重复形态的真实指标还未实施。P0a是可测试底座，P0b的批准消费闸门未接入密度/表面/水雪/目录，旧V3仍走原有`site/occupancy`，新契约不在旧世界或创建UI中使用。

**H0已直接取证但清单未闭合：**本地26.2.0.76源码`BlockPos` X26/Y12/Z26，`FriendlyByteBuf.writeBlockPos`写同一long；`SerializableChunkData`写`(byte)section.y`。新增Java测试用真实`BlockPos.asLong/of`复现Y=0与4096别名，以及高Y不往返；旧section byte截断用算术断言标明风险，不冒充NBT往返。当前UI仅`replaceOverworldGenerator`，不替换维度类型；V3资源仍`min_y=-64,height=384,sea_level=-54`，本项目`FinalSolidSurface`有1024差值限制、`ScientificTerrainV3.foundation`在270以上软封顶、`AlpineSurfaceFeature`含-64硬编码。维度校验、网络读写、chunk全高存储/传输、光照、客户端渲染、第三方兼容和所有GeoLab高度消费者尚待逐项闭环。保留原水平边界并表示8192高程无法在原64位X26/Y12/Z26键内完成；不能只换噪声JSON、重分配为缩边界格式或凭单点高处传送宣称H1通过。

**本批验证：**`gradlew.bat --no-daemon --no-problems-report verifyExhibitSelection`整体成功，`EXHIBIT_SELECTION_TEST_OK assertions=23`；同参数`check`整体成功，90 actionable tasks（85 executed、5 up-to-date），耗时10分32秒。第一次无提权运行因用户Gradle缓存`.zip.lck`拒绝访问，随后一次带`-P`的PowerShell调用被误解析为任务，另一次定向测试本身通过但Gradle写`build/reports/problems/problems-report.html`时遇到`FileAlreadyExistsException`；最终以`--no-problems-report`保留既有报告并获得成功退出码。旧专题回归通过只覆盖其测试逻辑，不等同新尺度、服务器、客户端、存档、视觉或性能验收。未打包、未部署、未读取/改动玩家实例或旧存档。

**下一关口与阻断：**H0必须完成高度消费者、旧格式兼容及隔离实验矩阵；H1需真正扩展位置键/存档section/协议与客户端语义并拒绝不匹配客户端，8192与6144在真实岩体/空气/深水/多材料下过H2，才可冻结H3米级谷系与P0b–P4。高世界运行时、3:2最终实景结算、6–10公里实际步行、79组实体见证和G01–G06均未完成；不以本次抽象求解器放行世界配方。若8192失败，报告证据并暂停，不自动缩尺或缩水平边界。

## 唯一总账与暂停规则（2026-09-24）

**本文件是本模组唯一持续维护的计划、决定、改动和验证总账。最新决定见下方“七层与更新路线”：恢复推进高山高寒裸岩部分，之后制作雪峰、发布山峰更新、再做平原更新；全域世界仅保留远期架构设计，入口暂不上线。本文档更新不等于生成源码已修改或新版本已发布。**

- 今后所有新需求、目标范围与优先级、设计决定、实施计划、源码/资源/文档改动、测试结果、已知缺口及打包/部署状态，都在本文件按日期记录。实施前记拟议范围和验收条件；实施后补实际改动、证据与剩余事项。不得只把当前决定写在聊天或另一份文档里。
- 每条记录明确区分 **拟议、已实施、已验证、已打包、已部署**；没做的阶段不得以推测补全。记录对应源码版本、产物哈希、测试命令/结果及适用范围（如有），避免把旧包的证据套到新源码。
- 专题设计、旧PLAN、阶段日志和测试证据可继续保留或用于细节说明，但它们只作引用/历史依据，不再独立维护另一套“当前计划”。任何新的专题细节也必须在此登记摘要、状态和链接；有冲突时以用户最新明确指示及本文件最新确认记录为准，实现事实仍须以源码和对应运行证据核验。现存历史文档**尚未逐篇合并**，不能假称已经迁移。
- 下方91组清单是暂停时对旧高山内容的粗略盘点，不是最终验收率。高山裸岩现已重新成为第一阶段目标；应据实际内容与测试逐项重新确认其范围，不能把旧盘点的粗分直接当发布清单。较早“全域先行”的顺序被下方最新决定覆盖。

## 2026-09-25 米级地理与超高世界可行性调查（未实施）

用户质疑16米一格过粗，希望扩大世界允许高度，保留一格一米或近似的真实地貌。已完成静态调查并提出[设计11](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/11-METRE-SCALE-TALL-WORLD-FEASIBILITY.md)，不将条件性意向扩大成引擎改造、安装或存档迁移授权。

- 用户最新否定3万余格高度、万米深海、万米高山和8000格高峰，理由是玩家需要能够探索，山脉的难以翻越应由路线、坡度、悬崖和迂回距离形成。当前改为比较约1格1模型米下的6144格与8192格有限承载候选：分别可放Y=-1536..4607和Y=-2048..6143；自然生成目标暂控制在约-1500..+4000模型米的教学包络内，不把世界容量当生成额度。8192为承载能力优先候选（+4000以上仍有2143格），6144仅为条件性成本回退（同条件仅607格顶部余量，若保留约2000格建造余量就必须重审），均未通过H1/H2/H3，也不是已批准配置。设计10的16米首选暂停，设计09的2032仍是未改引擎常规配置事实，不再当绝对不可突破上限或最终目标；范围79/9/3不变。
- 直接读本地26.2.0.76源JAR：BlockPos为26/12/26位，FriendlyByteBuf传同一long；SerializableChunkData的sectionY读写byte；ChunkAccess按全高数组与补空对象，噪声生成全高遍历；chunk数据buffer读取有2MiB保护；当前客户端ViewArea/RotatingSectionStorage以全高分配条目。Heightmap动态位宽与SectionPos较大Y容量另列，未混称全引擎都是12位。
- Python算术：旧Y10000回到1808、-12000回到288、0/4096编码别名；section625/-750写byte变113/18。原24/16/24的490组合往返通过，仅为位运算而非Java/游戏验证。当前补充25/14/25位预算候选，支持Y[-8192,8191]、X/Z各约±1677万，尚未做往返/Java/游戏测试；它仍小于当前约±3000万世界边界，并影响全局packed语义。若不缩小横向边界，至少需66位及更宽表示；须另批边界与兼容方案，不能用新recipe标签假装自动隔离旧数据。
- 满跨度为2048section/旧24，跨度比85.33非实测成本倍数；半径12时读取实现的渲染条目算例为128万，非三角形/显存/帧率结果。Sodium替代路径未审计。先验证有限高世界，再按成本决定稀疏竖向同步/加载或三维区块另立项，不直接承诺重写无限引擎。
- 本轮网页工具实际读取CubicChunks/CubicChunks3作者仓库（后者声明未可用、目标1.21.6）、Dynamic Height作者页（实验32k、支持版本非当前26.2）、Vertigo作者仓库（竖向邻近section同步）。为研究线索，不是已安装/已适配/全兼容证明；源码复用须审对应许可。此前失败的网页轮次不作为本轮证据。
- 提议H1隔离数据正确性、H2有限跨度实际成本、H3米级谷系；只有成本证据需要时另批H4平台改造。米级几何不等于地学过程/游戏动力都真实；不缩短实际谷长来硬凑3072格探索窗口，3:2仍按计划数。20%理想坡道爬升3000米也需至少15000米水平距离；因此高峰可为步行观察对象，不必全部有登顶路线，但教学见证要有可达观察点及实测视线。暂定-1500下界不容纳1800米深海，未来扩深须重算海床余量。
- 已同步docs入口及08/09/10/11相关说明；本轮只修改文档。六份文档52个本地链接可解析、UTF-8/尾随空白/围栏检查通过；范围表91个唯一ID仍为79/9/3；高度余量及坡度算例重算一致。当前项目目录在父Git仓库中未跟踪，空git diff不足以证明文件未变；本轮未重做生产199文件指纹，也未编译、构建、改引擎/资源、安装、开游戏、部署、迁移或修改玩家存档，完整消费面与运行性能仍未知。

## 2026-09-25 后续讨论：海陆共同尺度与近似法（历史压缩提案，未实施）

用户基本同意裸岩范围方向，但指出“从大洋之渊到雪山之巅”需要为未来海陆极端统一尺度，不能按近似一格一米先让高山占用大量空间。此次是讨论，不是批准新比例或开始实现。

- 新增[设计10 地理尺度近似法](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/10-GEOGRAPHIC-SCALE-CONVENTION.md)。**暂停设计09第5节山体绝对Y、相对高差和1792自然顶界作为执行目标**，保留原文追踪；79/9/3范围表未改，基本同意不扩张成所有细分已正式批准。
- 区分模型米、游戏几何及有限分辨率表现；提案暂用-12,000至+10,000模型米作表示预算，不是本轮核实的实测极值或自然生成目标。官方网页工具未返可引用正文；Edge扩展配置已读，但浏览器只读列表调用因`Automatic approval review failed`/`invalid_request_error`未执行，没有证明实际连接或取得页面，也未绕过审批。已撤去草稿未取证的“NOAA正文已读”及精确极值叙述。
- 原有8/12/16米压缩比较已降为历史资料，不再作为当前推荐。当前先验证约1米/格在6144/8192有限高度下的真实谷系、路线和细节保真；暂以Y=0作为算术datum候选，实际sea_level与维度参数仍待H1确定。自然包络约-1500..+4000米是教学模型候选，不是纪录复刻或每域目标。
- 旧250～650格常见高差若按16换算会达4～10.4千米，因此不得沿用。横纵共同换算保持连续几何坡度比，不承诺体素细部或游戏动力相似；3:2仍为计划数，不是高度或真实分布比例。
- 明确薄雪、细溪、浅沟/平原及裂隙的分辨率风险；示意不充当物源或实际实体见证，关键水路/支撑必须可解析或回报不能表达。不得借新尺度删本期必做项，不能把亚格级水路任意加宽且无账。新尺度/基准/舍入须进版本配方，旧世界不变。
- 同步设计09/08及docs入口；只改文档、做算术和一致性检查，未运行构建或游戏，未改生成参数/海平面/玩家存档，也未启动海洋、平原或第6/7层实现。
- 回读返回`GEOGRAPHIC_SCALE_DOC_CHECK_OK`：8/12/16预算、11行高度映射、上下余量、坡度/面积/体积换算通过；5份文档41个本地链接可解析，新增表格/UTF-8/围栏/无尾随空白通过，原91组及79/9/3范围未变。199个生产源码/资源/构建配置文件总SHA-256仍为`3d59c386d29882e02df765b0075760664e354cffecb571911bca2b7a0b423ab1`。此为算术和文档验证，不是16米方案的地形、微地貌、性能或科学验收。

## 2026-09-25 范围与高度整理（历史提案；山体数值被上节暂停）

用户要求先整理山峰更新第一部分的本期必做/候选/后续，再审核交付量；目标是完整、符合科学展示意向、预计可直接纳入最终发布的裸岩主题，不是临时样片。用户确认将世界建造空间开放到易于改造的约2000格以上，且明确这只是余地、不是把山堆满。此次授权为范围与高度方案整理，不是生成代码实施或玩家部署。

- 新增范围附件[09 裸岩范围与高度](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/09-BARE-ROCK-SCOPE-AND-HEIGHT.md)：原91组逐一建议归档为本期79、候选9、后续3；每组明确基本边界，另列组内复杂细分，不把组数当新增模块数或完成率。**尚待用户逐项审核，未声称全部获批。** 旧“全部91组皆是本期阻断项”的笼统文字不再直接作为执行范围；审核前也不静默删除旧要求。
- 本期建议包含完整山谷湖/物料/基本短水路/静态风雪、原20项去模板化、设计08编排、发布级性能/兼容/定位/教学验收。候选为S25/S33/S34/F03/F12/F13/F19/F27/F28；后续为F32/F34/F35。第6/7层、雪峰主题、平原和实时演化不纳入。
- 直接复核当前26.2/NeoForge 26.2.0.76依赖源码：常规配置排他顶界2032、最高方块Y=2031。旧`min_y=-64,height=2096`只保留为未改引擎基线，不再是新专题的默认目标。6144/8192候选必须采用独立高维度类型并完成隔离验证；旧世界/普通维度不原地改义。用户确认的是高建造余地方向，底界、逻辑跨度、海床以下结构余量及细节仍列审核。
- 已识别实际接线缺口：UI只替换生成器且依赖实现保留旧维度类型；noise/表面查找仍384/320；V3仍270后向308压平、多处Bounds=-64/320、FinalSolidSurface有1024跨度检查。没有实施替换或声称审完全部高度链路。
- 山体尺度旧提案（Y192～1600、自然≤1792、相邻高差250～1000、3072步行预算）全部暂停，不得直接作为实现参数。新尺度下自然山高须在H3真实谷系中按模型高程、横向展宽、路线长度、视线和玩家可达性重新冻结；3:2特殊不等于高峰。世界上限只是建造和平台余量，不要求填满。
- 工程分批仍遵循设计08：B0范围/高维度独立验证/P0，B1真实谷系，B2局部丰富性与补全，B3风雪，B4多域同包客户端。候选不得自动插队，不拿B1原型冒充交付完成。
- 同步docs入口、设计06/08和内容覆盖索引的范围说明；仅文档修改。官方网页工具未返回可引用正文，本轮不添加外部已核实来源声明。未构建、运行游戏、修改源码/资源/高度、打包、部署或改玩家存档。
- 文档回读验证返回`SCOPE_HEIGHT_DOC_CHECK_OK`：91个ID与原表一一对应、无重复且79/9/3互斥；20项改造分期全集完整；11个附件内本地链接存在，表格列数/UTF-8/无尾随空白/围栏通过，高度与239格最低顶部余地算术一致。199个生产源码/资源/构建配置文件总SHA-256修改前后均为`3d59c386d29882e02df765b0075760664e354cffecb571911bca2b7a0b423ab1`。这只是文档及未改生产文件证明，不是地貌、高世界、兼容性或性能验证。

## 2026-09-24 新设计任务：科学约束下的3:2展示编排

**需求已确认；方法文档r3已写入，两份攻击审查及一次定向复查已完成并据此修订，供用户审核；生成算法、世界高度、资源、玩家存档均未修改。未打包、未部署、未做新方案游戏验收。** 本条不改变下节“先裸岩、后雪峰、再平原，全域入口暂不上线”的路线。

- 用户要求保留逐项科学化改造，在高层决定有意强化与特殊景观焦点，同时保留局部宿主自决；不采用发生概率控制正常/特殊，保持正常:特殊=3:2，在有限跑图范围提高情况与组合覆盖，不能套固定形状或套餐。
- 方案详见[08 科学约束下的展示编排](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/08-CONSTRAINED-EXHIBIT-PLANNING.md)。核心为“共同条件→高层约束分配→局部实现→最终见证验收”。保留旧区域计划数口径，不偷换为面积/遭遇次数；核算域、观察窗口、真实地貌支持域分开。
- 与原20项方案已逐项结合；旧设计01中的概率重加权/固定展示槽不再作为新路径默认方案。旧引擎、旧存档和历史验收记录保留。所有现有形态/occupancy分支并未因文档而改变。
- 可行性边界明确：任意路线每五段精确3:2会强迫周期，不作此承诺；对任意父环境的合法延拓、最终块尺度分类、成本和可达性仍是实施闸门。不能以配额为由造物源、挖到标签通过或将未知当正常。
- 按用户授权，以显式模型参数`gpt-6-sol`、`high`完成两份独立只读攻击审查，分别返回8项问题；复用A审查者对r2定向复读，追加4项问题，已修至r3。请求参数不等于对部署身份作额外推断。完整归纳及采纳/更正见[审查处理记录](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/08-ADVERSARIAL-REVIEW-2026-09-24.md)。没有声称两份报告证明实现正确。
- 主要修订：互斥计划核算分区；上下文绑定最终角色签名；按核算域配额向量与canonical见证集合组合；有限不重复搜索与诚实UNKNOWN；父级typed资源预留；临时体素先验再批准；批准/落块/可访问状态分离；Q拓扑锚点投影；强制新配方消费闸门和旧世界隔离。共享资源与延拓仍须真实地貌原型验证。
- 已执行`python docs/design/evidence/exhibit_contract_fixture.py`，退出0：15计划9:6、210候选组合中12可行、逆序同解、物源/候选不足拒绝、五窗口精确配比强迫周期、不可达中间配额、跨域双花、分区重叠、独立签名DP及晚变角色失效、owner向量/上下文禁配反例。脚本为设计证据附件，无Java/世界实现，**不算P0全部通过**。
- 文档保存范围：新建设计08、审查记录及抽象证据脚本；本总账、docs总入口、旧设计01/07增加范围覆盖说明。原七层路线及全部旧实现/部署记录保留。回读检查01～20逐项齐全、本地链接可解析、Markdown结构与文本空白；父Git将项目整体视为未跟踪，`git diff --check -- .`不能单独证明新增文档内容，另以实际文件读取检查。
- 实际回读两份方法参考：NIST覆盖数组介绍和Google OR-Tools求解状态文档，来源与用途边界见设计08 §12.2；它们只支持方法借鉴，不是本模组科学性或运行成功证明。仍无新方案DEM标定、专家审定、Java/同包服务器/客户端性能与视觉验收。
- 最终文件校验返回`FINAL_DOC_CHECK_OK`：20项编号逐项齐全，30个本地Markdown链接存在，新增两篇文档的表格列数/代码围栏/UTF-8/无尾随空白及必需契约术语检查通过；证据脚本语法解析与再运行均退出0。两篇新文档分别378行/80行（本次校验时），修改已保存。仅文档方案完成，P0～P4仍未实施。

## 2026-09-24 最新决定：七层架构与山峰、平原更新路线

**用户已确定产品方向和阶段顺序；本轮仅写入计划，未修改生成代码、界面、资源或玩家游戏。** 原先因重大调整暂停的高山裸岩专项现在作为“山峰更新”第一部分继续推进；不是恢复此前所有旧事项的原优先级。保留旧的专题选世界方式，直到未来真正具备全域生成能力。

### 五层保留，向上增加协调层与世界布局层

原有五级的具体地貌决定、事件和局部实现继续作为山地模块的内部体系，不因增加世界布局而推翻。为避免旧设计文档的`L0～L4`与口头“第1～7层”反向编号混淆，此处规定**新编号从局部向全局递增；生成决策从第7层向第1层传递**：

| 新编号 | 旧技术名 | 决定的范围与职责 | 当前阶段 |
| --- | --- | --- | --- |
| 第1层 局部 | 旧L4 | 方块、材料/水雪、细地物、裂隙等，遵守父事件和实际位置 | 裸岩阶段继续完善 |
| 第2层 小 | 旧L3 | 单个冰斗、角峰局部、湖盆、堆积体及其变体/出入口 | 裸岩阶段继续完善 |
| 第3层 中 | 旧L2 | 谷系、山块、相邻地貌的过程关系和物料/水文联系 | 裸岩阶段继续完善 |
| 第4层 次大 | 旧L1 | 山地子区域、流域/山块组合、风雪和古冰背景 | 裸岩/雪峰阶段复用与扩展 |
| 第5层 大 | 旧L0 | 一个山系级别的整体骨架和专题内部的共享大尺度约束 | 当前高山专题上限；雪峰与裸岩须能协调 |
| 第6层 山系间协调 | 新增 | 相邻第5层域之间的山系/地貌带连接、分水岭与出流、物料延续、气候风场过渡及边界身份；拒绝孤立专题拼贴 | **设计目标，未声称实现** |
| 第7层 世界总布局 | 新增 | 整个可生成主世界的海陆、洋盆/构造、总高程与海平面、气候大势、海洋终端及各大环境域布局，给第6层施加约束 | **远期设计目标，未声称实现** |

旧代码`FiveScaleAtlas`虽有名为`WORLD`的级别且覆盖世界坐标，其生成事实仍以高山专题为中心，**不等于已经实现新第7层**；也不能仅重命名代码枚举就算完成第6、7层。第6层不能只在两山系边界做平滑贴图，须消费第7层布局并批准跨域山脉、流域和材料端口。第7层不直接在每格布置冰斗；它决定哪些上游前提存在，下层再生成符合条件的地貌。七层均为生成前/生成时确定的静态因果快照，不做游玩中的实时地貌演化。

### 确定的制作与发布顺序

1. **山峰更新第一部分：高山高寒裸岩。当前先做。** 延续并完成现有主题的事件因果、地貌变体、自然过渡、静态风雪与水文/材料；针对既有缺陷和旧91组逐项重新界定目标及验收，不能以“已有20个标签”充当完成证明。本轮仅登记路线，随后与用户讨论具体改动再继续实现。
2. **山峰更新第二部分：高山高寒雪峰。裸岩部分之后。** 设计并制作雪峰主题及其必要的成因、冰雪和地貌组合；它与裸岩可以复用山系层和科学过程，但当前仍分别以用户选择的专题世界方式生成，不假装同一世界已完成跨主题协调。
3. **“发布更新”，亦称“山峰更新”：在前两部分达到约定验收后发布。** 发布资格需另核对同包测试、客户端观感、兼容性和真实打包/安装记录；此处是更新名称与先后次序，不是今天已发布或承诺发布日期。
4. **平原更新：山峰更新发布后开始的下一大阶段。** 具体平原地貌、子环境与教学变体尚待讨论，不能由旧高山目录或先前全域草案擅自列为已确认实现范围。
5. **长远全域整合：在山峰、平原及后续足够多环境模块完成之后。** 逐步落实第6、7层及共同的密度、群系、海陆、水文、气候和过渡能力；是否另立更新名称与顺序尚未决定。

**界面/产品硬门槛**：山峰更新、平原更新以及此后相当长一段建设期内，玩家**看不到**“科学生成整个世界”按钮，连占位选项也不提前出现。现阶段仍是创建世界时选定哪个专题/景观，就生成哪个专题世界；现有综合高山入口也仅是“高山内部综合”，不得改名冒充全域入口。此前从界面移走的五个单项仍不因本决定自动恢复；未来专题入口怎样组织需另议。只有当模组自己的群系分配及各环境生成能力足以覆盖目标主世界的全部应有区域、海陆气候地貌衔接和跨域验证完成后，才讨论开放全域选项。“替换全世界群系”指新全域世界的生成结果由我们的完整群系体系覆盖，并非要求删除 Minecraft 注册表里的原版群系；这一技术解释尚待实施设计检验。

**计划取舍**：下节2026-09-24较早的“全域五层改造”说明保留为设计输入，其中海洋/流域/模块协议仍有参考价值；其“先实施P0～P3、马上接入全域preset/雪峰先后待定”均被本节取代。新第6、7层可以先作接口研究，但不能抢走当前裸岩质量工作，也不能以未完成的全域能力阻塞山峰更新发布。专题模式须保留且可用；世界统一入口晚于所需内容与科学协同的真实验收。

**本轮文档记录**：已实施（文档）：本节确立七层编号/职责、确定顺序、按钮门槛和旧提案的覆盖关系，并同步调整仓库及文档入口的当前状态。已验证（限文档）：回读新增段落与入口、检查目标文件及行尾空白。未实施：未改生成器、biome、预设、界面及玩家实例；未运行构建或测试，未打包/部署。

## 2026-09-24 较早全域架构草案（实施顺序已被上节覆盖）

**以下保留早期方案作技术参考，五层全域编号与P0～P3实施顺序不再是当前计划；以顶部最新七层路线为准。** 最终目标仍是在同一主世界中，从深海海底、陆架和海岸，到河流、平原、山系及最高山峰，依共享的地质、地形、气候、水文和历史条件形成连续而有因果关系的景观；全域按钮须等内容和群系完整覆盖并验收后才可出现。这里的“整个世界”指同一 Minecraft 可生成主世界的覆盖和跨区连通，不宣称在方块尺度复现真实地球尺寸、球面和地质年代。

### 设计判定与现状证据

| 问题 | 代码/配置直接证据 | 新方案要求 |
| --- | --- | --- |
| 现有主入口 | `world_preset/scientific_region_terrain.json`把主世界固定为`geolab:alpine_bare_rock`，噪声设置固定`geolab:v3/typical_landscape` | 增加独立全域 preset；保留旧ID和旧配置意义，不能原地改造旧存档 |
| 客户端切换 | `ScientificTerrainPresetScreen.applyProfile()`创建`FixedBiomeSource`与单个专题噪声设置 | 全域入口选一个共享世界配方和适配的群系来源；专题入口继续用现有规则 |
| 密度/主体模型 | `HornPeakDensityFunction`的revision 3实例化`ScientificTerrainV3(seed,profile)`；其白名单仅有六个高山profile；`site()`按每768格生成冰斗/谷地候选 | 全域地形应先消费共同海陆/高程/流域，再仅在合格山地区调用高山模块；不向白名单塞一个“全世界”字符串后沿用每格山地候选 |
| 已有五级 atlas | `FiveScaleAtlas.Grid.world()`覆盖世界坐标；`sampleBed()`是约36～112的高山粗高程代理，`Conditions`仅有抬升、岩体、古冰、雪等；边界均作外流终点 | 保留确定性层级/边界ID/路由技术，升级全域事实和真实海洋终端；不能把世界边界外流冒充海岸或海洋 |
| 高程/水体边界 | 当前v3噪声设置高度384、`min_y=-64`，海平面设置`-54`；`AlpineSurfaceFeature`只按高山柱的湖/裂隙水位放水 | 另定全域竖向预算与统一海面、海水填充、海岸/河口；现有10格海平面到底界的余量不适合深海，不能只改biome标签 |

### 全域因果流水线（只在生成时形成静态快照）

1. **固定世界配方**：新世界创建时冻结种子、算法版本、模块清单及版本、坐标边界、水平尺度、竖向映射、海面基准和教学展示策略。生成区块的顺序、登录时间及玩家路径不能改变它们；旧存档继续按原配方读取，不以新版本静默重算旧区块。
2. **构造与海陆骨架**：在有限的稀疏粗图上确定大陆性/海洋性基底、主要构造边界与盆地、山系轴、洋中脊/海沟的可行候选、相对抬升和沉降。这里是有证据边界的“构造代理”，不是逐年运行的真实板块动力学；断裂、俯冲等标签必须限制相应形态，不能只做解说文字。得到连续带状场和共享边界端口，不是每768格独立抽签“海/山/平原”。
3. **统一基准面与地貌底面**：先约定海面与海盆、陆架-陆坡-深海平原等不同剖面，再结合山系与盆地形成带符号的基岩/沉积容纳空间。海水仅占与大洋连通的低于海面的域；内陆低地不得被海面一刀灌满，内海/潟湖/封闭盐湖须有独立连通或水量证据。外层边界是有限模型条件，不应在玩家可达范围造成方形水墙。
4. **气候与过程可行性**：给出受虚拟纬向、海陆距离、主风、地形抬升、迎背风、海拔及历史阶段约束的温度/水分场；在已决定的粗地形上有限次求解地形与降水的耦合，再冻结父级事实。古冰川适宜度不能直接等同今天的雪、冰或降雪天气。全域不是所有地方都必须冷，也不能让原版天气擅自冻住模组指定的开水湖。
5. **完整水系与物料路径**：从分水岭、河网/湖盆、沿岸河口到已确认的大洋终点建立一致的流域图；内流盆有降水、蒸发和渗漏收支。源区侵蚀、搬运、山前冲积、河口/海岸和海底沉积共享物料账；不得出现河流未抵达海岸、跨分水岭乱穿或同一堆积重复扣账。必要的地形回馈须在写方块前的受限重规划中结束，不能在区块生成时无界循环。
6. **按条件组合专题过程**：同一位置可以同时受到构造、古冰、流水、崩塌、海浪/潮汐代理与堆积等作用，但必须按历史、空间支持域和预算安排顺序。现有高寒裸岩模块只消费满足高程、岩体、古冰、坡度及地理位置条件的山体/流域；将来的高寒雪峰是同一山系中另一合法表面/冰雪过程组合，而非必须选择另一个互斥世界。海岸、三角洲、干旱区、火山区等以后按各自前提接入；没有实现的过程不能靠把biome名换掉冒充已生成。
7. **实现为同一快照**：密度、流体、材料、群系、植被/地物、冰雪和定位索引读取同一个已批准场景，不各自随机指定“我是沙漠/湖/雪峰”。群系是生成结果的气候生态表达，不是决定基岩形状的唯一开关。局部纹理允许随机，但不得突破父级海陆边界、河口、水位、物料账与风向；跨区同一对象共享ID、边界值和版本。

### 历史五层全域映射提案（已由顶部七层决策取代）

| 层 | 全域世界先决定什么 | 子模块继承什么；如何连接 |
| --- | --- | --- |
| L0 大 | 世界边界、海面基准、海陆/洋盆及构造带、气候大势、大洋终端 | 统一坐标/高程、边界端口和版本；高山只是一种子域 |
| L1 次大 | 山系、陆架与陆坡、海盆、内陆盆地、主气候区和一级分水岭 | 相邻省区共享山脉轴、海岸线、河口/海沟及材源去向 |
| L2 中 | 流域、山块/谷网、沿海单元、海底山脊/峡谷和区域过程历史 | 湖-河-海与冰川谷-山前扇-下游承接，不能在边界重抽 |
| L3 小 | 冰斗/角峰/雪峰变体、河谷段、三角洲、沙丘、礁/海底堆积等合格地貌 | 按宿主、气候、材料、流向、波浪/风向候选和拒绝 |
| L4 局部 | 方块、沉积颗粒代理、岸线、水、雪冰、植被、小地物与裂隙 | 从已定体积和状态体素化；不改上游的海陆和水系拓扑 |

五层是**决定/细化顺序**，不是五个互斥的地貌列表，也不是必须固定旧`98,304/24,576/6,144/768/1`格尺度。全域尺度和性能须测量后定标；现有山区768格单元可作为山地模块内部层级。静态历史快照、极端但有前提的教学变体和未来的定位指令仍适用。

### 模块协议与过渡，而非专题地图拼贴

- `WorldFacts`（共享且带单位/年代/空间域/版本）：基底类型、构造史代理、地形/海面、古今气候、流域终端、岩性/材料与物料库存。`LandformModule`声明`requires/provides`、适用/拒绝条件、所占尺度和边界、确定性盐、私有参数schema、物理影响及验收。编译依赖图，循环、缺生产者、单位/年代不合或冲突消费者直接报错；缺模块不能自动随机补位。
- 各模块返回共同的几何变更、材料转移、流体/出口变化、气候表面意图和可观察地貌证据。模块独有参数（如雪峰冰雪形态）留在本模块，跨域后果必须公开；海岸或下游模块不必理解其私有旋钮，却必须读到已改变的高程、来水与物料。旧05文档的四类变量与A/B/C扩展档位沿用，但其“世界”背景改为上述全域父级事实。
- 交界是支持域重叠的因果过程：山地降水和冰蚀供给河流，河流塑造山前与河口，海洋控制基准面及沿岸沉积；积雪与裸岩可以在同一山脉按坡向/风雪汇分布。任何“过渡区”必须具有上游事实和质量/水量/轮廓验证，不设一个纯视觉混合权重掩盖不相容的谷道、海岸或材料。
- 保留`scientific_region_terrain`及历史profile的读入语义，增加新的全域世界preset/版本，不覆盖旧资源ID。原先独立专题作为教学模式与测试夹具；**旧五个单选按钮现已移除，底层profile仍可读不等于玩家已能选择单主题教学**，最终应设计清晰、可选择的专题教学入口，其清单和呈现待定，而非不经审查直接复活旧按钮。新全域模式按成因调用可复用的山地核心，但**当前`ScientificTerrainV3`不是即插即用全域插件**，需要先抽出宿主依赖和物理输出。迁移分支先做合同/适配，不在同一补丁重写所有91组。

### Minecraft边界和验收门槛

- 现有竖向范围`[-64,320)`只有384层，不能把地球约11公里海沟到近9公里山峰按1格=1米塞进同一列。为新preset单独选取并记录**非线性或分段单调的展示高程映射**、海平面和深海/高山的方块预算；保留相对坡度、连通和可辨剖面，绝不宣称实际米数。先测试平台允许的高度/海平面组合、底岩与水体填充；是否改维度高度是实施研究事项，不是现成承诺。
- 保留两种创建入口：**全域地理世界**（新、最终主体验）与**高山专题教学**（现有生成保留）。新入口必须有明确名称及独立保存身份；不得只在旧综合按钮里暗换算法。新世界配方或模块版本改变后，对旧存档采用冻结/迁移策略，不用新区块无提示生成一条断海岸。
- 分阶段验收：①固定种子小型全域图的海陆/海沟/山脉/河口约束与版本稳定性；②海陆岸线、河海终端、内流盆/湖和沉积账的边界/极值测试；③至少一条从深海海底→陆架→海岸→河流→山前→现有冰蚀山系→雪峰的**同世界连续样带**，对照纯专题世界；④同包服务器跨区、不同区块加载顺序、群系/水/天气和客户端远观与近景；⑤资源/性能上限及重启一致性。每项按对应版本留种子、坐标、场图、断言与实际方块证据，单一成功截图不替代可重复验证。
- 教学极端例不能每区强制出现；只在成立的海沟、活跃构造边界、高降水/古冰条件等范围抽样，稀有展示量为有界、可报告的调度参数。原91组是否迁入全域版、先支持哪些非山地模块、陆海面积与气候目标比例、默认出生区及实际高度预算仍待确认，不把这些偏好当已获用户批准的物理常数。

### 历史P0～P3提案（已暂缓，不是当前任务顺序）

> 时点限定：本小节下文的“旧高山专项开发仍暂停”和“本轮变更记录”均是较早方案记录，不代表当前任务状态。最新决定已将高山高寒裸岩恢复为第一优先级；本轮按用户要求先完成文档，待后续讨论，不在本轮启动代码、构建或部署。

1. **拟议P0**：用可运行的纯模型小地图确定`WorldRecipe`、海陆/海面、高程映射、海洋终端、流域和共享边界协议；建立地图/剖面及固定种子反例测试。先确认范围/分辨率与内存预算。
2. **拟议P1**：新增全域preset及密度/流体/群系三者的共同状态消费，形成真实海洋-海岸-内陆连续样带；此阶段不宣称所有地貌已覆盖。
3. **拟议P2**：将现有山区模型抽成受全域宿主约束的模块，接通河流/山前物料与气候冰雪；旧专题入口与旧存档保持原样。
4. **拟议P3**：按地学前提逐项补海底、海岸、平原、不同山地/气候模块及教学定位和跨域QA；是否先做高寒雪峰、海沟或其他例子由用户确定。最终完整世界的内容清单与性能/视觉验收另由总账签收。

本节只授权**架构记录**，没有宣称已经启动P0。旧高山专项开发、打包与玩家模组替换仍暂停；任何实际改动须先登记范围与验证计划，再逐阶段实现。地学依据边界：NOAA NCEI“[Seafloor Geomorphology](https://www.ncei.noaa.gov/waf/data-atlas-waf/products/html/physicalPlates/GeomorphologyLayerGuidance.htm)”及NOAA Ocean Exploration“[What features form at plate tectonic boundaries?](https://oceanexplorer.noaa.gov/ocean-fact/tectonic-features/)”支持陆架-陆坡-深海与构造地貌分类；USGS“[Watersheds and Drainage Basins](https://www.usgs.gov/water-science-school/science/watersheds-and-drainage-basins)”支持流域/分水岭/出口及收支；USGS“[Climate of Puerto Rico](https://www.usgs.gov/centers/cfwsc/science/climate-puerto-rico)”支持具体迎风-背风降水差。它们**不**认证本文的算法、比例、MC高度映射或任何现有实现；这些属于待测试工程设计。

**本轮变更记录（2026-09-24）**：**已实施（文档）**：在本总账登记用户新目标、现有接线证据、全域五层因果设计、模块协议、Minecraft边界、P0～P3顺序与验收；同步更新`README.md`和`docs/README.md`的当前状态入口。**已验证（限文档）**：回读总账前段和入口，核对文件存在，三个文件未见行尾空白。项目在父仓库中未跟踪，`git diff --check`不能当本轮文档校验。**未实施**：无生成源码、资源、游戏实例改动；未构建、未打包、未部署。低成本子代理只读盘点因账户不支持指定模型返回404，随后由主代理直接读取源码和配置；未将其失败冒充调查结果。

### 2026-09-24 本次文档改动

- **已实施**：本文件确立唯一总账及暂停规则；仓库根`README.md`、`docs/README.md`和`docs/handoff/01-START.md`增加入口及历史状态提示，并校正手册中过时的“六选一”描述。不修改生成源码、资源或游戏实例。
- **已验证（限文档）**：回读上述入口和总账，目标文件存在。`git diff --check`无输出，但项目在父仓库中未跟踪，不能据此宣称差异检查覆盖这些文件。未执行构建、游戏运行或客户端验收；**未打包、未部署**。
- **下一步**：等待用户提出重大改动，再在本文件登记新需求、弃用旧项和验收条件；未经新确认不恢复旧计划。

本机日期：2026-09-24。**用户因需求变化要求暂停旧目标；这不是目标完成或最终发布。下方为历史记录。**

## 2026-09-24 停止盘点

- 不继续旧目标开发、构建或部署，保留源码与产物。15047句柄不存在，科学综合日志无成功终态；只读Get-Process核查java进程数0，未关闭任何游戏。
- 98145同包短出流/气候实服已退出0，两服保存，六profile54区块与六V3气候/原版对照通过；OSHI/Perflib错误仍存在。0.3.5-playtest.1未部署，玩家目录仍0.3.4-playtest.2及Sodium/Iris。
- 原20变体已有对应实现基础20/20，不代表子变体或新包全项验收完成。91组按主要实现证据粗分：A基础落地41（45.1%），B部分覆盖33（36.3%），C待专项添加/缺实现证据17（18.7%）。这是人工范围盘点，不是工期或最终完成率；A也有子变体与验收缺口。
- A：W01 W02 W04 W05 R03 R06 M03 M05 M06 S01 S02 S03 S05 S06 S07 S09 S10 S13 S15 S16 S19 S20 S21 S22 S24 S27 S28 S31 F01 F02 F07 F09 F10 F11 F21 F22 F26 F30 F31 F33 F37。
- B：W03 R01 R02 R04 R05 M01 M02 M04 M07 M08 S04 S08 S11 S12 S14 S17 S23 S26 S30 S32 F04 F06 F08 F12 F14 F15 F16 F20 F23 F24 F25 F29 F36。
- C：R07 S18 S25 S29 S33 S34 F03 F05 F13 F17 F18 F19 F27 F28 F32 F34 F35。C不代表相关视觉效果绝不存在，B也仍需添加子变体，故剩余工作不只17项。
- 最新完整check26585失败后，固定综合生产填积回归88055通过44272检查；没有重新执行全部check。科学全项同包、客户端、去模板化终验、91组完整覆盖和最终部署未完成。

## 2026-09-21 界面范围调整（用户新要求）

- 新建世界自定义界面只保留“高山高寒裸岩典型景观（综合区域）”可选按钮；旧角峰、U形谷、碎石坡、刃脊迷宫、冰斗湖五个专向按钮移除。仍有“完成”按钮。
- 只修改客户端按钮构建，不删历史生成资源、不改综合生成参数或指令。旧V3专向配置的名称仍可识别；打开/关闭界面不自动转换旧配置，只有主动点击综合按钮才应用原有综合生成器。
- 此次补丁前后对97个生成器/数据资源/指令文件进行SHA-256比较，一致。源码/资源契约3测试通过（`build/profile-ui-contract-20260921.log`）；22745的compileJava退出0，15秒（`build/profile-ui-integrated-only-20260921.log`）。实际客户端尚未打开，未打包或替换游戏JAR。
- 上次完整check30566句柄现已不存在，`full-check-035-abrasion-r4.log`没有BUILD SUCCESSFUL/FAILED终态，因此记录为中断、未认证通过，不继续声称仍运行。22745只证明界面修改及此前QA入口能编译，不替代完整check和实际游戏验证。
- 完整check26585退出1，17m3s/89任务，日志`build/full-check-035-integrated-ui-20260921-r1.log`。唯一失败为ScientificInfill原有限5×5审计域没有最终浅水填积见证（6盆提案、0合格浅湖），其他入口通过；不宣称整套check成功。交接与设计文档已区分一个综合入口和六个底层兼容profile。
- 独立只读模型探针21124退出0：有限9×9域cirque_lake有17填积盆/7合格浅湖，u_valley有7/1。82989退出0：完整生产atlas、综合配置在固定owner3,0与4,0也有合格浅湖，详见`build/infill-production-witnesses-r1.log`。没有修改生成概率、浅水门槛或填积量。
- ScientificInfill测试正在改用固定综合生产见证3,0，始终执行原25owner两profile检查及新的实际顶层物源、全湖比例、指令索引、水位与源体积断言。中间扩域fallback版88260通过（44265检查/4m50s），已被更严格固定生产版替代，不能拿它当最终新版测试通过。第一次72401因新测试误用record私有字段编译失败，已改访问器。
- 源码版本提高到0.3.5-playtest.1，尚未生成/认证或部署该JAR。三个工作区QA目录的旧0.3.4包已核对哈希并移到`build/qa-artifact-history/035-integrated-20260921-r1/`，不触碰玩家实例。准备了三个全新20260921-r1隔离世界配置，尚未运行。
- 后续88055终态退出0，4m5s/7任务：固定综合生产见证版本ScientificInfill通过44272检查，保留原小域全套断言；同次已构建0.3.5-playtest.1。归档/419编译类逐字节校验通过，884448字节，SHA-256 `D2275651198523C12798AD8D3D0E25D3B42B8BAD967914DDF84624FD617E3402`，`build/candidate-035-playtest1-archive-r1.json`。详见`INFILL_WITNESS_0.3.5.md`，未部署。
- 当前唯一Gradle写者98145启动同包短出流与气候隔离服务器回归，日志`build/runtime-035-short-climate-20260921-r1.log`，尚未终态。科学全项服务器与最新完整check重跑仍待执行，其他91组/客户端/观感门槛未解除。

## 2026-09-15 当前状态（覆盖下方历史）

- 气候验证补强已写入：运行时逐维检查V3模型与真实种子，日志验证器新增`--climate-v3`要求6个不重复的维度/profile/revision/seed见证，21个验证器测试通过（`build/runtime-log-gate-v3-climate-r1.log`）。隔离新配置已保存并回读，尚未启动实服；原版寒冷对照仍是原版生成器。该入口与宽盆运行时抽样修正均待当前check结束后编译/实际运行。

- 后续只读/隔离准备：独立模型正反生成顺序62078检查通过（`build/abrasion-order-r4.log`）。气候QA脚本发现五个附加维度仍引用V2别名，已改V3并在新隔离目录回读5配置+1原版对照；未启动实服，旧气候证明仅覆盖旧配置/共享控制。`ScientificRuntimeAudit`的宽盆抽样也已从旧解析提案改成真实接受场；这是30566编译完成后的QA入口修改，需后续编译后再打包，不能将30566直接当该入口的实服证据。

- **最新r4定向回归59534退出0**，2m38s/11任务，`build/abrasion-spatial-regression-r4.log`。固定49区审计找到5个沿流向S20，不改参数/门槛；原25区+2固定见证回归三种S20均出现，32过程/14可见S20/19普通湖/6深槽。亲自查看实际宿主平面图，仍保留直坡段和客户端观感待办。**唯一Gradle写者30566**正在完整check，`build/full-check-035-abrasion-r4.log`；未打包/部署。

- 原完整check26869已终态失败（17m7s/87任务），唯一失败是新水头测试错误要求“撤回漏流必须升水”。原盆已经在溢流高程，正确结果是水位不变、流量重分配。已按独立复现证据修正；64193定向复验退出0，56s，10检查，`build/fracture-head-corrected-r2.log`。不将它说成完整check通过。
- 湖盆刀切已完成现用JAR受控/真实模型取证，开始共享空间磨蚀重构。r1定向通过但拒绝其“取消问题盆地”结果；r2因提案/过程类型不匹配失败，已修为FACT提案+实测PROCESS。r3句柄10223已失败（3m22s），唯一定向失败是固定25owner无最终FLOW_ELONGATED过深湖，未改阈值，正在延伸固定域审计。场/宽盆/局部槽/短出流/水头回归通过，29盆空间坡度审计通过；详见`GLACIAL_ABRASION_0.3.5.md`。
- 未生成或部署新JAR。玩家版本仍是0.3.4-playtest.2，不修改其他模组、进程或存档；91组与最终同包验收仍未完成。

## 2026-09-14 当前状态（优先于下方历史记录）

- 完整check47584已失败，10m6s/54任务，`build/full-check-035-material-exposure-r2.log`。材料露出生产827检查通过，实际漂砾26/普通碎屑17；但ScientificMoraineRemnants访问邻区湖触发严格路径水头异常，不能发布。旧47584工具句柄已不存在，日志有明确BUILD FAILED终态。
- 真实模型复现35375和最小复现28550均退出1：seed6260681785106862296，typical_landscape，有限Atlas Grid(-2,-2,5,5,WORLD_CELL)，`lakes(3,0)`即失败。网络site/3/0/cut/0，节点(2536,138,169)的水头137.18474546648198，源头151.11681020625008。见`FRACTURE_HEAD_COUPLING_0.3.5.md`和`build/fracture-head-single-before-r1.log`。
- **15872虽退出0，其短暂“fill改干/零流量”修法已撤回**：仍会留下湖盆地下扣量，不能由绿色测试背书。当前恢复严格fill，并新增StaticBasinFractures同时校验整路径水头、撤回不适用饱和排水方案、重新求解湖盆，保持水量闭合。零补给干裂隙保留；不把缺少非饱和模型说成已实现。
- 独立单元108检查通过：`build/fracture-head-unit-r1.log`。新增真实种子回归、加强所有干/湿/缺席网络的水量账；**当前唯一Gradle写者26869**运行最新完整check，`build/full-check-035-fracture-coupling-r3.log`，尚未终态。未打包/部署。
- JAR校验器11个单测获批重跑通过，`build/candidate-jar-verifier-unit-r2.log`；第一次失败是系统临时目录沙箱权限，不能说首轮通过。工具只验静态归档及编译类一致性，不签发运行/最终发布证明。
- 当前GeoLab仍为0.3.4-playtest.2，SHA-256 `3410A24DFD3335FB7E1F44BCE9746778854D4CBEE9EC65D34FB0517B1E4AB71F`。实例另有用户加入的Sodium/Iris，不再是唯一激活JAR；不更改它们。未关闭游戏、未修改玩家存档。所有91组的实现/同包/客户端缺口仍须完成。

## 2026-09-13 当前状态（覆盖下文历史时点）

### 续接核验（优先于下方旧检查点）

- 本轮新增共用`MaterialExposure`只读观测原子，普通非TILL堆积/漂砾索引须有同源同材、未淹水且未被开口切掉的最终整数顶层。中心埋藏可搜边缘；有限预算耗尽与完整调查后无露出区分，不退款/改形或挪用冰碛专名。细节见`MATERIAL_EXPOSURE_0.3.5.md`。已确认原索引代码缺少此验证，但尚无固定生产种子的完全埋藏漂砾复现，合成例不冒充生产证据。
- **16260终态退出1（21m22s）**：`build/material-exposure-gradle-r1.log`，唯一失败为新增单测夹具的非命名空间ID。生产冰碛观测826检查通过，60调查/58可见/2不可见；普通碎屑/漂砾实际整数归属断言也已执行。原崩溃六配置/三形态及6个独立床面父级通过。夹具已修正，独立90180单元33检查通过；整体失败不能改称成功。
- 有效JFR `build/material-moraine-r2.jfr`：已核对本项目测试PID49080/命令身份，60秒/5619执行样本，Path.nearest叶端25.84%、Outlet.longitudinalHeight13.28%。首轮空格路径错误的撞名记录已归档并清除外部临时文件，不作性能证据。只操作自己的QA采样，未关闭Java/游戏。
- 新增带Grade出流求值等值优化：保留24段及原距离/平局规则，仅在选定最近段后计算一次纵剖高度；无Grade仍比较全部8段高度，不减精度。独立输出日志`build/outlet-evaluation-r1.log`退出0，216出流/38448点与旧公式逐位一致、材料单元33通过；局部微基准35.705→24.329ms，不冒充整世界加速。详见`OUTLET_EVALUATION_PERFORMANCE_0.3.5.md`。
- **当前唯一Gradle写者47584**正在对最新源码运行完整check（最多4工作者），`build/full-check-035-material-exposure-r2.log`；生产材料见证另加两族非空检查防止空测。尚未终态，不提前打包/认证开发JAR。
- 本轮只读再次核实玩家实例唯一JAR为0.3.4-playtest.2，SHA-256 `3410A24DFD3335FB7E1F44BCE9746778854D4CBEE9EC65D34FB0517B1E4AB71F`。未部署、未停止游戏、未修改玩家存档。

- **42925已退出1，停止扩展先修跨模块叠层**：`build/full-check-035-floor-integration-r1.log`，7m38s，84任务。唯一失败ScientificInfill：固定域浅盆可见变体从1降为0。不能将已生成的0.3.5-dev.1称可发布。本包855887字节/402类，静态ZIP/元数据/JSON/逐类一致验证通过，SHA-256 `0E1235DBE2D8C917CF38810E6F20F00BA94AC9196EB20C8AC1E157D870B874B6`；实际JAR原崩溃探针69678退出0仅证明短出流不再崩溃，不覆盖填积失败。失败包已原样归档并校验于`build/qa-artifact-history/035-before-chronology/`，没有部署。
- 独立诊断46686退出0：`build/infill-till-interaction-before-r1.log`，原浅盆site/0/0/infill/basin仍有143个>=2格填积柱，却仅15柱在顶层；128柱被较早的床面冰碛物倒置盖住。源码确证infill规划把既有堆积当宿主，而dry原来先填积再全部堆积；这是合成年代错误，不是应删除旧变体或换种子。
- 修正为跨邻区统一“已继承堆积/漂砾→填积→后期表面堆积”。MaterialPlan保存填积前的沉积列表边界；材料单测独立根据崩肩/岩屑/残舌的过程输出判定后期组，不照抄该边界。另将实际沉积覆盖湖床统计与>=2格厚区分开：25%覆盖/50%浅水/至少64厚柱及2格锚点阈值保留，但覆盖面积计数改为真实顶层填积材料，包括可见薄层；只薄无厚仍不能达标。这是显式口径修正，不宣称语义完全未变。
- **39252已终态退出0，定向修复回归通过（5m3s）**：`build/material-chronology-infill-gradle-r1.log`。材料层12796检查；填积43706检查，固定域5盆/21槽、1个浅填积盆/21个填积槽变体、6条绕行仍存在；原浅盆厚柱143、覆盖湿柱588/总湿柱588、最大2.097格，恢复qualified=true。最终覆盖观测120检查/9体、材料账和原崩溃六配置/独立床面父级亦通过。修正尚未打入新JAR；旧855887字节包不得使用这些源码结果背书。当前没有在运行的Gradle/探针/预览任务。下一步先核查阶段变化对漂砾等其他定位对象的最终可见性，再做全量check与新JAR实服，不跳过剩余91组目标。

- **26553已退出0，完整check通过（19m21s，83任务）**：`build/full-check-035-till-observation-r1.log`。含覆盖最终观测75检查/四名零距离最近性、通用最近搜索1612、冰碛观测740等。它验证的是接入独立床面父事实之前的源码，不能自动覆盖下述新材料变动。
- **独立床面父事实已经生产接线，65233定向Gradle退出0（3m26s）**：`GlacialBedHistory`从实际Cut和古冰/物源适宜度构造有界床面，不需要Outlet，不假冒冰缘停留史，也不直接声称水文封闭。它与原路径上下文共用TillCover算子，全部消费者在同一材料账中比例竞争。旧路径128组合/60体/68缺席的逐柱SHA-256前后完全一致，`build/till-cover-legacy-before-r1.log`与after-r1，哈希`96d6f54ca36aa7d0c7484fb47e5b85df92ed39a4d8f0c5d44b7d5c0848c8670d`。
- 新接入定向证据：生产覆盖139检查，17获配体含8独立床面体、45缺席、15整数材料层；观测120检查/9体/18028正支撑柱，薄6、厚1、片8，含仅通用覆盖的中间态；材料1276、原冰碛历史455及原崩溃六配置通过。`build/glacial-bed-integration-gradle-r1.log`。旧全量check完成前仅另行独立编译了未接线床面原型，未争写Gradle输出。
- **当前唯一Gradle写者42925运行check + jar**：`build/full-check-035-floor-integration-r1.log`。额外加入原0.711格出流种子的独立床面父级断言，尚待本轮结果。内部0.3.5-dev.1 JAR不等于可发布或已部署；玩家实例不动。
- **8657新版9体完整正支撑归属图已退出0，主代理已亲自查看**：`build/till-cover-floor-census-r1.png`，全部固定4owner获配体，不隐藏中间态/无专门子标签者。新增床面有宽片和中间厚度，薄覆仍有明显整数化轮廓条带，需3D/MC验证，不能称已解决观感。只调查正支撑域；灰色可含未查询区，不是完整地表截图。渲染工具首编译因默认包不能访问包内addition失败，改为同包诊断工具后成功，未改生产API权限。
- **35623已退出1，typical_landscape有界49owner亦无8..31柱小水体**：`build/small-water-census-035-typical-r1.log`，对应独立床面接入前模型。不能据此断言全世界不存在。只读探针线程核查15226确认独立probe身份，采样为RUNNABLE/先期地形和谷线距离计算，累计CPU528156ms、elapsed674.69s；不是死锁或热点占比证明。首次沙箱进程查询拒绝后已按审批重试，未停止任何进程。原门禁小水体补证缺口仍保留。

- **S31最终观测/四名索引已开发接线，30000退出0（3m14s）**：`TillCoverObservation`完整正支撑整数柱调查、材料归属/水/开口排除、连通片及厚核；厚薄与片状独立，不复制请求标签。单元13，生产56检查/5体/7643柱，实测薄4、厚1、片5，四名皆在固定生产域可达；同一owner邻居材料加载次序对照一致。材料1180、原崩溃六配置回归亦通过。日志`build/till-cover-observation-gradle-r1.log`。新增零距离最近性及所有四名必须命中断言已接入后续完整check，不能沿用56当新测试结果。
- **完整Gradle check 26553正在运行**：`build/full-check-035-till-observation-r1.log`。单一Gradle写者；不提前称整套通过。新增观测只在开发0.3.5源码，未装入玩家实例。
- **54973最终材料归属诊断图退出0，主代理已查看**：`build/till-cover-final-census-r1.png`，固定4owner/5体，绿色1格、黄色2格、褐色>=3格、红圈为实测锚点。厚例有面状连片厚核而非单柱高点；薄例可见整数化细条带，仍需MC客户端检查观感。图仅雪前最终模型材料面，不是实际MC渲染，也不覆盖全91组。
- 小水体补证继续在未改生成的同种子typical_landscape配置检查；35623有界49owner探针运行中，`build/small-water-census-035-typical-r1.log`。旧cirque_lake扫描17996无样本的结论不被覆盖；本次只改探针允许指定配置及行进度输出。

- 64035已终态退出0，44m41s。0.3.4-playtest.2科学审计六配置/240tick与静态气候审计通过，各自正常保存；科学最后保存16:07:39。原日志`build/playtest-0342-full-runtime-r1.log`，分服日志同前缀scientific/climate。
- **增强证据门禁仍拒绝，不是完整验收通过**：`build/playtest-0342-full-runtime-gate-r1.log`缺小水体全查，以及开口/普通湖见证身份不匹配。后者为旧验证器将两个不同坐标的首条记录配对；开发版已按profile/x/z绑定，20项验证器测试通过，但旧包日志缺新身份字段，不能追认通过。两个已采样水体为1204/41柱，均32点，不算小水体全查。
- 17996已退出1：固定种子19870423、cirque_lake、完整生产atlas、49区域[-3,3]未找到8..31柱自然水体，`build/small-water-census-035-r1.log`。这是有界域内无样本，不是生成异常或全世界无小水体的证据；没有改地形配样本。
- 42038已退出1：`build/till-cover-gradle-r1.log`中ScientificMaterialTest仍假定每个体中心有材料。独立诊断`build/material-diagnostic-r1.log`定位typical_landscape的`site/0/-1/moraine/3/bed_cover`中心addition=0、host_delta=0；片状/被旧路切开的体不应被填满以满足这个假设。测试改在同一体积记账整数格网上找真实保留位置，并保留正体积、宿主抬升与借贷闭合要求；新增中心为空的强制回归覆盖。
- **42684终态退出0，八项定向Gradle验证全部通过，3m35s**：`build/till-cover-gradle-r2.log`。材料1180断言，95体/23物源疤痕/34漂砾，18覆盖体中14体中心为空且实际保留位置通过宿主抬升检查；覆盖单元124834、生产99、冰碛历史455、材料层933，峰体/25区域深切/原崩溃六配置回归全部通过。此为开发源码定向验证，不是完整check、新JAR实服或客户端验收。身份门禁20测试另重跑退出0，`build/runtime-log-identity-tests-r2.log`。
- 再次只读核对玩家实例：唯一激活JAR仍为0.3.4-playtest.2，819646字节，SHA-256 `3410A24DFD3335FB7E1F44BCE9746778854D4CBEE9EC65D34FB0517B1E4AB71F`。开发0.3.5未部署，没有控制游戏或修改玩家存档。

### 之前检查点（其中运行中描述已被上节终态覆盖）

- **开发源码已到0.3.5-dev.1，尚未打包/部署，不混入以下0.3.4实服证据**：S31覆盖体新模块+共享不可变插值算子已生产接线，独立javac组合21031退出0，124834/99/455检查通过；三请求情景、21缺席、9个获配体，模型物源/材料层闭合。主代理已查看最新固定顺序全部9体归属标注图；41362渲染/新源码短出流六配置回归退出0。最终S31分类/指令、封闭床面父级、MC方块与完整Gradle/客户端未完成。详见`TILL_COVER_0.3.5.md`。
- **当前唯一Gradle写者64035仍在运行**：`build/playtest-0342-full-runtime-r1.log`，同一0.3.4-playtest.2科学/气候新QA世界。气候220tick/1000尝试/六受管与原版对照已通过并保存。科学侧已通过冰碛几何、峰体、崩肩、谷段、残舌等当前输出，旧失败点(-620,-1327)实际名义130/承托116/14水方块验证通过；仍须整套240tick与最终保存，未宣称终态。旧QA包/配置/日志在两目录`qa-backups/before-034-hotfix-full-r1`。期间一次已核对QA进程身份的只读线程快照在L0 Atlas构造中，不能据单次快照断言主热点或死锁；没有停止/重启任何服务器或用户游戏。新开发只用独立javac输出目录，不与Gradle争写。

- **15:19已安装0.3.4-playtest.2短出流热修复，独立回读为唯一启用JAR**：819646字节，SHA-256 `3410A24DFD3335FB7E1F44BCE9746778854D4CBEE9EC65D34FB0517B1E4AB71F`。定向构建9061退出0；原种子实服5431退出0，六配置54个指定区块生成、40tick正常停止保存，另回读54区块均为full且中心基础岩层存在。详见`SHORT_OUTLET_HOTFIX_0.3.4.md`。未做本包客户端观感验收、未完成全91组内容、未重跑整套240tick科学审计；不等于最终发布。旧包已在实例内备份并核对哈希，没有关闭游戏或修改玩家存档。

- **0.3.4-playtest.1已确认存在特定种子生成崩溃，暂停功能扩展优先修复**：原JAR独立复现种子`-831572445785207772`、区域`1,-1`、`cut/0`，继承出流0.711295306974格，在Shape构造时抛出异常，证据`build/short-outlet-before.log`。已添加构造/采样前适用性筛选，不伸长出流、不删Shape校验、不吞异常；短出流保留基础地形。新回归覆盖六配置、三形态与0/<1/=1/>1边界。热修复目标版本`0.3.4-playtest.2`，构建/实服/部署进度见`SHORT_OUTLET_HOTFIX_0.3.4.md`，不能沿用旧检查点宣布通过。
- **同包隔离验证3062已结束，科学审计失败、气候审计通过**：`build/playtest-034-runtime-r2.log`。科学审计把(-620,-1327)处实际的水充填开口误认为缺失岩石：完整生产atlas名义地面130.442、通道117..131，已保存方块116石/117..131水，详见`build/peak-block-mismatch-r3.log`与`build/peak-saved-column-r2.log`。失败后40tick退出并确认科学服务器保存，无本次StackOverflowError。气候审计六受管biome/原版对照、1000天气尝试/220tick通过并保存。另已加入最终固体承托面观测修复（不填洞或改地形），随热修复单独验证。旧失败QA包/配置/日志保存在各自`qa-backups/before-034-playtest-r2`。
- 日志门禁新增致命运行/退出错误拒绝，即使有成功/保存标记也不得放行StackOverflowError等；新增`--basin-footprint`要求真实水体样本及小水体全查，18个Python测试通过。固定顺序6体整数干地形近景由主代理查看，最新有效图`build/moraine-034-relief-r3.png`；早期投影面板重叠是诊断工具错误，已加边界断言修正，不把它当实际地形相交。近似颜色/无水雪洞，不代替客户端观感。

- **14:36按用户明确要求立即交付0.3.4-playtest.1，已安装并独立核验唯一启用**。810406字节，SHA-256 `2FFD21C49E1C33D3BCA5854AA4E2FD8093ADAEC9A9D1F3B5F1E61507AF97FC53`，归档`dist/GeoLab-0.3.4-playtest.1`。379个class与最新编译输出逐一相同；编译/50项湖盆取样专项90826退出0（15秒）。指定实例旧0.3.3已备份在`playtest-backups/deploy-20260913-143620/original-active-jars`，旧/新哈希与唯一启用独立回读通过。没有关闭进程或修改存档。**这不是最终验收版，完整目标保持进行。**
- **88462已终态退出0但实际运行失败，不能沿用下文“运行中”的旧记录**：科学服务器因`Insufficient basin footprint samples`中止且保存时StackOverflowError；日志门禁明确拒绝。气候服务器独立通过并保存。反例复现：`geolab:site/1/-1/cut/0`浅水残盆实际28水柱，旧6格网只命中1点。已改为真实求解水体足迹抽样，小体全查、较大体32点，保留至少8点要求；同时失败退出改在正常tick释放并延后停止，拒绝非QA世界时不停止其服务器。新修正编译通过但尚未取得实际运行通过证据。完整证据与限制见归档RELEASE-NOTES。

- **0.3.4实际冰碛几何初检已通过，整包运行尚未完成**：2026-09-13 14:17:52新QA世界30体、侧碛11、冰缘堤19（缺口11/未检出缺口对照8）、同历史多期成员2，694根真实地柱、397个材料方块，分类与模型一致。尚未取得240 tick材料保留、六配置/气候及各服务器最终保存终态；不等于客户端观感或发布通过。指定用户实例已再只读核对，仍只有原`geolab-0.3.3-playtest.1.jar`且哈希不变。

- 冰碛实际方块审计增量已写入：固定3×3域重新判定侧碛、冰缘堤、缺口/未观测到缺口的冰缘堤对照与同历史多期序列；逐格核对来源配方并加入既有240 tick材料保留检查。独立整数化预检30体/0分类差异（**不是实际方块测试**），Python日志门禁16测试通过。审计增量由66277重新编译打包通过（12秒）；详见`MORAINE_HISTORY_0.3.4.md`第4节。两个隔离QA目录的旧审计JAR/配置/日志已备份至各自`qa-backups/before-034-moraine-r1`，新世界名均以`034-moraine-r1`结尾。**新同包隔离运行88462进行中，未验收**。用户测试实例未改变。

- **最新F01已生产接线并收入审计包，未部署**：`SpurConnection`复用下坡走廊，22前体仅7个双侧通过；`InheritedSpurPlan`原子化提案/连接，`inheritedBed`邻区最大值侵蚀合成，`ErosionChronology`把先期输出与本期冰蚀物源分开。最终面内/材料/水/通道观测后5个实际锚点进入`truncated_spur`，2个不贴标签。r2生产14194检查及分期19484检查通过，r1材料/淤填定向79389退出0（4m23s）。主代理已看生产阶段对照图，仍未认证客户端观感。**最新完整check54342退出0，32m50s、76任务**，`build/spur-production-full-check-r2.log`；不包含其后新增的方块审计代码，后者另编译通过。归档`dist/GeoLab-0.3.4-audit.1/geolab-0.3.4-audit.1.jar`，808370字节，SHA-256 `CB580C18CAD47F3EF70B7B5CAF081D3B066C1428505FC8412D88588C5F857FA2`。详见`TRUNCATED_SPUR_0.3.4.md`第7节；0.3.3用户实例未改动。

- **历史F01原型检查点（后续见上条）**：旧固定域60父谷路线未找到合格旧山嘴，未降低判据。r2“双平行窄槽”图被拒绝，r3宽坡侧原型较改善。r4独立及70795专项194242检查通过，但当时未生产接线，22前体/20局部通过不能作为现在的生产计数。旧冰碛完整check21157退出0（21m35s，73任务/68执行），不含F01。当前新运行任务为上条54342。

- **冰碛r5终态**：98197退出0（4m42s），观测18/625、原残堤1857596、侧带1642、历史455检查通过。随后统一通用/专名冰碛索引的受检整数地柱与命令floor列，70260退出0（1m17s），单元18/生产743检查，类别计数不变。完整check21157退出0，日志`build/moraine-observation-full-check-r5.log`；不要把36615旧检查点或随后F01专项混为同一全量终态。未打0.3.4 JAR/未部署/未操作用户游戏。主要剩余：客户端形体/材料观感、岩性粒级完整分账、汇流来源残留中碛带、原定微地貌生产接线与同包发布验收。

- **上一检查点证据**：历史＋淤填r4完整check会话36615退出0（20m14s），71任务/66执行，日志`build/moraine-history-full-check-r4.log`。随后增加只读最终冰碛观测原子、形体阈值、非水下实材锚点及4类命令名；独立r3生产会话82884退出0，625断言、60体/58可见/2未通过，24侧带/34阶段堤/19开口/2序列成员。新增代码不在36615编译检查点内；后续98197、70260、21157均已通过，详见上条和`MORAINE_HISTORY_0.3.4.md`第3.2节。
- **工作树已进入0.3.4-dev.1，未打包/未部署**：`MoraineHistory`已替换随机三选一为共享冰缘快照与独立阶段/左右侧子事件；实测侧向范围不得越过父冰缘，按共同来源比例分配实际需求；增加共同保存/切割展示状态，弯曲包络与窄脊宽度分离。507个基底采样指纹不变，单元7022检查与独立JVM回放一致。**旧完整check会话31408退出1（17m39s），浅水淤填变体降为0**，定位并修正旧淤填的未接受提案基线、过度包围圆预约及直线输移限制；随后定向80840退出0（4m9s）：7盆填/21谷填、1浅水变体、6条偏折路线、44766断言，并取得上条36615全量通过。用户实例仍为0.3.3-playtest.1。
- **新增实际区块证据**：已安装0.3.3-playtest.1同包气候对照通过，但其旧TILL白名单导致地貌审计中止，失败保留。修正为逐格物源配方核对后，独立0.3.3-audit.1包会话85117退出0（13m57s），六配置/240tick、材料4220格、雪1054探针、地下水3292水格/485空气格、7类形体/TP及气候对照全部门禁通过，两服务器各自保存完成。审计包与试玩包只有版本元数据及3个审计class不同，全部生成代码字节一致；**不是同一JAR全通过，不是最终发布**。详细哈希、失败/通过日志及限制见`RUNTIME_0.3.3.md`。本轮未部署、未关闭用户进程。
- **冰碛剩余设计已细化**：设计07第9节的共享古冰缘、共存、分账、保留和最终观测已有上述源码；汇流来源残留中碛带、完整岩性/粒级分账与所有后期变体仍未完成。诊断图中的残段截口与窄侧带观感仍需客户端复核，不因新增标签即关闭同质化问题。
- **0.3.3-playtest.1候选已生成并部署**，718313字节，SHA-256 `76E5A0CB8C9C7DC047CBF43BF400B22A0B99FCF130F74F129BD949545B898311`。指定实例mods已独立回读为唯一启用JAR；项目归档同哈希。旧包位于实例`playtest-backups/deploy-20260913-105350/original-active-jars`，旧SHA `E3BA6C02E3AE7871B4B73F0F71593276277923B1E970E5552320E86C677CF852`已复核。部署没有关闭任何进程、没有修改存档。
- 湖冰：一次多源BFS、严格相邻生长、开水/岸冰/局部冰斑私有快照、活动出水/补给口禁冰；最终水位与冰在一轮邻湖合并中选择。观测完整最终冰组件边界后发布`lake_ice`/`shore_ice`/`lake_ice_patch`三个新查询名称。单元9318检查、观测7检查、生产10225检查（50湖、1714冰格、22实际冰目标）通过；最新诊断图已由主代理查看。见`LAKE_ICE_0.3.3.md`。
- **会话93304已终态退出0**：泉口版本编译快照的全量check通过（30m15s，65任务，日志`build/scientific-integration-r5.log`）。湖冰源码在其运行期间使用独立编译目录验证，因此此全量结果不自动认证后来的湖冰版本。
- **会话57253已终态退出0**：最新候选编译、六组湖冰/观测/生产冰/地下水/水位/最近查询定向验证及jar打包通过（2m25s，日志`build/lake-ice-candidate-r6.log`）。包内版本及8个关键class与编译输出匹配。本候选没有取得同包完整实际区块/气候/客户端/性能验收；最终目标保持未完成。
- 部署脚本现在先匹配指定实例路径，不按java.exe名称或旧PID猜身份；无法确认身份、实例仍运行或文件占用时，在任何部署写入前拒绝。命令行内容/令牌不输出，也不停止进程。当前脚本只在明确`-Execute`与外部写入授权后备份替换。

### 较早的泉口与冰碛阶段记录（“未部署”等描述只适用于当时）

- 泉口/裂隙最新源码：`SpringOutletPlan`实测等高出水带、深喉浅缘，`FractureAperturePlan`条件化薄缝；两项只读观测保存私有几何。水力图支持同高多接收口，所有实际体素面邻接参与一次共享求解。不是不同高程的独立泉群。
- 真实展宽第一轮失败已保留，未用单元测试掩盖：r3有16湿网络但出口全1格。条件审计后解除支路数与泉口大小耦合，r5定向生产通过7587检查：19连通、16湿/3干、15湿展开、最大7接收格、569新增缝隙体素。最新定向水力图/多出口/泉口/开度/网络分别360/28/152/594/597检查通过。见`SPRING_OUTLET_0.3.0.md`。
- 当时全量check会话93304已启动；其后成功终态已记录在顶部。最新r5泉口诊断图已由主代理查看（会话57934退出0），可见深喉浅缘，但保留方块离散台阶，不是Minecraft视觉验收。本阶段Luna也因当前账户不支持返回404，未产出；当时无进程关闭/部署行为。
- 当时只读审计确认旧`LakeIcePlan`逐湿格BFS、全候选扫描，邻接加分不是连通许可，测试漏接；这些缺口已由顶部0.3.3候选工作修复。其余通过任务有动态注册，不能用简单字符串搜索误判为全部漏测。

- 最新源码：form2随机方块串已替换为`MoraineRemnants`共同母脊+父排水通道保留观测，`MaterialPlan`保存计划，预算仅支付保留体积；新形态索引避开缺口及被埋见证点。下文多个`ANGULAR_BLOCK`碎段的记录是旧状态，不再代表当前实现。
- 纯Java单元25156检查；生产测试会话32088退出0：96619检查、9调查/9部分保留/9获资/9可索引（无真实完整保留样本）；材料回归会话8004退出0：807断言、31堆积体/23疤痕/34漂砾，共存16侧向候选/9母脊/96壁脚提案/72残丘提案。新两个测试已接入Gradle check/test。
- `build/moraine-retention-production-r2.png`已由主代理查看：母形一致的两侧残段，通道切口仍偏规整；只是一张真实生产几何诊断，不是客户端图像验收。没有重建停滞年代/搬运史，不声称完成全部冰碛类型。
- 本轮Terra委派因账户不支持模型返回404，未产出；主代理补齐测试。未操作游戏、未部署、未生成含最新源码的JAR。
- 最新Gradle定向回归会话57001已退出0，`BUILD SUCCESSFUL in 4m 5s`：源码/测试编译及9组冰碛相关验证通过（残段单元/生产、共存、成分、铺层、物料、侧向单元/生产、脊边界）。铺层更新为417断言/75列/19深层；侧向仍16调查/11获资/5缺席。日志`build/moraine-retention-gradle-r3.log`。这不是全量check或Minecraft客户端验收；弃用API及Gradle10兼容警告仍在。

- 成分链路新增`TillFabric`：原冰蚀入账柱的体积加权源条件→物源配方→TILL私有材料层参数→原版方块铺设。仅改变材料表达，不改变堆积几何/固体分配。粗块为三维关联域，避免所有类别逐格独立撒点。单元331800检查通过，类别预览已回读；实际Minecraft材质效果尚未验收。同源共用配方，粒级没有独立分账，不能称为完整岩性/粒度模型。
- 成分链路Gradle会话79724退出0（1m49s）：源码/测试源码编译、`verifyTillFabric`、`verifyMaterialLayer`（555断言、93列）、`verifyScientificMaterial`（833断言、37堆积体/23疤痕/34漂砾）通过；日志`build/till-fabric-gradle-r1.log`。不是全量check，也没有生成或部署新版JAR。

- 追加实测侧向定位：`LateralMorainePlacement`在材料分配前调查谷侧，私有Strip保存5条横剖证据；只读观测事件不能改变宿主或产生物料。生产验证3种子/75owner中16候选、11可定位且已获物料、5无适合宿主；370检查通过（会话61724退出0）。单元41224检查通过。真实重采样诊断图已由主代理回读，样本是低矮贴坡带，不能宣称完整鲜明侧碛脊已完成。
- Gradle会话4521退出0：`compileJava compileTestJava verifyMoraineCoexistence verifyLateralMorainePlacement verifyMorainicRidgeBoundary verifyScientificMaterial`通过（1m12s，日志`build/lateral-placement-gradle-r3.log`）。最新材料回归795断言，37堆积体/23疤痕/34漂砾；这不是全量check或Minecraft视觉验收。

- 实例仍启用 `0.3.2-playtest.1`，本轮只读复核 SHA-256 为 `E3BA6C02E3AE7871B4B73F0F71593276277923B1E970E5552320E86C677CF852`。本轮未部署、未关闭进程。
- 工作树在此包之后新增冰碛脊端部缓出、顺谷轴的侧向候选、2–4个独立消费ID的冰碛碎段。它们仍不构成经过宿主谷壁验证的完整冰碛事件体系；消费ID也不是独立物源。
- 新增 `MoraineCoexistenceTest`：三个种子、75个owner，原实现因两个 `continue` 跳过独立壁脚碎屑/基岩残丘，共丢失27项提案；移除早退后，16个侧向候选、20个碎段、96个壁脚提案及72个残丘提案的独立性检查通过。此测试证明提案保留，不证明每项最终露出。
- `MorainicRidgeBoundaryTest` 3978检查通过。旧完整check会话已无法恢复且日志没有成功终态，不记作全量通过；此前编译目录曾有并行构建，本轮改用独立 `build/moraine-coexistence-green` 目录验证当前纯Java源码。
- 上一阶段独立编译目录的 `ScientificMaterialTest` 退出0：811断言，41堆积体/23疤痕/34漂砾；三项顺序测试会话30580最终退出0。新共存测试已接入Gradle的`check`及`test`；后续阶段实际执行情况见上方4521记录。

## 较早变更的历史审计边界（后续状态以顶部为准）

- 已记录湖冰修复、流向主导的盆底切入、条件/变体冰碛几何，以及条件化裂隙分支数；这些条目只说明当前实现范围，不构成客户端视觉验证或最终发布结论。
- 侧向意向仍以`SCREE_APRON`标记，物料阶段须经实测谷侧观测转为独立`Strip`几何才可分配；碎段仍为多个`ANGULAR_BLOCK`。输移历史、后续侵蚀和最终脊形可见性尚未完成。`MORAINIC_RIDGE`端部有缓出，但`gap = 1 + .22*sin(...)`仍只是厚度调制，不是真实缺口。
- 裂隙分支虽可条件化，但仍全部汇入同一`spring`且宽度为1格；不能称为多泉眼或完整多通道网络。工作树TILL材料已改为物源相关的粗泥土/砂砾/石头/圆石表达，实例中的旧包尚无此改动；尚未重建真实岩性和粒级分账。
- 全量check未取得可靠成功终态，不能用历史局部成功标记代替。

## 用户试玩后的优先级变更：局部地貌去模板化

最新要求暂停传送安全细化，优先修正圆形冰斗湖、盆内突兀挖深、峰侧重复隆起/不自然岩槛、固定大基岩丘与小花岗岩组合。大尺度曲线/连续性得到用户肯定，必须保留。实施契约见`docs/design/07-LANDFORM-VISUAL-REWORK.md`。

当前实例已启用较早0.3.0（92778D42，286417字节），不是19F1FFDE；最近存档确认为V3综合配置、seed6260681785106862296。本轮仅只读核查，未启用或替换实例文件，下文“仍为0.1.0”均属历史时点。新传送检查入口已撤下，未完成辅助代码保留暂停。

同种子旧/新包三盆基线已导出并实际看图（session48005退出0，`build/feedback-baseline.png`）：19F1FFDE仍有明显近圆坑，不能把服务器回归通过当作该用户反馈已解决。基础foundation对应采样差值为0，固定基岩丘/漂砾偏移和固定出口高差已源码定位。

### 新源码去模板化第一轮：尚未打包/部署

更新后的活动目标已实际读到，去模板化是正式完成条件。已接入有向连续`CirqueMorphology`、低/无残槛入口、盆地尺度`Overdeepening`、分壁可缺席碎屑、独立基岩丘/漂砾及跨owner避让；追加真实保留丘体观测，防止给消失候选挂羊背石标签。具体改动、证据与其他16族风险表见设计07第7–8节。

盆形r3六套定向回归session31646退出0；过深25owner全柱138003样本通过，普通湖与窄槽反例仍存在；材料账813断言通过。r2曾因旧`.8*radius`范围筛选截断新大形态失败，已修生产筛选并添加防回归，未放松体积核对。12个确定父冰斗的平面图与纵横剖已导出并实际读图（`build/cirque-rework-preview-r3-1.png`/`-2.png`），前3个是旧样本，各4225个foundation列完全不变。部分旧湖变为真实开口盆，没有强制保水。

岩块r2完整纯回归session93255退出0；r3新地形六岩块诊断已实际读图，部分原始丘体最终很弱/消失，因此源码又加了露出观测。r4完整纯回归session16456退出1：旧淤填入口/第0盆独占/固定余水平面使原测试域浅填变体消失。r5、r6修部分门槛仍失败；r7把静态沉积完成份额接入现有私有参数、按自然容积及实际物源生成后，**未修改的ScientificInfillTest**恢复为6盆填/21谷填/3浅填、6出口不变、33417断言通过。详见设计07第7.3节。

完整r9/session76184退出1：峰预设切体8/8触发旧测试“提高概率必须在固定9owner严格多一个”的错误假设。未改峰生成器；测试改为正确权重实际接线、同宿主/气候不变、逐对象选择单调性，并在单元测试跨越真实随机阈值核对几何变化。所有真实峰变体/分类/连续性断言保留；r10两套峰专项session63953退出0。**完整r10仍失败**（session5088，`build/cirque-rework-full-r10.log`）：已通过峰、残舌和脊测试，随后`ScientificTalusTest`实际只有8锥/0裙，原模式覆盖断言未改。r8曾是新测试误用Body引用相等，已改为事件/源/路线和所有格柱值精确重复性比较。

重导出/普查session7076退出0：12盆图/六岩块图与已回读r3图逐文件SHA256相同，三旧点foundation逐列不变；新丘体观测只接受3个原始样本中的1个（267保留柱），另2个没有保留柱且不索引。同域49owner有710目标/38标签，程序化逐名核对原20主变体仍齐全（不是完整目标完成）。整合编译session8153退出0，离线`compileJava compileTestJava`13秒成功，仍有弃用API/Gradle警告，无新JAR/无客户端启动。这些对应盆形r7–r10阶段，**不自动覆盖接下来的Talus改动**。

### 历史阶段r3–r4：碎屑裙足迹适配，尚未解除阻塞

`TalusFootprint`替换固定22×52裙体足迹，改读源区跨度、源体宽度、运移距离和接收坡度；私有模块256检查/64足迹、原沉积模块56247断言通过。但当时同一个ScientificTalusTest仍8锥/0裙，不能宣布修复。已加路径拒绝/最终编译阶段诊断，session21682已退出1，`build/talus-rework-diagnostics-r4.log`完整结果仍8锥/0裙（70.5秒）；编译类在`build/talus-rework-r4-tests`，不要与当前版本混用。该诊断已经终止。当时共43个纯测试入口，尚无该阶段整套通过证据；具体历史见设计07第7.5节，最新修复与44入口通过结果见下节。

### 后续进展：有界路径与接收形体已继续改进，整包仍未验收

对象诊断r5确认owner(-3,-2)第三供料线被已接受的shoulder_collapse/matrix阻挡，不是消失的原始岩丘。新增TalusRouting保留障碍和原地形/物源约束，在有限走廊逐点找可下行折线；全堵/上坡仍缺席。r6专项session48574退出0，原49owner为10计划/9可见锥/1可见裙（76.8秒），原覆盖断言和测试域未变。TalusRoutingTest已通过并注册Gradle；现共44纯入口。

`build/talus-owner-r6-preview.png`已回读，实际曲线避让与下坡成立；但也证实坡裙旧乘积核仍有圆角矩形边界，形体去模板化未完成。图已分开微小支持域与至少1格增高域，不能把数值尾部直接当作游戏中可见堤。设计07第7.6节记录证据与限制。

**完整纯逻辑r7已通过**：session14091退出0，`build/talus-rework-full-r7.log`，44个入口顺序跑完，包括新增路线实际宿主/其他沉积物排除断言；9锥/1裙、6盆填/21谷填/3浅填、43沉积体/23源疤/34漂砾、实际谷形31正/9拒绝，原连续性误差0.00277。所有旧物源/下坡/覆盖断言保留。末段风雪/谷纵剖也运行完成，不再沿用此前止于Talus失败的半套记录。数字仅限对应各自测试域，不能加总为全地图覆盖。

离线整合编译session76900退出0（15秒，`build/talus-integration-compile-r7-approved.log`），仍有弃用API/Gradle警告。固定玩家seed12盆/六岩块再导出的3张图与已回读r9/r3逐文件哈希相同；三旧点foundation仍各4225柱精确不变。综合配置原49owner目录普查session12084退出0：710目标/38标签，原20逐名无缺失；计数与r9相同但两个最近样本锚点改变，详见CATALOG_CENSUS。图、目录、整合编译都不是新JAR/客户端证据。**上述进程均已终止，没有把本阶段测试留在后台。**

**当前JAR仍为下面19F1FFDE旧候选，不能交付为本轮修复。**尚未新JAR整服回归、客户端/性能验收或实例复制；不改变原完整目标，也不恢复耗时的传送安全细化。

## 当前已验证工作候选：过深盆地成因生成（非最终发布）

### r3最终结果

session95112已终止退出0，`build/overdeepening-runtime-r3.log`：check和双服务器通过，BUILD SUCCESSFUL耗时14m4s、56任务。科学检查19:50:04通过，19:51:31最终保存；气候19:52:25通过，19:52:30最终保存。单服归档`build/overdeepening-scientific-r3.log`与`build/overdeepening-climate-r3.log`已分别校验，不能由另一服务器代替保存。

构建/科学服/气候服三个JAR的SHA256一致：`19F1FFDE3B56547DFCE24ECFE129C58BAFE20C94D81FE2D588771614E633AD1F`。已另存`build/verified-candidates/geolab-0.3.0-overdeepening-19F1FFDE-not-release.jar`并回读哈希。七个family、盆底分类及新增`--basin-opening`日志门槛通过，日志工具14项单测通过。没有生成完整目标发布凭证，用户实例未替换。

三种实际露底形态齐全（645个固体柱，85个暴露低点），另有1埋藏结构和1普通湿湖反例；声明的7格水段及Y111支撑已实际验证。overdeepened_basin专项ServerPlayer/位置包TP通过，落点(-714.5,123.05,-2162.5)，从锚点出发、距离0，并非任意起点或客户端网络证据。六配置240tick保持1283湖水样点、4597材料/源样点、617雪/裸地样点、2712地下水及431空气；气候6受管群系/1原版对照，220tick/1000天气操作通过。日志仍有OSHI/Perflib/SystemReport错误和Gradle弃用警告，不能宣称性能或客户端验收通过。

同一JAR的综合配置生产Atlas内49owner只读目录普查session28598退出0，751个目标/38标签，原20主变体全部可索引；165个跨owner锚点最大偏移1格。细节、反例缺席与范围限制见CATALOG_CENSUS_0.3.0.md；不代表20项以外内容已完成。

### r2失败与r3启动时记录（历史记录，不覆盖上述最终结果）

r2纯回归session36022已退出0；双服Gradle/session54933也已退出0，但**科学审计失败，不能据BUILD SUCCESSFUL批准打包发布**。失败为普通湿湖反例锚点的`Missing actual solid lake/outlet bed`。候选SHA256为7251EF01F295974E14928BAAC68438CB912C0AE800D289CC21A202ED17510C8F，未部署。

已保存`build/overdeepening-scientific-failed-r2.log`和`build/overdeepening-climate-r2.log`。只读解析该次已保存世界的cirque_lake区块(-141,-140)：坐标(-2251,-2225)的Y109～111为stone、112～119为water，完整区块状态为minecraft:full（`build/basin-anchor-saved-r2.log`）。模型声明112～118为含水裂隙，名义地表117；并非缺少预期岩石生成，而是检查器未识别这个明确批准的开口。

新增BasinFloorAudit只用于审计，区分名义盆底与局部裂隙支撑，检查整个声明水段及其下方实心支撑；错误水体、缺失支撑、未声明洞口均拒绝。10项定向断言通过，13项日志门槛测试通过。生产地形、材料、水位未修改；普通湿湖另加实际水面方块检查和240tick复检。出口及原露底采样仍保持严格实心检查，不用洞底高程替换出口高程。**修正后的新JAR尚未完成实际世界回归。**

r3同包check/双服回归已启动：session95112，日志`build/overdeepening-runtime-r3.log`，全新隔离世界尾缀20260912-193822；已读到科学服务器启动与准备该世界，但未获得完整审计/最终保存结果。不是发布许可，也未替换用户实例。

在下述F26D分类候选之后新增Overdeepening及生产接线，含宽盆、沿流向拉长、顺流不对称三种私有形态；不从水位或期望标签反推深度。361项定向断言已通过；25owner专项session75289已终止退出0，日志build/overdeepening-production-r2.log：21计划/17有水可见，三形态齐全，17普通湖和8窄槽保留；67263柱实际删除量与事件账吻合。首次37入口纯回归session73752与JAR/session14723均已退出1：原域遗留舌正例消失、游戏审计错把沉积覆盖后的过深结构要求为露底。失败日志保留，未部署。

已修正有限候选搜索的消费者校验（首个talus候选不适合relict时继续原有搜索），定向Relict回归session55893退出0、原49owner1可见/48缺席；没有放宽热条件或扩测试域。游戏审计增加真实覆盖下岩石和材料来源检测，埋藏结构不能替代三种露底形态，门槛反而额外要求BURIED_OK。r2的37入口纯回归session36022通过，JARcheck/双服务器session54933虽然退出0但科学审计失败，详情与后续r3见上文。不得以F26D日志认证新增源码。开发剖面图已导出并目视检查（session55388退出0），不是客户端美观验收，详见OVERDEEPENING_0.3.0.md。

## 前一已验证工作包：湖盆底质/控制与过深成因分类

生产源码已在FA84残舌候选之后修改：新增BasinMorphologyObservation，移除“无BASIN填积即基岩湖”及“单点水深>24即过深盆地”。同一湖域同时采集最终表面/岩石面，独立检测露底、岩石控制出口和继承父谷参照下的宽幅冰蚀低点。不会为标签抬岸或添加水。

初次定向纯测试30项及9owner生产扫描通过；扫描为12有水、6基岩湖、12拒绝分支、**0过深正例（指分类修正时尚未新增过程的源码）**。已修正生产测试中目标ID并强化缺席检查，完整35入口纯回归session88037终止退出0。隔离JARcheck及双服务器session86041终止退出0、BUILD SUCCESSFUL耗时13m25s，日志分别为build/basin-morphology-regression-r1.log和build/basin-morphology-runtime-r1.log。

F26D分类候选构建/两台隔离服务器哈希一致：F26D2352133F97603946276F942666A6D5BB129457DB636345806C42C57E818D。科学/气候世界尾缀20260912-183638，分别18:50:28/18:50:01最终保存，单服归档build/basin-morphology-scientific-r1.log和build/basin-morphology-climate-r1.log。六原family加--basin-classification门槛及独立单服保存通过。门槛明确不认证过深正例/S20全状态，12项日志工具测试通过。

实际基岩湖与湿非基岩湖均在owner(-2,-2)，前者248岩石露底采样柱；后者288湖底采样柱中271露岩、17覆盖，但最终出口154.2066高于岩石面出口150.6601，故不能冒称基岩控制。两盆共840湖底/出口固体柱和536水柱，沿真实出口路径逐点核对最大固体高程143/154。bedrock_tarn专项TP(-1357.5,144.05,-1315.5)与位置包通过，依旧是独立锚点起点，非任意起点/实体客户端。六配置240tick保持708水、3916材料、617雪/裸地、地下2966水/431空气。OSHI/Perflib/SystemReport异常及3087ms/61tick落后仍存在，性能未验收。

该缺口要求实现真实宽盆过深事件及S20细分状态，不允许放宽分类或仅保留名字，实施现状见顶部。F26D分类候选已归档build/verified-candidates/geolab-0.3.0-basin-classification-F26D2352-not-release.jar；上一FA84残舌候选也独立保留。**下节“当前源码”等措辞仅对应当时的FA84里程碑，不对应本轮改后的源码。**用户实例未动。详见BASIN_MORPHOLOGY_0.3.0.md和科学依据第16节（本轮实际Edge正文取证）。

## 前一已验证工作包：完整残舌基础（非S30全部变体）

新增RelictTongue三个有类型原子：历史冻结事实、延迟提交的历史蠕变意图、明确退冰静态快照。独立热历史含持续年数、古/今冻土支持代理与历史含冰份额；不从活动标签或风雪供量直接猜含冰。Morphology仅属于遗留舌，普通Deposit旧构造接口保留。最终舌体与旧冻结源体分开记账，仅实际供料源削除及当前舌体落地，历史融冰不加入当前水账。

33入口纯回归`build/relict-regression-r1.log`已通过，session84095终止退出0；RelictTongue108863项断言，有限49owner有1可见残舌/48缺席，材料层/物源账/五关键点匹配。已含至少2年持续冻结判据。编译var复合声明错误及历史过程缺少声明效果的失败已保留并修正：后者改为零量TRANSPORT意图，未降低CausalGraph规则。

`build/relict-runtime-r1.log` session38381已终止退出0，check与两项隔离服务器BUILD SUCCESSFUL，10m12s。科学/气候世界尾缀均`20260912-175426`，各自最终保存于18:05:11/18:04:38。独立单服日志已归档`build/relict-scientific-r1.log`及`build/relict-climate-r1.log`；六family及各服务器自身最终保存门槛通过。构建和两个实际加载包SHA256一致：`FA84CF8231040D317468B346B81D85EDEBCE08737BB41496926E63E20BFE3981`。当前生产源码对应此候选；构建后只改开发预览工具和文档，未部署用户实例。

- 实际残舌owner(-5,-4)：116可见采样柱、5关键点、固体3518.54/总体积5675.06/历史冰损失2668.54、当前冰量0、历史位移24格；88个实际COBBLESTONE/ANDESITE材料块和11源区空气块。普通岩屑锥反例owner(-4,-5)也实际重测；专项正反例合计265固体柱。旧冻结根体不作为第二当前堆积落块。
- `relict_tongue`一次ServerPlayer/位置包TP通过，落点(-3783.5,127.05,-2724.5)，最近距离0；依然是独立重测锚点出发，不是任意起点/实体客户端。
- 同包原峰、脊、肩崩、talus、宽槽谷等专项回归通过。六配置240tick保持：172湖水、地下2966水/431空气、3076材料/源空气、617雪/裸地探针。气候6受管/1原版对照、220tick/1000天气操作通过。
- 无AUDIT_FAILED；既有OSHI/Perflib/SystemReport问题仍在，出现一次3267ms/65tick的Can't keep up。**性能及客户端观感仍未验收**。日志工具11项测试通过不是完整发布许可。

本次仅落实完整残舌基础与可选浅脊槽/圆钝前缘；S30破碎舌端、局部塌陷、溪沟再切仍待各自过程/预算/验收，目标未缩小。其它已接受微地貌、湖盆分类、指定湖冰、完整命令/客户端、性能及最终替换仍未完成。科学证据第14–15节已撤回草稿中的未取证web读取/403声明，保留实际Edge快照支持的截头山嘴宿主关系；湖盆新资料仍待核验。

## 前一已验证工作包：宽槽谷最终分类

`build/trough-regression-r1.log`31入口纯回归已全部通过，session36894终止退出0；新增基础识别33项，有限25owner生产测试32可见/8拒绝谷段。`build/trough-runtime-r1.log`对应session64436终止退出0，Gradle check及两台隔离服务器BUILD SUCCESSFUL，11m51s。科学世界`geolab-v3-validation-20260912-171936`在17:32:02、气候世界`geolab-climate-validation-20260912-171936`在17:31:09各自完成最终保存。

构建与两份实际加载JAR的SHA256相同：`2CBB18C638A004AC88F71E842854857301A1650A08F701AE66C48C1502D28631`。这是遗留舌修改前的已验证源码，不认证本轮新增内容；没有部署至用户实例。

- 新宽槽谷：owner(-3,-3)，5横剖、底宽65.07、最低壁高差30、96格观测段，实际65固体柱；owner(2,-3)拒绝谷段实际162柱。合计227柱，全部加入240tick保持。专项ServerPlayer/位置包TP落点(-1970.5,99.05,-1757.5)，最近距离0（重测锚点起点，非任意起点/实体客户端）。
- 同包回归：talus496固体柱/1300材料块/62源空气、峰4057柱、脊2608柱、肩崩1057柱及原专项TP。六配置240tick保持172湖水、地下2966水/431空气、2712材料/源空气（含新227柱）、617雪/裸地探针。气候6受管/1原版对照、220tick/1000天气操作通过。
- 五family日志门槛通过，无AUDIT_FAILED。另保存`build/trough-scientific-r1.log`和`build/trough-climate-r1.log`，增强工具要求分别验证每台服务器在自身最终audit后的保存，不用另一进程的保存凑证据；工具10项测试通过。
- OSHI/Perflib/SystemReport问题仍见日志，另有一次Can't keep up（3148ms/62tick），**性能未通过验收**。采样代理不等于全地图/野外实测/客户端美观认证。
- 再次只读检查：用户实例仍只有0.1.0为可加载GeoLab；未部署新候选、未改玩家存档。遗留舌、其他接受微地貌、基岩湖/过深盆地分类、完整指令/客户端/性能及最终同包发布门槛仍有效。

## 前一已验证工作包：岩屑锥与分散供料坡裙

新增TalusAccumulation集中单源/分散三源的配对事件、TALUS_FAN/SCREE_APRON形体及最终观测，移除“所有非冰碛椭圆堆都叫debris_cone”的误分类。MaterialLedger合并源区保留各component体积，并禁止重复计入。初始事件work计数错误与49owner只有锥没有裙的失败已取证并修正；最新生产测试有7锥/1裙，源区和堆积体均实测可见。29入口纯回归`build/talus-regression-r1.log`和实际JAR审计均已通过。详见TALUS_ACCUMULATION_0.3.0.md。遗留岩屑舌仍须历史含冰/变形专门实现，不用普通坡裙冒充；完整目标未缩小、未部署。

session57933的29入口纯回归已结束、退出0，TalusAccumulation56247项、复合物源18项及生产覆盖通过。新JAR审计session24290终止退出0，日志`build/talus-runtime-r1.log`，新世界尾缀科学164233/气候164234，Gradle check与两项运行BUILD SUCCESSFUL、9m14s；两服务器保存完成。三份构建/实际加载JAR的SHA256一致：`A2D25AA511DC68851977B985A60E350BAC7252E5D8096D2BC9E9F3A05F1AC77F`。

新家族实际取样：锥owner(-4,-5)1源/476材料块，裙owner(-5,-4)3源/824材料块；合计496固体柱、1300材料块、62源区中心空气块。两目标各一次ServerPlayer/位置包TP，从重测锚点出发，最近距离0，非实体客户端全链路。同包峰/脊/肩崩回归及六配置240tick保持（172湖水、地下2966水/431空气、2485材料/源区空气、617雪/裸地）、气候6受管/1对照、220tick/1000天气操作通过。四family日志门槛通过，无AUDIT_FAILED；仍有OSHI/Perflib和SystemReport异常，本轮未见落后提示不等于性能达标。

另新增CONTENT_COVERAGE_0.3.0.md逐项核对原20变体，明确BROAD_TROUGH无条件标签、BEDROCK_TARN底质/阈型与OVERDEEPENED_BASIN单点判据的分类差距，不把这些当已完整实现。Edge标签页请求曾被安全审核拒绝并停止；用户随后明确授权，已验证Edge扩展并读到NPS概览、U形/悬谷、岩石冰川及历史研究摘要四篇正文，权限待答已解除。准确支持范围和资料年代见科学证据第12节，不把四篇正文当全部科学核验。此前实例只读检查仍只有0.1.0为可加载GeoLab，未部署本包。

## 宽槽谷源码范围及补充科学取证

移除无条件BROAD_TROUGH标签；通用谷地锚点保留，专名只由BroadTroughObservation验证继承古冰条件与连续96格谷段的5个横剖面、宽底/两侧更陡谷壁后产生。测量最终整数干地形，不为通过判据抬山壁或填谷。本轮纯回归、实际JAR专项及TP已确认完成，范围见本文件顶部及BROAD_TROUGH_0.3.0.md。A2D25开头哈希只认证前一工作包；该旧候选另存build/verified-candidates/geolab-0.3.0-talus-A2D25AA5-not-release.jar并核对完整哈希。

同日补充RGIK官方专题取证：其活动分类不能直接推断含冰量，已修正未来遗留舌设计为历史变形、活动快照、热/含冰事实分别记录，不能把NPS旧区域“化石无冰”外推为全局relict规则。精确证据和未读范围见设计04第13节。仍然没有实现实时演化。

## 前一已验证工作包：峰肩崩解与非模板块石散布

ShoulderCollapse已接入成对源区/基质/碎块事件及最终形态观测。第一阶段不先挖源区，只有运输与接收成立才同时提交。严格源区版本27入口r2已确认退出0；第一轮真实JAR审计已完成。随后几何预览发现固定两列排列，已改为有边界、间距及独立随机流的3–5碎块散布。最新源码模块52559项断言、25owner生产测试及第二轮同包JAR回归均通过。详见SHOULDER_COLLAPSE_0.3.0.md；该模块通过不代表完整目标完成。

**最新散布工作包证据：**`build/collapse-runtime-r2.log`，session73720终止退出0，Gradle check和两项服务器运行BUILD SUCCESSFUL，耗时8m47s。科学/气候世界分别为`geolab-v3-validation-20260912-160730`、`geolab-climate-validation-20260912-160730`；气候16:15:12、科学16:16:49全部维度保存。工作包与两份加载包SHA256一致为`E2EF07BE19258FD9F50F28DA02C359A732AD1EB80E3E31BB1B3F9F7BAE8DB5EB`。

散布实物：1057固体柱、596材料块、13源区空气块；源区降低14格、4份露出碎块；两个观测目标各一次ServerPlayer及位置包TP通过（重测锚点出发，最近距离0，非客户端全链路）。峰体4057柱与脊线2608柱保持通过。六配置240tick检查172湖水、地下2966水/431空气、1123材料/源区空气、617雪/裸地；气候6受管群系/1对照、220tick/1000天气操作通过。COLLAPSE/PEAK/RIDGE日志门槛通过，无AUDIT_FAILED；OSHI/Perflib与SystemReport异常仍存在，本次未见落后提示不等于性能已验收。

额外只读Atlas调查：两种子×两配置分别查16/18/53/53个owner，各3组成对可见结果，含3/4碎块变体。按3组提前停止，不将比例当全图发生率，也不把跨配置同地点算独立样本。实例仍只有0.1.0为可加载GeoLab，未部署本包；剩余原20变体/接受微地貌、湖冰、命令全链路、客户端/性能与最终发布保持未完成。

首轮实际JAR证据：`build/collapse-runtime-r1.log`，世界`geolab-v3-validation-20260912-154919`和`geolab-climate-validation-20260912-154919`；session69544终止0，9m37s，保存完成，无AUDIT_FAILED，COLLAPSE/PEAK/RIDGE日志门槛通过。成对样例1067固体柱、634材料块、14源区空气及两目标TP；六配置240tick静态保持与气候对照通过。三包SHA256为`8F9A55CD1B96D8BE7225F2E4B90E884476A6AD8B044774F900C62330CE48762D`，不含散布修正。仍有系统计数器异常及2605ms/52tick落后提示；未部署，性能/客户端/完整目标未验收。

## 前一已验证工作包：峰体形态与残脊依赖顺序

新增PeakCrown：替换只按高点/冰斗数量发布完整角峰的旧逻辑，接入侧蚀与齿状峰冠事件、最终整数固体地面的角峰/偏斜/齿顶/钝峰观测。首次回归发现峰冠后切会破坏旧山结；已改为峰体先行、残脊重新取共同高地，不放松分叉判据。完整25个V3纯测试入口通过、退出0；最新r3同包JAR审计、保存和退出已确认。详见PEAK_CROWN_0.3.0.md；不能混用下方历史工作包哈希。

运行日志：纯回归`build/peak-regression-r2.log`通过，11个峰体切口/综合8个，样本3角峰、1偏斜、1齿顶；脊线4类保留。Gradle首次沙箱访问锁文件失败，保留`build/peak-runtime-r1.log`。r2实际审计在正例取样后因提前停止、未检查反例而失败；已修正为实际测量正反例，不改生成判据。

最新r3（`build/peak-runtime-r3.log`，session20264）已经确认峰体4057实际固体柱、2角峰/1偏斜/1齿顶/1真实非峰反例，以及两种目标各一次ServerPlayer/位置包TP通过；偏斜和齿顶共享同一个多属性峰体，不算两个独立地点。脊线旧4类2608柱及4次TP通过。6配置科学AUDIT_OK（240tick：172湖水、地下2966水/431空气、514材料、617雪/裸地探针）与同包气候AUDIT_OK均已读到，无对应AUDIT_FAILED。

三份JAR哈希均为`F63EE68A0690EDED6944BC41204D96BC2AF8B0B8667B7528A235FADE2E2FB00A`。已确认气候服务器15:02:58、科学服务器15:09:39全部维度保存，Gradle check及两项运行BUILD SUCCESSFUL（10m17s），session20264终止退出0。新增日志检查工具实测拒绝r2伪绿、接受r3必要标记；另行核对三份JAR哈希一致。5个工具单元测试通过，没有签发完整发布凭证。日志仍有OSHI/Perflib和SystemReport警告/异常；本轮未观察到Can't keep up标记也不等于性能验收合格。再次只读核验测试实例仍只有0.1.0可加载，没有覆盖模组或修改用户存档。肩部及其他剩余家族、客户端与性能仍未完成。

## 前一已验证工作包：冰斗间残脊与通用风积雪回归

ResidualRidgeNetwork已接入最终干地形：L3残脊侧蚀与L4独立切口事件只削去宿主，不抬高山墙。窄刃脊、鞍部串、侵蚀缺口、分叉山结按最终几何分类，允许变体缺席。详见RESIDUAL_RIDGES_0.3.0.md；不是完整节理力学，也未补齐原20变体及已接受内容总表。

- 纯测试`build/ridge-regression-r2.log`全部23个V3入口通过，已确认退出0。残脊模块15039项、生产接线2045项断言。
- 同包游戏日志`build/ridge-runtime-r1.log`：实际固体地表2605柱重测确认2窄刃脊、1鞍部串、1缺口、1分叉；四种目标各一次生产最近查询与ServerPlayer安全传送、位置包通过。查询从独立重测锚点出发，距离0；不能夸称验证任意玩家起点或实体客户端异步聊天链路。
- 六配置科学AUDIT_OK：240tick后172湖水探针、地下2966WATER/431AIR、514材料探针通过；617雪/裸地对照保持。雪2500点抽样2492裸露，邻域另检295雪块/322裸地，实际最高3层。没有增加供雪系数。
- 气候AUDIT_OK：6受管群系+1原版对照，220tick、1000次天气操作。两项最终审计标记均已读到，无对应AUDIT_FAILED。
- 三份候选JAR哈希相同：`74E2D08B3E00B4DAAED846BB94F600426B1C2C9F453C3D85FD6E60508C8777B8`。世界分别为`geolab-v3-validation-20260912-142046`与`geolab-climate-validation-20260912-142046`。已确认两服务器全部维度保存；Gradle check及两项运行验证BUILD SUCCESSFUL（8m17s），session27832终止退出0。
- 日志保留OSHI/Perflib与SystemReport警告/异常，以及2775ms/55tick落后提示。性能、客户端观感、剩余地貌、目录能力一致性和最终发布门槛未通过，不部署半成品。只读核验用户测试实例仍只有0.1.0为可加载GeoLab，未写用户存档。

## 前一已验证工作包：源区约束填充与最终变体测量

新增AccommodationFill与ScientificInfillTest，完成盆地/谷侧填充的typed事件、精确离散体积账、源支撑/路径/owner互斥、1格出口计算、其他盆地网格保护与渐变边缘；地下宿主消费细料厚度和导水代理。浅水淤填湖必须满足全湖浅水比例及实际沉积覆盖，深湖不会因有一点沉积便贴浅湖标签。候选生成物料不足时允许薄覆/深湖反例。

- 设计、参数、失败取证与限制见`ACCOMMODATION_FILL_0.3.0.md`。只用原版CLAY作稳定细料基质代理，不新增方块，不做运行时地貌演化。
- `build/infill-observation-r1.log`首次发现0个合格浅湖，保留失败；随后让填充足迹继承母冰斗半径/椭圆率，不放宽浅湖判定，不凭空增加供料。最终两配置各25owner的专项得到8盆地/18谷侧接受体，1浅湖/18谷侧变体；28521项断言通过，8盆地最终组合地面的最低出口前后一致。
- 新增邻盆保护后，谷侧合法候选比此前减少，这是保留较低出口的正确缺席，不回补材料凑数量。所有其他冰斗求解网格内部填充为0，外侧12格渐变。观测结果用有界缓存避免重复逐柱测量；有盆地填充时不再盲加bedrock_tarn标签。
- 第二轮证据`build/infill-runtime-r2.log`：Gradle check、科学AUDIT_OK、气候AUDIT_OK通过。当前候选与科学/气候隔离目录包哈希一致：`27E517965ADF2623CCCBC5FF24AF9BDDAF3019A57C262BBAEE579FD69B24A401`。科学新世界`geolab-v3-validation-20260912-134246`，气候新世界`geolab-climate-validation-20260912-134246`。
- 实际JAR：2浅湖检查29个CLAY/水/冰块，2露出谷侧检查15个CLAY块；合计44新探针并入505个材料/填充水体探针，240tick保持。地下2966水/431空气，190湖水探针、81雪/裸地对照回归通过；6处深槽154水块、2悬谷/2阶梯22固体柱及原5类ServerPlayer位置包传送通过。新两个变体的实体客户端/专门TP仍未验收。
- 气候六模组群系、一原版对照、220tick与1000次天气操作通过。仍有OSHI/Perflib、SystemReport警告；第二轮科学运行3352ms/67tick落后，不能宣称性能达标。
- 已回读两服务器保存完成及退出日志；第二轮Gradle最终BUILD SUCCESSFUL，用时9分22秒，执行会话退出0。无科学/气候AUDIT_FAILED。不是仅凭启动或中途的STATIC_OK判定通过。
- 测试实例再次只读核对：唯一可加载GeoLab仍是0.1.0，哈希`537FB5634F13ACCFB433E98E72B3D327525593E28554D3E0B5EEF948527EBAC9`；未复制新包、未修改用户存档。0.3.0.unverified-disabled仍不可加载。

完整目标未完成：旧20变体与接受的微地貌尚未全部迁移，脊线家族/配置差异、定位目录与异步安全/旧世界匹配、湖冰分布、真实厚雪/客户端观感以及发布性能门槛仍有缺口。当前成功候选不是最终交付包。

## 前一工作包：雪模块契约复核与填充初接线

本节晚于下方支谷JAR验证；下方最近成功JAR哈希不能认证当前源码。

- 风积雪保持原供量/容量/分布公式，新增Transfer/Settlement收支、重复收据、路径和Patch厚度/格点归属校验。风向反转、稀疏性、缓存/顺序、并发和边界用例保留；说明见`WIND_SNOW_0.3.0.md`。
- 继承的AccommodationFill已接到materials，但此前没有通过测试。本轮先复现`Invalid fill fraction`：容量转固体再转总体积的浮点往返可能得到大于1的缩放。改为先算有界占比，保留Body.scaled的严格上限，不放宽断言。新增64个容量边界用例。
- 补齐SEDIMENT到密度、原版CLAY表现、运行审计的穷举接线。CLAY只是当前稳定基质的方块代理，不能宣称粒级/分选/压实已科学实现。材料测试增加fill实际体积/源扣账和独立逐柱期望，未移除“不得存在正扣账但无几何”的检查。
- 失败日志保留：`build/snow-followup-baseline.log`（缩放异常）；`build/snow-followup-regression-r1.log`（旧逐柱期望未消费fill）。修复后`build/snow-followup-regression-r2.log`全部纯测试入口通过，其中雪3500+1717项、fill容量46784项、材料459项、材料层552项。断言数量不是独立地貌样本数。
- `build/snow-followup-compile-r1.log`：目标MC的compileJava与compileTestJava通过，有弃用API/Gradle警告。**本轮未重跑Gradle check或隔离服务器，未打包部署，未修改玩家存档。**

### 当时的填充缺口（后续进展见本文件顶部）

这些基础回归不构成INFILLED_TROUGH/SHALLOW_INFILL的完成证据：跨owner的fill容量互斥、1格出口安全、完整源区支撑/侵蚀掩膜、路径中间障碍、支谷中心线边缘平滑、地下沉积介质消费、最终变体标签和实际JAR验收仍待完成。部分输入记录的非有限值/伪造sourceVolume校验也未补齐；不能把供给预算记录当作完整科学证明。当前仍有昂贵候选在随机筛选前计算，性能未验收。不得因本轮编译和纯测试通过就向测试实例复制包。

## 最近已通过JAR验证的工作包：支谷纵剖变体

新增ValleyLongProfile，读取已有支谷路线及两端高程，选择悬谷式高位支谷/陡降过渡或两级岩槛阶梯，实际接到Outlet密度求值。U形谷配置增加合格候选权重，不绕过古冰蚀、长度和落差门槛。最终干地面测量通过后才增加hanging_tributary或rock_bar_steps定位标签；被其他侵蚀抹掉一级的阶梯不强行补回。

- 纯逻辑20685断言通过；综合/U形谷各25区域分别24/58个接受计划，合计22个悬谷与2个两级阶梯通过最终几何测量（不同配置间可能重复地点）。
- 说明、参数与科学边界见`VALLEY_LONG_PROFILE_0.3.0.md`。这是差异侵蚀教学近似，不是已求解的冰川动力学或地层学。
- 本轮仍未发布或部署；下方风雪包哈希对应上一工作包，不能认证本次新增地形。

本次JAR证据：`build/valley-long-profile-runtime-r1.log`。Gradle check通过；科学与气候均AUDIT_OK，无对应AUDIT_FAILED。候选、科学运行目录、气候运行目录内0.3.0哈希一致：`4DB2E164CA6CB4DA9E4D5A861D6CFEFFCF9FD9324A2EE2CB0F2C242B2AC389D1`。

- 科学新世界`geolab-v3-validation-20260912-113325`：在U形谷配置读取22根实际固体柱，2处悬谷（45/35格陡降）与2处两级阶梯（较大级21格）通过方块形态判定及targets索引检查；另37个被改掉形态的候选不发布变体标签。此处没有运行这两种新目标的实体客户端TP。
- 同包六配置回归：地下2966水块/431空气块、461材料块、205水探针、81雪/裸地对照运行240tick保持；6处深槽共169水块；原五类ServerPlayer坐标和位置包传送仍通过。
- 气候新世界`geolab-climate-validation-20260912-113325`：六受管群系/一原版对照，220tick与1000次天气操作等通过。
- Windows OSHI/Perflib错误、SystemReport空值警告仍在；科学服务器一次2066ms/41tick落后。未把日志写成无错误或声称性能验收完成。用户测试实例仍只有0.1.0为可加载GeoLab，未复制本包。

## 前一工作包：稀疏风积雪

已用StaticSnowPlan与WindSnowTransport替换V3的高度阈值/7格随机地表雪。使用区域连续风向、有限源区、首个下风合格雪汇、收支与容量、坡度/凸度/遮蔽/固定太阳坡向保留，再由原版SNOW落块。接口、五层职责、私有参数、限制和测试详见`WIND_SNOW_0.3.0.md`。

- 纯逻辑两套风雪测试通过：1707与3495项断言。定向解析山脊反转风向后积雪换侧，最大4层，迎风侧0；真实地形小图抽样2500点仅9点1层，不能声称全域覆盖率或游戏内厚雪已验收。
- 首轮供量过低导致2500点全部无雪，该失败没有通过降低断言掩盖。取证发现搬运存在但保留与取整后全部不足1层；调整供量后重跑通过。未将该系数伪装为实测降雪数据。
- 真实JAR测试中的全图Atlas与纯测试的有限Grid不同，不能期待两次2500点完全一致；需分别报告，不能混用比例。
- 本工作包不改湖面冰的旧采样算法，不自动清理旧世界冰雪，不新增运行时演化或回填。
- 本次外部检索没有可核验正文，撤回上一轮未核验引文。当前风雪公式属于未经实测标定的教学近似。
- 测试实例只读核查仍仅0.1.0可加载；本次没有复制或部署候选包。下方此前候选哈希仅是其对应历史证据。

本次实际JAR证据：`build/wind-snow-runtime-r1.log`。Gradle check通过，科学审计与气候审计均出现AUDIT_OK、未出现对应AUDIT_FAILED。候选及两个隔离运行目录内0.3.0包SHA256一致：`BDC3BA90258C13CE44E51CB7F763873893F98EED250D5A11A28E030FCCC80C9E`。

- 科学新世界`geolab-v3-validation-20260912-111419`：实际全图Atlas抽样2500点中2499点无雪；有雪锚点周边逐格核验11个1层雪方块和70个裸地对照，全部240tick保持，另各调用50次降水操作保持。
- 同包回归：六配置、6处深槽/161水块、地下2934水块及427空气块、461材料块、197湖水探针与5次ServerPlayer位置包传送通过。只覆盖这些取样，不代表原20地貌变体已完整实现。
- 气候新世界`geolab-climate-validation-20260912-111419`：六受管群系和一个原版对照、220tick、1000次天气操作、光照融化和移除雪不恢复检查通过。
- 日志仍有OSHI/Perflib读取错误与SystemReport空值异常，以及科学审计一次2235ms/44tick落后警告。不宣称性能优化完成、启动日志无错或客户端目视通过。

## 完成声明更正与部署安全

先前把部分V3样本、JAR打包和一次复制称作“核心交付完成”不成立：默认V3缺少原20变体中的大部分和地下水/空隙；六配置差异不足，命令列出一些永远不产生的标签；客户端未验收。不能将这些要求改称可选项以结束目标。

部署副作用已纠正：PCL最近启动的`C:\Users\aaabb\Desktop\.minecraft\versions\26.2-NeoForge_26.2.0.76\mods`原先同时存在0.1.0与0.3.0可加载JAR。进程关闭确认后，已将不完整0.3.0改名为`geolab-0.3.0.jar.unverified-disabled`，仅0.1.0仍为可加载JAR，原0.1.0及备份哈希未变，未修改存档。

误标“release”的两个0.3.0 ZIP及校验文件已加`.unverified`后缀，保留取证，不作为交付。`dist/GeoLab-0.3.0-MC26.2-NeoForge`内的旧验收说明也是未完成历史快照。最终替换必须只留下一个可加载GeoLab，并以完整验收为前提。

## 不变的完整目标

- 高山高寒裸岩、只用原版方块，所有地貌状态只在生成时决定；冰雪位置不可受原版天气自然增减。
- 五级组织真实消费到几何、材料、水文；共享边界与主次谷流向科学相容。
- 保留原20种地貌变体能力，补羊背石、漂砾、截头山嘴、冰碛物/堤等推荐内容与干盆、开放冰斗、钝峰、切穿、干裂隙、无联通等反例。
- 可探索而非排队展示；六profile有对应主题差别；极端在科学约束中选择。
- 原子事件与模块化新参数必须实际消费；物源、岩体与地下导水不可仅挂名。
- 自有最近地貌定位/安全TP、中文参考表，不能列不存在的可生成目标。
- 可游玩新版JAR、版本提升、完整验证、备份后替换确认的测试实例。

## 已有证据（仅覆盖所测范围）

| 部件 | 已取证 | 不能由此声称 |
|---|---|---|
| 旧v2生成链 | 四套旧测试通过 | v3保留了全部旧变体/地下能力 |
| FiveScaleAtlas/HierarchicalDrainage | 全图374544节点、无环终端、规范端口 | 后续切割/沉积后真实地面仍满足全部拓扑 |
| DrainageGeometry | 共享纵剖/端点与流向测试通过 | 所有次级分水岭/细节切割已正确 |
| CausalGraph | 依赖、单位、读写、消耗、预算测试，真实冰斗算子接入 | 只有一个算子即所有地貌都已原子化 |
| StaticBasinSolver | 3517断言、独立阈值泛洪对照、床面只读 | 小网格内分析能证明全局水文闭合或全部湿格安全 |
| ScientificTerrainV3 | 已接到密度/Feature/真实seed；六配置真实块样本、湿/干盆和部分小地物通过 | 原20变体全部迁移、全部形态已完成独立识别 |
| StaticFractureNetwork/StaticHydraulicGraph | 已接到实际密度与AIR/WATER落块；上一工作包核查857个水方块、224个空气方块并运行240tick | 所有洞室、无通路反例、多网络相交与水头冲突已覆盖 |
| BlockWater | 104断言，按整数水位再次泛洪、排除不足一格水柱、不抬坝补水 | 小网格通过即可证明所有实际湖岸稳定 |
| MaterialLedger/MaterialPlan | 411断言覆盖50个沉积体、24个源区、36个漂砾；接受体积实际进入地形 | 取样之外所有侵蚀已入账，全部搬运路径、源区全足迹与年代叠加均已验证 |
| MaterialLayer | 新增500断言：99根柱、33个多格厚材料层；真实JAR检查461个材料块并运行240tick；Gradle check/test注册材料三套测试 | 所有种子/跨界材料体、地下空隙顶板支撑分支与方块体积守恒均已覆盖 |
| 冰雪防护 | 六biome与原版对照，220tick+1000天气操作+光照测试通过 | 旧包测试自动认证每个后续修改包 |
| GeoLabCommands | 纯最近查询对照、实际注册/权限、4次ServerPlayer坐标更新及位置包 | 实体客户端异步命令全流程、所有目标与取消/重载测试已完成 |

真实日志：`build/scientific-runtime-audit-r1.log`、`r2`、`r4`、`r5`；R3失败（FakePlayer网络传送被实现为空方法，后改为真实ServerPlayer与真实listener+输出包截取，不删除坐标断言）。R5包SHA256=`92778D42ABA7E723F63D2645E74D1F9868961EB98E2202757ACBAD04895423AC`。

Gradle的18个任务不是18个独立测试套件。必须按实际verify入口和断言范围列证据；BUILD SUCCESSFUL并不排除运行审计捕获异常后正常退出。

## 当前必须继续完成

1. 补地貌模块/状态与量化判定，不能用未实现标签凑满原20项；使六配置具有实际差别。
2. 完善已接入的物源收支与材料导水：独立核查源区全足迹、搬运路径、连续体积到方块体积的误差、事件DAG接入；扩展地下洞室及真正无联通反例。基岩残余与搬运巨石已经分开，但不能据此声称全部小地物完成。
3. 已补整数水域观测点与未知盆地判定；仍须扩大多种子、边界支持、多湖/多网络相交和体素水域测试。
4. 客户端检查实际视觉/命令流程，特别防止高台、规则圆坑、等宽直渠和强重复图案。
5. 版本绑定的完整覆盖证明、不可伪成功的发布闸门；最后构建、游戏验证和单一JAR部署读回。

## 2026-09-12 深槽与冰雪硬约束复验

- 深槽独立事件及92断言、实际几何消费和真实JAR结果详见`FLOOR_SLOT_0.3.0.md`。最新科学审计通过6个深槽、161个槽内水体素、197个总水样点、2934个地下WATER、427个地下AIR、461个材料块的240tick保持性，以及5次服务端TP；这不等于补齐原20变体。
- 当前候选JAR SHA256：`F4E77113B92C7E5CCC430A9D103D86BD49DC9A6A84554F794AFF4CB154032E59`。工作包与科学/气候隔离服务器加载包哈希一致。
- 气候专项使用新世界`geolab-climate-validation-20260912-105236`，日志`build/static-climate-floor-slot-r1.log`。6个模组群系均`freeze=false snow=false`，寒冷原版对照`freeze=true snow=true`；220自然tick后检查既有冰雪、开水和裸地，另外对三个位置各调用1000次降水逻辑，检查强光随机融化和已移除雪不恢复。降水视觉通过Biome返回NONE检查，尚未实体客户端目视验证。
- 科学/气候日志均有对应AUDIT_OK，无对应AUDIT_FAILED；两个进程均完成保存并退出0。OSHI/Perflib性能计数器错误仍存在，不能称启动日志无错误。
- 第01与第06设计文档已纠正“天气属于原版行为”的歧义：生成决定冰雪位置，模组群系不允许环境冻结/降雪/增厚/随机融化；不通过持续修复覆盖玩家修改。保护按群系而非逐方块来源，因此玩家后来放入这些群系的普通冰雪也不随机融化；主动编辑不被回滚。
- 旧存档中已经形成的整湖冰层没有自动清除。仅凭ICE/SNOW方块不能区分原版误生成、模组计划和玩家放置，未经单独迁移授权不批量修改。
- 雪冰细化事件仍未全部完成：当前V3地表雪含高度阈值与确定性采样，不能将气候拦截通过宣称为多层积雪分布模型已完善。
- 本轮未改动生产Java代码、未向用户测试实例复制候选包。完整目标保持未完成；气候测试通过不解除发布门槛。

## 本机运行条件

- MC26.2 / NeoForge26.2.0.76 / Java25保持不变。
- Gradle开发运行需参数 `-Porg.gradle.java.installations.paths=C:\Users\aaabb\AppData\Roaming\.minecraft\runtime\java-runtime-delta,C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot` 以提供资源工具Java21及游戏Java25。
- 当前为工作区写入权限；Gradle用户缓存和测试实例外部写入需按运行时权限申请。外部web检索多次无正文，关键MC API用已下载的目标版本源码回读。不得以失败的web检索伪造来源。

## 2026-09-12 材料体积落块进展

此前材料只影响高度和最上层调色，现在每个接受的沉积体/漂砾向柱输出`sourceId + minY + maxY + Cover`，通过`HornPeakDensityFunction`同柱缓存传到`AlpineSurfaceFeature`，由低到高替换实际正密度STONE。不替换空气、水和已切出的地下裂隙，不用回填支撑块堵洞；砂砾下方符合原版`FallingBlock.isFree`时改用非重力的原版基质方块。它只在生成Feature执行，不增加运行时地形修复。

- 连续体积账：整数X/Z位置的连续新增厚度求和，区分固体与含孔隙总体积；并非完整沉积学模型。
- 方块层：`floor(before)+1 .. floor(after)`，薄层没有跨过方块边界就不新造方块；叠加时归属于跨过该高度的最后一个材料事件。最终仅替换实际存在的正密度STONE，所以洞隙、整数高度零密度和世界高度裁剪会进一步减少实际块数。
- 材料来源字段目前指接受体的消费ID，可通过物料账追溯源区；并不声称每个方块都保存了独立NBT物源记录。
- 尚未证明全地图方块体积与连续体积完全相等。未来增加洞隙后的物料再分配、粒级/压实过程和输运年代时必须补对应收支，不能把这些限制藏在材质贴图里。
- 纯逻辑日志：`build/v3-material-layers-r1.log`，全部入口通过；目标API编译日志：`build/material-layers-compile-r1.log`，通过。
- 真实JAR日志：`build/scientific-material-runtime-r1.log`已回读。Gradle `check`与六配置隔离服务器审计通过；461个材料块运行240tick保持原状，地下857个WATER和224个AIR保持预期，36个湖面样点稳定，4次真实ServerPlayer传送/位置包通过。服务器正常保存退出；无`GEOLAB_V3_AUDIT_FAILED`。这些取样不是全地图验收，也没有执行实体客户端异步命令检查。
- 本次世界：`geolab-v3-validation-20260912-102847`。工作包与实际隔离服务器加载包SHA256均为`69F9C5EE4A37EE38ACC91FE3A3676A4E2345629BA540998962F415A7C31023B1`。这不是最终交付包，不覆盖旧的气候专用对照测试证据；最后发布仍须绑定最终哈希重跑。
- 日志包含Windows OSHI/Perflib性能计数器读取错误及相关SystemReport空值异常，游戏随后继续启动、审计并正常退出。不能称日志完全无错误；本轮未修改系统计数器配置。
- 测试实例再次只读核查：仍只有0.1.0为可加载GeoLab，未复制本次候选包，未修改用户存档。
- 重力支撑判据来源：`build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`内`net/minecraft/world/level/block/FallingBlock.java`。本轮官方web检索没有返回正文，不伪造网络文献佐证。

## 2026-09-26 22:25：P0b与高山规划桥接增量

- 新增 `src/main/java/com/geolab/worldgen/exhibit/AlpineExhibitCandidateFactory.java`：把已编译的 `AlpineRegionPlanner.Plan` 转为 P0b `ExhibitSelection.Candidate`，绑定配方指纹、计划身份、事件因果关系、材料需求与特殊见证；不放块、不做回退。
- 新增 `AlpineExhibitCandidateFactoryTest`：在固定 5x2 封闭域中验证特殊计划恰为 4/10（即普通:特殊=3:2），候选上下文指纹稳定、资源需求为正、普通结果不伪造特殊见证。
- 定向验证：`AlpineExhibitCandidateFactoryTest assertions=41 special=4`；`compileJava`、`compileTestJava`通过。该桥接尚未接入真实区块提交，不能宣称79组或生产准入已完成。

## 2026-09-26 22:30：r21部署记录

- r21真实图形客户端在Y=-2048、0、4096、6143完成原生准星放置/破坏；服务端确认方块实体、偏移哨兵与恢复均通过。产品哈希为8C33BA4F3528F8BF5A1E55CFA2C841D547F4A02AF9205EDABE9982F9DE0D6881，QA哈希为C5D3C23C33B1521E78A6F1B02EC16D9D9F7CEF013F5D1C4F00DD5650397712BD。
- 产品已部署到用户mods目录，旧包已备份；QA伴随包未部署。该包仍仅代表8192承载和客户端交互证据，GPU光追、科学裸岩生成与生产准入保持未验证/关闭。
## 2026-09-27：米级暂存几何最小准入测试

- 当前代码重新编译通过。新增 `StagedMetrePatch` 的最小测试入口 `verifyStagedMetrePatch`，共7项断言：256列一米采样、禁止越界读取、预算耗尽阻断、宿主指纹变更阻断，以及批准计划的几何关系/见证匹配和异几何拒绝。
- 结果：`STAGED_METRE_PATCH_TEST_OK assertions=7`，Gradle `BUILD SUCCESSFUL`。这只证明暂存几何接口的窄门行为，不证明它已经接入真实区块生成，也不证明P0b的79组、3:2实景结算或完整裸岩专题。
- 为赶工保留最小独立证据，没有重复跑已有米级网络全矩阵；未测的真实世界地形接线、实体方块见证、玩家路线、风雪和最终发布闭环仍明确保持未完成。

## 2026-09-27：当前JAR的8192最小新建/重开闭环

- 为避免把旧r24/r25产物当成当前代码证据，新增最小正向生产探针任务 `runTallProductionScientificProbe`，试验目录按运行ID隔离，产品目录只允许一个当前JAR，并由SHA-256绑定。
- 当前JAR哈希：`63475e314cfebc161b2db5a0d2379ced7178a705bb41ef03089b29756a2762c6`。
- 试验目录：`run-tall-production-scientific-probe/trials/r26b-current-20260927-a/`。
- fresh阶段通过：新建科学世界，实际采样9个地表列，生效范围`Y=-2048..6143`，保存`level.dat`并写入`production-stopped.properties`。
- reopen阶段通过：同一产品、同一世界重新打开，读取保存的科学世界身份，再次确认`Y=-2048..6143`和9个实际地表列，保存并写入`production-reopen-stopped.properties`。
- 这只证明当前JAR的8192承载、科学预设准入、实际地表采样和保存/重开闭环；不证明客户端握手、GPU光线追踪、性能、裸岩专题生成、P0b真实区块接线或第一阶段79组交付。
- 中间一次失败是验收脚本把日志中的`scope=production_*`误匹配为不存在的`phase=*`，随后已修正并以新运行ID重跑；没有覆盖或改写旧证据。

## 2026-09-30：规划生命周期与材料见证增量

- `ScientificPlanningLifecycleNbt`、`ScientificPlanningAccess` 及 `PrimaryLevelDataTallIdentityMixin` 已加入并通过定向运行时验证。`geolab:scientific_planning` 只保存版本、配方指纹、批准指纹和状态；要求存在且匹配8192科学世界身份，普通世界、损坏字段、错配身份和复用高世界指纹均阻断。它不会重建 `ApprovedPlanProvider`，也不会单独授权生成。
- 新世界创建接线已增加 `ScientificPlanningBootstrap`：客户端和专用服务器在新建科学世界时冻结种子绑定的现行 `WorldRecipe`，写入 `PLANNING` 状态和 `pending/<recipe>` 标记；已有世界不通过此新建钩子，重复写入、无法读取种子均不放行。`ScientificPlanningBootstrapTest` 覆盖现行79个内容登记域、每域5个槽位、不可重复和失联设置阻断；它们不是正式空间核算域。当前接线仍未在规划完成前切换正式地形，故不能称为已批准生成。
- `SpatialMetreMaterialLedger` 已绑定有限米级候选：材料身份、证据身份、声明覆盖列数、声明固体体积、支持域和干地形指纹均进入材料指纹；缺账、支持域错配或干地形变化时编译阻断。列数求和并非逐列实体材料抽样，体积尚未与真实侵蚀来源闭合；这是规划期声明账，不是实体方块/最终搬运证明。
- 本轮实际验证：`compileJava compileTestJava verifyScientificPlanningLifecycleNbt` 成功；NBT回执为 `SCIENTIFIC_PLANNING_LIFECYCLE_NBT_OK assertions=5`。`verifyScientificPlanningBootstrap` 成功，回执 `SCIENTIFIC_PLANNING_BOOTSTRAP_OK assertions=9 state=PLANNING approval=false`。`ScientificPlanningLifecycleTest` 为11项断言；`SpatialMetrePlanCompilerTest` 返回 `SPATIAL_METRE_PLAN_COMPILER_TEST_OK`；`NativeMetreColumnSourceTest` 返回 `NATIVE_METRE_COLUMN_SOURCE_OK assertions=21 stage_only=true`。`git diff --check` 无错误。
- 当前阻断仍未改变：米级暂存源尚未接入真实 `ChunkAccess`/区块状态和实体方块写入；`HornPeakDensityFunction` 仍可走旧V3/分析噪声路径；79组实体内容、封闭域3:2最终结算、风雪、路线、G01–G06和同哈希最终JAR均未完成。没有因本轮增量构建或部署发布包。
- 构建中曾出现问题报告文件冲突，但随后使用项目缓存、禁用问题报告的定向命令已成功完成编译与NBT测试；该冲突不是Java源码编译错误，仍不作为完整发布验证。
