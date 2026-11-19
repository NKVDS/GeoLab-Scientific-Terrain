# GeoLab：科学教学地理地形生成模组

> [!IMPORTANT]
> **唯一权威开发总入口与实时进度表**：[`docs/v5/README.md`](docs/v5/README.md)
> 任何开发者或 AI 代理接手本仓库时，**必须且只需**从 [`docs/v5/README.md`](docs/v5/README.md) 开始阅读。仓库根 `README.md` 与 [`docs/README.md`](docs/README.md) 仅做静态项目说明与目录导航，不再追加版本流水或临时交接状态。

## 1. 项目定位与核心铁律

GeoLab 是一个面向 Minecraft Java 版（`26.2` / NeoForge `26.2.0.76` / Java `25`）的**受地质与自然地理成因约束的科学教学世界生成模组**。当前核心建设方向为 **V5 生成体系下的种子驱动高山高寒自然地理综合区域（S2 主线）**。

项目长期坚守以下不可动摇的设计铁律（详见 [`docs/v5/01`–`07`](docs/v5/README.md)）：

1. **成因演化优先**：先有继承地质/山体初态与外部强迫（构造、气候历史），再经物理/地貌耦合过程计算侵蚀、搬运、沉积、水文与冰雪响应，最后映射为现代静态快照方块；严禁以终态噪声拼贴、预制几何模板或固定周期函数冒充科学演化结果。
2. **统一 1 米尺度与 8192 超高世界硬约束**：水平与垂直固定 `1 格 = 1 模型米`，正式载体统一为 `Y = -2048..6143`（总高 `8192`，海平面 `Y = -1024`，自然包络 `Y = -1500..4000`，`海拔 = Y + 1024`）。**严禁退回原版 `384` 高度或使用 `tanh` 等非线性函数压平高山峰顶。**
3. **分片/流域级按需因果与门禁协议**：在种子连续大世界中，按具有物理意义的耦合分片/流域单元执行 `G1（耦合演化）→ C1（科学及可执行性门禁）→ 冻结分片权威状态 → G2（按需米级落块）→ C2（实际输出抽检与关键连通核验）`，并严格绑定存档生成身份。
4. **高山高寒一体化专题**：不再机械割裂“先裸岩、后雪峰”；裸岩、寒冻风化碎屑、古冰川侵蚀/堆积遗迹、现代季节积雪、水系湖盆、冻土与高山生境作为同一山地的相容过程按依赖分批推进。
5. **专有地质方块为主、游戏性绝不凌驾于科学性**：长远以模组自研专有岩石、风化物与矿物方块体系为主力，原版方块仅在过渡期或语义恰当时合理配合，内部物性与视觉方块严格解耦。未来补齐矿产与生存要素时，**绝不允许为塞入原版矿石或特定方块而采用违背成矿地质背景的随机撒点生成**。
6. **去平庸化的条件教学多样性（废除旧 `3:2` 配额）**：旧“硬性/浮动 `3:2` 区域配额”已正式作废。通过上游构造、岩性与水热场的合理空间异质性避免“跑图数万格尽是雷同冰斗角峰”的平庸化，使具备合法成因前提的典型/罕见地貌拥有合理的探索可遇率，同时严禁无视前提硬造奇观或牺牲区块生成速度。
7. **唯一正式玩家入口**：新建世界界面仅向玩家暴露**唯一的高山高寒综合世界入口**；所有历史有限域夹具与单项实验切片均须从普通玩家预设列表中隐藏。

---

## 2. 快速导航

| 目标 | 权威文档入口 |
|---|---|
| **查看当前最新进度、分支、默认模型与待办合规整改项** | **[`docs/v5/README.md`（唯一活状态表）](docs/v5/README.md)** |
| 理解科学边界、初态/强迫/演化划分 | [`docs/v5/01-SCIENTIFIC-FOUNDATION.md`](docs/v5/01-SCIENTIFIC-FOUNDATION.md) |
| 理解 `L1–L7` 七层空间职责与 `G1/C1/G2/C2` 架构 | [`docs/v5/02-UNIFIED-ARCHITECTURE.md`](docs/v5/02-UNIFIED-ARCHITECTURE.md) |
| 理解分片/流域级冻结与按需区块生成生命周期 | [`docs/v5/03-GENERATION-METHOD.md`](docs/v5/03-GENERATION-METHOD.md) |
| 理解多过程扩展复杂度、多样性编排与性能门禁 | [`docs/v5/04-EXTENSION-AND-PERFORMANCE.md`](docs/v5/04-EXTENSION-AND-PERFORMANCE.md) |
| 核对 MC `26.2` / NeoForge 接入、8192 载体与方块复用边界 | [`docs/v5/05-MINECRAFT-AND-REUSE.md`](docs/v5/05-MINECRAFT-AND-REUSE.md) |
| 查看阶段里程碑（`S0–S4`）与交付验收标准 | [`docs/v5/06-DELIVERY-AND-ACCEPTANCE.md`](docs/v5/06-DELIVERY-AND-ACCEPTANCE.md) |
| 查阅高山高寒综合专题范围与历史 91 项（79/9/3）交叉索引 | [`docs/v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md`](docs/v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md) |
| 查阅 S2 种子山地主线与米级输出三层原则 | [`docs/v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md`](docs/v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md) |
| 浏览全仓库文档分类索引（含已归档历史文档说明） | [`docs/README.md`](docs/README.md) |

---

## 3. 技术栈与基础构建命令

环境配置以 [`gradle.properties`](gradle.properties)、[`build.gradle`](build.gradle) 与 [`gradle/wrapper/gradle-wrapper.properties`](gradle/wrapper/gradle-wrapper.properties) 为唯一事实来源：

- **Minecraft**：`26.2`
- **NeoForge**：`26.2.0.76`（ModDevGradle `2.0.146`）
- **Java Toolchain**：`Java 25`
- **Gradle Wrapper**：`9.2.1`
- **活动源码路径**：仓库根目录 `src/main/java`、`src/main/resources`、`src/test/java`（历史文档中提及的 `build/v4-fixes` 等子检出路径已废止）

基础编译与打包命令（PowerShell）：

```powershell
# 确认当前工作树与分支状态
git status --short --branch

# 正式编译主源码、测试源码并构建模组 JAR
.\gradlew.bat --no-daemon compileJava compileTestJava jar

# 运行纯 Java 快速模型回归（S2 主线逻辑自检，不替代正式 MC 环境与世界保存重开验收）
python tools/verify_s2_model.py
```

---

## 4. 仓库目录结构

- `src/main/java/com/geolab/`：模组核心源码（含 `worldgen/v5/` 当前主线及待审复用的 `geology/` 等基础资产）。
- `src/main/resources/`：维度类型（含 `scientific_tall_overworld.json`）、生物群系、世界预设、方块模型纹理与多语言资源。
- `src/test/java/`：V5/S2 确定性、守恒、缓存等价及世界存储门禁测试。
- `docs/v5/`：**唯一现行有效的 V5 架构设计与 S2 主线记录目录**。
- `docs/design/`、`docs/handoff/`、`docs/implementation/`、`docs/feedback/`、`docs/research/`：V2/V3/V4 时代的**历史归档参考资料**（除明确标注为前瞻讨论稿的 [`15-CLIMATE-FIELD-GENERATION-DRAFT.md`](docs/design/15-CLIMATE-FIELD-GENERATION-DRAFT.md) 外，均已停止执行效力）。
- `tools/`：验证脚本、诊断探针与部署辅助工具（注意：部署至玩家实例须经用户明确授权）。
- `dist/`：历史构建归档产物（只读保留，禁止覆盖）。

> [!WARNING]
> **工作区安全守则**：禁止无范围执行 `git reset --hard`、`git clean` 或删除用户本地未跟踪测试数据与 `dist/` 归档包；修改文档状态请严格更新 [`docs/v5/README.md`](docs/v5/README.md) 顶部的单一活状态卡，**严禁在任何文档顶部继续采用“倒序追加日志”堆叠旧状态**。
