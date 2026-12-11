package com.geolab.worldgen.v5.dag.ops;

/** Directed ice exchanges and actual wall debit co-occurring in a rock stage. */
record CirqueFlowEvidence(int[] flow, byte[] wallStages, int[] occupationPhases) {
    static final int COLD = 1, ICE_STABLE = 2, HEAT_STABLE = 4, SUSTAINED = 8;
    // Four flow directions per stage (E, S, W, N), eight wall directions per toe.
    CirqueFlowEvidence(int cells) { this(new int[cells], new byte[8 * cells], new int[cells]); }

    void recordOccupation(int node, int stage, boolean cold, boolean iceStable, boolean heatStable, boolean sustained) {
        int flags = (cold ? COLD : 0) | (iceStable ? ICE_STABLE : 0)
                | (heatStable ? HEAT_STABLE : 0) | (sustained ? SUSTAINED : 0);
        occupationPhases[node] |= flags << (4 * stage);
    }

    int phasesWith(int node, int flags) {
        int count = 0;
        for (int stage = 0; stage < CirqueWallHistory.STAGES; stage++)
            if (((occupationPhases[node] >>> (4 * stage)) & flags) == flags) count++;
        return count;
    }

    int wallStages(int toe, int dx, int dz) {
        int direction = ((int) Math.round(4 * Math.atan2(dz, dx) / Math.PI)) & 7;
        return Byte.toUnsignedInt(wallStages[8 * toe + direction]);
    }

    void recordIce(int side, int stage, CirqueIceTransport.Result ice) {
        double[] peak = ice.peakIce(), outward = ice.outgoing();
        for (int i = 0; i < peak.length; i++) {
            if (peak[i] < 1) continue;
            for (int d = 0; d < 4; d++) {
                if (outward[4 * i + d] <= 1e-9) continue;
                int j = neighbor(i, d, side);
                if (j >= 0 && peak[j] >= 1 && outward[4 * i + d] - outward[4 * j + (d ^ 2)] > 1e-9)
                    flow[i] |= 1 << (4 * stage + d);
            }
        }
    }

    static int neighbor(int node, int direction, int side) {
        return switch (direction) {
            case 0 -> node % side + 1 < side ? node + 1 : -1;
            case 1 -> node / side + 1 < side ? node + side : -1;
            case 2 -> node % side > 0 ? node - 1 : -1;
            case 3 -> node / side > 0 ? node - side : -1;
            default -> throw new IllegalArgumentException("Ice edge direction");
        };
    }
}
