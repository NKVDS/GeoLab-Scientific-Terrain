package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.v5.S2MaterialAwareRunoffHistory;
import com.geolab.worldgen.v5.S2SeededPipeline;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Head-to-head wall-clock throughput &amp; memory footprint benchmark comparing:
 * <ul>
 *   <li>Legacy {@code v15} ({@code s2-material-aware-headwater-incision-v15}) nested patch chains</li>
 *   <li>V5 Wave-1 {@code v16} ({@code s2-layered-field-dag-v16}) {@code 128m x 128m} {@link S2MacroPatchEngine}</li>
 * </ul>
 * over a contiguous {@code 16 x 16 = 256} chunk alpine region ({@code 65,536} 1m voxel columns).
 */
public final class MacroPatchThroughputBenchmark {

    public static void main(String[] args) throws Exception {
        long seed = 20261115L;
        int chunkGridSide = 16; // 16 x 16 = 256 chunks (256m x 256m = 4 MacroPatches)
        int totalChunks = chunkGridSide * chunkGridSide;

        // Warmup V5 v16 MacroPatch DAG
        S2MacroPatchEngine v16Warm = S2MacroPatchEngine.createDefault(seed ^ 0x55AA55AAL);
        for (int cz = 0; cz < 8; cz++) {
            for (int cx = 0; cx < 8; cx++) {
                v16Warm.projectChunkColumns(cx, cz);
            }
        }

        // Benchmark V5 v16 Cold->Warm 256-chunk generation
        S2MacroPatchEngine v16 = S2MacroPatchEngine.createDefault(seed);
        long checksum16 = 0L;
        long t0 = System.nanoTime();
        for (int cz = 0; cz < chunkGridSide; cz++) {
            for (int cx = 0; cx < chunkGridSide; cx++) {
                ColumnHorizons[] cols = v16.projectChunkColumns(cx, cz);
                checksum16 += cols[0].groundTop() + cols[255].top();
            }
        }
        long v16Nanos = System.nanoTime() - t0;
        double v16TotalMs = v16Nanos / 1_000_000.0;
        double v16MsPerChunk = v16TotalMs / totalChunks;
        long retainedBytes = v16.cacheMetrics().retainedBytes();

        // Benchmark Legacy v15 over a representative 8 x 8 = 64 chunk subset (since v15 is much slower!)
        Method buildMethod = S2SeededPipeline.class.getDeclaredMethod("build", long.class, String.class);
        buildMethod.setAccessible(true);
        Method projectMethod = S2SeededPipeline.class.getDeclaredMethod(
                "project", S2SeededPipeline.Pipeline.class, int.class, int.class);
        projectMethod.setAccessible(true);

        S2SeededPipeline.Pipeline v15Warm = (S2SeededPipeline.Pipeline) buildMethod.invoke(
                null, seed ^ 0x55AA55AAL, S2MaterialAwareRunoffHistory.VERSION);
        for (int z = 0; z < 16; z += 4) {
            for (int x = 0; x < 16; x += 4) {
                projectMethod.invoke(null, v15Warm, x, z);
            }
        }

        int v15Side = 8; // 8 x 8 = 64 chunks = 16,384 columns
        int v15Chunks = v15Side * v15Side;
        S2SeededPipeline.Pipeline v15 = (S2SeededPipeline.Pipeline) buildMethod.invoke(
                null, seed, S2MaterialAwareRunoffHistory.VERSION);
        long checksum15 = 0L;
        long t1 = System.nanoTime();
        for (int cz = 0; cz < v15Side; cz++) {
            int baseZ = cz * 16;
            for (int cx = 0; cx < v15Side; cx++) {
                int baseX = cx * 16;
                for (int lz = 0; lz < 16; lz++) {
                    for (int lx = 0; lx < 16; lx++) {
                        S2SeededPipeline.Projection p = (S2SeededPipeline.Projection)
                                projectMethod.invoke(null, v15, baseX + lx, baseZ + lz);
                        checksum15 += p.top();
                    }
                }
            }
        }
        long v15Nanos = System.nanoTime() - t1;
        double v15TotalMs = v15Nanos / 1_000_000.0;
        double v15MsPerChunk = v15TotalMs / v15Chunks;
        double speedup = v15MsPerChunk / Math.max(1e-6, v16MsPerChunk);

        System.out.printf(Locale.ROOT,
                "MACRO_PATCH_BENCHMARK_OK v16_chunks=%d v16_total_ms=%.2f v16_ms_per_chunk=%.4f "
                        + "v16_retained_kb=%.2f v15_chunks=%d v15_ms_per_chunk=%.4f speedup=%.2fx "
                        + "(checksums=%d,%d)%n",
                totalChunks, v16TotalMs, v16MsPerChunk,
                retainedBytes / 1024.0,
                v15Chunks, v15MsPerChunk, speedup,
                checksum16, checksum15);
    }
}
