# GeoLab

[中文](#中文) | [English](#english)

## 中文

GeoLab 为 Minecraft Java 版生成用于地理教学的山地景观，研究岩性、侵蚀、沉积和水文如何共同塑造地表。

**主分支源码状态。** [构建配置](gradle.properties)声明模组版本为 `0.3.8-playtest.10`，目标为 Minecraft 26.2、NeoForge 26.2.0.76、Java 25，使用 Gradle Wrapper 9.2.1。版本号标识源码构建，不代表新试玩包已发布。[源码交接记录](docs/handoff/REMOTE_SYNC_2026-10-19.md)区分了两条路径：因果生成程序已有模型和独立原生区块存储证据，实际世界填充仍用 V4 高度场。M0 至 M7 均为部分实现；完整世界接入、混合材料落块和客户端验收仍未完成。

**从主分支构建**（PowerShell，需要 JDK 25）：

```powershell
git clone --branch main https://github.com/NKVDS/GeoLab-Scientific-Terrain.git
cd GeoLab-Scientific-Terrain
.\gradlew.bat --no-daemon compileJava compileTestJava jar
.\gradlew.bat --no-daemon verifyMinecraftSectionStorage
```

JAR 输出到 `build/libs/`。最后一条命令检验区块段存储，不等同于客户端试玩或完整存档重开。旧材料实验的配置与验收步骤见[文档索引](docs/README.md#中文)。

**重要修改协议。** 修改版本、默认生成路径、验收状态或许可证时，在同一提交同步中英文；分别链接构建配置、实现记录或许可原文。注明证据对应的版本及未验证项，不把实验分支、旧包或局部测试写成主分支交付。保留带日期的历史记录，不追改其当时的结果。

**许可证。** GeoLab 项目自有材料采用 [GNU Affero General Public License 第 3 版](LICENSE)，仅限第 3 版（`AGPL-3.0-only`），不授权任何后续版本。第三方材料仍适用各自许可。此变更不修改 `dist/` 历史发行包，不追溯变更其授权，也不撤销其他协议已授予的权限。

## English

GeoLab generates mountain landscapes for geography teaching in Minecraft Java Edition. It explores how rock properties, erosion, sediment transport and water shape terrain.

**Main-branch source status.** The [build configuration](gradle.properties) declares mod version `0.3.8-playtest.10` for Minecraft 26.2, NeoForge 26.2.0.76 and Java 25, using Gradle Wrapper 9.2.1. This identifies a source build, not a newly published playtest. The [source handoff](docs/handoff/REMOTE_SYNC_2026-10-19.md) distinguishes two paths: the causal generator has model and detached native chunk-storage evidence, while production world fill still uses the V4 heightfield. Milestones M0 through M7 are partial. Full world integration, mixed-material block placement and client acceptance remain open.

**Build from main** (PowerShell; JDK 25 required):

```powershell
git clone --branch main https://github.com/NKVDS/GeoLab-Scientific-Terrain.git
cd GeoLab-Scientific-Terrain
.\gradlew.bat --no-daemon compileJava compileTestJava jar
.\gradlew.bat --no-daemon verifyMinecraftSectionStorage
```

The JAR is written to `build/libs/`. The last command checks chunk-section storage, not client gameplay or a full save-and-reopen cycle. The [documentation index](docs/README.md#english) links to setup and acceptance steps for the earlier materials experiment.

**Protocol for significant changes.** When changing the version, default generation path, acceptance status or license, update both languages in the same commit. Link to the build configuration, implementation record or license text supporting the change. Identify the version tested and the checks still outstanding. Do not present experimental branches, older packages or isolated tests as main-branch deliveries. Preserve dated records as evidence of what was tested at the time.

**License.** GeoLab project-owned material is licensed under the [GNU Affero General Public License, version 3 only](LICENSE) (`AGPL-3.0-only`). No later-version option is granted. Third-party materials retain their respective licenses. This change does not modify historical packages in `dist/`, retroactively relicense them or revoke permissions granted under other agreements.
