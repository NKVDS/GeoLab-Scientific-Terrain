# v35 岩性分区来源层与背风雪场景接线

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

2026-11-01（Asia/Shanghai）。状态：**模型、归档真实重建和一米映射通过；有限/
可玩预设与创建、保存、重开路径已完成源码接线。原生世界验证待执行，未打包部署。**
本轮补齐 [v34 数值实验](HETEROGENEOUS-FAILURE-LAYER-2026-11-01.md)的可用场景
缺口，遵循 [06 的场景交付原则](06-DELIVERY-AND-ACCEPTANCE.md)，没有继续叠加
512 m 扩域实验。旧扩域闭塞仍是后续独立问题。

## 生成与存档身份

新模型：`v5-s1-inherited-heterogeneous-source-sheltered-snow-history-v35`。
[生成入口](../../src/main/java/com/geolab/worldgen/v5/V5S1SceneGenerator.java)保留 v34
的初始几何、花岗岩1 m/砂岩4 m固定来源层底及全部四阶段固体演化，在该历史和
最终连续场上重新运行已有雪 v3。新历史/最终场/雪指纹相互绑定，没有复制 v33
的旧雪场。现有 v33 使用同一个雪生成辅助流程，旧指纹与归档黄金值不变。

1/4 m 仍是未校准的继承来源库存，不是已求解的风化/断裂层，也未添加冰川、冻融
或雪荷载失稳机制。v34 及均匀厚度/弱带反向对照仍不可归档；v35 的规范入口只允许
岩性分区库存。身份白名单表示可精确编码和重建，不等于原生运行或科学验收。

两种 opt-in 预设：

| 模式 | 预设 | generation identity |
|---|---|---|
| 可玩外延 | `geolab:scientific_region_terrain_playable_heterogeneous_snow` | `playable/<v35-model>/v5-s1-provisional-analytic-continuation-v2` |
| 有限剖面 | `geolab:scientific_region_terrain_heterogeneous_snow_finite` | `finite/<v35-model>` |

两份资源、中英文名称、配置页编辑器、预设发现项、`TallWorldSpec`、NBT 白名单与
生成器身份已接通。可玩生成器有显式 v35 分支，不会回落到 v17 stamp。客户端及
专服创建门禁都核对所选预设对应的精确模型与 finite/playable 模式，拒绝数据包
或配置造成的错配。默认预设、已有模型和旧世界配方未被替换。

## 实际模型结果

固定 default seed73、17×17角点/16×16中心点、16 m求解间距、256 m有限域：

- 四阶段初终节点、全部固体/水 transfer、预算与 v34 精确相同；失稳释放量
  `16,747.53790631378 m³`，事件资源上限仍为256。
- 65,536个雪事件单元中34,492列有雪、31,044列裸地；相对v33有24,968个雪单元
  变化。雪在新最终场重新计算，有限库存和独立雪账闭合。
- 现代水文 `COMPLETE`；当前冷事件没有液态新输入，量化结果是身份绑定的零水计划。
  这不开放暖事件、湖泊或未知边界。
- 191 bytes的归档真实重建后场景、历史、最终场、雪及全部一米列一致；错误模型、
  hash、旧雪、错误forcing与实际重建中的取消均有拒绝/重试控制。

| 有限域 `(120,136)` / 世界 `(-8,8)` | v33 | v35 |
|---|---:|---:|
| 连续基岩高程（m） | 1025.776274 | 1029.757720 |
| 一米岩顶Y | 1025 | 1029 |
| 连续地表高程（m） | 1045.169863 | 1042.711059 |
| 一米地表Y | 1045 | 1042 |
| 雪层 | 0 | 0 |

这里是地形/地层对照点，基岩顶仍有松散物覆盖，不将其称为裸露源疤。
实际安装新包后才可使用观察位置；当前没有安装后的传送点验证。

本次指纹：

```text
scene 7201a6c69dd954c6ccd19868d4174125261997df44358cb73c6f7876dc90699a
snow  38b2c5e3646725590bd2c728fb10b8c532cf19f9c1d121ac46cf06f7618c4cdc
failure-model 030e841794d0b0d3dc557de6eb886eb108e14e0fb31aee789aec79823105adc0
```

## 已执行与待执行的验证

[v35专项](../../src/test/java/com/geolab/worldgen/v5/V5S1HeterogeneousSnowSceneTest.java)
实际通过 **71,071项**，包括逐源暖期预扣账、全部阶段严格下坡排水、C1/C2的
66,049个完整一米固体列、雪/水绑定、归档重建、独立副本、拒收和取消重试。
[模型运行器](../../tools/verify_v5_model.py)从空class目录编译57份真实源码，
十组测试全部通过，无stub，运行期间源码未变；v17/v26/v33旧归档黄金值和
v33/雪指纹保持一致。

```text
python3 tools/verify_v5_model.py --work-dir work/v35-integration/reproduce
```

本次完整回执：`work/v35-integration/final/run-g1wubf4m/results.json`。
Gradle新增 `verifyV5S1HeterogeneousSnowScene`，已接入 `check`。
累计30份修改Java源码通过语法解析；两份新预设除模型身份外与对应v33资源一致，
两份语言文件的旧键/值不变，普通预设发现项只追加新可玩模式。独立静态复核未发现
阻塞问题；这些资源/语法结果不包含Minecraft类型检查。

[原生专项](../../src/materialsQa/java/com/geolab/qa/materials/V5S1HeterogeneousSnowWorldProbe.java)
已接入实际 `V5S1WorldProbe`：准备检查固定地形点及相邻五列剖面、动态积雪/裸地
对照，共7个完整8192高度列，预期57,344次实际方块读取；与世界元数据、场景、
雪及generation identity共同核对。reopen在请求区块前读取Anvil的FULL状态及
`yPos=-128`，防止重新生成冒充持久化；fresh/reopen清单必须逐字节相同。

正式环境可执行下列隔离测试；每次使用新的run id，既有fresh世界会被拒绝，
两个阶段继续校验相同的产品及QA包SHA：

```text
./gradlew --no-daemon verifyV5S1HeterogeneousSnowScene verifyV5S1ProductionAdmission verifyV5S1WorldStorage -Pv5WorldPlayable=true -Pv5WorldHeterogeneousSnow=true -Pv5WorldRun=v35-source-snow-20261101-a
```

属性要求独占可玩fixture，不可与旧 finite-bedrock/hanging/fill/sheltered-snow
fixture混用。新回执要求精确v35身份、米级基岩差、整数岩顶差、正雪/裸地对照、
7列/57,344次读数、当前清单SHA；reopen还核对所有专项回执值及清单字节一致。

本环境仍只有Java21且缺正式NeoForge依赖；**上述Gradle、Mixin/Codec类型检查、
实际原生fresh/save/reopen及客户端未执行**。新增预设准入正反例与两种创建门禁
完成静态复核，不能写成实际创建通过。没有构建/安装`.41`、访问玩家存档、提交
或推送；历史`.40`不是本轮运行证据。完整内容验收仍为 `0/79、0/6`。
