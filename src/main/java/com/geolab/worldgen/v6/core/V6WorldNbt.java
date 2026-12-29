package com.geolab.worldgen.v6.core;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * Strict V6 {@code level.dat} identity serializer ({@code geolab:v6_world}).
 * Present-but-invalid or tampered tags fail fast without silent fallback or V4/V5 cross-migration.
 */
public final class V6WorldNbt {
    public static final String KEY = "geolab:v6_world";

    private V6WorldNbt() {}

    public static void validateC1ClimateRules(V6WorldIdentity id) {
        Objects.requireNonNull(id, "identity");
        if ("B".equalsIgnoreCase(id.climateThermalCode())
                && ("Im-A".equalsIgnoreCase(id.moistureClass()) || "Im-B".equalsIgnoreCase(id.moistureClass()))) {
            throw new IllegalStateException("V6 C1 violation: Arid zone B forbids Im-A/Im-B moisture");
        }
        if ("Do".equalsIgnoreCase(id.climateThermalCode())
                && ("Im-D_E".equalsIgnoreCase(id.moistureClass()) || "Im-D/E".equalsIgnoreCase(id.moistureClass()))) {
            throw new IllegalStateException("V6 C1 violation: Oceanic zone Do forbids arid Im-D_E moisture");
        }
        if ("A".equalsIgnoreCase(id.climateThermalCode()) && "s".equalsIgnoreCase(id.seasonCode())) {
            throw new IllegalStateException("V6 C1 violation: Tropical zone A forbids summer-dry s seasonality");
        }
    }

    public static Optional<V6WorldIdentity> read(CompoundTag levelData) {
        if (!levelData.contains(KEY)) return Optional.empty();
        if (!(levelData.get(KEY) instanceof CompoundTag v6)) {
            throw new IllegalStateException("Malformed V6 world identity: expected CompoundTag");
        }
        int formatVersion = integer(v6, "format_version");
        String archMajor = string(v6, "architecture_major");
        V6WorldIdentity.ScopeMode scopeMode = V6WorldIdentity.ScopeMode.fromCode(string(v6, "scope_mode"));
        String designatedId = string(v6, "designated_system_id");
        long seed = longValue(v6, "world_seed");
        int minY = integer(v6, "min_y");
        int height = integer(v6, "height");
        int seaLevelY = integer(v6, "sea_level_y");
        int poleDist = integer(v6, "pole_distance_metres");
        double spawnLat = doubleValue(v6, "spawn_latitude_deg");
        int equatorZ = integer(v6, "equator_z");
        long waveSeed = longValue(v6, "planet_wave_seed");
        String thermal = string(v6, "climate_thermal_code");
        String moisture = string(v6, "moisture_class");
        String season = string(v6, "season_code");
        String skeleton = string(v6, "mountain_skeleton");
        int regMinY = integer(v6, "regional_min_y");
        int regMaxY = integer(v6, "regional_max_y");
        String manifestHash = string(v6, "module_manifest_hash");
        String savedGenId = string(v6, "generation_identity");

        V6WorldIdentity identity = new V6WorldIdentity(
                formatVersion, archMajor, scopeMode, designatedId, seed,
                minY, height, seaLevelY, poleDist, spawnLat, equatorZ, waveSeed,
                thermal, moisture, season, skeleton, regMinY, regMaxY, manifestHash);
        if (!identity.generationIdentity().equals(savedGenId)) {
            throw new IllegalStateException("V6 saved generation_identity tampered or incompatible: " + savedGenId);
        }
        validateC1ClimateRules(identity);
        return Optional.of(identity);
    }

    public static void write(CompoundTag levelData, V6WorldIdentity identity) {
        Objects.requireNonNull(identity, "identity");
        validateC1ClimateRules(identity);
        CompoundTag v6 = new CompoundTag();
        v6.putInt("format_version", identity.formatVersion());
        v6.putString("architecture_major", identity.architectureMajor());
        v6.putString("scope_mode", identity.scopeMode().code());
        v6.putString("designated_system_id", identity.designatedSystemId());
        v6.putLong("world_seed", identity.worldSeed());
        v6.putInt("min_y", identity.minY());
        v6.putInt("height", identity.height());
        v6.putInt("sea_level_y", identity.seaLevelY());
        v6.putInt("pole_distance_metres", identity.poleDistanceMetres());
        v6.putDouble("spawn_latitude_deg", identity.spawnLatitudeDeg());
        v6.putInt("equator_z", identity.equatorZ());
        v6.putLong("planet_wave_seed", identity.planetWaveSeed());
        v6.putString("climate_thermal_code", identity.climateThermalCode());
        v6.putString("moisture_class", identity.moistureClass());
        v6.putString("season_code", identity.seasonCode());
        v6.putString("mountain_skeleton", identity.mountainSkeleton());
        v6.putInt("regional_min_y", identity.regionalMinY());
        v6.putInt("regional_max_y", identity.regionalMaxY());
        v6.putString("module_manifest_hash", identity.moduleManifestHash());
        v6.putString("generation_identity", identity.generationIdentity());
        levelData.put(KEY, v6);
    }

    private static int integer(CompoundTag tag, String name) {
        Tag field = tag.get(name);
        if (!(field instanceof IntTag i)) {
            throw new IllegalStateException("V6 world identity field must be int: " + name);
        }
        return i.intValue();
    }

    private static long longValue(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof LongTag)) {
            throw new IllegalStateException("V6 world identity field must be long: " + name);
        }
        return tag.getLong(name).orElseThrow();
    }

    private static double doubleValue(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof DoubleTag)) {
            throw new IllegalStateException("V6 world identity field must be double: " + name);
        }
        return tag.getDouble(name).orElseThrow();
    }

    private static String string(CompoundTag tag, String name) {
        if (!(tag.get(name) instanceof StringTag)) {
            throw new IllegalStateException("V6 world identity field must be string: " + name);
        }
        return tag.getString(name).orElseThrow();
    }
}
