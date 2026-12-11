# V6 无损模块化扩展框架：零复杂度膨胀的新地形接入契约

> [!IMPORTANT]
> 本文定义 V6 最核心的工程生命线——**“一次性建立可以无损且不增加系统复杂度地添加新模块的框架系统”**。凭借此框架，即使第一期只落地**冰川山地系统**，未来陆续添加流水深切峡谷、山前冲积扇裙、干旱风沙盆地、喀斯特峰林、冲积平原、河口三角洲、火山地热群或海岸大陆架时，**既有模块零代码改动、跨模块零两两特判（拒绝 $O(N^2)$ 规则爆炸）、运行性能保持 $O(1)$ 常数级分发**。

---

## 1. 为什么传统地形模组一扩充模块就会失控？

在没有严格解耦契约的系统中，每当地形模块数量从 $1$ 增加到 $N$，通常会发生三种灾难性的复杂度膨胀：
1. **拼接规则平方爆炸（$O(N^2)$ Pairwise Adapters）**：每加一种新地形（如“三角洲”），开发者被迫去修改“冰川谷”“峡谷”“平原”“海岸”等所有旧模块，写一堆 `if (neighbor == DELTA)` 的硬编码补丁；
2. **全局共享状态污染**：新模块需要一个新物理量（如“碳酸盐岩可溶性”或“潮汐差”），结果被迫改动所有旧地形的函数签名与缓存结构；
3. **全图遍历算力线性叠加（$O(N)$ Runtime Penalty）**：区块生成时把所有已注册的 $N$ 个地形算子挨个跑一遍求权重，导致模块越多生成越慢。

---

## 2. V6 实现“$O(1)$ 边际接入成本”的四大架构支柱

V6 从底层接口设计上彻底消灭上述三种膨胀，确立以下四大正交解耦支柱：

```mermaid
flowchart TB
    BUS["支柱 1：类型化只读科学基础场总线<br/>(Typed Read-Only Foundation Field Bus)"] --> REG
    REG["支柱 2：声明式分层判断树注册表<br/>(Declarative Hierarchical Judgment Tree Registry)"] --> MOD_A["模块 1：冰川山地系统<br/>(Phase 1 已挂载)"]
    REG --> MOD_B["模块 2：流水峡谷系统<br/>(未来独立插件挂载)"]
    REG --> MOD_C["模块 N：河口三角洲 / 喀斯特 / 火山...<br/>(未来独立插件挂载)"]
    MOD_A <-->|"仅通过标准物理端口交互"| PORT["支柱 3：通用物理边界端口契约<br/>(Universal BoundaryPortContract)"]
    MOD_B <-->|"零模块间直接引用"| PORT
    MOD_C <-->|"零 O(N²) 两两特判"| PORT
    PORT --> CHK["支柱 4：全局普适不变量 + 模块自携检查器<br/>(Orthogonal Checker Rule Composition)"]
```

### 支柱 1：类型化只读科学基础场总线（`FoundationFieldBus`）

- 预先批次产出的地球物理与行星气候底座，通过类型安全的键控通道 `FieldKey<T>` 暴露为不可变只读总线：
  - 核心必选通道：`CRUST_THICKNESS_KM`、`ISOSTATIC_BASE_ELEVATION_M`、`TECTONIC_STRESS`、`MAGMA_INTRUSION`、`GEOTHERMAL_HEAT_FLUX`、`BEDROCK_LITHOLOGY_3D`、`PLANETARY_CLIMATE`、`EQUILIBRIUM_LINE_ALTITUDE`。
  - **按需惰性派生通道（Lazy Derived Channels）**：未来若新增“喀斯特地貌模块”需要 `CARBONATE_DISSOLUTION_POTENTIAL`（碳酸盐溶蚀潜势），该模块只需向总线注册一个纯函数派生键（由既有的 `BEDROCK_LITHOLOGY_3D` 灰岩占比与 `PLANETARY_CLIMATE` 水热酸度一轮算出），**无需修改任何既有基础场数据结构，也不会在非喀斯特区域产生任何求值开销**。

### 支柱 2：声明式分层判断树挂载机制（`JudgmentTreeMountPoint`）

- 宏观地形判断树与主批次细粒度情况判断树均采用**不可变编译态决策有向树（Compiled Decision Tree）**，而非写死在单个几千行 `switch-case` 文件中：
  1. **新增一个全新宏观地貌系统模块**：只需实现 `MacroLandformModule` 接口，声明其 `CausalDomainEnvelope`（存在条件谓词与指定模式锚定包络）及其内部细粒度情况判断子树，挂载到宏观判断树的对应物理区间插槽上；
  2. **在既有系统内新增一个边缘情况变体**：例如未来想在冰川山地中新增“冰下火山热液破冰喷发口（Subglacial Geothermal Cauldron）”边缘情况，只需在冰川山地判断树的 `Q_geo >= 180 mW/m² && M_volc > 0.8` 节点下挂载一个更高优先级（Specificity Priority）的叶子节点及对应的构型器类，**原有角峰、普通冰斗与半消融冰川的分支代码一行都不用改**；
  3. **运行期耗时与模块总数 $N$ 无关**：每个空间单元经宏观判断树路由后，**只激活命中的那 1 个（或过渡带最多 2 个）模块的构型器**，即使未来注册了 100 个地貌系统模块，单个区块的生成耗时依然与只有 1 个模块时完全相同！

### 支柱 3：通用物理边界端口契约（`BoundaryPortContract` —— 消灭 $O(N^2)$ 拼接的关键）

**铁律：任何地貌模块或具体情况绝不允许在代码中引用另一个模块的类名（禁止 `GlacialValley` import `RiverDelta`）！** 所有跨模块、跨情况的邻接与过渡，100% 通过纯物理量描述的 **`BoundaryPortContract`** 对接：

| 物理端口维度 | 标准枚举 / 连续物理量定义 | 物理耦合与自动相容判定机制 |
|---|---|---|
| **1. 高程与坡降端口**<br/>(`ElevationGradePort`) | 基准床面高程 $H_{\text{port}}$（m）、纵剖面顺流坡降 $S_{\text{slope}} \in [0, +\infty)$、有效谷底开口宽度 $W_{\text{floor}}$（m） | 上游出口高程必须 $\ge$ 下游入口高程；坡降量级必须落在下游模块声明的 `AcceptedSlopeRange` 内（例如三角洲要求入口坡降 $S < 0.0015$，冰川冰谷出口坡降 $S > 0.03$，自动物理互斥！） |
| **2. 水/冰质量相态端口**<br/>(`HydroCryoPhasePort`) | 相态类型：`SOLID_ACTIVE_ICE` / `ABLATING_ICE_MELTWATER_MIX` / `COLD_CHANNEL_RUNOFF` / `LOWLAND_ALLUVIAL_RIVER` / `DRY_EPHEMERAL` / `STANDING_WATER_BODY`，及流量级 $Q_w, Q_{\text{ice}}$ | 下游入口声明 `AcceptedPhaseMask` 位掩码。无需认识上游是谁，只要相态掩码与流量量级不匹配，生成器转移矩阵与主检查器立即判定非法 |
| **3. 碎屑通量与粒径谱端口**<br/>(`SedimentCargoPort`) | 固体输移强度、主导粒级（`BOULDER_COBBLE_TILL` 巨砾冰碛 / `GRAVEL_SAND_BRAIDED` 砂砾 / `SILT_CLAY_SUSPENDED` 细粒悬移质）及**专有岩石物源配比矢量 $\mathbf{p}_{\text{litho}}$** | 下游模块直接读取端口传来的 $\mathbf{p}_{\text{litho}}$ 生成沉积物方块，天然实现跨任意模块的上下游母岩物源守恒 |
| **4. 基准面终端约束**<br/>(`BaseLevelConstraint`) | `OROGENIC_HIGH_RELIEF` / `PIEDMONT_BREAK` / `REGIONAL_BASE_LEVEL` / `MARINE_LACUSTRINE_SINK` | 严格限制地形在势能级联链中的宏观生态位，彻底杜绝终端沉积地貌逆向跳进高势能剥蚀源区 |

> **这一设计的精妙之处**：当未来第 $N$ 期新增“河口三角洲模块”时，它只需如实声明自己的入口物理端口要求：`AcceptedSlopeRange = [0, 0.0015]`、`AcceptedPhaseMask = LOWLAND_ALLUVIAL_RIVER`、`RequiredGrainSize = SILT_CLAY_SUSPENDED`、`BaseLevel = MARINE_LACUSTRINE_SINK`。它根本不需要知道世界上存在“冰川冰谷模块”，而冰川冰谷（坡降 $>0.03$、相态为冰/冰水巨砾、高势能带）与它在物理端口空间中自动正交隔离，主检查器 `MC-01` 也无需添加任何特判代码就能自动拦截一切违背端口契约的非法相邻！

### 支柱 4：正交检查器规则组合（`CheckerRuleRegistry`）

预检查器（`PC`）与主检查器（`MC`）采用**“全局普适物理定律 + 模块自携专项不变量”**两级正交架构：
1. **全局普适检查层（写一次，永久保护所有未来模块）**：
   - 物理端口相容性通用核验器（自动核对所有相邻单元的 `BoundaryPortContract` 是否闭合）；
   - 势能单调与无断头逆流通用水文核验器；
   - 碎屑休止角稳定、无悬空流体/冰雪、物源矢量非零守恒与 `8192` 容器边界通用核验器。
2. **模块自携专项检查层（随模块插件自注册，仅在该模块激活域内运行）**：
   - 每个 `MacroLandformModule` 可附带若干 `ModuleSpecificCheckRule`（例如冰川山地模块附带“高地热底床与冰舌消融态一致性检查”；未来喀斯特模块附带“溶洞顶板最小安全岩层厚度与地下暗河水位一致性检查”）。互不耦合、按需触发。

---

## 3. 标准模块插件接口契约（Java 核心 SPI 蓝图）

进入代码重构阶段时，`com.geolab.worldgen.v6.spi` 包严格锁定以下五个核心纯接口（模块作者只需实现一包自包含类并注册到 `V6ModuleRegistry`）：

1. `MacroLandformModule`：模块唯一 ID、版本语义码、`CausalDomainEnvelope`（模式 A 锚定包络与模式 B 宏观判断谓词）、模块向导 UI 描述元数据（零基础导览文案 + 专业地学原理说明）、关联生物群系映射策略。
2. `SituationDecisionSubtree`：该宏观系统内部的声明式细粒度情况与边缘变体判断树定义。
3. `ParametricSituationSynthesizer`：单个具体科学情况的无状态单轮构型器——输入 `(LocalSkeletonContext, FoundationFieldSlice, UpstreamPortState)`，单轮输出连续三维床面/冰面/水面高度、三维岩土方块物性剖面与 `EmittedDownstreamPort`。
4. `ContactTransitionOperator`：标准接触带过渡算子（倒石堆楔、侧碛接触、冲积扇裙过渡、断崖岩阶过渡等可跨模块复用的纯物理几何算子库）。
5. `ModuleCheckSuite`：该模块自携的 `PC` 与 `MC` 专项检查规则集。

---

## 4. 未来新增第 $K$ 个地貌模块的标准五步 SOP（复杂度零增长检验单）

任何后续批次新增地貌系统或新增具体情况变体时，必须通过以下**“无损接入五步检验”**：

1. **建独立包**：在 `worldgen/v6/modules/<module_name>/` 下新建自包含模块包；
2. **定包络与端口**：填写该模块的 `CausalDomainEnvelope`（若支持玩家单独指定生成，给出合法地球物理锚定区间）及进出 `BoundaryPortContract`；
3. **挂判断树与单轮构型器**：编写覆盖主情况与边缘变体的判断子树，并为每个叶子情况实现单轮闭式 `ParametricSituationSynthesizer`（复用全局专有岩石体系与接触过渡算子）；
4. **附专项检查与正反测试**：注册该模块专属 `ModuleCheckSuite`，编写存在条件正例、非法端口邻接拦截反例与 `8192` 落块确定性回归测试；
5. **零侵入验收门禁**：**检查 `git diff`——除模块注册表清单与 UI 选项解锁状态外，既有已验收地貌模块（如 `glaciated_alpine`）的核心构型与判断代码修改行数必须严格为 `0`！**
