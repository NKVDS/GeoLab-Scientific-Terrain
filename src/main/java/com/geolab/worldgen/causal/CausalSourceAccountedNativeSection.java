package com.geolab.worldgen.causal;

import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Source-accounted game representation -> native state storage. The complete
 * immutable batch is preflighted before ANY mutable native storage is created.
 * Detached sections have no world-installation, inventory or fluid authority. */
public final class CausalSourceAccountedNativeSection {
    public static final String EXECUTOR = "source-accounted-mixed-native-section-batch-v1";
    private CausalSourceAccountedNativeSection() { }
    public record Limits(int maximumDistinctStates, long maximumRetainedBytes, long maximumWork) {
        public Limits {
            if (maximumDistinctStates < 1 || maximumDistinctStates > 4096
                    || maximumRetainedBytes < 1 || maximumWork < 1)
                throw new IllegalArgumentException("Positive bounded native storage allowance required");
        }
    }
    public record Counts(int rock, int sedimentProxy, int water, int air) {
        public Counts {
            if (rock < 0 || sedimentProxy < 0 || water < 0 || air < 0
                    || (long) rock + sedimentProxy + water + air != 4096)
                throw new IllegalArgumentException("Native section does not contain all4096 states");
        }
    }
    public static final class Realization {
        private final CausalNativeRepresentation.BatchPlan source;
        private final List<LevelChunkSection> sections;
        private final List<Counts> counts;
        private final CausalDryNativeSection.Palette palette;
        private final String fingerprint;
        private Realization(CausalNativeRepresentation.BatchPlan source, List<LevelChunkSection> sections,
                List<Counts> counts, CausalDryNativeSection.Palette palette) {
            this.source = source; this.sections = List.copyOf(sections); this.counts = List.copyOf(counts); this.palette = palette;
            fingerprint = GeologicalHistory.digest(EXECUTOR, source.fingerprint(), palette.name(), counts.toString());
        }
        /** Fresh exclusively caller-owned native states, not existing world sections. */
        public List<LevelChunkSection> sections() { return sections; }
        public List<Integer> sectionYs() { return source.sectionYs(); }
        public List<Counts> counts() { return counts; }
        public CausalNativeRepresentation.BatchPlan source() { return source; }
        public CausalDryNativeSection.Palette palette() { return palette; }
        public String fingerprint() { return fingerprint; }
        public boolean sourceResidualsSpendable() { return false; }
        public boolean fluidDynamicsVolumeConserved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record Outcome(Optional<Realization> realization, String reason, long workConsumed) {
        public Realization requireComplete() { return realization.orElseThrow(() ->
                new IllegalStateException("UNKNOWN source-accounted native storage: " + reason)); }
    }
    private static final class Stop extends RuntimeException {
        Stop(String reason) { super(reason); }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > maximum - used) throw new Stop("WORK_EXHAUSTED");
            used += amount;
        }
    }

    public static Outcome realize(CausalNativeRepresentation.BatchPlan source,
            CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, Limits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(palette); Objects.requireNonNull(factory); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1); int count = source.sectionYs().size();
            if (count < 1 || count > TallWorldSpec.HEIGHT / 16) throw new IllegalArgumentException("Invalid native section count");
            // Reserve worst-case state scratch plus fresh native state storage,
            // palette/counter owners and the retained physical source graph.
            long requested = Math.addExact(Math.addExact(source.retainedBytesEstimate(),
                    Math.multiplyExact(count, 2L * 4096 * 8 + 4096)),
                    Math.multiplyExact(limits.maximumDistinctStates(), 128L));
            if (requested > limits.maximumRetainedBytes()) throw new Stop("RETAINED_BYTE_ALLOWANCE");
            var indexes = new TreeMap<Integer, Integer>();
            for (int i = 0; i < count; i++) {
                work.add(1); int y = source.sectionYs().get(i);
                if ((long) y * 16 < TallWorldSpec.MIN_Y || (long) y * 16 + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT
                        || indexes.putIfAbsent(y, i) != null) throw new IllegalArgumentException("Invalid native section address");
            }
            work.add((long) count * 4096);
            var statePlans = new BlockState[count][4096]; var materialCounts = new int[count][4];
            var distinct = new HashSet<BlockState>(); BlockState sediment = null;
            int minX = Math.multiplyExact(source.chunkX(), 16), minZ = Math.multiplyExact(source.chunkZ(), 16);
            for (var window : source.windows()) for (var cell : window.cells()) {
                work.add(1);
                if (cell.x() < minX || cell.x() >= (long) minX + 16 || cell.z() < minZ || cell.z() >= (long) minZ + 16)
                    throw new IllegalArgumentException("Source cell belongs to a foreign chunk");
                Integer section = indexes.get(Math.floorDiv(cell.y(), 16));
                if (section == null) throw new IllegalArgumentException("Source cell belongs to an unrequested section");
                int index = (cell.y() & 15) * 256 + (cell.z() & 15) * 16 + (cell.x() & 15);
                if (statePlans[section][index] != null) throw new IllegalArgumentException("Duplicate source cell");
                BlockState state;
                switch (cell.visual().material()) {
                    case AIR -> { state = Blocks.AIR.defaultBlockState(); materialCounts[section][3]++; }
                    case WATER -> { state = Blocks.WATER.defaultBlockState(); materialCounts[section][2]++; }
                    case ROCK -> {
                        var material = cell.visual().rock().orElseThrow();
                        if (palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS && ScientificRockType.forLithology(material.lithology()).isEmpty())
                            throw new Stop("DEDICATED_ROCK_UNAVAILABLE");
                        // Continuous source normals/properties can make every
                        // material object unique. Do not retain one memo entry
                        // per voxel just to choose a finite native block state.
                        state = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                                ? DedicatedRockBlockStates.state(material) : NativeRockBlockStates.state(material);
                        validateSolid(state);
                        materialCounts[section][0]++;
                    }
                    case SEDIMENT_PROXY -> {
                        if (!cell.visual().sedimentBlockId().equals(source.declaration().sediment().blockId()))
                            throw new IllegalArgumentException("Sediment state differs from saved explicit declaration");
                        if (sediment == null) {
                            var resolved = BuiltInRegistries.BLOCK.byNameCodec().parse(JsonOps.INSTANCE,
                                    new JsonPrimitive(cell.visual().sedimentBlockId())).result();
                            if (resolved.isEmpty()) throw new Stop("SEDIMENT_BLOCK_NOT_REGISTERED");
                            sediment = resolved.orElseThrow().defaultBlockState(); validateSolid(sediment);
                        }
                        state = sediment; materialCounts[section][1]++;
                    }
                    default -> throw new IllegalStateException("Unimplemented source representation");
                }
                distinct.add(state); if (distinct.size() > limits.maximumDistinctStates()) throw new Stop("DISTINCT_STATE_ALLOWANCE");
                statePlans[section][index] = state;
            }
            var counts = new ArrayList<Counts>(count); var uniform = new BlockState[count];
            for (int i = 0; i < count; i++) {
                BlockState first = Objects.requireNonNull(statePlans[i][0], "Incomplete native source coverage"); boolean same = true;
                for (var state : statePlans[i]) {
                    work.add(1); if (state == null) throw new Stop("INCOMPLETE_SOURCE_COVERAGE"); same &= state == first;
                }
                uniform[i] = same ? first : null;
                counts.add(new Counts(materialCounts[i][0], materialCounts[i][1], materialCounts[i][2], materialCounts[i][3]));
            }
            // All source/state/coverage and complete native-write work admission
            // precedes creation of the first mutable section.
            work.add((long) count * 4097 + 1);
            var sections = new ArrayList<LevelChunkSection>(count);
            for (int i = 0; i < count; i++) {
                PlanningCancellation.checkpoint(); var section = new LevelChunkSection(factory); section.acquire();
                try {
                    if (uniform[i] != null && !uniform[i].isAir()) {
                        @SuppressWarnings("unchecked")
                        var access = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                        access.geolab$fillUniformUnchecked(uniform[i]);
                    } else if (uniform[i] == null) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        PlanningCancellation.checkpoint(); section.setBlockState(x, y, z, statePlans[i][y*256 + z*16 + x], false);
                    }
                    section.recalcBlockCounts();
                } finally { section.release(); }
                var expected = counts.get(i);
                if (section.hasOnlyAir() != (expected.air() == 4096) || section.hasFluid() != (expected.water() > 0)
                        || section.isRandomlyTicking()) throw new IllegalStateException("Native state counters differ from complete source plan");
                sections.add(section);
            }
            PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Realization(source, sections, counts, palette)), "NONE", work.used);
        } catch (Stop failure) { return new Outcome(Optional.empty(), failure.getMessage(), work.used); }
    }
    private static void validateSolid(BlockState state) {
        if (!state.blocksMotion() || !state.getFluidState().isEmpty() || state.hasBlockEntity()
                || state.isRandomlyTicking() || state.getBlock() instanceof FallingBlock)
            throw new Stop("UNSUPPORTED_PHYSICAL_SOLID_STATE");
    }
}
