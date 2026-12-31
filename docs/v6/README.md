# V6 科学唯物主义生成体系：总纲与唯一实时状态入口

> [!IMPORTANT]
> **全仓唯一活状态表与现行最高权威总纲（2026-12-11 确立）**
> 本文件顶部“当前实时状态卡”是 `codex/v6-scientific-materialism` 重构主线上**唯一**记录当前分支、架构状态、已落地阶段与近期开发指令的权威入口。早期 `docs/v5/` 及更早期的 `docs/design/`、`docs/handoff/`、`docs/implementation/` 均已正式封存为历史只读档案。更新项目进度时必须**直接覆写更新本状态卡**，将退居历史的阶段记录移入文末简表，**严禁在任何文档顶部采用“倒序追加日志”堆叠旧状态**。

---

## 0. 当前实时状态卡（Single Live Status Card）

| 维度 | 当前权威事实（[0.4.0-v6.11](../../gradle.properties) 开发版 / development build） |
|---|---|
| **最高总体精神** | 本总纲及 [`01`–`07`](01-SCIENTIFIC-MATERIALISM-AND-JUDGMENT-PARADIGM.md) V6 主干系列规范（独立完整定义，不依赖已封存旧文档作为执行前提） |
| **开发分支 / Development branch** | 基于 `codex/v6-scientific-materialism` 的 `f09f35f` 独立开发 `codex/v6-alpine-hydrology`。原分支与历史包保持不变。Independent worktree based on V6.7 at `f09f35f`. Original branch and archived packages preserved. |
| **模型验证 / Model verification** | 仓库根目录用 JDK 25 运行 [`java tools/V6Model.java verify`](../../tools/V6Model.java)。23 组模型测试通过，含[格式 1–11 续生成](../../src/test/java/com/geolab/worldgen/v6/V6SavedTerrainRegressionTest.java)共 56,320 柱和[逐米材质](../../src/test/java/com/geolab/worldgen/v6/V6ColumnMaterialTest.java)。23 model runs passed on Java 25, with 3,072 columns each for formats 1–7 and 5,632 for format 8 (361eb53). Formats 9–11 match 7,680 columns from b3ff815, 9,728 from 688735c and 11,776 from cde0846. |
| **核心范式** | 双批次四职责、定性判断树与连续单轮构型已实现。V6 规范的完整科学覆盖仍未验收。当前版本只核实到表内列出的局部机制与几何，不能以源码架构宣称全套流程完整 |
| **世界范围双模式契约** | 已落地 **模式 A：指定地貌系统模式（`DESIGNATED_SYSTEM`，首期默认锚定 `geolab:glaciated_alpine` 合法地球物理与水热成因包络）** 与 **模式 B：行星全域自由耦合模式（`PLANETARY_COUPLED` SPI 已就绪）** |
| **模块化扩展架构** | 已落地 $O(1)$ 无损模块化 SPI（`FoundationFieldBus` 开放只读总线与纯函数派生通道、`CompiledJudgmentTree`、`BoundaryPortContract` 物理边界端口反拼贴语法、`CheckerRuleRegistry`），实测动态挂载第 2 模块后既有模式 A 世界生成与重开 100% 逐位不变 |
| **首期专题范围** | 冰川山地 `geolab:glaciated_alpine` 为当前唯一宏观模块。六个子系统共 24 类情况均已在自然样本中命中。新建世界含局部双源汇冰中碛、分汊复汇砾石滩、液态跌水和冰瀑。大型冰川流域与跨窗口水量物质量守恒仍未完成。早期逐项证据见 [v6.2 实施审计](08-IMPLEMENTATION-AUDIT-2026-12-13.md) |
| **生成器与身份 / Generation** | `geolab:v6_scientific_terrain`，容器 `Y=-2048..6143`，海平面 `-1024`。新世界[格式 11](../../src/main/java/com/geolab/worldgen/v6/core/V6WorldIdentity.java)生成局地冰蚀洼地，逐米判定泄水岩槛、岩床汇水范围、水量和沉积。[谷冰川横断面](PLAYTEST-0.4.0-v6.9.md)由谷心向边缘逐渐减薄，[冰下空腔和冰面](PLAYTEST-0.4.0-v6.10.md)共用局部融蚀量。[六组冰缘样地](PLAYTEST-0.4.0-v6.11.md)内部孤冰由 1,651 根减至 105 根，原有 246,993 对共享冰面仍相连。格式 1 至 10 按原身份续生成。New worlds use `/terrain-11` with metre-scale rock drainage, water budgets and silt. Valley ice thins toward the margins with a parabolic profile. Local roof closure uses part of the same basal opening. Firn retention uses a centred 24 m slope. Steep margins shed thin isolated columns while retaining lateral ice contacts. Existing worlds keep formats 1–10. |
| **冰斗验证 / Cirque evidence** | [逐区块回读](../../src/test/java/com/geolab/worldgen/v6/V6CirqueProjectionTest.java)实测 5 个湖和 3 个干地对照，含跨 512 m 和 2,048 m 接缝的等水位湖。`/geolab locate tarn` 逐米查湖面并另选岩岸，`/geolab explain` 显示沉积和收支。冰腔另按[空气连通性](../../src/main/java/com/geolab/worldgen/v6/carrier/V6IcePortal.java)区分洞口、封闭、无空气与未决。已导出[等比例剖块](figures/section-73.png)，可查[复现坐标、成因和限制](PLAYTEST-0.4.0-v6.8.md)。Checked chunk projections for five tarns and three dry controls, including a lake crossing both domain and pre-batch seams. Tarn search checks the water target and dry shore separately. Local overflow potential only. A true-scale cutaway shows the bed beneath the silt. Ice cavities require a six-face air route to qualify as portals. [退水与分池实验 / Seasonal storage](SEASONAL-WATER.md) 单独试算，不改写存档或生成规则。The experiment preserves generated terrain. [冰体追踪 / Connected ice](ICE-BODIES.md) 扣除冰下空气和水。Ice volumes exclude basal voids and water. |
| **冰体采样 / Ice survey** | [同格网对照](ICE-GRID.md)以 1,734 点命中 47 个独立冰体。四个符合面积范围的冰体平均比参照厚 2.73 m。另加两组已有案例后，7 个适用冰体中有 1 个偏薄，平均差 +2.15 m。The grid survey checks shared ice faces and external rings. The reference remains an independent comparison. |
| **游戏验收 / Native checks** | 当前环境下载 NeoForm Runtime 2.0.27 返回 HTTP 403。V6.11 尚未执行完整 `verifyV6All jar`、服务器重开、流体和客户端飞行。V6.11 still needs native build, save/reopen, fluid and client checks. [V6.7](PLAYTEST-0.4.0-v6.7.md) evidence applies only to its archived JAR. |

---

## 1. 为什么要推翻 V5 并建立 V6 科学唯物主义体系？

在已封存的 V5 S2 阶段，工程上曾尝试在每个 `128m` 宏分片内通过多达 50 余个算子版本（`v20–v77`：320 年冰岩同步时间步、冰应变热、底床磨蚀、子步表面质量平衡、级联 Exner 泥沙输运等）实时数值积分出每一个方块高度。实践证明，这条路线落入了**机械唯物主义（拉普拉斯妖式的数值还原论）**陷阱：

1. **计算机微积分不可能还原真实地质史**：真实山岳与冰川地貌是数百万年三维构造应力、多期岩浆侵入、节理破裂网络与第四纪多旋回冰期非线性突变的结果。用粗糙网格跑几百步简化偏微分方程，既无法自然涌现跨尺度地貌组合（例如在保住尖锐角峰的同时自然产出低冰蚀宽钝峰帽与完整谷系），又把极度简化的玩具方程误当成了自然界本身。
2. **时间步迭代造成灾难性的性能与调参泥潭**：$O(N_{\text{grid}} \times T_{\text{steps}})$ 的耦合循环导致服务端区块生成严重落后、长距离飞行卡顿，且每改一个微物理系数都会引发连锁副作用。
3. **科学唯物主义的正确解法——“详尽判断树 + 单轮参数化科学计算”**：
   - 自然地理学早已将地貌规律提炼为**分层次的存在条件判据（定性必然性）**与**地貌范式体的形态—物质定量关系（定量规律性）**。
   - **判断树负责“定性与边缘情况”**：一棵足够大、足够详尽、覆盖充分边缘情况的科学判断树，能够在纳秒级（比时间步微积分快 $10^4$ 倍以上）精准裁决“在当前地壳厚度、地热、岩性、节理与水热条件下，必然发育哪一种宏观地形系统、哪一种具体地貌情况及哪一种特殊边缘变体”，且极易无损扩充新分支。
   - **单轮计算负责“定量、多样性与科学融合”**：判断树的每一个叶子节点**绝不输出死板的固定预制模板**，而是绑定一组**受连续地球物理场驱动的单轮闭式参数化构型方程与三维物源融合算子**。地壳厚薄、岩浆变质晕、大地热流、岩石抗压强度、节理产状与汇冰面积的连续变化，使同一判断分支下的每一座角峰、每一条冰川谷、每一处半消融冰舌都拥有独一无二且严格符合地学定律的三维几何与岩层剖面。

---

## 2. V6 不可动摇的八大核心铁律

1. **零时间步迭代的双批次·四职责流水线**：
   全链路严格划分为**预先批次（预生成器 `PG` $\rightarrow$ 预检查器 `PC` $\rightarrow$ 冻结科学底座与宏观地形蓝图）**与**主批次（主生成器 `MG` $\rightarrow$ 主检查器 `MC` $\rightarrow$ `8192` 世界 1 米原生方块发布）**。全流程禁止运行多时间步 PDE 演化循环。
2. **预先批次的地球物理随机底座与成因分配**：
   预先批次通过受地球物理协方差约束的一轮随机抽样，生成地壳厚度（艾里均衡基底）、构造断裂网络、岩浆侵入与接触变质分布、地热通量场、三维基底岩性省与行星三圈环流水热场，并经宏观判断树与预检查器完成宏观地形系统分配与势能拓扑定型。
3. **判断树与单轮构型协同、拒绝平庸与拒绝模板拼贴**：
   严禁使用 `.nbt` 建筑预制件、固定周期正弦波外延或无成因终态白噪声；所有具体地貌情况均由细粒度判断树选型、由连续基础科学场参数化一轮算出，并通过上游环境异质性实现“自然探索不平庸、罕见形态有成因、绝不泛滥成奇观乐园”。
4. **生成器相容语法与主检查器独立否决双重防线**：
   具体情况之间必须满足纵剖面势能锁合、上下游岩石物源守恒继承与接触带过渡算子融合；主生成器通过物理端口转移矩阵从源头禁止荒谬组合，主检查器对“冰川冰谷直连河流三角洲”“逆流水坑”“深部高地热与冷底巨厚冰盖冲突”等反科学布局执行独立一票否决。
5. **尊重玩家指令的世界范围双模式契约**：
   当玩家在向导中指定生成单一地貌系统（如第一期的“冰川山地系统”）时，启用**指定地貌系统模式**：主动舍弃跨大陆—大洋—沙漠的行星级拼图（绝不违背玩家意愿去生成整个星球的其他地貌），通过受控成因包络锚定使全域基础场落在所选系统合法成立的参数子空间内，100% 保留并深化所选系统内部及直接过渡边缘的科学性。
6. **无损、零复杂度膨胀的模块化扩展框架**：
   框架一次性确立标准只读基础场总线、声明式判断树注册表、类型化物理边界端口（`BoundaryPortContract`）与正交检查器接口。未来新增第 2、第 10、第 50 个地貌系统或情况变体时，**严禁修改既有地貌模块源码，严禁编写 $O(N^2)$ 两两拼接特判规则**。
7. **固定 `1 格 = 1 米` 尺度与 `8192` 超高世界硬约束**：
   正式维度容器固定为 `Y = -2048..6143`（总高 `8192`，全球海平面 `Y = -1024`，自然总包络 `Y = -1500..4000`，海拔 $H = Y + 1024$）。**绝对禁止退回原版 `384` 高度，绝对禁止使用 `tanh` 等非线性函数压平山顶。**
8. **专有地质方块主力与“科学绝不向游戏性妥协”**：
   以模组自研专有岩石、风化物、冰碛物与矿物方块体系（泥岩、灰岩、石英岩、角页岩、大理岩、片岩、片麻岩、砂岩及后续扩展）为主力，原版方块仅在物理语义恰当时配合，三维内部物性与视觉方块解耦。未来接入矿产与生存资源时，**严禁采用违背母岩、岩浆热液、变质或沉积成矿规律的原版随机散点塞矿**。

---

## 3. V6 权威规范文档地图

本套 `docs/v6/` 文档为**完全自包含的独立规范体系**。建议按 `README` $\rightarrow$ `01` $\rightarrow$ `02` $\rightarrow$ `03` $\rightarrow$ `04` $\rightarrow$ `05` $\rightarrow$ `06` $\rightarrow$ `07` 顺序阅读：

| 文档 | 权威职责 |
|---|---|
| [`01 科学唯物主义与判断—构型范式`](01-SCIENTIFIC-MATERIALISM-AND-JUDGMENT-PARADIGM.md) | 批判机械唯物主义；确立详尽判断树与单轮连续参数化计算的精确分工、世界范围双模式哲学与科学误差边界 |
| [`02 双批次·四职责统一架构`](02-DUAL-BATCH-FOUR-ROLE-ARCHITECTURE.md) | `PG/PC/MG/MC` 四职责边界、零时间步流水线、多尺度空间索引窗口、有界修正状态机与存档生成身份契约 |
| [`03 预先批次：基础场、判断树与预检查`](03-PRE-BATCH-FOUNDATION-AND-DECISION-TREE.md) | 地壳厚度/岩浆/地热/断裂/岩性省受约束随机场、`90,000 m` 行星三圈环流、指定模式包络锚定、宏观地形判断树与 `PC` 门禁 |
| [`04 主批次：情况树、参数化构型、融合与主检查`](04-MAIN-BATCH-SITUATIONS-SYNTHESIS-AND-BLENDING.md) | 中尺度骨架提取、细粒度情况与边缘变体判断树、单轮三维几何/地层构型计算、纵剖面锁合与物源融合、`MC` 独立否决门禁 |
| [`05 无损模块化扩展框架`](05-LOSSLESS-MODULAR-FRAMEWORK.md) | 基础场只读总线、声明式判断树插件挂载、`BoundaryPortContract` 物理端口协议、正交检查规则与 $O(1)$ 新模块接入 SOP |
| [`06 第一期专题：冰川山地系统规范`](06-PHASE1-GLACIATED-ALPINE-SYSTEM-SPEC.md) | 冰川山地指定模式参数包络、六大子系统完整情况判断树（含角峰/钝峰帽/冰斗/冰川谷/半消融冰川/冰碛/湖盆）与端口否决矩阵 |
| [`07 MC 8192 载体、资产复用与交付验收`](07-MINECRAFT-8192-CARRIER-AND-DELIVERY-PLAN.md) | MC `26.2` / NeoForge `26.2.0.76` 接入、`8192` 超高世界与专有方块铁律、旧代码去留裁决表、`M0–M3` 实施路线图与验收门禁 |

---

## 4. 历史封存资料效力界定

| 历史目录 / 文件 | 封存状态与使用边界 |
|---|---|
| [`docs/v5/*`](../v5/README.md) 及 [`docs/design/15-CLIMATE-FIELD-GENERATION-DRAFT.md`](../design/15-CLIMATE-FIELD-GENERATION-DRAFT.md) | **V5 阶段封存档案（2026-10-23 至 2026-12-06）**。其中的时间步 DAG 算子链（`v1–v77`）、`G1` 演化迭代协议与 S1/S2 阶段指令已全面停止执行；V6 承接的 `8192` 载体、专有岩石与行星气候坐标均已在 `docs/v6/` 中独立完整重立 |
| `docs/design/01–14`、`docs/handoff/*`、`docs/implementation/*`、`docs/feedback/*`、`docs/research/*` 及 `docs/` 根下旧记录 | **V1–V4 / CSG 早期历史档案**。仅供查阅项目演进史与早期 MC 26.2 区块存储/发送底层实验数据，无任何现行架构效力 |

---

## 5. V6 演进里程碑简表（按时间正序归档）

- **2026-12-11（基线合流与 V5 封存）**：在 `codex/0.3.8.5-package-docs-overhaul-ui-updates-code-fixes` 提交保存本地最新 `0.3.8.8`（`v66–v77`）成果（`44d523a`），合并远端 `origin/main` 的 `AGPL-3.0-only` 许可证与双语导览（`8acc589`）并同步更新远端 `main`；切出 `codex/v6-scientific-materialism` 分支并整体封存 `docs/v5/`。
- **2026-12-11（V6 `Phase 0` 科学唯物主义规范体系定稿）**：完整建立 `docs/v6/README.md` 及 `01–07` 主干规范，确立“双批次·四职责·详尽判断树 + 单轮参数化构型与融合”体系、无损模块化扩展框架、指定地貌系统模式契约与第一期冰川山地系统完整设计；严格停在代码修改之前等待检阅。
- **2026-12-12（V6 `M0–M3` 核心框架、冰川山地系统与 `8192` 载体全链路落地验收）**：完成 `com.geolab.worldgen.v6` 全部 `33` 个生产类与 `4` 套自动化验收门禁（`verifyV6M0Spi`、`verifyV6M1PreBatch`、`verifyV6M2MainBatch`、`verifyV6M3Compliance` 汇总为 `verifyV6All`）：实现无损 $O(1)$ 模块化 SPI、单轮协方差地球物理场与 `90,000 m` 行星三圈环流采样（`11.54 ms/tile`）、紧支撑多核 $C^1/C^2$ 构造脊谷骨架与 24 类冰川山地情况单轮三维构型（最大实测高差 `1802 m`，跨接缝 8 线程 100% 逐位确定性）、`PC-01..04` 与 `MC-01..05` 双重独立否决门禁，以及 `geolab:v6_scientific_terrain` `8192` 超高世界载体、4 页向导、行星 HUD 与 `/geolab` 诊断检索体系接入。

- **2026-12-13（格式 3）**：局部双源汇冰、分汊河段、冰瀑和跌水进入冰川山地主模块，详见[历史审计](08-IMPLEMENTATION-AUDIT-2026-12-13.md)。
- **格式 4 和 5**：峰冠和谷壁分开锁定生成身份；光照按页复制，按柱复用物理场，增加固定机位的原生截图、剖面和旧世界续生成检验。
- **格式 6 和 7 / Formats 6 and 7**　异质峰冠和外伸冰斗加入沿节理切蚀。旧版验收按 [V6.7 试玩说明](PLAYTEST-0.4.0-v6.7.md) 中的制品哈希归档。Joint-driven crown erosion and the archived native evidence belong to that build.
