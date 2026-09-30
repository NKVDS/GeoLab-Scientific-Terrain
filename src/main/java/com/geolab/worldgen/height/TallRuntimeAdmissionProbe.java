package com.geolab.worldgen.height;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;

/** Exercises effective-stem admission using real decoded resources, without constructing a level. */
public final class TallRuntimeAdmissionProbe {
    private TallRuntimeAdmissionProbe() {}

    public static int run(RegistryAccess registries) {
        Registry<LevelStem> running = registries.lookupOrThrow(Registries.LEVEL_STEM);
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(running);
        LevelStem ordinary = running.getValue(LevelStem.OVERWORLD);
        if (ordinary == null || TallWorldRuntimeGate.hasUnadmittedTallTuple(ordinary))
            throw new IllegalStateException("Admission probe requires an ordinary QA host");
        var presetKey = ResourceKey.create(Registries.WORLD_PRESET,
                Identifier.fromNamespaceAndPath("geolab", "scientific_region_terrain"));
        LevelStem tall = registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(presetKey)
                .value().createWorldDimensions().get(LevelStem.OVERWORLD).orElseThrow();
        ResourceKey<LevelStem> alias = ResourceKey.create(Registries.LEVEL_STEM,
                Identifier.fromNamespaceAndPath("geolab_qa", "renamed_dimension"));
        requireCanonical(tall);
        // Direct holders have no GeoLab registry identity: bounds must still be caught.
        expectDenied(ordinary, LevelStem.OVERWORLD,
                new LevelStem(Holder.direct(tall.type().value()), ordinary.generator()));
        expectDenied(ordinary, LevelStem.OVERWORLD,
                new LevelStem(ordinary.type(), tall.generator()));
        expectDenied(ordinary, alias, tall);
        // The effective registry, not the unused tall resource registry, is the input.
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(running);
        return 4;
    }

    private static void requireCanonical(LevelStem tall) {
        MappedRegistry<LevelStem> effective = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        Registry.register(effective, LevelStem.OVERWORLD, tall);
        TallWorldRuntimeGate.requireNoUnadmittedTallWorld(effective.freeze());
    }

    private static void expectDenied(LevelStem ordinary, ResourceKey<LevelStem> replacedKey, LevelStem tall) {
        MappedRegistry<LevelStem> effective = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        if (!replacedKey.equals(LevelStem.OVERWORLD)) Registry.register(effective, LevelStem.OVERWORLD, ordinary);
        Registry.register(effective, replacedKey, tall);
        effective.freeze();
        boolean rejected = false;
        try {
            TallWorldRuntimeGate.requireNoUnadmittedTallWorld(effective);
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().startsWith("Scientific 8192 world cannot instantiate before H1b admission:"))
                throw expected;
            rejected = true;
        }
        if (!rejected) throw new IllegalStateException("Effective tall stem bypassed runtime admission: " + replacedKey);
    }
}
