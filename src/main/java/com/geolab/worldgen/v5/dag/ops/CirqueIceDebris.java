package com.geolab.worldgen.v5.dag.ops;

/** Transported solid volume per support area; settled till is a separate ground stock. */
final class CirqueIceDebris {
    static final double SOLID_LOAD_FRACTION = .05;
    private final double[] carried;
    private final double[] basalTools;
    private final double[] meltedOut;

    CirqueIceDebris(int columns) {
        carried = new double[columns];
        basalTools = new double[columns];
        meltedOut = new double[columns];
    }

    double freeCapacity(int node, double ice) {
        return Math.max(0, SOLID_LOAD_FRACTION * ice - carried[node]);
    }

    void load(int node, double solid) {
        carried[node] += solid;
    }

    double basalTools(int node) {
        return basalTools[node];
    }

    void entrainBasal(int node, double solid) {
        carried[node] += solid;
        basalTools[node] += solid;
    }

    void move(int from, int to, double donorIce, double transferredIce) {
        if (carried[from] == 0) return;
        double solid = carried[from] * (transferredIce / donorIce);
        double tools = basalTools[from] * (transferredIce / donorIce);
        carried[from] -= solid;
        carried[to] += solid;
        basalTools[from] -= tools;
        basalTools[to] += tools;
    }

    void melt(int node, double oldIce, double meltedIce) {
        if (meltedIce == 0 || carried[node] == 0) return;
        double solid = carried[node] * (meltedIce / oldIce);
        carried[node] -= solid;
        basalTools[node] -= basalTools[node] * (meltedIce / oldIce);
        meltedOut[node] += solid;
    }

    void settle(double[] till, boolean endOfHistory) {
        for (int i = 0; i < carried.length; i++) {
            till[i] += meltedOut[i];
            meltedOut[i] = 0;
            if (endOfHistory) {
                till[i] += carried[i];
                carried[i] = 0;
                basalTools[i] = 0;
            }
        }
    }
}
