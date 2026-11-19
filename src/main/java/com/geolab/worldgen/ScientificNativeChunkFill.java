package com.geolab.worldgen;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.performance.SectionWritePermits;
import com.mojang.logging.LogUtils;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.slf4j.Logger;

/** Exact V4 heightfield NOISE realization; snapshots do not authorize later writes. */
public final class ScientificNativeChunkFill {
    static final int SEA_LEVEL = -1024;
    static final int SECTION_VOLUME = 16 * 16 * 16;
    private static final int LAVA_LEVEL = -54;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean DISABLED_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean APPLIED_LOGGED = new AtomicBoolean();
    private static final AtomicBoolean UNSUPPORTED_LOGGED = new AtomicBoolean();

    enum NoiseMaterial { STONE, WATER, LAVA, AIR, GRANITE, DIORITE, ANDESITE, TUFF, OBSIDIAN,
        SANDSTONE, CALCITE, DEEPSLATE, BASALT_X, BASALT_Y, BASALT_Z, COBBLESTONE,
        DEDICATED_SANDSTONE, MUDSTONE, LIMESTONE, DEDICATED_CONGLOMERATE, QUARTZITE, HORNFELS, MARBLE,
        SLATE_X, SLATE_Y, SLATE_Z, SCHIST_X, SCHIST_Y, SCHIST_Z, GNEISS_X, GNEISS_Y, GNEISS_Z,
        DEDICATED_GRANITE, INTERMEDIATE_INTRUSIVE, MAFIC_INTRUSIVE, DEDICATED_ANDESITE,
        DEDICATED_BASALT_X, DEDICATED_BASALT_Y, DEDICATED_BASALT_Z, PYROCLASTIC_TUFF }

    record Capabilities(boolean exactFinalDensity, int minY, int height, int cellWidth, int cellHeight,
                        int seaLevel, boolean stone, boolean water, boolean aquifers,
                        boolean oreVeins, boolean blending, boolean beardifier, boolean debug) {}

    @FunctionalInterface
    interface SectionLease { void run(Runnable writes); }

    interface SectionWriter {
        /** Include shared heightmaps, not just a section palette, in the exclusion scope. */
        default Object storageOwner() { return this; }
        void beginSection(int firstY);
        void write(int localX, int y, int localZ, NoiseMaterial material);
        default void writeUniformSection(int firstY, NoiseMaterial material) {
            if (material == NoiseMaterial.AIR) throw new IllegalArgumentException("NOISE never writes AIR");
            for (int y = firstY + 15; y >= firstY; y--)
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) write(x, y, z, material);
        }
    }

    private ScientificNativeChunkFill() {}

    /** Saved UI choices use compatibility fallback before writes; legacy QA opt-in remains strict. */
    public static boolean fillIfApplicable(NoiseBasedChunkGenerator generator, Blender blender,
            StructureManager structures, RandomState randomState, ChunkAccess chunk,
            int cellMinY, int cellCountY) {
        NoiseGeneratorSettings settings = generator == null ? null : generator.generatorSettings().value();
        var selection = settings == null ? new SavedChoice(java.util.Optional.empty(), true)
                : savedWorldChoice(settings.noiseRouter().finalDensity(), settings.noiseRouter().preliminarySurfaceLevel());
        if (!selection.consistent()) {
            logSkipped("inconsistent saved execution choices");
            return false;
        }
        var worldChoice = selection.choice();
        if (!ScientificNativeFillExperiment.enabled(worldChoice)) {
            if (DISABLED_LOGGED.compareAndSet(false, true))
                LOGGER.info("SCIENTIFIC_NATIVE_FILL_DISABLED property={} value=false mode=vanilla_noise_scientific_bridge source={}",
                        ScientificNativeFillExperiment.PROPERTY, worldChoice.isPresent() ? "world_setting" : "jvm_legacy");
            return false;
        }
        var densities = ScientificChunkMapRuntimeBinder.findDensities(randomState);
        boolean nativeRequested = densities.stream().anyMatch(ScientificNativeChunkFill::isNative)
                || containsNative(settings.noiseRouter().finalDensity())
                || containsNative(settings.noiseRouter().preliminarySurfaceLevel());
        if (!nativeRequested) return false;

        DensityFunction finalDensity = randomState.router().finalDensity();
        boolean exact = finalDensity instanceof HornPeakDensityFunction horn && isNative(horn)
                && settings.noiseRouter().finalDensity() instanceof HornPeakDensityFunction configured
                && sameConfiguration(horn, configured);
        var noise = settings.noiseSettings();
        var capabilities = new Capabilities(exact, noise.minY(), noise.height(), noise.getCellWidth(),
                noise.getCellHeight(), settings.seaLevel(), settings.defaultBlock() == Blocks.STONE.defaultBlockState(),
                settings.defaultFluid() == Blocks.WATER.defaultBlockState(), settings.isAquifersEnabled(),
                settings.oreVeinsEnabled(), !blender.isEmpty(),
                Beardifier.forStructuresInChunk(structures, chunk.getPos()) != Beardifier.EMPTY,
                SharedConstants.DEBUG_AQUIFERS || SharedConstants.DEBUG_DISABLE_FLUID_GENERATION
                        || SharedConstants.debugVoidTerrain(chunk.getPos()));
        if (!admitCapabilities(capabilities, worldChoice.isPresent())) {
            logSkipped(unsupportedReason(capabilities));
            return false;
        }
        if (chunk.getMinY() != noise.minY() || chunk.getHeight() != noise.height()
                || chunk.getSectionsCount() != TallWorldSpec.HEIGHT / 16
                || chunk.getHeightAccessorForGeneration().getMinY() != noise.minY()
                || chunk.getHeightAccessorForGeneration().getHeight() != noise.height()
                || cellMinY != Math.floorDiv(noise.minY(), noise.getCellHeight())
                || cellCountY != noise.height() / noise.getCellHeight()) {
            if (worldChoice.isPresent()) { logSkipped("chunk/generation height or cell bounds"); return false; }
            throw unsupported("chunk/generation height or cell bounds");
        }

        HornPeakDensityFunction horn = (HornPeakDensityFunction) finalDensity;
        ScientificGenerationBridge bridge = horn.requireScientificPublication();
        for (var density : densities)
            if (!isNative(density) || !density.profile().equals(horn.profile())
                    || !density.nativeFill().equals(horn.nativeFill())
                    || density.requireScientificPublication() != bridge) {
                if (worldChoice.isPresent()) { logSkipped("mixed router revisions, profiles or publications"); return false; }
                throw unsupported("mixed router revisions, profiles or publications");
            }
        bridge.approvalFingerprint();
        var pos = chunk.getPos();
        ChunkColumnSnapshot snapshot = bridge.chunkSnapshot(pos.x(), pos.z());
        snapshot.requireWorldOwner(bridge);
        writeHeightfield(snapshot, settings.seaLevel(),
                writes -> bridge.withChunkWriteLease(snapshot, writes), new ChunkSectionWriter(chunk),
                DedicatedRockBlockStates.enabled(horn.profile()));
        snapshot.requireWorldOwner(bridge);
        bridge.approvalFingerprint();
        // A requested experiment is not evidence of use: emit only after a completed leased fill.
        if (APPLIED_LOGGED.compareAndSet(false, true))
            LOGGER.info("SCIENTIFIC_NATIVE_FILL_APPLIED property={} value=true mode=experimental_native_heightfield chunk_x={} chunk_z={} source={}",
                    ScientificNativeFillExperiment.PROPERTY, pos.x(), pos.z(), worldChoice.isPresent() ? "world_setting" : "jvm_legacy");
        return true;
    }

    record SavedChoice(java.util.Optional<Boolean> choice, boolean consistent) {}

    static SavedChoice savedWorldChoice(DensityFunction... roots) {
        var choices = new java.util.HashSet<java.util.Optional<Boolean>>();
        for (var root : roots) root.mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction function) {
                if (function instanceof HornPeakDensityFunction horn) choices.add(horn.nativeFill());
                return function;
            }
        });
        return new SavedChoice(choices.size() == 1 ? choices.iterator().next() : java.util.Optional.empty(), choices.size() <= 1);
    }

    private static void logSkipped(String reason) {
        if (UNSUPPORTED_LOGGED.compareAndSet(false, true))
            LOGGER.warn("SCIENTIFIC_NATIVE_FILL_SKIPPED source=world_setting reason={} mode=vanilla_noise_scientific_bridge before_writes=true", reason);
    }

    static void requireSupported(Capabilities capability) {
        String reason = unsupportedReason(capability);
        if (reason != null) throw unsupported(reason);
    }

    static boolean admitCapabilities(Capabilities capability, boolean savedWorldChoice) {
        if (savedWorldChoice) return unsupportedReason(capability) == null;
        requireSupported(capability);
        return true;
    }

    private static String unsupportedReason(Capabilities capability) {
        if (!capability.exactFinalDensity()) return "exact final Horn V4 density";
        if (capability.minY() != TallWorldSpec.MIN_Y || capability.height() != TallWorldSpec.HEIGHT
                || capability.cellWidth() != 4 || capability.cellHeight() != 8)
            return "exact scientific storage/cell bounds";
        if (capability.seaLevel() != SEA_LEVEL || !capability.stone() || !capability.water())
            return "stone/water/sea-level settings";
        if (capability.aquifers() || capability.oreVeins()) return "aquifers or ore veins";
        if (capability.blending() || capability.beardifier()) return "blending or structure terrain adjustment";
        if (capability.debug()) return "debug terrain/fluid overrides";
        return null;
    }

    /** Disabled aquifers use vanilla's global picker, not the approved standing-water head. */
    static NoiseMaterial noiseMaterial(int solidTopY, int y, int seaLevel) {
        if (y <= solidTopY) return NoiseMaterial.STONE;
        if (y < Math.min(LAVA_LEVEL, seaLevel)) return NoiseMaterial.LAVA;
        return y < seaLevel ? NoiseMaterial.WATER : NoiseMaterial.AIR;
    }

    /** Resolve all 256 columns before any mutation; a missing finite support is not empty terrain. */
    static void writeHeightfield(ChunkColumnSnapshot snapshot, int seaLevel,
            SectionLease lease, SectionWriter writer) {
        writeHeightfield(snapshot, seaLevel, lease, writer, false);
    }

    static void writeHeightfield(ChunkColumnSnapshot snapshot, int seaLevel,
            SectionLease lease, SectionWriter writer, boolean dedicated) {
        Objects.requireNonNull(snapshot, "chunk snapshot").requireHeightfield();
        Objects.requireNonNull(lease, "section write lease");
        Objects.requireNonNull(writer, "section writer");
        Object storageOwner = Objects.requireNonNull(writer.storageOwner(), "section storage owner");
        if (snapshot.minY() != TallWorldSpec.MIN_Y || snapshot.maxYExclusive() != TallWorldSpec.MAX_BLOCK_Y + 1)
            throw unsupported("snapshot storage envelope");
        var columns = new com.geolab.worldgen.metre.NativeMetreColumnSource.Column[256];
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            // Do not consume snapshot WATER spans here: their realization belongs
            // to AlpineSurfaceFeature. Deposit/snow solids remain STONE placeholders;
            // geological substrate already has its selected palette at NOISE.
            var column=snapshot.column(x,z);columns[z*16+x]=column;
        }
        var plan = NativeNoiseSectionPlan.compile(java.util.List.of(columns), snapshot.minY(), snapshot.maxYExclusive(), seaLevel);
        var rockPalette = dedicated ? DedicatedRockNoisePalette.compile(java.util.List.of(columns)) : null;
        var cursors = new NativeNoiseSectionPlan.DescendingCursor[256];
        for (int i = 0; i < 256; i++) cursors[i] = plan.cursor(i);
        var rockCursors = dedicated ? new DedicatedRockNoisePalette.DescendingCursor[256] : null;
        if (dedicated) for (int i = 0; i < 256; i++) rockCursors[i] = rockPalette.cursor(i);
        snapshot.requireLive();
        for (int firstY = snapshot.maxYExclusive() - 16; firstY >= snapshot.minY(); firstY -= 16) {
            snapshot.requireLive();
            // Vanilla does not write AIR, including over pre-existing structures.
            // This bound proves the entire NOISE result is AIR; it is not a height reduction.
            var originalUniform = plan.uniformMaterial(firstY);
            if (originalUniform == NoiseMaterial.AIR) continue;
            var uniform = rockPalette == null || originalUniform == null ? originalUniform
                    : rockPalette.uniformMaterial(firstY, originalUniform);
            final int sectionY = firstY;
            lease.run(() -> SectionWritePermits.withPermit(storageOwner, () -> {
                snapshot.requireLive();
                writer.beginSection(sectionY);
                if (uniform != null) writer.writeUniformSection(sectionY, uniform);
                else for (int y = sectionY + 15; y >= sectionY; y--) {
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        NoiseMaterial material = cursors[z * 16 + x].at(y);
                        if (dedicated) material = rockCursors[z * 16 + x].at(y, material);
                        if (material != NoiseMaterial.AIR) writer.write(x, y, z, material);
                    }
                }
                snapshot.requireLive();
            }));
        }
        snapshot.requireLive();
    }

    static NoiseMaterial rockMaterial(com.geolab.worldgen.geology.GeologicalMaterial rock){
        return switch(rock.proxy()) {
            case STONE->NoiseMaterial.STONE;case GRANITE->NoiseMaterial.GRANITE;case DIORITE->NoiseMaterial.DIORITE;
            case ANDESITE->NoiseMaterial.ANDESITE;case TUFF->NoiseMaterial.TUFF;case OBSIDIAN->NoiseMaterial.OBSIDIAN;
            case SANDSTONE->NoiseMaterial.SANDSTONE;case CALCITE->NoiseMaterial.CALCITE;case DEEPSLATE->NoiseMaterial.DEEPSLATE;
            case COBBLESTONE->NoiseMaterial.COBBLESTONE;
            case BASALT->switch(NativeRockBlockStates.axis(rock)){case X->NoiseMaterial.BASALT_X;case Y->NoiseMaterial.BASALT_Y;case Z->NoiseMaterial.BASALT_Z;};
        };
    }

    static NoiseMaterial rockMaterial(com.geolab.worldgen.geology.GeologicalMaterial rock, boolean dedicated) {
        var type = dedicated ? com.geolab.worldgen.geology.ScientificRockType.forLithology(rock.lithology())
                : java.util.Optional.<com.geolab.worldgen.geology.ScientificRockType>empty();
        if (type.isEmpty()) return rockMaterial(rock);
        return switch (type.orElseThrow()) {
            case SANDSTONE -> NoiseMaterial.DEDICATED_SANDSTONE;
            case MUDSTONE -> NoiseMaterial.MUDSTONE;
            case LIMESTONE -> NoiseMaterial.LIMESTONE;
            case CONGLOMERATE -> NoiseMaterial.DEDICATED_CONGLOMERATE;
            case QUARTZITE -> NoiseMaterial.QUARTZITE;
            case HORNFELS -> NoiseMaterial.HORNFELS;
            case MARBLE -> NoiseMaterial.MARBLE;
            case SLATE -> switch (NativeRockBlockStates.axis(rock)) {
                case X -> NoiseMaterial.SLATE_X; case Y -> NoiseMaterial.SLATE_Y; case Z -> NoiseMaterial.SLATE_Z;
            };
            case SCHIST -> switch (NativeRockBlockStates.axis(rock)) {
                case X -> NoiseMaterial.SCHIST_X; case Y -> NoiseMaterial.SCHIST_Y; case Z -> NoiseMaterial.SCHIST_Z;
            };
            case GNEISS -> switch (NativeRockBlockStates.axis(rock)) {
                case X -> NoiseMaterial.GNEISS_X; case Y -> NoiseMaterial.GNEISS_Y; case Z -> NoiseMaterial.GNEISS_Z;
            };
            case GRANITE -> NoiseMaterial.DEDICATED_GRANITE;
            case INTERMEDIATE_INTRUSIVE -> NoiseMaterial.INTERMEDIATE_INTRUSIVE;
            case MAFIC_INTRUSIVE -> NoiseMaterial.MAFIC_INTRUSIVE;
            case ANDESITE -> NoiseMaterial.DEDICATED_ANDESITE;
            case BASALT -> switch (NativeRockBlockStates.axis(rock)) {
                case X -> NoiseMaterial.DEDICATED_BASALT_X; case Y -> NoiseMaterial.DEDICATED_BASALT_Y; case Z -> NoiseMaterial.DEDICATED_BASALT_Z;
            };
            case PYROCLASTIC_TUFF -> NoiseMaterial.PYROCLASTIC_TUFF;
        };
    }

    private static boolean isNative(HornPeakDensityFunction density) {
        return density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION;
    }

    private static boolean containsNative(DensityFunction function) {
        boolean[] found = {false};
        function.mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction child) {
                if (child instanceof HornPeakDensityFunction horn && isNative(horn)) found[0] = true;
                return child;
            }
        });
        return found[0];
    }

    private static boolean sameConfiguration(HornPeakDensityFunction bound, HornPeakDensityFunction configured) {
        return isNative(configured) && bound.profile().equals(configured.profile())
                && bound.nativeFill().equals(configured.nativeFill())
                && bound.cellSize() == configured.cellSize() && bound.baseHeight() == configured.baseHeight()
                && bound.peakHeight() == configured.peakHeight() && bound.cirqueCount() == configured.cirqueCount()
                && Double.compare(bound.variation(), configured.variation()) == 0;
    }

    private static IllegalStateException unsupported(String reason) {
        return new IllegalStateException("Native V4 NOISE fill blocked: unsupported " + reason + "; no unleased vanilla fallback");
    }

    private static final class ChunkSectionWriter implements SectionWriter {
        private final ChunkAccess chunk;
        private Heightmap oceanFloor, worldSurface;
        private LevelChunkSection section;
        private final boolean[] surfaceWritten=new boolean[256],floorWritten=new boolean[256];

        ChunkSectionWriter(ChunkAccess chunk) { this.chunk = chunk; }

        @Override public Object storageOwner() { return chunk; }

        @Override public void beginSection(int firstY) {
            if (oceanFloor == null) {
                oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
                worldSurface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
            }
            section = chunk.getSection(chunk.getSectionIndex(firstY));
        }

        @Override public void write(int x, int y, int z, NoiseMaterial material) {
            writeState(x, y, z, state(material));
        }

        @Override public void writeUniformSection(int firstY, NoiseMaterial material) {
            var state = state(material);
            if (state.blocksMotion() && state.getFluidState().isEmpty() && !state.hasBlockEntity()) {
                // Keep the already-acquired container/detector. Only its immutable data changes.
                @SuppressWarnings("unchecked")
                var palette = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                palette.geolab$fillUniformUnchecked(state);
                section.recalcBlockCounts();
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
                    updateHeightmaps(x, firstY + 15, z, state);
                return;
            }
            for (int y = firstY + 15; y >= firstY; y--)
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) writeState(x, y, z, state);
        }

        private static BlockState state(NoiseMaterial material) { return noiseState(material); }

        private void writeState(int x, int y, int z, BlockState state) {
            // fillFromNoise has already acquired every section. Keep its palette,
            // block/fluid counts and later light stage, just like vanilla doFill.
            section.setBlockState(x, y & 15, z, state, false);
            updateHeightmaps(x, y, z, state);
        }

        private void updateHeightmaps(int x, int y, int z, BlockState state) {
            // The caller visits each voxel once in descending Y. After its
            // first opaque write, lower writes cannot alter this column's top.
            int column=z*16+x;
            if(!floorWritten[column]) {
                oceanFloor.update(x,y,z,state);
                floorWritten[column]=state.blocksMotion();
            }
            if(!surfaceWritten[column]) {
                worldSurface.update(x,y,z,state);
                surfaceWritten[column]=true;
            }
            // Aquifer.createDisabled.shouldScheduleFluidUpdate() is always false.
        }
    }

    static BlockState noiseState(NoiseMaterial material) {
        return switch (material) {
                case STONE -> Blocks.STONE.defaultBlockState();
                case GRANITE -> Blocks.GRANITE.defaultBlockState();case DIORITE -> Blocks.DIORITE.defaultBlockState();
                case ANDESITE -> Blocks.ANDESITE.defaultBlockState();case TUFF -> Blocks.TUFF.defaultBlockState();
                case OBSIDIAN -> Blocks.OBSIDIAN.defaultBlockState();case SANDSTONE -> Blocks.SANDSTONE.defaultBlockState();
                case CALCITE -> Blocks.CALCITE.defaultBlockState();case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
                case COBBLESTONE -> Blocks.COBBLESTONE.defaultBlockState();
                case BASALT_X -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.X);
                case BASALT_Y -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.Y);
                case BASALT_Z -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.Z);
                case DEDICATED_SANDSTONE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SANDSTONE, null);
                case MUDSTONE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.MUDSTONE, null);
                case LIMESTONE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.LIMESTONE, null);
                case DEDICATED_CONGLOMERATE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.CONGLOMERATE, null);
                case QUARTZITE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.QUARTZITE, null);
                case HORNFELS -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.HORNFELS, null);
                case MARBLE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.MARBLE, null);
                case SLATE_X -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SLATE, net.minecraft.core.Direction.Axis.X);
                case SLATE_Y -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SLATE, net.minecraft.core.Direction.Axis.Y);
                case SLATE_Z -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SLATE, net.minecraft.core.Direction.Axis.Z);
                case SCHIST_X -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SCHIST, net.minecraft.core.Direction.Axis.X);
                case SCHIST_Y -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SCHIST, net.minecraft.core.Direction.Axis.Y);
                case SCHIST_Z -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.SCHIST, net.minecraft.core.Direction.Axis.Z);
                case GNEISS_X -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.GNEISS, net.minecraft.core.Direction.Axis.X);
                case GNEISS_Y -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.GNEISS, net.minecraft.core.Direction.Axis.Y);
                case GNEISS_Z -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.GNEISS, net.minecraft.core.Direction.Axis.Z);
                case DEDICATED_GRANITE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.GRANITE, null);
                case INTERMEDIATE_INTRUSIVE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.INTERMEDIATE_INTRUSIVE, null);
                case MAFIC_INTRUSIVE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.MAFIC_INTRUSIVE, null);
                case DEDICATED_ANDESITE -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.ANDESITE, null);
                case DEDICATED_BASALT_X -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.BASALT, net.minecraft.core.Direction.Axis.X);
                case DEDICATED_BASALT_Y -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.BASALT, net.minecraft.core.Direction.Axis.Y);
                case DEDICATED_BASALT_Z -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.BASALT, net.minecraft.core.Direction.Axis.Z);
                case PYROCLASTIC_TUFF -> dedicatedState(com.geolab.worldgen.geology.ScientificRockType.PYROCLASTIC_TUFF, null);
                case WATER -> Blocks.WATER.defaultBlockState();
                case LAVA -> Blocks.LAVA.defaultBlockState();
                case AIR -> throw new AssertionError("NOISE never writes air");
        };
    }

    private static BlockState dedicatedState(com.geolab.worldgen.geology.ScientificRockType rock, net.minecraft.core.Direction.Axis axis) {
        var state = com.geolab.GeoLabRockBlocks.block(rock).defaultBlockState();
        return axis == null ? state : state.setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, axis);
    }
}
