# GeoLab：科学教学地理地形生成模组

面向 Minecraft 的高山高寒裸岩教学景观：角峰、刃脊、冰川遗留谷地、岩屑堆积、深浅湖盆和地下细水路。

## 当前开发快照（2026-10-05）

版本：**0.3.8 开发快照**。本次分支以 `v4-natural-1m-v1` 为唯一自然模型身份，包含自然模型、扩展接口、历史过程、材料/水文账本、快照路径及对应测试和交接文档。它是源码和证据快照，不等于最终可玩发布包；旧的 `seeded-world/v4` 测试包与本分支的自然模型身份严格分开。

- [79组地形与本期工作双勾选进度表](docs/implementation/PHASE1_BARE_ROCK_CHECKLIST.md)
- [V4 种子生成包说明与限制](docs/implementation/V4_PLAYABLE_README.md)
- [唯一总账](docs/implementation/STATUS_0.3.0.md)
- [本分支内容清单与身份边界](docs/implementation/V4_NATURAL_BRANCH_MANIFEST_2026-10-05.md)
- [当前生产缺口与证据门禁](docs/implementation/OPEN_GATES_2026-10-05.md)

下文旧日期的开发提示为历史记录，当前状态以上述入口为准。测试只使用新世界，不为旧版本存档开展迁移或兼容工程。

**2026-09-25：已将高世界承载层前置到裸岩第一阶段；它只在创建世界时选择“科学的区域地形”预设时启用。** 当前优先完成高世界坐标/存档/协议/性能闸门，再接入高山高寒裸岩的79组本期范围；普通世界和旧存档不改义。H1a 已加入 `TallWorldSpec`、`GeoBlockKey`、宽坐标编码和版本化握手合同，并通过对应纯逻辑回归；H1b 已加入保守的 `TallWorldEngineGate`、`TallWorldAdmission`、世界元数据和 section 边界合同。创建界面现在会在真实引擎证据不足时阻止提交生成器，真实 Minecraft 引擎位置、存档、网络、光照和渲染消费面仍未闭合，因此不能称8192世界已经可用。通过后制作雪峰，发布“山峰更新”，再开始平原更新。全域科学世界入口暂不上线，现阶段保留专题选世界方式。所有计划、决定、改动、验证与发布状态统一登记在[唯一总账](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/implementation/STATUS_0.3.0.md)。旧五层专题设计及其他文档仅供追溯和细节参考，不能替代总账的当前状态。

实施与真实测试状态以[唯一总账](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/implementation/STATUS_0.3.0.md)为入口，并核对对应源码/包哈希的证据；旧文档不是并行的现行计划。

**历史开发包提示（2026-09-25）**：科学预设仍在列表中，但本轮新增的客户端实际创建守卫与专用服务器新建守卫都保持关闭；不要把它当作已经可玩的8192版本。编辑器取消不改变选择，旧生成器资源保留。已通过完整编译、七组高世界合同测试和实际Minecraft类阻断探针；探针明确报告三类截断风险，维度codec的运行验证尚未执行。两个创建守卫已做源码/字节码接口复核，尚未启动真实客户端或服务器验收；本轮JAR没有部署或发布。

## 从这里开始

- **审核全部预计内容**：[五级静态生成内容总表](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/06-FIVE-LAYER-STATIC-CONTENT-REVIEW.md)——91个内容组，含小地貌与后置地物；全部为生成时确定的固定状态，不做运行时地貌演化。
- **新增结构/变体/变量怎样接入**：[模块扩展与参数协作详解](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/05-EXTENSION-VARIANTS-AND-PARAMETERS.md)（设计契约，已在多个模块部分落地；不是完整插件生态已实现）
- **五级地貌因果事件系统（v3，部分实现并持续验收）**：[总体架构](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/01-FIVE-SCALE-EVENT-ARCHITECTURE.md) · [139个原子条目与地貌变体目录](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/02-EVENT-AND-LANDFORM-CATALOG.md) · [实施与验收](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/design/03-IMPLEMENTATION-AND-ACCEPTANCE.md)
- **完整文档入口与阅读路线**：[docs/README.md](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/README.md)
- **只想安装游玩**：[V4 种子生成包说明](docs/implementation/V4_PLAYABLE_README.md)
- **接手开发，从零开始**：[入门与环境](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/01-START.md)
- **重点：事件、连续性、区域合理性与大外貌**：[核心机制说明](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/02-EVENTS-AND-CONTINUITY.md)
- **水体为什么这样连接**：[地下与水文](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/03-WATER-AND-BLOCKS.md)
- **参数/文件在哪里改**：[源码与配置索引](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/04-CODE-AND-PARAMETERS.md)
- **怎么验证、打包、排错**：[测试与发布手册](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/05-TEST-RELEASE-TROUBLESHOOT.md)
- **还有什么没有实现**：[交接状态与限制](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/handoff/06-STATUS-AND-LIMITS.md)

## 三条不能误读的事实

1. 六个配置入口不等于综合世界中轮流出现六种注册 biome：当前综合入口使用固定 biome，内部多样性来自区域计划。
2. V3使用五层场、分级排水图、父子几何以及材料/水文观测协调地形；这些实现**不等于全部设计目录、微地貌及全部客户端效果已验收**。
3. “事件”和“投机”是确定性程序生成模型：不是游戏中持续发生的灾害，也不运行 AI。

环境版本从 `gradle.properties` / `build.gradle` 读取：Minecraft Java 26.2，NeoForge 26.2.0.76，Java 25。不要把“更新依赖”当成接手第一步。

> 本机仓库根实际上是 `C:\Users\aaabb\Desktop\codex`，比本项目大一层。不要在这里执行无范围的 `git add .`、清理或重置；先阅读入门文档的工作区安全节。
