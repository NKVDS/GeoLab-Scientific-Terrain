# 本轮文档校订与检查记录

> [!CAUTION]
> **历史交接归档（2026-11-13 作废标注）**：本文属于 V3/V4 历史阶段，严禁照此执行。现行唯一入口见 **[V5 总纲](../v5/README.md)**。

## 变更范围

本轮新增根 README、docs 总入口及六章接手手册；给历史文档加状态提示。
没有修改 Java、JSON、Gradle 或地形脚本；没有启动游戏、重生成世界、覆盖 PCL2 模组。
现有发布 ZIP 不回写新文档，以保持其内容和校验和可追溯。

## 本次实际检查

- 逐文件阅读入口注册、preset editor、密度、区域计划、地形执行、水网、方块 feature、测试和打包流程。
- 回读七份 noise settings，核对参数表及 final_density 与 preliminary_surface_level.density 两份对象一致。
- 核对自定义 biome、正常 preset 标签和遗留 horn_peaks preset 的区别。
- 核对本机 Gradle/JDK、实际父级 Git 根、脚本硬编码路径与操作副作用。
- 检查当前手册的绝对 Markdown 链接目标存在、代码围栏成对、UTF-8 内容无替换字符。
- 执行文档中两条纯算法测试命令，未启动 MC：

```text
tools/test-regions.ps1
  REGION_TEST_OK assertions=23489 variants=20 rejected=993 repaired=62
  GEOMETRY_TEST_OK assertions=1091559 lakes=112 wet_columns=2514 cavities=36 depths=5.0..63.4 seam=0.1137
  HYDROLOGY_TEST_OK assertions=1891724 fine_networks=355 collapsed_networks=16 wet_columns=239708 exposures=15
tools/test-seepage.ps1
  SEEPAGE_NETWORK_TEST_OK assertions=89262
```

这些是 **2026-09-11 新跑的纯算法测试**。手册列出的 Minecraft 运行、1200 游戏刻、截图和发行验收来自 **2026-09-06 历史记录**；本轮没有再跑客户端或全量 Gradle 打包。

## 本次厘清的重要事实

1. 相接主要由共享基础场、四邻区 uplift 插值和64格局部事件衰减实现，不是全球山脊/流域拓扑。
2. 综合入口是固定 biome，Family 先随机选择，不是多个 biome 依真实岩性分区。
3. jointing 没有消费；SPRING 等 Kind 与真实出露对象不同；事件记录并不全是独立几何算子。
4. cell_size、cirque_count、peak_height 等名字不能按直觉解释。
5. 3:2 是区域计划数；基础噪声的同名 extreme 不是同一配额机制。
6. 测试次数、枚举可达和 BUILD SUCCESSFUL 不足以证明全域真实性或实际游戏无错。

## 保持不变的发行哈希

```text
JAR 76d18ed749e7a553eb052208256239306f469dd3c358c01ce36625e3dd4d0902
ZIP d6e1f6c0e264c00cdd9c4e3e3cc847ca4f9d364e23becfc61c514c530708440d
```

本轮文档独立归档，包内附当时读取的源码/配置 SHA256 清单，供下一次检查漂移；清单不代表内含源码或已经重新发布模组。
