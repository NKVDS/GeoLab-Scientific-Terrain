# 0.3.4 短出流生成崩溃热修复

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

日期：2026-09-13。此记录不表示完整91组内容已经验收。

## 原包及复现

- 问题包：`geolab-0.3.4-playtest.1.jar`。
- SHA-256：`2FFD21C49E1C33D3BCA5854AA4E2FD8093ADAEC9A9D1F3B5F1E61507AF97FC53`。
- 独立使用归档原包运行`tools/ShortOutletCrashProbe.java`，完整生产atlas，种子`-831572445785207772`、配置`typical_landscape`、区域`1,-1`。
- `geolab:site/1/-1/cut/0`继承出流长0.711295306974格，构造Overdeepening.Shape抛出`Overdeepening leaves inherited cirque/flow support`。退出1，原始日志`build/short-outlet-before.log`。
- 与用户异常链一致；原崩溃未给出首先失败的区块，不能认定该候选是原运行的首个失败对象。

## 修改边界

1. `Overdeepening.candidateIfApplicable`以Optional明确表达“出流不足一格，不适用”。判断在Shape构造与逐格host采样前完成；共享同一最小跨度常量。
2. 生产`overdeepenings`只将适用候选提交编译。未改变出流、基础冰斗、随机数流、形态配方、侵蚀上限或其他校验。合法候选与原candidate结果逐列相同。
3. 未移除严格candidate/Shape校验，未广泛捕获生成异常；非有限出流仍报错。
4. 此门槛是方块分辨率下的定向几何适用性，不是自然界不存在短水流的断言。缺少可解析方向时不凭空制造深切形态。
5. 没有在本修复顺带改概率筛选/锁策略；二者只有风险提示，没有热点或死锁测量证据。
6. 前一轮未编译的最终固体承托面检查改动一并单独验证：名义地面与显式洞穴/水通道下的固体分开观测，不改地下几何或填洞。

## 测试与运行状态

- 长度边界：0、0.711295306974、nextDown(1)、1、nextUp(1)、2；每个边界三种形态。不适用时零host采样；严格构造仍拒绝短出流，合法流不被拉长。
- 原种子六配置生产回归：检查短流缺席、缓存复用、基础Cut/Outlet保留，并采样中心及四邻最终地柱。
- 关联：原25区域ScientificOverdeepening、ScientificPeak、FinalSolidSurface。
- 单独的真实JAR实服专项：新建`run-short-outlet-verification`隔离世界；固定原种子，六配置各请求失败候选周围3×3完整区块，检查基础基岩和固体承托，正常tick退出保存。只允许专门QA名称，端口127.0.0.1:25583；不接触玩家存档或关闭游戏。
- 定向构建9061退出0，2m14s：`build/short-outlet-targeted-r2.log`。Overdeepening 19387断言、FinalSolidSurface 10003检查、原种子六配置、ScientificPeak、25区域ScientificOverdeepening均通过；后者138003受影响地柱、三形态、普通湖/窄槽反例仍存在。
- 第一轮89766所有测试断言通过，但Gradle最终写problems-report发生FileAlreadyExistsException，退出1；保留原日志，第二轮关闭可选问题报告生成后重新构建，不能把第一轮称作构建成功。
- 新JAR直接运行旧复现程序正常返回basins=0，原出流仍为0.711295306974格，`build/short-outlet-after-jar.log`。新JAR直接运行Overdeepening与FinalSolidSurface单测也通过。
- 实服5431退出0，2m36s：`build/short-outlet-runtime-r1.log`。六配置全部通过、40tick正常停止，完成标记之后确认所有维度保存，无区块生成异常或致命退出错误。
- 另独立回读54个保存区块，均为minecraft:full；六配置中心(985,-504)的y=-64基岩/y=122石头真实存在。门禁`build/short-outlet-runtime-gate-r2.log`通过，构建JAR与实服加载JAR逐字节相同。r1回读脚本误用旧主世界region位置而FileNotFound；只读定位到dimensions/minecraft/overworld后修正，未改存档、未重跑/掩盖实服失败。

## 后续同包完整实服审计（不改变原专项记录）

- 64035终态退出0，科学六配置240tick、气候六受管biome及原版对照通过并分别保存；科学16:07:39完成保存，完整任务44m41s。日志`build/playtest-0342-full-runtime-r1.log`。此段更新下方部署时“尚未重跑”的时间状态，不覆盖旧失败日志。
- 增强门禁仍拒绝：缺8..31柱小水体全查；旧开口证据配对选取了不同坐标。身份绑定修正在0.3.5开发源码/验证器，不在此包中，且需要新实服日志。不能把实服任务退出0等同完整发布门禁通过。
- 续接只读再次核验安装包大小、SHA-256与唯一激活状态相同。仍没有客户端画面测试；性能没有充分取证。

## 热修复产物及证据边界

- `0.3.4-playtest.2`，819646字节，SHA-256 `3410A24DFD3335FB7E1F44BCE9746778854D4CBEE9EC65D34FB0517B1E4AB71F`。
- ZIP完整性、版本元数据、JSON资源、383个class与编译输出逐一相同检查通过。
- 归档目录`dist/GeoLab-0.3.4-playtest.2`。15:19已部署到指定26.2-NeoForge_26.2.0.76实例，独立回读仅此一个启用JAR、哈希相同；旧包备份`playtest-backups/deploy-20260913-151951/original-active-jars`且旧哈希独立验证。部署日志`build/short-outlet-deploy-r1.log`。没有关闭游戏进程或修改玩家存档。
- 本次没有客户端画面/玩家交互测试，没有全91组内容或全部随机种子的验收，也未重跑整套240tick科学审计。前一轮峰体观测修复通过模型专项，不能据此把旧科学审计失败改写为成功。性能热点/死锁仍未取证。
