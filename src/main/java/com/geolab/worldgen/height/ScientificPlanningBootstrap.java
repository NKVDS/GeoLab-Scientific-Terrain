package com.geolab.worldgen.height;

import com.geolab.worldgen.exhibit.ScientificBareRockPlan;
import com.geolab.worldgen.exhibit.WorldRecipe;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Fresh-world bridge from the selected scientific preset to planning-only
 * provenance.  It freezes the actual seed-bound recipe denominator, but it
 * deliberately does not run candidate selection or create an approval.
 */
public final class ScientificPlanningBootstrap {
    private static final String PENDING_APPROVAL_PREFIX = "pending/";

    private ScientificPlanningBootstrap() {}

    /** Attach PLANNING exactly once to a newly identified tall world. */
    public static WorldRecipe attachFresh(ScientificPlanningAccess access, long seed) {
        return attachFresh(access, seed, ScientificBareRockPlan.recipe(seed));
    }

    /** Freeze the real spatial recipe prepared by the native factory, not the V3 scaffold. */
    public static WorldRecipe attachFresh(ScientificPlanningAccess access, long seed, WorldRecipe recipe) {
        if (access == null) throw new IllegalArgumentException("Missing scientific planning access");
        if (recipe == null || recipe.selectionRecipe().seed() != seed)
            throw new IllegalArgumentException("Fresh scientific recipe must identify the actual world seed");
        if (access.geolab$scientificPlanningLifecycle().isPresent())
            throw new IllegalStateException("Scientific planning lifecycle is already present");
        // This value is explicitly a pending marker, never an approval.
        access.geolab$setScientificPlanningLifecycle(
                ScientificPlanningLifecycle.planning(recipe.fingerprint(), pendingApproval(recipe)));
        return recipe;
    }

    public static String pendingApproval(WorldRecipe recipe) {
        if (recipe == null) throw new IllegalArgumentException("Missing scientific recipe");
        return PENDING_APPROVAL_PREFIX + recipe.fingerprint();
    }

    /**
     * Dedicated-server generation settings are versioned by Minecraft.  The
     * pinned runtime exposes the seed as seed(), while accepting options().seed()
     * keeps this narrow bridge honest across the two known 26.2 shapes. Failure
     * is fatal to fresh scientific creation rather than silently stamping an
     * unbound recipe.
     */
    public static long requireSeed(Object generationSettings) {
        if (generationSettings == null) throw new IllegalStateException("Missing fresh-world generation settings");
        Long direct = invokeSeed(generationSettings);
        if (direct != null) return direct;
        try {
            Method options = generationSettings.getClass().getMethod("options");
            Long nested = invokeSeed(options.invoke(generationSettings));
            if (nested != null) return nested;
        } catch (ReflectiveOperationException ignored) {
            // Fall through to the fail-closed message below.
        }
        throw new IllegalStateException("Fresh scientific world seed is unavailable from generation settings");
    }

    private static Long invokeSeed(Object value) {
        if (value == null) return null;
        try {
            Method seed = value.getClass().getMethod("seed");
            Object result = seed.invoke(value);
            if (result instanceof Number number) return number.longValue();
        } catch (ReflectiveOperationException ignored) {
            // Caller reports a deterministic, fail-closed error.
        }
        return null;
    }
}
