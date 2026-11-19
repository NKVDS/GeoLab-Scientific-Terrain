# GeoLab 0.3.0验收记录

> [!CAUTION]
> **历史文档归档（2026-11-13 作废标注）**：本文为 V2–V4 早期阶段记录，现行权威规范见 **[V5 总纲](v5/README.md)**。

> **整体验收未通过（2026-09-12纠正）**：以下为局部工程证据，不是原目标的完整通过。缺项包括原20变体在V3中的覆盖、地下水网/反例、小地物物源闭合、profile差异与客户端验收。误标最终的ZIP已撤回为`.unverified`。

状态：由版本绑定日志生成；最终包生成前必须重新读取。Minecraft 26.2 / NeoForge 26.2.0.76 / Java 25。

## 当前通过证据

| 门槛 | 结果 |
|---|---|
| v3纯算法与旧版回归 | `build/v3-final-check-before-runtime.log`；Gradle `check`通过，18个任务不等于18项独立测试 |
| 五级粗图 | `FIVE_SCALE_ATLAS_TEST_OK assertions=1503014`；全域粗图374544节点，192017个保留凹陷节点 |
| 层级谷网与纵剖 | `HIERARCHICAL_DRAINAGE_TEST_OK assertions=150780`、`DRAINAGE_GEOMETRY_TEST_OK assertions=299396` |
| 原子契约/湖盆/定位算法 | `CAUSAL_GRAPH_TEST_OK assertions=154`、`STATIC_BASIN_TEST_OK assertions=3517`、`NEAREST_LANDFORM_TEST_OK assertions=1612` |
| 六个V3配置真实生成 | `GEOLAB_V3_PROFILE_OK profile=`出现6次；每个wet=6、dry=2、small_rocks=16、moraines=6样本 |
| 不造人工高坝 | 真实审计比较`density.column`与`dryHeight`；水位不得高于自然spill；V3水文没有人工湖岸写入路径 |
| 冰雪控制 | `GEOLAB_CLIMATE_AUDIT_OK managed_biomes=6 vanilla_controls=1`；强制雨天220 tick，模组无自然冻结/下雪/融化，原版对照正常 |
| 指令注册与权限 | `GEOLAB_V3_COMMAND_AUDIT_OK registered=true permissions=true server_player_teleports=4 position_packets=4` |
| TP安全 | 四个目标（horn/lake/erratic/dry_cirque）真实ServerPlayer坐标更新、游戏模式保留、生存落点有支撑、无碰撞 |
| 水体运行 | `GEOLAB_V3_AUDIT_OK profiles=6 ticks=240 water_probes=36`；实际JAR加载、世界保存退出 |
| 版本与资源 | JAR元数据0.3.0、6个`noise_settings/v3`、Mixin、静态气候标签、无自定义block资源；由package-v3.py检查 |

## 证据边界

- 服务器审计不等于客户端截图美术评审；仍应在目标客户端新世界观察远景、峰脊可读性和水色。
- 0.3.0已消费五级骨架和静态局部模型，但并不等于目录内所有候选地貌（复杂地层、冻土地貌、完整冰碛历史）都已实现。
- 绝对水文/岩性/侵蚀数值不是实测地学常数；本版是受约束的教学代理。
- OSHI在当前环境可能输出系统进程信息NPE警告；不作为GeoLab失败，GeoLab的显式失败/成功标记优先。
- 运行时玩家传送做了服务器真实对象测试；尚未用实体客户端网络连接做交互录屏，package脚本不把它写成已测试项目。
