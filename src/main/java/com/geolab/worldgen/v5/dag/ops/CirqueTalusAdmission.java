package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;

/** Settles local wall debris into successive height bands at a common toe. */
final class CirqueTalusAdmission {
    private CirqueTalusAdmission() {}

    static double fill(double[] request, double[] room, double[] accepted) {
        Arrays.fill(accepted,0);
        double filled = 0;
        for (int layer = 0; layer < request.length; layer++) {
            // Beyond a donor's ceiling only higher faces can add another layer.
            double remaining = 0, ceiling = Double.POSITIVE_INFINITY;
            for (int d = 0; d < request.length; d++) {
                if (room[d] > filled && request[d] > accepted[d]) {
                    remaining += request[d] - accepted[d];
                    ceiling = Math.min(ceiling,room[d]);
                }
            }
            if (remaining == 0) break;
            double grant = Math.min(remaining,ceiling-filled), fraction = grant/remaining;
            for (int d = 0; d < request.length; d++) {
                if (room[d] > filled && request[d] > accepted[d])
                    accepted[d] = Math.min(request[d],accepted[d]+(request[d]-accepted[d])*fraction);
            }
            if (grant == remaining) { filled += grant; break; }
            filled = ceiling;
        }
        return filled;
    }
}
