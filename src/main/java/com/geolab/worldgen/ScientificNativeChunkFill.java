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

    enum NoiseMaterial { STONE, WATER, LAVA, AIR, GRANITE, DIORITE, ANDESITE, TUFF, OBSIDIAN,
        SANDSTONE, CALCITE, DEEPSLATE, BASALT_X, BASALT_Y, BASALT_Z, COBBLESTONE }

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
    }

    private ScientificNativeChunkFill() {}

    /** Default/non-V4 callers retain the engine path; opted-in unsupported V4 fails closed. */
    public static boolean fillIfApplicable(NoiseBasedChunkGenerator generator, Blender blender,
            StructureManager structures, RandomState randomState, ChunkAccess chunk,
            int cellMinY, int cellCountY) {
        if (!ScientificNativeFillExperiment.enabled()) {
            if (DISABLED_LOGGED.compareAndSet(false, true))
                LOGGER.info("SCIENTIFIC_NATIVE_FILL_DISABLED property={} value=false mode=vanilla_noise_scientific_bridge",
                        ScientificNativeFillExperiment.PROPERTY);
            return false;
        }
        NoiseGeneratorSettings settings = generator.generatorSettings().value();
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
        requireSupported(new Capabilities(exact, noise.minY(), noise.height(), noise.getCellWidth(),
                noise.getCellHeight(), settings.seaLevel(), settings.defaultBlock() == Blocks.STONE.defaultBlockState(),
                settings.defaultFluid() == Blocks.WATER.defaultBlockState(), settings.isAquifersEnabled(),
                settings.oreVeinsEnabled(), !blender.isEmpty(),
                Beardifier.forStructuresInChunk(structures, chunk.getPos()) != Beardifier.EMPTY,
                SharedConstants.DEBUG_AQUIFERS || SharedConstants.DEBUG_DISABLE_FLUID_GENERATION
                        || SharedConstants.debugVoidTerrain(chunk.getPos())));
        if (chunk.getMinY() != noise.minY() || chunk.getHeight() != noise.height()
                || chunk.getSectionsCount() != TallWorldSpec.HEIGHT / 16
                || chunk.getHeightAccessorForGeneration().getMinY() != noise.minY()
                || chunk.getHeightAccessorForGeneration().getHeight() != noise.height()
                || cellMinY != Math.floorDiv(noise.minY(), noise.getCellHeight())
                || cellCountY != noise.height() / noise.getCellHeight())
            throw unsupported("chunk/generation height or cell bounds");

        HornPeakDensityFunction horn = (HornPeakDensityFunction) finalDensity;
        ScientificGenerationBridge bridge = horn.requireScientificPublication();
        for (var density : densities)
            if (!isNative(density) || !density.profile().equals(horn.profile())
                    || density.requireScientificPublication() != bridge)
                throw unsupported("mixed router revisions, profiles or publications");
        bridge.approvalFingerprint();
        var pos = chunk.getPos();
        ChunkColumnSnapshot snapshot = bridge.chunkSnapshot(pos.x(), pos.z());
        snapshot.requireWorldOwner(bridge);
        writeHeightfield(snapshot, settings.seaLevel(),
                writes -> bridge.withChunkWriteLease(snapshot, writes), new ChunkSectionWriter(chunk));
        snapshot.requireWorldOwner(bridge);
        bridge.approvalFingerprint();
        // A requested experiment is not evidence of use: emit only after a completed leased fill.
        if (APPLIED_LOGGED.compareAndSet(false, true))
            LOGGER.info("SCIENTIFIC_NATIVE_FILL_APPLIED property={} value=true mode=experimental_native_heightfield chunk_x={} chunk_z={}",
                    ScientificNativeFillExperiment.PROPERTY, pos.x(), pos.z());
        return true;
    }

    static void requireSupported(Capabilities capability) {
        if (!capability.exactFinalDensity()) throw unsupported("exact final Horn V4 density");
        if (capability.minY() != TallWorldSpec.MIN_Y || capability.height() != TallWorldSpec.HEIGHT
                || capability.cellWidth() != 4 || capability.cellHeight() != 8)
            throw unsupported("exact scientific storage/cell bounds");
        if (capability.seaLevel() != SEA_LEVEL || !capability.stone() || !capability.water())
            throw unsupported("stone/water/sea-level settings");
        if (capability.aquifers() || capability.oreVeins()) throw unsupported("aquifers or ore veins");
        if (capability.blending() || capability.beardifier()) throw unsupported("blending or structure terrain adjustment");
        if (capability.debug()) throw unsupported("debug terrain/fluid overrides");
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
        Objects.requireNonNull(snapshot, "chunk snapshot").requireHeightfield();
        Objects.requireNonNull(lease, "section write lease");
        Objects.requireNonNull(writer, "section writer");
        Object storageOwner = Objects.requireNonNull(writer.storageOwner(), "section storage owner");
        if (snapshot.minY() != TallWorldSpec.MIN_Y || snapshot.maxYExclusive() != TallWorldSpec.MAX_BLOCK_Y + 1)
            throw unsupported("snapshot storage envelope");
        int[] solidTops = new int[256];
        var columns = new com.geolab.worldgen.metre.NativeMetreColumnSource.Column[256];
        int highestNoiseY = seaLevel - 1;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            // Do not consume snapshot WATER spans here: their realization belongs
            // to AlpineSurfaceFeature, after all NOISE-stage solids remain stone.
            var column=snapshot.column(x,z);columns[z*16+x]=column;
            int top = column.solidTopY();
            solidTops[z * 16 + x] = top;
            highestNoiseY = Math.max(highestNoiseY, top);
        }
        snapshot.requireLive();
        for (int firstY = snapshot.maxYExclusive() - 16; firstY >= snapshot.minY(); firstY -= 16) {
            snapshot.requireLive();
            // Vanilla does not write AIR, including over pre-existing structures.
            // This bound proves the entire NOISE result is AIR; it is not a height reduction.
            if (firstY > highestNoiseY) continue;
            final int sectionY = firstY;
            lease.run(() -> SectionWritePermits.withPermit(storageOwner, () -> {
                snapshot.requireLive();
                writer.beginSection(sectionY);
                for (int y = sectionY + 15; y >= sectionY; y--) {
                    for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                        var c=columns[z*16+x];
                        NoiseMaterial material = c.rocks().isEmpty()?noiseMaterial(solidTops[z * 16 + x], y, seaLevel):
                                y>c.solidTopY()?NoiseMaterial.AIR:y>c.substrateTopY()?NoiseMaterial.STONE:rockMaterial(c.rockAt(y));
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
            BlockState state = switch (material) {
                case STONE -> Blocks.STONE.defaultBlockState();
                case GRANITE -> Blocks.GRANITE.defaultBlockState();case DIORITE -> Blocks.DIORITE.defaultBlockState();
                case ANDESITE -> Blocks.ANDESITE.defaultBlockState();case TUFF -> Blocks.TUFF.defaultBlockState();
                case OBSIDIAN -> Blocks.OBSIDIAN.defaultBlockState();case SANDSTONE -> Blocks.SANDSTONE.defaultBlockState();
                case CALCITE -> Blocks.CALCITE.defaultBlockState();case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();
                case COBBLESTONE -> Blocks.COBBLESTONE.defaultBlockState();
                case BASALT_X -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.X);
                case BASALT_Y -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.Y);
                case BASALT_Z -> Blocks.BASALT.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,net.minecraft.core.Direction.Axis.Z);
                case WATER -> Blocks.WATER.defaultBlockState();
                case LAVA -> Blocks.LAVA.defaultBlockState();
                case AIR -> throw new AssertionError("NOISE never writes air");
            };
            // fillFromNoise has already acquired every section. Keep its palette,
            // block/fluid counts and later light stage, just like vanilla doFill.
            section.setBlockState(x, y & 15, z, state, false);
            oceanFloor.update(x, y, z, state);
            worldSurface.update(x, y, z, state);
            // Aquifer.createDisabled.shouldScheduleFluidUpdate() is always false.
        }
    }
}
