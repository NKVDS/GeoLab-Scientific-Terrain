# playtest.6 游戏内原生生成选项

> [!NOTE]
> **历史审查归档（2026-11-13 标注）**：本文为 V4/CSG 时期的记录，仅供回溯参考。现行权威入口见 **[V5 总纲](../v5/README.md)**。

整理开始2026-10-07 15:13:36 +08:00，用户要求见FB-0012。仅解决加速路径的游戏内选择/持久化与兼容入口，不改变地形模型或将实验宣称正式通过。

## 实现边界

- `HornPeakDensityFunction`可选boolean codec字段`experimental_native_fill`，旧字段缺失为empty，旧构造输出不变；`mapChildren`保存三态。独立于profile/fingerprint，避免影响依赖这些指纹的地形规划。
- `ScientificTerrainSelectionModel`草稿保存执行选择，副本/取消互不修改。配置页只在区域自然路线允许勾选；旧V3/V4不能套用。确认地形方案将明确true/false写入所有Horn配置，恢复配置页读取已保存的选择。
- 世界显式true/false优先于JVM参数，empty保留旧世界和QA行为。用户不再需要改启动器。旧QA显式请求不支持配置仍严格拒绝；游戏内选择不支持能力/存储边界/混合路由时在写入前走标准引擎。批准/写租约/实际核验不能被fallback吞掉。
- 英/中文复选框预留box+4px，行数由真实控件高度决定，模块分页和footer分离。小窗口源码复核不等于游戏UI点击/渲染验证。

## 回归

首次Gradle执行被既有`stageMaterialsSectionCandidate`执行时调用`file`与configuration-cache不兼容阻止。后续显式`--no-configuration-cache`，未改用户或全局Gradle配置。

第一次集中回归成功：选择模型105断言，原生模型12379；新实际codec/dispatch/mapping117，实际单值存储1133838、WG高度图/存储2215936、实际NOISE2097664、岩石注册/恢复4316、地质核验48、surface规则13、section codec8201。UI微调后最终产品再跑引擎门槛和完整链路，实际数据另追加。

独立审查发现包裹Horn的final density可能漏读世界选择；修正为遍历final/preliminary两树，三态一致才选择，混合显式/缺失或冲突在写入前回退。新增包装节点检查最初放纯模型测试触发`Not bootstrapped`；迁入已启动引擎的QA后，曾因与产品共用`com.geolab.worldgen`包触发`ResolutionException`。最终按现有探针的独立`com.geolab.qa.materials`包和反射访问方式修正，两次失败都未发布产品。

最终引擎117个codec/映射检查和8个wrapped/冲突/JVM优先级检查通过，原百万级回归保持通过。产品1553类、64JSON与当前编译结果逐字节一致，无QA类；44个岩石资源/8岩石/10贴图检查通过，`git diff --check`无诊断。UI仅只读源布局检查：320×240及426×240的已配中英文字一行，materials Y72-89、native Y95-112、模块Y120-140、分页Y174-194、状态Y199-208、底部按钮Y212-232，无重叠。没有实际渲染或点击，未验证所有自定义字体和更小窗口。

两个独立研究报告已交回并由主代理回读。原JFR栈显示`LinearPalette.valueFor/ZeroBitStorage.unpack`来自后台NBT保存，网络write不走pack；主代理直接读取本地26.2 `PalettedContainer.pack/reencodeContents`再次确认零位存储仍分配与展开全部编号。冷规划memo与光照/客户端建议仍未实现，未拿估算当新性能。

## 最终完整链路

最终JAR SHA-256 `0f014cf32dbfa3725052fa3dda1cbe662eeaded665b837843a3b9d01cbf2cdea`，同包两个独立新世界，seed73、默认模块、材料v3、6GiB、view32/simulation10、JFR。终点FULL+光照正确+可发送，128新目标含邻区依赖；无客户端/玩家/完整32半径。

| run | 保存选择 / 旧JVM | 完整耗时 | 目标/秒 | tick P95 / max |
| --- | --- | ---: | ---: | ---: |
| ui-v3-native-20261007-b | true / false | 3769.396 ms | 33.957695 | 52.4955 / 125.712 ms |
| ui-v3-off-20261007-b | false / true | 25769.5346 ms | 4.967106 | 1.253 / 116.8403 ms |

两模式日志分别`SCIENTIFIC_NATIVE_FILL_APPLIED`和`SCIENTIFIC_NATIVE_FILL_DISABLED`且`source=world_setting`；QA核对RandomState映射的全部Horn保留选择。两模式128/128最终方块+四高度图hash和岩石计数与冻结`.5`材料v3基线相同。实际石英岩36951808、片岩44567467；其余六种此测试位置未出现，注册/恢复探针覆盖八种。

mod加载至目标计时开始：开启52.1179秒、关闭71.4168秒，包含正常规划/出生点/首次保存，非GUI创建按钮准确计时，不能通过60秒真实创建门槛。开启路径理论暖区线性外推约34/s、关闭约5/s；前提是区域准备/负载/地史/依赖比例不变，无客户端瓶颈。非理论硬上限或持续飞行保证；`.5`到`.6`小差值未归因为UI改动提速。

开启JFR499执行样本，NOISE57、FEATURES30、LIGHT26、区域采样23、other363；LinearPalette.valueFor62、ZeroBitStorage.unpack39仍明显。统计采样不等于精确CPU时间。完整JSON、JFR摘要和引擎日志随冻结包附带；完整JFR及隔离世界保留原trial目录。先前a试验属于修复前二进制，保留历史，不用来代替最终b证据。

原生仍默认off，UI操作/真实完整存档重开未验；两试验正常保存完成不等于重开通过。200-250与山体/格网沟/水流目标未通过，旧用户拒绝结论不变。

## 下一优先级

1. P0实时：真实zero-bit singleton的保存`pack`恒定成本路径；本地引擎仍展开4096个编号。必须按block/biome/流体/AIR/mixed、锁、编辑、NBT差分验证。网络write不走pack，不能冒充网络提升。先单因素验证，不能混合改线程/延迟保存归因。
2. P0冷规划：同不可变environment/整数坐标的domain-private精确tile memo，先计数、原始bit差分和byte准入，不删除任何survey或批准。20%冷CPU改善只是实验继续阈值；与第一项并行取证，性能试验分别运行。
3. P0端到端：扩大原生兼容、存档保存重开、光照/发送/客户端mesh与滑窗欠账取证。33到200仍约需6倍整体提升，不乘小阶段倍率。
4. P1外观/水文：山体多尺度起伏、直线D4格网沟、真实流体运行交接。八种岩石不能替代这些修复。

独立研究见`COLD_PLANNING_NEXT_2026-10-07.md`和`SPEED_NEXT_RESEARCH_2026-10-07.md`；主代理复核后选择可证伪实验，不把建议当已实现或已获速度。
