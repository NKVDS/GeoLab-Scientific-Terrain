# V5 生成链云端续推与本地交接

日期：2026-10-27，Asia/Shanghai。范围：已有 TALUS 物料链的受体观察点、定位、现场核对及重开门禁。**本轮完成源码与独立模型/搜索验证；正式 MC 编译及新增真实世界门禁待本地执行。完整内容验收仍为 0/79、配套 0/6。**

## 1. 分支判断与交付身份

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
  → 隔离专服现场清单 / 保存 / 独立 JVM 重开门禁（已接线，待运行）
```

1. `V5S1DebrisFeatureWitness` 新增不可变 `ProjectionSite`：节点、走廊、局部/世界坐标、地表 Y 与雪层均进入 witness-v2 指纹。
2. 原方框搜索只保留为候选范围。实际归属按冻结三角网格的最大重心基函数权重判断，共边相同权重以节点 ID 确定归属，避免邻近控制体的砂砾替该受体作证。
3. 默认 seed73 得到69处观察点、9条连通走廊、0个投影遗漏；保留1324笔 TALUS 转移。归属回归排除8060处相邻控制体的砂砾列。65处坐标位于有限模式既有搜索边界内，4处在该边界外；可玩模式仍只搜索这批有限域科学点，不把域外解析地形当证据。
4. 现有观察标签新增 `debris_receiver`。后台搜索只准备一次见证，取消可进入投影编译；最终服务器线程使用已绑定见证读取目标方块，不重复计算完整走廊和投影。既有雪、裸岩及材料接触标签保留。
5. 新增 QA-only `V5S1DebrisWorldProbe`：逐一读取可达点的完整砂砾柱及基岩接触；临时替换一个表面并恢复，检查定位拒绝已改变的原生砂砾；输出现场 TSV、指纹及摘要。重开前要求现场所在 Anvil 区块已经保存为 FULL，重开现场清单必须与新建清单一致。
6. `verifyV5S1WorldStorage` 已要求对应成功标记、实际点数、负对照、现场文件以及 fresh/reopen 指纹/摘要一致。这些新门禁尚未运行，不能登记为成功。

这些点说明“有净 TALUS 输入的受体控制体内存在沉积列”。它们不证明整块砂砾仅由该节点的 TALUS 来源构成，不证明源疤、锥裙形态、崩落轨迹或参数科学校准。点定位也不构成安全行走路线验收。

## 3. 本轮验证与限制

云端已准备 Java25（OpenJDK25+36）与 Gradle9.2.1。正式构建在解析 `net.neoforged:neoform-runtime:2.0.27` 时被 `maven.neoforged.net` HTTP403 阻断，尚未进入 Java 编译；未改网络策略或绕过代理。

因此采用明确限域的覆盖层验证：编译本轮不依赖 MC 的 witness、search 和测试源码，以仓库保留的历史 `.17` 产品 JAR 提供其他类。其 SHA-256 为 `3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`。这不是当前整仓源码编译或新产品包，也不验证 MC API、Mixin、客户端或新增 QA 世界门禁。

| 验证 | 结果 / 边界 |
|---|---|
| witness 回归 | 360项；归属、唯一坐标、遗漏、绑定和确定性 |
| 观察搜索回归 | 26项；最近点、边界、预算、编译中取消、见证绑定、标签与外域隔离 |
| S1 场景 | 67482项；历史指纹保持 `.17` 的 `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7` |
| 雪 | 65601项；`calibrated=false` |
| 可玩外延 | 622779项；域外仍为临时解析场 |
| 独立 S2 古冰夹具 | 9项；不代表接入 S1 或科学校准 |
| Gradle 新任务配置 | 见证据目录任务帮助日志；不代表任务依赖已解析 |
| MC/QA 源码全编译、新 JAR、真实现场/重开 | 未完成；依赖403阻断 |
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

下一步优先只完成“当前源码正式编译 → 两模式现场读取/修改负对照 → 同包保存重开 → 本地观察”，补齐证据后再决定推进哪一段物理过程。崩解源疤、锥裙形态、离散块石、湿碎屑/湖泊耦合及现实参数校准均保留为后续，不把本轮扩展成这些新前置。S27、F08、M06及配套项继续保持部分/未验收。
