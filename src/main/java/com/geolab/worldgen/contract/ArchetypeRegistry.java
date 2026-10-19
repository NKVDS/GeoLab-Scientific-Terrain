package com.geolab.worldgen.contract;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Immutable catalogue; profile aliases are exact matches without normalization. */
public final class ArchetypeRegistry {
    private final Map<String, TerrainArchetype> archetypes;
    private final Map<String, TerrainArchetype> legacyProfiles;

    public ArchetypeRegistry(Collection<TerrainArchetype> entries) {
        TreeMap<String, TerrainArchetype> byId = new TreeMap<>();
        TreeMap<String, TerrainArchetype> byProfile = new TreeMap<>();
        for (TerrainArchetype archetype : Objects.requireNonNull(entries, "entries")) {
            Objects.requireNonNull(archetype, "archetype");
            if (byId.putIfAbsent(archetype.id(), archetype) != null) {
                throw new IllegalArgumentException("Duplicate archetype: " + archetype.id());
            }
            for (String profile : archetype.legacyProfiles()) {
                if (byProfile.putIfAbsent(profile, archetype) != null) {
                    throw new IllegalArgumentException("Ambiguous legacy profile: " + profile);
                }
            }
        }
        archetypes = Collections.unmodifiableMap(byId);
        legacyProfiles = Collections.unmodifiableMap(byProfile);
    }

    public Map<String, TerrainArchetype> archetypes() { return archetypes; }
    public Optional<TerrainArchetype> find(String id) { return Optional.ofNullable(archetypes.get(Objects.requireNonNull(id))); }
    public Optional<TerrainArchetype> forLegacyProfile(String profile) {
        return Optional.ofNullable(legacyProfiles.get(Objects.requireNonNull(profile)));
    }
}
