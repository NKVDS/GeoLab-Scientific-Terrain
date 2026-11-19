package com.geolab.worldgen.v5.climate;

import java.util.Map;

/**
 * Section 4 Elevation Mapping Matrix allocating true metric elevations in the 8192 container.
 * Sea level is Y = -1024 (H = 0 m). Natural envelope is Y in [-1500, 4000] (H in [-476 m, 5024 m]).
 * Maps Climate Thermal Code x Landform Skeleton x Moisture Index Im to regional elevation bounds.
 */
public final class ElevationMappingMatrix {

    public record RegionalProfile(
            String thermalCode,
            String landformSkeleton,
            int regionalMinY,
            int regionalMaxY,
            int minElevationMetres,
            int maxElevationMetres,
            int baselineElaMetres,
            int baselineElaY
    ) {
        public int spanY() { return regionalMaxY - regionalMinY; }
        public int midY() { return (regionalMinY + regionalMaxY) / 2; }
        public int reliefRange() { return maxElevationMetres - minElevationMetres; }
    }

    public record BaseBand(int hMin, int hMax, int elaMetres) {}

    // Canonical baseline table per V5 §4 specifications
    private static final Map<String, BaseBand> BANDS = Map.of(
            "A",  new BaseBand(3300, 5000, 4600), // Y: +2276 .. +3976
            "C",  new BaseBand(2600, 4950, 4250), // Y: +1576 .. +3926
            "B",  new BaseBand(2600, 4950, 4600), // Y: +1576 .. +3926
            "DC", new BaseBand(2000, 4600, 3850), // Y: +976 .. +3576
            "DO", new BaseBand(1600, 4300, 2850), // Y: +576 .. +3276
            "E",  new BaseBand(900,  3500, 2050), // Y: -124 .. +2476
            "F",  new BaseBand(400,  2600, 1100)  // Y: -624 .. +1576
    );

    private ElevationMappingMatrix() {}

    public static RegionalProfile resolve(String thermalCode, String landformSkeleton) {
        return resolve(thermalCode, landformSkeleton, null);
    }

    public static RegionalProfile resolve(String thermalCode, String landformSkeleton, String moistureClass) {
        String code = (thermalCode == null || "AUTO".equalsIgnoreCase(thermalCode)) ? "DC" : thermalCode.trim().toUpperCase();
        BaseBand base = BANDS.getOrDefault(code, BANDS.get("DC"));

        int hMin = base.hMin();
        int hMax = base.hMax();
        int ela = base.elaMetres();

        String skeleton = (landformSkeleton == null || landformSkeleton.isBlank())
                ? "DEEPLY_INCISED_RANGE" : landformSkeleton.trim().toUpperCase();

        switch (skeleton) {
            case "ELEVATED_ALPINE_PLATEAU" -> {
                // High plateau: valley lifted by +500m, capped so Y <= 4000 (H <= 5024m)
                hMin = Math.min(4200, hMin + 500);
                hMax = Math.min(5024, hMax + 200);
            }
            case "FAULT_BLOCK_ESCARPMENT" -> {
                hMin = Math.min(3800, hMin + 200);
                hMax = Math.min(5024, hMax + 100);
            }
            case "DEEPLY_INCISED_RANGE" -> {
                // Baseline canyon incision values
            }
            default -> {}
        }

        // Moisture adjustment on snowline ELA
        if (moistureClass != null) {
            String m = moistureClass.trim().toUpperCase();
            if (m.equals("IM-A")) {
                ela -= 250;
            } else if (m.equals("IM-C")) {
                ela += 200;
            } else if (m.equals("IM-D_E") || m.equals("IM-D/E")) {
                ela += 500;
            }
        }

        int minY = PlanetaryCoordinateSystem.toBlockY(hMin);
        int maxY = PlanetaryCoordinateSystem.toBlockY(hMax);
        int elaY = PlanetaryCoordinateSystem.toBlockY(ela);

        // Clamp to natural container envelope [-1500, 4000]
        minY = Math.clamp(minY, -1500, 3500);
        maxY = Math.clamp(maxY, minY + 500, 4000);

        return new RegionalProfile(code, skeleton, minY, maxY, hMin, hMax, ela, elaY);
    }

    public static int effectiveElaMetres(String thermalCode, String moistureClass) {
        String code = (thermalCode == null || "AUTO".equalsIgnoreCase(thermalCode)) ? "DC" : thermalCode.trim().toUpperCase();
        BaseBand base = BANDS.getOrDefault(code, BANDS.get("DC"));
        int ela = base.elaMetres();
        if (moistureClass == null) return ela;
        String m = moistureClass.trim().toUpperCase();
        return switch (m) {
            case "IM-A" -> ela - 250;
            case "IM-B" -> ela;
            case "IM-C" -> ela + 200;
            case "IM-D_E", "IM-D/E" -> ela + 500;
            default -> ela;
        };
    }

    public static int effectiveElaY(String thermalCode, String moistureClass) {
        return PlanetaryCoordinateSystem.toBlockY(effectiveElaMetres(thermalCode, moistureClass));
    }

    public static RegionalProfile defaultProfile() {
        return resolve("Dc", "DEEPLY_INCISED_RANGE");
    }
}
