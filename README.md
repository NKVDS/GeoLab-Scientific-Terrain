# GeoLab：科学教学地理地形生成模组 / Scientific Teaching Geography Terrain Mod

[中文](#中文) | [English](#english)

---

## 中文

> [!IMPORTANT]
> **唯一权威开发总入口与实时进度表**：[`docs/v6/README.md`](docs/v6/README.md)
> 任何开发者或 AI 代理在当前 `codex/v6-scientific-materialism` 重构主线上工作时，**必须且只需**从 [`docs/v6/README.md`](docs/v6/README.md) 开始阅读。早期 [`docs/v5/`](docs/v5/README.md) 及更早历史文档均已完整封存归档。仓库根 `README.md` 与 [`docs/README.md`](docs/README.md) 仅做项目说明、许可声明与目录导航，严禁追加版本流水或临时交接状态。

### 1. 项目定位、当前重构状态与核心铁律

GeoLab 是一个面向 Minecraft Java 版（`26.2` / NeoForge `26.2.0.76` / Java `25`）的**受地球物理与自然地理成因约束的科学教学世界生成模组**。

**当前分支与源码状态。** [构建配置](gradle.properties)声明基础源码版本为 `0.3.8.8`（`mod_license=AGPL-3.0-only`），使用 Gradle Wrapper `9.2.1`。当前分支 `codex/v6-scientific-materialism` 已完成 **V6 科学唯物主义架构规范体系（[`docs/v6/01`–`07`](docs/v6/README.md)）的完整建立与旧 V5 文档整体封存**，即将启动从 V5 时间步演化算子链向 **V6“双批次（预先批次 + 主批次）· 四职责（PG/PC/MG/MC）· 详尽判断树 + 单轮参数化科学构型与融合”**的代码重构（当前源码尚未修改，仍保留合并后的 `0.3.8.8` 编译基线）。

V6 体系坚守以下八大核心设计铁律（详见 [`docs/v6/README.md`](docs/v6/README.md)）：

1. **科学唯物主义与零时间步迭代**：彻底摒弃机械唯物主义的时间步 PDE 网格微积分；通过**详尽判断树（覆盖主类与边缘情况，极速定性路由）+ 连续场驱动的单轮参数化科学计算（三维几何构型、岩层切割与跨情况融合）**实现兼具高速度、强科学性与高多样性的地形生成。
2. **双批次·四职责门禁流水线**：预先批次（预生成器 `PG` + 预检查器 `PC`）受协方差约束随机给出地壳厚薄、断裂应力、岩浆侵入、大地热流、三维岩性省与行星水热环流，并分配宏观地形系统；主批次（主生成器 `MG` + 主检查器 `MC`）单轮完成具体情况构型、纵剖面势能锁合、物源继承融合与独立反科学邻接否决（如严禁冰川冰谷直连河流三角洲）。
3. **尊重玩家命令的世界范围双模式**：在首期默认的**指定地貌系统模式**下，服从玩家选型锚定合法地球物理成因包络（绝不违背玩家命令去强行生成整颗星球的其他无关大陆/海洋），100% 严守所选系统内部及边缘过渡带的成因科学性。
4. **无损、零复杂度膨胀的模块化扩展框架**：依靠只读基础场总线、声明式判断树挂载与通用物理边界端口（`BoundaryPortContract`），实现 $O(1)$ 边际成本新增地貌模块（首期聚焦打透**冰川山地系统**，未来扩展任意地貌零旧代码侵入、零 $O(N^2)$ 拼接特判）。
5. **统一 1 米尺度与 `8192` 超高世界硬约束**：水平与垂直固定 `1 格 = 1 模型米`，正式载体统一为 `Y = -2048..6143`（总高 `8192`，海平面 `Y = -1024`，自然包络 `Y = -1500..4000`，`海拔 = Y + 1024`），严禁退回 `384` 高度或 `tanh` 压平山顶。
6. **专有地质方块为主、科学绝不向游戏性妥协**：以自研专有岩石、风化物与矿物方块体系为主力，原版方块合理配合；未来矿产生成严禁违背母岩与成矿地质规律随机散点塞矿。
7. **去平庸化的条件教学多样性**：废除旧 `3:2` 机械配额，通过上游地球物理与气候异质性自然呈现丰富地貌与合法边缘奇观。
8. **唯一正式玩家入口**：新建世界菜单仅暴露唯一的科学地形入口。

### 2. 快速导航

| 目标 | 权威文档入口 |
|---|---|
| **查看 V6 唯一实时状态卡、核心铁律与当前进度** | **[`docs/v6/README.md`（唯一活状态表）](docs/v6/README.md)** |
| 理解科学唯物主义哲学及“判断树 + 单轮构型”分工 | [`docs/v6/01-SCIENTIFIC-MATERIALISM-AND-JUDGMENT-PARADIGM.md`](docs/v6/01-SCIENTIFIC-MATERIALISM-AND-JUDGMENT-PARADIGM.md) |
| 理解双批次、四职责（`PG/PC/MG/MC`）与三级空间缓存窗口 | [`docs/v6/02-DUAL-BATCH-FOUR-ROLE-ARCHITECTURE.md`](docs/v6/02-DUAL-BATCH-FOUR-ROLE-ARCHITECTURE.md) |
| 查阅预先批次：地壳/岩浆/地热/环流基础场、宏观判断树与 `PC` | [`docs/v6/03-PRE-BATCH-FOUNDATION-AND-DECISION-TREE.md`](docs/v6/03-PRE-BATCH-FOUNDATION-AND-DECISION-TREE.md) |
| 查阅主批次：细粒度情况树、参数化构型、三维融合与 `MC` | [`docs/v6/04-MAIN-BATCH-SITUATIONS-SYNTHESIS-AND-BLENDING.md`](docs/v6/04-MAIN-BATCH-SITUATIONS-SYNTHESIS-AND-BLENDING.md) |
| 查阅无损模块化扩展框架与物理端口契约（`BoundaryPortContract`） | [`docs/v6/05-LOSSLESS-MODULAR-FRAMEWORK.md`](docs/v6/05-LOSSLESS-MODULAR-FRAMEWORK.md) |
| 查阅第一期冰川山地系统完整专题规范（角峰/冰川谷/半消融冰川等） | [`docs/v6/06-PHASE1-GLACIATED-ALPINE-SYSTEM-SPEC.md`](docs/v6/06-PHASE1-GLACIATED-ALPINE-SYSTEM-SPEC.md) |
| 查阅 MC `26.2` / `8192` 载体接入、旧代码去留与 `M0–M3` 路线图 | [`docs/v6/07-MINECRAFT-8192-CARRIER-AND-DELIVERY-PLAN.md`](docs/v6/07-MINECRAFT-8192-CARRIER-AND-DELIVERY-PLAN.md) |
| 浏览全仓库文档分类索引（含已封存的 V5 及早期历史档案） | [`docs/README.md`](docs/README.md#中文) |

### 3. 技术栈与构建命令

环境配置以 [`gradle.properties`](gradle.properties)、[`build.gradle`](build.gradle) 与 [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) 为唯一事实来源：Minecraft `26.2`、NeoForge `26.2.0.76`（ModDevGradle `2.0.146`）、Java `25`、Gradle Wrapper `9.2.1`。

构建命令（PowerShell，需要 JDK 25）：

```powershell
git status --short --branch
.\gradlew.bat --no-daemon compileJava compileTestJava jar
```

JAR 输出到 `build/libs/`。离线编译或纯模型门禁不替代完整客户端目视、存档独立进程重开与长距离飞行性能验收。

### 4. 重要修改协议与许可证

**重要修改协议。** 修改版本、默认生成路径、验收状态或许可证时，在同一提交同步中英文；分别链接构建配置、实现记录或许可原文。注明证据对应的版本及未验证项，不把实验分支、旧包或局部测试写成正式完整交付。保留带日期的历史封存档案，不追改其当时的结果。严禁无范围执行 `git reset --hard`、`git clean` 或删除本地未跟踪测试数据与 `dist/` 归档包；严禁在任何文档顶部采用“倒序追加日志”堆叠旧状态。

**许可证。** GeoLab 项目自有材料采用 [GNU Affero General Public License 第 3 版](LICENSE)，仅限第 3 版（`AGPL-3.0-only`），不授权任何后续版本。第三方材料仍适用各自许可。此变更不修改 `dist/` 历史发行包，不追溯变更其授权，也不撤销其他协议已授予的权限。

---

## English

> [!IMPORTANT]
> **Single Authoritative Development Entry & Live Status Card**: [`docs/v6/README.md`](docs/v6/README.md)
> On the active `codex/v6-scientific-materialism` refactoring mainline, [`docs/v6/README.md`](docs/v6/README.md) is the sole authoritative specification entry and live status table. Earlier [`docs/v5/`](docs/v5/README.md) and pre-V5 documents are sealed as read-only historical archives.

### 1. Overview, Branch Status & V6 Core Principles

GeoLab is a **geophysically and geomorphologically constrained scientific geography teaching world-generation mod** for Minecraft Java Edition (`26.2` / NeoForge `26.2.0.76` / Java `25`).

**Current branch & source status.** The [build configuration](gradle.properties) declares base source version `0.3.8.8` (`mod_license=AGPL-3.0-only`) using Gradle Wrapper `9.2.1`. On `codex/v6-scientific-materialism`, the complete **V6 Scientific Materialist Worldgen Specification (`docs/v6/01`–`07`)** has been established and all V5 documents have been sealed, ready to begin code refactoring from V5 time-stepping PDE operators to the V6 architecture (source code under `src/` remains at the pre-refactor `0.3.8.8` merged baseline prior to `M0` implementation).

Core V6 architectural invariants (see [`docs/v6/README.md`](docs/v6/README.md)):

1. **Scientific materialism & zero time-stepping PDE loops**: replaces slow, diffusive time-stepped grid calculus with an **exhaustive qualitative/edge-case judgment tree** coupled with **single-pass continuous parametric scientific synthesis and 3D stratigraphic cutting**.
2. **Dual-batch, four-role gated pipeline (`PG → PC → MG → MC`)**: the **Pre-Batch** (`PreGenerator` + `PreChecker`) samples covariance-constrained geophysical fields (crustal thickness & Airy isostasy, tectonic faults, magma intrusions & metamorphic aureoles, geothermal heat flux, 3D lithology provinces, and `90,000 m` planetary three-cell climate) and allocates macro landform systems; the **Main-Batch** (`MainGenerator` + `MainChecker`) synthesizes concrete landform situations, locks longitudinal potential grades, propagates upstream rock provenance, and rejects unscientific adjacencies (e.g., prohibiting a river delta adjacent to a glacial trough).
3. **Dual world-scope modes**: in Phase-1 **Designated Landform System Mode**, generation honors the player's explicit command by anchoring geophysical fields within the chosen system's valid causal envelope rather than generating unrelated oceans or plains, preserving 100% internal scientific causality.
4. **Lossless $O(1)$ modular framework**: typed read-only field bus, declarative judgment-tree mounting, and `BoundaryPortContract` allow future landform modules to plug in with zero edits to existing modules and zero $O(N^2)$ pairwise glue rules. Phase 1 delivers the complete **Glaciated Alpine System** (horns, beveled summit caps, arêtes, cirques, active and semi-ablated glaciers, U-troughs, hanging valleys, moraines, tarns, and glaciofluvial outlets).
5. **Unified 1-metre scale, `8192` tall-world container (`Y = -2048..6143`, sea level `-1024`), proprietary geological blocks, metallogenic ore causality, and a single Create-World preset entry**.

### 2. Build & Documentation Navigation

```powershell
git status --short --branch
.\gradlew.bat --no-daemon compileJava compileTestJava jar
```

The JAR is written to `build/libs/`. Full documentation navigation and sealed archive boundaries are detailed in [`docs/README.md`](docs/README.md#english).

### 3. Protocol for Significant Changes & License

**Protocol for significant changes.** When changing the version, default generation path, acceptance status or license, update both languages in the same commit. Link to the build configuration, implementation record or license text supporting the change. Identify the version tested and the checks still outstanding. Preserve dated historical archives read-only without retroactive modification, and never run unscoped `git reset --hard` or modify historical `dist/` packages.

**License.** GeoLab project-owned material is licensed under the [GNU Affero General Public License, version 3 only](LICENSE) (`AGPL-3.0-only`). No later-version option is granted. Third-party materials retain their respective licenses. This change does not modify historical packages in `dist/`, retroactively relicense them or revoke permissions granted under other agreements.
