package com.geolab.worldgen.v5.dag;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Stage {@code G2b} chunk-clipped sub-grid clast/cryosphere microform realizer.
 *
 * <p>Consumes deterministic {@link FrozenMacroPatch.PlannedMicroform} anchors planned in {@code G1}
 * and clips every voxel strictly to the current {@code 16 x 16} {@link ChunkAccess} footprint:
 * <ul>
 *   <li>Zero neighbor-chunk reads or writes (100% chunk-order independent and deadlock-free).</li>
 *   <li>Enforces spillway keep-out masks so clasts never dam active runoff channels.</li>
 *   <li>Roots every placed clast column into the underlying solid horizon so zero voxels float.</li>
 * </ul>
 */
public final class S2PlannedMicroformFeature extends Feature<NoneFeatureConfiguration> {

    public S2PlannedMicroformFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        var serverLevel = level.getLevel();
        if (serverLevel != null
                && serverLevel.getChunkSource().getGenerator()
                        instanceof com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator s2Gen) {
            S2MacroPatchEngine engine = s2Gen.macroPatchEngine().orElse(null);
            if (engine != null) {
                ChunkAccess chunk = level.getChunk(context.origin());
                return placeInChunk(chunk, engine) > 0;
            }
        }
        return false;
    }

    /**
     * Deterministically places all intersecting planned microforms strictly inside {@code chunk},
     * updating only {@code chunk} itself and returning the number of modified voxels.
     */
    public static int placeInChunk(ChunkAccess chunk, S2MacroPatchEngine engine) {
        int chunkX = chunk.getPos().x();
        int chunkZ = chunk.getPos().z();
        int minBlockX = chunk.getPos().getMinBlockX();
        int minBlockZ = chunk.getPos().getMinBlockZ();
        int maxBlockX = minBlockX + 15;
        int maxBlockZ = minBlockZ + 15;

        int centerPx = Math.floorDiv(chunkX, 8);
        int centerPz = Math.floorDiv(chunkZ, 8);
        // Check neighboring MacroPatch only when chunk touches the outer 1-chunk margin of the 8x8 patch
        int minPx = (Math.floorMod(chunkX, 8) == 0) ? centerPx - 1 : centerPx;
        int maxPx = (Math.floorMod(chunkX, 8) == 7) ? centerPx + 1 : centerPx;
        int minPz = (Math.floorMod(chunkZ, 8) == 0) ? centerPz - 1 : centerPz;
        int maxPz = (Math.floorMod(chunkZ, 8) == 7) ? centerPz + 1 : centerPz;

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int placedVoxels = 0;

        for (int pz = minPz; pz <= maxPz; pz++) {
            for (int px = minPx; px <= maxPx; px++) {
                FrozenMacroPatch patch = engine.macroPatch(px, pz);
                List<FrozenMacroPatch.PlannedMicroform> microforms = patch.microforms();
                if (microforms.isEmpty()) {
                    continue;
                }
                for (FrozenMacroPatch.PlannedMicroform mf : microforms) {
                    int x0 = Math.max(minBlockX, mf.anchorBlockX() - mf.radiusX());
                    int x1 = Math.min(maxBlockX, mf.anchorBlockX() + mf.radiusX());
                    int z0 = Math.max(minBlockZ, mf.anchorBlockZ() - mf.radiusZ());
                    int z1 = Math.min(maxBlockZ, mf.anchorBlockZ() + mf.radiusZ());
                    if (x0 > x1 || z0 > z1) {
                        continue;
                    }
                    placedVoxels += stampClippedMicroform(chunk, engine, mf, x0, x1, z0, z1, pos);
                }
            }
        }
        return placedVoxels;
    }

    private static int stampClippedMicroform(
            ChunkAccess chunk,
            S2MacroPatchEngine engine,
            FrozenMacroPatch.PlannedMicroform mf,
            int x0,
            int x1,
            int z0,
            int z1,
            BlockPos.MutableBlockPos pos) {
        BlockState clastState = stateForMicroform(mf);
        double invRx = 1.0 / Math.max(1.0, mf.radiusX() + 0.35);
        double invRy = 1.0 / Math.max(1.0, mf.radiusY() + 0.35);
        double invRz = 1.0 / Math.max(1.0, mf.radiusZ() + 0.35);

        int chunkMinX = chunk.getPos().getMinBlockX();
        int chunkMinZ = chunk.getPos().getMinBlockZ();
        var wsHeightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var ofHeightmap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);

        int count = 0;
        for (int wz = z0; wz <= z1; wz++) {
            for (int wx = x0; wx <= x1; wx++) {
                // Verify spillway keepout at this exact voxel's 4m cell
                int ownPx = S2MacroPatchEngine.patchCoordFromBlock(wx);
                int ownPz = S2MacroPatchEngine.patchCoordFromBlock(wz);
                FrozenMacroPatch ownPatch = engine.macroPatch(ownPx, ownPz);
                int gx = Math.floorDiv(wx, 4);
                int gz = Math.floorDiv(wz, 4);
                if (ownPatch.isSpillwayKeepout(gx, gz)) {
                    continue;
                }

                double dx = (wx - mf.anchorBlockX()) * invRx;
                double dz = (wz - mf.anchorBlockZ()) * invRz;
                double horizSq = dx * dx + dz * dz;
                if (horizSq > 1.0) {
                    continue;
                }

                int lx = wx - chunkMinX;
                int lz = wz - chunkMinZ;
                // Find solid ground top in this column directly from the chunk so the boulder roots cleanly without floating!
                int scanStart = Math.min(TallWorldSpec.NATURAL_MAX_Y,
                        Math.max(mf.baseGroundY() + 4, ofHeightmap.getFirstAvailable(lx, lz)));
                int localGroundY = findSolidGroundY(chunk, pos, wx, wz, scanStart, mf.baseGroundY() - 6);
                if (localGroundY < TallWorldSpec.NATURAL_MIN_Y) {
                    continue;
                }

                // Angular faceted rockfall norm: max-chebyshev blend with ellipsoid
                double verticalSpan = StrictMath.sqrt(Math.max(0.0, 1.0 - horizSq)) / invRy;
                int topY = Math.min(TallWorldSpec.NATURAL_MAX_Y - 1,
                        (int) StrictMath.floor(localGroundY + verticalSpan));
                int rootY = Math.max(TallWorldSpec.NATURAL_MIN_Y, localGroundY - 1);
                if (topY < localGroundY) {
                    continue;
                }

                for (int y = rootY; y <= topY; y++) {
                    chunk.setBlockState(pos.set(wx, y, wz), clastState, 0);
                    wsHeightmap.update(lx, y, lz, clastState);
                    ofHeightmap.update(lx, y, lz, clastState);
                    count++;
                }
            }
        }
        return count;
    }

    private static int findSolidGroundY(
            ChunkAccess chunk,
            BlockPos.MutableBlockPos pos,
            int wx,
            int wz,
            int maxScanY,
            int minScanY) {
        int floor = Math.max(TallWorldSpec.NATURAL_MIN_Y, minScanY);
        for (int y = maxScanY; y >= floor; y--) {
            BlockState s = chunk.getBlockState(pos.set(wx, y, wz));
            if (!s.isAir() && !s.is(Blocks.SNOW) && !s.is(Blocks.SNOW_BLOCK) && !s.is(Blocks.WATER)) {
                return y;
            }
        }
        return floor - 1;
    }

    private static BlockState stateForMicroform(FrozenMacroPatch.PlannedMicroform mf) {
        if (mf.kind() == FrozenMacroPatch.PlannedMicroform.Kind.AVALANCHE_SNOW_CONE) {
            return Blocks.SNOW_BLOCK.defaultBlockState();
        }
        ScientificRockType rock = mf.clastRock();
        BlockState base = GeoLabRockBlocks.block(rock).defaultBlockState();
        if (rock.oriented()) {
            // Disoriented fallen clast axis derived deterministically from anchor coordinates
            Direction.Axis clastAxis = switch (Math.floorMod(mf.anchorBlockX() * 31 + mf.anchorBlockZ(), 3)) {
                case 0 -> Direction.Axis.X;
                case 1 -> Direction.Axis.Y;
                default -> Direction.Axis.Z;
            };
            return base.setValue(RotatedPillarBlock.AXIS, clastAxis);
        }
        return base;
    }
}
