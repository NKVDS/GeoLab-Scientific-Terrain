# GeoLab 0.4.0-v6.2 试玩说明 / Playtest Notes

## 中文

本包面向 Minecraft 26.2、NeoForge 26.2.0.76、Java 25。它是 V6 冰川山地试玩候选，不代表完整地球地貌系统或全部 V6 科学规范已经交付。

- 新建世界选择 GeoLab 科学地形预设 `geolab:v6_scientific_terrain`，四页向导中选择气候与山体骨架。新世界使用格式 3。格式 1、2 的 V6 世界保留原生成规则，更早的世界保留其原生成器。
- 可复验山峰的种子为 `73`，气候 Dc、42.5°、Im-B、w，骨架选深切峡谷山系。启用命令后用 `/geolab status` 核对身份，以创造或旁观模式执行 `/geolab skyline go`。实测峰顶在 `(223, 2992, -303)` 附近。没有安全地面观景点时会采用原版出生位置。
- 区块预算与 DH 防护适用于本地集成服务器的 GeoLab 8192 高度主世界，涵盖旧生成器。没有在用户旧存档或完整光影组合上进行破坏性复现。
- 山体尺度为每格一米。山峰、刃脊、冰斗、U 形谷、硬岩槛、冰碛和部分冰川细节已接入。通过自然样本与原生方块验证的具体项目见同目录实施审计。
- 集成服务器的区块预算随最大堆内存变化。4 GiB 及以下上限 8 格，6 GiB 及以下 10 格，10 GiB 及以下 12 格，更大堆默认 16 格。该预算同时约束加载与模拟，不改写玩家设置文件。显式 JVM 属性 `-Dgeolab.v6.integratedChunkDistance=N` 可覆盖为 2 至 32，但高值未经同等内存验收。
- Distant Horizons 3.4.0 的 LOD 高度表示不适合本模组的 8192 高度。候选通过公共 API 对本地 GeoLab 超高世界暂时停止 DH 新 LOD 导入和生成，退出世界后恢复此前状态。它不会删除 LOD、禁用渲染或改写 DH 配置，已经排队的任务也无法取消。其他 DH 版本与远程服务器未获此项保证。
- 已验证局部分汊与复汇、砾石滩、双源汇冰中碛和小型跌水及冰瀑。全流域冰流、区域辫状河网、跨窗水量物质量守恒以及其他宏观地貌模块仍未完成。

发行包中的 SHA256SUMS.txt 用于核验文件，验收记录只适用于其中确切哈希的 JAR。请勿将旧的同名版本包或开发包的运行结果混用。

## English

Requires Minecraft 26.2, NeoForge 26.2.0.76 and Java 25. This is a V6 Glaciated Alpine playtest candidate. Full planetary terrain and every scientific requirement remain outside the completed scope.

Create a new world with the GeoLab scientific preset and complete its four-page wizard. New worlds use format 3. V6 formats 1 and 2 retain their original generation rules. Earlier worlds retain their earlier generators.

To revisit the summit, use seed 73, Dc, 42.5 degrees, Im-B, w, and deeply incised range. With commands enabled, use `/geolab skyline go` in creative or spectator mode. The chunk budget and DH guard cover GeoLab's 8192-block integrated overworld, including older generators. The original player world and full shader setup were not used as test fixtures.

The integrated chunk budget defaults to 8 for heaps up to 4 GiB, 10 up to 6 GiB, 12 up to 10 GiB and 16 above that. It bounds both loaded and simulated chunks without rewriting player settings. The explicit JVM property `-Dgeolab.v6.integratedChunkDistance=N` accepts 2 through 32. Higher overrides have separate memory risks.

For local GeoLab tall worlds, the Distant Horizons 3.4.0 compatibility guard temporarily pauses new LOD generation and import through its public API, then restores its previous state. It does not delete LODs, disable rendering, change configuration files or cancel already running work. Other DH versions and remote servers are outside this guarantee.

Local split and rejoin reaches, gravel bars, two-source medial debris, small cascades and icefalls have been observed. Regional river braiding, full glacier routing and global water/material accounting remain incomplete.
