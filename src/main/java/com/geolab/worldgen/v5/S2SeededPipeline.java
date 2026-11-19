package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.dag.ColumnHorizons;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.BooleanSupplier;

/**
 * Pure-Java S2 seeded alpine pipeline, bounds, and identity binding state.
 *
 * <p>V5 Wave-1 upgrades default {@link #MODEL} to {@link S2MacroPatchEngine#VERSION}
 * ({@code "s2-layered-field-dag-v16"}) while preserving 100% compatibility with archived
 * historical models {@code v1..v15} for regression verification.</p>
 */
public final class S2SeededPipeline {
    public static final String MODEL = S2MacroPatchEngine.VERSION;
    public static final int MIN_Y = TallWorldSpec.MIN_Y;
    public static final int HEIGHT = TallWorldSpec.HEIGHT;
    public static final int SEA_LEVEL = -1024;

    private S2SeededPipeline() {}

    public static boolean isSupportedModel(String model) {
        return S2MacroPatchEngine.VERSION.equals(model)
                || S2MaterialAwareRunoffHistory.VERSION.equals(model)
                || S2PostRunoffSlabHistory.VERSION.equals(model)
                || S2RunoffTalusRedistribution.VERSION.equals(model)
                || S2DistributedRunoff.VERSION.equals(model)
                || S2BedrockRunoffHistory.VERSION.equals(model)
                || S2InheritedRockMass.VERSION.equals(model)
                || S2TalusRedistribution.VERSION.equals(model)
                || S2DrySlabHistory.VERSION.equals(model)
                || S2AlpineSnowHistory.VERSION.equals(model)
                || S2RunoffHistory.VERSION.equals(model)
                || S2RockfallHistory.VERSION.equals(model)
                || S2HillslopeHistory.REFINED_VERSION.equals(model)
                || S2HillslopeHistory.VERSION.equals(model)
                || S2WeatheringHistory.VERSION.equals(model)
                || S2InheritedRelief.VERSION.equals(model)
                || S2SeededAlpineRegion.VERSION.equals(model);
    }

    public record Projection(int rockTop, int groundTop, int snowBlocks, int snowLayers) {
        public int top() {
            return groundTop + snowBlocks + (snowLayers == 0 ? 0 : 1);
        }
    }

    public record Pipeline(
            long seed,
            String model,
            S2WorldNbt.Identity worldIdentity,
            S2MacroPatchEngine macroPatchEngine,
            S2InheritedRelief inheritedRelief,
            S2HillslopeHistory hillslope,
            S2RockfallHistory rockfall,
            S2RunoffHistory runoff,
            S2AlpineSnowHistory snow
    ) {
        public boolean isMacroPatchDag() {
            return macroPatchEngine != null;
        }
    }

    public interface Handle {
        String modelVersion();
        OptionalLong boundSeed();
        boolean hasBoundIdentity();
        boolean hasAdmittedAlpineBiome();
        Pipeline prepareDetachedSampler(long seed);
        void acceptFreshIdentity(long seed, Pipeline prepared, Runnable commitMetadata);
        void restoreWorldIdentity(long seed);

        default S2WorldNbt.Identity resolveWorldIdentity(long seed) {
            String m = modelVersion();
            return S2WorldNbt.prepare(seed, m, S2WorldNbt.generationIdentity(m));
        }

        default Pipeline prepareDetachedSampler(S2WorldNbt.Identity identity) {
            return prepareDetachedSampler(identity.seed());
        }

        default void restoreWorldIdentity(S2WorldNbt.Identity identity) {
            restoreWorldIdentity(identity.seed());
        }
    }

    static Pipeline build(long seed, String model) {
        if (!isSupportedModel(model)) throw new IllegalArgumentException("Unsupported S2 model: " + model);
        S2WorldNbt.Identity defaultIdentity = S2WorldNbt.prepare(seed, model, S2WorldNbt.generationIdentity(model));
        return build(defaultIdentity);
    }

    static Pipeline build(S2WorldNbt.Identity identity) {
        Objects.requireNonNull(identity, "identity");
        long seed = identity.seed();
        String model = identity.model();
        if (!isSupportedModel(model)) throw new IllegalArgumentException("Unsupported S2 model: " + model);

        if (S2MacroPatchEngine.VERSION.equals(model)) {
            S2MacroPatchEngine engine = new S2MacroPatchEngine(seed, identity);
            return new Pipeline(seed, model, identity, engine, engine.inheritedRelief(), null, null, null, null);
        }

        // Archived legacy models v1..v15
        var inheritedRelief = new S2InheritedRelief(seed);
        var hillslope = S2HillslopeHistory.REFINED_VERSION.equals(model)
                ? S2HillslopeHistory.refined(inheritedRelief)
                : new S2HillslopeHistory(inheritedRelief);
        var rockfall = S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model)
                || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model)
                || S2AlpineSnowHistory.VERSION.equals(model) || S2RunoffHistory.VERSION.equals(model)
                || S2RockfallHistory.VERSION.equals(model)
                ? new S2RockfallHistory(inheritedRelief) : null;
        var runoff = S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model)
                || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model)
                || S2AlpineSnowHistory.VERSION.equals(model) || S2RunoffHistory.VERSION.equals(model)
                ? new S2RunoffHistory(rockfall) : null;
        S2AlpineSnowHistory snow;
        if (S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model)
                || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model)) {
            var materials = (S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                    || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                    || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model))
                    ? new S2InheritedRockMass(seed) : null;
            var slab = new S2DrySlabHistory(inheritedRelief, runoff, materials);
            if (S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                    || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                    || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model)
                    || S2TalusRedistribution.VERSION.equals(model)) {
                var talus = new S2TalusRedistribution(slab);
                if (S2MaterialAwareRunoffHistory.VERSION.equals(model)) {
                    var incision = new S2MaterialAwareRunoffHistory(talus, inheritedRelief, materials);
                    snow = new S2AlpineSnowHistory(seed, incision::sampleSupport);
                } else if (S2PostRunoffSlabHistory.VERSION.equals(model)) {
                    var candidate = new S2PostRunoffSlabHistory(talus, inheritedRelief, materials);
                    snow = new S2AlpineSnowHistory(seed, candidate::sampleSupport);
                } else if (S2RunoffTalusRedistribution.VERSION.equals(model)
                        || S2DistributedRunoff.VERSION.equals(model)
                        || S2BedrockRunoffHistory.VERSION.equals(model)) {
                    var incision = new S2BedrockRunoffHistory(talus, inheritedRelief, materials,
                            S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model),
                            S2RunoffTalusRedistribution.VERSION.equals(model));
                    snow = new S2AlpineSnowHistory(seed, incision::sampleSupport);
                } else {
                    snow = new S2AlpineSnowHistory(seed, talus::sampleSupport);
                }
            } else {
                snow = new S2AlpineSnowHistory(seed, slab::sampleSupport);
            }
        } else {
            snow = S2AlpineSnowHistory.VERSION.equals(model) ? new S2AlpineSnowHistory(seed, runoff) : null;
        }
        return new Pipeline(seed, model, identity, null, inheritedRelief, hillslope, rockfall, runoff, snow);
    }

    static Projection project(Pipeline current, int x, int z) {
        if (current.isMacroPatchDag()) {
            return current.macroPatchEngine().projectColumn(x, z).toLegacyProjection();
        }
        String model = current.model();
        long seed = current.seed();
        Projection column;
        if (S2MaterialAwareRunoffHistory.VERSION.equals(model) || S2PostRunoffSlabHistory.VERSION.equals(model)
                || S2RunoffTalusRedistribution.VERSION.equals(model) || S2DistributedRunoff.VERSION.equals(model)
                || S2BedrockRunoffHistory.VERSION.equals(model) || S2InheritedRockMass.VERSION.equals(model)
                || S2TalusRedistribution.VERSION.equals(model) || S2DrySlabHistory.VERSION.equals(model)
                || S2AlpineSnowHistory.VERSION.equals(model)) {
            var sampled = current.snow().sample(x, z);
            column = new Projection(sampled.terrain().rockTop(), sampled.terrain().surfaceTop(),
                    sampled.snowBlocks(), sampled.snowLayers());
        } else if (S2RunoffHistory.VERSION.equals(model)) {
            var sampled = current.runoff().sample(x, z);
            column = new Projection(sampled.rockTop(), sampled.surfaceTop(), 0, 0);
        } else if (S2RockfallHistory.VERSION.equals(model)) {
            var sampled = current.rockfall().sample(x, z);
            column = new Projection(sampled.rockTop(), sampled.surfaceTop(), 0, 0);
        } else if (S2HillslopeHistory.REFINED_VERSION.equals(model) || S2HillslopeHistory.VERSION.equals(model)) {
            var sampled = current.hillslope().sample(x, z);
            column = new Projection(sampled.rockTop(), sampled.surfaceTop(), 0, 0);
        } else if (S2WeatheringHistory.VERSION.equals(model)) {
            var sampled = S2WeatheringHistory.sample(current.inheritedRelief(), x, z);
            column = new Projection(sampled.rockTop(), sampled.surfaceTop(), 0, 0);
        } else {
            int top = S2InheritedRelief.VERSION.equals(model)
                    ? current.inheritedRelief().surfaceY(x, z)
                    : S2SeededAlpineRegion.sampleHeight(seed, x, z);
            column = new Projection(top, top, 0, 0);
        }
        S2Checks.requireC1Column(column.rockTop(), column.groundTop(), column.snowBlocks(), column.snowLayers());
        return column;
    }

    public static final class Binding implements Handle {
        private final String model;
        private final Optional<S2ClimateDraftSpec> climateDraft;
        private final BooleanSupplier biomeCheck;
        private volatile Pipeline activePipeline;
        private volatile boolean worldIdentityBound;

        public Binding(String model, BooleanSupplier biomeCheck) {
            this(model, Optional.empty(), biomeCheck);
        }

        public Binding(String model, Optional<S2ClimateDraftSpec> climateDraft, BooleanSupplier biomeCheck) {
            if (!isSupportedModel(model)) throw new IllegalArgumentException("Unsupported S2 model: " + model);
            this.model = model;
            this.climateDraft = Objects.requireNonNull(climateDraft, "climateDraft");
            this.biomeCheck = Objects.requireNonNull(biomeCheck, "biomeCheck");
        }

        @Override public String modelVersion() { return model; }

        public Optional<S2ClimateDraftSpec> climateDraft() { return climateDraft; }

        public Optional<S2MacroPatchEngine> macroPatchEngine() {
            Pipeline current = activePipeline;
            return current == null ? Optional.empty() : Optional.ofNullable(current.macroPatchEngine());
        }

        @Override public OptionalLong boundSeed() {
            Pipeline current = activePipeline;
            return current == null ? OptionalLong.empty() : OptionalLong.of(current.seed());
        }

        @Override public boolean hasBoundIdentity() {
            return worldIdentityBound && activePipeline != null;
        }

        @Override public boolean hasAdmittedAlpineBiome() {
            return biomeCheck.getAsBoolean();
        }

        @Override public S2WorldNbt.Identity resolveWorldIdentity(long seed) {
            return climateDraft.map(draft -> draft.resolveIdentity(seed, model))
                    .orElseGet(() -> S2WorldNbt.prepare(seed, model, S2WorldNbt.generationIdentity(model)));
        }

        @Override public Pipeline prepareDetachedSampler(long seed) {
            return prepareDetachedSampler(resolveWorldIdentity(seed));
        }

        @Override public Pipeline prepareDetachedSampler(S2WorldNbt.Identity identity) {
            PlanningCancellation.checkpoint();
            Pipeline prepared = build(identity);
            project(prepared, 0, 0);
            PlanningCancellation.checkpoint();
            return prepared;
        }

        @Override public synchronized void acceptFreshIdentity(long seed, Pipeline prepared, Runnable commitMetadata) {
            Objects.requireNonNull(prepared, "prepared");
            Objects.requireNonNull(commitMetadata, "commitMetadata");
            if (worldIdentityBound || activePipeline != null || prepared.seed() != seed || !model.equals(prepared.model()))
                throw new IllegalStateException("S2 prepared identity requires an unbound generator");
            PlanningCancellation.checkpoint();
            // Metadata validates and commits before binding this generator; failure leaves it unbound.
            commitMetadata.run();
            this.activePipeline = prepared;
            this.worldIdentityBound = true;
        }

        @Override public synchronized void restoreWorldIdentity(long seed) {
            restoreWorldIdentity(resolveWorldIdentity(seed));
        }

        @Override public synchronized void restoreWorldIdentity(S2WorldNbt.Identity identity) {
            Objects.requireNonNull(identity, "identity");
            long seed = identity.seed();
            Pipeline current = activePipeline;
            if (worldIdentityBound) {
                if (current == null || current.seed() != seed)
                    throw new IllegalStateException("S2 saved generator and level identity disagree");
                return;
            }
            if (current != null && current.seed() != seed)
                throw new IllegalStateException("S2 generator cannot change world seed");
            Pipeline prepared = (current != null && identity.equals(current.worldIdentity()))
                    ? current
                    : prepareDetachedSampler(identity);
            project(prepared, 0, 0);
            this.activePipeline = prepared;
            this.worldIdentityBound = true;
        }

        public synchronized void bindForStructureState(long seed) {
            if (activePipeline != null && activePipeline.seed() != seed)
                throw new IllegalStateException("S2 generator cannot change world seed");
            if (activePipeline == null) {
                activePipeline = build(resolveWorldIdentity(seed));
            }
        }

        public Projection projectColumn(int x, int z) {
            Pipeline current = activePipeline;
            if (current == null) throw new IllegalStateException("S2 world seed has not been bound");
            return project(current, x, z);
        }

        public ColumnHorizons projectHorizonColumn(int x, int z) {
            Pipeline current = activePipeline;
            if (current == null) throw new IllegalStateException("S2 world seed has not been bound");
            if (!current.isMacroPatchDag()) {
                throw new IllegalStateException("Horizon projection requires V5 MacroPatch DAG model");
            }
            return current.macroPatchEngine().projectColumn(x, z);
        }

        public ColumnHorizons[] projectChunkHorizonColumns(int chunkX, int chunkZ) {
            Pipeline current = activePipeline;
            if (current == null) throw new IllegalStateException("S2 world seed has not been bound");
            if (!current.isMacroPatchDag()) {
                throw new IllegalStateException("Horizon chunk projection requires V5 MacroPatch DAG model");
            }
            return current.macroPatchEngine().projectChunkColumns(chunkX, chunkZ);
        }

        public boolean isMacroPatchDag() {
            Pipeline current = activePipeline;
            if (current != null) return current.isMacroPatchDag();
            return S2MacroPatchEngine.VERSION.equals(model);
        }
    }
}
