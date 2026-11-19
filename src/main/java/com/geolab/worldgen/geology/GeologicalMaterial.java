package com.geolab.worldgen.geology;

import java.util.Objects;

/** Geological identity and teaching properties are independent of the vanilla visual proxy. */
public record GeologicalMaterial(String unitId, Lithology lithology, String origin,
        Properties properties, Structure structure, String alteration) {
    public enum Proxy {
        STONE, GRANITE, DIORITE, ANDESITE, BASALT, TUFF, OBSIDIAN, SANDSTONE, CALCITE, DEEPSLATE, COBBLESTONE;
        public String blockId() { return "minecraft:" + name().toLowerCase(java.util.Locale.ROOT); }
    }
    public enum Lithology {
        SANDSTONE(Proxy.SANDSTONE, .96, .04, 0), MUDSTONE(Proxy.STONE, .8, .2, 0),
        CONGLOMERATE(Proxy.COBBLESTONE, .92, .08, 0),
        CARBONATE_ROCK(Proxy.CALCITE, 0, 0, 1),
        GRANITIC_INTRUSIVE(Proxy.GRANITE, 1, 0, 0), INTERMEDIATE_INTRUSIVE(Proxy.DIORITE, 1, 0, 0),
        MAFIC_INTRUSIVE_PROXY(Proxy.STONE, 1, 0, 0),
        HORNFELS_PROXY(Proxy.STONE, .8, .2, 0), QUARTZITE_PROXY(Proxy.SANDSTONE, .96, .04, 0),
        MARBLE_PROXY(Proxy.CALCITE, 0, 0, 1), SLATE_PROXY(Proxy.DEEPSLATE, .8, .2, 0),
        SCHIST_PROXY(Proxy.DEEPSLATE, .8, .2, 0),
        GNEISS_PROXY(Proxy.STONE, 1, 0, 0), BASALT(Proxy.BASALT, 1, 0, 0),
        ANDESITE(Proxy.ANDESITE, 1, 0, 0), RHYOLITE_PROXY(Proxy.STONE, 1, 0, 0), BASALT_BRECCIA_PROXY(Proxy.COBBLESTONE,1,0,0),
        VOLCANIC_GLASS(Proxy.OBSIDIAN, 1, 0, 0), CONSOLIDATED_TUFF(Proxy.TUFF, 1, 0, 0);
        private final Proxy proxy;
        private final Composition composition;
        Lithology(Proxy proxy, double silicate, double clay, double carbonate) {
            this.proxy = proxy; this.composition = new Composition(silicate, clay, carbonate);
        }
        public Proxy proxy() { return proxy; }
        /** Declared broad source fractions, not a mineralogical inversion from a block texture. */
        public Composition composition() { return composition; }
    }
    public record Composition(double silicate, double clayBearingSource, double carbonate) {
        public Composition {
            finite(silicate, clayBearingSource, carbonate);
            if (silicate < 0 || clayBearingSource < 0 || carbonate < 0
                    || Math.abs(silicate + clayBearingSource + carbonate - 1) > 1e-10)
                throw new IllegalArgumentException("Composition fractions must close");
        }
    }
    /** SI conductivity and density; resistance/joints are explicitly dimensionless teaching proxies. */
    public record Properties(double grainDensityKgM3, double porosity, double conductivityMPerS,
            double resistance, double jointDensity, String calibration) {
        public Properties {
            finite(grainDensityKgM3, porosity, conductivityMPerS, resistance, jointDensity);
            text(calibration);
            if (grainDensityKgM3 <= 0 || porosity < 0 || porosity >= 1 || conductivityMPerS < 0
                    || resistance < 0 || resistance > 1 || jointDensity < 0 || jointDensity > 1)
                throw new IllegalArgumentException("Invalid rock teaching properties");
        }
    }
    public record Structure(double normalX, double normalY, double normalZ, boolean foliated,
            double connectedApertureMetres, String evidence) {
        public Structure {
            finite(normalX, normalY, normalZ, connectedApertureMetres); text(evidence);
            if (Math.abs(normalX * normalX + normalY * normalY + normalZ * normalZ - 1) > 1e-8
                    || connectedApertureMetres < 0 || connectedApertureMetres >= 1)
                throw new IllegalArgumentException("Invalid unit normal/subgrid fracture aperture");
        }
    }
    public GeologicalMaterial {
        text(unitId); text(origin); text(alteration); Objects.requireNonNull(lithology);
        Objects.requireNonNull(properties); Objects.requireNonNull(structure);
    }
    public Proxy proxy() { return lithology.proxy(); }
    public Composition composition() { return lithology.composition(); }
    /** Metamorphic proxies retain input component bookkeeping; their present clay mineral
     * fraction is unknown without a reaction model, rather than equating source clay to final clay. */
    public java.util.OptionalDouble clayMineralFraction(){return switch(lithology){
        case HORNFELS_PROXY,QUARTZITE_PROXY,MARBLE_PROXY,SLATE_PROXY,SCHIST_PROXY,GNEISS_PROXY->java.util.OptionalDouble.empty();
        default->java.util.OptionalDouble.of(composition().clayBearingSource());
    };}
    static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing geological evidence");
    }
    static void finite(double... values) {
        for (double v : values) if (!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite geology");
    }
}
