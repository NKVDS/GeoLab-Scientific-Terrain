# GeoLab 0.4.0-v6.7 试玩说明 / Playtest Notes

Minecraft 26.2 · NeoForge 26.2.0.76 · Java 25 · AGPL-3.0-only

产品 JAR：`geolab-0.4.0-v6.7.jar`\
SHA-256：`832e2245dcafcf5ff207aa026099e43f38b2668b62b45126ca638d45af7d5764`

## 复现画面

1. 备份存档。每个实例只加载一份 GeoLab 产品 JAR，不能同时加载旧版本或 QA 附属模组。
2. 新建世界选择 `geolab:v6_scientific_terrain`，种子 `73`，Dc、42.5°、Im-B、w、深切峡谷山系。格式 7 只用于新世界，格式 1 至 6 的旧世界保留各自身份和生成规则。
3. 允许命令，在创造或旁观模式中用 `/geolab status` 核对身份末尾为 `/terrain-7`。`/geolab skyline go` 会把玩家送往最近的已验证可见峰，`/geolab list` 会列出地貌目录。
4. 固定复拍主峰可使用 `/tp @s 303.5 2968 -302.5 90 0.44`。主峰约在 `(223,2993,-303)`。该坐标只适用于种子 73 的这份新世界。

## 这一版改了什么

- 峰冠在格式 6 的异质棱面基础上增加了结构性切蚀。局地节理方向产生连续岩脊，交叉节理形成凹槽，岩性强度、冰蚀供给、迎背风方向和构造应力共同改变其宽度与振幅。
- 冰斗仍按各自开口数、方位、雪供给、岩性和结构计算外伸与切深。一个峰系中可同时出现 4、5、7 面峰冠，冰斗外伸和过深量保持连续差异。
- 冰斗盆地到下游谷道继续使用平滑过渡。冰层、裸岩边缘、终碛、倒石堆和物源继承粗块石由局地条件决定。
- 这不是几何预制件的集合。格式 7 仍沿用 V6 判断树选定地貌情况，再由连续地球物理场单轮计算具体参数。

## 真实回归结果

### 离线门禁

`verifyV6All` 已通过，共 22 项任务。新增格式 7 冠部回归中，126 个环形剖面样本相对格式 6 出现至少 2 米变化，最大变化约 47.5 米。格式 7 的连续性、主检查器、24 类自然微地貌命中、冰斗水体、排水、准备岩层、光照页、运行安全和 Distant Horizons 防护均通过。

### 同一最终 JAR 的服务端回归

- `20261219-v67r2-final-quick1`：格式 7 新建与独立重开均使用产品 SHA `832e2245...7d5764`。5 个观测区块的语义哈希均为 `411fee0a2c54ab908724ad907048dbdedf1b1f0780b6dd82b581b85b55e445f2`，重开标记为 `independent_reopen_verified=true`。新建采样峰值堆约 962 MiB。
- `20261219-v67r2-fluid1`：种子 73、Dc43、Im-C、w 的 200 tick 分汊河道夹具，水格 `321 -> 346`，新增 25 格，端点通量 0，河道外内部增长 0，悬空水格和竖向逸出均为 0。
- `20261219-v67r2-upgrade-f5-1`：格式 5 旧存档使用最终 v6.7 JAR 续生成。保存身份仍为 `/terrain-5`，归档见证哈希保持 `8a4f92962d92aef4843dd28054a7976a5694a3befb7b18fb711f83edfb87fb38`，`virgin_legacy_continuation_verified=true`，`identity_rewritten=false`。

### 图形客户端

`20261219-v67r2-client-cirques-01` 使用 4 GiB G1、申请视距 12、有效视距 8、模拟距离 5，完成 30.048 秒飞行和七个观察机位。飞行约 643.41 米，3453 个帧样本，P50 `8.346 ms`，P95 `10.700 ms`，P99 `14.072 ms`，峰值堆 `3,325,034,496` 字节，未发生 OOM 或崩溃。客户端回执中的产品 SHA 与本页 JAR SHA 完全一致。

最终截图可以看到峰冠的非对称肩部、节理岩脊和局部凹槽。近景仍有明显的方块化台阶，部分坡面仍呈放射状。这是当前实现的已观察限制，不能把本版描述成已经达到真实山体的视觉连续性。

## 验收边界

本包只覆盖冰川山地宏观模块。大型冰川流域、跨窗口水量与物质量守恒、完整全球水系、其他独立宏观地貌系统、长时间连续飞行、多人服务器和完整光影栈仍未完成验证。24 类自然命中说明判断树覆盖了这些样本，不代表每个种子都会出现所有地貌，也不代表所有地貌已经实拍。

## English

Use a **new** GeoLab scientific world with seed 73, Dc, 42.5 degrees, Im-B, w, and the deeply incised range preset. New worlds use format 7 and end in `/terrain-7`. Use `/geolab skyline go` for a verified visible summit or the fixed teleport above. Existing formats 1 through 6 retain their saved terrain identity.

Format 7 adds joint-aligned ridges and cross-joint hollows to the varied format-6 crowns. Individual cirques continue to receive separate opening, bearing, reach, depth, lithology, wind and snow-supply parameters. The final client run completed a 30-second flight without OOM at a capped effective view distance of 8. The screenshots show stronger asymmetric shoulders and structural cuts, while block stair-stepping remains visible. The package does not claim complete planetary drainage, perfect visual continuity, or long-session and shader compatibility.
