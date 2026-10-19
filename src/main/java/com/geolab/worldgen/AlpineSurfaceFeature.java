package com.geolab.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Chunk-local realization. No neighbor writes, random tick reliance or runtime world mutation. */
public final class AlpineSurfaceFeature extends Feature<NoneFeatureConfiguration> {
    public AlpineSurfaceFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        HornPeakDensityFunction[] holder = new HornPeakDensityFunction[1];
        level.getLevel().getChunkSource().randomState().router().finalDensity().mapAll(new DensityFunction.Visitor() {
            @Override public DensityFunction apply(DensityFunction f) {
                if (f instanceof HornPeakDensityFunction h
                        && (h.terrain() != null || h.scientific() != null
                            || h.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION)) holder[0] = h;
                return f;
            }
        });
        HornPeakDensityFunction density = holder[0];
        if (density == null) return false; // also safe when the biome is used in an unrelated world preset
        if (density.generationRevision() == ScientificGenerationBridge.GENERATION_REVISION) {
            // Revision 4 is opt-in and must be attached by the scientific
            // preset bootstrap. A marker alone never creates a publication.
            ScientificGenerationBridge bridge = density.requireScientificPublication();
            bridge.requireWorld(level);
            return placeNativeMaterials(level, context.origin(), bridge, DedicatedRockBlockStates.enabled(density.profile()));
        }
        int minX = Math.floorDiv(context.origin().getX(), 16) * 16;
        int minZ = Math.floorDiv(context.origin().getZ(), 16) * 16;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int z = minZ; z < minZ + 16; z++) for (int x = minX; x < minX + 16; x++) {
            AlpineTerrain.Column c = density.column(x, z);
            for (int y = level.getMinY(); y <= level.getMinY() + 2; y++) {
                pos.set(x, y, z);
                level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), 2);
            }
            if (c.hasWater()) {
                // Water level is the first air layer, matching vanilla fluid-level semantics.
                int low = Math.max(level.getMinY() + 5, (int)Math.floor(c.waterBottom()) + 1);
                int high = (int)Math.ceil(c.waterLevel()) - 1;
                for (int y = low; y <= high; y++) {
                    pos.set(x, y, z);
                    if (c.density(y) < 0 && level.getBlockState(pos).isAir()) {
                        level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                    }
                }
                if (c.shoreIce() && c.cavityRoof() <= c.cavityFloor()) {
                    pos.set(x, high, z);
                    if (level.getBlockState(pos).is(Blocks.WATER)) level.setBlock(pos, Blocks.ICE.defaultBlockState(), 2);
                }
            }
            // Separate intervals permit several narrow connections at different
            // heights without flooding the solid rock between them.
            for (var span : c.passages()) {
                if (span.fill() != SeepageNetwork.Fill.WATER) continue;
                for (int y = span.minY(); y <= span.maxY(); y++) {
                    pos.set(x, y, z);
                    if (level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                    if (!c.hasWater() && y > c.surface()) level.scheduleTick(pos, net.minecraft.world.level.material.Fluids.WATER, 5);
                }
            }
            int top = (int)Math.floor(c.surface());
            boolean materialTop=false;
            for(var layer:density.materials(x,z)){
                int low=Math.max(level.getMinY()+5,layer.minY()),high=Math.min(top,layer.maxY());
                for(int y=low;y<=high;y++){
                    pos.set(x,y,z);
                    // Intervals describe deposited host, not permission to fill a
                    // later fracture. Only replace actual, positive-density stone.
                    if(c.density(y)<=0||!level.getBlockState(pos).is(Blocks.STONE))continue;
                    long grain=AlpineRegionPlanner.mix(x*73428767L^z*91227153L^y*438289L^layer.sourceId().hashCode());
                    BlockState state=materialState(layer,x,y,z,grain);
                    if(state.is(Blocks.GRAVEL)&&FallingBlock.isFree(level.getBlockState(pos.below())))
                        state=(layer.cover()==com.geolab.worldgen.v3.ScientificTerrainV3.Cover.TILL?Blocks.COBBLESTONE:Blocks.ANDESITE).defaultBlockState();
                    level.setBlock(pos,state,2);
                    if(y==top)materialTop=true;
                }
            }
            pos.set(x, top, z);
            BlockState original = level.getBlockState(pos);
            if (!materialTop&&!original.is(Blocks.STONE)) continue;
            long texture = AlpineRegionPlanner.mix(x * 73428767L ^ z * 91227153L);
            BlockState surface = switch (c.cover()) {
                case ROCK -> (texture & 15) == 0 ? Blocks.ANDESITE.defaultBlockState() : Blocks.STONE.defaultBlockState();
                case SCREE -> (texture & 3) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
                case BLOCKS, RELICT_DEBRIS -> (texture & 3) == 0 ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
                case TILL -> (texture & 3) == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
                case ERRATIC -> Blocks.GRANITE.defaultBlockState();
                case SEDIMENT -> Blocks.CLAY.defaultBlockState();
            };
            if(!materialTop){
                if(surface.is(Blocks.GRAVEL)&&FallingBlock.isFree(level.getBlockState(pos.below())))
                    surface=(c.cover()==AlpineTerrain.Cover.TILL?Blocks.COARSE_DIRT:Blocks.ANDESITE).defaultBlockState();
                level.setBlock(pos, surface, 2);
            }
            if (!c.hasWater() && (density.scientific()!=null?c.snow()>0:top > 155 && (texture & 255) < 25 * c.snow())) {
                pos.set(x, top + 1, z);
                BlockState snow=Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,
                        density.scientific()!=null?Math.max(1,Math.min(8,(int)c.snow())):1);
                if (level.getBlockState(pos).isAir()&&snow.canSurvive(level,pos)) level.setBlock(pos,snow,2);
            }
        }
        return true;
    }

    /** Revision 4 never enters legacy material, fracture-water or ice paths. */
    private static boolean placeNativeMaterials(WorldGenLevel level, BlockPos origin,
                                                    ScientificGenerationBridge bridge, boolean dedicated) {
        int minX = Math.floorDiv(origin.getX(), 16) * 16;
        int minZ = Math.floorDiv(origin.getZ(), 16) * 16;
        var snapshot = ScientificAsyncNoisePreparation.materialSnapshot(bridge,
                level.getChunk(Math.floorDiv(minX, 16), Math.floorDiv(minZ, 16)));
        snapshot.requireHeightfield();
        var columns = new com.geolab.worldgen.metre.NativeMetreColumnSource.Column[256];
        boolean[] geologyExact = new boolean[256];
        // Validate complete chunk support before making any material writes.
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            if (snapshot.isVoid(dx, dz)) continue;
            var column = snapshot.column(dx, dz);
            columns[dz * 16 + dx] = column;
            if (column.solidTopY() < level.getMinY() || column.solidTopY() > level.getMaxY()
                    || (column.waterFirstAirY().isPresent()
                        && (long) column.waterFirstAirY().getAsInt() > (long) level.getMaxY() + 1))
                throw new IllegalStateException("Approved native column exceeds the generation envelope");
            validateNativeDeposits(level, minX + dx, minZ + dz, column, dedicated);
            geologyExact[dz * 16 + dx] = validateNativeGeology(level,minX+dx,minZ+dz,column, dedicated);
            com.geolab.worldgen.metre.NativeSnowBlockWriter.validate(column,snowAccess(level,minX+dx,minZ+dz));
        }
        int highest = Math.min(level.getMaxY(), snapshot.highestOccupiedY());
        for (int sectionMin = level.getMinY(); sectionMin <= highest; sectionMin += 16) {
            final int low = sectionMin, high = Math.min(sectionMin + 15, level.getMaxY());
            var work = new java.util.BitSet(256);
            for (int i = 0; i < columns.length; i++)
                if (columns[i] != null && NativeMaterialSectionWork.needed(columns[i], geologyExact[i], low, high, level.getMinY()))
                    work.set(i);
            if (work.isEmpty()) continue;
            bridge.requireWorld(level);
            // The callback, including each actual setBlock, is bounded by one section.
            bridge.withChunkWriteLease(snapshot, () -> {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                for (int i = work.nextSetBit(0); i >= 0; i = work.nextSetBit(i + 1)) {
                    int dx = i % 16, dz = i / 16;
                    int x = minX + dx, z = minZ + dz;
                    var column = columns[i];
                    for (int y = Math.max(low, level.getMinY());
                            y <= Math.min(high, Math.min(column.substrateTopY(), level.getMinY() + 2)); y++) {
                        pos.set(x, y, z);
                        level.setBlock(pos, Blocks.BEDROCK.defaultBlockState(), 2);
                    }
                    realizeNativeDeposits(level, x, z, column, low, high, () -> {}, dedicated);
                    if (!geologyExact[i]) realizeNativeGeology(level,x,z,column,low,high, dedicated);
                    com.geolab.worldgen.metre.NativeSnowBlockWriter.write(column,low,high,snowAccess(level,x,z),()->{});
                    realizeNativeStandingWater(level, x, z, column, low, high, () -> {}, dedicated);
                }
            });
        }
        bridge.requireWorld(level);
        snapshot.requireLive();
        return true;
    }

    public static BlockState nativeSnowState(int layers){
        if(layers<1||layers>7)throw new IllegalArgumentException("Snow state outside approved partial layers");
        return Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,layers);
    }
    private static com.geolab.worldgen.metre.NativeSnowBlockWriter.Access snowAccess(WorldGenLevel level,int x,int z){
        var pos=new BlockPos.MutableBlockPos();
        return new com.geolab.worldgen.metre.NativeSnowBlockWriter.Access(){
            public boolean matches(int y,int layers){pos.set(x,y,z);return level.getBlockState(pos).equals(nativeSnowState(layers));}
            public boolean placeholder(int y){pos.set(x,y,z);return level.getBlockState(pos).equals(Blocks.STONE.defaultBlockState());}
            public boolean setSnow(int y,int layers){pos.set(x,y,z);return level.setBlock(pos,nativeSnowState(layers),2);}
        };
    }

    private static boolean validateNativeGeology(WorldGenLevel level,int x,int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column) {
        return validateNativeGeology(level, x, z, column, false);
    }
    private static boolean validateNativeGeology(WorldGenLevel level,int x,int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, boolean dedicated) {
        var pos=new BlockPos.MutableBlockPos();
        var chunk = level.getChunk(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        int localX = x & 15, localZ = z & 15;
        boolean exact = true;
        for(var interval:column.rocks()){
            var expected=DedicatedRockBlockStates.state(interval.material(), dedicated);
            int low = Math.max(interval.minY(), level.getMinY() + 3);
            for (int y = low; y <= interval.maxY();) {
                var section = chunk.getSection(chunk.getSectionIndex(y));
                int end = Math.min(interval.maxY(), (y & ~15) + 15);
                if (section.getStates().bitsPerEntry() == 0) {
                    // ZeroBitStorage independently proves every actual voxel has this state.
                    var actual = section.getBlockState(0, 0, 0);
                    if (!actual.equals(expected) && !actual.is(Blocks.STONE))
                        throw new IllegalStateException("Approved geological interval conflicts with an edit at " + pos.set(x,y,z));
                    if (!actual.equals(expected)) exact = false;
                } else for (int at = y; at <= end; at++) {
                    var actual = section.getBlockState(localX, at & 15, localZ);
                    if (!actual.equals(expected) && !actual.is(Blocks.STONE))
                        throw new IllegalStateException("Approved geological interval conflicts with an edit at " + pos.set(x,at,z));
                    if (!actual.equals(expected)) exact = false;
                }
                y = end + 1;
            }
        }
        return exact;
    }
    /** Vanilla NOISE may leave its exact STONE placeholder. No other natural block is replaceable. */
    private static void realizeNativeGeology(WorldGenLevel level,int x,int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column,int low,int high, boolean dedicated) {
        var pos=new BlockPos.MutableBlockPos();
        for(var interval:column.rocks()){
            var expected=DedicatedRockBlockStates.state(interval.material(), dedicated);
            for(int y=Math.max(Math.max(interval.minY(),low),level.getMinY()+3);y<=Math.min(interval.maxY(),high);y++){
                pos.set(x,y,z);var actual=level.getBlockState(pos);if(actual.equals(expected))continue;
                if(!actual.is(Blocks.STONE)||!level.setBlock(pos,expected,2))throw new IllegalStateException("Approved geological write conflicts or failed at "+pos);
            }
        }
    }

    /** Every frozen deposit voxel must already be positive-density generated stone or its exact material. */
    private static void validateNativeDeposits(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, boolean dedicated) {
        if (column.deposits().isEmpty()) return;
        if (column.substrateTopY() < level.getMinY() || column.solidTopY() > level.getMaxY())
            throw new IllegalStateException("Approved deposit exceeds the generation envelope");
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var layer : column.deposits()) {
            BlockState expected = DedicatedRockBlockStates.depositState(layer, dedicated);
            for (int y = layer.minY(); y <= layer.maxY(); y++) {
                pos.set(x, y, z);
                BlockState actual = level.getBlockState(pos);
                if (!actual.is(Blocks.STONE) && !actual.equals(expected))
                    throw new IllegalStateException("Approved deposit conflicts with realized substrate or an edit at " + pos);
            }
        }
    }

    /** Worldgen-only typed deposits. Does not fill missing density solids or replace unrelated/player blocks. */
    static void realizeNativeDeposits(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column) {
        realizeNativeDeposits(level, x, z, column, () -> {});
    }

    private static void realizeNativeDeposits(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, Runnable authorization) {
        realizeNativeDeposits(level, x, z, column, level.getMinY(), level.getMaxY(), authorization);
    }

    private static void realizeNativeDeposits(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, int minY, int maxY,
            Runnable authorization) {
        realizeNativeDeposits(level, x, z, column, minY, maxY, authorization, false);
    }

    private static void realizeNativeDeposits(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, int minY, int maxY,
            Runnable authorization, boolean dedicated) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (var layer : column.deposits()) {
            BlockState expected = DedicatedRockBlockStates.depositState(layer, dedicated);
            for (int y = Math.max(minY, layer.minY()); y <= Math.min(maxY, layer.maxY()); y++) {
                pos.set(x, y, z);
                BlockState actual = level.getBlockState(pos);
                if (actual.equals(expected)) continue;
                if (!actual.is(Blocks.STONE))
                    throw new IllegalStateException("Approved deposit conflicts with realized substrate or an edit at " + pos);
                authorization.run();
                if (!level.getBlockState(pos).is(Blocks.STONE))
                    throw new IllegalStateException("Approved deposit changed before material write at " + pos);
                if (!level.setBlock(pos, expected, 2))
                    throw new IllegalStateException("Approved deposit write failed at " + pos);
            }
        }
    }

    static BlockState nativeDepositState(com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial material) {
        return switch (material) {
            case CLAY -> Blocks.CLAY.defaultBlockState();
            case COBBLESTONE -> Blocks.COBBLESTONE.defaultBlockState();
            case ANDESITE -> Blocks.ANDESITE.defaultBlockState();
            case COARSE_DIRT -> Blocks.COARSE_DIRT.defaultBlockState();
            case SAND -> Blocks.SAND.defaultBlockState();case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            case STONE -> Blocks.STONE.defaultBlockState();case GRANITE -> Blocks.GRANITE.defaultBlockState();case DIORITE -> Blocks.DIORITE.defaultBlockState();
            case BASALT -> Blocks.BASALT.defaultBlockState();case TUFF -> Blocks.TUFF.defaultBlockState();case SANDSTONE -> Blocks.SANDSTONE.defaultBlockState();
            case CALCITE -> Blocks.CALCITE.defaultBlockState();case DEEPSLATE -> Blocks.DEEPSLATE.defaultBlockState();case OBSIDIAN -> Blocks.OBSIDIAN.defaultBlockState();
        };
    }

    /** Writes the approved native occupancy and vanilla level. Fluid ticks
     * and long-running stability require separate runtime verification. */
    static void realizeNativeStandingWater(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column) {
        realizeNativeStandingWater(level, x, z, column, () -> {});
    }

    private static void realizeNativeStandingWater(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, Runnable authorization) {
        realizeNativeStandingWater(level, x, z, column, level.getMinY(), level.getMaxY(), authorization);
    }

    private static void realizeNativeStandingWater(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, int minY, int maxY,
            Runnable authorization) {
        realizeNativeStandingWater(level, x, z, column, minY, maxY, authorization, false);
    }

    private static void realizeNativeStandingWater(WorldGenLevel level, int x, int z,
            com.geolab.worldgen.metre.NativeMetreColumnSource.Column column, int minY, int maxY,
            Runnable authorization, boolean dedicated) {
        if (column.waterFirstAirY().isEmpty()) return;
        int first = Math.max(minY, column.solidTopY() + 1);
        int last = Math.min(maxY, column.waterFirstAirY().getAsInt() - 1);
        if (first > last) return;
        if (column.solidTopY() < level.getMinY()
                || (long) column.waterFirstAirY().getAsInt() > (long) level.getMaxY() + 1)
            throw new IllegalStateException("Approved standing water exceeds the generation envelope");
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        pos.set(x, column.solidTopY(), z);
        BlockState substrate = level.getBlockState(pos);
        BlockState depositedBed = column.deposits().isEmpty() ? null
                : DedicatedRockBlockStates.depositState(column.deposits().getLast(), dedicated);
        BlockState geologicalBed=column.rocks().isEmpty()?Blocks.STONE.defaultBlockState():DedicatedRockBlockStates.state(column.rockAt(column.substrateTopY()), dedicated);
        if (!substrate.equals(geologicalBed) && !substrate.is(Blocks.BEDROCK)
                && (depositedBed == null || !substrate.equals(depositedBed)))
            throw new IllegalStateException("Approved standing water has no realized native substrate at " + pos);
        // Reject conflicting terrain rather than lowering the head, replacing
        // solid rock, or silently emitting an incomplete approved basin.
        com.geolab.worldgen.metre.NativeWaterBlockWriter.write(column,minY,maxY,new com.geolab.worldgen.metre.NativeWaterBlockWriter.Access() {
            public boolean canContainWater(int y) {pos.set(x,y,z);var actual=level.getBlockState(pos);return actual.isAir()||actual.is(Blocks.WATER);}
            public boolean matchesWater(int y,int fluidLevel) {pos.set(x,y,z);return level.getBlockState(pos).equals(Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,fluidLevel));}
            public boolean setWater(int y,int fluidLevel) {pos.set(x,y,z);return level.setBlock(pos,Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,fluidLevel),2);}
        },authorization);
    }

    static BlockState materialState(com.geolab.worldgen.v3.ScientificTerrainV3.MaterialLayer layer,int x,int y,int z,long grain){
        if(layer.cover()!=com.geolab.worldgen.v3.ScientificTerrainV3.Cover.TILL)return materialState(layer.cover(),grain);
        // Coarse dirt is only a fine-matrix color proxy, not a claim of organic
        // soil. Stone/cobble express intact/broken host fragments, not invented
        // foreign granite. Unsupported gravel uses a stable fragment above.
        return switch(com.geolab.worldgen.v3.TillFabric.grain(layer.tillFabric(),x,y,z)){
            case MATRIX -> Blocks.COARSE_DIRT.defaultBlockState();
            case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            case HOST_CLAST -> Blocks.STONE.defaultBlockState();
            case BROKEN_CLAST -> Blocks.COBBLESTONE.defaultBlockState();
        };
    }
    static BlockState materialState(com.geolab.worldgen.v3.ScientificTerrainV3.Cover cover,long grain){
        return switch(cover){
            case TILL -> ((grain&3)==0?Blocks.COARSE_DIRT:(grain&7)==1?Blocks.ANDESITE:Blocks.GRAVEL).defaultBlockState();
            case SCREE -> ((grain&3)==0?Blocks.GRAVEL:Blocks.ANDESITE).defaultBlockState();
            case BLOCKS,RELICT -> ((grain&3)==0?Blocks.COBBLESTONE:Blocks.ANDESITE).defaultBlockState();
            case ERRATIC -> Blocks.GRANITE.defaultBlockState();
            // Stable vanilla matrix proxy; not unsorted till or a gravity heap.
            case SEDIMENT -> Blocks.CLAY.defaultBlockState();
            case ROCK -> Blocks.STONE.defaultBlockState();
        };
    }
}

