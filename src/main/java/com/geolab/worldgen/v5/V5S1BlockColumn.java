package com.geolab.worldgen.v5;

/** One-metre solid projection; sub-block remainder is measured, never spent twice. */
public record V5S1BlockColumn(int x, int z, int bedrockTopY, int surfaceY,
                              double surfaceQuantizationMetres, int snowLayers, V5S1Lithology lithology) {
    public V5S1BlockColumn(int x, int z, int bedrockTopY, int surfaceY, double surfaceQuantizationMetres) {
        this(x, z, bedrockTopY, surfaceY, surfaceQuantizationMetres, 0, V5S1Lithology.WEAKER_SANDSTONE);
    }
    public V5S1BlockColumn(int x, int z, int bedrockTopY, int surfaceY,
                            double surfaceQuantizationMetres, int snowLayers) {
        this(x, z, bedrockTopY, surfaceY, surfaceQuantizationMetres, snowLayers, V5S1Lithology.WEAKER_SANDSTONE);
    }
    public V5S1BlockColumn {
        if (bedrockTopY > surfaceY || !Double.isFinite(surfaceQuantizationMetres)
                || surfaceQuantizationMetres < 0 || surfaceQuantizationMetres >= 1 || snowLayers < 0 || snowLayers > 8
                || lithology == null)
            throw new IllegalArgumentException("Invalid V5 solid column projection");
    }
    public int highestOccupiedY() { return surfaceY + (snowLayers > 0 ? 1 : 0); }
    public V5S1Scene.Material surfaceMaterial() {
        return surfaceY > bedrockTopY ? V5S1Scene.Material.SEDIMENT : V5S1Scene.Material.BARE_ROCK;
    }
}
