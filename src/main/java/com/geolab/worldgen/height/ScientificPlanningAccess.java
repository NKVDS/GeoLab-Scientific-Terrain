package com.geolab.worldgen.height;

import java.util.Optional;

/** Controlled access to the optional planning lifecycle on PrimaryLevelData. */
public interface ScientificPlanningAccess {
    Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle();

    /**
     * Sets planning provenance only on a newly created, already identified
     * scientific world, before its first save. This never approves a plan.
     */
    void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle lifecycle);

    /** Promote the fresh PLANNING marker after exact native-metre approval. */
    void geolab$approveScientificPlanning(String recipeFingerprint, String approvalFingerprint);
}
