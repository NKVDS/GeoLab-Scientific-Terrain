package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.ticks.ProtoChunkTicks;

/** QA-only complete-height native storage. No world, light, biome or FULL admission. */
public final class CausalDryNativeChunk {
    public static final String EXECUTOR = "causal-dry-detached-native-chunk-v1";

    /** Source provenance is retained once; section classification and state scratch are released. */
    public static final class Realization {
        private final CausalDryProgram.RealizedChunk source;
        private final CausalDryNativeSection.Palette palette;
        private final ProtoChunk chunk;
        private final String fingerprint;
        private final int mappedMaterialCount;
        private Realization(CausalDryProgram.RealizedChunk source, CausalDryNativeSection.Palette palette,
                            ProtoChunk chunk, int mappedMaterialCount) {
            this.source = source; this.palette = palette; this.chunk = chunk;
            this.mappedMaterialCount = mappedMaterialCount;
            fingerprint = GeologicalHistory.digest(EXECUTOR, source.programFingerprint(),
                    Integer.toString(chunk.getPos().x()), Integer.toString(chunk.getPos().z()), palette.name());
        }
        public CausalDryProgram.RealizedChunk source() { return source; }
        public CausalDryNativeSection.Palette palette() { return palette; }
        /** Fresh mutable storage, exclusively caller-owned; never pass to a live world. */
        public ProtoChunk chunk() { return chunk; }
        /** Source/executor binding, not a hash of later player/native mutations. */
        public String fingerprint() { return fingerprint; }
        public int mappedMaterialCount() { return mappedMaterialCount; }
        public boolean publicationAuthorized() { return false; }
    }

    private CausalDryNativeChunk() { }

    public static Realization realize(CausalDryProgram.RealizedChunk source,
                                      CausalDryNativeSection.Palette palette,
                                      PalettedContainerFactory factory) {
        Objects.requireNonNull(source); Objects.requireNonNull(palette); Objects.requireNonNull(factory);
        PlanningCancellation.checkpoint();
        int top = source.rocks().stream().mapToInt(ray -> ray.getLast().maxY()).max().orElseThrow();
        var height = LevelHeightAccessor.create(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
        var sections = new LevelChunkSection[TallWorldSpec.HEIGHT / 16];
        var states = new CausalDryNativeSection.StatePalette(palette);
        int minSection = Math.floorDiv(TallWorldSpec.MIN_Y, 16);
        int lastIndex = Math.floorDiv(top, 16) - minSection;
        var uniform = new BlockState[lastIndex + 1];
        var mixed = new boolean[lastIndex + 1];
        var columnStates = new BlockState[256][];
        // Inspect geological intervals once, without allocating 256 clipped lists per uniform section.
        // Complete basal rock and upper air coverage are guaranteed by the private source constructor.
        for (int column = 0; column < 256; column++) {
            PlanningCancellation.checkpoint();
            var ray = source.rocks().get(column);
            var resolved = new BlockState[ray.size()];
            columnStates[column] = resolved;
            for (int j = 0; j < ray.size(); j++) {
                var rock = ray.get(j);
                var state = states.state(rock.material());
                resolved[j] = state;
                for (int i = Math.floorDiv(rock.minY(), 16) - minSection;
                     i <= Math.floorDiv(rock.maxY(), 16) - minSection; i++)
                    classify(uniform, mixed, i, state);
            }
            for (int i = Math.floorDiv(ray.getLast().maxY() + 1, 16) - minSection; i <= lastIndex; i++)
                classify(uniform, mixed, i, Blocks.AIR.defaultBlockState());
        }
        for (int i = 0; i <= lastIndex; i++) {
            PlanningCancellation.checkpoint();
            if (mixed[i]) {
                sections[i] = realizeMixed(source, (i + minSection) * 16, columnStates, factory);
            } else sections[i] = CausalDryNativeSection.realizeUniform(Objects.requireNonNull(uniform[i]), factory);
        }
        PlanningCancellation.checkpoint();
        // The engine creates fresh empty storage for proven all-air sections above the highest roof.
        var chunk = new ProtoChunk(new ChunkPos(source.occupancy().chunkX(), source.occupancy().chunkZ()),
                UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), height, factory, null);
        var surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var floor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        for (int i = 0; i < 256; i++) {
            PlanningCancellation.checkpoint();
            var roof = source.rocks().get(i).getLast();
            var state = columnStates[i][columnStates[i].length - 1];
            if (!state.blocksMotion()) throw new IllegalArgumentException("Dry rock cannot define the ocean floor");
            surface.update(i % 16, roof.maxY(), i / 16, state);
            floor.update(i % 16, roof.maxY(), i / 16, state);
        }
        PlanningCancellation.checkpoint();
        chunk.initializeLightSources();
        PlanningCancellation.checkpoint();
        return new Realization(source, palette, chunk, states.mappedMaterialCount());
    }

    private static void classify(BlockState[] uniform, boolean[] mixed, int index, BlockState state) {
        if (uniform[index] == null) uniform[index] = state;
        else if (uniform[index] != state) mixed[index] = true;
    }

    private static LevelChunkSection realizeMixed(CausalDryProgram.RealizedChunk source, int minY,
                                                  BlockState[][] columnStates,
                                                  PalettedContainerFactory factory) {
        var section = new LevelChunkSection(factory);
        section.acquire();
        try {
            for (int i = 0; i < 256; i++) {
                PlanningCancellation.checkpoint();
                var ray = source.rocks().get(i);
                for (int j = 0; j < ray.size(); j++) {
                    var rock = ray.get(j);
                    int low = Math.max(minY, rock.minY()), high = Math.min(minY + 16, rock.maxY() + 1);
                    if (low >= high) continue;
                    var state = columnStates[i][j];
                    for (int y = low; y < high; y++)
                        section.setBlockState(i % 16, y - minY, i / 16, state, false);
                }
            }
            PlanningCancellation.checkpoint();
        } finally { section.release(); }
        return section;
    }
}
