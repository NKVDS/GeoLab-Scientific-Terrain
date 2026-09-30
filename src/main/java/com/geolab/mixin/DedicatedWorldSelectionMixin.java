package com.geolab.mixin;

import com.geolab.worldgen.height.DedicatedWorldSelection;
import java.util.Locale;
import java.util.Properties;
import net.minecraft.server.dedicated.DedicatedServerProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DedicatedServerProperties.class)
abstract class DedicatedWorldSelectionMixin implements DedicatedWorldSelection {
    @Unique private String geolab$preset;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void geolab$captureExplicitPreset(Properties properties, CallbackInfo callback) {
        geolab$preset = properties.getProperty("level-type", "minecraft:normal").toLowerCase(Locale.ROOT);
    }

    @Override public String geolab$selectedPreset() { return geolab$preset; }
}
