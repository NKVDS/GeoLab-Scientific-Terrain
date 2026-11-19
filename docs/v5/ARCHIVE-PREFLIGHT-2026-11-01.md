# V5 恢复输入的前置拒绝

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

日期：2026-11-01。继续[计划推进](PLAN-PROGRESS-2026-11-01.md)，范围是存档恢复的
兼容性和错误处理；不修改格式、模型、默认配方或安装包，完整验收仍 **0/79、0/6**。

## 已确认的缺口与修正

原 `V5S1Archive.read` 在检查声明的历史指纹语法前即完整重建场景，最后才发现指纹
不符。外层 generation stamp 与内层模型不一致、缺少 tall 身份或混入 V4 planning
也会在已能拒绝的情况下进入历史重建。

现在的恢复顺序为：

1. [WorldNbt](../../src/main/java/com/geolab/worldgen/v5/V5S1WorldNbt.java)先检查
   generation stamp 的已支持形式、类型和 orphan。对有 stamp 的数据提取已声明模型；
   不带 stamp 的 legacy 仍使用原路径。
2. [Archive](../../src/main/java/com/geolab/worldgen/v5/V5S1Archive.java)新增
   `read(bytes, expectedModel)`，原入口保留。检查 4096 字节上限、magic、支持模型、
   外层模型提示、请求约束、严格 64 位小写十六进制指纹及无尾随数据后才重建。
3. **格式正确的指纹仍须完整重建并核对。** 模型头匹配不赋予批准权限，合法格式的
   假指纹不会直接通过；真实重建的 UNKNOWN/科学拒绝保持原有语义。
4. [PrimaryLevelData hook](../../src/main/java/com/geolab/mixin/PrimaryLevelDataTallIdentityMixin.java)
   在解码场景前拒绝缺 tall 身份及 V4/V5 planning 冲突。原有重建后的防守检查保留，
   普通无 V5 标记的世界不进入这条恢复链路。
5. `V5S1ChunkGenerator.restore` 把 seed/default request/codec history/现有 owner 的
   廉价不一致检查放到 C1 前；匹配上下文和重复 restore 仍执行 C1，没有以相同
   fingerprint 为由跳过对篡改列的科学检查。

取消在 archive 入口、重建前及成功返回前检查，仍直接传播 `PlanningCancellation.Cancelled`，
不会被包装成损坏输入。原 `write`、prepared recipe、防御复制和保存复用逻辑未变。

## 实际验证

新增[V5S1ArchivePreflightTest](../../src/test/java/com/geolab/worldgen/v5/V5S1ArchivePreflightTest.java)
通过 **208 项检查**：

- 真实 v33 的原入口/带模型提示入口重建一致。
- 189 字节归档的全部 189 个截断点、超限、尾随、错误 magic/模型、请求约束、
  指纹长度/字符/大小写/Unicode 和外层模型错配均在进入真实生成器前拒绝。
- 用真实取消上下文与栈检查作为重建 tripwire，没有替换科学求解器。
- 合法格式的错误指纹确实进入真实重建，再因不一致拒绝。
- 重建中及最终返回前的取消不公开结果，干净重试恢复同一场景。

`python tools/verify_v5_model.py --work-dir work/archive-preflight/full-suite`
已从空 class 输出明确编译 54 份真实源码，**八组实际测试均退出 0**；原 prepared
archive 29 项、F07 556、有限来源735、延拓622779、雪快照65601及两组背风雪/
实际 v33 归档回归继续通过。旧 v17/v26/v33 字节 golden 保持一致。

本批结果：`work/archive-preflight/full-suite/run-p_v1kppr/results.json`。
独立静态复核未发现阻塞问题。正式 Gradle 新增 `verifyV5S1ArchivePreflight` 并接入
`check`；Java25/NeoForge 环境尚未执行。

身份 QA 新增模式/模型错配、未知或非字符串 stamp、orphan、missing-tall、V4/V5
冲突的真实重建 tripwire。这些 Minecraft/NBT 控制尚待正式执行，不能当作本轮
已通过的 208 项。可用正式命令复跑新专项并编译集成探针：

```text
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon compileJava compileTestJava materialsQaClasses verifyV5S1ArchivePreflight verifyV5S1PreparedArchive
```

本批仅证明局部模型与静态接线范围；未验证完整世界新建/保存/独立 JVM 重开、
客户端或用户当前崩溃。没有新生成器、存档迁移、试玩包、部署或远端推送。
