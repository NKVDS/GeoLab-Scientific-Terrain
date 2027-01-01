// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.client.gui;

import com.geolab.worldgen.v6.carrier.V6FieldSurvey.Query;
import com.geolab.worldgen.v6.carrier.V6FieldSurvey.Reading;
import java.util.Objects;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class FieldSurveyHud {
    private static KeyMapping cycle;
    private static int mode = 1, tick, serial;
    private static BlockPos ground, sight;
    private static Reading reading;

    private FieldSurveyHud() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(FieldSurveyHud::tick);
        NeoForge.EVENT_BUS.addListener(FieldSurveyHud::render);
        NeoForge.EVENT_BUS.addListener(FieldSurveyHud::disconnect);
    }

    public static void keys(RegisterKeyMappingsEvent event) {
        cycle = new KeyMapping("key.geolab.field_survey", GLFW.GLFW_KEY_G, KeyMapping.Category.MISC);
        event.register(cycle);
    }

    public static void network(RegisterClientPayloadHandlersEvent event) {
        event.register(Reading.TYPE, (data, context) -> context.enqueueWork(() -> {
            if (data.serial() == serial) reading = data;
        }));
    }

    private static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        mode = 1;
    }

    private static void reset() {
        serial++;
        ground = sight = null;
        reading = null;
    }

    public static Reading current() { return reading; }

    private static BlockPos block(HitResult hit) {
        return hit instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK ? b.getBlockPos() : null;
    }

    private static boolean available(Minecraft mc) {
        var connection = mc.getConnection();
        return mc.player != null && mc.level != null && connection != null && mc.level.dimension() == Level.OVERWORLD
                && PlanetaryHeaderBanner.currentIdentity().modelVersion().startsWith("v6/")
                && connection.hasChannel(Query.TYPE);
    }

    public static int displayMode() { return mode; }

    public static boolean cycleMode() {
        Minecraft mc = Minecraft.getInstance();
        if (!available(mc)) return false;
        mode = (mode + 1) % 3;
        if (mode == 0) reset();
        tick = 3;
        mc.gui.hud.setOverlayMessage(Component.translatable("geolab.survey.mode." + mode), false);
        return true;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        boolean pressed = false;
        while (cycle != null && cycle.consumeClick()) pressed = true;
        if (!available(mc)) {
            if (reading != null || ground != null || sight != null) reset();
            return;
        }
        if (pressed) cycleMode();
        if (mode == 0 || mc.gui.screen() != null || ++tick % 4 != 0) return;
        var feet = player.position().add(0, 0.15, 0);
        var below = block(mc.level.clip(new ClipContext(feet, feet.add(0, -96, 0),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player)));
        if (below == null && mc.level.hasChunkAt(player.blockPosition())) {
            int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                    player.getBlockX(), player.getBlockZ()) - 1;
            if (y < player.getY() && y >= mc.level.getMinY()) below = new BlockPos(player.getBlockX(), y, player.getBlockZ());
        }
        var aimed = block(player.pick(128, 1.0f, !player.isUnderWater()));
        if (tick % 40 != 0 && reading != null && Objects.equals(ground, below) && Objects.equals(sight, aimed)) return;
        if (!Objects.equals(ground, below) || !Objects.equals(sight, aimed)) reading = null;
        ground = below;
        sight = aimed;
        ClientPacketDistributor.sendToServer(new Query(++serial, ground, sight));
    }

    private static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() || reading == null || mc.player == null || mc.level == null || mode == 0 || mc.gui.screen() != null) return;
        int y = PlanetaryHeaderBanner.visible() ? 31 : 5;
        y = row(event, mc, y, ground, mc.player.onGround() ? "脚下" : "下方", reading.ground(), reading.groundInfo(), 0xFF8FE2CA);
        row(event, mc, y, sight, "准星", reading.sight(), reading.sightInfo(), 0xFFFFD184);
    }

    private static int row(RenderGuiEvent.Post event, Minecraft mc, int y, BlockPos pos, String label,
                           String name, String detail, int color) {
        var graphics = event.getGuiGraphics();
        int limit = mc.getWindow().getGuiScaledWidth() - 25;
        String line = label + "  " + name;
        String support = "";
        if (pos != null && !detail.isBlank()) {
            String actual = mc.level.getBlockState(pos).getBlock().getName().getString();
            if (name.endsWith("与生成层不同")) line += " · " + actual;
            if (mode == 2) support = pos.toShortString() + " · " + actual + " · " + detail;
        }
        var font = mc.font;
        int span = Math.min(limit, Math.max(font.width(line), font.width(support)));
        int height = support.isEmpty() ? 13 : 24;
        graphics.fill(4, y, 14 + span, y + height, 0xB0121A1D);
        graphics.fill(4, y, 6, y + height, color);
        graphics.text(font, Component.literal(font.plainSubstrByWidth(line, limit)), 10, y + 2, color, true);
        if (!support.isEmpty()) graphics.text(font, Component.literal(font.plainSubstrByWidth(support,limit)),
                10, y + 13, 0xFFDFE6E9, false);
        return y + height + 1;
    }
}
