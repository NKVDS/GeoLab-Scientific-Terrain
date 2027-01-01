// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.mixin;

import com.geolab.client.gui.PlanetaryHeaderBanner;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Only the world map's default self-teleports. Manual commands and other dimensions stay untouched. */
@Pseudo
@Mixin(targets = "xaero.map.teleport.MapTeleporter", remap = false)
abstract class XaeroSurfaceTeleportMixin {
    @Unique
    private static final Pattern geolab$mapPoint = Pattern.compile(
            "(?:tp @s|execute as @s in minecraft:overworld run tp) (-?\\d+) (?:~|-?\\d+(?:\\.5)?) (-?\\d+)");

    @ModifyArg(method = "teleport", index = 0, require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;sendCommand(Ljava/lang/String;)V"))
    private String geolab$surfacePoint(String command) {
        var mc = Minecraft.getInstance();
        var connection = mc.getConnection();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD || connection == null
                || !PlanetaryHeaderBanner.currentIdentity().modelVersion().startsWith("v6/")) return command;
        var match = geolab$mapPoint.matcher(command);
        if (!match.matches()) return command;
        var root = connection.getCommands().getRoot().getChild("geolab");
        if (root == null || root.getChild("surface") == null) return command;
        return "geolab surface " + match.group(1) + " " + match.group(2);
    }
}
