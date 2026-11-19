# F07 有限可崩解基岩层候选

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

日期：2026-10-31。状态：**已生成独立试玩包并安装；默认生产路径不变，完整内容验收仍未完成**。

本切片为已有 dry bedrock slope-failure 过程增加固定绝对层底。V5 S1 显式候选入口为 `V5S1SceneGenerator.generateFiniteBedrockLayer`；默认 `generate` 保持 `v5-s1-inherited-open-hollow-history-v17` 与冻结指纹不变。层底由每个初始节点基岩高程减去 `4.0 m` 得到，作为未校准工程情景，不称实测风化层、断层面或三维破裂模型。

实现只改变可释放基岩库存上限：每次候选释放的深度不超过 `currentRockY - basalY`，到达层底后不再补货。既有强度筛选、受体容量、盖层转移、逐笔固体账、事件资源上限和失败试次原子回滚保持有效；层底映射进入模型指纹并要求覆盖全部节点、有限、位于世界下界与初始基岩之间。

## 固定输入验证

命令：

```powershell
$env:GRADLE_USER_HOME = '.gradle-local'
& 'C:\Users\aaabb\.gradle\wrapper\dists\gradle-9.2.1-bin\2t0n5ozlw9xmuyvbp7dnzaxug\gradle-9.2.1\bin\gradle.bat' --offline --no-daemon --no-configuration-cache --no-parallel --max-workers=2 compileJava compileTestJava verifyV5S1Scene verifySparseLandscapeEvolution verifyV5S1FiniteBedrockLayer
```

结果：默认场景 `68598` 项，指纹 `8fe3a45a92f86021e3da706118fe00996f8c6d3bb98a1324f816536bb1685337`；景观演化回归 `531` 项；F07 候选 `552` 项。seed73 的 4 m 层底候选产生 57 笔失稳、最大单源释放深度 `3.9778366276163974 m`、222 个基岩列和 342 个地表列相对默认场景变化；固体与水量门禁通过。候选指纹为 `285184ce976bcef772e53486efd763359d1046597672f72109d128df8df77cad`。

这些是计算模型和一米投影证据，不是 Minecraft 客户端画面或长期性能证据。后续独立试玩包 `0.3.8-playtest.31` 已构建并安装到原 PCL2 实例，JAR SHA-256 为 `014d45747be124e24f283f80bf69b1d80a7009a0af8d089e8ce1f391eef9d259`。F07 可玩模式在全新隔离 seed73 世界完成 fresh/save/独立 JVM reopen：fresh 9 个、reopen 10 个全高区块，方块读取 `18874368/20971520`，16 处保存编辑回读；两轮 `client=false`，不代表客户端画面、FPS、长距离探索或 OOM。回执见 `run-v5-s1-world-verification/trials/f07-playable-fresh-20261031-f/{fresh,reopen}.properties`。

此前 fresh 世界首次接线曾因 v18 F07 使用 v17 默认 mesh，触发水文身份保护而拒绝；修复后由 `initialMeshForModel` 按历史模型选择 mesh，并补回归覆盖。当前 Sodium/Iris 无窗口类探针使用已安装 Sodium 0.9.2、Iris 1.11.4 与 `.31`，`V5_SODIUM_PACKED_COMPAT_OK assertions=65628`，日志为 `build/f07-client-probe-20261031.log`；这验证变换类兼容，不验证 GPU 渲染。

试玩限制：只新建 F07 测试世界，不打开或迁移旧 `.30` 世界及玩家存档；该 4 m 层底仍是未校准工程情景，不称实测风化层、断层面或三维破裂模型。完整验收仍为 `0/79`、配套 `0/6`，客户端长飞、FPS、着色器和用户此前的 OOM 尚未证明修复。
