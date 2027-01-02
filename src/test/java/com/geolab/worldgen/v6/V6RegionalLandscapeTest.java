package com.geolab.worldgen.v6;

import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import static com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS;

public final class V6RegionalLandscapeTest {
    private static final String RANGE = "DEEPLY_INCISED_RANGE";
    private static final String BLOCKS = "FAULT_BLOCK_ESCARPMENT";
    private static final String PLATEAU = "ELEVATED_ALPINE_PLATEAU";
    private static final GlaciatedAlpineModule MODULE = new GlaciatedAlpineModule();
    private static final V6ModuleRegistry REGISTRY = new V6ModuleRegistry().register(MODULE);

    private static V6WorldIdentity world(long seed, String belt, double latitude, String moisture,
                                         String season, String skeleton) {
        return new V6ClimateDraftSpec("DESIGNATED_SYSTEM", MODULE.moduleId(), belt, latitude,
                moisture, season, skeleton).resolveIdentity(seed, REGISTRY);
    }

    private static V6GeophysicalFieldSampler fields(V6WorldIdentity id) {
        return new V6GeophysicalFieldSampler(id, MODULE.designatedEnvelopeFor(id.climateThermalCode(),
                id.moistureClass(), id.mountainSkeleton()), 0);
    }

    public static void main(String[] args) {
        verifyClimates();
        verifyPairedStructure();
        verifyNetworkAndSeams();
        verifyChannelBanks();
        verifyNames();
        System.out.println("V6_REGIONAL_LANDSCAPE_OK");
    }

    private static void verifyClimates() {
        String[] zones = {"A", "B", "C", "Do", "Dc", "E", "F"};
        double[] lat = {5, 29, 28, 46.5, 42.5, 61, 71};
        int samples = 0;
        for (int i = 0; i < zones.length; i++) {
            var f = fields(world(917_213, zones[i], lat[i], i == 1 ? "Im-D_E" : "Im-B", "w", RANGE));
            var c = f.climateAt(0, 0);
            int warm = 0;
            for (int month = 1; month <= 12; month++) {
                if (RegionalLandscape.normal(c, 0, month).meanC() > 10) warm++;
            }
            if (zones[i].equals("F")) check(warm == 0, "polar lowland has a warm season");
            if (zones[i].equals("E")) check(warm >= 1 && warm <= 3, "subarctic lowland summer");
            double lowest = f.envelope().minValleyFloorM(), highest = f.envelope().maxSummitEnvelopeM();
            for (double height : new double[]{lowest, (highest + lowest) / 2, highest}) {
                double total = 0;
                for (int month = 1; month <= 12; month++) {
                    var normal = RegionalLandscape.normal(c, height, month);
                    check(normal.freezingNightC() < normal.meanC() && normal.meanC() < normal.daytimeC(), "diurnal span");
                    check(normal.snowFraction() >= 0 && normal.snowFraction() <= 1, "rain/snow partition");
                    total += normal.precipitationMm();
                    samples++;
                }
                check(Math.abs(total - c.annualPrecipMm()) < 1e-8, "annual input duplicated");
            }
            double freezing = (c.meanSeaLevelTempC() + c.seasonalAmpC()) / c.lapseRateCPerM();
            var n = RegionalLandscape.normal(c, freezing, 7);
            check(n.freezingNightC() < 0 && n.daytimeC() > 0, "daily freeze/thaw missing");
        }
        var south = fields(world(917_213, "Do", -46.5, "Im-A", "f", RANGE));
        check(RegionalLandscape.referenceMonth(south.climateAt(0, 0)) == 2, "southern reference month");
        var wet = fields(world(917_213, "Dc", 42.5, "Im-A", "f", RANGE));
        var dry = fields(world(917_213, "Dc", 42.5, "Im-D_E", "w", RANGE));
        var wetHistory = wet.landscape().history(0, 0, 3800);
        var dryHistory = dry.landscape().history(0, 0, 3800);
        check(wetHistory.formerElaM() == dryHistory.formerElaM() && wetHistory.scour() == dryHistory.scour()
                && wetHistory.supply() > dryHistory.supply(), "present climate rewrote former glaciation");
        int historic = 0, transfluences = 0;
        for (int gz = -12; gz <= 12; gz++) for (int gx = -12; gx <= 12; gx++) {
            var node = wet.landscape().network().node(gx, gz);
            var old = wet.landscape().formerFlow(node);
            var other = dry.landscape().formerFlow(dry.landscape().network().node(gx, gz));
            check(old.equals(other), "modern moisture changed former ice route");
            int x = node.worldX(), z = node.worldZ();
            check(TectonicSkeletonExtractor.evaluateBedrockElevationOnly(wet, x, z, CIRQUE_BASINS)
                    == TectonicSkeletonExtractor.evaluateBedrockElevationOnly(dry, x, z, CIRQUE_BASINS),
                    "modern moisture changed inherited bed at " + x + "," + z);
            if (!old.routed()) continue;
            var receiver = wet.landscape().network().node(old.nextX(), old.nextZ());
            check(old.surfaceM() > wet.landscape().formerFlow(receiver).surfaceM() && old.excessM() > 0,
                    "former ice route over unsupported divide");
            historic++;
            if (old.crossesDivide()) transfluences++;
        }
        check(historic > 0 && transfluences > 0, "no former ice routes across present divides");
        System.out.printf("REGIONAL_HISTORY preserved=625 former_edges=%d transfluences=%d%n", historic, transfluences);
        var high = fields(world(73, "B", 29, "Im-D_E", "w", BLOCKS));
        check(Math.abs(TectonicSkeletonExtractor.evaluateBedrockElevationOnly(high,-624,176,CIRQUE_BASINS)
                - TectonicSkeletonExtractor.evaluateBedrockElevationOnly(high,-592,176,CIRQUE_BASINS)) <= 260,
                "compound escarpment at the dry spawn");
        boolean above = false;
        for (int z = 0; z < 12000; z += 256) {
            if (high.localElaElevationM(0, z) <= 5024) continue;
            above = true;
            check(high.landscape().history(0, z, 5024).supply() == 0, "invented accumulation above carrier");
        }
        check(above, "absent high ELA control");
        System.out.println("REGIONAL_CLIMATE monthly_samples=" + samples);
    }

    private static void verifyPairedStructure() {
        for (long seed : new long[]{73, 51_338, 50_001}) {
            var range = fields(world(seed, "Dc", 42.5, "Im-B", "w", RANGE));
            var fault = fields(world(seed, "Dc", 42.5, "Im-B", "w", BLOCKS));
            var plateau = fields(world(seed, "Dc", 42.5, "Im-B", "w", PLATEAU));
            int changed = 0, lifted = 0, scarp = 0, back = 0;
            double front = 0, rear = 0, maxStep = 0, rangeSpan = 0, plateauSpan = 0;
            double[] rangeBed = grid(range), faultBed = grid(fault), plateauBed = grid(plateau);
            double[] previous = new double[64];
            for (int z = -1024; z < 1024; z += 32) {
                double prev = Double.NaN;
                for (int x = -1024; x < 1024; x += 32) {
                    int ix = (x + 1024) / 32;
                    int cell = ((z + 1024) / 32) * 65 + ix;
                    double a = rangeBed[cell], b = faultBed[cell], c = plateauBed[cell];
                    if (Math.round(a) != Math.round(b)) changed++;
                    if (Math.round(a) != Math.round(c)) lifted++;
                    if (z > -1024) maxStep = Math.max(maxStep, Math.abs(b - previous[ix]));
                    if (x > -1024) maxStep = Math.max(maxStep, Math.abs(b - prev));
                    previous[ix] = prev = b;
                    rangeSpan += Math.abs(a - rangeBed[cell + 1]);
                    plateauSpan += Math.abs(c - plateauBed[cell + 1]);
                    double distance = Math.abs(fault.landscape().faultDistanceM(x, z));
                    var crust = fault.crustAt(x, z);
                    double gradient = Math.hypot(crust.gradientX(), crust.gradientZ());
                    if (distance < 50) { front += gradient; scarp++; }
                    if (distance > 450) { rear += gradient; back++; }
                }
            }
            check(changed > 3000 && lifted > 3000 && maxStep <= 260, "skeleton geometry lost or discontinuous");
            // A transect centred on spawn need not cross any fault. Extend across
            // the entire mapped interfluve before comparing front and back slopes.
            var structure=fault.landscape().relief();
            var fold=structure.foldAt(0,0);
            for (int s=-1024;s<1024;s+=64) for (int t=(int)structure.centre(fold,s);
                    t<structure.centre(fold,s)+fold.right()-fold.low()+512;t+=32) {
                int x=structure.x(s,t),z=structure.z(s,t);
                double distance=Math.abs(fault.landscape().faultDistanceM(x,z));
                var crust=fault.crustAt(x,z);
                double gradient=Math.hypot(crust.gradientX(),crust.gradientZ());
                if (distance<50) { front+=gradient; scarp++; }
                if (distance>450) { rear+=gradient; back++; }
            }
            check(scarp > 0 && back > 0 && front / scarp > rear / back && rangeSpan > plateauSpan,
                    "wrong structural contrast: "+scarp+" "+back+" "+front/scarp+" "+rear/back
                            +" span="+rangeSpan+" plateau="+plateauSpan);
            System.out.printf(Locale.ROOT, "REGIONAL_PAIR seed=%d points=4096 faults=%d plateau=%d front/back=%.2f max_step=%.2f%n",
                    seed, changed, lifted, (front / scarp) / (rear / back), maxStep);
        }
    }

    private static double[] grid(V6GeophysicalFieldSampler fields) {
        double[] result = new double[64 * 65];
        int i = 0;
        for (int z = -1024; z < 1024; z += 32) for (int x = -1024; x <= 1024; x += 32) {
            result[i++] = TectonicSkeletonExtractor.evaluateBedrockElevationOnly(fields, x, z, CIRQUE_BASINS);
        }
        return result;
    }

    private static void verifyChannelBanks() {
        var engine = new V6PipelineEngine(hydrography(73,43,"Im-C"), REGISTRY);
        int count = 0;
        int[][] neighbours = {{-1,0},{0,1},{1,0},{0,-1}};
        for (int z = 1040; z <= 1151; z++) for (int x = 1296; x <= 1407; x++) {
            var column = engine.projectColumn(x, z);
            if (!column.hasFlowingWater()) continue;
            int head = column.waterSurfaceY();
            int bank = Integer.MAX_VALUE;
            for (int[] step : neighbours) {
                var other = engine.projectColumn(x + step[0], z + step[1]);
                if (other.hasSurfaceWater()) head = Math.max(head, other.waterSurfaceY());
                else bank = Math.min(bank, other.solidOrIceTopY());
            }
            check(bank >= head, "water can bypass a step at " + x + "," + z);
            count++;
        }
        check(count > 0 && engine.projectColumn(1378,1122).hasFlowingWater()
                && engine.projectColumn(1319,1123).hasFlowingWater(), "natural split channel lost");
        System.out.println("REGIONAL_BANKS tested=" + count);
    }

    // Hard-coded reference coordinates are from the archived format 16 world.
    private static V6WorldIdentity hydrography(long seed,double latitude,String moisture) {
        return new V6ClimateDraftSpec("DESIGNATED_SYSTEM",MODULE.moduleId(),"Dc",latitude,moisture,"w",RANGE)
                .resolveIdentity(seed,REGISTRY,V6WorldIdentity.HYDROGRAPHY_VERSION);
    }

    private static void verifyNetworkAndSeams() {
        var id = world(91_173, "Dc", 42.5, "Im-B", "w", RANGE);
        var engine = new V6PipelineEngine(id, REGISTRY);
        var a = engine.fieldBusForBlock(-1, -1);
        var b = engine.fieldBusForBlock(0, 0);
        var first = RegionalLandscape.from(a).network();
        var second = RegionalLandscape.from(b).network();
        int cross = 0, joins = 0, maxLength = 0;
        for (int z = -18; z <= 18; z++) for (int x = -18; x <= 18; x++) {
            var node = first.node(x, z);
            var reach = first.reach(x, z);
            check(reach.equals(second.reach(x, z)), "receiver depends on owning tile");
            var trace = first.trace(node, 64);
            check(trace.reachedSink(), "unresolved reference route");
            if (trace.steps() > 1) check(!first.trace(node, 1).reachedSink(), "bound mistaken for sink");
            maxLength = Math.max(maxLength, trace.steps());
            if (reach.inletCount() >= 2 && reach.junctionContrast() > 0) joins++;
            if (node.sink()) continue;
            var next = second.reach(node.nextX(), node.nextZ());
            check(next.node().elevationM() < node.elevationM() && next.progress() >= reach.progress(), "inverted reach");
            if (Math.floorDiv(node.nextX(), 16) != Math.floorDiv(node.x(), 16)
                    || Math.floorDiv(node.nextZ(), 16) != Math.floorDiv(node.z(), 16)) cross++;
        }
        check(cross > 0 && joins > 0 && maxLength >= 8, "missing cross-tile trunk and tributaries");
        var reference=fields(hydrography(91_173,42.5,"Im-B"));
        var oldNetwork=reference.landscape().network();
        var main = TectonicSkeletonExtractor.traceBed(reference, oldNetwork.node(-1, -18), 64);
        check(main.end().equals(oldNetwork.node(4,-14)) && main.status() == TectonicSkeletonExtractor.BedEnd.REGIONAL_MINIMUM
                && main.lengthM() > 1000, "cross-tile main valley lost");
        check(oldNetwork.node(0,-16).nextX() == 1 && oldNetwork.node(0,-16).nextZ() == -15
                && oldNetwork.reach(1,-15).inletCount() >= 2, "missing joined tributary");
        var obstruction = TectonicSkeletonExtractor.traceBed(reference, oldNetwork.node(-15,1), 64);
        check(obstruction.status() == TectonicSkeletonExtractor.BedEnd.OBSTRUCTED && obstruction.lengthM() == 0,
                "a rising bed was presented as a confirmed outlet");
        check(TectonicSkeletonExtractor.traceBed(reference, oldNetwork.node(-1,-18), 1).status()
                == TectonicSkeletonExtractor.BedEnd.LIMIT, "short survey mistaken for an outlet");
        int[][] marks = {{-2049,-1},{-2048,0},{-1025,-1},{-1024,0},{-513,-1},{-512,0},{-17,-1},{-16,0},{-1,0},{0,0}};
        var before = new java.util.ArrayList<com.geolab.worldgen.v6.spi.V6ColumnProfile>();
        for (int[] p : marks) before.add(engine.projectColumn(p[0], p[1]));
        engine.invalidateCaches();
        for (int i = marks.length - 1; i >= 0; i--) {
            var p = marks[i];
            check(before.get(i).equals(engine.projectColumn(p[0], p[1])), "post-eviction column drift");
        }
        System.out.printf("REGIONAL_NETWORK cross_tile=%d confluences=%d longest_steps=%d%n", cross, joins, maxLength);
    }

    private static void verifyNames() {
        var regimes = EnumSet.noneOf(RegionalLandscape.Regime.class);
        int horns = 0, v = 0, iceFree = 0, aretes = 0, neutral = 0;
        for (var id : new V6WorldIdentity[]{world(73,"B",29,"Im-D_E","w",BLOCKS),
                world(73,"Dc",42.5,"Im-B","w",RANGE), world(51_338,"Do",46.5,"Im-A","f",PLATEAU),
                world(917_213,"F",71,"Im-C","f",RANGE)}) {
            var f = fields(id);
            var gen = MODULE.createSynthesizer(id);
            var centres = new HashSet<Long>();
            for (int z = -1024; z < 1024; z += 32) for (int x = -1024; x < 1024; x += 32) {
                var s = TectonicSkeletonExtractor.sampleAt(f, x, z, CIRQUE_BASINS);
                var c = gen.synthesizeColumn(f, x, z, 0);
                regimes.add(s.region().history().regime());
                if (c.situationId().endsWith("_horn")) {
                    check(s.region().erodedSides() >= 3 && s.cirqueOpeningCount() >= 3, "horn without headwalls");
                    centres.add((Math.round(s.primarySummitX()) << 32) ^ Math.round(s.primarySummitZ()));
                }
                if (c.situationId().equals(AlpineSituation.KNIFE_EDGED_ARETE.situationId())) {
                    check(s.region().opposedHeadwalls(), "arete without bilateral erosion");
                    aretes++;
                }
                if (c.situationId().equals(AlpineSituation.BEDROCK_SPUR.situationId())) neutral++;
                if (c.situationId().equals(AlpineSituation.FLUVIAL_VALLEY.situationId())) {
                    check(c.depositType() != com.geolab.worldgen.geology.ScientificDepositType.GLACIAL_TILL,
                            "non-glacial stream received basal till");
                    v++;
                }
                if (s.region().history().regime() == RegionalLandscape.Regime.NON_GLACIAL
                        && s.region().inheritedScour() < 0.1) {
                    check(!c.situationId().contains("moraine") && !c.situationId().contains("tarn"), "orphan ice landform");
                    iceFree++;
                }
            }
            horns += centres.size();
            if (id.climateThermalCode().equals("B")) {
                check(!gen.synthesizeColumn(f,-990,-821,0).situationId().endsWith("_horn"), "dry reference peak");
            }
        }
        check(aretes > 0 && neutral > 0, "missing measured and neutral ridge examples");
        System.out.printf("REGIONAL_RIDGE bilateral=%d neutral=%d%n", aretes, neutral);
        check(horns > 0 && iceFree > 0 && v > 0 && regimes.size() == 3, "missing regional end member");
        var engine = new V6PipelineEngine(hydrography(73,42.5,"Im-B"),REGISTRY);
        var wet = engine.projectColumn(-195, 82);
        check(wet.hasStandingWater() && wet.depositThicknessBlocks() > 1, "missing wet reference");
        check(!engine.projectColumn(-840, -720).hasSurfaceWater(), "high leakage control");
        var legacy = new V6PipelineEngine(new V6ClimateDraftSpec("DESIGNATED_SYSTEM",MODULE.moduleId(),
                "Dc",42.5,"Im-B","w",RANGE).resolveIdentity(73,REGISTRY,14),REGISTRY);
        check(legacy.projectColumn(-275,-219).situationId().equals(AlpineSituation.UNRESOLVED_BASIN.situationId()),
                "legacy investigation changed");
        var flat = engine.projectColumn(-275,-219);
        check(flat.situationId().equals(AlpineSituation.INFILLED_BASIN.situationId()) && !flat.hasSurfaceWater()
                && flat.depositThicknessBlocks()>0, "sediment must occupy the filled basin");
        var bounds = new V6ObservationSearch.Bounds(-8192,-8192,8192,8192);
        var hit = V6ObservationSearch.searchSituation(engine,"active_valley_glacier_trunk",0,0,3072,bounds,()->false)
                .match().orElseThrow();
        var target = engine.projectColumn(hit.targetX(),hit.targetZ());
        check(target.iceThicknessBlocks() > target.subglacialCavityBlocks(), "locator returned exposed rock");
        var explanation = V6CommandDiagnostics.buildExplainReport(engine,-480,-64).lines();
        check(explanation.stream().anyMatch(line -> line.contains("净冰")), "missing observed ice thickness");
        System.out.printf("REGIONAL_NAMES horns=%d fluvial=%d non_glacial=%d glacier=%d,%d%n",horns,v,iceFree,
                hit.targetX(),hit.targetZ());
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
