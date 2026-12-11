package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;
import java.util.Locale;

/** Regression for instantaneous catchment ice, finite transport and thermal pickup. */
final class CirqueIceTransportTest {
    static void verifySplitImplicit() {
        verifyTransientExposure();
        for (double supply : new double[]{40, 400}) for (double temperature : new double[]{-15, 0})
            verifySplitImplicit(supply, temperature);
    }

    private static void verifyTransientExposure() {
        int side = 5, toe = 12, n = side * side;
        double[] bed = new double[n], start = new double[n], end = new double[n], exposure = new double[8 * n];
        boolean[] flowing = new boolean[n];
        bed[toe + 1] = 10;
        bed[toe - 1] = 20;
        start[toe] = 4;
        end[toe] = 16;
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, start, end, flowing, 5, exposure, null);
        require(Arrays.stream(exposure).sum() == 0, "stationary ice cannot supply a flowing toe");
        flowing[toe] = true;
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, start, end, flowing, 5, exposure, null);
        require(exposure[8 * toe] == 7.5, "early exposure before burial was lost");
        require(exposure[8 * toe + 4] == 50, "continuously exposed face integral");
        require(exposure[8 * toe + 2] == 0, "always buried face eroded");
        System.out.println("CIRQUE_TRANSIENT_EXPOSURE_OK transient_m_year=7.5 open_m_year=50.0 covered_m_year=0.0");
    }

    static void verifyTransientMargin() {
        int side = 5, n = side * side, toe = 12, west = 8 * toe + 4;
        double[] bed = new double[n], before = new double[n], after = new double[n],
                exposure = new double[8 * n], departure = new double[2 * n];
        boolean[] flowing = new boolean[n];
        flowing[toe] = true;
        bed[toe - 1] = 24;
        before[toe] = 40;
        departure[2 * toe] = 2;
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, before, after, flowing, 5, exposure, departure);
        require(Math.abs(exposure[west] - 62.9375) < 1e-10, "gap opened and vanished within one substep");
        double whole = exposure[west];
        double[] middle = after.clone();
        middle[toe] = 20;
        Arrays.fill(exposure, 0);
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, before, middle, flowing, 2.5, exposure, departure);
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, middle, after, flowing, 2.5, exposure, departure);
        require(Math.abs(exposure[west] - whole) < 1e-10, "gap integration must be partition invariant for linear ice");
        Arrays.fill(exposure, 0);
        departure[2 * toe] = -2;
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, before, after, flowing, 5, exposure, departure);
        require(exposure[west] == 36, "flow toward the wall must not open the gap");
        Arrays.fill(exposure, 0);
        departure[2 * toe] = 2;
        before[toe - 1] = after[toe - 1] = 2;
        CirqueWallHistory.accumulateFaceExposure(side, bed, bed, before, after, flowing, 5, exposure, departure);
        require(exposure[west] == 36, "covered crest must not open the gap");
        System.out.println("CIRQUE_TRANSIENT_MARGIN_OK retreat_m_year=62.9375 direct_only_m_year=36.0");
    }

    private static void verifySplitImplicit(double supplied, double degreesC) {
        int side = 17, n = side * side;
        double[] bed = new double[n], supply = new double[n], temperature = new double[n];
        Arrays.fill(supply, supplied);
        Arrays.fill(temperature, degreesC);
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++)
            bed[z * side + x] = x < 8 ? 2600 : 2000;
        var input = input(side, bed, supply, temperature, null);
        var reference = CirqueIceTransport.evolveSplitMobility(input, bed, new double[n], .009765625, 0, 0, () -> {});
        var explicitReference = CirqueIceTransport.evolve(input, bed, .009765625, () -> {});
        var archived = CirqueIceTransport.evolve(input, bed, 5, () -> {});
        double explicitError = 0, archivedError = 0;
        for (int i = 0; i < n; i++) {
            explicitError = Math.max(explicitError, Math.abs(explicitReference.ice()[i] - reference.ice()[i]));
            archivedError = Math.max(archivedError, Math.abs(archived.ice()[i] - reference.ice()[i]));
        }
        System.out.printf(Locale.ROOT, "ICE_SOLVER_COMPARISON supply_m=%.1f temperature_C=%.1f explicit_reference_error_m=%.6f archived_error_m=%.6f archived_limited_fraction=%.6f%n",
                supplied, degreesC, explicitError, archivedError, archived.limitedFraction());
        double previousError = Double.POSITIVE_INFINITY;
        for (double years : new double[]{5, 2.5, 1.25, .625, .3125, .15625, .078125}) {
            var run = CirqueIceTransport.evolveSplitMobility(input, bed, new double[n], years, 0, 0, () -> {});
            double error = 0;
            for (int i = 0; i < n; i++) {
                error = Math.max(error, Math.abs(run.ice()[i] - reference.ice()[i]));
                require(Double.isFinite(run.ice()[i]) && run.ice()[i] >= 0, "implicit ice positivity");
            }
            System.out.printf(Locale.ROOT, "SPLIT_IMPLICIT_ICE supply_m=%.1f temperature_C=%.1f step_years=%.9f max_error_m=%.6f residual=%.9g%n",
                    supplied, degreesC, years, error, run.residual());
            require(error < previousError, "implicit cliff refinement must reduce thickness error");
            previousError = error;
        }
    }

    static void verify() {
        verifyContinuousInventory();
        int side = 17, n = side * side;
        double[] bed = new double[n], supply = new double[n], temperature = new double[n];
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            bed[i] = 2000 + 10 * Math.abs(x - 8) - 3 * z;
            supply[i] = 40;
            temperature[i] = -15;
        }
        var input = input(side, bed, supply, temperature, null);
        var archived = CirqueWallHistory.evolveLocalFaceExposure(input, () -> {}, null);
        var corrected = CirqueWallHistory.evolveIceTransport(input, () -> {}, null);
        double oldPeak = Arrays.stream(archived.peakIce()).max().orElseThrow();
        double newPeak = Arrays.stream(corrected.peakIce()).max().orElseThrow();
        require(oldPeak > 1.25 * newPeak, "fixture must reproduce instantaneous catchment concentration");
        require(Arrays.stream(corrected.bedCut()).sum() == 0, "frozen bed cannot abrade");
        double referenceError = 0, coarseError = 0;
        var coarse = CirqueIceTransport.evolve(input, bed, 5, () -> {});
        var refined = CirqueIceTransport.evolve(input, bed, 2.5, () -> {});
        var reference = CirqueIceTransport.evolve(input, bed, .625, () -> {});
        for (int i = 0; i < n; i++) {
            coarseError = Math.max(coarseError, Math.abs(coarse.ice()[i] - reference.ice()[i]));
            referenceError = Math.max(referenceError, Math.abs(refined.ice()[i] - reference.ice()[i]));
        }
        require(referenceError < coarseError, "time refinement must reduce ice thickness error");

        // Stress the positivity limiter with thick warm ice on a cliff.
        Arrays.fill(supply, 400);
        Arrays.fill(temperature, 0);
        for (int i = 0; i < n; i++) bed[i] = i % side < 8 ? 2600 : 2000;
        var warm = CirqueIceTransport.evolve(input(side, bed, supply, temperature, null), bed, () -> {});
        require(warm.limitedFraction() > 0, "cliff fixture must exercise the flux limiter");
        for (int i = 0; i < n; i++) {
            require(Double.isFinite(warm.ice()[i]) && warm.ice()[i] >= 0, "negative/nonfinite ice");
            for (int d = 0; d < 4; d++)
                require(warm.temperateOutgoing()[4*i+d] <= warm.outgoing()[4*i+d], "warm flux exceeds total");
        }

        double[] ablation = new double[n];
        Arrays.fill(temperature, -15);
        Arrays.fill(supply, 0);
        for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
            int i = z * side + x;
            bed[i] = 2000 - 12 * x;
            if (x < 8) supply[i] = 80;
            else ablation[i] = 4;
        }
        var melting = CirqueIceTransport.evolve(input(side, bed, supply, temperature, ablation), bed, () -> {});
        require(melting.ablation() > 0 && melting.ice()[8 * side + 8] > 0,
                "flow must supply and melt ice beyond the local accumulation zone");
        require(Arrays.stream(melting.temperateOutgoing()).sum() == 0, "cold ice classified as basal sliding");
        System.out.printf(Locale.ROOT,
                "CIRQUE_ICE_TRANSPORT_OK archived_peak_m=%.6f corrected_peak_m=%.6f step5_error_m=%.6f step2_5_error_m=%.6f residual=%.9g warm_limited_fraction=%.6f%n",
                oldPeak, newPeak, coarseError, referenceError, melting.residual(), warm.limitedFraction());
    }

    private static void verifyContinuousInventory() {
        int side = 9, n = side * side;
        double[] bed = new double[n], supply = new double[n], temperature = new double[n];
        Arrays.fill(bed, 2000);
        Arrays.fill(supply, 40);
        Arrays.fill(temperature, -15);
        var input = input(side, bed, supply, temperature, null);
        double[] survivingIce = new double[n];
        for (int stage = 0; stage < CirqueWallHistory.STAGES; stage++) {
            double[] before = survivingIce.clone();
            var pulse = CirqueIceTransport.evolve(input, bed, survivingIce, 5, () -> {});
            require(Arrays.equals(before, survivingIce), "initial ice mutated");
            survivingIce = pulse.ice();
            for (double ice : survivingIce)
                require(ice == 40 * (stage + 1), "surviving ice reset between stages");
            require(Math.abs(pulse.residual()) < 1e-8, "initial ice missing from mass budget");
        }
        var history = CirqueWallHistory.evolveContinuousIceTransport(input, () -> {}, null);
        require(Arrays.equals(history.peakIce(), survivingIce), "rock history lost continuous ice");
        require(Arrays.stream(history.bedCut()).sum() == 0, "frozen continuous ice eroded bed");

        Arrays.fill(supply, 0);
        double[] melt = new double[n];
        Arrays.fill(melt, 80);
        var retreat = CirqueIceTransport.evolve(input(side, bed, supply, temperature, melt),
                bed, survivingIce, 5, () -> {});
        for (double ice : retreat.ice()) require(ice == 240, "inherited ice must ablate");
        require(retreat.accumulation() == 0 && retreat.ablation() == 80 * n,
                "continuous ice ablation budget");
        System.out.printf(Locale.ROOT,
                "CONTINUOUS_CIRQUE_ICE_OK ice_years=%d peak_m=%.1f retreat_m=%.1f residual=%.9g%n",
                CirqueWallHistory.STAGES * RetreatGroundOperator.COLD_PULSE_YEARS,
                survivingIce[0], retreat.ice()[0], retreat.residual());
    }

    private static CirqueWallHistory.Input input(int side, double[] bed, double[] supply,
                                                double[] temperature, double[] ablation) {
        int n = bed.length;
        return new CirqueWallHistory.Input(side, bed, bed, new double[n], supply, new double[n], new double[n],
                temperature, new double[n], new double[n], ablation);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private CirqueIceTransportTest() {}
}
