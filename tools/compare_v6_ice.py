# SPDX-License-Identifier: AGPL-3.0-only
"""Estimate an area-conditioned reference with all eight small ice bodies in Fischer & Kuhn (2013), Table 3.

The reference is independent of model generation. The reported maximum is from a different
epoch and is excluded. This is a comparison of scales, not an error against paired glaciers.
"""
import argparse
import csv
import math
import statistics
from pathlib import Path

from verify_v6_ice import verify

EXPONENT = 1.375 - 1  # Bahr, Meier and Peckham (1997), volume divided by area.
REFERENCE = Path(__file__).resolve().parents[1] / "docs/v6/data/austria-small-ice.csv"


def coefficient(samples):
    return statistics.median(h / (a ** EXPONENT) for a, h in samples)


def reference(path):
    with path.open(encoding="utf-8") as src:
        readings = list(csv.DictReader(src))
    pairs = [(float(r["inventory_km2"]), float(r["mean_m"])) for r in readings]
    if (len(pairs) != 8 or len(set(r["glacier"] for r in readings)) != 8
            or not all(0 < a < .5 and math.isfinite(h) and h > 0 for a, h in pairs)):
        raise ValueError("Expected eight different small glaciers")
    values = []
    for i, (a, h) in enumerate(pairs):
        fitted = coefficient(pairs[:i] + pairs[i+1:])
        estimate = fitted * a ** EXPONENT
        values.append(abs(estimate-h))
        print(f'held_out={readings[i]["glacier"]} estimate_m={estimate:.3f} reported_m={h:g} delta_m={estimate-h:+.3f}')
    factor = coefficient(pairs)
    print(f'coefficient_m={factor:.4f} exponent={EXPONENT:.3f} '
          f'loo_median_abs_m={statistics.median(values):.3f} loo_mean_abs_m={statistics.mean(values):.3f} '
          f'loo_max_abs_m={max(values):.3f}')
    return factor, min(a for a, h in pairs), max(a for a, h in pairs)


def compare(directory, fit):
    verify(directory)
    info = dict(s.split("=", 1) for s in (directory/"ice.properties").read_text().splitlines())
    area = int(info["area_m2"]) / 1e6
    thickness = float(info["mean_m"])
    factor, small, large = fit
    label = f'format={info["format"]} seed={info["seed"]} area_km2={area:.6f} mean_m={thickness:.3f}'
    if not small <= area <= large:
        print(label, "outside_reference_range")
    else:
        scale = factor * area ** EXPONENT
        print(label, f'reference_m={scale:.3f} delta_m={thickness-scale:+.3f}')


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reference", type=Path, default=REFERENCE)
    parser.add_argument("sites", type=Path, nargs="*")
    args = parser.parse_args()
    fit = reference(args.reference)
    for site in args.sites:
        compare(site, fit)
