package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import java.util.Objects;
import java.util.Set;

/**
 * Bounded D8 symmetric shared-edge angle-of-repose relaxation of angular talus cover
 * porting {@code S2TalusRedistribution} onto the flat 4m DAG state window.
 */
public final class TalusRelaxationOperator implements GeoOperator {

    private static final int PASSES = 8;
    private static final double REPOSE_GRADE = StrictMath.tan(StrictMath.toRadians(35.0));
    private static final double SOLID_AREA = GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE;
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    private static final Set<FieldKey> READS = Set.of(
            FieldKey.Z_BEDROCK,
            FieldKey.H_REGOLITH,
            FieldKey.H_TALUS
    );
    private static final Set<FieldKey> WRITES = Set.of(
            FieldKey.H_TALUS
    );

    public TalusRelaxationOperator() {}

    @Override
    public String id() {
        return "v5.mass_wasting.talus_relaxation";
    }

    @Override
    public int causalHaloRings4m() {
        return PASSES;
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

        double[] zBedrock = window.channel(FieldKey.Z_BEDROCK);
        double[] hRegolith = window.channel(FieldKey.H_REGOLITH);
        double[] hTalus = window.channel(FieldKey.H_TALUS);

        double[] baseY = new double[area];
        double[] stock = new double[area];
        double[] next = new double[area];

        int bEnd = side - b;
        for (int lz = b; lz < bEnd; lz++) {
            int row = lz * side;
            for (int lx = b; lx < bEnd; lx++) {
                int i = row + lx;
                baseY[i] = zBedrock[i] + hRegolith[i];
                stock[i] = Math.max(0.0, hTalus[i]) * SOLID_AREA;
            }
        }

        for (int pass = 0; pass < PASSES; pass++) {
            context.checkCancelled();
            int inset = b + pass + 1;
            int end = side - inset;
            for (int lz = inset; lz < end; lz++) {
                int row = lz * side;
                for (int lx = inset; lx < end; lx++) {
                    int i = row + lx;
                    double in = 0.0;
                    double out = 0.0;
                    for (int d = 0; d < 8; d++) {
                        int j = (lz + DZ[d]) * side + (lx + DX[d]);
                        double q = transfer(
                                baseY[i], stock[i],
                                baseY[j], stock[j],
                                4.0 * StrictMath.hypot(DX[d], DZ[d]));
                        if (q > 0.0) {
                            out += q;
                        } else {
                            in -= q;
                        }
                    }
                    next[i] = Math.max(0.0, stock[i] - out) + in;
                }
            }
            double[] tmp = stock;
            stock = next;
            next = tmp;
        }

        int finalInset = b + PASSES;
        int finalEnd = side - finalInset;
        for (int lz = finalInset; lz < finalEnd; lz++) {
            int row = lz * side;
            for (int lx = finalInset; lx < finalEnd; lx++) {
                int i = row + lx;
                hTalus[i] = stock[i] / SOLID_AREA;
            }
        }

        window.consumeHaloRings(causalHaloRings4m());
    }

    /** Symmetric shared-edge transfer; positive means a -> b. */
    private static double transfer(double baseA, double stockA, double baseB, double stockB, double distance) {
        double drop = (baseA + stockA / SOLID_AREA) - (baseB + stockB / SOLID_AREA);
        double excess = Math.abs(drop) - REPOSE_GRADE * distance;
        if (!(excess > 0.0)) {
            return 0.0;
        }
        double donor = drop > 0.0 ? stockA : stockB;
        double share = donor / 8.0;
        for (int i = 0; i < 4 && share > 0.0; i++) {
            share = Math.max(0.0, Math.nextDown(share));
        }
        double q = Math.min(share, excess * SOLID_AREA / 16.0);
        return drop > 0.0 ? q : -q;
    }
}
