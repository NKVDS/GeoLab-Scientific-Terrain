# V4 区域组织首批代码 — 2026-10-01

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

用户授权：先记录Y=-1024海平面方案、推送此前未推送的共同环境，再推进区域组织，完成后直接推送并报告实际改动。前批共同环境与决策已推送到main：`e76a19bf6be156da18487c6a21ebf9a3b9e99df3`。本批在该提交之上继续；版本、JAR和部署不变。

## 实际代码改动

| 改动 | 新行为 |
| --- | --- |
| 共同基准与V4噪声资源 | `Reference.scientific()`、引用校验和科学8192配置的`sea_level`采用Y=-1024；高度、气温递减和搜索带沿相对海拔换算。自然世界Y仍为-1500..4000，对应海拔-476..5024米。共同身份版本升为v2，拒绝旧Y=0共同引用。 |
| `MetreRegionalOrganisation` | 新增不可变区域组织入口：同一连续控制场→控制单元范围→局部工作窗口→实际逐米调查/宿主冻结/流域编译。调用者明确供应区域与控制场，没有新增全域自动地貌省生成器。 |
| 宏观高度调查 | 计算分段双线性宿主在请求支持内的真实高度范围，包含内部控制格点和切边；不只检查大窗口四角，避免漏掉窗口内部高峰。控制格点间距与实际地貌米尺度分开。 |
| 局部工作窗口 | 世界坐标原点固定网格，负坐标使用向下整除；请求边缘只裁工作支持。完整覆盖、无重复逐列所有权；窗口不是地貌数量、空间角色、分水岭或资源库存。 |
| 高度筛选 | 宏观范围与海拔带相交仅表示可能需要调查。`survey`继续逐米取证；预算不足返回UNKNOWN，不从宏观筛选直接宣称存在角峰/冰斗/谷地。 |
| 跨窗口逐米发现 | `discoverRegionalTopographic`按有界工作块读取同一完整区域样本和外部一米halo，然后在整个域解D8与平坦区。内部工作边不引入边界UNKNOWN，不把独立窗口的出口拼成假流域。 |
| 区域调查上限 | 显式区域入口最多4,194,304个样本，包含halo；现有局部入口仍限制262,144。区域入口保持一米采样，没有把米格缩成粗格来扩大流域。 |
| 现有V4接续 | `Frozen.hostPatch`给直接宿主过程提供区域组织依赖。区域发现结果经`Drainage.compile`进入既有真实mask谷网；`withGrades/withSections/withMorphology`和后续stage保留区域来源，可继续走已有山地、冰斗、峰脊、物料和空间候选管线。 |
| 生成事件图 | 增加`REGIONAL_ORGANISATION`和`REGIONAL_DRAINAGE`。只有组织结果实际冻结、区域D8发现实际成功后才追加；谷网继承同一组织及实际发现指纹。 |
| 本地验证入口 | 增加Gradle任务`verifyNativeMetreRegionalOrganisation`和对应纯Java测试；前批共同环境用例适配新海拔换算。 |

没有改变独立V3/旧原型的坐标，也没有降低项目Java25目标。共同环境测试的大部分山地夹具明确保留原世界Y以继续验证同一几何；低地用例改为世界Y=-824/海拔200米，避免把世界Y=200误称为海拔200。

## 实际使用路径

1. 使用`MetreRegionalEnvironment.freeze`供应明确的共同构造、岩性代理、古冰和当前气候控制场。控制高度单位是海拔米数。
2. 调用`MetreRegionalOrganisation.freeze(common,domain,settings)`。域必须具有完整真实外部halo；窗口和控制场样本预算独立有界。
3. 宏观筛选后可用`survey(window,band,maximumColumns)`逐米核对，或用`hostPatch`接已有直接宿主峰脊/未来干过程。
4. 需要流域时，`discoverTopographic(budget)`在全请求域解析拓扑，而不是在每个窗口单独认定流域；成功后`Drainage.compile(id,outletId,settings)`消费实际不规则mask和真实短出口。
5. 谷网形态变体及现有后续编译器照常接续；必须在完整mask支持内stage，不能用其包围矩形填入排除区。物料仍需独立实际供料；水仍需独立预算。

当前事件依赖为：共同字段/宿主→区域组织→区域逐米发现→实际mask流域→谷地→可选后续地貌。直接宿主路线为共同字段/宿主→区域组织→局部HOST→已有干过程。失败没有区域发现节点，也没有不存在的后续执行节点。

## 验证结果与边界

- 65个纯Java输入在临时Java17兼容副本编译，8个既有文件只替换Java21+集合API，产品源码目标不改。16组纯逻辑回归通过：新增区域组织及前批共同环境、峰脊、碎屑、山地、mask、接入、谷原型、流域编译/发现、空间批准、列源、目录、峰鞍拓扑、冻结片和水文。
- 最终加强后的区域用例另做定向回归通过：1001×1001米内部支持加一米halo，实际读取1,006,009个样本，提取363,618个唯一一平方米列，实际出口为(0,-304)。这是合成地形的闭合D8子流域，不是1001×1001区域整体成为流域，也不是现实完整水系或实体游戏区块。
- 小区域更换3米/7米工作窗口，实际mask、出口及发现指纹保持一致；路由真实跨越工作边，面积逐列只记一次。外部平坦区不闭合、预算不足、缺halo、错支持和旧基准均拒绝。
- 前批共同环境完整峰脊—碎屑—目录—批准链在新基准下仍通过，实际合成DAG仍为31节点；区域谷网另含新增组织/发现节点。
- 7个本批原始Java文件语法解析通过，`type_resolution=false`；V4 JSON的sea_level、高度8192与min_y=-2048核对通过。

**实现边界**：区域D8仍在内存保留完整数组，分工作块读取不等于磁盘流式无限地图；预算最高约两千米见方，并不能宣称几十千米山系已逐米闭合。外部未观测来水与平坦区继续UNKNOWN，不补高程、补水、补库存或制造边界许可。这里只提取一份最大受支持地形子流域，没有完成全域多流域编排、所有共同环境变体或自动79组提案。完整生产`PlanSource`仍未安装，科学新世界仍阻断，79组游戏勾选不变。海洋深度分层是已批准设计，尚未实现海洋地貌生成。

用户本地Java25/NeoForge接续命令：

```powershell
.\gradlew.bat compileJava compileTestJava verifyNativeMetreRegionalOrganisation verifyNativeMetreRegionalEnvironment verifyNativeMetrePeakRidgeBatch verifyNativeMetreDebrisBatch verifyNativeMetreMountainBatch verifyMetreCatchmentDiscovery verifyMetreCatchmentMaskedCompiler --no-daemon --no-problems-report
```

新任务输出`build/metre-region/organisation-witness.txt`，包含合成区域窗口、实际跨窗口边和谷地DAG。云端未运行完整Java25/NeoForge构建、游戏或JAR打包，不能把纯Java回归当作这些证据。
