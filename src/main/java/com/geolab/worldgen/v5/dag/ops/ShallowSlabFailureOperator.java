package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2DrySlabHistory;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

/**
 * D8 infinite-slope shallow slab failure operator porting {@code S2DrySlabHistory}
 * onto the flat 4m DAG state window.
 */
public final class ShallowSlabFailureOperator implements GeoOperator {

    private static final double AREA = GeoStateWindow.CELL_AREA_M2;
    private static final double SOLID_AREA = GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE;
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    private static final Set<FieldKey> READS = Set.of(
            FieldKey.Z_BEDROCK,
            FieldKey.Z_ROCK_FLOOR,
            FieldKey.COHESION_PA,
            FieldKey.H_REGOLITH,
            FieldKey.H_TALUS,
            FieldKey.CUT_MASS_WASTING
    );
    private static final Set<FieldKey> WRITES = Set.of(
            FieldKey.Z_BEDROCK,
            FieldKey.H_REGOLITH,
            FieldKey.H_TALUS,
            FieldKey.CUT_MASS_WASTING
    );

    private final boolean limitByExposedFace;
    public ShallowSlabFailureOperator() { this(false); }
    public ShallowSlabFailureOperator(boolean limitByExposedFace) {
        this.limitByExposedFace = limitByExposedFace;
    }

    @Override
    public String id() {
        return "v5.mass_wasting.shallow_slab_failure";
    }

    @Override
    public int causalHaloRings4m() {
        return 4;
    }

    @Override
    public Set<FieldKey> reads() {
        return READS;
    }

    @Override
    public Set<FieldKey> writes() {
        return WRITES;
    }

    @Override
    public void apply(GeoStateWindow window, Context context) {
        Objects.requireNonNull(window, "window");
        Objects.requireNonNull(context, "context");
        context.checkCancelled();

        int side = window.side();
        int area = window.area();
        int b = window.activeInset4m();
        boolean exposedInventory = context.worldIdentity() != null
                && S2MacroPatchEngine.hasConservativeHeadwaters(context.worldIdentity().model());

        double[] zBedrock = window.channel(FieldKey.Z_BEDROCK);
        double[] zRockFloor = window.channel(FieldKey.Z_ROCK_FLOOR);
        double[] cohesionPa = window.channel(FieldKey.COHESION_PA);
        double[] hRegolith = window.channel(FieldKey.H_REGOLITH);
        double[] hTalus = window.channel(FieldKey.H_TALUS);
        double[] cutMassWasting = window.channel(FieldKey.CUT_MASS_WASTING);

        double[] regStock = new double[area];
        double[] talStock = new double[area];
        double[] coverStock = new double[area];
        double[] surface = new double[area];

        int[] propReceiver = new int[area];
        Arrays.fill(propReceiver, -1);
        double[] propDepth = new double[area];
        double[] propCover = new double[area];

        boolean[] receivesRaw = new boolean[area];
        boolean[] active = new boolean[area];
        double[] scale = new double[area];

        double[] outRockSolid = new double[area];
        double[] outCoverSolid = new double[area];
        int[] acceptedReceiver = new int[area];
        Arrays.fill(acceptedReceiver, -1);

        int bEnd = side - b;
        for (int lz = b; lz < bEnd; lz++) {
            int row = lz * side;
            for (int lx = b; lx < bEnd; lx++) {
                int i = row + lx;
                regStock[i] = hRegolith[i] * SOLID_AREA;
                talStock[i] = hTalus[i] * SOLID_AREA;
                coverStock[i] = regStock[i] + talStock[i];
                surface[i] = window.groundSurfaceY(i);
            }
        }

        // Ring 1: steepest D8 infinite-slope failure proposals
        int r1Start = b + 1;
        int r1End = side - r1Start;
        for (int lz = r1Start; lz < r1End; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = r1Start; lx < r1End; lx++) {
                int i = row + lx;
                int receiver = -1;
                double grade = 0.0;
                for (int d = 0; d < 8; d++) {
                    int other = (lz + DZ[d]) * side + (lx + DX[d]);
                    double source = exposedInventory ? zBedrock[i] : surface[i];
                    double slope = (source - surface[other]) / (4.0 * StrictMath.hypot(DX[d], DZ[d]));
                    if (slope > grade) {
                        grade = slope;
                        receiver = other;
                    }
                }
                double release = Math.max(0.0, zBedrock[i] - zRockFloor[i]);
                if (limitByExposedFace && receiver >= 0) {
                    // The moving slab must daylight above the toe and leave room for
                    // its porous deposit. Shared receiver and cover limits still apply below.
                    double drop = (exposedInventory ? zBedrock[i] : surface[i]) - surface[receiver];
                    release = Math.min(release, drop / (1 + AREA / SOLID_AREA));
                }
                double fos = S2DrySlabHistory.factorOfSafety(grade, release, cohesionPa[i]);
                if (receiver >= 0 && release > 0.0 && fos < 1.0) {
                    propReceiver[i] = receiver;
                    propDepth[i] = release;
                    propCover[i] = Math.min(coverStock[i], release * SOLID_AREA);
                }
            }
        }

        // Ring 1 -> 2: disjoint source/receiver suppression
        for (int lz = r1Start; lz < r1End; lz++) {
            int row = lz * side;
            for (int lx = r1Start; lx < r1End; lx++) {
                int i = row + lx;
                if (propReceiver[i] >= 0) {
                    receivesRaw[propReceiver[i]] = true;
                }
            }
        }
        for (int lz = r1Start; lz < r1End; lz++) {
            int row = lz * side;
            for (int lx = r1Start; lx < r1End; lx++) {
                int i = row + lx;
                active[i] = (propReceiver[i] >= 0) && !receivesRaw[i];
            }
        }

        // Ring 2: D8 receiver capacity scaling
        int r2Start = b + 2;
        int r2End = side - r2Start;
        for (int lz = r2Start; lz < r2End; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = r2Start; lx < r2End; lx++) {
                int i = row + lx;
                double total = 0.0;
                double minimum = Double.POSITIVE_INFINITY;
                for (int d = 0; d < 8; d++) {
                    int donor = (lz + DZ[d]) * side + (lx + DX[d]);
                    if (!active[donor] || propReceiver[donor] != i) {
                        continue;
                    }
                    total += propDepth[donor] * AREA + propCover[donor];
                    minimum = Math.min(minimum, surface[donor] - propDepth[donor] - propCover[donor] / SOLID_AREA);
                }
                if (total > 0.0) {
                    double reserve = 128.0 * Math.ulp(Math.max(Math.abs(minimum), Math.abs(surface[i])));
                    double capacity = Math.max(0.0, minimum - surface[i] - reserve) * SOLID_AREA;
                    scale[i] = Math.min(1.0, capacity / total);
                }
            }
        }

        // Ring 3: accepted donor debits
        int r3Start = b + 3;
        int r3End = side - r3Start;
        for (int lz = r3Start; lz < r3End; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = r3Start; lx < r3End; lx++) {
                int i = row + lx;
                if (!active[i]) {
                    continue;
                }
                int recv = propReceiver[i];
                double frac = scale[recv];
                if (!(frac > 0.0)) {
                    continue;
                }
                double before = zBedrock[i];
                double after = before - propDepth[i] * frac;
                double actualDepth = before - after;
                if (actualDepth > 0.0) {
                    outRockSolid[i] = actualDepth * AREA;
                    outCoverSolid[i] = coverStock[i] - (coverStock[i] - propCover[i] * frac);
                    acceptedReceiver[i] = recv;
                }
            }
        }

        // Ring 4: commit bedrock cuts, strip cover (regolith first, then talus), and deposit talus
        int r4Start = b + 4;
        int r4End = side - r4Start;
        for (int lz = r4Start; lz < r4End; lz++) {
            context.checkCancelled();
            int row = lz * side;
            for (int lx = r4Start; lx < r4End; lx++) {
                int i = row + lx;
                double inSolid = 0.0;
                for (int d = 0; d < 8; d++) {
                    int donor = (lz + DZ[d]) * side + (lx + DX[d]);
                    if (acceptedReceiver[donor] == i) {
                        inSolid += outRockSolid[donor] + outCoverSolid[donor];
                    }
                }
                double rockCut = outRockSolid[i] / AREA;
                if (acceptedReceiver[i] >= 0)
                    window.recordSlabTransfer(i, acceptedReceiver[i], outRockSolid[i], outCoverSolid[i]);
                zBedrock[i] -= rockCut;
                cutMassWasting[i] += rockCut;

                double stripReg = Math.min(regStock[i], outCoverSolid[i]);
                double stripTal = Math.max(0.0, outCoverSolid[i] - stripReg);
                hRegolith[i] = Math.max(0.0, regStock[i] - stripReg) / SOLID_AREA;
                hTalus[i] = (Math.max(0.0, talStock[i] - stripTal) + inSolid) / SOLID_AREA;
            }
        }

        window.consumeHaloRings(causalHaloRings4m());
    }
}
