# SPDX-License-Identifier: AGPL-3.0-only
"""Reconstruct V6 seasonal-lake exports using only Python 3.10+ standard libraries."""
import argparse
import csv
import math
from pathlib import Path


def read(folder, filename):
    with (folder / filename).open(encoding="utf-8") as stream:
        return list(csv.DictReader(stream))


def require(ok, message):
    if not ok:
        raise ValueError(message)


def match(actual, expected, field):
    require(math.isclose(float(actual), expected, rel_tol=1e-10, abs_tol=1e-7),
            f"{field}: got {actual}, independently calculated {expected}")


def days(mean, amplitude):
    if amplitude == 0:
        return 365.25 if mean > 0 else 0
    ratio = max(-1, min(1, mean / amplitude))
    return 365.25 * (.5 + math.asin(ratio) / math.pi)


def components(grid, y):
    # Independent scanline union, not a repetition of the Java flood traversal.
    parents = {}

    def root(point):
        while parents[point] != point:
            parents[point] = parents[parents[point]]
            point = parents[point]
        return point

    for x, z in sorted(grid, key=lambda p: (p[1], p[0])):
        if grid[x, z]["floor_y"] >= y:
            continue
        parents[x, z] = (x, z)
        for left in ((x - 1, z), (x, z - 1)):
            if left in parents:
                parents[root(left)] = root((x, z))
    result = {}
    for point in parents:
        result.setdefault(root(point), []).append(point)
    return list(result.values())


def verify(folder):
    meta = dict(line.split("=", 1) for line in (folder / "water.properties").read_text().splitlines())
    daily = 105 / 62
    match(meta["daily_mm"], daily, "July–August daily rate")
    match(meta["september_prediction_mm"], 30 * daily, "September projection")
    match(meta["september_published_mm"], 63, "September reference")
    spill = int(meta["spill_y"])
    grid = {}
    for row in read(folder, "storage.csv"):
        cell = int(row["x"]), int(row["z"])
        require(cell not in grid, f"Duplicate {cell}")
        p = grid[cell] = {k: float(v) for k, v in row.items()}
        require(p["rock_y"] <= p["floor_y"] < spill, f"Invalid material thickness at {cell}")
        match(p["original_depth_m"], spill - p["floor_y"], "nominal depth")
    low = int(min(p["floor_y"] for p in grid.values())) + 1
    entries = read(folder, "pools.csv")
    rows = {(int(r["stage_y"]), int(r["pool"])): r for r in entries}
    require(len(rows) == len(entries), "Duplicated stage and pool")
    used = {"direct": {}, "routed": {}}
    transfers = []
    for y in range(spill, low - 1, -1):
        bodies = components(grid, y)
        require(y < spill or len(bodies) == 1, "Disconnected maximum stage")
        for n, body in enumerate(bodies, 1):
            r = rows.pop((y, n))
            total = rain = loss = thaw = 0.0
            for cell in body:
                p = grid[cell]
                total += y - p["floor_y"]
                rain += p["precip_mm"] * .001
                depth = y - p["rock_y"]
                loss += 10 ** p["log10_k"] * 9810 * 365.25 * 86400 / .0015 / (1 + 20 / depth)
                thaw += days(p["sea_temp_c"] - (y + 1024) * p["lapse_c_m"], p["amplitude_c"])
            evap = thaw * daily * .001
            runoff = float(meta["runoff_m3_yr"]) if y == spill else 0
            net = rain + runoff - evap - loss
            transfer = float(r["transfer_m3_yr"])
            if transfer:
                transfers.append((transfer, net, y, set(body)))
            for field, value in [("area_m2", len(body)), ("water_m3", total), ("rain_m3_yr", rain),
                                 ("mean_thaw_days", thaw / len(body)), ("seepage_m3_yr", loss),
                                 ("runoff_m3_yr", runoff), ("evaporation_m3_yr", evap),
                                 ("net_m3_yr", net), ("routed_net_m3_yr", net + transfer)]:
                match(r[field], value, field)
            if y == spill:
                match(meta["original_water_m3"], total, "original storage")
                match(meta["full_net_m3_yr"], net, "full net")
                match(meta["original_net_m3_yr"], net + evap - float(meta["original_evaporation_m3_yr"]), "old net")
                if thaw:
                    match(meta["break_even_mm_day"], 1000 * (rain + runoff - loss) / thaw, "break-even rate")
                else:
                    require(meta["break_even_mm_day"] == "NaN", "Threshold in permanent frost")
            for case, balance in (("direct", net), ("routed", net + transfer)):
                chosen = balance >= -1e-7 and not any(point in used[case] for point in body)
                require(r[case + "_selected"] == str(chosen).lower(), f"Wrong selection in {case} at {y}")
                if chosen:
                    used[case].update({point: y for point in body})
    require(not rows, "Unmatched stage")
    for case, levels in used.items():
        volume = 0
        for cell, p in grid.items():
            depth = levels.get(cell, p["floor_y"]) - p["floor_y"]
            match(p[case + "_depth_m"], depth, f"{case} depth at {cell}")
            volume += depth
        match(meta[case + "_m3"], volume, case)
    if transfers:
        require(len(transfers) == 2, "Expected one sender and one receiver")
        (sent, surplus, source_y, source), (received, net, target_y, target) = sorted(transfers)
        match(sent + received, 0, "internal transfer residual")
        match(received, surplus, "source overdraw")
        match(meta["minimum_delivery_fraction"], -net / surplus, "delivery fraction")
        require(target_y <= source_y == spill - 1 and net < 0 <= net + received, "Invalid spill head or supply")
        route = read(folder, "saddle.csv")
        path = [(int(r["x"]), int(r["z"])) for r in route]
        require(path[0] in source and path[-1] in target and len(path) >= 3, "Mismatched endpoints")
        require(grid[path[1]]["floor_y"] == source_y, "Not on saddle")
        head = source_y
        for i, point in enumerate(path):
            match(route[i]["floor_y"], grid[point]["floor_y"], "saddle elevation")
            if i:
                require(math.dist(path[i-1], point) == 1 and grid[point]["floor_y"] <= head, "Unproven spill")
                head = grid[point]["floor_y"]
    else:
        require(not (folder / "saddle.csv").exists(), "Stale path")
    print("V6_WATER_CSV_OK", folder.name, len(grid), "columns", len(entries), "pools across stages",
          meta["original_water_m3"], meta["direct_m3"], meta["routed_m3"], "m3")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("sites", nargs="+", type=Path)
    for site in parser.parse_args().sites:
        verify(site)
