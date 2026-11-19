# V4 共同环境、高程基准和生成事件依赖 — 2026-10-01

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

本轮按用户要求先完成共同基础接线，再继续79组内容。基线为已推送的 `7d9708ea9a6bcc18d39a3bb0511304c03fdb707a`；本轮已获用户允许推送，版本/JAR/部署不变。这里的“完成”指共同区域数据、现有编译器消费和事件依赖基础，不能据此把20组共同环境对象或79组整组标为游戏完成。

> 后续批准决策：海平面采用Y=-1024；详见 `V4_VERTICAL_DATUM_DECISION_2026-10-01.md`。下表记录本批区域组织之前的Y=0历史实现，不作为新设计基准。

## 高程基准与实际最低面

| 项目 | 当前共同契约 | 如何使用 |
| --- | --- | --- |
| 世界承载 | Y=-2048..6143，共8192格 | `TallWorldSpec.scientificBareRock()`，拒绝其他世界规格 |
| 海拔零点 | Y=0 | 所有区域和局部过程共享；不自动生成海洋 |
| 模型尺度 | 1米=1格 | 原生V4，没有缩放V3样区 |
| 自然地形包络 | -1500..4000米 | 宿主、侵蚀后表面、沉积和有水列超出则拒绝，不截成平面 |
| 谷地建议搜索 | 600..1500米 | 在真实宿主中逐米调查符合条件的列 |
| 脊线建议搜索 | 1800..3000米 | 只是高程筛选；还需要真实脊路、地形和过程证据 |
| 焦点高峰建议搜索 | 3000..3600米 | 只是高程筛选；不由高度标签直接认定角峰 |

**没有统一的“最低生成平台”。** `MetreRegionalEnvironment` 的最低宿主来自本区域实际控制场；局部侵蚀可以继续降低它，但必须保留同一原始宿主并留在自然包络内。天然包络下限-1500也不表示各区域必须到达该高度。

合成验证一：同一区域宿主3200→1400→200米连续过渡，最低200米依旧成立，尽管低于谷地建议搜索下界600米。合成验证二：峰脊—碎屑—批准链的完整有限支持宿主范围2000..3200米；这是测试输入，不能冒充所有未来地图的最低/最高值。`elevations()` 报告控制场真实范围；`survey()` 报告指定支持实际范围和符合高度带的列，预算不足返回未知，不能以部分扫描宣称未找到。

## 实际新增共同环境

`MetreRegionalEnvironment.freeze(seed,id,reference,grid,controls,eventBudget)` 冻结区域参数和共同身份。控制格点采样的是连续场，不是每格一个地貌、固定地貌数量或展示配额。高度及标量用双线性代理，方向用环形插值，支持外拒绝外推。格点值由上游明确供应，尚未实现全域自动构造演化或真实地貌省域发现。

| 共同字段 | 当前消费 / 边界 |
| --- | --- |
| 区域原始地面 | 逐米冻结宿主，现有谷、冰斗、冠部、残脊与源区沿同一面连续切削 |
| 抗蚀强度、横向差异 | 接到既有流域/谷地条件；没有新增真实岩石分类 |
| 节理密度、方向、渗透代理 | 共享取样和身份已可用；所有地貌对这些字段的详细响应仍需随内容开发完善 |
| 古冰作用 | 与当前气候分离；谷地消费同一条件，冰斗必须有共同历史身份及实际非零古冰证据 |
| 当前气温、递减率、降水、雪供给、风向 | 温度按宿主海拔计算，其余连续共享；没有因此自动生成雪冰、充值径流或授予水预算 |
| 区域接缝 | 对相邻显式支持整条共享边逐米核对高度、材料、历史、当前气候；不是全流域闭合证明 |

## 前面已做V4如何接入

- `MetreCatchmentCompiler` 的共同环境重载核对父级身份，并用共同宿主/条件编译。矩形保持一米网格；真实不规则mask的成员和实际外部边界样本必须与共同宿主相同。纵剖/横剖变体继续继承该环境。
- `MetreMountainDryCompiler` 沿既有组合路径消费上述流域；`MetreCirquePlacement` 和 `MetreCirqueDryAdapter` 继承原始宿主及共同古冰身份。谷头、谷侧、高位冰斗和此前横纵剖变体都走这条路径。
- `MetrePeakCrown`、`MetreResidualRidgeNetwork`、`MetrePeakRidgeCompiler` 在实际切削/寻路成功后附加冠部、残脊和最终干地形节点，原来的峰形、宽窄脊、鞍、断脊、残齿等算法不另造高度基面。
- `MetreDebrisDetachment` 附加真实新增脱落。供料子片的“宿主”仍是脱落前的最终岩面，仅测本次新增移除；共同身份继续保留，不能重新贷记旧谷/冰斗侵蚀。`MetreDebrisBatchCompiler` 的实际路线和已扣账材料进入候选事件图。
- `StagedMetreHydrology` 从同一最终干面获得WATER依赖，保留独立已有水预算，沉积/脱落后旧水文仍拒绝。未实现沉积—水文完全耦合。
- `SpatialMetrePlanCompiler.freeze(common,...)` 将共同身份写入配方依赖，拒绝未跟踪/其他区域的候选与供料。仅真实选中的候选进入SELECTION图；失败无选择节点，撤销后不可继续读取选中事件图。
- `ApprovedMetreCatalogue` 的实际最终列观测提供目录依赖；Factory、Bootstrap与Bridge接到共享环境及真实批准。直接世界Bridge绑定也要求同一区域/种子。生产创建入口必须用共同环境，旧回调重载仍留给独立纯逻辑原型，不能通过新Factory冒充共同V4。

## 当前生成事件树构造

准确结构是**有向无环依赖图（DAG）**。一个冰斗同时依赖宿主、古冰历史与材料；一个最终候选同时依赖干地形、材料和可选水体，所以不强行把它们复制成单父节点树。以下为编译器已有的依赖分支，按需执行；不存在要求每处都长出一套峰、冰斗、碎屑和湖的默认套餐。

```mermaid
flowchart TD
    D["共同海拔与8192规格"] --> S["区域构造代理"]
    D --> M["材料代理"]
    D --> I["古冰历史"]
    D --> C["当前气候快照"]
    S --> H["共同冻结宿主"]
    M --> H
    I --> H
    C --> H
    H --> V["流域与谷网"]
    H --> P["冻结宿主上的峰脊组合"]
    V --> P
    P --> R["脱落与实测供料"]
    R --> T["实际输送与扣账沉积"]
    P --> W["独立预算的水文"]
    T --> A["最终几何候选"]
    W --> A
    P --> A
    A --> Q["实际选中与批准"]
    T --> O["最终列观测目录"]
    W --> O
    P --> O
    Q --> F["V4发布依赖"]
    O --> F
```

图省略每个局部节点到共同四类字段/海拔的直接依赖。谷网不是直接宿主峰脊案例的必经节点。碎屑与水同候选时，水必须重新绑定脱落后的最终干面，沉积与水交叠仍需额外耦合编译，不能把上述可选分支随意拼接。

| 阶段 | 代码节点 | 生成条件 |
| --- | --- | --- |
| 共同根 | DATUM / STRUCTURE / MATERIAL_FIELD / ANCIENT_ICE / CURRENT_CLIMATE / HOST | 冻结共同区域；HOST根描述解析场，局部冻结片另有HOST输出节点 |
| 谷地 | CATCHMENT → VALLEY | 实际编译流域/D8和谷面 |
| 山地与峰脊 | CIRQUES → CROWN → RIDGE → FINAL_DRY | 相应编译器成功产生几何；无提案不虚构执行节点 |
| 未来干过程 | GEOMORPHIC_DRY | `derive(base,actualOutput,stage,evidence)`，实际输出必须保留原始宿主、不能加岩、不能越域/越高度 |
| 物料 | DETACHMENT → TRANSPORT → MATERIAL_SETTLEMENT | 独立源区新增测量、实际路线、精确材料指纹；库存不够拒绝 |
| 水 | WATER | 同一干面、实际水文见证和独立预算 |
| 观测 | OBSERVATION | 最终几何/材料/水的实际取证；不赋予批准权限 |
| 候选与选择 | CANDIDATE → SELECTION | 精确材料、水、几何；既有有限求解器真实选中且live批准 |
| 发布 | PUBLICATION | 同一选择批准与可选最终目录同时绑定成功 |

节点包括：稳定ID、类型、排序后的父节点ID和实际产物指纹。ID依赖共同身份、真实父依赖与实际输出，排序使用确定性的拓扑顺序。种子/事件/salt/draw可用于所属事件的稳定随机流；不是一个会被其他模块额外抽样推进的全局随机数生成器。完整图预算超限明确UNKNOWN。几何、资源和批准继续由既有合同约束，事件节点本身不是新的造山、供料或水权限。

本轮合成完整链实际输出 **31节点**：5个共同上下文根、1个解析HOST根、5个局部HOST、CIRQUES/CROWN/RIDGE/FINAL_DRY各1、DETACHMENT/TRANSPORT各1、MATERIAL_SETTLEMENT共6、5个CANDIDATE、OBSERVATION/SELECTION/PUBLICATION各1。谷网/mask/水文在另外的共同环境用例中实测，未混写进这条不含谷网和水的示例图。审查包附完整 `event-tree.txt`，每个父节点可回查。

## 后续接入方法

先冻结共同环境，再 `hostPatch(...)` 或共同环境流域编译；新局部干过程以冻结片为输入，执行真实算法并通过 `MetreGenerationEvents.derive` 继承身份。后续材料绑定实际最终片，水在最终干面重算，候选交给共同环境 `freeze`。结构/气候/节理字段使用 `environment.sample(x,z)`，不得再私造一个独立海拔零点、材料省域或古冰父级。新地貌专属事件可以增补阶段；当前通用GEOMORPHIC_DRY允许在干几何阶段接续，不能倒接到已运输/材料/水结果之上。

这给后续79组提供统一入口和参照，但不是79组自动分发器。仍缺真实完整生产PlanSource、宏观场参数标定/自动组织、全部共同环境变体与实体区块取证；默认生产工厂未安装，科学新世界仍阻断，79组游戏勾选保持原状。

## 验证和本地接续

云端仅有Java17。本批63个纯Java输入使用临时兼容副本编译，8个既有文件使用等价的Java21+集合API替代，产品源码目标不降级。15组纯逻辑回归通过：共同环境、峰脊、碎屑、山地、mask、既有接入、谷原型、流域编译/发现、空间批准、原生列、目录、峰鞍拓扑、冻结片和水文。原始修改Java文件另做语法解析和精确基线补丁核对；不等于Minecraft类型链接或完整构建。

新增共同环境测试覆盖：200米低地与3200米高峰共存、实际高度筛选、逐米接缝/错误接缝/预算、不可变控制场、矩形/mask、共享古冰和旧身份拒绝、此前峰脊接续碎屑及供料库存、实际目录与选择/撤销、输入顺序稳定、未来干过程继承、类型伪造/宿主替换/自然包络越界拒绝。所有用例是合成有限支持，无真实区块落块。

在用户本地Java25/NeoForge环境运行：

```powershell
.\gradlew.bat compileJava compileTestJava verifyNativeMetreRegionalEnvironment verifyNativeMetrePeakRidgeBatch verifyNativeMetreDebrisBatch verifyNativeMetreMountainBatch verifyNativeMetreTerrainIntegration verifyMetreCatchmentCompiler verifyMetreCatchmentMaskedCompiler verifySpatialMetrePlanCompiler verifyApprovedMetreCatalogue verifyNativeMetreColumnSource --no-daemon --no-problems-report
```

`verifyNativeMetreRegionalEnvironment` 在 `build/metre-environment/event-tree.txt` 输出实际合成事件图。无需据此先启动一个被阻断的科学世界；源码完整构建与未来真实生产生成是不同验收范围。本轮已获用户允许推送；具体远端提交由后续总账记录。
