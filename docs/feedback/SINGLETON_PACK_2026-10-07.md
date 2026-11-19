# 实际零位 singleton NBT pack：2026-10-07

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

当前状态（父代理集中验证追加）：两个mixin已注册，真实FML引擎86,499项差分及纯策略54项通过。快路默认启用，无需用户填写JVM参数；旧属性仅供QA关闭对照。后续完整区块、最终包与部署单独记证。下面“父代理须接线”等段落保留子代理原交接背景，不代表当前仍未接线。只有singleton快路，mixed保持原算法；不延迟保存、不减高度、不删内容、不改变世界配方。

## 原理与锁

实际26.2 `PalettedContainer.pack:227-249` 的acquire/try/finally/release和PackedData构造保留原样。`ScientificSingletonPackMixin` 仅 WrapOperation 此方法内部的 `reencodeContents(BitStorage,Palette,Palette):int[]` 调用，捕获实际packing Strategy。没有HEAD抢锁、cancellable return、手动release或共享可变palette。

零位storage正常情况下所有N个ID都是0。原reencode只在第一次id=0时把 `palette.valueFor(0)` 插入新HashMapPalette，之后产生N个0。新路径做同一个真实lookup/首次idFor，返回固定零长度数组；只有请求Strategy为单项palette给出**真实磁盘bits=0**时才这样做。后续原pack不读取数组，仍构造原newPalette.getEntries()、Optional.empty和原bitsOnDisc。因此不仅BlockState相同，palette顺序、storage presence、bits与原输出也相同。

允许条件全部成立：

- 未设置时默认开启；QA可用 `geolab.experimentalSingletonPack=false` 对照原算法。非法拼写报明确配置错误；用户无需配置此属性。
- actual storage恰为内建ZeroBitStorage、actual palette恰为内建SingleValuePalette、output恰为新空HashMapPalette；子类/其他实现不猜测。
- requested Strategy与owner是同一对象；同尺寸不同Strategy也保守回退。
- actual storage size为正且等于requested entryCount；block4096与biome64不可互换，错误尺寸保留原行为。
- Strategy只读invoker真实 `getConfigurationForPaletteSize(1).bitsInStorage()==0`。invoker未注册则回退；不硬编码“所有策略都是0”。

任何条件不满足调用一次原operation。original finally仍处理错误；缺失SingleValuePalette value的异常类别/消息与原路一致，counter在成功插入后才增加。counter只是QA确认实际分支的累计数，不是生产缓存或uniform证据。

## 新文件与父代理集成

产品文件：

- `src/main/java/com/geolab/mixin/ScientificSingletonPackMixin.java`
- `src/main/java/com/geolab/mixin/ScientificSingletonPackStrategyMixin.java`
- `src/main/java/com/geolab/worldgen/ScientificSingletonPackAccess.java`
- `src/main/java/com/geolab/worldgen/ScientificSingletonPackStrategyAccess.java`
- `src/main/java/com/geolab/worldgen/ScientificSingletonPackPolicy.java`

父代理须在 `geolab.mixins.json` 的common mixins列表注册 **ScientificSingletonPackMixin**、**ScientificSingletonPackStrategyMixin**。两个都要注册；不得只凭编译类存在宣称已生效。不需修改AT、原ScientificUniformPaletteMixin、UI、ScientificGenerationOptions、Horn或语言。

隔离QA类：`com.geolab.qa.materials.SingletonPackProbe`，入口 `verify(PalettedContainerFactory factory)`。父代理在现有 `MinecraftSectionStorageProbe.main` 已建立factory后添加 `SingletonPackProbe.verify(factory);`，并在集中FML验证task的doLast核验marker **SINGLETON_PACK_PROBE_OK**。现有独立materials QA sourceSet/JAR可复用；新probe不进入产品JAR、不启动世界。它严格要求 `geolab.materialsSectionVerification=true`，临时对比false/true后恢复原singleton属性。

纯Java类：`com.geolab.worldgen.ScientificSingletonPackPolicyTest`，入口main，marker **SINGLETON_PACK_POLICY_OK**。建议父代理注册JavaExec任务 `verifySingletonPackPolicy`，classpath `sourceSets.test.runtimeClasspath`，dependsOn testClasses。任务尚不存在，本文没有声称以下命令已可运行：

```powershell
.\gradlew.bat --no-daemon --no-configuration-cache verifySingletonPackPolicy verifyMinecraftSectionStorage
```

QA覆盖：真实AIR/STONE/WATER/LAVA/leaves/diamond、八种专用岩石全部注册状态、单值与混合biome、混合block、singleton插入diamond编辑后与编辑恢复但保留unused entries；相同/不同尺寸的foreign Strategy；错误ZeroBitStorage尺寸及未知子类；未初始化palette异常。每次差分检查真实分支counter、原Data/ThreadingDetector身份、Semaphore许可恰为1、再次acquire/release；没有错误地在同线程已持锁时重入ThreadingDetector。

Codec同时比较JSON、NBT tag及binary NBT bytes；内存中写/读NBT后逐点对照restored内容。该检查不是完整世界保存重开，也不证明light、玩家存档或第三方mod兼容。

## 下一验证与风险

必须先集中编译/FML加载取证 `@Local(argsOnly=true)`、WrapOperation目标与protected Strategy invoker在真实26.2中的应用成功，再看marker。源码签名来自本地26.2 sources，运行时变换尚未验证。

zero快路不减少NBT字段/保存次数，mixed仍原来O(N)。每次pack读取实验属性、额外策略配置查询及成功counter也有成本；不声称已经获得净提速。整体保存/完整新chunk吞吐、GC/分配与停注排空须另测。当前实现默认关闭；开启默认只能由父代理在上述差分与真实保存重开后作具体决定，不能仅因研究报告理论8MiB/块自动开。

本次用户的持续严重卡顿另外记录在 `STUTTER_RESEARCH_2026-10-07.md`；singleton可能减缓后台NBT分配，但没有证据能单独解决冷域停产、主线程或客户端卡顿。200-250完整新chunk/s仍未验证。
