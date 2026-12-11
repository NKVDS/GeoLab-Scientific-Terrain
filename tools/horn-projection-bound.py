"""Bound the relief remaining after arbitrary nonnegative bilinear incision."""
import csv
from collections import defaultdict
from pathlib import Path
import sys

sys.path.insert(0, str(Path("build/horn-analysis-python").resolve()))
import numpy as np
from scipy.optimize import linprog


def envelope(coords, heights):
    knots = {}
    rows = []
    for x, z in coords:
        gx, tx = divmod(x, 4)
        gz, tz = divmod(z, 4)
        row = {}
        for a, wx in enumerate((4-tx, tx)):
            for b, wz in enumerate((4-tz, tz)):
                if wx*wz:
                    key = (gx+a, gz+b)
                    row[knots.setdefault(key, len(knots))] = wx*wz/16
        rows.append(row)
    weights = np.zeros((len(rows), len(knots)))
    for i, row in enumerate(rows):
        for j, w in row.items():
            weights[i, j] = w
    h = np.asarray(heights) - min(heights)
    # A uniform shift of all nodal cuts is free, so use 0 as the lower
    # residual datum. Rebase the fitted cuts to nonnegative after solving.
    matrix = np.block([[-weights, -np.ones((len(h), 1))],
                       [weights, np.zeros((len(h), 1))]])
    obj = np.r_[np.zeros(len(knots)), 1.]
    result = linprog(obj, A_ub=matrix, b_ub=np.r_[-h, h],
                     bounds=[(None, None)]*len(knots)+[(0, None)], method="highs")
    if not result.success:
        raise RuntimeError(result.message)
    cuts = result.x[:-1] - min(result.x[:-1])
    if abs(np.ptp(h-weights@cuts)-result.fun) > 1e-6:
        raise ValueError("feasible incision disagrees with optimizer")
    # Continuous one-metre relief is sufficient (not necessary) for the
    # integer-rounding test. Minimize the deepest nodal incision needed.
    ones = np.ones((len(h), 1))
    zeros = np.zeros_like(ones)
    m = len(knots)
    capped = np.block([[-weights, -ones, zeros], [weights, ones, zeros],
                       [np.eye(m), np.zeros((m, 1)), -np.ones((m, 1))]])
    constrained = linprog(np.r_[np.zeros(m+1), 1.], A_ub=capped,
                          b_ub=np.r_[1-h, h, np.zeros(m)],
                          bounds=[(0, None)]*m+[(None, None), (0, None)], method="highs")
    if not constrained.success and constrained.status != 2:
        raise RuntimeError(constrained.message)
    return result.fun, constrained.fun if constrained.success else None


if __name__ == "__main__":
    line = [(x, 0) for x in range(-4, 1)]
    width, incision = envelope(line, [0, 1, 2, 3, 4])
    assert width < 1e-7 and abs(incision-3) < 1e-7
    width, incision = envelope(line, [0, 0, 4, 0, 0])
    assert abs(width-4) < 1e-7 and incision is None
    groups = defaultdict(list)
    with Path("build/horn-projection-samples.csv").open() as source:
        for row in csv.DictReader(source):
            groups[int(row["seed"])].append((int(row["x"])+int(row["dx"]),
                                             int(row["z"])+int(row["dz"]), float(row["inherited_y"])))
    for seed, rows in groups.items():
        assert len(rows) == len({r[:2] for r in rows}) == 197
        width, incision = envelope([r[:2] for r in rows], [r[2] for r in rows])
        depth = "infeasible" if incision is None else f"{incision:.6f}"
        print(f"seed={seed} minimum_continuous_range_m={width:.6f} rules_out_one_block={width>2+1e-6} "
              f"min_peak_cut_for_1m_continuous={depth}")
