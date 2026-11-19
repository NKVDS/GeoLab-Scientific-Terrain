# 2026-10-01：79组内容第一批——冰斗与槽谷干地形

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

基线提交：`8c5044bf7526fcae369eb00956d5cd011ab8d828`，仓库 `NKVDS/GeoLab-Scientific-Terrain`。上次24文件增量已推送；本次只改源码、定向测试和进度文档，等待本批推送许可。版本仍为 `0.3.6-playtest.1`，没有构建JAR、部署或修改存档。

用户确认的顺序：优先推进第一部分79组，追加并确认的备选/待决事项随后处理，最后进行发布过程。完整Minecraft/NeoForge编译与游戏验证在用户本地完成；本环境继续利用可运行的纯逻辑测试。有限样区仅是验证工具，不代替79组目标，也不扩展为全球海陆开发任务。

## 本批7组：实际接入与剩余边界

| ID | 本轮代码推进 | 尚缺，不能标记整组完成 |
| --- | --- | --- |
| S09 单冰斗 | 复用无量纲 `CirqueMorphology`，按原生半径、底部切深和真实宿主组合；浅/深切参数已有最终几何及移除量对照，无古冰作用的父级拒绝冰斗提案 | 成熟/深切全形态、最终冰斗判定及非冰斗反例的生产游戏取证；不把任意凹地自动称为冰斗 |
| S10 冰斗壁与开口 | 左右形态与偏心仍消费既有过程；轴线朝向真实接收谷段。最终组合面的直线朝向通路逐列记录最高点、接收点与高出锚点量；不添加围墙或高坝 | 完整开放/低槛/有源沉积口对照；直线剖面不是全部可能排水通路，水文仍需独立求解 |
| S11 冰斗位置 | 原生谷头、谷侧、高位谷侧放置；谷头须为真实源头，谷侧沿实际弯曲谷段定位，高位提案须满足与接收床面的明确高差 | 完整冰斗群组织与当前最终高位形体取证；提案可被后续重叠切削掩盖，观测同时保留最终锚点高差，不直接批准高位冰斗标签 |
| S13 槽谷 | 横剖沿真实谷段连续收窄/展宽，宽度继续消费独立汇水面积和古冰作用；弯曲中心线按实际弧长消费 | 宽窄深浅弯段的生产正反例与最终槽谷判定；公里级完整谷系仍未取证 |
| S14 谷壁/谷肩 | 左右壁独立变化；谷肩只从共同宿主切出，沿纵向可有中断/无肩；完整端口横剖保持不变。零斜率肩部也不引入横向假凹坑 | 当前生产世界的非对称、有/无及断续谷肩全状态取证 |
| S15 谷纵剖 | 既有显式岩槛阶梯纵剖与新横剖在一个编译入口组合，保留端点、材料供料和空间身份；不统一数量/间距 | 过深段/串盆的独立过程、最终出流水路与全部基本变体；当前单调纵剖不能冒充完整过深湖盆 |
| S16 悬谷/谷口 | 既有悬谷纵剖进入同一组合入口，保留真实汇入口、主支图和接收床面；宽度/肩部不重建独立谷网 | 明显/轻微高差及近连续口的生产对照；拟议纵剖不是最终可见悬谷或瀑布判定 |

以上是**7组接入增量，不是7组完成**。79组两个游戏验收计数保持原状；S12的厚覆盖、锥侵入、沟道排开以及湖水、完整峰脊链不在本批补齐。

## 已改实现

- `MetreValleySection`：2–64个明确纵向站点，平滑插值谷宽和左右壁参数；谷肩参数以米表达，单调分段映射保留共享端口。默认无肩，不使用随机配额或固定每谷套餐。
- `MetreValleyNetwork`：新增横剖输入、真实弧长坐标帧与一次性 `withMorphology`。索引半径包含内部最大展宽、最小壁坡和最大肩部降低，避免只看端点截掉谷壁。侧向权重改为连续径向方向，避免软化权重令零斜率肩部产生微小假凹坑。版本指纹为 `native-metre-valley-v4`；这是谷网算法版本，不是模组版本或世界revision变更。
- `MetreCatchmentCompiler`：矩形和真实mask均可消费同父级证据的横纵剖；冻结宿主、实际mask、边界、汇水面积、外部出口和水预算权限不改变。
- `MetreCirquePlacement`：依据实际接收谷段定位置和朝向，冻结明确的古冰历史证据身份，拒绝错父级、假源头、无古冰、高位条件不成立、重复ID和超预算。重叠切削逐列采用确定的唯一归属，新增移除量之和等于最终组合减去原谷地的独立库存。朝向剖面超出观测支持时记为未知。
- `MetreMountainDryCompiler`：把冻结流域→横纵剖→谷地→冰斗→最终干地形连到现有 `SpatialMetrePlanCompiler.Geometry`。不接受旧谷地的材料见证或水面；材料与水文须绑定新组合面的准确指纹。只提供实际最终侵蚀源，不额外贷记每个重叠过程。

本批没有安装默认生产工厂，也没有用测试夹具充当生产 `PlanSource`。科学新世界的完整生产来源依然缺失，生成阻断仍在。

## 已运行验证

50个纯Java输入在Java17临时兼容副本中编译通过；8个既有文件的Java21+集合API只在临时副本中等价替换，产品Java25目标不变。新增产品源码无需此替换。12组回归全部通过：

| 定向入口 | 结果 |
| --- | --- |
| NativeMetreMountainBatchTest | PASS，2288断言；索引扩张、非对称/断续/零斜率肩部、3类位置、弯谷朝向、最终开口剖面、重叠供料、冻结宿主和完整有限候选消费 |
| MetreCatchmentMaskedCompilerTest | PASS，263断言；新增横剖、组合入口及mask/实际外部出口不变 |
| NativeMetreTerrainIntegrationTest | PASS，34断言 |
| MetreValleyPrototypeTest | PASS，2883断言；既有端帽连续性/方向与谷系回归；路线仍是独立夹具 |
| MetreCatchmentCompilerTest | PASS，123断言 |
| MetreCatchmentDiscoveryTest | PASS，1725断言 |
| SpatialMetrePlanCompilerTest | PASS |
| NativeMetreColumnSourceTest | PASS，33断言 |
| ApprovedMetreCatalogueTest | PASS，11断言 |
| MetreSummitTopologyTest | PASS，12断言 |
| StagedMetrePatchTest | PASS，26断言 |
| StagedMetreHydrologyTest | PASS，32断言 |

修改后的7个Java文件另做原始源码语法解析；不解析Minecraft类型。补丁以真实远端基线文件构造，检查正反应用和字节一致性。这些验证不包括Java25/NeoForge构建、真实落块、流体tick、客户端、保存或大域性能。新增断言数包含逐列单调性调查，不是内容组完成数量。

## 用户本地接续

先按实际环境执行有界验证，不要求启动历史全矩阵：

```powershell
.\gradlew.bat --no-daemon --no-problems-report compileJava compileTestJava verifyNativeMetreMountainBatch verifyMetreCatchmentMaskedCompiler verifyNativeMetreTerrainIntegration verifyMetreValleyPrototype verifyMetreCatchmentCompiler
```

新入口的消费顺序：冻结真实 `MetreCatchmentCompiler.Compiled` / `MaskedCompiled` → 创建带同一证据指纹的 `Request` → `MetreMountainDryCompiler.compile` → 在 `result.dry()` 上编译材料/水文 → `result.candidate(...)` → 既有完整空间候选编译器。朝向/移除量观测可从 `result.cirques().observations()` 读取。此入口尚无游戏命令来自动创建这批地貌；完整候选来源仍须后续装配。

新横剖站点、冰斗位置及形态是明确教学几何代理；上游提供的古冰历史真实性仍需外部证明。每次最终形态、覆盖或水文改变都须重新判定可见地貌，不能以提案名称直接登记角峰/冰斗/悬谷。
