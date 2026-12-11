# GeoLab：科学教学地理地形生成模组 / Scientific Teaching Geography Terrain Mod

[中文](#中文) | [English](#english)

---

## 中文

> [!IMPORTANT]
> **唯一权威开发总入口与实时进度表**：[`docs/v5/README.md`](docs/v5/README.md)
> 任何开发者或 AI 代理接手本仓库时，**必须且只需**从 [`docs/v5/README.md`](docs/v5/README.md) 开始阅读。仓库根 `README.md` 与 [`docs/README.md`](docs/README.md) 仅做项目说明、许可声明与目录导航，不再追加版本流水或临时交接状态。

### 1. 项目定位、主分支源码状态与核心铁律

GeoLab 是一个面向 Minecraft Java 版（`26.2` / NeoForge `26.2.0.76` / Java `25`）的**受地质与自然地理成因约束的科学教学世界生成模组**，研究构造、岩性、侵蚀、搬运、沉积、水文与冰雪如何共同塑造地表。

**主分支源码状态。** [构建配置](gradle.properties)声明当前源码版本为 `0.3.8.8`（`mod_license=AGPL-3.0-only`），使用 Gradle Wrapper `9.2.1`。版本号标识源码检查点，不代表已面向公众发布正式发行包。当前源码实现处于 **V5 生成体系下的种子驱动高山高寒自然地理综合区域（S2 主线，四页行星气候—地形向导默认 `v66`，含 `v75–v77` 峰部与崩积试验）**；具体已验证样本、原生重开边界及性能待办项见 [`docs/v5/README.md`](docs/v5/README.md)。

项目长期坚守以下不可动摇的设计铁律（详见 [`docs/v5/01`–`07`](docs/v5/README.md)）：

1. **科学成因约束优先**：严禁以无物理意义的终态噪声拼贴、预制几何模板或固定周期函数冒充科学地形结果。
2. **统一 1 米尺度与 8192 超高世界硬约束**：水平与垂直固定 `1 格 = 1 模型米`，正式载体统一为 `Y = -2048..6143`（总高 `8192`，海平面 `Y = -1024`，自然包络 `Y = -1500..4000`，`海拔 = Y + 1024`）。**严禁退回原版 `384` 高度或使用 `tanh` 等非线性函数压平高山峰顶。**
3. **生成与检查门禁协议**：在种子连续大世界中执行生成与独立科学门禁核验、状态冻结、按需米级落块及实际输出核验，并严格绑定存档生成身份。
4. **高山高寒一体化专题**：不再机械割裂“先裸岩、后雪峰”；裸岩、寒冻风化碎屑、冰川侵蚀/堆积、积雪冰体、水系湖盆、冻土与高山生境作为同一山地的相容系统协同推进。
5. **专有地质方块为主、游戏性绝不凌驾于科学性**：以模组自研专有岩石、风化物与矿物方块体系为主力，原版方块仅在物理语义恰当时配合，内部物性与视觉方块严格解耦。未来补齐矿产与生存要素时，**绝不允许为塞入原版矿石或特定方块而采用违背成矿地质背景的随机撒点生成**。
6. **去平庸化的条件教学多样性（废除旧 `3:2` 配额）**：旧“硬性/浮动 `3:2` 区域配额”已正式作废。通过上游构造、岩性与水热场的合理空间异质性提升合法典型/罕见地貌的自然探索可遇率，同时严禁无视前提硬造奇观或牺牲区块生成速度。
7. **唯一正式玩家入口**：新建世界界面仅向玩家暴露**唯一的科学地形世界入口**；所有历史有限域夹具与单项实验切片均从普通玩家预设列表中隐藏。

### 2. 快速导航

| 目标 | 权威文档入口 |
|---|---|
| **查看当前最新进度、分支、默认模型与验收边界** | **[`docs/v5/README.md`（唯一活状态表）](docs/v5/README.md)** |
| 理解科学边界与误差准则 | [`docs/v5/01-SCIENTIFIC-FOUNDATION.md`](docs/v5/01-SCIENTIFIC-FOUNDATION.md) |
| 理解 `L1–L7` 七层空间职责与生成/检查职责 | [`docs/v5/02-UNIFIED-ARCHITECTURE.md`](docs/v5/02-UNIFIED-ARCHITECTURE.md) |
| 理解分片冻结与按需区块生成生命周期 | [`docs/v5/03-GENERATION-METHOD.md`](docs/v5/03-GENERATION-METHOD.md) |
| 理解扩展复杂度、条件多样性与性能门禁 | [`docs/v5/04-EXTENSION-AND-PERFORMANCE.md`](docs/v5/04-EXTENSION-AND-PERFORMANCE.md) |
| 核对 MC `26.2` / NeoForge 接入、8192 载体与方块复用边界 | [`docs/v5/05-MINECRAFT-AND-REUSE.md`](docs/v5/05-MINECRAFT-AND-REUSE.md) |
| 查看阶段里程碑与交付验收标准 | [`docs/v5/06-DELIVERY-AND-ACCEPTANCE.md`](docs/v5/06-DELIVERY-AND-ACCEPTANCE.md) |
| 查阅高山高寒综合专题范围与原 91 项历史交叉索引 | [`docs/v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md`](docs/v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md) |
| 浏览全仓库文档分类索引（含已归档历史文档说明） | [`docs/README.md`](docs/README.md#中文) |

### 3. 技术栈与构建命令

环境配置以 [`gradle.properties`](gradle.properties)、[`build.gradle`](build.gradle) 与 [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) 为唯一事实来源：Minecraft `26.2`、NeoForge `26.2.0.76`（ModDevGradle `2.0.146`）、Java `25`、Gradle Wrapper `9.2.1`。活动源码位于仓库根目录 `src/main/java`、`src/main/resources`、`src/test/java`。

从主分支构建（PowerShell，需要 JDK 25）：

```powershell
git status --short --branch
.\gradlew.bat --no-daemon compileJava compileTestJava jar
.\gradlew.bat --no-daemon verifyS2ComplianceGate
```

JAR 输出到 `build/libs/`。离线门禁测试不替代完整客户端目视、存档独立进程重开与长距离飞行性能验收。

### 4. 仓库目录结构、修改协议与许可证

- `src/main/java/com/geolab/`：模组核心源码（客户端向导 UI、地质材料与世界生成管线）。
- `src/main/resources/`：`8192` 超高维度类型（`scientific_tall_overworld.json`）、生物群系、世界预设、专有岩石模型纹理与多语言资源。
- `src/test/java/`：确定性、门禁、几何形态与存档恢复测试。
- `docs/`：现行权威架构文档（[`docs/v5/`](docs/v5/README.md)）及早期历史归档资料（详见 [`docs/README.md`](docs/README.md)）。
- `tools/`：验证脚本与诊断探针（部署至玩家实例须经用户明确授权）。
- `dist/`：历史构建归档产物（只读保留，禁止覆盖）。

**重要修改协议。** 修改版本、默认生成路径、验收状态或许可证时，在同一提交同步中英文；分别链接构建配置、实现记录或许可原文。注明证据对应的版本及未验证项，不把实验分支、旧包或局部测试写成主分支完整交付。保留带日期的历史记录，不追改其当时的结果。严禁无范围执行 `git reset --hard`、`git clean` 或删除本地未跟踪测试数据与 `dist/` 归档包；严禁在任何文档顶部采用“倒序追加日志”堆叠旧状态。

**许可证。** GeoLab 项目自有材料采用 [GNU Affero General Public License 第 3 版](LICENSE)，仅限第 3 版（`AGPL-3.0-only`），不授权任何后续版本。第三方材料仍适用各自许可。此变更不修改 `dist/` 历史发行包，不追溯变更其授权，也不撤销其他协议已授予的权限。

---

## English

> [!IMPORTANT]
> **Single Authoritative Development Entry & Live Status Card**: [`docs/v5/README.md`](docs/v5/README.md)
> Developers and AI agents working on this repository must start from [`docs/v5/README.md`](docs/v5/README.md). Root `README.md` and [`docs/README.md`](docs/README.md#english) serve as project overview, license notice, and static directory navigation.

### 1. Overview, Main-Branch Source Status & Core Principles

GeoLab is a **scientifically constrained geography teaching world-generation mod** for Minecraft Java Edition (`26.2` / NeoForge `26.2.0.76` / Java `25`), exploring how tectonics, lithology, erosion, sediment transport, hydrology, snow, and ice jointly shape landscapes.

**Main-branch source status.** The [build configuration](gradle.properties) declares source version `0.3.8.8` (`mod_license=AGPL-3.0-only`) using Gradle Wrapper `9.2.1`. This version identifies a source checkpoint rather than a public release package. Active world generation follows the **V5 seeded alpine high-cold integrated region mainline (S2 mainline, 4-page planetary climate–terrain wizard defaulting to `v66`, with `v75–v77` summit and talus experiments)**; verified native samples, reopen boundaries, and open performance gates are tracked in [`docs/v5/README.md`](docs/v5/README.md).

Core architectural invariants (see [`docs/v5/01`–`07`](docs/v5/README.md)):

1. **Scientific causality first**: ad-hoc final-state noise collages, prefabricated templates, and periodic sine extensions are prohibited.
2. **Unified 1-metre scale & 8192 tall-world container**: `1 block = 1 model metre` horizontally and vertically within `Y = -2048..6143` (total height `8192`, sea level `Y = -1024`, natural envelope `Y = -1500..4000`, `elevation = Y + 1024`). Falling back to vanilla `384` height or `tanh` summit flattening is prohibited.
3. **Generation & checker gates**: world generation enforces generation, scientific validation gates, state freezing, on-demand metre column realization, output checking, and strict save-identity binding.
4. **Integrated alpine high-cold scope**: bare rock, frost-weathering debris, glacial landforms, snow/ice, lakes/drainage, permafrost, and alpine habitats advance cohesively without artificial "bare-rock-only first" product splits.
5. **Proprietary geological blocks & zero compromise of science for gameplay**: custom rocks, regolith, and minerals form the primary geological palette alongside semantically appropriate vanilla blocks; future ore generation must strictly obey metallogenic geological settings rather than random vanilla ore scatter.
6. **Anti-mediocrity conditional diversity**: the legacy `3:2` regional quota is abolished in favor of upstream structural, lithological, and hydro-thermal heterogeneity without sacrificing chunk generation speed.
7. **Single player world-preset entry**: only one official scientific world preset is exposed in the Create World UI.

### 2. Build from Main

Toolchain facts are defined in [`gradle.properties`](gradle.properties), [`build.gradle`](build.gradle), and [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) (PowerShell; JDK 25 required):

```powershell
git status --short --branch
.\gradlew.bat --no-daemon compileJava compileTestJava jar
.\gradlew.bat --no-daemon verifyS2ComplianceGate
```

The JAR is written to `build/libs/`. Offline gate tasks do not replace full client visual inspection, independent-process save/reopen checks, or long-flight performance acceptance. Full documentation navigation is available in [`docs/README.md`](docs/README.md#english).

### 3. Protocol for Significant Changes & License

**Protocol for significant changes.** When changing the version, default generation path, acceptance status or license, update both languages in the same commit. Link to the build configuration, implementation record or license text supporting the change. Identify the version tested and the checks still outstanding. Do not present experimental branches, older packages or isolated tests as complete main-branch deliveries. Preserve dated records as evidence of what was tested at the time, and never run unscoped `git reset --hard` or delete historical `dist/` artifacts.

**License.** GeoLab project-owned material is licensed under the [GNU Affero General Public License, version 3 only](LICENSE) (`AGPL-3.0-only`). No later-version option is granted. Third-party materials retain their respective licenses. This change does not modify historical packages in `dist/`, retroactively relicense them or revoke permissions granted under other agreements.
