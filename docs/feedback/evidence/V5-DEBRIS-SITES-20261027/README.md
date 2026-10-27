# V5 TALUS 受体观察点：云端有限验证

日期：2026-10-27。源码起点：`cdf79f72df0a86f8699eacd48eaaa7fa451b7b2c`。
工作分支：`codex/v5-generation-chain-20261027`。

本目录是**当前纯Java观察/搜索源码覆盖历史依赖包的验证**，不是新JAR或MC世界运行证据。

- Java：OpenJDK25+36；Gradle9.2.1；测试进程堆1536MiB、可见处理器2。
- 依赖：仓库 `docs/feedback/evidence/V5-TALUS-20261026/product.jar`。
- 依赖SHA-256：`3898254bcb3d2d8e13c636f6b850fc313349dcd95a7a5a19170b72de996a7993`。
- 显式编译的当前源码及测试、退出码见 `results.json`。`javac -sourcepath` 指向空目录，防止误将全仓源码当成已编译；类路径先放覆盖层，再放历史依赖包。
- 运行方式：`java -Xmx1536m -XX:ActiveProcessorCount=2 -cp <overlay>:<historical-jar> com.geolab.worldgen.v5.<Test>`。每项有独立日志，Windows类路径分隔符改为分号。

| 检查 | 结果 |
|---|---|
| `V5S1DebrisFeatureWitnessTest` | 360项，69点、9走廊、0遗漏，8060处邻体砂砾排除 |
| `V5S1DebrisObservationTest` | 26项，最近点/半径/边界/预算/编译内取消/见证绑定 |
| `V5S1SceneTest` | 67482项，场景历史指纹保持不变 |
| `V5S1SnowSnapshotTest` | 65601项，未校准 |
| `V5S1PlayableContinuationTest` | 622779项，解析外延仍不计入科学库存 |
| `V5S2PaleoGlacierSceneTest` | 9项，独立合成夹具 |
| Gradle任务配置 | `help --task verifyV5S1DebrisObservation` 成功；见 `gradle-task-help.log` |

`projected-sites.tsv` 为 seed73 的69个模型观察点，标记 `native_world=false`。它们位于既有 TALUS 受体控制体内；不代表已从原生世界读取，也不证明整格物料来自单一受体。场景指纹为 `ccc8d26bd1ae12ba7effae7c484ef6272fa5eb1bfa1fb33da8790fbd737f02c7`，witness-v2 为 `3554d87b780bd9dcd50a8ee2993f6f231c3cbb9ec85ad53648fb0aeb7f5945da`。

`formal-build-blocked.log` 记录NeoForge依赖 `neoform-runtime:2.0.27` 在 `maven.neoforged.net` 得到HTTP403。完整源码/MC API、GeoLabCommands、LiveObservation和新增QA未完成正式编译，真实现场/保存重开门禁未运行。没有新产品包、客户端、FPS或OOM结论。

`initial-scene-oracle-failure.log` 保留首轮失败：旧场景测试以“其他标签都是裸岩”假设解释新增受体标签。原三种列标签的独立穷举继续保留，受体点改由专项全站点oracle检验，最终日志与失败日志分开。

源文件哈希清单及证据文件哈希用于核对本轮交付。正式本地接手、命令和停止范围见 [交接文档](../../../v5/HANDOFF-GENERATION-CHAIN-2026-10-27.md)。下一步先跑真实新建/独立JVM重开，维持0/79、0/6。
