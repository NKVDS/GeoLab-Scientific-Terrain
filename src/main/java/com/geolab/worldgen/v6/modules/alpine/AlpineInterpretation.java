// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;

/** The inspected voxel, the column and its surrounding landform are distinct observations. */
public final class AlpineInterpretation {
    private AlpineInterpretation() {}

    public record Observation(String host, String layer, String detail) {}

    public static Observation inspect(V6PipelineEngine engine, V6ColumnProfile c, int y) {
        int x = c.worldX(), z = c.worldZ();
        var fields = engine.fieldBusForBlock(x, z);
        var basin = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElse(null);
        String host = V6CommandDiagnostics.situationDisplayNameZh(c.situationId());
        var transfers = GlaciatedAlpineModule.transfers(engine.situationDomainForBlock(x, z));
        var patch = transfers == null ? null : transfers.cell(Math.floorDiv(x, AlpineSlopeTransfers.STEP),
                Math.floorDiv(z, AlpineSlopeTransfers.STEP));
        var situation = c.situationId();
        boolean bar = c.depositType() == ScientificDepositType.ALLUVIAL_GRAVEL
                && GlaciatedAlpineModule.isBar(engine.situationDomainForBlock(x, z), x, z);
        if (bar) host = "分汊河道 · 砾石心滩";
        else if (c.hasFlowingWater()) host = c.waterSurfaceY() - c.solidOrIceTopY() > 1
                ? "支谷跌水" : "谷底河段";
        else if (c.hasStandingWater() && c.iceThicknessBlocks() > 0) host = "冰面融水塘";
        else if (basin != null && basin.spillwayAt(x,z)) host = "冰斗 · 潜在泄水路径";
        else if (basin != null && basin.shoreAt(x,z)) host = "冰斗湖岸";
        if (patch != null && AlpineIceLedger.glacier(c)
                && (situation.endsWith("active_valley_glacier_trunk") || situation.endsWith("clean_retreating_ablation_tongue"))) {
            var s = com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.sampleAt(fields, x,z,
                    com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            if (AlpineMicroforms.brokenIceSupport(s.region().valley().grade(),c.localSlopeTan(),
                    s.supraElaIceSupply(),c.iceThicknessBlocks()) > 0.42) host = "陡坎破碎冰带候选";
        }
        if (situation.endsWith("terminal_and_recessional_moraine_loops"))
            host = c.depositType() == ScientificDepositType.GLACIAL_TILL ? "冰缘碛脊候选" : "冰缘谷地";
        var parcel = GlaciatedAlpineModule.rockfallAt(engine.situationDomainForBlock(x,z), x,z);
        if (parcel != null && parcel.startsAt(x,z)) host = "崩落源壁";
        else if (c.depositType() == ScientificDepositType.TALUS_BRECCIA && patch != null
                && (parcel != null || !engine.identity().usesAlpineTransfers() && transfers.cover(x,z).source() != null))
            host = "岩壁下倒石堆";
        if (c.depositType() == ScientificDepositType.GLACIAL_TILL && c.erraticClastBlocks() == 1
                && situation.endsWith("active_valley_glacier_trunk")) host = "谷冰川 · 汇冰中碛";
        if (situation.endsWith("relict_rock_glacier_tongue")) {
            host = "石冰川形态候选";
            if (patch != null) {
                var src = patch.source();
                var dest = transfers.receiver(src);
                host = switch (AlpineSurface.debrisMotion(patch.soil(), c.iceThicknessBlocks(), c.localSlopeTan(),
                        src.elevation() - dest.elevation())) {
                    case CREEP_CANDIDATE -> "石冰川 · 蠕动候选";
                    case TRANSITIONAL_CANDIDATE -> "石冰川 · 过渡候选";
                    case RELICT_CANDIDATE -> "石冰川 · 遗存候选";
                    case UNKNOWN -> "石冰川 · 活动性未决";
                };
            }
        }
        int ice = c.iceThicknessBlocks() - c.subglacialCavityBlocks();
        if (ice == 0 && (situation.endsWith("active_valley_glacier_trunk")
                || situation.endsWith("clean_retreating_ablation_tongue")
                || situation.endsWith("debris_mantled_semi_ablated_glacier")
                || situation.endsWith("geothermal_enhanced_collapsing_glacier")))
            host = "冰川地貌区 · 本柱无冰";
        int iceBase = c.mineralGroundTopY();
        boolean frozenFall = situation.endsWith("hanging_tributary_mouth") && ice > 0;
        String layer;
        if (y > c.topY()) layer = "地表上方";
        else if (y <= c.bedrockTopY()) {
            var rock = y == c.bedrockTopY() ? c.surfaceBedrock()
                    : y < c.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M ? c.basalBedrock()
                    : fields.lithologyAt(x, V6WorldIdentity.toTrueElevationMetres(y), z).rockType();
            layer = V6CommandDiagnostics.rockDisplayNameZh(rock) + "基岩";
        } else if (y > c.solidOrIceTopY()) {
            if (c.hasStandingWater()) layer = "静水";
            else if (c.hasFlowingWater()) layer = "流水";
            else if (patch != null && patch.slideInput() > patch.source().season().snow() * 0.5)
                layer = "雪崩补给积雪";
            else if (patch != null && patch.windInput() > patch.source().season().snow() * 0.2)
                layer = "风积雪";
            else layer = "晚夏积雪";
        } else if (y > iceBase && y <= iceBase + c.iceThicknessBlocks()) {
            if (y <= iceBase + c.subglacialCavityBlocks()) layer = y == iceBase + 1 ? "冰底融水" : "冰下空气";
            else if (frozenFall) layer = "冻结跌水";
            else if (situation.endsWith("relict_rock_glacier_tongue")) layer = "碎屑下冰体";
            else if (situation.endsWith("accumulation_firn_cirque") && y > iceBase + c.iceThicknessBlocks() - 3)
                layer = "粒雪区上层冰";
            else layer = "冰川冰";
        } else if (c.erraticClastBlocks() > 0 && y == (c.icePhase() == V6ColumnProfile.IcePhase.DEBRIS_MANTLED_ICE_CORE
                ? c.solidOrIceTopY() : iceBase)) {
            layer = V6CommandDiagnostics.rockDisplayNameZh(c.erraticClastRock()) + "岩块";
        } else layer = V6CommandDiagnostics.depositDisplayNameZh(c.depositType());

        String details = "基岩顶 " + c.bedrockTopY() + " · 堆积 " + c.depositThicknessBlocks()
                + " m · 净冰 " + ice + " m";
        if (c.hasSurfaceWater()) details += " · 水深 " + (c.waterSurfaceY() - c.solidOrIceTopY()) + " m";
        if (bar || c.hasFlowingWater()) details += " · 区域源汇待查";
        else if (ice > 0 && !frozenFall) details += " · 进退未定";
        if (patch != null && !c.hasSurfaceWater()) details += " · " + ground(patch.soil());
        if (c.subglacialCavityBlocks() > 0) details += " · 冰底空腔 " + c.subglacialCavityBlocks() + " m";
        return new Observation(host, layer, details);
    }

    private static String ground(AlpineSurface.Soil soil) {
        return switch (soil.ground()) {
            case LIKELY_PERMAFROST -> "可能多年冻土";
            case UNCERTAIN -> "冻土未决";
            case SEASONAL_FROST -> "季节冻结候选";
            case UNFROZEN -> "未冻地候选";
        };
    }

    public static void explain(V6PipelineEngine engine, V6ColumnProfile c, java.util.List<String> lines) {
        int x = c.worldX(), z = c.worldZ();
        var data = inspect(engine, c, c.topY());
        lines.add("· [地貌与顶层] " + data.host() + " · " + data.layer());
        var graph = GlaciatedAlpineModule.transfers(engine.situationDomainForBlock(x, z));
        if (graph == null) return;
        var cell = graph.cell(Math.floorDiv(x, AlpineSlopeTransfers.STEP), Math.floorDiv(z, AlpineSlopeTransfers.STEP));
        var src = cell.source();
        var dest = graph.receiver(src);
        var soil = cell.soil();
        var season = src.season();
        var locale = java.util.Locale.ROOT;
        lines.add(String.format(locale, "· [32 m 坡面单元] 晚夏零度层 %.0f m，雨雪各半高度 %.0f m，日照指数 %.2f",
                season.referenceZeroM(), season.referenceSnowM(), season.radiation()));
        lines.add(String.format(locale, "· [年收支，mm 水当量] 雨 %.0f，雪 %.0f，风入/出 %.0f/%.0f，雪崩入/出 %.0f/%.0f，融化 %.0f，升华 %.0f，结余 %.0f",
                season.rain(), season.snow(), cell.windInput(),src.windSnow(),cell.slideInput(),src.slideSnow(),
                cell.water().melt(), cell.water().sublimation(), cell.water().residual()));
        lines.add(String.format(locale, "· [地温情景] %s，%.1f ± %.1f°C，潜在含冰 %.0f%%，冻裂指数 %.2f%s",
                ground(soil), soil.temperatureC(), soil.uncertaintyC(), 100 * soil.iceFraction(),soil.cracking(),
                Double.isFinite(soil.thawDepth()) ? String.format(locale,"，活动层估计 %.1f m",soil.thawDepth()) : ""));
        if (src.windSnow() > 0) lines.add(String.format(locale,
                "· [吹雪去向] 接收单元中心 (%d,%d)", AlpineSlopeTransfers.center(src.windI()),
                AlpineSlopeTransfers.center(src.windJ())));
        if (src.rockDepth() > 0 || src.slideSnow() > 0) lines.add(String.format(locale,
                "· [顺坡路径] 供屑潜力 %.2f m，%d 段，%s (%d,%d)", src.rockDepth(),graph.route(src).size()-1,
                dest.grade() > 0.44 ? "截断处，后续未决" : "缓坡单元中心",
                AlpineSlopeTransfers.center(dest.i()), AlpineSlopeTransfers.center(dest.j())));
        var parcel = GlaciatedAlpineModule.rockfallAt(engine.situationDomainForBlock(x,z),x,z);
        if (parcel != null) {
            lines.add(String.format(locale,"· [本期崩落] 源壁 (%d,%d) → 堆积 (%d,%d)，%s %d m³",
                    parcel.wallX(),parcel.wallZ(),parcel.footX(),parcel.footZ(),
                    V6CommandDiagnostics.rockDisplayNameZh(parcel.rock()),parcel.blocks()));
        } else if (!engine.identity().usesAlpineTransfers() && c.depositType() == ScientificDepositType.TALUS_BRECCIA) {
            var donor = graph.cover(x,z).source();
            if (donor != null) lines.add(String.format(locale,"· [倒石堆] 供屑单元中心 (%d,%d) · %s",
                    AlpineSlopeTransfers.center(donor.i()), AlpineSlopeTransfers.center(donor.j()),
                    V6CommandDiagnostics.rockDisplayNameZh(donor.rock())));
        }
        if (AlpineIceLedger.glacier(c)) {
            var balance = AlpineIceLedger.account(engine,c);
            lines.add(String.format(locale,"· [冰体年量情景] 积累 %.0f，表融 %.0f，底融上限 %.1f，净值 %+.0f mm 水当量",
                    balance.accumulationMm(),balance.surfaceLossMm(),balance.basalLossMm(),balance.changeMm()));
            lines.add(String.format(locale,"· [冰床] 压力熔点 %.3f°C，%s，%s，速度与末端进退未决",
                    balance.pressureMeltingC(),balance.warmBed() ? "可能达熔点" : "冷底候选",
                    AlpineIceLedger.downhillContact(engine,c) ? "邻柱向低处连续，仅运动候选" : "无局地下行证据"));
        }
    }
}
