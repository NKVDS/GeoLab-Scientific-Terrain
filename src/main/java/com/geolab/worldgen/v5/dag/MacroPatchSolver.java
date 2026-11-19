package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.dag.ops.CascadingExnerRunoffOperator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Compiles and executes an ordered sequence of {@link GeoOperator}s over a single
 * {@link GeoStateWindow}, enforcing telescoping halo budgets, channel finiteness/non-negativity
 * gates, spillway keep-out masks, and deterministic sub-grid clast planning ({@code F09/F10}).
 */
public final class MacroPatchSolver {
    private final List<GeoOperator> operators;
    private final int totalHalo4m;

    public MacroPatchSolver(List<GeoOperator> operators) {
        Objects.requireNonNull(operators, "operators");
        if (operators.isEmpty()) {
            throw new IllegalArgumentException("MacroPatchSolver requires at least one GeoOperator");
        }
        this.operators = List.copyOf(operators);
        int haloSum = 0;
        Set<String> ids = new HashSet<>();
        for (GeoOperator op : this.operators) {
            Objects.requireNonNull(op, "null operator");
            if (!ids.add(op.id())) {
                throw new IllegalArgumentException("Duplicate GeoOperator id in DAG: " + op.id());
            }
            int h = op.causalHaloRings4m();
            if (h < 0) {
                throw new IllegalArgumentException("Negative causal halo on operator " + op.id() + ": " + h);
            }
            haloSum = Math.addExact(haloSum, h);
        }
        if (haloSum > 128) {
            throw new IllegalArgumentException("Total causal halo exceeds 128 4m-rings (" + haloSum + ")");
        }
        this.totalHalo4m = haloSum;
    }

    public List<GeoOperator> operators() { return operators; }
    public int totalHalo4m() { return totalHalo4m; }

    public FrozenMacroPatch solve(
            int patchX,
            int patchZ,
            GeoOperator.Context context,
            S2InheritedRelief relief,
            S2BedrockLithologyField lithology) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(relief, "relief");
        Objects.requireNonNull(lithology, "lithology");
        context.checkCancelled();

        GeoStateWindow window = new GeoStateWindow(patchX, patchZ, totalHalo4m);
        for (GeoOperator op : operators) {
            context.checkCancelled();
            int beforeInset = window.activeInset4m();
            op.apply(window, context);
            int expectedInset = beforeInset + op.causalHaloRings4m();
            if (window.activeInset4m() != expectedInset) {
                throw new IllegalStateException("Operator " + op.id() + " did not consume declared causal halo: expected inset "
                        + expectedInset + ", got " + window.activeInset4m());
            }
        }

        if (window.activeInset4m() != totalHalo4m) {
            throw new IllegalStateException("Unbalanced halo consumption: active=" + window.activeInset4m()
                    + ", total=" + totalHalo4m);
        }

        validateCoreC1Invariants(window);
        byte[] spillwayKeepout = CascadingExnerRunoffOperator.computeSpillwayKeepout(window);
        List<FrozenMacroPatch.PlannedMicroform> microforms = planSubgridMicroforms(
                window, spillwayKeepout, context.seed(), lithology);

        return FrozenMacroPatch.captureFromWindow(window, spillwayKeepout, microforms);
    }

    private static void validateCoreC1Invariants(GeoStateWindow window) {
        int halo = window.totalHalo4m();
        int side = window.side();
        for (FieldKey key : FieldKey.registeredKeys()) {
            double[] arr = window.channel(key);
            boolean nonNeg = key.nonNegative();
            for (int cz = 0; cz < FrozenMacroPatch.CORE_SIDE; cz++) {
                int row = (halo + cz) * side + halo;
                for (int cx = 0; cx < FrozenMacroPatch.CORE_SIDE; cx++) {
                    double v = arr[row + cx];
                    if (!Double.isFinite(v)) {
                        throw new IllegalStateException("C1: non-finite value in channel " + key.id()
                                + " at core (" + cx + "," + cz + "): " + v);
                    }
                    if (nonNeg && v < -1e-9) {
                        throw new IllegalStateException("C1: negative value in non-negative channel " + key.id()
                                + " at core (" + cx + "," + cz + "): " + v);
                    }
                }
            }
        }

        double[] zBed = window.channel(FieldKey.Z_BEDROCK);
        for (int cz = 0; cz < FrozenMacroPatch.CORE_SIDE; cz++) {
            int row = (halo + cz) * side + halo;
            for (int cx = 0; cx < FrozenMacroPatch.CORE_SIDE; cx++) {
                int wi = row + cx;
                double bed = zBed[wi];
                double ground = window.groundSurfaceY(wi);
                if (bed < TallWorldSpec.NATURAL_MIN_Y || ground > TallWorldSpec.NATURAL_MAX_Y || ground < bed - 1e-9) {
                    throw new IllegalStateException("C1: MacroPatch core column outside natural envelope: bedrock="
                            + bed + ", ground=" + ground);
                }
            }
        }
    }

    /**
     * Plans deterministic Type-II sub-grid rockfall boulders (F09) on low-to-moderate slope talus toes
     * outside active spillway channels, sourcing lithology from the upslope cliff parent bedrock.
     */
    private static List<FrozenMacroPatch.PlannedMicroform> planSubgridMicroforms(
            GeoStateWindow window,
            byte[] spillwayKeepout,
            long seed,
            S2BedrockLithologyField lithology) {
        int halo = window.totalHalo4m();
        int side = window.side();
        double[] zInit = window.channel(FieldKey.Z_INITIAL);
        double[] hTal = window.channel(FieldKey.H_TALUS);
        double[] cutM = window.channel(FieldKey.CUT_MASS_WASTING);

        List<FrozenMacroPatch.PlannedMicroform> list = new ArrayList<>();
        // Iterate interior 4m cells [0 .. 31] x [0 .. 31] (excluding upper shared border 32 to prevent duplicate anchors across patches!)
        for (int cz = 0; cz < FrozenMacroPatch.CORE_SIDE - 1; cz++) {
            for (int cx = 0; cx < FrozenMacroPatch.CORE_SIDE - 1; cx++) {
                int coreIdx = cz * FrozenMacroPatch.CORE_SIDE + cx;
                if (spillwayKeepout[coreIdx] != 0) {
                    continue;
                }
                int wi = (halo + cz) * side + (halo + cx);
                double talusDepth = hTal[wi];
                if (talusDepth < 0.45) {
                    continue;
                }
                int gx = window.coreMinGridX() + cx;
                int gz = window.coreMinGridZ() + cz;
                long h = mix(seed ^ mix(gx) ^ Long.rotateLeft(mix(gz), 29) ^ 0x424F554C44455239L);
                // Sparse realistic boulder density (~5% of thick talus-toe 4m cells)
                if ((h & 0xFFL) >= 13L) {
                    continue;
                }

                // Check local ground slope isn't an active cliff face (> 33 deg) so boulder rests stably
                double g0 = window.groundSurfaceY(wi);
                double gxSlope = Math.abs(window.groundSurfaceY(wi + 1) - window.groundSurfaceY(wi - 1)) / 8.0;
                double gzSlope = Math.abs(window.groundSurfaceY(wi + side) - window.groundSurfaceY(wi - side)) / 8.0;
                if (StrictMath.hypot(gxSlope, gzSlope) > 0.65) {
                    continue;
                }

                // Trace upslope within 3 rings (12m) to inherit the cliff's detached bedrock rock type!
                int bestSourceWi = wi;
                int bestSourceGx = gx;
                int bestSourceGz = gz;
                double bestElev = zInit[wi];
                for (int dz = -3; dz <= 3; dz++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        int nwi = (halo + cz + dz) * side + (halo + cx + dx);
                        if (cutM[nwi] > 0.05 && zInit[nwi] > bestElev) {
                            bestElev = zInit[nwi];
                            bestSourceWi = nwi;
                            bestSourceGx = gx + dx;
                            bestSourceGz = gz + dz;
                        }
                    }
                }
                ScientificRockType parentRock = lithology
                        .sample4m(bestSourceGx, bestSourceGz, zInit[bestSourceWi])
                        .rock();

                int subX = (int) ((h >>> 8) & 3L);
                int subZ = (int) ((h >>> 10) & 3L);
                int rx = 1 + (int) ((h >>> 12) & 1L); // 1..2m radius (2..5m boulder diameter)
                int ry = 1 + (int) ((h >>> 14) & 1L);
                int rz = 1 + (int) ((h >>> 16) & 1L);
                int anchorX = gx * 4 + subX;
                int anchorZ = gz * 4 + subZ;
                int baseY = (int) StrictMath.round(g0);
                if (baseY + ry + 2 <= TallWorldSpec.NATURAL_MAX_Y && baseY - 2 >= TallWorldSpec.NATURAL_MIN_Y) {
                    list.add(new FrozenMacroPatch.PlannedMicroform(
                            FrozenMacroPatch.PlannedMicroform.Kind.ROCKFALL_BOULDER,
                            anchorX, anchorZ, baseY, rx, ry, rz, parentRock));
                }
            }
        }
        return list;
    }

    private static long mix(long h) {
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }
}
