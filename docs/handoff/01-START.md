# 01 从零理解与启动 GeoLab

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

> 2026-10-06当前分支：区域水路V2与组合检查器已进入源码，先读[本批交接](HANDOFF_REGIONAL_ALPINE_WATER_2026-10-06.md)。本页旧电脑路径、启动和版本记录按日期保留。

> 2026-09-24：旧目标已暂停。本手册的启动步骤与既有范围仅作历史参考，不授权恢复实施。当前计划、改动及后续需求统一记录于[唯一总账](C:/Users/aaabb/Desktop/codex/MCmod-Scientific%20teaching%20geography%20system%20generation%20module/docs/implementation/STATUS_0.3.0.md)。

## 1. 我们在做什么

GeoLab 是 Minecraft Java 的世界生成模组。当前主题是高山高寒裸岩典型景观：允许震撼的极端形态，但不把喀斯特、活跃山谷冰川、熔岩管等无对应前提的系统混进来。原版方块、自然地表生物仅山羊、水生自然生成列表为空，是产品约束；不是对现实所有高山生态的断言。

范围：综合景观 + 五类独立配置，每类四个主状态，共二十种。地下以细渗漏路径、局部块石空隙和坍塌汇流为主，不是无限大型洞穴网。

## 2. 必备词汇

| 词 | 在本项目中的意思 |
| --- | --- |
| MC / Minecraft | 游戏本体，当前 26.2 |
| NeoForge | 把模组加载进 MC 的加载器/开发 API；不是游戏本体 |
| JDK / Java 25 | 编译并运行本版模组的 Java 工具链；JRE 只有运行能力，不一定有 `javac` |
| Gradle Wrapper | 项目自带 `gradlew.bat`，调用固定构建工具，不必先装全局 Gradle |
| JAR | 模组分发文件；放在游戏实例的 mods 目录中 |
| biome / 生物群系 | 注册的数据对象，控制气候、外观、生成列表等；不等于任意地貌区域 |
| profile | 参数/景观配置标识，不是一个新游戏模式；2026-09-21源码界面仅综合配置可选，另五个标识保留作旧配置兼容及内部验证 |
| chunk / 区块 | 水平方向 16×16 格的游戏生成单位 |
| Region / 区域 | 我们 768×768 格的计划单位，包含 48×48 个区块；与区块不同 |
| density / 密度 | 判断一个位置应是实体还是空隙的标量；本项目通常正值实体、负值空隙 |
| Event / 事件 | 一条有父因果引用的不可变生成记录；不是每秒执行的灾害脚本 |
| 潜变量 | 区域抬升、切割、破碎、沉积等归一化控制量，不是真实物理单位 |
| seed / 种子 | 决定生成的可复现输入；当前还会从种子绑定噪声采样提取指纹 |
| feature | 基础实体生成后运行的方块放置过程，本项目负责填水、冰、表面材料等 |
| codec | 将 JSON 数据读成 Java 对象的序列化规则，名字必须与 JSON 匹配 |

## 3. 不要弄错工作区

在 PowerShell 中：

```powershell
$Root = 'C:\Users\aaabb\Desktop\codex\MCmod-Scientific teaching geography system generation module'
Set-Location -LiteralPath $Root
Get-Content .\gradle.properties
git rev-parse --show-toplevel
git status --short -- .
```

2026-09-11 实际 Git 根是 `C:\Users\aaabb\Desktop\codex`。本项目没有独立 `.git`；同层还有无关项目。**禁止无范围提交、重置、清理父仓库。**接手前保存明确的变更清单，按具体文件操作。

目录分工：

- `src/main/java`：真正随 JAR 分发的代码。
- `src/main/resources`：biome、noise settings、preset、语言等 JSON。
- `src/test/java`：可执行测试和测试辅助工具，不随模组主包发布。
- `tools`：脚本；部分硬编码本机目录或历史测试世界名。
- `docs`：当前手册与历史记录。
- `build`：编译缓存、JAR、测试日志；不是长期唯一证据仓库。
- `dist`：发布产物，**不要覆盖既有包**。
- `run*`：不同测试实例及存档，可能很大；不得因为是测试目录就直接删除。
- `run-packaged-verification`：测试实际 JAR 的本机服务器；不同于开发类目录运行。
- `run-packaged-client` / `run-regional-client`：两个独立测试客户端；不等于 PCL2 用户实例。

## 4. 环境检查

版本依据：`gradle.properties`、`build.gradle`、`gradle/wrapper/gradle-wrapper.properties`。当前 Java 25，Gradle 9.2.1，ModDevGradle 2.0.146，NeoForge 26.2.0.76。

```powershell
$Java25 = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.2.10-hotspot'
& "$Java25\bin\java.exe" -version
& "$Java25\bin\javac.exe" -version
.\gradlew.bat --version
```

第一次运行 Gradle 可能下载依赖；第一次启动客户端还会准备游戏资源，需要网络与磁盘空间。不要把资源下载等待当成服务器卡死。

本机另有 Java 21 运行时，开发任务 `downloadAssets` 曾要求它：

```powershell
$Java21 = 'C:\Users\aaabb\AppData\Roaming\.minecraft\runtime\java-runtime-delta'
$JavaPaths = "-Porg.gradle.java.installations.paths=$Java21,$Java25"
Test-Path "$Java21\bin\java.exe"
```

Java 21 不是本模组运行版本；不能为了资源任务把模组目标从 25 降到 21。换电脑先检查路径，不复制本机绝对路径当通用配置。命令被沙箱拒绝时申请对该构建的权限，不换工具绕过。

## 5. 最小可验证启动路线

先跑纯算法，不开启游戏：

```powershell
& .\tools\test-regions.ps1
& .\tools\test-seepage.ps1
.\gradlew.bat --no-daemon --no-problems-report build
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
```

两份 PowerShell 脚本使用硬编码 Java 25 路径；`test-regions.ps1` 有 PATH 回退，`test-seepage.ps1` 没有。迁移前检查。成功输出包括 `REGION_TEST_OK`、`GEOMETRY_TEST_OK`、`HYDROLOGY_TEST_OK`、`SEEPAGE_NETWORK_TEST_OK`；只是编译出 JAR 不等于这四套测试都运行了。

JAR 默认输出 `build\libs\geolab-0.2.0.jar`。若修改了 `mod_version`，文件名随之变化。

查看游戏（会打开桌面窗口，先确认用户允许）：

```powershell
.\gradlew.bat --no-daemon --no-problems-report $JavaPaths runRegionalClient
```

该任务使用 `run-regional-client`、加载开发类；**不证明最终 JAR 可加载**。首次界面提示、世界选择、创造模式、科学区域入口都需要实际确认。

历史游玩入口：单人 → 新世界 → 建议创造并允许命令 → 世界 → 科学的区域地形 → 自定义。2026-09-21起界面仅保留综合配置按钮，旧五项只作内部兼容，不再是“六选一”。旧区块不会重生成，换参数/代码后新建世界。不要替换用户正在运行的实例再期待热更新。

## 6. 第一次读源码的顺序

1. `GeoLab.java` 看注册了哪些类型。
2. `GeoLabClient.java`、`GeoLabClientEvents.java`、`ScientificTerrainPresetScreen.java` 看按钮怎样选 generator。
3. `scientific_region_terrain.json` 与 `typical_landscape.json` 看数据入口。
4. `HornPeakDensityFunction.compute/mapChildren` 看种子和密度入口。
5. `AlpineRegionPlanner.candidate/validate` 看区域决策。
6. `AlpineTerrain.hostColumn/column` 看事件怎样落地。
7. `SeepageNetwork.compile` 看地下连接。
8. `AlpineSurfaceFeature.place` 看水与表面方块。
9. 四个测试类，再看 `AlpineRuntimeAudit`。

不必先掌握所有 MC API；先能回答“这个字段在哪生成、谁读它、哪个测试覆盖它”，就能开始有边界地维护。
