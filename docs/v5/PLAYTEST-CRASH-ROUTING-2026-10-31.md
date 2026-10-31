# V5 客户端崩溃分流记录

日期：2026-10-31。分支：`codex/v5-generation-chain-20261027`。

## 已确认的崩溃

崩溃文件：
`C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76/crash-reports/crash-2026-10-29_18.53.57-client.txt`

报告中的模组是 `geolab-0.3.8-playtest.26.jar`。异常发生在 Sodium 的区块编译路径：
`ScientificPackedStorage$Shared` 被强制转换为 Sodium `BitStorageExtension`。
因此这份报告证明的是 `.26` JAR 与 Sodium 0.9.2 的渲染兼容性缺陷，不能作为 `.33` 的回归报告。

## 当前包身份

当前实例唯一的 GeoLab JAR 是 `geolab-0.3.8-playtest.33.jar`。实例 JAR 与
`build/libs/geolab-0.3.8-playtest.33.jar` 的 SHA-256 均为：

`CD2C6962DCE7229801B3A96105B0D33E6104DFAA6DB0331434EEC0522C03BE81`

针对 Sodium 0.9.2/Iris 1.11.4 的隔离类探针已通过：
`V5_SODIUM_PACKED_COMPAT_OK assertions=65628`。
该探针只验证变换后类的存储行为，不等于真实游戏窗口、GPU 或世界渲染已经通过。

## 后续复测边界

`.33` 仍需要用户在客户端中只创建全新的测试世界后复测。不要打开、迁移或修改已有存档。
若再次崩溃，应先核对报告中的 `geolab` 版本和 JAR 哈希；只有报告明确指向 `.33`，才进入新的回归分流。

## 2026-10-31 本机日志复核

只读复核原 PCL2 固定实例 `C:/Users/aaabb/Desktop/.minecraft/versions/26.2-NeoForge_26.2.0.76`：
活动 `geolab-0.3.8-playtest.33.jar` 的 SHA-256 为
`CD2C6962DCE7229801B3A96105B0D33E6104DFAA6DB0331434EEC0522C03BE81`。该实例现存 crash
reports 中最新的一份仍是上述 `.26` 崩溃，时间为 2026-10-29 18:53:57；`latest.log` 和
`debug.log` 最新写入时间为 2026-10-30 20:58:39，末尾记录正常保存全部维度并停止。故当前
可见日志不能证明最近这次游玩是否加载 `.33`，也没有一份匹配活动 JAR 的崩溃栈。当前
`.33` 已由构建产物回读校验；旧 `.32` 已备份，文件名仍不足以替代哈希核对。

若用户所说的崩溃发生在上述日志时间之后或来自其他启动器实例，需要该次对应的 crash report
或 `latest.log`，以及实例目录/发生时间，才能继续定位。未启动客户端、未操作桌面或存档。

## 用户报告后的扩展扫描

在用户再次报告启动崩溃后，只读递归扫描整个 `C:/Users/aaabb/Desktop/.minecraft`：最新 crash
仍为 2026-10-29 的 `.26` 报告；固定实例的 `latest.log` / `debug.log` 仍停在 2026-10-30
20:58:39。用户报告后本轮聚焦编译前，固定实例 `.32` JAR 与工作树当时的同名构建文件大小
均为 5,349,913 bytes，SHA-256 均为
`FDDB1047DF1A23CE455A9E4FF95E8221FEA91CAB00D5BCC64E3CA70DFA2819D5`。随后完整 `check`
执行 `:jar`，工作树生成了新的、未部署的同名 `.32` JAR（SHA-256
`9AFB54422E38A02A87F478981212D7198CCA8B137F6D0D6435AFC295EE00313F`）；实例文件仍为
`FDDB1047...`。因此本地可见材料仍不包含本次启动崩溃的日志；不能把旧 `.26` 根因外推给
`.32`，也不能只凭相同文件名断言实例已加载新产物。若此次测试使用其他启动器实例，需要其
实际 crash report 或 `latest.log` 路径与启动时间才能诊断。全程未启动客户端、未操作桌面或
玩家存档。

本轮第一次使用隔离 Gradle 缓存时仍因 NeoForm 网络下载超时；随后使用机器共享缓存完成源码聚焦回归和 `.33` JAR 构建。该构建验证不包含客户端窗口或真实世界启动。
