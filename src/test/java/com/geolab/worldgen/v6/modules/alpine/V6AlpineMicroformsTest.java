package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor.SkeletonSample;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.mainbatch.V6MainChecker;
import com.geolab.worldgen.v6.modules.alpine.AlpineMicroforms.PondCandidate;
import com.geolab.worldgen.v6.modules.alpine.AlpineMicroforms.PondSurface;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.AlpinePointContext;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.CrustSample;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.GeothermalSample;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.Lithology3DSample;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.MagmaIntrusionSample;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.TectonicStressSample;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.spi.MacroLandformModule.DomainSynthesizer;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.IcePhase;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.SurfaceWaterKind;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class V6AlpineMicroformsTest {
    private static final long SEED = 51621L;
    private static int checks;

    private V6AlpineMicroformsTest() {}

    public static void main(String[] args) {
        verifyTransverseIceCuts();
        verifyDebrisAndMeltRunnels();
        verifyMoraineBreachAndTalusRepose();
        verifyContainedPondOnly();
        if (args.length > 0 && "--natural".equals(args[0])) verifyNaturalMicroformWitnesses();
        if (args.length > 0 && "--drainage".equals(args[0])) verifyNaturalDrainage();
        if (args.length > 0 && "--portals".equals(args[0])) verifyNaturalPortals();
        System.out.println("V6_ALPINE_MICROFORMS_OK checks=" + checks);
    }

    private static void verifyNaturalPortals() {
        var module = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Dc", 43.0,
                "Im-C", "w", "DEEPLY_INCISED_RANGE");
        int cavities = 0;
        int geothermalGlacier = 0;
        int thickGeothermalIce = 0;
        int maximumCavity = 0;
        for (long seed : new long[] {73L, 50_001L, 51_338L, 54_012L}) {
            var id = draft.resolveIdentity(seed, registry, 11);
            var bus = new V6GeophysicalFieldSampler(id,
                    module.designatedEnvelopeFor(id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton()), 0);
            var synthesizer = module.createSynthesizer(id);
            for (int z = -1536; z <= 1536; z += 8) {
                for (int x = -1536; x <= 1536; x += 8) {
                    if (bus.geothermalAt(x, z).heatFluxMwM2() < 105.0) continue;
                    var column = synthesizer.synthesizeColumn(bus, x, z, 0);
                    if (column.situationId().equals(AlpineSituation.GEOTHERMAL_ENHANCED_COLLAPSING_GLACIER.situationId())) {
                        geothermalGlacier++;
                        if (column.iceThicknessBlocks() >= 6) thickGeothermalIce++;
                        maximumCavity = Math.max(maximumCavity, column.subglacialCavityBlocks());
                        for (int rz = z - 16; rz <= z + 16; rz++) {
                            for (int rx = x - 16; rx <= x + 16; rx++) {
                                var refined = synthesizer.synthesizeColumn(bus, rx, rz, 0);
                                maximumCavity = Math.max(maximumCavity, refined.subglacialCavityBlocks());
                                if (refined.subglacialCavityBlocks() >= 2
                                        && refined.iceThicknessBlocks() - refined.subglacialCavityBlocks() >= 4) {
                                    cavities++;
                                    if (hasOpenCaveRoute(synthesizer, bus, refined)) {
                                        System.out.println("[V6-PORTAL] seed=" + seed + " x=" + rx + " z=" + rz
                                                + " cavitiesExamined=" + cavities);
                                        check(true, "A natural geothermal cavity has a supported roof and an open exterior route");
                                        return;
                                    }
                                }
                            }
                        }
                    }
                    if (column.subglacialCavityBlocks() < 2
                            || column.iceThicknessBlocks() - column.subglacialCavityBlocks() < 4) continue;
                    cavities++;
                    if (hasOpenCaveRoute(synthesizer, bus, column)) {
                        System.out.println("[V6-PORTAL] seed=" + seed + " x=" + x + " z=" + z
                                + " cavitiesExamined=" + cavities);
                        check(true, "A geothermal ice cavity has a real air route to the exterior beneath a supported roof");
                        return;
                    }
                }
            }
        }
        throw new AssertionError("No open geothermal portal found; cavitiesExamined=" + cavities
                + ", geothermalGlacier=" + geothermalGlacier + ", thickIce=" + thickGeothermalIce
                + ", maxCavity=" + maximumCavity);
    }

    private static boolean hasOpenCaveRoute(DomainSynthesizer synthesizer, FoundationFieldBus bus,
                                            V6ColumnProfile start) {
        int base = start.bedrockTopY() + start.depositThicknessBlocks() + start.erraticClastBlocks();
        var columns = new HashMap<Long, V6ColumnProfile>();
        var seen = new HashSet<String>();
        var queue = new ArrayDeque<int[]>();
        queue.add(new int[]{start.worldX(), base + 2, start.worldZ()});
        while (!queue.isEmpty() && seen.size() < 20_000) {
            int[] point = queue.removeFirst();
            if (Math.abs(point[0] - start.worldX()) > 20 || Math.abs(point[2] - start.worldZ()) > 20
                    || Math.abs(point[1] - base) > 8) continue;
            if (!seen.add(point[0] + "," + point[1] + "," + point[2])) continue;
            long key = ((long) point[0] << 32) ^ (point[2] & 0xFFFF_FFFFL);
            var column = columns.computeIfAbsent(key,
                    unused -> synthesizer.synthesizeColumn(bus, point[0], point[2], 0));
            if (point[1] > column.topY()) {
                System.out.println("[V6-PORTAL-PATH] start=" + start.worldX() + "," + (base + 2) + "," + start.worldZ()
                        + " exit=" + point[0] + "," + point[1] + "," + point[2]
                        + " roof=" + (start.iceThicknessBlocks() - start.subglacialCavityBlocks())
                        + " visited=" + seen.size());
                return true;
            }
            int iceBase = column.bedrockTopY()
                    + (column.icePhase() == IcePhase.DEBRIS_MANTLED_ICE_CORE ? 0
                        : column.depositThicknessBlocks() + column.erraticClastBlocks());
            if (point[1] < iceBase + 2 || point[1] > iceBase + column.subglacialCavityBlocks()) continue;
            queue.add(new int[]{point[0] - 1, point[1], point[2]});
            queue.add(new int[]{point[0] + 1, point[1], point[2]});
            queue.add(new int[]{point[0], point[1], point[2] - 1});
            queue.add(new int[]{point[0], point[1], point[2] + 1});
            queue.add(new int[]{point[0], point[1] - 1, point[2]});
            queue.add(new int[]{point[0], point[1] + 1, point[2]});
        }
        return false;
    }

    private static void verifyNaturalDrainage() {
        var module = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Dc", 43.0,
                "Im-C", "w", "DEEPLY_INCISED_RANGE");
        int connections = 0;
        int naturalSplits = 0;
        int hangingDrops = 0;
        int iceFalls = 0;
        for (long seed : new long[] {73L, 50_001L, 51_338L, 74L, 50_002L}) {
            if (seed == 74L) draft = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                    "A", 8.0, "Im-A", "f", "DEEPLY_INCISED_RANGE");
            var id = draft.resolveIdentity(seed, registry, 11);
            var bus = new V6GeophysicalFieldSampler(id,
                    module.designatedEnvelopeFor(id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton()), 0);
            var synthesizer = module.createSynthesizer(id);
            if (seed == 73L) {
                var previous = synthesizer.synthesizeColumn(bus, 1750, 1364, 0);
                System.out.println("[V6-DRAINAGE] previousNativePoint=" + previous.surfaceWaterKind()
                        + " floor=" + previous.bedrockTopY() + " water=" + previous.waterSurfaceY());
            }
            int thisSeed = 0;
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    var edges = synthesizer.auditConnections(bus, x * 1024, z * 1024,
                            (x + 1) * 1024, (z + 1) * 1024, 0);
                    for (var edge : edges) {
                        var source = synthesizer.synthesizeColumn(bus, edge.sourceX(), edge.sourceZ(), 0);
                        var target = synthesizer.synthesizeColumn(bus, edge.targetX(), edge.targetZ(), 0);
                        check(source.surfaceWaterKind() == SurfaceWaterKind.FLOWING
                                        && target.surfaceWaterKind() == SurfaceWaterKind.FLOWING,
                                "Every actual drainage edge has flowing water at both ends");
                        check(source.bedrockTopY() == edge.sourceFloorY() && target.bedrockTopY() == edge.targetFloorY(),
                                "Proof floors equal actual generated endpoint floors");
                        check(source.provenance().equals(synthesizer.expectedUpstreamProvenance(bus,
                                        source.worldX(), source.worldZ())),
                                "Channel cargo is independently recoverable from the drainage graph");
                        if (thisSeed++ == 0) System.out.println("[V6-DRAINAGE] seed=" + seed
                                + " source=" + edge.sourceX() + "," + edge.sourceZ()
                                + " target=" + edge.targetX() + "," + edge.targetZ()
                                + " floor=" + source.bedrockTopY() + " water=" + source.waterSurfaceY());
                        connections++;
                        int midX = Math.floorDiv(edge.sourceX() + edge.targetX(), 2);
                        int midZ = Math.floorDiv(edge.sourceZ() + edge.targetZ(), 2);
                        boolean acrossX = Math.abs(edge.sourceZ() - edge.targetZ()) > Math.abs(edge.sourceX() - edge.targetX());
                        boolean wet = false;
                        int runs = 0;
                        for (int d = -9; d <= 9; d++) {
                            var point = synthesizer.synthesizeColumn(bus, midX + (acrossX ? d : 0),
                                    midZ + (acrossX ? 0 : d), 0);
                            if (!wet && point.hasFlowingWater()) runs++;
                            wet = point.hasFlowingWater();
                        }
                        if (runs == 2) {
                            naturalSplits++;
                            System.out.println("[V6-DRAINAGE] split seed=" + seed + " mid=" + midX + "," + midZ
                                    + " source=" + edge.sourceX() + "," + edge.sourceZ());
                        }
                    }
                }
            }
            System.out.println("[V6-DRAINAGE] seed=" + seed + " connections=" + thisSeed);
            var network = ((GlaciatedAlpineModule.AlpineDomainSynthesizer) synthesizer).drainage(bus);
            for (int az = -8; az <= 8; az++) {
                for (int ax = -8; ax <= 8; ax++) {
                    for (var fall : network.cascadesAtWindow(ax * 1024, az * 1024)) {
                        var reach = synthesizer.synthesizeColumn(bus, fall.x(), fall.z(), 0);
                        var lip = synthesizer.synthesizeColumn(bus, fall.x() + fall.dx(), fall.z() + fall.dz(), 0);
                        var outlet = synthesizer.synthesizeColumn(bus, fall.x() - fall.dx(), fall.z() - fall.dz(), 0);
                        check(lip.topY() == fall.head() && reach.topY() == fall.head() && outlet.hasFlowingWater()
                                && outlet.waterSurfaceY() == fall.floor() + 1, "Waterfall source, face and receiver must connect");
                        check(fall.frozen() ? reach.iceThicknessBlocks() >= 3 && !reach.hasFlowingWater()
                                : reach.hasFlowingWater() && reach.iceThicknessBlocks() == 0, "Wrong cascade phase");
                        System.out.println("[V6-DROP] seed=" + seed + " at=" + fall.x() + "," + fall.z()
                                + " drop=" + (fall.head() - fall.floor() - 1) + " ice=" + reach.iceThicknessBlocks());
                        hangingDrops++;
                        if (fall.frozen()) iceFalls++;
                    }
                }
            }
        }
        check(connections > 0, "Natural revised terrain must contain a physically proved flowing channel");
        check(naturalSplits > 0, "Natural terrain must publish both branches with an intervening dry bar");
        System.out.println("[V6-DROP] natural=" + hangingDrops + " iceFalls=" + iceFalls);
        check(iceFalls > 0 && hangingDrops > iceFalls, "Need natural examples of both phases");
    }

    private static void verifyNaturalMicroformWitnesses() {
        var module = new GlaciatedAlpineModule();
        var registry = new V6ModuleRegistry().register(module);
        var drafts = new V6ClimateDraftSpec[] {
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Dc", 43.0,
                        "Im-C", "w", "DEEPLY_INCISED_RANGE"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "Do", 46.5,
                        "Im-A", "f", "ELEVATED_ALPINE_PLATEAU"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "B", 29.0,
                        "Im-D_E", "w", "FAULT_BLOCK_ESCARPMENT"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID, "F", 71.0,
                        "Im-C", "f", "DEEPLY_INCISED_RANGE")
        };
        Map<String, Integer> situations = new HashMap<>();
        Map<String, Integer> clastSituations = new TreeMap<>();
        int ponds = 0;
        int tarns = 0;
        int openTarnShorelines = 0;
        int dryTarnDiagnostics = 0;
        int boulderSurfaces = 0;
        int medialWitnesses = 0;
        int firnCirqueWitnesses = 0;
        int exposedFirnBedrock = 0;
        int minFirnIce = Integer.MAX_VALUE;
        int maxFirnIce = 0;
        int stableTalus = 0;
        int supportedTalus = 0;
        double maximumFinalTalusSlope = 0.0;
        int crevassesOrRunnels = 0;
        String firstPond = null;
        for (int scenario = 0; scenario < drafts.length; scenario++) {
            long seed = 50_001L + scenario * 1337L;
            var id = drafts[scenario].resolveIdentity(seed, registry, 11);
            var bus = new V6GeophysicalFieldSampler(id,
                    module.designatedEnvelopeFor(id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton()), 0);
            var synthesizer = module.createSynthesizer(id);
            boolean provedTarn = false;
            for (int cz = -20; cz < 20; cz++) {
                for (int cx = -20; cx < 20; cx++) {
                    var anchor = AlpineMicroforms.pondCandidateForCell(seed, cx, cz);
                    var column = synthesizer.synthesizeColumn(bus, anchor.x(), anchor.z(), 0);
                    situations.merge(column.situationId(), 1, Integer::sum);
                    if (column.situationId().equals(AlpineSituation.ACCUMULATION_FIRN_CIRQUE.situationId())) {
                        firnCirqueWitnesses++;
                        if (column.iceThicknessBlocks() > 0) {
                            minFirnIce = Math.min(minFirnIce, column.iceThicknessBlocks());
                            maxFirnIce = Math.max(maxFirnIce, column.iceThicknessBlocks());
                        } else {
                            exposedFirnBedrock++;
                        }
                    }
                    if (column.situationId().equals(AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK.situationId())
                            && medialWitnesses == 0) {
                        search: for (int dz = -48; dz <= 48; dz += 4) {
                            for (int dx = -48; dx <= 48; dx += 4) {
                                int x = anchor.x() + dx, z = anchor.z() + dz;
                                var s = TectonicSkeletonExtractor.sampleAt(bus, x, z, TectonicSkeletonExtractor.Geometry.forWorld(id));
                                if (s.troughCrossDistM() > 4) continue;
                                var test = synthesizer.synthesizeColumn(bus, x, z, 0);
                                if (!test.situationId().equals(AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK.situationId())
                                        || test.erraticClastBlocks() == 0) continue;
                                check(test.iceThicknessBlocks() >= 8 && test.depositThicknessBlocks() == 1
                                                && test.provenance().fraction(test.erraticClastRock()) > 0,
                                        "The confluence clast must overlie thick ice and inherit a recorded rock");
                                check(V6MainChecker.auditSingleColumn(test,
                                        synthesizer.expectedUpstreamProvenance(bus, x, z), module).passed(),
                                        "Both ice feeds must be recoverable from the terrain");
                                System.out.println("[V6-ICE] medial seed=" + seed + " x=" + x + " z=" + z
                                        + " ice=" + test.iceThicknessBlocks() + " clast=" + test.erraticClastRock());
                                medialWitnesses++;
                                break search;
                            }
                        }
                    }
                    check(V6MainChecker.auditSingleColumn(column, column.provenance(), module).passed(),
                            "Natural microform witness must pass column invariants");
                    if (column.hasStandingWater()
                            && column.situationId().equals(AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER.situationId())) {
                        ponds++;
                        if (firstPond == null) firstPond = seed + "@" + anchor.x() + "," + anchor.z();
                        var chunk = new V6ColumnProfile[256];
                        int x0 = (anchor.x() >> 4) << 4;
                        int z0 = (anchor.z() >> 4) << 4;
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                chunk[z * 16 + x] = synthesizer.synthesizeColumn(bus, x0 + x, z0 + z, 0);
                            }
                        }
                        V6MainChecker.requireValidChunkColumns(chunk, module);
                    }
                    if (column.hasStandingWater()
                            && column.situationId().equals(AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId())) {
                        tarns++;
                        var bottom = bus.lithologyAt(anchor.x(), column.bedrockTopY() + 1024, anchor.z());
                        System.out.println("[V6-ROCK-BASIN] seed=" + seed + " x=" + anchor.x() + " z=" + anchor.z()
                                + " permeability=" + bottom.permeabilityLog10() + " head=" + column.waterSurfaceY());
                        if (!provedTarn) {
                            verifyWholeTarnShoreline(synthesizer, bus, column);
                            provedTarn = true;
                        }
                        for (int edge = 0; edge < 4; edge++) {
                            int dx = edge == 0 ? -1 : edge == 1 ? 1 : 0;
                            int dz = edge == 2 ? -1 : edge == 3 ? 1 : 0;
                            var neighbor = synthesizer.synthesizeColumn(bus, anchor.x() + dx, anchor.z() + dz, 0);
                            if (!neighbor.hasStandingWater() && neighbor.solidOrIceTopY() < column.waterSurfaceY()) {
                                openTarnShorelines++;
                            }
                        }
                    }
                    if (!column.hasStandingWater()
                            && column.situationId().equals(AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId())
                            && dryTarnDiagnostics++ < 6) {
                        var s = TectonicSkeletonExtractor.sampleAt(bus, anchor.x(), anchor.z(), TectonicSkeletonExtractor.Geometry.forWorld(id));
                        System.out.println("[V6-TARN] seed=" + seed + "@" + anchor.x() + "," + anchor.z()
                                + " floorM=" + (column.solidOrIceTopY() + 1024)
                                + ", spillM=" + s.cirqueSpillSillM() + ", bowl=" + s.cirqueBowlAffinity());
                    }
                    if (column.erraticClastBlocks() > 0) {
                        boulderSurfaces++;
                        clastSituations.merge(column.situationId(), 1, Integer::sum);
                    }
                    if (column.situationId().equals(AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS.situationId())) {
                        if (column.localSlopeTan() < 0.4) stableTalus++;
                        if (column.depositType() == ScientificDepositType.TALUS_BRECCIA) {
                            supportedTalus++;
                            double dx = (synthesizer.synthesizeColumn(bus, anchor.x() + 8, anchor.z(), 0).solidOrIceTopY()
                                    - synthesizer.synthesizeColumn(bus, anchor.x() - 8, anchor.z(), 0).solidOrIceTopY()) / 16.0;
                            double dz = (synthesizer.synthesizeColumn(bus, anchor.x(), anchor.z() + 8, 0).solidOrIceTopY()
                                    - synthesizer.synthesizeColumn(bus, anchor.x(), anchor.z() - 8, 0).solidOrIceTopY()) / 16.0;
                            double finalSlope = Math.hypot(dx, dz);
                            maximumFinalTalusSlope = Math.max(maximumFinalTalusSlope, finalSlope);
                            double friction = bus.lithologyAt(anchor.x(), column.bedrockTopY() + 1024, anchor.z())
                                    .frictionAngleDeg();
                            check(finalSlope <= Math.tan(Math.toRadians(Math.max(29.0, Math.min(38.5, friction)))),
                                    "The actual constructed talus surface must remain below its material angle of repose");
                            for (int edge = 0; edge < 4; edge++) {
                                int dx1 = edge == 0 ? -1 : edge == 1 ? 1 : 0;
                                int dz1 = edge == 2 ? -1 : edge == 3 ? 1 : 0;
                                var neighbor = synthesizer.synthesizeColumn(bus, anchor.x() + dx1, anchor.z() + dz1, 0);
                                check(neighbor.solidOrIceTopY() >= neighbor.bedrockTopY()
                                                && neighbor.subglacialCavityBlocks() == 0,
                                        "One-metre talus neighbors retain uninterrupted solid support");
                            }
                        }
                    }
                    if (column.iceThicknessBlocks() >= 5 && column.snowBlocks() == 0 && column.snowLayers() == 0
                            && column.icePhase() != IcePhase.DEBRIS_MANTLED_ICE_CORE) crevassesOrRunnels++;
                }
            }
        }
        System.out.println("[V6-MICROFORMS] naturalSituations=" + situations.size()
                + ", icePonds=" + ponds + ", firstPond=" + firstPond
                + ", tarns=" + tarns + ", boulderSurfaces=" + boulderSurfaces + ", exposedIce=" + crevassesOrRunnels
                + ", stableTalus=" + stableTalus + ", supportedTalus=" + supportedTalus
                + ", maximumFinalTalusSlope=" + maximumFinalTalusSlope + ", openTarnShorelines=" + openTarnShorelines);
        System.out.println("[V6-MICROFORMS] situationCounts=" + new TreeMap<>(situations));
        System.out.println("[V6-MICROFORMS] clastCounts=" + clastSituations);
        System.out.println("[V6-FIRN] cirque_columns=" + firnCirqueWitnesses + " ice_range=" + minFirnIce + ".."
                + maxFirnIce + " exposed_bedrock=" + exposedFirnBedrock);
        check(medialWitnesses > 0, "No two-source ice junction on the natural routes");
        check(ponds > 0, "A contained supraglacial pond must occur in natural seeded terrain");
        check(tarns > 0, "A natural overdeepened cirque must hold actual water below its bedrock spill sill");
        check(minFirnIce < maxFirnIce && exposedFirnBedrock > 0,
                "Accumulation cirques must vary from firn/ice pockets to exposed bedrock around their margins");
        check(openTarnShorelines == 0, "Natural tarn water must meet an equally wet neighbor or a solid bedrock shoreline");
        check(situations.size() == AlpineSituation.ROOT_COUNT,
                "All 24 historical roots must occur in archived format 11; missing="
                        + java.util.Arrays.stream(AlpineSituation.values()).limit(AlpineSituation.ROOT_COUNT).map(AlpineSituation::situationId)
                                .filter(id -> !situations.containsKey(id)).toList());
        check(boulderSurfaces > 0 && crevassesOrRunnels > 0,
                "Natural witnesses include provenance-conserved boulders and exposed glacier ice");
        check(clastSituations.containsKey(AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS.situationId())
                        && clastSituations.containsKey(AlpineSituation.TERMINAL_AND_RECESSIONAL_MORAINE_LOOPS.situationId()),
                "Natural talus aprons and moraines must contain actual provenance-conserved coarse clasts");
    }

    private static void verifyWholeTarnShoreline(DomainSynthesizer synthesizer, FoundationFieldBus bus,
                                                 V6ColumnProfile start) {
        var visited = new HashSet<Long>();
        var queue = new ArrayDeque<V6ColumnProfile>();
        queue.add(start);
        int waterY = start.waterSurfaceY();
        while (!queue.isEmpty()) {
            var column = queue.removeFirst();
            long key = ((long) column.worldX() << 32) ^ (column.worldZ() & 0xFFFF_FFFFL);
            if (!visited.add(key)) continue;
            check(visited.size() <= 16_384, "A cirque tarn must remain a bounded headwater basin");
            for (int edge = 0; edge < 4; edge++) {
                int dx = edge == 0 ? -1 : edge == 1 ? 1 : 0;
                int dz = edge == 2 ? -1 : edge == 3 ? 1 : 0;
                var next = synthesizer.synthesizeColumn(bus, column.worldX() + dx, column.worldZ() + dz, 0);
                if (next.hasStandingWater()) {
                    check(next.waterSurfaceY() == waterY, "Every connected tarn column shares one fixed spill head");
                    long nextKey = ((long) next.worldX() << 32) ^ (next.worldZ() & 0xFFFF_FFFFL);
                    if (!visited.contains(nextKey)) queue.addLast(next);
                } else {
                    check(next.solidOrIceTopY() >= waterY,
                            "A complete tarn shoreline must be retained by natural solid terrain at "
                                    + next.worldX() + "," + next.worldZ() + ", floor=" + next.solidOrIceTopY()
                                    + ", head=" + waterY + ", situation=" + next.situationId());
                }
            }
        }
        check(visited.size() >= 6, "A real tarn must include a connected multi-column water body");
    }

    private static void verifyTransverseIceCuts() {
        int deepest = 0;
        int consecutive = 0;
        int longestCut = 0;
        for (int alongM = 100; alongM <= 200; alongM++) {
            var point = point(alongM, 28, alongM / 520.0, 29.0, 172.0);
            var withoutStrain = AlpineMicroforms.sample(AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK,
                    point, SEED, 1L, 0.0, null);
            var strained = AlpineMicroforms.sample(AlpineSituation.ACTIVE_VALLEY_GLACIER_TRUNK,
                    point, SEED, 1L, 0.32, null);
            int incision = withoutStrain.iceDepth() - strained.iceDepth();
            deepest = Math.max(deepest, incision);
            if (incision >= 2) {
                check(strained.exposesIce(), "Crevasses stay visible through the snow pass");
                longestCut = Math.max(longestCut, ++consecutive);
            } else {
                consecutive = 0;
            }
        }
        check(deepest >= 5 && longestCut >= 4, "A crevasse must show up as a connected incision");
    }

    private static void verifyDebrisAndMeltRunnels() {
        var center = point(0, 0, 0.54, 2.0, 118.0);
        var flank = point(0, 0, 0.54, 17.0, 118.0);
        var centerIce = AlpineMicroforms.sample(AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE,
                center, SEED, 1L, 0.12, null);
        var flankIce = AlpineMicroforms.sample(AlpineSituation.CLEAN_RETREATING_ABLATION_TONGUE,
                flank, SEED, 1L, 0.12, null);
        check(centerIce.exposesIce() && centerIce.iceDepth() < flankIce.iceDepth(),
                "Melt runnels cut exposed ice through the retreating tongue");

        int minSurface = Integer.MAX_VALUE;
        int maxSurface = Integer.MIN_VALUE;
        int debris = 0;
        int exposed = 0;
        for (int x = 0; x < 100; x++) {
            var layers = AlpineMicroforms.sample(AlpineSituation.DEBRIS_MANTLED_SEMI_ABLATED_GLACIER,
                    point(x, 12, 0.54, 34.0, 150.0), SEED, 1L, 0.12, null);
            minSurface = Math.min(minSurface, layers.iceDepth() + layers.depositDepth());
            maxSurface = Math.max(maxSurface, layers.iceDepth() + layers.depositDepth());
            if (layers.icePhase() == IcePhase.DEBRIS_MANTLED_ICE_CORE) debris++;
            if (layers.icePhase() == IcePhase.ABLATING_SURFACE_ICE) exposed++;
        }
        check(debris > 0 && exposed > 0 && maxSurface - minSurface >= 5,
                "Debris insulation and exposed ice produce distinct, metre-scale surfaces");

        var outwashChannel = AlpineMicroforms.sample(AlpineSituation.PROGLACIAL_BRAIDED_OUTWASH_HEAD,
                point(0, 0, 0.96, 2.0, 120.0), SEED, 1L, 0.1, null);
        var outwashBar = AlpineMicroforms.sample(AlpineSituation.PROGLACIAL_BRAIDED_OUTWASH_HEAD,
                point(0, 0, 0.96, 28.0, 120.0), SEED, 1L, 0.1, null);
        check(outwashBar.deposit() == ScientificDepositType.ALLUVIAL_GRAVEL
                        && outwashBar.depositDepth() - outwashChannel.depositDepth() >= 3,
                "The connected outwash thread runs below the adjacent gravel bars");
    }

    private static void verifyMoraineBreachAndTalusRepose() {
        double lateralShift = 0.095 * 0.52 * 0.52;
        check(AlpineMicroforms.moraineHeightM(0.788, 0.0, 0.0, 1.0, 0.0) >= 14.0,
                "Moraine arc has a raised crest");
        check(AlpineMicroforms.moraineHeightM(0.788 - lateralShift, 0.52, 0.0, 1.0, 0.0) >= 14.0,
                "Moraine arc curves from center toward the valley wall");
        check(AlpineMicroforms.moraineHeightM(0.788, 0.0, 0.0, 1.0, 1.0) == 0.0,
                "Meltwater thread leaves a breach in the moraine");

        var source = point(0, 0, 0.51, 126.0, 135.0);
        var apron = AlpineMicroforms.sample(AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS,
                source, SEED, 1L, 0.22, null);
        var cliff = AlpineMicroforms.sample(AlpineSituation.TALUS_CONES_AND_COLLUVIAL_APRONS,
                source, SEED, 1L, 0.98, null);
        check(apron.deposit() == ScientificDepositType.TALUS_BRECCIA && apron.depositDepth() >= 3,
                "Talus has a supported apron");
        check(cliff.deposit() != ScientificDepositType.TALUS_BRECCIA,
                "A slope steeper than repose cannot retain cohesionless talus");
    }

    private static void verifyContainedPondOnly() {
        PondCandidate anchor = new PondCandidate(512, -17);
        var contained = AlpineMicroforms.provePond(anchor, (x, z) -> {
            boolean bottom = Math.abs(x - anchor.x()) <= 2 && Math.abs(z - anchor.z()) <= 2;
            return new PondSurface(bottom ? 100 : 105, true, false);
        });
        for (int dz = -3; dz <= 3; dz++) {
            for (int dx = -3; dx <= 3; dx++) {
                int expected = Math.abs(dx) <= 2 && Math.abs(dz) <= 2 ? 102 : V6ColumnProfile.NO_WATER;
                check(contained.waterYAt(dx, dz) == expected, "Water fills only the connected ice basin at one level");
            }
        }
        check(AlpineMicroforms.provePond(anchor, (x, z) -> {
            boolean bottom = Math.abs(x - anchor.x()) <= 2 && Math.abs(z - anchor.z()) <= 2;
            boolean outlet = z == anchor.z() && x >= anchor.x();
            return new PondSurface(bottom || outlet ? 100 : 105, true, false);
        }).waterYAt(0, 0) == V6ColumnProfile.NO_WATER, "An open lateral outlet forbids pond filling");
        check(AlpineMicroforms.provePond(anchor, (x, z) -> new PondSurface(100, true,
                x == anchor.x() + 1)).waterYAt(0, 0) == V6ColumnProfile.NO_WATER,
                "Existing water cannot be a wall of a new pond");
        check(AlpineMicroforms.provePond(anchor, (x, z) -> new PondSurface(100, x != anchor.x() + 1,
                false)).waterYAt(0, 0) == V6ColumnProfile.NO_WATER,
                "A low column without sufficient ice invalidates the impoundment");
        AtomicInteger count = new AtomicInteger();
        var openFlood = AlpineMicroforms.provePond(anchor, (x, z) -> {
            count.incrementAndGet();
            return new PondSurface(100, true, false);
        });
        check(openFlood.waterYAt(0, 0) == V6ColumnProfile.NO_WATER && count.get() <= 96,
                "Open depressions have bounded proof cost");
    }

    private static AlpinePointContext point(int x, int z, double progress, double cross, double ucs) {
        var crust = new CrustSample(56.0, 2600.0, 0.0, 0.0);
        var stress = new TectonicStressSample(0.4, 0.7, 0.3, 0.2, 0.5, 50.0);
        var magma = new MagmaIntrusionSample(0.4, 0.0, 0.0, 500.0);
        var geothermal = new GeothermalSample(62.0, false);
        var lithology = new Lithology3DSample(ScientificRockType.GNEISS, ucs, 34.0, -15.0, 35.0, 0.3, false);
        var climate = new PlanetaryClimateSample(43.0, 11.0, 12.0, 10.0, 1150.0,
                6.0, 1.5, 0.006, 3100.0, "Dc", "Im-C", "w");
        var skeleton = new SkeletonSample(3900.0, 2600.0, 180.0, 0.14, 0.1, 0.1,
                3100.0, true, 3, 2.1, 260.0, 1.55, 64.0,
                cross, 100.0, progress, 0.08, 0.76, 0.16, 5.0,
                0.5, 4, 0.0, 0.0, LithologyProvenanceVector.single(ScientificRockType.GNEISS), null);
        return new AlpinePointContext(x, z, crust, stress, magma, geothermal, lithology, lithology,
                climate, 3100.0, skeleton, 3000.0);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
