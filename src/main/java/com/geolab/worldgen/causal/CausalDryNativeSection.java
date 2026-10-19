package com.geolab.worldgen.causal;

import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.block.state.BlockState;

/** Detached QA adapter for compiler-owned dry output; grants no live-world write authority. */
public final class CausalDryNativeSection {
    public enum Palette { LEGACY_PROXY, DEDICATED_ROCKS }

    /** Half-open native bounds; null material and source index -1 denote proven dry air. */
    public record Interval(int minY, int maxYExclusive, int sourceIndex, GeologicalMaterial material) {
        public Interval {
            if (minY >= maxYExclusive || (material == null ? sourceIndex != -1 : sourceIndex < 0))
                throw new IllegalArgumentException("Invalid dry section interval");
        }
    }

    /** Only compiler-owned RealizedChunk products can create these immutable plans. */
    public static final class Plan {
        private final String programFingerprint;
        private final int chunkX, sectionY, chunkZ;
        private final List<List<Interval>> columns;

        private Plan(CausalDryProgram.RealizedChunk source, int sectionY, List<List<Interval>> columns) {
            this.programFingerprint = source.programFingerprint();
            this.chunkX = source.occupancy().chunkX();
            this.chunkZ = source.occupancy().chunkZ();
            this.sectionY = sectionY;
            this.columns = columns.stream().map(List::copyOf).toList();
        }
        public String programFingerprint() { return programFingerprint; }
        public int chunkX() { return chunkX; }
        public int chunkZ() { return chunkZ; }
        public int sectionY() { return sectionY; }
        public int minY() { return sectionY * 16; }
        public List<List<Interval>> columns() { return columns; }
    }

    /** Native storage is mutable, fresh, and exclusively owned by the caller. */
    public record Realization(LevelChunkSection section, Plan plan, Palette palette) {
        public Realization {
            Objects.requireNonNull(section); Objects.requireNonNull(plan); Objects.requireNonNull(palette);
        }
    }

    private CausalDryNativeSection() { }

    /** Request-local cache; never persisted or shared between native chunk realizations. */
    static final class StatePalette {
        private final Palette palette;
        private final Map<GeologicalMaterial, BlockState> states = new HashMap<>();
        StatePalette(Palette palette) { this.palette = Objects.requireNonNull(palette); }
        int mappedMaterialCount() { return states.size(); }
        BlockState state(GeologicalMaterial material) {
            if (material == null) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            return states.computeIfAbsent(material, rock -> {
                var state = palette == Palette.DEDICATED_ROCKS
                        ? DedicatedRockBlockStates.state(rock) : NativeRockBlockStates.state(rock);
                validateState(state, false);
                return state;
            });
        }
    }

    public static Plan compile(CausalDryProgram.RealizedChunk source, int sectionY) {
        Objects.requireNonNull(source);
        PlanningCancellation.checkpoint();
        long low = (long) sectionY * 16, high = low + 16;
        if (low < TallWorldSpec.MIN_Y || high > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Dry native section exceeds approved output envelope");
        if (source.rocks().size() != 256)
            throw new IllegalArgumentException("Incomplete compiler-owned geological columns");
        int minY = (int) low, maxY = (int) high;
        var columns = new ArrayList<List<Interval>>(256);
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            PlanningCancellation.checkpoint();
            var result = new ArrayList<Interval>();
            var rocks = source.rocks().get(z * 16 + x);
            for (int i = 0; i < rocks.size(); i++) {
                var rock = rocks.get(i);
                int from = Math.max(minY, rock.minY()), to = Math.min(maxY, Math.addExact(rock.maxY(), 1));
                if (from < to) result.add(new Interval(from, to, i, rock.material()));
            }
            for (var occupancy : source.occupancy().intervals(x, z)) {
                if (occupancy.occupancy() != ChunkColumnSnapshot.Occupancy.SUBSTRATE
                        && occupancy.occupancy() != ChunkColumnSnapshot.Occupancy.AIR)
                    throw new IllegalArgumentException("Dry compiler cannot admit cover, deposit or water");
                if (occupancy.occupancy() == ChunkColumnSnapshot.Occupancy.AIR) {
                    int from = Math.max(minY, occupancy.minY());
                    int to = Math.min(maxY, Math.addExact(occupancy.maxY(), 1));
                    if (from < to) result.add(new Interval(from, to, -1, null));
                }
            }
            int next = minY;
            for (var interval : result) {
                if (interval.minY() != next || interval.maxYExclusive() > maxY)
                    throw new IllegalStateException("Compiler-owned dry geometry has a gap or overlap");
                next = interval.maxYExclusive();
            }
            if (next != maxY) throw new IllegalStateException("Compiler-owned dry geometry is incomplete");
            columns.add(result);
        }
        PlanningCancellation.checkpoint();
        return new Plan(source, sectionY, columns);
    }

    public static Realization realize(Plan plan, Palette palette, PalettedContainerFactory factory) {
        return realize(plan, new StatePalette(palette), factory);
    }

    static Realization realize(Plan plan, StatePalette palette, PalettedContainerFactory factory) {
        Objects.requireNonNull(plan); Objects.requireNonNull(palette); Objects.requireNonNull(factory);
        PlanningCancellation.checkpoint();
        // Resolve and validate before allocating mutable native storage.
        var states = new ArrayList<List<BlockState>>(256);
        BlockState first = null;
        boolean uniform = true;
        for (var column : plan.columns()) {
            PlanningCancellation.checkpoint();
            var resolved = new ArrayList<BlockState>(column.size());
            for (var interval : column) {
                var state = palette.state(interval.material());
                validateState(state, interval.material() == null);
                if (first == null) first = state;
                else if (state != first) uniform = false;
                resolved.add(state);
            }
            states.add(resolved);
        }
        PlanningCancellation.checkpoint();
        if (uniform) {
            return new Realization(realizeUniform(first, factory), plan, palette.palette);
        }
        var section = new LevelChunkSection(factory);
        section.acquire();
        try {
            for (int i = 0; i < 256; i++) {
                PlanningCancellation.checkpoint();
                var column = plan.columns().get(i);
                for (int j = 0; j < column.size(); j++) {
                    var interval = column.get(j);
                    if (interval.material() == null) continue;
                    for (int y = interval.minY(); y < interval.maxYExclusive(); y++)
                        section.setBlockState(i % 16, y - plan.minY(), i / 16, states.get(i).get(j), false);
                }
            }
        } finally { section.release(); }
        PlanningCancellation.checkpoint();
        return new Realization(section, plan, palette.palette);
    }

    /** Caller has proven complete equal-state coverage from compiler-owned intervals. */
    static LevelChunkSection realizeUniform(BlockState state, PalettedContainerFactory factory) {
        validateState(state, state.isEmpty());
        PlanningCancellation.checkpoint();
        var section = new LevelChunkSection(factory);
        if (!state.isEmpty()) {
            section.acquire();
            try {
                @SuppressWarnings("unchecked")
                var access = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                access.geolab$fillUniformUnchecked(state);
                section.recalcBlockCounts();
                PlanningCancellation.checkpoint();
            } finally { section.release(); }
        }
        PlanningCancellation.checkpoint();
        return section;
    }

    private static void validateState(BlockState state, boolean air) {
        if (air != state.isEmpty() || !state.getFluidState().isEmpty()
                || state.isRandomlyTicking() || state.hasBlockEntity())
            throw new IllegalArgumentException("Native state disagrees with accepted dry occupancy");
    }
}
