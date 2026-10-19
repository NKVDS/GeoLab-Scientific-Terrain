package com.geolab.worldgen.contract;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Unpublished detector result; it cannot authorize block materialization. */
public record Candidate(String id, TerrainArchetype archetype, RecipeFingerprint recipeFingerprint,
                        DetectorPhase phase, WorldFacts facts, Map<String, BoundaryContract> boundaries) {
    public Candidate {
        id = ContractValues.text(id, "id");
        Objects.requireNonNull(archetype, "archetype");
        Objects.requireNonNull(recipeFingerprint, "recipeFingerprint");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(facts, "facts");
        TreeMap<String, BoundaryContract> copy = new TreeMap<>();
        Objects.requireNonNull(boundaries, "boundaries").forEach((key, boundary) -> {
            Objects.requireNonNull(boundary, "boundary");
            if (!boundary.id().equals(key)) throw new IllegalArgumentException("Boundary key must match ID");
            copy.put(key, boundary);
        });
        boundaries = Collections.unmodifiableMap(copy);
    }

    public static Candidate of(String id, TerrainArchetype archetype, RecipeFingerprint recipeFingerprint,
                                DetectorPhase phase, WorldFacts facts, Collection<BoundaryContract> boundaries) {
        TreeMap<String, BoundaryContract> copy = new TreeMap<>();
        for (BoundaryContract boundary : Objects.requireNonNull(boundaries, "boundaries")) {
            Objects.requireNonNull(boundary, "boundary");
            if (copy.putIfAbsent(boundary.id(), boundary) != null) throw new IllegalArgumentException("Duplicate boundary: " + boundary.id());
        }
        return new Candidate(id, archetype, recipeFingerprint, phase, facts, copy);
    }

    public RecipeFingerprint fingerprint() {
        CanonicalHash hash = new CanonicalHash("geolab.candidate.v1").text(id)
                .text(archetype.fingerprint().hex()).text(recipeFingerprint.hex()).text(phase.name())
                .text(facts.fingerprint().hex()).number(boundaries.size());
        boundaries.values().forEach(boundary -> hash.text(boundary.fingerprint().hex()));
        return hash.finish();
    }
}
