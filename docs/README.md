# GeoLab 文档目录导航 / Documentation Index

[中文](#中文) | [English](#english)

---

## 中文

> [!IMPORTANT]
> **唯一权威总纲与当前实时状态入口**：[`docs/v5/README.md`](v5/README.md)
> 本页（`docs/README.md`）仅作为全仓库文档的**静态分类索引与效力说明**，不记录日常版本进度、不指定临时分支或测试包。任何关于“当前默认模型、当前分支、近期优先任务”的信息，一律以 [`docs/v5/README.md`](v5/README.md) 顶部状态卡为准。顶层项目说明、重要修改协议与 `AGPL-3.0-only` 许可条款见 [`../README.md`](../README.md#中文)。

### 1. 文档权威层级与维护制度

为根治历史遗留的“多头权威”与“倒序追加日志互相覆盖”问题，全仓文档严格执行以下三级制度：

1. **第一级（最高主干契约）**：[`docs/v5/README.md`](v5/README.md) 及 [`docs/v5/01`–`07`](v5/README.md) 主干系列文档。定义科学基础、七层空间职责、生成与检查门禁协议、1 米尺度与 `8192` 超高世界硬约束、专有地质方块策略、抗平庸条件多样性原则及唯一 UI 入口规范。任何细分执行文档不得违背主干精神。
2. **第二级（现行主线方向与增量记录）**：[`docs/v5/`](v5/README.md) 下的 S2 主线方向文档（如 [`S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md`](v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md)、[`S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md`](v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md)、[`S2-ASYMMETRIC-HORN.md`](v5/S2-ASYMMETRIC-HORN.md)）及已审定并入主干的 [`design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`](design/15-CLIMATE-FIELD-GENERATION-DRAFT.md)。切片记录仅证明对应提交的局部实验与验证边界，不能覆写第一级主干契约。
3. **第三级（历史归档证据）**：`docs/` 根目录早期文档、`docs/design/01`–`14` 及 `CAUSAL_*`、`docs/handoff/`、`docs/implementation/`、`docs/feedback/`、`docs/research/`，以及 `docs/v5/` 内关于 S1 固定有限域旧主线与旧交接的记录。它们作为带日期的历史证据保留（“当前”、分支、耗时和测试数量均指各记录当时的检出与测试范围），**严禁将其中的旧分支名、旧目录路径（如 `build/v4-fixes`）、纯原版方块限制、`3:2` 配额或历史指令当作现行命令执行**。

> [!CAUTION]
> **严禁倒序追加覆盖**：更新项目进度时，必须直接编辑更新唯一权威总纲顶部的“当前实时状态卡”，将退居历史的阶段记录归入历史小节，禁止在文件开头不断堆叠新的“当前默认/最新安装”段落。

### 2. 现行有效文档（`docs/v5/` 主干与主线）

#### 2.1 V5 主干设计系列
- **[`v5/README.md`](v5/README.md)**：**V5 总纲与唯一实时状态卡**
- [`v5/01-SCIENTIFIC-FOUNDATION.md`](v5/01-SCIENTIFIC-FOUNDATION.md)：科学目标、继承初态/外部强迫/演化响应/未分辨细节四分法与误差边界
- [`v5/02-UNIFIED-ARCHITECTURE.md`](v5/02-UNIFIED-ARCHITECTURE.md)：`L7–L1` 七层空间职责与 `G1/C1/G2/C2` 四个生成检查职责的统一架构
- [`v5/03-GENERATION-METHOD.md`](v5/03-GENERATION-METHOD.md)：先演化核验冻结、再按需落块（含种子大世界分片/流域级按需因果协议）
- [`v5/04-EXTENSION-AND-PERFORMANCE.md`](v5/04-EXTENSION-AND-PERFORMANCE.md)：多过程扩展耦合控制、去平庸化条件教学多样性原则与性能门禁
- [`v5/05-MINECRAFT-AND-REUSE.md`](v5/05-MINECRAFT-AND-REUSE.md)：MC `26.2` / NeoForge `26.2.0.76` 接入、8192 超高世界硬约束、专有地质方块体系与旧资产复用边界
- [`v5/06-DELIVERY-AND-ACCEPTANCE.md`](v5/06-DELIVERY-AND-ACCEPTANCE.md)：阶段里程碑与最小必要证据验收标准
- [`v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md`](v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md)：高山高寒综合专题承接规范及原 91 项（79/9/3）历史地貌需求交叉索引
- [`design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`](design/15-CLIMATE-FIELD-GENERATION-DRAFT.md)：行星三圈环流、气候—地形双轴四级决策树与高山海拔区间审定规范

#### 2.2 S2 实现主线与阶段记录
- [`v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md`](v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md)：高山高寒综合专题整合决策与三层分辨率输出原则
- [`v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md`](v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md)：S2 种子驱动高山主线规范
- [`v5/S2-ASYMMETRIC-HORN.md`](v5/S2-ASYMMETRIC-HORN.md) / [`v5/S2-DEGLACIATED-GROUND.md`](v5/S2-DEGLACIATED-GROUND.md) / [`v5/S2-RETREAT-TRANSECT.md`](v5/S2-RETREAT-TRANSECT.md) / [`v5/S2-RIDGE-SNOW-DRIFT.md`](v5/S2-RIDGE-SNOW-DRIFT.md)：S2 峰部形态族、退冰地面与山脊风吹雪专项记录

### 3. 历史证据归档目录（只读溯源，无现行执行效力）

| 目录 / 文件组 | 历史时期 | 归档定位与使用边界 |
|---|---|---|
| [`v5/PART1-IMPLEMENTATION-LEDGER.md`](v5/PART1-IMPLEMENTATION-LEDGER.md)、`v5/S1-*.md`、`v5/PLAYTEST-*.md` | V5 S1 有限域原型期 | **S1 历史留档**。S1 固定有限域与正弦外延已冻结停用。 |
| [`handoff/`](handoff/01-START.md)（含 `01–06`、`HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md`、`REMOTE_SYNC_2026-10-19.md`） | 0.2.0 – V4 / CSG 迁移期 | **历史交接证据**。仅供查证当时检出快照的边界，旧分支、`build/v4-fixes`、纯原版方块限制及 `3:2` 目标均已作废。 |
| [`design/01`–`14`](design/01-FIVE-SCALE-EVENT-ARCHITECTURE.md) 及 [`CAUSAL_*`](design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md) | V3 五级架构 – V4 米制与七层旧稿 | **历史设计档案**。无造墙湖盆、地貌名录与 1m 超高世界可行性可供原理参考；执行路线已废止。 |
| [`implementation/`](implementation/STATUS_0.3.0.md)（含 `CAUSAL_MIGRATION_LEDGER_2026-10-15.md`） | 0.3.x – V4 / CSG 局部迁移记录 | **历史台账归档**。记录当时阶段证据与缺口，不再作为现行待办源。 |
| [`feedback/`](feedback/PLAYTEST_FEEDBACK_ZH.md) 与 [`research/`](research/2026-10-03-geolab-v4-science-and-performance.md) | V4 性能/卡顿/检查器审计 | **历史诊断证据**。MC 26.2 区块发送、OOM 与检查器反例可供工程参考。 |
| `docs/` 根目录其余 `.md`（`PLAN*.md`、`REGIONAL_EVENTS_V2*`、`RELEASE_*`、`ACCEPTANCE_*`、`PLAYTEST_0.3.*`） | 0.1 – 0.3.8 早期 | **早期演进档案**。仅供项目演进史查阅。 |

---

## English

- [Project overview, change protocol & AGPL-3.0-only license](../README.md#english): build environment (`0.3.8.8`, Minecraft `26.2`, NeoForge `26.2.0.76`, JDK `25`), commands, licensing, and acceptance boundaries.
- [Active V5/S2 specification & live status card](v5/README.md): single authoritative entry point for active architecture (`v5/01`–`07`), planetary climate–terrain wizard (`design/15`), verified S2 horn/cirque/snow records, and open performance checks.
- **Historical evidence** (`handoff/`, `design/01`–`14`, `implementation/`, `feedback/`, `research/`, and root dated records such as [`handoff/REMOTE_SYNC_2026-10-19.md`](handoff/REMOTE_SYNC_2026-10-19.md), [`implementation/CAUSAL_MIGRATION_LEDGER_2026-10-15.md`](implementation/CAUSAL_MIGRATION_LEDGER_2026-10-15.md), and [`handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md`](handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md)): preserved read-only as dated evidence of what was tested at each historical checkpoint; branches, timings, test counts, and legacy rules (`build/v4-fixes`, vanilla-only block limits, `3:2` quotas) refer strictly to their historical checkouts and are no longer active instructions.
