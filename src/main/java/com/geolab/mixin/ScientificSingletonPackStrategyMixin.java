package com.geolab.mixin;

import com.geolab.worldgen.ScientificSingletonPackStrategyAccess;
import net.minecraft.world.level.chunk.Configuration;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Strategy.class)
abstract class ScientificSingletonPackStrategyMixin implements ScientificSingletonPackStrategyAccess {
    @Override
    @Invoker("getConfigurationForPaletteSize")
    public abstract Configuration geolab$singletonPackConfiguration(int paletteSize);
}
