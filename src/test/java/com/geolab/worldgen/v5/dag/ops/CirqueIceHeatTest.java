package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

final class CirqueIceHeatTest {
    static void verify() {
        double retained = CirqueIceHeat.refrozenWater(.55, .20, -12);
        require(retained > 0 && retained < .20, "refreezing must obey cold content and water inventory");
        require(Math.abs(CirqueIceHeat.newFirnTemperature(.55, retained, -12)) < 1e-12,
                "latent heat must not warm snow beyond melting");
        require(CirqueIceHeat.refrozenWater(.55, .0001, -12) == .0001
                && CirqueIceHeat.refrozenWater(.55, .2, 0) == 0
                && CirqueIceHeat.refrozenWater(0, .2, -12) == 0, "limiting cases");

        var heat = new CirqueIceHeat(2);
        heat.initialize(0, -20);
        heat.beginPhase();
        double firstWarmPulse = heat.advance(0, 200, 200, -2, -2, 5);
        require(firstWarmPulse < -18 && !heat.stable(0), "deep ice cannot respond as if already at equilibrium");
        double warm = firstWarmPulse;
        for (int i = 0; i < 1_000; i++) warm = heat.advance(0, 200, 200, -2, -2, 5);
        require(warm == 0, "persistent warm forcing allows pressure melting");
        require(Double.isNaN(heat.advance(0, 200, 0, -15, -15, 5)), "no bed state after total melt");
        require(heat.advance(0, 0, 40, -15, -15, 5) < -13, "new ice must not inherit a vanished glacier's heat");
        heat.initialize(1, -10);
        double nearSteady = heat.advance(1, 100, 100, -10, -10, 100_000);
        double steady = -10 + .065 * 100 / 2.1 - CirqueIceHeat.pressureMelting(100);
        require(Math.abs(nearSteady - steady) < .01, "conductive profile must approach the geothermal solution");
        verifyLimitedSliding();
        verifyStrainHeat();
        verifyTemperatureDependentFlow();

        var cold = transport(-12);
        var temperate = transport(1);
        require(cold.refrozenWater() > 0 && temperate.refrozenWater() == 0, "flow must retain available refrozen snow");
        require(Arrays.stream(cold.warmSlideMetres()).sum() == 0
                && Arrays.stream(temperate.warmSlideMetres()).sum() > 0, "only measured warm-flow steps permit basal wear");
        require(Math.abs(cold.residual()) < 1e-9 && Math.abs(temperate.residual()) < 1e-9, "ice mass balance");
        double additionalIce = cold.accumulation() - temperate.accumulation();
        require(Math.abs(additionalIce - RetreatGroundOperator.iceBalanceFromSnow(cold.refrozenWater(), 0)) < 1e-9,
                "additional ice must be debited from meltwater");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_ICE_HEAT_OK early_margin_c=%.3f long_margin_c=%.3f retained_water_area_m=%.3f warm_slide_m=%.3f%n",
                firstWarmPulse, warm, cold.refrozenWater(), Arrays.stream(temperate.warmSlideMetres()).sum());
    }

    private static void verifyStrainHeat() {
        int count = 2;
        double h = 100, head = 48, moved = 12, sliding = 2, start = -10;
        var heat = new CirqueIceHeat(count, true);
        var legacy = new CirqueIceHeat(count);
        heat.initialize(0, start);
        legacy.initialize(0, start);
        heat.dissipateDeformation(0, h, head, moved, sliding);
        legacy.dissipateDeformation(0, h, head, moved, sliding);
        double meanRise = heat.meanIceTemperature(0) - start;
        double basalRise = heat.basalMargin(0, h) + CirqueIceHeat.pressureMelting(h) - start;
        double expected = 9.8 * (moved - sliding) * (head - moved) / (h * 2009);
        require(Math.abs(meanRise - expected) < 1e-12 && Math.abs(basalRise - 5 * expected) < 1e-12,
                "only the resolved deformation work can enter the shear heat profile");
        require(legacy.meanIceTemperature(0) == start, "archived model must not gain shear heat");

        heat.initialize(1, start);
        heat.dissipateDeformation(1, h, head, 0, 0);
        heat.dissipateDeformation(1, h, head, moved, moved);
        require(heat.meanIceTemperature(1) == start, "no flow or pure sliding does not heat the interior by shear");
        heat.initialize(1, CirqueIceHeat.pressureMelting(h) - .001);
        heat.dissipateDeformation(1, h, head, moved, 0);
        require(heat.basalMargin(1, h) == 0 && heat.meanIceTemperature(1) < 0,
                "sensible heat cannot pass the local pressure melting point");

        var before = coldIceOnSlope(false, head);
        var after = coldIceOnSlope(true, head);
        var flat = coldIceOnSlope(true, 0);
        require(after.outgoing()[0] > 0 && Arrays.equals(before.ice(), after.ice()),
                "a single cold transfer gains heat without creating ice or changing the accepted flux");
        require(after.maxBasalMarginC()[0] > before.maxBasalMarginC()[0]
                && after.maxBasalMarginC()[0] < 0 && flat.outgoing()[0] == 0,
                "resolved shear warms the bed but must not force cold ice to slide");
        require(Arrays.stream(after.warmSlideMetres()).sum() == 0 && Math.abs(after.residual()) < 1e-9,
                "temperature change alone cannot bypass warm-sliding and ice-mass checks");
        System.out.printf(java.util.Locale.ROOT, "CIRQUE_STRAIN_HEAT_OK mean_rise_c=%.6f basal_rise_c=%.6f%n",
                meanRise, basalRise);
    }

    private static CirqueIceTransport.Result coldIceOnSlope(boolean strainHeat, double head) {
        return iceOnSlope(strainHeat, false, -15, head);
    }

    private static void verifyTemperatureDependentFlow() {
        double junction = CirqueIceHeat.softnessAt(-10);
        double cold = CirqueIceHeat.softnessAt(-20), mild = CirqueIceHeat.softnessAt(-5);
        require(junction == 3.5e-25 && cold < junction && junction < mild
                && Math.abs(CirqueIceHeat.softnessAt(-10.000001) / CirqueIceHeat.softnessAt(-9.999999) - 1) < 1e-6,
                "pressure-adjusted Arrhenius branches must be continuous");
        require(CirqueIceHeat.softnessAt(1) == CirqueIceHeat.softnessAt(0), "no liquid-water enhancement");

        var oldCold = iceOnSlope(true, false, -20, 4);
        var oldMild = iceOnSlope(true, false, -5, 4);
        var newCold = iceOnSlope(true, true, -20, 4);
        var newMild = iceOnSlope(true, true, -5, 4);
        require(Arrays.equals(oldCold.outgoing(), oldMild.outgoing()), "v54 uses archived constant softness");
        require(newCold.outgoing()[0] < oldCold.outgoing()[0] && newMild.outgoing()[0] > oldMild.outgoing()[0],
                "at fixed stress temperature must affect resolved deformation");
        require(Arrays.stream(newMild.warmSlideMetres()).sum() == 0
                && Arrays.stream(newCold.warmSlideMetres()).sum() == 0,
                "warmer but sub-freezing ice does not enable basal sliding");
        require(Math.abs(newCold.residual()) < 1e-9 && Math.abs(newMild.residual()) < 1e-9,
                "the new rheology does not create or destroy ice");
        System.out.printf(java.util.Locale.ROOT,
                "CIRQUE_THERMAL_FLOW_OK cold_a=%.6g mild_a=%.6g old_out=%.8f cold_out=%.8f mild_out=%.8f%n",
                cold, mild, oldCold.outgoing()[0], newCold.outgoing()[0], newMild.outgoing()[0]);
    }

    private static CirqueIceTransport.Result iceOnSlope(boolean strainHeat, boolean thermalFlow,
                                                        double temperature, double head) {
        double[] bed = {head, 0, head, 0}, initial = {100, 100, 100, 100}, zero = new double[4];
        double[] air = {temperature, temperature, temperature, temperature};
        var input = new CirqueWallHistory.Input(2, bed, bed, zero, zero, zero, zero, air);
        var heat = new CirqueIceHeat(4, strainHeat, thermalFlow);
        for (int i = 0; i < 4; i++) heat.initialize(i, temperature);
        return CirqueIceTransport.evolveSplitMobility(input, bed, initial, RetreatGroundOperator.COLD_PULSE_YEARS,
                0, 0, null, true, false, heat, () -> {});
    }

    private static void verifyLimitedSliding() {
        double thickness = 200, head = CirqueWallHistory.SPACING;
        double[] bed = {head, 0, head, 0}, initial = {thickness, thickness, thickness, thickness};
        double[] zero = new double[4];
        var input = new CirqueWallHistory.Input(2, bed, bed, zero, zero, zero, zero, zero);
        var heat = new CirqueIceHeat(4);
        for (int i = 0; i < 4; i++) heat.initialize(i, CirqueIceHeat.pressureMelting(thickness));
        double years = RetreatGroundOperator.COLD_PULSE_YEARS;
        var result = CirqueIceTransport.evolveSplitMobility(input, bed, initial, years, 0, 0, null,
                true, false, heat, () -> {});
        double rate = CirqueIceTransport.exchangeRate(thickness, 1, 0, true);
        double slideFraction = 1 - CirqueIceTransport.exchangeRate(thickness, 1, 0, false) / rate;
        double moved = result.outgoing()[0];
        double slideDistance = result.warmSlideMetres()[0];
        double normalThickness = thickness / Math.sqrt(2);
        require(moved > 0 && moved < rate * years / 10, "fixture must exercise head-limited flow");
        require(Math.abs(result.temperateOutgoing()[0] - moved * slideFraction) < 1e-9
                && Math.abs(slideDistance * normalThickness / head - moved * slideFraction) < 1e-9,
                "bed erosion and sediment entrainment must use the accepted sliding flux only");
        require(result.warmSlideMetres()[2] == 0 && result.warmSlideMetres()[1] == 0,
                "temperate ice cannot erode on edges without downhill flow");
    }

    private static CirqueIceTransport.Result transport(double airC) {
        int side = 9, n = side * side;
        double[] bed = new double[n], snow = new double[n], melt = new double[n], air = new double[n], zero = new double[n];
        for (int i = 0; i < n; i++) bed[i] = 200 - 2 * (i % side);
        Arrays.fill(snow, .75);
        Arrays.fill(melt, .005);
        Arrays.fill(air, airC);
        var input = new CirqueWallHistory.Input(side, bed, bed, zero, zero, zero, zero, air,
                zero, zero, null, snow, melt);
        return CirqueIceTransport.evolveSplitMobility(input, bed, zero, 5, 0, 0, bed, true, true,
                new CirqueIceHeat(n), () -> {});
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
