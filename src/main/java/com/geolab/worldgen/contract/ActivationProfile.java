package com.geolab.worldgen.contract;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable layer activation resolved from the scope declaration in a save.
 * Every layer is present in the map so a regional save cannot accidentally be
 * interpreted as a global save by treating a missing layer as enabled.
 */
public final class ActivationProfile {
    private final WorldScope scope;
    private final String declaredProfile;
    private final Map<PlanningLayer, LayerAvailability> layers;

    private ActivationProfile(WorldScope scope, String declaredProfile,
                              Map<PlanningLayer, LayerAvailability> layers) {
        this.scope = Objects.requireNonNull(scope, "scope");
        this.declaredProfile = requireText(declaredProfile, "declaredProfile");
        EnumMap<PlanningLayer, LayerAvailability> copy = new EnumMap<>(PlanningLayer.class);
        for (PlanningLayer layer : PlanningLayer.values()) {
            LayerAvailability availability = layers.get(layer);
            if (availability == null) throw new IllegalArgumentException("Missing state for " + layer);
            if (scope == WorldScope.REGIONAL_ALPINE && layer.number() > 5
                    && availability != LayerAvailability.UNAVAILABLE) {
                throw new IllegalArgumentException("Regional scope has no " + layer);
            }
            copy.put(layer, availability);
        }
        this.layers = Collections.unmodifiableMap(copy);
    }

    public static ActivationProfile forScope(WorldScope scope) {
        Objects.requireNonNull(scope, "scope");
        EnumMap<PlanningLayer, LayerAvailability> states = new EnumMap<>(PlanningLayer.class);
        for (PlanningLayer layer : PlanningLayer.values()) {
            boolean active = scope == WorldScope.GLOBAL || layer.number() <= 5;
            states.put(layer, active ? LayerAvailability.ACTIVE : LayerAvailability.UNAVAILABLE);
        }
        return new ActivationProfile(scope, scope.id(), states);
    }

    public static ActivationProfile resolved(WorldScope scope, String declaredProfile,
                                             Map<PlanningLayer, LayerAvailability> layers) {
        return new ActivationProfile(scope, declaredProfile, Objects.requireNonNull(layers, "layers"));
    }

    /** Resolve a save declaration while retaining legacy profile IDs verbatim. */
    public static ActivationProfile fromSavedDeclaration(String scopeId, String legacyProfile) {
        WorldScope scope = WorldScope.fromId(scopeId);
        String profile = requireText(legacyProfile, "legacyProfile");
        return new ActivationProfile(scope, profile, forScope(scope).layers);
    }

    public WorldScope scope() { return scope; }
    public String declaredProfile() { return declaredProfile; }
    public Map<PlanningLayer, LayerAvailability> layers() { return layers; }
    public LayerAvailability state(PlanningLayer layer) { return layers.get(Objects.requireNonNull(layer, "layer")); }
    public boolean active(PlanningLayer layer) { return state(layer) == LayerAvailability.ACTIVE; }

    @Override public boolean equals(Object other) {
        return other instanceof ActivationProfile profile && scope == profile.scope
                && declaredProfile.equals(profile.declaredProfile) && layers.equals(profile.layers);
    }

    @Override public int hashCode() { return Objects.hash(scope, declaredProfile, layers); }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + field);
        return value;
    }
}
