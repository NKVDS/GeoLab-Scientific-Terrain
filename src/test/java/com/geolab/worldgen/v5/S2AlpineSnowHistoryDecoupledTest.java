package com.geolab.worldgen.v5;

import com.geolab.worldgen.v5.climate.L7ClimateFields;

public final class S2AlpineSnowHistoryDecoupledTest {
    private static int checks;

    public static void main(String[] args) {
        testEvolveWithL7ClimateFields();
        testWaterClosureWithOrographicForcing();
        System.out.println("S2AlpineSnowHistoryDecoupledTest passed: " + checks + " checks");
    }

    private static void testEvolveWithL7ClimateFields() {
        long seed = 73L;
        // Surface column in true alpine elevation band (H = Y + 1024 ~ 2600m -> Y = 1576)
        double surfaceY = 1576.0;
        S2AlpineSnowHistory.SurfaceSource surface = (x, z, cancelled) -> new S2RockfallHistory.Column(surfaceY, 0.0);

        S2AlpineSnowHistory.ClimateSource climate = (x, z) -> new S2AlpineSnowHistory.PhysicalFields(
                -8.0, 3.0, 12.0, 16.0, 0.95, 0.0065
        );

        var patch = S2AlpineSnowHistory.evolve(seed, surface, climate, 0, 0, 2, 2, () -> false);
        check(patch != null, "patch evolved successfully");
        check(patch.cells().size() == 4, "4 cells in patch");

        for (var cell : patch.cells()) {
            check(cell.history().size() == S2AlpineSnowHistory.EPOCHS, "4 epochs");
            double previousFinal = 0.0;
            for (int e = 0; e < cell.history().size(); e++) {
                var step = cell.history().get(e);
                // Water balance verification
                double expected = step.initialSnowWater() + step.snowfallWater() + step.incomingSnowWater()
                        - step.outgoingSnowWater() - step.meltedSnowWater() - step.finalSnowWater();
                check(Math.abs(expected - step.waterResidual()) < 1e-9, "residual matches algebraic balance");
                check(Math.abs(step.waterResidual()) < 1e-9, "water residual effectively zero");
                if (e > 0) {
                    check(Math.abs(step.initialSnowWater() - previousFinal) < 1e-9, "epoch continuity");
                }
                previousFinal = step.finalSnowWater();
            }
        }
    }

    private static void testWaterClosureWithOrographicForcing() {
        long seed = 101L;
        // Sloped surface causing non-zero orographic slope
        S2AlpineSnowHistory.SurfaceSource slopedSurface = (x, z, cancelled) ->
                new S2RockfallHistory.Column(1500.0 + 0.3 * x - 0.2 * z, 0.0);

        S2AlpineSnowHistory.ClimateSource windyClimate = (x, z) -> new S2AlpineSnowHistory.PhysicalFields(
                12.0, -6.0, 8.0, 14.0, 1.0, 0.0065
        );

        var patch = S2AlpineSnowHistory.evolve(seed, slopedSurface, windyClimate, -1, -1, 3, 3, () -> false);
        for (var cell : patch.cells()) {
            for (var step : cell.history()) {
                double residual = step.initialSnowWater() + step.snowfallWater() + step.incomingSnowWater()
                        - step.outgoingSnowWater() - step.meltedSnowWater() - step.finalSnowWater();
                check(Math.abs(residual) < 1e-9, "strict water closure on orographic slope");
            }
        }
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
