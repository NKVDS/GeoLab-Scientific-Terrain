package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.S2SeededPipeline;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;

/** New thermal forcing, world dispatch and the shared 24 m tile boundary. */
public final class BasalThermalCirqueTest {
    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("consistent-climate")) {
            verifyConsistentGlacialClimate();
            verifySeasonalCirqueSnow();
            CirqueIceHeatTest.verify();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("seasonal-cirque-snow")) {
            verifySeasonalCirqueSnow();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("exposed-wall-stock")) {
            verifyExposedWallStock();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.EXPOSED_WALL_STOCK_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("dynamic-bed")) {
            CirqueBasalWorkTest.verifyDynamicGeometry();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.DYNAMIC_ICE_BED_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("transport")) {
            CirqueIceTransportTest.verifySplitImplicit();
            return;
        }
        if (args.length > 0 && args[0].equals("causal-basal")) {
            CirqueBasalWorkTest.verify();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.CAUSAL_BASAL_ABRASION_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("total-discharge")) {
            verifyTotalDischarge();
            verifySynchronousHalo(true, true, true, true, true, true, S2MacroPatchEngine.CIRQUE_TOTAL_DISCHARGE_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("evolving-surface")) {
            verifyEvolvingSurfaceClimate();
            verifyIceSurfaceBalance();
            verifySubstepSurfaceBalance();
            verifyElapsedRockTime();
            verifySynchronousHalo(true, true, true, true, true, true);
            return;
        }
        if (args.length > 0 && args[0].equals("elapsed-time")) {
            verifyElapsedRockTime();
            verifySubstepSurfaceBalance();
            verifySynchronousHalo(true, true, true, true, true);
            return;
        }
        if (args.length > 0 && args[0].equals("substep")) {
            verifyIceSurfaceBalance();
            verifySubstepSurfaceBalance();
            CirqueSnowRedistributionTest.verify();
            verifySynchronousHalo(true, true, true, true);
            return;
        }
        if (args.length > 0 && args[0].equals("sediment-repro")) {
            verifySummitSediment();
            return;
        }
        if (args.length > 1 && args[0].equals("world")) {
            verifyWorldModels(Arrays.copyOfRange(args,1,args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("synchronous")) {
            verifySynchronousHalo(false);
            verifySynchronousHalo(true);
            verifyVectorFlux();
            verifyTransientClimate();
            verifyElaMassBalance();
            verifySeasonalCirqueSnow();
            verifyAspectMelt();
            verifyIceSurfaceBalance();
            return;
        }
        if (args.length > 0 && args[0].equals("ice-cargo")) {
            CirqueIceDebrisTest.verify();
            verifySynchronousHalo(true, true);
            return;
        }
        if (args.length > 0 && args[0].equals("strain-heat")) {
            CirqueIceHeatTest.verify();
            verifySynchronousHalo(true, true, true);
            return;
        }
        if (args.length > 0 && args[0].equals("aspect")) {
            verifyAspectMelt();
            verifyWorldModels(S2MacroPatchEngine.ASPECT_MELT_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("margin")) {
            verifyMarginalHeadwalls();
            verifyWorldModels(S2MacroPatchEngine.MARGINAL_HEADWALL_VERSION);
            return;
        }
        if (args.length > 0 && args[0].equals("sustained")) {
            verifySustainedOccupation();
            verifyWorldModels(S2MacroPatchEngine.SUSTAINED_CIRQUE_VERSION);
            return;
        }
        CirqueWallHistoryTest.main(args);
        verifyNormalRecession();
        verifyStructuralHeadwall();
        verifyHeadwallExposure();
        verifyLocalFaceExposure();
        verifyThermalBasalSediment();
        verifyInheritedSediment();
        verifySharedGlacialStorage();
        verifyDebrisTransport();
        verifyRetreatThermalGate();
        verifyInheritedCoverShielding();
        verifyPostglacialFailures();
        verifyConservativeHalo();
        verifyAnnualSnowMelt();
        verifyConsistentGlacialClimate();
        verifySeasonalCirqueSnow();
        verifyAspectMelt();
        verifyIceSurfaceBalance();
        verifyEvolvingSurfaceClimate();
        verifyTotalDischarge();
        verifyMarginalHeadwalls();
        verifySustainedOccupation();
        verifyElapsedRockTime();
        verifyColdPulseAblation();
        CirqueIceTransportTest.verify();
        CirqueSnowRedistributionTest.verify();
        CirqueIceHeatTest.verify();
        CirqueBasalWorkTest.verify();
        CirqueBasalWorkTest.verifyDynamicGeometry();
        verifyExposedWallStock();
        require(S2MacroPatchEngine.EXPOSED_WALL_STOCK_VERSION.equals(S2SeededPipeline.MODEL),
                "new-world dispatch must use the corrected history");
        require(S2MacroPatchEngine.hasCirques(S2MacroPatchEngine.HORN_FAMILY_VERSION), "archived v20 dispatch lost");
        try (var resource = BasalThermalCirqueTest.class.getResourceAsStream("/data/geolab/worldgen/world_preset/s2_seeded_alpine.json")) {
            var preset = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(resource,java.nio.charset.StandardCharsets.UTF_8));
            String presetModel = preset.getAsJsonObject().getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld")
                    .getAsJsonObject("generator").get("model").getAsString();
            require(presetModel.equals(S2SeededPipeline.MODEL), "normal world preset differs from the creation wizard");
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        if (args.length > 0 && args[0].equals("synthetic")) return;
        verifySummitSediment();
        verifyWorldModels(S2MacroPatchEngine.BASAL_THERMAL_VERSION,S2MacroPatchEngine.COUPLED_HEADWALL_VERSION,
                S2MacroPatchEngine.CONSERVATIVE_HEADWATER_VERSION,S2MacroPatchEngine.DEBRIS_TRANSPORT_VERSION,
                S2MacroPatchEngine.EXPOSED_HEADWALL_VERSION,S2MacroPatchEngine.BASAL_SEDIMENT_VERSION,
                S2MacroPatchEngine.FACE_RECESSION_VERSION, S2MacroPatchEngine.STRATIGRAPHIC_HEADWALL_VERSION,
                S2MacroPatchEngine.DEGREE_DAY_SNOW_VERSION, S2MacroPatchEngine.CIRQUE_ABLATION_VERSION,
                S2MacroPatchEngine.CIRQUE_FACE_EXPOSURE_VERSION, S2MacroPatchEngine.CIRQUE_ICE_TRANSPORT_VERSION,
                S2MacroPatchEngine.CIRQUE_SNOW_REDISTRIBUTION_VERSION,
                S2MacroPatchEngine.CONTINUOUS_CIRQUE_ICE_VERSION, S2MacroPatchEngine.COUPLED_FLUVIAL_VERSION);
    }

    private static void verifyWorldModels(String... models) {
        for (String model : models) {
            boolean finiteTransport = S2MacroPatchEngine.hasFiniteIceTransport(model);
            boolean foundExcavation = false;
            for (long seed : new long[]{73,74}) {
                var identity=S2WorldNbt.prepare(seed,model,S2WorldNbt.generationIdentity(model));
                require(S2MacroPatchEngine.supportsModel(model), "thermal identity unavailable");
                var terrain=new S2MacroPatchEngine(seed,identity);
                var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),identity,
                        terrain.lithologyField(),-2,28,5,()->{}),identity);
                require(input.coldMeanAtInitialBedC()!=null, "regional thermal forcing lost");
                require((input.annualSnowWater()!=null) == S2MacroPatchEngine.hasCirqueSnowRedistribution(model),
                        "gross snowfall dispatch lost");
                var left=terrain.macroPatch(-1,5);
                var right=terrain.macroPatch(0,5);
                for (int z=160; z<=192; z++) {
                    int a=left.nodeIndex(0,z), b=right.nodeIndex(0,z);
                    require(left.zBedrock(a)==right.zBedrock(b), "rock boundary");
                    require(left.cutGlacial(a)==right.cutGlacial(b), "ice erosion boundary");
                    require(left.hGlacialTill(a)==right.hGlacialTill(b), "till boundary");
                    require(left.hAlluvialGravel(a)==right.hAlluvialGravel(b), "inherited alluvium boundary");
                    require(left.cirqueFloorElevation(a)==right.cirqueFloorElevation(b), "cirque floor boundary");
                    require(left.cirqueThresholdElevation(a)==right.cirqueThresholdElevation(b), "cirque outlet boundary");
                    require(left.cirqueOpeningDrop(a)==right.cirqueOpeningDrop(b), "opening drop boundary");
                    require(left.cirqueWallAsymmetry(a)==right.cirqueWallAsymmetry(b), "wall asymmetry boundary");
                    require(left.cirqueEccentricity(a)==right.cirqueEccentricity(b), "wall vector boundary");
                    require(left.cirqueDepositMouth(a)==right.cirqueDepositMouth(b), "mouth deposit boundary");
                }
                System.out.printf("BASAL_THERMAL_CIRQUE_OK model=%s seed=%d shared_nodes=33 channels=10%n",model,seed);
                if (S2MacroPatchEngine.hasConservativeHeadwaters(model)) {
                    boolean exposed = verifyExposedRock(terrain,seed);
                    require(finiteTransport || exposed, "no excavation for " + model + " seed " + seed);
                    foundExcavation |= exposed;
                }
            }
            require(!finiteTransport || foundExcavation, "no excavation in either sampled seed for " + model);
        }
    }

    private static void verifyAnnualSnowMelt() {
        require(RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(-8,8) == 0, "no positive degree days");
        require(Math.abs(RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(2,0) - .0032*365*2) < 1e-12,
                "year-round thaw must use the complete temperature integral");
        require(Math.abs(RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(0,4) - .0032*365*4/Math.PI) < 1e-12,
                "seasonal melt requires the positive half of the cycle");
        double shortThaw = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(-6,8);
        double longerThaw = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(-2,4);
        require(shortThaw > 0 && shortThaw < longerThaw, "same summer peak, different duration above freezing");
        require(RetreatGroundOperator.accumulatedIceFromColdClimate(-6,8,.5,true) > 0
                && RetreatGroundOperator.accumulatedIceFromColdClimate(-2,4,.5,true) == 0,
                "greater cumulative melt can exhaust the same winter snow inventory");
        System.out.println("SEASONAL_SNOW_MELT_OK");
    }

    private static void verifyColdPulseAblation() {
        double meltNightAndDay = RetreatGroundOperator.annualColdIceBalance(2, 0, 0);
        require(Math.abs(meltNightAndDay + .0054 * 365 * 2 / .917) < 1e-12,
                "snow-free positive degree days must melt delivered ice");
        require(RetreatGroundOperator.annualColdIceBalance(-8, 4, .65) > 0,
                "accumulation must keep its positive sign with no thaw");

        int side = 13, n = side * side, source = 6 * side + 6, recipient = source + 1;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], meltSeason = new double[n], coldMean = new double[n],
                cohesion = new double[n], ablation = new double[n];
        Arrays.fill(bed, 180);
        bed[source] = 80;
        bed[recipient] = 60;
        bed[recipient+1] = 40;
        for (int i = 0; i < n; i++) floor[i] = bed[i] - 20;
        Arrays.fill(skin, 2);
        Arrays.fill(frost, .5);
        supply[source] = 24;

        var input = new CirqueWallHistory.Input(side, bed, floor, skin, supply, frost, meltSeason,
                coldMean, cohesion, null, ablation);
        var control = CirqueWallHistory.evolveStratigraphicHeadwalls(input, () -> {}, (x,z,y) -> resistantLayer());
        ablation[recipient] = -meltNightAndDay * RetreatGroundOperator.COLD_PULSE_YEARS;
        var warmValley = CirqueWallHistory.evolveStratigraphicHeadwalls(input, () -> {}, (x,z,y) -> resistantLayer());
        require(control.peakIce()[recipient] > 0 && control.transportedIce()[recipient] > 0
                && control.bedCut()[recipient] > 0, "no-melt control must erode the receiving bed");
        require(warmValley.peakIce()[recipient] == 0 && warmValley.transportedIce()[recipient] == 0
                && warmValley.bedCut()[recipient] == 0, "melted ice must not erode the receiving bed");
        for (var result : new CirqueWallHistory.Result[]{control, warmValley}) {
            double removed = Arrays.stream(result.wallCut()).sum() + Arrays.stream(result.bedCut()).sum();
            require(Math.abs(removed - Arrays.stream(result.depositedSolid()).sum()) < 1e-9,
                    "ablation must preserve the mineral budget");
        }
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_ABLATION_OK control_ice_m=%.3f control_basal_cut_m=%.3f ablation_ice_m=0 conserved=true%n",
                control.peakIce()[recipient], control.bedCut()[recipient]);
    }

    private static boolean verifyExposedRock(S2MacroPatchEngine terrain,long seed) {
        // Surveyed headwalls include (48,736), (-240,864), (-240,600) and the finite-flow site (-72,840).
        int[][] patches = seed == 73 ? new int[][]{{-1,5},{0,5},{0,6}} : new int[][]{{-2,5},{-2,6},{-2,4},{-1,6}};
        for (int[] patch : patches) {
            int checked = countVerifiedExposures(terrain, seed, patch[0], patch[1]);
            if (checked > 0) {
                System.out.printf("POSTGLACIAL_ROCK_OK model=%s seed=%d patch=%d,%d excavated_columns=%d properties=3%n",
                        terrain.worldIdentity().model(),seed,patch[0],patch[1],checked);
                return true;
            }
        }
        System.out.printf("POSTGLACIAL_ROCK_NO_CUT model=%s seed=%d%n",terrain.worldIdentity().model(),seed);
        return false;
    }

    private static int countVerifiedExposures(S2MacroPatchEngine terrain,long seed,int patchX,int patchZ) {
        var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(patchX,patchZ,0);
        var context = new com.geolab.worldgen.v5.dag.GeoOperator.Context(seed,terrain.worldIdentity(),()->false);
        for (var operator : terrain.solver().operators()) {
            operator.apply(window,context);
            if (operator instanceof CirquePatchOperator) break;
        }
        int checked = 0;
        var bed = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_BEDROCK);
        var floor = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_ROCK_FLOOR);
        var cut = window.channel(com.geolab.worldgen.v5.dag.FieldKey.CUT_GLACIAL);
        for (int z = 0; z < window.side(); z++) for (int x = 0; x < window.side(); x++) {
            int i = window.index(x,z);
            if (cut[i] <= 0) continue;
            var rock = terrain.lithologyField().fracturedColumn(window.worldMetreX(x),window.worldMetreZ(z),bed[i]);
            require(floor[i] == bed[i]-rock.weakZoneThicknessMetres()
                    && window.channel(com.geolab.worldgen.v5.dag.FieldKey.COHESION_PA)[i] == rock.cohesionPa()
                    && window.channel(com.geolab.worldgen.v5.dag.FieldKey.ERODIBILITY)[i] == rock.erodibilityMultiplier(),
                    "postglacial surface lost the newly exposed rock inventory or strength");
            checked++;
        }
        return checked;
    }

    private static void verifyRetreatThermalGate() {
        String model = S2MacroPatchEngine.CONSERVATIVE_HEADWATER_VERSION;
        var cold = S2WorldNbt.prepare(73,model,S2WorldNbt.generationIdentity(model));
        var warm = S2WorldNbt.prepare(73,model,cold.generationIdentity(),90_000,45,45_000,
                cold.planetWaveSeed(),"A","Im-B","f","ALPINE_HIGH_MOUNTAIN","DEEPLY_INCISED_RANGE",976,3576);
        for (int scenario = 0; scenario < 3; scenario++) {
            var identity = scenario == 1 ? warm : cold;
            var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(0,0,8);
            var bed = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_BEDROCK);
            var floor = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_ROCK_FLOOR);
            var erosion = window.channel(com.geolab.worldgen.v5.dag.FieldKey.ERODIBILITY);
            for (int z = 0; z < window.side(); z++) for (int x = 0; x < window.side(); x++) {
                int i = window.index(x,z);
                bed[i] = (scenario == 0 ? 2950 : scenario == 1 ? 1740 : -500)-x*.15;
                floor[i] = bed[i]-(x == 24 && z == 24 ? 1 : 0);
                erosion[i] = 1;
            }
            new RetreatGroundOperator().apply(window,new com.geolab.worldgen.v5.dag.GeoOperator.Context(73,identity,()->false));
            double cut = Arrays.stream(window.channel(com.geolab.worldgen.v5.dag.FieldKey.CUT_GLACIAL)).sum();
            require(scenario == 1 ? cut > 0 : cut == 0,
                    "4 m retreat must preserve cold beds and require ice while permitting temperate erosion, scenario="+scenario);
        }
        System.out.println("RETREAT_THERMAL_GATE_OK cold_cut=0 warm_cut=positive no_ice_cut=0");
    }

    private static void verifyInheritedCoverShielding() {
        String model = S2MacroPatchEngine.CONSERVATIVE_HEADWATER_VERSION;
        var baseline = S2WorldNbt.prepare(73,model,S2WorldNbt.generationIdentity(model));
        var warm = S2WorldNbt.prepare(73,model,baseline.generationIdentity(),90_000,45,45_000,
                baseline.planetWaveSeed(),"A","Im-B","f","ALPINE_HIGH_MOUNTAIN","DEEPLY_INCISED_RANGE",976,3576);
        var context = new com.geolab.worldgen.v5.dag.GeoOperator.Context(73,warm,()->false);
        for (var cover : new com.geolab.worldgen.v5.dag.FieldKey[]{
                com.geolab.worldgen.v5.dag.FieldKey.H_GLACIAL_TILL,
                com.geolab.worldgen.v5.dag.FieldKey.H_ALLUVIAL_GRAVEL,
                com.geolab.worldgen.v5.dag.FieldKey.H_ALLUVIAL_SILT}) {
            for (var operator : new com.geolab.worldgen.v5.dag.GeoOperator[]{
                    new HillslopeWeatheringCreepOperator(true),new RetreatGroundOperator()}) {
                var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(0,0,operator.causalHaloRings4m());
                var bed = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_BEDROCK);
                for (int z = 0; z < window.side(); z++) for (int x = 0; x < window.side(); x++) {
                    int i = window.index(x,z);
                    bed[i] = 1740-x*.15;
                    window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_ROCK_FLOOR)[i] = bed[i]-10;
                    window.channel(com.geolab.worldgen.v5.dag.FieldKey.ERODIBILITY)[i] = 1;
                    window.channel(cover)[i] = 40;
                }
                double[] before = bed.clone();
                operator.apply(window,context);
                int inset = window.activeInset4m();
                for (int z = inset; z < window.side()-inset; z++) for (int x = inset; x < window.side()-inset; x++) {
                    int i = window.index(x,z);
                    require(bed[i] == before[i],"buried rock eroded through thick "+cover+" in "+operator.id());
                    require(window.channel(cover)[i] == 40,"fixed inherited cover changed in "+operator.id());
                }
            }
        }
        System.out.println("INHERITED_COVER_SHIELDING_OK operators=2 horizons=3");
    }

    private static void verifyPostglacialFailures() {
        String model = S2MacroPatchEngine.CONSERVATIVE_HEADWATER_VERSION;
        var identity = S2WorldNbt.prepare(73,model,S2WorldNbt.generationIdentity(model));
        var context = new com.geolab.worldgen.v5.dag.GeoOperator.Context(73,identity,()->false);
        for (var operator : new com.geolab.worldgen.v5.dag.GeoOperator[]{
                new RockfallReleaseOperator(),new ShallowSlabFailureOperator(true)}) {
            for (boolean buried : new boolean[]{false,true}) {
                var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(0,0,4);
                var bed = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_BEDROCK);
                var floor = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_ROCK_FLOOR);
                var initial = window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_INITIAL);
                var alluvium = window.channel(com.geolab.worldgen.v5.dag.FieldKey.H_ALLUVIAL_GRAVEL);
                Arrays.fill(bed,100);
                Arrays.fill(floor,100);
                Arrays.fill(initial,200);
                Arrays.fill(window.channel(com.geolab.worldgen.v5.dag.FieldKey.COHESION_PA),0);
                int source = window.index(20,20);
                bed[source] = buried ? 100 : 108;
                floor[source] = bed[source]-2;
                alluvium[source] = buried ? 40 : 0;
                double before = bed[source];
                operator.apply(window,context);
                double loss = before-bed[source];
                require(buried ? loss == 0 : loss > 0,"wrong postglacial exposure in "+operator.id());
                require(bed[source] >= floor[source],"failure exceeded exposed rock inventory");
                double deposited = Arrays.stream(window.channel(com.geolab.worldgen.v5.dag.FieldKey.H_TALUS)).sum()
                        * com.geolab.worldgen.v5.dag.GeoStateWindow.DEPOSIT_SOLID_FRACTION;
                require(Math.abs(loss-deposited)<1e-10,"postglacial failure material imbalance");
                require(alluvium[source] == (buried ? 40 : 0),"failure changed stationary alluvium");
            }
        }
        System.out.println("POSTGLACIAL_FAILURE_OK operators=2 exposed_release=true buried_release=false conserved=true");
    }

    private static void verifyConservativeHalo() {
        verifyHistoryHalo(CirqueWallHistory.CONSERVATIVE_HALO,
                in -> CirqueWallHistory.evolveConservativeHeadwalls(in, () -> {}, 400_000));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveDebrisTransport(in, () -> {}));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveExposedHeadwalls(in, () -> {}));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveThermalBasalSediment(in, () -> {}));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveExposedFaceRecession(in, () -> {}));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveStratigraphicHeadwalls(in, () -> {}, (x,z,y) -> resistantLayer()));
        verifyHistoryHalo(CirqueWallHistory.DEBRIS_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveLocalFaceExposure(in, () -> {}, (x,z,y) -> resistantLayer()));
        verifyHistoryHalo(CirqueWallHistory.ICE_TRANSPORT_HALO,
                in -> CirqueWallHistory.evolveIceTransport(in, () -> {}, (x,z,y) -> resistantLayer()));
        verifyHistoryHalo(CirqueWallHistory.SNOW_REDISTRIBUTION_HALO,
                in -> CirqueWallHistory.evolveIceTransport(in, () -> {}, (x,z,y) -> resistantLayer()), true);
        verifyHistoryHalo(CirqueWallHistory.SNOW_REDISTRIBUTION_HALO,
                in -> CirqueWallHistory.evolveContinuousIceTransport(in, () -> {}, (x,z,y) -> resistantLayer()), true);
        verifyAblationHalo();
    }

    private static void verifyAblationHalo() {
        int halo = CirqueWallHistory.DEBRIS_TRANSPORT_HALO;
        int side = 2 * halo + 9;
        var first = haloInput(side, -halo, -halo, true);
        var shifted = haloInput(side, -halo + 4, -halo - 4, true);
        var a = CirqueWallHistory.evolveStratigraphicHeadwalls(first, () -> {}, (x,z,y) -> resistantLayer());
        var b = CirqueWallHistory.evolveStratigraphicHeadwalls(shifted, () -> {}, (x,z,y) -> resistantLayer());
        var withoutAblation = new CirqueWallHistory.Input(side, first.bed(), first.floor(), first.fractureDepth(),
                first.coldIce(), first.frostActivity(), first.meltSeason(), first.coldMeanAtInitialBedC(),
                first.cohesionPa(), first.initialAlluvialSolid());
        var control = CirqueWallHistory.evolveStratigraphicHeadwalls(withoutAblation, () -> {}, (x,z,y) -> resistantLayer());
        boolean affected = false;
        for (int z = 0; z <= 4; z++) for (int x = 4; x <= 8; x++) {
            int i = (z + halo) * side + x + halo, j = (z + halo + 4) * side + x + halo - 4;
            require(a.wallCut()[i] == b.wallCut()[j] && a.bedCut()[i] == b.bedCut()[j]
                    && a.depositedSolid()[i] == b.depositedSolid()[j]
                    && a.remainingAlluvialSolid()[i] == b.remainingAlluvialSolid()[j]
                    && a.peakIce()[i] == b.peakIce()[j] && a.transportedIce()[i] == b.transportedIce()[j],
                    "ablation history depends on the tile boundary");
            affected |= a.peakIce()[i] != control.peakIce()[i];
        }
        require(affected, "ablation halo fixture must actually melt ice in the shared area");
        System.out.println("CIRQUE_ABLATION_HALO_OK shared_nodes=25 channels=6 melt_effect=true");
    }

    private static void verifyHistoryHalo(int halo,
            java.util.function.Function<CirqueWallHistory.Input,CirqueWallHistory.Result> evolve) {
        verifyHistoryHalo(halo, evolve, false);
    }

    private static void verifyHistoryHalo(int halo,
            java.util.function.Function<CirqueWallHistory.Input,CirqueWallHistory.Result> evolve, boolean withSnow) {
        int side = 2*halo+9;
        var first = haloInput(side,-halo,-halo,false,withSnow);
        var shifted = haloInput(side,-halo+4,-halo-4,false,withSnow);
        var a = evolve.apply(first);
        var b = evolve.apply(shifted);
        for (int z = 0; z <= 4; z++) for (int x = 4; x <= 8; x++) {
            int i = (z+halo)*side+x+halo, j = (z+halo+4)*side+x+halo-4;
            require(a.wallCut()[i] == b.wallCut()[j] && a.bedCut()[i] == b.bedCut()[j]
                    && a.depositedSolid()[i] == b.depositedSolid()[j]
                    && a.remainingAlluvialSolid()[i] == b.remainingAlluvialSolid()[j]
                    && a.peakIce()[i] == b.peakIce()[j] && a.transportedIce()[i] == b.transportedIce()[j],
                    "conservative history depends on the tile boundary");
        }
        System.out.printf("CONSERVATIVE_CIRQUE_HALO_OK shared_nodes=25 channels=6 halo=%d%n",halo);
    }

    private static void verifySynchronousHalo(boolean vectorFlux) {
        verifySynchronousHalo(vectorFlux, false);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo) {
        verifySynchronousHalo(vectorFlux, iceCargo, false);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo, boolean strainHeat) {
        verifySynchronousHalo(vectorFlux, iceCargo, strainHeat, false);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo, boolean strainHeat, boolean substep) {
        verifySynchronousHalo(vectorFlux, iceCargo, strainHeat, substep, false);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo, boolean strainHeat,
                                               boolean substep, boolean elapsedRockTime) {
        verifySynchronousHalo(vectorFlux, iceCargo, strainHeat, substep, elapsedRockTime, false);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo, boolean strainHeat,
                                               boolean substep, boolean elapsedRockTime, boolean evolvingSurface) {
        verifySynchronousHalo(vectorFlux, iceCargo, strainHeat, substep, elapsedRockTime, evolvingSurface,
                S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION);
    }

    private static void verifySynchronousHalo(boolean vectorFlux, boolean iceCargo, boolean strainHeat,
                                               boolean substep, boolean elapsedRockTime, boolean evolvingSurface, String model) {
        boolean totalDischarge = S2MacroPatchEngine.hasCirqueTotalDischarge(model);
        boolean causalBasal = S2MacroPatchEngine.hasCausalBasalAbrasion(model);
        int halo = evolvingSurface ? SeededCirqueHistory.historyHalo(model)
                : vectorFlux ? CirqueWallHistory.VECTOR_ICE_HALO : CirqueWallHistory.SPLIT_ICE_HALO;
        int side = 2 * halo + 9;
        int min = -halo, dx = 3, dz = -3;
        var first = haloInput(side, min, min, false, true);
        var shifted = haloInput(side, min + dx, min + dz, false, true);
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        if (evolvingSurface) {
            // The synthetic snow arrays are ignored by the live forcing. Start
            // with a cold, accumulating index so the overlap exercises flowing ice.
            double coldOffset = -16.5 - RetreatGroundOperator.massBalanceTemperatureBias(identity);
            for (var window : new CirqueWallHistory.Input[]{first, shifted}) {
                var air = window.coldMeanAtInitialBedC();
                for (int i = 0; i < air.length; i++) air[i] += coldOffset;
            }
        }
        CirqueWallHistory.StageClimate firstClimate = evolvingSurface
                ? SeededCirqueHistory.stageClimate(first, identity, min, min, () -> {})
                : substep ? localFeedbackClimate(first, elapsedRockTime) : null;
        CirqueWallHistory.StageClimate shiftedClimate = evolvingSurface
                ? SeededCirqueHistory.stageClimate(shifted, identity, min + dx, min + dz, () -> {})
                : substep ? localFeedbackClimate(shifted, elapsedRockTime) : null;
        var a = CirqueWallHistory.evolveSynchronousIceRockWithClimate(first, () -> {}, null, min, min,
                firstClimate, vectorFlux, iceCargo, substep, iceCargo,
                iceCargo, iceCargo, strainHeat, substep, substep, substep, substep, totalDischarge, causalBasal);
        var b = CirqueWallHistory.evolveSynchronousIceRockWithClimate(shifted, () -> {}, null, min + dx, min + dz,
                shiftedClimate, vectorFlux, iceCargo, substep, iceCargo,
                iceCargo, iceCargo, strainHeat, substep, substep, substep, substep, totalDischarge, causalBasal);
        double cut = 0, till = 0;
        for (int z = 0; z <= 4; z++) for (int x = 3; x <= 7; x++) {
            int i = (z + halo) * side + x + halo, j = i - dz * side - dx;
            require(a.wallCut()[i] == b.wallCut()[j] && a.bedCut()[i] == b.bedCut()[j]
                    && a.depositedSolid()[i] == b.depositedSolid()[j]
                    && a.remainingAlluvialSolid()[i] == b.remainingAlluvialSolid()[j]
                    && a.peakIce()[i] == b.peakIce()[j] && a.transportedIce()[i] == b.transportedIce()[j]
                    && Double.compare(a.maxBasalMarginC()[i], b.maxBasalMarginC()[j]) == 0
                    && a.temperateStages()[i] == b.temperateStages()[j],
                    "synchronous ice-rock history depends on the coordinate parity or window boundary");
            cut += a.wallCut()[i] + a.bedCut()[i];
            till += a.depositedSolid()[i];
        }
        require(cut > 0, "overlap fixture must exercise ice-driven bedrock loss");
        require(!iceCargo || till > 0, "ice cargo overlap must include settled till");
        double exported = Arrays.stream(a.wallCut()).sum() + Arrays.stream(a.bedCut()).sum();
        double sedimentChange = Arrays.stream(a.depositedSolid()).sum() + Arrays.stream(a.remainingAlluvialSolid()).sum()
                - Arrays.stream(first.initialAlluvialSolid()).sum();
        require(Math.abs(exported - sedimentChange) <= 1e-9 * exported, "synchronous mineral budget");
        System.out.printf(java.util.Locale.ROOT,
                "SYNCHRONOUS_CIRQUE_HALO_OK model=%s ice_cargo=%b strain_heat=%b substep=%b elapsed_rock_time=%b evolving_surface=%b shared_nodes=25 channels=8 halo=%d shared_cut_m=%.6f shared_solid_m=%.6f%n",
                model, iceCargo, strainHeat, substep, elapsedRockTime, evolvingSurface, halo, cut, till);
    }

    private static void verifyExposedWallStock() {
        int side = 5, n = side * side, toe = n / 2, wall = toe + side, face = 8 * toe + 2;
        double[] rock = new double[n], ice = new double[n], zero = new double[n], frost = new double[n],
                air = new double[n], ablation = new double[n], till = new double[n], alluvial = new double[n];
        for (int i = 0; i < n; i++) rock[i] = 100 - 12 * (i % side);
        rock[wall] = rock[toe] + .01;
        ice[toe] = 1;
        Arrays.fill(frost, .25);
        Arrays.fill(air, -20);
        Arrays.fill(ablation, 1000);
        var forcing = new CirqueWallHistory.Input(side, rock, rock, zero, zero, frost, zero, air,
                zero, zero, ablation);
        var climate = new CirqueWallHistory.StageClimate() {
            public CirqueWallHistory.Input at(int epoch, double[] ground, double[] currentIce) { return forcing; }
            public boolean updatesEachIceStep() { return true; }
            public boolean updatesBedEachIceStep() { return true; }
        };
        var cargo = new CirqueIceDebris(n);
        cargo.load(toe, .05);
        var work = new CirqueBasalWork(side, rock, alluvial, till, null, new double[n], 1);
        var heat = new CirqueIceHeat(n);
        for (int i = 0; i < n; i++) heat.initialize(i, -20);
        var pulse = CirqueIceTransport.evolveSplitMobility(forcing, rock, ice, CirqueIceTransport.STEP_YEARS,
                0, 0, rock, true, true, heat, cargo, climate, 0, work, () -> {});
        double years = RetreatGroundOperator.COLD_PULSE_YEARS;
        double historicalExposure = pulse.exposedFaceMetreYears()[face] / years;
        double frostLoss = .001 * pulse.frostWeightedFaceMetreYears()[face] / CirqueWallHistory.SPACING;
        double faceHeight = pulse.rockSurface()[wall] - pulse.groundSurface()[toe];
        double remainingExposure = Math.min(historicalExposure, Math.max(0, faceHeight));
        require(historicalExposure > 0 && frostLoss > 0 && faceHeight < 0,
                "real ice flow and meltout must expose the low wall before finite cargo buries it");
        double archived = CirqueWallHistory.recedingWallLoss(frostLoss, remainingExposure, faceHeight,
                CirqueWallHistory.SPACING, 1, 1, 0, 1, false);
        double current = CirqueWallHistory.recedingWallLoss(frostLoss, remainingExposure, faceHeight,
                CirqueWallHistory.SPACING, 1, 1, 0, 1, true);
        require(archived > 0 && current == 0, "buried wall cannot lose rock from historical frost demand");
        cargo.settle(till, true);
        require(Math.abs(Arrays.stream(till).sum() - .05) < 1e-12 && Math.abs(pulse.residual()) < 1e-12,
                "burial uses conserved finite mineral and ice stocks");
        require(CirqueWallHistory.recedingWallLoss(10, .5, 24, 24, 1, 1, 0, 1, true) == .5,
                "partial exposure caps both frost and structural demand");
        require(CirqueWallHistory.recedingWallLoss(0, 6, 48, 24, 1, .75, 0, .5, true) == .046875,
                "structural release uses actual slope, floor stock and cover shielding");
        require(CirqueWallHistory.recedingWallLoss(0, 6, 48, 24, 1, 1, 1e12, 1, true) == 0
                && CirqueWallHistory.recedingWallLoss(0, 6, 48, 24, 1, 0, 0, 1, true) == 0
                && CirqueWallHistory.recedingWallLoss(0, 6, 48, 24, 1, 1, 0, 0, true) == 0,
                "stable, exhausted and fully shielded walls retain their rock");

        double[] bed = new double[n], exposureFloor = new double[n], wallDemand = new double[n],
                demand = new double[n], load = new double[n], edges = new double[8 * n];
        Arrays.fill(bed, 100);
        exposureFloor[toe] = 99.5;
        wallDemand[toe] = .8;
        load[toe] = .01;
        demand[toe] = .81;
        edges[8 * (toe - 1)] = .4;
        edges[8 * (toe + 1) + 4] = .4;
        int[] offset = {1, side + 1, side, side - 1, -1, -side - 1, -side, 1 - side};
        CirqueWallHistory.limitSharedWallStock(bed, exposureFloor, wallDemand, demand, load, edges,
                offset, null, true);
        require(edges[8 * (toe - 1)] == .25 && edges[8 * (toe + 1) + 4] == .25
                && demand[toe] == .51, "competing toes share one exposed column and preserve basal demand");

        double[] basal = new double[n], initialIce = new double[n];
        initialIce[toe] = 10;
        var abrasiveCargo = new CirqueIceDebris(n);
        abrasiveCargo.entrainBasal(toe, .25);
        var basalWork = new CirqueBasalWork(side, new double[n], new double[n], new double[n], null, basal, 1);
        basalWork.slide(toe, 0, 10, 4000);
        basalWork.settleIceStep(bed, initialIce, abrasiveCargo);
        require(Math.abs(basalWork.cut(toe) - .2) < 1e-12,
                "warm-bed work must create a nonzero finite basal debit for the shared-stock comparison");
        for (boolean dynamicBed : new boolean[]{false, true}) {
            Arrays.fill(bed, 100);
            if (dynamicBed) bed[toe] -= basalWork.cut(toe);
            Arrays.fill(wallDemand, 0);
            Arrays.fill(demand, 0);
            Arrays.fill(edges, 0);
            exposureFloor[toe] = 99.3;
            wallDemand[toe] = .8;
            demand[toe] = .81;
            edges[8 * (toe - 1)] = .4;
            edges[8 * (toe + 1) + 4] = .4;
            CirqueWallHistory.limitSharedWallStock(bed, exposureFloor, wallDemand, demand, load, edges,
                    offset, basalWork, dynamicBed);
            require(Math.abs(edges[8 * (toe - 1)] - .25) < 1e-12
                    && Math.abs(edges[8 * (toe + 1) + 4] - .25) < 1e-12
                    && Math.abs(demand[toe] - .51) < 1e-12,
                    "frozen and updated geometry must each debit basal loss exactly once before wall competition");
        }

        var currentIdentity = S2WorldNbt.prepare(73, S2MacroPatchEngine.EXPOSED_WALL_STOCK_VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.EXPOSED_WALL_STOCK_VERSION));
        var archivedIdentity = S2WorldNbt.prepare(73, S2MacroPatchEngine.DYNAMIC_ICE_BED_VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.DYNAMIC_ICE_BED_VERSION));
        require(SeededCirqueHistory.stageClimate(forcing, currentIdentity, 0, 0, () -> {})
                .limitsWallLossToCurrentExposure(), "current world must dispatch the exposed stock correction");
        require(!SeededCirqueHistory.stageClimate(forcing, archivedIdentity, 0, 0, () -> {})
                .limitsWallLossToCurrentExposure(), "archived dynamic-bed world must retain its bound history");
        System.out.printf(java.util.Locale.ROOT,
                "EXPOSED_WALL_STOCK_OK historical_exposure_m=%.9g buried_face_m=%.9g archived_loss_m=%.9g current_loss_m=%.9g shared_stock_m=0.5%n",
                historicalExposure, faceHeight, archived, current);
    }

    private static void verifyTotalDischarge() {
        int side = 7, n = side * side, centre = n / 2;
        double[] bed = new double[n], floor = new double[n], frost = new double[n], fracture = new double[n],
                supply = new double[n], air = new double[n], zero = new double[n], cover = new double[n];
        for (int i = 0; i < n; i++) {
            bed[i] = 2000 - 16 * (i % side) - 13 * (i / side);
            floor[i] = bed[i] - 5;
        }
        supply[centre] = 120;
        Arrays.fill(air, -20);
        var fixed = new CirqueWallHistory.Input(side, bed, bed, zero, supply, zero, zero, air, zero, zero);
        var old = dischargeFixture(fixed, false);
        var current = dischargeFixture(fixed, true);
        double dominant = old.transportedIce()[centre], total = current.transportedIce()[centre];
        double expectedTotal = 0, expectedDominant = 0;
        double[] ice = zero;
        var heat = new CirqueIceHeat(n, true, true);
        for (int stage = 0; stage < CirqueWallHistory.STAGES; stage++) {
            var pulse = CirqueIceTransport.evolveSplitMobility(fixed, bed, ice, CirqueIceTransport.STEP_YEARS,
                    0, 0, bed, true, true, heat, () -> {});
            var faces = Arrays.stream(pulse.outgoing(), 4 * centre, 4 * centre + 4);
            expectedTotal += faces.sum();
            expectedDominant += Arrays.stream(pulse.outgoing(), 4 * centre, 4 * centre + 4).max().orElseThrow();
            ice = pulse.ice();
        }
        require(dominant > 0 && total > dominant && Arrays.equals(old.peakIce(), current.peakIce()),
                "branching flow must use the other accepted faces without modifying ice transport");
        require(Math.abs(total - expectedTotal) < 1e-9 && dominant == expectedDominant,
                "outgoing volumes add over faces; only archived models keep the maximum");
        require(Arrays.stream(current.bedCut()).sum() == 0, "all-face transport must not abrade a frozen bed");

        Arrays.fill(air, 10);
        Arrays.fill(fracture, .75);
        Arrays.fill(frost, .25);
        Arrays.fill(cover, .1);
        var warm = new CirqueWallHistory.Input(side, bed, floor, fracture, supply, frost, zero, air, zero, cover);
        var evolved = dischargeFixture(warm, true);
        double basal = Arrays.stream(evolved.bedCut()).sum();
        double solid = Arrays.stream(evolved.depositedSolid()).sum() + Arrays.stream(evolved.remainingAlluvialSolid()).sum();
        require(basal > 0 && Math.abs(solid - Arrays.stream(cover).sum() - basal - Arrays.stream(evolved.wallCut()).sum()) < 1e-9,
                "warm basal work and wall release must close the solid budget");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_TOTAL_DISCHARGE_OK dominant_m=%.6f all_faces_m=%.6f warm_cut_m=%.6f%n", dominant, total, basal);
    }

    private static CirqueWallHistory.Result dischargeFixture(CirqueWallHistory.Input in, boolean totalDischarge) {
        return CirqueWallHistory.evolveSynchronousIceRockWithClimate(in, () -> {}, null, 0, 0, null,
                true, true, true, true, true, true, true, true, true, true, true, totalDischarge);
    }

    // Local feedback fixture isolates spatial dependencies from climate calibration.
    private static CirqueWallHistory.StageClimate localFeedbackClimate(CirqueWallHistory.Input cold, boolean elapsedRockTime) {
        double[] snow = cold.annualSnowWater().clone(), melt = cold.annualSnowMeltWater().clone();
        var forcing = new CirqueWallHistory.Input(cold.side(), cold.bed(), cold.floor(), cold.fractureDepth(),
                cold.coldIce(), cold.frostActivity(), cold.meltSeason(), cold.coldMeanAtInitialBedC(), cold.cohesionPa(),
                cold.initialAlluvialSolid(), cold.coldAblation(), snow, melt);
        return new CirqueWallHistory.StageClimate() {
            @Override public boolean updatesEachIceStep() { return true; }
            @Override public boolean usesElapsedRockTime() { return elapsedRockTime; }
            @Override public boolean sustainedColdStage(int stage) { return stage < 4; }
            @Override public CirqueWallHistory.Input at(int stage, double[] ground, double[] ice) {
                for (int i = 0; i < snow.length; i++) {
                    snow[i] = cold.annualSnowWater()[i] + .001 * ice[i];
                    melt[i] = cold.annualSnowMeltWater()[i] * Math.exp(-.01 * ice[i]);
                }
                return forcing;
            }
        };
    }

    private static void verifySubstepSurfaceBalance() {
        int side = 5, n = side * side, centre = n / 2;
        double[] bed = new double[n], air = new double[n], zero = new double[n];
        Arrays.fill(bed, 2000);
        String model = S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        Arrays.fill(air, -17.5 - RetreatGroundOperator.massBalanceTemperatureBias(identity));
        var input = new CirqueWallHistory.Input(side, bed, bed, zero, zero, zero, zero, air, zero, zero, null, zero, zero);
        var climate = SeededCirqueHistory.stageClimate(input, identity, -2, -2, () -> {});
        require(climate.updatesEachIceStep() && climate.sustainedColdStage(0) && !climate.sustainedColdStage(7),
                "cold-phase identity must be explicit even when forcing is cloned");
        var first = climate.at(0, bed, zero);
        require(first != input, "cold-phase regression requires a distinct forcing object");
        double initialSnow = first.annualSnowWater()[centre], initialMelt = first.annualSnowMeltWater()[centre];
        var frozen = CirqueIceTransport.evolveSplitMobility(first, bed, zero, 5, -2, -2, () -> {});
        double[] thickness = new double[3];
        int[] refreshes = new int[1];
        CirqueWallHistory.StageClimate counted = (stage, ground, ice) -> {
            refreshes[0]++;
            return climate.at(stage, ground, ice);
        };
        for (int run = 0; run < 3; run++) {
            double years = 5.0 / (1 << run);
            var start = climate.at(0, bed, zero);
            refreshes[0] = 0;
            var pulse = CirqueIceTransport.evolveSplitMobility(start, bed, zero, years, -2, -2,
                    null, true, false, null, null, counted, 0, () -> {});
            require(refreshes[0] == Math.round(40 / years) - 1, "mass balance was frozen inside the ice phase");
            require(Math.abs(pulse.residual()) < 1e-9 && pulse.ice()[centre] > frozen.ice()[centre],
                    "surface-elevation feedback must change accumulation with a closed ice budget");
            thickness[run] = pulse.ice()[centre];
            require(start.annualSnowWater()[centre] >= initialSnow && start.annualSnowMeltWater()[centre] < initialMelt,
                    "rising ice surface must refresh snowfall and melt");
            require(start.coldMeanAtInitialBedC()[centre] == air[centre], "thermal lapse correction was applied twice");
        }
        double coarseChange = Math.abs(thickness[0] - thickness[1]);
        double fineChange = Math.abs(thickness[1] - thickness[2]);
        require(fineChange < coarseChange && Math.abs(thickness[0] / thickness[2] - 1) < .01,
                "substep mass balance failed timestep sensitivity");
        var oldIdentity = S2WorldNbt.prepare(73, S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION));
        require(!SeededCirqueHistory.stageClimate(input, oldIdentity, -2, -2, () -> {}).updatesEachIceStep(),
                "archived v59 must retain stage-frozen balance");
        System.out.printf(java.util.Locale.ROOT,
                "SUBSTEP_SURFACE_BALANCE_OK frozen_m=%.6f step5_m=%.6f step2_5_m=%.6f step1_25_m=%.6f%n",
                frozen.ice()[centre], thickness[0], thickness[1], thickness[2]);
    }

    private static void verifyVectorFlux() {
        double cardinal = CirqueIceTransport.exchangeRate(50, .1, 0, false);
        double diagonal = CirqueIceTransport.exchangeRate(50, .1, .1, false);
        double expected = 2 * Math.pow(1.01 / 1.02, 4);
        require(Math.abs(diagonal / cardinal - expected) < 1e-12, "longitudinal flux lacks full slope magnitude");
        require(diagonal == CirqueIceTransport.exchangeRate(50, .1, -.1, false), "signed transverse slope biased the flux");
        require(CirqueIceTransport.exchangeRate(50, 0, .1, true) == 0, "transverse slope created cross-face flux");
        System.out.printf("VECTOR_ICE_FLUX_OK diagonal_component_ratio=%.6f%n", diagonal / cardinal);
    }

    private static void verifyTransientClimate() {
        int side = 5, n = side * side;
        double[] bed = new double[n], temperature = new double[n], snow = new double[n], melt = new double[n];
        Arrays.fill(bed, 2300);
        Arrays.fill(temperature, -17.5);
        Arrays.fill(snow, RetreatGroundOperator.annualSnowWaterEquivalent(-17.5, 18, .65));
        Arrays.fill(melt, RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(-17.5, 18));
        var cold = new CirqueWallHistory.Input(side, bed, bed, new double[n], new double[n], new double[n],
                new double[n], temperature, new double[n], null, null, snow, melt);
        String model = S2MacroPatchEngine.TRANSIENT_CIRQUE_CLIMATE_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        var climate = SeededCirqueHistory.transientClimate(cold, identity, -2, -2, () -> {});
        require(climate.apply(3) == cold, "advance phase changed its baseline climate");
        var advance = CirqueIceTransport.evolveSplitMobility(cold, bed, new double[n], 5, -2, -2, () -> {});
        var warm = climate.apply(7);
        var retreat = CirqueIceTransport.evolveSplitMobility(warm, bed, advance.ice(), 5, -2, -2, () -> {});
        require(temperature[0] == -17.5 && warm.coldMeanAtInitialBedC()[0] == -11.5,
                "transient air temperature mutated cold input or missed present climate");
        require(advance.ice()[0] > 0 && retreat.ablation() > 0 && retreat.accumulation() == 0
                        && retreat.ice()[0] < advance.ice()[0], "warming must melt inherited ice at this site");
        System.out.printf("TRANSIENT_CIRQUE_CLIMATE_OK advance_m=%.6f retreat_m=%.6f residual=%.9g%n",
                advance.ice()[0], retreat.ice()[0], retreat.residual());
    }

    private static void verifyIceSurfaceBalance() {
        int side = 5, n = side * side, centre = n / 2;
        double[] bed = new double[n], air = new double[n], zero = new double[n];
        double[] higherSurface = new double[n], lowerSurface = new double[n], inheritedIce = new double[n];
        Arrays.fill(bed, 2000);
        Arrays.fill(higherSurface, 2050);
        Arrays.fill(lowerSurface, 1900);
        Arrays.fill(inheritedIce, 150);
        String model = S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        double bias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
        Arrays.fill(air, -8 - bias);
        var input = new CirqueWallHistory.Input(side, bed, bed, zero, zero, zero, zero, air, zero, zero, null, zero, zero);
        var climate = SeededCirqueHistory.stageClimate(input, identity, -2, -2, () -> {});
        var bare = climate.at(0, bed, zero);
        double bareMelt = bare.annualSnowMeltWater()[centre], bareSnow = bare.annualSnowWater()[centre];
        double bareFrost = bare.frostActivity()[centre];
        var elevated = climate.at(0, higherSurface, inheritedIce);
        double highMelt = elevated.annualSnowMeltWater()[centre];
        require(highMelt < bareMelt && elevated.annualSnowWater()[centre] >= bareSnow,
                "thicker ice must use the colder surface for annual snow and melt");
        require(elevated.coldMeanAtInitialBedC()[centre] == air[centre] && elevated.frostActivity()[centre] == bareFrost,
                "do not double count the lapse correction in ice temperature or impose it on rock frost");
        var oldIce = climate.at(0, bed, inheritedIce);
        double iceOnlyMelt = oldIce.annualSnowMeltWater()[centre];
        require(highMelt < iceOnlyMelt && iceOnlyMelt < bareMelt, "current substrate elevation also contributes");
        require(climate.at(0, lowerSurface, zero).annualSnowMeltWater()[centre] > bareMelt,
                "ground lowering must increase melt at fixed climate");
        require(climate.at(7, higherSurface, inheritedIce).annualSnowMeltWater()[centre] > highMelt,
                "higher ice cannot disable climate warming");
        String archived = S2MacroPatchEngine.WARM_BED_WORK_VERSION;
        var oldIdentity = S2WorldNbt.prepare(73, archived, S2WorldNbt.generationIdentity(archived));
        var old = SeededCirqueHistory.stageClimate(input, oldIdentity, -2, -2, () -> {});
        require(old.at(0, higherSurface, inheritedIce) == input, "archived cold stage recalculated its balance");
        double prior = old.at(7, bed, zero).annualSnowMeltWater()[centre];
        require(prior == old.at(7, higherSurface, inheritedIce).annualSnowMeltWater()[centre], "archived warming stage changed");
        System.out.printf(java.util.Locale.ROOT, "ICE_SURFACE_BALANCE_OK bare_melt_mwe=%.6f elevated_melt_mwe=%.6f%n",
                bareMelt, highMelt);
    }

    private static void verifyEvolvingSurfaceClimate() {
        int side = 5, n = side * side, centre = n / 2;
        double[] bed = new double[n], air = new double[n], zero = new double[n], lowerRock = new double[n],
                flatIce = new double[n], southFacingIce = new double[n], northFacingIce = new double[n];
        Arrays.fill(bed, 2000);
        Arrays.fill(air, -7);
        Arrays.fill(lowerRock, 1760);
        Arrays.fill(flatIce, 30);
        for (int i = 0; i < n; i++) {
            southFacingIce[i] = 30 - 12 * (i / side - 2);
            northFacingIce[i] = 30 + 12 * (i / side - 2);
        }
        var cold = new CirqueWallHistory.Input(side, bed, lowerRock, zero, zero, zero, zero, air, zero, zero, null, zero, zero);
        String model = S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        var climate = SeededCirqueHistory.stageClimate(cold, identity, -2, -2, () -> {});
        var start = climate.beginStage(0, bed, bed, flatIce);
        double flat = start.annualSnowMeltWater()[centre], initialFrost = start.frostActivity()[centre];
        double equatorFacing = climate.at(0, bed, southFacingIce).annualSnowMeltWater()[centre];
        double poleFacing = climate.at(0, bed, northFacingIce).annualSnowMeltWater()[centre];
        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, identity.equatorZ(), identity.planetWaveSeed());
        require(equatorFacing == flat * GlacialSolarMelt.factor(latitude, 0, -.5)
                        && poleFacing == flat * GlacialSolarMelt.factor(latitude, 0, .5)
                        && equatorFacing > flat && flat > poleFacing,
                "ice slope must affect melt independently of centre height");
        require(climate.beginStage(0, bed, bed, zero).frostActivity()[centre] == initialFrost,
                "ice alone must not change the air reference at the rock");
        var lowered = climate.beginStage(0, lowerRock, bed, flatIce);
        double lowerFrost = lowered.frostActivity()[centre];
        double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
        double lowerAir = air[centre] - L7ClimateFields.LAPSE_RATE * (lowerRock[centre] - bed[centre]);
        double expectedFrost = (Math.asin(Math.clamp((-3 - lowerAir) / amplitude, -1, 1))
                - Math.asin(Math.clamp((-8 - lowerAir) / amplitude, -1, 1))) / Math.PI;
        require(lowerFrost == expectedFrost && lowerFrost != initialFrost
                        && lowered.annualSnowMeltWater()[centre] == flat && lowered.coldMeanAtInitialBedC()[centre] == air[centre],
                "lowering only the rock must affect its frost proxy, not the fixed ice surface or thermal datum");
        require(climate.at(0, bed, southFacingIce).frostActivity()[centre] == lowerFrost,
                "ice substeps must leave rock forcing intact");
        String archived = S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION;
        var oldIdentity = S2WorldNbt.prepare(73, archived, S2WorldNbt.generationIdentity(archived));
        var old = SeededCirqueHistory.stageClimate(cold, oldIdentity, -2, -2, () -> {});
        var oldForcing = old.beginStage(0, lowerRock, bed, southFacingIce);
        require(oldForcing.frostActivity()[centre] == initialFrost && oldForcing.annualSnowMeltWater()[centre] == flat,
                "archived v61 must still use the initial rock elevation and ground aspect");
        System.out.printf(java.util.Locale.ROOT,
                "EVOLVING_SURFACE_CLIMATE_OK flat_mwe=%.6f equator_mwe=%.6f pole_mwe=%.6f frost=%.6f lowered_frost=%.6f%n",
                flat, equatorFacing, poleFacing, initialFrost, lowerFrost);
    }

    private static void verifyElaMassBalance() {
        String model = S2MacroPatchEngine.ELA_MASS_BALANCE_VERSION;
        for (var zone : com.geolab.client.ClimateTerrainDecisionDraft.ThermalZone.values()) {
            if (zone == com.geolab.client.ClimateTerrainDecisionDraft.ThermalZone.AUTO) continue;
            var draft = new com.geolab.client.ClimateTerrainDecisionDraft();
            draft.applyThermalZoneWithFallback(zone);
            draft.setSpawnLatitudeDeg(zone.recommendedLatitude());
            draft.setMoisture(zone.recommendedMoisture());
            draft.setSeasonality(zone.recommendedSeasonality());
            var identity = draft.toClimateDraftSpec().resolveIdentity(73, model);
            var relief = new com.geolab.worldgen.v5.S2InheritedRelief(73);
            var rock = new com.geolab.worldgen.v5.dag.S2BedrockLithologyField(73);
            var cold = SeededCirqueHistory.sample(relief,identity,rock,-2,-2,5,() -> {});
            var present = SeededCirqueHistory.transientClimate(cold,identity,-2,-2,() -> {}).apply(7);
            double ela = com.geolab.worldgen.v5.climate.ElevationMappingMatrix.effectiveElaMetres(
                    identity.climateThermalCode(),identity.moistureClass());
            var climate = com.geolab.worldgen.v5.climate.L7ClimateFields.sampleFields(0, 0, identity.equatorZ(),
                    identity.planetWaveSeed(), identity.climateThermalCode(), identity.moistureClass(), identity.seasonCode());
            double mean = climate.seaLevelTempC() - climate.lapseRate() * ela;
            double calibrated = mean + RetreatGroundOperator.massBalanceTemperatureBias(identity);
            double balance = RetreatGroundOperator.annualColdIceBalance(calibrated,climate.seasonalAmplitudeC(),climate.moisturePotential());
            require(Math.abs(balance) < 1e-10, "regional reference ELA is not neutral: " + zone);
            require(RetreatGroundOperator.annualColdIceBalance(calibrated-1,climate.seasonalAmplitudeC(),climate.moisturePotential()) > 0
                            && RetreatGroundOperator.annualColdIceBalance(calibrated+1,climate.seasonalAmplitudeC(),climate.moisturePotential()) < 0,
                    "signed balance around ELA: " + zone);
            require(present.coldMeanAtInitialBedC()[12] == cold.coldMeanAtInitialBedC()[12] + 6,
                    "ice mass-balance calibration must not change physical air temperature");
            System.out.printf("ELA_MASS_BALANCE_OK zone=%s ela_m=%.0f index_bias_C=%.3f residual_m_per_year=%.9g%n",
                    zone,ela,calibrated-mean,balance);
        }
    }

    private static void verifyConsistentGlacialClimate() {
        String model = S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION;
        int climates = 0;
        var relief = new com.geolab.worldgen.v5.S2InheritedRelief(73);
        var rock = new com.geolab.worldgen.v5.dag.S2BedrockLithologyField(73);
        for (var zone : com.geolab.client.ClimateTerrainDecisionDraft.ThermalZone.values()) {
            if (zone == com.geolab.client.ClimateTerrainDecisionDraft.ThermalZone.AUTO) continue;
            for (var moisture : com.geolab.client.ClimateTerrainDecisionDraft.ThornthwaiteMoisture.values()) {
                if (!com.geolab.client.ClimateTerrainDecisionDraft.isMoistureAllowed(zone, moisture)) continue;
                for (int hemisphere : new int[]{-1, 1}) {
                    double referenceOffset = Double.NaN;
                    for (var season : com.geolab.client.ClimateTerrainDecisionDraft.PrecipitationSeasonality.values()) {
                        if (!com.geolab.client.ClimateTerrainDecisionDraft.isSeasonalityAllowed(zone, season)) continue;
                        var draft = new com.geolab.client.ClimateTerrainDecisionDraft();
                        draft.applyThermalZoneWithFallback(zone);
                        draft.setSpawnLatitudeDeg(hemisphere * zone.recommendedLatitude());
                        draft.setMoisture(moisture);
                        draft.setSeasonality(season);
                        var identity = draft.toClimateDraftSpec().resolveIdentity(73, model);
                        double offset = GlacialClimateForcing.airTemperatureOffset(identity);
                        require(RetreatGroundOperator.massBalanceTemperatureBias(identity) == 0,
                                "physical climate must not carry a second melt-only temperature index");
                        if (Double.isNaN(referenceOffset)) referenceOffset = offset;
                        require(offset == referenceOffset, "precipitation season must not retune the reference air climate");
                        var fields = GlacialClimateForcing.sampleFields(0, 0, identity);
                        double ela = com.geolab.worldgen.v5.climate.ElevationMappingMatrix.effectiveElaMetres(
                                identity.climateThermalCode(), identity.moistureClass());
                        double mean = fields.seaLevelTempC() - fields.lapseRate() * ela;
                        double amplitude = fields.seasonalAmplitudeC(), water = fields.moisturePotential();
                        double neutralSnow = GlacialSnowSeason.snowWater(mean, mean, amplitude, water, 0);
                        double neutralMelt = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean, amplitude);
                        require(Math.abs(neutralSnow - neutralMelt) < 1e-12, "neutral physical ELA balance");
                        double colder = GlacialSnowSeason.snowWater(mean - 1, mean - 1, amplitude, water, 0)
                                - RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean - 1, amplitude);
                        double warmer = GlacialSnowSeason.snowWater(mean + 1, mean + 1, amplitude, water, 0)
                                - RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean + 1, amplitude);
                        require(colder > 0 && warmer < 0, "physical temperature must control both sides of ELA");
                        var cold = SeededCirqueHistory.sample(relief, identity, rock, -2, -2, 5, () -> {});
                        var present = SeededCirqueHistory.transientClimate(cold, identity, -2, -2, () -> {}).apply(7);
                        int centre = 12;
                        double presentAir = fields.seaLevelTempC() - fields.lapseRate() * (cold.bed()[centre] + 1024);
                        double coldAir = presentAir - 6;
                        require(Math.abs(cold.coldMeanAtInitialBedC()[centre] - coldAir) < 1e-12
                                        && Math.abs(present.coldMeanAtInitialBedC()[centre] - presentAir) < 1e-12,
                                "ice temperature and warming must consume the reconstructed physical air");
                        double contrast = GlacialSnowSeason.contrast(identity);
                        double expectedSnow = GlacialSnowSeason.snowWater(presentAir, presentAir, amplitude, water, contrast);
                        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0,
                                identity.equatorZ(), identity.planetWaveSeed());
                        double expectedMelt = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(presentAir, amplitude)
                                * GlacialSolarMelt.factorOnSurface(latitude, cold.bed(), 5, 2, 2, CirqueWallHistory.SPACING);
                        require(Math.abs(present.annualSnowWater()[centre] - expectedSnow) < 1e-12
                                        && Math.abs(present.annualSnowMeltWater()[centre] - expectedMelt) < 1e-12,
                                "snow phase and melt must use the same air as thermal transport");
                        var payload = com.geolab.worldgen.v5.S2PlanetaryHudPayload.fromIdentity(identity);
                        require(identity.glacierClimate().airTemperatureOffsetC() == offset,
                                "saved glacier climate must expose the same reconstructed air");
                        require(offset == GlacialClimateForcing.airTemperatureOffset(payload.modelVersion(), payload.equatorZ(),
                                        payload.planetWaveSeed(), payload.thermalCode(), payload.moistureClass()),
                                "client metadata must reproduce server air temperature");
                        var report = com.geolab.worldgen.v5.dag.S2CommandDiagnostics.buildClimateReport(identity, 0, 0, 2000);
                        require(report.stream().anyMatch(line -> line.contains(String.format(java.util.Locale.ROOT,
                                        "海平面 %.1f°C", fields.seaLevelTempC())))
                                        && report.stream().anyMatch(line -> line.contains("ELA 条件气候重建")),
                                "climate diagnostics must expose the actual conditional forcing");
                        climates++;
                    }
                    System.out.printf(java.util.Locale.ROOT,
                            "CONSISTENT_CLIMATE_CASE zone=%s moisture=%s hemisphere=%d air_offset_c=%.6f%n",
                            zone, moisture.code(), hemisphere, referenceOffset);
                }
            }
        }
        var legacy = S2WorldNbt.prepare(73, S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION));
        require(GlacialClimateForcing.airTemperatureOffset(legacy) == 0
                        && RetreatGroundOperator.massBalanceTemperatureBias(legacy) != 0,
                "archived identity must retain its original climate definition");
        verifyConsistentModernSnow();
        System.out.printf("CONSISTENT_GLACIAL_CLIMATE_OK climates=%d hemispheres=2 melt_index_bias_c=0%n", climates);
    }

    private static void verifyConsistentModernSnow() {
        String model = S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION;
        int cases = 0;
        for (var season : com.geolab.client.ClimateTerrainDecisionDraft.PrecipitationSeasonality.values()) {
            var draft = new com.geolab.client.ClimateTerrainDecisionDraft();
            draft.applyThermalZoneWithFallback(com.geolab.client.ClimateTerrainDecisionDraft.ThermalZone.Dc);
            draft.setSeasonality(season);
            var identity = draft.toClimateDraftSpec().resolveIdentity(73, model);
            var fields = GlacialClimateForcing.sampleFields(8, 8, identity);
            double contrast = GlacialSnowSeason.contrast(identity);
            for (boolean ridgeDrift : new boolean[]{false, true}) {
                for (double y : new double[]{-1200, 0, 1600, 2600, 3800}) {
                    var operator = new SeasonalSnowOperator(ridgeDrift);
                    var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(0, 0, operator.causalHaloRings4m());
                    double mean = fields.seaLevelTempC() - fields.lapseRate() * (y + 1024);
                    Arrays.fill(window.channel(com.geolab.worldgen.v5.dag.FieldKey.Z_BEDROCK), y);
                    operator.apply(window, new com.geolab.worldgen.v5.dag.GeoOperator.Context(73, identity, () -> false));
                    double expected = 0;
                    for (int epoch = 0; epoch < 4; epoch++) {
                        boolean cold = epoch % 2 == 0;
                        expected = Math.max(0, expected + GlacialSnowSeason.halfYearSnowWater(mean,
                                fields.seasonalAmplitudeC(), fields.moisturePotential(), contrast, cold)
                                - RetreatGroundOperator.halfYearSnowMeltFromPositiveDegreeDays(mean, fields.seasonalAmplitudeC(), cold));
                    }
                    int index = window.index(window.totalHalo4m() + 2, window.totalHalo4m() + 2);
                    double actual = window.channel(com.geolab.worldgen.v5.dag.FieldKey.W_SNOW)[index];
                    require(Math.abs(actual - expected) < 1e-10,
                            "normal modern snow entry must consume the integrated physical forcing");
                    cases++;
                }
            }
        }
        System.out.printf("CONSISTENT_MODERN_SNOW_OK cases=%d flat_surface=true drift_modes=2 years=2%n", cases);
    }

    private static void verifySeasonalCirqueSnow() {
        int comparisons = 0;
        for (double mean : new double[]{-23, -18, -17, -3, .5, 1, 2, 4, 18, 19, 20, 25}) {
            for (double amplitude : new double[]{0, 1, 6, 18}) {
                double dryWinter = GlacialSnowSeason.snowFraction(mean, amplitude, -.8);
                double even = GlacialSnowSeason.snowFraction(mean, amplitude, 0);
                double wetWinter = GlacialSnowSeason.snowFraction(mean, amplitude, .8);
                require(dryWinter <= even + 1e-14 && even <= wetWinter + 1e-14, "seasonal snow ordering");
                require(Math.abs(.5 * (dryWinter + wetWinter) - even) < 1e-14, "same annual precipitation");
                for (double contrast : new double[]{-.8, 0, .8}) {
                    int bins = 32768;
                    double sum = 0, coldSum = 0, coldMelt = 0, warmMelt = 0;
                    for (int i = 0; i < bins; i++) {
                        double c = Math.cos(Math.PI * (i + .5) / bins);
                        double snow = (1 + contrast * c) * Math.clamp((2 - mean + amplitude * c) / 2, 0, 1);
                        double melt = Math.max(0, mean - amplitude * c);
                        sum += snow;
                        if (i < bins / 2) {
                            coldSum += snow;
                            coldMelt += melt;
                        } else warmMelt += melt;
                    }
                    require(Math.abs(GlacialSnowSeason.snowFraction(mean, amplitude, contrast) - sum / bins) < 2e-8,
                            "analytic snowfall differs from independently integrated seasonal cycle");
                    double coldWater = GlacialSnowSeason.halfYearSnowWater(mean, amplitude, 1, contrast, true);
                    double warmWater = GlacialSnowSeason.halfYearSnowWater(mean, amplitude, 1, contrast, false);
                    require(Math.abs(coldWater - 1.2 * coldSum / bins) < 3e-8
                                    && Math.abs(warmWater - 1.2 * (sum - coldSum) / bins) < 3e-8,
                            "modern half-year snowfall must integrate the same annual snow phase");
                    require(Math.abs(coldWater + warmWater - 1.2 * GlacialSnowSeason.snowFraction(mean, amplitude, contrast)) < 1e-14,
                            "half-year snow must close to the glacial annual forcing");
                    double coldPrecip = GlacialSnowSeason.halfYearPrecipitation(1, contrast, true);
                    double warmPrecip = GlacialSnowSeason.halfYearPrecipitation(1, contrast, false);
                    require(coldWater >= 0 && coldWater <= coldPrecip
                                    && warmWater >= 0 && warmWater <= warmPrecip
                                    && Math.abs(coldPrecip + warmPrecip - 1.2) < 1e-14,
                            "rain and snow must share one nonnegative seasonal water budget");
                    double coldDemand = RetreatGroundOperator.halfYearSnowMeltFromPositiveDegreeDays(mean, amplitude, true);
                    double warmDemand = RetreatGroundOperator.halfYearSnowMeltFromPositiveDegreeDays(mean, amplitude, false);
                    require(Math.abs(coldDemand - .0032 * 365 * coldMelt / bins) < 3e-8
                                    && Math.abs(warmDemand - .0032 * 365 * warmMelt / bins) < 3e-8
                                    && Math.abs(coldDemand + warmDemand
                                    - RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean, amplitude)) < 1e-12,
                            "seasonal melt must integrate the same positive degree days");
                    comparisons++;
                }
            }
        }

        String model = S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION;
        var centre = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        var relief = new S2MacroPatchEngine(73, centre).inheritedRelief();
        var rock = new com.geolab.worldgen.v5.dag.S2BedrockLithologyField(73);
        double[] balances = new double[3];
        double[] snowTotal = new double[3];
        String[] seasons = {"w", "f", "s"};
        for (int i = 0; i < seasons.length; i++) {
            var identity = S2WorldNbt.prepare(73, model, centre.generationIdentity(), centre.poleDistanceMetres(),
                    centre.spawnLatitudeDeg(), centre.equatorZ(), centre.planetWaveSeed(), centre.climateThermalCode(),
                    centre.moistureClass(), seasons[i], centre.terrainBelt(), centre.landformSkeleton(),
                    centre.regionalMinY(), centre.regionalMaxY());
            double bias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
            double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, identity.equatorZ(), identity.planetWaveSeed());
            double mean = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode()) - L7ClimateFields.LAPSE_RATE
                    * com.geolab.worldgen.v5.climate.ElevationMappingMatrix.effectiveElaMetres(identity.climateThermalCode(), identity.moistureClass());
            double amp = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
            double moisture = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
            double snow = GlacialSnowSeason.snowWater(mean, mean + bias, amp, moisture, GlacialSnowSeason.contrast(identity));
            balances[i] = RetreatGroundOperator.iceBalanceFromSnow(snow,
                    RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(mean + bias, amp));
            var cold = SeededCirqueHistory.sample(relief, identity, rock, -4, -4, 9, () -> {});
            var present = SeededCirqueHistory.transientClimate(cold, identity, -4, -4, () -> {}).apply(7);
            snowTotal[i] = Arrays.stream(present.annualSnowWater()).sum();
        }
        require(balances[0] < 0 && Math.abs(balances[1]) < 1e-10 && balances[2] > 0, "neutral ELA forcing");
        require(snowTotal[0] < snowTotal[1] && snowTotal[1] < snowTotal[2], "saved seasons must change cirque forcing");
        System.out.printf(java.util.Locale.ROOT, "SEASONAL_CIRQUE_SNOW_OK comparisons=%d ela_balance_w_f_s=%s present_snow_w_f_s=%s%n",
                comparisons, Arrays.toString(balances), Arrays.toString(snowTotal));
    }

    private static void verifyAspectMelt() {
        double equatorFacing = GlacialSolarMelt.factor(45, 0, -.5);
        double poleFacing = GlacialSolarMelt.factor(45, 0, .5);
        require(equatorFacing > 1 && poleFacing < 1, "melt must favour the equator-facing alpine slope");
        require(equatorFacing == GlacialSolarMelt.factor(-45, 0, .5)
                        && poleFacing == GlacialSolarMelt.factor(-45, 0, -.5), "hemisphere symmetry");
        require(GlacialSolarMelt.factor(67, 0, 0) == 1, "preserve the flat reference ELA");
        require(Math.abs(GlacialSolarMelt.factor(45, .75, 0) - GlacialSolarMelt.factor(45, -.75, 0)) < 1e-12,
                "daily geometry without a diurnal temperature cycle is east-west symmetric");

        String model = S2MacroPatchEngine.ASPECT_MELT_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        var terrain = new S2MacroPatchEngine(73, identity);
        var cold = SeededCirqueHistory.sample(terrain.inheritedRelief(), identity, terrain.lithologyField(),
                0, 28, 5, () -> {});
        var warm = SeededCirqueHistory.transientClimate(cold, identity, 0, 28, () -> {}).apply(7);
        double lat = com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem.effectiveLatitude(48, 720,
                identity.equatorZ(), identity.planetWaveSeed());
        double amplitude = com.geolab.worldgen.v5.climate.L7ClimateFields.calculateSeasonalAmplitude(lat, identity.climateThermalCode());
        double bias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
        double factor = GlacialSolarMelt.factorOnSurface(lat, cold.bed(), 5, 2, 2, CirqueWallHistory.SPACING);
        double flatMelt = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(warm.coldMeanAtInitialBedC()[12] + bias, amplitude);
        require(flatMelt > 0 && factor != 1 && warm.annualSnowMeltWater()[12] == flatMelt * factor,
                "generated rock aspect must affect the transient melt budget");
        double neutralSnow = .5;
        require(RetreatGroundOperator.iceBalanceFromSnow(neutralSnow, neutralSnow * equatorFacing) < 0
                        && RetreatGroundOperator.iceBalanceFromSnow(neutralSnow, neutralSnow * poleFacing) > 0,
                "opposing slopes on the horizontal ELA must have opposite signed ice balances");
        System.out.printf(java.util.Locale.ROOT,
                "ASPECT_MELT_OK latitude_deg=45 equator_facing_factor=%.6f pole_facing_factor=%.6f%n",
                equatorFacing, poleFacing);
    }

    private static void verifyMarginalHeadwalls() {
        require(CirqueWallHistory.marginalFaceHeight(0, 24, 26, 0, 24, true) == 7,
                "separating ice can expose the upper part of a submerged headwall");
        require(CirqueWallHistory.marginalFaceHeight(0, 24, 26, 0, 24, false) == 0,
                "stationary or approaching ice cannot open the gap");
        require(CirqueWallHistory.marginalFaceHeight(0, 24, 38, 0, 24, true) == 0,
                "a shallow marginal gap cannot expose deeply buried rock");
        require(CirqueWallHistory.marginalFaceHeight(0, 24, 26, 2, 24, true) == 0,
                "no marginal gap through a continuous crest ice cap");
        require(CirqueWallHistory.marginalFaceHeight(6, 9, 3, 0, 24, true) == 6,
                "a gentle bed slope is not a headwall");
        require(CirqueWallHistory.marginalFaceHeight(22, 24, 2, 0, 24, true) == 24,
                "gap exposure is bounded by the actual wall height and ice contact");
        System.out.println("MARGINAL_HEADWALL_OK bounded_gap_m=9 controls=6");
    }

    private static void verifySustainedOccupation() {
        require(CirqueWallHistory.phaseIceStable(100, 101), "small drift through an occupied phase");
        require(!CirqueWallHistory.phaseIceStable(100, 104), "growing ice is transient");
        require(!CirqueWallHistory.phaseIceStable(100, 95), "thinning ice is transient");
        require(!CirqueWallHistory.phaseIceStable(0, 0) && !CirqueWallHistory.phaseIceStable(.6, .6),
                "no sustained transport for absent or unresolved ice");
        System.out.println("SUSTAINED_CIRQUE_STABILITY_OK controls=5");
    }

    private static void verifyElapsedRockTime() {
        int side = 17, n = side * side;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], zero = new double[n], mean = new double[n], cohesion = new double[n];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            bed[i] = 200 - x + (x == side / 2 ? 200 : 0);
            floor[i] = bed[i] - 100;
            supply[i] = x == side / 2 ? 0 : 30;
        }
        Arrays.fill(skin, 2);
        Arrays.fill(frost, .25);
        Arrays.fill(mean, -15);
        Arrays.fill(cohesion, 1e9);
        var input = new CirqueWallHistory.Input(side, bed, floor, skin, supply, frost, zero, mean, cohesion);
        var quiet = new CirqueWallHistory.Input(side, bed, floor, skin, zero, frost, zero, mean, cohesion);
        var results = new CirqueWallHistory.Result[3];
        for (int run = 0; run < results.length; run++) {
            boolean elapsed = run == 1;
            var forcing = new CirqueWallHistory.StageClimate() {
                @Override public boolean updatesEachIceStep() { return true; }
                @Override public boolean usesElapsedRockTime() { return elapsed; }
                @Override public boolean sustainedColdStage(int stage) { return true; }
                @Override public CirqueWallHistory.Input at(int stage, double[] ground, double[] ice) {
                    return stage == 0 ? input : quiet;
                }
            };
            results[run] = CirqueWallHistory.evolveSynchronousIceRockWithClimate(input, () -> {}, null, 0, 0,
                    forcing, true, false, run != 2, false, false, false, false, false, true, false, false);
        }
        var archived = results[0];
        var elapsed = results[1];
        var unscaled = results[2];
        int stablePhases = 0, extrapolatedPhases = 0;
        for (int i = 0; i < n; i++) {
            stablePhases += elapsed.flowEvidence().phasesWith(i, CirqueFlowEvidence.COLD | CirqueFlowEvidence.ICE_STABLE);
            extrapolatedPhases += archived.flowEvidence().phasesWith(i, CirqueFlowEvidence.SUSTAINED);
            require(elapsed.flowEvidence().phasesWith(i, CirqueFlowEvidence.SUSTAINED) == 0,
                    "short ice stability must not credit millennial rock work");
        }
        require(stablePhases > 0 && extrapolatedPhases > 0, "fixture must exercise stable cold moving ice");
        require(Arrays.equals(elapsed.wallCut(), unscaled.wallCut())
                && Arrays.equals(elapsed.bedCut(), unscaled.bedCut())
                && Arrays.equals(elapsed.depositedSolid(), unscaled.depositedSolid()),
                "elapsed rock work and transport must use the unscaled 40-year stage");
        double actualCut = Arrays.stream(elapsed.wallCut()).sum();
        double archivedCut = Arrays.stream(archived.wallCut()).sum();
        require(actualCut > 1e-5 && archivedCut > actualCut, "regression must expose inflated wall work");
        require(Math.abs(actualCut + Arrays.stream(elapsed.bedCut()).sum()
                - Arrays.stream(elapsed.depositedSolid()).sum()) < 1e-9, "elapsed mineral budget");
        String model = S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        require(SeededCirqueHistory.stageClimate(input, identity, 0, 0, () -> {}).usesElapsedRockTime(),
                "production model must select elapsed rock time");
        var oldIdentity = S2WorldNbt.prepare(73, S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION));
        require(!SeededCirqueHistory.stageClimate(input, oldIdentity, 0, 0, () -> {}).usesElapsedRockTime(),
                "archived v60 clock changed");
        System.out.printf(java.util.Locale.ROOT,
                "ELAPSED_ROCK_TIME_OK model_years=320 stable_phases=%d archived_extrapolated_phases=%d wall_sum_m=%.6f archived_wall_sum_m=%.6f%n",
                stablePhases, extrapolatedPhases, actualCut, archivedCut);
    }

    private static void verifyDebrisTransport() {
        double[] bed = {24,18,12,6,10,15,5,8};
        double[] alluvial = {.1,.2,0,0,0,0,0,0};
        double[] till = {2,.5,0,0,1,1,1,0};
        double[] mobile = {2,0,0,0,1,1,1,0};
        double[] capacity = {1,.75,10,0,5,0,5,5};
        int[] route = {1,2,3,3,4,3,7,7};
        routeDebris(bed,alluvial,till,route,mobile,capacity);
        require(Arrays.equals(till,new double[]{1,.75,.75,0,1,1,1,0}),
                "recent cargo must follow two downhill ice edges, bounded by spare capacity");
        require(capacity[0] == 0 && capacity[1] == 0, "the same ice capacity must not be spent twice");
        require(Arrays.equals(alluvial,new double[]{.1,.2,0,0,0,0,0,0}),
                "routing recent cargo must not entrain settled alluvium");

        double[] slopes = {10,10,9.5};
        double[] mergingTill = {2,2,0};
        routeDebris(slopes,new double[3],mergingTill,new int[]{2,2,2},mergingTill.clone(),new double[]{5,5,0});
        double receiver = slopes[2]+mergingTill[2]/CirqueWallHistory.SOLID_FRACTION;
        double donor = slopes[0]+mergingTill[0]/CirqueWallHistory.SOLID_FRACTION;
        require(mergingTill[2] > 0 && receiver <= donor, "competing loads must fit below the remaining donor surfaces");
        require(Math.abs(Arrays.stream(mergingTill).sum()-4) < 1e-12, "the tributary merge must conserve solid volume");
        System.out.println("CIRQUE_DEBRIS_TRANSPORT_OK hops=2 closed=true no_ice_capacity=true shared_receiver=true");
    }

    private static void routeDebris(double[] bed, double[] alluvial, double[] till, int[] route,
                                    double[] mobile, double[] capacity) {
        int n = bed.length;
        CirqueWallHistory.routeDebris(bed,alluvial,till,route,mobile,capacity,
                new double[n],new double[n],new double[n],new double[n],new double[n],()->{});
    }

    private static CirqueWallHistory.Input haloInput(int side,int minX,int minZ) {
        return haloInput(side, minX, minZ, false);
    }

    private static CirqueWallHistory.Input haloInput(int side,int minX,int minZ,boolean withAblation) {
        return haloInput(side,minX,minZ,withAblation,false);
    }

    private static CirqueWallHistory.Input haloInput(int side,int minX,int minZ,boolean withAblation,boolean withSnow) {
        int n = side*side;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], melt = new double[n], temperature = new double[n], cohesion = new double[n], alluvial = new double[n];
        double[] ablation = withAblation ? new double[n] : null;
        double[] snowWater = withSnow ? new double[n] : null, snowMelt = withSnow ? new double[n] : null;
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z*side+x, wx = minX+x, wz = minZ+z;
            bed[i] = 300+.2*wx+.1*wz+20*Math.cos(wx*.31)*Math.sin(wz*.23);
            if (withSnow) {
                bed[i] += 100*Math.cos(wx*.31)*Math.sin(wz*.23);
                snowWater[i] = .8+.2*Math.cos(wx*.17)*Math.cos(wz*.19);
                snowMelt[i] = .3*(1+Math.sin(wz*.13));
            }
            floor[i] = bed[i]-200;
            skin[i] = 2;
            supply[i] = 40+20*Math.cos(wx*.17)*Math.cos(wz*.19);
            if (withAblation && wx >= 5) {
                supply[i] = 0;
                ablation[i] = 3;
            }
            frost[i] = .25;
            temperature[i] = -1+2*Math.sin(wx*.11);
            cohesion[i] = 2000;
            alluvial[i] = .3*(1+Math.sin(wz*.13));
        }
        return new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temperature,cohesion,alluvial,ablation,
                snowWater,snowMelt);
    }

    private static void verifySharedGlacialStorage() {
        int side = 17, n = side*side;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], melt = new double[n], temperature = new double[n], cohesion = new double[n];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z*side+x;
            bed[i] = 160 + 12*Math.abs(x-side/2) + 12*Math.abs(z-side/2);
            floor[i] = bed[i]-1000;
        }
        Arrays.fill(skin, 2);
        Arrays.fill(supply, 100);
        Arrays.fill(frost, 1);
        Arrays.fill(temperature, -.05);
        var input = new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temperature,cohesion);
        double ceiling = Arrays.stream(bed).max().orElseThrow();
        var unbounded = CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        double oldMaximum = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < n; i++) oldMaximum = Math.max(oldMaximum,
                bed[i]-unbounded.wallCut()[i]-unbounded.bedCut()[i]+unbounded.depositedSolid()[i]/CirqueWallHistory.SOLID_FRACTION);
        require(oldMaximum > ceiling, "fixture must reproduce overflowing glacial deposition");
        for (int years : new int[]{20_000,400_000}) {
            var bounded = CirqueWallHistory.evolveConservativeHeadwalls(input,()->{},years);
            double cut = Arrays.stream(bounded.wallCut()).sum()+Arrays.stream(bounded.bedCut()).sum();
            require(cut > 0, "finite receiver space must still permit erosion");
            require(Math.abs(cut-Arrays.stream(bounded.depositedSolid()).sum())<1e-9*Math.max(1,cut),
                    "receiver admission must precede every rock debit");
            for (int i = 0; i < n; i++) {
                double surface = bed[i]-bounded.wallCut()[i]-bounded.bedCut()[i]
                        +bounded.depositedSolid()[i]/CirqueWallHistory.SOLID_FRACTION;
                require(surface <= ceiling+1e-9, "competing glacial loads exceeded shared storage");
                require(bounded.depositedSolid()[i] >= 0, "remobilisation exhausted the deposit");
            }
        }
        System.out.printf(java.util.Locale.ROOT,"SHARED_GLACIAL_STORAGE_OK legacy_max_m=%.3f initial_max_m=%.3f durations=2%n",
                oldMaximum,ceiling);
    }

    private static void verifyNormalRecession() {
        // Translate z=s*x inward by two metres along its unit normal, then sample at the original x.
        for(double slope:new double[]{.25,1,3}) {
            double normal=2, x=12, norm=Math.hypot(1,slope);
            double movedX=x+normal*slope/norm, movedZ=slope*x-normal/norm;
            double translatedHeight=movedZ+slope*(x-movedX);
            double expected=slope*x-translatedHeight;
            require(Math.abs(CirqueWallHistory.normalRecessionColumnLoss(normal,slope)-expected)<1e-12,
                    "face-normal recession must match a translated plane");
        }
    }

    private static void verifyInheritedSediment() {
        int side=13,n=side*side,toe=6*side+6;
        double[] bed=new double[n],floor=new double[n],skin=new double[n],supply=new double[n],
                frost=new double[n],melt=new double[n],temp=new double[n],cohesion=new double[n],alluvial=new double[n];
        Arrays.fill(bed,160); bed[toe]=80; bed[toe+1]=60; bed[toe+2]=30;
        for(int i=0;i<n;i++) floor[i]=bed[i]-20;
        Arrays.fill(skin,2); Arrays.fill(temp,-20); Arrays.fill(cohesion,1_000_000);
        alluvial[toe]=2;
        var input=new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temp,cohesion,alluvial);
        var dry=CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        require(dry.remainingAlluvialSolid()[toe]==2 && java.util.Arrays.stream(dry.depositedSolid()).sum()==0,
                "alluvium must remain alluvial without glacier transport");
        supply[toe]=24;
        var wet=CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        require(wet.remainingAlluvialSolid()[toe]<2 && java.util.Arrays.stream(wet.depositedSolid()).sum()>0,
                "glacial transport must move inherited alluvium into glacial sediment");
        double detached=java.util.Arrays.stream(wet.wallCut()).sum()+java.util.Arrays.stream(wet.bedCut()).sum();
        double finalSolid=java.util.Arrays.stream(wet.depositedSolid()).sum()+java.util.Arrays.stream(wet.remainingAlluvialSolid()).sum();
        require(Math.abs(2+detached-finalSolid)<1e-9,"inherited sediment and rock must close together");
        require(alluvial[toe]==2,"initial sediment input mutated");
        System.out.println("INHERITED_ALLUVIUM_OK dry_preserved=true transported=true conserved=true");
    }

    private static void verifyStructuralHeadwall() {
        int side=13, n=side*side, toe=6*side+6;
        double[] bed=new double[n], floor=new double[n], skin=new double[n], supply=new double[n],
                frost=new double[n], melt=new double[n], temperature=new double[n], cohesion=new double[n];
        java.util.Arrays.fill(bed,160);
        bed[toe]=80; bed[toe+1]=65; bed[toe+2]=40;
        for(int i=0;i<n;i++) floor[i]=bed[i]-20;
        java.util.Arrays.fill(skin,2);
        java.util.Arrays.fill(temperature,-20);
        supply[toe]=24;
        var input=new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temperature,cohesion);
        var weak=CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        java.util.Arrays.fill(cohesion,1_000_000);
        var strong=CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        double cut=java.util.Arrays.stream(weak.wallCut()).sum();
        require(cut>0 && java.util.Arrays.stream(strong.wallCut()).sum()==0,"structural strength must control slab release");
        require(java.util.Arrays.stream(weak.bedCut()).sum()==0,"structural wall failure must retain the cold basal gate");
        require(Math.abs(cut-java.util.Arrays.stream(weak.depositedSolid()).sum())<1e-9,"headwall debris budget");
        for(int i=0;i<n;i++) require(weak.wallCut()[i]<=bed[i]-floor[i]+1e-10,"finite structural rock stock");
        java.util.Arrays.fill(supply,0);
        var noIce=CirqueWallHistory.evolveCoupledHeadwalls(input,()->{});
        require(java.util.Arrays.stream(noIce.wallCut()).sum()==0,"glacial headwall transport requires ice");
        System.out.printf(java.util.Locale.ROOT,"STRUCTURAL_HEADWALL_OK weak_cut_m3=%.3f strong_cut_m3=0 cold_basal_cut_m3=0%n",cut*24*24);
    }

    private static void verifyHeadwallExposure() {
        int side = 13, n = side*side, toe = 6*side+6, wall = toe-1;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], melt = new double[n], temperature = new double[n],
                cohesion = new double[n], alluvial = new double[n];
        Arrays.fill(bed, 180);
        Arrays.fill(temperature, -20);
        bed[wall] = 130;
        bed[toe] = 80;
        bed[toe+1] = 60;
        for (int i = 0; i < n; i++) floor[i] = bed[i]-20;
        supply[toe] = 24;
        skin[wall] = 2;
        var input = new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temperature,cohesion,alluvial);
        var exposed = CirqueWallHistory.evolveExposedHeadwalls(input, () -> {});
        require(exposed.wallCut()[wall] > 1, "uncovered weak headwall must retreat");
        for (double frostFraction : new double[] {0, 1}) {
            frost[wall] = frostFraction;
            supply[wall] = 16;
            var legacy = CirqueWallHistory.evolveDebrisTransport(input, () -> {});
            var covered = CirqueWallHistory.evolveExposedHeadwalls(input, () -> {});
            require(covered.peakIce()[wall] >= 1 && legacy.wallCut()[wall] > 1, "missing ice-covered wall control");
            require(covered.wallCut()[wall] == 0, "an ice-covered source was counted as a subaerial wall");
            require(covered.bedCut()[wall] == 0, "frozen bed under covered source must remain intact");
        }
        supply[wall] = 0;
        frost[wall] = 0;
        alluvial[wall] = 20*CirqueWallHistory.SOLID_FRACTION;
        var buriedLegacy = CirqueWallHistory.evolveDebrisTransport(input, () -> {});
        var buried = CirqueWallHistory.evolveExposedHeadwalls(input, () -> {});
        require(buriedLegacy.wallCut()[wall] > 1 && buried.wallCut()[wall] < .001,
                "thick sediment must shield the wall against structural release");
        double finalSolid = Arrays.stream(buried.depositedSolid()).sum() + Arrays.stream(buried.remainingAlluvialSolid()).sum();
        double available = Arrays.stream(alluvial).sum() + Arrays.stream(buried.wallCut()).sum() + Arrays.stream(buried.bedCut()).sum();
        require(Math.abs(available-finalSolid) < 1e-9, "exposure gate must conserve rock and sediment");
        System.out.printf(java.util.Locale.ROOT,
                "HEADWALL_EXPOSURE_OK exposed_m=%.3f ice_covered_m=0 buried_m=%.8f conserved=true%n",
                exposed.wallCut()[wall],buried.wallCut()[wall]);
    }

    private static void verifyLocalFaceExposure() {
        int side = 13, n = side * side, toe = 6 * side + 6, wall = toe - 1;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], melt = new double[n], temperature = new double[n], cohesion = new double[n];
        Arrays.fill(bed, 180);
        Arrays.fill(temperature, -20);
        bed[wall] = 130;
        bed[toe] = 80;
        bed[toe+1] = 60;
        for (int i = 0; i < n; i++) floor[i] = bed[i] - 20;
        skin[wall] = 2;
        supply[toe] = 24;
        var input = new CirqueWallHistory.Input(side, bed, floor, skin, supply, frost, melt, temperature, cohesion);
        CirqueWallHistory.ExposedRock layers = (x,z,y) -> resistantLayer();
        var bare = CirqueWallHistory.evolveLocalFaceExposure(input, () -> {}, layers);
        supply[wall] = 16;
        var archived = CirqueWallHistory.evolveStratigraphicHeadwalls(input, () -> {}, layers);
        var capped = CirqueWallHistory.evolveLocalFaceExposure(input, () -> {}, layers);
        supply[toe] = 100;
        var submerged = CirqueWallHistory.evolveLocalFaceExposure(input, () -> {}, layers);
        Arrays.fill(supply, 0);
        var dry = CirqueWallHistory.evolveLocalFaceExposure(input, () -> {}, layers);
        require(bare.wallFromToe(toe, -1, 0) > 0 && capped.peakIce()[wall] >= 1
                        && archived.wallFromToe(toe, -1, 0) == 0 && capped.wallFromToe(toe, -1, 0) > 0,
                "ice above the crest must not shield rock above the toe ice surface");
        require(submerged.peakIce()[toe] > bed[wall] - bed[toe] && submerged.transportedIce()[toe] > 0
                        && submerged.wallFromToe(toe, -1, 0) == 0,
                "flowing toe ice that buries the wall must prevent subaerial release");
        require(dry.wallCut()[wall] == 0 && capped.bedCut()[wall] == 0,
                "wall exposure must not create dry erosion or erode a frozen bed");
        for (var result : new CirqueWallHistory.Result[]{bare, archived, capped, submerged, dry}) {
            double removed = Arrays.stream(result.wallCut()).sum() + Arrays.stream(result.bedCut()).sum();
            require(Math.abs(removed - Arrays.stream(result.depositedSolid()).sum()) < 1e-9,
                    "local face recession must conserve solids");
        }
        System.out.printf(java.util.Locale.ROOT,
                "LOCAL_FACE_EXPOSURE_OK bare_m=%.3f capped_m=%.3f archived_m=0 submerged_m=0 dry_m=0 conserved=true%n",
                bare.wallFromToe(toe, -1, 0), capped.wallFromToe(toe, -1, 0));
    }

    private static void verifyThermalBasalSediment() {
        int side = 13, n = side*side, toe = 6*side+6, wall = toe-1;
        double[] bed = new double[n], floor = new double[n], skin = new double[n], supply = new double[n],
                frost = new double[n], melt = new double[n], temperature = new double[n],
                cohesion = new double[n], alluvial = new double[n];
        Arrays.fill(bed, 180);
        Arrays.fill(temperature, -20);
        bed[wall] = 130;
        bed[toe] = 80;
        bed[toe+1] = 60;
        bed[toe+2] = 40;
        for (int i = 0; i < n; i++) floor[i] = bed[i]-20;
        supply[toe] = 24;
        skin[wall] = 2;
        alluvial[toe] = 2;
        var input = new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost,melt,temperature,cohesion,alluvial);
        var legacy = CirqueWallHistory.evolveExposedHeadwalls(input, () -> {});
        var cold = CirqueWallHistory.evolveThermalBasalSediment(input, () -> {});
        var exposedFaceCold = CirqueWallHistory.evolveExposedFaceRecession(input, () -> {});
        var stratifiedCold = CirqueWallHistory.evolveStratigraphicHeadwalls(input, () -> {}, (x,z,y) -> {
            require(y < bed[z*side+x], "resample rock at the newly exposed level");
            return resistantLayer();
        });
        Arrays.fill(temperature, 0);
        var temperate = CirqueWallHistory.evolveThermalBasalSediment(input, () -> {});
        var exposedFaceWarm = CirqueWallHistory.evolveExposedFaceRecession(input, () -> {});
        require(cold.occupiedStages()[toe] > 0 && cold.temperateStages()[toe] == 0
                && cold.transportedIce()[toe] > 0, "cold fixture needs flowing frozen-bed ice");
        require(legacy.remainingAlluvialSolid()[toe] < 2 && cold.remainingAlluvialSolid()[toe] == 2
                && cold.bedCut()[toe] == 0, "cold basal sliding must not withdraw settled sediment or bedrock");
        require(cold.wallCut()[wall] > 0 && cold.depositedSolid()[toe+2] > 0,
                "flowing ice must still evacuate new headwall debris");
        require(temperate.temperateStages()[toe] > 0 && temperate.remainingAlluvialSolid()[toe] < 2
                && temperate.bedCut()[toe] > 0, "temperate sliding must still move sediment and erode bedrock");
        require(exposedFaceCold.wallCut()[wall] > 0 && exposedFaceCold.wallCut()[wall] < cold.wallCut()[wall]
                && exposedFaceCold.depositedSolid()[toe+2] > 0, "partly sheltered weak wall must release reduced debris");
        require(exposedFaceCold.bedCut()[toe] == 0 && exposedFaceCold.remainingAlluvialSolid()[toe] == 2,
                "face recession must preserve frozen-bed sediment");
        require(exposedFaceWarm.bedCut()[toe] > 0 && exposedFaceWarm.remainingAlluvialSolid()[toe] < 2,
                "face recession must retain the temperate-bed path");
        require(stratifiedCold.wallCut()[wall] > 0 && stratifiedCold.wallCut()[wall] < exposedFaceCold.wallCut()[wall],
                "fresh resistant rock must stop subsequent slab release");
        for (var result : new CirqueWallHistory.Result[] {legacy,cold,temperate,exposedFaceCold,exposedFaceWarm,stratifiedCold}) {
            double available = alluvial[toe] + Arrays.stream(result.wallCut()).sum() + Arrays.stream(result.bedCut()).sum();
            double stored = Arrays.stream(result.remainingAlluvialSolid()).sum() + Arrays.stream(result.depositedSolid()).sum();
            require(Math.abs(available-stored) < 1e-9, "thermal sediment transport must conserve solids");
        }
        System.out.printf(java.util.Locale.ROOT,"EXPOSED_FACE_RECESSION_OK wall_cut_m=%.3f conserved=true%n",
                exposedFaceCold.wallCut()[wall]);
        System.out.printf(java.util.Locale.ROOT,"STRATIGRAPHIC_HEADWALL_OK wall_cut_m=%.3f conserved=true%n",
                stratifiedCold.wallCut()[wall]);
        System.out.printf(java.util.Locale.ROOT,
                "THERMAL_BASAL_SEDIMENT_OK legacy_remaining=%.3f cold_remaining=%.3f warm_remaining=%.3f cold_wall_cut=%.3f conserved=true%n",
                legacy.remainingAlluvialSolid()[toe],cold.remainingAlluvialSolid()[toe],
                temperate.remainingAlluvialSolid()[toe],cold.wallCut()[wall]);
    }

    private static com.geolab.worldgen.v5.dag.S2BedrockLithologyField.Sample resistantLayer() {
        return new com.geolab.worldgen.v5.dag.S2BedrockLithologyField.Sample(
                com.geolab.worldgen.geology.ScientificRockType.GRANITE, net.minecraft.core.Direction.Axis.Y, 1_000_000, 1, 1);
    }

    private static void verifySummitSediment() {
        for (String model : new String[]{S2MacroPatchEngine.EXPOSED_HEADWALL_VERSION,
                S2MacroPatchEngine.BASAL_SEDIMENT_VERSION, S2MacroPatchEngine.FACE_RECESSION_VERSION,
                S2MacroPatchEngine.STRATIGRAPHIC_HEADWALL_VERSION, S2MacroPatchEngine.DEGREE_DAY_SNOW_VERSION}) {
            var id = S2WorldNbt.prepare(74, model, S2WorldNbt.generationIdentity(model));
            var terrain = new S2MacroPatchEngine(74, id);
            var window = new com.geolab.worldgen.v5.dag.GeoStateWindow(-3, 6, terrain.solver().totalHalo4m());
            var context = new com.geolab.worldgen.v5.dag.GeoOperator.Context(74, id, () -> false);
            for (var operator : terrain.solver().operators()) {
                operator.apply(window, context);
                for (var key : new com.geolab.worldgen.v5.dag.FieldKey[] {
                        com.geolab.worldgen.v5.dag.FieldKey.H_ALLUVIAL_GRAVEL,
                        com.geolab.worldgen.v5.dag.FieldKey.H_GLACIAL_TILL}) {
                    var stock = window.channel(key);
                    int edge = window.activeInset4m(), limit = window.side()-edge;
                    for (int z = edge; z < limit; z++) for (int x = edge; x < limit; x++) {
                        double value = stock[window.index(x,z)];
                        if (value < 0 || !Double.isFinite(value))
                            throw new AssertionError("%s after %s: %s at (%d,%d) = %.17g"
                                    .formatted(model, operator.id(), key.id(), window.worldMetreX(x), window.worldMetreZ(z), value));
                    }
                }
            }
            System.out.printf("SUMMIT_SEDIMENT_OK model=%s seed=74 patch=-3,6%n", model);
        }
    }

    private static void require(boolean ok,String message) {
        if (!ok) throw new AssertionError(message);
    }
}
