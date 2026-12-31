package com.geolab.qa.v6;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.Fluids;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** A bounded, real-world tick test around one independently located natural drainage edge. */
final class V6NativeFluidProbe {
    private static final Logger LOGGER = LoggerFactory.getLogger(V6NativeFluidProbe.class);
    record Fixture(int sourceX, int sourceZ, int targetX, int targetZ,
                   int minX, int maxX, int minZ, int maxZ, List<ChunkPos> route) {}
    private final Fixture fixture;
    private final ServerLevel level;
    private final V6PipelineEngine engine;
    private final boolean reopened;
    private final Set<Long> intendedWetColumns = new HashSet<>();
    private final Set<Long> flowingColumns = new HashSet<>();
    private Map<BlockPos, Integer> initial;
    private int minY = Integer.MAX_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int initialUnsupported;
    private int scheduled;

    V6NativeFluidProbe(ServerLevel level, V6PipelineEngine engine, boolean reopened, Fixture fixture) {
        this.level = level;
        this.engine = engine;
        this.reopened = reopened;
        this.fixture = fixture;
    }

    static Fixture locate(V6PipelineEngine engine) {
        var candidates = new ArrayList<com.geolab.worldgen.v6.spi.MacroLandformModule.BoundaryConnection>();
        for (int z = -1024; z < 2048; z += 1024) {
            for (int x = -1024; x < 2048; x += 1024) {
                var domain = engine.situationDomainForBlock(x, z);
                candidates.addAll(domain.synthesizer().auditConnections(domain.fieldBus(), x, z, x + 1024, z + 1024, 0));
            }
        }
        candidates.sort(Comparator.comparingLong(edge ->
                (long) edge.sourceX() * edge.sourceX() + (long) edge.sourceZ() * edge.sourceZ()));
        for (var edge : candidates) {
            if (Math.abs(edge.sourceX() - edge.targetX()) > 128 || Math.abs(edge.sourceZ() - edge.targetZ()) > 128) continue;
            if (!engine.projectColumn(edge.sourceX(), edge.sourceZ()).hasFlowingWater()
                    || !engine.projectColumn(edge.targetX(), edge.targetZ()).hasFlowingWater()) continue;
            var section = new Section(edge.sourceX(), edge.sourceZ(), edge.targetX(), edge.targetZ());
            int runs = 0;
            boolean previous = false;
            for (int d = -9; d <= 9; d++) {
                boolean wet = engine.projectColumn(section.x(d), section.z(d)).hasFlowingWater();
                if (wet && !previous) runs++;
                previous = wet;
            }
            if (runs != 2) continue;
            // The receiving channel may extend past either end of this reach.
            // Put the collar around the entire connected surface, including tributaries.
            var queue = new ArrayDeque<BlockPos>();
            var visited = new HashSet<Long>();
            queue.add(new BlockPos(edge.sourceX(), 0, edge.sourceZ()));
            int minChunkX = edge.sourceX() >> 4, maxChunkX = minChunkX;
            int minChunkZ = edge.sourceZ() >> 4, maxChunkZ = minChunkZ;
            while (!queue.isEmpty() && visited.size() <= 4096) {
                var p = queue.removeFirst();
                int x = p.getX(), z = p.getZ();
                if (!visited.add(columnKey(x, z)) || !engine.projectColumn(x, z).hasFlowingWater()) continue;
                minChunkX = Math.min(minChunkX, (x >> 4) - 1);
                maxChunkX = Math.max(maxChunkX, (x >> 4) + 1);
                minChunkZ = Math.min(minChunkZ, (z >> 4) - 1);
                maxChunkZ = Math.max(maxChunkZ, (z >> 4) + 1);
                queue.add(p.north());
                queue.add(p.south());
                queue.add(p.west());
                queue.add(p.east());
            }
            require(queue.isEmpty(), "Channel exceeds the independent survey budget");
            // Keep the original overflow footprint even if an unsafe inlet is later rejected.
            if (edge.sourceX() == 1378 && edge.sourceZ() == 1122) {
                minChunkX = Math.min(minChunkX, 1296 >> 4);
                maxChunkX = Math.max(maxChunkX, 1407 >> 4);
                minChunkZ = Math.min(minChunkZ, 1040 >> 4);
                maxChunkZ = Math.max(maxChunkZ, 1151 >> 4);
            }
            Set<ChunkPos> route = new LinkedHashSet<>();
            for (int z = minChunkZ + 1; z <= maxChunkZ + 1; z += 3) {
                for (int x = minChunkX + 1; x <= maxChunkX + 1; x += 3) {
                    route.add(new ChunkPos(Math.min(x, maxChunkX - 1), Math.min(z, maxChunkZ - 1)));
                }
            }
            return new Fixture(edge.sourceX(), edge.sourceZ(), edge.targetX(), edge.targetZ(),
                    minChunkX * 16, maxChunkX * 16 + 15, minChunkZ * 16, maxChunkZ * 16 + 15, List.copyOf(route));
        }
        throw new IllegalStateException("No native bifurcating FLOWING proof fixture in bounded [-1024,2048) search");
    }

    void begin() {
        var source = engine.projectColumn(fixture.sourceX(), fixture.sourceZ());
        var target = engine.projectColumn(fixture.targetX(), fixture.targetZ());
        require(source.hasFlowingWater() && target.hasFlowingWater(),
                "The pinned natural source and target must both remain FLOWING");
        require(source.waterSurfaceY() == source.solidOrIceTopY() + 1,
                "The pinned source must carry one metre of water");
        for (int z = fixture.minZ(); z <= fixture.maxZ(); z++) {
            for (int x = fixture.minX(); x <= fixture.maxX(); x++) {
                var column = engine.projectColumn(x, z);
                if (!column.hasSurfaceWater()) continue;
                intendedWetColumns.add(columnKey(x, z));
                if (column.hasFlowingWater()) {
                    flowingColumns.add(columnKey(x, z));
                    require(level.getFluidState(new BlockPos(x, column.waterSurfaceY(), z)).is(FluidTags.WATER),
                            "A projected FLOWING cell is absent from the FULL native chunk at " + x + "," + z);
                }
                minY = Math.min(minY, column.solidOrIceTopY() - 8);
                maxY = Math.max(maxY, column.waterSurfaceY() + 2);
            }
        }
        require(!flowingColumns.isEmpty() && maxY >= minY && maxY - minY < 1024,
                "The finite native channel fixture has no usable water envelope");
        initial = snapshot();
        require(!initial.isEmpty(), "Production FULL chunks contain no water at the natural edge");
        initialUnsupported = unsupported(initial.keySet());
        require(initialUnsupported == 0, "The initial native water has unsupported cells: " + initialUnsupported);
        for (BlockPos pos : initial.keySet()) {
            if (!flowingColumns.contains(columnKey(pos.getX(), pos.getZ()))) continue;
            require(level.isPositionTickingWithEntitiesLoaded(ChunkPos.pack(pos)),
                    "The natural channel must be entity-loaded and fluid-ticking");
            level.scheduleTick(pos, Fluids.WATER, 1);
            scheduled++;
        }
        require(scheduled > 0, "No native FLOWING cells were scheduled");
        require(level.getFluidState(new BlockPos(fixture.sourceX(), source.waterSurfaceY(), fixture.sourceZ())).is(FluidTags.WATER)
                        && level.getFluidState(new BlockPos(fixture.targetX(), target.waterSurfaceY(), fixture.targetZ())).is(FluidTags.WATER),
                "The projected natural source is missing its native water material");
    }

    Map<String, Object> finish() {
        Map<BlockPos, Integer> after = snapshot();
        int newCells = 0;
        int interiorOffChannel = 0;
        int boundaryFlux = 0;
        int outerRingGrowth = 0;
        int verticalEscape = 0;
        for (BlockPos pos : after.keySet()) {
            if (pos.getY() == minY || pos.getY() == maxY) verticalEscape++;
            if (initial.containsKey(pos)) continue;
            newCells++;
            boolean outer = pos.getX() < fixture.minX() + 2 || pos.getX() > fixture.maxX() - 2
                    || pos.getZ() < fixture.minZ() + 2 || pos.getZ() > fixture.maxZ() - 2;
            if (outer) outerRingGrowth++;
            if (!intendedWetColumns.contains(columnKey(pos.getX(), pos.getZ()))) {
                if (nearEndpoint(pos)) boundaryFlux++;
                else interiorOffChannel++;
            }
        }
        int unsupported = unsupported(after.keySet());
        LOGGER.info("GEOLAB_V6_NATIVE_FLUID ticks=200 source={},{} target={},{} initial={} final={} new={} "
                        + "endpoint_flux={} interior_growth={} collar_growth={} unsupported={}->{} vertical_escape={}",
                fixture.sourceX(), fixture.sourceZ(), fixture.targetX(), fixture.targetZ(), initial.size(), after.size(),
                newCells, boundaryFlux, interiorOffChannel, outerRingGrowth, initialUnsupported, unsupported, verticalEscape);
        require(outerRingGrowth == 0, "Water escaped to the loaded one-chunk collar");
        require(verticalEscape == 0, "Water escaped the monitored vertical envelope");
        require(interiorOffChannel == 0, "Native ticks created an off-channel interior pool");
        require(unsupported <= initialUnsupported, "Native ticks increased unsupported water cells");
        int gravelWidth = verifySplit(initial);
        require(verifySplit(after) == gravelWidth, "Water eroded the separating bar during native ticks");
        Map<String, Object> result = new HashMap<>();
        result.put("fluid_connected_branches", 2);
        result.put("fluid_gravel_bar_width", gravelWidth);
        result.put("fluid_test_ticks", 200);
        result.put("fluid_world_reopened", reopened);
        result.put("fluid_fixture", "seed73_Dc43_ImC_w");
        result.put("fluid_source", fixture.sourceX() + "," + fixture.sourceZ());
        result.put("fluid_target", fixture.targetX() + "," + fixture.targetZ());
        result.put("fluid_bounds", fixture.minX() + "," + fixture.maxX() + "," + fixture.minZ() + "," + fixture.maxZ() + "," + minY + "," + maxY);
        result.put("fluid_scheduled_cells", scheduled);
        result.put("fluid_initial_water_cells", initial.size());
        result.put("fluid_final_water_cells", after.size());
        result.put("fluid_new_water_cells", newCells);
        result.put("fluid_endpoint_boundary_flux_cells", boundaryFlux);
        result.put("fluid_off_channel_interior_growth", interiorOffChannel);
        result.put("fluid_collar_growth", outerRingGrowth);
        result.put("fluid_initial_unsupported_cells", initialUnsupported);
        result.put("fluid_final_unsupported_cells", unsupported);
        return result;
    }

    private record Section(int sourceX, int sourceZ, int targetX, int targetZ) {
        boolean acrossX() { return Math.abs(sourceZ - targetZ) > Math.abs(sourceX - targetX); }
        int x(int d) { return Math.floorDiv(sourceX + targetX, 2) + (acrossX() ? d : 0); }
        int z(int d) { return Math.floorDiv(sourceZ + targetZ, 2) + (acrossX() ? 0 : d); }
        int downstream() { return Integer.signum(acrossX() ? targetZ - sourceZ : targetX - sourceX); }
    }

    private int verifySplit(Map<BlockPos, Integer> water) {
        var section = new Section(fixture.sourceX(), fixture.sourceZ(), fixture.targetX(), fixture.targetZ());
        var wet = new HashSet<Long>();
        for (BlockPos pos : water.keySet()) wet.add(columnKey(pos.getX(), pos.getZ()));
        int left = -10, right = -10;
        for (int d = -9; d <= 9; d++) {
            if (!wet.contains(columnKey(section.x(d), section.z(d)))) continue;
            if (left == -10 || d == left + 1) left = d;
            else if (right == -10) right = d;
        }
        require(left >= -9 && right > left + 1, "Two branches must straddle dry land");
        for (int d = left + 1; d < right; d++) {
            int x = section.x(d), z = section.z(d);
            var column = engine.projectColumn(x, z);
            var state = level.getBlockState(new BlockPos(x, column.mineralGroundTopY(), z));
            require(state.is(com.geolab.GeoLabRockBlocks.depositBlock(
                    com.geolab.worldgen.geology.ScientificDepositType.ALLUVIAL_GRAVEL)),
                    "A dry island must have native alluvial gravel");
        }
        for (int d : new int[]{left, right}) {
            int x = section.x(d), z = section.z(d);
            require(reaches(wet, x, z, fixture.sourceX(), fixture.sourceZ(), section.acrossX(), -section.downstream())
                            && reaches(wet, x, z, fixture.targetX(), fixture.targetZ(), section.acrossX(), section.downstream()),
                    "Each arm must connect to both its source and its downstream reunion");
        }
        return right - left - 1;
    }

    private static boolean reaches(Set<Long> wet, int x, int z, int tx, int tz, boolean acrossX, int direction) {
        var todo = new ArrayDeque<BlockPos>();
        var visited = new HashSet<Long>();
        todo.add(new BlockPos(x, 0, z));
        while (!todo.isEmpty()) {
            var p = todo.removeFirst();
            long key = columnKey(p.getX(), p.getZ());
            if (!wet.contains(key) || !visited.add(key)) continue;
            if (p.getX() == tx && p.getZ() == tz) return true;
            todo.add(acrossX ? p.east() : p.south());
            todo.add(acrossX ? p.west() : p.north());
            todo.add(acrossX ? p.offset(0, 0, direction) : p.offset(direction, 0, 0));
        }
        return false;
    }

    private Map<BlockPos, Integer> snapshot() {
        Map<BlockPos, Integer> result = new HashMap<>();
        var cursor = new BlockPos.MutableBlockPos();
        for (int z = fixture.minZ(); z <= fixture.maxZ(); z++) {
            for (int x = fixture.minX(); x <= fixture.maxX(); x++) {
                for (int y = minY; y <= maxY; y++) {
                    cursor.set(x, y, z);
                    var state = level.getFluidState(cursor);
                    if (state.is(FluidTags.WATER)) result.put(cursor.immutable(), state.getAmount());
                }
            }
        }
        return result;
    }

    private int unsupported(Set<BlockPos> positions) {
        int count = 0;
        for (BlockPos pos : positions) {
            BlockPos below = pos.below();
            if (!level.getFluidState(below).is(FluidTags.WATER)
                    && level.getBlockState(below).getCollisionShape(level, below).isEmpty()) count++;
        }
        return count;
    }

    private boolean nearEndpoint(BlockPos pos) {
        return Math.abs(pos.getX() - fixture.sourceX()) + Math.abs(pos.getZ() - fixture.sourceZ()) <= 3
                || Math.abs(pos.getX() - fixture.targetX()) + Math.abs(pos.getZ() - fixture.targetZ()) <= 3;
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("V6 native fluid probe: " + message);
    }
}
