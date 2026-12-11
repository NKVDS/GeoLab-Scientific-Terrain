package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

final class CirqueBasalWorkTest {
    private static final int SIDE = 5, N = SIDE * SIDE, CENTRE = 2 * SIDE + 2;

    static void verify() {
        verifyParticleSources();
        verifyAdvectionAndMelt();
        verifyFiniteStocks();
        verifyDiagonalWork();
        verifyEntrainmentOrder();
        verifyArrivingTools();
        verifyEvacuatedDonor();
        verifyTransportGates();
        System.out.println("CIRQUE_CAUSAL_BASAL_OK particles timing stocks diagonal cold stationary mineral_budget");
    }

    static void verifyDynamicGeometry() {
        var f = fixture(.02);
        f.debris.entrainBasal(CENTRE, .5);
        f.work.slide(CENTRE, 0, 10, 1e6);
        f.settle();
        double[] rock = new double[N], ground = new double[N];
        f.work.rebuildGeometry(f.bed, rock, ground);
        close(rock[CENTRE], 99.98, "geometry debits the accumulated stage cut once");
        f.work.rebuildGeometry(f.bed, rock, ground);
        close(rock[CENTRE], 99.98, "rebuilding geometry cannot repeat the rock debit");
        f.work.slide(CENTRE, 0, 10, 1e6);
        f.settle();
        close(f.basal[CENTRE], .02, "feedback retains the finite stage allowance");
        f.alluvial[CENTRE] = .1;
        f.deposit[CENTRE] = .2;
        f.work.rebuildGeometry(f.bed, rock, ground);
        close(ground[CENTRE], rock[CENTRE] + .3 / CirqueWallHistory.SOLID_FRACTION,
                "ground uses current finite cover stocks");

        var evolving = dynamicTransport(true);
        var frozen = dynamicTransport(false);
        require(!Arrays.equals(evolving.ice(), frozen.ice()), "updated bed must feed back into subsequent ice flow");
        double exposure = Arrays.stream(evolving.exposedFaceMetreYears()).sum();
        require(exposure > 0, "fixture must expose flowing ice margins");
        for (int i = 0; i < evolving.exposedFaceMetreYears().length; i++)
            close(evolving.frostWeightedFaceMetreYears()[i], .25 * evolving.exposedFaceMetreYears()[i],
                    "frost activity weights the same substep exposure");
        verifyFirstStepSnowOnIce();
        System.out.println("CIRQUE_DYNAMIC_BED_OK feedback cover meltout finite_stock input_immutability frost_weighting");
    }

    private static void verifyFirstStepSnowOnIce() {
        var f = fixture(1);
        double[] ice = new double[N], surface = new double[N], zero = new double[N], snowfall = new double[N];
        for (int i = 0; i < N; i++) {
            ice[i] = 100 - 24 * (i % SIDE);
            surface[i] = f.bed[i] + ice[i];
        }
        snowfall[CENTRE] = 1;
        var initial = new CirqueWallHistory.Input(SIDE, f.bed, f.floor, zero, zero, zero, zero, zero,
                null, null, null, zero, zero);
        var live = new CirqueWallHistory.Input(SIDE, f.bed, f.floor, zero, zero, zero, zero, zero,
                null, null, null, snowfall, zero);
        var climate = new CirqueWallHistory.StageClimate() {
            @Override public boolean updatesBedEachIceStep() { return true; }
            @Override public boolean routesSnowOnIceSurface() { return true; }
            @Override public CirqueWallHistory.Input at(int epoch, double[] ground, double[] inheritedIce) { return live; }
        };
        var pulse = CirqueIceTransport.evolveSplitMobility(initial, f.bed, ice, RetreatGroundOperator.COLD_PULSE_YEARS,
                0, 0, f.bed, true, false, null, f.debris, climate, 0, f.work, () -> {});
        var expected = CirqueSnowRedistribution.redistribute(SIDE, surface, snowfall, () -> {});
        require(expected.exportedWater()[CENTRE] > 0, "fixture must route snow on ice but not on flat ground");
        require(Arrays.equals(pulse.snow().retainedWater(), expected.retainedWater())
                && Arrays.equals(pulse.snow().exportedWater(), expected.exportedWater()),
                "first substep uses refreshed snowfall on the pre-flow ice surface");
        System.out.println("CIRQUE_INITIAL_SNOW_OK refreshed_forcing start_of_step_surface");
    }

    private static CirqueIceTransport.Result dynamicTransport(boolean dynamic) {
        var f = fixture(1);
        double[] rock = new double[N], ice = new double[N], zero = new double[N], frost = new double[N];
        Arrays.fill(ice, 80);
        Arrays.fill(frost, .0625);
        var heat = new CirqueIceHeat(N);
        for (int i = 0; i < N; i++) {
            rock[i] = 100 - 12 * (i % SIDE);
            heat.initialize(i, 0);
            f.debris.entrainBasal(i, .2);
        }
        rock[CENTRE] += 150;
        ice[CENTRE] = 20;
        for (int i = 0; i < N; i++) f.floor[i] = rock[i] - 10;
        f.alluvial[CENTRE + 1] = .05;
        double[] ground = rock.clone();
        ground[CENTRE + 1] += .05 / CirqueWallHistory.SOLID_FRACTION;
        double[] originalGround = ground.clone(), originalRock = rock.clone(), originalIce = ice.clone();
        var input = new CirqueWallHistory.Input(SIDE, ground, f.floor, zero, zero, frost, zero, zero, null);
        int[] callbacks = {0};
        boolean[] sawCut = {false};
        var climate = new CirqueWallHistory.StageClimate() {
            public CirqueWallHistory.Input at(int epoch, double[] surface, double[] currentIce) { return input; }
            public boolean updatesEachIceStep() { return true; }
            public boolean updatesBedEachIceStep() { return dynamic; }
            public CirqueWallHistory.Input beginIceStep(int epoch, double[] currentRock,
                    double[] currentGround, double[] currentIce) {
                require(epoch == 3, "substep retains the climate epoch");
                callbacks[0]++;
                for (int i = 0; i < N; i++) {
                    close(currentRock[i], rock[i] - f.basal[i], "climate reads updated cumulative rock geometry");
                    close(currentGround[i], currentRock[i]
                            + (f.alluvial[i] + f.deposit[i]) / CirqueWallHistory.SOLID_FRACTION,
                            "climate reads cover after entrainment and meltout");
                    sawCut[0] |= currentRock[i] < rock[i];
                }
                return input;
            }
        };
        var pulse = CirqueIceTransport.evolveSplitMobility(input, ground, ice, CirqueIceTransport.STEP_YEARS,
                0, 0, rock, true, true, heat, f.debris, climate, 3, f.work, () -> {});
        if (dynamic) {
            require(callbacks[0] == CirqueIceTransport.STEPS && sawCut[0],
                    "all substeps, including the first, refresh climate from evolving geometry");
            for (int i = 0; i < N; i++) {
                close(pulse.rockSurface()[i], rock[i] - f.basal[i], "final rock geometry closes the debit");
                close(pulse.groundSurface()[i], pulse.rockSurface()[i]
                        + (f.alluvial[i] + f.deposit[i]) / CirqueWallHistory.SOLID_FRACTION,
                        "final ground includes deposited meltout");
                require(pulse.rockSurface()[i] >= f.floor[i], "dynamic geometry respects the rock floor");
            }
        }
        require(Arrays.equals(ground, originalGround) && Arrays.equals(rock, originalRock)
                && Arrays.equals(ice, originalIce), "ice evolution preserves caller-owned input arrays");
        f.debris.settle(f.deposit, true);
        close(Arrays.stream(f.deposit).sum() + Arrays.stream(f.alluvial).sum(),
                .2 * N + .05 + Arrays.stream(f.basal).sum(), "dynamic transport closes the mineral budget");
        require(Math.abs(pulse.residual()) < 1e-9, "dynamic transport closes the ice budget");
        return pulse;
    }

    private static void verifyParticleSources() {
        var clean = fixture(1);
        clean.work.slide(CENTRE, 0, 10, 100);
        clean.settle();
        require(clean.basal[CENTRE] == 0, "clean sliding ice has no abrasive particles");
        clean.debris.load(CENTRE, .5);
        clean.work.slide(CENTRE, 0, 10, 100);
        clean.settle();
        require(clean.basal[CENTRE] == 0, "ordinary rockfall cargo cannot become basal tools directly");

        var late = fixture(1);
        late.alluvial[CENTRE] = .1;
        late.work.slide(CENTRE, 0, 10, 1e6);
        late.work.slide(CENTRE, 1, 10, 1e6);
        late.settle();
        require(late.basal[CENTRE] == 0 && late.alluvial[CENTRE] == 0,
                "first step entrains real cover without retroactive abrasion on either axis");
        require(late.debris.basalTools(CENTRE) == .1, "entrained cover supplies basal tools");
        late.work.slide(CENTRE, 0, 10, 1);
        late.settle();
        close(late.basal[CENTRE], 1e-4 * .1 / 5, "late tools can claim only subsequent motion");
        double[] settled = new double[N];
        late.debris.settle(settled, true);
        close(settled[CENTRE], .1 + late.basal[CENTRE], "entrainment and new bed loss close the solid budget");

        var bare = fixture(1);
        bare.debris.entrainBasal(CENTRE, .5);
        bare.work.slide(CENTRE, 0, 10, 100);
        bare.settle();
        var covered = fixture(1);
        covered.debris.entrainBasal(CENTRE, .5);
        covered.alluvial[CENTRE] = .3;
        covered.deposit[CENTRE] = .4;
        covered.talus[CENTRE] = .2;
        covered.work.slide(CENTRE, 0, 10, 100);
        covered.settle();
        close(covered.alluvial[CENTRE], 0, "alluvial debit is limited to the real stock");
        close(covered.deposit[CENTRE], .2, "deposit debit uses the remaining transfer capacity");
        require(covered.talus[CENTRE] <= covered.deposit[CENTRE], "talus remains a subset of ground deposit");
        require(covered.basal[CENTRE] == 0 && bare.basal[CENTRE] > 0,
                "entrained cover and bed abrasion share the accepted load allowance");
        covered.debris.settle(covered.deposit, true);
        close(Arrays.stream(covered.deposit).sum() + Arrays.stream(covered.alluvial).sum(),
                1.2 + Arrays.stream(covered.basal).sum(), "finite cover and cargo are conserved");
    }

    private static void verifyAdvectionAndMelt() {
        var debris = new CirqueIceDebris(N);
        debris.load(CENTRE, .3);
        debris.entrainBasal(CENTRE, .2);
        debris.move(CENTRE, CENTRE + 1, 10, 4);
        close(debris.basalTools(CENTRE), .12, "tools leave with accepted donor ice");
        close(debris.basalTools(CENTRE + 1), .08, "receiver gets the same basal tools");
        debris.melt(CENTRE + 1, 4, 2);
        double[] settled = new double[N];
        debris.settle(settled, false);
        close(settled[CENTRE + 1], .1, "melt deposits its proportional cargo");
        close(debris.basalTools(CENTRE + 1), .04, "melt removes its proportional tools");
        debris.settle(settled, true);
        close(Arrays.stream(settled).sum(), .5, "advection and melt conserve all solids");
        require(debris.basalTools(CENTRE) == 0 && debris.basalTools(CENTRE + 1) == 0,
                "postglacial settlement clears tools");
        double[] first = settled.clone();
        debris.settle(settled, true);
        require(Arrays.equals(first, settled), "settling twice cannot duplicate solids");
    }

    private static void verifyFiniteStocks() {
        var f = fixture(.02);
        f.debris.entrainBasal(CENTRE, .5);
        f.work.slide(CENTRE, 0, 10, 1e6);
        f.settle();
        close(f.basal[CENTRE], .02, "stage cap limits abrasion");
        f.work.slide(CENTRE, 0, 10, 1e6);
        f.settle();
        close(f.basal[CENTRE], .02, "repeated substeps share the stage cap");
        f.work.beginStage();
        f.floor[CENTRE] = 99.97;
        f.bed[CENTRE] = 99.98;
        f.work.slide(CENTRE, 0, 10, 1e6);
        f.settle();
        close(f.basal[CENTRE], .03, "next stage respects the remaining rock floor");
        close(f.work.cut(CENTRE), .01, "stage cut excludes previous stages");
        f.work.slide(0, 0, 10, 1e6);
        f.settle();
        require(f.basal[0] == 0, "halo boundaries are not locally eroded");
        double[] settled = new double[N];
        f.debris.settle(settled, true);
        close(Arrays.stream(settled).sum(), .5 + Arrays.stream(f.basal).sum(), "rock debit equals new cargo");
    }

    private static void verifyDiagonalWork() {
        var xy = fixture(1);
        xy.debris.entrainBasal(CENTRE, .5);
        xy.work.slide(CENTRE, 0, 10, 3);
        xy.work.slide(CENTRE, 1, 10, 4);
        xy.settle();
        close(xy.basal[CENTRE], 1e-4 * .1 * 5, "fixed-load diagonal uses component norm");
        var yx = fixture(1);
        yx.debris.entrainBasal(CENTRE, .5);
        yx.work.slide(CENTRE, 1, 10, 4);
        yx.work.slide(CENTRE, 0, 10, 3);
        yx.settle();
        close(xy.basal[CENTRE], yx.basal[CENTRE], "swapped axes agree for fixed tools");
        xy.work.beginIceStep();
        xy.work.slide(CENTRE, 0, 10, 3);
        xy.settle();
        close(xy.basal[CENTRE], 1e-4 * .1 * 8, "new substep starts a new distance integral");
        xy.settle();
        close(xy.basal[CENTRE], 1e-4 * .1 * 8, "repeated settlement cannot repeat abrasion");

        var opposed = fixture(1);
        opposed.debris.entrainBasal(CENTRE, .5);
        opposed.work.slide(CENTRE, 0, 10, 3);
        opposed.work.slide(CENTRE, 0, 10, 4);
        opposed.settle();
        close(opposed.basal[CENTRE], 1e-4 * .1 * 7,
                "accepted work on opposite faces does not cancel");
    }

    private static void verifyEntrainmentOrder() {
        var xy = fixture(1);
        xy.alluvial[CENTRE] = .1;
        xy.work.slide(CENTRE, 0, 10, 3);
        xy.work.slide(CENTRE, 1, 10, 4);
        xy.settle();
        var yx = fixture(1);
        yx.alluvial[CENTRE] = .1;
        yx.work.slide(CENTRE, 1, 10, 4);
        yx.work.slide(CENTRE, 0, 10, 3);
        yx.settle();
        close(xy.basal[CENTRE], yx.basal[CENTRE], "entrainment cannot make abrasion depend on axis order");
        require(xy.basal[CENTRE] == 0, "newly entrained tools wait until the next step");
        xy.work.slide(CENTRE, 0, 10, 3);
        xy.work.slide(CENTRE, 1, 10, 4);
        xy.settle();
        close(xy.basal[CENTRE], 1e-4 * .02 * 5, "next step uses the complete component norm");
    }

    private static void verifyArrivingTools() {
        var f = fixture(1);
        f.debris.entrainBasal(CENTRE - 1, .2);
        f.work.slide(CENTRE, 0, 10, 100);
        f.settle();
        f.debris.move(CENTRE - 1, CENTRE, 100, 100);
        require(f.basal[CENTRE] == 0, "arriving tools cannot claim completed motion");
        f.work.slide(CENTRE, 0, 10, 100);
        f.settle();
        close(f.basal[CENTRE], 1e-4 * .04 * 100, "arriving tools work in the following step");

        var dry = fixture(1);
        dry.startIce[CENTRE] = 0;
        dry.alluvial[CENTRE] = .1;
        dry.work.slide(CENTRE, 0, 10, 100);
        dry.settle();
        require(dry.basal[CENTRE] == 0 && dry.alluvial[CENTRE] == .1,
                "step-start dry cells have no basal work allowance");
    }

    private static void verifyEvacuatedDonor() {
        var f = fixture(1);
        double[] bed = new double[N], ice = new double[N], zero = new double[N];
        bed[CENTRE] = 100;
        ice[CENTRE] = 20;
        f.floor[CENTRE] = bed[CENTRE] - 10;
        f.alluvial[CENTRE] = .05;
        f.debris.entrainBasal(CENTRE, .2);
        var heat = new CirqueIceHeat(N);
        for (int i = 0; i < N; i++) heat.initialize(i, 0);
        var input = new CirqueWallHistory.Input(SIDE, bed, f.floor, zero, zero, zero, zero, zero, null);
        var pulse = CirqueIceTransport.evolveSplitMobility(input, bed, ice,
                RetreatGroundOperator.COLD_PULSE_YEARS, 0, 0, bed, true, true, heat, f.debris,
                null, 0, f.work, () -> {});
        require(pulse.ice()[CENTRE] == 0,
                "fixture must fully evacuate donor ice, remaining=" + pulse.ice()[CENTRE]);
        require(f.basal[CENTRE] > 0,
                "a fully evacuated donor retains its accepted basal work");
        for (int i = 0; i < N; i++) if (i != CENTRE)
            require(f.basal[i] == 0, "newly occupied receivers cannot reuse arriving tools in the same step");
        f.debris.settle(f.deposit, true);
        close(f.deposit[CENTRE], 0, "new solids leave with the fully evacuated donor ice");
        close(Arrays.stream(f.deposit).sum() + Arrays.stream(f.alluvial).sum(),
                .25 + f.basal[CENTRE], "evacuated donor conserves pre-existing tools, cover and bed loss");
    }

    private static void verifyTransportGates() {
        double warm = transportCut(0, true);
        double frozen = transportCut(-25, true);
        double stationary = transportCut(0, false);
        require(warm > 0 && frozen == 0 && stationary == 0,
                "only actual warm-bed transport can debit rock");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_CAUSAL_TRANSPORT warm_cut_m=%.9g frozen_cut_m=%.9g stationary_cut_m=%.9g%n",
                warm, frozen, stationary);
    }

    private static double transportCut(double temperature, boolean sloping) {
        var f = fixture(1);
        double[] bed = new double[N], ice = new double[N], zero = new double[N], air = new double[N];
        Arrays.fill(ice, 80);
        Arrays.fill(air, temperature);
        var heat = new CirqueIceHeat(N);
        for (int i = 0; i < N; i++) {
            bed[i] = sloping ? 100 - 12 * (i % SIDE) : 100;
            f.floor[i] = bed[i] - 10;
            heat.initialize(i, temperature);
            f.debris.entrainBasal(i, .2);
        }
        var input = new CirqueWallHistory.Input(SIDE, bed, f.floor, zero, zero, zero, zero, air, null);
        var pulse = CirqueIceTransport.evolveSplitMobility(input, bed, ice, CirqueIceTransport.STEP_YEARS,
                0, 0, bed, true, true, heat, f.debris, null, 0, f.work, () -> {});
        double cut = Arrays.stream(f.basal).sum();
        f.debris.settle(f.deposit, true);
        close(Arrays.stream(f.deposit).sum(), .2 * N + cut, "accepted transport closes the mineral budget");
        require(Math.abs(pulse.residual()) < 1e-9, "accepted transport closes the ice budget");
        return cut;
    }

    private record Fixture(double[] bed, double[] startIce, double[] floor, double[] alluvial,
                           double[] deposit, double[] talus, double[] basal,
                           CirqueIceDebris debris, CirqueBasalWork work) {
        void settle() {
            work.settleIceStep(bed, startIce, debris);
        }
    }

    private static Fixture fixture(double stageCap) {
        double[] bed = new double[N], startIce = new double[N], floor = new double[N],
                alluvial = new double[N], deposit = new double[N],
                talus = new double[N], basal = new double[N];
        Arrays.fill(bed, 100);
        Arrays.fill(startIce, 100);
        Arrays.fill(floor, 90);
        return new Fixture(bed, startIce, floor, alluvial, deposit, talus, basal, new CirqueIceDebris(N),
                new CirqueBasalWork(SIDE, floor, alluvial, deposit, talus, basal, stageCap));
    }

    private static void close(double actual, double expected, String message) {
        require(Math.abs(actual - expected) < 1e-11, message + " actual=" + actual + " expected=" + expected);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
