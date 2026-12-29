# GeoLab 0.4.0-v6.5 试玩说明 / Playtest Notes

Minecraft 26.2 · NeoForge 26.2.0.76 · Java 25 · AGPL-3.0-only

产品 JAR：`geolab-0.4.0-v6.5.jar`，SHA-256：`a0692b3ac4289abab3518acec6f811a8d6a3cf3bdae763dba6df9ddf014adb77`。

## 复现画面

1. 备份存档。只使用一份 GeoLab 产品 JAR，勿同时加载旧版本或验收附属模组。
2. 新建世界选择 `geolab:v6_scientific_terrain`，种子 `73`，Dc、42.5°、Im-B、w、深切峡谷山系。旧世界不会切换新地形。
3. 允许命令，在创造或旁观模式中用 `/geolab status` 核对身份末尾为 `/terrain-5`。用 `/geolab skyline go` 找附近的可见峰，或用 `/geolab list` 查看地貌目录。
4. 精确复拍东侧：先开启飞行或旁观模式，再用 `/tp @s 303.5 2968 -302.5 90 0.44`。山顶在 (223, 2991, -303)，附近槽谷采样点 (575, 1960, -303)，冰碛区采样点 (-49, 2006, -31)。坐标仅适用于上述新世界。自动选景不承诺选同一座山。

## 地貌与性能

- 以原始峰冠坡度、岩性和节理决定峰肩，过陡的峰把部分高差分给已有山体基座。节理岩肋和冲沟限于峰冠，积雪受坡向与风影响。格式 5 的谷壁侵蚀在主谷轴、冰斗与分水脊附近衰减。谷底按供给、坡度与横向位置沉积砾石、冰碛物和源岩块。
- 同一峰顶周围 32 米八方位降幅：v6.3 的 110 至 117 米变为 29 至 50 米。正东 224 米降幅从 847 米变为 618 米。不是比较两个自动选中的不同峰。
- 六个子系统、24 类情况在自然专项样本中均有命中；常规主批次抽样命中 23 类。专项检查含 7 处冰面小池、1 处封闭岩盆、4 处河道分汊、4 处冰瀑和 1 处液态跌水。命中不代表每个种子都具备，也不代表每一类均已实拍。
- 20 组出生搜索有 10 组找到安全山坡视角，未找到地面直视峰顶的样本。其余回退到原版出生搜索；20 组都找到有视线的空中机位。没有为观景强制改变玩家模式。
- 8192 高度科学世界的光照索引改用每 64 个区段一页的写时复制；保留原有光照值和可见快照发布。每个生成线程只记忆最近一根柱的地球物理场，不保存整条飞行路线。
- 单机加载与模拟距离按堆上限约束，4/6/10 GiB 及以下分别最多 8/10/12 区块，更大堆默认 16。不会改写设置文件。DH 3.4.0 在本地超高世界暂停新增 LOD 导入与生成，不提供完整高度远景。详见 `DISTANT-HORIZONS.md`。

## 同一 JAR 实机结果

| 试验 | 飞行 | 有效视距 | 堆采样峰值 | 帧间隔 P95 / P99 / 最大 |
|---|---:|---:|---:|---:|
| `v65-final-4g01`，4 GiB G1，未装 DH，开 JFR | 90 秒，1950.08 米 | 8 | 3.28 GiB | 10.945 / 14.982 / 236.459 ms |
| `v65-final-dh01`，8 GiB ZGC，DH 3.4.0，申请 32 | 180 秒，3685.20 米 | 12 | 6.86 GiB | 11.712 / 14.098 / 178.654 ms |

均为隔离的 Minecraft 图形客户端，未触发 OOM。脚本在飞行前拍照，不把截图开销算作飞行帧时间。不同堆、收集器和视距的两行不能直接比较优化率。仍有长帧，未验证玩家完整光影栈、多人服务器或数小时连续运行。

- `v65-final-carrier01`：1536 MiB 专用服务器，300 个 FULL 区块、4800 根采样柱、153600 个磁盘区段。新建和独立重开均卸载全部 300 区块，采样语义哈希相同。原生方块另核验冰洞、静水、流水、冰瀑、跌水与中碛。
- `v65-final-fluid01`：种子 73、Dc 43°、Im-C、w，分汊河段 200 tick 后仍有两条连通支汊和两格宽砾石滩。水格 321 增至 346，未见越界、河道外增长、悬空或竖向逸出。
- `v65-upgrade-f1` 至 `v65-upgrade-f4`：分别在格式 1 至 4 的旧世界副本中核对 5 个已存和 3 个首次探索区块，身份、出生点与采样语义和各自的归档生成器一致。这不是任意旧世界逐字节相同的保证。
- 证据编号：01 至 02 为客户端回执，03 至 05 为原生区块、重开和水流回执，06 至 09 为四个旧格式的升级回执。10 为本版峰顶剖面，11 至 16 为本版四面山峰、槽谷、冰碛区截图。17 至 18 为 v6.3 历史截图及剖面，仅供同一坐标对照。
- 包内 `IMPLEMENTATION-AUDIT.md` 是 v6.2 的历史实施审计，不是本包的验收回执。以本页 JAR 哈希及 `evidence/` 中对应的实测文件为准。
- 本包仅覆盖冰川山地。仍有规则台阶和局部突兀的物质边界，距离完整山系远景、区域冰川输运、跨窗口水与物源守恒及其他独立宏观地貌系统仍有差距。

## English

Create a **new** GeoLab scientific world (format 5). Use seed 73, Dc, 42.5 degrees, Im-B, w, deeply incised range. In creative flight or spectator mode with commands enabled, use `/geolab skyline go` or the fixed teleport above. Previously saved formats retain their terrain. Do not load multiple GeoLab JARs together.

This alpine playtest includes revised summits, valley detail, local sediment and snow, and paged light snapshots. The two client runs above completed without an out-of-memory error under capped distances, not at a native 32-chunk view. They do not establish long-session stability or shader compatibility. The current scope is not a complete planetary simulation.
