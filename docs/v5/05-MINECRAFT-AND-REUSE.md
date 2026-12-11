# V5 模组实现依据：实际 MC 版本、8192 超高世界、专有方块与复用边界（已封存历史档案）

> [!WARNING]
> **历史封存声明（2026-12-11）**：本文档随 V5 生成体系整体封存。其中经实践验证的 MC `26.2`、`8192` 超高世界容器与专有岩石方块规范已完整独立重立于 **[`docs/v6/07-MINECRAFT-8192-CARRIER-AND-DELIVERY-PLAN.md`](../v6/07-MINECRAFT-8192-CARRIER-AND-DELIVERY-PLAN.md)**。

> **状态更新（2026-11-13 裁决对齐）**：现行最高 MC 工程接入契约。
> 1. **工作树权威**：当前唯一活动源码位于仓库根目录 `src/`（下文中 2026-10-23 初版调查时提及的 `build/v4-fixes` 子目录早已废止，严禁再使用）。
> 2. **8192 超高世界硬约束**：正式主线必须统一使用 `Y = -2048..6143`（总高 `8192`，海平面 `-1024`），严禁退回原版 `384` 高度或使用 `tanh` 压平山顶（当前 S2 预设待立即执行迁回合规整改）。
> 3. **专有地质方块与科学成矿铁律**：废除旧“仅用原版方块”禁令，确立以模组自研专有岩石/风化物/矿物方块体系为主力、原版方块适当配合的路线；未来加入矿产与生存要素时，绝对禁止牺牲地质成因科学性去硬塞原版矿石。
> 4. **唯一玩家入口**：新建世界普通菜单仅暴露唯一的高山高寒综合世界入口。

## 1. 核对位置及技术栈

当前唯一活动源码位于仓库根目录（`src/main/java`、`src/main/resources`、`src/test/java`）。2026-10-23 编写初版调查时曾基于当时的临时检出快照核对原生依赖，该历史路径 `build/v4-fixes` 已彻底停用。

[10 月 19 日交接](../handoff/REMOTE_SYNC_2026-10-19.md)将因果迁移 M0–M7 记为部分完成，实际生产填充仍经过 V4 高度场桥接。已有科学程序、精确核验与原生存储专项不等于新的生成检查体系已完整接入游戏。因此 V5 从这些调查与经验出发重写，不能把旧迁移的局部完成状态直接改名为 V5 完成。

| 项目 | 当前直接读到的值 | 依据 |
|---|---|---|
| Minecraft | `26.2`，依赖范围 `[26.2]` | [gradle.properties](../../gradle.properties) |
| 加载器 | NeoForge `26.2.0.76` | [gradle.properties](../../gradle.properties)与[构建脚本](../../build.gradle) |
| ModDevGradle | `2.0.146` | [build.gradle](../../build.gradle) |
| Java toolchain | `25` | [build.gradle](../../build.gradle) |
| Gradle wrapper | `9.2.1` | [gradle-wrapper.properties](../../gradle/wrapper/gradle-wrapper.properties) |
| Mixin 兼容级别 | `JAVA_25` | [geolab.mixins.json](../../src/main/resources/geolab.mixins.json) |
| 模组身份及包版本 | `geolab`，以 [`gradle.properties`](../../gradle.properties) 当前 `mod_version` 为准 | 模组开发迭代版本号不等于“V5 完整验收发行版” |

元数据模板 [neoforge.mods.toml](../../src/main/templates/META-INF/neoforge.mods.toml)允许的 NeoForge 范围包含后续版本，这仅是声明，不证明未来加载器兼容。版本升级必须重新核对和验证；不能把普通 Forge、Fabric、旧 NeoForge 或旧 MC 教程直接当成当前接口事实。

## 2. 原生源码证据及边界

本次直接阅读的本地构建输入为 `build/moddev/artifacts/minecraft-patched-26.2.0.76-sources.jar`。当前读到的 SHA-256：

```text
D76758B041D11C0626E0EC8002E41A299809A7F27A66D5B7AD33842ED7AB4826
```

这是本次源码文件的身份，不是 V5 产物哈希。历史审计中其他哈希属于其他快照，不得照抄为当前证据。源码包是本地构建产物，后续工作应按项目构建方式取得对应版本，而不是要求版本库提交整个缓存。

| 已核对的源码位置 | 可以支持的结论 | 仍需验证 |
|---|---|---|
| `net/minecraft/world/level/chunk/ChunkGenerator.java` | 生成器经注册表 codec 分派；实际 `codec()` 返回 `MapCodec`；`createBiomes`、`fillFromNoise` 等含异步路径 | V5 注册、序列化、各方法职责与线程安全的实际接线 |
| `net/minecraft/world/level/chunk/status/ChunkPyramid.java` | 原生存在结构、生物群系、地形、表面、雕刻、地物、光照、生成及完整区块阶段，并有邻居依赖 | 哪些原生行为保留、替换或受控，以及对科学结果的影响 |
| `net/minecraft/world/level/chunk/status/ChunkStatusTasks.java` | `generateNoise` 等参与阶段执行；完整区块发布涉及 `mainThreadExecutor()` | 各回调允许的工作、线程切换与异常/取消路径 |
| `net/minecraft/server/network/PlayerChunkSender.java` | 发送配额分支区分 `memoryConnection` | 本地和远端真实发送、主线程和客户端积压；不是全部卡顿的已证实根因 |
| `net/minecraft/world/level/chunk/storage/SerializableChunkData.java` | 原生区块序列化是接入必须检查的路径 | 高世界、科学身份及必要结果与原生保存恢复如何一致 |
| `net/minecraft/core/BlockPos.java` | 高范围坐标相关代码存在可直接核对的实现 | 所有涉及编码、边界和实际运行的高世界兼容性 |

类路径和方法应以此版本源码为准。上述源码阅读不等于已经验证所有线程限制、坐标范围、序列化行为或可运行性，也不能由存在异步接口推出整个链路不会卡顿。

外部依据：[MC 26.2 官方说明](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-2)、[NeoForge 26.2 迁移说明](https://docs.neoforged.net/primer/docs/26.2/)。后者是迁移概览，不能穷尽接口事实。[NeoForge 入门文档](https://docs.neoforged.net/docs/gettingstarted/)本次读取页面标为 26.1，通用构建和查源码方法可参考，具体 26.2 API 仍回到对应 patched source。

## 3. MC 接入的责任边界

| 边界 | V5 要求 |
|---|---|
| 世界入口 | 新建世界界面仅向玩家暴露**唯一的正式入口**（`geolab:s2_seeded_alpine`）；点击配置进入**四页式动态“气候带（柯本—特里瓦萨—桑斯韦特）× 地形带”决策树向导**（`ScientificTerrainPresetScreen`，绑定 `GeoLabClientEvents.registerPresetEditor`；含 `1.35s` 开场定标编排、`0.42s` 分页四幕镜头推演、实时程序化剖面画布与“零基础导览 × 专业原理与 S2 映射”双层讲解），分步选定热量环流带、水分与季节、高山骨架与综合预览锁定以进入高山高寒综合专题；所有历史有限域夹具与单项实验切片均从普通预设列表隐藏；绝不因加载模组改写普通原版世界 |
| 身份与准入 | 世界创建、保存加载、服务端与客户端配对使用一致的生成身份（`geolab:v5_s2_world`）；生成前定死的 `L7` 行星参数（`poleDistanceMetres = 90,000`、`equatorZ`、`spawnLatitudeDeg`、双轴气候地形编码及地区高程带）随身份严格持久化，并在玩家进服时以动态“行星地理定位仪”横幅（`0.5s / 6.0s / 0.6s`，支持复查）明确播报告知；不把旧普通世界自动认作科学世界 |
| 注册与 codec | 使用当前版本的注册、数据和序列化约定；对实际 JSON/存档做恢复验证 |
| 生成阶段 | 自定义生成器承担其原生职责；明确处理结构、表面、雕刻、生物群系和地物对科学结果的影响 |
| 线程与需求 | 科学求解和候选生成有界调度；按源码要求切换线程，不阻塞主线程等待重型历史求解 |
| 高度与坐标 | dimension、生成器边界、读写和光照等采用同一规范；不能只改 dimension JSON 就宣称全链路支持 |
| 方块与流体 | 材料语义、方向状态、水位映射和实际流体更新均需验证；既有美术资源不因重写自动废弃 |
| 存储与恢复 | 使用实际原生存储能力，保存足以继续同一历史的科学信息；处理取消、异常和不完整保存 |
| 可见输出 | 区块阶段完成、发送、客户端接收与渲染分别取证，纯函数生成不等于玩家已看到 |
| 服务端/客户端 | 同包、必要注册与身份一致；集成服务器与独立服务器都按支持范围验证 |

这些是接入核对项，不授权改写引擎所有子系统。只有原生机制确实不能满足并有证据时才增加必要适配；沿用旧 Mixin 也必须逐条重新说明原因、目标方法、实际生效和影响范围。

## 4. 尺度与 8192 超高世界硬约束

正式规范统一为：水平与垂直 `1 格 = 1 模型米`，世界承载 `Y = -2048..6143`（总高 `8192`），共同海平面 `Y = -1024`，**全模组多专题共享自然总包络** `Y = -1500..4000`（`海拔 = -476..+5024 m`），海拔与游戏 Y 的关系固定为 `海拔 = Y + 1024`。这是全球容器尺度，不要求每个物理过程都在 1 米中间网格上求解（中间网格与米级投影的三层关系见 [`11-09 决策 §3`](S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md)）。

在此全球总包络之内，**具体综合专题必须拥有受物理约束的专属地区高程带**（见 [`15 行星环流与双轴决策规范`](../design/15-CLIMATE-FIELD-GENERATION-DRAFT.md) §4）：对于当前唯一开放的高山高寒自然地理综合专题，山体谷底与主峰范围由生成前确定的 `L7` 气候宿主与高山地貌带联合导出，严禁退回到海拔几十米或一两百米的低山平原区；同时严禁保留原 `384` 高度或 `tanh` 高度压缩公式。

现有 [`scientific_tall_overworld.json`](../../src/main/resources/data/geolab/dimension_type/scientific_tall_overworld.json) 承载 `8192` 超高维度；旧 `v3` 配置或当前 S2 原型临时借用的 `minecraft:overworld`（`384` 高度）及 `tanh` 高度压缩公式**均不符合本正式规范**，必须按 [`V5 总纲`](README.md) 第 0 节合规整改要求立即迁回 `8192` 超高世界并移除一切 `tanh` 压顶。

V5 必须保证有效维度、生成器边界、坐标、分片缓存、区块段存储、高度图、光照、客户端窗口与流体更新在同一 `8192` 规范下协同通过，**绝对禁止为了局部提速或规避适配而退回 384 高度或非线性削平高山地形**。

### 4.1 专有地质方块体系与科学成矿铁律

1. **专有方块为主、原版适当配合**：彻底废除早期“全部采用原版方块、绝不注册新方块”的旧限制。模组已注册的专有岩石资产（泥岩、灰岩、石英岩、角页岩、大理岩、片岩、片麻岩、砂岩等）以及未来持续扩充的专有岩石、风化物、沉积物与矿物方块，是地质表达的主力；原版方块（如普通石头、砂砾、积雪、冰等）仅在开局阶段或物理/视觉语义合理时配合使用。内部三维地质成因、抗蚀性与导水物性始终与视觉方块 ID 解耦。
2. **游戏性与科学性底线**：本模组并非纯观赏沙盘，长远需具备完整的生存与探索游戏性（包括必要的原版与专有矿产资源生成）。但**在任何情况下均严禁牺牲科学性迁就游戏性**——绝不允许为了塞入原版铁矿、方解石、钻石等方块而沿用原版随机散点塞矿或编写违背母岩类型、构造裂隙、岩浆热液、沉积或变质成矿规律的硬塞逻辑。一切矿产与功能性方块的生成必须建立在合法的地质演化背景之上。

## 5. 复用清单与淘汰边界

| 旧资产或模块 | 已见到的价值/问题 | V5 处置 |
|---|---|---|
| [GeologicalHistory](../../src/main/java/com/geolab/worldgen/geology/GeologicalHistory.java)、[GeologicalField](../../src/main/java/com/geolab/worldgen/geology/GeologicalField.java) | 有地层、变形、侵入与变质等实际操作 | 复核事件语义、单位、坐标和查询成本后，可提取适合的新模型部分 |
| [NaturalTerrainField](../../src/main/java/com/geolab/worldgen/natural/NaturalTerrainField.java) | 有可复现连续场与有界缓存，也含多张独立随机场 | 可复用工具思路；重新论证每个场的地理意义及相关性，不把终态噪声拼装继承为科学核心 |
| [RegionalAlpineEnvironment](../../src/main/java/com/geolab/worldgen/natural/RegionalAlpineEnvironment.java) | 有高山环境表达，使用简化背景温度 | 审查适用场景，不能直接作为覆盖所有山地的气候模型 |
| [SparseLandscapeEvolution](../../src/main/java/com/geolab/worldgen/natural/SparseLandscapeEvolution.java) | 有扩散、河流下切、搬运沉积和重路由；物理闭合范围有限 | 作为算法/基准参考，补齐或限定适用范围后再决定保留，不能整包认作 V5 已完成 |
| [SeededV4WetAssembler](../../src/main/java/com/geolab/worldgen/metre/SeededV4WetAssembler.java) | 有床面、降雨、材料、湖盆及部分独立重建 | 保留科学问题和反例；可独立验证的计算可提取，旧装配/调度不成为 V5 依赖 |
| [SeededV4MountainAssembler](../../src/main/java/com/geolab/worldgen/metre/SeededV4MountainAssembler.java) | 包含随机预设冰史等限制 | 旧冰史生成不能照搬为气候驱动冰川；形态经验仅在成因复核后使用 |
| [SeasonalSurfaceCover](../../src/main/java/com/geolab/worldgen/geology/SeasonalSurfaceCover.java) | 有有限季节积雪推导；不覆盖完整冰川、侧向转移等 | 仅作为适用范围内的候选过程或对照，不能据此声称完成长期冰史 |
| 既有因果程序、精确几何/物源工具 | 有真实专项证据，但部分查询成本高、生产接线未完 | 按具体能力独立评估；不继承完整证明框架与重型数值路线作为前提 |
| 方块、纹理、方向材质、配置与语言资源 | 已有 8 种专有岩石方块、纹理与语言资产 | 保留并作为主力岩石体系持续扩展；原版方块仅在语义合适处配合，不走“强制纯原版”旧路 |
| 测试、探针、剖面、反例和性能工具 | 能重现错误并提供独立证据 | 保留有效验证方法；清除对旧错误行为的依赖，分开新旧基线 |
| 旧世界生成入口、配方和执行路径 | 与旧历史身份及调度耦合 | V5 重新设计；历史版本留档，不要求在 V5 二进制中长期并存 |

“复用候选”不等于“批准照搬”。复用前至少说明职责、输入输出、科学适用范围、实际 API、已有反例和成本；接入后仍需在 V5 场景验证。小型纯工具不要求单独建立庞大的认证流程。

旧代码可留在历史分支、标签或隔离位置以供查证，实施时按需退出新生产链，不要求第一步就破坏性删除。V5 入口不能把调用 V4 assembler 包装成一个新名称，再宣布完成重写。

## 6. 继续保留的模组编写方法

每个接入决策应形成简短的证据链：目标行为 → 当前版本原生方法/数据约定 → 最小实现 → 定向检查 → 实际世界验证。旧教程和历史 Bug 是查找线索；当前源码与观察到的行为共同决定是否成立。

保留本地/远端实际证据、固定种子、源和包哈希对应、服务端/客户端配对、创建与重开、普通世界隔离、用户产物保护等方法。文档检查、临时兼容编译、全量构建、原生存储测试和真正玩家登录是不同证据等级，必须分别记录。

本轮只阅读配置与源码并撰写设计；没有运行新的模组测试或游戏。后续每个阶段必须补齐相应行为证据，不能借用旧版通过记录替 V5 签字。
