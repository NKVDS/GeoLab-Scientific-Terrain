"""Source/resource contract only; does not claim real client UI acceptance."""
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]


class IntegratedProfileUiTest(unittest.TestCase):
    def test_only_integrated_and_done_buttons_are_constructed(self):
        source = (ROOT / "src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java").read_text(encoding="utf-8")
        init = source.split("protected void init() {", 1)[1].split("@Override public void onClose()", 1)[0]
        self.assertEqual(init.count("Button.builder("), 2)
        self.assertIn("Component.translatable(INTEGRATED_PROFILE.titleKey)", init)
        self.assertIn('Component.translatable("geolab.terrain_config.done")', init)
        self.assertIn("applyProfile(INTEGRATED_PROFILE.id, INTEGRATED_PROFILE.biomeId)", init)
        self.assertNotIn("KNOWN_PROFILES", init)
        self.assertNotIn("for (", init)

    def test_opening_screen_does_not_apply_or_migrate_generator(self):
        source = (ROOT / "src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java").read_text(encoding="utf-8")
        constructor = source.split("public ScientificTerrainPresetScreen(", 1)[1].split("protected void init()", 1)[0]
        self.assertIn("KNOWN_PROFILES", constructor)
        self.assertNotIn("applyProfile(", constructor)
        self.assertNotIn("updateDimensions(", constructor)

    def test_scientific_preset_is_the_only_tall_world_recipe_gate(self):
        screen = (ROOT / "src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java").read_text(encoding="utf-8")
        spec = (ROOT / "src/main/java/com/geolab/worldgen/height/TallWorldSpec.java").read_text(encoding="utf-8")
        self.assertIn("TallWorldRecipeGate.require(TallWorldSpec.SCIENTIFIC_REGION_PRESET)", screen)
        self.assertNotIn("TallWorldSpec.scientificBareRock()", screen)
        self.assertIn("public static TallWorldSpec forPreset(String selectedPresetId)", spec)
        self.assertIn("if (!SCIENTIFIC_REGION_PRESET.equals(selectedPresetId))", spec)
        self.assertIn("Tall-world recipe requires the scientific-region terrain preset", spec)

    def test_unverified_engine_cannot_commit_generator(self):
        screen = (ROOT / "src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java").read_text(encoding="utf-8")
        self.assertIn("TallWorldAdmission.canCommit(", screen)
        gate = screen.split("if (!TallWorldAdmission.canCommit(", 1)[1].split("ResourceKey<Biome>", 1)[0]
        self.assertIn("return;", gate)
        self.assertIn("TallWorldCapabilities.contractOnly()", gate)

    def test_scientific_preset_remains_visible_and_targets_isolated_tall_resources(self):
        data = ROOT / "src/main/resources/data"
        preset = json.loads((data / "geolab/worldgen/world_preset/scientific_region_terrain.json").read_text(encoding="utf-8"))
        normal_tag = data / "minecraft/tags/worldgen/world_preset/normal.json"
        tag = json.loads(normal_tag.read_text(encoding="utf-8"))
        self.assertFalse(tag["replace"])
        self.assertIn("geolab:scientific_region_terrain", tag["values"])
        overworld = preset["dimensions"]["minecraft:overworld"]
        self.assertEqual(overworld["type"], "geolab:scientific_tall_overworld")
        self.assertEqual(overworld["generator"]["settings"], "geolab:scientific_tall_bare_rock")
        self.assertEqual(overworld["generator"]["biome_source"]["biome"], "geolab:alpine_bare_rock")

    def test_tall_resources_declare_candidate_bounds_not_runtime_approval(self):
        data = ROOT / "src/main/resources/data/geolab"
        dimension = json.loads((data / "dimension_type/scientific_tall_overworld.json").read_text(encoding="utf-8"))
        noise = json.loads((data / "worldgen/noise_settings/scientific_tall_bare_rock.json").read_text(encoding="utf-8"))
        self.assertEqual((dimension["min_y"], dimension["height"], dimension["logical_height"]), (-2048, 8192, 8192))
        self.assertEqual((noise["noise"]["min_y"], noise["noise"]["height"]), (-2048, 8192))
        self.assertEqual(dimension["min_y"] + dimension["height"] - 1, 6143)
        self.assertEqual(noise["sea_level"], 0)
        density = noise["noise_router"]["final_density"]
        self.assertEqual(density["profile"], "typical_landscape")
        self.assertEqual(density["generation_revision"], 3)
        # Resource declarations are a candidate contract only. Separate creation
        # guard tests must continue to deny entry while engine evidence is absent.

    def test_legacy_generator_resources_retain_original_height_and_profiles(self):
        data = ROOT / "src/main/resources/data"
        for profile in ("typical_landscape", "horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth", "cirque_lake"):
            for prefix, revision in (("", None), ("v3/", 3)):
                with self.subTest(profile=profile, revision=revision):
                    definition = json.loads((data / f"geolab/worldgen/noise_settings/{prefix}{profile}.json").read_text(encoding="utf-8"))
                    density = definition["noise_router"]["final_density"]
                    self.assertEqual(density["profile"], profile)
                    self.assertEqual(density.get("generation_revision"), revision)
                    self.assertEqual((definition["noise"]["min_y"], definition["noise"]["height"]), (-64, 384))

    def test_tall_preset_does_not_rewrite_other_dimension_resources(self):
        data = ROOT / "src/main/resources/data"
        preset = json.loads((data / "geolab/worldgen/world_preset/scientific_region_terrain.json").read_text(encoding="utf-8"))
        for dimension_id, settings_id in (("the_nether", "nether"), ("the_end", "end")):
            with self.subTest(dimension=dimension_id):
                dimension = preset["dimensions"][f"minecraft:{dimension_id}"]
                self.assertEqual(dimension["type"], f"minecraft:{dimension_id}")
                self.assertEqual(dimension["generator"]["settings"], f"minecraft:{settings_id}")
        self.assertFalse((data / "minecraft/dimension_type/overworld.json").exists())
        self.assertFalse((data / "minecraft/worldgen/noise_settings/overworld.json").exists())
        self.assertFalse((data / "minecraft/worldgen/world_preset/normal.json").exists())

    def test_cancellation_returns_without_switching_world_type(self):
        source = (ROOT / "src/main/java/com/geolab/client/ScientificTerrainPresetScreen.java").read_text(encoding="utf-8")
        self.assertIn('button -> this.onClose()', source)
        self.assertIn("@Override public void onClose()", source)
        self.assertNotIn("setWorldType(", source)
        self.assertNotIn("profileCommitted", source)

    def test_creation_boundary_guards_scientific_preset_even_without_opening_editor(self):
        root = ROOT / "src/main"
        mixin = (root / "java/com/geolab/mixin/CreateWorldScreenTallWorldGateMixin.java").read_text(encoding="utf-8")
        config = json.loads((root / "resources/geolab.mixins.json").read_text(encoding="utf-8"))
        self.assertIn("CreateWorldScreenTallWorldGateMixin", config["client"])
        self.assertIn('@Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)', mixin)
        self.assertIn("this.uiState.getWorldType().preset()", mixin)
        self.assertIn("boolean scientificPreset = selectedPreset != null && selectedPreset.is(SCIENTIFIC_PRESET);", mixin)
        self.assertIn("TallWorldAdmission.canCommit(", mixin)
        self.assertIn("TallWorldCapabilities.contractOnly()", mixin)
        self.assertIn("callback.cancel();", mixin)
        self.assertIn("new AlertScreen(", mixin)
        self.assertIn("@Shadow private boolean recreated;", mixin)
        self.assertIn("geolab$hasScientificTallDimensions", mixin)
        self.assertIn("SCIENTIFIC_TALL_DIMENSION", mixin)
        self.assertIn("SCIENTIFIC_TALL_NOISE", mixin)
        self.assertIn("LevelStem.OVERWORLD", mixin)
        for locale in ("zh_cn", "en_us"):
            strings = json.loads((root / f"resources/assets/geolab/lang/{locale}.json").read_text(encoding="utf-8"))
            self.assertIn("geolab.tall_world.creation_blocked.title", strings)
            self.assertIn("geolab.tall_world.creation_blocked.message", strings)

    def test_recreated_scientific_world_gate_does_not_mutate_ordinary_selection(self):
        mixin = (ROOT / "src/main/java/com/geolab/mixin/CreateWorldScreenTallWorldGateMixin.java").read_text(encoding="utf-8")
        self.assertIn("boolean recreatedScientificWorld = this.recreated", mixin)
        self.assertIn("if (!scientificPreset && !recreatedScientificWorld) return;", mixin)
        self.assertIn("selectedDimensions()", mixin)


    def test_dedicated_new_world_path_is_guarded_separately(self):
        root = ROOT / "src/main"
        mixin = (root / "java/com/geolab/mixin/DedicatedScientificWorldCreationMixin.java").read_text(encoding="utf-8")
        config = json.loads((root / "resources/geolab.mixins.json").read_text(encoding="utf-8"))
        self.assertIn("DedicatedScientificWorldCreationMixin", config["server"])
        self.assertNotIn("DedicatedScientificWorldCreationMixin", config["mixins"])
        self.assertIn('DedicatedServerProperties$WorldDimensionData', mixin)
        self.assertIn('if (!TallWorldRecipeGate.permits(this.levelType)) return;', mixin)
        self.assertIn('TallWorldAdmission.requireCommit(', mixin)
        self.assertIn('TallWorldCapabilities.contractOnly(), false', mixin)

    def test_production_has_no_all_true_capability_factory(self):
        source = (ROOT / "src/main/java/com/geolab/worldgen/height/TallWorldCapabilities.java").read_text(encoding="utf-8")
        self.assertNotIn('TallWorldCapabilities verified()', source)
        self.assertNotIn('new TallWorldCapabilities(true, true, true, true, true, true, true, true, true)', source)

    def test_effective_dimensions_are_checked_before_any_server_level(self):
        root = ROOT / "src/main"
        config = json.loads((root / "resources/geolab.mixins.json").read_text(encoding="utf-8"))
        self.assertIn("MinecraftServerTallWorldGateMixin", config["mixins"])
        mixin = (root / "java/com/geolab/mixin/MinecraftServerTallWorldGateMixin.java").read_text(encoding="utf-8")
        self.assertIn('@Inject(method = "createLevels", at = @At("HEAD"))', mixin)
        self.assertIn("server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM)", mixin)
        gate = (root / "java/com/geolab/worldgen/height/TallWorldRuntimeGate.java").read_text(encoding="utf-8")
        self.assertIn("effectiveDimensions.entrySet()", gate)
        self.assertIn("ScientificTallCodecBounds.tallTuple(dimension.minY(), dimension.height())", gate)
        self.assertIn("ScientificTallCodecBounds.tallTuple(noise.minY(), noise.height())", gate)
        self.assertIn("throw new IllegalStateException", gate)

    def test_packaged_probe_requires_success_markers_and_matching_artifact(self):
        build = (ROOT / "build.gradle").read_text(encoding="utf-8")
        probe = build.split("tasks.named('runTallRegistryProbe')", 1)[1].split("// Sets up a dependency", 1)[0]
        self.assertIn("GEOLAB_TALL_REGISTRY_PROBE_FAILED", probe)
        self.assertIn("!required.every", probe)
        self.assertIn("GEOLAB_TALL_ARTIFACT_PROBE_OK sha256=", probe)
        self.assertIn("throw new GradleException", probe)


if __name__ == "__main__":
    unittest.main()
