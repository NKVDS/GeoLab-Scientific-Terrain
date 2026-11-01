package com.geolab.qa.materials;

import com.geolab.worldgen.height.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.*;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.Lifecycle;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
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
        var serialized = fresh();
        serialized.createTag(null);
        rejected(() -> prepared.commit(candidate, serialized, seed, capabilities), "commit after first serialization");
        check(!candidate.isPrepared() && ((TallWorldIdentityAccess) serialized).geolab$tallIdentity().isEmpty()
                        && ((V5S1WorldAccess) serialized).geolab$v5Scene().isEmpty()
                        && ((V5S1WorldAccess) serialized).geolab$v5GenerationIdentity().isEmpty(),
                "serialized-data refusal leaves generator and all world identities unchanged");
        rejected(candidate::requireScene, "serialized-data refusal leaves generator unavailable");
        rejected(() -> ((TallWorldIdentityAccess) serialized).geolab$identifyNewScientificWorld(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, capabilities), "direct tall identify after first serialization");
        check(((TallWorldIdentityAccess) serialized).geolab$tallIdentity().isEmpty(),
                "direct post-save identity refusal preserves ordinary world metadata");
        var data = fresh();
        rejected(() -> prepared.commit(candidate, data, seed + 1, capabilities), "changed world seed");
        rejected(() -> prepared.commit(generator(), data, seed, capabilities), "replaced UI generator");
        rejected(() -> prepared.commit(candidate, data, seed, TallWorldCapabilities.contractOnly()), "revoked admission");
        check(((TallWorldIdentityAccess) data).geolab$tallIdentity().isEmpty()
                && ((V5S1WorldAccess) data).geolab$v5Scene().isEmpty() && !candidate.isPrepared(),
                "refused commits leave no partial identity");
        var freshBindingReached = new AtomicBoolean();
        rejected(() -> PlanningCancellation.run(() -> cancelDuring("bindWater", freshBindingReached), () -> {
            prepared.commit(candidate, data, seed, capabilities);
            return null;
        }), "cancelled fresh water binding");
        check(freshBindingReached.get() && !candidate.isPrepared(), "fresh binding cancellation leaves no prepared scene");
        rejected(candidate::requireScene, "cancelled fresh binding remains unavailable");
        check(((TallWorldIdentityAccess) data).geolab$tallIdentity().isEmpty()
                        && ((V5S1WorldAccess) data).geolab$v5Scene().isEmpty(),
                "cancelled fresh binding leaves world metadata unstamped");
        var metadataCommitReached = new AtomicBoolean();
        rejected(() -> PlanningCancellation.run(() -> cancelDuringMetadataCommit(metadataCommitReached), () -> {
            prepared.commit(candidate, data, seed, capabilities);
            return null;
        }), "cancelled metadata validation after detached binding");
        check(metadataCommitReached.get() && !candidate.isPrepared()
                        && ((TallWorldIdentityAccess) data).geolab$tallIdentity().isEmpty()
                        && ((V5S1WorldAccess) data).geolab$v5Scene().isEmpty()
                        && ((V5S1WorldAccess) data).geolab$v5GenerationIdentity().isEmpty(),
                "metadata validation cancellation leaves both owners uncommitted");
        prepared.commit(candidate, data, seed, capabilities);
        check(V5S1WorldLifecycle.matches(data, candidate), "same prepared owner retries rejected data and cancelled binding/metadata");

        var direct = generator();
        var directBindingReached = new AtomicBoolean();
        rejected(() -> PlanningCancellation.run(() -> cancelDuring("bindWater", directBindingReached),
                () -> direct.prepare(seed)), "cancelled direct preparation water binding");
        check(directBindingReached.get() && !direct.isPrepared(), "direct binding cancellation leaves no prepared scene");
        rejected(direct::requireScene, "cancelled direct binding remains unavailable");
        check(direct.prepare(seed).fingerprint().equals(candidate.requireScene().fingerprint()),
                "direct preparation retries the full cancelled binding");
        check(direct.column(0, 0).equals(candidate.column(0, 0))
                        && direct.expectedState(0, direct.column(0, 0).orElseThrow().highestOccupiedY(), 0)
                        .equals(candidate.expectedState(0, candidate.column(0, 0).orElseThrow().highestOccupiedY(), 0)),
                "retried preparation retains column and native-state parity");
        rejected(() -> prepared.commit(candidate, data, seed, capabilities), "duplicate commit");
        rejected(() -> ((ScientificPlanningAccess) data).geolab$setScientificPlanningLifecycle(
                ScientificPlanningLifecycle.planning("v4/recipe", "pending/approval")), "V4 planning on V5");

        CompoundTag tag = data.createTag(null);
        check(V5S1WorldNbt.read(tag).orElseThrow().fingerprint().equals(candidate.requireScene().fingerprint()),
                "actual save hook writes V5 recipe");
        var originalRecipe = ((net.minecraft.nbt.ByteArrayTag) tag.get(V5S1WorldNbt.KEY)).getAsByteArray().clone();
        var independentlySaved = data.createTag(null);
        var exposedRecipe = ((net.minecraft.nbt.ByteArrayTag) independentlySaved.get(V5S1WorldNbt.KEY)).getAsByteArray();
        check(java.util.Arrays.equals(originalRecipe, exposedRecipe), "prepared recipe preserves consecutive save bytes");
        exposedRecipe[0] ^= 1;
        var afterTagMutation = data.createTag(null);
        check(java.util.Arrays.equals(originalRecipe,
                        ((net.minecraft.nbt.ByteArrayTag) afterTagMutation.get(V5S1WorldNbt.KEY)).getAsByteArray()),
                "mutating one NBT array cannot poison the owner's next save recipe");
        var loaded = parse(tag);
        check(java.util.Arrays.equals(originalRecipe,
                        ((net.minecraft.nbt.ByteArrayTag) loaded.createTag(null).get(V5S1WorldNbt.KEY)).getAsByteArray()),
                "restored owner prepares the same immutable save recipe");
        V5S1ChunkGenerator savedGenerator = new V5S1ChunkGenerator(active.getBiomeSource(), active.modelVersion(),
                Optional.of(seed), Optional.of(active.requireScene().fingerprint()));
        var restoreBindingReached = new AtomicBoolean();
        rejected(() -> PlanningCancellation.run(() -> cancelDuring("bindWater", restoreBindingReached), () -> {
            V5S1WorldLifecycle.beforeLevels(dimensions(savedGenerator), loaded, seed);
            return null;
        }), "cancelled saved water binding");
        check(restoreBindingReached.get() && !savedGenerator.isPrepared(), "saved binding cancellation leaves no prepared scene");
        rejected(savedGenerator::requireScene, "cancelled saved binding remains unavailable");
        V5S1WorldLifecycle.beforeLevels(dimensions(savedGenerator), loaded, seed);
        check(savedGenerator.isPrepared() && V5S1WorldLifecycle.matches(loaded, savedGenerator), "saved restore after binding retry");
        var completedScene = savedGenerator.requireScene();
        var completedColumn = savedGenerator.column(0, 0).orElseThrow();
        var completedState = savedGenerator.expectedState(0, completedColumn.highestOccupiedY(), 0);
        var repeatRestoreReached = new AtomicBoolean();
        rejected(() -> PlanningCancellation.run(() -> cancelDuring("restore", repeatRestoreReached), () -> {
            savedGenerator.restore(completedScene, seed);
            return null;
        }), "cancelled repeat restore");
        check(repeatRestoreReached.get() && savedGenerator.requireScene() == completedScene
                        && savedGenerator.column(0, 0).orElseThrow().equals(completedColumn)
                        && savedGenerator.expectedState(0, completedColumn.highestOccupiedY(), 0).equals(completedState),
                "failed repeat restore retains the complete original owner");
        savedGenerator.restore(completedScene, seed);
        check(savedGenerator.requireScene() == completedScene, "same-identity restore retains the admitted owner");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(savedGenerator), loaded, seed + 1), "saved seed mismatch");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), loaded, seed), "missing codec identity");
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), fresh(), seed), "missing level identity");
        rejected(() -> V5S1WorldLifecycle.prepareFresh(savedGenerator, seed, capabilities), "recreate saved generator");

        CompoundTag noTall = tag.copy(); noTall.remove(TallWorldIdentityNbt.KEY);
        rejectedBeforeReconstruction(() -> parse(noTall), "V5 without tall envelope");
        CompoundTag wrongType = tag.copy(); wrongType.putString(V5S1WorldNbt.KEY, "invalid");
        rejected(() -> parse(wrongType), "wrong NBT type");
        CompoundTag corrupt = tag.copy(); corrupt.putByteArray(V5S1WorldNbt.KEY, new byte[]{1, 2, 3});
        rejected(() -> parse(corrupt), "corrupt recipe");
        CompoundTag foreignModelStamp = tag.copy();
        String otherModel = active.modelVersion().equals(V5S1SceneGenerator.MODEL_VERSION)
                ? V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION : V5S1SceneGenerator.MODEL_VERSION;
        foreignModelStamp.putString(V5S1WorldNbt.GENERATION_KEY, "finite/" + otherModel);
        rejectedBeforeReconstruction(() -> V5S1WorldNbt.read(foreignModelStamp),
                "recognized mode stamp from another model");
        rejectedBeforeReconstruction(() -> parse(foreignModelStamp), "parse with mismatched stamped model");
        CompoundTag badStamp = tag.copy(); badStamp.putString(V5S1WorldNbt.GENERATION_KEY, "unsupported");
        rejectedBeforeReconstruction(() -> V5S1WorldNbt.read(badStamp), "unsupported mode before scene decoding");
        CompoundTag badStampType = tag.copy(); badStampType.putInt(V5S1WorldNbt.GENERATION_KEY, 1);
        rejectedBeforeReconstruction(() -> V5S1WorldNbt.read(badStampType), "malformed mode before scene decoding");
        CompoundTag orphan = tag.copy(); orphan.remove(V5S1WorldNbt.KEY);
        rejected(() -> parse(orphan), "generation identity without scene");
        rejectedBeforeReconstruction(() -> V5S1WorldNbt.read(orphan), "orphan mode on direct scene read");
        CompoundTag absent = orphan.copy(); absent.remove(V5S1WorldNbt.GENERATION_KEY);
        var missing = parse(absent);
        rejected(() -> V5S1WorldLifecycle.beforeLevels(dimensions(generator()), missing, seed), "missing V5 recipe");
        CompoundTag collision = tag.copy();
        ScientificPlanningLifecycleNbt.write(collision, TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.planning("v4/recipe", "pending/approval"));
        rejectedBeforeReconstruction(() -> parse(collision), "saved V4/V5 collision");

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
        verifyFiniteWaterBoundary(playableDecoded);
        checks += V5S1ColumnCacheProbe.run(playableDecoded);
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

    /** A real zero-water partial plan tests dispatch bounds, not positive-water production acceptance.
     * Only this disposable decoded generator receives the control binding. */
    private void verifyFiniteWaterBoundary(V5S1PlayableChunkGenerator generator) {
        var scene = generator.requireScene();
        var plan = V5S1FinalWater.compile(scene, java.util.List.of(),
                new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(0, 0, 16, 16),
                new com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan.Limits(256, 100_000, 1_000_000)).requireComplete();
        check(plan.accounting().fullUnitVoxelCubes() == 0, "water-boundary control has no positive native-water claim");
        var water = V5S1NativeChunk.WaterSource.bind(scene, plan);
        int extentX = (int) ((scene.request().width() - 1) * scene.request().cellSizeMetres());
        int extentZ = (int) ((scene.request().depth() - 1) * scene.request().cellSizeMetres());
        int minX = -extentX / 2, minZ = -extentZ / 2;
        try {
            var covers = V5S1NativeChunk.WaterSource.class.getDeclaredMethod("coversColumn", int.class, int.class);
            covers.setAccessible(true);
            check((boolean) covers.invoke(water, minX, minZ)
                            && (boolean) covers.invoke(water, minX + 15, minZ + 15),
                    "partial water plan includes both last unit-footprint coordinates");
            for (int[] point : new int[][]{{minX - 1, minZ}, {minX, minZ - 1},
                    {minX + 16, minZ}, {minX, minZ + 16}, {minX + extentX, minZ},
                    {minX, minZ + extentZ}, {512, 0}, {Integer.MIN_VALUE, 0}, {Integer.MAX_VALUE, 0}})
                check(!(boolean) covers.invoke(water, point[0], point[1]),
                        "water plan excludes unowned finite, hull and exterior columns");

            var stateClass = Class.forName(V5S1ChunkGenerator.class.getName() + "$BoundState");
            var constructor = stateClass.getDeclaredConstructor(V5S1Scene.class, Optional.class);
            constructor.setAccessible(true);
            var field = V5S1ChunkGenerator.class.getDeclaredField("boundState");
            field.setAccessible(true);
            var original = field.get(generator);
            try {
                field.set(generator, constructor.newInstance(scene, Optional.of(water)));
                var height = net.minecraft.world.level.LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
                for (int[] point : new int[][]{{minX, minZ}, {minX + 15, minZ + 15},
                        {minX + 16, minZ}, {minX, minZ + 16}, {minX - 1, 0},
                        {minX + extentX, 0}, {minX + extentX + 1, 0}, {0, minZ - 1},
                        {0, minZ + extentZ}, {0, minZ + extentZ + 1}, {512, 0}}) {
                    int x = point[0], z = point[1];
                    var column = generator.column(x, z).orElseThrow();
                    for (int y : new int[]{column.bedrockTopY(), column.surfaceY(),
                            column.highestOccupiedY(), column.highestOccupiedY() + 1})
                        check(generator.expectedState(x, y, z).equals(V5S1NativeChunk.state(column, y)),
                                "finite water binding preserves actual finite and outer column states");
                    for (var type : new net.minecraft.world.level.levelgen.Heightmap.Types[]{
                            net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
                            net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG}) {
                        int highest = column.highestOccupiedY();
                        int selected = type.isOpaque().test(V5S1NativeChunk.state(column, highest)) ? highest : column.surfaceY();
                        check(generator.getBaseHeight(x, z, type, height, null) == selected + 1,
                                "finite water binding preserves actual finite and outer base heights");
                    }
                }
            } finally {
                field.set(generator, original);
            }
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot inspect finite-water dispatch boundary", failure);
        }
    }

    /** Cancel inside the real metadata commit, before any world identity is written. */
    private static boolean cancelDuringMetadataCommit(AtomicBoolean reached) {
        boolean inside = StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                frame.getMethodName().equals("geolab$commitFreshV5World")));
        if (inside) reached.set(true);
        return inside;
    }

    /** Cancel inside the real generator path, rather than before the public operation starts. */
    private static boolean cancelDuring(String method, AtomicBoolean reached) {
        boolean inside = StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                frame.getClassName().equals(V5S1ChunkGenerator.class.getName()) && frame.getMethodName().equals(method)));
        if (inside) reached.set(true);
        return inside;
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
    /** Real reconstruction is a tripwire, not a replacement solver. */
    private void rejectedBeforeReconstruction(Runnable action, String label) {
        var reached = new AtomicBoolean();
        try {
            PlanningCancellation.run(() -> {
                boolean inside = StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                        frame.getClassName().equals(V5S1SceneGenerator.class.getName())
                                && frame.getMethodName().equals("generateModel")));
                if (inside) reached.set(true);
                return inside;
            }, () -> { action.run(); return null; });
        } catch (IllegalArgumentException | IllegalStateException expected) {
            check(!reached.get(), label + " rejects before history reconstruction");
            return;
        } catch (PlanningCancellation.Cancelled unexpected) {
            throw new AssertionError("V5 invalid metadata entered reconstruction: " + label, unexpected);
        }
        throw new AssertionError("V5 invalid metadata accepted: " + label);
    }

    private void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        checks++;
    }
}
