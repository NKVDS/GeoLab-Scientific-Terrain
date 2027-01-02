package com.geolab.worldgen.v6;

import com.geolab.worldgen.v6.carrier.V6ScenicSpawn;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.Locale;

/** Verifies new-world skyline selection against the revised terrain pipeline. */
public final class V6ScenicSpawnVerificationTest {
    private V6ScenicSpawnVerificationTest() {}

    public static void main(String[] args) {
        V6ModuleRegistry registry = new V6ModuleRegistry();
        V6PipelineEngine.ensureBuiltInModulesRegistered(registry);
        V6ClimateDraftSpec[] climates = {
                V6ClimateDraftSpec.DEFAULT,
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", V6WorldIdentity.GLACIATED_ALPINE_ID,
                        "E", 61.0, "Im-C", "f", "DEEPLY_INCISED_RANGE"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", V6WorldIdentity.GLACIATED_ALPINE_ID,
                        "Do", 46.5, "Im-A", "f", "ELEVATED_ALPINE_PLATEAU"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", V6WorldIdentity.GLACIATED_ALPINE_ID,
                        "B", 29.0, "Im-D_E", "w", "FAULT_BLOCK_ESCARPMENT"),
                new V6ClimateDraftSpec("DESIGNATED_SYSTEM", V6WorldIdentity.GLACIATED_ALPINE_ID,
                        "F", 71.0, "Im-C", "f", "DEEPLY_INCISED_RANGE")
        };
        long[] seeds = {73L, 2026L, 777L, 424242L};
        int found = 0;
        int aerialFound = 0;
        int summits = 0;
        for (var climate : climates) {
            for (long seed : seeds) {
                V6WorldIdentity identity = climate.resolveIdentity(seed, registry);
                V6PipelineEngine engine = new V6PipelineEngine(identity, registry);
                var site = V6ScenicSpawn.find(engine, 10);
                var aerial = V6ScenicSpawn.findAerial(engine, 0, 0, () -> false);
                if (aerial.isPresent()) {
                    aerialFound++;
                    var view = aerial.orElseThrow();
                    check(aerial.equals(V6ScenicSpawn.findAerial(engine, 0, 0, () -> false)), "aerial view must be deterministic");
                    verifyAerial(engine, view);
                } else {
                    System.out.printf(Locale.ROOT, "[V6 aerial] %s seed=%d no-site%n",
                            identity.climateThermalCode(), seed);
                }
                check(engine.mainDomainCacheMetrics().loads() <= 4, "spawn planning exceeded four domains");
                check(engine.preBatchCacheMetrics().loads() <= 4, "spawn planning exceeded four pre-batch tiles");
                if (site.isEmpty()) {
                    System.out.printf(Locale.ROOT, "[V6 scenic spawn] %s seed=%d no-site%n",
                            identity.climateThermalCode(), seed);
                    continue;
                }
                found++;
                V6ScenicSpawn.View view = site.orElseThrow();
                check(site.equals(V6ScenicSpawn.find(engine, 10)), "spawn result must be deterministic");
                verifyView(engine, view);
                if (view.facesSummit()) summits++;
                System.out.printf(Locale.ROOT, "[V6 scenic spawn] %s seed=%d feet=%s peak=%s,%d,%d,%d%n",
                        identity.climateThermalCode(), seed, view.feet(), view.summit().situationId(),
                        view.summit().worldX(), view.summit().topY(), view.summit().worldZ());
            }
        }
        V6WorldIdentity current = climates[0].resolveIdentity(73L, registry);
        V6WorldIdentity historical = new V6WorldIdentity(V6WorldIdentity.ORIGINAL_FORMAT_VERSION,
                current.architectureMajor(), current.scopeMode(), current.designatedSystemId(), current.worldSeed(),
                current.minY(), current.height(), current.seaLevelY(), current.poleDistanceMetres(),
                current.spawnLatitudeDeg(), current.equatorZ(), current.planetWaveSeed(), current.climateThermalCode(),
                current.moistureClass(), current.seasonCode(), current.mountainSkeleton(), current.regionalMinY(),
                current.regionalMaxY(), current.moduleManifestHash());
        var oldEngine = new V6PipelineEngine(historical, registry);
        check(V6ScenicSpawn.find(oldEngine, 10).isEmpty() && oldEngine.mainDomainCacheMetrics().loads() == 0,
                "historical world cannot select a revised spawn or pay search cost");
        check(V6ScenicSpawn.findAerial(oldEngine, 0, 0, () -> false).isEmpty() && oldEngine.mainDomainCacheMetrics().loads() == 0,
                "historical world cannot select a revised aerial view or pay search cost");
        check(aerialFound == climates.length * seeds.length, "some revised cases lack a verified aerial view");
        var cancelled = new V6PipelineEngine(current, registry);
        check(V6ScenicSpawn.findAerial(cancelled, 0, 0, () -> true).isEmpty()
                        && cancelled.mainDomainCacheMetrics().loads() == 0, "cancelled search must not load domains");
        check(V6ScenicSpawn.find(cancelled, 100).isEmpty() && cancelled.mainDomainCacheMetrics().loads() == 0,
                "unsupported respawn radius must fall back without loading domains");
        var translated = new V6PipelineEngine(current, registry);
        var movedView = V6ScenicSpawn.findAerial(translated, 2048, -2048, () -> false);
        check(movedView.isPresent(), "translated-origin skyline search failed");
        check(translated.mainDomainCacheMetrics().loads() <= 4, "translated search exceeded four domains");
        verifyAerial(translated, movedView.orElseThrow());
        check(found > 0, "Ground observation search must not always fall back");
        System.out.println("[V6-GROUND] summits=" + summits + " slopes=" + (found - summits));
        System.out.printf(Locale.ROOT, "V6_SCENIC_SPAWN_OK ground_views=%d aerial_views=%d cases=%d%n",
                found, aerialFound, climates.length * seeds.length);
    }

    private static void verifyView(V6PipelineEngine engine, V6ScenicSpawn.View view) {
        var feet = view.feet();
        var platform = view.platform();
        var peak = view.summit();
        check(engine.projectColumn(feet.getX(), feet.getZ()).equals(platform), "spawn disagrees with 1m column gate");
        check(engine.projectColumn(peak.worldX(), peak.worldZ()).equals(peak), "summit disagrees with 1m column gate");
        check(!platform.hasSurfaceWater() && platform.snowLayers() == 0 && platform.subglacialCavityBlocks() == 0,
                "spawn requires dry full-height support");
        check(feet.getY() == platform.topY() + 1, "spawn must be directly on the ground");
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                var near = engine.projectColumn(feet.getX() + dx, feet.getZ() + dz);
                check(!near.hasSurfaceWater() && near.subglacialCavityBlocks() == 0 && near.localSlopeTan() <= 0.70,
                        "Respawn randomization may reach an unsafe slope");
                int support = near.solidOrIceTopY()+near.snowBlocks();
                check(Math.abs(support - platform.topY()) <= Math.max(2, Math.abs(dx) + Math.abs(dz)),
                        "Respawn area lacks full-height support");
            }
        }
        check(view.pitch() < 0.0f, "camera should look upward toward the mountain");
        check(peak.topY() - platform.topY() >= 48, "scene lacks relief");
        check(Math.abs((peak.worldX() >> 4) - (feet.getX() >> 4)) <= 12
                        && Math.abs((peak.worldZ() >> 4) - (feet.getZ() >> 4)) <= 12
                        && Math.abs((peak.topY() >> 4) - (feet.getY() >> 4)) <= 12,
                "summit lies outside the nominal 12-section render window");
    }

    private static void verifyAerial(V6PipelineEngine engine, V6ScenicSpawn.AerialView view) {
        var underCamera = engine.projectColumn(view.cameraX(), view.cameraZ());
        var peak = view.summit();
        check(underCamera.topY() + 6 < view.cameraY(), "camera clearance is insufficient");
        check(engine.projectColumn(peak.worldX(), peak.worldZ()).equals(peak), "aerial target disagrees with 1m column gate");
        check(Math.abs((peak.worldX() >> 4) - (view.cameraX() >> 4)) <= 12
                        && Math.abs((peak.worldZ() >> 4) - (view.cameraZ() >> 4)) <= 12
                        && Math.abs((peak.topY() >> 4) - (view.cameraY() >> 4)) <= 12,
                "aerial summit lies outside nominal 12-section render window");
        double eye = view.cameraY() + 1.62;
        int dx = peak.worldX() - view.cameraX();
        int dz = peak.worldZ() - view.cameraZ();
        check(Math.hypot(dx, dz) <= 82, "The skyline camera must fit the eight-chunk fog budget");
        int steps = 2 * Math.max(Math.abs(dx), Math.abs(dz));
        for (int i = 1; i < steps; i++) {
            double t = (double) i / steps;
            int x = view.cameraX() + (int) Math.floor(0.5 + dx * t);
            int z = view.cameraZ() + (int) Math.floor(0.5 + dz * t);
            var col = engine.projectColumn(x, z);
            check(col.topY() + 1.0 <= Math.fma(t, peak.topY() + 1.25 - eye, eye), "modeled mountain ray is obstructed");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
