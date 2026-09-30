"""Tests the inventory tool, not Minecraft height support."""
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

from audit_tall_world_consumers import RULES, audit, source_matches


class ConsumerInventoryTest(unittest.TestCase):
    def test_rules_have_unique_ids(self):
        self.assertEqual(len(RULES), len({rule[0] for rule in RULES}))

    def test_line_evidence_preserves_source_line_number(self):
        evidence = source_matches("// preamble\n\n pos.asLong();\n", r"pos\.asLong\(\)")
        self.assertEqual(evidence, [{"line": 3, "source": "pos.asLong();"}])

    def test_missing_evidence_stays_pending_not_passed(self):
        with tempfile.TemporaryDirectory() as tmp:
            jar = Path(tmp) / "fixture.jar"
            with ZipFile(jar, "w") as archive:
                archive.writestr("Empty.java", "class Empty {}")
            result = audit(jar)
        self.assertEqual(result['engine_admission'], 'H1B_ENGINE_ADAPTER_PENDING')
        self.assertTrue(all(f['status'] == 'SOURCE_DRIFT_REVIEW_REQUIRED' for f in result['findings']))

    def test_section_longs_are_not_certified_as_block_failures(self):
        with tempfile.TemporaryDirectory() as tmp:
            jar = Path(tmp) / "fixture.jar"
            with ZipFile(jar, "w") as archive:
                archive.writestr("Keys.java", "SectionPos.asLong(0, 383, 0);\npos.asLong();\n")
            result = audit(jar)
        first, second = result['candidates']
        self.assertIn('explicit_section_key', first['labels'])
        self.assertNotIn('explicit_block_key', first['labels'])
        self.assertEqual(second['labels'], ['unresolved_instance_long'])
        self.assertTrue(all(c['review'] == 'NOT_CERTIFIED' for c in result['candidates']))


if __name__ == "__main__":
    unittest.main()
