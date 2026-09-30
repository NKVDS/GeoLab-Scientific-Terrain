package com.geolab.worldgen.metre;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Narrow bridge from an approved metre column to a real chunk buffer.
 *
 * <p>This intentionally writes only the approved surface cell. It is a
 * production seam for a bounded generation pass, not a replacement for the
 * unfinished material, water, snow, or legacy V3 pipelines. Existing
 * non-air cells are treated as player/generated edits and are never silently
 * overwritten.</p>
 */
public final class ApprovedMetreChunkWriter {
    private ApprovedMetreChunkWriter() {}

    public static ApprovedMetreColumnGenerator.ColumnWriter surfaceWriter(
            ChunkAccess chunk, LevelHeightAccessor height, BlockState surfaceState) {
        if (chunk == null || height == null || surfaceState == null || surfaceState.isAir())
            throw new IllegalArgumentException("Chunk, height and a non-air surface state are required");
        return (x, z, surfaceY, planId, approvalFingerprint) ->
                writeSurface(chunk, height, x, z, surfaceY, surfaceState);
    }

    /*
     * Keep the raw ChunkAccess mutation primitive package-private.  The public
     * production seam is surfaceWriter(), which is only handed to the column
     * generator after its APPROVED gate has opened.  Exposing this primitive
     * publicly would make it too easy for a caller to accidentally bypass that
     * gate and write an unapproved column.
     */
    static void writeSurface(ChunkAccess chunk, LevelHeightAccessor height,
                             int x, int z, int surfaceY, BlockState surfaceState) {
        if (chunk == null || height == null || surfaceState == null || surfaceState.isAir())
            throw new IllegalArgumentException("Chunk, height and a non-air surface state are required");
        long minX = chunk.getPos().getMinBlockX();
        long minZ = chunk.getPos().getMinBlockZ();
        if (x < minX || x >= minX + 16 || z < minZ || z >= minZ + 16)
            throw new IllegalArgumentException("Surface column is outside the target chunk");
        if (!height.isInsideBuildHeight(surfaceY))
            throw new IllegalArgumentException("Surface Y is outside the target world height: " + surfaceY);

        BlockPos pos = new BlockPos(x, surfaceY, z);
        BlockState existing = chunk.getBlockState(pos);
        // Any existing block is treated as an edit (including the same block
        // state).  This keeps retries after an interrupted pass fail closed
        // rather than silently treating a partial write as committed.
        if (!existing.isAir())
            throw new IllegalStateException("Refusing to overwrite an existing chunk edit at " + pos);
        chunk.setBlockState(pos, surfaceState, 0);
    }

    public static ApprovedMetreColumnGenerator.ColumnWriter stoneSurfaceWriter(
            ChunkAccess chunk, LevelHeightAccessor height) {
        return surfaceWriter(chunk, height, Blocks.STONE.defaultBlockState());
    }
}
