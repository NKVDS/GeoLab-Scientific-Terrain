package com.geolab.qa.tall;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** Uses the live chunk's native manager; the caller owns real unload/reopen scheduling. */
final class TallAuxiliaryLightLifecycleProbe {
    private static final int[] YS = {-2048, -1, 0, 2047, 2048, 3000, 4096, 6143};

    private TallAuxiliaryLightLifecycleProbe() {}

    static void seed(LevelChunk chunk) {
        requireScientific(chunk);
        var manager = chunk.getAuxLightManager(chunk.getPos());
        if (manager.serializeNBT() != null)
            throw new IllegalStateException("Fresh auxiliary lifecycle fixture must have an empty native manager");
        for (int i = 0; i < YS.length; i++) {
            // The native API marks the owner dirty. Do not seed a detached map
            // or manually serialize it: saving must pass through the real chunk.
            manager.setLightAt(position(chunk, YS[i]), i + 3);
        }
        verify(chunk, "fresh_write");
    }

    static void verify(LevelChunk chunk, String stage) {
        requireScientific(chunk);
        var manager = chunk.getAuxLightManager(chunk.getPos());
        for (int i = 0; i < YS.length; i++) {
            BlockPos pos = position(chunk, YS[i]);
            if (manager.getLightAt(pos) != i + 3)
                throw new IllegalStateException("Live auxiliary lifecycle lost exact XYZ at " + stage + ": " + pos);
        }
        if (manager.getLightAt(position(chunk, -1096)) != 0)
            throw new IllegalStateException("Auxiliary Y=3000 aliased to native Y=-1096 at " + stage);
        if (manager.serializeNBT() == null)
            throw new IllegalStateException("Live auxiliary fixture is unexpectedly empty at " + stage);
        GeoLab.LOGGER.info("GEOLAB_TALL_AUX_LIGHT_LIFECYCLE_POINT_OK stage={} chunk={} positions=8 source=native_live_chunk_manager scope=storage_only_emitter_rendering_unverified",
                stage, chunk.getPos());
    }

    private static BlockPos position(LevelChunk chunk, int y) {
        return new BlockPos(chunk.getPos().getMinBlockX() + 12, y, chunk.getPos().getMinBlockZ() + 12);
    }

    private static void requireScientific(LevelChunk chunk) {
        if (!ScientificBlockLightPipeline.scientific(chunk.getLevel()))
            throw new IllegalStateException("Auxiliary lifecycle fixture requires the scientific level");
    }
}
