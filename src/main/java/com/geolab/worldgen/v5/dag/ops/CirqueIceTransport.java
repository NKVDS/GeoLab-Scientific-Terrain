package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2GlenShear;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import java.util.Arrays;

/** Conservative finite-volume ice pulse on the existing equal-area process grid. */
final class CirqueIceTransport {
    static final int STEPS = 8;
    static final double STEP_YEARS = (double) RetreatGroundOperator.COLD_PULSE_YEARS / STEPS;
    private static final double SECONDS_PER_YEAR = 365 * 86_400.0;
    private static final double GRAVITY_LOAD = 917 * 9.8;
    // Cold-ice scenario softness. Mountain sidewall and longitudinal stresses remain unresolved.
    private static final double GLEN_A = 2.4e-25;

    // Directions are east, south, west, north, matching the even WallHistory directions.
    record Result(double[] ice, double[] peakIce, double[] outgoing, double[] temperateOutgoing,
                  double[] maxBasalMarginC, double accumulation, double ablation, double residual,
                  double limitedFraction, CirqueSnowRedistribution.Result snow, double[] exposedFaceMetreYears,
                  double[] warmSlideMetres, double refrozenWater, double[] rockSurface,
                  double[] groundSurface, double[] frostWeightedFaceMetreYears) {}

    static Result evolve(CirqueWallHistory.Input in, double[] bed, Runnable checkpoint) {
        return evolve(in, bed, STEP_YEARS, checkpoint);
    }

    static Result evolve(CirqueWallHistory.Input in, double[] bed, double stepYears, Runnable checkpoint) {
        return evolve(in, bed, new double[bed.length], stepYears, checkpoint);
    }

    static Result evolve(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                         double stepYears, Runnable checkpoint) {
        return evolve(in, bed, initialIce, stepYears, false, 0, 0, null, false, false, null, null, null, 0, null, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, Runnable checkpoint) {
        return evolveSplitMobility(in, bed, initialIce, stepYears, minNodeX, minNodeZ, null, false, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, Runnable checkpoint) {
        return evolveSplitMobility(in, bed, initialIce, stepYears, minNodeX, minNodeZ, wallBed, vectorFlux, false, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, boolean transientMargin, Runnable checkpoint) {
        return evolveSplitMobility(in, bed, initialIce, stepYears, minNodeX, minNodeZ, wallBed, vectorFlux,
                transientMargin, null, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, boolean transientMargin, CirqueIceHeat heat, Runnable checkpoint) {
        return evolveSplitMobility(in, bed, initialIce, stepYears, minNodeX, minNodeZ, wallBed, vectorFlux,
                transientMargin, heat, null, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, boolean transientMargin, CirqueIceHeat heat,
                                      CirqueIceDebris debris, Runnable checkpoint) {
        return evolve(in, bed, initialIce, stepYears, true, minNodeX, minNodeZ, wallBed, vectorFlux, transientMargin,
                heat, debris, null, 0, null, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, boolean transientMargin, CirqueIceHeat heat,
                                      CirqueIceDebris debris, CirqueWallHistory.StageClimate climate, int epoch,
                                      Runnable checkpoint) {
        return evolve(in, bed, initialIce, stepYears, true, minNodeX, minNodeZ, wallBed, vectorFlux, transientMargin,
                heat, debris, climate, epoch, null, checkpoint);
    }

    static Result evolveSplitMobility(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                      double stepYears, int minNodeX, int minNodeZ, double[] wallBed,
                                      boolean vectorFlux, boolean transientMargin, CirqueIceHeat heat,
                                      CirqueIceDebris debris, CirqueWallHistory.StageClimate climate, int epoch,
                                      CirqueBasalWork basalWork, Runnable checkpoint) {
        return evolve(in, bed, initialIce, stepYears, true, minNodeX, minNodeZ, wallBed, vectorFlux, transientMargin,
                heat, debris, climate, epoch, basalWork, checkpoint);
    }

    private static Result evolve(CirqueWallHistory.Input in, double[] bed, double[] initialIce,
                                 double stepYears, boolean splitMobility, int minNodeX, int minNodeZ,
                                 double[] wallBed, boolean vectorFlux, boolean transientMargin,
                                 CirqueIceHeat heat, CirqueIceDebris debris, CirqueWallHistory.StageClimate climate,
                                 int epoch, CirqueBasalWork basalWork, Runnable checkpoint) {
        int steps = (int) Math.round(RetreatGroundOperator.COLD_PULSE_YEARS / stepYears);
        if (!Double.isFinite(stepYears) || stepYears <= 0 || steps < 1 || steps > 4096
                || Math.abs(steps * stepYears - RetreatGroundOperator.COLD_PULSE_YEARS) > 1e-9)
            throw new IllegalArgumentException("ice pulse time step");
        int side = in.side(), n = side * side;
        boolean dynamicBed = climate != null && climate.updatesBedEachIceStep();
        if (dynamicBed && (basalWork == null || wallBed == null))
            throw new IllegalArgumentException("dynamic ice bed requires basal work and rock geometry");
        double[] stageStartRock = wallBed;
        if (dynamicBed) {
            bed = bed.clone();
            wallBed = wallBed.clone();
        }
        if (initialIce.length != n) throw new IllegalArgumentException("initial ice extent");
        double initialInventory = 0;
        for (double thickness : initialIce) {
            if (!Double.isFinite(thickness) || thickness < 0)
                throw new IllegalArgumentException("initial ice thickness");
            initialInventory += thickness;
        }
        double[] ice = initialIce.clone(), peak = initialIce.clone();
        double[] change = splitMobility ? null : new double[n];
        boolean[] flowing = wallBed == null ? null : new boolean[n];
        double[] exposure = wallBed == null ? null : new double[8 * n];
        double[] frostExposure = dynamicBed ? new double[8 * n] : null;
        double[] startIce = wallBed == null ? null : new double[n];
        double[] departure = transientMargin ? new double[2 * n] : null;
        double[] startSurface = vectorFlux ? new double[n] : null;
        boolean snowOnIce = climate != null && climate.routesSnowOnIceSurface();
        if (snowOnIce && (!vectorFlux || !dynamicBed || in.annualSnowWater() == null))
            throw new IllegalArgumentException("Ice-surface snowfall requires dynamic vector transport");
        double[] outgoing = new double[4 * n], warmOutgoing = new double[4 * n];
        double[] warmSlide = heat == null ? null : new double[4 * n];
        double[] margins = new double[n];
        Arrays.fill(margins, Double.NaN);
        CirqueSnowRedistribution.Routing routing = null;
        CirqueSnowRedistribution.Result snow = null;
        double[] annualBalance = in.annualSnowWater() == null ? null : new double[n];
        double[] balanceLedger = new double[3];
        double[] fluxBudget = new double[2];
        var debrisTransfers = basalWork == null ? null : new DebrisTransfers(2 * side * (side - 1));
        var wallVisibility = climate == null ? null : climate.wallVisibility();
        for (int step = 0; step < steps; step++) {
            checkpoint.run();
            if (basalWork != null) basalWork.beginIceStep();
            // Snow and ice flow both read the same start-of-step ice. Updating
            // after flow would concatenate their stencils and exceed the tile halo.
            CirqueWallHistory.Input forcing = in;
            if (vectorFlux) for (int i = 0; i < n; i++) startSurface[i] = bed[i] + ice[i];
            if (step == 0 && annualBalance != null) {
                routing = new CirqueSnowRedistribution.Routing(side, CirqueWallHistory.SPACING,
                        snowOnIce ? startSurface : bed, checkpoint);
            } else if (snowOnIce) {
                routing.refreshGeometry(startSurface, checkpoint);
            }
            boolean refreshForcing = climate != null && (step > 0 || dynamicBed);
            if (refreshForcing)
                forcing = dynamicBed ? climate.beginIceStep(epoch, wallBed, bed, ice) : climate.at(epoch, bed, ice);
            // Dynamic forcing already supersedes the input snowfall on step zero.
            if (routing != null && (step == 0 || refreshForcing))
                snow = routing.redistribute(forcing.annualSnowWater(), checkpoint);
            if (snow != null) for (int i = 0; i < n; i++)
                annualBalance[i] = RetreatGroundOperator.iceBalanceFromSnow(
                        snow.retainedWater()[i], forcing.annualSnowMeltWater()[i]);
            if (splitMobility) {
                if (flowing != null) {
                    Arrays.fill(flowing, false);
                    System.arraycopy(ice, 0, startIce, 0, n);
                }
                if (departure != null) Arrays.fill(departure, 0);
                // Four disjoint edge sets, aligned to world nodes. Each set is
                // a conservative backward-Euler solve with frozen mobility.
                // Alternate order to reduce the persistent directional splitting bias.
                for (int pass = 0; pass < 4; pass++) {
                    int colour = step % 2 == 0 ? pass : 3 - pass;
                    int axis = colour / 2, parity = colour % 2;
                    for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                        int node = axis == 0 ? minNodeX + x : minNodeZ + z;
                        if (Math.floorMod(node, 2) != parity) continue;
                        int a = z * side + x;
                        if (axis == 0 && x + 1 < side) {
                            double cross = vectorFlux && z > 0 && z + 1 < side
                                    ? crossGradient(startSurface, a, a + 1, side) : 0;
                            transferMobility(a, a + 1, 0, bed, forcing, ice, outgoing, warmOutgoing, stepYears, fluxBudget,
                                    flowing, departure, cross, heat, debris, warmSlide, margins, basalWork, debrisTransfers);
                        }
                        if (axis == 1 && z + 1 < side) {
                            double cross = vectorFlux && x > 0 && x + 1 < side
                                    ? crossGradient(startSurface, a, a + side, 1) : 0;
                            transferMobility(a, a + side, 1, bed, forcing, ice, outgoing, warmOutgoing, stepYears, fluxBudget,
                                    flowing, departure, cross, heat, debris, warmSlide, margins, basalWork, debrisTransfers);
                        }
                    }
                }
            } else {
                Arrays.fill(change, 0);
                for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    if (x + 1 < side)
                        transfer(i, i + 1, 0, bed, forcing, ice, change, outgoing, warmOutgoing, stepYears, fluxBudget);
                    if (z + 1 < side)
                        transfer(i, i + side, 1, bed, forcing, ice, change, outgoing, warmOutgoing, stepYears, fluxBudget);
                }
                for (int i = 0; i < n; i++) ice[i] += change[i];
            }
            if (basalWork != null) {
                basalWork.settleIceStep(stageStartRock, startIce, debris);
                debrisTransfers.replay(debris);
            }
            addBalance(forcing, bed, ice, peak, margins, annualBalance, snow, heat, debris, stepYears, balanceLedger);
            if (basalWork != null) basalWork.settleMeltout(debris);
            if (flowing != null)
                CirqueWallHistory.accumulateFaceExposure(side, wallBed, bed, startIce, ice, flowing, stepYears,
                        exposure, departure, forcing.frostActivity(), frostExposure, wallVisibility);
            if (dynamicBed) {
                basalWork.rebuildGeometry(stageStartRock, wallBed, bed);
                if (!snowOnIce && routing != null && step + 1 < steps) routing.refreshGeometry(bed, checkpoint);
            }
        }
        double residual = Arrays.stream(ice).sum() + balanceLedger[1] - balanceLedger[0] - initialInventory;
        if (Math.abs(residual) > 1e-9 * Math.max(1, initialInventory + balanceLedger[0]))
            throw new IllegalStateException("cirque ice budget residual " + residual);
        return new Result(ice, peak, outgoing, warmOutgoing, margins, balanceLedger[0], balanceLedger[1], residual,
                fluxBudget[0] > 0 ? fluxBudget[1] / fluxBudget[0] : 0, snow, exposure, warmSlide, balanceLedger[2],
                wallBed, bed, frostExposure);
    }

    private static double crossGradient(double[] surface, int a, int b, int offset) {
        return ((surface[a+offset]-surface[a-offset]) + (surface[b+offset]-surface[b-offset]))
                / (4 * CirqueWallHistory.SPACING);
    }

    private static void addBalance(CirqueWallHistory.Input in, double[] bed, double[] ice,
                                   double[] peak, double[] margins, double[] annualBalance,
                                   CirqueSnowRedistribution.Result snow, CirqueIceHeat heat, CirqueIceDebris debris,
                                   double years, double[] ledger) {
        for (int i = 0; i < ice.length; i++) {
            double supply = annualBalance == null
                    ? in.coldIce()[i] * years / RetreatGroundOperator.COLD_PULSE_YEARS
                    : Math.max(0, annualBalance[i]) * years;
            double meltDemand = annualBalance == null
                    ? (in.coldAblation() == null ? 0 : in.coldAblation()[i] / RetreatGroundOperator.COLD_PULSE_YEARS)
                    : Math.max(0, -annualBalance[i]);
            double melt = Math.min(ice[i], meltDemand * years);
            double oldIce = ice[i];
            if (debris != null) debris.melt(i, oldIce, melt);
            double air = 0, firn = 0;
            if (heat != null) {
                air = firn = Math.min(0, in.coldMeanAtInitialBedC()[i]
                        - L7ClimateFields.LAPSE_RATE * (bed[i] + oldIce - in.bed()[i]));
                if (snow != null && supply > 0) {
                    double snowMelt = in.annualSnowMeltWater()[i];
                    double snowRemaining = snow.retainedWater()[i] - snowMelt;
                    double retained = CirqueIceHeat.refrozenWater(snowRemaining, snowMelt, air);
                    supply += RetreatGroundOperator.iceBalanceFromSnow(retained, 0) * years;
                    ledger[2] += retained * years;
                    firn = CirqueIceHeat.newFirnTemperature(snowRemaining, retained, air);
                }
            }
            ice[i] = ice[i] + supply - melt;
            ledger[0] += supply;
            ledger[1] += melt;
            peak[i] = Math.max(peak[i], ice[i]);
            if (heat != null || ice[i] > 0) {
                // Latent heat is already in the new firn. Do not also prescribe
                // that warmed temperature as an external boundary for the older ice.
                double margin = heat != null ? heat.advance(i, oldIce, ice[i], air, firn, years)
                        : CirqueWallHistory.basalMarginC(in.coldMeanAtInitialBedC()[i],
                                bed[i] + ice[i] - in.bed()[i], ice[i]);
                if (Double.isNaN(margin)) continue;
                margins[i] = Double.isNaN(margins[i]) ? margin : Math.max(margins[i], margin);
            }
        }
    }

    private static void transferMobility(int a, int b, int direction, double[] bed, CirqueWallHistory.Input in,
                                         double[] ice, double[] outgoing, double[] warmOutgoing,
                                         double stepYears, double[] fluxBudget, boolean[] flowing, double[] departure,
                                         double crossGradient, CirqueIceHeat heat, CirqueIceDebris debris,
                                         double[] warmSlide, double[] margins, CirqueBasalWork basalWork,
                                         DebrisTransfers debrisTransfers) {
        double difference = bed[a] + ice[a] - bed[b] - ice[b];
        int donor = difference > 0 ? a : b;
        if (difference == 0 || ice[donor] == 0) return;
        int receiver = difference > 0 ? b : a;
        double head = Math.abs(difference);
        double donorIce = ice[donor], along = head / CirqueWallHistory.SPACING;
        double margin = heat != null ? heat.basalMargin(donor, donorIce)
                : CirqueWallHistory.basalMarginC(in.coldMeanAtInitialBedC()[donor],
                        bed[donor] + donorIce - in.bed()[donor], donorIce);
        double softness = heat == null ? GLEN_A : heat.deformationSoftness(donor, donorIce, GLEN_A);
        double rate = exchangeRate(donorIce, along, crossGradient, margin >= 0, softness);
        // m = k (head - 2m). The inventory obstacle is enforced as a
        // transfer bound, so a dry donor never needs mass-creating clipping.
        double moved = Math.min(ice[donor], head / (2 + head / (rate * stepYears)));
        if (moved == 0) return;
        int out = 4 * donor + (difference > 0 ? direction : direction + 2);
        outgoing[out] += moved;
        double slidingIce = 0;
        if (margin >= 0) {
            if (warmSlide == null) {
                warmOutgoing[out] += moved;
            } else {
                // Partition the accepted flux, not the requested flux. A steep
                // edge which exhausts its available head cannot keep sliding at
                // its initial speed for the rest of the step.
                double gradient = Math.hypot(along, crossGradient);
                double normal = Math.hypot(1, gradient);
                double thickness = donorIce / normal;
                double slide = slidingSpeed(GRAVITY_LOAD * gradient / normal, thickness)
                        * (along / gradient);
                double distance = slide * Math.min(stepYears, moved / rate);
                warmSlide[out] += distance;
                slidingIce = Math.min(moved, distance * thickness / CirqueWallHistory.SPACING);
                if (basalWork != null) basalWork.slide(donor, direction, slidingIce, distance);
                warmOutgoing[out] += slidingIce;
                margins[donor] = 0;
            }
        }
        if (heat != null) {
            heat.dissipateDeformation(donor, donorIce, head, moved, slidingIce);
            heat.mixIncoming(donor, receiver, ice[receiver], moved);
        }
        if (debrisTransfers != null) debrisTransfers.record(donor, receiver, donorIce, moved);
        else if (debris != null) debris.move(donor, receiver, donorIce, moved);
        ice[donor] -= moved;
        ice[receiver] += moved;
        if (flowing != null) flowing[donor] = true;
        if (departure != null) departure[2 * donor + direction] += difference > 0 ? moved : -moved;
        fluxBudget[0] += rate * stepYears;
        fluxBudget[1] += Math.max(0, rate * stepYears - moved);
    }

    private static final class DebrisTransfers {
        private final int[] from, to;
        private final double[] donorIce, moved;
        private int count;

        DebrisTransfers(int edges) {
            from = new int[edges];
            to = new int[edges];
            donorIce = new double[edges];
            moved = new double[edges];
        }

        void record(int donor, int receiver, double ice, double transfer) {
            from[count] = donor;
            to[count] = receiver;
            donorIce[count] = ice;
            moved[count] = transfer;
            count++;
        }

        void replay(CirqueIceDebris debris) {
            for (int i = 0; i < count; i++) debris.move(from[i], to[i], donorIce[i], moved[i]);
            count = 0;
        }
    }

    static double exchangeRate(double verticalIce, double alongGradient, double crossGradient, boolean warmBed) {
        return exchangeRate(verticalIce, alongGradient, crossGradient, warmBed, GLEN_A);
    }

    private static double exchangeRate(double verticalIce, double alongGradient, double crossGradient, boolean warmBed,
                                       double softness) {
        if (alongGradient == 0) return 0;
        double gradient = crossGradient == 0 ? alongGradient : Math.hypot(alongGradient, crossGradient);
        double normal = Math.hypot(1, gradient);
        double thickness = verticalIce / normal;
        double forcing = GRAVITY_LOAD * gradient / normal;
        double slip = warmBed ? slidingSpeed(forcing, thickness) : 0;
        double flux = .4 * softness * Math.pow(forcing, 3) * Math.pow(thickness, 5)
                + slip / SECONDS_PER_YEAR * thickness;
        double rate = flux * SECONDS_PER_YEAR / CirqueWallHistory.SPACING;
        return crossGradient == 0 ? rate : rate * (alongGradient / gradient);
    }

    private static double slidingSpeed(double forcing, double thickness) {
        return Math.pow(forcing * thickness / 1500, 2.0 / 3);
    }

    private static void transfer(int a, int b, int direction, double[] bed, CirqueWallHistory.Input in,
                                     double[] ice, double[] change, double[] outgoing, double[] warmOutgoing,
                                     double stepYears, double[] fluxBudget) {
        double difference = bed[a] + ice[a] - bed[b] - ice[b];
        int donor = difference > 0 ? a : b;
        if (difference == 0 || ice[donor] == 0) return;
        int receiver = difference > 0 ? b : a;
        int out = 4 * donor + (difference > 0 ? direction : direction + 2);
        double gradient = Math.abs(difference) / CirqueWallHistory.SPACING;
        double normal = Math.hypot(1, gradient);
        double thickness = ice[donor] / normal;
        double forcing = GRAVITY_LOAD * gradient / normal;
        double margin = CirqueWallHistory.basalMarginC(in.coldMeanAtInitialBedC()[donor],
                bed[donor] + ice[donor] - in.bed()[donor], ice[donor]);
        double slip = margin >= 0 ? Math.pow(forcing * thickness / 1500, 2.0 / 3) : 0;
        // Routing can leave a trace of ice whose H^5 deformation flux underflows.
        // Keep that ice in its donor and retain any representable sliding flux.
        double flux = slip / SECONDS_PER_YEAR * thickness;
        double deformationLog = Math.log(.4) + Math.log(GLEN_A)
                + 3 * Math.log(forcing) + 5 * Math.log(thickness);
        if (deformationLog >= Math.log(Double.MIN_VALUE))
            flux = S2GlenShear.slab(GLEN_A, forcing, thickness, slip / SECONDS_PER_YEAR, 0)
                    .fluxPerUnitWidthSquareMetresPerSecond();
        double requested = flux * SECONDS_PER_YEAR * stepYears / CirqueWallHistory.SPACING;
        // Four simultaneous donor edges export at most half the inventory. Each
        // edge also uses at most one eighth of its head difference, preventing reversal.
        double moved = Math.min(requested, .125 * Math.min(ice[donor], Math.abs(difference)));
        change[donor] -= moved;
        change[receiver] += moved;
        outgoing[out] += moved;
        if (margin >= 0) warmOutgoing[out] += moved;
        fluxBudget[0] += requested;
        fluxBudget[1] += requested - moved;
    }

    private CirqueIceTransport() {}
}
