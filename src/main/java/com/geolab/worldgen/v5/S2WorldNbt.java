package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Strict S2 level.dat identity; present-but-invalid is fatal and never migrated.
 * Persists planetary coordinate parameters, climate classification codes, landform skeleton,
 * and regional elevation bounds alongside tall-world container specifications.
 */
public final class S2WorldNbt {
    public static final String KEY = "geolab:v5_s2_world";
    public static final int FORMAT_VERSION = 2;
    public static final String CONTAINER_TAG = "tall-8192-v1";

    public record Identity(
            int formatVersion,
            long seed,
            String model,
            String generationIdentity,
            int minY,
            int height,
            int poleDistanceMetres,
            double spawnLatitudeDeg,
            int equatorZ,
            long planetWaveSeed,
            String climateThermalCode,
            String moistureClass,
            String seasonCode,
            String terrainBelt,
            String landformSkeleton,
            int regionalMinY,
            int regionalMaxY
    ) {
        public S2GlacierClimate glacierClimate() {
            var profile = ElevationMappingMatrix.resolve(climateThermalCode, landformSkeleton, moistureClass);
            // The saved bed bounds remain authoritative even if a later matrix changes its defaults.
            var host = new ElevationMappingMatrix.RegionalProfile(profile.thermalCode(), profile.landformSkeleton(),
                    regionalMinY, regionalMaxY, PlanetaryCoordinateSystem.toTrueElevation(regionalMinY),
                    PlanetaryCoordinateSystem.toTrueElevation(regionalMaxY), profile.baselineElaMetres(), profile.baselineElaY());
            return new S2GlacierClimate(seed, equatorZ, planetWaveSeed, host, moistureClass, seasonCode,
                    com.geolab.worldgen.v5.dag.ops.GlacialClimateForcing.airTemperatureOffset(this));
        }

        public Identity {
            if (formatVersion != FORMAT_VERSION && formatVersion != 1)
                throw new IllegalStateException("Unsupported S2 world identity format version: " + formatVersion);
            if (!S2SeededPipeline.isSupportedModel(model))
                throw new IllegalStateException("Unsupported S2 world model: " + model);
            requireGenerationIdentity(generationIdentity, model);
            if (minY != TallWorldSpec.MIN_Y || height != TallWorldSpec.HEIGHT)
                throw new IllegalStateException("S2 saved height envelope differs from tall-world contract");
            if (poleDistanceMetres != 90_000)
                throw new IllegalStateException("S2 pole distance metric lock violated: " + poleDistanceMetres);
            if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < -90.0 || spawnLatitudeDeg > 90.0)
                throw new IllegalStateException("S2 spawn latitude out of range: " + spawnLatitudeDeg);
            int expectedEquatorZ = (int) Math.round(spawnLatitudeDeg * 1000.0);
            if (Math.abs(equatorZ - expectedEquatorZ) > 1)
                throw new IllegalStateException("S2 equator Z mismatch: got " + equatorZ + ", expected " + expectedEquatorZ);
            Objects.requireNonNull(climateThermalCode, "climateThermalCode");
            Objects.requireNonNull(moistureClass, "moistureClass");
            Objects.requireNonNull(seasonCode, "seasonCode");
            if (!"ALPINE_HIGH_MOUNTAIN".equals(terrainBelt))
                throw new IllegalStateException("Unsupported terrain belt: " + terrainBelt);
            Objects.requireNonNull(landformSkeleton, "landformSkeleton");
            if (regionalMinY < TallWorldSpec.NATURAL_MIN_Y || regionalMaxY > TallWorldSpec.NATURAL_MAX_Y
                    || regionalMinY >= regionalMaxY)
                throw new IllegalStateException("S2 regional bounds outside natural envelope: ["
                        + regionalMinY + ", " + regionalMaxY + "]");
        }
    }

    private S2WorldNbt() {}

    public static String generationIdentity(String model) {
        if (!S2SeededPipeline.isSupportedModel(model))
            throw new IllegalArgumentException("Unsupported S2 model: " + model);
        return "s2/" + model + "/" + CONTAINER_TAG;
    }

    public static String requireGenerationIdentity(String identity, String expectedModel) {
        String canonical = generationIdentity(expectedModel);
        if (!canonical.equals(identity))
            throw new IllegalStateException("S2 generation identity is incompatible; no migration");
        return canonical;
    }

    public static Identity prepare(long seed, String model, String generationIdentity,
                                   int poleDistanceMetres, double spawnLatitudeDeg, int equatorZ,
                                   long planetWaveSeed, String climateThermalCode,
                                   String moistureClass, String seasonCode,
                                   String terrainBelt, String landformSkeleton,
                                   int regionalMinY, int regionalMaxY) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(generationIdentity, "generationIdentity");
        return new Identity(FORMAT_VERSION, seed, model, generationIdentity,
                TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT,
                poleDistanceMetres, spawnLatitudeDeg, equatorZ, planetWaveSeed,
                climateThermalCode, moistureClass, seasonCode, terrainBelt, landformSkeleton,
                regionalMinY, regionalMaxY);
    }

    /** Backward-compatible factory supplying default planetary parameters and Dc alpine bounds. */
    public static Identity prepare(long seed, String model, String generationIdentity) {
        int poleDistanceMetres = 90_000;
        double spawnLatitudeDeg = 45.0;
        int equatorZ = 45_000;
        long planetWaveSeed = seed ^ 0x504c414e45544cL;
        String climateThermalCode = "Dc";
        String moistureClass = "Im-B";
        String seasonCode = "f";
        String terrainBelt = "ALPINE_HIGH_MOUNTAIN";
        String landformSkeleton = "DEEPLY_INCISED_RANGE";
        int regionalMinY = 976;
        int regionalMaxY = 3576;
        return prepare(seed, model, generationIdentity, poleDistanceMetres, spawnLatitudeDeg,
                equatorZ, planetWaveSeed, climateThermalCode, moistureClass, seasonCode,
                terrainBelt, landformSkeleton, regionalMinY, regionalMaxY);
    }

    public static Optional<Identity> read(CompoundTag levelData) {
        if (!levelData.contains(KEY)) return Optional.empty();
        if (!(levelData.get(KEY) instanceof CompoundTag s2))
            throw new IllegalStateException("Malformed S2 world identity: expected a compound");

        int formatVersion = integer(s2, "format_version");
        long seed = longValue(s2, "seed");
        String model = string(s2, "model");
        String generation = string(s2, "generation");
        int minY = integer(s2, "min_y");
        int height = integer(s2, "height");

        int poleDistanceMetres = s2.contains("pole_distance_metres")
                ? integer(s2, "pole_distance_metres") : 90_000;
        double spawnLatitudeDeg = s2.contains("spawn_latitude_deg")
                ? doubleValue(s2, "spawn_latitude_deg") : 45.0;
        int equatorZ = s2.contains("equator_z")
                ? integer(s2, "equator_z") : (int) Math.round(spawnLatitudeDeg * 1000.0);
        long planetWaveSeed = s2.contains("planet_wave_seed")
                ? longValue(s2, "planet_wave_seed") : (seed ^ 0x504c414e45544cL);
        String climateThermalCode = s2.contains("climate_thermal_code")
                ? string(s2, "climate_thermal_code") : "Dc";
        String moistureClass = s2.contains("moisture_class")
                ? string(s2, "moisture_class") : "Im-B";
        String seasonCode = s2.contains("season_code")
                ? string(s2, "season_code") : "f";
        String terrainBelt = s2.contains("terrain_belt")
                ? string(s2, "terrain_belt") : "ALPINE_HIGH_MOUNTAIN";
        String landformSkeleton = s2.contains("landform_skeleton")
                ? string(s2, "landform_skeleton") : "DEEPLY_INCISED_RANGE";
        int regionalMinY = s2.contains("regional_min_y")
                ? integer(s2, "regional_min_y") : 976;
        int regionalMaxY = s2.contains("regional_max_y")
                ? integer(s2, "regional_max_y") : 3576;

        return Optional.of(new Identity(
                formatVersion, seed, model, generation, minY, height,
                poleDistanceMetres, spawnLatitudeDeg, equatorZ, planetWaveSeed,
                climateThermalCode, moistureClass, seasonCode, terrainBelt, landformSkeleton,
                regionalMinY, regionalMaxY));
    }

    public static void write(CompoundTag levelData, Identity identity) {
        Objects.requireNonNull(identity, "identity");
        CompoundTag s2 = new CompoundTag();
        s2.putInt("format_version", identity.formatVersion());
        s2.putLong("seed", identity.seed());
        s2.putString("model", identity.model());
        s2.putString("generation", identity.generationIdentity());
        s2.putInt("min_y", identity.minY());
        s2.putInt("height", identity.height());
        s2.putInt("pole_distance_metres", identity.poleDistanceMetres());
        s2.putDouble("spawn_latitude_deg", identity.spawnLatitudeDeg());
        s2.putInt("equator_z", identity.equatorZ());
        s2.putLong("planet_wave_seed", identity.planetWaveSeed());
        s2.putString("climate_thermal_code", identity.climateThermalCode());
        s2.putString("moisture_class", identity.moistureClass());
        s2.putString("season_code", identity.seasonCode());
        s2.putString("terrain_belt", identity.terrainBelt());
        s2.putString("landform_skeleton", identity.landformSkeleton());
        s2.putInt("regional_min_y", identity.regionalMinY());
        s2.putInt("regional_max_y", identity.regionalMaxY());
        levelData.put(KEY, s2);
    }

    private static int integer(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof IntTag integer))
            throw new IllegalStateException("S2 world identity field must be an int: " + name);
        return integer.intValue();
    }

    private static long longValue(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof LongTag))
            throw new IllegalStateException("S2 world identity field must be a long: " + name);
        return tag.getLong(name).orElseThrow();
    }

    private static double doubleValue(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof DoubleTag))
            throw new IllegalStateException("S2 world identity field must be a double: " + name);
        return tag.getDouble(name).orElseThrow();
    }

    private static String string(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof StringTag))
            throw new IllegalStateException("S2 world identity field must be a string: " + name);
        return tag.getString(name).orElseThrow();
    }
}
