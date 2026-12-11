package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;
import java.util.Locale;

/** Reproduces loss of avalanche nourishment when local melt is applied before routing. */
final class CirqueSnowRedistributionTest {
    static void verify() {
        int side = 17, n = side * side, donor = 8 * side + 7, toe = donor + 1;
        double[] bed = new double[n], snow = new double[n], melt = new double[n];
        Arrays.fill(snow, 1);
        for (double angle : new double[]{0, 20, 30}) {
            double gradient = Math.tan(Math.toRadians(angle));
            for (int i = 0; i < n; i++) bed[i] = 2000 - 24 * gradient * (i % side);
            var gentle = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {});
            for (int i = 0; i < n; i++)
                require(Math.abs(gentle.retainedWater()[i] - snow[i]) < 1e-12, "gentle terrain lost snow");
            require(Math.abs(gentle.residualWater()) < 1e-9, "gentle snow budget");
        }
        // Only one donor has fresh snowfall. Its steep face opens onto a flat toe.
        Arrays.fill(snow, 0);
        Arrays.fill(bed, 2000);
        bed[donor] = 2080;
        snow[donor] = 1;
        var redistributed = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {});
        require(redistributed.retainedWater()[donor] == 0 && redistributed.retainedWater()[toe] > 0,
                "steep face must nourish its lower toe");
        require(redistributed.truncatedWater() == 0, "short cliff must finish deposition");
        require(Math.abs(Arrays.stream(redistributed.retainedWater()).sum() - 1) < 1e-12,
                "fresh snow must be conserved");

        // A donor with a negative local annual balance can still supply the cold toe.
        melt[donor] = 2;
        var input = grossInput(side, bed, snow, melt);
        var pulse = CirqueIceTransport.evolve(input, bed, () -> {});
        require(pulse.ice()[toe] > 0, "snow was melted before it could leave its donor");
        require(pulse.ice()[donor] == 0 && Math.abs(pulse.residual()) < 1e-12, "warm donor ice budget");
        var history = CirqueWallHistory.evolveIceTransport(input, () -> {}, null);
        require(history.peakIce()[toe] > 0, "all-negative local net balances skipped gross-snow history");
        Arrays.fill(melt, 100);
        var exhausted = CirqueIceTransport.evolve(grossInput(side, bed, snow, melt), bed, () -> {});
        require(Arrays.stream(exhausted.ice()).sum() == 0, "recipient melt must exhaust delivered snow");

        // A long steep path exposes the finite reach without deleting the residual mass.
        for (int i = 0; i < n; i++) bed[i] = 3000 - 80 * (i % side);
        var bounded = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {});
        require(bounded.truncatedWater() > 0, "runout bound must be observable");
        require(Math.abs(bounded.residualWater()) < 1e-12, "bounded routing lost snow");
        var routing = new CirqueSnowRedistribution.Routing(side, 24, bed, () -> {});
        var reused = routing.redistribute(snow, () -> {});
        require(Arrays.equals(reused.retainedWater(), bounded.retainedWater())
                && Arrays.equals(reused.exportedWater(), bounded.exportedWater()), "cached snow routing changed arithmetic");
        Arrays.fill(snow, 0);
        var cleared = routing.redistribute(snow, () -> {});
        require(Arrays.stream(cleared.retainedWater()).sum() == 0 && Arrays.stream(cleared.exportedWater()).sum() == 0,
                "reused routing leaked previous snow inventory");
        var dry = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {});
        require(Arrays.stream(dry.retainedWater()).sum() == 0 && dry.truncatedWater() == 0, "dry slope created snow");
        verifyGeometryRefresh();
        verifyShiftedWindow();
        verifyRetreatStage();
        verifyRetreatWindow();
        verifyInvalidForcing(side, bed, snow, melt);
        System.out.printf(Locale.ROOT,
                "CIRQUE_SNOW_REDISTRIBUTION_OK warm_donor_toe_ice_m=%.6f snow_residual=%.9g ice_residual=%.9g bounded_mobile_water_m=%.6f%n",
                pulse.ice()[toe], redistributed.residualWater(), pulse.residual(), bounded.truncatedWater());
    }

    private static void verifyGeometryRefresh() {
        int side = 19, n = side * side;
        double[] bed = new double[n], snow = new double[n];
        for (int i = 0; i < n; i++) {
            bed[i] = 2500 + 100 * Math.sin(i * .57);
            snow[i] = .1 + (i % 11) / 5.0;
        }
        var routing = new CirqueSnowRedistribution.Routing(side, 24, bed, () -> {});
        var previous = routing.redistribute(snow, () -> {}).retainedWater().clone();
        // Change the same borrowed array at interior, edge and corner cells.
        bed[0] += 49;
        bed[side - 1] -= 33;
        bed[9 * side + 10] += 66;
        routing.refreshGeometry(bed, () -> {});
        var updated = verifyAgainstFullSnowGeometry(side, bed, snow, routing);
        require(!Arrays.equals(previous, updated.retainedWater()), "geometry refresh fixture must change snow routing");
        routing.refreshGeometry(bed, () -> {});
        verifyAgainstFullSnowGeometry(side, bed, snow, routing);

        // Cancel after refresh has started writing weights, then retry.
        bed[n - 1] -= 30;
        int[] rows = {0};
        try {
            routing.refreshGeometry(bed, () -> {
                if (++rows[0] == 2 * side) throw new java.util.concurrent.CancellationException();
            });
            throw new AssertionError("routing ignored refresh cancellation");
        } catch (java.util.concurrent.CancellationException expected) {
            routing.refreshGeometry(bed, () -> {});
        }
        verifyAgainstFullSnowGeometry(side, bed, snow, routing);
        System.out.println("CIRQUE_SNOW_REFRESH_OK interior=true edge=true corner=true unchanged=true cancelled_retry=true");
    }

    private static CirqueSnowRedistribution.Result verifyAgainstFullSnowGeometry(int side, double[] bed, double[] snow,
            CirqueSnowRedistribution.Routing routing) {
        var expected = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {});
        var actual = routing.redistribute(snow, () -> {});
        require(Arrays.equals(expected.retainedWater(), actual.retainedWater())
                && Arrays.equals(expected.exportedWater(), actual.exportedWater())
                && expected.truncatedWater() == actual.truncatedWater()
                && expected.snowfallWater() == actual.snowfallWater()
                && expected.residualWater() == actual.residualWater(), "partial geometry differs from full reconstruction");
        return actual;
    }

    private static void verifyRetreatStage() {
        var model = S2MacroPatchEngine.CIRQUE_SNOW_REDISTRIBUTION_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        double[] summitWeathering = new double[2];
        for (int run = 0; run < 2; run++) {
            var operator = new RetreatGroundOperator(run == 1);
            var window = new GeoStateWindow(0, 0, operator.causalHaloRings4m());
            var bed = window.channel(FieldKey.Z_BEDROCK);
            var floor = window.channel(FieldKey.Z_ROCK_FLOOR);
            Arrays.fill(bed, 2400);
            Arrays.fill(floor, 2390);
            Arrays.fill(window.channel(FieldKey.ERODIBILITY), 1);
            int centre = window.side() / 2, summit = centre * window.side() + centre;
            bed[summit] += 160;
            floor[summit] += 160;
            operator.apply(window, new GeoOperator.Context(73, identity, () -> false));
            summitWeathering[run] = window.channel(FieldKey.H_REGOLITH)[summit];
            require(window.activeInset4m() == operator.causalHaloRings4m(), "retreat snow halo was not consumed");
        }
        require(summitWeathering[0] > 0 && summitWeathering[1] == 0,
                "retreat stage kept a cold ice stock on a cliff after its snow was exported");
        double[] bed = new double[25], snow = new double[25];
        Arrays.fill(snow, 1);
        bed[12] = 8;
        var coarse = CirqueSnowRedistribution.redistribute(5, 24, bed, snow, () -> {});
        var fine = CirqueSnowRedistribution.redistribute(5, 4, bed, snow, () -> {});
        require(coarse.retainedWater()[12] == 1 && fine.retainedWater()[12] == 0,
                "snow slope must use the process-grid spacing");
        System.out.printf(Locale.ROOT, "RETREAT_SNOW_REDISTRIBUTION_OK summit_weathering_control_m=%.6f corrected_m=%.6f%n",
                summitWeathering[0], summitWeathering[1]);
    }

    private static void verifyShiftedWindow() {
        int side = 21, n = side * side;
        double[][] result = new double[2][];
        for (int window = 0; window < 2; window++) {
            double[] bed = new double[n], snow = new double[n];
            for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                int wx = x + 2 * window, wz = z - 2 * window, i = z * side + x;
                bed[i] = 3000 + 100 * Math.cos(wx * .4) * Math.sin(wz * .3);
                snow[i] = 1 + .2 * Math.sin(wx * .3);
            }
            result[window] = CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {}).retainedWater();
        }
        for (int z = 6; z <= 12; z++) for (int x = 8; x <= 14; x++)
            require(result[0][z * side + x] == result[1][(z + 2) * side + x - 2], "snow depends on window boundary");
    }

    private static void verifyRetreatWindow() {
        var model = S2MacroPatchEngine.CIRQUE_SNOW_REDISTRIBUTION_VERSION;
        var identity = S2WorldNbt.prepare(73, model, S2WorldNbt.generationIdentity(model));
        var operator = new RetreatGroundOperator(true);
        GeoStateWindow[] windows = new GeoStateWindow[2];
        for (int run = 0; run < windows.length; run++) {
            int priorInset = run * 4;
            var window = new GeoStateWindow(0, 0, operator.causalHaloRings4m() + priorInset);
            windows[run] = window;
            window.consumeHaloRings(priorInset);
            for (int z = priorInset; z < window.side() - priorInset; z++) {
                for (int x = priorInset; x < window.side() - priorInset; x++) {
                    int i = window.index(x, z);
                    double wx = window.worldMetreX(x), wz = window.worldMetreZ(z);
                    double bed = 2600 + 80 * Math.sin(wx * .025) * Math.cos(wz * .018);
                    window.channel(FieldKey.Z_BEDROCK)[i] = bed;
                    window.channel(FieldKey.Z_ROCK_FLOOR)[i] = bed - 80;
                    window.channel(FieldKey.ERODIBILITY)[i] = .8 + .1 * Math.cos(wx * .03);
                    window.channel(FieldKey.H_REGOLITH)[i] = .02;
                    window.channel(FieldKey.H_TALUS)[i] = .03;
                    window.channel(FieldKey.H_GLACIAL_TILL)[i] = .04;
                    window.channel(FieldKey.H_ALLUVIAL_GRAVEL)[i] = .05;
                    window.channel(FieldKey.H_ALLUVIAL_SILT)[i] = .06;
                }
            }
            operator.apply(window, new GeoOperator.Context(73, identity, () -> false));
            require(window.activeInset4m() == window.totalHalo4m(), "retreat causal halo mismatch");
        }
        int changed = 0;
        for (int z = 0; z < GeoStateWindow.CORE_NODES_SIDE; z++) {
            for (int x = 0; x < GeoStateWindow.CORE_NODES_SIDE; x++) {
                int a = windows[0].index(x + windows[0].totalHalo4m(), z + windows[0].totalHalo4m());
                int b = windows[1].index(x + windows[1].totalHalo4m(), z + windows[1].totalHalo4m());
                for (var field : operator.writes())
                    require(windows[0].channel(field)[a] == windows[1].channel(field)[b],
                            "integrated retreat depends on inactive window padding: " + field);
                if (windows[0].channel(FieldKey.H_REGOLITH)[a] > .02) changed++;
            }
        }
        require(changed > 0, "retreat window fixture must exercise ice and weathering");
        System.out.printf(Locale.ROOT, "RETREAT_SNOW_WINDOW_OK nodes=1089 fields=4 weathered_nodes=%d%n", changed);
    }

    private static void verifyInvalidForcing(int side, double[] bed, double[] snow, double[] melt) {
        snow[0] = -1;
        expectInvalid(() -> CirqueSnowRedistribution.redistribute(side, bed, snow, () -> {}));
        snow[0] = Double.NaN;
        expectInvalid(() -> CirqueWallHistory.evolveIceTransport(grossInput(side, bed, snow, melt), () -> {}, null));
        snow[0] = 0;
        melt[0] = Double.POSITIVE_INFINITY;
        expectInvalid(() -> CirqueWallHistory.evolveIceTransport(grossInput(side, bed, snow, melt), () -> {}, null));
        melt[0] = 0;
        var incomplete = new CirqueWallHistory.Input(side, bed, bed, new double[bed.length], new double[bed.length],
                new double[bed.length], new double[bed.length], new double[bed.length], new double[bed.length],
                null, null, snow, null);
        expectInvalid(() -> CirqueWallHistory.evolveIceTransport(incomplete, () -> {}, null));
    }

    private static CirqueWallHistory.Input grossInput(int side, double[] bed, double[] snow, double[] melt) {
        int n = bed.length;
        double[] temperature = new double[n];
        Arrays.fill(temperature, -10);
        return new CirqueWallHistory.Input(side, bed, bed, new double[n], new double[n], new double[n],
                new double[n], temperature, new double[n], null, null, snow, melt);
    }

    private static void expectInvalid(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("invalid gross snow forcing accepted");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private CirqueSnowRedistributionTest() {}
}
