# GeoLab：科学教学地理地形生成模组

2026-11-07 当前默认生成：[v13 连续坡降分流与自适应源头追溯](docs/v5/S2-FACET-RUNOFF-V13-2026-11-07.md)。
末期径流改为局部三角坡面上的最多两向分流，避免单方向D8在平面坡上的45°跳向；
按实际上游依赖追溯源头，取代原八格汇水限制。四处既有样本均真实下切，旧v12归档
16384柱精确一致，54组纯Java回归通过。四米重建、早期D8过程和搜索安全上限仍在，
不宣称所有沟痕已解决或已完成角峰。尚无Minecraft类型编译/运行，开销与边缘检查见记录。

2026-11-07 当前默认生成：[v12 有限源头径流下切](docs/v5/S2-BEDROCK-RUNOFF-V12-2026-11-07.md)。
在v11实际地面上增加覆盖屏蔽、有限剩余岩层约束的径流剥离，材料进入下游覆盖物，雪面
随新地面更新。四处既有样本最大下切1.17—1.67米；52组纯Java回归通过，旧v11归档
12288柱精确一致。仍有D8/四米网格与有限汇水预算痕迹，未解决规律沟痕或完成自然沟谷，
无Minecraft类型编译/运行。冷9区块模型采样约慢32%—39%，参数未校准，详见记录。

2026-11-05 当前已安装试玩为 [`.43` S2 生成性能修复](docs/v5/S2-GENERATION-PERFORMANCE-2026-11-05.md)：
记录中的同范围 47 区块 fresh 批次由 `.41` 的 46,266 ms 降到 1,756 ms，独立重开为
305 ms；这是隔离服务器回执，不是图形客户端入世计时。47 区块均达 FULL，详细逐方块
等价核对只覆盖目标区块；另一次四线程冷 9 区块 741.763 ms，53 项等价检查通过。
原实例 `.42` 已备份，另三个模组未变。GUI、长飞和峰值内存仍未验收。
角峰续推与负结果见[共享岩石账及剩余缺口](docs/v5/S2-SHARED-ROCK-AND-HORN-GAP-2026-11-05.md)；
尚未形成角峰，也未将新的诊断代码加入已安装包。

2026-11-02 历史编程续推：[物源—搬运—堆积观察路线](docs/v5/OBSERVABLE-DEBRIS-CORRIDOR-2026-11-02.md)。已有地形上新增来源关联、连续剖面与选站观察命令，十四组纯模型回归通过；继续以编程及静态检查推进，地形/存档身份不变，当时未安装新试玩包。

2026-11-01 历史源码续推见 [v36 三项完成与验证边界](docs/v5/V36-THREE-TASK-COMPLETION-2026-11-01.md)：512米排水场景、版本化配方与有限/可玩入口已接线，十二组实际模型回归通过；该批正式游戏验证和新包安装未执行。源码交付分支为 `codex/v5-plan-progress-20261101`；其“当前安装 `.40`”仅属于当时记录。

2026-11-01 历史交接见 [远端接手记录](docs/v5/HANDOFF-2026-11-01.md)。当时已安装版本为 [.40 背风积雪](docs/v5/PLAYTEST-40-2026-10-31.md)，以下 `.32` 等状态为更早历史记录；不能用该段覆盖上方 `.41`/`.42` 状态。

2026-10-31 最新已安装试玩 **[.32 F07 新世界启动修复](docs/v5/PLAYTEST-32-2026-10-31.md)**：按已执行历史 model ID 绑定 v18 水文网格，聚焦回归 `checks=556` 通过。JAR SHA `8D6BD6B3869B5AEE75D7A3D0188D7C76F8D97383DAB7344DA5578E93B12BDBC7`，已部署至原 PCL2 实例，`.31` 已备份。`.32` fresh/save/reopen 因资产下载阻塞尚无新证据，不沿用 `.31` 回执；不打开旧世界或玩家存档，完整验收仍 `0/79`、`0/6`。

2026-10-30 历史已安装试玩 **[.30 继承开放浅凹](docs/v5/PLAYTEST-30-2026-10-30.md)**（v17）：初态减去最多4m平滑开放基岩浅凹，精确无凹对照保留岩槛和同一历史/输入；不主张湖盆、积水、冰川成因或校准。浅凹80153项、其他聚焦回归、包检查、带/不带Sodium-Iris无窗口类探针及真实世界新建/保存/独立JVM重开通过；4处浅凹点/4处修改拒绝，16处保存编辑读回。原PCL2已安装`.30`、唯一活动GeoLab及SHA已回读，旧`.29`备份，Sodium/Iris和三个设置哈希不变。只新建seed73、科学区域地形（V5 S1 可玩原型）世界，不迁移玩家存档；浅凹 `/tp @s -30 1073 -32`，岩槛 `/tp @s 36 1019 4`。`.30` fresh/reopen停机日志间隔约7.923/1.794秒、无栈不归因；历史约5秒快照容量等待仍未解决，客户端/FPS/着色器/长飞/OOM未验收，完整验收仍`0/79`、`0/6`。

2026-10-30 历史安装试玩 **[.29 继承岩槛](docs/v5/PLAYTEST-29-2026-10-30.md)**（v16，已备份）：未校准初态岩槛交由既有四阶段历史演化，不代表计算出的冰川成因。224627项专项、包检查、带/不带Sodium/Iris无窗口类探针及真实世界新建/保存/独立JVM重开通过；4处岩槛原生点、4处修改拒绝、16处保存编辑读回。当时原PCL2安装SHA已回读一致，旧`.28`备份，Sodium/Iris及三个设置哈希不变。该批新建种子73、科学区域地形（V5 S1 可玩原型）世界，岩槛观察 `/tp @s 40 1018 8`；现有v16世界保留`.29`，不要用`.30`打开，旧v15世界继续用`.28`。fresh停机仍有5.0022041秒快照容量等待，未验证GUI/FPS/着色器/长飞OOM，完整验收仍`0/79`、`0/6`。`.29`未重跑detached native-NBT夹具，不能沿用`.28`作为本包证据。

2026-10-30 历史安装试玩 **[.28 后失稳流水再搬运](docs/v5/PLAYTEST-28-2026-10-30.md)**（v15，旧v15世界兼容包）：已有算子组成四阶段历史，[facet 实验](docs/v5/S1-FACET-TALUS-EXPERIMENT-2026-10-30.md)仍为no-go、未启用。纯测试、包检查、实际Sodium/Iris及缺失模组无窗口类探针、真实可玩世界新建/保存/独立JVM重开、被动逐源示踪及4处再搬运原生点通过；16处保存编辑读回，独立native-NBT夹具另行通过。当时原PCL2安装SHA已回读一致，旧`.27`备份，其他模组及设置哈希不变。该批须新建种子73、V5 S1可玩预设世界；v14旧世界继续使用`.27`。再搬运源点 `/tp @s -67 1137 -128`，受体 `/tp @s -18 1091 -121`。保存仍有5.002秒等待，未验证GUI/FPS/着色器/长飞OOM及科学校准，完整验收保持 `0/79`、`0/6`。包身份、证据边界及试玩步骤见[.28记录](docs/v5/PLAYTEST-28-2026-10-30.md)，当前交接见[本地接手](docs/v5/HANDOFF-GENERATION-CHAIN-2026-10-27.md)。

2026-10-29 历史安装试玩 **.27**：[Sodium 共享存储崩溃修复与回执](docs/v5/PLAYTEST-27-2026-10-29.md)。已用原实例同版本 Sodium/Iris 在无窗口环境复现旧崩溃，再通过修复后的兼容回归、无 Sodium 对照及同包新建/保存/独立重开；当时原 PCL2 安装哈希已回读，旧 .26 已备份。地形模型仍为 .26 的 v14，旧世界观察坐标沿用[地形试玩说明](docs/v5/PLAYTEST-26-2026-10-29.md)。实际客户端画面、长飞/FPS/OOM仍待用户核验，完整验收保持 `0/79`、`0/6`。

## 2026-10-29 .19 历史试玩交付

`.19` 已安装到原 PCL2 `26.2-NeoForge_26.2.0.76` 实例，旧包已备份。新增碎屑整数地表升高/不变对照点定位及中文模型剖面提示；同包可玩与有限模式的新建/独立重开通过。请按[试玩步骤与安装回执](docs/v5/PLAYTEST-19-2026-10-29.md)新建 seed73 可玩世界。此增量便于核验已有过程，不新增锥体物理；客户端长飞/FPS/OOM及科学校准仍未验收，保持 `0/79`、`0/6`。

## 2026-10-27 V5 生成链续推

最新 V5 工作分支为 `codex/v5-generation-chain-20261027`。[本地接手文档](docs/v5/HANDOFF-GENERATION-CHAIN-2026-10-27.md)记录69个 TALUS 受体观察点及本机正式编译、有限/可玩隔离世界保存重开门禁。`.18` 仅为本轮 QA 候选包身份，未部署或发布；客户端、科学校准和完整内容验收仍未完成，保持 `0/79`、`0/6`。以下按原日期保留历史批次状态。

## 2026-10-24 V5 S1 实施启动

已在独立分支 `codex/v5-s1-minimal-scene-20261024` 开始源码实施：[首批模型、原生存储验证与未完成项](docs/v5/S1-IMPLEMENTATION-2026-10-24.md)。当前为部分工程原型，**不是已完成 S1 或可安装 V5 发布包**；新世界入口、现代水体及真实保存重开/客户端仍待实现验收。以下 10 月 23 日说明保留为设计批次记录。

## 2026-10-23 V5 生成体系设计

后续生成开发转向 **V5 重新设计与实现**，不再以继续修补 V4 自然生成为主线。[V5 系列文档](docs/v5/README.md)统一说明科学基础、七层空间职责、生成器与检查器、生成流程、扩展性能和开发验收。早期“仅完成设计文档”的状态已由后续 S1/F07 源码与独立试玩记录更新；完整 V5 内容验收仍未完成。

下方 V4 及因果迁移记录保留为历史证据；其中旧开发路线不再指导 V5。模组编写必须核对实际 Minecraft `26.2`、NeoForge `26.2.0.76` 及对应源码，旧代码不能直接作为接口权威。

## 2026-10-19 Source Checkpoint（历史）

The current development snapshot and its limitations are recorded in
[the remote sync handoff](docs/handoff/REMOTE_SYNC_2026-10-19.md).
It includes the October 18 causal development tree, not just the older
playtest described below. M0-M7 remain partial; this is not a new tested release.
The historical statement below about a parent Git root no longer applies:
this project now has its own Git repository.

GeoLab 为 Minecraft 生成用于科学教学的地理景观。**本分支当前交付的是高寒 → 高山 → 裸岩专题的科学地表/地下原版材料改造；代码与正式门禁已通过，实际游戏验收仍待做。**

## 当前使用的分支（2026-10-06）

- 仓库：`NKVDS/GeoLab-Scientific-Terrain`。
- 实际分支：`codex/79-groups-first-batch-20261005`；不是历史 `codex/v4-natural-rebuild-20261005` 或 `main`。
- 本轮正式 CI 通过的代码提交：`f241965951fb56951bab63b01162d8ee5038b44b`；之后交付/交接提交只更新文档和证据。
- 材料实验模型：`v4-regional-alpine-geological-materials-1m-experiment-v2`，XYZ 为 1 格＝1 米。
- 世界承载：`Y=-2048..6143`；海平面：`-1024`；自然地表包络：`-1500..4000`。
- 全部采用原版方块；三维地质历史、材料语义和物性独立于视觉代理，沉积受实际料源和粒级库存约束。

**本地测试或交给其他代理时，首先读[最新完整交接文档](docs/handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md)。**它包含准确分支、构建产物、GUI 入口、固定场景、源码地图、验收缺口和失败排查。交付文档提交会继续前进，实际最新 SHA 用 `git rev-parse HEAD` 与远端分支核对。

## 接手入口与状态

1. [本地测试与代理交接](docs/handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md)
2. [已批准的六批科学材料开发方案](docs/implementation/SCIENTIFIC_SURFACE_SUBSURFACE_MATERIALS_PLAN_2026-10-06.md)
3. [每批实施记录及验收边界](docs/implementation/MATERIALS_IMPLEMENTATION_2026-10-06.md)
4. [最新正式 Java25/MC26.2/NeoForge 门禁证据](docs/implementation/evidence/2026-10-06-materials-batch6-java25.txt)
5. [此前区域湖泊/父水预算交接](docs/handoff/HANDOFF_REGIONAL_ALPINE_LAKES_2026-10-06.md)
6. [79 组整组游戏证据清单](docs/implementation/PHASE1_BARE_ROCK_CHECKLIST.md)与[完整文档目录](docs/README.md)

前五批代码/正式门禁已通过；第六批地貌水文耦合、雪层、兼容与真实 Minecraft section 存储门禁已通过。仍缺本期客户端露头/剖面、流体与重力 tick、玩家修改保护、完整世界保存重开和实测性能，所以材料改造尚未整体验收，79 组不据此增加完成勾选。完整全球自然世界生产历史仍有独立未完成门槛，不能继承本区域路线的通过。

## 拉取和构建

```powershell
git clone --branch codex/79-groups-first-batch-20261005 --single-branch https://github.com/NKVDS/GeoLab-Scientific-Terrain.git GeoLab-Scientific-Terrain
cd GeoLab-Scientific-Terrain
git status --short --branch
git rev-parse HEAD
.\gradlew.bat --no-daemon compileJava compileTestJava jar
```

固定环境：Minecraft Java 26.2、NeoForge 26.2.0.76、Java 25、Gradle wrapper 9.2.1；以 `gradle.properties`、`build.gradle` 和 wrapper 为准。普通产品为 `build/libs/geolab-0.3.8-playtest.1.jar`，请计算实际 JAR SHA-256；旧 `dist/` 包不是本轮新材料构建。QA 伴随包不装进普通试玩实例。

正式验证先运行：

```powershell
.\gradlew.bat --no-daemon compileJava compileTestJava verifyMinecraftSectionStorage
```

随后执行交接文档第 6 节列出的全部材料/区域合同任务。成功的[正式 CI](https://github.com/NKVDS/GeoLab-Scientific-Terrain/actions/runs/37463649237)明确属于这些任务，不等于整仓库 `check`、全世界生产或游戏验收。

实际测试须新建“科学的区域地形”，打开自定义配置并显式选“科学材质（实验）”。只选“高寒高山裸岩”仍走区域 V3，预设默认 profile 也不会自动改为新材料模型。旧保存身份不静默迁移，创建仍执行既有 8192 平台与世界身份准入。

## 历史说明与源码位置

主要实现位于 `src/main/java/com/geolab/`：`worldgen/geology/` 为三维地质、物性及来源，`worldgen/natural/` 为区域/历史与水文生产路线，`worldgen/metre/` 为材料、原生列与快照；配置、世界身份、Mixin 接线和资源也包含在本分支。

2026-10-05 自然重建资料、旧 V4 试玩包和 0.2.x/0.3.x 说明按原时间保留。其“当前”“最新”、历史失败或旧包成功不能覆盖本文链接的对应路线证据。查看旧全球生产缺口时可读[当时的自然重建记录](docs/implementation/NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md)，不能把它当本轮区域材料已经失败或已经通过的证明。

提交前用 `git rev-parse --show-toplevel` 确认工作树，按明确文件范围暂存；不要清理、重置或强推覆盖用户和其他工作树的改动。
