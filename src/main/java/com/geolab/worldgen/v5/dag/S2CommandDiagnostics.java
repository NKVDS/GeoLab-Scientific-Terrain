package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import com.geolab.worldgen.performance.RegionalPreparationExecutor;
import com.geolab.worldgen.v5.S2AlpineSnowHistory;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.ClimateClassification;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.climate.RossbyWavePerturbation;
import com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculation;
import com.geolab.worldgen.v5.dag.ops.GlacialClimateForcing;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure-Java scientific diagnostics and teaching ledger formatter for V5 {@code s2-layered-field-dag-v16}.
 * Generates human-readable dual-layer Chinese/scientific explanations, L7 planetary climate telemetry,
 * open {@link FieldKey} + DAG operator inventories, and {@link ByteBudgetSingleFlightCache} metrics.
 */
public final class S2CommandDiagnostics {

    public record ExplainReport(
            S2MacroPatchEngine.CellExplanation explanation,
            List<String> lines,
            int safeSuggestedY,
            boolean cacheHit
    ) {}

    private S2CommandDiagnostics() {}

    public static String rockDisplayNameZh(ScientificRockType rock) {
        return switch (rock) {
            case SANDSTONE -> "砂岩";
            case MUDSTONE -> "泥岩";
            case LIMESTONE -> "石灰岩";
            case CONGLOMERATE -> "砾岩";
            case QUARTZITE -> "石英岩";
            case HORNFELS -> "角岩";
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

    public static String skeletonDisplayNameZh(String skeleton) {
        if (skeleton == null) return "深切峡谷山系";
        return switch (skeleton.toUpperCase(Locale.ROOT)) {
            case "DEEPLY_INCISED_RANGE" -> "深切峡谷山系";
            case "ELEVATED_ALPINE_PLATEAU" -> "高耸山原山结";
            case "FAULT_BLOCK_ESCARPMENT" -> "断块迎风陡崖";
            default -> skeleton;
        };
    }

    public static ExplainReport buildExplainReport(S2MacroPatchEngine engine, int wx, int wz) {
        boolean cacheHit = engine.cachedMacroPatch(
                S2MacroPatchEngine.patchCoordFromBlock(wx),
                S2MacroPatchEngine.patchCoordFromBlock(wz)).isPresent();
        return buildExplainReport(engine, wx, wz, cacheHit);
    }

    public static ExplainReport buildExplainReport(S2MacroPatchEngine engine, int wx, int wz, boolean wasCached) {
        Objects.requireNonNull(engine, "engine");
        S2MacroPatchEngine.CellExplanation expl = engine.explainCell(wx, wz);
        var lith = engine.lithologyField().sampleColumn(wx, wz, expl.evolvedBedrockY());
        FrozenMacroPatch patch = engine.macroPatch(expl.patchX(), expl.patchZ());
        int gx = Math.floorDiv(wx, 4);
        int gz = Math.floorDiv(wz, 4);
        int idx = patch.nodeIndex(gx, gz);

        double totalBedrockCut = Math.max(0.0, patch.zInitial(idx) - patch.zBedrock(idx));
        double weatheringCutApprox = Math.max(0.0,
                totalBedrockCut - expl.cutMassWastingMetres() - expl.cutFluvialMetres() - patch.cutGlacial(idx));

        ColumnHorizons cols = expl.columnHorizons();
        int groundY = cols.groundTop();
        int hGround = PlanetaryCoordinateSystem.toTrueElevation(groundY);
        int hInitial = (int) Math.round(expl.initialElevationY()) + 1024;
        int hBedrock = cols.bedrockTop() + 1024;

        S2WorldNbt.Identity id = engine.worldIdentity();
        L7ClimateFields.PhysicalFields fields = GlacialClimateForcing.sampleFields(wx, wz, id);
        double effLat = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz, id.equatorZ(), id.planetWaveSeed());
        double annualTemp = fields.seaLevelTempC() - fields.lapseRate() * hGround;
        int elaM = ElevationMappingMatrix.effectiveElaMetres(id.climateThermalCode(), id.moistureClass());

        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "【S2 成因溯源】列 (%d, %d) | MacroPatch (%d, %d) | 4m节点 (%d, %d) [%s]",
                wx, wz, expl.patchX(), expl.patchZ(), gx, gz, wasCached ? "缓存命中" : "冷区新算"));

        ScientificRockType rock = expl.bedrockRock();
        String axisNote = rock.oriented()
                ? expl.bedrockAxis().getName() + "轴 (已写入块产状)"
                : expl.bedrockAxis().getName() + " (各向同性)";
        lines.add(String.format(Locale.ROOT,
                "· 基岩与物性: %s (%s) | 产状=%s | 内聚=%.0f Pa | 抗蚀系数=%.2f | 莫氏~%.1f | %d kg/m³",
                rockDisplayNameZh(rock), rock.blockId(), axisNote,
                lith.cohesionPa(), lith.erodibilityMultiplier(),
                rock.mohsReference(), rock.bulkDensityKgM3()));

        lines.add(String.format(Locale.ROOT,
                "· 剥蚀高程: 初始 Y=%.1f (H=%dm) → 现基岩 Y=%d (H=%dm) | 总切=%.2fm [崩塌=%.2fm, 流水=%.2fm, 冰蚀=%.2fm, 风化余项=%.2fm]",
                expl.initialElevationY(), hInitial, cols.bedrockTop(), hBedrock,
                totalBedrockCut, expl.cutMassWastingMetres(), expl.cutFluvialMetres(), patch.cutGlacial(idx), weatheringCutApprox));

        lines.add(String.format(Locale.ROOT,
                "· 地层层序 (4m连续 → 1m方块): 地面 Y=%d (H=%dm) | 残积=%.2fm%s | 崩积=%.2fm%s | 冰碛=%.2fm%s | 砂砾=%.2fm%s | 粉砂=%.2fm%s",
                groundY, hGround,
                expl.regolithMetres(), spanTag(cols.bedrockTop(), cols.regolithTop()),
                expl.talusMetres(), spanTag(cols.regolithTop(), cols.talusTop()),
                expl.glacialTillMetres(), expl.glacialTillMetres() <= 1e-6 && cols.tillTop() == cols.talusTop()
                        ? "" : spanTag(cols.talusTop(), cols.tillTop()),
                expl.alluvialGravelMetres(), spanTag(cols.tillTop(), cols.gravelTop()),
                expl.alluvialSiltMetres(), spanTag(cols.gravelTop(), cols.siltTop())));

        double snowDispM = Math.max(0.0, expl.snowWaterEquivalentMetres())
                * S2AlpineSnowHistory.WATER_DENSITY / S2AlpineSnowHistory.DISPLAY_SNOW_DENSITY;
        lines.add(String.format(Locale.ROOT,
                "· 水文与积雪: 年径流 Q=%.1f m³/yr%s | SWE=%.3fm (雪深≈%.2fm → %d整块+%d/8层)",
                expl.annualDischargeM3(),
                expl.spillwayKeepout() ? " [⚠ 泄水主槽保护带 Q≥220: 屏蔽巨砾堵塞]" : "",
                expl.snowWaterEquivalentMetres(), snowDispM, cols.snowBlocks(), cols.snowLayers()));

        if (S2MacroPatchEngine.hasRetreat(id.model()) && cols.tillTop() > cols.talusTop()) {
            lines.add("· 古冰沿冰面坡降搬运从岩床剥下的碎屑，退冰后留在此列；后期积雪另计。");
        }
        if (S2MacroPatchEngine.hasRidgeDrift(id.model())) {
            lines.add(String.format(Locale.ROOT, "· 四期风吹雪净收支 %+.3f m 水当量（正值为净接收，负值为净移出）",
                    patch.netSnowDrift(wx, wz)));
        }
        if (expl.cirqueFloorElevationMetres() != 0.0
                || expl.cirqueThresholdElevationMetres() != 0.0
                || expl.cirqueDepositMouthMetres() != 0.0) {
            lines.add(String.format(Locale.ROOT,
                    "· S01 角峰诊断: 冰斗底 Y=%.1f | 出口阈值 Y=%.1f | 开口落差=%.1fm | 壁蚀不对称=%.2f | 退缩偏心=%.2f | 出口沉积=%.2fm",
                    expl.cirqueFloorElevationMetres(), expl.cirqueThresholdElevationMetres(),
                    expl.cirqueOpeningDropMetres(), expl.cirqueWallAsymmetry(),
                    expl.cirqueEccentricity(), expl.cirqueDepositMouthMetres()));
        }

        int sourceX = Math.floorDiv(wx, 4) * 4, sourceZ = Math.floorDiv(wz, 4) * 4;
        for (var slide : patch.slabTransfers()) {
            if (slide.sourceX() == sourceX && slide.sourceZ() == sourceZ) {
                lines.add(String.format(Locale.ROOT,
                        "· 岩板滑落源格 (%d,%d) 移出 %.2f m³ 基岩和 %.2f m³ 覆盖物（固体体积），首次堆积于 (%d,%d)",
                        sourceX, sourceZ, slide.rockSolidM3(), slide.coverSolidM3(), slide.receiverX(), slide.receiverZ()));
            }
        }

        // Check overlying planned sub-grid microforms
        List<FrozenMacroPatch.PlannedMicroform> hits = new ArrayList<>();
        for (FrozenMacroPatch.PlannedMicroform mf : patch.microforms()) {
            if (Math.abs(wx - mf.anchorBlockX()) <= mf.radiusX()
                    && Math.abs(wz - mf.anchorBlockZ()) <= mf.radiusZ()) {
                hits.add(mf);
            }
        }
        if (!hits.isEmpty()) {
            String mfDesc = hits.stream()
                    .map(mf -> mf.kind().name() + "(锚=" + mf.anchorBlockX() + "," + mf.anchorBlockZ()
                            + ", 母岩=" + rockDisplayNameZh(mf.clastRock()) + ")")
                    .collect(Collectors.joining("; "));
            lines.add("· 次网格微地貌覆盖: " + mfDesc);
        }

        lines.add(String.format(Locale.ROOT,
                "· L7 局部气候: 有效纬度 %.2f°%s | %s (%s) | 地表年均温 %.1f°C | 有效雪线 ELA=%dm (高差 %+dm)",
                Math.abs(effLat), effLat >= 0.0 ? "N" : "S",
                fields.cellType().zhName(), fields.windBelt().zhName(),
                annualTemp, elaM, hGround - elaM));

        lines.add("· 科学小结: " + summarizeProcess(expl, cols, totalBedrockCut, rock));
        engine.horns().ifPresent(horns -> horns.within(wx-8,wz-8,wx+8,wz+8,()->false)
                .forEach(profile -> lines.add("· " + profile.describe(
                        S2MacroPatchEngine.hasSharedFaceExposure(engine.worldIdentity().model())))));
        if (S2MacroPatchEngine.hasCirques(engine.worldIdentity().model())) {
            var peaks = new PeakCrownSearch(engine,null);
            engine.horns().ifPresent(horns->horns.shoulders(wx,wz,wx,wz,()->false)
                    .forEach(shoulder->lines.add("· "+shoulder.describe())));
            com.geolab.worldgen.v5.dag.ops.LocalPeakCrown.at(wx,wz,
                    (x,z)->engine.projectColumn(x,z).bedrockTop(),
                    com.geolab.worldgen.performance.PlanningCancellation::checkpoint)
                    .ifPresent(crown->{
                        lines.add(crown.describe());
                        peaks.immature(crown).ifPresent(e->lines.add("· "+e.describe()));
                        var summit = crown.summits().getFirst().summit();
                        peaks.jointed(summit.x(),summit.z()).ifPresent(e->lines.add("· "+e.describe()));
                        peaks.teeth(crown).ifPresent(teeth->lines.add(teeth.describe()));
                    });
            PeakCrownSearch.rankedAt(engine,wx,wz).ifPresent(lines::add);
            peaks.erodedAt(wx,wz,false).ifPresent(e->lines.add("· "+e.describe()));
            peaks.erodedAt(wx,wz,true).ifPresent(e->lines.add("· "+e.describe()));
        }

        int safeY = cols.fluidOrGroundTop() + cols.snowBlocks() + (cols.snowLayers() > 4 ? 2 : 1);
        return new ExplainReport(expl, lines, safeY, wasCached);
    }

    private static String spanTag(int prevTop, int curTop) {
        if (curTop <= prevTop) return "";
        return (curTop == prevTop + 1) ? "[Y=" + curTop + "]" : "[Y=" + (prevTop + 1) + ".." + curTop + "]";
    }

    private static String summarizeProcess(
            S2MacroPatchEngine.CellExplanation expl,
            ColumnHorizons cols,
            double totalCut,
            ScientificRockType rock) {
        if (expl.spillwayKeepout() && expl.cutFluvialMetres() >= 0.20) {
            return "活跃基岩—砂砾泄水主槽：强劲水流持续下切并在河床分选出 "
                    + (cols.gravelTop() > cols.tillTop() ? "冲积砂砾" : "暴露河床基岩") + "，已启用巨砾防堵保护。";
        }
        if (expl.talusMetres() >= 0.75) {
            return "陡崖坡脚干落倒石堆：上方 " + rockDisplayNameZh(rock)
                    + " 崖壁突破 35° Culmann 极限崩落后沿休止角在坡脚堆砌成角砾碎石裙。";
        }
        if (expl.alluvialGravelMetres() + expl.alluvialSiltMetres() >= 0.35) {
            return "Exner 谷底冲积填积段：坡度趋缓导致水沙过饱和，砾石与粉砂在此沉降填充先存槽谷。";
        }
        if (expl.cutMassWastingMetres() >= 0.35 && totalCut >= 0.50) {
            return "块体失稳剥蚀崖壁疤痕：强烈岩崩/浅层板状滑塌剥去松散风化层，裸露出新鲜 " + rockDisplayNameZh(rock) + "。";
        }
        if (cols.snowBlocks() >= 1 || expl.snowWaterEquivalentMetres() >= 0.08) {
            return "此处保留较厚季节积雪。厚度来自本次降雪、搬运与融雪收支。";
        }
        if (expl.regolithMetres() >= 0.45) {
            return "缓坡冻融残积披盖：以原地机械冻裂风化与慢速坡面蠕移为主，" + rockDisplayNameZh(rock) + " 表面保留稳定残积层。";
        }
        return "常规高山寒冻剥蚀坡面：" + rockDisplayNameZh(rock) + " 抵抗风化与浅表水沙搬运达成准平衡。";
    }

    public static List<String> buildClimateReport(S2WorldNbt.Identity id, double wx, double wz, int blockY) {
        Objects.requireNonNull(id, "id");
        int eqZ = id.equatorZ();
        long waveSeed = id.planetWaveSeed();
        double baseLat = PlanetaryCoordinateSystem.baseLatitude(wz, eqZ);
        double waveDelta = RossbyWavePerturbation.sample(wx, wz, eqZ, waveSeed);
        double effLat = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz, eqZ, waveSeed);
        double eqKm = PlanetaryCoordinateSystem.distanceToEquatorKm(wz, eqZ);
        boolean north = PlanetaryCoordinateSystem.isNorthernHemisphere(wz, eqZ);

        L7ClimateFields.PhysicalFields fields = GlacialClimateForcing.sampleFields(wx, wz, id);
        TriCellAtmosphericCirculation.WindVector wind = fields.windVector();

        int trueH = PlanetaryCoordinateSystem.toTrueElevation(blockY);
        double annualTemp = fields.seaLevelTempC() - fields.lapseRate() * trueH;
        double coldTemp = L7ClimateFields.temperatureAtElevation(fields.seaLevelTempC(), fields.seasonalAmplitudeC(), blockY, true);
        double warmTemp = L7ClimateFields.temperatureAtElevation(fields.seaLevelTempC(), fields.seasonalAmplitudeC(), blockY, false);
        int elaM = ElevationMappingMatrix.effectiveElaMetres(id.climateThermalCode(), id.moistureClass());

        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "【L7 行星气候与环流剖析】 坐标 (%.1f, %.1f) | Y=%d (真实海拔 H=%dm)",
                wx, wz, blockY, trueH));
        lines.add(String.format(Locale.ROOT,
                "· 经线纬度: 几何=%.2f° %+5.2f°(Rossby波) = 有效 %.2f°%s | 距赤道=%.2f km (%s; 向北极=-Z, 向南极=+Z)",
                baseLat, waveDelta, Math.abs(effLat), effLat >= 0.0 ? "N" : "S",
                eqKm, north ? "北半球" : "南半球"));
        lines.add(String.format(Locale.ROOT,
                "· 大气环流风场: %s / %s | 风向=%.1f° 风速=%.1f m/s (u=%.1f, v=%.1f)",
                fields.cellType().zhName(), fields.windBelt().zhName(),
                wind.headingDeg(), wind.speed(), wind.u(), wind.v()));
        lines.add("· 气候分类: " + ClimateClassification.getFullClassificationCode(
                id.climateThermalCode(), id.moistureClass(), id.seasonCode()));
        lines.add(String.format(Locale.ROOT,
                "· 水热收支: 海平面 %.1f°C → 当地年均 %.1f°C (冷季 %.1f°C / 暖季 %.1f°C) | 水汽潜势=%.2f | 有效雪线 ELA=%dm (当前 %+dm)",
                fields.seaLevelTempC(), annualTemp, coldTemp, warmTemp,
                fields.moisturePotential(), elaM, trueH - elaM));
        if (S2MacroPatchEngine.hasConsistentGlacialClimate(id.model()))
            lines.add(String.format(Locale.ROOT,
                    "· ELA 条件气候重建: 区域气温偏移 %+.3f°C，降雪、消融、冰温与冻裂共用气温。参考 ELA 为无干季平地情景。",
                    GlacialClimateForcing.airTemperatureOffset(id)));
        lines.add("· 地理意义: " + ClimateClassification.getLaymanDescription(id.climateThermalCode(), id.moistureClass()));
        return lines;
    }

    public static Set<String> registeredFieldAndOperatorIds(S2MacroPatchEngine engine) {
        Set<String> ids = new LinkedHashSet<>();
        for (FieldKey key : FieldKey.registeredKeys()) {
            ids.add(key.id());
        }
        if (engine != null) {
            for (GeoOperator op : engine.solver().operators()) {
                ids.add(op.id());
            }
        }
        return ids;
    }

    public static List<String> buildFieldsReport(S2MacroPatchEngine engine, String optionalFilterId) {
        Objects.requireNonNull(engine, "engine");
        List<String> lines = new ArrayList<>();
        if (optionalFilterId != null && !optionalFilterId.isBlank()) {
            String filter = optionalFilterId.trim();
            for (FieldKey key : FieldKey.registeredKeys()) {
                if (key.id().equalsIgnoreCase(filter)) {
                    lines.add("【FieldKey 物理通道详情】 " + key.id() + " (slot #" + key.slot() + ")");
                    lines.add("· 守恒族 ConservationGroup: " + key.conservationGroup()
                            + " | 非负约束 nonNegative=" + key.nonNegative()
                            + " | 默认值=" + key.defaultValue());
                    List<String> readers = engine.solver().operators().stream()
                            .filter(op -> op.reads().contains(key)).map(GeoOperator::id).toList();
                    List<String> writers = engine.solver().operators().stream()
                            .filter(op -> op.writes().contains(key)).map(GeoOperator::id).toList();
                    lines.add("· 写入算子 (Writers): " + (writers.isEmpty() ? "无(外部/静态)" : String.join(", ", writers)));
                    lines.add("· 读取算子 (Readers): " + (readers.isEmpty() ? "仅终端投影" : String.join(", ", readers)));
                    return lines;
                }
            }
            for (GeoOperator op : engine.solver().operators()) {
                if (op.id().equalsIgnoreCase(filter)) {
                    lines.add("【GeoOperator 算子详情】 " + op.id());
                    lines.add(String.format(Locale.ROOT, "· 因果光环半径: %d 格 (4m) = %d 米",
                            op.causalHaloRings4m(), op.causalHaloRings4m() * 4));
                    lines.add("· 输入通道 Reads (" + op.reads().size() + "): "
                            + op.reads().stream().map(FieldKey::id).sorted().collect(Collectors.joining(", ")));
                    lines.add("· 写回通道 Writes (" + op.writes().size() + "): "
                            + op.writes().stream().map(FieldKey::id).sorted().collect(Collectors.joining(", ")));
                    return lines;
                }
            }
            lines.add("未找到名为 '" + filter + "' 的物理通道或算子，请使用 /geolab fields 查看全表。");
            return lines;
        }

        List<FieldKey> keys = FieldKey.registeredKeys();
        lines.add("【V5 开放物理场通道注册表 (FieldKey)】 共 " + keys.size() + " 项：");
        for (FieldKey key : keys) {
            lines.add(String.format(Locale.ROOT, "  [%02d] %-20s 守恒=%-16s 默认=%.2f 非负=%b",
                    key.slot(), key.id(), key.conservationGroup(), key.defaultValue(), key.nonNegative()));
        }

        MacroPatchSolver solver = engine.solver();
        int totalHalo = solver.totalHalo4m();
        int winSide = GeoStateWindow.CORE_NODES_SIDE + 2 * totalHalo;
        lines.add(String.format(Locale.ROOT,
                "【MacroPatchSolver 算子 DAG 拓扑】 %d 阶段 | 总光环=%d 环 (%dm) | 求解窗=%dx%d (%d 格点)",
                solver.operators().size(), totalHalo, totalHalo * 4, winSide, winSide, winSide * winSide));
        int step = 1;
        for (GeoOperator op : solver.operators()) {
            lines.add(String.format(Locale.ROOT, "  %d. %-36s halo=%2d 环 (%3dm) | R=%d W=%d",
                    step++, op.id(), op.causalHaloRings4m(), op.causalHaloRings4m() * 4,
                    op.reads().size(), op.writes().size()));
        }
        return lines;
    }

    public static List<String> buildPerfReport(
            S2MacroPatchEngine engine,
            int activeSearchPending,
            int maxSearchPending,
            boolean detailedOperators) {
        Objects.requireNonNull(engine, "engine");
        ByteBudgetSingleFlightCache.Metrics m = engine.cacheMetrics();
        RegionalPreparationExecutor.Metrics prep = RegionalPreparationExecutor.metrics();

        long totalAccess = m.hits() + m.loads();
        double hitRatePct = totalAccess == 0 ? 100.0 : (m.hits() * 100.0 / totalAccess);
        double budgetPct = m.budgetBytes() <= 0 ? 0.0 : (m.retainedBytes() * 100.0 / m.budgetBytes());
        double retainedMiB = m.retainedBytes() / (1024.0 * 1024.0);
        double budgetMiB = m.budgetBytes() / (1024.0 * 1024.0);

        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "【S2 MacroPatch 引擎运行态性能体检 (%s)】", engine.worldIdentity().model()));
        lines.add(String.format(Locale.ROOT,
                "· MacroPatch 缓存: 驻留 %d 片 (覆盖 %d 区块) | 内存 %.2f / %.2f MiB (%.1f%%)",
                m.retainedEntries(), m.retainedEntries() * 64L, retainedMiB, budgetMiB, budgetPct));
        lines.add(String.format(Locale.ROOT,
                "· 单飞与命中: hits=%d loads=%d (命中率 %.1f%%) | joins=%d | active=%d | completed=%d",
                m.hits(), m.loads(), hitRatePct, m.joins(), m.active(), m.completed()));
        lines.add(String.format(Locale.ROOT,
                "· 异常与压力: evictions=%d | rejected=%d | oversized=%d | failed=%d | lastWeight=%.1f KB | maxWeight=%.1f KB",
                m.evictions(), m.rejected(), m.oversized(), m.failed(),
                m.lastWeightBytes() / 1024.0, m.maximumWeightBytes() / 1024.0));
        lines.add(String.format(Locale.ROOT,
                "· 并发池: 指令异步队列 PENDING=%d/%d | RegionalPreparation active=%d queued=%d completed=%d",
                activeSearchPending, maxSearchPending, prep.active(), prep.queued(), prep.completed()));

        if (detailedOperators) {
            MacroPatchSolver solver = engine.solver();
            int side = GeoStateWindow.CORE_NODES_SIDE + 2 * solver.totalHalo4m();
            lines.add(String.format(Locale.ROOT,
                    "· 算子光环明细 (核心 33x33 + 2*%d = %dx%d = %d 格点/次):",
                    solver.totalHalo4m(), side, side, side * side));
            for (GeoOperator op : solver.operators()) {
                lines.add(String.format(Locale.ROOT, "    - %-36s halo=%2d 环 (%3dm)",
                        op.id(), op.causalHaloRings4m(), op.causalHaloRings4m() * 4));
            }
        }

        // Automated diagnostic hint
        if (m.failed() > 0 || m.rejected() > 0) {
            lines.add("· 诊断提示: 检测到缓存加载失败/并发拒绝 (failed=" + m.failed() + ", rejected=" + m.rejected() + ")，请核查服务端日志。");
        } else if (m.evictions() > 0 && hitRatePct < 70.0) {
            lines.add("· 诊断提示: LRU 驱逐频繁且命中率低于 70%，高速大跨度飞行正在反复触发冷 MacroPatch 重建。");
        } else if (m.active() > 8) {
            lines.add("· 诊断提示: 当前并发冷求解 active=" + m.active() + " 较高，可能伴随瞬时 GC 分配尖峰。");
        } else {
            lines.add("· 诊断提示: MacroPatch 单飞缓存工作在健康稳态。");
        }
        return lines;
    }

    public static List<String> buildStatusLines(
            S2WorldNbt.Identity id,
            String modelVersion,
            boolean lifecycleMatched,
            boolean hasMacroPatchDag) {
        Objects.requireNonNull(id, "id");
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT,
                "【GeoLab S2 世界身份与契约状态】 模型=%s (%s) | Lifecycle=%s",
                modelVersion, hasMacroPatchDag ? "Wave-1 宏分片 DAG" : "历史兼容模式",
                lifecycleMatched ? "已权威锁定 ✓" : "不匹配/未绑定 ⚠"));
        lines.add(String.format(Locale.ROOT,
                "· 种子与容器: seed=%d | Y=[%d, %d] (总高 %d, 海平面 Y=-1024 / H=0m) | 极赤尺度=%dm",
                id.seed(), id.minY(), id.minY() + id.height() - 1, id.height(), id.poleDistanceMetres()));
        lines.add(String.format(Locale.ROOT,
                "· 行星与气候: 出生纬度=%.2f° (Z_eq=%d) | waveSeed=%d | %s · %s · %s",
                id.spawnLatitudeDeg(), id.equatorZ(), id.planetWaveSeed(),
                id.climateThermalCode(), id.moistureClass(), id.seasonCode()));
        lines.add(String.format(Locale.ROOT,
                "· 专题与高差: 专题=%s | 骨架=%s (%s) | 区域高程 Y=[%d, %d] (H=[%d, %d]m)",
                id.terrainBelt(), skeletonDisplayNameZh(id.landformSkeleton()), id.landformSkeleton(),
                id.regionalMinY(), id.regionalMaxY(),
                PlanetaryCoordinateSystem.toTrueElevation(id.regionalMinY()),
                PlanetaryCoordinateSystem.toTrueElevation(id.regionalMaxY())));
        return lines;
    }
}
