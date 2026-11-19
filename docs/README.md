# GeoLab 文档目录导航

> [!IMPORTANT]
> **唯一权威总纲与当前实时状态入口**：[`docs/v5/README.md`](v5/README.md)
> 本页（`docs/README.md`）仅作为全仓库文档的**静态分类索引与效力说明**，不记录日常版本进度、不指定临时分支或测试包。任何关于“当前默认模型、当前分支、近期优先任务”的信息，一律以 [`docs/v5/README.md`](v5/README.md) 顶部状态卡为准。

---

## 1. 文档权威层级与维护制度（2026-11-13 确立）

为根治历史遗留的“多头权威”与“倒序追加日志互相覆盖”问题，全仓文档严格执行以下三级制度：

1. **第一级（最高主干契约）**：[`docs/v5/README.md`](v5/README.md) 及 [`docs/v5/01`–`07`](v5/README.md) 主干系列文档。定义科学基础、七层空间职责、分片/流域级 `G1→C1→冻结→G2→C2` 协议、1 米尺度与 `8192` 超高世界硬约束、专有地质方块策略、抗平庸条件多样性原则及唯一 UI 入口规范。任何细分执行文档不得违背主干精神。
2. **第二级（现行主线方向与增量记录）**：[`docs/v5/`](v5/README.md) 下的 S2 主线方向文档（如 [`S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md`](v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md)、[`S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md`](v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md)）及各版本切片实验/验证记录。切片记录仅证明对应提交的局部实验与验证边界，不能覆写第一级主干契约。
3. **第三级（前瞻讨论稿与历史归档）**：
   - **未冻结前瞻讨论稿**：[`docs/design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`](design/15-CLIMATE-FIELD-GENERATION-DRAFT.md)（与 V5 兼容的气候场生成顺序讨论稿，未授权直接编码）。
   - **已作废历史档案**：`docs/` 根目录其余旧文档、`docs/design/01`–`14` 及 `CAUSAL_*`、`docs/handoff/` 全部文档、`docs/implementation/` 全部文档、`docs/feedback/`、`docs/research/`，以及 `docs/v5/` 内关于 S1 固定有限域旧主线与旧交接的记录。它们仅作科学问题溯源、反例参考与历史证据查验，**严禁将其中的分支名、目录路径（如 `build/v4-fixes`）、原版方块限制、`3:2` 配额或开发指令当作现行命令执行**。

> [!CAUTION]
> **严禁倒序追加覆盖**：更新项目进度时，必须直接编辑更新 [`docs/v5/README.md`](v5/README.md) 的“当前实时状态卡”，将退居历史的阶段记录归入历史小节，禁止在文件开头不断堆叠新的“当前默认/最新安装”段落。

---

## 2. 现行有效文档（`docs/v5/` 主干与主线）

### 2.1 V5 主干设计系列（最高指导精神）
- **[`v5/README.md`](v5/README.md)**：**V5 总纲、唯一实时状态卡与合规整改待办清单**
- [`v5/01-SCIENTIFIC-FOUNDATION.md`](v5/01-SCIENTIFIC-FOUNDATION.md)：科学目标、继承初态/外部强迫/演化响应/未分辨细节四分法与误差边界
- [`v5/02-UNIFIED-ARCHITECTURE.md`](v5/02-UNIFIED-ARCHITECTURE.md)：`L7–L1` 七层空间职责与 `G1/C1/G2/C2` 四个生成检查职责的统一架构
- [`v5/03-GENERATION-METHOD.md`](v5/03-GENERATION-METHOD.md)：先演化核验冻结、再按需落块（含种子大世界分片/流域级按需因果协议）
- [`v5/04-EXTENSION-AND-PERFORMANCE.md`](v5/04-EXTENSION-AND-PERFORMANCE.md)：多过程扩展耦合控制、去平庸化条件教学多样性原则与性能门禁
- [`v5/05-MINECRAFT-AND-REUSE.md`](v5/05-MINECRAFT-AND-REUSE.md)：MC `26.2` / NeoForge `26.2.0.76` 接入、8192 超高世界硬约束、专有地质方块体系与旧资产复用边界
- [`v5/06-DELIVERY-AND-ACCEPTANCE.md`](v5/06-DELIVERY-AND-ACCEPTANCE.md)：阶段里程碑（S1 已冻结原型、S2 现行种子高山主线、S3/S4 持续演进）与验收标准
- [`v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md`](v5/07-PART1-ALPINE-BARE-ROCK-SCOPE.md)：高山高寒综合专题承接规范及原 91 项（79/9/3）历史地貌需求交叉索引

### 2.2 S2 现行实现主线核心文档
- [`v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md`](v5/S2-ALPINE-HIGH-COLD-INTEGRATED-DIRECTION-2026-11-09.md)：高山高寒综合专题整合决策与“计算网格 → 规范连续状态 → 米级方块投影”三层分辨率原则
- [`v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md`](v5/S2-SEEDED-ALPINE-MAINLINE-2026-11-02.md)：停止 S1 扩展、转向 S2 种子驱动高山主线的约束规范（已按 2026-11-13 裁决对齐超高世界、分片门禁与一体化范围）
- [`v5/S2-MATERIAL-AWARE-RUNOFF-V15-2026-11-07.md`](v5/S2-MATERIAL-AWARE-RUNOFF-V15-2026-11-07.md)：当前默认算法基线 `v15` 记录（注：其 384 高度载体待执行合规迁回 8192）
- [`v5/S2-HILLSLOPE-CAUSAL-HALO-2026-11-08.md`](v5/S2-HILLSLOPE-CAUSAL-HALO-2026-11-08.md) / [`v5/S2-OPEN-LAND-GLACIER-2026-11-08.md`](v5/S2-OPEN-LAND-GLACIER-2026-11-08.md)：最新源码性能优化与古冰川地面演化前置条件实验记录

### 2.3 V5 历史里程碑与审计留档（只读溯源，不再扩展）
- [`v5/PART1-IMPLEMENTATION-LEDGER.md`](v5/PART1-IMPLEMENTATION-LEDGER.md) 与 [`v5/CONTENT-AUDIT-79-2026-11-02.md`](v5/CONTENT-AUDIT-79-2026-11-02.md)：S1 阶段及原 79 项交叉索引的历史实施证据台账（S1 已冻结，79/9/3 不再作为完成率分母）
- `v5/S1-*.md`、`v5/PLAYTEST-*.md`、`v5/HANDOFF-*.md`：S1 原型迭代、早期试玩回执与历史检查点快照（交接指令已作废）

---

## 3. 前瞻讨论稿（未冻结）

- [`design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`](design/15-CLIMATE-FIELD-GENERATION-DRAFT.md)：探讨 `L7–L4` 大尺度环流背景、海陆/初始地形骨架与连续气候场耦合顺序的讨论稿（与 V5 总体精神兼容，待评审定稿后再进入实施）。

---

## 4. 已作废历史归档目录（仅供地学/工程问题溯源，无现行指导效力）

以下目录及文件均已被 **V5 主干体系**取代，顶部已标注作废说明：

| 目录 / 文件组 | 历史时期 | 归档定位与禁用提醒 |
|---|---|---|
| [`handoff/`](handoff/01-START.md)（含 `01–06`、`HANDOFF_*`、`REMOTE_SYNC_*`） | 0.2.0 – V4 / CSG 迁移期 | **全部作废**。其中的分支名、`build/v4-fixes` 路径、“仅用原版方块”、“3:2 软目标”及测试命令严禁继续执行。 |
| [`design/01`–`14`](design/01-FIVE-SCALE-EVENT-ARCHITECTURE.md) 及 [`CAUSAL_*`](design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md) | V3 五级架构 – V4 米制与七层旧稿 | **执行路线已作废**。其中无造墙湖盆（`01`）、地貌名录（`06`/`09`）、1m 超高世界可行性（`10`/`11`）保留原理参考；五层 `L0–L4` 编号、`3:2` 硬配额（`08`）与渐进修补 V4 路线已废止。 |
| [`implementation/`](implementation/STATUS_0.3.0.md) | 0.3.x – V4 / CSG 局部迁移记录 | **全部归档**。包含 `STATUS_0.3.0.md`、`IMMEDIATE_RELATIONAL_ARCHITECTURE_PLAN_2026-10-05.md`、`PHASE1_BARE_ROCK_CHECKLIST.md` 等旧账本与局部算法记录，不再作为待办任务源。 |
| [`feedback/`](feedback/PLAYTEST_FEEDBACK_ZH.md) 与 [`research/`](research/2026-10-03-geolab-v4-science-and-performance.md) | V4 性能/卡顿/检查器审计 | **历史诊断证据**。其中的 MC 26.2 区块发送、OOM 排查与检查器反例可供工程参考，性能指标仅代表当时旧代码快照。 |
| `docs/` 根目录其余 `.md`（`PLAN*.md`、`REGIONAL_EVENTS_V2*`、`RELEASE_*`、`ACCEPTANCE_*`、`PLAYTEST_0.3.*`） | 0.1 – 0.3.8 早期 | **早期历史档案**。仅供项目演进史查阅。 |
