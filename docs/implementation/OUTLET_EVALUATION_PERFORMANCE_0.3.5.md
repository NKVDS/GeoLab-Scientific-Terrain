# 0.3.5 出流纵剖求值：有证据的等值优化

> [!CAUTION]
> **V3/V4 历史实施归档（2026-11-13 作废标注）**：本文记录 V5 重写前的历史方案，所有执行指令均已废止。现行主线见 **[V5 总纲](../v5/README.md)**。

日期：2026-09-13。开发源码，未打包/部署，不代表整世界生成速度或客户端体验验收。

## 测量对象与边界

Gradle回归16260中的两个Java进程由命令行身份核对，均为本项目测试，不是玩家游戏。只读线程栈：

- `build/material-exposure-49080-threads-r1.log`：ScientificMoraineObservationTest，main RUNNABLE，采样时CPU698218.75ms/elapsed728.85s；在supportedSource→glacialBed→retainedRockHost链路。
- `build/material-exposure-38716-threads-r1.log`：ShortOutletRegressionTest，main RUNNABLE，采样时CPU723640.62ms/elapsed755.64s；在infillCandidate→TalusRouting→宿主地形链路。

不能凭这两次快照推断热点比例、整段无死锁或客户端速度。

有效JFR为`build/material-moraine-r2.jfr`，身份事件明确javaArguments=ScientificMoraineObservationTest、PID49080。开始2026-09-13 18:11:58本地时间，持续60秒，5619个ExecutionSample。`build/material-moraine-hot-methods-r2.log`显示：

| 叶端执行方法 | 样本数 | 该段采样占比 |
| --- | ---: | ---: |
| DrainageGeometry.Path.nearest | 1452 | 25.84% |
| ScientificTerrainV3.retainedRockHost | 751 | 13.37% |
| Outlet.longitudinalHeight | 746 | 13.28% |
| ValleyLongProfile.Grade.fraction | 117 | 2.08% |

这是该测试片段的执行采样分布，不是所有种子/整服耗时百分比；并未证明新增MaterialExposure排序是热点。路径最近点仍待优化，本轮不同时改变它。

首轮JFR命令对空格路径解析错误，两份记录撞到父目录同一临时文件。停止记录的补救命令执行时记录已自动结束，不能谎称成功停止。已将撞名记录按SHA-256归档到`build/material-jfr-path-error-salvage-r1.jfr`，核对创建时间和复制哈希后获批删除本轮误建的单个外部文件。该记录及`material-jfr-hot-methods-r1.log`不作为性能证据；有效r2重新采集，并核对了完整正确路径和JVM身份。没有停止Java/游戏或更改存档。

## 只移除无用计算，不改变地形选择

原Outlet.value对带Grade的出流逐一计算24个线段的纵剖高度和横剖，但其选择条件仅是最小distance，与这些高度无关。

现实现保留全部24段几何、原Math.hypot结果、严格小于比较和首段优先的相等距离规则。先确定获选的distance/along，再只计算一次最终高度。没有改为平方距离比较，也没有减少线段数、降低精度、改变随机流或采用近似地形。

无Grade出流确实以高度取包络最小值，仍计算所有8段，不能错误套用同一裁剪。短于一格的既有出流分支不变。严格深切适用性校验不变。

## 已取得证据

独立输出目录`build/outlet-evaluation-r1`避免争写仍运行的Gradle类目录。`build/outlet-evaluation-r1.log`退出0：

- `OutletEvaluationTest`：216条出流、38448点，对照冻结的旧公式，Double位模式全部相同。含0/0.711295306974/1左右浮点边界、不同长度/方向/近世界边界坐标、无Grade/台阶/悬谷Grade、端点/曲线站点及随机侧向位置。
- 独立材料露出单元再次33检查通过。
- 仅带Grade长流的局部微基准：16020点，多轮预热、交替先后和7次中位数；每轮4遍，旧35.705ms、新24.329ms，局部比率1.468。**不是整世界生成加速1.468倍，也不能替代实际JAR回归。**不以计时阈值决定测试成败。

Gradle注册`verifyOutletEvaluation`进入check/test。最新完整check会话47584正在运行，日志`build/full-check-035-material-exposure-r2.log`，没有提前打JAR或部署。
