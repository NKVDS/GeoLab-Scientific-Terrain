package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;

/** Disposable server-backed ChunkAccess witness for the approved metre surface seam. */
public final class ApprovedMetreChunkRuntimeProbe {
    private static final int MIN_Y = -2048;
    private static final int HEIGHT = 8192;
    private static final int MIN_X = 0, MIN_Z = 0;
    private static int assertions;

    private ApprovedMetreChunkRuntimeProbe() {}

    public static void run(RegistryAccess registries) {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Approved metre chunk probe is QA-only");
        LevelHeightAccessor height = LevelHeightAccessor.create(MIN_Y, HEIGHT);
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, height,
                PalettedContainerFactory.create(registries), null);
        StagedMetrePatch patch = patch();
        WorldRecipe world = world();
        ExhibitSelection.Contract contract = contract(world, patch);
        ApprovedPlanProvider provider = ApprovedPlanProvider.approve(world, contract, "chunk-writer-deps",
                Map.of("bare-rock/0", patch.witness().toString()));

        var result = ApprovedMetreColumnGenerator.generate(world, contract, provider, patch, "bare-rock/0",
                new StagedMetrePatch.Bounds(MIN_X, MIN_Z, 2, 2), 4,
                ApprovedMetreChunkWriter.stoneSurfaceWriter(chunk, height));
        check(result.committed() && result.columns() == 4, "approved columns reached a real ProtoChunk");
        check(chunk.getBlockState(new BlockPos(0, 2200, 0)).is(Blocks.STONE), "surface block was stored at model Y");
        check(chunk.getBlockState(new BlockPos(1, 2201, 1)).is(Blocks.STONE), "second surface block was stored");

        chunk.setBlockState(new BlockPos(0, 2200, 0), Blocks.GRANITE.defaultBlockState(), 0);
        fails(() -> ApprovedMetreChunkWriter.writeSurface(chunk, height, 0, 0, 2200,
                Blocks.STONE.defaultBlockState()), "existing edits are not overwritten");
        fails(() -> ApprovedMetreChunkWriter.writeSurface(chunk, height, 1, 1, 2202,
                Blocks.STONE.defaultBlockState()), "a retry cannot treat an already-written surface as committed");
        fails(() -> ApprovedMetreChunkWriter.writeSurface(chunk, height, 16, 0, 2200,
                Blocks.STONE.defaultBlockState()), "cross-chunk writes are rejected");
        fails(() -> ApprovedMetreChunkWriter.writeSurface(chunk, height, 0, 0, 6144,
                Blocks.STONE.defaultBlockState()), "above-world writes are rejected");

        var blocked = ApprovedMetreColumnGenerator.generate(world, contract, new ApprovedPlanProvider(), patch,
                "bare-rock/0", new StagedMetrePatch.Bounds(0, 0, 1, 1), 1,
                ApprovedMetreChunkWriter.stoneSurfaceWriter(chunk, height));
        check(blocked.status() == ApprovedMetreColumnGenerator.Status.BLOCKED_NOT_READY
                        && blocked.columns() == 0, "unapproved chunk write is blocked before the callback");
        System.out.println("GEOLAB_APPROVED_METRE_CHUNK_WRITER_OK assertions=" + assertions
                + " committed_columns=" + result.columns() + " height=-2048..6143");
    }

    private static StagedMetrePatch patch() {
        var a = new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-500, 0),
                1500, 1_000_000, .6, .7, 0);
        var b = new MetreValleyNetwork.Node("out", new MetreValleyNetwork.Point(500, 0),
                1100, 1_000_000, .6, .7, 0);
        var network = new MetreValleyNetwork(List.of(a, b), List.of(new MetreValleyNetwork.Reach("r", "head", "out",
                List.of(a.position(), b.position()))), MetreValleyNetwork.Settings.prototype(), "chunk-writer-host");
        return StagedMetrePatch.sample(network, (x, z) -> 2200 + x + z, "chunk-writer-host",
                new StagedMetrePatch.Bounds(MIN_X, MIN_Z, 2, 2), 4);
    }

    private static WorldRecipe world() {
        return new WorldRecipe(1, 19L, "chunk-writer-v1", "deps", "criteria", "partition", "parents",
                MIN_Y, HEIGHT, 1, 1000, 20000,
                List.of(new WorldRecipe.DomainSpec("bare-rock", 1)));
    }

    private static ExhibitSelection.Contract contract(WorldRecipe world, StagedMetrePatch patch) {
        var rock = new ExhibitSelection.Resource("bare-rock", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        pools.put("bare-rock/0", List.of(new ExhibitSelection.Candidate("candidate", "bare-rock/0",
                new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), false, "ridge", null,
                        Map.of(rock, 1L), Set.of(patch.geometryRelation())), Set.of())));
        return world.selectionContract(pools, Map.of(rock, 1L), 1);
    }

    private static void fails(Runnable action, String detail) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) {
            assertions++;
            return;
        }
        throw new AssertionError(detail);
    }

    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
