# GeoLab：科学教学地理地形生成模组

## 许可证 / License

GeoLab 项目自有材料采用 **GNU Affero General Public License 第 3 版，仅限第 3 版**（`AGPL-3.0-only`）。不包含“第 3 版或任何后续版本”授权。完整许可证见 [LICENSE](LICENSE)。

GeoLab project-owned material is licensed under the GNU Affero General Public License, version 3 only (`AGPL-3.0-only`). No later-version option is granted.

第三方材料仍适用各自的许可。本次变更不改动 `dist/` 中的历史发行包，不追溯变更历史发行包的授权，也不撤销通过其他协议已授予的权限。


## 2026-10-19 Source Checkpoint

The current development snapshot and its limitations are recorded in
[the remote sync handoff](docs/handoff/REMOTE_SYNC_2026-10-19.md).
It includes the October 18 causal development tree, not just the older
playtest described below. M0-M7 remain partial; this is not a new tested release.
The historical statement below about a parent Git root no longer applies:
this project now has its own Git repository.

GeoLab 为 Minecraft 生成用于科学教学的地理景观。**本分支当前交付的是高寒 → 高山 → 裸岩专题的科学地表/地下原版材料改造；代码与正式门禁已通过，实际游戏验收仍待做。**

## 当前使用的分支（2026-10-06）

- 仓库：`NKVDS/GeoLab-Scientific-Terrain`。
- 实际分支：`codex/79-groups-first-batch-20261005`；不是历史 `codex/v4-natural-rebuild-20261005` 或 `main`。
- 本轮正式 CI 通过的代码提交：`f241965951fb56951bab63b01162d8ee5038b44b`；之后交付/交接提交只更新文档和证据。
- 材料实验模型：`v4-regional-alpine-geological-materials-1m-experiment-v2`，XYZ 为 1 格＝1 米。
- 世界承载：`Y=-2048..6143`；海平面：`-1024`；自然地表包络：`-1500..4000`。
- 全部采用原版方块；三维地质历史、材料语义和物性独立于视觉代理，沉积受实际料源和粒级库存约束。

**本地测试或交给其他代理时，首先读[最新完整交接文档](docs/handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md)。**它包含准确分支、构建产物、GUI 入口、固定场景、源码地图、验收缺口和失败排查。交付文档提交会继续前进，实际最新 SHA 用 `git rev-parse HEAD` 与远端分支核对。

## 接手入口与状态

1. [本地测试与代理交接](docs/handoff/HANDOFF_SCIENTIFIC_MATERIALS_2026-10-06.md)
2. [已批准的六批科学材料开发方案](docs/implementation/SCIENTIFIC_SURFACE_SUBSURFACE_MATERIALS_PLAN_2026-10-06.md)
3. [每批实施记录及验收边界](docs/implementation/MATERIALS_IMPLEMENTATION_2026-10-06.md)
4. [最新正式 Java25/MC26.2/NeoForge 门禁证据](docs/implementation/evidence/2026-10-06-materials-batch6-java25.txt)
5. [此前区域湖泊/父水预算交接](docs/handoff/HANDOFF_REGIONAL_ALPINE_LAKES_2026-10-06.md)
6. [79 组整组游戏证据清单](docs/implementation/PHASE1_BARE_ROCK_CHECKLIST.md)与[完整文档目录](docs/README.md)

前五批代码/正式门禁已通过；第六批地貌水文耦合、雪层、兼容与真实 Minecraft section 存储门禁已通过。仍缺本期客户端露头/剖面、流体与重力 tick、玩家修改保护、完整世界保存重开和实测性能，所以材料改造尚未整体验收，79 组不据此增加完成勾选。完整全球自然世界生产历史仍有独立未完成门槛，不能继承本区域路线的通过。

## 拉取和构建

```powershell
git clone --branch codex/79-groups-first-batch-20261005 --single-branch https://github.com/NKVDS/GeoLab-Scientific-Terrain.git GeoLab-Scientific-Terrain
cd GeoLab-Scientific-Terrain
git status --short --branch
git rev-parse HEAD
.\gradlew.bat --no-daemon compileJava compileTestJava jar
```

固定环境：Minecraft Java 26.2、NeoForge 26.2.0.76、Java 25、Gradle wrapper 9.2.1；以 `gradle.properties`、`build.gradle` 和 wrapper 为准。普通产品为 `build/libs/geolab-0.3.8-playtest.1.jar`，请计算实际 JAR SHA-256；旧 `dist/` 包不是本轮新材料构建。QA 伴随包不装进普通试玩实例。

正式验证先运行：

```powershell
.\gradlew.bat --no-daemon compileJava compileTestJava verifyMinecraftSectionStorage
```

随后执行交接文档第 6 节列出的全部材料/区域合同任务。成功的[正式 CI](https://github.com/NKVDS/GeoLab-Scientific-Terrain/actions/runs/37463649237)明确属于这些任务，不等于整仓库 `check`、全世界生产或游戏验收。

实际测试须新建“科学的区域地形”，打开自定义配置并显式选“科学材质（实验）”。只选“高寒高山裸岩”仍走区域 V3，预设默认 profile 也不会自动改为新材料模型。旧保存身份不静默迁移，创建仍执行既有 8192 平台与世界身份准入。

## 历史说明与源码位置

主要实现位于 `src/main/java/com/geolab/`：`worldgen/geology/` 为三维地质、物性及来源，`worldgen/natural/` 为区域/历史与水文生产路线，`worldgen/metre/` 为材料、原生列与快照；配置、世界身份、Mixin 接线和资源也包含在本分支。

2026-10-05 自然重建资料、旧 V4 试玩包和 0.2.x/0.3.x 说明按原时间保留。其“当前”“最新”、历史失败或旧包成功不能覆盖本文链接的对应路线证据。查看旧全球生产缺口时可读[当时的自然重建记录](docs/implementation/NATURAL_SNAPSHOT_VERIFICATION_2026-10-05.md)，不能把它当本轮区域材料已经失败或已经通过的证明。

提交前用 `git rev-parse --show-toplevel` 确认工作树，按明确文件范围暂存；不要清理、重置或强推覆盖用户和其他工作树的改动。
