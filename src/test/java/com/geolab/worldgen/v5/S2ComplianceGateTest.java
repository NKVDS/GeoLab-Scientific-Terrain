package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldAdmission;
import com.geolab.worldgen.height.TallWorldCapabilities;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.google.gson.JsonParser;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.WorldData;

public final class S2ComplianceGateTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        verifyPresetEntrypointAndHistoricalPreservation();
        verifyNbtRoundTripAndTamperRejection();
        if (args.length == 1 && "model-identity".equals(args[0])) {
            System.out.println("S2_MODEL_IDENTITY_OK checks=" + checks);
            return;
        }
        verifyContainerBoundsAndC1Checks();
        verifyLifecyclePreparationAndCancellationSafety();

        // Milestone 1 (M1) Planetary Framework, Climate & Decoupling verification suites
        com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystemTest.main(args);
        com.geolab.worldgen.v5.climate.RossbyWavePerturbationTest.main(args);
        com.geolab.worldgen.v5.climate.TriCellAtmosphericCirculationTest.main(args);
        com.geolab.worldgen.v5.climate.ElevationMappingMatrixTest.main(args);
        com.geolab.worldgen.v5.climate.L7ClimateFieldsTest.main(args);
        com.geolab.worldgen.v5.climate.ClimateClassificationTest.main(args);
        S2InheritedReliefSlopeAndUncompressedTest.main(args);
        S2InheritedRockMassDecouplingTest.main(args);
        S2AlpineSnowHistoryDecoupledTest.main(args);
        S2WorldNbtPlanetaryTest.main(args);
        S2WorldLifecycleC1Test.main(args);

        System.out.println("S2_COMPLIANCE_GATE_OK checks=" + checks);
    }

    private static void verifyPresetEntrypointAndHistoricalPreservation() throws Exception {
        Path resourcesRoot = Path.of("src/main/resources/data");
        Path normalTagPath = resourcesRoot.resolve("minecraft/tags/worldgen/world_preset/normal.json");
        String normalJson = Files.readString(normalTagPath, StandardCharsets.UTF_8);
        var values = JsonParser.parseString(normalJson).getAsJsonObject().getAsJsonArray("values");
        check(values.size() == 1 && (TallWorldSpec.V6_SCIENTIFIC_TERRAIN_PRESET.equals(values.get(0).getAsString())
                        || TallWorldSpec.S2_SEEDED_ALPINE_PRESET.equals(values.get(0).getAsString())),
                "normal world_preset tag must expose only a single admitted scientific preset");

        Path s2PresetPath = resourcesRoot.resolve("geolab/worldgen/world_preset/s2_seeded_alpine.json");
        var s2Preset = JsonParser.parseString(Files.readString(s2PresetPath, StandardCharsets.UTF_8)).getAsJsonObject();
        var overworld = s2Preset.getAsJsonObject("dimensions").getAsJsonObject("minecraft:overworld");
        check(S2SeededPipeline.MODEL.equals(overworld.getAsJsonObject("generator").get("model").getAsString()),
                "normal S2 preset must select the current generation identity");
        String overworldType = overworld.get("type").getAsString();
        check("geolab:scientific_tall_overworld".equals(overworldType),
                "s2_seeded_alpine overworld must use geolab:scientific_tall_overworld");

        // All historical S1/V4 world_preset JSON files remain intact on disk.
        Path presetDir = resourcesRoot.resolve("geolab/worldgen/world_preset");
        check(Files.exists(presetDir.resolve("scientific_region_terrain.json")),
                "historical V4 preset preserved");
        check(Files.exists(presetDir.resolve("scientific_region_terrain_playable.json")),
                "historical V5 S1 playable preset preserved");
        check(Files.exists(presetDir.resolve("scientific_region_terrain_playable_expanded_draining.json")),
                "historical V5 S1 expanded draining preset preserved");
    }

    private static void verifyContainerBoundsAndC1Checks() throws Exception {
        // Verify ChunkGenerator contract signature without initializing BuiltInRegistries in plain JavaExec.
        Class<?> generatorClass = Class.forName(
                "com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator",
                false,
                S2ComplianceGateTest.class.getClassLoader());
        check(S2SeededPipeline.Handle.class.isAssignableFrom(generatorClass),
                "S2SeededAlpineChunkGenerator must implement S2SeededPipeline.Handle");
        check(generatorClass.getDeclaredMethod("getMinY").getReturnType() == int.class
                        && generatorClass.getDeclaredMethod("getGenDepth").getReturnType() == int.class
                        && generatorClass.getDeclaredMethod("getSeaLevel").getReturnType() == int.class,
                "S2SeededAlpineChunkGenerator exposes native height envelope methods");

        check(S2SeededPipeline.MIN_Y == -2048, "S2 generator MIN_Y must be -2048");
        check(S2SeededPipeline.HEIGHT == 8192, "S2 generator HEIGHT must be 8192");
        check(S2SeededPipeline.SEA_LEVEL == -1024, "S2 generator SEA_LEVEL must be -1024");
        check(S2SeededPipeline.isSupportedModel(S2SeededPipeline.MODEL), "default model must be supported");
        check(!S2SeededPipeline.isSupportedModel("unknown-model"), "unknown model must be rejected");

        var pipeline = S2SeededPipeline.build(73L, S2SeededPipeline.MODEL);
        var projected = S2SeededPipeline.project(pipeline, 0, 0);
        check(projected.rockTop() <= projected.groundTop() && projected.top() <= TallWorldSpec.NATURAL_MAX_Y,
                "seed 73 origin projection satisfies C1 bounds");

        // Valid and invalid C1 columns
        S2Checks.requireC1Column(-1500, 128, 2, 3);
        S2Checks.requireC1Column(3990, 3995, 4, 7);
        rejects(() -> S2Checks.requireC1Column(-1501, 0, 0, 0), "C1 rejects rockTop below NATURAL_MIN_Y");
        rejects(() -> S2Checks.requireC1Column(100, 99, 0, 0), "C1 rejects groundTop below rockTop");
        rejects(() -> S2Checks.requireC1Column(3990, 3999, 1, 1), "C1 rejects snow top above NATURAL_MAX_Y");
        rejects(() -> S2Checks.requireC1Column(0, 0, 0, 8), "C1 rejects snowLayers outside 0..7");

        // Valid and invalid C1 snow patch
        List<S2AlpineSnowHistory.Step> steps = new ArrayList<>();
        double prev = 0.0;
        for (int e = 0; e < S2AlpineSnowHistory.EPOCHS; e++) {
            double next = prev + 0.1;
            steps.add(new S2AlpineSnowHistory.Step(e, prev, 0.1, 0.0, 0.0, 0.0, 0.0, next, 0.0));
            prev = next;
        }
        var validPatch = new S2AlpineSnowHistory.Patch(0, 0, 1, 1,
                List.of(new S2AlpineSnowHistory.Cell(0, 0, 128.0, steps)));
        S2Checks.requireC1SnowPatch(validPatch);

        var outOfBoundsPatch = new S2AlpineSnowHistory.Patch(0, 0, 1, 1,
                List.of(new S2AlpineSnowHistory.Cell(0, 0, 4001.0, steps)));
        rejects(() -> S2Checks.requireC1SnowPatch(outOfBoundsPatch),
                "C1 rejects snow patch cell above NATURAL_MAX_Y");

        List<S2AlpineSnowHistory.Step> brokenSteps = new ArrayList<>(steps);
        brokenSteps.set(0, new S2AlpineSnowHistory.Step(0, 0.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.1, 0.0));
        var brokenPatch = new S2AlpineSnowHistory.Patch(0, 0, 1, 1,
                List.of(new S2AlpineSnowHistory.Cell(0, 0, 128.0, brokenSteps)));
        rejects(() -> S2Checks.requireC1SnowPatch(brokenPatch),
                "C1 rejects non-conserving snow step");
    }

    private static void verifyNbtRoundTripAndTamperRejection() {
        String model = S2SeededPipeline.MODEL;
        String genId = S2WorldNbt.generationIdentity(model);
        var identity = S2WorldNbt.prepare(73L, model, genId);
        CompoundTag tag = new CompoundTag();
        S2WorldNbt.write(tag, identity);

        var restored = S2WorldNbt.read(tag).orElseThrow();
        check(restored.equals(identity), "S2WorldNbt round-trip mismatch");
        String warmBed = S2MacroPatchEngine.WARM_BED_WORK_VERSION;
        String oldBed = S2MacroPatchEngine.RETREAT_TALUS_VERSION;
        String surfaceBalance = S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION;
        String substepBalance = S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION;
        String elapsedRockTime = S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION;
        String evolvingSurface = S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION;
        String totalDischarge = S2MacroPatchEngine.CIRQUE_TOTAL_DISCHARGE_VERSION;
        String causalBasal = S2MacroPatchEngine.CAUSAL_BASAL_ABRASION_VERSION;
        String dynamicBed = S2MacroPatchEngine.DYNAMIC_ICE_BED_VERSION;
        String exposedWallStock = S2MacroPatchEngine.EXPOSED_WALL_STOCK_VERSION;
        String localRidges = S2MacroPatchEngine.INHERITED_ALPINE_RIDGES_VERSION;
        String rangeRidges = S2MacroPatchEngine.INHERITED_RANGE_RIDGES_VERSION;
        String resolvedRidges = S2MacroPatchEngine.RESOLVED_INHERITED_RIDGES_VERSION;
        String intersectingRidges = S2MacroPatchEngine.INTERSECTING_INHERITED_RIDGES_VERSION;
        String affineRidges = S2MacroPatchEngine.AFFINE_INHERITED_RIDGES_VERSION;
        String seasonalCirqueSnow = S2MacroPatchEngine.SEASONAL_CIRQUE_SNOW_VERSION;
        String consistentGlacialClimate = S2MacroPatchEngine.CONSISTENT_GLACIAL_CLIMATE_VERSION;
        String archivedDefault = S2MacroPatchEngine.COUPLED_FLUVIAL_VERSION;
        check(exposedWallStock.equals(model)
                && S2MacroPatchEngine.hasExposedWallStock(model)
                && S2MacroPatchEngine.hasDynamicIceBed(model)
                && S2MacroPatchEngine.hasEvolvingSurfaceClimate(model)
                && !S2MacroPatchEngine.hasEvolvingSurfaceClimate(elapsedRockTime)
                && S2MacroPatchEngine.hasWarmBedWork(model)
                && S2MacroPatchEngine.hasIceSurfaceBalance(model)
                && S2MacroPatchEngine.hasSubstepSurfaceBalance(model)
                && S2MacroPatchEngine.hasElapsedRockTime(model),
                "default model must limit wall stock with dynamic geometry and elapsed rock time");
        check(S2MacroPatchEngine.hasWarmBedWork(warmBed) && S2MacroPatchEngine.hasRetreatTalus(warmBed)
                && !S2MacroPatchEngine.hasWarmBedWork(oldBed)
                && !S2MacroPatchEngine.hasWarmBedWork(archivedDefault),
                "warm-bed work capability must preserve archived models");
        check(S2MacroPatchEngine.hasIceSurfaceBalance(surfaceBalance) && S2MacroPatchEngine.hasWarmBedWork(surfaceBalance)
                && !S2MacroPatchEngine.hasIceSurfaceBalance(warmBed)
                && !S2MacroPatchEngine.hasIceSurfaceBalance(archivedDefault),
                "ice surface balance must retain warm-bed laws and leave archived models unchanged");
        check(S2MacroPatchEngine.hasSubstepSurfaceBalance(substepBalance)
                && S2MacroPatchEngine.hasIceSurfaceBalance(substepBalance)
                && !S2MacroPatchEngine.hasSubstepSurfaceBalance(surfaceBalance), "substep balance capability");
        check(S2MacroPatchEngine.hasElapsedRockTime(elapsedRockTime)
                && S2MacroPatchEngine.hasSubstepSurfaceBalance(elapsedRockTime)
                && !S2MacroPatchEngine.hasElapsedRockTime(substepBalance), "elapsed rock time capability");
        check(S2MacroPatchEngine.hasCirqueTotalDischarge(totalDischarge)
                && S2MacroPatchEngine.hasEvolvingSurfaceClimate(totalDischarge)
                && !S2MacroPatchEngine.hasCirqueTotalDischarge(evolvingSurface), "total-discharge capability");
        check(S2MacroPatchEngine.hasCausalBasalAbrasion(causalBasal)
                && S2MacroPatchEngine.hasCirqueTotalDischarge(causalBasal)
                && !S2MacroPatchEngine.hasCausalBasalAbrasion(totalDischarge), "causal basal abrasion capability");
        check(S2MacroPatchEngine.hasDynamicIceBed(dynamicBed)
                && S2MacroPatchEngine.hasCausalBasalAbrasion(dynamicBed)
                && !S2MacroPatchEngine.hasDynamicIceBed(causalBasal), "dynamic ice-bed capability");
        check(S2MacroPatchEngine.hasExposedWallStock(exposedWallStock)
                && S2MacroPatchEngine.hasDynamicIceBed(exposedWallStock)
                && !S2MacroPatchEngine.hasExposedWallStock(dynamicBed), "current exposed wall stock capability");
        check(S2MacroPatchEngine.hasInheritedAlpineRidges(localRidges)
                && S2MacroPatchEngine.hasInheritedAlpineRidges(rangeRidges)
                && S2MacroPatchEngine.hasInheritedAlpineRidges(resolvedRidges)
                && S2MacroPatchEngine.hasFineInheritedRidges(intersectingRidges)
                && S2MacroPatchEngine.hasFineInheritedRidges(affineRidges)
                && S2MacroPatchEngine.hasExposedWallStock(affineRidges)
                && S2MacroPatchEngine.hasFineInheritedRidges(seasonalCirqueSnow)
                && S2MacroPatchEngine.hasExposedWallStock(seasonalCirqueSnow)
                && !S2MacroPatchEngine.hasSeasonalCirqueSnow(affineRidges)
                && S2MacroPatchEngine.hasExposedWallStock(resolvedRidges)
                && S2MacroPatchEngine.hasExposedWallStock(rangeRidges)
                && !S2MacroPatchEngine.hasInheritedAlpineRidges(exposedWallStock), "inherited ridge capability");
        check(S2MacroPatchEngine.hasConsistentGlacialClimate(consistentGlacialClimate)
                && S2MacroPatchEngine.hasSeasonalCirqueSnow(consistentGlacialClimate)
                && S2MacroPatchEngine.hasFineInheritedRidges(consistentGlacialClimate)
                && S2MacroPatchEngine.hasExposedWallStock(consistentGlacialClimate)
                && !S2MacroPatchEngine.hasConsistentGlacialClimate(seasonalCirqueSnow), "consistent climate capability");
        String layeredTalus = S2MacroPatchEngine.LAYERED_RETREAT_TALUS_VERSION;
        check(S2MacroPatchEngine.hasLayeredRetreatTalus(layeredTalus)
                && S2MacroPatchEngine.hasFaceAlignedWalls(layeredTalus)
                && S2MacroPatchEngine.hasDynamicIceBed(layeredTalus)
                && S2MacroPatchEngine.hasRetreatTalus(layeredTalus)
                && !S2MacroPatchEngine.hasLayeredRetreatTalus(S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION),
                "layered talus must be opt-in and preserve the v76 parent process chain");
        for (String experiment : List.of(archivedDefault, oldBed, warmBed, surfaceBalance, substepBalance,
                elapsedRockTime, evolvingSurface, totalDischarge, causalBasal, dynamicBed, exposedWallStock,
                localRidges, rangeRidges, resolvedRidges, intersectingRidges, affineRidges, seasonalCirqueSnow,
                consistentGlacialClimate, S2MacroPatchEngine.DIRECTED_WALL_PROJECTION_VERSION,
                S2MacroPatchEngine.SHARED_EXPOSURE_VERSION, S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION, layeredTalus)) {
            var draft = new com.geolab.client.ClimateTerrainDecisionDraft().toClimateDraftSpec();
            var selected = draft.resolveIdentity(73L, experiment);
            CompoundTag experimentTag = new CompoundTag();
            S2WorldNbt.write(experimentTag, selected);
            var reopened = S2WorldNbt.read(experimentTag).orElseThrow();
            check(experiment.equals(reopened.model()) && reopened.equals(selected),
                    "selected glacier model must survive save and reopen: " + experiment);
        }
        var climate = restored.glacierClimate();
        check(climate.equals(identity.glacierClimate()) && climate.seed() == restored.seed()
                && climate.planetWaveSeed() == restored.planetWaveSeed()
                && climate.profile().regionalMinY() == restored.regionalMinY()
                && climate.profile().regionalMaxY() == restored.regionalMaxY(), "retreat experiment binds actual saved climate and bed");

        var historical = S2WorldNbt.prepare(73L, model, genId, 90_000, 45, 45_000, 19,
                "Dc", "Im-B", "f", "ALPINE_HIGH_MOUNTAIN", "DEEPLY_INCISED_RANGE", 800, 3200);
        var savedHost = historical.glacierClimate().profile();
        check(savedHost.regionalMinY() == 800 && savedHost.maxElevationMetres() == 4224,
                "explicit saved bounds survive subsequent calibration changes");

        CompoundTag wrongType = new CompoundTag();
        wrongType.putString(S2WorldNbt.KEY, "not-a-compound");
        rejects(() -> S2WorldNbt.read(wrongType), "S2WorldNbt rejects non-compound tag");

        CompoundTag badVersion = tag.copy();
        badVersion.getCompound(S2WorldNbt.KEY).orElseThrow().putInt("format_version", 99);
        rejects(() -> S2WorldNbt.read(badVersion), "S2WorldNbt rejects unsupported format_version");

        CompoundTag badModel = tag.copy();
        badModel.getCompound(S2WorldNbt.KEY).orElseThrow().putString("model", "s2-unknown-model");
        rejects(() -> S2WorldNbt.read(badModel), "S2WorldNbt rejects unsupported model");

        CompoundTag badGen = tag.copy();
        badGen.getCompound(S2WorldNbt.KEY).orElseThrow().putString("generation", "s2/" + model + "/wrong");
        rejects(() -> S2WorldNbt.read(badGen), "S2WorldNbt rejects tampered generation identity");

        CompoundTag badHeight = tag.copy();
        badHeight.getCompound(S2WorldNbt.KEY).orElseThrow().putInt("height", 384);
        rejects(() -> S2WorldNbt.read(badHeight), "S2WorldNbt rejects non-8192 saved height");
    }

    private static void verifyLifecyclePreparationAndCancellationSafety() {
        var wrongBiomeBinding = new S2SeededPipeline.Binding(S2SeededPipeline.MODEL, () -> false);
        rejects(() -> S2WorldLifecycle.prepareFreshHandle(
                        wrongBiomeBinding, 73L, V5S1ProductionAdmission.capabilities()),
                "S2 lifecycle rejects non-alpine-bare-rock biome");

        var freshBinding = new S2SeededPipeline.Binding(S2SeededPipeline.MODEL, () -> true);
        var denied = new TallWorldCapabilities(false, false, false, false, false, false, false, false, false);
        rejects(() -> S2WorldLifecycle.prepareFreshHandle(freshBinding, 73L, denied),
                "S2 lifecycle rejects missing tall-world capabilities");
        check(!freshBinding.hasBoundIdentity() && freshBinding.boundSeed().isEmpty(),
                "failed prepareFresh leaves binding completely unbound");

        // Prepare without committing (simulates UI cancellation): binding must stay unbound.
        var prepared = S2WorldLifecycle.prepareFreshHandle(freshBinding, 73L, V5S1ProductionAdmission.capabilities());
        check(!freshBinding.hasBoundIdentity() && freshBinding.boundSeed().isEmpty(),
                "prepareFresh alone must not bind worldSeed onto generator before commit");
        check(prepared.seed() == 73L && S2SeededPipeline.MODEL.equals(prepared.model()),
                "prepared metadata preserves requested seed and model");

        WorldData freshData = newStubWorldData(false, null, null);
        rejects(() -> prepared.commitHandle(freshBinding, freshData, 74L, V5S1ProductionAdmission.capabilities()),
                "commit rejects changed world seed during preparation");
        check(!freshBinding.hasBoundIdentity() && ((S2WorldAccess) freshData).geolab$s2Seed().isEmpty(),
                "failed commit leaves generator and world data unbound");

        prepared.commitHandle(freshBinding, freshData, 73L, V5S1ProductionAdmission.capabilities());
        check(freshBinding.hasBoundIdentity() && freshBinding.boundSeed().orElseThrow() == 73L,
                "commit binds seed onto generator");
        check(S2WorldLifecycle.matchesHandle(freshData, freshBinding), "committed world data matches S2 handle");
        check(TallWorldAdmission.canCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET),
                V5S1ProductionAdmission.capabilities(), false), "admission accepts S2 preset");

        // Saved reopen restoration: fresh unbound handle restores cleanly for matching seed and rejects wrong seed.
        String model = S2SeededPipeline.MODEL;
        WorldData savedData = newStubWorldData(true,
                TallWorldWorldMetadata.from(TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET)),
                S2WorldNbt.prepare(73L, model, S2WorldNbt.generationIdentity(model)));
        var reopenBinding = new S2SeededPipeline.Binding(model, () -> true);
        rejects(() -> S2WorldLifecycle.restoreHandle(reopenBinding, savedData, 74L),
                "reopen rejects mismatched server world seed");
        check(!reopenBinding.hasBoundIdentity(), "rejected reopen leaves handle unbound");
        S2WorldLifecycle.restoreHandle(reopenBinding, savedData, 73L);
        check(reopenBinding.hasBoundIdentity() && S2WorldLifecycle.matchesHandle(savedData, reopenBinding),
                "matching reopen restores S2 generator identity");
    }

    private interface TestWorldData extends WorldData, TallWorldIdentityAccess, S2WorldAccess {}

    private static WorldData newStubWorldData(boolean loadedFromSave,
                                            TallWorldWorldMetadata initialTall,
                                            S2WorldNbt.Identity initialS2) {
        AtomicReference<TallWorldWorldMetadata> tallIdentity = new AtomicReference<>(initialTall);
        AtomicReference<S2WorldNbt.Identity> s2Identity = new AtomicReference<>(initialS2);
        AtomicBoolean saveFlag = new AtomicBoolean(loadedFromSave);
        return (WorldData) Proxy.newProxyInstance(
                S2ComplianceGateTest.class.getClassLoader(),
                new Class<?>[]{TestWorldData.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "geolab$tallIdentity" -> Optional.ofNullable(tallIdentity.get());
                    case "geolab$readFromSave" -> saveFlag.get();
                    case "geolab$s2Seed" -> s2Identity.get() == null
                            ? OptionalLong.empty() : OptionalLong.of(s2Identity.get().seed());
                    case "geolab$s2Model" -> s2Identity.get() == null
                            ? Optional.empty() : Optional.of(s2Identity.get().model());
                    case "geolab$s2GenerationIdentity" -> s2Identity.get() == null
                            ? Optional.empty() : Optional.of(s2Identity.get().generationIdentity());
                    case "geolab$commitFreshS2World" -> {
                        long seed = (long) args[0];
                        String model = (String) args[1];
                        String genId = (String) args[2];
                        TallWorldCapabilities caps = (TallWorldCapabilities) args[3];
                        var spec = TallWorldAdmission.requireCommit(TallWorldSpec.S2_SEEDED_ALPINE_PRESET,
                                TallWorldSpec.forPreset(TallWorldSpec.S2_SEEDED_ALPINE_PRESET), caps, saveFlag.get());
                        tallIdentity.set(TallWorldWorldMetadata.from(spec));
                        s2Identity.set(S2WorldNbt.prepare(seed, model, genId));
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException("Unexpected WorldData call: " + method.getName());
                });
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            checks++;
            return;
        }
        throw new AssertionError("Expected rejection: " + message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
