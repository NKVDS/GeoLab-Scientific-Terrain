package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;

public record VariantSpec<P>(Id id, Id baseModuleId, int schemaVersion,
        List<FactDefinition.Requirement<?>> requiredFacts, BiPredicate<FactDefinition.Reader,Support> eligibility,
        Map<String,Double> conditionedDefaults, BiPredicate<P,FactDefinition.Reader> parameterConstraints,
        List<Id> recipeAdditions, Set<Id> recipeRestrictions, Set<StateKey> declaredWrites,
        int supportHalo, Set<Capability> capabilities, double teachingWeight, AbsencePolicy failurePolicy,
        String detectorVersion, ModuleSpec.Detector detector, List<String> evidenceRefs) {
    public VariantSpec {
        Objects.requireNonNull(id); Objects.requireNonNull(baseModuleId);
        if (schemaVersion < 1 || supportHalo < 0 || !Double.isFinite(teachingWeight) || teachingWeight < 0)
            throw new IllegalArgumentException("Invalid variant schema/support/weight");
        requiredFacts = List.copyOf(requiredFacts); Objects.requireNonNull(eligibility);
        conditionedDefaults = Map.copyOf(conditionedDefaults); Objects.requireNonNull(parameterConstraints);
        recipeAdditions = List.copyOf(recipeAdditions); recipeRestrictions = Set.copyOf(recipeRestrictions);
        if (Set.copyOf(recipeAdditions).size() != recipeAdditions.size())
            throw new IllegalArgumentException("Duplicate variant process");
        declaredWrites = Set.copyOf(declaredWrites); capabilities = Set.copyOf(capabilities);
        Objects.requireNonNull(failurePolicy); ExtensionTypes.text(detectorVersion, "variant detector version");
        Objects.requireNonNull(detector); evidenceRefs = List.copyOf(evidenceRefs);
    }
    public String signature() {
        return id + "/" + baseModuleId + "/" + schemaVersion + "/"
                + requiredFacts.stream().map(r -> r.definition().signature() + ":" + r.allowUncertain()).sorted().toList()
                + "/" + new java.util.TreeMap<>(conditionedDefaults) + "/" + recipeAdditions
                + "/" + recipeRestrictions.stream().sorted().toList() + "/" + declaredWrites.stream().sorted().toList()
                + "/" + supportHalo + "/" + capabilities.stream().sorted().toList() + "/"
                + teachingWeight + "/" + failurePolicy + "/" + detectorVersion;
    }
}
