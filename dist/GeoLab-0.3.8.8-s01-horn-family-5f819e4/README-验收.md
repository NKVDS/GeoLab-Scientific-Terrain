# GeoLab 0.3.8.8：S01 角峰族测试成品

## 成品身份

- 源码基线：`5f819e4`（本轮提交前的角峰族实现）
- 默认模型：`s2-cirque-horn-family-v20`
- JAR：`geolab-0.3.8.8.jar`
- SHA-256：`0dc088d9e16d039be1eed3361020e543a0fd72633993dd0da3abf1f413ee321c`
- 目标入口：`geolab:s2_seeded_alpine`

## 本轮已执行

使用本地离线 Gradle 9.2.1 执行：

```text
compileTestJava
verifyS2AsymmetricHorn
verifyS2RetreatGround
verifyS2ComplianceGate
jar
```

结果：

- `S01_HORN_FAMILY_OK variants=5 labels=5`
- `ASYMMETRIC_HORN_OK`
- `RETREAT_GROUND_OK`
- `S2_COMPLIANCE_GATE_OK checks=41`
- `BUILD SUCCESSFUL`

角峰族已接入正式 S2 生成链路、现有建世预设、定位/解释查询和 UI 状态说明。支持的 S01 变体为：
近对称三面角峰、不等侧三面角峰、残余多面角峰、高窄角峰、矮壮角峰。

## 性能观测

本轮冷启动 16 区块观测：v20 约 `3.14–3.19 s`，退冰基线 v18 约 `0.35–0.36 s`。
该结果只代表本机和该测试负载，不能外推为全世界生成速度或客户端帧率；角峰族性能优化仍是后续工作。

## 验收边界

- 已通过：模型/契约回归、角峰变体判定、正式 JAR 构建。
- 文档中记录的两种子原生方块剖面与保存重开证据仍适用于本模型身份。
- 本目录没有声称完成玩家客户端目视评价、长距离飞行性能、独立新一轮 UI 点击验收或玩家实例部署。
