package com.geolab.client;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.S2WorldNbt;
import java.util.Objects;
import java.util.Optional;

/**
 * Mutable draft data model representing user selections in the 4-page wizard (R2).
 * Completely decoupled from Minecraft screens and generation samplers.
 * Enforces C1 scientific consistency rules and exports immutable S2WorldNbt.Identity.
 */
public final class ClimateTerrainDecisionDraft {
    public static final double DEFAULT_SPAWN_LATITUDE = 35.0;
    public static final int POLE_DISTANCE_METRES = 90_000;

    public enum ThermalZone {
        AUTO("AUTO", "随种子自然抽样 (AUTO)", "Seed Natural Sampling",
                -90.0, 90.0, 35.0,
                ThornthwaiteMoisture.Im_B, PrecipitationSeasonality.w,
                976, 3576, 3500.0),
        A("A", "热带 / 赤道极高山 (A)", "Tropical / Equatorial High Mountain",
                0.0, 18.0, 5.0,
                ThornthwaiteMoisture.Im_A, PrecipitationSeasonality.f,
                2276, 3976, 4600.0),
        B("B", "副高 / 内陆干旱荒漠高山 (B)", "Subtropical High / Inland Arid High Mountain",
                22.0, 45.0, 30.0,
                ThornthwaiteMoisture.Im_D_E, PrecipitationSeasonality.w,
                1576, 3926, 4600.0),
        C("C", "特里瓦萨副热带高山 (C)", "Trewartha Subtropical High Mountain",
                20.0, 34.0, 28.0,
                ThornthwaiteMoisture.Im_B, PrecipitationSeasonality.w,
                1576, 3926, 4200.0),
        Do("Do", "特里瓦萨海洋性温带高山 (Do)", "Trewartha Oceanic Temperate High Mountain",
                38.0, 54.0, 45.0,
                ThornthwaiteMoisture.Im_B, PrecipitationSeasonality.f,
                576, 3276, 2800.0),
        Dc("Dc", "特里瓦萨大陆性温带高山 (Dc)", "Trewartha Continental Temperate High Mountain",
                36.0, 52.0, 42.5,
                ThornthwaiteMoisture.Im_C, PrecipitationSeasonality.w,
                976, 3576, 3850.0),
        E("E", "特里瓦萨亚寒带泰加缘高山 (E)", "Trewartha Subarctic Taiga High Mountain",
                54.0, 66.0, 60.0,
                ThornthwaiteMoisture.Im_B, PrecipitationSeasonality.w,
                -124, 2476, 2100.0),
        F("F", "特里瓦萨极地寒带边缘高山 (F)", "Trewartha Polar Edge High Mountain",
                66.0, 75.0, 70.0,
                ThornthwaiteMoisture.Im_C, PrecipitationSeasonality.f,
                -624, 1576, 1100.0);

        private final String code;
        private final String displayNameZh;
        private final String displayNameEn;
        private final double minLat;
        private final double maxLat;
        private final double recommendedLatitude;
        private final ThornthwaiteMoisture recommendedMoisture;
        private final PrecipitationSeasonality recommendedSeasonality;
        private final int baseMinY;
        private final int baseMaxY;
        private final double baseElaMetres;

        ThermalZone(String code, String displayNameZh, String displayNameEn,
                    double minLat, double maxLat, double recommendedLatitude,
                    ThornthwaiteMoisture recommendedMoisture, PrecipitationSeasonality recommendedSeasonality,
                    int baseMinY, int baseMaxY, double baseElaMetres) {
            this.code = code;
            this.displayNameZh = displayNameZh;
            this.displayNameEn = displayNameEn;
            this.minLat = minLat;
            this.maxLat = maxLat;
            this.recommendedLatitude = recommendedLatitude;
            this.recommendedMoisture = recommendedMoisture;
            this.recommendedSeasonality = recommendedSeasonality;
            this.baseMinY = baseMinY;
            this.baseMaxY = baseMaxY;
            this.baseElaMetres = baseElaMetres;
        }

        public String code() { return code; }
        public String displayNameZh() { return displayNameZh; }
        public String displayNameEn() { return displayNameEn; }
        public double minLat() { return minLat; }
        public double maxLat() { return maxLat; }
        public double recommendedLatitude() { return recommendedLatitude; }
        public ThornthwaiteMoisture recommendedMoisture() { return recommendedMoisture; }
        public PrecipitationSeasonality recommendedSeasonality() { return recommendedSeasonality; }
        public int baseMinY() { return baseMinY; }
        public int baseMaxY() { return baseMaxY; }
        public double baseElaMetres() { return baseElaMetres; }

        public boolean isLatitudeWithin(double latitudeDeg) {
            double absLat = Math.abs(latitudeDeg);
            return absLat >= minLat && absLat <= maxLat;
        }

        public static Optional<ThermalZone> fromCode(String code) {
            if (code == null) return Optional.empty();
            for (ThermalZone zone : values()) {
                if (zone.code.equalsIgnoreCase(code)) return Optional.of(zone);
            }
            return Optional.empty();
        }
    }

    public enum ThornthwaiteMoisture {
        Im_A("Im-A", "过湿润型 (Perhumid)", "Perhumid",
                100.0, 999.0, -350.0,
                "降水极其丰沛，雪线显著压低，流水源头深切侵蚀与冰川积累最盛。"),
        Im_B("Im-B", "湿润型 (Humid)", "Humid",
                20.0, 100.0, 0.0,
                "四季水汽充沛均衡，积雪、季节融水与风化碎屑协调发育，山地自然带完整。"),
        Im_C("Im-C", "次湿润—半干过渡型 (Subhumid)", "Subhumid",
                -33.0, 20.0, +300.0,
                "雪线抬升，阳坡大片裸岩与碎石坡，阴坡槽谷留存雪斑，干湿季节界线鲜明。"),
        Im_D_E("Im-D_E", "半干旱—干旱型 (Semiarid–Arid)", "Semiarid–Arid",
                -999.0, -33.0, +650.0,
                "极高雪线或无雪线，以寒冻风化裸岩、寒漠倒石堆为主，仅高海拔见斑状雪被。");

        private final String code;
        private final String displayNameZh;
        private final String displayNameEn;
        private final double minIm;
        private final double maxIm;
        private final double elaDeltaMetres;
        private final String descriptionZh;

        ThornthwaiteMoisture(String code, String displayNameZh, String displayNameEn,
                             double minIm, double maxIm, double elaDeltaMetres, String descriptionZh) {
            this.code = code;
            this.displayNameZh = displayNameZh;
            this.displayNameEn = displayNameEn;
            this.minIm = minIm;
            this.maxIm = maxIm;
            this.elaDeltaMetres = elaDeltaMetres;
            this.descriptionZh = descriptionZh;
        }

        public String code() { return code; }
        public String displayNameZh() { return displayNameZh; }
        public String displayNameEn() { return displayNameEn; }
        public double minIm() { return minIm; }
        public double maxIm() { return maxIm; }
        public double elaDeltaMetres() { return elaDeltaMetres; }
        public String descriptionZh() { return descriptionZh; }

        public static Optional<ThornthwaiteMoisture> fromCode(String code) {
            if (code == null) return Optional.empty();
            for (ThornthwaiteMoisture m : values()) {
                if (m.code.equalsIgnoreCase(code) || m.name().equalsIgnoreCase(code)
                        || (code.equalsIgnoreCase("Im-D/E") && m == Im_D_E)) {
                    return Optional.of(m);
                }
            }
            return Optional.empty();
        }
    }

    public enum PrecipitationSeasonality {
        f("f", "全年常湿 (f · 无干季)", "Year-round Precipitation (f)",
                "各月降水分布相对均匀，无明显干季，冷季储雪稳定，水系长年流水不断。"),
        w("w", "冬干夏湿 (w · 暖季湿润)", "Winter Dry, Summer Wet (w)",
                "暖季降雨与冰雪融水汇流形成洪峰，冷季干冷少雪、寒风盛行，岩石剥蚀剧烈。"),
        s("s", "夏干冬湿 (s · 地中海型)", "Summer Dry, Winter Wet (s)",
                "冷季西风南移带来强降雪与厚积雪，暖季晴朗高温强消融，季节融雪脉冲极显著。");

        private final String code;
        private final String displayNameZh;
        private final String displayNameEn;
        private final String descriptionZh;

        PrecipitationSeasonality(String code, String displayNameZh, String displayNameEn, String descriptionZh) {
            this.code = code;
            this.displayNameZh = displayNameZh;
            this.displayNameEn = displayNameEn;
            this.descriptionZh = descriptionZh;
        }

        public String code() { return code; }
        public String displayNameZh() { return displayNameZh; }
        public String displayNameEn() { return displayNameEn; }
        public String descriptionZh() { return descriptionZh; }

        public static Optional<PrecipitationSeasonality> fromCode(String code) {
            if (code == null) return Optional.empty();
            for (PrecipitationSeasonality s : values()) {
                if (s.code.equalsIgnoreCase(code) || s.name().equalsIgnoreCase(code)) {
                    return Optional.of(s);
                }
            }
            return Optional.empty();
        }
    }

    public enum Theme {
        ALPINE_HIGH_COLD("ALPINE_HIGH_MOUNTAIN", "高山—极高山地貌带 (高山高寒综合专题)", true),
        MEDIUM_LOW_MOUNTAIN("MEDIUM_LOW_MOUNTAIN", "中低山与丘陵带 (规划中)", false),
        BASIN_AND_PLATEAU("BASIN_AND_PLATEAU", "内陆盆地与中低高原带 (规划中)", false),
        ALLUVIAL_PLAIN("ALLUVIAL_PLAIN", "冲积平原与大河低地带 (规划中)", false),
        COASTAL_AND_OCEAN("COASTAL_AND_OCEAN", "海岸大陆架与深海带 (规划中)", false);

        private final String code;
        private final String displayNameZh;
        private final boolean active;

        Theme(String code, String displayNameZh, boolean active) {
            this.code = code;
            this.displayNameZh = displayNameZh;
            this.active = active;
        }

        public String code() { return code; }
        public String displayNameZh() { return displayNameZh; }
        public boolean isActive() { return active; }
    }

    public enum MountainSkeleton {
        DEEPLY_INCISED_RANGE("DEEPLY_INCISED_RANGE", "深切峡谷山系", "Deeply Incised Range",
                0, "1,400 ~ 2,200 m",
                "河谷深切紧贴下限，刀刃主脊险峻，主谷主脊相对高差极大，岩崩碎屑坡广布。"),
        ELEVATED_ALPINE_PLATEAU("ELEVATED_ALPINE_PLATEAU", "高耸山原山结", "Elevated Alpine Plateau",
                500, "800 ~ 1,500 m",
                "基底整体抬高 500m，托举开阔冰缘高原夷平面并耸立高寒山结，绝对海拔极高。"),
        FAULT_BLOCK_ESCARPMENT("FAULT_BLOCK_ESCARPMENT", "断块迎风陡崖", "Fault-Block Escarpment",
                0, "1,200 ~ 2,000 m",
                "强烈不对称构造倾斜，一侧近直立断崖迎风阻水，另一侧长缓倾斜延伸雨影干燥坡。");

        private final String code;
        private final String displayNameZh;
        private final String displayNameEn;
        private final int baseElevationOffset;
        private final String relativeReliefZh;
        private final String descriptionZh;

        MountainSkeleton(String code, String displayNameZh, String displayNameEn,
                         int baseElevationOffset, String relativeReliefZh, String descriptionZh) {
            this.code = code;
            this.displayNameZh = displayNameZh;
            this.displayNameEn = displayNameEn;
            this.baseElevationOffset = baseElevationOffset;
            this.relativeReliefZh = relativeReliefZh;
            this.descriptionZh = descriptionZh;
        }

        public String code() { return code; }
        public String displayNameZh() { return displayNameZh; }
        public String displayNameEn() { return displayNameEn; }
        public int baseElevationOffset() { return baseElevationOffset; }
        public String relativeReliefZh() { return relativeReliefZh; }
        public String descriptionZh() { return descriptionZh; }

        public static Optional<MountainSkeleton> fromCode(String code) {
            if (code == null) return Optional.empty();
            for (MountainSkeleton s : values()) {
                if (s.code.equalsIgnoreCase(code) || s.name().equalsIgnoreCase(code)) {
                    return Optional.of(s);
                }
            }
            return Optional.empty();
        }
    }

    // --- Draft State Fields ---
    private ThermalZone thermalZone = ThermalZone.AUTO;
    private double spawnLatitudeDeg = DEFAULT_SPAWN_LATITUDE;
    private ThornthwaiteMoisture moisture = ThornthwaiteMoisture.Im_B;
    private PrecipitationSeasonality seasonality = PrecipitationSeasonality.w;
    private Theme theme = Theme.ALPINE_HIGH_COLD;
    private MountainSkeleton mountainSkeleton = MountainSkeleton.DEEPLY_INCISED_RANGE;

    public ClimateTerrainDecisionDraft() {}

    public ClimateTerrainDecisionDraft(ClimateTerrainDecisionDraft other) {
        Objects.requireNonNull(other, "other");
        this.thermalZone = other.thermalZone;
        this.spawnLatitudeDeg = other.spawnLatitudeDeg;
        this.moisture = other.moisture;
        this.seasonality = other.seasonality;
        this.theme = other.theme;
        this.mountainSkeleton = other.mountainSkeleton;
    }

    // --- Getters & Setters ---

    public ThermalZone getThermalZone() { return thermalZone; }
    public double getSpawnLatitudeDeg() { return spawnLatitudeDeg; }
    public ThornthwaiteMoisture getMoisture() { return moisture; }
    public PrecipitationSeasonality getSeasonality() { return seasonality; }
    public Theme getTheme() { return theme; }
    public MountainSkeleton getMountainSkeleton() { return mountainSkeleton; }

    public void setThermalZone(ThermalZone zone) {
        this.thermalZone = Objects.requireNonNull(zone, "zone");
    }

    public void setSpawnLatitudeDeg(double lat) {
        if (!Double.isFinite(lat)) throw new IllegalArgumentException("Latitude must be finite: " + lat);
        this.spawnLatitudeDeg = Math.max(-90.0, Math.min(90.0, lat));
    }

    public void setMoisture(ThornthwaiteMoisture moisture) {
        this.moisture = Objects.requireNonNull(moisture, "moisture");
    }

    public void setSeasonality(PrecipitationSeasonality seasonality) {
        this.seasonality = Objects.requireNonNull(seasonality, "seasonality");
    }

    public void setTheme(Theme theme) {
        this.theme = Objects.requireNonNull(theme, "theme");
    }

    public void setMountainSkeleton(MountainSkeleton skeleton) {
        this.mountainSkeleton = Objects.requireNonNull(skeleton, "skeleton");
    }

    /**
     * Applies new thermal zone and automatically resets moisture and seasonality
     * to safe recommended defaults if current selections violate C1 rules.
     */
    public void applyThermalZoneWithFallback(ThermalZone newZone) {
        Objects.requireNonNull(newZone, "newZone");
        this.thermalZone = newZone;

        // Auto-fallback for moisture
        if (!isMoistureAllowed(this.thermalZone, this.moisture)) {
            this.moisture = this.thermalZone.recommendedMoisture();
        }

        // Auto-fallback for seasonality
        if (!isSeasonalityAllowed(this.thermalZone, this.seasonality)) {
            this.seasonality = this.thermalZone.recommendedSeasonality();
        }

        // Auto-align recommended latitude if current latitude does not fall into zone corridor
        if (newZone != ThermalZone.AUTO && !newZone.isLatitudeWithin(this.spawnLatitudeDeg)) {
            this.spawnLatitudeDeg = newZone.recommendedLatitude();
        }
    }

    // --- C1 Consistency Gate Rules ---

    /**
     * Rule 1: Arid B cannot pair with Im-A or Im-B.
     * Rule 2: Oceanic Do cannot pair with Im-D/E.
     */
    public static boolean isMoistureAllowed(ThermalZone zone, ThornthwaiteMoisture moisture) {
        if (zone == null || moisture == null || zone == ThermalZone.AUTO) return true;
        if (zone == ThermalZone.B && (moisture == ThornthwaiteMoisture.Im_A || moisture == ThornthwaiteMoisture.Im_B)) {
            return false;
        }
        if (zone == ThermalZone.Do && moisture == ThornthwaiteMoisture.Im_D_E) {
            return false;
        }
        return true;
    }

    /**
     * Rule 3: Tropical A cannot pair with summer-dry s.
     */
    public static boolean isSeasonalityAllowed(ThermalZone zone, PrecipitationSeasonality seasonality) {
        if (zone == null || seasonality == null || zone == ThermalZone.AUTO) return true;
        if (zone == ThermalZone.A && seasonality == PrecipitationSeasonality.s) {
            return false;
        }
        return true;
    }

    public static Optional<String> getMoistureDisallowedReason(ThermalZone zone, ThornthwaiteMoisture moisture) {
        if (zone == ThermalZone.B && (moisture == ThornthwaiteMoisture.Im_A || moisture == ThornthwaiteMoisture.Im_B)) {
            return Optional.of("干旱带 (B) 与过湿润/湿润型 (" + moisture.code() + ") 自然地理互斥："
                    + "副高下沉或极端雨影区降水严重亏缺 (Im < -33)，无法形成常湿高山森林或丰沛冰川补给水系。");
        }
        if (zone == ThermalZone.Do && moisture == ThornthwaiteMoisture.Im_D_E) {
            return Optional.of("海洋性温带高山 (Do) 与干旱型 (Im-D/E) 自然地理互斥："
                    + "中纬西风带迎风海岸常年受海洋湿润气团浸润，降水充沛，不可能呈现极端干旱荒漠地貌。");
        }
        return Optional.empty();
    }

    public static Optional<String> getSeasonalityDisallowedReason(ThermalZone zone, PrecipitationSeasonality seasonality) {
        if (zone == ThermalZone.A && seasonality == PrecipitationSeasonality.s) {
            return Optional.of("热带/赤道带高山 (A) 与夏干冬湿型 (s) 季节分配互斥："
                    + "赤道受赤道辐合带 (ITCZ) 与信风主导，全年无冬且无温带锋面下移机制，仅支持常湿 (f) 或夏雨冬干 (w)。");
        }
        return Optional.empty();
    }

    public boolean isValidC1() {
        return isValidC1(0L);
    }

    public Optional<String> getC1ViolationReason() {
        return getC1ViolationReason(0L);
    }

    public boolean isValidC1(long seed) {
        return getC1ViolationReason(seed).isEmpty();
    }

    public Optional<String> getC1ViolationReason(long seed) {
        if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < -90.0 || spawnLatitudeDeg > 90.0) {
            return Optional.of("出生点纬度超出合法范围 [-90°, +90°]: " + spawnLatitudeDeg);
        }
        if (theme != Theme.ALPINE_HIGH_COLD) {
            return Optional.of("当前阶段仅开放高山高寒自然地理综合专题，选定专题未激活: " + theme);
        }

        // Determine effective thermal zone for C1 check
        ThermalZone resolvedZone = (thermalZone == ThermalZone.AUTO) ? sampleDeterministicZone(seed) : thermalZone;
        double effectiveLat = (thermalZone == ThermalZone.AUTO) ? resolvedZone.recommendedLatitude() : spawnLatitudeDeg;

        if (!resolvedZone.isLatitudeWithin(effectiveLat)) {
            return Optional.of("气候热量带 (" + resolvedZone.code() + ") 与选定纬度 (" + effectiveLat + "°) 不匹配");
        }

        var moistureReason = getMoistureDisallowedReason(resolvedZone, moisture);
        if (moistureReason.isPresent()) return moistureReason;

        var seasonReason = getSeasonalityDisallowedReason(resolvedZone, seasonality);
        if (seasonReason.isPresent()) return seasonReason;

        int minY = computeRegionalMinY();
        int maxY = computeRegionalMaxY();
        if (minY < TallWorldSpec.NATURAL_MIN_Y || maxY > TallWorldSpec.NATURAL_MAX_Y || minY >= maxY) {
            return Optional.of("高程映射矩阵异常: [" + minY + ", " + maxY + "] 超出自然包络 [-1500, 4000]");
        }
        return Optional.empty();
    }

    // --- Section 4 Elevation Matrix Computations ---

    public int computeRegionalMinY() {
        ThermalZone effective = resolveEffectiveZone();
        int baseMin = effective.baseMinY();
        int offset = mountainSkeleton.baseElevationOffset();
        return baseMin + offset;
    }

    public int computeRegionalMaxY() {
        ThermalZone effective = resolveEffectiveZone();
        int baseMax = effective.baseMaxY();
        int offset = mountainSkeleton.baseElevationOffset();
        return Math.min(TallWorldSpec.NATURAL_MAX_Y, baseMax + offset);
    }

    public double computeEquilibriumLineAltitude() {
        ThermalZone effective = resolveEffectiveZone();
        double baseEla = effective.baseElaMetres();
        double moistureAdjustment = moisture.elaDeltaMetres();
        int skeletonOffset = mountainSkeleton.baseElevationOffset();
        return baseEla + moistureAdjustment + (skeletonOffset * 0.5);
    }

    public ThermalZone resolveEffectiveZone() {
        return (thermalZone == ThermalZone.AUTO) ? ThermalZone.Dc : thermalZone;
    }

    // --- M3 & S2WorldNbt Persistence Contract ---

    public com.geolab.worldgen.v5.S2ClimateDraftSpec toClimateDraftSpec() {
        return new com.geolab.worldgen.v5.S2ClimateDraftSpec(
                this.thermalZone.code(),
                this.spawnLatitudeDeg,
                this.moisture.code(),
                this.seasonality.code(),
                this.mountainSkeleton.code()
        );
    }

    public com.geolab.worldgen.v6.core.V6ClimateDraftSpec toV6ClimateDraftSpec() {
        return new com.geolab.worldgen.v6.core.V6ClimateDraftSpec(
                com.geolab.worldgen.v6.core.V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM.code(),
                com.geolab.worldgen.v6.core.V6WorldIdentity.GLACIATED_ALPINE_ID,
                this.thermalZone.code(),
                this.spawnLatitudeDeg,
                this.moisture.code(),
                this.seasonality.code(),
                this.mountainSkeleton.code()
        );
    }

    public S2WorldNbt.Identity toIdentity(long seed, String model, String generationIdentity, int minY, int height) {
        if (!isValidC1(seed)) {
            throw new IllegalStateException("Cannot export invalid C1 draft: " + getC1ViolationReason(seed).orElse("unknown"));
        }
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(generationIdentity, "generationIdentity");

        // 1. Resolve AUTO zone deterministically via seed
        ThermalZone resolvedZone = this.thermalZone;
        double effectiveLat = this.spawnLatitudeDeg;
        if (resolvedZone == ThermalZone.AUTO) {
            resolvedZone = sampleDeterministicZone(seed);
            effectiveLat = resolvedZone.recommendedLatitude();
            if ((seed & 1L) == 1L) effectiveLat = -effectiveLat; // Sample hemisphere
        }

        // 2. Lock equator Z
        int equatorZ = calculateEquatorZ(effectiveLat);

        // 3. Derive deterministic Rossby planet wave seed
        long planetWaveSeed = derivePlanetWaveSeed(seed);

        // 4. Compute regional elevation envelope
        int regMinY = this.thermalZone == ThermalZone.AUTO
                ? resolvedZone.baseMinY() + mountainSkeleton.baseElevationOffset()
                : computeRegionalMinY();
        int regMaxY = this.thermalZone == ThermalZone.AUTO
                ? Math.min(TallWorldSpec.NATURAL_MAX_Y, resolvedZone.baseMaxY() + mountainSkeleton.baseElevationOffset())
                : computeRegionalMaxY();

        return new S2WorldNbt.Identity(
                S2WorldNbt.FORMAT_VERSION,
                seed,
                model,
                generationIdentity,
                minY,
                height,
                POLE_DISTANCE_METRES,
                effectiveLat,
                equatorZ,
                planetWaveSeed,
                resolvedZone.code(),
                this.moisture.code(),
                this.seasonality.code(),
                this.theme.code(),
                this.mountainSkeleton.name(),
                regMinY,
                regMaxY
        );
    }

    public static int calculateEquatorZ(double spawnLatitudeDeg) {
        return (int) Math.round(1000.0 * spawnLatitudeDeg);
    }

    public static long derivePlanetWaveSeed(long seed) {
        return (seed ^ 0x5A5A_5A5AL) * 6364136223846793005L + 1442695040888963407L;
    }

    /**
     * Deterministic sampling of thermal zone for AUTO mode using seed hash.
     */
    public static ThermalZone sampleDeterministicZone(long seed) {
        ThermalZone[] candidates = {
            ThermalZone.A, ThermalZone.B, ThermalZone.C,
            ThermalZone.Do, ThermalZone.Dc, ThermalZone.E, ThermalZone.F
        };
        long hash = (seed ^ 0xD15EA5EL) * 0x5DEECE66DL + 0xBL;
        int idx = (int) Math.floorMod(hash >> 16, candidates.length);
        return candidates[idx];
    }
}
