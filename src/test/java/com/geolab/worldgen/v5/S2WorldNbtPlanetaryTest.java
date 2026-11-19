package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import net.minecraft.nbt.CompoundTag;

public final class S2WorldNbtPlanetaryTest {
    private static int checks;

    public static void main(String[] args) {
        test17FieldSerializationAndRoundtrip();
        testBackwardCompatibilityVersion1();
        testConstraintRejections();
        System.out.println("S2WorldNbtPlanetaryTest passed: " + checks + " checks");
    }

    private static void test17FieldSerializationAndRoundtrip() {
        long seed = 123456789L;
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        var id = S2WorldNbt.prepare(seed, model, genId,
                90_000, 42.5, 42_500, seed ^ 0x1234L,
                "Dc", "Im-B", "w",
                "ALPINE_HIGH_MOUNTAIN", "FAULT_BLOCK_ESCARPMENT",
                1176, 3676);

        check(id.poleDistanceMetres() == 90_000, "poleDistanceMetres");
        check(id.spawnLatitudeDeg() == 42.5, "spawnLatitudeDeg");
        check(id.equatorZ() == 42_500, "equatorZ");
        check("Dc".equals(id.climateThermalCode()), "climateThermalCode");
        check("FAULT_BLOCK_ESCARPMENT".equals(id.landformSkeleton()), "landformSkeleton");
        check(id.regionalMinY() == 1176, "regionalMinY");
        check(id.regionalMaxY() == 3676, "regionalMaxY");

        CompoundTag tag = new CompoundTag();
        S2WorldNbt.write(tag, id);

        var loaded = S2WorldNbt.read(tag).orElseThrow();
        check(loaded.formatVersion() == S2WorldNbt.FORMAT_VERSION, "format version");
        check(loaded.seed() == seed, "seed");
        check(loaded.model().equals(model), "model");
        check(loaded.generationIdentity().equals(genId), "genId");
        check(loaded.poleDistanceMetres() == 90_000, "loaded poleDistance");
        check(loaded.spawnLatitudeDeg() == 42.5, "loaded spawnLatitude");
        check(loaded.equatorZ() == 42_500, "loaded equatorZ");
        check(loaded.climateThermalCode().equals("Dc"), "loaded thermalCode");
        check(loaded.landformSkeleton().equals("FAULT_BLOCK_ESCARPMENT"), "loaded skeleton");
        check(loaded.regionalMinY() == 1176, "loaded minY");
        check(loaded.regionalMaxY() == 3676, "loaded maxY");
    }

    private static void testBackwardCompatibilityVersion1() {
        // Tag with only original v1 fields
        CompoundTag levelData = new CompoundTag();
        CompoundTag s2 = new CompoundTag();
        s2.putInt("format_version", 1);
        s2.putLong("seed", 42L);
        s2.putString("model", S2SeededPipeline.MODEL);
        s2.putString("generation", S2WorldNbt.generationIdentity(S2SeededPipeline.MODEL));
        s2.putInt("min_y", TallWorldSpec.MIN_Y);
        s2.putInt("height", TallWorldSpec.HEIGHT);
        levelData.put(S2WorldNbt.KEY, s2);

        var loaded = S2WorldNbt.read(levelData).orElseThrow();
        check(loaded.formatVersion() == 1, "format version 1");
        check(loaded.poleDistanceMetres() == 90_000, "defaulted poleDistanceMetres = 90000");
        check(loaded.spawnLatitudeDeg() == 45.0, "defaulted spawnLatitudeDeg = 45.0");
        check(loaded.equatorZ() == 45_000, "defaulted equatorZ = 45000");
        check("Dc".equals(loaded.climateThermalCode()), "defaulted climate thermal code Dc");
        check("ALPINE_HIGH_MOUNTAIN".equals(loaded.terrainBelt()), "defaulted alpine belt");
        check(loaded.regionalMinY() == 976, "defaulted regionalMinY");
        check(loaded.regionalMaxY() == 3576, "defaulted regionalMaxY");
    }

    private static void testConstraintRejections() {
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);

        // Violating pole distance lock
        try {
            new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 1L, model, genId,
                    TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT, 100_000, 45.0, 45_000, 1L,
                    "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            throw new AssertionError("Invalid pole distance accepted");
        } catch (IllegalStateException expected) {
            checks++;
        }

        // Violating equator Z mismatch
        try {
            new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 1L, model, genId,
                    TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT, 90_000, 45.0, 50_000, 1L,
                    "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 976, 3576);
            throw new AssertionError("Equator Z mismatch accepted");
        } catch (IllegalStateException expected) {
            checks++;
        }

        // Violating regional envelope bounds
        try {
            new S2WorldNbt.Identity(S2WorldNbt.FORMAT_VERSION, 1L, model, genId,
                    TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT, 90_000, 45.0, 45_000, 1L,
                    "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", -2000, 3576);
            throw new AssertionError("Regional bound < -1500 accepted");
        } catch (IllegalStateException expected) {
            checks++;
        }
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
