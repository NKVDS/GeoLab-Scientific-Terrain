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
    private final Set<BlockPos> plants=new HashSet<>();

    V6NativeFluidProbe(ServerLevel level, V6PipelineEngine engine, boolean reopened, Fixture fixture) {
        this.level = level;
        this.engine = engine;
        this.reopened = reopened;
        this.fixture = fixture;
    }

    private static Fixture reach(int cx,int cz,int step,int x,int z,int tx,int tz) {
        var route = new ArrayList<ChunkPos>();
        for (int dx=-step;dx<=step;dx+=step) for (int dz=-step;dz<=step;dz+=step)
            route.add(new ChunkPos(cx+dx,cz+dz));
        return new Fixture(x,z,tx,tz,(cx-step-1)*16,(cx+step+2)*16-1,
                (cz-step-1)*16,(cz+step+2)*16-1,List.copyOf(route));
    }

    static Fixture locate(V6PipelineEngine engine) {
        boolean tributary=Boolean.getBoolean("geolab.v6FluidTributary");
        if (engine.identity().worldSeed()==4293595612900914243L) {
            if (tributary) return reach(3,-70,2,66,-1090,48,-1151);
            if (Boolean.getBoolean("geolab.v6FluidOutlet")) return reach(19,-40,2,302,-636,293,-641);
            return reach(4,-42,2,75,-695,60,-625);
        }
        if (engine.identity().worldSeed()==-3788939384591287680L) {
            if (engine.identity().usesCatchmentJudgment()) {
                // Across the lateral inlet, actual receiving bed and next trunk step.
                return reach(26,27,2,394,417,445,467);
            }
            if (engine.identity().usesRangeNetwork()) {
                return reach(191,-45,2,riverX(engine,-745,true),-745,riverX(engine,-698,false),-698);
            }
            if (tributary) return reach(-45,45,1,-716,724,-719,721);
            // The inlet extends to (711,1352). Keep a dry collar around the whole reach.
            return reach(41,81,3,625,1259,618,1254);
        }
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

    private static int riverX(V6PipelineEngine engine,int z,boolean edge) {
        for (int x=3030;x<=3098;x++) {
            var col=engine.projectColumn(x,z);
            if (col.hasFlowingWater() && col.subsystemId().equals("MOUNTAIN_VALLEY")
                    && (!edge || col.waterSurfaceY()-col.solidOrIceTopY()==1)) return x;
        }
        throw new IllegalStateException("Missing regional river at z="+z);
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
                if (column.plant()!=com.geolab.worldgen.v6.spi.V6ColumnProfile.Plant.NONE) {
                    var pos=new BlockPos(x,column.topY(),z);
                    var state=level.getBlockState(pos);
                    require(state.equals(com.geolab.worldgen.v6.carrier.V6BlockPalette.INSTANCE.plant(column.plant()))
                            && state.canSurvive(level,pos),"Unsupported or absent native plant "+column.plant()+" at "+pos);
                    plants.add(pos);
                }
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
            if (!intendedWetColumns.contains(columnKey(pos.getX(), pos.getZ()))) continue;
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
        int inChannelSteps = 0;
        int verticalEscape = 0;
        for (BlockPos pos : after.keySet()) {
            if (pos.getY() == minY || pos.getY() == maxY) verticalEscape++;
            if (initial.containsKey(pos)) continue;
            newCells++;
            boolean outer = pos.getX() < fixture.minX() + 2 || pos.getX() > fixture.maxX() - 2
                    || pos.getZ() < fixture.minZ() + 2 || pos.getZ() > fixture.maxZ() - 2;
            if (outer) {
                boolean drop=false;
                if (engine.identity().usesRangeNetwork() && intendedWetColumns.contains(columnKey(pos.getX(),pos.getZ()))
                        && initial.containsKey(pos.below())) {
                    for (var src:List.of(pos.north(),pos.south(),pos.east(),pos.west()))
                        if (initial.containsKey(src)) drop=true;
                }
                LOGGER.info("GEOLAB_V6_OUTER_CELL pos={} inside_initial_step={}",pos,drop);
                if (drop) inChannelSteps++; else outerRingGrowth++;
            }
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
        require(boundaryFlux==0,"Water left the receiving channel");
        var finalColumns=new HashSet<Long>();
        for (var pos:after.keySet()) finalColumns.add(columnKey(pos.getX(),pos.getZ()));
        long dried=flowingColumns.stream().filter(p->!finalColumns.contains(p)).count();
        require(dried==0,"Native updates left dry channels: "+dried);
        boolean monsoon=engine.identity().worldSeed()==4293595612900914243L;
        boolean pond=engine.identity().worldSeed()==-3788939384591287680L;
        boolean tributary=Boolean.getBoolean("geolab.v6FluidTributary");
        if (monsoon && tributary) {
            require(after.containsKey(new BlockPos(49,2189,-1151)) && after.containsKey(new BlockPos(49,2189,-1152)),
                    "Backwater disconnected from the pond");
        }
        if (pond && !tributary && !engine.identity().usesRangeNetwork()) {
            require(initial.containsKey(new BlockPos(618,1200,1253)) && after.containsKey(new BlockPos(618,1200,1253)),
                    "Native pond lost contact with the inflow");
            require(!after.containsKey(new BlockPos(619,1200,1252)), "Native pond breached its northern bank");
        }
        int gravelWidth=0;
        if (!monsoon && !pond) {
            gravelWidth=verifySplit(initial);
            require(verifySplit(after)==gravelWidth, "Water eroded the separating bar during native ticks");
        } else {
            verifyContinuity(initial);
            verifyContinuity(after);
        }
        Map<String, Object> result = new HashMap<>();
        if (engine.identity().usesRangeNetwork() && pond) {
            require(!plants.isEmpty(),"No riparian plants");
            for (var pos:plants) {
                var state=level.getBlockState(pos);
                require(!state.isAir() && state.canSurvive(level,pos),"Plant lost after fluid updates at "+pos);
            }
            result.put("native_plants",plants.size());
        }
        result.put("fluid_dried_columns",dried);
        result.put("fluid_connected_branches", monsoon || pond ? 1 : 2);
        long initialCurrent=initial.values().stream().filter(n->n<8).count();
        long finalCurrent=after.values().stream().filter(n->n<8).count();
        if (monsoon || pond) require(initialCurrent>0 && finalCurrent>0,"No native moving water after updates");
        result.put("fluid_non_source_initial",initialCurrent);
        result.put("fluid_non_source_final",finalCurrent);
        result.put("fluid_gravel_bar_width", gravelWidth);
        result.put("fluid_test_ticks", 200);
        result.put("fluid_world_reopened", reopened);
        String name="seed73_Dc43_ImC_w";
        if (pond) name=tributary ? "Do45_ImA_f_head" : "Do45_ImA_f_pond";
        if (pond && engine.identity().usesRangeNetwork()) name="Do45_ImA_f_range";
        if (pond && engine.identity().usesCatchmentJudgment()) name="Do45_ImA_f_junction";
        if (monsoon) name=tributary ? "C28_ImA_w_backwater" :
                Boolean.getBoolean("geolab.v6FluidOutlet") ? "C28_ImA_w_outlet" : "C28_ImA_w_creek";
        result.put("fluid_fixture",name);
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
        result.put("fluid_in_channel_step_growth", inChannelSteps);
        result.put("fluid_initial_unsupported_cells", initialUnsupported);
        result.put("fluid_final_unsupported_cells", unsupported);
        return result;
    }

    private void verifyContinuity(Map<BlockPos,Integer> snapshot) {
        var wet=new HashSet<Long>();
        for (var pos:snapshot.keySet()) {
            long id=columnKey(pos.getX(),pos.getZ());
            if (flowingColumns.contains(id)) wet.add(id);
        }
        var work=new ArrayDeque<BlockPos>();
        require(wet.remove(columnKey(fixture.sourceX(),fixture.sourceZ())),"Dry source");
        work.add(new BlockPos(fixture.sourceX(),0,fixture.sourceZ()));
        while (!work.isEmpty()) {
            var p=work.remove();
            if (p.getX()==fixture.targetX() && p.getZ()==fixture.targetZ()) return;
            for (var n:List.of(p.north(),p.south(),p.west(),p.east()))
                if (wet.remove(columnKey(n.getX(),n.getZ()))) work.add(n);
        }
        throw new IllegalStateException("Native water does not reach the downstream witness");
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
                    if (state.is(FluidTags.WATER)) result.put(cursor.immutable(), state.isSource() ? 8 : state.getAmount()%8);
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
