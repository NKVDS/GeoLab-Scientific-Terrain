# 自然原始三角网迁移进展：2026-10-20

基线提交：`8cf47656ee3d4860bdf0195c42f805ad8063b479`。
工作分支：`codex/complete-causal-migration`。本次为实现增量，**迁移尚未完成，M0–M7 仍为 PARTIAL**。
依据 [CSG-RFC-20261015](../design/CAUSAL_SCIENTIFIC_GENERATION_ARCHITECTURE_2026-10-15.md)、
[迁移台账](CAUSAL_MIGRATION_LEDGER_2026-10-15.md)及
[最新源码交接](../handoff/REMOTE_SYNC_2026-10-19.md)。交接说明此次根目录已经发布此前
`build/v4-fixes` 的开发树；本实现使用当前提交的 `src/`，没有使用外层旧快照。

## 已实现的链路

```text
显式新世界清单 / 独占生命周期租约
  -> 原有地质历史及连续剖面
  -> 原始 square-centre 三角网的有限固定时钟自然演化
  -> 实际输运事件上的精确逐物源库存
  -> 原始三角网的物源库存屋顶与保守空间积分
```

这条链已经由实际代码连接。末端是不可变的沉积查询程序，尚无自然水面或游戏世界发布权限。
没有构造假的 `NaturalJointGeologicalSupport.Executed`，也没有将旧方形控制体的凭据改名后
当作原始三角网的证据。地质供给采用明确版本的节点剖面柱离散；它不是整个三角控制体内
连续三维地质的精确体积分。

### 自然历史与物源

- `GlobalPrimalNaturalHistory` 使用原始角点/中心点、完整 triangle-third 控制体、对角扩散边
  和包含零扩散权重基数边的全部原始路由边。请求边界不删邻居或当代上游。有限时间依赖按需展开，
  不要求先生成全世界地壳。它是有独立身份的新固定时钟离散模型，不宣称与旧自适应时钟模型数值等价。
- `CausalPrimalGeologicalSource` 从同一已保存地质历史给出初始岩床，并对真正切除的竖直区间
  读取物源、孔隙率和颗粒密度。原岩 bulk、solid 和质量分别保留；未知质量不转成零。
- `GlobalPrimalSourceTrace` 实现显式版本的阶段内充分混合输运。精确有理数份额跟随实际二进制
  标量转移，保留来自观察域外的祖先。Origin 包含原始节点、事件时步、物源和材料身份；它仍需
  与世界/父程序身份结合才能用于将来的跨区块库存登记。
- 标量库存与精确物源库存之差作为残差保留，不作为新增供给。初始出处缺失、适用范围越界、
  未闭合或预算不足均拒绝，无旧高度场回退。资源不足与负库存/质量不匹配等科学失败分开报告。

### 库存到空间表达

`GlobalPrimalSedimentSurface` 的新重建规则为：每个节点的逐来源 solid/mass 库存除以
**精确完整几何控制面积**，在原始三角形上线性插值为面密度；沉积层沿竖直方向充分混合。
间距为 `s` 时，角点完整面积为 `2s²/3`，中心点为 `s²/3`。因此每个节点完整星形支持上的
逐来源积分恢复其原库存，截取单个正方形时则取得角点库存的四分之一和中心点的完整库存。
这与把观察域裁剪后的面积当成节点完整库存面积不同。

接收端节点孔隙率决定库存屋顶高度。bulk 几何、逐物源 solid 和 mass 分别插值/积分，
不能把原岩 bulk 当作松散沉积 bulk。程序保留标量减物源 solid 残差，以及库存屋顶相对
实际浮点路由屋顶的差额。**改变屋顶后必须重新完成水文闭包**；已有路由或储水标量不能
直接变成这个屋顶上的站立水面。

部分高度查询复用原有经过验证的有理数裁剪、共享矩和有界对数积分器。绝对误差在全部
source/triangle 作业间分配，并为向外二进制分数端点保留误差份额。精确积分保持精确；
来源质量未知时，即使积分器内部使用零占位，也不输出已知零质量。整个查询域必须有支持，
包括仅差一个相邻 double 的越界片；支持判断采用原始端点取整后的整数除法。

### 存档与预算

`CausalWorldManifest` 使用独立模型身份 `scientific-causal-primal-source-owned-world-v1`，
当前开发格式为 **FORMAT3**。保存原有输入归档字节、固定时钟、自然依赖上限、物源追踪规则、
空间重建/查询精度和资源上限、显式 native 表达策略以及各执行器身份。读取不运行规划器，
也不从当前 UI 默认值补字段。此前本分支的 FORMAT1/2 仅为未发布的开发格式，严格拒绝；
没有升级任何玩家世界。

`CausalWorldManifestStore` 提供独占文件锁、有界读取、规范编码、原子清单写入及重新打开。
`CausalWorldParentExecutor.sedimentForChunk` 按已保存策略连接地质、自然历史、物源与空间
重建；支持准备、物理、物源和重建共享请求总工作上限。世界关闭取消执行，不持有旧生成器回退。
这些是普通文件系统租约和重建检查，**不是 Minecraft 保存/重新加载验收**。

### 单独实现的 native 表达

`CausalNativeRepresentation` 在现有 capability-selected 实验程序上实现混合单元的显式有损
方块表达：对所有不确定端点证明多数相，保留逐相/物源/水池相关性、signed residual 和原始来源
凭据；沉积显示使用显式声明的未分选代理，不猜测粒径。整个 section batch 预检，无部分输出。

`CausalSourceAccountedNativeSection` 编写了新建 section 的实际状态映射、严格注册表查找、
混合填充与计数验证。它不安装到现有世界 section，不持有库存扣账权，不证明游戏流体体积守恒。
**该类尚未完成真实 Minecraft/NeoForge 编译及运行验证**。更关键的是，这个 native 表达仍消费
旧 selected 实验程序，尚未消费上述新的自然空间程序；不能把两段已经各自实现的代码宣称为
已经接通的自然世界生成链。

## 本次验证

复现命令，要求真实 Java25 JDK，无游戏 API 替身、无依赖下载：

```sh
python3 tools/verify-causal-migration.py --java-home /path/to/jdk25 --run-id review-unique-id
```

[冻结证据](evidence/CAUSAL-PRIMAL-20261020/summary.json)：12 个入口全部退出 0；
899 个源码/配置路径在运行前后集合及 SHA-256 均一致。清单覆盖全部源文件，但 javac 仅编译
这些测试实际可达的纯 Java 依赖，**不表示 899 个文件或所有游戏代码均已编译**。

| 验证入口 | 检查数 | 证据含义 |
| --- | ---: | --- |
| SeededV4KernelBoundary | 111845 | 旧区域地址、负坐标、溢出拒绝、solid 选择及 host 身份 |
| NaturalTerrainFieldEquivalence | 602070 | 旧地形场兼容性 |
| GlobalPrimalNaturalHistory | 4772 | 独立稠密原始三角网参考、真实上游、孔隙原岩、预算及取消 |
| GlobalPrimalSourceTrace | 2082 | 独立逐 Origin solid/mass 收支，包括外部供给与未知质量 |
| GlobalPrimalSedimentSurface | 2087 | 完整星形精确积分、解析部分箱体、真实演化来源和竖直分割包络 |
| CausalNativeRepresentation | 42358 | selected 实验程序中的真实混合单元表达及残差；不包含 native 状态运行 |
| CausalWorldManifest | 4884 | 所有截断、格式/身份/精度、真实磁盘锁与输入重新打开 |
| CausalPrimalGeologicalSource | 20 | 实际侵入接触切除、不同孔隙/密度及保存输入重建 |
| CausalWorldParentExecutor | 18 | 保存输入到实际地质/自然/空间程序；平坦干燥管线对照及相邻负区块 |
| CausalJointCapabilityCompiler | 5101 | 现有 selected 科学链兼容性 |
| CausalJointCapabilityExpansion | 2865 | 现有 whole-history 扩展兼容性 |
| CausalSourceOccupancyAlignment | 2918 | 现有实际来源与占据对齐、signed-zero 反例 |

空间测试的真实演化夹具包含正侵蚀、正沉积、多密度和域外祖先；存档世界执行器测试使用平坦
干燥地质对照，不能将后二者拼成“自然湿世界已交付”的结论。检查数和本机测试耗时不是
科学完整性、生产速度或可见完整区块吞吐的证明。旧完整验证矩阵没有在本次重跑。

Gradle 当前任务配置可在离线环境解析。正式编译在 `createMinecraftArtifacts` 的依赖解析阶段
被阻断：`maven.neoforged.net` 返回 HTTP403，缺少 `neoform-runtime:2.0.27`。没有改镜像、
伪造引擎类或跳过该任务来宣布成功。恢复正式构建需要环境允许实际 NeoForge/Mojang 下载源；
这只是验证阻塞，不是剩余迁移工作的全部原因。

## 下一步实际缺口

1. 将新物源空间屋顶接入真实自然水文支持扩展，验证最终床面的外部入流、出口、回水、泄漏及
   岩石切除/占据关系；不得继承旧实验边界或旧屋顶的闭包凭据。
2. 建立世界级规范来源登记和可持久化的扣账，使相邻支持/重复请求不会重复消费完整原始库存；
   目前 tracing/observation 不代表任何窗口已获得供给额度。
3. 在上述成立后，将新自然空间程序接入保守联合查询和 native 表达，完成所需粒径、堆积、
   风化及高山过程的明确职责；不以未分选显示代理代替必需物理。
4. 实现显式世界 codec/选择/dispatch、完整高程岩石来源、实际区块容器/biome/锁/安装原子性、
   地物约束、light/FULL、保存重开与客户端可见性；恢复真实引擎编译和运行验证。
5. 对同一候选做端到端冷/暖性能、尾部和保留内存检查。200–250 完整可见新区块/s 尚未实现或测得。

生产 `ScientificNativeChunkFill` 仍通过 `ChunkColumnSnapshot -> writeHeightfield`。旧生成身份、
默认选择、安装包和玩家存档未切换。Issue #1 不能据本增量关闭。另一代理的检查回复在当前
会话中尚未收到，因此本记录没有引用或假设其结论。
