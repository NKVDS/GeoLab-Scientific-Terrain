package com.geolab.worldgen.v5;

/** Bounded subtractive longitudinal main-trunk basin and rock-sill geometry. */
final class V5S1InheritedMainProfile {
    static final String VERSION = "bounded-main-trunk-sill-chain-v1";
    static final double MAX_LOWERING_METRES = 1.5;
    private static final double CHANNEL_RADIUS_GRID_CELLS = 2.5;
    private static final double CONFLUENCE_FRACTION = .38;
    private static final double SILL_RELIEF_METRES = .35;
    private static final double BASIN_EXTRA_LOWERING_METRES = 1.0;
    private static final double BASIN_HALF_WIDTH = .078;

    private V5S1InheritedMainProfile() {}

    static double loweringMetres(V5S1SceneRequest request, double x, double z) {
        double confluence = (request.width() - 1) * CONFLUENCE_FRACTION;
        double outlet = request.width() - 1.0;
        if (x <= confluence || x >= outlet) return 0;
        double r = (x - confluence) / (outlet - confluence);
        double channelZ = V5S1InheritedTributaries.centralTrunkCentreZ(request, x, true);
        double radius = Math.min(CHANNEL_RADIUS_GRID_CELLS, Math.min(channelZ, request.depth() - 1 - channelZ) * .45);
        if (!(radius > 0)) return 0;
        double cross = smoothstep(1 - Math.abs(z - channelZ) / radius);
        if (cross <= 0) return 0;

        double endpoint = smoothstep(r / .12) * (1 - smoothstep((r - .88) / .12));
        double basins = 0;
        for (int i = 0; i < basinCount(request); i++)
            basins += compactLobe(r, basinCentre(request, i), BASIN_HALF_WIDTH);
        double sills = 0;
        for (int i = 0; i + 1 < basinCount(request); i++)
            sills += compactLobe(r, sillCentre(request, i), BASIN_HALF_WIDTH * .8);
        double net = BASIN_EXTRA_LOWERING_METRES * basins - SILL_RELIEF_METRES * sills;
        return Math.min(MAX_LOWERING_METRES, Math.max(0, net * endpoint)) * cross;
    }

    static int basinCount(V5S1SceneRequest request) {
        return 2 + (int) (seedUnit(request.seed(), 0) * 3);
    }

    static double basinCentre(V5S1SceneRequest request, int index) {
        int count = basinCount(request);
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException(index);
        double base = count == 1 ? .5 : .18 + .64 * index / (count - 1.0);
        return base + (seedUnit(request.seed(), index + 1) - .5) * .04;
    }

    static double sillCentre(V5S1SceneRequest request, int leftBasinIndex) {
        if (leftBasinIndex < 0 || leftBasinIndex + 1 >= basinCount(request))
            throw new IndexOutOfBoundsException(leftBasinIndex);
        return (basinCentre(request, leftBasinIndex) + basinCentre(request, leftBasinIndex + 1)) / 2;
    }

    private static double seedUnit(long seed, int salt) {
        long value = seed + 0x9E3779B97F4A7C15L * (salt + 1L);
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return ((value ^ (value >>> 31)) >>> 11) * 0x1.0p-53;
    }

    private static double compactLobe(double x, double centre, double halfWidth) {
        double distance = Math.abs(x - centre) / halfWidth;
        return distance >= 1 ? 0 : 1 - smoothstep(distance);
    }

    private static double smoothstep(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }
}
