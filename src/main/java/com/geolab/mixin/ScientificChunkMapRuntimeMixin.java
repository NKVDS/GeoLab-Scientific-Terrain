package com.geolab.mixin;

import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.mojang.datafixers.DataFixer;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.entity.ChunkStatusUpdateListener;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pinned 26.2 constructor RETURN: RandomState exists; chunk sampling has not begun. */
@Mixin(ChunkMap.class)
abstract class ScientificChunkMapRuntimeMixin {
    @Shadow protected abstract RandomState randomState();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void geolab$bindScientificPublication(ServerLevel level,
            LevelStorageSource.LevelStorageAccess levelStorage, DataFixer dataFixer,
            StructureTemplateManager structureManager, Executor executor,
            BlockableEventLoop<Runnable> mainThreadExecutor, LightChunkGetter chunkGetter,
            ChunkGenerator generator, ChunkStatusUpdateListener chunkStatusListener,
            Supplier<SavedDataStorage> overworldDataStorage, TicketStorage ticketStorage,
            int serverViewDistance, boolean syncWrites, CallbackInfo callback) {
        ScientificChunkMapRuntimeBinder.bindAfterChunkMap(level, randomState());
    }
}
