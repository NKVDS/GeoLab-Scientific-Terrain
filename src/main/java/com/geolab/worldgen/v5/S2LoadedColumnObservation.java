package com.geolab.worldgen.v5;

import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.IntFunction;

/** Read-only inventory of one already loaded column, independent of the generator's claims. */
public final class S2LoadedColumnObservation {
    private S2LoadedColumnObservation() {}
    public enum Material { AIR, STONE, GRAVEL, SNOW_BLOCK, SNOW_LAYER, OTHER }
    public record Block(Material material, int snowLayers, String description) {
        public Block {
            Objects.requireNonNull(material);
            Objects.requireNonNull(description);
            if (material == Material.SNOW_LAYER ? snowLayers < 1 || snowLayers > 8 : snowLayers != 0)
                throw new IllegalArgumentException("Invalid observed snow layers");
        }
    }
    public record Summary(OptionalInt topY, String topDescription, int stoneBlocks, int gravelBlocks,
                          int snowBlocks, int snowLayerEighths, int otherBlocks, int sampledBlocks) {
        public double snowMetres() { return snowBlocks + snowLayerEighths / 8.0; }
    }

    /** Bounds are inclusive. This method never requests a neighbouring column or world generation. */
    public static Summary read(int minY, int maxY, IntFunction<Block> loadedBlock) {
        Objects.requireNonNull(loadedBlock);
        long height = (long) maxY - minY + 1;
        if (height < 1 || height > 8192) throw new IllegalArgumentException("Unsupported observation height");
        OptionalInt top = OptionalInt.empty();
        String description = "air";
        int stone = 0, gravel = 0, snow = 0, layers = 0, other = 0;
        for (int offset = (int) height - 1; offset >= 0; offset--) {
            int y = minY + offset;
            Block block = Objects.requireNonNull(loadedBlock.apply(y));
            if (top.isEmpty() && block.material() != Material.AIR) {
                top = OptionalInt.of(y);
                description = block.description();
            }
            switch (block.material()) {
                case AIR -> { }
                case STONE -> stone++;
                case GRAVEL -> gravel++;
                case SNOW_BLOCK -> snow++;
                case SNOW_LAYER -> layers += block.snowLayers();
                case OTHER -> other++;
            }
        }
        return new Summary(top, description, stone, gravel, snow, layers, other, (int) height);
    }
}
