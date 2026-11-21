package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/**
 * Reduced cold-stage model on equal 24 m columns. An occupied hollow can evacuate
 * debris from exposed neighbouring walls only while it discharges ice. All walls
 * compete for that same carrying capacity, and all hollows for the same rock column.
 * This is not a shallow-ice stress solver or a prescribed cirque outline.
 */
public final class CirqueWallHistory {
    public static final int SPACING = 24;
    public static final int STAGES = 8;
    public static final double SOLID_FRACTION = .65;
    // A stage reads one ring for occupation, one for the outlet, one for wall demand,
    // one for the shared donor limit and one to gather the load at its outlet.
    public static final int HALO = 5 * STAGES + 1;
    private static final int FEEDER_LINKS = 3;
    public static final int CATCHMENT_HALO = (5 + FEEDER_LINKS) * STAGES + 1;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final double[] DIST = {1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2)};

    /** Arrays are unmodified inputs; lengths and volumes use metres over one support area. */
    public record Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                        double[] coldIce, double[] frostActivity) {}
    public record Result(double[] wallCut, double[] bedCut, double[] depositedSolid,
                         double[] peakIce, double[] transportedIce, double[] retreatX, double[] retreatZ,
                         double[] wallByToeDirection) {
        /** For a particular occupied toe, recover the actual cut on each neighbouring rock column. */
        public double wallFromToe(int toe, int dx, int dz) {
            for (int d = 0; d < 8; d++) if (DX[d] == dx && DZ[d] == dz)
                return wallByToeDirection[8*toe+d];
            throw new IllegalArgumentException("wall must neighbour the ice toe");
        }
    }

    private enum History { STORED_ICE, CATCHMENT, LONG_OCCUPATION }
    /** Hypothetical integrated occupation, not the age of this seeded landform. */
    public static final int OCCUPATION_YEARS = 20_000;
    static final double STEP_YEARS = (double)OCCUPATION_YEARS/STAGES;

    public static Result evolve(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.STORED_ICE);
    }

    /**
     * Same cold supply, duration, fracture limit and sediment concentration as the
     * stored-ice control. Unstored supply from upslope is delivered along a bounded
     * descending path; it is counted as throughflow only where a hollow is occupied.
     */
    public static Result evolveCatchment(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.CATCHMENT);
    }

    /** Uses an absolute rock floor supplied by the regional host, not a replenished mobile skin. */
    public static Result evolveOccupation(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.LONG_OCCUPATION);
    }

    private static Result evolve(Input in, Runnable checkpoint, History history) {
        boolean catchment = history != History.STORED_ICE, prolonged = history == History.LONG_OCCUPATION;
        int s = in.side, n = Math.multiplyExact(s, s);
        if (s < 5 || s > 256) throw new IllegalArgumentException("cirque support size");
        for (var a : new double[][] {in.bed, in.floor, in.fractureDepth, in.coldIce, in.frostActivity})
            if (a.length != n) throw new IllegalArgumentException("cirque support extent");
        boolean anyIce = false;
        for (int i = 0; i < n; i++) {
            if (!Double.isFinite(in.bed[i]) || !Double.isFinite(in.floor[i]) || in.floor[i] > in.bed[i]
                    || !Double.isFinite(in.fractureDepth[i]) || in.fractureDepth[i] < 0
                    || !Double.isFinite(in.coldIce[i]) || in.coldIce[i] < 0
                    || !(in.frostActivity[i] >= 0 && in.frostActivity[i] <= 1))
                throw new IllegalArgumentException("invalid cirque forcing at " + i);
            anyIce |= in.coldIce[i] > 0;
        }
        double[] wall = new double[n], basal = new double[n], deposit = new double[n], peak = new double[n],
                throughput = new double[n], retreatX = new double[n], retreatZ = new double[n],
                wallByToeDirection = new double[8*n];
        var result = new Result(wall, basal, deposit, peak, throughput, retreatX, retreatZ, wallByToeDirection);
        if (!anyIce) return result;
        double[] bed = in.bed.clone(), surface = new double[n], ice = new double[n], flux = new double[n],
                demand = new double[n], scale = new double[n], edges = new double[n*8], load = new double[n];
        int[] outlet = new int[n], offset = new int[8], slopeOutlet = new int[n];
        double[] feeder = new double[n], nextFeed = new double[n], delivered = new double[n];
        for (int d = 0; d < 8; d++) offset[d] = DZ[d]*s + DX[d];
        for (int epoch = 0; epoch < STAGES; epoch++) {
            checkpoint.run();
            Arrays.fill(demand, 0); Arrays.fill(load, 0); Arrays.fill(edges, 0);
            for (int i = 0; i < n; i++) surface[i] = bed[i] + deposit[i]/SOLID_FRACTION;
            // Snow retained between opposing higher flanks. Convex divides and
            // planar faces are not cirque accumulation sites, even in cold climates.
            if (catchment) Arrays.fill(delivered, 0);
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x;
                double shelter = 0;
                for (int d = 0; d < 4; d++)
                    shelter = Math.max(shelter, Math.min(surface[i+offset[d]], surface[i-offset[d]]) - surface[i]);
                ice[i] = Math.min(in.coldIce[i], Math.max(0, shelter));
                peak[i] = Math.max(peak[i], ice[i]);
                if (catchment) {
                    // Keep the hollow stock and the supply that passes through it
                    // separate. Snow stranded on planar divides has no inward path.
                    feeder[i] = Math.max(0, in.coldIce[i] - ice[i]);
                    slopeOutlet[i] = i;
                    double downhill = 0;
                    for (int d = 0; d < 8; d++) {
                        double gradient = (surface[i]-surface[i+offset[d]])/(SPACING*DIST[d]);
                        if (gradient > downhill) { downhill = gradient; slopeOutlet[i] = i+offset[d]; }
                    }
                }
            }
            if (catchment) {
                for (int link = 0; link <= FEEDER_LINKS; link++) {
                    Arrays.fill(nextFeed,0);
                    for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                        int i = z*s+x;
                        if (ice[i] > 0) delivered[i] += feeder[i];
                        else if (slopeOutlet[i] != i) nextFeed[slopeOutlet[i]] += feeder[i];
                    }
                    double[] tmp = feeder; feeder = nextFeed; nextFeed = tmp;
                }
            }
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x, dest = i;
                double steepest = 0;
                for (int d = 0; d < 8; d++) {
                    int j = i+offset[d];
                    double grad = (surface[i] + ice[i] - surface[j] - ice[j]) / (SPACING*DIST[d]);
                    if (grad > steepest) { steepest = grad; dest = j; }
                }
                outlet[i] = dest;
                // This is a finite displacement of part of the stage's ice stock,
                // not a velocity law extrapolated to an exposed rock cliff.
                flux[i] = (ice[i] + (catchment ? delivered[i] : 0)) * Math.min(.75, steepest);
                throughput[i] += flux[i];
            }
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x;
                if (flux[i] <= 0) continue;
                double sum = 0;
                for (int d = 0; d < 8; d++) {
                    int j = i+offset[d];
                    if (j == outlet[i]) continue;
                    // Upwind finite difference of wall elevation: a horizontal
                    // recession distance maps to vertical rock loss by the face slope.
                    double exposedSlope = (bed[j] - surface[i] - ice[i]) / (SPACING*DIST[d]);
                    // One metre per thousand effective exposure years is a scenario
                    // rate, not a fit to seed 73. Use the local mobile skin as an
                    // upper bound on one fracture event, not on an entire glaciation.
                    double horizontal = prolonged ? Math.min(in.fractureDepth[j],.001*STEP_YEARS)
                            * Math.min(1, in.frostActivity[j]*4) : in.fractureDepth[j]*in.frostActivity[j];
                    horizontal *= Math.exp(-deposit[j]/SOLID_FRACTION);
                    edges[i*8+d] = Math.max(0, exposedSlope) * horizontal;
                    sum += edges[i*8+d];
                }
                // Teaching scenario: at most 5% solid/ice by transport volume.
                // Basal abrasion and wall evacuation draw on one finite load.
                // Supply is a 40-year balance; storage/ice-surface geometry is
                // instantaneous. Integrated export counts repeated replacements,
                // never puts millennia of ice thickness on the bed simultaneously.
                double capacity = .05 * flux[i] * (prolonged ? STEP_YEARS/40 : 1);
                load[i] = Math.min(prolonged ? Math.min(.1*capacity, .00025*STEP_YEARS) : .1*capacity,
                        Math.max(0, bed[i]-in.floor[i]))
                        * Math.exp(-deposit[i]/SOLID_FRACTION);
                demand[i] += load[i];
                double share = sum > 0 ? Math.min(1, (capacity-load[i])/sum) : 0;
                for (int d = 0; d < 8; d++) {
                    edges[i*8+d] *= share;
                    demand[i+offset[d]] += edges[i*8+d];
                }
            }
            for (int i = 0; i < n; i++)
                scale[i] = demand[i] > 0 ? Math.min(1, Math.max(0, bed[i]-in.floor[i])/demand[i]) : 0;
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x;
                if (flux[i] <= 0) continue;
                double cargo = load[i]*scale[i];
                basal[i] += cargo;
                for (int d = 0; d < 8; d++) {
                    int j = i+offset[d];
                    double loss = edges[i*8+d]*scale[j];
                    result.wallByToeDirection[i*8+d] += loss;
                    wall[j] += loss; cargo += loss;
                    retreatX[j] += loss*DX[d]/DIST[d]; retreatZ[j] += loss*DZ[d]/DIST[d];
                }
                deposit[outlet[i]] += cargo;
            }
            for (int i = 0; i < n; i++) bed[i] = in.bed[i] - wall[i] - basal[i];
        }
        return result;
    }

    private CirqueWallHistory() {}
}
