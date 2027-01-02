package com.geolab.worldgen.v6.core;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable V6 world creation and save identity binding the 8192 tall-world carrier,
 * ScopeMode (Designated Landform System vs. Planetary Free Coupling), planetary coordinate frame,
 * climate regime, and active module manifest hash.
 */
public record V6WorldIdentity(
        int formatVersion,
        String architectureMajor,
        ScopeMode scopeMode,
        String designatedSystemId,
        long worldSeed,
        int minY,
        int height,
        int seaLevelY,
        int poleDistanceMetres,
        double spawnLatitudeDeg,
        int equatorZ,
        long planetWaveSeed,
        String climateThermalCode,
        String moistureClass,
        String seasonCode,
        String mountainSkeleton,
        int regionalMinY,
        int regionalMaxY,
        String moduleManifestHash
) {
    public static final int ORIGINAL_FORMAT_VERSION = 1;
    public static final int REVISED_FORMAT_VERSION = 2;
    public static final int ALPINE_REACHES_VERSION = 3;
    public static final int SCULPTED_CROWNS_VERSION = 4;
    public static final int VALLEY_FACETS_VERSION = 5;
    public static final int DIVERSE_ALPINE_GEOMETRY_VERSION = 6;
    public static final int STRUCTURAL_CROWN_EROSION_VERSION = 7;
    public static final int CIRQUE_BASINS_VERSION = 8;
    public static final int VALLEY_ICE_PROFILE_VERSION = 9;
    public static final int BASAL_OPENINGS_VERSION = 10;
    public static final int ICE_MARGIN_SUPPORT_VERSION = 11;
    public static final int REGIONAL_LANDFORMS_VERSION = 12;
    public static final int ALPINE_SURFACE_VERSION = 13;
    public static final int ALPINE_TRANSFER_VERSION = 14;
    public static final int ALPINE_WATERSHED_VERSION = 15;
    public static final int HYDROGRAPHY_VERSION = 16;
    public static final int RANGE_NETWORK_VERSION = 17;
    public static final int CATCHMENT_JUDGMENT_VERSION = 18;
    public static final int FORMAT_VERSION = CATCHMENT_JUDGMENT_VERSION;
    public static final String ARCHITECTURE_MAJOR = "geolab:v6_scientific_materialist";
    public static final String CONTAINER_TAG = "tall-8192-v1";
    public static final int SEA_LEVEL_Y = -1024;
    public static final int POLE_DISTANCE_METRES = 90_000;
    public static final String GLACIATED_ALPINE_ID = "geolab:glaciated_alpine";

    public enum ScopeMode {
        DESIGNATED_SYSTEM("DESIGNATED_SYSTEM"),
        PLANETARY_FREE("PLANETARY_FREE");

        private final String code;
        ScopeMode(String code) { this.code = code; }
        public String code() { return code; }

        public static ScopeMode fromCode(String code) {
            for (ScopeMode m : values()) {
                if (m.code.equalsIgnoreCase(code)) return m;
            }
            throw new IllegalStateException("Unsupported V6 ScopeMode: " + code);
        }
    }

    public V6WorldIdentity {
        if (formatVersion < ORIGINAL_FORMAT_VERSION || formatVersion > FORMAT_VERSION) {
            throw new IllegalStateException("Unsupported V6 world identity format version: " + formatVersion);
        }
        if (!ARCHITECTURE_MAJOR.equals(architectureMajor)) {
            throw new IllegalStateException("Unsupported V6 architecture major: " + architectureMajor);
        }
        Objects.requireNonNull(scopeMode, "scopeMode");
        Objects.requireNonNull(designatedSystemId, "designatedSystemId");
        if (scopeMode == ScopeMode.DESIGNATED_SYSTEM && designatedSystemId.isBlank()) {
            throw new IllegalStateException("DESIGNATED_SYSTEM mode requires a non-blank designatedSystemId");
        }
        if (minY != TallWorldSpec.MIN_Y || height != TallWorldSpec.HEIGHT || seaLevelY != SEA_LEVEL_Y) {
            throw new IllegalStateException("V6 height container violated 8192 contract: minY=" + minY
                    + ", height=" + height + ", seaLevelY=" + seaLevelY);
        }
        if (poleDistanceMetres != POLE_DISTANCE_METRES) {
            throw new IllegalStateException("V6 pole distance lock violated: " + poleDistanceMetres);
        }
        if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < -90.0 || spawnLatitudeDeg > 90.0) {
            throw new IllegalStateException("V6 spawn latitude out of [-90, 90]: " + spawnLatitudeDeg);
        }
        int expectedEquatorZ = (int) Math.round(spawnLatitudeDeg * 1000.0);
        if (Math.abs(equatorZ - expectedEquatorZ) > 1) {
            throw new IllegalStateException("V6 equatorZ mismatch: got " + equatorZ + ", expected " + expectedEquatorZ);
        }
        Objects.requireNonNull(climateThermalCode, "climateThermalCode");
        Objects.requireNonNull(moistureClass, "moistureClass");
        Objects.requireNonNull(seasonCode, "seasonCode");
        Objects.requireNonNull(mountainSkeleton, "mountainSkeleton");
        Objects.requireNonNull(moduleManifestHash, "moduleManifestHash");
        if (moduleManifestHash.isBlank()) {
            throw new IllegalStateException("V6 moduleManifestHash cannot be blank");
        }
        if (regionalMinY < TallWorldSpec.NATURAL_MIN_Y || regionalMaxY > TallWorldSpec.NATURAL_MAX_Y
                || regionalMinY >= regionalMaxY) {
            throw new IllegalStateException("V6 regional bounds outside natural envelope [-1500, 4000]: ["
                    + regionalMinY + ", " + regionalMaxY + "]");
        }
    }

    public void validateC1ClimateRules() {
        if ("B".equalsIgnoreCase(climateThermalCode())
                && ("Im-A".equalsIgnoreCase(moistureClass()) || "Im-B".equalsIgnoreCase(moistureClass()))) {
            throw new IllegalStateException("V6 C1 violation: Arid zone B forbids Im-A/Im-B moisture");
        }
        if ("Do".equalsIgnoreCase(climateThermalCode())
                && ("Im-D_E".equalsIgnoreCase(moistureClass()) || "Im-D/E".equalsIgnoreCase(moistureClass()))) {
            throw new IllegalStateException("V6 C1 violation: Oceanic zone Do forbids arid Im-D_E moisture");
        }
        if ("A".equalsIgnoreCase(climateThermalCode()) && "s".equalsIgnoreCase(seasonCode())) {
            throw new IllegalStateException("V6 C1 violation: Tropical zone A forbids summer-dry s seasonality");
        }
    }

    public boolean usesCatchmentJudgment() {
        return formatVersion >= CATCHMENT_JUDGMENT_VERSION;
    }

    public boolean usesRangeNetwork() {
        return formatVersion >= RANGE_NETWORK_VERSION;
    }

    public boolean usesHydrography() {
        return formatVersion >= HYDROGRAPHY_VERSION;
    }

    public boolean usesAlpineWatersheds() {
        return formatVersion >= ALPINE_WATERSHED_VERSION;
    }

    public boolean usesAlpineTransfers() {
        return formatVersion >= ALPINE_TRANSFER_VERSION;
    }

    public boolean usesAlpineSurface() {
        return formatVersion >= ALPINE_SURFACE_VERSION;
    }

    public boolean usesRegionalLandforms() {
        return formatVersion >= REGIONAL_LANDFORMS_VERSION;
    }

    public String generationIdentity() {
        return "v6/" + scopeMode.code().toLowerCase(Locale.ROOT) + "/" + designatedSystemId.replace(':', '_')
                + "/" + CONTAINER_TAG + "/" + moduleManifestHash.substring(0, Math.min(12, moduleManifestHash.length()))
                + (usesRevisedTerrain() ? "/terrain-" + formatVersion : "");
    }

    public boolean usesRevisedTerrain() {
        return formatVersion >= REVISED_FORMAT_VERSION;
    }

    public boolean usesAlpineReaches() {
        return formatVersion >= ALPINE_REACHES_VERSION;
    }

    public boolean usesValleyFacets() {
        return formatVersion >= VALLEY_FACETS_VERSION;
    }

    public boolean usesDiverseAlpineGeometry() {
        return formatVersion >= DIVERSE_ALPINE_GEOMETRY_VERSION;
    }

    public boolean usesStructuralCrownErosion() {
        return formatVersion >= STRUCTURAL_CROWN_EROSION_VERSION;
    }

    public boolean usesCirqueBasins() {
        return formatVersion >= CIRQUE_BASINS_VERSION;
    }

    public boolean usesValleyIceProfile() {
        return formatVersion >= VALLEY_ICE_PROFILE_VERSION;
    }

    public boolean usesIceMarginSupport() {
        return formatVersion >= ICE_MARGIN_SUPPORT_VERSION;
    }

    public boolean usesBasalOpenings() {
        return formatVersion >= BASAL_OPENINGS_VERSION;
    }

    public boolean usesSculptedCrowns() {
        return formatVersion >= SCULPTED_CROWNS_VERSION;
    }

    public static int toTrueElevationMetres(int worldY) {
        return worldY - SEA_LEVEL_Y;
    }

    public static int toWorldY(double trueElevationMetres) {
        return (int) Math.round(trueElevationMetres) + SEA_LEVEL_Y;
    }
}
