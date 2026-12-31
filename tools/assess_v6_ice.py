# SPDX-License-Identifier: AGPL-3.0-only
"""Report an area-conditioned envelope for complete ice bodies. Python 3.10+, no packages."""
import argparse
import csv
from math import isfinite
from pathlib import Path
from statistics import median

from compare_v6_ice import EXPONENT, REFERENCE, coefficient
from verify_v6_ice import require, verify


def envelope(path):
    with path.open(encoding="utf-8") as stream:
        data = list(csv.DictReader(stream))
    require(len(data) == len({r["glacier"] for r in data}) == 8, "Incomplete reference")
    samples = []
    for r in data:
        a, da, h, dh = (float(r[k]) for k in ("inventory_km2", "area_uncertainty_km2",
                                                "mean_m", "mean_uncertainty_m"))
        require(all(map(isfinite, (a, da, h, dh))) and 0 <= da < a < .5 and 0 <= dh < h,
                "Invalid reference or uncertainty")
        samples.append((a, da, h, dh))
    # h / a^p increases with h, decreases with a. Median preserves order
    # coordinate by coordinate, even if the order of the glaciers changes.
    factors = [coefficient([(a-s*da, h+s*dh) for a, da, h, dh in samples]) for s in (-1, 0, 1)]
    leave_one = []
    for i, (a, _, h, _) in enumerate(samples):
        others = [(x, y) for j, (x, _, y, _) in enumerate(samples) if i != j]
        leave_one.append(abs(h-coefficient(others)*a**EXPONENT))
    low, centre, high = factors
    print(f"coefficient_min={low:.4f} central={centre:.4f} max={high:.4f} median_loo_abs_m={median(leave_one):.3f}")
    return factors, min(t[0] for t in samples), max(t[0] for t in samples)


def measure(site, fit):
    verify(site)
    info = dict(s.split("=", 1) for s in (site/"ice.properties").read_text().splitlines())
    area = int(info["area_m2"])/1e6
    mean = float(info["mean_m"])
    fields = [info[k] for k in ("seed", "format", "thermal", "latitude", "moisture", "season", "skeleton", "x", "z",
                                "area_m2", "volume_m3", "max_m")] + [f"{mean:.3f}"]
    factors, small, large = fit
    if not small <= area <= large:
        return [*fields, "", "", "", "", "outside_area_range"]
    lower, central, upper = (c*area**EXPONENT for c in factors)
    relation = "above" if mean > upper else "below" if mean < lower else "inside"
    return [*fields, f"{lower:.3f}", f"{central:.3f}", f"{upper:.3f}", f"{mean-central:+.3f}", relation]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("sites", nargs="+", type=Path)
    parser.add_argument("--reference", type=Path, default=REFERENCE)
    args = parser.parse_args()
    fit = envelope(args.reference)
    rows = [measure(site, fit) for site in args.sites]
    require(len({tuple(row[:9]) for row in rows}) == len(rows), "Duplicate survey origin")
    with args.output.open("x", newline="", encoding="utf-8") as output:
        writer = csv.writer(output, lineterminator="\n")
        writer.writerow(("seed", "format", "thermal", "latitude", "moisture", "season", "skeleton", "x", "z",
                         "area_m2", "volume_m3", "max_m", "mean_m", "low_m", "reference_m", "high_m", "delta_m", "result"))
        writer.writerows(rows)
    print("V6_ICE_ENVELOPE_OK", len(rows), "bodies. Endpoint sensitivity only, no probability coverage.")


if __name__ == "__main__":
    main()
