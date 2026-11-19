# V5 保存配方复用与列缓存所有权

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

日期：2026-11-01。基线仍是 `582893c` 上的云端工作分支，继续
[计划推进记录](PLAN-PROGRESS-2026-11-01.md)。本批不改变科学模型、存档格式、默认
配方或安装包。完整内容验收保持 **0/79、0/6**。

## 选择依据

原 `PrimaryLevelData.createTag` 的 V5 hook 每次调用 `V5S1Archive.write(scene)`，
重新执行 C1 并编码同一个不可变场景。真实 v33 配方只有 189 字节；首轮局部测量
四次预热/八次采样，重复编码约 40–61 ms、48.5 MB 累计线程分配。这里的分配不是
保留堆，计时不包括 NBT、压缩、IO、客户端或完整保存。

另外，`V5S1PlayableChunkGenerator` 的线程局部列缓存用强引用保存整个场景，
仅用于对象身份比较。生成线程可比世界存活更久，失去弱 ThreadLocal 键的条目也可能
暂时保留 value；缓存因而可能延长完整历史、重建场和雪快照的驻留时间。没有证据
将其认定为用户当前 OOM 的原因。

## 保存配方只准备一次

[V5S1Archive.Prepared](../../src/main/java/com/geolab/worldgen/v5/V5S1Archive.java)
只能通过 `prepare(scene)` 构造：调用原有 validating encoder，检查大小与末尾取消，
私有保存配方字节及场景指纹，不保存 scene/history 引用。原 `write/read` 仍保留，
直接编码仍做 C1；每次 `copyBytes()` 都返回独立数组。

[世界 NBT 适配器](../../src/main/java/com/geolab/worldgen/v5/V5S1WorldNbt.java)
提供准备/写入 prepared recipe 的入口。
[PrimaryLevelData hook](../../src/main/java/com/geolab/mixin/PrimaryLevelDataTallIdentityMixin.java)
在 fresh 提交前或 parse 重建后，为该数据对象准备一次配方；后续保存只复制私有
配方。普通世界没有 V5 场景，沿用原路径。没有全局 recipe 缓存。

配方准备仍位于创建元数据第一次写入之前；取消或验证失败不产生部分提交。
准备好的配方随 tall/scene/generation 字段一起挂接，之后才发布生成器 BoundState。
原有单一创建线程、ServerLevel 创建前的调用约束不变。

三份修改前 encoder golden 已在新专项中冻结：

| 模型 | 字节数 | SHA256 |
| --- | --- | --- |
| v17 | 167 | `4030a1b55e0202d87cef31a763a97e99128dc63ddece35e7237cec76488b6c8e` |
| v26 | 190 | `45a76a4047c966eb9a4b8acd54a4cf71024bb5f6caab458be5843ae736c941de` |
| v33 | 189 | `c70b45fcc9817548347d0f57ba3eb2f45713a4b3cc9125eb5017872c7993d509` |

## 列缓存不再拥有完整场景

[可玩生成器](../../src/main/java/com/geolab/worldgen/v5/V5S1PlayableChunkGenerator.java)
将 ColumnCache 的 scene 引用改为 `WeakReference`。生成器仍强持有其批准场景；列
缓存仍按对象身份判断，保留 256 个数值/岩性列槽、负坐标计算及换区块行为。同一
场景换区块不会分配新的 weak reference，不在热路径计算场景哈希。

这是消除一条保留路径，不是世界已经被 GC 回收或客户端 OOM 消除的测量。

## 验证及局部成本

`python tools/verify_v5_model.py` 的新干净编译明确输入 53 份真实源码，七组实际
测试退出 0，运行期间所列源码哈希无变化：

- 新 `V5S1PreparedArchiveTest` 29 项：三个真实模型的旧字节 golden、独立副本防污染、
  实际归档重建、C1 篡改/外国雪拒绝、末尾取消及重试、载体不持有场景。
- 原有限层 556、有限来源 735、延拓 622779、雪快照 65601 项，以及两组背风雪/
  实际 v33 场景与归档检查继续通过。

正式 Gradle 新增 `verifyV5S1PreparedArchive` 并接入 `check`，尚未在 Java25/NeoForge
中运行。模型回归日志位于 `work/v5-save-cache-verification/run-n37kye1t/`。

同一源码/JVM内对真实 v33 编码与 prepared copy 交替配对，四次预热/八次采样，输出
字节逐次相同：

| 操作 | 时间中位数 | 累计当前线程分配中位数 |
| --- | --- | --- |
| 原验证并编码 | 64.2906 ms | 48,571,016 bytes |
| 已准备配方的独立复制 | 0.0008915 ms | 208 bytes |

这是每次取配方的局部成本，未包含 NBT/tag 分配、压缩、磁盘、其他线程、GC 或完整
保存。一次未预热准备观测仍需约 121.46 ms / 49.14 MB 累计线程分配；验证成本移到
创建/重开一次，并没有消失。不能据此推断保存尾延迟、帧率或吞吐已经达标。
原始数组和命令脚本保存在 `work/archive-cost/`，不得与前一轮不同 JVM的样本合并。

独立静态复核未发现新的阻塞问题。新增 Minecraft QA 已接入现有身份探针，但尚未
执行：连续保存配方相同、一次 NBT 数组修改不污染后续保存、parse 后字节相同；
[列缓存探针](../../src/materialsQa/java/com/geolab/qa/materials/V5S1ColumnCacheProbe.java)
含 39 项待执行的命中、负坐标、换场景、显式清空弱引用后重建与固定槽控制。没有
使用不稳定的 GC 超时门禁，也没有将这些 39 项记作已通过。

完整 Java25/NeoForge 类型编译、Mixin/NBT、真实新建/保存/独立重开与客户端仍待
正式环境执行。原生 IO 背压上限与等待机制未改；历史约五秒容量等待仍未证明解决。
未取得当前崩溃的新日志，未生成、部署或发布新试玩包。
