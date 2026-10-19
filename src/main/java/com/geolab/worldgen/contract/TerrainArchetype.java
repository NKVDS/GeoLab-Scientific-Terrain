package com.geolab.worldgen.contract;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/** Registration metadata only; registering an archetype does not implement it. */
public record TerrainArchetype(String id, String version, String family,
                               Set<PlanningLayer> requiredLayers, Set<String> legacyProfiles,
                               Set<String> tags) {
    public TerrainArchetype {
        id = ContractValues.text(id, "id");
        version = ContractValues.text(version, "version");
        family = ContractValues.text(family, "family");
        EnumSet<PlanningLayer> layers = EnumSet.noneOf(PlanningLayer.class);
        for (PlanningLayer layer : Objects.requireNonNull(requiredLayers, "requiredLayers")) {
            layers.add(Objects.requireNonNull(layer, "layer"));
        }
        if (layers.isEmpty()) throw new IllegalArgumentException("Archetype needs a planning layer");
        requiredLayers = Collections.unmodifiableSet(layers);
        legacyProfiles = ContractValues.strings(legacyProfiles);
        tags = ContractValues.strings(tags);
    }

    public RecipeFingerprint fingerprint() {
        CanonicalHash hash = new CanonicalHash("geolab.terrain-archetype.v1")
                .text(id).text(version).text(family).number(requiredLayers.size());
        requiredLayers.stream().sorted(PlanningLayer.ascending()).forEach(layer -> hash.number(layer.number()));
        hash.number(legacyProfiles.size());
        legacyProfiles.forEach(hash::text);
        hash.number(tags.size());
        tags.forEach(hash::text);
        return hash.finish();
    }
}
