package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldAccess;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.core.V6WorldNbt;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;
import net.minecraft.core.Registry;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.WorldData;

/**
 * Exact V6 tall-world identity lifecycle enforcing detached off-thread Pre-Batch/Main-Batch gate warmup,
 * cancellation safety, zero V4/V5 cross-migration, and strict world-reopen verification.
 */
public final class V6WorldLifecycle {
    private V6WorldLifecycle() {}

    public interface Handle {
        Optional<V6ClimateDraftSpec> climateDraft();
        OptionalLong boundSeed();
        Optional<V6WorldIdentity> boundIdentity();
        boolean hasBoundIdentity();
        boolean hasAdmittedAlpineBiome();
        V6WorldIdentity resolveWorldIdentity(long seed);
        V6PipelineEngine prepareDetachedEngine(V6WorldIdentity identity);
        void acceptFreshIdentity(V6WorldIdentity identity, V6PipelineEngine prepared, Runnable commitMetadata);
        void restoreWorldIdentity(V6WorldIdentity identity);
    }

    public static final class Binding implements Handle {
        private final Optional<V6ClimateDraftSpec> climateDraft;
        private final BooleanSupplier biomeCheck;
        private final V6ModuleRegistry registry;
        private volatile V6PipelineEngine activeEngine;
        private volatile boolean worldIdentityBound;

        public Binding(Optional<V6ClimateDraftSpec> climateDraft, BooleanSupplier biomeCheck) {
            this(climateDraft, biomeCheck, V6ModuleRegistry.global());
        }

        public Binding(Optional<V6ClimateDraftSpec> climateDraft, BooleanSupplier biomeCheck, V6ModuleRegistry registry) {
            this.climateDraft = Objects.requireNonNull(climateDraft, "climateDraft");
            this.biomeCheck = Objects.requireNonNull(biomeCheck, "biomeCheck");
            this.registry = Objects.requireNonNull(registry, "registry");
            V6PipelineEngine.ensureBuiltInModulesRegistered(this.registry);
        }

        @Override
        public Optional<V6ClimateDraftSpec> climateDraft() {
            return climateDraft;
        }

        public Optional<V6PipelineEngine> pipelineEngine() {
            return Optional.ofNullable(activeEngine);
        }

        public V6PipelineEngine requireEngine() {
            V6PipelineEngine current = activeEngine;
            if (current == null) {
                throw new IllegalStateException("V6 world identity has not been bound");
            }
            return current;
        }

        @Override
        public OptionalLong boundSeed() {
            V6PipelineEngine current = activeEngine;
            return current == null ? OptionalLong.empty() : OptionalLong.of(current.identity().worldSeed());
        }

        @Override
        public Optional<V6WorldIdentity> boundIdentity() {
            V6PipelineEngine current = activeEngine;
            return (worldIdentityBound && current != null) ? Optional.of(current.identity()) : Optional.empty();
        }

        @Override
        public boolean hasBoundIdentity() {
            return worldIdentityBound && activeEngine != null;
        }

        @Override
        public boolean hasAdmittedAlpineBiome() {
            return biomeCheck.getAsBoolean();
        }

        @Override
        public V6WorldIdentity resolveWorldIdentity(long seed) {
            V6ClimateDraftSpec spec = climateDraft.orElse(V6ClimateDraftSpec.DEFAULT);
            return spec.resolveIdentity(seed, registry);
        }

        @Override
        public V6PipelineEngine prepareDetachedEngine(V6WorldIdentity identity) {
            Objects.requireNonNull(identity, "identity");
            PlanningCancellation.checkpoint();
            V6PipelineEngine prepared = new V6PipelineEngine(identity, registry);
            // Warm and audit origin Pre-Batch tile (PC-01..04) and Main-Batch domain (MC-01..05)
            prepared.projectColumn(0, 0);
            PlanningCancellation.checkpoint();
            return prepared;
        }

        @Override
        public synchronized void acceptFreshIdentity(V6WorldIdentity identity,
                                                     V6PipelineEngine prepared,
                                                     Runnable commitMetadata) {
            Objects.requireNonNull(identity, "identity");
            Objects.requireNonNull(prepared, "prepared");
            Objects.requireNonNull(commitMetadata, "commitMetadata");
            if (worldIdentityBound || activeEngine != null || !identity.equals(prepared.identity())) {
                throw new IllegalStateException("V6 prepared identity requires an unbound generator");
            }
            PlanningCancellation.checkpoint();
            commitMetadata.run();
            this.activeEngine = prepared;
            this.worldIdentityBound = true;
        }

        @Override
        public synchronized void restoreWorldIdentity(V6WorldIdentity identity) {
            Objects.requireNonNull(identity, "identity");
            V6PipelineEngine current = activeEngine;
            if (worldIdentityBound) {
                if (current == null || !identity.equals(current.identity())) {
                    throw new IllegalStateException("V6 saved generator and level identity disagree");
                }
                return;
            }
            if (current != null && current.identity().worldSeed() != identity.worldSeed()) {
                throw new IllegalStateException("V6 generator cannot change world seed");
            }
            V6PipelineEngine prepared = (current != null && identity.equals(current.identity()))
                    ? current
                    : prepareDetachedEngine(identity);
            this.activeEngine = prepared;
            this.worldIdentityBound = true;
        }

        public synchronized void bindForStructureState(long seed) {
            if (activeEngine != null && activeEngine.identity().worldSeed() != seed) {
                throw new IllegalStateException("V6 generator cannot change world seed");
            }
            if (activeEngine == null) {
                activeEngine = new V6PipelineEngine(resolveWorldIdentity(seed), registry);
            }
        }

        public V6ColumnProfile projectColumn(int worldX, int worldZ) {
            return requireEngine().projectColumn(worldX, worldZ);
        }

        public V6ColumnProfile[] projectChunkColumns(int chunkX, int chunkZ) {
            return requireEngine().projectChunkColumns(chunkX, chunkZ);
        }
    }

    public static void attachFresh(V6ChunkGenerator generator, WorldData data, long seed) {
        TallWorldCapabilities caps = V6ProductionAdmission.capabilities();
        prepareFresh(generator, seed, caps).commit(generator, data, seed, caps);
    }

    public static Prepared prepareFresh(V6ChunkGenerator generator, long seed, TallWorldCapabilities capabilities) {
        return prepareFreshHandle(generator, seed, capabilities);
    }

    public static Prepared prepareFreshHandle(Handle generator, long seed, TallWorldCapabilities capabilities) {
        V6WorldIdentity resolved = generator.resolveWorldIdentity(seed);
        return prepareFreshHandle(generator, seed, resolved, capabilities);
    }

    public static Prepared prepareFreshHandle(Handle generator, long seed, V6WorldIdentity identity,
                                              TallWorldCapabilities capabilities) {
        Objects.requireNonNull(generator, "generator");
        Objects.requireNonNull(identity, "identity");
        if (generator.hasBoundIdentity() || generator.boundSeed().isPresent()) {
            throw new IllegalStateException("V6 creation requires an unbound generator");
        }
        if (identity.worldSeed() != seed) {
            throw new IllegalStateException("V6 identity seed differs from requested world seed");
        }
        requireBiome(generator);
        TallWorldAdmission.requireCommit(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET,
                TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET), capabilities, false);
        V6WorldNbt.validateC1ClimateRules(identity);
        V6PipelineEngine engine = generator.prepareDetachedEngine(identity);
        return new Prepared(generator, seed, identity, engine);
    }

    public static final class Prepared {
        private final Handle generator;
        private final long seed;
        private final V6WorldIdentity identity;
        private final V6PipelineEngine engine;

        private Prepared(Handle generator, long seed, V6WorldIdentity identity, V6PipelineEngine engine) {
            this.generator = generator;
            this.seed = seed;
            this.identity = identity;
            this.engine = engine;
        }

        public long seed() { return seed; }
        public V6WorldIdentity identity() { return identity; }

        public void commit(V6ChunkGenerator actualGenerator, WorldData data, long commitSeed,
                           TallWorldCapabilities capabilities) {
            commitHandle(actualGenerator, data, commitSeed, capabilities);
        }

        public void commitHandle(Handle actualGenerator, WorldData data, long commitSeed,
                                 TallWorldCapabilities capabilities) {
            if (actualGenerator != generator || this.seed != commitSeed) {
                throw new IllegalStateException("V6 seed or generator changed during preparation");
            }
            if (!(data instanceof TallWorldIdentityAccess tall) || !(data instanceof V6WorldAccess v6)
                    || tall.geolab$readFromSave() || tall.geolab$tallIdentity().isPresent()
                    || v6.geolab$v6Identity().isPresent()
                    || generator.hasBoundIdentity() || generator.boundSeed().isPresent()) {
                throw new IllegalStateException("V6 creation requires fresh, unidentified, unplanned world data");
            }
            requireBiome(generator);
            TallWorldAdmission.requireCommit(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET,
                    TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET), capabilities, false);
            V6WorldNbt.validateC1ClimateRules(identity);
            generator.acceptFreshIdentity(identity, engine,
                    () -> v6.geolab$commitFreshV6WorldIdentity(identity, capabilities));
        }
    }

    public static void beforeLevels(Registry<LevelStem> dimensions, WorldData data, long seed) {
        var overworld = dimensions.getValue(LevelStem.OVERWORLD);
        boolean hasV6Data = data instanceof V6WorldAccess v6 && v6.geolab$v6Identity().isPresent();
        if (overworld == null || !(overworld.generator() instanceof V6ChunkGenerator generator)) {
            if (hasV6Data) {
                throw new IllegalStateException("V6 identity cannot load with another generator");
            }
            return;
        }
        restoreHandle(generator, data, seed);
    }

    public static void restoreHandle(Handle generator, WorldData data, long seed) {
        restoreHandle(generator, data, seed, V6ModuleRegistry.global());
    }

    public static void restoreHandle(Handle generator, WorldData data, long seed, V6ModuleRegistry registry) {
        if (!(data instanceof TallWorldIdentityAccess tall) || tall.geolab$tallIdentity().isEmpty()
                || !(data instanceof V6WorldAccess v6) || v6.geolab$v6Identity().isEmpty()) {
            throw new IllegalStateException("V6 generator requires its independent saved creation identity");
        }
        requireBiome(generator);
        V6WorldIdentity saved = v6.geolab$v6Identity().orElseThrow();
        if (saved.worldSeed() != seed) {
            throw new IllegalStateException("V6 saved seed differs from world seed");
        }
        V6PipelineEngine.ensureBuiltInModulesRegistered(registry);
        String expectedManifest = registry.manifestHashForScope(
                saved.scopeMode() == V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM,
                saved.designatedSystemId());
        if (!expectedManifest.equals(saved.moduleManifestHash())) {
            throw new IllegalStateException("V6 saved module manifest differs from active module contract; no silent migration");
        }
        V6WorldNbt.validateC1ClimateRules(saved);
        if (tall.geolab$readFromSave()) {
            generator.restoreWorldIdentity(saved);
        }
        if (!matchesHandle(data, generator)) {
            throw new IllegalStateException("V6 generator, world seed, and saved identity disagree");
        }
    }

    public static boolean matches(WorldData data, V6ChunkGenerator generator) {
        return matchesHandle(data, generator);
    }

    public static boolean matchesHandle(WorldData data, Handle generator) {
        if (!(data instanceof V6WorldAccess access) || generator == null) return false;
        if (!generator.hasBoundIdentity() || generator.boundIdentity().isEmpty()) return false;
        if (access.geolab$v6Identity().isEmpty()) return false;
        return access.geolab$v6Identity().orElseThrow().equals(generator.boundIdentity().orElseThrow());
    }

    private static void requireBiome(Handle generator) {
        if (!generator.hasAdmittedAlpineBiome()) {
            throw new IllegalStateException("V6 requires its reviewed static alpine bare-rock biome");
        }
    }
}
