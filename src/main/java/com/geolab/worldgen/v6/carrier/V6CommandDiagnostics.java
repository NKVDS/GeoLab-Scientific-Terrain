package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.modules.alpine.AlpineBasalMelt;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Teaching-oriented diagnostic formatter for {@code /geolab status}, {@code /geolab climate},
 * {@code /geolab explain}, {@code /geolab fields}, and {@code /geolab perf} in V6 worlds.
 */
public final class V6CommandDiagnostics {
    private static final Map<String, AlpineSituation> SITUATION_BY_ID = new LinkedHashMap<>();

    static {
        for (AlpineSituation sit : AlpineSituation.values()) {
            SITUATION_BY_ID.put(sit.situationId(), sit);
        }
    }

    private V6CommandDiagnostics() {}

    public static String rockDisplayNameZh(ScientificRockType rock) {
        if (rock == null) return "无";
        return switch (rock) {
            case SANDSTONE -> "砂岩";
            case MUDSTONE -> "泥岩";
            case LIMESTONE -> "石灰岩";
            case CONGLOMERATE -> "砾岩";
            case QUARTZITE -> "石英岩";
            case HORNFELS -> "角页岩";
            case MARBLE -> "大理岩";
            case SLATE -> "板岩";
            case SCHIST -> "片岩";
            case GNEISS -> "片麻岩";
            case GRANITE -> "花岗岩";
            case INTERMEDIATE_INTRUSIVE -> "中性侵入岩";
            case MAFIC_INTRUSIVE -> "基性侵入岩";
            case ANDESITE -> "安山岩";
            case BASALT -> "玄武岩";
            case PYROCLASTIC_TUFF -> "火山碎屑凝灰岩";
        };
    }

    public static String depositDisplayNameZh(ScientificDepositType deposit) {
        if (deposit == null) return "无表生堆积";
        return switch (deposit) {
            case WEATHERED_REGOLITH -> "风化残积层";
            case TALUS_BRECCIA -> "崩积角砾碎石";
            case GLACIAL_TILL -> "冰碛混杂堆积";
            case ALLUVIAL_GRAVEL -> "冰水冲积砂砾";
            case ALLUVIAL_SILT -> "冲积粉砂壤";
        };
    }

    public static String situationDisplayNameZh(String situationId) {
        AlpineSituation sit = SITUATION_BY_ID.get(situationId);
        return sit != null ? sit.displayNameZh() : situationId;
    }

    public static List<String> buildStatusLines(V6WorldIdentity id, boolean lifecycleMatched) {
        List<String> lines = new ArrayList<>();
        lines.add("【GeoLab V6 科学唯物主义世界状态】");
        lines.add("· 架构范式: 双批次·四角色门禁管线 (PG → PC → MG → MC) · 零时间步 PDE 循环");
        lines.add("· 作用域模式: " + id.scopeMode().code() + " | 指定系统: " + id.designatedSystemId());
        lines.add("· 存档身份: " + id.generationIdentity() + " | Lifecycle: " + (lifecycleMatched ? "已锁定 ✓" : "不匹配 ⚠"));
        lines.add(String.format(Locale.ROOT,
                "· 行星气候: 特里瓦萨 %s · %s · 季节 %s | 出生纬度 %.1f° (Z_eq=%d, 极距=%dm)",
                id.climateThermalCode(), id.moistureClass(), id.seasonCode(),
                id.spawnLatitudeDeg(), id.equatorZ(), id.poleDistanceMetres()));
        lines.add(String.format(Locale.ROOT,
                "· 8192 超高容器: Y=[%d, %d] (海平面 Y=%d) | 自然地貌包络 Y=[%d, %d] (海拔 %dm ~ %dm)",
                id.minY(), id.minY() + id.height() - 1, id.seaLevelY(),
                id.regionalMinY(), id.regionalMaxY(),
                V6WorldIdentity.toTrueElevationMetres(id.regionalMinY()),
                V6WorldIdentity.toTrueElevationMetres(id.regionalMaxY())));
        return lines;
    }

    public static List<String> buildClimateReport(V6PipelineEngine engine, int wx, int wz, int blockY) {
        FoundationFieldBus bus = engine.fieldBusForBlock(wx, wz);
        var c = bus.climateAt(wx, wz);
        double localElaM = bus.localElaElevationM(wx, wz);
        int elevM = V6WorldIdentity.toTrueElevationMetres(blockY);
        double localTempC = c.meanSeaLevelTempC() - c.lapseRateCPerM() * Math.max(0, elevM);
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT, "【GeoLab V6 行星环流与局地气候】坐标 (%d, Y=%d / 海拔 %dm, %d)",
                wx, blockY, elevM, wz));
        lines.add(String.format(Locale.ROOT,
                "· 行星纬带: 有效纬度 %.2f° | 气候型 %s · %s · %s | 桑斯韦特 Im=%.1f",
                c.latitudeDeg(), c.thermalCode(), c.moistureClass(), c.seasonCode(), c.moistureIndexIm()));
        lines.add(String.format(Locale.ROOT,
                "· 温度与雪线: 海平面年均温 %.1f°C (季节振幅 ±%.1f°C) | 当前高度年均温 %.1f°C | 局地雪线 ELA=%.0fm (Y=%d)",
                c.meanSeaLevelTempC(), c.seasonalAmpC(), localTempC, localElaM, V6WorldIdentity.toWorldY(localElaM)));
        lines.add(String.format(Locale.ROOT,
                "· 三圈环流风场与降水: 风矢量 (u=%.2f, v=%.2f) m/s | 年降水量 ~%.0f mm/yr",
                c.windU(), c.windV(), c.annualPrecipMm()));
        return lines;
    }

    public record ExplainReport(int worldX, int worldZ, int safeSuggestedY, List<String> lines) {}

    public static ExplainReport buildExplainReport(V6PipelineEngine engine, int wx, int wz) {
        FrozenPreBatchTile preTile = engine.preBatchTileForBlock(wx, wz);
        FrozenSituationDomain domain = engine.situationDomainForBlock(wx, wz);
        V6ColumnProfile col = engine.projectColumn(wx, wz);
        FoundationFieldBus bus = preTile.fieldBus();

        var crust = bus.crustAt(wx, wz);
        var stress = bus.stressAt(wx, wz);
        var magma = bus.magmaAt(wx, wz);
        var geo = bus.geothermalAt(wx, wz);
        var litho = bus.lithologyAt(wx, V6WorldIdentity.toTrueElevationMetres(col.bedrockTopY()), wz);

        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "【GeoLab V6 科学唯物主义剖面溯源】列 (%d, %d) | 地表顶 Y=%d (海拔 %dm)",
                wx, wz, col.topY(), V6WorldIdentity.toTrueElevationMetres(col.topY())));
        lines.add(String.format(Locale.ROOT,
                "· [预批次 PG/PC] 瓦片 (%d,%d) 一次通过(attempt=%d) | 宏观亚带=%s | 规则=%s",
                preTile.tileX(), preTile.tileZ(), preTile.acceptedAttempt(),
                preTile.subtypeAtWorld(wx, wz).name(),
                preTile.judgmentRuleAtCell(preTile.cellIndexForWorld(wx, wz))));
        lines.add(String.format(Locale.ROOT,
                "· [地球物理场] 地壳厚 %.1f km (均衡基底 %.0fm) | 挤压应力 %.2f (逆冲邻近 %.2f) | 大地热流 %.1f mW/m²%s",
                crust.thicknessKm(), crust.isostaticBaseElevationM(),
                stress.compressiveIntensity(), stress.thrustProximity(),
                geo.heatFluxMwM2(), geo.hydrothermalAnomaly() ? " [高地热异常区]" : ""));
        lines.add(String.format(Locale.ROOT,
                "· [三维岩性与侵入] 基岩=%s (%s) | 深部基底=%s | 产状倾角=%.1f° | UCS=%.0f MPa%s | 岩体距离=%.0fm",
                rockDisplayNameZh(col.surfaceBedrock()), col.surfaceBedrock().blockId(),
                rockDisplayNameZh(col.basalBedrock()), litho.beddingDipDeg(), litho.ucsMpa(),
                litho.contactMetamorphicAureole() ? " [接触变质晕]" : "", magma.nearestContactDistanceM()));
        lines.add(String.format(Locale.ROOT,
                "· [主批次 MG/MC] 域 (%d,%d) (attempt=%d) | 子系统=%s | 具体情况=%s (%s)",
                domain.domainX(), domain.domainZ(), domain.acceptedAttempt(),
                col.subsystemId(), situationDisplayNameZh(col.situationId()), col.situationId()));
        lines.add(String.format(Locale.ROOT,
                "· [单列层序合成] 基岩顶 Y=%d | 堆积=%s (%d格) | 漂砾=%s (%d格) | 冰相=%s (%d格, 冰底融洞=%d格) | 水面=%s | 雪=%d块+%d层",
                col.bedrockTopY(),
                depositDisplayNameZh(col.depositType()), col.depositThicknessBlocks(),
                rockDisplayNameZh(col.erraticClastRock()), col.erraticClastBlocks(),
                col.icePhase().name(), col.iceThicknessBlocks(), col.subglacialCavityBlocks(),
                col.hasSurfaceWater() ? ((col.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED
                        ? "湖冰" : col.hasStandingWater() ? "静水" : "流水") + " Y=" + col.waterSurfaceY()) : "无",
                col.snowBlocks(), col.snowLayers()));
        var region = RegionalLandscape.from(bus);
        if (region != null) {
            var structure = TectonicSkeletonExtractor.sampleAt(bus, wx, wz,
                    TectonicSkeletonExtractor.Geometry.forWorld(engine.identity()));
            var history = structure.region().history();
            var season = RegionalLandscape.normal(bus.climateAt(wx, wz), V6WorldIdentity.toTrueElevationMetres(col.topY()),
                    RegionalLandscape.referenceMonth(bus.climateAt(wx, wz)));
            String regime = switch (history.regime()) {
                case NON_GLACIAL -> "无显著冰蚀";
                case INHERITED -> "古冰蚀遗存";
                case MODERN_SUPPLY -> "现代供冰区";
            };
            int net = col.iceThicknessBlocks() - col.subglacialCavityBlocks();
            lines.add(String.format(Locale.ROOT,
                    "· [峰区历史] %s | 古平衡线估计 %.0f m，现代 %.0f m | 峰心独立凹壁 %s | 本柱净冰 %d m",
                    regime, history.formerElaM(), bus.localElaElevationM((int) Math.round(structure.primarySummitX()),
                    (int) Math.round(structure.primarySummitZ())),
                    structure.distToSummitM() <= 58 ? Integer.toString(structure.region().erodedSides()) : "仅峰区统计", net));
            lines.add(String.format(Locale.ROOT,
                    "· [晚夏参考月] %d 月 | 均温 %.1f°C，典型昼夜 %.1f 至 %.1f°C | 降雪比例估计 %.0f%%",
                    season.month(), season.meanC(), season.freezingNightC(), season.daytimeC(), 100 * season.snowFraction()));
            int step = FrozenPreBatchTile.CELL_STEP_M;
            ValleyNetwork network = region.network();
            var reach = network.reach(Math.floorDiv(wx, step), Math.floorDiv(wz, step));
            var trace = TectonicSkeletonExtractor.traceBed(bus, reach.node(), 64);
            String endpoint = switch (trace.status()) {
                case REGIONAL_MINIMUM -> "势能洼地";
                case OBSTRUCTED -> "基岩阻隔";
                case LIMIT -> "越过调查边界";
            };
            var old = region.formerFlow(reach.node());
            String phase = switch (region.exposure(history, V6WorldIdentity.toTrueElevationMetres(col.bedrockTopY()), net)) {
                case NO_EVIDENCE -> "缺古冰蚀证据";
                case OUTER_LIMIT -> "外缘出露带";
                case INNER_LIMIT -> "内缘出露带";
                case MODERN_ICE -> "现有冰层";
                case UNRESOLVED -> "冰缘过渡带";
            };
            lines.add(String.format(Locale.ROOT,
                    "· [相对阶段] %s | 峰心 (%d,%d) | 古冰流情景 %s",
                    phase, Math.round(structure.primarySummitX()), Math.round(structure.primarySummitZ()),
                    old.routed() ? String.format(Locale.ROOT, "冰面 %.0f m，向 (%d,%d)%s", old.surfaceM(),
                            old.nextX() * step + step / 2, old.nextZ() * step + step / 2,
                            old.crossesDivide() ? "，跨现分水岭" : "") : "无下游冰面连线"));
            lines.add(String.format(Locale.ROOT,
                    "· [区域谷网] 格点 (%d,%d) | 支路 %d，局部汇水 %d 格 | %s (%d,%d)，沿程 %.0f m（非实测河道）",
                    reach.node().worldX(), reach.node().worldZ(), reach.inletCount(), reach.localAreaCells(),
                    endpoint, trace.end().worldX(), trace.end().worldZ(), trace.lengthM()));
        }
        if (col.iceThicknessBlocks() > 0 && geo.hydrothermalAnomaly()) {
            lines.add(String.format(Locale.ROOT,
                    "· [冰底能量] 若地热全部用于融冰，最多 %.2f mm 冰/年。净冰 %d m，洞高是空间尺度，不能据此反推年融量。",
                    AlpineBasalMelt.geothermalIceMmPerYear(geo.heatFluxMwM2()),
                    col.iceThicknessBlocks() - col.subglacialCavityBlocks()));
        }
        if (col.subglacialCavityBlocks() > 0) {
            var trace = V6IcePortal.trace(engine, wx, wz);
            String description = switch (trace.state()) {
                case NO_AIR -> "只有底融水，没有上方空气格";
                case ENCLOSED -> "封闭冰腔，空气与室外不连通";
                case UNRESOLVED -> "局部冰腔，追踪至调查边界";
                case OPEN -> {
                    var exit = trace.route().getLast();
                    yield String.format(Locale.ROOT, "经 %d 格空气连通室外 (%d,%d,%d)",
                            trace.route().size(), exit.x(), exit.y(), exit.z());
                }
            };
            lines.add(String.format(Locale.ROOT, "· [冰下通道] 底融水 Y=%d | 冰顶厚度 %d m | %s",
                    col.mineralGroundTopY() + 1, col.iceThicknessBlocks() - col.subglacialCavityBlocks(), description));
        }
        com.geolab.worldgen.v6.modules.alpine.AlpineInterpretation.explain(engine, col, lines);
        GlaciatedAlpineModule.basinAt(domain, wx, wz).ifPresent(basin -> explainBasin(lines, basin, col));
        lines.add("· [上游物源向量守恒] 主导母岩=" + formatTopProvenance(col.provenance()));
        return new ExplainReport(wx, wz, col.topY() + 2, lines);
    }

    private static void explainBasin(List<String> lines, AlpineCirqueBasin basin, V6ColumnProfile column) {
        var r = basin.report();
        int x = column.worldX(), z = column.worldZ();
        String state = switch (r.state()) {
            case TARN -> r.belowSill() ? "低于岩槛蓄水" : "蓄水至岩槛";
            case ARID -> "干旱区，保留干地";
            case WATER_DEFICIT -> "蓄满所需水量不足";
            case PERMEABLE -> "高渗岩床";
            case ICE_BOUND -> r.iceCovered() ? "湖面冻结" : "冻结盆底";
            case GLACIER_FILLED -> "现代供冰覆盖区";
            case OPEN_BED -> "岩床敞开";
            case SMALL_POCKET -> "洼地过小或过浅";
            case UNRESOLVED -> "旧版地形调查止于岩床";
            case INFILLED -> "粉砂已填至岩槛";
        };
        if (!basin.footprintAt(x,z) && !basin.shoreAt(x,z) && !basin.outflowAt(x,z)
                && !basin.washAt(x,z) && !basin.seepAt(x,z) && (r.site().x()!=x || r.site().z()!=z)) return;
        String point = basin.wetAt(x,z) ? "本柱水深 " + (column.waterSurfaceY()-column.solidOrIceTopY()) + " m"
                : basin.outflowAt(x,z) ? "溢口明流" : basin.washAt(x,z) ? "间歇泄水床"
                : basin.shoreAt(x,z) ? "湖岸" : "本柱无湖水";
        lines.add(String.format(Locale.ROOT, "· [冰蚀岩盆] 中心 (%d,%d) | %s | %s",
                r.site().x(), r.site().z(), state, point));
        boolean graded=r.stage()!=null && r.stage().control()!=null;
        if (graded) {
            lines.add("· [湖盆控制] "+r.stage().control().label+" · "+r.stage().supply().label
                    +" · 岩槛 Y="+r.spillY()+(r.wet()?" · 水面 Y="+r.waterY():" · 无稳定水面"));
            if (r.belowSill()) lines.add("· 岩槛下出露带 "+(r.spillY()-r.waterY())+" m，无地表溢流");
            if (basin.seepAt(x,z)) lines.add("· 低于湖面，透水岩段在低渗接触处出露");
        }
        if (!graded && r.wet()) lines.add(String.format(Locale.ROOT,
                "· [实际湖面] 水位 Y=%d，水面 %d m²，岩槛 Y=%d，满溢余量 %.1f m³/年",
                r.waterY(), r.wetAreaM2(), r.spillY(), r.annualOverflowM3()));
        if (!graded && r.wet() && r.stage()!=null) {
            var f=r.stage().flux();
            lines.add(String.format(Locale.ROOT,
                    "· [现水位，m³/年] 湖面降水 %.1f · 径流 %.1f · 蒸发 %.1f · 渗漏 %.1f",
                    f.precipitation(),f.runoff(),f.evaporation(),f.seepage()));
            if (r.belowSill()) lines.add("· 湖面低于岩槛，无地表溢流");
            else if (r.annualOverflowM3()>0) lines.add(basin.surfaceOutlet()
                    ? "· 岩槛处有连续地表出流" : "· 湖盆有盈余，未形成整格明流");
        }
        if (!r.outlet().isEmpty()) {
            var sill=r.outlet().getFirst();
            var end=r.outlet().getLast();
            long flowing=r.outlet().stream().filter(p->basin.outflowAt(p.x(),p.z())).count();
            lines.add(String.format(Locale.ROOT,
                    "· [岩床剖面] 岩槛 (%d,%d) Y=%d → 低点 (%d,%d) Y=%d · 明流 %d/%d 格",
                    sill.x(),sill.z(),r.spillY(),end.x(),end.z(),end.bedrockY(),flowing,r.outlet().size()));
        }
        lines.add(String.format(Locale.ROOT,
                "· [容量] 面积 %d m² | 岩槛下 %d m³ | 粉砂 %d m³ | 水 %d m³ | 最深 %d m",
                r.footprintM2(), r.capacityM3(), r.retainedSiltM3(), r.waterM3(), r.maxDepthM()));
        var b = r.budget();
        lines.add(String.format(Locale.ROOT,
                "· [局地汇水] 直接岸坡 %d m² | 上游坡面 %d m² | 本柱%s",
                b.contributingBankM2(), b.contributingUplandM2(), basin.drainsToBasin(x, z) ? "计入汇水" : "未计入坡面汇水"));
        if (!graded) lines.add(String.format(Locale.ROOT,
                "· [假设蓄满，m³/年] 降水 %.1f + 坡面径流 %.1f − 蒸发 %.1f − 潜在渗漏 %.1f | 净值 %+.1f",
                b.precipitation(), b.runoff(), b.evaporation(), b.seepage(), b.net()));
        if (r.retainedSiltM3() > 0) {
            lines.add(String.format(Locale.ROOT,
                    "· [底泥来源] 局地挖蚀 %d m³ | 可供细料 %d m³ | 本柱沉积 %d m",
                    r.excavatedM3(), r.fineSupplyM3(), basin.siltAt(x, z)));
        }
    }

    private static String formatTopProvenance(LithologyProvenanceVector prov) {
        StringBuilder sb = new StringBuilder();
        ScientificRockType[] all = ScientificRockType.values();
        int shown = 0;
        for (int pass = 0; pass < 3; pass++) {
            int bestIdx = -1;
            double bestW = 0.01;
            for (int i = 0; i < all.length; i++) {
                double w = prov.fraction(all[i]);
                String label = rockDisplayNameZh(all[i]);
                if (w > bestW && sb.indexOf(label + "(") < 0) {
                    bestW = w;
                    bestIdx = i;
                }
            }
            if (bestIdx < 0) break;
            if (shown > 0) sb.append(", ");
            sb.append(String.format(Locale.ROOT, "%s(%.0f%%)", rockDisplayNameZh(all[bestIdx]), bestW * 100.0));
            shown++;
        }
        return shown == 0 ? "均质本底" : sb.toString();
    }

    public static List<String> registeredFieldIds() {
        return List.of(
                FoundationFieldBus.CRUST.id(),
                FoundationFieldBus.TECTONIC_STRESS.id(),
                FoundationFieldBus.MAGMA_INTRUSION.id(),
                FoundationFieldBus.GEOTHERMAL.id(),
                FoundationFieldBus.BEDROCK_LITHOLOGY_3D.id(),
                FoundationFieldBus.PLANETARY_CLIMATE.id(),
                FoundationFieldBus.LOCAL_ELA_ELEVATION_M.id(),
                "geolab:macro_drainage_dag"
        );
    }

    public static List<String> buildFieldsReport(V6PipelineEngine engine, int wx, int wz, String filterId) {
        FrozenPreBatchTile preTile = engine.preBatchTileForBlock(wx, wz);
        FoundationFieldBus bus = preTile.fieldBus();
        var crust = bus.crustAt(wx, wz);
        var stress = bus.stressAt(wx, wz);
        var magma = bus.magmaAt(wx, wz);
        var geo = bus.geothermalAt(wx, wz);
        var climate = bus.climateAt(wx, wz);
        double ela = bus.localElaElevationM(wx, wz);
        var litho = bus.lithologyAt(wx, (int) Math.round(crust.isostaticBaseElevationM()), wz);
        int cellIdx = preTile.cellIndexForWorld(wx, wz);

        Map<String, String> entries = new LinkedHashMap<>();
        entries.put(FoundationFieldBus.CRUST.id(), String.format(Locale.ROOT,
                "地壳厚度=%.1f km | 艾里均衡基底=%.0f m | 梯度=(%.3f, %.3f)",
                crust.thicknessKm(), crust.isostaticBaseElevationM(), crust.gradientX(), crust.gradientZ()));
        entries.put(FoundationFieldBus.TECTONIC_STRESS.id(), String.format(Locale.ROOT,
                "主压应力强度=%.2f | 方位角=%.2f rad | 逆冲邻近度=%.2f | 走滑邻近度=%.2f",
                stress.compressiveIntensity(), stress.principalAzimuthRad(), stress.thrustProximity(), stress.shearProximity()));
        entries.put(FoundationFieldBus.MAGMA_INTRUSION.id(), String.format(Locale.ROOT,
                "深成岩基强度=%.2f | 热液岩株强度=%.2f | 火山通道强度=%.2f | 最近接触距离=%.0f m",
                magma.plutonIntensity(), magma.hydrothermalStockIntensity(), magma.volcanicConduitIntensity(), magma.nearestContactDistanceM()));
        entries.put(FoundationFieldBus.GEOTHERMAL.id(), String.format(Locale.ROOT,
                "大地热流=%.1f mW/m² | 水热异常=%s",
                geo.heatFluxMwM2(), geo.hydrothermalAnomaly() ? "是" : "否"));
        entries.put(FoundationFieldBus.BEDROCK_LITHOLOGY_3D.id(), String.format(Locale.ROOT,
                "三维倾斜岩层=%s (%s) | 倾角=%.1f° | UCS=%.0f MPa | 接触变质晕=%s",
                rockDisplayNameZh(litho.rockType()), litho.rockType().blockId(),
                litho.beddingDipDeg(), litho.ucsMpa(), litho.contactMetamorphicAureole() ? "是" : "否"));
        entries.put(FoundationFieldBus.PLANETARY_CLIMATE.id(), String.format(Locale.ROOT,
                "纬度=%.2f° | 气候型=%s·%s·%s | 海平面均温=%.1f°C | 年降水=%.0f mm",
                climate.latitudeDeg(), climate.thermalCode(), climate.moistureClass(), climate.seasonCode(),
                climate.meanSeaLevelTempC(), climate.annualPrecipMm()));
        entries.put(FoundationFieldBus.LOCAL_ELA_ELEVATION_M.id(), String.format(Locale.ROOT,
                "局地雪线 ELA=%.0f m (世界 Y=%d)",
                ela, V6WorldIdentity.toWorldY(ela)));
        entries.put("geolab:macro_drainage_dag", String.format(Locale.ROOT,
                "预批次无环排水 DAG 势能高度=%.0f m | 下游节点=%d | 亚带=%s",
                preTile.potentialElevationAtCell(cellIdx), preTile.downstreamIndexAtCell(cellIdx), preTile.subtypeAtWorld(wx, wz).name()));

        String needle = filterId == null ? "" : filterId.trim().toLowerCase(Locale.ROOT);
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT, "【GeoLab V6 开放物理场总线 FoundationFieldBus】采样列 (%d, %d)", wx, wz));
        entries.forEach((k, v) -> {
            if (needle.isEmpty() || k.contains(needle)) {
                lines.add("· [" + k + "] " + v);
            }
        });
        if (lines.size() == 1) {
            lines.add("· 未匹配到物理场通道 '" + filterId + "'；可用通道: " + String.join(", ", entries.keySet()));
        }
        return lines;
    }

    public static List<String> buildPerfReport(V6PipelineEngine engine, int activeSearches, int maxSearches) {
        var pre = engine.preBatchCacheMetrics();
        var main = engine.mainDomainCacheMetrics();
        List<String> lines = new ArrayList<>();
        lines.add("【GeoLab V6 双批次无锁单飞缓存与吞吐诊断】");
        lines.add(String.format(Locale.ROOT,
                "· Tier-1 预批次瓦片 (2048m+1024m光环): 驻留=%d (%.2f MiB) | 命中=%d | 冷算=%d | 淘汰=%d",
                pre.retainedEntries(), pre.retainedBytes() / (1024.0 * 1024.0),
                pre.hits(), pre.loads(), pre.evictions()));
        lines.add(String.format(Locale.ROOT,
                "· Tier-2 主批次情况域 (512m+256m光环): 驻留=%d (%.2f MiB) | 命中=%d | 冷算=%d | 淘汰=%d",
                main.retainedEntries(), main.retainedBytes() / (1024.0 * 1024.0),
                main.hits(), main.loads(), main.evictions()));
        lines.add(String.format(Locale.ROOT,
                "· 后台观测检索队列: %d / %d 活跃任务", activeSearches, maxSearches));
        return lines;
    }
}
