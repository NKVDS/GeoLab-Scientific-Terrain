import hashlib
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import collect_v5_runtime_evidence as collector
from collect_v5_runtime_evidence import collect, MAX_METADATA_BYTES


class RuntimeEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)

    def jar(self, name, version="0.3.8-playtest.40"):
        path = self.root / "mods" / name
        path.parent.mkdir(exist_ok=True)
        with zipfile.ZipFile(path, "w") as archive:
            archive.writestr("META-INF/neoforge.mods.toml",
                            f'[[mods]]\nmodId="geolab"\nversion="{version}"\ndisplayName="GeoLab"\n')
        return path

    def test_missing_inputs_are_explicit_and_never_a_fix_claim(self):
        report = collect(self.root)
        self.assertEqual("missing", report["package_identity_status"])
        self.assertEqual([], report["packages"])
        self.assertIsNone(report["latest_log"])
        self.assertIsNone(report["newest_crash_report"])
        self.assertFalse(report["same_launch_package_verified"])
        self.assertFalse(report["crash_cause_verified"])
        self.assertFalse(report["fix_verified"])

    def test_multiple_packages_hashes_and_metadata_are_kept_separate(self):
        old = self.jar("geolab-old.jar", "old")
        self.jar("GeoLab-current.JAR")
        # Unrelated jars and save files are outside the collector's scope.
        (old.parent / "sodium.jar").write_bytes(b"not read as GeoLab")
        report = collect(self.root)
        self.assertEqual("multiple_candidates", report["package_identity_status"])
        self.assertEqual(2, len(report["packages"]))
        observed = next(item for item in report["packages"] if item["file"] == old.name)
        self.assertEqual(hashlib.sha256(old.read_bytes()).hexdigest().upper(), observed["sha256"])
        self.assertEqual("old", observed["metadata"]["geolab"][0]["version"])
        self.assertTrue(observed["stable_during_collection"])

    def test_newest_crash_is_by_observed_timestamp_and_old_log_is_not_current_proof(self):
        jar = self.jar("geolab.jar")
        crashes = self.root / "crash-reports"
        crashes.mkdir()
        old = crashes / "crash-z.txt"
        new = crashes / "crash-a.txt"
        old.write_text("old crash")
        new.write_text("new crash")
        logs = self.root / "logs"
        logs.mkdir()
        latest = logs / "latest.log"
        latest.write_text("normal exit")
        for path, stamp in ((old, 100), (new, 200), (latest, 250), (jar, 300)):
            os.utime(path, (stamp, stamp))
        report = collect(self.root)
        self.assertEqual(2, report["crash_report_count"])
        self.assertEqual(new.name, report["newest_crash_report"]["file"])
        self.assertTrue(report["newest_crash_report"]["predates_current_package_files"])
        self.assertTrue(report["latest_log"]["predates_current_package_files"])

    def test_bounded_tail_crash_header_and_secret_argument_redaction(self):
        logs = self.root / "logs"
        logs.mkdir()
        (logs / "latest.log").write_bytes(b"not retained\n" * 1000
                                          + b"--accessToken secret-value\nAuthorization: Bearer secret-bearer\nEND")
        crashes = self.root / "crash-reports"
        crashes.mkdir()
        (crashes / "new.txt").write_bytes(b"CRASH HEADER\n" + b"stack\n" * 1000 + b"FINAL STACK")
        report = collect(self.root, 1024)
        for observation in (report["latest_log"], report["newest_crash_report"]):
            self.assertEqual(1024, observation["excerpt_source_bytes"])
            self.assertTrue(observation["truncated"])
        tail = report["latest_log"]["excerpt_tail"]
        self.assertTrue(tail.endswith("END"))
        self.assertNotIn("secret-value", tail)
        self.assertNotIn("secret-bearer", tail)
        self.assertIn("CRASH HEADER", report["newest_crash_report"]["excerpt_head"])
        self.assertTrue(report["newest_crash_report"]["excerpt_tail"].endswith("FINAL STACK"))

    def test_malformed_jar_still_has_exact_hash_and_explicit_metadata_failure(self):
        mods = self.root / "mods"
        mods.mkdir()
        raw = b"broken zip data"
        (mods / "geolab-broken.jar").write_bytes(raw)
        observation = collect(self.root)["packages"][0]
        self.assertEqual(hashlib.sha256(raw).hexdigest().upper(), observation["sha256"])
        self.assertEqual("unreadable", observation["metadata"]["status"])

    def test_replaced_package_does_not_mix_hash_and_metadata_or_claim_stability(self):
        path = self.jar("geolab.jar", "observed-old")
        original_hash = hashlib.sha256(path.read_bytes()).hexdigest().upper()
        replacement = self.root / "replacement.jar"
        replacement.write_bytes(b"replaced after hashing")
        hash_snapshot = collector._hash

        def replace_after_hash(stream, length):
            result = hash_snapshot(stream, length)
            replacement.replace(path)
            return result

        with patch.object(collector, "_hash", side_effect=replace_after_hash):
            observation = collect(self.root)["packages"][0]
        self.assertEqual(original_hash, observation["sha256"])
        self.assertEqual("observed-old", observation["metadata"]["geolab"][0]["version"])
        self.assertFalse(observation["stable_during_collection"])

    def test_oversized_metadata_is_not_decompressed(self):
        path = self.jar("geolab.jar")
        with zipfile.ZipFile(path, "w", compression=zipfile.ZIP_DEFLATED) as archive:
            archive.writestr("META-INF/neoforge.mods.toml", b"x" * (MAX_METADATA_BYTES + 1))
        self.assertEqual("metadata_size_limit", collect(self.root)["packages"][0]["metadata"]["status"])

    def test_invalid_directory_and_budget_refuse(self):
        with self.assertRaises(ValueError):
            collect(self.root / "absent")
        with self.assertRaises(ValueError):
            collect(self.root, 1)


if __name__ == "__main__":
    unittest.main()
