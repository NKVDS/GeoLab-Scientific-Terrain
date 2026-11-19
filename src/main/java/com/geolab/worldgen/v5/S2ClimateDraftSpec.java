package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Objects;

/**
 * Seed-independent planetary and climate wizard draft specification serializable inside
 * {@link S2SeededAlpineChunkGenerator#CODEC} without referencing client-only UI classes.
 */
public record S2ClimateDraftSpec(
        String thermalZone,
        double spawnLatitudeDeg,
        String moistureClass,
        String seasonCode,
        String mountainSkeleton
) {
    public static final S2ClimateDraftSpec DEFAULT = new S2ClimateDraftSpec(
            "Dc", 45.0, "Im-B", "f", "DEEPLY_INCISED_RANGE"
    );

    public static final Codec<S2ClimateDraftSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("thermal_zone").forGetter(S2ClimateDraftSpec::thermalZone),
            Codec.DOUBLE.fieldOf("spawn_latitude_deg").forGetter(S2ClimateDraftSpec::spawnLatitudeDeg),
            Codec.STRING.fieldOf("moisture_class").forGetter(S2ClimateDraftSpec::moistureClass),
            Codec.STRING.fieldOf("season_code").forGetter(S2ClimateDraftSpec::seasonCode),
            Codec.STRING.fieldOf("mountain_skeleton").forGetter(S2ClimateDraftSpec::mountainSkeleton)
    ).apply(instance, S2ClimateDraftSpec::new));

    private static final String[] AUTO_ZONES = {"A", "B", "C", "Do", "Dc", "E", "F"};
    private static final double[] AUTO_LATS = {5.0, 30.0, 28.0, 45.0, 42.5, 60.0, 70.0};

    public S2ClimateDraftSpec {
        Objects.requireNonNull(thermalZone, "thermalZone");
        Objects.requireNonNull(moistureClass, "moistureClass");
        Objects.requireNonNull(seasonCode, "seasonCode");
        Objects.requireNonNull(mountainSkeleton, "mountainSkeleton");
        if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < -90.0 || spawnLatitudeDeg > 90.0) {
            throw new IllegalArgumentException("Spawn latitude out of range [-90, 90]: " + spawnLatitudeDeg);
        }
    }

    /** Resolves concrete world {@link S2WorldNbt.Identity} for the given world seed and model. */
    public S2WorldNbt.Identity resolveIdentity(long seed, String model) {
        String generationIdentity = S2WorldNbt.generationIdentity(model);
        String resolvedZone = thermalZone.trim();
        double effectiveLat = spawnLatitudeDeg;
        String resolvedMoisture = moistureClass.trim();
        String resolvedSeason = seasonCode.trim();

        if ("AUTO".equalsIgnoreCase(resolvedZone)) {
            long hash = (seed ^ 0xD15EA5EL) * 0x5DEECE66DL + 0xBL;
            int idx = (int) Math.floorMod(hash >> 16, AUTO_ZONES.length);
            resolvedZone = AUTO_ZONES[idx];
            effectiveLat = AUTO_LATS[idx];
            if ((seed & 1L) == 1L) {
                effectiveLat = -effectiveLat;
            }
            if ("B".equalsIgnoreCase(resolvedZone)
                    && ("Im-A".equalsIgnoreCase(resolvedMoisture) || "Im-B".equalsIgnoreCase(resolvedMoisture))) {
                resolvedMoisture = "Im-D_E";
            } else if ("Do".equalsIgnoreCase(resolvedZone)
                    && ("Im-D_E".equalsIgnoreCase(resolvedMoisture) || "Im-D/E".equalsIgnoreCase(resolvedMoisture))) {
                resolvedMoisture = "Im-B";
            }
            if ("A".equalsIgnoreCase(resolvedZone) && "s".equalsIgnoreCase(resolvedSeason)) {
                resolvedSeason = "f";
            }
        }

        int equatorZ = (int) Math.round(effectiveLat * 1000.0);
        long planetWaveSeed = (seed ^ 0x5A5A_5A5AL) * 6364136223846793005L + 1442695040888963407L;
        ElevationMappingMatrix.RegionalProfile profile = ElevationMappingMatrix.resolve(
                resolvedZone, mountainSkeleton, resolvedMoisture);

        S2WorldNbt.Identity identity = new S2WorldNbt.Identity(
                S2WorldNbt.FORMAT_VERSION,
                seed,
                model,
                generationIdentity,
                TallWorldSpec.MIN_Y,
                TallWorldSpec.HEIGHT,
                90_000,
                effectiveLat,
                equatorZ,
                planetWaveSeed,
                resolvedZone,
                resolvedMoisture,
                resolvedSeason,
                "ALPINE_HIGH_MOUNTAIN",
                mountainSkeleton.trim().toUpperCase(),
                profile.regionalMinY(),
                profile.regionalMaxY()
        );
        S2WorldLifecycle.validateC1(identity);
        return identity;
    }
}
