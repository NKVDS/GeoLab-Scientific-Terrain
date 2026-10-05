# GeoLab：科学教学地理地形生成模组

GeoLab 为 Minecraft 生成用于科学教学的地理景观。本分支保存 0.3.8 工作树上的自然米制重建代码、资源、构建工具、测试及必要文档。

## 当前分支：自然米制重建（2026-10-05）

- 分支：`codex/v4-natural-rebuild-20261005`；基线：`fcd6d82`。
- 新世界模型：`v4-natural-1m-v1`；XYZ 均为 1 格＝1 米。
- 世界承载：`Y=-2048..6143`；海平面：`-1024`；自然地表包络：`-1500..4000`。
- 当前是**源码开发快照**。完整自然世界生成、全部地貌、科学校准及游戏性能验收仍未完成。

**只想知道能看到什么、还缺什么，先读[当前效果与缺口](docs/implementation/CURRENT_STATUS_2026-10-05_ZH.md)。**

## 接手入口

1. [本分支包含哪些内容、采用什么身份](docs/implementation/V4_NATURAL_BRANCH_MANIFEST_2026-10-05.md)
2. [当前未完成项与验收门槛](docs/implementation/OPEN_GATES_2026-10-05.md)
3. [本次编译、回归与生产失败记录](docs/implementation/NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md)
4. [新增地貌、变体和参数的可执行接口](docs/implementation/NATURAL_EXTENSION_API.md)
5. [扩展设计及 E01–E12 要求](docs/design/05-EXTENSION-VARIANTS-AND-PARAMETERS.md)
6. [历史报告与完整文档目录](docs/README.md)

主要实现位于 `src/main/java/com/geolab/worldgen/`，其中 `natural/` 是自然模型与历史过程，`extension/` 是扩展系统，`metre/` 和 `performance/` 是米制物料、快照及缓存路径。客户端配置、世界身份、运行时接线与资源也包含在此分支。

## 构建与验证

环境依据 `gradle.properties`、`build.gradle` 和 Gradle wrapper：Minecraft Java 26.2、NeoForge 26.2.0.76、Java 25、Gradle 9.2.1。无需先升级依赖。

```text
.\gradlew.bat --no-daemon compileJava compileTestJava verifyNaturalFoundation verifySeededV4
.\gradlew.bat --no-daemon --continue verifyNaturalProductionHistory
```

第一条核对编译、合同/夹具和旧 V4 回归；第二条核对固定种子的生产历史，当前仍失败。`check` 同时保留生产历史门槛，夹具通过不能替代完整验收。详细命令及证据见[验证记录](docs/implementation/NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md)。

旧 `seeded-world/v4` 试玩包、0.2.x/0.3.x 发布说明和日期较早的交接文档保留为历史参考；它们的游戏结果不能作为本自然模型的验收。当前状态以本页链接的 2026-10-05 文档为准。生成输出、临时编译产物、本机 Gradle 状态及测试存档不属于源码提交。

提交前用 `git rev-parse --show-toplevel` 确认所在工作树，按明确文件范围暂存；不要清理或重置其他工作树的用户改动。
