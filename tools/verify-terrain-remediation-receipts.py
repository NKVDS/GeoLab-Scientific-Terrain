"""Compare complete serialized publication facts, excluding measured execution statistics."""
import json
from pathlib import Path
import sys

ignored = {"memo_enabled", "memo_peak_weight_bytes", "prepare_ms", "total_ms"}
receipts = [json.loads(Path(name).read_text(encoding="utf-8")) for name in sys.argv[1:]]
if len(receipts) < 2:
    raise SystemExit("Provide at least two publication receipts")
reference = {k: v for k, v in receipts[0].items() if k not in ignored}
for receipt in receipts[1:]:
    actual = {k: v for k, v in receipt.items() if k not in ignored}
    if actual != reference:
        changed = sorted(k for k in reference.keys() | actual.keys() if reference.get(k) != actual.get(k))
        raise SystemExit("Publication facts differ: " + ", ".join(changed))
print(json.dumps({"publication_receipts_equal": True, "runs": len(receipts),
                  "compared_fields": sorted(reference), "not_a_gameplay_test": True}))
