package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Finite stream-power incision and sediment routing, including closed headwater basins. */
public final class HeadwaterExnerHistory {
    @FunctionalInterface
    interface Erodibility { double at(int x, int z, double bedY); }
    private static final int EPOCHS = 4, WATER_HOPS = 12, SEDIMENT_HOPS = 8;
    // Routing plus water uses thirteen rings. Each shared receiver-space check
    // reads donor proposals and their neighbours before committing the transfer.
    public static final int HALO = EPOCHS * (WATER_HOPS + 3 + 3 * SEDIMENT_HOPS);
    private static final int COUPLED_STEPS = 8;
    // Routing and water use thirteen rings per epoch. Each coupled rock/sediment
    // update reads three more for competing donors and receiver admission.
    public static final int COUPLED_HALO = EPOCHS * (1 + WATER_HOPS + 3 * COUPLED_STEPS);
    public static final int COVER_COUPLED_HALO = EPOCHS * (1 + WATER_HOPS + 6 * COUPLED_STEPS);
    private static final double STEP = CirqueWallHistory.SPACING, AREA = STEP * STEP;
    private static final double SOLIDS = CirqueWallHistory.SOLID_FRACTION;
    private static final double YEARS = 500_000.0 / EPOCHS, ERODIBILITY = 5e-6;
    // Scenario parameters. Effective runoff is expressed as m/year, capped at one.
    private static final double INITIATION_AS2 = 100, TRANSPORT_FRACTION = .001;
    private static final double COVER_ROUGHNESS_SOLID = SOLIDS * .5;
    private static final int[] DX = {-1,0,1,-1,1,-1,0,1}, DZ = {-1,-1,-1,0,0,1,1,1};
    private static final double DIAGONAL = STEP * Math.hypot(1, 1);
    private static final double[] DISTANCE = {DIAGONAL, STEP, DIAGONAL, STEP, STEP, DIAGONAL, STEP, DIAGONAL};

    public static AntecedentValleys.History evolve(int side, double[] initialBed, double baseLevel,
                                                   double[] effectiveRunoff, Runnable check) {
        return evolve(side, initialBed, baseLevel, effectiveRunoff, check, 0);
    }

    public static AntecedentValleys.History evolveCoupled(int side, double[] initialBed, double baseLevel,
                                                         double[] effectiveRunoff, Runnable check) {
        return evolve(side, initialBed, baseLevel, effectiveRunoff, check, COUPLED_STEPS);
    }

    public static AntecedentValleys.History evolveCoverCoupled(int side, double[] initialBed, double baseLevel,
                                                              double[] effectiveRunoff, Runnable check) {
        return evolveCoverCoupled(side, initialBed, baseLevel, effectiveRunoff, check, COUPLED_STEPS);
    }

    static AntecedentValleys.History evolveCoverCoupled(int side, double[] initialBed, double baseLevel,
                                                       double[] effectiveRunoff, Runnable check, int steps) {
        return evolveCoverCoupled(side, initialBed, baseLevel, effectiveRunoff, check, steps, null);
    }

    static AntecedentValleys.History evolveCoverCoupled(int side, double[] initialBed, double baseLevel,
                                                       double[] effectiveRunoff, Runnable check, Erodibility rock) {
        return evolveCoverCoupled(side, initialBed, baseLevel, effectiveRunoff, check, COUPLED_STEPS, rock);
    }

    private static AntecedentValleys.History evolveCoverCoupled(int side, double[] initialBed, double baseLevel,
            double[] effectiveRunoff, Runnable check, int steps, Erodibility rock) {
        if (steps < 1) throw new IllegalArgumentException("cover coupled steps");
        return evolve(side, initialBed, baseLevel, effectiveRunoff, check, steps, true, rock, false);
    }

    static AntecedentValleys.History evolveConvergentHeadwaters(int side, double[] initialBed, double baseLevel,
            double[] effectiveRunoff, Runnable check, Erodibility rock) {
        return evolve(side, initialBed, baseLevel, effectiveRunoff, check, COUPLED_STEPS, true, rock, true);
    }

    // Refinement control keeps the total effective duration fixed.
    static AntecedentValleys.History evolve(int side, double[] initialBed, double baseLevel,
                                            double[] effectiveRunoff, Runnable check, int coupledSteps) {
        return evolve(side, initialBed, baseLevel, effectiveRunoff, check, coupledSteps, false, null, false);
    }

    private static AntecedentValleys.History evolve(int side, double[] initialBed, double baseLevel,
            double[] effectiveRunoff, Runnable check, int coupledSteps, boolean evolvingCover, Erodibility rock,
            boolean convergentHeadwaters) {
        if (coupledSteps < 0 || coupledSteps > 128) throw new IllegalArgumentException("headwater steps");
        int n = Math.multiplyExact(side, side);
        if (side < 3 || initialBed.length != n || effectiveRunoff.length != n || !Double.isFinite(baseLevel))
            throw new IllegalArgumentException("headwater support");
        for (int i = 0; i < n; i++) {
            if (!Double.isFinite(initialBed[i]) || !Double.isFinite(effectiveRunoff[i])
                    || effectiveRunoff[i] < 0 || effectiveRunoff[i] > 1)
                throw new IllegalArgumentException("headwater forcing");
        }
        double[] bed = initialBed.clone(), sediment = new double[n], surface = new double[n],
                runoff = new double[n], wave = new double[n], next = new double[n],
                gradient = new double[n], distance = new double[n], capacity = new double[n],
                cutProposal = new double[n], coverProposal = new double[n], incoming = new double[n],
                lowestDonor = new double[n], accepted = new double[n];
        int[] route = new int[n];
        boolean[] channelSupport = convergentHeadwaters ? new boolean[n] : null;
        double[] initialStepCover = evolvingCover ? new double[n] : null;
        int[] layerY = rock == null ? null : new int[n];
        double[] layerErodibility = rock == null ? null : new double[n];
        if (rock != null) Arrays.fill(layerY, Integer.MIN_VALUE);
        for (int epoch = 0; epoch < EPOCHS; epoch++) {
            check.run();
            Arrays.fill(gradient, 0);
            for (int i = 0; i < n; i++) {
                surface[i] = bed[i] + sediment[i] / SOLIDS;
                route[i] = i;
                runoff[i] = wave[i] = AREA * effectiveRunoff[i];
            }
            for (int z = 1; z < side - 1; z++) for (int x = 1; x < side - 1; x++) {
                int i = z * side + x;
                for (int d = 0; d < 8; d++) {
                    int j = i + DZ[d] * side + DX[d];
                    double length = DISTANCE[d];
                    double slope = (surface[i] - surface[j]) / length;
                    if (slope > gradient[i]) {
                        gradient[i] = slope;
                        route[i] = j;
                        distance[i] = length;
                    }
                }
            }
            for (int hop = 0; hop < WATER_HOPS; hop++) {
                check.run();
                Arrays.fill(next, 0);
                for (int i = 0; i < n; i++) if (route[i] != i) next[route[i]] += wave[i];
                for (int i = 0; i < n; i++) runoff[i] += next[i];
                double[] swap = wave; wave = next; next = swap;
            }
            if (channelSupport != null) {
                // On the same epoch surface used for routing, require inflow and
                // a transverse hollow before allowing stream-power bed incision.
                for (int i = 0; i < n; i++) {
                    if (route[i] == i || runoff[i] <= AREA * effectiveRunoff[i]) {
                        channelSupport[i] = false;
                        continue;
                    }
                    int dx = route[i] % side - i % side, dz = route[i] / side - i / side;
                    int across = dx * side - dz;
                    double left = surface[i - across], right = surface[i + across];
                    double curvature = (left - surface[i]) + (right - surface[i]);
                    double roundoff = 8 * Math.ulp(Math.max(Math.abs(surface[i]), Math.max(Math.abs(left), Math.abs(right))));
                    channelSupport[i] = curvature > roundoff;
                }
            }
            int updates = Math.max(1, coupledSteps);
            double years = YEARS / updates;
            for (int update = 0; update < updates; update++) {
                check.run();
                for (int i = 0; i < n; i++) surface[i] = bed[i] + sediment[i] / SOLIDS;
                Arrays.fill(cutProposal, 0);
                if (evolvingCover) {
                    System.arraycopy(sediment, 0, initialStepCover, 0, n);
                    for (int i = 0; i < n; i++) {
                        int j = route[i];
                        double slope = j == i ? 0 : Math.max(0, (surface[i] - surface[j]) / distance[i]);
                        capacity[i] = transportCapacity(slope, runoff[i], years);
                        coverProposal[i] = entrainedCover(sediment[i], capacity[i]);
                    }
                    transfer(bed,sediment,surface,route,cutProposal,coverProposal,capacity,incoming,lowestDonor,accepted);
                    for (int i = 0; i < n; i++) surface[i] = bed[i] + sediment[i] / SOLIDS;
                }
                for (int i = 0; i < n; i++) {
                    int j = route[i];
                    double slope = coupledSteps == 0 ? gradient[i]
                            : j == i ? 0 : Math.max(0, (surface[i] - surface[j]) / distance[i]);
                    if (!evolvingCover) capacity[i] = transportCapacity(slope, runoff[i], years);
                    else capacity[i] = Math.min(capacity[i], transportCapacity(slope, runoff[i], years));
                    double entrained = evolvingCover ? 0 : Math.min(sediment[i], capacity[i]);
                    coverProposal[i] = entrained;
                    if (j == i || channelSupport != null && !channelSupport[i]
                            || runoff[i] * slope * slope < INITIATION_AS2) continue;
                    // Local backward Euler uses the latest receiving surface. The
                    // conservative transfer also admits the resulting sediment.
                    double factor = years * ERODIBILITY * Math.sqrt(runoff[i]) / distance[i];
                    double relief = Math.max(0, bed[i] - Math.max(baseLevel, surface[j]));
                    double available = Math.max(0, capacity[i] - entrained);
                    double cut;
                    if (evolvingCover) {
                        // Center rock shielding between pre-transfer and admitted cover.
                        double exposure = Math.exp(-.5 * (initialStepCover[i] + sediment[i]) / COVER_ROUGHNESS_SOLID);
                        factor *= exposure;
                        if (rock == null) {
                            cut = factor / (1 + factor) * relief;
                        } else {
                            if (available == 0 || relief == 0 || factor == 0) continue;
                            int layer = (int) Math.ceil(bed[i]) - 1;
                            if (layer != layerY[i]) {
                                layerErodibility[i] = layerErodibility(rock, i % side, i / side, layer);
                                layerY[i] = layer;
                            }
                            cut = stratifiedCut(rock, i % side, i / side, bed[i], relief, available, factor,
                                    layer, layerErodibility[i]);
                        }
                    } else cut = factor / (1 + factor) * relief * Math.exp(-sediment[i] / COVER_ROUGHNESS_SOLID);
                    cutProposal[i] = Math.min(cut, available);
                }
                transfer(bed,sediment,surface,route,cutProposal,coverProposal,capacity,
                        incoming,lowestDonor,accepted);
            }
            Arrays.fill(cutProposal, 0);
            // Transport only accepted material. Rejected incision stays in its rock
            // source, and rejected cover stays in its original deposit.
            for (int hop = 0; hop < (coupledSteps == 0 ? SEDIMENT_HOPS : 0); hop++) {
                check.run();
                for (int i = 0; i < n; i++) {
                    surface[i] = bed[i] + sediment[i] / SOLIDS;
                }
                for (int i = 0; i < n; i++) {
                    int j = route[i];
                    coverProposal[i] = j == i || surface[j] >= surface[i] ? 0 : Math.min(sediment[i], capacity[i]);
                }
                transfer(bed,sediment,surface,route,cutProposal,coverProposal,capacity,
                        incoming,lowestDonor,accepted);
            }
        }
        double[] cut = new double[n];
        boolean[] open = new boolean[n];
        for (int i = 0; i < n; i++) {
            cut[i] = initialBed[i] - bed[i];
            open[i] = route[i] != i;
        }
        return new AntecedentValleys.History(cut, new double[n], route, runoff, open, sediment);
    }

    private static double layerErodibility(Erodibility rock, int x, int z, int floor) {
        double value = rock.at(x, z, floor + .5);
        if (!Double.isFinite(value) || value < 0)
            throw new IllegalArgumentException("invalid headwater rock erodibility");
        return value;
    }

    private static double stratifiedCut(Erodibility rock, int x, int z, double top, double relief,
                                         double available, double factor, int layer, double erodibility) {
        double cut = 0, work = 0, limit = Math.min(relief, available);
        while (cut < limit && erodibility > 0) {
            // Backward Euler uses the final relief. Each metre contributes depth divided by its erodibility.
            double remainingWork = factor * (relief - cut) - work;
            double gain = Math.max(0, remainingWork / (factor + 1 / erodibility));
            double thickness = top - layer - cut;
            double remaining = limit - cut;
            if (gain <= thickness || remaining <= thickness) return cut + Math.min(gain, remaining);
            cut = top - layer;
            work += thickness / erodibility;
            erodibility = layerErodibility(rock, x, z, --layer);
        }
        return cut;
    }

    private static double transportCapacity(double slope, double runoff, double years) {
        return TRANSPORT_FRACTION * years * runoff / AREA * slope / Math.hypot(1, slope);
    }

    /** Frozen transport capacity integrated against the remaining covered bed fraction. */
    static double entrainedCover(double cover, double capacity) {
        if (cover <= 0 || capacity <= 0) return 0;
        double h = COVER_ROUGHNESS_SOLID;
        // Exact dH/dt = -q (1-exp(-H/H*)). Evaluate the equivalent form
        // on each side of the log1p cancellation region.
        double fraction = Math.expm1(-cover / h) * Math.expm1(-capacity / h);
        if (fraction <= .5) return -h * Math.log1p(-fraction);
        double small = Math.min(cover, capacity), big = Math.max(cover, capacity);
        return small - h * Math.log1p(-Math.exp((small - big) / h) * Math.expm1(-small / h));
    }

    private static void transfer(double[] bed, double[] sediment, double[] surface, int[] route,
                                 double[] cut, double[] cover, double[] capacity, double[] incoming,
                                 double[] lowestDonor, double[] accepted) {
        Arrays.fill(incoming, 0);
        Arrays.fill(lowestDonor, Double.POSITIVE_INFINITY);
        for (int i = 0; i < bed.length; i++) {
            double solid = cut[i] + cover[i];
            if (solid <= 0) continue;
            int j = route[i];
            incoming[j] += solid;
            lowestDonor[j] = Math.min(lowestDonor[j],surface[i]-cut[i]-cover[i]/SOLIDS);
        }
        for (int i = 0; i < bed.length; i++) {
            accepted[i] = 0;
            if (incoming[i] <= 0) continue;
            double reserve = 128 * Math.ulp(Math.max(Math.abs(lowestDonor[i]), Math.abs(surface[i])));
            double room = Math.max(0,lowestDonor[i]-surface[i]-reserve) * SOLIDS;
            accepted[i] = Math.min(1,room/incoming[i]);
        }
        Arrays.fill(incoming, 0);
        for (int i = 0; i < bed.length; i++) {
            int j = route[i];
            double fraction = accepted[j];
            double actualCut = bed[i] - (bed[i]-cut[i]*fraction);
            double actualCover = Math.min(sediment[i],cover[i]*fraction);
            bed[i] -= actualCut;
            sediment[i] -= actualCover;
            double solid = actualCut + actualCover;
            capacity[i] = Math.max(0,capacity[i]-solid);
            incoming[j] += solid;
        }
        for (int i = 0; i < bed.length; i++) sediment[i] += incoming[i];
    }

    private HeadwaterExnerHistory() {}
}
