package com.geolab.worldgen;

import java.util.function.DoubleBinaryOperator;

import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Analytic realization of an immutable plan. All queries are chunk-order independent. */
public final class AlpineTerrain {
    public enum Cover { ROCK, SCREE, BLOCKS, RELICT_DEBRIS, TILL, ERRATIC, SEDIMENT }

    public record Column(double surface, double waterLevel, double waterBottom,
                         double cavityFloor, double cavityRoof, Cover cover,
                         double snow, boolean shoreIce, boolean extreme, java.util.List<SeepageNetwork.Span> passages) {
        public Column { passages = java.util.List.copyOf(passages); }
        public Column(double surface, double waterLevel, double waterBottom, double cavityFloor, double cavityRoof,
                      Cover cover, double snow, boolean shoreIce, boolean extreme) {
            this(surface, waterLevel, waterBottom, cavityFloor, cavityRoof, cover, snow, shoreIce, extreme, java.util.List.of());
        }
        public double density(double y) {
            if (y <= -60) return 1; // structural bottom; block palette is a separate layer
            double solid = surface - y;
            if (cavityRoof > cavityFloor) solid = Math.min(solid, Math.max(cavityFloor - y, y - cavityRoof));
            for (var span : passages) if (y >= span.minY() - 0.5 && y < span.maxY() + 0.5) solid = Math.min(solid, -1);
            return solid;
        }
        public boolean hasWater() { return Double.isFinite(waterLevel) && waterLevel > waterBottom; }
        public boolean networkWaterAt(int y) {
            return passages.stream().anyMatch(s -> s.fill() == SeepageNetwork.Fill.WATER && y >= s.minY() && y <= s.maxY());
        }
    }

    private record Near(double t, double distance) {}
    private final AlpineRegionPlanner planner;
    private final DoubleBinaryOperator base;
    private final double shiftX, shiftZ;
    private final java.util.LinkedHashMap<Key, SeepageNetwork.Result> networks = new java.util.LinkedHashMap<>(16, 0.75f, true);

    public AlpineTerrain(long seed, String profile, DoubleBinaryOperator base) {
        this.base = base;
        shiftX = (mix(seed) >>> 16 & 0xfffff) - 524288;
        shiftZ = (mix(seed + 1) >>> 16 & 0xfffff) - 524288;
        this.planner = new AlpineRegionPlanner(seed, profile, DEFAULT_CACHE_CAPACITY,
            (x, z) -> base.applyAsDouble(x + shiftX, z + shiftZ));
    }

    public AlpineRegionPlanner planner() { return planner; }

    public Column column(int x, int z) {
        Column c = hostColumn(x, z);
        var spans = network(planner.atBlock(x, z)).at(x, z);
        return new Column(c.surface(), c.waterLevel(), c.waterBottom(), c.cavityFloor(), c.cavityRoof(),
            c.cover(), c.snow(), c.shoreIce(), c.extreme(), spans);
    }

    public synchronized SeepageNetwork.Result network(Plan plan) {
        var existing = networks.get(plan.key());
        if (existing != null) return existing;
        var result = SeepageNetwork.compile(plan, (x, z) -> {
            Column h = hostColumn(x, z);
            return new SeepageNetwork.Host(h.surface(), h.waterLevel(), h.cover() != Cover.ROCK);
        });
        networks.put(plan.key(), result);
        if (networks.size() > 24) networks.remove(networks.keySet().iterator().next());
        return result;
    }

    private Column hostColumn(int x, int z) {
        Plan p = planner.atBlock(x, z);
        double height = base.applyAsDouble(x + shiftX, z + shiftZ);
        // Latents are interpolated, rather than stepping at the plan boundary.
        double uplift = blendedUplift(x, z);
        height += 22 * (uplift - 0.60);
        double foundation = height;
        Cover cover = Cover.ROCK;
        double snow = p.latents().snow();
        double cavityFloor = 0, cavityRoof = 0;
        double water = Double.NaN, bottom = Double.NaN;
        boolean shoreIce = false;

        for (Event e : p.events()) {
            Near n = shapedNear(e, x, z);
            double reach = e.width() * 2.4;
            double weight = falloff(n.distance() / reach);
            double target = lerp(e.start().y(), e.end().y(), n.t());
            switch (e.kind()) {
                case CREST -> {
                    double endTaper = smooth(clamp(n.t() / 0.22, 0, 1))
                        * (e.causes().isEmpty() ? smooth(clamp((1 - n.t()) / 0.22, 0, 1)) : 1);
                    double widthVariation = 0.74 + 0.26 * Math.sin(n.t() * 2 * Math.PI + p.heading());
                    double ridge = Math.max(0, 1 - n.distance() / (reach * widthVariation));
                    double teeth = p.variant() == Variant.TOOTHED_SUMMIT ? 10 * Math.sin(n.t() * 8 * Math.PI)
                        : p.variant() == Variant.SADDLE_CHAIN ? -26 * Math.pow(Math.sin(n.t() * 3 * Math.PI), 2) : 0;
                    double asymmetry = p.variant() == Variant.ASYMMETRIC_HORN ? 14 * (n.t() - 0.5) : 0;
                    // Vary the summit along its length and taper both ends into
                    // the host mountain. No constant-height capsule end caps.
                    double summitVariation = 0.68 + 0.32 * Math.pow(Math.sin(n.t() * Math.PI * 1.7 + p.heading()), 2);
                    double rise = (0.78 * e.depth() * summitVariation + teeth + asymmetry) * endTaper;
                    height += Math.max(0, rise) * Math.pow(ridge, 1.45);
                }
                case CIRQUE_CUT -> {
                    double bowl = target + e.depth() * Math.pow(n.distance() / Math.max(1, e.width()), 2.2);
                    height = lerp(height, Math.min(height, bowl), weight);
                }
                case VALLEY, TRIBUTARY -> {
                    double transverse = n.distance() / e.width();
                    double floor = target + e.depth() * Math.min(1.3, Math.pow(transverse, 2.6));
                    // Establish a valley floor shared by its lake chain, even where
                    // the legacy foundation is low. Do not build isolated raised rims.
                    height = lerp(height, Math.min(height, floor), weight);
                }
                case ROCK_BAR -> height += e.depth() * falloff(n.distance() / e.width());
                case COLLAPSE_SCAR -> height -= e.depth() * weight;
                case DEBRIS_DEPOSIT, RELICT_DEBRIS_TONGUE -> {
                    if (weight > 0) {
                        double pile = target + e.depth() * (1 - n.t()) + rockTexture(x, z, p.key());
                        height = lerp(height, Math.max(height, pile), weight);
                        if (weight > 0.18) cover = e.kind() == Kind.RELICT_DEBRIS_TONGUE ? Cover.RELICT_DEBRIS
                            : p.variant() == Variant.SCREE_APRON || p.variant() == Variant.DEBRIS_CONE ? Cover.SCREE : Cover.BLOCKS;
                    }
                }
                default -> { /* hydrology and openings have a second, shared pass */ }
            }
        }

        for (Event e : p.events(Kind.LAKE_BASIN)) {
            // Unequal axes and shoreline modulation avoid perfect circular craters.
            double dx = x - e.start().x(), dz = z - e.start().z();
            double along = Math.cos(p.heading()) * dx + Math.sin(p.heading()) * dz;
            double across = -Math.sin(p.heading()) * dx + Math.cos(p.heading()) * dz;
            double irregular = 1 + 0.085 * Math.sin(along / 21 + across / 25);
            double r = Math.hypot(along, across / 0.72) / (e.width() * irregular);
            double level = Math.floor(e.start().y());
            if (r < 1.55) {
                double basinBed = level - e.depth() * Math.pow(Math.max(0, 1 - r * r), 0.85);
                double bank = level + 3 + 25 * Math.pow(Math.max(0, r - 1), 1.5);
                if (r < 1) {
                    height = basinBed;
                    water = level; bottom = basinBed;
                    double icePatch = noise01(Math.floorDiv(x, 9), Math.floorDiv(z, 9), p.key().x() * 37L + p.key().z());
                    shoreIce = (r > 0.80 && icePatch < snow * 0.6)
                        || (r > 0.25 && r < 0.75 && icePatch < snow * 0.035);
                } else if (!Double.isFinite(water)) {
                    // Legacy v2 geometry is retained for existing saved generator
                    // settings. V3 must use a solved dry basin and real outlet;
                    // merely deleting this bank while keeping v2's forced water
                    // level would create leaking/unsupported lakes, not a fix.
                    height = lerp(height, Math.max(height, bank), falloff((r - 1) / 0.55));
                }
            }
        }


        for (Event e : p.events(Kind.BLOCK_VOID)) {
            Near n = near(e, x, z);
            if (n.distance() < e.width() && !Double.isFinite(water) && !nearPlannedWater(p, x, z)) {
                double roof = lerp(e.start().y(), e.end().y(), n.t()) + e.depth();
                if (height - roof >= 5) {
                    cavityRoof = roof;
                    cavityFloor = roof - 2 * e.depth();
                }
            }
        }
        // Local events vanish with zero derivative before a plan boundary.
        // The original continuous foundation remains visible between event centers.
        int localX = Math.floorMod(x, REGION_SIZE), localZ = Math.floorMod(z, REGION_SIZE);
        int edgeDistance = Math.min(Math.min(localX, REGION_SIZE - localX), Math.min(localZ, REGION_SIZE - localZ));
        double envelope = smooth(clamp(edgeDistance / 64.0, 0, 1));
        height = lerp(foundation, height, envelope);
        // Smoothly fit exceptional overlapping peaks under the world's ceiling;
        // a hard clamp would create flat-topped summit plateaus.
        if (height > 280) height = 280 + 28 * Math.tanh((height - 280) / 28);
        return new Column(height, water, bottom, cavityFloor, cavityRoof, cover, snow, shoreIce, p.extreme());
    }

    private double blendedUplift(int x, int z) {
        double gx = (double)x / REGION_SIZE - 0.5, gz = (double)z / REGION_SIZE - 0.5;
        int ix = (int)Math.floor(gx), iz = (int)Math.floor(gz);
        double tx = smooth(gx - ix), tz = smooth(gz - iz);
        return lerp(lerp(planner.plan(ix, iz).latents().uplift(), planner.plan(ix + 1, iz).latents().uplift(), tx),
            lerp(planner.plan(ix, iz + 1).latents().uplift(), planner.plan(ix + 1, iz + 1).latents().uplift(), tx), tz);
    }

    private static Near near(Event e, double x, double z) {
        double dx = e.end().x() - e.start().x(), dz = e.end().z() - e.start().z();
        double l2 = dx * dx + dz * dz;
        double t = l2 == 0 ? 0 : clamp(((x - e.start().x()) * dx + (z - e.start().z()) * dz) / l2, 0, 1);
        return new Near(t, Math.hypot(x - lerp(e.start().x(), e.end().x(), t), z - lerp(e.start().z(), e.end().z(), t)));
    }

    private static Near shapedNear(Event e, double x, double z) {
        Near straight = near(e, x, z);
        if (e.kind() != Kind.CREST && e.kind() != Kind.CIRQUE_CUT && e.kind() != Kind.VALLEY && e.kind() != Kind.TRIBUTARY)
            return straight;
        double dx = e.end().x() - e.start().x(), dz = e.end().z() - e.start().z();
        double length = Math.hypot(dx, dz);
        if (length == 0) return straight;
        double phase = e.start().x() * 0.013 + e.start().z() * 0.017;
        double bend = Math.sin(Math.PI * straight.t()) * (18 * Math.sin(phase) + 12 * Math.sin(2 * Math.PI * straight.t() + phase));
        double px = lerp(e.start().x(), e.end().x(), straight.t()) - dz / length * bend;
        double pz = lerp(e.start().z(), e.end().z(), straight.t()) + dx / length * bend;
        return new Near(straight.t(), Math.hypot(x - px, z - pz));
    }

    private static boolean nearPlannedWater(Plan plan, int x, int z) {
        // Independent boulder voids must not punch an accidental drain through
        // a lake bank. Intended wet tunnels are handled by DEBRIS_SEEPAGE_LINK.
        for (Event e : plan.events()) {
            if (e.kind() == Kind.LAKE_BASIN && near(e, x, z).distance() < e.width() * 1.1 + 6) return true;
            if ((e.kind() == Kind.SEEPAGE_LINK || e.kind() == Kind.DEBRIS_SEEPAGE_LINK) && near(e, x, z).distance() < e.width() + 6) return true;
        }
        return false;
    }

    private static double rockTexture(int x, int z, Key key) {
        return 2 * noise01(Math.floorDiv(x, 3), Math.floorDiv(z, 3), key.x() * 31L + key.z());
    }
    private static double noise01(int x, int z, long salt) {
        return (mix(x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt) >>> 11) * 0x1.0p-53;
    }
    private static double falloff(double r) { return r >= 1 ? 0 : 1 - smooth(Math.max(0, r)); }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double clamp(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }
}
