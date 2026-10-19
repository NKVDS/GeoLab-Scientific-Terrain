package com.geolab.worldgen;

import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.RegionalAlpinePlanSource;

/** Routing identity only; no live Minecraft level, chunks or engine admission. */
public final class ScientificSpatialPublicationFactoryRoutingTest {
    public static void main(String[] args) throws Exception {
        var factory = new ScientificSpatialPublicationFactory(new SeededV4PlanSource());
        var resolve = ScientificSpatialPublicationFactory.class.getDeclaredMethod("resolve", String.class);
        resolve.setAccessible(true);
        var alpine = NaturalExtensionRegistry.regionalAlpineDefaults();
        var global = NaturalExtensionRegistry.defaults();
        var legacy = ScientificGenerationOptions.defaultOptions();
        Object regional = resolve.invoke(factory, alpine.profile());
        require(regional instanceof RegionalAlpinePlanSource, "regional saved identity routes to regional admission");
        require(((RegionalAlpinePlanSource)regional).options().equals(alpine), "exact saved regional options consumed");
        require(resolve.invoke(factory, alpine.profile()) == regional, "same profile reuses source");
        require(resolve.invoke(factory, global.profile()) instanceof NaturalMetrePlanSource, "old global profile retains global executor");
        require(resolve.invoke(factory, legacy.profile()) instanceof SeededV4PlanSource, "legacy profile retains legacy source");
        final ScientificSpatialPublicationFactory.PlanSource independent = seed -> { throw new AssertionError("Routing must not execute providers"); };
        var registry = new ScientificPlanSourceRegistry(java.util.Map.of(alpine.modelId(), saved -> {
            require(saved.equals(alpine), "registry receives exact saved choices");
            return independent;
        }));
        var pluggable = new ScientificSpatialPublicationFactory(new SeededV4PlanSource(), registry);
        require(resolve.invoke(pluggable, alpine.profile()) == independent, "independent terrain source can register without Alpine inheritance");
        require(independent.regionalSource().isEmpty(), "finite source cannot silently claim infinite regional capability");
        try { registry.resolve(global); throw new AssertionError("Missing provider fell back to Alpine"); }
        catch (IllegalArgumentException expected) { }
        try {
            factory.requireDensityProfile(new ScientificGenerationOptions(3, java.util.Set.of()).profile());
            throw new AssertionError("V3 entered V4 publication");
        } catch (IllegalStateException expected) { }
        System.out.println("ScientificSpatialPublicationFactoryRoutingTest checks=10 pluggable=true gameplay=false");
    }
    private static void require(boolean value,String detail){if(!value)throw new AssertionError(detail);}
}
