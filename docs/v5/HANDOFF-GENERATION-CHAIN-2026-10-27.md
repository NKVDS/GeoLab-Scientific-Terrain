# V5 生成链云端续推与本地交接（历史交接归档——已作废）

> [!CAUTION]
> **2026-11-13 归档作废说明**：本文为 2026-10-27 至 2026-10-31（S1 阶段）的历史交接日志，**其中分支切换指令（`codex/v5-generation-chain-20261027`）、S1 可玩原型新建指令、安装包号及 `0/79` 口径均已作废**。S1 有限域原型现已冻结，项目唯一活跃主线为 S2 高山高寒综合主线，实时状态与命令见 **[`docs/v5/README.md`](README.md)**。

---

*以下为历史冻结原文：*

2026-11-01 接手入口已更新为 [当前远端交接](HANDOFF-2026-11-01.md)，当前安装 [.40 背风积雪](PLAYTEST-40-2026-10-31.md)。下文 `.32` 等“最新”描述均为历史批次，不代表当前状态。

2026-10-31 最新已安装试玩：[.32 F07 新世界启动修复](PLAYTEST-32-2026-10-31.md)。修复 `V5S1FinalWater` 按执行历史 model ID 选择对应 mesh；v18 water solve/compile 聚焦回归556项通过。JAR SHA `8D6BD6B3869B5AEE75D7A3D0188D7C76F8D97383DAB7344DA5578E93B12BDBC7` 已部署并回读，`.31` 备份于实例部署目录。隔离服 `downloadAssets` 阶段阻塞，本批没有 fresh/save/reopen 新证据；不沿用 `.31` 回执。只新建seed73 F07世界，不打开旧世界或玩家存档；GUI/FPS/长飞/OOM及科学校准未验收，完整验收仍为 `0/79`、`0/6`。

2026-10-30 最新源码：[单盆湿耦合](S1-SINGLE-BASIN-WET-COUPLING-2026-10-30.md)。聚焦回归通过（landscape495、单盆991、续算148、S1 scene68598），默认S1指纹不变。显式 `--linear-capacity` 诊断完成12个接受步和12笔回执，随后发现溢口路径 `13:8 -> 14:8 -> 15:8 -> 16:8 -> none` 不再汇入焦点 `12:8:centre` 而拒绝。移动模式保留严格盆地/首接触/出口保护，不是动态湖泊水力，不进入默认生产或试玩；完整湿历史未完成，不打包、不启动UI或新世界，安装仍`.30`。这不是物理湖泊不可能的结论；详见该文档。

2026-10-30 后续源码：[古冰分辨率与有限蓄水续算](S2-NATIVE-RESOLUTION-AND-RESERVOIR-NEXT-2026-10-30.md)。古冰65,536列实测最大降岩1.19毫米，米级变化为0，不新增预设；新增有限蓄水续算148项专项通过，旧静态水文182/标量119164、重建/时间线、S2及S1回归通过。重复供水事件全更名漏洞已由失败回归复现并修复。只支持干燥执行床面与保守无歧义续算，未耦合当前S1湿润/材料历史；下一门槛限单盆唯一溢口的雨水/出流/水下侵蚀处理，不扩大为多盆水力。没有新包、安装或世界操作，当前安装仍为`.30`，完整验收0/79、0/6。

2026-10-30 当前已安装 [.30 继承开放浅凹](PLAYTEST-30-2026-10-30.md)，模型 `v5-s1-inherited-open-hollow-history-v17`。初态减去最多4m平滑开放基岩浅凹，精确无凹对照保留岩槛、同一上下文、四阶段历史及其他输入；不主张湖盆、积水、冰川成因或校准，不扩展湖泊求解器。浅凹80153项及其他聚焦回归通过，指纹`8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337`；包检查通过（5234850 bytes，2445 classes/65 JSON，SHA `971470848A426610859BD756EAD21CCB23904FA6731CB42D71A70AD4559A9317`）。实际Sodium0.9.2/Iris1.11.4无窗口类探针65628项与缺失模组对照均通过；不证明渲染客户端。

`.30` trial `playtest30-open-hollow-20261030-a`真实可玩世界fresh/保存/独立JVM reopen通过，读9/10全高区块、18874368/20971520方块，16处保存编辑读回；4处浅凹原生点/4处修改拒绝，最小降岩0.9432998551353649m，观察 `/tp @s -30 1073 -32`，浅凹清单fresh/reopen同SHA `c63f0a9ddee6009463c552e918c0093db7d07f6d06c808ea72ecc47b2d3620db`，精确无凹历史`38162cda4b0aadb1d2d95f8647489deeb5953c9b571513c10844f12eefc2f543`。保留岩槛4点/4处拒绝，观察 `/tp @s 36 1019 4`，对应清单/无槛控制详见`.30`记录。快照峰值8、flush后活动写0，未重跑detached native-NBT，`exploration=false`。fresh/reopen停机`Saving worlds`至首条`Saving chunks`约7.923/1.794秒，未捕获栈，不归因于`awaitSnapshotCapacity`；历史约5秒快照容量等待仍未解决。原PCL2已安装`.30`，唯一活动GeoLab及安装SHA已回读一致；旧`.29`备份于实例`playtest-backups/deploy-20261030-200958/original-geolab-jars`，Sodium/Iris及三个设置哈希不变。只新建seed73、科学区域地形（V5 S1 可玩原型）世界，不迁移玩家存档。实际客户端/FPS/着色器/长飞/OOM未验证，完整验收`0/79`、`0/6`。

2026-10-30 历史安装 [.29 继承岩槛](PLAYTEST-29-2026-10-30.md)（已备份），模型 `v5-s1-inherited-rock-sill-history-v16`，指纹 `585b9e79a37fb49027178c99454d62836866faab37f419ac9c8287a4b68a1ddb`。有界未校准岩槛只进入初态，保留既有四阶段历史及拒收条件，不证明冰川成因；F04/S18仅部分，完整验收仍`0/79`、`0/6`。以下`.29`数据均为该历史批次；现有v16世界保留`.29`，不要用`.30`打开。

`.29`包检查（5233458 bytes，2444 classes/65 JSON）、岩槛224627项专项、其他聚焦回归及带/不带Sodium/Iris无窗口类探针通过。trial `playtest29-rock-sill-20261030-c`真实可玩世界fresh/保存/独立JVM reopen通过；reopen读10个全高区块、20971520方块，16处保存编辑读回，4处岩槛点/4处修改拒绝，最小局部切深0.03897546249538664m，观察 `/tp @s 40 1018 8`。同包SHA `00F13CD186284A748E9B11661D67C4356BF9AF0E083485B9885FC50FE5DF7621`；`.29`未重跑detached native-NBT，不沿用`.28`夹具冒充本包证据。此前QA编译/空对照失败及修正见`.29`记录。

当时`.29`已安装原PCL2，mods唯一活动GeoLab包及安装SHA已回读一致；旧`.28`备份于实例`playtest-backups/deploy-20261030-194453/original-geolab-jars`，Sodium/Iris及三个设置哈希不变。该批新建seed73、科学区域地形（V5 S1 可玩原型）世界，观察 `/tp @s 40 1018 8`；不要用`.29`打开旧v15世界，旧世界继续用`.28`。trial c fresh停机仍有5.0022041秒`awaitSnapshotCapacity`等待，trial b另有5.002824秒`SavedDataStorage.saveAndJoin`等待，均未宣称修复。没有GUI或玩家存档操作；未验证GUI/着色器/长飞/FPS/OOM或科学校准。以下`.28`按历史批次保留。

2026-10-30 历史源码 [.28 崩落后流水再搬运](PLAYTEST-28-2026-10-30.md)，默认模型 `v5-s1-post-failure-fluvial-reworking-history-v15`：90% 暖湿风化/流水/扩散 → 干燥崩落与 talus → 10% 湿润流水/扩散 → 干燥 talus 收尾。初始网格和物理参数保持；10% 是未校准工程情景，不是实测百年高山速率。父任务已观察到纯测试套件 `BUILD SUCCESSFUL in 56s`，reworking 27项、场景68598项；该批指纹 `2a39482c74c38f45adc12d8521a79c7868c7240fdfbdeb0644665bd78ba63037`。详细计数及物料账见 .28 文档。见证17点（12升、1不变、4降），保留遗漏92项仅构成保守下界，不证明混合物源。`.28` 必须新建世界，v14 存档严格拒收，旧世界继续使用 `.27`。

`.28` JAR 已构建并通过包检查（SHA-256 `53EA829AD163FAE9844571819F03B15BBB6FF5AF8849F4E7EE1DDDD1B74D32E7`，5232012 bytes，2443 classes/65 JSON）；实际 Sodium0.9.2+Iris1.11.4 变换类探针及缺失模组对照均约20秒通过。隔离真实可玩世界 fresh/保存/独立JVM reopen通过，分别读9/10个全高区块、18874368/20971520方块，16处保存编辑读回；被动均匀混合逐源示踪、47源/50受体及4处再搬运原生点通过，2697条投影遗漏不计成功，`voxel_exclusive=false`。QA空库存极小转移修正未改生产容差，失败a/b试验仅保留诊断。world任务成功后组合调用因旧隔离`.10` JAR拒收而整体失败；移出并保留旧包后，独立native-NBT fresh/reopen任务31秒通过，`actual_world=false`，不可混同真实世界证据。

2026-10-30 开发实验补记：[facet-talus v1/v2/v3 拒收记录](S1-FACET-TALUS-EXPERIMENT-2026-10-30.md)。v1 默认耦合场景耗尽256轮；有界方向子集修正及部分覆盖诚实性审查后，当前 v3 仍因没有可接受的面坡下降方向而返回 `TIME_STEP_UNRESOLVED`，终端试算完整回滚。局部夹具111项和实际场景拒收10项通过仅证明约束/拒收，不是新地形验收。该 facet 路线仍未启用；`.28` 使用既有图算子，不扩大为无界求解器前置。

历史安装试玩 `.28`：当时原PCL2 `26.2-NeoForge_26.2.0.76` 实例仅一个GeoLab `.28`，安装SHA与上文一致；旧`.27`备份在实例 `playtest-backups/deploy-20261030-191059/original-geolab-jars`，Sodium/Iris及三项设置哈希不变。该批须新建种子73、V5 S1可玩预设世界；再搬运源点 `/tp @s -67 1137 -128`，受体 `/tp @s -18 1091 -121`。未打开窗口、控制桌面或操作玩家存档。本轮保持 `codex/v5-generation-chain-20261027`，未提交或推送；fresh保存仍有5.002秒等待，未跑连续探索，客户端画面、长飞/FPS/OOM及科学校准仍未验收，完整内容仍为0/79、0/6。精确回执及限制见[.28记录](PLAYTEST-28-2026-10-30.md)；[.27 Sodium修复](PLAYTEST-27-2026-10-29.md)及下文更早批次保留为历史。

日期：2026-10-27，Asia/Shanghai；本地门禁补证日期：2026-10-29。范围：已有 TALUS 物料链的受体观察点、定位、现场核对及重开门禁。**正式 MC/QA 编译、有限/可玩两模式真实新建与独立 JVM 重开已通过；完整内容验收仍为 0/79、配套 0/6。**

## 1. 分支判断与交付身份

2026-10-29 历史 `.19` 交付：当时已构建并安装到原 PCL2 实例，安装包 SHA、备份、同包可玩/有限新建重开门禁及用户测试步骤见 [PLAYTEST-19](PLAYTEST-19-2026-10-29.md)。新增 `debris_uplift` / `debris_control` 和中文前后剖面；QA 通用标签循环已改用 `isDebrisLabel`，避免新标签缺失见证。该批次未提交/推送；下文 `.18` 保留为此前 QA 批次，不代表最新安装包。

- 仓库：`NKVDS/GeoLab-Scientific-Terrain`。
- 最新 V5 源分支：`codex/v5-s1-minimal-scene-20261024`。
- 本轮起点：`cdf79f72df0a86f8699eacd48eaaa7fa451b7b2c`，2026-10-27 18:54:42 +08:00，`Implement V5 S1 terrain continuation and debris witness`。
- 本轮工作分支：`codex/v5-generation-chain-20261027`；交付提交以该分支实际 HEAD 为准。
- 已用 `git ls-remote`、全分支 fetch 和提交日期交叉核对。`main` 仍为 10 月19日的 `8cf4765`，`codex/complete-causal-migration` 为10月20日的 `6989a1c`；它们不承载本轮 V5 现状。环境最初自动提供的本地 `work` 也停在 `8cf4765`。
- 使用 V5 统一文档与 S1 实施记录指导开发，没有沿旧 V4 因果迁移路线继续补前置。

## 2. 本轮完成的生成链接缝

```text
已执行的有限历史 / TALUS 逐笔库存
  → 同一历史、网格、构成模型绑定的受体账
  → 受体控制体内确定的一米列观察点
  → 现有 /geolab 定位与传送候选
  → 读取当前原生砂砾、雪盖及上方状态
  → 隔离专服现场清单 / 保存 / 独立 JVM 重开门禁（已运行通过；范围见批次回执）
```

1. `V5S1DebrisFeatureWitness` 当前为 witness-v3。不可变 `ProjectionSite` 除节点、走廊、局部/世界坐标、地表 Y 与雪层外，还保留同一原始 `pointBasis` 的 terminal 前/后连续地表剖面、整数地表高度及带符号整数变化；这是点插值观察，不是整块方块的物料分配。
2. 原方框搜索只保留为候选范围。实际归属按冻结三角网格的最大重心基函数权重判断，共边相同权重以节点 ID 确定归属，避免邻近控制体的砂砾替该受体作证。
3. 默认 seed73 得到69处观察点、9条连通走廊、0个投影遗漏；保留1324笔 TALUS 转移。归属回归排除8060处相邻控制体的砂砾列。65处坐标位于有限模式既有搜索边界内，4处在该边界外；可玩模式仍只搜索这批有限域科学点，不把域外解析地形当证据。
4. 现有观察标签新增 `debris_receiver`。后台搜索只准备一次见证，取消可进入投影编译；最终服务器线程使用已绑定见证读取目标方块，不重复计算完整走廊和投影。既有雪、裸岩及材料接触标签保留。
5. 新增 QA-only `V5S1DebrisWorldProbe`：逐一读取可达点的完整砂砾柱及基岩接触；临时替换一个表面并恢复，检查定位拒绝已改变的原生砂砾；输出现场 TSV、指纹及摘要。重开前要求现场所在 Anvil 区块已经保存为 FULL，重开现场清单必须与新建清单一致。
6. `verifyV5S1WorldStorage` 已要求对应成功标记、实际点数、负对照、现场文件以及 fresh/reopen 指纹/摘要一致。2026-10-29 已在全新隔离 ID `debris-sites-finite-20261029-a` 与 `debris-sites-playable-20261029-a` 通过；原始日志、回执和 TSV 见 [本机原生证据](../feedback/evidence/V5-DEBRIS-SITES-NATIVE-20261029/README.md)。

这些点说明“有净 TALUS 输入的受体控制体内存在沉积列”。它们不证明整块砂砾仅由该节点的 TALUS 来源构成，不证明源疤、锥裙形态、崩落轨迹或参数科学校准。点定位也不构成安全行走路线验收。

v3 观察增量只复用既有 terminal TALUS 库存与冻结网格：默认 seed73 的 69 个站点中，38 个整数地表高度上升、31 个不变、0 个下降，均来自混合三点基底。它没有写入世界、改变求解器或新增地形过程，因此不计为新的 F08/M06/S27 内容完成。

## 3. 本轮验证与限制

云端曾在解析 `net.neoforged:neoform-runtime:2.0.27` 时被 `maven.neoforged.net` HTTP403 阻断，未改网络策略或绕过代理。本机缓存具备完整依赖，2026-10-29 使用 `--offline` 完成正式编译及 QA 编译；首轮 QA 编译发现 NeoForge 26.2 的 `ChunkPos` 不接受 `BlockPos`，已改为对 X/Z 使用 `Math.floorDiv(coord,16)` 后通过。该处修正仍是未提交源码改动。

因此采用明确限域的覆盖层验证：编译本轮不依赖 MC 的 witness、search 和测试源码，以仓库保留的历史 `.17` 产品 JAR 提供其他类。其 SHA-256 为 `3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`。这不是当前整仓源码编译或新产品包，也不验证 MC API、Mixin、客户端或新增 QA 世界门禁。

| 验证 | 结果 / 边界 |
|---|---|
| witness 回归 | 360项；归属、唯一坐标、遗漏、绑定和确定性 |
| 观察搜索回归 | 26项；最近点、边界、预算、编译中取消、见证绑定、标签与外域隔离 |
| S1 场景 | 67482项；历史指纹保持 `.17` 的 `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7` |
| 雪 | 65601项；`calibrated=false` |
| 可玩外延 | 622779项；域外仍为临时解析场 |
| 独立 S2 古冰夹具 | 9项；不代表接入 S1 或科学校准 |
| v3 受体地表剖面观察 | 719项见证回归、26项观察回归；只证明同一基底的 terminal 前/后点插值，不证明方块物源或锥裙形态 |
| Gradle 新任务配置 | 见证据目录任务帮助日志；不代表任务依赖已解析 |
| MC/QA 源码全编译、新 JAR、真实现场/重开 | 本机通过；QA 修正及 `.18` 隔离候选包见原生证据目录 |
| 客户端长飞、FPS、OOM、完整79项 | 未验收 |

初次扩展场景回归发现旧测试把新增标签当成普通裸岩列进行穷举。已把原三种列标签与受体站点的独立最近点 oracle 分开，并将两项碎屑专项接入 `check`。失败日志保留，未将其冒充通过。

原始结果、投影坐标及编译边界见 [本轮证据](../feedback/evidence/V5-DEBRIS-SITES-20261027/README.md)。没有生成或替换玩家 JAR，没有修改玩家世界或启动器。

## 4. 本地接手顺序

先保留本地已有改动，再取得工作分支；不要用旧 `main` 覆盖本地 V5 工作树。

```powershell
git fetch origin refs/heads/codex/v5-generation-chain-20261027:refs/remotes/origin/codex/v5-generation-chain-20261027
git switch --track origin/codex/v5-generation-chain-20261027
git status --short --branch
git rev-parse HEAD
java -version
```

使用 Java25、MC26.2、NeoForge26.2.0.76。先执行正式源码/专项验证：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 compileJava compileTestJava verifyV5S1DebrisFeatureWitness verifyV5S1DebrisObservation verifyV5S1Scene verifyV5S1Snow verifyV5S1PlayableContinuation verifyV5S2PaleoGlacier
```

再在两个全新隔离运行 ID 上执行有限与可玩模式的真实新建/独立 JVM 重开：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 verifyV5S1WorldStorage -Pv5WorldRun=debris-sites-finite-20261027-a
.\gradlew.bat --no-daemon --no-configuration-cache --no-parallel --max-workers=2 verifyV5S1WorldStorage -Pv5WorldRun=debris-sites-playable-20261027-a -Pv5WorldPlayable=true
```

若该 ID 已有测试世界，改用新 ID，保留原证据。沿用既有无窗口 QA 和资源限制，不需要本批先复跑64目标长程探索。检查 `run-v5-s1-world-verification/trials/<ID>/`：

- `debris-sites-fresh.tsv`、`debris-sites-reopen.tsv` 内容一致；receipt 的 witness、sites摘要、点数及遗漏数一致。
- 两轮均出现 `V5_S1_DEBRIS_WORLD_OK`，实际可达点数为正，`altered_surface_rejections=1`。
- 原有 `V5_S1_WORLD_OK`、`V5_S1_WORLD_SAVED`、包哈希及保存压力门禁仍通过。

正式重建前请按本地候选包管理约定分配新包身份，记录实际 SHA-256；不要将本轮源码打成同名 `.17` 后与历史包混用。生成模型未变化，不需要因观察功能改写已有历史指纹。

## 5. 本地观察及下一处停止点

seed73 新测试世界中可用现有命令：

```text
/geolab list
/geolab locate debris_receiver
```

首个确定投影样例是节点 `10:10`，走廊3，世界坐标 **X=30、砂砾表面Y=1031、Z=24**，当前投影无雪。完整69点见 [坐标表](../feedback/evidence/V5-DEBRIS-SITES-20261027/projected-sites.tsv)，明确标记 `native_world=false`；坐标仅是本轮模型投影，正式现场读取结果由上述新门禁产生。

下一步不再增加见证框架：应从已有碎屑链选择一个窄内容切片，优先“物源—输送—停积/搬出—容纳空间”的可观察几何（明确反例），并先写最小模型契约再实现。崩解源疤、锥裙多样性、离散块石、湿碎屑/湖泊耦合及现实参数校准均保留为后续；S27、F08、M06及配套项继续保持部分/未验收。
