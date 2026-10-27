package com.geolab.mixin;

import com.geolab.worldgen.height.ScientificChunkIoAccess;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Preserve native nearest-ready selection and ACK accounting, including local connections. */
@Mixin(PlayerChunkSender.class)
abstract class ScientificChunkSendBudgetMixin {
    @Shadow private float batchQuota;
    @Shadow public abstract void markChunkPendingToSend(LevelChunk chunk);

    @WrapMethod(method = "collectChunksToSend")
    private List<LevelChunk> geolab$boundTallBatch(ChunkMap map, ChunkPos playerPos,
            Operation<List<LevelChunk>> original) {
        var selected = original.call(map, playerPos);
        if (!((ScientificChunkIoAccess) map).geolab$boundedChunkIo()) return selected;
        int accepted = Math.min(selected.size(), Math.max(0,
                Math.min(ScientificChunkIoAccess.MAX_SEND_BATCH, (int) batchQuota)));
        if (accepted == selected.size()) return selected;
        for (int i = accepted; i < selected.size(); i++) markChunkPendingToSend(selected.get(i));
        return List.copyOf(selected.subList(0, accepted));
    }
}
