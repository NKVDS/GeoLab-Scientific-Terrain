package com.geolab.mixin;

import com.geolab.worldgen.height.DedicatedWorldSelection;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificFreshWorldPreparation;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.V5S1ProductionAdmission;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Main;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.dedicated.DedicatedServerSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.LevelDataAndDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only Main's fresh-world branch reaches this hook; old saves are never stamped. */
@Mixin(Main.class)
abstract class DedicatedNewWorldIdentityMixin {
    @Inject(method = "createNewWorldData", at = @At("RETURN"))
    private static void geolab$identifyFreshWorld(DedicatedServerSettings settings,
            WorldLoader.DataLoadContext context, Registry<LevelStem> dimensions, boolean demo, boolean bonus,
            CallbackInfoReturnable<WorldLoader.DataLoadOutput<LevelDataAndDimensions.WorldDataAndGenSettings>> callback) {
        if (demo) return;
        String selected = ((DedicatedWorldSelection) settings.getProperties()).geolab$selectedPreset();
        if (!TallWorldSpec.isScientificRegionPreset(selected)) return;
        var output = callback.getReturnValue();
        // The argument is only the datapack base; bake can override the selected dimensions.
        var overworld = output.finalDimensions().lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);
        if (overworld != null && overworld.generator() instanceof com.geolab.worldgen.v5.V5S1ChunkGenerator v5) {
            com.geolab.worldgen.v5.V5S1WorldLifecycle.attachFresh(v5, output.cookie().data(),
                    ScientificPlanningBootstrap.requireSeed(output.cookie().genSettings()));
            return;
        }
        if (overworld != null && overworld.generator() instanceof com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator s2) {
            com.geolab.worldgen.v5.S2WorldLifecycle.attachFresh(s2, output.cookie().data(),
                    ScientificPlanningBootstrap.requireSeed(output.cookie().genSettings()));
            return;
        }
        if (overworld != null && overworld.generator() instanceof com.geolab.worldgen.v6.carrier.V6ChunkGenerator v6) {
            com.geolab.worldgen.v6.carrier.V6WorldLifecycle.attachFresh(v6, output.cookie().data(),
                    ScientificPlanningBootstrap.requireSeed(output.cookie().genSettings()));
            return;
        }
        if (overworld == null || !(overworld.generator() instanceof NoiseBasedChunkGenerator generator))
            throw new IllegalStateException("Scientific preset requires its final baked overworld noise generator");
        String profile = ScientificChunkMapRuntimeBinder.profileFor(generator);
        ScientificGenerationOptions.fromProfile(profile).requireFreshWorldCreation();
        var data = output.cookie().data();
        long seed = ScientificPlanningBootstrap.requireSeed(output.cookie().genSettings());
        var capabilities = TallWorldProductionAdmission.capabilities();
        ScientificFreshWorldPreparation.prepare(seed, profile, capabilities).commit(
                (TallWorldIdentityAccess) data, (ScientificPlanningAccess) data, seed, profile, capabilities);
    }
}
