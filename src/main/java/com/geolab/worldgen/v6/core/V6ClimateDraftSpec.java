package com.geolab.worldgen.v6.core;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Objects;

/**
 * Serializable seed-independent wizard draft specification embedded in {@code V6ChunkGenerator#CODEC}
 * without referencing client-only UI classes.
 */
public record V6ClimateDraftSpec(
        String scopeMode,
        String designatedSystemId,
        String thermalZone,
        double spawnLatitudeDeg,
        String moistureClass,
        String seasonCode,
        String mountainSkeleton
) {
    public static final V6ClimateDraftSpec DEFAULT = new V6ClimateDraftSpec(
            V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM.code(),
            V6WorldIdentity.GLACIATED_ALPINE_ID,
            "Dc",
            42.5,
            "Im-C",
            "w",
            "DEEPLY_INCISED_RANGE"
    );

    public static final Codec<V6ClimateDraftSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.optionalFieldOf("scope_mode", V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM.code())
                    .forGetter(V6ClimateDraftSpec::scopeMode),
            Codec.STRING.optionalFieldOf("designated_system_id", V6WorldIdentity.GLACIATED_ALPINE_ID)
                    .forGetter(V6ClimateDraftSpec::designatedSystemId),
            Codec.STRING.fieldOf("thermal_zone").forGetter(V6ClimateDraftSpec::thermalZone),
            Codec.DOUBLE.fieldOf("spawn_latitude_deg").forGetter(V6ClimateDraftSpec::spawnLatitudeDeg),
            Codec.STRING.fieldOf("moisture_class").forGetter(V6ClimateDraftSpec::moistureClass),
            Codec.STRING.fieldOf("season_code").forGetter(V6ClimateDraftSpec::seasonCode),
            Codec.STRING.fieldOf("mountain_skeleton").forGetter(V6ClimateDraftSpec::mountainSkeleton)
    ).apply(instance, V6ClimateDraftSpec::new));

    private static final String[] AUTO_ZONES = {"A", "B", "C", "Do", "Dc", "E", "F"};
    private static final double[] AUTO_LATS = {5.0, 30.0, 28.0, 45.0, 42.5, 60.0, 70.0};

    public V6ClimateDraftSpec {
        Objects.requireNonNull(scopeMode, "scopeMode");
        Objects.requireNonNull(designatedSystemId, "designatedSystemId");
        Objects.requireNonNull(thermalZone, "thermalZone");
        Objects.requireNonNull(moistureClass, "moistureClass");
        Objects.requireNonNull(seasonCode, "seasonCode");
        Objects.requireNonNull(mountainSkeleton, "mountainSkeleton");
        if (!Double.isFinite(spawnLatitudeDeg) || spawnLatitudeDeg < -90.0 || spawnLatitudeDeg > 90.0) {
            throw new IllegalArgumentException("V6 spawnLatitudeDeg out of [-90, 90]: " + spawnLatitudeDeg);
        }
    }

    public V6WorldIdentity resolveIdentity(long seed, V6ModuleRegistry registry) {
        V6WorldIdentity.ScopeMode mode = V6WorldIdentity.ScopeMode.fromCode(scopeMode.trim());
        String resolvedZone = thermalZone.trim();
        double effectiveLat = spawnLatitudeDeg;
        String resolvedMoisture = moistureClass.trim().replace('/', '_');
        String resolvedSeason = seasonCode.trim();

        if ("AUTO".equalsIgnoreCase(resolvedZone)) {
            long hash = V6DeterministicHash.mix64(seed ^ 0xD15EA5E5A171C6L);
            int idx = (int) Math.floorMod(hash >>> 16, AUTO_ZONES.length);
            resolvedZone = AUTO_ZONES[idx];
            effectiveLat = AUTO_LATS[idx];
            if ((seed & 1L) == 1L) {
                effectiveLat = -effectiveLat;
            }
        }
        // Repair C1 combinations when AUTO or external JSON picks a zone
        if ("B".equalsIgnoreCase(resolvedZone)
                && ("Im-A".equalsIgnoreCase(resolvedMoisture) || "Im-B".equalsIgnoreCase(resolvedMoisture))) {
            resolvedMoisture = "Im-D_E";
        } else if ("Do".equalsIgnoreCase(resolvedZone)
                && ("Im-D_E".equalsIgnoreCase(resolvedMoisture))) {
            resolvedMoisture = "Im-B";
        }
        if ("A".equalsIgnoreCase(resolvedZone) && "s".equalsIgnoreCase(resolvedSeason)) {
            resolvedSeason = "f";
        }

        int equatorZ = (int) Math.round(effectiveLat * 1000.0);
        long planetWaveSeed = V6DeterministicHash.mix64(seed ^ 0x5636_504C_414E_4554L);
        String cleanSkeleton = mountainSkeleton.trim().toUpperCase(Locale.ROOT);

        CausalDomainEnvelope env = registry.require(designatedSystemId)
                .designatedEnvelopeFor(resolvedZone, resolvedMoisture, cleanSkeleton);
        int regMinY = Math.max(TallWorldSpec.NATURAL_MIN_Y, V6WorldIdentity.toWorldY(env.minValleyFloorM()));
        int regMaxY = Math.min(TallWorldSpec.NATURAL_MAX_Y, V6WorldIdentity.toWorldY(env.maxSummitEnvelopeM()));
        if (regMinY >= regMaxY) {
            regMinY = Math.max(TallWorldSpec.NATURAL_MIN_Y, regMaxY - 1200);
        }

        String manifestHash = registry.manifestHashForScope(
                mode == V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM, designatedSystemId);

        V6WorldIdentity id = new V6WorldIdentity(
                V6WorldIdentity.FORMAT_VERSION,
                V6WorldIdentity.ARCHITECTURE_MAJOR,
                mode,
                designatedSystemId,
                seed,
                TallWorldSpec.MIN_Y,
                TallWorldSpec.HEIGHT,
                V6WorldIdentity.SEA_LEVEL_Y,
                V6WorldIdentity.POLE_DISTANCE_METRES,
                effectiveLat,
                equatorZ,
                planetWaveSeed,
                resolvedZone,
                resolvedMoisture,
                resolvedSeason,
                cleanSkeleton,
                regMinY,
                regMaxY,
                manifestHash
        );
        V6WorldNbt.validateC1ClimateRules(id);
        return id;
    }
}
