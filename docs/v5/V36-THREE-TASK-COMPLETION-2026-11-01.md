# 三项连续推进：v36 的 512 米低供料排水场景

> [!WARNING]
> **S1 历史原型归档（2026-11-13 作废）**：S1 现已冻结，请以 **[V5 总纲](README.md)** 为准。

2026-11-01，Asia/Shanghai。远端源码交付分支：
`codex/v5-plan-progress-20261101`；基线 `582893c`。用户授权本轮完成并将全部源码
改动提交远端。以下三项的**源码接线和可执行模型验证已完成**；正式Java25/
NeoForge、实际原生世界和客户端执行仍待完整环境，未构建或安装新试玩包。

## 1. 修复扩域排水并生成真实场景

新增规范模型 `v5-s1-inherited-drainage-constrained-expanded-snow-history-v36`。
[生成器](../../src/main/java/com/geolab/worldgen/v5/V5S1SceneGenerator.java)复用v30
已经有证据的纵剖下降余量约束，将它与既有岩性1/4m来源库存、四阶段演化及雪v3
组合。没有增加出口、放宽预算、移动材料带或在终态填平洼点。

旧33×33 v26在`29:16`的初始洼点仍保留为反例。新规范配方仅接受33×33角点、
32×32中心点、16m间距、基准1000m、雨量0.8m/年、1000年和东侧中央出口，
seed可编码；本轮固定seed73验证。纵剖缩放`0.4621776787267238`，峰降低
`0.43791593882720664m`；每个原下降见证边仍保留至少一半下降量，完整初态和
四阶段端点均能严格下坡排出，滞留水为零。

此扩大场景的**失稳事件和崩塌供料均为零**。它是低供料/排水负对照，不宣称
新增活跃源疤、崩塌或完整盆槛链。来源预算仍为256；不调强度制造正例。

| 实际固定输入结果 | 值 |
|---|---:|
| 求解节点 | 2,113 |
| 完整一米固体列 | 263,169（513²） |
| 雪事件单元 | 262,144（512²） |
| 有雪 / 裸地单元 | 133,491 / 128,653 |
| 雪work / 原上限 | 14,768,749 / 40,000,000 |
| 固体残差（m³） | 1.80535e-10 |
| 水残差（m³） | -2.83122e-7 |
| 归档配方 | 190 bytes |

## 2. 接通模型专属配方、边界和干态水绑定

`defaultRequestForModel`为v36返回512m规范配方，所有旧支持模型仍返回原17×17
配方。新建、fresh提交、restore及世界匹配均调用它，错配仍在重建/状态发布前
拒绝；v36的旧尺寸或修改基准高程配方不能进入C1或归档重建。

有限边界由实际短边减16m确定：旧模型240m不变，v36为496m，仍留原八米边缘
余量。可玩外延继续使用原v2约定。新增测试曾使用不属于原约定的0.25m接缝界限，
现按原有连续/整数高程差最多2m的门槛检查**整个2048列外缘**：实测最大连续差
`0.9595080973688255m`、整数差0，没有改变既有外延公式或模型身份。

[终态水边界](../../src/main/java/com/geolab/worldgen/v5/V5S1FinalWater.java)增加
精确干态证明：完整水文结果必须属于当前场景及最终几何，保留输入、新收据、
存储、导出和残差全部恰为零，且无湖、湿三角形、导出记录和雪液态收据，才可
省去原生水体量化。UNKNOWN、外来身份或有输入但全部导出的结果都不能省略。

这解决512²干域会被原生水量化100,000列上限提前拒绝的接入阻塞，**湿场景的
100,000列/2,000,000体素/12,000,000工作预算不变**，没有为扩域开放未知水体。

## 3. 加入双模式入口及专用保存重开验证

新opt-in预设：

- `geolab:scientific_region_terrain_playable_expanded_draining`
- `geolab:scientific_region_terrain_expanded_draining_finite`

生成身份、NBT白名单、高世界分类、配置编辑器、中英文名称、预设发现项及
客户端/专服精确模型和finite/playable校验全部接线。旧预设、默认选择、v17/
v26/v33/v35输出和归档黄金值保持不变。

[专用原生探针](../../src/materialsQa/java/com/geolab/qa/materials/V5S1ExpandedDrainingWorldProbe.java)
按实际512m坐标检查中心、外缘、积雪、裸地、出生点、边界和七个完整8192高度
柱，完整柱计数57,344次读取，另有高度图/边缘抽查；验证玩家式标记保存、
旧区块FULL/yPos=-128、未生成区域只在reopen访问，以及同包SHA和清单逐字节
一致。它独立于旧要求正崩塌源的探针，原有正例门槛没有放宽。

正式环境运行命令（每种模式用不同的新run id；不要复用已有fresh目录）：

```text
./gradlew --no-daemon verifyV5S1ExpandedDrainingScene verifyV5S1DryWaterBinding verifyV5S1WorldStorage -Pv5WorldExpandedDraining=true -Pv5WorldRun=v36-finite-20261101-a
./gradlew --no-daemon verifyV5S1WorldStorage -Pv5WorldExpandedDraining=true -Pv5WorldPlayable=true -Pv5WorldRun=v36-playable-20261101-a
```

Gradle将扩域fixture路由至专用事件探针，并拒绝与旧源层、悬谷、填积、雪或长飞
fixture混用。fresh/reopen要求精确模式、512m域、有限496m边界/可玩外延、零
崩塌、正雪/裸地、持久标记、七列清单和当前产品SHA。**这两条原生命令未执行**。

## 本轮证据与交接

[扩域专项](../../src/test/java/com/geolab/worldgen/v5/V5S1ExpandedDrainingSceneTest.java)
通过297,919项；[精确干态专项](../../src/test/java/com/geolab/worldgen/v5/V5S1DryWaterBindingTest.java)
通过13项。全套从空class目录编译59份真实源码，十二组全部通过，无stub，源码
运行期间未变；包括先前v35的71,071项和v34的41,633项。
最终静态检查还覆盖36份修改Java文件的语法、118个新增/修改文档链接、两种
新预设资源、中英文旧键保持及追加式预设发现项；8项只读取证工具测试通过。

```text
python3 tools/verify_v5_model.py
```

持久回执见[模型结果与源码SHA](evidence/v36-2026-11-01/numeric-results.json)。本机
原始回执为`work/v36-completion/verified/run-cbiseleq/results.json`；`work/`仅是
本地调查/编译缓存，已从Git排除，必要结论与可重跑入口均在源码和本记录中。

```text
scene a3cf00d45e443a3735d8f37659a36f807bbe4fcc6811279f77da95f80ba60d69
snow  b5e25f87fb95966c6264965e8d17a44e3fe6255eb5b1676761d7d0a943fc98ad
```

以上不等于游戏内创建/重开、Minecraft API类型检查、科学标定、客户端画面或
性能通过。未访问玩家存档、部署新JAR或解决此前无新日志的崩溃问题；完整内容
验收保持`0/79、0/6`。当前实际安装仍以历史`.40`交付记录为准。
