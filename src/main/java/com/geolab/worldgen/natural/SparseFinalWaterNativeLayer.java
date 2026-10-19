package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Detached water-only section LAYER, not a complete chunk or terrain overlay.
 * Accepts only private-constructor, geometry-bound unit-cube plans. This never
 * accepts an existing/native world section and cannot erase or overwrite rock.
 * Vanilla source-fluid states are not a finite-volume fluid dynamics engine. */
public final class SparseFinalWaterNativeLayer {
    public static final String EXECUTOR = "finite-pl-contained-water-native-layer-v1";
    private SparseFinalWaterNativeLayer() { }
    public static final class Realization {
        private final LevelChunkSection section;
        private final int chunkX, sectionY, chunkZ;
        private final long voxelCubes;
        private final String planFingerprint, fingerprint;
        private Realization(LevelChunkSection section, SparseFinalWaterVoxelPlan.Plan plan, int sectionY, long cubes) {
            this.section = section; this.sectionY = sectionY;
            chunkX = Math.floorDiv(plan.bounds().minX(), 16); chunkZ = Math.floorDiv(plan.bounds().minZ(), 16);
            voxelCubes = cubes; planFingerprint = plan.fingerprint();
            fingerprint = NaturalDigests.digest(EXECUTOR, planFingerprint, Integer.toString(sectionY), Long.toString(cubes));
        }
        /** Exclusively caller-owned detached storage. Not a complete terrain section. */
        public LevelChunkSection section() { return section; }
        public int chunkX() { return chunkX; }
        public int sectionY() { return sectionY; }
        public int chunkZ() { return chunkZ; }
        public long voxelCubes() { return voxelCubes; }
        public String planFingerprint() { return planFingerprint; }
        public String fingerprint() { return fingerprint; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeSolidCompatibilityProved() { return false; }
        public boolean fluidDynamicsVolumeConserved() { return false; }
    }
    public static Realization realize(SparseFinalWaterVoxelPlan.Plan plan, int sectionY, PalettedContainerFactory factory) {
        Objects.requireNonNull(plan); Objects.requireNonNull(factory); PlanningCancellation.checkpoint();
        var bounds = plan.bounds(); long min = (long) sectionY * 16;
        if (bounds.width() != 16 || bounds.depth() != 16 || Math.floorMod(bounds.minX(), 16) != 0
                || Math.floorMod(bounds.minZ(), 16) != 0 || plan.columns().size() != 256)
            throw new IllegalArgumentException("Native water layer requires one complete aligned chunk footprint");
        if (min < TallWorldSpec.MIN_Y || min + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Native water layer exceeds the approved envelope");
        var low = new int[256]; var high = new int[256]; long count = 0;
        for (int i = 0; i < 256; i++) {
            PlanningCancellation.checkpoint(); var column = plan.columns().get(i); var p = column.physical();
            if (p.x() != (long) bounds.minX() + i % 16 || p.z() != (long) bounds.minZ() + i / 16
                    || !p.resultFingerprint().equals(plan.waterFingerprint()) || !p.finalGeometryFingerprint().equals(plan.finalGeometryFingerprint()))
                throw new IllegalArgumentException("Native water layer has foreign coordinate/geometry ownership");
            if (column.range().isEmpty()) continue;
            var range = column.range().orElseThrow();
            low[i] = Math.toIntExact(Math.max(min, range.minY())); high[i] = Math.toIntExact(Math.min(min + 16, range.maxYExclusive()));
            if (high[i] > low[i]) count += high[i] - low[i];
        }
        PlanningCancellation.checkpoint();
        var section = new LevelChunkSection(factory); var state = Blocks.WATER.defaultBlockState();
        if (state.isEmpty() || state.getFluidState().isEmpty() || !state.getFluidState().isSource()
                || state.hasBlockEntity() || state.isRandomlyTicking())
            throw new IllegalStateException("Native WATER source does not match the layer contract");
        section.acquire();
        try {
            for (int i = 0; i < 256; i++) {
                PlanningCancellation.checkpoint();
                for (int y = low[i]; y < high[i]; y++) {
                    PlanningCancellation.checkpoint();
                    section.setBlockState(i % 16, y - (int) min, i / 16, state, false);
                }
            }
        } finally { section.release(); }
        PlanningCancellation.checkpoint();
        if (section.hasOnlyAir() != (count == 0) || section.hasFluid() != (count > 0))
            throw new IllegalStateException("Native layer counts disagree with source-bound water occupancy");
        return new Realization(section, plan, sectionY, count);
    }
}
