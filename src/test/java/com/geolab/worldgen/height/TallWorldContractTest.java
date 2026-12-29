package com.geolab.worldgen.height;

public final class TallWorldContractTest {
    private static int assertions;

    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        check(spec.appliesToScientificRegionPreset(), "scientific preset is the only owner");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_PRESET).fingerprint().equals(spec.fingerprint()),
                "selected scientific preset resolves the canonical recipe");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_PLAYABLE_PRESET).equals(spec),
                "playable preset alias keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_PRESET).equals(spec),
                "hanging-valley preset alias keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_FINITE_PRESET).equals(spec),
                "finite hanging-valley fixture keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_PRESET).equals(spec),
                "playable valley-fill preset keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_FINITE_PRESET).equals(spec),
                "finite valley-fill fixture keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_PRESET).equals(spec),
                "playable finite-source-fill preset keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_FINITE_PRESET).equals(spec),
                "finite finite-source-fill fixture keeps the canonical recipe identity");
        check(TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_PRESET.equals(
                "geolab:scientific_region_terrain_playable_sheltered_snow"), "playable sheltered-snow preset ID");
        check(TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_FINITE_PRESET.equals(
                "geolab:scientific_region_terrain_sheltered_snow_finite"), "finite sheltered-snow preset ID");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_PRESET).equals(spec),
                "playable sheltered-snow preset keeps the canonical recipe identity");
        check(TallWorldSpec.forPreset(TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_FINITE_PRESET).equals(spec),
                "finite sheltered-snow fixture keeps the canonical recipe identity");
        check(TallWorldSpec.S2_SEEDED_ALPINE_PRESET.equals("geolab:s2_seeded_alpine"),
                "S2 seeded alpine preset ID");
        check(TallWorldSpec.isScientificRegionPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET)
                        && TallWorldSpec.isV5S2Preset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET)
                        && !TallWorldSpec.isV5S1Preset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET),
                "S2 preset classification stays distinct from V5 S1");
        check(TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET).equals(spec),
                "S2 seeded alpine preset resolves canonical 8192 recipe");
        check(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET.equals("geolab:v6_scientific_terrain"),
                "V6 scientific terrain preset ID");
        check(TallWorldSpec.isScientificRegionPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET)
                        && TallWorldSpec.isV6Preset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET)
                        && !TallWorldSpec.isV5S2Preset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET)
                        && !TallWorldSpec.isV5S1Preset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET),
                "V6 preset classification stays distinct from V5 S1 and S2");
        check(TallWorldSpec.forPreset(TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET).equals(spec),
                "V6 scientific terrain preset resolves canonical 8192 recipe");
        check(spec.minY() == -2048 && spec.maxBlockY() == 6143, "8192 block interval is fixed");
        check(spec.maxYExclusive() == 6144 && spec.logicalHeight() == 8192, "exclusive and logical bounds");
        check(spec.naturalMinY() == -1500 && spec.naturalMaxY() == 4000, "natural envelope remains below capacity");
        check(spec.topConstructionReserve() == 2143, "top reserve is derived, not a generation target");
        check(spec.containsBlockY(-2048) && spec.containsBlockY(6143), "boundary Y values are included");
        check(!spec.containsBlockY(-2049) && !spec.containsBlockY(6144), "outside Y values are rejected");
        TallWorldSpec.ExtendedBlockKey high = spec.extendedKey(29_999_984, 6143, -29_999_984);
        check(high.x() == 29_999_984 && high.y() == 6143 && high.z() == -29_999_984,
                "extended key keeps the requested horizontal range and high Y");
        check(!spec.fingerprint().isBlank() && spec.fingerprint().equals(TallWorldSpec.scientificBareRock().fingerprint()),
                "recipe fingerprint is stable");
        rejects(() -> spec.extendedKey(0, 6144, 0));
        rejects(() -> TallWorldSpec.forPreset("minecraft:normal"));
        rejects(() -> TallWorldSpec.forPreset(null));
        rejects(() -> new TallWorldSpec("minecraft:normal", -2048, 8192, 8192, -1500, 4000, 2143));
        System.out.println("TALL_WORLD_CONTRACT_OK assertions=" + assertions
                + " fingerprint=" + spec.fingerprint());
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            assertions++;
            return;
        }
        throw new AssertionError("Expected invalid tall-world input to be rejected");
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
