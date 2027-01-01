package com.geolab.client.gui;

import com.geolab.worldgen.v5.S2PlanetaryHudPayload;
import com.geolab.worldgen.v5.climate.ClimateClassification;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.ops.GlacialClimateForcing;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * MC 26.2 HUD planetary header banner displaying real synced world planetary coordinates,
 * climate classification, L7 atmospheric wind/temperature readout, and metric elevation H.
 */
public final class PlanetaryHeaderBanner {
    private static final int AUTO_JOIN_TICKS = 18 * 20; // 18 seconds on entering an S2 world
    private static final int TRIGGER_TICKS = 40 * 20;   // 40 seconds on explicit /geolab planet

    private static volatile S2PlanetaryHudPayload syncedIdentity = S2PlanetaryHudPayload.inactive();
    private static int timer = 0;
    private static boolean pinned = false;
    private static boolean initialized = false;

    private PlanetaryHeaderBanner() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        NeoForge.EVENT_BUS.addListener(PlanetaryHeaderBanner::onRender);
        NeoForge.EVENT_BUS.addListener(PlanetaryHeaderBanner::onClientTick);
        NeoForge.EVENT_BUS.addListener(PlanetaryHeaderBanner::onLoggingOut);
    }

    public static void applySyncedIdentity(S2PlanetaryHudPayload payload) {
        syncedIdentity = (payload == null) ? S2PlanetaryHudPayload.inactive() : payload;
        if (syncedIdentity.active()) {
            timer = Math.max(timer, AUTO_JOIN_TICKS);
        } else {
            timer = 0;
            pinned = false;
        }
    }

    public static void trigger() {
        timer = TRIGGER_TICKS;
    }

    public static void hide() {
        timer = 0;
        pinned = false;
    }

    public static boolean togglePinned() {
        pinned = !pinned;
        if (pinned) {
            timer = Math.max(timer, TRIGGER_TICKS);
        } else {
            timer = 0;
        }
        return pinned;
    }

    public static boolean visible() { return syncedIdentity.active() && (pinned || timer > 0); }

    public static S2PlanetaryHudPayload currentIdentity() {
        return syncedIdentity;
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        syncedIdentity = S2PlanetaryHudPayload.inactive();
        timer = 0;
        pinned = false;
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (!pinned && timer > 0) {
            timer--;
        }
    }

    private static void onRender(RenderGuiEvent.Post event) {
        if (!pinned && timer <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!mc.level.dimension().equals(Level.OVERWORLD)) return;

        S2PlanetaryHudPayload id = syncedIdentity;
        if (!id.active()) return;

        GuiGraphicsExtractor graphics = event.getGuiGraphics();
        int width = mc.getWindow().getGuiScaledWidth();
        if (width < 120) return;

        double px = mc.player.getX();
        double pz = mc.player.getZ();
        int blockY = mc.player.getBlockY();
        int trueElevationMetres = PlanetaryCoordinateSystem.toTrueElevation(blockY);
        double effLat = PlanetaryCoordinateSystem.effectiveLatitude(px, pz, id.equatorZ(), id.planetWaveSeed());
        double equatorDistKm = PlanetaryCoordinateSystem.distanceToEquatorKm(pz, id.equatorZ());
        String hemi = effLat >= 0.0 ? "N" : "S";

        double airOffset = GlacialClimateForcing.airTemperatureOffset(id.modelVersion(), id.equatorZ(),
                id.planetWaveSeed(), id.thermalCode(), id.moistureClass());
        L7ClimateFields.PhysicalFields fields = GlacialClimateForcing.withAirTemperatureOffset(L7ClimateFields.sampleFields(
                px, pz, id.equatorZ(), id.planetWaveSeed(),
                id.thermalCode(), id.moistureClass(), id.seasonCode()), airOffset);
        double localAnnualTempC = fields.seaLevelTempC() - fields.lapseRate() * trueElevationMetres;
        double coldTempC = L7ClimateFields.temperatureAtElevation(
                fields.seaLevelTempC(), fields.seasonalAmplitudeC(), blockY, true);
        double warmTempC = L7ClimateFields.temperatureAtElevation(
                fields.seaLevelTempC(), fields.seasonalAmplitudeC(), blockY, false);
        String koppen = ClimateClassification.getKoppenCode(id.thermalCode(), id.seasonCode());

        String line1 = String.format(
                Locale.ROOT,
                "行星定位: %.2f°%s (距赤道 %.1fkm) | 海拔 H=%dm (Y=%d) | 年均 %.1f°C (冬 %.1f° / 夏 %.1f°)",
                Math.abs(effLat), hemi, equatorDistKm, trueElevationMetres, blockY,
                localAnnualTempC, coldTempC, warmTempC
        );
        String line2 = String.format(
                Locale.ROOT,
                "气候=%s (%s) · %s | 环流=%s | 骨架=%s | 区间 H=[%d,%d]m%s",
                id.thermalCode(), koppen, id.moistureClass(),
                shortCellLabel(fields.cellType().name()),
                shortSkeletonLabel(id.landformSkeleton()),
                PlanetaryCoordinateSystem.toTrueElevation(id.regionalMinY()),
                PlanetaryCoordinateSystem.toTrueElevation(id.regionalMaxY()),
                pinned ? " [常驻]" : ""
        );

        int bannerH = 28;
        int padX = 8;
        int maxTextW = Math.max(60, width - padX * 2);

        graphics.fill(0, 0, width, bannerH, 0xAA0C1318);
        graphics.horizontalLine(0, width - 1, bannerH, 0xFF287868);

        graphics.enableScissor(padX, 2, width - padX, bannerH - 1);
        try {
            String clipped1 = mc.font.plainSubstrByWidth(line1, maxTextW);
            String clipped2 = mc.font.plainSubstrByWidth(line2, maxTextW);
            graphics.text(mc.font, Component.literal(clipped1), padX, 4, 0xFF40E0B0, true);
            graphics.text(mc.font, Component.literal(clipped2), padX, 15, 0xFFB8D4DC, false);
        } finally {
            graphics.disableScissor();
        }
    }

    private static String shortCellLabel(String cellName) {
        return switch (cellName) {
            case "HADLEY" -> "哈德莱信风带";
            case "FERREL" -> "费雷尔西风带";
            case "POLAR" -> "极地东风带";
            default -> cellName;
        };
    }

    private static String shortSkeletonLabel(String skeleton) {
        return switch (skeleton) {
            case "DEEPLY_INCISED_RANGE" -> "深切峡谷山系";
            case "ELEVATED_ALPINE_PLATEAU" -> "高耸山原山结";
            case "FAULT_BLOCK_ESCARPMENT" -> "断块迎风陡崖";
            default -> skeleton;
        };
    }
}
