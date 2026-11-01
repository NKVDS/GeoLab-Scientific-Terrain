package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldProductionAdmission;
import com.geolab.worldgen.height.TallWorldSpec;

/** Guards the V5/V4 admission split without starting Minecraft. */
public final class V5S1ProductionAdmissionTest {
    private static int checks;

    public static void main(String[] args) {
        var spec = TallWorldSpec.scientificBareRock();
        var v5 = V5S1ProductionAdmission.capabilities();
        check(v5.h1bReady(), "V5 S1 engine adapter is admitted");
        check(TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, v5, false),
                "V5 fresh-world commit is admitted");
        for (String preset : new String[]{
                TallWorldSpec.SCIENTIFIC_REGION_PLAYABLE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_FINITE_BEDROCK_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_HANGING_VALLEY_FINITE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_VALLEY_FILL_FINITE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_FINITE_SOURCE_FILL_FINITE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_SHELTERED_SNOW_FINITE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_HETEROGENEOUS_SNOW_FINITE_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_PRESET,
                TallWorldSpec.SCIENTIFIC_REGION_EXPANDED_DRAINING_FINITE_PRESET
        }) {
            check(TallWorldSpec.isV5S1Preset(preset), "V5 preset uses its dedicated admission path: " + preset);
            var routedRecipe = TallWorldSpec.forPreset(preset);
            check(TallWorldAdmission.canCommit(routedRecipe.presetId(), routedRecipe, v5, false),
                    "V5 routed fresh-world commit is admitted for " + preset);
        }
        check(!TallWorldSpec.isV5S1Preset(TallWorldSpec.SCIENTIFIC_REGION_PRESET),
                "legacy scientific preset does not inherit V5 admission");
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, v5, true),
                "V5 existing-world migration remains refused");
        check(!TallWorldProductionAdmission.capabilities().h1bReady(),
                "V4 native publication remains fail-closed");
        check(!TallWorldCapabilities.contractOnly().h1bReady(),
                "contract-only evidence remains fail-closed");
        String snowModel = "v5-s1-inherited-finite-source-fill-sheltered-snow-history-v33";
        String finiteSnowIdentity = "finite/" + snowModel;
        String playableSnowIdentity = "playable/" + snowModel
                + "/v5-s1-provisional-analytic-continuation-v2";
        check(V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION.equals(snowModel),
                "sheltered-snow model identity is fixed");
        check(V5S1SceneGenerator.isSupportedModel(snowModel), "sheltered-snow model is admitted");
        check(V5S1ChunkGenerator.SHELTERED_SNOW_GENERATION_IDENTITY.equals(finiteSnowIdentity),
                "finite sheltered-snow generation identity is fixed");
        check(V5S1PlayableChunkGenerator.SHELTERED_SNOW_GENERATION_IDENTITY.equals(playableSnowIdentity),
                "playable sheltered-snow generation identity is fixed");
        check(V5S1WorldNbt.requireGenerationIdentity(finiteSnowIdentity).equals(finiteSnowIdentity),
                "finite sheltered-snow identity is readable");
        check(V5S1WorldNbt.requireGenerationIdentity(playableSnowIdentity).equals(playableSnowIdentity),
                "playable sheltered-snow identity is readable");
        String heterogeneousModel = "v5-s1-inherited-heterogeneous-source-sheltered-snow-history-v35";
        String finiteHeterogeneousIdentity = "finite/" + heterogeneousModel;
        String playableHeterogeneousIdentity = "playable/" + heterogeneousModel
                + "/v5-s1-provisional-analytic-continuation-v2";
        check(V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION.equals(heterogeneousModel)
                && V5S1SceneGenerator.isSupportedModel(heterogeneousModel), "canonical v35 identity is supported");
        check(V5S1ChunkGenerator.HETEROGENEOUS_SNOW_GENERATION_IDENTITY.equals(finiteHeterogeneousIdentity)
                && V5S1WorldNbt.requireGenerationIdentity(finiteHeterogeneousIdentity).equals(finiteHeterogeneousIdentity),
                "finite v35 identity is readable");
        check(V5S1PlayableChunkGenerator.HETEROGENEOUS_SNOW_GENERATION_IDENTITY.equals(playableHeterogeneousIdentity)
                && V5S1WorldNbt.requireGenerationIdentity(playableHeterogeneousIdentity).equals(playableHeterogeneousIdentity),
                "playable v35 identity is readable");
        for (String invalid : new String[]{heterogeneousModel, "playable/" + heterogeneousModel,
                finiteHeterogeneousIdentity + "/v5-s1-provisional-analytic-continuation-v2",
                playableHeterogeneousIdentity + "-invalid"}) {
            try {
                V5S1WorldNbt.requireGenerationIdentity(invalid);
                throw new AssertionError("invalid v35 identity was accepted: " + invalid);
            } catch (IllegalStateException expected) {
                checks++;
            }
        }
        String expandedModel = "v5-s1-inherited-drainage-constrained-expanded-snow-history-v36";
        String finiteExpandedIdentity = "finite/" + expandedModel;
        String playableExpandedIdentity = "playable/" + expandedModel
                + "/v5-s1-provisional-analytic-continuation-v2";
        check(V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION.equals(expandedModel)
                && V5S1SceneGenerator.isSupportedModel(expandedModel), "canonical v36 identity is supported");
        check(V5S1ChunkGenerator.EXPANDED_DRAINING_GENERATION_IDENTITY.equals(finiteExpandedIdentity)
                && V5S1WorldNbt.requireGenerationIdentity(finiteExpandedIdentity).equals(finiteExpandedIdentity),
                "finite v36 identity is readable");
        check(V5S1PlayableChunkGenerator.EXPANDED_DRAINING_GENERATION_IDENTITY.equals(playableExpandedIdentity)
                && V5S1WorldNbt.requireGenerationIdentity(playableExpandedIdentity).equals(playableExpandedIdentity),
                "playable v36 identity is readable");
        for (String invalid : new String[]{expandedModel, "playable/" + expandedModel,
                finiteExpandedIdentity + "/v5-s1-provisional-analytic-continuation-v2",
                playableExpandedIdentity + "-invalid"}) {
            try {
                V5S1WorldNbt.requireGenerationIdentity(invalid);
                throw new AssertionError("invalid v36 identity was accepted: " + invalid);
            } catch (IllegalStateException expected) {
                checks++;
            }
        }
        for (String invalid : new String[]{
                snowModel, "playable/" + snowModel, finiteSnowIdentity + "/v5-s1-provisional-analytic-continuation-v2",
                playableSnowIdentity + "-invalid", "finite/" + snowModel + "-invalid"
        }) {
            try {
                V5S1WorldNbt.requireGenerationIdentity(invalid);
                throw new AssertionError("invalid sheltered-snow identity was accepted: " + invalid);
            } catch (IllegalStateException expected) {
                checks++;
            }
        }
        check(!V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.VALLEY_SHOULDERS_MODEL_VERSION),
                "rejected S14 experiment is not an admitted model");
        for (String preset : new String[]{
                "geolab:scientific_region_terrain_playable_valley_shoulders",
                "geolab:scientific_region_terrain_valley_shoulders_finite"
        }) check(!TallWorldSpec.isV5S1Preset(preset), "rejected S14 preset is not registered");
        try {
            V5S1SceneGenerator.generateModel(V5S1SceneGenerator.VALLEY_SHOULDERS_MODEL_VERSION,
                    V5S1SceneRequest.defaultScene(73L));
            throw new AssertionError("rejected S14 experiment entered serialized generation");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        check(!V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_RIDGE_SADDLE_MODEL_VERSION),
                "rejected v27 ridge saddle is not an admitted model");
        for (String preset : new String[]{
                "geolab:scientific_region_terrain_playable_ridge_saddle",
                "geolab:scientific_region_terrain_ridge_saddle_finite"
        }) check(!TallWorldSpec.isV5S1Preset(preset), "rejected v27 preset is not registered");
        try {
            V5S1SceneGenerator.generateModel(V5S1SceneGenerator.EXPERIMENTAL_RIDGE_SADDLE_MODEL_VERSION,
                    V5S1SceneRequest.defaultScene(73L));
            throw new AssertionError("rejected v27 experiment entered serialized generation");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        check(!V5S1SceneGenerator.isSupportedModel(
                V5S1SceneGenerator.EXPERIMENTAL_RAISED_RIDGE_SADDLE_MODEL_VERSION),
                "rejected v28 raised ridge saddle is not an admitted model");
        for (String preset : new String[]{
                "geolab:scientific_region_terrain_playable_raised_ridge_saddle",
                "geolab:scientific_region_terrain_raised_ridge_saddle_finite"
        }) check(!TallWorldSpec.isV5S1Preset(preset), "rejected v28 preset is not registered");
        try {
            V5S1SceneGenerator.generateModel(V5S1SceneGenerator.EXPERIMENTAL_RAISED_RIDGE_SADDLE_MODEL_VERSION,
                    V5S1SceneRequest.defaultScene(73L));
            throw new AssertionError("rejected v28 experiment entered serialized generation");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        for (String model : new String[]{
                V5S1SceneGenerator.EXPERIMENTAL_BUFFERED_RIDGE_SADDLE_MODEL_VERSION,
                "v5-s1-experimental-drainage-constrained-main-profile-history-v30",
                "v5-s1-experimental-constrained-buffered-ridge-saddle-history-v31",
                "v5-s1-experimental-alternating-scan-buffered-ridge-saddle-history-v32"
        }) {
            check(!V5S1SceneGenerator.isSupportedModel(model), "unvalidated experiment is not admitted: " + model);
            try {
                V5S1SceneGenerator.generateModel(model, V5S1SceneRequest.defaultScene(73L));
                throw new AssertionError("unvalidated experiment entered serialized generation: " + model);
            } catch (IllegalArgumentException expected) {
                checks++;
            }
        }
        for (String preset : new String[]{
                "geolab:scientific_region_terrain_playable_buffered_ridge_saddle",
                "geolab:scientific_region_terrain_buffered_ridge_saddle_finite",
                "geolab:scientific_region_terrain_playable_drainage_constrained_main_profile",
                "geolab:scientific_region_terrain_drainage_constrained_main_profile_finite",
                "geolab:scientific_region_terrain_playable_constrained_buffered_ridge_saddle",
                "geolab:scientific_region_terrain_constrained_buffered_ridge_saddle_finite",
                "geolab:scientific_region_terrain_playable_alternating_scan_buffered_ridge_saddle",
                "geolab:scientific_region_terrain_alternating_scan_buffered_ridge_saddle_finite"
        }) check(!TallWorldSpec.isV5S1Preset(preset), "unvalidated experiment preset is not registered");
        System.out.println("V5_S1_PRODUCTION_ADMISSION_OK checks=" + checks);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
