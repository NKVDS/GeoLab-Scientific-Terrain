package com.geolab.qa.throughput.mixin;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificGenerationBridge;
import com.geolab.worldgen.SeededV4PlanSource;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ScientificGenerationBridge.class)
abstract class ThroughputRegionMixin {
    @WrapMethod(method = "prepareRegion")
    private ScientificGenerationBridge geolabqa$region(SeededV4PlanSource.RegionKey key,
            Operation<ScientificGenerationBridge> original) {
        if (!Boolean.getBoolean("geolab.throughputEvidence")) return original.call(key);
        long start = System.nanoTime();
        GeoLab.LOGGER.info("QA_REGION_BEGIN key={} thread={}", key, Thread.currentThread().getName());
        boolean success = false;
        try {
            var result = original.call(key);
            success = true;
            return result;
        } finally {
            GeoLab.LOGGER.info("QA_REGION_END key={} thread={} success={} elapsed_ms={}",
                    key, Thread.currentThread().getName(), success, (System.nanoTime() - start) / 1e6);
        }
    }
}
