import json
from pathlib import Path
import tempfile
import unittest
import warnings
import zipfile
from verify_candidate_jar import PROFILES, REQUIRED, verify


class CandidateJarTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.classes = self.root / "classes"
        self.classes.mkdir()
        self.jar = self.root / "candidate.jar"
        # Deliberately synthetic byte fixtures. This checker proves byte identity,
        # not that a class is executable or the game can start.
        self.entries = {name: b"{}" for name in REQUIRED}
        self.entries["META-INF/neoforge.mods.toml"] = b'[[mods]]\nmodId="geolab"\nversion="test-version"\n'
        for name in REQUIRED:
            if name.endswith(".class"):
                path = self.classes / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(b"synthetic-class-" + name.encode())
                self.entries[name] = path.read_bytes()
        for profile in PROFILES:
            self.entries[f"data/geolab/worldgen/noise_settings/v3/{profile}.json"] = json.dumps(
                {"noise_router": {"final_density": {"generation_revision": 3}}}).encode()

    def write(self, duplicate=False):
        with zipfile.ZipFile(self.jar, "w") as archive:
            for name, content in self.entries.items():
                archive.writestr(name, content)
            if duplicate:
                with warnings.catch_warnings():
                    warnings.simplefilter("ignore", UserWarning)
                    archive.writestr("geolab.mixins.json", b"{}")

    def check(self):
        return verify(self.jar, self.classes, "test-version")

    def test_good_is_explicitly_not_release_or_runtime_proof(self):
        self.write()
        result = self.check()
        self.assertFalse(result["release_approved"])
        self.assertFalse(result["runtime_verified"])
        self.assertEqual(3, result["classes"])
        self.assertEqual(64, len(result["sha256"]))

    def test_stale_class(self):
        self.write()
        next(self.classes.rglob("*.class")).write_bytes(b"new-build")
        with self.assertRaisesRegex(ValueError, "Stale/different"):
            self.check()

    def test_rejects_qa_bypass_even_if_compiled_class_set_matches(self):
        name = "com/geolab/qa/tall/TallWorldQaPermit.class"
        path = self.classes / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(b"synthetic-qa-bypass")
        self.entries[name] = path.read_bytes()
        self.write()
        with self.assertRaisesRegex(ValueError, "QA-only admission bypass"):
            self.check()

    def test_rejects_qa_mixin_configuration(self):
        self.entries["geolab-tall-qa.mixins.json"] = b"{}"
        self.write()
        with self.assertRaisesRegex(ValueError, "QA-only admission bypass"):
            self.check()

    def test_extra_or_missing_archive_class(self):
        for extra in (True, False):
            with self.subTest(extra=extra):
                if extra:
                    self.entries["com/geolab/Stale.class"] = b"old"
                else:
                    self.entries.pop("com/geolab/Stale.class", None)
                    path = self.classes / "com/geolab/Missing.class"
                    path.write_bytes(b"new")
                self.write()
                with self.assertRaisesRegex(ValueError, "class sets differ"):
                    self.check()

    def test_duplicate_entries(self):
        self.write(duplicate=True)
        with self.assertRaisesRegex(ValueError, "Duplicate"):
            self.check()

    def test_wrong_version(self):
        self.write()
        with self.assertRaisesRegex(ValueError, "identity/version"):
            verify(self.jar, self.classes, "other")

    def test_missing_core(self):
        self.entries.pop("geolab.mixins.json")
        self.write()
        with self.assertRaisesRegex(ValueError, "Missing core"):
            self.check()

    def test_invalid_json(self):
        self.entries["geolab.mixins.json"] = b"not json"
        self.write()
        with self.assertRaises(json.JSONDecodeError):
            self.check()

    def test_wrong_profile_revision(self):
        name = "data/geolab/worldgen/noise_settings/v3/u_valley.json"
        self.entries[name] = self.entries[name].replace(b": 3", b": 2")
        self.write()
        with self.assertRaisesRegex(ValueError, "generation revision"):
            self.check()

    def test_missing_profile(self):
        self.entries.pop("data/geolab/worldgen/noise_settings/v3/u_valley.json")
        self.write()
        with self.assertRaisesRegex(ValueError, "profile resource set"):
            self.check()

    def test_bundled_game_classes(self):
        self.entries["net/minecraft/Fake.class"] = b"wrong"
        self.write()
        with self.assertRaisesRegex(ValueError, "Bundled"):
            self.check()

    def test_missing_compiled_output(self):
        self.write()
        with self.assertRaisesRegex(ValueError, "directory missing"):
            verify(self.jar, self.root / "absent", "test-version")


if __name__ == "__main__":
    unittest.main()
