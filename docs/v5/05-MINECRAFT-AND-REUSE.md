# V5 模组实现依据：实际 MC 版本、接入与旧资产复用

日期：2026-10-23。状态：已核对当前开发快照的版本配置和部分原生源码；没有因此完成 V5 编译、游戏运行或性能验收。

## 1. 核对位置及技术栈

本次文档基于当前开发检出 `build/v4-fixes`，基线提交 `8cf47656ee3d4860bdf0195c42f805ad8063b479`，分支 `codex/local-world-creation-ui-fix-20261006`。外层检出较旧，不能混用两处源码、产物和通过记录。基线信息用于追溯，不要求后续开发永远停留该提交。

[10 月 19 日交接](../handoff/REMOTE_SYNC_2026-10-19.md)将因果迁移 M0–M7 记为部分完成，实际生产填充仍经过 V4 高度场桥接。已有科学程序、精确核验与原生存储专项不等于新的生成检查体系已完整接入游戏。因此 V5 从这些调查与经验出发重写，不能把旧迁移的局部完成状态直接改名为 V5 完成。

| 项目 | 当前直接读到的值 | 依据 |
|---|---|---|
| Minecraft | `26.2`，依赖范围 `[26.2]` | [gradle.properties](../../gradle.properties) |
| 加载器 | NeoForge `26.2.0.76` | [gradle.properties](../../gradle.properties)与[构建脚本](../../build.gradle) |
| ModDevGradle | `2.0.146` | [build.gradle](../../build.gradle) |
| Java toolchain | `25` | [build.gradle](../../build.gradle) |
| Gradle wrapper | `9.2.1` | [gradle-wrapper.properties](../../gradle/wrapper/gradle-wrapper.properties) |
| Mixin 兼容级别 | `JAVA_25` | [geolab.mixins.json](../../src/main/resources/geolab.mixins.json) |
| 模组身份及包版本 | `geolab`，`0.3.8-playtest.10` | [gradle.properties](../../gradle.properties)；不是已发行的 V5 |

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
| 世界入口 | 仅明确选择的科学世界使用 V5；不因加载模组就改写普通世界；未支持的全世界入口保持不可用 |
| 身份与准入 | 世界创建、保存加载、服务端与客户端配对使用一致的生成身份；不把旧普通世界自动认作科学世界 |
| 注册与 codec | 使用当前版本的注册、数据和序列化约定；对实际 JSON/存档做恢复验证 |
| 生成阶段 | 自定义生成器承担其原生职责；明确处理结构、表面、雕刻、生物群系和地物对科学结果的影响 |
| 线程与需求 | 科学求解和候选生成有界调度；按源码要求切换线程，不阻塞主线程等待重型历史求解 |
| 高度与坐标 | dimension、生成器边界、读写和光照等采用同一规范；不能只改 dimension JSON 就宣称全链路支持 |
| 方块与流体 | 材料语义、方向状态、水位映射和实际流体更新均需验证；既有美术资源不因重写自动废弃 |
| 存储与恢复 | 使用实际原生存储能力，保存足以继续同一历史的科学信息；处理取消、异常和不完整保存 |
| 可见输出 | 区块阶段完成、发送、客户端接收与渲染分别取证，纯函数生成不等于玩家已看到 |
| 服务端/客户端 | 同包、必要注册与身份一致；集成服务器与独立服务器都按支持范围验证 |

这些是接入核对项，不授权改写引擎所有子系统。只有原生机制确实不能满足并有证据时才增加必要适配；沿用旧 Mixin 也必须逐条重新说明原因、目标方法、实际生效和影响范围。

## 4. 尺度与高世界

保留既有设计方向：XYZ 一格约对应一模型米，世界 Y 范围 `-2048..6143`，共同海平面 Y `-1024`，自然包络 Y `-1500..4000`。海拔与游戏 Y 的关系为 `海拔 = Y + 1024`。这是模型几何尺度，不保证全球出现频率、空间编排与地球完全一致，也不要求每个过程都在一米网格上求解。

现有 [dimension_type](../../src/main/resources/data/geolab/dimension_type/scientific_tall_overworld.json)含 8192 高承载；另一个[旧 v3 noise settings](../../src/main/resources/data/geolab/worldgen/noise_settings/v3/typical_landscape.json)仍包含不同高度和海平面。不能任选一份资源文件，就称其为当前完整有效规范。

V5 应重新验证有效维度、生成器、坐标、存储、光照、客户端与流体的一致性。既有高世界经验值得保留，但不是 V5 已通过的证明；也不能为了速度偷偷改变一米尺度或削平关键地形。若需要改变已确认的尺度要求，必须明确讨论取舍。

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
| 方块、纹理、方向材质、配置与语言资源 | 已有可见资产与产品经验 | 保留经注册、科学语义和运行复核的资源；不预设全部废弃或强制全部改原版材质 |
| 测试、探针、剖面、反例和性能工具 | 能重现错误并提供独立证据 | 保留有效验证方法；清除对旧错误行为的依赖，分开新旧基线 |
| 旧世界生成入口、配方和执行路径 | 与旧历史身份及调度耦合 | V5 重新设计；历史版本留档，不要求在 V5 二进制中长期并存 |

“复用候选”不等于“批准照搬”。复用前至少说明职责、输入输出、科学适用范围、实际 API、已有反例和成本；接入后仍需在 V5 场景验证。小型纯工具不要求单独建立庞大的认证流程。

旧代码可留在历史分支、标签或隔离位置以供查证，实施时按需退出新生产链，不要求第一步就破坏性删除。V5 入口不能把调用 V4 assembler 包装成一个新名称，再宣布完成重写。

## 6. 继续保留的模组编写方法

每个接入决策应形成简短的证据链：目标行为 → 当前版本原生方法/数据约定 → 最小实现 → 定向检查 → 实际世界验证。旧教程和历史 Bug 是查找线索；当前源码与观察到的行为共同决定是否成立。

保留本地/远端实际证据、固定种子、源和包哈希对应、服务端/客户端配对、创建与重开、普通世界隔离、用户产物保护等方法。文档检查、临时兼容编译、全量构建、原生存储测试和真正玩家登录是不同证据等级，必须分别记录。

本轮只阅读配置与源码并撰写设计；没有运行新的模组测试或游戏。后续每个阶段必须补齐相应行为证据，不能借用旧版通过记录替 V5 签字。
