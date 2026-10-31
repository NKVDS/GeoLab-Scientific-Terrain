# V5 客户端崩溃分流记录

日期：2026-10-31。分支：`codex/v5-generation-chain-20261027`。

## 已确认的崩溃

崩溃文件：
`C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/crash-reports/crash-2026-10-29_18.53.57-client.txt`

报告中的模组是 `geolab-0.3.8-playtest.26.jar`。异常发生在 Sodium 的区块编译路径：
`ScientificPackedStorage$Shared` 被强制转换为 Sodium `BitStorageExtension`。
因此这份报告证明的是 `.26` JAR 与 Sodium 0.9.2 的渲染兼容性缺陷，不能作为 `.32` 的回归报告。

## 当前包身份

当前实例唯一的 GeoLab JAR 是 `geolab-0.3.8-playtest.32.jar`。实例 JAR 与
`build/libs/geolab-0.3.8-playtest.32.jar` 的 SHA-256 均为：

`8D6BD6B3869B5AEE75D7A3D0188D7C76F8D97383DAB7344DA5578E93B12BDBC7`

针对 Sodium 0.9.2/Iris 1.11.4 的隔离类探针已通过：
`V5_SODIUM_PACKED_COMPAT_OK assertions=65628`。
该探针只验证变换后类的存储行为，不等于真实游戏窗口、GPU 或世界渲染已经通过。

## 后续复测边界

`.32` 仍需要用户在客户端中只创建全新的测试世界后复测。不要打开、迁移或修改已有存档。
若再次崩溃，应先核对报告中的 `geolab` 版本和 JAR 哈希；只有报告明确指向 `.32`，才进入新的回归分流。

Gradle wrapper 本轮仍被网络阻断（无法下载 Gradle 9.2.1），所以没有把该环境失败误报为源码测试失败。
