package com.geolab.worldgen.contract;

import java.util.Map;
import java.util.Objects;

/** Fully resolved request; legacy profile IDs remain opaque and unchanged. */
public record ResolvedRecipe(WorldScope scope, long seed, String algorithmVersion,
                             String legacyProfile, Map<String, String> modules,
                             Map<String, String> options, ActivationProfile activation) {
    public ResolvedRecipe {
        Objects.requireNonNull(scope, "scope");
        algorithmVersion = ContractValues.text(algorithmVersion, "algorithmVersion");
        legacyProfile = ContractValues.text(legacyProfile, "legacyProfile");
        modules = ContractValues.strings(modules);
        options = ContractValues.strings(options);
        Objects.requireNonNull(activation, "activation");
        if (activation.scope() != scope || !activation.declaredProfile().equals(legacyProfile)) {
            throw new IllegalArgumentException("Activation declaration does not match recipe");
        }
    }

    public static ResolvedRecipe resolve(WorldScope scope, long seed, String algorithmVersion,
                                          String legacyProfile, Map<String, String> modules,
                                          Map<String, String> options) {
        return new ResolvedRecipe(scope, seed, algorithmVersion, legacyProfile, modules, options,
                ActivationProfile.fromSavedDeclaration(scope.id(), legacyProfile));
    }

    public RecipeFingerprint fingerprint() {
        CanonicalHash hash = new CanonicalHash("geolab.resolved-recipe.v1")
                .text(scope.id()).number(seed).text(algorithmVersion).text(legacyProfile)
                .strings(modules).strings(options);
        for (PlanningLayer layer : PlanningLayer.values()) {
            hash.number(layer.number()).text(activation.state(layer).name());
        }
        return hash.finish();
    }
}
