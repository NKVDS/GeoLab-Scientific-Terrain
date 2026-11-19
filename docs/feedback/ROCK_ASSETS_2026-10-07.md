# 岩石表达基础：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

本批按用户授权，一名子代理独立调查性能方案，主代理推进后续材质内容。**这里只完成专用岩石注册、像素资源与独立映射基础，不是 materials-v3 生成修复完成，也不是新的通过版本。** 性能硬门槛不变。

## 八种岩石

| 现有地质身份 | 新方块 | 视觉表达 |
| --- | --- | --- |
| SANDSTONE | geolab:sandstone | 灰色砂质颗粒、弱层理，不使用原版沙漠黄色 |
| MUDSTONE | geolab:mudstone | 深灰细颗粒 |
| CARBONATE_ROCK | geolab:limestone | 灰色石灰岩教学代理，不宣称所有碳酸盐岩都是石灰岩 |
| QUARTZITE_PROXY | geolab:quartzite | 浅灰晶粒，与砂岩独立 |
| HORNFELS_PROXY | geolab:hornfels | 深灰细粒角岩代理 |
| MARBLE_PROXY | geolab:marble | 浅色脉纹大理岩代理 |
| SCHIST_PROXY | geolab:schist | 定向片理、亮颗粒 |
| GNEISS_PROXY | geolab:gneiss | 定向深浅条带 |

纹理为脚本绘制的原创 16×16 RGB PNG，10 张贴图（片岩和片麻岩各有独立端面），可确定性重建，无外部图像生成依赖。颜色/像素只服务于教学辨识，不反推矿物比例、年代、地质组成或水力参数；不是天然样品照片。变质身份与砂岩必须区分；片状和非片状纹理的分类参考 [NPS 变质岩说明](https://www.nps.gov/subjects/geology/metamorphic.htm)。砂岩可以出露在山地，不能因原版外观不合适就删除其地质来源。

预览按行从左到右：砂岩、泥岩、石灰岩、石英岩；角岩、大理岩、片岩、片麻岩。8 倍最近邻放大，不是游戏截图：

![原创岩石像素预览](evidence/P2-20261007/rock-texture-sheet.png)

片岩/片麻岩的 axis 取既有结构法线最大绝对分量，和现有玄武岩方向取法一致；只有三个坐标轴，是有限视觉代理，不模拟任意倾角或改变 Structure 证据。Gameplay 硬度/爆炸抗性统一使用 stone-like 1.5/6，不冒称真实岩石物性；科学属性仍由 GeologicalMaterial 决定。新增方块无随机 tick、无流体、无 block entity。

## 兼容与接口

- `ScientificRockType`：Minecraft-independent 地质身份到八种视觉身份的映射。
- `GeoLabRockBlocks`：方块及 BlockItem 正常注册，中英文名称、pickaxe 标签、自身掉落表。
- `DedicatedRockBlockStates`：独立的未来 v3 状态入口，尚无生产生成调用。未覆盖的岩性明确保留既有代理，不编造新身份。
- `NativeRockBlockStates`、旧 `Lithology.proxy()`、材料 v2 的 modelId/配方/批准/水量/沉积/地形保持不变。旧 v2 石英岩仍映射原版砂岩；本批不偷偷替换已有存档。
- 未增加默认世界选项或声称 v3 可选；这些方块在注册层可用，但自然生成仍未使用。新世界中“山体大片砂岩”的现象尚未通过本批改变。

注册遵循仓库既有 RegisterEvent，显式设置 block/item ResourceKey，不复制原版岩石的 drops/description。依据 [NeoForge 方块注册文档](https://docs.neoforged.net/docs/blocks/#basic-blocks) 与 [物品模型文档](https://docs.neoforged.net/docs/resources/client/models/items/)；在线文档目前标注 26.1，实际 API 与模板另外逐项核对本地固定 MC26.2 源码和 merged JAR（BlockBehaviour、Item、BlockItem、原版 granite loot/item、basalt blockstate/model）。编译和实际 FML 注册均验证当前 26.2.0.76 签名。

## 验证

| 检查 | 结果与范围 |
| --- | --- |
| `verifyScientificRockType` | 37 项通过：八种唯一映射、未覆盖岩性、旧 v2 proxy、方向性和 null 拒绝 |
| `verifyScientificGenerationOptions` | 旧 profile、新世界准入检查通过；没有新增模型或修改旧编码 |
| `verifyMinecraftSectionStorage` | 最终通过；专用岩石探针 4268 项：8 block/item、12 个实际状态、纹理读取、模型引用、引擎 loot codec、有效掉落表引用和 4096 voxel codec 恢复 |
| 原有探针 | 高度图/已有块/流体/section 计数 2215936、实际 NOISE 2097664、地质校验 3、地表规则 13、旧 section codec 8201 均通过 |
| 资源确定性 | `generate-rock-assets.py --check` 验证 44 个生成文件逐字节一致 |
| 产品结构 | 1538 产品类与编译类一致，64 JSON 可解析，无 QA 类；源码 diff whitespace 校验通过 |

这些是 bootstrap/真实 section/resource 检查，不是实际世界采矿掉落、客户端模型烘焙、游戏渲染、完整 save/reopen 或 v3 生成验收。已离线查看拼图，未接管用户游戏。引擎启动的 Windows OSHI 性能计数器警告仍出现，未修改系统；最终检查退出码 0。

开发 `.4` 当前岩石资产快照 SHA-256：`075e81839cfb7d8ce932f853c582fa6d9f03de4a81e70668593116f76264a038`。此前完整吞吐测量对应 `0dcc6943...` 等旧快照，不能把旧测量当作本二进制完整吞吐验证。**未部署，实验原生仍默认关闭**；回读用户 `.3` 哈希仍为 `eb8f195149853aeb2020c384ca70908d097ba933fd214b295927a8ffed42cbb4`。

最终探针日志：`evidence/P2-20261007/materials-section-20261007-111710.log`，SHA-256 `d83d093394cb36c96dd82bb9e9fdd9060fb39853e4160c05e54aa289522cc512`。拼图 SHA-256 `3f9143e97b74229935bfad24720da48552005c0072de8feff3682b471b0b9890`。

## 复现与后续

```powershell
python tools/generate-rock-assets.py --check
.\gradlew.bat --no-daemon --no-configuration-cache verifyScientificRockType verifyScientificGenerationOptions verifyMinecraftSectionStorage
```

后续 v3 接入必须有独立 modelId、冻结配方与批准身份，NOISE/FEATURES/岩性校验/水床使用同一显式 palette，保存重开仍保留 modelId。沉积当前按 proxy 分类，不能把所有 SANDSTONE 沉积改成石英岩：需从批准的来源/组成保留正确继承。山体、多尺度起伏、排水与 fluid tick 尚未修复，不能用贴图替代这些工作。

性能子代理报告见 [独立性能调查](PERFORMANCE_BRAINSTORM_2026-10-07.md)。主代理已核对 JFR 样本和逐 voxel 调用，首选下一实验为 QA 统计 uniform section 占比，再做最窄 exact bulk path；不是已实现的新加速，也不承诺 200–250 已可达到。报告中的斜向需求约 192.47/s 是方形视野的保守几何估计，不是 Minecraft 实际可见集合的实测。
