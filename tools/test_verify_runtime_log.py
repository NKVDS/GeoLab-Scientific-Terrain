import unittest
from verify_runtime_log import BASE_MARKERS, validate, validate_server_log, validate_climate_v3


class RuntimeLogGateTest(unittest.TestCase):
    def test_climate_requires_actual_v3_profile_identities_when_requested(self):
        profiles = {"minecraft:overworld": "typical_landscape"}
        profiles.update({"geolabqa:" + p: p for p in ("horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth", "cirque_lake")})
        text = "".join(f"GEOLAB_CLIMATE_GENERATOR_OK dimension={d} profile={p} revision=3 seed=19870423\n" for d, p in profiles.items())
        self.assertEqual([], validate_climate_v3(text))
        for wrong in ("", text.replace("revision=3", "revision=2"), text + text.splitlines()[0] + "\n",
                      text.replace("profile=horn_peak", "profile=u_valley"),
                      text.replace("seed=19870423", "seed=123", 1),
                      text.replace("dimension=geolabqa:cirque_lake", "dimension=geolabqa:climate_control")):
            self.assertTrue(validate_climate_v3(wrong), wrong)

    def good(self):
        return "\n".join(BASE_MARKERS) + "\nAll dimensions are saved\n"

    def test_complete_base_log(self):
        self.assertEqual([], validate(self.good()))

    def test_shutdown_fatal_overrides_all_green_markers(self):
        server = "GEOLAB_V3_CODE_SOURCE file:/candidate.jar\nGEOLAB_V3_AUDIT_OK\nAll dimensions are saved\n"
        for failure in ("java.lang.StackOverflowError", "java.lang.OutOfMemoryError",
                        "Exception stopping the server", "Encountered an unexpected exception"):
            self.assertTrue(validate(self.good() + failure))
            self.assertTrue(validate_server_log(server + failure, "scientific"))
        # OSHI diagnostic warnings in previous runs are not server-fatal evidence.
        self.assertEqual([], validate(self.good() + "java.lang.NullPointerException in SystemReport.ignoreErrors"))

    def test_basin_footprint_requires_census_not_sparse_lattice(self):
        large = "GEOLAB_V3_BASIN_FOOTPRINT_OK id=large available=1150 sampled=32 full_census=false selection=solved_water_cells\n"
        small = "GEOLAB_V3_BASIN_FOOTPRINT_OK id=small available=28 sampled=28 full_census=true selection=solved_water_cells\n"
        text = self.good() + large + small
        self.assertEqual([], validate(text, basin_footprint=True))
        for bad in (text.replace(small, ""), text.replace(large, ""), text + small,
                    text.replace("sampled=28", "sampled=1"), text.replace("sampled=32", "sampled=33"),
                    text.replace("available=28", "available=7"), text.replace("id=small", "id=large"),
                    text.replace("full_census=true", "full_census=false"),
                    text.replace("solved_water_cells", "six_block_lattice")):
            self.assertTrue(validate(bad, basin_footprint=True), bad)

    def test_moraine_geometry_needs_blocks_controls_and_sequence(self):
        marker = ("GEOLAB_V3_MORAINE_GEOMETRY_OK bodies=30 lateral=11 margin=19 breached=11 "
                  "unbreached_margin=8 sequence_members=2 columns=800 till_voxels=1400 "
                  "ancestry=model geometry=blocks client_tested=false\n")
        self.assertEqual([], validate(self.good() + marker, moraine_geometry=True))
        for bad in ("", marker.replace("lateral=11", "lateral=0"),
                    marker.replace("unbreached_margin=8", "unbreached_margin=0"),
                    marker.replace("sequence_members=2", "sequence_members=1"),
                    marker.replace("sequence_members=2", "sequence_members=20"),
                    marker.replace("bodies=30", "bodies=29"),
                    marker.replace("columns=800", "columns=0"),
                    marker.replace("till_voxels=1400", "till_voxels=0"),
                    marker.replace("geometry=blocks", "geometry=model"),
                    marker.replace("ancestry=model", "ancestry=blocks"),
                    marker.replace("client_tested=false", "client_tested=true")):
            self.assertTrue(validate(self.good() + bad, moraine_geometry=True), bad)
        self.assertTrue(validate(self.good() + marker + "GEOLAB_V3_AUDIT_FAILED", moraine_geometry=True))

    def test_till_contract_requires_exact_recipe_and_support_regression(self):
        marker = "GEOLAB_V3_TILL_CONTRACT_OK checks=48 exact_recipe=true unsupported_gravel=stable_clast\n"
        self.assertEqual([], validate(self.good() + marker, till_contract=True))
        for bad in ("", marker.replace("48", "4"), marker.replace("true", "false"),
                    marker.replace("stable_clast", "any_rock"), marker.replace("48", "480")):
            self.assertTrue(validate(self.good() + bad, till_contract=True))
        self.assertTrue(validate(self.good() + marker + "GEOLAB_V3_AUDIT_FAILED", till_contract=True))

    def test_wet_opening_requires_actual_support_and_distinct_depths(self):
        opening = "GEOLAB_V3_BASIN_OPENING_OK x=-2251 z=-2225 nominal=117 support=111 profile=cirque_lake\n"
        counter = "GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK owner=-3,-3 x=-2251 z=-2225 profile=cirque_lake nominal_floor=117 actual_support=111 nominal_water_depth=26.0 local_water_depth=32.0 passage_voxels=7\n"
        text = self.good() + opening + counter
        self.assertEqual([], validate(text, basin_opening=True))
        for bad in (text.replace(opening, ""), text.replace(counter, ""),
                    text.replace("support=111", "support=117"),
                    text.replace("local_water_depth=32.0", "local_water_depth=26.0"),
                    text.replace("passage_voxels=7", "passage_voxels=0"),
                    text.replace("nominal_water_depth=26.0", "nominal_water_depth=0.0"),
                    text.replace("nominal=117 support=111", "nominal=118 support=111")):
            self.assertTrue(validate(bad, basin_opening=True), bad)

    def test_openings_bind_by_point_not_first_line_or_measurements(self):
        unrelated = "GEOLAB_V3_BASIN_OPENING_OK x=905 z=-485 nominal=118 support=103 profile=cirque_lake\n"
        matching = "GEOLAB_V3_BASIN_OPENING_OK x=-2254 z=-2225 nominal=117 support=111 profile=cirque_lake\n"
        counter = "GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK owner=-3,-3 x=-2254 z=-2225 profile=cirque_lake nominal_floor=117 actual_support=111 nominal_water_depth=13.0 local_water_depth=19.0 passage_voxels=7\n"
        for witnesses in (unrelated + matching, matching + unrelated):
            self.assertEqual([], validate(self.good() + witnesses + counter, basin_opening=True))
        # Correct heights at an unrelated point/profile must not certify this lake.
        for bad in (matching.replace("x=-2254", "x=-2253"),
                    matching.replace("profile=cirque_lake", "profile=horn_peak")):
            self.assertTrue(validate(self.good() + bad + counter, basin_opening=True))
        conflict = matching.replace("support=111", "support=110")
        self.assertTrue(validate(self.good() + matching + conflict + counter, basin_opening=True))

    def test_legacy_opening_log_cannot_prove_identity(self):
        legacy = "GEOLAB_V3_BASIN_OPENING_OK x=-2254 z=-2225 nominal=117 support=111\n"
        legacy += "GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK owner=-3,-3 nominal_floor=117 actual_support=111 nominal_water_depth=13.0 local_water_depth=19.0 passage_voxels=7\n"
        self.assertTrue(validate(self.good() + legacy, basin_opening=True))

    def test_overdeepening_requires_all_shapes_negative_and_tp(self):
        markers = ["GEOLAB_V3_OVERDEEPENING_STATIC_OK", "GEOLAB_V3_OVERDEEPENING_COMMAND_OK",
                   "GEOLAB_V3_OVERDEEPENING_TP_OK target=overdeepened_basin",
                   "GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK", "GEOLAB_V3_OVERDEEPENING_BURIED_OK"]
        markers += ["GEOLAB_V3_OVERDEEPENING_SAMPLE kind=" + kind + " owner=0,0"
                    for kind in ("BROAD", "FLOW_ELONGATED", "ASYMMETRIC")]
        text = self.good() + "\n".join(markers)
        self.assertEqual([], validate(text, ["OVERDEEPENING"]))
        for marker in markers:
            self.assertTrue(validate(text.replace(marker, ""), ["OVERDEEPENING"]), marker)

    def test_basin_classification_requires_substrate_control_negative_and_tp(self):
        markers = ["GEOLAB_V3_BASIN_CLASSIFICATION_OK bedrock_tarns=1 wet_counterexamples=1",
                   "GEOLAB_V3_BASIN_COMMAND_OK", "GEOLAB_V3_BASIN_TP_OK target=bedrock_tarn",
                   "GEOLAB_V3_BASIN_MORPHOLOGY_SAMPLE owner=0,0 bedrock_tarn=true",
                   "GEOLAB_V3_BASIN_MORPHOLOGY_SAMPLE owner=1,0 bedrock_tarn=false"]
        text = self.good() + "\n".join(markers)
        self.assertEqual([], validate(text, basin_classification=True))
        for marker in markers:
            self.assertTrue(validate(text.replace(marker, ""), basin_classification=True), marker)

    def test_individual_server_must_save_after_own_audit(self):
        source = "GEOLAB_V3_CODE_SOURCE file:/candidate.jar\n"
        audit = "GEOLAB_V3_AUDIT_OK\n"
        save = "All dimensions are saved\n"
        self.assertEqual([], validate_server_log(source + audit + save, "scientific"))
        self.assertTrue(validate_server_log(source + save + audit, "scientific"))
        self.assertTrue(validate_server_log(audit + save, "scientific"))
        self.assertTrue(validate_server_log(source + audit + save + "GEOLAB_V3_AUDIT_FAILED", "scientific"))

    def test_other_server_cannot_provide_completion(self):
        text = "GEOLAB_CLIMATE_CODE_SOURCE file:/candidate.jar\nGEOLAB_CLIMATE_AUDIT_OK\nAll dimensions are saved\n"
        self.assertEqual([], validate_server_log(text, "climate"))
        self.assertTrue(validate_server_log(text, "scientific"))
        mixed = text + "GEOLAB_V3_CODE_SOURCE file:/candidate.jar\nGEOLAB_V3_AUDIT_OK\nAll dimensions are saved\n"
        self.assertTrue(validate_server_log(mixed, "scientific"))
        self.assertTrue(validate_server_log(mixed, "climate"))

    def test_green_gradle_cannot_hide_game_failure(self):
        self.assertTrue(validate(self.good() + "GEOLAB_V3_AUDIT_FAILED\nBUILD SUCCESSFUL"))
        self.assertTrue(validate(self.good() + "GEOLAB_CLIMATE_AUDIT_FAILED"))

    def test_missing_completion_or_save(self):
        for marker in BASE_MARKERS:
            self.assertTrue(validate(self.good().replace(marker, "")), marker)
        self.assertTrue(validate("All dimensions are saved\n" + "\n".join(BASE_MARKERS)))

    def test_peak_positive_requires_negative_and_both_tp(self):
        partial = self.good() + "GEOLAB_V3_PEAK_STATIC_OK\nGEOLAB_V3_PEAK_COMMAND_OK\n"
        partial += "GEOLAB_V3_PEAK_TP_OK target=asymmetric_horn\nGEOLAB_V3_PEAK_TP_OK target=toothed_summit\n"
        self.assertTrue(validate(partial, ["PEAK"]))
        self.assertEqual([], validate(partial + "GEOLAB_V3_PEAK_COUNTEREXAMPLE_OK\n", ["PEAK"]))
        self.assertTrue(validate(partial, ["RIDGE"]))

    def test_unknown_family_cannot_silently_pass(self):
        self.assertTrue(validate(self.good(), ["TYPO"]))

    def test_collapse_requires_both_linked_landform_targets(self):
        partial = self.good() + "GEOLAB_V3_COLLAPSE_STATIC_OK\nGEOLAB_V3_COLLAPSE_COMMAND_OK\n"
        partial += "GEOLAB_V3_COLLAPSE_TP_OK target=collapsed_shoulder\n"
        self.assertTrue(validate(partial, ["COLLAPSE"]))
        self.assertEqual([], validate(partial + "GEOLAB_V3_COLLAPSE_TP_OK target=blockfall\n", ["COLLAPSE"]))

    def test_trough_requires_observed_negative_and_tp(self):
        partial = self.good() + "GEOLAB_V3_TROUGH_STATIC_OK\nGEOLAB_V3_TROUGH_COMMAND_OK\n"
        self.assertTrue(validate(partial, ["TROUGH"]))
        partial += "GEOLAB_V3_TROUGH_TP_OK target=broad_trough\n"
        self.assertTrue(validate(partial, ["TROUGH"]))
        self.assertEqual([], validate(partial + "GEOLAB_V3_TROUGH_COUNTEREXAMPLE_OK\n", ["TROUGH"]))

    def test_relict_requires_not_just_renamed_talus_and_tp(self):
        partial = self.good() + "GEOLAB_V3_RELICT_STATIC_OK\nGEOLAB_V3_RELICT_COMMAND_OK\nGEOLAB_V3_RELICT_TP_OK target=relict_tongue\n"
        self.assertTrue(validate(partial, ["RELICT"]))
        self.assertEqual([], validate(partial + "GEOLAB_V3_RELICT_COUNTEREXAMPLE_OK\n", ["RELICT"]))

    def test_talus_requires_concentrated_and_distributed_variants(self):
        partial = self.good() + "GEOLAB_V3_TALUS_STATIC_OK\nGEOLAB_V3_TALUS_COMMAND_OK\n"
        partial += "GEOLAB_V3_TALUS_TP_OK target=debris_cone\n"
        self.assertTrue(validate(partial, ["TALUS"]))
        self.assertEqual([], validate(partial + "GEOLAB_V3_TALUS_TP_OK target=scree_apron\n", ["TALUS"]))


if __name__ == "__main__":
    unittest.main()
