package com.geolab.qa.materials;

import com.geolab.worldgen.height.lighting.ScientificSkyLightPipeline;
import com.geolab.worldgen.height.lighting.ScientificBlockLightProbeSource;
import com.geolab.worldgen.height.lighting.ScientificSkyLightRuntime;
import com.geolab.worldgen.height.lighting.ScientificSkyLightStorage;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.lighting.SkyLightEngine;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;
import net.minecraft.world.level.material.FluidState;

/** Exact old-loop oracle and optional real FML-transformed source-pass gate. */
public final class ScientificSkySourceEventsProbe {
    private static final ChunkPos POS = new ChunkPos(-2, 3);
    private static long checks;
    private static int cases;

    private ScientificSkySourceEventsProbe() {}

    /** Standalone synthetic evidence, not a substitute for verifyTransformed(). */
    public static void main(String[] args) throws Exception {
        checks = 0;
        cases = 0;
        for (int base : new int[] {-128, 0, 256, 380}) {
            for (int fixture = 0; fixture < 48; fixture++) {
                Fixture f = new Fixture(base, fixture);
                MemoryStorage actual = f.memory(true), expected = f.memory(false);
                List<TallBlockLightNodes.Propagation> oracle = oldSources(f, expected);
                ScientificSkyLightPipeline pipeline = new ScientificSkyLightPipeline(actual, f.getter);
                pipeline.sources(POS);
                compare(f, actual, expected, drain(pipeline), oracle);
                check(actual.enableCalls == 1, "Existing center must be enabled exactly once");
                check(f.center.reads == 256, "Center heights must be captured exactly once per column");
                for (int edge = 0; edge < 4; edge++) check(f.edges[edge].reads == (f.edgeMissing(edge) ? 0 : 16),
                        "Each available neighbor must supply only its 16 touching columns");
                if (fixture == 0) check(actual.bulkCalls == 4 && actual.voxelWrites == 0,
                        "Whole-source sections must avoid all source voxel writes");
                if (fixture == 1) check(actual.bulkCalls == 2 && actual.voxelWrites == 12 * 256,
                        "Partial-source layer must retain exact per-voxel write fallback");
                if (fixture == 10) check(actual.bulkCalls == 0 && actual.voxelWrites == 4 * 4096,
                        "Storage declining whole-section fill must retain all voxel writes");
            }
        }
        absentCenter();
        System.out.println("SCIENTIFIC_SKY_SOURCE_EVENTS_OK checks=" + checks + " cases=" + cases
                + " exact_order_masks_nibbles=true center_reads=256 outer_reads=64"
                + " whole_partial_missing_layers=true null_enable_semantics=true actual_world=false");
    }

    /** Parent's existing FML QA runner should call this after registry bootstrap. */
    public static void verifyTransformed() throws Exception {
        checks = 0;
        cases = 0;
        for (int base : new int[] {-128, 0, 256, 380}) for (int fixture = 0; fixture < 16; fixture++) {
            Fixture f = new Fixture(base, fixture);
            RealStorage real = new RealStorage(f);
            check((Object) real instanceof ScientificSkyLightStorage,
                    "FML must transform LayerLightSectionStorage before source-pass verification");
            ScientificSkyLightStorage actual = (ScientificSkyLightStorage) (Object) real;
            MemoryStorage expected = f.memory(false);
            List<TallBlockLightNodes.Propagation> oracle = oldSources(f, expected);
            ScientificSkyLightPipeline pipeline = new ScientificSkyLightPipeline(actual, f.getter);
            pipeline.sources(POS);
            compare(f, actual, expected, drain(pipeline), oracle);
        }
        // The engine wrapper must retain enable-on-missing without enqueuing a source.
        Fixture f = new Fixture(0, 0);
        f.getter.centerMissing = true;
        String prior = System.getProperty("geolab.tallRegistryProbe");
        try {
            System.setProperty("geolab.tallRegistryProbe", "true");
            SkyLightEngine engine = new SkyLightEngine(f.getter);
            check((Object) engine instanceof ScientificSkyLightRuntime, "FML must transform LightEngine");
            check(((ScientificSkyLightRuntime) (Object) engine).geolab$propagateScientificSkySources(POS),
                    "Scientific wrapper must handle absent center");
            Field engineStorage = LightEngine.class.getDeclaredField("storage");
            engineStorage.setAccessible(true);
            check(((ScientificSkyLightStorage) engineStorage.get(engine)).geolab$lightOnSky(node(0, 0, 0)),
                    "Transformed engine wrapper must actually enable an absent center column");
        } finally {
            if (prior == null) System.clearProperty("geolab.tallRegistryProbe");
            else System.setProperty("geolab.tallRegistryProbe", prior);
        }
        System.out.println("SCIENTIFIC_SKY_SOURCE_EVENTS_FML_OK checks=" + checks + " cases=" + cases
                + " transformed_storage_engine=true exact_order_masks_nibbles=true actual_world=false");
    }

    private static void absentCenter() throws Exception {
        Fixture f = new Fixture(0, 0);
        f.getter.centerMissing = true;
        MemoryStorage storage = f.memory(true);
        ScientificSkyLightPipeline pipeline = new ScientificSkyLightPipeline(storage, f.getter);
        pipeline.sources(POS);
        check(storage.enableCalls == 0 && drain(pipeline).isEmpty(),
                "Direct sources call with missing center must remain a no-op");
        pipeline.enableAndSources(POS);
        check(storage.enableCalls == 1 && drain(pipeline).isEmpty(),
                "Engine source wrapper with missing center must enable once without source events");
        pipeline.enable(POS, false);
        check(storage.enableCalls == 2 && !storage.enabled, "Direct disable must remain intact");
    }

    private static List<TallBlockLightNodes.Propagation> oldSources(Fixture f, MemoryStorage storage) {
        // Independent verbatim-shaped pre-optimization loops, including MIN - 1 overflow.
        storage.geolab$enableSky(node(f.base * 16, 0, 0), true);
        int highestNonSourceY = Arrays.stream(f.center.heights).max().orElseThrow() - 1;
        int bottomFill = Math.max(f.base, Math.floorDiv(highestNonSourceY, 16) + 1);
        for (int sy = f.base + 3; sy >= bottomFill; sy--)
            storage.geolab$fillSkyIfEmpty(SectionPos.asLong(POS.x(), sy, POS.z()));
        List<TallBlockLightNodes.Propagation> events = new ArrayList<>();
        for (int sy = f.base + 3; sy >= f.base; sy--) {
            int min = sy * 16, max = min + 15;
            if (!storage.geolab$storesSky(node(min, 0, 0))) continue;
            boolean below = false;
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int low = f.center.heights[z * 16 + x];
                if (low > max || !storage.geolab$storesSky(node(min, x, z))) continue;
                int n = z == 0 ? f.edge(0, x, 15) : f.center.heights[(z - 1) * 16 + x];
                int s = z == 15 ? f.edge(1, x, 0) : f.center.heights[(z + 1) * 16 + x];
                int w = x == 0 ? f.edge(2, 15, z) : f.center.heights[z * 16 + x - 1];
                int e = x == 15 ? f.edge(3, 0, z) : f.center.heights[z * 16 + x + 1];
                for (int y = max; y >= Math.max(min, low); y--) {
                    TallBlockLightNodes.Node p = node(y, x, z);
                    if (!storage.geolab$storesSky(p)) continue;
                    storage.geolab$setSky(p, 15);
                    if (y == low || y < n || y < s || y < w || y < e)
                        events.add(new TallBlockLightNodes.Propagation(p,
                                LightEngine.QueueEntry.increaseSkySourceInDirections(
                                        y == low, y < n, y < s, y < w, y < e)));
                }
                if (low < min) below = true;
            }
            if (!below) break;
        }
        return events;
    }

    private static List<TallBlockLightNodes.Propagation> drain(ScientificSkyLightPipeline pipeline) throws Exception {
        Field field = ScientificSkyLightPipeline.class.getDeclaredField("nodes");
        field.setAccessible(true);
        TallBlockLightNodes nodes = (TallBlockLightNodes) field.get(pipeline);
        List<TallBlockLightNodes.Propagation> events = new ArrayList<>();
        TallBlockLightNodes.Propagation event;
        while ((event = nodes.pollIncrease()) != null) events.add(event);
        check(nodes.pollDecrease() == null && nodes.pollCheck() == null,
                "Source pass must not add decrease or check work");
        return events;
    }

    private static void compare(Fixture f, ScientificSkyLightStorage actual, MemoryStorage expected,
            List<TallBlockLightNodes.Propagation> events, List<TallBlockLightNodes.Propagation> oracle) {
        cases++;
        check(events.size() == oracle.size(), "Source event count differs in fixture " + f.fixture);
        for (int i = 0; i < oracle.size(); i++) check(events.get(i).equals(oracle.get(i)),
                "Source queue order/node/QueueEntry differs at index " + i);
        for (int sy = f.base; sy < f.base + 4; sy++) for (int z = 0; z < 16; z++)
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                TallBlockLightNodes.Node n = node(sy * 16 + y, x, z);
                check(actual.geolab$storesSky(n) == expected.geolab$storesSky(n), "Layer presence differs");
                check(actual.geolab$storedSky(n) == expected.geolab$storedSky(n), "Source nibble differs");
            }
    }

    private static TallBlockLightNodes.Node node(int y, int x, int z) {
        return new TallBlockLightNodes.Node(POS.getMinBlockX() + x, y, POS.getMinBlockZ() + z);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class Sources extends ChunkSkyLightSources {
        final int[] heights = new int[256];
        int reads;
        Sources() { super(new EmptyLevel()); }
        @Override public int getLowestSourceY(int x, int z) { reads++; return heights[z * 16 + x]; }
        @Override public int getHighestLowestSourceY() { return Arrays.stream(heights).max().orElseThrow(); }
    }

    private static final class Fixture {
        final int base, fixture;
        final Sources center = new Sources();
        final Sources[] edges = {new Sources(), new Sources(), new Sources(), new Sources()};
        final Getter getter = new Getter(this);
        final Map<Integer, DataLayer> initial = new HashMap<>();
        Fixture(int base, int fixture) {
            this.base = base;
            this.fixture = fixture;
            Random r = new Random(0x5352434556454e54L + base * 131L + fixture);
            for (int i = 0; i < 256; i++) {
                center.heights[i] = switch (fixture) {
                    case 0, 2, 3, 4, 5, 6, 10, 11 -> Integer.MIN_VALUE;
                    case 1 -> base * 16 + 20;
                    case 7 -> base * 16;
                    case 8 -> Integer.MAX_VALUE;
                    case 9 -> base * 16 + 64;
                    default -> r.nextInt(12) == 0 ? Integer.MIN_VALUE : base * 16 + r.nextInt(97) - 16;
                };
                for (Sources edge : edges) edge.heights[i] = fixture == 11 ? Integer.MAX_VALUE
                        : fixture == 0 ? Integer.MIN_VALUE
                        : r.nextBoolean() ? Integer.MIN_VALUE : base * 16 + r.nextInt(97) - 16;
            }
            for (int sy = base; sy < base + 4; sy++) {
                if ((fixture == 3 && sy == base + 2) || (fixture > 11 && r.nextInt(5) == 0)) continue;
                DataLayer layer = new DataLayer(fixture == 4 ? 15 : 0);
                if (fixture != 4 && fixture != 5) for (int x = 0; x < 16; x++)
                    for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
                        layer.set(x, y, z, r.nextInt(16));
                initial.put(sy, layer);
            }
        }
        boolean edgeMissing(int edge) { return fixture == 2 || fixture == 6 && edge % 2 == 0; }
        int edge(int edge, int x, int z) {
            return edgeMissing(edge) ? Integer.MIN_VALUE : edges[edge].heights[z * 16 + x];
        }
        MemoryStorage memory(boolean bulk) { return new MemoryStorage(this, bulk && fixture != 10); }
    }

    private static final class Getter implements LightChunkGetter, ScientificBlockLightProbeSource {
        final Fixture fixture;
        boolean centerMissing;
        Getter(Fixture fixture) { this.fixture = fixture; }
        @Override public BlockGetter getLevel() { return new EmptyLevel(); }
        @Override public LightChunk getChunkForLighting(int x, int z) {
            Sources sources;
            if (x == POS.x() && z == POS.z()) {
                if (centerMissing) return null;
                sources = fixture.center;
            } else {
                int edge = x == POS.x() && z == POS.z() - 1 ? 0
                        : x == POS.x() && z == POS.z() + 1 ? 1
                        : x == POS.x() - 1 && z == POS.z() ? 2
                        : x == POS.x() + 1 && z == POS.z() ? 3 : -1;
                if (edge == -1 || fixture.edgeMissing(edge)) return null;
                sources = fixture.edges[edge];
            }
            return (LightChunk) Proxy.newProxyInstance(LightChunk.class.getClassLoader(),
                    new Class<?>[] {LightChunk.class}, (proxy, method, args) -> {
                        if (method.getName().equals("getSkyLightSources")) return sources;
                        throw new AssertionError("Source-only pass unexpectedly requested " + method.getName());
                    });
        }
    }

    private static final class EmptyLevel implements BlockGetter {
        @Override public int getMinY() { return -2048; }
        @Override public int getHeight() { return 8192; }
        @Override public BlockEntity getBlockEntity(BlockPos p) { throw new AssertionError("World read"); }
        @Override public BlockState getBlockState(BlockPos p) { throw new AssertionError("World read"); }
        @Override public FluidState getFluidState(BlockPos p) { throw new AssertionError("World read"); }
    }

    private static final class MemoryStorage implements ScientificSkyLightStorage {
        final Fixture f;
        final boolean bulk;
        final Map<Integer, DataLayer> layers = new HashMap<>();
        int enableCalls, bulkCalls, voxelWrites;
        boolean enabled;
        MemoryStorage(Fixture f, boolean bulk) {
            this.f = f;
            this.bulk = bulk;
            f.initial.forEach((sy, layer) -> layers.put(sy, layer.copy()));
        }
        @Override public boolean geolab$storesSky(TallBlockLightNodes.Node n) { return layers.containsKey(n.y() >> 4); }
        @Override public int geolab$storedSky(TallBlockLightNodes.Node n) {
            DataLayer layer = layers.get(n.y() >> 4);
            return layer == null ? 0 : layer.get(n.localX(), n.localY(), n.localZ());
        }
        @Override public void geolab$setSky(TallBlockLightNodes.Node n, int value) {
            voxelWrites++;
            DataLayer layer = layers.get(n.y() >> 4);
            if (layer != null) layer.set(n.localX(), n.localY(), n.localZ(), value);
        }
        @Override public boolean geolab$fillSkySourceSection(long section) {
            if (!bulk) return false;
            DataLayer layer = layers.get(SectionPos.y(section));
            if (layer == null) return false;
            bulkCalls++;
            layer.fill(15);
            return true;
        }
        @Override public void geolab$fillSkyIfEmpty(long section) {
            DataLayer layer = layers.get(SectionPos.y(section));
            if (layer != null && layer.isEmpty()) layer.fill(15);
        }
        @Override public void geolab$enableSky(TallBlockLightNodes.Node n, boolean on) { enableCalls++; enabled = on; }
        @Override public int geolab$bottomSectionY() { return f.base; }
        @Override public int geolab$topSectionY(TallBlockLightNodes.Node n) { return f.base + 4; }
        @Override public boolean geolab$lightOnSky(TallBlockLightNodes.Node n) { return enabled; }
        @Override public int geolab$visibleSky(TallBlockLightNodes.Node n, int maxY) { return geolab$storedSky(n); }
        @Override public boolean geolab$hasLightDataAtOrBelow(int sy) { return sy >= f.base; }
        @Override public boolean geolab$isAboveData(long section) { return SectionPos.y(section) >= f.base + 4; }
        @Override public void geolab$flushSky(LightEngine<?, ?> engine) { throw new AssertionError("No propagation in source-pass gate"); }
        @Override public boolean geolab$inconsistentSky() { return false; }
    }

    private static final class RealStorage extends SkyLightSectionStorage {
        RealStorage(Fixture f) throws Exception {
            super(f.getter);
            Field mapField = LayerLightSectionStorage.class.getDeclaredField("updatingSectionData");
            mapField.setAccessible(true);
            DataLayerStorageMap<?> map = (DataLayerStorageMap<?>) mapField.get(this);
            Field low = map.getClass().getDeclaredField("currentLowestY");
            Field tops = map.getClass().getDeclaredField("topSections");
            low.setAccessible(true);
            tops.setAccessible(true);
            low.setInt(map, f.base);
            Long2IntOpenHashMap topMap = (Long2IntOpenHashMap) tops.get(map);
            topMap.defaultReturnValue(f.base);
            topMap.put(SectionPos.getZeroNode(POS.x(), POS.z()), f.base + 4);
            f.initial.forEach((sy, layer) -> map.setLayer(SectionPos.asLong(POS.x(), sy, POS.z()), layer.copy()));
            map.clearCache();
        }
    }
}
