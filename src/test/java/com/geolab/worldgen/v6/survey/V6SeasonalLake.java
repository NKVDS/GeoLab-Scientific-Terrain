// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Integer storage levels on a checked tarn. Keep the original bed, silt and hydraulic
 * properties. No change to world identity, saved columns or the native generator.
 */
final class V6SeasonalLake {
    // Hood, Roy & Hayashi (2006), doi:10.1029/2006GL026611, Table 1. Priestley–Taylor
    // estimates for two complete summer months. September is withheld from the fit.
    static final double DAILY_MM = (62.0 + 43.0) / (31 + 31);
    static final double SEPTEMBER_MM = 63;
    private static final int[][] D4 = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    record Point(int x, int z) {
        Point offset(int[] d) { return new Point(x + d[0], z + d[1]); }
    }

    record Patch(Point point, int rock, int floor, double logK, PlanetaryClimateSample climate) {}

    record Pool(int y, int number, List<Point> cells, int volume, double days, double rain,
                double runoff, double evap, double seep) {
        int area() { return cells.size(); }
        double net() { return rain + runoff - evap - seep; }
        double breakEvenMmPerDay() {
            // No daily evaporation rate can affect a stage with zero thaw days.
            return days == 0 ? Double.NaN : (rain + runoff - seep) * 1000 / (area() * days);
        }
    }

    record Transfer(Pool source, Pool target, List<Point> path) {
        double requiredFraction() { return Math.max(0, -target.net()) / source.net(); }
    }

    record Scenario(List<Pool> pools, Map<Point, Pool> water) {
        int depth(Patch p) {
            var pool = water.get(p.point());
            return pool == null ? 0 : pool.y() - p.floor();
        }
        int volume() { return pools.stream().mapToInt(Pool::volume).sum(); }
    }

    record Study(List<Patch> bed, List<List<Pool>> layers, Scenario direct, Scenario routed,
                 Transfer transfer, double dailyMm) {
        Pool full() { return layers.getLast().getFirst(); }
    }

    private V6SeasonalLake() {}

    /** Days above zero for a sinusoidal year. A proxy for thaw, without ice energy or thermal lag. */
    static double thawDays(double mean, double amplitude) {
        if (!Double.isFinite(mean) || !Double.isFinite(amplitude) || amplitude < 0) {
            throw new IllegalArgumentException("Invalid annual temperature cycle");
        }
        if (mean + amplitude <= 0) return 0;
        if (mean - amplitude >= 0) return 365.25;
        return 365.25 * Math.acos(-mean / amplitude) / Math.PI;
    }

    static Study evaluate(V6TerrainSurvey survey, double dailyMm) {
        if (survey.basin == null || !survey.basin.report().wet()) {
            throw new IllegalArgumentException("A format 8 standing tarn with a proven outlet is required");
        }
        var r = survey.basin.report();
        var patches = new ArrayList<Patch>();
        int radius = (int) Math.ceil(r.site().lengthM());
        for (int z = r.site().z() - radius; z <= r.site().z() + radius; z++) {
            for (int x = r.site().x() - radius; x <= r.site().x() + radius; x++) {
                if (!survey.basin.wetAt(x, z)) continue;
                if (!survey.contains(x, z)) throw new IllegalArgumentException("Survey the basin centre");
                var c = survey.at(x, z);
                if (!c.column().hasStandingWater() || c.top() != r.spillY()
                        || c.floor() != c.rock() + survey.basin.siltAt(x, z)) {
                    throw new IllegalStateException("Measured water or silt differs from the basin");
                }
                patches.add(new Patch(new Point(x, z), c.rock(), c.floor(), c.logK(), survey.climateAt(x, z)));
            }
        }
        var result = solve(patches, r.spillY(), r.budget().runoff(), dailyMm);
        var full = result.full();
        if (full.volume() != r.waterM3() || full.area() != r.footprintM2()
                || Math.abs(full.seep() - r.budget().seepage()) > 1e-6
                || Math.abs(full.rain() - r.budget().precipitation()) > 1e-6) {
            throw new IllegalStateException("Failed to reconstruct spill-level measurements");
        }
        return result;
    }

    static Study solve(List<Patch> patches, int spill, double runoff, double dailyMm) {
        if (!Double.isFinite(dailyMm) || dailyMm < 0 || !Double.isFinite(runoff) || runoff < 0) {
            throw new IllegalArgumentException("Invalid water forcing");
        }
        var bed = new LinkedHashMap<Point, Patch>();
        int first = spill;
        for (var p : patches) {
            if (p.floor() >= spill || p.rock() > p.floor() || bed.put(p.point(), p) != null) {
                throw new IllegalArgumentException("Invalid or repeated bed cell");
            }
            first = Math.min(first, p.floor() + 1);
        }
        var layers = new ArrayList<List<Pool>>();
        for (int y = first; y <= spill; y++) {
            var pools = new ArrayList<Pool>();
            var pending = new HashSet<Point>();
            for (var p : patches) if (p.floor() < y) pending.add(p.point());
            for (var origin : patches) {
                if (!pending.remove(origin.point())) continue;
                var cells = new ArrayList<Point>();
                cells.add(origin.point());
                for (int i = 0; i < cells.size(); i++) {
                    for (var d : D4) {
                        Point next = cells.get(i).offset(d);
                        if (pending.remove(next)) cells.add(next);
                    }
                }
                // At full stage the existing drainage proof applies. Below it, a donor
                // outside the water footprint has no proven route to an individual pool.
                pools.add(account(bed, y, pools.size() + 1, cells, y == spill ? runoff : 0, dailyMm));
            }
            layers.add(List.copyOf(pools));
        }
        if (layers.getLast().size() != 1) throw new IllegalArgumentException("Disconnected spill surface");
        var direct = select(layers, null);
        var transfer = findTransfer(bed, layers);
        return new Study(List.copyOf(patches), List.copyOf(layers), direct,
                transfer == null ? direct : select(layers, transfer), transfer, dailyMm);
    }

    private static Pool account(Map<Point, Patch> bed, int y, int number, List<Point> cells,
                                double runoff, double dailyMm) {
        int volume = 0;
        double rain = 0, loss = 0, daySum = 0;
        for (var point : cells) {
            var p = bed.get(point);
            volume += y - p.floor();
            var c = p.climate();
            rain += c.annualPrecipMm() / 1000;
            double mean = c.meanSeaLevelTempC() - V6TerrainSurvey.elevation(y) * c.lapseRateCPerM();
            daySum += thawDays(mean, c.seasonalAmpC());
            // Saturated silt receives no sealing credit, as in the original budget.
            double head = y - p.rock();
            loss += Math.pow(10, p.logK()) * (1000 * 9.81 / 0.0015) * 31_557_600.0 * head / (20 + head);
        }
        return new Pool(y, number, List.copyOf(cells), volume, daySum / cells.size(), rain, runoff,
                dailyMm / 1000 * daySum, loss);
    }

    /** Take the highest supported whole metre per connected branch. All lower components
     * are subsets of a single component above, so one occupied cell excludes the whole subset. */
    private static Scenario select(List<List<Pool>> layers, Transfer transfer) {
        var selected = new ArrayList<Pool>();
        var water = new HashMap<Point, Pool>();
        for (var layer : layers.reversed()) {
            for (var pool : layer) {
                if (water.containsKey(pool.cells().getFirst())) continue;
                double received = transfer != null && pool == transfer.target() ? transfer.source().net() : 0;
                if (pool.net() + received < 0) continue;
                selected.add(pool);
                for (var cell : pool.cells()) water.put(cell, pool);
            }
        }
        return new Scenario(List.copyOf(selected), Map.copyOf(water));
    }

    /**
     * End member for a single split one metre below the external outlet. Only the net
     * surplus of a sibling filled to the internal saddle may be transferred. No sharing
     * across ambiguous multi-way splits and no reuse at a second receiver.
     */
    private static Transfer findTransfer(Map<Point, Patch> bed, List<List<Pool>> layers) {
        if (layers.size() < 2 || layers.getLast().getFirst().net() >= 0) return null;
        int split = layers.size() - 2;
        var pair = layers.get(split);
        if (pair.size() != 2) return null;
        Pool a = pair.getFirst(), b = pair.getLast();
        Pool source = a.net() > b.net() ? a : b;
        Pool receiver = source == a ? b : a;
        if (source.net() <= 0 || receiver.net() >= 0) return null;
        var branch = new HashSet<>(receiver.cells());
        for (int i = split; i >= 0; i--) {
            Pool target = null;
            for (var p : layers.get(i)) {
                if (!branch.contains(p.cells().getFirst())) continue;
                if (target != null) return null;
                target = p;
            }
            if (target == null || target.net() >= 0) return null;
            if (source.net() + target.net() < 0) continue;
            var path = saddlePath(bed, source, branch, target);
            if (!path.isEmpty()) return new Transfer(source, target, path);
        }
        return null;
    }

    /** Start on the donor shore, cross natural saddle cells at the same level,
     * then follow a face-connected, nonascending path into the receiving pool. */
    private static List<Point> saddlePath(Map<Point, Patch> bed, Pool source, java.util.Set<Point> branch, Pool target) {
        var todo = new ArrayDeque<Point>();
        var parent = new HashMap<Point, Point>();
        for (var shore : source.cells()) {
            for (var d : D4) {
                var p = shore.offset(d);
                if (bed.containsKey(p) && bed.get(p).floor() == source.y() && !parent.containsKey(p)) {
                    parent.put(p, shore);
                    todo.add(p);
                }
            }
        }
        while (!todo.isEmpty()) {
            var p = todo.removeFirst();
            int height = bed.get(p).floor();
            if (height < target.y()) {
                var path = new ArrayList<Point>();
                for (Point step = p; step != null; step = parent.get(step)) path.add(step);
                return List.copyOf(path.reversed());
            }
            for (var d : D4) {
                var next = p.offset(d);
                if (parent.containsKey(next) || !bed.containsKey(next)) continue;
                int h = bed.get(next).floor();
                if (h > height || (h < source.y() && !branch.contains(next))) continue;
                parent.put(next, p);
                todo.add(next);
            }
        }
        return List.of();
    }
}
