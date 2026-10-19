package com.geolab.mixin;

import com.geolab.worldgen.ScientificGenerationTelemetry;
import com.geolab.worldgen.ScientificAsyncNoisePreparation;
import com.geolab.worldgen.performance.ChunkGenerationMetrics.Stage;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ChunkStatusTasks.class)
abstract class ScientificChunkStageTimingMixin {
    @WrapMethod(method = "generateNoise")
    private static CompletableFuture<ChunkAccess> geolab$noise(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.NOISE, () -> original.call(context, step, chunks, chunk));
    }
    @WrapMethod(method = "generateSurface")
    private static CompletableFuture<ChunkAccess> geolab$surface(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.SURFACE, () -> original.call(context, step, chunks, chunk));
    }
    @WrapMethod(method = "generateFeatures")
    private static CompletableFuture<ChunkAccess> geolab$features(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.FEATURES,
                () -> ScientificAsyncNoisePreparation.features(context.level().getChunkSource().randomState(), chunk,
                        () -> original.call(context, step, chunks, chunk)));
    }
    @WrapMethod(method = "initializeLight")
    private static CompletableFuture<ChunkAccess> geolab$initializeLight(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.INITIALIZE_LIGHT, () -> original.call(context, step, chunks, chunk));
    }
    @WrapMethod(method = "light")
    private static CompletableFuture<ChunkAccess> geolab$light(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.LIGHT, () -> original.call(context, step, chunks, chunk));
    }
    @WrapMethod(method = "full")
    private static CompletableFuture<ChunkAccess> geolab$full(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> chunks, ChunkAccess chunk, Operation<CompletableFuture<ChunkAccess>> original) {
        return ScientificGenerationTelemetry.stage(context.level(), chunk, Stage.FULL, () -> original.call(context, step, chunks, chunk));
    }
}
