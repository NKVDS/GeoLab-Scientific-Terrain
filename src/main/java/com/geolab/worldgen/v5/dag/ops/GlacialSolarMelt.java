package com.geolab.worldgen.v5.dag.ops;

/** A relative potential direct-beam index for the positive-degree-day melt model. */
final class GlacialSolarMelt {
    private static final int HOURS = 16;
    private static final double OBLIQUITY = Math.toRadians(23.44);
    private static final double DIRECT_BEAM_SHARE = .5;
    private static final double[] HOUR_COS = new double[HOURS];
    private static final double[] HOUR_SIN = new double[HOURS];

    static {
        for (int hour = 0; hour < HOURS; hour++) {
            double angle = 2 * Math.PI * ((hour + .5) / HOURS - .5);
            HOUR_COS[hour] = Math.cos(angle);
            HOUR_SIN[hour] = Math.sin(angle);
        }
    }

    static double factor(double latitude, double eastRise, double southRise) {
        if (eastRise == 0 && southRise == 0) return 1;
        double phi = Math.toRadians(latitude);
        double sinLatitude = Math.sin(phi), cosLatitude = Math.cos(phi);
        // A representative melt-season day, mirrored across the equator.
        double declination = OBLIQUITY * sinLatitude;
        double sinDeclination = Math.sin(declination), cosDeclination = Math.cos(declination);
        double flat = 0, slope = 0;
        for (int hour = 0; hour < HOURS; hour++) {
            double up = sinLatitude * sinDeclination + cosLatitude * cosDeclination * HOUR_COS[hour];
            if (up <= 0) continue;
            double north = cosLatitude * sinDeclination - sinLatitude * cosDeclination * HOUR_COS[hour];
            double west = cosDeclination * HOUR_SIN[hour];
            flat += up;
            slope += Math.max(0, up + north * southRise + west * eastRise);
        }
        double normalLength = Math.sqrt(1 + eastRise * eastRise + southRise * southRise);
        return 1 + DIRECT_BEAM_SHARE * (slope / (flat * normalLength) - 1);
    }

    static double factorOnSurface(double latitude, double[] surface, int side, int x, int z, int spacing) {
        int west = Math.max(0, x - 1), east = Math.min(side - 1, x + 1);
        int north = Math.max(0, z - 1), south = Math.min(side - 1, z + 1);
        double eastRise = (surface[z * side + east] - surface[z * side + west]) / ((east - west) * spacing);
        double southRise = (surface[south * side + x] - surface[north * side + x]) / ((south - north) * spacing);
        return factor(latitude, eastRise, southRise);
    }

    private GlacialSolarMelt() {}
}
