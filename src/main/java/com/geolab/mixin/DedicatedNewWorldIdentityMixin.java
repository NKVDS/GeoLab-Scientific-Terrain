package com.geolab.mixin;

import com.geolab.worldgen.height.DedicatedWorldSelection;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.ScientificChunkMapRuntimeBinder;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import net.minecraft.core.Registry;
import net.minecraft.server.Main;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.dedicated.DedicatedServerSettings;
import net.minecraft.world.level.dimension.LevelStem;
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
        if (!TallWorldSpec.SCIENTIFIC_REGION_PRESET.equals(selected)) return;
        var data = callback.getReturnValue().cookie().data();
        ((TallWorldIdentityAccess) data)
                .geolab$identifyNewScientificWorld(selected, TallWorldProductionAdmission.capabilities());
        ScientificChunkMapRuntimeBinder.attachFreshPlanning((ScientificPlanningAccess) data,
                ScientificPlanningBootstrap.requireSeed(callback.getReturnValue().cookie().genSettings()));
    }
}
