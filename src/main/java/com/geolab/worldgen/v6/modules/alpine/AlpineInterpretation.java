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
        if (situation.endsWith("unresolved_basin"))
            host = c.localSlopeTan() > 0.85 ? "冰斗岩壁" : "冰斗坡面";
        if (bar) host = "分汊河道 · 砾石心滩";
        else if (c.hasFlowingWater() && !situation.endsWith("lake_outlet") && !situation.endsWith("spring")
                && !situation.endsWith("mountain_stream") && !situation.endsWith("losing_stream")
                && !situation.endsWith("step_pool"))
            host = c.waterSurfaceY() - c.solidOrIceTopY() > 1 ? "支谷跌水"
                    : situation.endsWith("braided_channel") ? "辫状河汊" : "谷底河段";
        else if (c.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED) host = "冰封冰斗湖";
        else if (c.hasStandingWater() && c.iceThicknessBlocks() > 0) host = "冰面融水塘";
        else if (basin != null && basin.wetAt(x,z))
            host = basin.report().belowSill() ? "低水位冰斗湖" : "冰斗湖";
        else if (basin != null && basin.shoreAt(x,z)) host = "冰斗湖岸";
        if (patch != null && AlpineIceLedger.glacier(c)
                && (situation.endsWith("active_valley_glacier_trunk") || situation.endsWith("clean_retreating_ablation_tongue"))) {
            var s = com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.sampleAt(fields, x,z,
                    com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS);
            if (AlpineMicroforms.brokenIceSupport(s.region().valley().grade(),c.localSlopeTan(),
                    s.supraElaIceSupply(),c.iceThicknessBlocks()) > 0.42) host = "陡坎裂隙冰带";
        }
        if (situation.endsWith("terminal_and_recessional_moraine_loops"))
            host = c.depositType() == ScientificDepositType.GLACIAL_TILL
                    ? (c.depositThicknessBlocks() >= 3 && crest(engine,c) ? "冰碛垄" : "冰缘堆积带") : "冰缘谷地";
        var parcel = GlaciatedAlpineModule.rockfallAt(engine.situationDomainForBlock(x,z), x,z);
        if (parcel != null && parcel.startsAt(x,z)) host = "崩落源壁";
        else if (c.depositType() == ScientificDepositType.TALUS_BRECCIA && patch != null
                && (parcel != null || !engine.identity().usesAlpineTransfers() && transfers.cover(x,z).source() != null))
            host = "岩壁下倒石堆";
        if (c.depositType() == ScientificDepositType.GLACIAL_TILL && c.erraticClastBlocks() == 1
                && situation.endsWith("active_valley_glacier_trunk")) host = "谷冰川 · 汇冰中碛";
        if (situation.endsWith("relict_rock_glacier_tongue"))
            host = c.iceThicknessBlocks() > 0 ? "含冰石冰川舌" : c.depositThicknessBlocks() > 0 ? "块石堆积舌" : "岩坡";
        int ice = c.iceThicknessBlocks() - c.subglacialCavityBlocks();
        if (ice == 0 && (situation.endsWith("active_valley_glacier_trunk")
                || situation.endsWith("clean_retreating_ablation_tongue")
                || situation.endsWith("debris_mantled_semi_ablated_glacier")
                || situation.endsWith("geothermal_enhanced_collapsing_glacier")))
            host = "冰川地貌区 · 本柱无冰";
        if (c.subsystemId().equals("MOUNTAIN_VALLEY"))
            host=V6CommandDiagnostics.situationDisplayNameZh(c.situationId());
        int iceBase = c.mineralGroundTopY();
        boolean frozenFall = situation.endsWith("hanging_tributary_mouth") && ice > 0;
        String layer;
        if (y > c.topY()) layer = "地表上方";
        else if (c.plant()!=V6ColumnProfile.Plant.NONE && y==c.topY()) layer=c.plant().label();
        else if (c.groundIceDepth()>0 && y==c.solidOrIceTopY()-c.groundIceDepth()) layer="埋藏土冰层";
        else if (c.groundwaterY()!=V6ColumnProfile.NO_WATER && y==c.groundwaterY()) layer="裂隙地下水";
        else if (y <= c.bedrockTopY()) {
            var rock = y == c.bedrockTopY() ? c.surfaceBedrock()
                    : y < c.bedrockTopY() - V6ColumnProfile.STRATA_DEPTH_M ? c.basalBedrock()
                    : fields.lithologyAt(x, V6WorldIdentity.toTrueElevationMetres(y), z).rockType();
            layer = V6CommandDiagnostics.rockDisplayNameZh(rock) + "基岩";
        } else if (y > c.solidOrIceTopY()) {
            if (c.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED)
                layer=y==c.waterSurfaceY() ? "湖冰" : "冰下静水";
            else if (c.hasStandingWater()) layer = "静水";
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
        } else if (y==c.solidOrIceTopY() && c.groundCover()!=V6ColumnProfile.Cover.NONE)
            layer=c.groundCover().label();
        else layer = V6CommandDiagnostics.depositDisplayNameZh(c.depositType());

        String details = "基岩顶 " + c.bedrockTopY() + " · 堆积 " + c.depositThicknessBlocks()
                + " m · 净冰 " + ice + " m";
        if (c.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED)
            details += " · 湖冰 1 m · 冰下水深 " + (c.waterSurfaceY()-c.solidOrIceTopY()-1) + " m";
        else if (c.hasSurfaceWater()) details += " · 水深 " + (c.waterSurfaceY() - c.solidOrIceTopY()) + " m";
        if (c.hasFlowingWater()) details += " · 河床 Y=" + c.solidOrIceTopY();
        if (c.groundwaterY()!=V6ColumnProfile.NO_WATER) details += " · 裂隙水 Y=" + c.groundwaterY();
        if (c.plant()!=V6ColumnProfile.Plant.NONE) details+=" · "+c.plant().label();
        if (c.groundIceDepth()>0) details+=" · 土冰埋深 "+c.groundIceDepth()+" m";
        if (basin!=null && basin.report().stage()!=null && basin.report().stage().control()!=null
                && (basin.footprintAt(x,z) || basin.shoreAt(x,z) || basin.seepAt(x,z)))
            details+=" · "+basin.report().stage().control().label;
        if (c.subglacialCavityBlocks() > 0) details += " · 冰底空腔 " + c.subglacialCavityBlocks() + " m";
        return new Observation(host, layer, details);
    }

    private static boolean crest(V6PipelineEngine engine, V6ColumnProfile c) {
        int x=c.worldX(), z=c.worldZ(), y=c.solidOrIceTopY();
        for (int i=0; i<4; i++) {
            int dx=i==1 ? 0 : 6, dz=i==0 ? 0 : i==3 ? -6 : 6;
            if (engine.projectColumn(x+dx,z+dz).solidOrIceTopY() <= y-2
                    && engine.projectColumn(x-dx,z-dz).solidOrIceTopY() <= y-2) return true;
        }
        return false;
    }

    private static String ground(AlpineSurface.Soil soil) {
        return switch (soil.ground()) {
            case LIKELY_PERMAFROST -> "多年冻结温度区";
            case UNCERTAIN -> "冻结过渡温度区";
            case SEASONAL_FROST -> "季节冻融区";
            case UNFROZEN -> "无冻期土壤";
        };
    }

    public static void explain(V6PipelineEngine engine, V6ColumnProfile c, java.util.List<String> lines) {
        int x = c.worldX(), z = c.worldZ();
        var data = inspect(engine, c, c.topY());
        lines.add("· [地貌与顶层] " + data.host() + " · " + data.layer());
        var graph = GlaciatedAlpineModule.transfers(engine.situationDomainForBlock(x, z));
        if (graph == null) return;
        var reach = engine.identity().usesRangeNetwork() ? null
                : GlaciatedAlpineModule.runoffAt(engine.situationDomainForBlock(x,z),x,z);
        if (engine.identity().usesRangeNetwork()) {
            var bus=engine.fieldBusForBlock(x,z);
            var frame=com.geolab.worldgen.v6.prebatch.RegionalLandscape.from(bus);
            var ranges=frame.ranges();
            var p=ranges==null ? null : ranges.at(x,z);
            var valley=frame.relief()==null ? null : frame.relief().at(x,z);
            if (valley!=null && valley.floor()) {
                var info=AlpineReach.evidence(bus,frame.relief(),valley);
                var a=valley.axis();
                var target=valley.lateral() ? valley.inlet().mouth() : frame.relief().axis(a.transverse(),a.low());
                int t=(int)Math.round(target.centre());
                lines.add("· [山谷] "+(valley.lateral()?"汇口":"低地")+" ("
                        +frame.relief().x(target.s(),t)+","+frame.relief().z(target.s(),t)+") · "
                        +info.feed().label+" · "+info.supply().label);
                if (c.situationId().endsWith("flood_plain")) lines.add("· 缓坡可受洪水漫淹，细粒沉积厚 "+c.depositThicknessBlocks()+" m");
            } else if (p!=null && p.floor()) {
                var evidence=AlpineRunoff.region(bus,ranges,p);
                var target=p.branch() ? ranges.axis(p.axis().belt(),p.junction().station())
                        : ranges.axis(p.axis().belt(),p.axis().low());
                int t=(int)Math.round(target.centre());
                lines.add("· [山系谷网] "+(p.branch()?"支谷汇口":"主谷低点")+" ("
                        +ranges.x(target.station(),t)+","+ranges.z(target.station(),t)+") · "
                        +evidence.supply().label+(evidence.confluence()?" · 两谷汇流":""));
                if (c.situationId().endsWith("wet_flood_plain")) lines.add("· 临水缓地留存细粒沉积，湿润河漫滩");
            } else {
                var n=frame.network().node(Math.floorDiv(x,128),Math.floorDiv(z,128));
                var evidence=AlpineRunoff.local(bus,n,graph.at(n.worldX(),n.worldZ()));
                lines.add("· [支沟补给] "+evidence.supply().label+(evidence.spring()?" · 透水层下缘返泉条件":"")
                        +(evidence.infiltration()?" · 可下渗":"")+(n.sink()?" · 局地地形低点":""));
            }
        }
        if (reach!=null) {
            var source=reach.local();
            lines.add(String.format(java.util.Locale.ROOT,
                    "· [128 m 谷网单元，m³/年] 降雨 %.0f，融雪 %.0f，融冰 %.0f，湖溢 %.0f，蒸散 %.0f，入渗 %.0f",
                    source.rain(),source.melt(),source.iceLoss(),source.lakeOverflow(),source.evaporation(),source.recharge()));
            lines.add(String.format(java.util.Locale.ROOT,
                    "· [上下游] %d 个单元，地表入/出 %.0f/%.0f，地下入/出 %.0f/%.0f，返泉 %.0f，留存 %.0f",
                    reach.sources(),reach.incoming(),reach.outgoing(),reach.groundwaterIn(),reach.groundwaterOut(),
                    reach.spring(),reach.retained()));
            if (engine.identity().usesHydrography()) {
                if (source.lakeRecharge()>0 || source.diffuseOverflow()>0)
                    lines.add(String.format(java.util.Locale.ROOT,
                            "· [湖盆交换，m³/年] 湖底补入地下水 %.0f · 无整格明渠的溢流 %.0f",
                            source.lakeRecharge(),source.diffuseOverflow()));
                lines.add(String.format(java.util.Locale.ROOT,
                        "· [分流，m³/年] 河床下渗 %.0f · 地下留存 %.0f · 地表留存 %.0f",
                        reach.channelLoss(),reach.aquiferStorage(),reach.retained()-reach.aquiferStorage()));
                var n=source.node();
                lines.add(n.sink() ? "· [谷网] 内流汇水终点" : "· [谷网] 下游单元中心 ("
                        + (n.nextX()*128+64) + "," + (n.nextZ()*128+64) + ")");
                if (reach.upstreamCutoffs()>0) lines.add("· 上游调查范围外另有 " + reach.upstreamCutoffs() + " 条来水支路");
            }
        }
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
                dest.grade() > 0.44 ? "调查边界" : "缓坡单元中心",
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
            lines.add(String.format(locale,"· [冰床] 压力熔点 %.3f°C，%s，%s",
                    balance.pressureMeltingC(),balance.warmBed() ? "热量可达熔点" : "冷底热条件",
                    AlpineIceLedger.downhillContact(engine,c) ? "邻柱向低处连续" : "无局地下行证据"));
        }
    }
}
