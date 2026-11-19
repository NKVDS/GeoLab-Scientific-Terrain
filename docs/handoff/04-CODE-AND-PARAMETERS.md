# 04 源码地图与参数手册

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

工程根：`C:\Users\aaabb\Desktop\codex\MCmod-Scientific teaching geography system generation module`。以下为相对此根的文件标识，供编辑器搜索；命令中用 `$Root` 拼成绝对路径。

## 1. 文件职责

| 文件标识 | 关键符号 | 用途 |
| --- | --- | --- |
| src/main/java/com/geolab/GeoLab.java | 构造器、registerDensityFunctions | 注册 density/feature，诊断开关 |
| src/main/java/com/geolab/GeoLabClient.java | 客户端入口 | 不让专服误加载 GUI |
| src/main/java/com/geolab/client/GeoLabClientEvents.java | registerPresetEditor | 世界类型配置编辑器 |
| src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java | PROFILES、init、applyProfile、extractRenderState | 六按钮、选择状态、布局、替换 generator |
| src/main/java/com/geolab/worldgen/HornPeakDensityFunction.java | MAP_CODEC、mapChildren、column、continuousAlpineHeight | JSON/种子/基础地形/列缓存 |
| src/main/java/com/geolab/worldgen/AlpineRegionPlanner.java | candidate、choose、validate、repair、Frame、isExtreme | 区域选择、事件关系、配额 |
| src/main/java/com/geolab/worldgen/AlpineTerrain.java | hostColumn、column、network、Column.density | 地表、空隙、水网合成 |
| src/main/java/com/geolab/worldgen/SeepageNetwork.java | compile、search、refine、stitch、collapse、proposeExposure | 细水路、交叉、扩大、出露 |
| src/main/java/com/geolab/worldgen/AlpineSurfaceFeature.java | place | 实际填水/冰/表面材料 |
| src/main/java/com/geolab/worldgen/AlpineRuntimeAudit.java | onStarted、onTick、auditLevel、checkRoute、summarizeFill | 显式启用的测试世界诊断 |
| src/main/resources/data/geolab/worldgen | 各 JSON 子目录 | biome、noise settings、preset、feature |
| src/main/resources/assets/geolab/lang | zh_cn、en_us | 玩家可见名称，不决定地形 |
| src/main/templates/META-INF/neoforge.mods.toml | 元数据模板 | 版本、依赖、描述 |
| build.gradle、gradle.properties | runs、check、version、Java | 构建/运行 |

查字段消费者，不只看声明：

```powershell
Get-ChildItem "$Root\src\main\java" -Recurse -Filter '*.java' |
    Select-String -Pattern 'jointing|profile\(|SEEPAGE_LINK|blendedUplift'
```

## 2. 入口对应关系

| 选择 | profile / settings | 固定 biome |
| --- | --- | --- |
| 综合 | typical_landscape | alpine_bare_rock |
| 角峰 | horn_peak | horn_peak_alpine |
| U 形谷 | u_valley | u_valley_alpine |
| 岩屑 | talus_rock_glacier | talus_rock_glacier |
| 刃脊 | ridge_labyrinth | ridge_labyrinth |
| 冰斗湖 | cirque_lake | cirque_lake |

命名空间均为 geolab。`data/minecraft/tags/worldgen/world_preset/normal.json` 将 `geolab:scientific_region_terrain` 加到正常世界类型列表。
科学 preset 的 Overworld 使用 minecraft:noise、固定 alpine_bare_rock biome、typical_landscape settings；Nether/End 保持原版。

**遗留危险入口：**world_preset/horn_peaks.json 使用原版 minecraft:meadow 和 geolab:horn_peaks。仍存在但不在当前正常标签/六按钮中，没有自定义 biome 的水 feature 和生物限制保障。不要把复数 horn_peaks 当成单数 horn_peak 同义词。

## 3. 当前 final_density 参数

| settings 文件名 | profile | cell_size | base_height | peak_height | cirque_count | variation |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| typical_landscape | typical_landscape | 300 | 64 | 235 | 4 | .85 |
| horn_peak | horn_peak | 210 | 72 | 240 | 4 | 1 |
| u_valley | u_valley | 300 | 64 | 225 | 4 | .9 |
| talus_rock_glacier | talus_rock_glacier | 220 | 66 | 210 | 3 | 1 |
| ridge_labyrinth | ridge_labyrinth | 190 | 68 | 225 | 3 | 1 |
| cirque_lake | cirque_lake | 260 | 58 | 215 | 4 | .9 |
| horn_peaks（遗留） | typical_landscape | 260 | 70 | 240 | 4 | 1 |

共同 type=geolab:horn_peak_height，regional_seed=geolab:regional_seed。对应 noise firstOctave=−5、amplitudes=[1,.5,.25]。

### 名字容易误导

- **cell_size 不是 REGION_SIZE**，主要参与基础盆地尺度 `max(220,cellSize*(1.15-.05*cirqueCount))`。
- **cirque_count 不是区域实际冰斗或湖数**，仅参与上述表达式。实际湖数独立抽 2–4。
- peak_height 是基础场 relief/clamp 参数，不是事件后最终峰高。最终高于 280 另做 `280+28*tanh((h-280)/28)` 软限制。
- variation 控基础峰冠/粗糙修正，不是事件随机性总开关。
- sea_level=−54 不是高山湖面。
- jointing 当前未消费，改它不会增强水路。

构造器夹值：cellSize≥96、baseHeight≥40、peakHeight≥base+16、cirqueCount∈3..6、variation∈0..1。输入越界可能被悄悄夹住。

**两处密度必须同步：**JSON 中 final_density 与 preliminary_surface_level.density 都存了自定义密度对象；改 profile、高度、种子引用时同步，避免预估与实际地表不一致。

## 4. 外观与生成列表

六个自定义 biome 当前一致：

| 属性 | 值 |
| --- | --- |
| sky_color | #94B3D4 |
| fog_color | #BACAD8 |
| fog_start_distance / fog_end_distance | 192 / 768 |
| sky_fog_end_distance | 768 |
| water_fog_color | #071B32 |
| water_fog_start_distance / end_distance | −4 / 48 |
| effects.water_color | #123B68 |
| temperature / downfall | −.7 / .9 |
| features[10] | geolab:alpine_surface |
| carvers | 空 |
| creature | 山羊，weight=5，1–3 只 |
| 其他 spawners | 空 |

距离/天空/水雾属性位于 minecraft:visual 命名空间。effects 还有旧式水雾字段，26.2 的实际读取路径应查本地 EnvironmentAttributes 与 fog renderer，不能凭旧版教程推断。
本版无“加载边界智能雾控制器”；天气、游戏距离雾、实际渲染距离仍影响画面，不能看到未加载区块。

## 5. 改哪里，不改哪里

| 需求 | 首查 | 避免 |
| --- | --- | --- |
| 全山太缓 | 基础 relief/频率、CREST 剖面 | 直接所有 peak_height 翻倍 |
| 脊像墙/胶囊 | endTaper、沿线宽度、shapedNear、footprint | 全域强平滑 |
| 区域重复/格子感 | Family、Frame、方向组、全局拓扑缺项 | 只加表面噪声 |
| 湖像圆坑 | r 剖面、沿谷轴布局、宿主适配 | 提高海平面 |
| 湖深变化 | 开挖/填积与底界 | 降低所有地表 |
| 水路像渠 | search/refine、支路/扩大 | 恢复湖心连线切割 |
| 地下少水 | spans、Feature 条件、流体状态 | 每 tick 全量灌水 |
| 远山看不见 | 实际视距、天气、环境雾 | 强制改用户全局设置 |
| 最后按钮不可见 | GUI 高度、间距、ARGB alpha | 误判数据未注册 |

## 6. 最小闭环示例：只收窄窄刃脊

1. 搜索 NARROW_ARETE 的 choose/candidate/hostColumn 引用。
2. 当前该状态 width=24；执行器 reach=width×2.4 且沿线变化。先明确改半宽还是横坡。
3. 只改对应状态，不改 REGION_SIZE 和全局高度。
4. 跑四套测试、负坐标和边界样本。
5. 相同种子新建世界，记录区域 key/variant/坐标/视角，比较改前后。
6. 修改宿主形状影响水路时，重做 packaged 区块验收。
7. 更新说明与版本策略；目前无独立 worldgen schema/version 开关隔离新旧区块。

## 7. 新增 Variant / Kind

新增 Variant → choose → 父事件与几何 → validator → 消费逻辑 → 可达性/几何/水路测试 → runtime 期望数量 → 文档名单。
DEBRIS 依赖 enum 连续顺序，移动枚举可能改变行为。不要只新增名称。
新增 Kind 要覆盖 exhaustive switch，标明是几何还是因果记录；default 空分支可能让代码编译成功而事件不生效。
先判断是否真的需要新 biome。多一种地貌状态不等于必须注册一种气候/刷怪数据。
