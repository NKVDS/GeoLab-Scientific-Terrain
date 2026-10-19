package com.geolab.qa.throughput.mixin;

import com.geolab.qa.throughput.ChunkThroughputQa;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$FindTopSurface")
abstract class ThroughputTopSurfaceMixin {
    @WrapMethod(method = "compute")
    private double geolabqa$top(DensityFunction.FunctionContext context, Operation<Double> original) {
        long start = System.nanoTime();
        try { return original.call(context); }
        finally { ChunkThroughputQa.queryEvidence("find_top_surface", System.nanoTime() - start); }
    }
}
