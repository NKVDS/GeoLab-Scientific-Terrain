package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculation.WindVector;

/** One epoch of short-fetch drift of loose snowfall over a convex crest on the 16 m snow grid. */
record RidgeSnowDrift(int stepX, int stepZ, double fractionX, double fractionZ) {
    private static final RidgeSnowDrift STILL = new RidgeSnowDrift(0, 0, 0, 0);

    static RidgeSnowDrift over(WindVector wind, double west, double east, double north,
                               double south, double centre, int spacing) {
        // Uncalibrated dry-snow entrainment proxy; limit the mobile fraction of fresh snow.
        double mobility = 0.5 * Math.clamp((wind.speed() - 4.0) / 8.0, 0.0, 1.0);
        if (mobility == 0) return STILL;
        int dx = (int) Math.signum(wind.mcDx());
        int dz = (int) Math.signum(wind.mcDz());
        double components = Math.abs(wind.mcDx()) + Math.abs(wind.mcDz());
        double fractionX = mobility * Math.abs(wind.mcDx()) / components
                * exposure(centre, dx > 0 ? west : east, dx > 0 ? east : west, spacing);
        double fractionZ = mobility * Math.abs(wind.mcDz()) / components
                * exposure(centre, dz > 0 ? north : south, dz > 0 ? south : north, spacing);
        if (fractionX == 0 && fractionZ == 0) return STILL;
        return new RidgeSnowDrift(dx, dz, fractionX, fractionZ);
    }

    private static double exposure(double crest, double upwind, double lee, int spacing) {
        // Both an exposed windward rise and a descending lee face are needed.
        double slope = Math.min(crest - upwind, crest - lee) / spacing;
        return Math.clamp(slope / 0.25, 0.0, 1.0);
    }

    /** Scatter from frozen donor inventory. Every booked interior export is a receiver credit. */
    double redistribute(double loose, int x, int z, int width, int depth, double[] incoming, double[] netDrift) {
        if (this == STILL || loose == 0) return 0;
        double eastWest = loose * fractionX;
        double northSouth = loose * fractionZ;
        int nx = x + stepX;
        int nz = z + stepZ;
        if (nx >= 0 && nx < width) {
            incoming[z * width + nx] += eastWest;
            netDrift[z * width + nx] += eastWest;
        }
        if (nz >= 0 && nz < depth) {
            incoming[nz * width + x] += northSouth;
            netDrift[nz * width + x] += northSouth;
        }
        netDrift[z * width + x] -= eastWest + northSouth;
        return eastWest + northSouth;
    }
}
