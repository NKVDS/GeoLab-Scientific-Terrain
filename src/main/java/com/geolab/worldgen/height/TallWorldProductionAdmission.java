package com.geolab.worldgen.height;

import java.util.EnumMap;
import java.util.Map;

/**
 * Versioned H1b decision for the pinned 26.2 scientific recipe.
 * The r22 engine witnesses and their artifact hash are recorded in STATUS_0.3.0.md.
 * This is a reviewed capability decision, not a claim that the running binary
 * verified itself. It does not certify terrain science, performance or shaders.
 */
public final class TallWorldProductionAdmission {
    public static final int REPORT_VERSION = 1;
    private static final String RECIPE_FINGERPRINT =
            "1d486556b54d6553e51a1f75ebd25c67ff74fd6cc7b7547c4429f29fb686165d";
    private static final Map<TallWorldCapabilities.Requirement, String> EVIDENCE = evidence();

    private TallWorldProductionAdmission() {}

    public static TallWorldCapabilities capabilities() {
        // Runtime publication is not installed in this build. The historical
        // engine evidence cannot authorize a fresh world without that binder.
        return TallWorldCapabilities.contractOnly();
    }

    public static Map<TallWorldCapabilities.Requirement, String> evidenceIds() {
        return EVIDENCE;
    }

    private static boolean covered(TallWorldCapabilities.Requirement requirement) {
        String witness = EVIDENCE.get(requirement);
        return witness != null && !witness.isBlank();
    }

    private static Map<TallWorldCapabilities.Requirement, String> evidence() {
        var result = new EnumMap<TallWorldCapabilities.Requirement, String>(TallWorldCapabilities.Requirement.class);
        result.put(TallWorldCapabilities.Requirement.FULL_BLOCK_COORDINATES, "r22/fresh+reopen:alias-sentinels");
        result.put(TallWorldCapabilities.Requirement.WIDE_POSITION_NETWORK, "r22/reopen-tcp:five-configuration-cases");
        result.put(TallWorldCapabilities.Requirement.WIDE_SECTION_STORAGE, "r22/fresh+reopen:section-nbt");
        result.put(TallWorldCapabilities.Requirement.DIMENSION_BOUNDS, "r22/fresh+reopen:boundary-stations");
        result.put(TallWorldCapabilities.Requirement.LIGHTING_QUEUES, "r22/reopen:light-cycle");
        result.put(TallWorldCapabilities.Requirement.COLLISION_AND_RAYCAST, "r22/reopen:live-high-y-clip");
        result.put(TallWorldCapabilities.Requirement.CLIENT_VIEW_AREA, "r22-play+render+interact:four-stations");
        result.put(TallWorldCapabilities.Requirement.SAVE_RELOAD, "r22/fresh+reopen:saved-blocks-and-entities");
        result.put(TallWorldCapabilities.Requirement.OLD_WORLD_ISOLATION, "legacy-r22-20260927-a:normal-reopen");
        return Map.copyOf(result);
    }
}
