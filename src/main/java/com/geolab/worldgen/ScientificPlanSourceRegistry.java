package com.geolab.worldgen;

import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.RegionalAlpinePlanSource;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;

/** Explicit saved-model routing; a new terrain family owns its own plan provider. */
public final class ScientificPlanSourceRegistry {
    private final Map<String, Function<ScientificGenerationOptions, ScientificSpatialPublicationFactory.PlanSource>> sources;

    public ScientificPlanSourceRegistry(Map<String, Function<ScientificGenerationOptions,
            ScientificSpatialPublicationFactory.PlanSource>> sources) {
        var copy = new TreeMap<String, Function<ScientificGenerationOptions, ScientificSpatialPublicationFactory.PlanSource>>();
        Objects.requireNonNull(sources).forEach((id, factory) -> {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Missing saved model ID");
            copy.put(id, Objects.requireNonNull(factory));
        });
        this.sources = Map.copyOf(copy);
    }

    public ScientificSpatialPublicationFactory.PlanSource resolve(ScientificGenerationOptions options) {
        var factory = sources.get(Objects.requireNonNull(options).modelId());
        if (factory == null) throw new IllegalArgumentException("No implemented terrain provider for saved model " + options.modelId());
        return Objects.requireNonNull(factory.apply(options), "terrain provider");
    }

    public static ScientificPlanSourceRegistry builtIns() {
        var factories = new TreeMap<String, Function<ScientificGenerationOptions, ScientificSpatialPublicationFactory.PlanSource>>();
        factories.put("legacy-v4", SeededV4PlanSource::new);
        factories.put(ScientificGenerationOptions.NATURAL_MODEL, NaturalMetrePlanSource::new);
        for (String id : java.util.List.of(ScientificGenerationOptions.REGIONAL_ALPINE_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL, ScientificGenerationOptions.REGIONAL_ALPINE_LAKE_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_MATERIAL_MODEL, ScientificGenerationOptions.REGIONAL_ALPINE_DEDICATED_ROCK_MODEL,
                ScientificGenerationOptions.REGIONAL_ALPINE_REMEDIATION_MODEL)) factories.put(id, RegionalAlpinePlanSource::new);
        return new ScientificPlanSourceRegistry(factories);
    }
}
