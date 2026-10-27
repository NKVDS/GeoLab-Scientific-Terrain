package com.geolab.qa.clienthooks;

import com.geolab.GeoLab;
import com.geolab.client.ScientificRenderSectionStorage;
import com.geolab.worldgen.height.TallWorldSpec;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.lang.ref.Reference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.client.RotatingSectionStorage;
import net.minecraft.client.renderer.chunk.CompiledSectionMesh;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Native CPU values with an allocated-fields dispatcher, never a renderer or GPU device. */
public final class NativeRenderAllocationProbe {
    private static final int MIN = TallWorldSpec.MIN_Y >> 4;
    private static final int MAX = TallWorldSpec.MAX_BLOCK_Y >> 4;
    private static int checks;

    private NativeRenderAllocationProbe() {}

    public static void onGather(GatherDataEvent.Client event) {
        try {
            if (!Boolean.getBoolean("geolab.tallClientClassProbe") || !Path.of("").toAbsolutePath()
                    .getFileName().toString().equals("run-tall-client-class-probe"))
                throw new IllegalStateException("Native allocation probe requires isolated client datagen");
            ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
            require(bean.isThreadAllocatedMemorySupported(), "JVM must support allocation counters");
            if (!bean.isThreadAllocatedMemoryEnabled()) bean.setThreadAllocatedMemoryEnabled(true);
            SectionRenderDispatcher dispatcher = dispatcher();
            // Warm class initialization outside measured allocation intervals.
            var warmup = new ScientificRenderSectionStorage<>(2, MIN, MAX,
                    (index, node) -> dispatcher.new RenderSection(index, node));
            warmup.repositionCenter(SectionPos.of(0, 62, 0));
            verifyLifecycle(dispatcher);
            measure(bean, dispatcher, false, 8);
            for (int radius : new int[] {8, 16, 32}) measure(bean, dispatcher, true, radius);
            Path product = Path.of(GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            require(Files.isRegularFile(product) && product.toString().endsWith(".jar"), "Packaged product required");
            String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(product)));
            GeoLab.LOGGER.info("GEOLAB_NATIVE_RENDER_ALLOCATION_OK assertions={} sha256={} scope=native_cpu_sections_allocated_fields_dispatcher game_window=false gpu=false live_world=false retained_heap=unmeasured fps=unmeasured", checks, sha);
        } catch (Exception failure) {
            throw new IllegalStateException("GEOLAB_NATIVE_RENDER_ALLOCATION_FAILED", failure);
        }
    }

    private static void measure(ThreadMXBean bean, SectionRenderDispatcher dispatcher, boolean bounded, int radius) {
        int[] created = {0};
        RotatingSectionStorage.ValueCreator<SectionRenderDispatcher.RenderSection> creator = (index, node) -> {
            created[0]++;
            return dispatcher.new RenderSection(index, node);
        };
        long before = bean.getCurrentThreadAllocatedBytes();
        RotatingSectionStorage<SectionRenderDispatcher.RenderSection> storage = bounded
                ? new ScientificRenderSectionStorage<>(radius, MIN, MAX, creator)
                : new RotatingSectionStorage<>(radius, MIN, MAX, creator);
        long constructorBytes = bean.getCurrentThreadAllocatedBytes() - before;
        int expected = (2 * radius + 1) * (2 * radius + 1) * (bounded ? 2 * radius + 1 : 512);
        require(storage.size() == expected && created[0] == expected, "Native section constructor count");
        storage.repositionCenter(SectionPos.of(0, 62, 0));
        int moves = 32;
        before = bean.getCurrentThreadAllocatedBytes();
        for (int step = 1; step <= moves; step++) storage.repositionCenter(SectionPos.of(step, 62, 0));
        long motionBytes = bean.getCurrentThreadAllocatedBytes() - before;
        require(created[0] == expected, "Movement must reuse native section objects");
        require(storage.getValue(moves, 62, 0).getRenderOrigin().getX() == moves * 16, "Native render origin follows camera");
        GeoLab.LOGGER.info("GEOLAB_NATIVE_RENDER_ALLOCATION_SAMPLE bounded={} radius={} sections={} constructor_thread_bytes={} horizontal_moves={} motion_thread_bytes={} scope=allocation_not_retained_heap gpu=false", bounded, radius, expected, constructorBytes, moves, motionBytes);
        // Keep measured values reachable until after the second allocation sample.
        Reference.reachabilityFence(storage);
    }

    private static void verifyLifecycle(SectionRenderDispatcher dispatcher) {
        var storage = new ScientificRenderSectionStorage<>(2, MIN, MAX,
                (index, node) -> dispatcher.new RenderSection(index, node));
        storage.repositionCenter(SectionPos.of(0, 62, 0));
        var overlap = storage.getValue(0, 62, 0);
        var departing = storage.getValue(-2, 62, 0);
        CpuMesh overlapMesh = new CpuMesh();
        CpuMesh departingMesh = new CpuMesh();
        overlap.sectionMesh.set(overlapMesh);
        departing.sectionMesh.set(departingMesh);
        storage.repositionCenter(SectionPos.of(1, 62, 0));
        require(storage.getValue(0, 62, 0) == overlap && overlap.getSectionMesh() == overlapMesh
                && overlapMesh.closes == 0, "Overlap retains native mesh");
        require(storage.getValue(-2, 62, 0) == null && departingMesh.closes == 1
                && departing.getSectionMesh() == CompiledSectionMesh.UNCOMPILED,
                "Incoming slab resets departing native mesh exactly once");
        require(storage.getValue(3, 62, 0) == departing, "Native render object reused in incoming slab");
        CpuMesh incomingMesh = new CpuMesh();
        departing.sectionMesh.set(incomingMesh);
        storage.repositionCenter(SectionPos.of(1, 63, 0));
        require(departing.getSectionMesh() == incomingMesh && incomingMesh.closes == 0,
                "Vertical overlap retains native mesh");
        storage.repositionCenter(SectionPos.of(-1000, MAX, 2000));
        require(overlapMesh.closes == 1 && departingMesh.closes == 1 && incomingMesh.closes == 1,
                "Teleport closes each departing CPU mesh once");
        storage.forEach(SectionRenderDispatcher.RenderSection::reset);
        require(overlapMesh.closes == 1 && incomingMesh.closes == 1, "Final release does not double-close old mesh");
    }

    private static SectionRenderDispatcher dispatcher() throws Exception {
        // Native constructor initializes GPU buffers; only reset's CPU dependencies are populated here.
        Field singleton = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        Object unsafe = singleton.get(null);
        var result = (SectionRenderDispatcher) unsafe.getClass().getMethod("allocateInstance", Class.class)
                .invoke(unsafe, SectionRenderDispatcher.class);
        set(result, "copyLock", new ReentrantLock());
        set(result, "chunkUberBuffers", Map.of());
        return result;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void require(boolean passed, String message) {
        checks++;
        if (!passed) throw new IllegalStateException(message);
    }

    private static final class CpuMesh implements SectionMesh {
        private int closes;
        @Override public boolean facesCanSeeEachother(Direction from, Direction to) { return true; }
        @Override public void close() { closes++; }
    }
}
