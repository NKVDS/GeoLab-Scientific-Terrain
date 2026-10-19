package com.geolab.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import java.util.Optional;
import com.geolab.worldgen.v3.GenerationSeedScope;
import com.geolab.worldgen.v3.ScientificTerrainV3;
import com.geolab.worldgen.exhibit.ScientificBareRockPlan;
import com.geolab.worldgen.metre.MetreValleyNetwork;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import java.util.List;

/**
 * Continuous alpine terrain field.
 *
 * <p>The first implementation treated every 256-block cell as an independent
 * landform and attempted to hide the seams with a narrow edge blend. That is
 * fundamentally the wrong abstraction for a mountain system: a ridge, valley
 * and cirque must be continuous across the sampling grid. This function now
 * builds one continuous low-frequency massif, then adds bounded ridge, valley
 * and glacial-bowl terms at smaller scales. The grid is only used by the
 * codec's historical parameters; it is no longer a terrain boundary.</p>
 */
public final class HornPeakDensityFunction implements DensityFunction.SimpleFunction {
    public static final MapCodec<HornPeakDensityFunction> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Codec.STRING.optionalFieldOf("profile", "horn_peak").forGetter(HornPeakDensityFunction::profile),
        Codec.INT.optionalFieldOf("cell_size", 384).forGetter(HornPeakDensityFunction::cellSize),
        Codec.INT.optionalFieldOf("base_height", 88).forGetter(HornPeakDensityFunction::baseHeight),
        Codec.INT.optionalFieldOf("peak_height", 208).forGetter(HornPeakDensityFunction::peakHeight),
        Codec.INT.optionalFieldOf("cirque_count", 4).forGetter(HornPeakDensityFunction::cirqueCount),
        Codec.DOUBLE.optionalFieldOf("variation", 0.65).forGetter(HornPeakDensityFunction::variation),
        DensityFunction.NoiseHolder.CODEC.optionalFieldOf("regional_seed").forGetter(HornPeakDensityFunction::regionalSeed),
        Codec.intRange(2,4).optionalFieldOf("generation_revision",2).forGetter(HornPeakDensityFunction::generationRevision),
        Codec.BOOL.optionalFieldOf("experimental_native_fill").forGetter(HornPeakDensityFunction::nativeFill)
    ).apply(instance, HornPeakDensityFunction::new));
    public static final KeyDispatchDataCodec<HornPeakDensityFunction> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    private final String profile;
    private final int cellSize;
    private final int baseHeight;
    private final int peakHeight;
    private final int cirqueCount;
    private final double variation;
    private final Optional<DensityFunction.NoiseHolder> regionalSeed;
    private final AlpineTerrain terrain;
    private final ScientificTerrainV3 scientific;
    private final ScientificBareRockPlan.Permit bareRockPermit;
    /** Explicit revision-4 publication; never inferred from base/peak height. */
    private volatile ScientificGenerationBridge scientificBridge;
    /** Native metre-scale drainage host used only by the tall scientific preset. */
    private final MetreValleyNetwork metreValley;
    private final String metreHostFingerprint;
    private final long scientificSeed;
    private final boolean scientificBound;
    private final int generationRevision;
    // Execution choice is saved separately from the scientific profile/terrain identity.
    private final Optional<Boolean> nativeFill;
    private final ThreadLocal<ColumnCache> columns = ThreadLocal.withInitial(ColumnCache::new);

    private static final class ColumnCache {
        int chunkX = Integer.MIN_VALUE, chunkZ = Integer.MIN_VALUE;
        final AlpineTerrain.Column[] values = new AlpineTerrain.Column[256];
        final ScientificTerrainV3.Sample[] samples = new ScientificTerrainV3.Sample[256];
    }

    public HornPeakDensityFunction(String profile, int cellSize, int baseHeight, int peakHeight,
                                   int cirqueCount, double variation) {
        this(profile, cellSize, baseHeight, peakHeight, cirqueCount, variation, Optional.empty());
    }

    public HornPeakDensityFunction(String profile, int cellSize, int baseHeight, int peakHeight,
                                   int cirqueCount, double variation, Optional<DensityFunction.NoiseHolder> regionalSeed) {
        this(profile,cellSize,baseHeight,peakHeight,cirqueCount,variation,regionalSeed,2);
    }

    public HornPeakDensityFunction(String profile, int cellSize, int baseHeight, int peakHeight,
                                   int cirqueCount, double variation, Optional<DensityFunction.NoiseHolder> regionalSeed,int generationRevision) {
        this(profile, cellSize, baseHeight, peakHeight, cirqueCount, variation, regionalSeed, generationRevision, Optional.empty());
    }

    public HornPeakDensityFunction(String profile, int cellSize, int baseHeight, int peakHeight,
                                   int cirqueCount, double variation, Optional<DensityFunction.NoiseHolder> regionalSeed,
                                   int generationRevision, Optional<Boolean> nativeFill) {
        this.profile = profile;
        this.cellSize = Math.max(96, cellSize);
        this.baseHeight = Math.max(40, baseHeight);
        this.peakHeight = Math.max(this.baseHeight + 16, peakHeight);
        this.cirqueCount = Math.max(3, Math.min(6, cirqueCount));
        this.variation = clamp(variation, 0.0, 1.0);
        this.regionalSeed = regionalSeed;
        this.generationRevision=generationRevision;
        this.nativeFill = java.util.Objects.requireNonNull(nativeFill);
        this.terrain = generationRevision==2?regionalSeed.map(noise -> new AlpineTerrain(seedFingerprint(noise), profile, this::continuousAlpineHeight)).orElse(null):null;
        this.scientificBound = generationRevision==3 && regionalSeed.isPresent() && regionalSeed.get().noise()!=null;
        this.scientificSeed = this.scientificBound || (generationRevision == 4
                && regionalSeed.isPresent() && regionalSeed.get().noise() != null)
                ? GenerationSeedScope.require() : 0L;
        String legacyProfile = generationRevision == 3 && profile.startsWith(ScientificGenerationOptions.PROFILE_PREFIX)
                ? "typical_landscape" : profile;
        this.scientific=this.scientificBound
                ?new ScientificTerrainV3(this.scientificSeed,legacyProfile):null;
        this.metreHostFingerprint = this.scientific != null && isTallScientific()
                ? nativeHostFingerprint(this.scientificSeed, profile) : "";
        this.metreValley = this.scientific != null && isTallScientific()
                ? createMetreValley(this.scientificSeed, this.metreHostFingerprint) : null;
        this.bareRockPermit = this.scientific == null ? null
                : ScientificBareRockPlan.approve(this.scientificSeed, legacyProfile,
                ScientificBareRockPlan.geometryFingerprint(this.scientificSeed, legacyProfile));
    }

    public String profile() { return profile; }
    public int cellSize() { return cellSize; }
    public int baseHeight() { return baseHeight; }
    public int peakHeight() { return peakHeight; }
    public int cirqueCount() { return cirqueCount; }
    public double variation() { return variation; }
    public Optional<DensityFunction.NoiseHolder> regionalSeed() { return regionalSeed; }
    public AlpineTerrain terrain() { return terrain; }
    public ScientificTerrainV3 scientific(){return scientific;}
    public ScientificBareRockPlan.Permit bareRockPermit(){return bareRockPermit;}
    public ScientificGenerationBridge scientificBridge(){return scientificBridge;}
    /** Call only after saved identity and live finite staged approval are available. */
    public synchronized void bindScientificPublication(ScientificGenerationBridge bridge) {
        if (bridge == null) throw new IllegalArgumentException("Missing native scientific publication");
        requireCanBindScientificPublication(scientificSeed);
        bridge.requireSeed(scientificSeed);
        scientificBridge = bridge;
    }

    /** Preflight before a fresh world's PLANNING marker is promoted. */
    public synchronized void requireCanBindScientificPublication(long expectedSeed) {
        if (generationRevision != ScientificGenerationBridge.GENERATION_REVISION)
            throw new IllegalStateException("Legacy density cannot bind a native-metre publication");
        if (regionalSeed.isEmpty() || regionalSeed.get().noise() == null || scientificSeed != expectedSeed)
            throw new IllegalStateException("Native density requires world-seed binding and a publication");
        if (scientificBridge != null) throw new IllegalStateException("Native publication is already bound");
    }

    public ScientificGenerationBridge requireScientificPublication() {
        if (generationRevision != ScientificGenerationBridge.GENERATION_REVISION || scientificBridge == null)
            throw new IllegalStateException("Native scientific density has no approved publication; no legacy fallback");
        return scientificBridge;
    }
    public MetreValleyNetwork metreValley(){return metreValley;}
    public int generationRevision(){return generationRevision;}
    public Optional<Boolean> nativeFill() { return nativeFill; }

    /** RandomState binds this registered noise from the world seed via visitNoise. */
    @Override public DensityFunction mapChildren(DensityFunction.Visitor visitor) {
        if (regionalSeed.isEmpty()) return this;
        DensityFunction.NoiseHolder mapped = visitor.visitNoise(regionalSeed.get());
        if (mapped == regionalSeed.get()) return this;
        return new HornPeakDensityFunction(profile, cellSize, baseHeight, peakHeight, cirqueCount, variation, Optional.of(mapped),generationRevision,nativeFill);
    }

    private static long seedFingerprint(DensityFunction.NoiseHolder noise) {
        long a = Double.doubleToLongBits(noise.getValue(17.25, 39.5, -81.75));
        long b = Double.doubleToLongBits(noise.getValue(-213.75, 7.25, 1021.5));
        long c = Double.doubleToLongBits(noise.getValue(1024.125, -78.5, 3.75));
        return AlpineRegionPlanner.mix(a ^ Long.rotateLeft(b, 21) ^ Long.rotateLeft(c, 42));
    }

    public AlpineTerrain.Column column(int x, int z) {
        if (generationRevision == ScientificGenerationBridge.GENERATION_REVISION) {
            var nativeColumn = nativeSnapshot(x, z).columnAt(x, z);
            return new AlpineTerrain.Column(nativeColumn.surfaceY(),
                    nativeColumn.waterFirstAirY().isPresent() ? nativeColumn.waterFirstAirY().getAsInt() : Double.NaN,
                    nativeColumn.waterFirstAirY().isPresent() ? nativeColumn.solidTopY() : Double.NaN,
                    0, 0, AlpineTerrain.Cover.ROCK, 0, false, false, List.of());
        }
        if (terrain == null&&scientific==null) throw new IllegalStateException("density has no bound regional plan");
        ColumnCache cache = columns.get();
        int cx = Math.floorDiv(x, 16), cz = Math.floorDiv(z, 16);
        if (cache.chunkX != cx || cache.chunkZ != cz) {
            cache.chunkX = cx; cache.chunkZ = cz;
            java.util.Arrays.fill(cache.values, null);
            java.util.Arrays.fill(cache.samples, null);
        }
        int index = Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
        if (cache.values[index] == null) {
            if(scientific!=null){
                var raw=scientific.sample(x,z);
                var s=nativeMetreSample(x, z, raw);
                // Scaffold identity and column sanity only. This does not yet
                // prove regional outcomes or replace V3 with metre geometry.
                bareRockPermit.requireColumn(x, z, s.surface(), s.materials().size());
                cache.samples[index]=s;
                AlpineTerrain.Cover cover=switch(s.cover()){
                    case ROCK->AlpineTerrain.Cover.ROCK;case SCREE->AlpineTerrain.Cover.SCREE;case BLOCKS->AlpineTerrain.Cover.BLOCKS;
                    case TILL->AlpineTerrain.Cover.TILL;case ERRATIC->AlpineTerrain.Cover.ERRATIC;case RELICT->AlpineTerrain.Cover.RELICT_DEBRIS;
                    case SEDIMENT->AlpineTerrain.Cover.SEDIMENT;};
                var passages=s.passages().stream().map(span->new SeepageNetwork.Span(span.minY(),span.maxY(),
                        span.fill()==com.geolab.worldgen.v3.StaticFractureNetwork.Fill.WATER?SeepageNetwork.Fill.WATER:SeepageNetwork.Fill.AIR)).toList();
                cache.values[index]=new AlpineTerrain.Column(s.surface(),s.waterLevel(),s.bottom(),0,0,cover,s.snowLayers(),s.ice(),false,passages);
            } else cache.values[index]=terrain.column(x,z);
        }
        return cache.values[index];
    }

    /** Embed the solved V3 teaching window into the tall recipe envelope. */
    private ScientificTerrainV3.Sample elevate(ScientificTerrainV3.Sample raw) {
        if (generationRevision != 3 || baseHeight < 400 || peakHeight <= baseHeight) return raw;
        return new ScientificTerrainV3.Sample(
                elevateY(raw.surface()), elevateY(raw.waterLevel()), elevateY(raw.bottom()), raw.cover(),
                raw.snowLayers(), raw.ice(),
                raw.passages().stream().map(span -> new com.geolab.worldgen.v3.StaticFractureNetwork.Span(
                        (int)Math.round(elevateY(span.minY())), (int)Math.round(elevateY(span.maxY())), span.fill())).toList(),
                raw.materials().stream().map(layer -> new ScientificTerrainV3.MaterialLayer(layer.sourceId(),
                        (int)Math.round(elevateY(layer.minY())), (int)Math.round(elevateY(layer.maxY())),
                        layer.cover(), layer.tillFabric())).toList());
    }

    /**
     * Applies the native metre valley as a cut into the common V3 host.  The
     * old V3 sample still supplies material, water and snow relationships;
     * only the absolute vertical placement is shifted by the shared drainage
     * solution.  This prevents an independent "valley stamp" from replacing
     * the existing causal modules while removing the old 280-block stretch as
     * the sole source of tall-world relief.
     */
    private ScientificTerrainV3.Sample nativeMetreSample(int x, int z, ScientificTerrainV3.Sample raw) {
        var elevated = elevate(raw);
        if (metreValley == null) return elevated;
        double oldSurface = elevated.surface();
        double host = nativeHostHeight(x, z, oldSurface);
        var cut = metreValley.column(x, z, (px, pz) -> nativeHostHeight(px, pz, oldSurfaceAt(px, pz)), metreHostFingerprint);
        double target = clamp(cut.surfaceY(), 600.0, 4000.0);
        double delta = target - oldSurface;
        return shiftSample(elevated, delta, target);
    }

    private double oldSurfaceAt(double x, double z) {
        // The host passed to MetreValleyNetwork must be coordinate-pure.  The
        // V3 sampler is already deterministic and seed-bound, so use its
        // surface at this coordinate rather than the caller's cached column.
        return elevateY(scientific.sample((int)Math.round(x), (int)Math.round(z)).surface());
    }

    private ScientificTerrainV3.Sample shiftSample(ScientificTerrainV3.Sample sample, double delta, double surface) {
        double water = shiftFinite(sample.waterLevel(), delta);
        double bottom = shiftFinite(sample.bottom(), delta);
        var passages = sample.passages().stream().map(span ->
                new com.geolab.worldgen.v3.StaticFractureNetwork.Span(
                        (int)Math.round(span.minY() + delta), (int)Math.round(span.maxY() + delta), span.fill())).toList();
        var materials = sample.materials().stream().map(layer ->
                new ScientificTerrainV3.MaterialLayer(layer.sourceId(),
                        (int)Math.round(layer.minY() + delta), (int)Math.round(layer.maxY() + delta),
                        layer.cover(), layer.tillFabric())).toList();
        return new ScientificTerrainV3.Sample(surface, water, bottom, sample.cover(), sample.snowLayers(),
                sample.ice(), passages, materials);
    }

    private boolean isTallScientific() { return generationRevision == 3 && baseHeight >= 400 && peakHeight > baseHeight; }
    private static double shiftFinite(double value, double delta) { return Double.isFinite(value) ? value + delta : value; }
    private double nativeHostHeight(double x, double z, double oldSurface) {
        double broad = 2450.0
                + 520.0 * centered(valueNoise((x + 180.0) / 1500.0, (z - 90.0) / 1500.0, scientificSeed ^ 0x61c8864680b583ebL))
                + 260.0 * centered(valueNoise((x - 70.0) / 620.0, (z + 130.0) / 620.0, scientificSeed ^ 0x9e3779b97f4a7c15L));
        return clamp(0.62 * oldSurface + 0.38 * broad, 600.0, 4000.0);
    }

    private static String nativeHostFingerprint(long seed, String profile) {
        return "geolab:native-host-v1/" + Long.toUnsignedString(seed, 16) + "/" + profile;
    }

    private static MetreValleyNetwork createMetreValley(long seed, String hostId) {
        double angle = (Long.remainderUnsigned(AlpineRegionPlanner.mix(seed ^ 0x5deece66dL), 1001) / 1000.0 - .5) * .55;
        double dx = Long.remainderUnsigned(AlpineRegionPlanner.mix(seed ^ 0x1234abcdL), 401) - 200;
        double dz = Long.remainderUnsigned(AlpineRegionPlanner.mix(seed ^ 0x55aa55aaL), 401) - 200;
        java.util.function.Function<double[], MetreValleyNetwork.Point> p = a -> {
            double x = a[0], z = a[1], c = Math.cos(angle), s = Math.sin(angle);
            return new MetreValleyNetwork.Point(dx + c * x - s * z, dz + s * x + c * z);
        };
        var head = new MetreValleyNetwork.Node("head", p.apply(new double[]{-5000, -1200}), 3000, 18000, .32, .92, .08);
        var upper = new MetreValleyNetwork.Node("upper", p.apply(new double[]{-2600, -620}), 2380, 24000, .40, .88, -.12);
        var confluence = new MetreValleyNetwork.Node("confluence", p.apply(new double[]{-500, 0}), 1740, 33000, .48, .82, .16);
        var lower = new MetreValleyNetwork.Node("lower", p.apply(new double[]{1900, 480}), 1080, 52000, .55, .67, -.10);
        var outlet = new MetreValleyNetwork.Node("outlet", p.apply(new double[]{5000, 1450}), 660, 78000, .62, .46, .04);
        var tributary = new MetreValleyNetwork.Node("tributary", p.apply(new double[]{-480, -2450}), 2310, 14000, .36, .72, -.20);
        var reaches = List.of(
                new MetreValleyNetwork.Reach("main-upper", "head", "upper", List.of(head.position(), p.apply(new double[]{-3850, -900}), upper.position())),
                new MetreValleyNetwork.Reach("main-middle", "upper", "confluence", List.of(upper.position(), p.apply(new double[]{-1450, -300}), confluence.position())),
                new MetreValleyNetwork.Reach("main-lower", "confluence", "lower", List.of(confluence.position(), p.apply(new double[]{650, 120}), lower.position())),
                new MetreValleyNetwork.Reach("main-outlet", "lower", "outlet", List.of(lower.position(), p.apply(new double[]{3500, 900}), outlet.position())),
                new MetreValleyNetwork.Reach("tributary", "tributary", "confluence", List.of(tributary.position(), p.apply(new double[]{-350, -1100}), confluence.position())));
        return new MetreValleyNetwork(List.of(head, upper, confluence, lower, outlet, tributary), reaches,
                new MetreValleyNetwork.Settings(600, 4000, .12, 120, 512, 500_000), hostId);
    }

    private double elevateY(double source) {
        if (!Double.isFinite(source)) return source;
        double t=clamp((source-40.0)/280.0,0.0,1.0);
        return baseHeight+t*(peakHeight-baseHeight);
    }

    public java.util.List<ScientificTerrainV3.MaterialLayer> materials(int x,int z){
        if (generationRevision == ScientificGenerationBridge.GENERATION_REVISION) {
            nativeSnapshot(x, z).columnAt(x, z);
            return List.of(); // substrate/bare rock only; no legacy deposits or snow
        }
        if(scientific==null)return java.util.List.of();
        column(x,z);
        return columns.get().samples[Math.floorMod(z,16)*16+Math.floorMod(x,16)].materials();
    }

    @Override
    public double compute(FunctionContext context) {
        if (generationRevision == ScientificGenerationBridge.GENERATION_REVISION) {
            // Native solidTopY is exact; do not inherit the legacy floor at Y=-60
            // or the zero density at an integral substrate surface.
            return nativeSnapshot(context.blockX(), context.blockZ())
                    .density(context.blockX(), context.blockY(), context.blockZ());
        }
        if (terrain != null||scientific!=null) return column(context.blockX(), context.blockZ()).density(context.blockY());
        if(generationRevision==3)throw new IllegalStateException("Scientific density sampled before world-seed binding");
        double x = context.blockX();
        double z = context.blockZ();
        return continuousAlpineHeight(x, z) - context.blockY();
    }

    private ChunkColumnSnapshot nativeSnapshot(int x, int z) {
        // V4 locality belongs to the NOISE/query scope: a worker-local snapshot
        // would otherwise pin its entire regional source after LRU eviction.
        return requireScientificPublication().chunkSnapshot(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
    }

    /**
     * A continuous, geomorphology-shaped height field.
     *
     * <p>The important rule here is that no landform is allowed to be an
     * independent tile. A broad massif controls where high terrain exists;
     * one shared ridge/valley field then carries that terrain through the
     * region; broad basins and fine crags are only bounded corrections. This
     * gives us a sequence of related landforms instead of random cliffs next
     * to random plateaus.</p>
     */
    private double continuousAlpineHeight(double x, double z) {
        double relief = peakHeight - baseHeight;

        // Warp only the very broad fields. This removes the visible square
        // lattice without introducing high-frequency displacement or seams.
        double warpX = 150.0 * (valueNoise(x / 900.0, z / 900.0, 101) - 0.5);
        double warpZ = 150.0 * (valueNoise(x / 900.0, z / 900.0, 103) - 0.5);
        double wx = x + warpX;
        double wz = z + warpZ;

        // A massif is a region, not a peak. Keep the regional envelope, but
        // do not let it dominate the relief: the previous implementation
        // weighted these very broad fields so heavily that an entire flight
        // could look like one smooth lunar ridge. The envelope now decides
        // where a mountain system exists; the landform scales below decide
        // its actual alpine shape.
        double macro = smoothStep(0.28, 0.72, valueNoise(wx / 1200.0, wz / 1200.0, 11));
        double regional = valueNoise(wx / 620.0, wz / 620.0, 17);
        double massif = clamp(0.72 * macro + 0.28 * regional, 0.0, 1.0);

        // Low-frequency ridges and channels share the same coordinate frame.
        // Sharpening the ridges is intentional: a mountain chain needs a
        // crest line and steep faces, not the rounded hills produced by a
        // mostly linear sum of smooth value-noise layers.
        double ridge = 0.56 * sharpRidged(valueNoise(wx / 330.0, wz / 330.0, 31))
            + 0.29 * sharpRidged(valueNoise(wx / 185.0, wz / 185.0, 37))
            + 0.15 * sharpRidged(valueNoise(wx / 105.0, wz / 105.0, 41));
        ridge = clamp(ridge, 0.0, 1.0);
        double valley = Math.pow(clamp(1.0 - ridge, 0.0, 1.0), 1.18);

        // Basins follow the valley network instead of being independent
        // circular depressions. This keeps cirques recognisable while
        // preventing the repeated round-crater appearance.
        double basinScale = Math.max(220.0, cellSize * (1.15 - 0.05 * cirqueCount));
        double basin = smoothStep(0.48, 0.70, valueNoise(wx / basinScale, wz / basinScale, 53));
        basin *= 0.28 + 0.72 * valley;

        // This remains a smooth 3:2 normal-to-extreme control. It changes
        // the strength of existing forms; it never swaps in an unrelated
        // terrain tile.
        double extreme = smoothStep(0.48, 0.60, valueNoise(wx / 760.0, wz / 760.0, 67));

        double foothills = 6.0 * valueNoise(wx / 430.0, wz / 430.0, 71)
            + 5.0 * valueNoise(wx / 220.0, wz / 220.0, 73);
        double height = baseHeight + foothills;
        height += relief * (0.04 * macro + 0.05 * regional);
        height += relief * massif * (0.10 + 0.62 * ridge);
        height -= relief * massif * (0.27 * valley + profileValleyStrength() * 0.35 * valley);
        height -= relief * massif * (0.10 * basin + profileBasinStrength() * 0.55 * basin);

        // Add a second, sharper crest scale and bounded broken-rock relief.
        // The signed component prevents both the highlands and the valley
        // floors from becoming unnaturally flat.
        double crest = 0.62 * Math.pow(sharpRidged(valueNoise(wx / 92.0, wz / 92.0, 79)), 1.35)
            + 0.38 * Math.pow(sharpRidged(valueNoise(wx / 54.0, wz / 54.0, 83)), 1.20);
        double rough = 0.68 * centered(valueNoise(wx / 86.0, wz / 86.0, 89))
            + 0.32 * centered(valueNoise(wx / 48.0, wz / 48.0, 97));
        height += relief * massif * variation * (0.085 * crest + 0.045 * extreme * rough);

        // Profiles bias the same continuous field; they do not create seams.
        height += relief * profileRidgeBias() * massif * ridge;
        height -= relief * profileValleyBias() * massif * valley;

        return clamp(height, baseHeight - 18.0, peakHeight + 4.0);
    }

    private double profileValleyStrength() {
        return switch (profile) {
            case "u_valley" -> 0.27;
            case "cirque_lake" -> 0.23;
            case "talus_rock_glacier" -> 0.18;
            case "ridge_labyrinth", "horn_peak" -> 0.13;
            default -> 0.20;
        };
    }

    private double profileBasinStrength() {
        return switch (profile) {
            case "cirque_lake" -> 0.25;
            case "u_valley" -> 0.12;
            case "talus_rock_glacier" -> 0.08;
            default -> 0.05;
        };
    }

    private double profileRidgeBias() {
        return switch (profile) {
            case "horn_peak", "ridge_labyrinth" -> 0.13;
            case "talus_rock_glacier" -> 0.04;
            default -> 0.07;
        };
    }

    private double profileValleyBias() {
        return switch (profile) {
            case "u_valley" -> 0.10;
            case "cirque_lake" -> 0.06;
            default -> 0.02;
        };
    }

    /** Smooth value noise on a square lattice; deterministic and seam-free. */
    private static double valueNoise(double x, double z, long salt) {
        long x0 = floorLong(x);
        long z0 = floorLong(z);
        double tx = x - x0;
        double tz = z - z0;
        double sx = fade(tx);
        double sz = fade(tz);

        double n00 = unit(x0, z0, salt);
        double n10 = unit(x0 + 1, z0, salt);
        double n01 = unit(x0, z0 + 1, salt);
        double n11 = unit(x0 + 1, z0 + 1, salt);
        return lerp(lerp(n00, n10, sx), lerp(n01, n11, sx), sz);
    }

    private static long floorLong(double value) {
        return (long) Math.floor(value);
    }

    private static double ridged(double value) {
        return 1.0 - Math.abs(2.0 * value - 1.0);
    }

    private static double sharpRidged(double value) {
        return Math.pow(clamp(ridged(value), 0.0, 1.0), 1.85);
    }

    private static double centered(double value) {
        return value * 2.0 - 1.0;
    }

    private static double fade(double value) {
        return value * value * (3.0 - 2.0 * value);
    }

    private static double smoothStep(double edge0, double edge1, double value) {
        double t = clamp((value - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double amount) {
        return a + (b - a) * amount;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double unit(long x, long z, long salt) {
        long h = mix(x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L);
        return (h >>> 11) * 0x1.0p-53;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    @Override public double minValue() { return -512.0; }
    @Override public double maxValue() { return 512.0; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}


