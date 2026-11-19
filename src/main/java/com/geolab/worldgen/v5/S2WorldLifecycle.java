package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Objects;
import net.minecraft.core.Registry;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.WorldData;

/** Exact S2 tall-world identity lifecycle; no V4 planning migration or seed drift. */
public final class S2WorldLifecycle {
    private S2WorldLifecycle() {}

    public static String generationIdentity(String model) {
        return S2WorldNbt.generationIdentity(model);
    }

    public static void attachFresh(S2SeededAlpineChunkGenerator generator, WorldData data, long seed) {
        prepareFresh(generator, seed, V5S1ProductionAdmission.capabilities())
                .commit(generator, data, seed, V5S1ProductionAdmission.capabilities());
    }

    /** Detached work only: cancellation or changed UI settings cannot stamp generator or world data. */
    public static Prepared prepareFresh(S2SeededAlpineChunkGenerator generator, long seed,
                                        TallWorldCapabilities capabilities) {
        return prepareFreshHandle(generator, seed, capabilities);
    }

    public static Prepared prepareFresh(S2SeededAlpineChunkGenerator generator, long seed,
                                        S2WorldNbt.Identity identity,
                                        TallWorldCapabilities capabilities) {
        return prepareFreshHandle(generator, seed, identity, capabilities);
    }

    static Prepared prepareFreshHandle(S2SeededPipeline.Handle generator, long seed,
                                       TallWorldCapabilities capabilities) {
        S2WorldNbt.Identity resolved = generator.resolveWorldIdentity(seed);
        return prepareFreshHandle(generator, seed, resolved, capabilities);
    }

    static Prepared prepareFreshHandle(S2SeededPipeline.Handle generator, long seed,
                                       S2WorldNbt.Identity identity,
                                       TallWorldCapabilities capabilities) {
        Objects.requireNonNull(generator, "generator");
        Objects.requireNonNull(identity, "identity");
        if (generator.hasBoundIdentity() || generator.boundSeed().isPresent())
            throw new IllegalStateException("S2 creation requires an unbound generator");
        requireBiome(generator);
        TallWorldAdmission.requireCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET), capabilities, false);
        validateC1(identity);
        var sampler = generator.prepareDetachedSampler(identity);
        return new Prepared(generator, seed, generator.modelVersion(),
                generationIdentity(generator.modelVersion()), identity, sampler);
    }

    public static void validateC1(S2WorldNbt.Identity id) {
        Objects.requireNonNull(id, "identity");
        if ("B".equalsIgnoreCase(id.climateThermalCode())
                && ("Im-A".equalsIgnoreCase(id.moistureClass()) || "Im-B".equalsIgnoreCase(id.moistureClass())))
            throw new IllegalStateException("C1 violation: Arid B cannot have Im-A or Im-B moisture");
        if ("Do".equalsIgnoreCase(id.climateThermalCode())
                && ("Im-D_E".equalsIgnoreCase(id.moistureClass()) || "Im-D/E".equalsIgnoreCase(id.moistureClass())))
            throw new IllegalStateException("C1 violation: Oceanic Do cannot have arid Im-D_E moisture");
        if ("A".equalsIgnoreCase(id.climateThermalCode()) && "s".equalsIgnoreCase(id.seasonCode()))
            throw new IllegalStateException("C1 violation: Tropical A cannot have summer-dry s seasonality");
        if (id.poleDistanceMetres() != 90_000)
            throw new IllegalStateException("C1 violation: poleDistanceMetres must be 90,000");
    }

    public static final class Prepared {
        private final S2SeededPipeline.Handle generator;
        private final long seed;
        private final String model;
        private final String generationIdentity;
        private final S2WorldNbt.Identity identity;
        private final S2SeededPipeline.Pipeline sampler;

        private Prepared(S2SeededPipeline.Handle generator, long seed, String model,
                         String generationIdentity, S2WorldNbt.Identity identity,
                         S2SeededPipeline.Pipeline sampler) {
            this.generator = generator;
            this.seed = seed;
            this.model = model;
            this.generationIdentity = generationIdentity;
            this.identity = identity;
            this.sampler = sampler;
        }

        public long seed() { return seed; }

        public String model() { return model; }

        public String generationIdentity() { return generationIdentity; }

        public S2WorldNbt.Identity identity() { return identity; }

        public void commit(S2SeededAlpineChunkGenerator actualGenerator, WorldData data, long commitSeed,
                           TallWorldCapabilities capabilities) {
            commitHandle(actualGenerator, data, commitSeed, capabilities);
        }

        void commitHandle(S2SeededPipeline.Handle actualGenerator, WorldData data, long commitSeed,
                          TallWorldCapabilities capabilities) {
            if (actualGenerator != generator || this.seed != commitSeed
                    || !this.model.equals(actualGenerator.modelVersion()))
                throw new IllegalStateException("S2 seed, model, or generator changed during preparation");
            if (!(data instanceof TallWorldIdentityAccess tall) || !(data instanceof S2WorldAccess s2)
                    || tall.geolab$readFromSave() || tall.geolab$tallIdentity().isPresent()
                    || s2.geolab$s2Seed().isPresent() || s2.geolab$s2Model().isPresent()
                    || s2.geolab$s2GenerationIdentity().isPresent()
                    || generator.hasBoundIdentity() || generator.boundSeed().isPresent()
                    || (data instanceof ScientificPlanningAccess old
                        && old.geolab$scientificPlanningLifecycle().isPresent())
                    || (data instanceof V5S1WorldAccess v5 && v5.geolab$v5Scene().isPresent()))
                throw new IllegalStateException("S2 creation requires fresh, unidentified, unplanned world data");
            requireBiome(generator);
            TallWorldAdmission.requireCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                    TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET), capabilities, false);
            validateC1(identity);
            generator.acceptFreshIdentity(seed, sampler, () -> {
                if (java.lang.reflect.Proxy.isProxyClass(s2.getClass())) {
                    s2.geolab$commitFreshS2World(seed, model, generationIdentity, capabilities);
                } else {
                    s2.geolab$commitFreshS2WorldIdentity(identity, capabilities);
                }
            });
        }
    }

    /** Called before ServerLevel construction, including separate-JVM reopen. */
    public static void beforeLevels(Registry<LevelStem> dimensions, WorldData data, long seed) {
        var overworld = dimensions.getValue(LevelStem.OVERWORLD);
        boolean hasS2Data = data instanceof S2WorldAccess s2 && (s2.geolab$s2Seed().isPresent()
                || s2.geolab$s2Model().isPresent() || s2.geolab$s2GenerationIdentity().isPresent());
        if (overworld == null || !(overworld.generator() instanceof S2SeededAlpineChunkGenerator generator)) {
            if (hasS2Data) throw new IllegalStateException("S2 identity cannot load with another generator");
            return;
        }
        restoreHandle(generator, data, seed);
    }

    static void restoreHandle(S2SeededPipeline.Handle generator, WorldData data, long seed) {
        if (!(data instanceof TallWorldIdentityAccess tall) || tall.geolab$tallIdentity().isEmpty()
                || !(data instanceof S2WorldAccess s2) || s2.geolab$s2Seed().isEmpty()
                || s2.geolab$s2Model().isEmpty() || s2.geolab$s2GenerationIdentity().isEmpty()
                || (data instanceof ScientificPlanningAccess old
                    && old.geolab$scientificPlanningLifecycle().isPresent())
                || (data instanceof V5S1WorldAccess v5 && v5.geolab$v5Scene().isPresent()))
            throw new IllegalStateException("S2 generator requires its independent saved creation identity");
        requireBiome(generator);
        if (!s2.geolab$s2Model().orElseThrow().equals(generator.modelVersion())
                || !s2.geolab$s2GenerationIdentity().orElseThrow().equals(generationIdentity(generator.modelVersion())))
            throw new IllegalStateException("S2 saved generation mode/version differs from generator; no migration");
        if (s2.geolab$s2Seed().orElseThrow() != seed)
            throw new IllegalStateException("S2 saved seed differs from world seed");
        if (tall.geolab$readFromSave()) {
            var savedIdentity = java.lang.reflect.Proxy.isProxyClass(s2.getClass())
                    ? java.util.Optional.<S2WorldNbt.Identity>empty()
                    : s2.geolab$s2Identity();
            if (savedIdentity.isPresent()) {
                generator.restoreWorldIdentity(savedIdentity.get());
            } else {
                generator.restoreWorldIdentity(seed);
            }
        }
        if (!matchesHandle(data, generator))
            throw new IllegalStateException("S2 generator, world seed, and saved identity disagree");
    }

    public static boolean matches(WorldData data, S2SeededAlpineChunkGenerator generator) {
        return matchesHandle(data, generator);
    }

    static boolean matchesHandle(WorldData data, S2SeededPipeline.Handle generator) {
        if (!(data instanceof S2WorldAccess access) || generator == null) return false;
        if (!generator.hasBoundIdentity() || generator.boundSeed().isEmpty()) return false;
        if (access.geolab$s2Seed().isEmpty() || access.geolab$s2Model().isEmpty()
                || access.geolab$s2GenerationIdentity().isEmpty()) return false;
        return access.geolab$s2Seed().orElseThrow() == generator.boundSeed().orElseThrow()
                && access.geolab$s2Model().orElseThrow().equals(generator.modelVersion())
                && access.geolab$s2GenerationIdentity().orElseThrow()
                        .equals(generationIdentity(generator.modelVersion()));
    }

    private static void requireBiome(S2SeededPipeline.Handle generator) {
        if (!generator.hasAdmittedAlpineBiome())
            throw new IllegalStateException("S2 requires its reviewed static alpine bare-rock biome");
    }
}
