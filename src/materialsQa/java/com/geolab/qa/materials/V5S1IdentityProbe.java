package com.geolab.qa.materials;

import com.geolab.worldgen.height.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.*;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.PrimaryLevelData;

/** Actual transformed PrimaryLevelData and registry codecs; only disposable data objects. */
public final class V5S1IdentityProbe {
    private final MinecraftServer host;
    private final V5S1ChunkGenerator active;
    private int checks;

    private V5S1IdentityProbe(MinecraftServer host, V5S1ChunkGenerator active) {
        this.host = host;
        this.active = active;
    }

    public static int run(MinecraftServer host, V5S1ChunkGenerator active) {
        var probe = new V5S1IdentityProbe(host, active);
        probe.verify();
        return probe.checks;
    }

    private void verify() {
        long seed = active.requireScene().request().seed();
        var capabilities = V5S1ProductionAdmission.capabilities();
        var candidate = generator();
        rejected(candidate::requireScene, "unprepared generator");
        rejected(() -> V5S1WorldLifecycle.prepareFresh(candidate, seed, TallWorldCapabilities.contractOnly()),
                "incomplete tall engine");
        rejected(() -> PlanningCancellation.run(() -> true,
                () -> V5S1WorldLifecycle.prepareFresh(candidate, seed, capabilities)), "cancelled preparation");
        check(!candidate.isPrepared(), "cancel leaves generator detached");
        var prepared = V5S1WorldLifecycle.prepareFresh(candidate, seed, capabilities);
        check(!candidate.isPrepared(), "background preparation does not mutate generator");
        var data = fresh();
        rejected(() -> prepared.commit(candidate, data, seed + 1, capabilities), "changed world seed");
        rejected(() -> prepared.commit(generator(), data, seed, capabilities), "replaced UI generator");
        rejected(() -> prepared.commit(candidate, data, seed, TallWorldCapabilities.contractOnly()), "revoked admission");
        check(((TallWorldIdentityAccess) data).geolab$tallIdentity().isEmpty()
                && ((V5S1WorldAccess) data).geolab$v5Scene().isEmpty() && !candidate.isPrepared(),
                "refused commits leave no partial identity");
        prepared.commit(candidate, data, seed, capabilities);
        check(V5S1WorldLifecycle.matches(data, candidate), "fresh committed identity matches");
        rejected(() -> prepared.commit(candidate, data, seed, capabilities), "duplicate commit");
        rejected(() -> ((ScientificPlanningAccess) data).geolab$setScientificPlanningLifecycle(
                ScientificPlanningLifecycle.planning("v4/recipe", "pending/approval")), "V4 planning on V5");

        CompoundTag tag = data.createTag(null);
        check(V5S1WorldNbt.read(tag).orElseThrow().fingerprint().equals(candidate.requireScene().fingerprint()),
                "actual save hook writes V5 recipe");
        var loaded = parse(tag);
        V5S1ChunkGenerator savedGenerator = new V5S1ChunkGenerator(active.getBiomeSource(), active.modelVersion(),
                Optional.of(seed), Optional.of(active.requireScene().fingerprint()));
        V5S1WorldLifecycle.beforeLevels(dimensions(savedGenerator), loaded, seed);
        check(savedGenerator.isPrepared() && V5S1WorldLifecycle.matches(loaded, savedGenerator), "saved restore");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(savedGenerator), loaded, seed + 1), "saved seed mismatch");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), loaded, seed), "missing codec identity");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), fresh(), seed), "missing level identity");
        rejected(() -> V5S1WorldLifecycle.prepareFresh(savedGenerator, seed, capabilities), "recreate saved generator");

        CompoundTag noTall = tag.copy(); noTall.remove(TallWorldIdentityNbt.KEY);
        rejected(() -> parse(noTall), "V5 without tall envelope");
        CompoundTag wrongType = tag.copy(); wrongType.putString(V5S1WorldNbt.KEY, "invalid");
        rejected(() -> parse(wrongType), "wrong NBT type");
        CompoundTag corrupt = tag.copy(); corrupt.putByteArray(V5S1WorldNbt.KEY, new byte[]{1, 2, 3});
        rejected(() -> parse(corrupt), "corrupt recipe");
        CompoundTag orphan = tag.copy(); orphan.remove(V5S1WorldNbt.KEY);
        rejected(() -> parse(orphan), "generation identity without scene");
        CompoundTag absent = orphan.copy(); absent.remove(V5S1WorldNbt.GENERATION_KEY);
        var missing = parse(absent);
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), missing, seed), "missing V5 recipe");
        CompoundTag collision = tag.copy();
        ScientificPlanningLifecycleNbt.write(collision, TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.planning("v4/recipe", "pending/approval"));
        rejected(() -> parse(collision), "saved V4/V5 collision");

        var ordinary = host.registryAccess().lookupOrThrow(Registries.WORLD_PRESET)
                .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value()
                .createWorldDimensions().get(LevelStem.OVERWORLD).orElseThrow();
        V5S1WorldLifecycle.beforeLevels(dimensions(ordinary), fresh(), seed);
        check(true, "ordinary world unchanged");
        rejected(() -> TallWorldRuntimeGate.requireNoUnadmittedTallWorld(
                dimensions(new LevelStem(ordinary.type(), candidate))), "V5 hidden behind ordinary dimension bounds");
        var extra = new MappedRegistry<LevelStem>(Registries.LEVEL_STEM, Lifecycle.stable());
        Registry.register(extra, LevelStem.OVERWORLD, ordinary);
        Registry.register(extra, net.minecraft.resources.ResourceKey.create(Registries.LEVEL_STEM,
                net.minecraft.resources.Identifier.parse("geolab_qa:extra")),
                new LevelStem(ordinary.type(), candidate));
        extra.freeze();
        rejected(() -> TallWorldRuntimeGate.requireNoUnadmittedTallWorld(extra), "V5 in extra ordinary dimension");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(ordinary), loaded, seed), "V5 cannot become ordinary");
        var wrongBiome = new V5S1ChunkGenerator(ordinary.generator().getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.empty(), Optional.empty());
        rejected(() -> V5S1WorldLifecycle.prepareFresh(wrongBiome, seed, capabilities), "wrong biome source");

        var ops = RegistryOps.create(NbtOps.INSTANCE, host.registryAccess());
        var encoded = V5S1ChunkGenerator.CODEC.codec().encodeStart(ops, candidate).getOrThrow();
        var decoded = V5S1ChunkGenerator.CODEC.codec().parse(ops, encoded).getOrThrow();
        decoded.restore(active.requireScene(), seed);
        check(decoded.requireScene().fingerprint().equals(active.requireScene().fingerprint()), "registry codec round trip");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "unsupported", Optional.empty(), Optional.empty()),
                "wrong model version");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "v5-s1-cover-limited-regolith-history-v6",
                Optional.empty(), Optional.empty()), "pre-gravity v6 cannot be silently migrated");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "v5-s1-conservative-pl-history-v1",
                Optional.empty(), Optional.empty()), "obsolete v1 model version");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "v5-s1-conservative-pl-history-v2",
                Optional.empty(), Optional.empty()), "obsolete snow-free v2 model version");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "v5-s1-conservative-pl-snow-history-v3",
                Optional.empty(), Optional.empty()), "obsolete pre-lithology v3 model version");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), "v5-s1-conservative-pl-lithology-snow-history-v4",
                Optional.empty(), Optional.empty()), "obsolete uncoupled v4 model version");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.of(seed), Optional.empty()), "unpaired codec identity");
        rejected(() -> new V5S1ChunkGenerator(active.getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.of(seed), Optional.of("invalid")), "malformed history");
        var mismatch = new V5S1ChunkGenerator(active.getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.of(seed), Optional.of("0".repeat(64)));
        rejected(() -> mismatch.restore(active.requireScene(), seed), "mismatched encoded history");
        var swapped = new V5S1PlayableChunkGenerator(active.getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.of(seed), Optional.of(active.requireScene().fingerprint()));
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(swapped), parse(tag), seed),
                "finite save cannot become playable");
        CompoundTag legacy = tag.copy(); legacy.remove(V5S1WorldNbt.GENERATION_KEY);
        V5S1ChunkGenerator legacyFinite = new V5S1ChunkGenerator(active.getBiomeSource(), active.modelVersion(),
                Optional.of(seed), Optional.of(active.requireScene().fingerprint()));
        if (V5S1SceneGenerator.MODEL_VERSION.equals(active.modelVersion())) {
            V5S1WorldLifecycle.beforeLevels(dimensions(legacyFinite), parse(legacy), seed);
            check(legacyFinite.isPrepared(), "legacy finite fixture remains compatible");
        } else {
            rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(legacyFinite), parse(legacy), seed),
                    "F07 legacy finite fixture requires its explicit generation identity");
        }
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(swapped), parse(legacy), seed),
                "legacy finite identity cannot admit playable");

        var playable = new V5S1PlayableChunkGenerator(active.getBiomeSource(), V5S1SceneGenerator.MODEL_VERSION,
                Optional.empty(), Optional.empty());
        var playableData = fresh();
        V5S1WorldLifecycle.prepareFresh(playable, seed, capabilities).commit(playable, playableData, seed, capabilities);
        CompoundTag playableTag = playableData.createTag(null);
        check(V5S1WorldNbt.readGenerationIdentity(playableTag).orElseThrow().equals(playable.generationIdentity()),
                "actual save hook writes playable identity");
        var dispatch = net.minecraft.world.level.chunk.ChunkGenerator.CODEC;
        CompoundTag playableEncoded = (CompoundTag) dispatch.encodeStart(ops, playable).getOrThrow();
        var playableDecoded = (V5S1PlayableChunkGenerator) dispatch.parse(ops, playableEncoded).getOrThrow();
        var playableLoaded = parse(playableTag);
        V5S1WorldLifecycle.beforeLevels(dimensions(playableDecoded), playableLoaded, seed);
        check(V5S1WorldLifecycle.matches(playableLoaded, playableDecoded), "playable dispatch codec and level restore");
        check(playableDecoded.column(512, 0).equals(playable.column(512, 0)), "outer column survives codec restore");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(legacyFinite), parse(playableTag), seed),
                "playable save cannot become finite");

        var finitePlayable = new V5S1PlayableChunkGenerator(active.getBiomeSource(),
                V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION, Optional.empty(), Optional.empty());
        var finiteData = fresh();
        V5S1WorldLifecycle.prepareFresh(finitePlayable, seed, capabilities)
                .commit(finitePlayable, finiteData, seed, capabilities);
        CompoundTag finiteTag = finiteData.createTag(null);
        check(V5S1WorldNbt.readGenerationIdentity(finiteTag).orElseThrow()
                        .equals(V5S1PlayableChunkGenerator.FINITE_BEDROCK_GENERATION_IDENTITY),
                "actual save hook writes the independent F07 playable identity");
        CompoundTag finiteEncoded = (CompoundTag) dispatch.encodeStart(ops, finitePlayable).getOrThrow();
        var finiteDecodedPlayable = (V5S1PlayableChunkGenerator) dispatch.parse(ops, finiteEncoded).getOrThrow();
        var finiteLoaded = parse(finiteTag);
        V5S1WorldLifecycle.beforeLevels(dimensions(finiteDecodedPlayable), finiteLoaded, seed);
        check(V5S1WorldLifecycle.matches(finiteLoaded, finiteDecodedPlayable)
                        && finiteDecodedPlayable.isFiniteBedrockLayer(),
                "F07 codec archive and separate-JVM-style restore preserve finite-bedrock model identity");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(playableDecoded), finiteLoaded, seed),
                "v17 playable generator cannot load F07 candidate save");
        CompoundTag finiteAsV17 = finiteEncoded.copy();
        finiteAsV17.putString("model", V5S1SceneGenerator.MODEL_VERSION);
        var finiteIdentityV17Generator = (V5S1PlayableChunkGenerator) dispatch.parse(ops, finiteAsV17).getOrThrow();
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(finiteIdentityV17Generator), parse(finiteTag), seed),
                "v17 world codec cannot impersonate an F07 world save");

        CompoundTag noMode = playableTag.copy(); noMode.remove(V5S1WorldNbt.GENERATION_KEY);
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(playableDecoded), parse(noMode), seed),
                "playable save requires independent generation identity");
        CompoundTag wrongMode = playableTag.copy(); wrongMode.putString(V5S1WorldNbt.GENERATION_KEY, "unsupported");
        rejected(() -> parse(wrongMode), "unsupported saved generation version");
        CompoundTag malformedMode = playableTag.copy(); malformedMode.putInt(V5S1WorldNbt.GENERATION_KEY, 1);
        rejected(() -> parse(malformedMode), "wrong generation NBT type");
        CompoundTag noContinuation = playableEncoded.copy(); noContinuation.remove("continuation");
        check(dispatch.parse(ops, noContinuation).error().isPresent(), "missing continuation codec version rejected");
        CompoundTag wrongContinuation = playableEncoded.copy(); wrongContinuation.putString("continuation", "unsupported");
        rejected(() -> dispatch.parse(ops, wrongContinuation).getOrThrow(), "wrong continuation codec version");
        CompoundTag swappedType = playableEncoded.copy(); swappedType.putString("type", "geolab:v5_s1_finite");
        var finiteDecoded = (V5S1ChunkGenerator) dispatch.parse(ops, swappedType).getOrThrow();
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(finiteDecoded), parse(playableTag), seed),
                "dispatch type swap cannot change saved mode");
    }

    private V5S1ChunkGenerator generator() {
        return new V5S1ChunkGenerator(active.getBiomeSource(), active.modelVersion(),
                Optional.empty(), Optional.empty());
    }
    private PrimaryLevelData fresh() {
        return new PrimaryLevelData(host.getWorldData().getLevelSettings(),
                PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
    }
    private PrimaryLevelData parse(CompoundTag tag) {
        return PrimaryLevelData.parse(new Dynamic<>(NbtOps.INSTANCE, tag), host.getWorldData().getLevelSettings(),
                PrimaryLevelData.SpecialWorldProperty.NONE, Lifecycle.stable());
    }
    private Registry<LevelStem> dimensions(V5S1ChunkGenerator generator) {
        return dimensions(new LevelStem(host.overworld().dimensionTypeRegistration(), generator));
    }
    private Registry<LevelStem> dimensions(LevelStem stem) {
        var result = new MappedRegistry<LevelStem>(Registries.LEVEL_STEM, Lifecycle.stable());
        Registry.register(result, LevelStem.OVERWORLD, stem);
        return result.freeze();
    }
    private void rejected(Runnable action, String label) {
        try { action.run(); }
        catch (IllegalArgumentException | IllegalStateException | PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError("V5 identity accepted: " + label);
    }
    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
