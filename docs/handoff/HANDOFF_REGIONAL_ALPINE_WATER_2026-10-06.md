# GeoLab 区域水路批交接 — 2026-10-06

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

分支：`codex/79-groups-first-batch-20261005`。真实父提交：`77a62154a3598c2180165e726d6b5209dec31dd6`。源码、测试及本记录同批提交；最终身份以远端回读为准。

用户已授权按推荐部分实现、完成后推送，无需再次确认。本批实现父域上游/接收账、无湖河流、最终原版水状态、局部坝体收据及主题组合检查器。详细原理、限制和验证见[实现记录](../implementation/REGIONAL_ALPINE_WATER_2026-10-06.md)。

## 接手时先知道

- 新区域默认身份为 `v4-regional-alpine-bare-rock-1m-v2`；旧V1/全球/旧V4不迁移。只做高寒→高山→裸岩，方块全部原版。
- 父域是128米集总降雨/D4拓扑，声明暖季温度偏移和继承河槽代理；不需完整世界构造/岩浆历史。河段逐米求解完整物理支撑后裁剪，父节点归属与源水只记一次。
- 小检查器根据主题与实际特征组合；有河才审供水/接收，有湖才审补给/坝。子地形改变上级粗节点或湿床不能沿用旧父账。
- 浅水采用原版最小水状态的明确显示近似；连续水量不增加。实际落块共用批准LEVEL，长期原版流体稳定性尚未验收。
- 实际冰碛坝和碎屑控水体绑定真实来源及历史，以局部趾部/材料代理计算渗漏再重算水位。正溢流接收、多盆及联合汇流仍有未补依赖。
- 用户禁用导致的豁免/弹窗暂不实现；原版地表地下材质全面改造、三级主页面和详细复选框页未做。

## 已核验证据

Java17临时兼容树239输入编译，新水合同21091项检查，16组既有定向回归，真实工厂源码路由6项检查均通过。原生湖426和古冰6526断言含实际坝体正反例。完整固定种子十个计划、144个唯一父物理河段，批准读取合计16319可见湿列；生产湖未获批准。常见/罕见仍10个未分类，不宣称达到3:2；79组仍0/79。

同种子仅河流配置禁用湖和其它过程，十个无湖流水计划共16384湿列；V2全禁用配置十个干继承计划、零水路求解通过。关闭模块不以其它生成器偷偷补回。

临时兼容改写和运行时接口替身未进入生产源码。代码提交 `62f7de9833e3beef964a944d4c224133487af988` 的[Java25/NeoForge CI](https://github.com/NKVDS/GeoLab-Scientific-Terrain/actions/runs/37403819772)已成功：完整源码/测试编译、受影响合同、全模块/仅河流/全禁用入口和JAR打包全部通过，3分40秒。输出和artifact身份见[Java25证据](../implementation/evidence/2026-10-06-regional-water-java25.txt)。本次文档补记不改变这些已核验的源码。全量check、实际游戏、流体tick及独立科学校准未验证。

## 复核命令

在Java25且依赖可下载的环境中，Linux无需修改远端原有CRLF wrapper脚本：

```sh
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --no-daemon compileJava compileTestJava verifyRegionalTerrainAdmission verifyRegionalPublicationRouting verifyRegionalWaterContracts verifyNativeMetreLakeBatch verifyNativeMetreAncientIceBatch verifyMetreHydrology verifyRegionalAlpineNative verifyRegionalAlpineRiverOnly verifyRegionalAlpineDryV2 jar
```

Windows可用 `gradlew.bat` 执行相同任务。`verifyRegionalAlpineRiverOnly` 禁用湖并检查每个水体没有假湖父节点；`verifyRegionalAlpineDryV2` 全禁用可选模块并验证无水、无水路雕刻。全量 `check`、实际包加载/保存重开另做，不能因局部通过覆盖旧全球失败。

## 下一步

先核对CI及实际游戏浅水稳定性，然后补固体真实物理支持/跨窗口料源接收及湿床联合重算。本批没有把固体窗口问题冒称完成。随后共同脊形S05/S07、原版材质和主次配置页；世界比例与用户豁免保持各自层次。

本地独立源码快照仅用于差异；远端提交必须基于真实父树，保留仓库中未下载的历史和分发文件，不推送合成快照父提交。
