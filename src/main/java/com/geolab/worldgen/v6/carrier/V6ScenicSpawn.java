package com.geolab.worldgen.v6.carrier;

import com.geolab.GeoLab;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.FrozenSituationDomain;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Finds a walkable place with a readable summit in the normal tall-world render window. */
public final class V6ScenicSpawn {
    private static final int DOMAIN_SIZE = FrozenSituationDomain.CORE_SIZE_M;
    private static final int STEP = FrozenSituationDomain.NODE_STEP_M;
    private static final int WIDTH = 2 * DOMAIN_SIZE / STEP;
    private static final int MIN_RISE = 48;
    private static final int MAX_RISE = 140;
    private static final int MAX_DISTANCE = 144;
    private static final int MAX_RESPAWN_RADIUS = 16;
    private static final int MAX_PEAKS = 16;
    private static final int MAX_VERIFIED_VIEWS = 24;
    private static final int MAX_BENCH_CHECKS = 160;
    private static final int[] BENCH_OFFSETS = {0, -8, 8, -14, 14};
    private static final double EYE_OFFSET = 2.62;
    private static final Set<String> SUMMIT_SITUATIONS = Set.of(
            AlpineSituation.STRUCTURAL_SUMMIT.situationId(),
            AlpineSituation.SYMMETRIC_PYRAMIDAL_HORN.situationId(),
            AlpineSituation.ASYMMETRIC_SKEWED_HORN.situationId(),
            AlpineSituation.TALL_NARROW_MONOLITH_HORN.situationId(),
            AlpineSituation.LOW_STOCKY_POLYHEDRAL_HORN.situationId(),
            AlpineSituation.LOW_GLACIATION_BROAD_SUMMIT_CAP.situationId());

    private V6ScenicSpawn() {}

    public record View(V6ColumnProfile platform, V6ColumnProfile summit) {
        public boolean facesSummit() {
            return SUMMIT_SITUATIONS.contains(summit.situationId());
        }

        public BlockPos feet() {
            return new BlockPos(platform.worldX(), platform.topY() + 1, platform.worldZ());
        }

        public float yaw() {
            return (float) (Math.toDegrees(Math.atan2(
                    summit.worldZ() - platform.worldZ(), summit.worldX() - platform.worldX())) - 90.0);
        }

        public float pitch() {
            return (float) -Math.toDegrees(Math.atan2(
                    (summit.topY() - platform.topY()) * 0.78, distance(platform, summit)));
        }
    }

    public record AerialView(int cameraX, int cameraY, int cameraZ, V6ColumnProfile summit) {
        public float yaw() {
            return (float) (Math.toDegrees(Math.atan2(summit.worldZ() - cameraZ, summit.worldX() - cameraX)) - 90.0);
        }

        public float pitch() {
            // Keep the crown above the crosshair and leave room for its flanks.
            return (float) -Math.toDegrees(Math.atan2(summit.topY() - 22.0 - (cameraY + 1.62),
                    Math.hypot(summit.worldX() - cameraX, summit.worldZ() - cameraZ)));
        }
    }

    public static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getSettings().isInitialized()
                || !(level.getChunkSource().getGenerator() instanceof V6ChunkGenerator generator)) return;
        V6PipelineEngine engine = generator.pipelineEngine().orElse(null);
        if (engine == null || !engine.identity().usesRevisedTerrain()) return;
        int radius = level.getGameRules().get(GameRules.RESPAWN_RADIUS);
        Optional<View> selected;
        try {
            selected = find(engine, radius);
        } catch (IllegalStateException error) {
            GeoLab.LOGGER.warn("V6 scenic spawn planning failed; using native spawn search", error);
            return;
        }
        if (selected.isEmpty()) {
            GeoLab.LOGGER.info("V6 scenic spawn search found no verified viewpoint; using native spawn search");
            return;
        }

        View view = selected.orElseThrow();
        BlockPos feet = view.feet();
        if (!level.getWorldBorder().isWithinBounds(feet)) return;
        level.getChunkAt(feet);
        BlockPos floor = feet.below();
        var state = level.getBlockState(floor);
        if (!state.getFluidState().isEmpty() || !Block.isFaceFull(state.getCollisionShape(level, floor), Direction.UP)
                || !level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) {
            GeoLab.LOGGER.warn("V6 scenic spawn lacks native support or headroom at {}; using native spawn search", feet);
            return;
        }

        event.getSettings().setSpawn(LevelData.RespawnData.of(level.dimension(), feet, view.yaw(), view.pitch()));
        if (level.getServer().getWorldGenSettings().options().generateBonusChest()) {
            level.registryAccess().lookup(Registries.CONFIGURED_FEATURE)
                    .flatMap(registry -> registry.get(MiscOverworldFeatures.BONUS_CHEST))
                    .ifPresent(feature -> feature.value().place(level, generator, level.getRandom(), feet));
        }
        event.setCanceled(true);
        GeoLab.LOGGER.info("V6 scenic spawn selected at {} facing {} ({}, {}, {}), distance={} m, rise={} m",
                feet, view.summit().situationId(), view.summit().worldX(), view.summit().topY(), view.summit().worldZ(),
                Math.round(distance(view.platform(), view.summit())), view.summit().topY() - view.platform().topY());
    }

    public static Optional<View> find(V6PipelineEngine engine, int respawnRadius) {
        var identity = engine.identity();
        if (!identity.usesRevisedTerrain() || respawnRadius < 0 || respawnRadius > MAX_RESPAWN_RADIUS
                || !V6WorldIdentity.GLACIATED_ALPINE_ID.equals(identity.designatedSystemId())) return Optional.empty();
        var terrain = new NearbyTerrain(engine, 0, 0);
        List<V6ColumnProfile> peaks = nearbyPeaks(terrain, 0, 0);

        List<View> candidates = new ArrayList<>();
        for (int i = 0; i < Math.min(peaks.size(), MAX_PEAKS); i++) {
            V6ColumnProfile peak = refinePeak(terrain, peaks.get(i));
            if (!SUMMIT_SITUATIONS.contains(peak.situationId())) continue;
            for (int z = 0; z < WIDTH; z++) {
                for (int x = 0; x < WIDTH; x++) {
                    V6ColumnProfile seat = terrain.coarse(x, z);
                    if (!walkable(seat) || seat.localSlopeTan() > 0.70) continue;
                    double distance = distance(seat, peak);
                    int rise = peak.topY() - seat.topY();
                    if (distance >= 64 && distance <= MAX_DISTANCE && rise >= MIN_RISE && rise <= MAX_RISE) {
                        candidates.add(new View(seat, peak));
                    }
                }
            }
        }
        candidates.sort(Comparator.comparingDouble(V6ScenicSpawn::score).reversed());
        for (int i = 0; i < Math.min(candidates.size(), MAX_VERIFIED_VIEWS); i++) {
            View view = candidates.get(i);
            if (hasSafePlatform(terrain, view.platform(), respawnRadius) && hasReadableSummit(terrain, view)) {
                return Optional.of(view);
            }
        }
        return identity.usesSculptedCrowns() ? findValleyView(terrain, respawnRadius) : Optional.empty();
    }

    private static Optional<View> findValleyView(NearbyTerrain terrain, int radius) {
        // Prefer a dry valley bench facing a rising spur over an arbitrary point on a cliff.
        // Work only inside the four already-audited domains, with bounded exact checks.
        var candidates = new ArrayList<View>();
        for (int z = 1; z < WIDTH - 1; z++) {
            for (int x = 1; x < WIDTH - 1; x++) {
                var seat = terrain.coarse(x, z);
                if (seat.hasSurfaceWater() || seat.subglacialCavityBlocks() != 0 || seat.localSlopeTan() > 0.60) continue;
                View best = null;
                for (int dz = -3; dz <= 3; dz++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        int d2 = dx * dx + dz * dz;
                        if (d2 < 4 || d2 > 12 || x + dx < 0 || z + dz < 0
                                || x + dx >= WIDTH || z + dz >= WIDTH) continue;
                        var target = terrain.coarse(x + dx, z + dz);
                        int rise = target.topY() - seat.topY();
                        if (rise < MIN_RISE || rise > STEP * Math.sqrt(d2) || target.hasSurfaceWater()) continue;
                        var view = new View(seat, target);
                        if (best == null || score(view) > score(best)) best = view;
                    }
                }
                if (best != null) candidates.add(best);
            }
        }
        candidates.sort(Comparator.comparingDouble(V6ScenicSpawn::score).reversed());
        int checked = 0;
        for (int dx : BENCH_OFFSETS) {
            for (int dz : BENCH_OFFSETS) {
                for (var view : candidates) {
                    var seat = terrain.exact(view.platform().worldX() + dx, view.platform().worldZ() + dz);
                    if (!walkable(seat) || seat.localSlopeTan() > 0.45) continue;
                    double distance = distance(seat, view.summit());
                    int rise = view.summit().topY() - seat.topY();
                    if (distance < 56 || distance > 112 || rise < MIN_RISE || rise > distance) continue;
                    if (++checked > MAX_BENCH_CHECKS) return Optional.empty();
                    if (!hasSafePlatform(terrain, seat, radius)) continue;
                    if (clearView(terrain, seat.worldX(), seat.topY() + EYE_OFFSET, seat.worldZ(), view.summit(), 2.25))
                        return Optional.of(new View(seat, view.summit()));
                    // A near spur may screen the highest wall. Try the other sectors from this safe bench.
                    for (int sector = 0; sector < 16; sector++) {
                        double angle = sector * Math.PI / 8.0;
                        for (int range = 96; range >= 72; range -= 24) {
                            var target = terrain.exact(seat.worldX() + (int) Math.round(range * Math.cos(angle)),
                                    seat.worldZ() + (int) Math.round(range * Math.sin(angle)));
                            if (target == null || target.hasSurfaceWater()) continue;
                            int relief = target.topY() - seat.topY();
                            if (relief >= MIN_RISE && relief <= range
                                    && clearView(terrain, seat.worldX(), seat.topY() + EYE_OFFSET, seat.worldZ(), target, 2.25))
                                return Optional.of(new View(seat, target));
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** Returns a camera position only. Callers must independently authorize airborne movement. */
    public static Optional<AerialView> findAerial(
            V6PipelineEngine engine, int originX, int originZ, BooleanSupplier cancelled) {
        var identity = engine.identity();
        if (!identity.usesRevisedTerrain()
                || !V6WorldIdentity.GLACIATED_ALPINE_ID.equals(identity.designatedSystemId())
                || cancelled.getAsBoolean()) return Optional.empty();
        var terrain = new NearbyTerrain(engine,
                Math.floorDiv(originX, DOMAIN_SIZE), Math.floorDiv(originZ, DOMAIN_SIZE));
        var view=aerialView(terrain,originX,originZ,cancelled,true);
        if (view.isPresent() || !identity.usesCatchmentJudgment() || cancelled.getAsBoolean()) return view;
        // The 32 m witness grid can miss a narrow summit. Recheck topographic
        // maxima in the same four domains, without reclassifying the landform.
        return aerialView(terrain,originX,originZ,cancelled,false);
    }

    private static Optional<AerialView> aerialView(NearbyTerrain terrain,int originX,int originZ,
                                                   BooleanSupplier cancelled,boolean named) {
        List<V6ColumnProfile> peaks = nearbyPeaks(terrain,originX,originZ,named);
        for (int i = 0; i < Math.min(peaks.size(), MAX_PEAKS); i++) {
            if (cancelled.getAsBoolean()) return Optional.empty();
            V6ColumnProfile peak = refinePeak(terrain, peaks.get(i));
            if (named ? !SUMMIT_SITUATIONS.contains(peak.situationId()) : peak.hasSurfaceWater()) continue;
            for (int rise : new int[]{24, 8, -16}) {
                for (int direction = 0; direction < 8; direction++) {
                    if (cancelled.getAsBoolean()) return Optional.empty();
                    double angle = direction * Math.PI / 4.0;
                    int x = peak.worldX() + (int) Math.round(80 * Math.cos(angle));
                    int z = peak.worldZ() + (int) Math.round(80 * Math.sin(angle));
                    int y = peak.topY() - rise;
                    V6ColumnProfile underCamera = terrain.exact(x, z);
                    if (underCamera == null || underCamera.topY() + 6 >= y) continue;
                    if (hasSummitSilhouette(terrain, x, z, peak) && clearView(terrain, x, y + 1.62, z, peak)) {
                        return Optional.of(new AerialView(x, y, z, peak));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static List<V6ColumnProfile> nearbyPeaks(NearbyTerrain terrain, int originX, int originZ) {
        return nearbyPeaks(terrain,originX,originZ,true);
    }

    private static List<V6ColumnProfile> nearbyPeaks(NearbyTerrain terrain,int originX,int originZ,boolean named) {
        List<V6ColumnProfile> peaks = new ArrayList<>();
        for (int z = 1; z < WIDTH - 1; z++) {
            for (int x = 1; x < WIDTH - 1; x++) {
                V6ColumnProfile col = terrain.coarse(x, z);
                if (named && !SUMMIT_SITUATIONS.contains(col.situationId())) continue;
                if (terrain.coarse(x - 1, z).topY() <= col.topY() && terrain.coarse(x + 1, z).topY() <= col.topY()
                        && terrain.coarse(x, z - 1).topY() <= col.topY() && terrain.coarse(x, z + 1).topY() <= col.topY()) {
                    peaks.add(col);
                }
            }
        }
        peaks.sort(Comparator.comparingDouble(p -> Math.hypot(p.worldX() - originX, p.worldZ() - originZ)));
        return peaks;
    }

    private static V6ColumnProfile refinePeak(NearbyTerrain terrain, V6ColumnProfile origin) {
        V6ColumnProfile peak = origin;
        for (int step = STEP / 2; step >= 1; step /= 2) {
            V6ColumnProfile center = peak;
            for (int dz = -step; dz <= step; dz += step) {
                for (int dx = -step; dx <= step; dx += step) {
                    if (dx == 0 && dz == 0) continue;
                    var col = terrain.exact(center.worldX() + dx, center.worldZ() + dz);
                    if (col != null && col.topY() > peak.topY()) peak = col;
                }
            }
        }
        return peak;
    }

    private static boolean hasSafePlatform(NearbyTerrain terrain, V6ColumnProfile seat, int radius) {
        int checkedRadius = Math.max(2, radius);
        for (int dz = -checkedRadius; dz <= checkedRadius; dz++) {
            for (int dx = -checkedRadius; dx <= checkedRadius; dx++) {
                if (dx == 0 && dz == 0) continue;
                V6ColumnProfile near = terrain.exact(seat.worldX() + dx, seat.worldZ() + dz);
                if (near == null || near.hasSurfaceWater() || near.subglacialCavityBlocks() != 0
                        || near.localSlopeTan() > 0.70) return false;
                // A thin snow layer is safe on top of a solid block, but never use it as the spawn floor.
                int support = near.solidOrIceTopY()+near.snowBlocks();
                if (Math.abs(support - seat.topY()) > Math.max(2, Math.abs(dx) + Math.abs(dz))) return false;
            }
        }
        return true;
    }

    private static boolean hasReadableSummit(NearbyTerrain terrain, View view) {
        V6ColumnProfile seat = view.platform();
        V6ColumnProfile peak = view.summit();
        return hasSummitSilhouette(terrain, seat.worldX(), seat.worldZ(), peak)
                && clearView(terrain, seat.worldX(), seat.topY() + EYE_OFFSET, seat.worldZ(), peak);
    }

    private static boolean hasSummitSilhouette(NearbyTerrain terrain, int cameraX, int cameraZ, V6ColumnProfile peak) {
        int dx = peak.worldX() - cameraX;
        int dz = peak.worldZ() - cameraZ;
        double distance = Math.hypot(dx, dz);
        int sideX = (int) Math.round(-24.0 * dz / distance);
        int sideZ = (int) Math.round(24.0 * dx / distance);
        V6ColumnProfile left = terrain.exact(peak.worldX() + sideX, peak.worldZ() + sideZ);
        V6ColumnProfile right = terrain.exact(peak.worldX() - sideX, peak.worldZ() - sideZ);
        return left != null && right != null && peak.topY() - Math.max(left.topY(), right.topY()) >= 8;
    }

    private static boolean clearView(NearbyTerrain terrain, int cameraX, double eyeY, int cameraZ, V6ColumnProfile peak) {
        return clearView(terrain, cameraX, eyeY, cameraZ, peak, 1.25);
    }

    private static boolean clearView(NearbyTerrain terrain, int cameraX, double eyeY, int cameraZ,
                                     V6ColumnProfile peak, double targetOffset) {
        int dx = peak.worldX() - cameraX;
        int dz = peak.worldZ() - cameraZ;
        int stepX = Integer.signum(dx), stepZ = Integer.signum(dz);
        double deltaX = dx == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dx);
        double deltaZ = dz == 0 ? Double.POSITIVE_INFINITY : 1.0 / Math.abs(dz);
        double crossX = deltaX * 0.5, crossZ = deltaZ * 0.5;
        int x = cameraX, z = cameraZ;
        double entry = 0.0;
        double target = peak.topY() + targetOffset;
        // Visit every crossed 1m column, including narrow diagonal intervals.
        while (true) {
            double exit = Math.min(1.0, Math.min(crossX, crossZ));
            double lowRayY = Math.min(Math.fma(entry, target - eyeY, eyeY), Math.fma(exit, target - eyeY, eyeY));
            V6ColumnProfile col = terrain.exact(x, z);
            if (col == null || col.topY() + 1.0 > lowRayY) return false;
            if (exit >= 1.0) return true;
            if (crossX == crossZ) {
                // At a corner both side columns can enter the camera ray after rounding.
                var sideX=terrain.exact(x+stepX,z);
                var sideZ=terrain.exact(x,z+stepZ);
                double cornerY=Math.fma(exit,target-eyeY,eyeY);
                if (sideX==null || sideZ==null || Math.max(sideX.topY(),sideZ.topY())+1>cornerY) return false;
                x += stepX;
                z += stepZ;
                crossX += deltaX;
                crossZ += deltaZ;
            } else if (crossX < crossZ) {
                x += stepX;
                crossX += deltaX;
            } else {
                z += stepZ;
                crossZ += deltaZ;
            }
            entry = exit;
        }
    }

    private static double score(View view) {
        V6ColumnProfile seat = view.platform();
        return view.summit().topY() - seat.topY() - 0.075 * Math.hypot(seat.worldX(), seat.worldZ())
                - 40 * seat.localSlopeTan();
    }

    private static boolean walkable(V6ColumnProfile col) {
        return col != null && !col.hasSurfaceWater() && col.subglacialCavityBlocks() == 0 && col.snowLayers() == 0
                && col.plant()==V6ColumnProfile.Plant.NONE;
    }

    private static double distance(V6ColumnProfile a, V6ColumnProfile b) {
        return Math.hypot(a.worldX() - b.worldX(), a.worldZ() - b.worldZ());
    }

    private static final class NearbyTerrain {
        private final FrozenSituationDomain[][] domains = new FrozenSituationDomain[2][2];
        private final V6ColumnProfile[] coarse = new V6ColumnProfile[WIDTH * WIDTH];
        private final Map<Long, V6ColumnProfile> exact = new HashMap<>();
        private final int minX;
        private final int minZ;

        NearbyTerrain(V6PipelineEngine engine, int centerDomainX, int centerDomainZ) {
            minX = (centerDomainX - 1) * DOMAIN_SIZE;
            minZ = (centerDomainZ - 1) * DOMAIN_SIZE;
            for (int z = 0; z < 2; z++) {
                for (int x = 0; x < 2; x++) {
                    domains[z][x] = engine.situationDomainAt(centerDomainX + x - 1, centerDomainZ + z - 1);
                }
            }
        }

        V6ColumnProfile coarse(int x, int z) {
            int slot = x + WIDTH * z;
            if (coarse[slot] != null) return coarse[slot];
            int coreNodes = FrozenSituationDomain.CORE_NODES;
            int haloNodes = FrozenSituationDomain.HALO_NODES;
            int nodeX = x % coreNodes + haloNodes;
            int nodeZ = z % coreNodes + haloNodes;
            return coarse[slot] = domains[z / coreNodes][x / coreNodes]
                    .witnessColumnAtNode(nodeZ * FrozenSituationDomain.GRID_DIM + nodeX);
        }

        V6ColumnProfile exact(int x, int z) {
            if (x < minX || x >= minX + 2 * DOMAIN_SIZE || z < minZ || z >= minZ + 2 * DOMAIN_SIZE) return null;
            long key = ((long) x << 32) ^ (z & 0xffff_ffffL);
            return exact.computeIfAbsent(key, unused -> domains[(z - minZ) / DOMAIN_SIZE]
                    [(x - minX) / DOMAIN_SIZE].synthesizeColumnAt(x, z));
        }
    }
}
