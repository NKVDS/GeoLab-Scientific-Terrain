package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.causal.CausalDryCompiler;
import com.geolab.worldgen.causal.CausalDryNativeChunk;
import com.geolab.worldgen.causal.CausalDryNativeSection;
import com.geolab.worldgen.causal.CausalDryIdentityAttachment;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkTaskDispatcher;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.ConsecutiveExecutor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Real native executors/futures; fixed ticket rank, no world or ChunkHolder admission. */
final class CausalDryNativeThreadedLightProbe {
    private static int checks;

    static void verify(PalettedContainerFactory factory, net.minecraft.core.HolderLookup.Provider registries) throws Exception {
        checks = 0;
        CausalDryNativeStorageProbe.begin();
        String oldTall = System.getProperty("geolab.tallRegistryProbe");
        String oldQueue = System.getProperty("geolab.causalThreadedLightProbe");
        try {
            System.setProperty("geolab.tallRegistryProbe", "true");
            System.setProperty("geolab.causalThreadedLightProbe", "true");
            var program = CausalDryCompiler.compile(CausalDryNativeSectionProbe.fixture());
            for (var palette : CausalDryNativeSection.Palette.values()) {
                var tall = new CausalDryNativeLightProbe.Fixture(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
                var ordinary = new CausalDryNativeLightProbe.Fixture(-64, 384);
                for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
                    var source = CausalDryNativeChunk.realize(program.realize(x, z), palette, factory);
                    check(!source.publicationAuthorized(), "No causal world publication authority");
                    CausalDryIdentityAttachment.attach(program, source);
                    if (x == 0 && z == 0) CausalDryIdentityProbe.verify(program, source, factory, registries);
                    tall.add(source.chunk());
                    ordinary.add(CausalDryNativeLightProbe.translated(source.chunk(), factory));
                }
                try (var tallQueue = new Queue(tall); var ordinaryQueue = new Queue(ordinary)) {
                    prepare(tall, tallQueue);
                    prepare(ordinary, ordinaryQueue);
                    CausalDryNativeLightProbe.compare(tall, tallQueue.engine, ordinaryQueue.engine, true);
                    int roof = program.solidTopY(8, 8);
                    var plate = new BlockPos(8, roof + 40, 8);
                    edit(tall, tallQueue, plate, Blocks.STONE.defaultBlockState());
                    edit(ordinary, ordinaryQueue, plate.offset(0, -1536, 0), Blocks.STONE.defaultBlockState());
                    CausalDryNativeLightProbe.compare(tall, tallQueue.engine, ordinaryQueue.engine, false);
                    check(tallQueue.engine.getLayerListener(LightLayer.SKY).getLightValue(plate) == 0
                                    && tallQueue.engine.getLayerListener(LightLayer.SKY).getLightValue(plate.below()) == 14,
                            "Native ProtoChunk edit updates opaque sky sources");
                    edit(tall, tallQueue, plate, Blocks.AIR.defaultBlockState());
                    edit(ordinary, ordinaryQueue, plate.offset(0, -1536, 0), Blocks.AIR.defaultBlockState());
                    CausalDryNativeLightProbe.compare(tall, tallQueue.engine, ordinaryQueue.engine, true);
                    var torch = new BlockPos(8, roof + 1, 8);
                    edit(tall, tallQueue, torch, Blocks.TORCH.defaultBlockState());
                    edit(ordinary, ordinaryQueue, torch.offset(0, -1536, 0), Blocks.TORCH.defaultBlockState());
                    CausalDryNativeLightProbe.compare(tall, tallQueue.engine, ordinaryQueue.engine, false);
                    check(tallQueue.engine.getLayerListener(LightLayer.BLOCK).getLightValue(torch) == 14,
                            "Native ProtoChunk edit updates emission");
                    edit(tall, tallQueue, torch, Blocks.AIR.defaultBlockState());
                    edit(ordinary, ordinaryQueue, torch.offset(0, -1536, 0), Blocks.AIR.defaultBlockState());
                    CausalDryNativeLightProbe.compare(tall, tallQueue.engine, ordinaryQueue.engine, true);
                    for (var chunk : tall.chunks.values())
                        check(chunk.isLightCorrect() && chunk.getPersistedStatus() == ChunkStatus.INITIALIZE_LIGHT,
                                "Native light completion does not grant FULL");
                    check(!tallQueue.engine.hasLightWork() && !ordinaryQueue.engine.hasLightWork(), "Native light work drained");
                    CausalDryNativeStorageProbe.verify(factory, tall, tallQueue, registries, program, palette);
                }
            }
            GeoLab.LOGGER.info("CAUSAL_DRY_NATIVE_THREADED_LIGHT_OK checks={} palettes=2 causal_chunks=18 native_control_chunks=18 phases=5 compared_light_values=1966080 native_initialize_light=true native_light_chunk=true native_post_update_futures=true protochunk_edit_callbacks=true actual_executor_threads=true fixed_ticket_rank=true chunk_holder=false production=false full=false save_reopen=false client_rendered=false full_mc_chunks_per_second=UNMEASURED", checks);
            CausalDryNativeStorageProbe.report();
        } finally {
            restore("geolab.tallRegistryProbe", oldTall);
            restore("geolab.causalThreadedLightProbe", oldQueue);
        }
    }

    private static void prepare(CausalDryNativeLightProbe.Fixture fixture, Queue queue) {
        var initialized = new ArrayList<CompletableFuture<?>>();
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            var chunk = fixture.chunks.get(ChunkPos.pack(x, z));
            chunk.setPersistedStatus(ChunkStatus.INITIALIZE_LIGHT);
            chunk.setLightEngine(queue.engine);
            var future = queue.engine.initializeLight(chunk, false);
            check(!future.isDone() && !chunk.isLightCorrect(), "Initialization requires native queue update");
            initialized.add(future);
        }
        queue.await(CompletableFuture.allOf(initialized.toArray(CompletableFuture[]::new)));
        var lit = new ArrayList<CompletableFuture<?>>();
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            var chunk = fixture.chunks.get(ChunkPos.pack(x, z));
            var future = queue.engine.lightChunk(chunk, false);
            check(!future.isDone() && !chunk.isLightCorrect(), "Light-correct must wait for native post-update");
            lit.add(future);
        }
        queue.await(CompletableFuture.allOf(lit.toArray(CompletableFuture[]::new)));
        for (var chunk : fixture.chunks.values()) check(chunk.isLightCorrect(), "Native post-update marks completed light");
    }

    private static void edit(CausalDryNativeLightProbe.Fixture fixture, Queue queue, BlockPos pos, BlockState state) {
        var chunk = fixture.chunks.get(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4));
        chunk.setBlockState(pos, state, 0);
        queue.await(queue.engine.waitForPendingTasks(pos.getX() >> 4, pos.getZ() >> 4));
        check(!queue.engine.hasLightWork(), "Native ProtoChunk edit barrier drained");
    }

    static final class Queue implements AutoCloseable {
        private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> new Thread(r, "causal-light-qa"));
        private final ConsecutiveExecutor executor = new ConsecutiveExecutor(worker, "causal-light-qa");
        private final ChunkTaskDispatcher dispatcher = new ChunkTaskDispatcher(executor, worker);
        final ThreadedLevelLightEngine engine;
        Queue(CausalDryNativeLightProbe.Fixture fixture) {
            engine = new ThreadedLevelLightEngine(fixture, null, true, executor, dispatcher);
        }
        void await(CompletableFuture<?> future) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (System.nanoTime() < deadline) {
                engine.tryScheduleUpdate();
                try { future.get(10, TimeUnit.MILLISECONDS); return; }
                catch (TimeoutException pending) { /* The native server also schedules light updates repeatedly. */ }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("Native light wait interrupted", interrupted);
                } catch (java.util.concurrent.ExecutionException failed) {
                    throw new AssertionError("Native light future failed", failed.getCause());
                }
            }
            throw new AssertionError("Native light queue did not complete in 15 seconds");
        }
        @Override public void close() {
            engine.close();
            dispatcher.close();
            worker.shutdown();
            try {
                if (!worker.awaitTermination(15, TimeUnit.SECONDS)) {
                    worker.shutdownNow();
                    throw new AssertionError("Native light fixture worker failed to terminate");
                }
            } catch (InterruptedException interrupted) {
                worker.shutdownNow();
                Thread.currentThread().interrupt();
                throw new AssertionError("Native light worker termination interrupted", interrupted);
            }
        }
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key); else System.setProperty(key, value);
    }
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
