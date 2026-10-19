package com.geolab.worldgen.v3;

import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.SplittableRandom;
import static com.geolab.worldgen.v3.StaticBasinSolver.*;

/** Full result/quantization comparison; timing is solver-local, never chunk acceptance. */
public final class BasinGeometryReuseTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        var rows = new ArrayList<Object>();
        for (int size : new int[]{5, 17, 65}) for (int shape = 0; shape < 4; shape++) {
            var grid = fixture(size, shape);
            int seed = grid.index(size / 2, size / 2);
            var prepared = prepareGeometry(grid, seed);
            for (var budget : budgets(grid.bed(seed))) {
                compare(grid, solve(grid, seed, grid.boundaryCells(), budget), prepared.solve(grid.boundaryCells(), budget));
                compare(grid, solve(grid, seed, new BitSet(), budget), prepared.solve(new BitSet(), budget));
            }
            var row = new LinkedHashMap<String, Object>();
            row.put("size", size); row.put("shape", shape);
            row.put("retained_geometry_array_bytes", prepared.retainedArrayBytes());
            var fresh = new ArrayList<Double>(); var reused = new ArrayList<Double>();
            for (int repetition = 0; repetition < 4; repetition++) {
                if (repetition % 2 == 0) { fresh.add(time(grid, seed, false)); reused.add(time(grid, seed, true)); }
                else { reused.add(time(grid, seed, true)); fresh.add(time(grid, seed, false)); }
            }
            row.put("eight_fresh_solves_ms", fresh); row.put("one_geometry_eight_budgets_ms", reused);
            row.put("fresh_geometry_preparations", 8); row.put("reused_geometry_preparations", 1);
            rows.add(row);
        }
        var random = new SplittableRandom(0x5245555345424544L);
        for (int sample = 0; sample < 150; sample++) {
            double[] bed = new double[81];
            for (int i = 0; i < bed.length; i++) bed[i] = random.nextInt(20) + random.nextDouble();
            var grid = new Grid(9, 9, -129, -513, 1, bed);
            var geometry = prepareGeometry(grid, 40);
            for (var budget : budgets(bed[40]))
                compare(grid, solve(grid, 40, grid.boundaryCells(), budget), geometry.solve(grid.boundaryCells(), budget));
            Arrays.fill(bed, -999);
            compare(grid, solve(grid, 40, grid.boundaryCells(), budgets(grid.bed(40)).getFirst()),
                    geometry.solve(grid.boundaryCells(), budgets(grid.bed(40)).getFirst()));
        }
        var grid = fixture(5, 0);
        var geometry = prepareGeometry(grid, 12);
        var invalid = new BitSet(); invalid.set(12);
        reject(() -> geometry.solve(invalid, new WaterBudget(1, 0, 0)));
        reject(() -> prepareGeometry(grid, 0));
        reject(() -> new Grid(5, 5, 0, 0, 1, nonfinite()));
        String run = args.length == 0 ? "current" : args[0];
        if (!run.matches("[a-zA-Z0-9_-]+")) throw new IllegalArgumentException("Invalid run identity");
        var record = new LinkedHashMap<String, Object>();
        record.put("recorded_at", java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).toString());
        record.put("checks", checks); record.put("acceptance", false);
        record.put("scope", "exact static basin geometry/budget only; not planning, chunks, fluid ticks or client");
        record.put("fixtures", rows);
        var output = Path.of("build", "basin-geometry-reuse-" + run + ".json");
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(record) + "\n", StandardOpenOption.CREATE_NEW);
        System.out.println("BASIN_GEOMETRY_REUSE_OK checks=" + checks + " exact_raw_bits=true acceptance=false path=" + output);
    }

    private static Grid fixture(int size, int shape) {
        double[] bed = new double[size * size];
        Arrays.fill(bed, 20.5);
        for (int z = 1; z < size - 1; z++) for (int x = 1; x < size - 1; x++)
            bed[z * size + x] = shape == 1 ? 20.5 - x : shape == 2 ? 20.5 : 10.5;
        if (shape == 0) bed[(size / 2) * size + size - 1] = 15.5;
        if (shape == 3) {
            for (int z = 1; z < size - 1; z++) bed[z * size + size / 2 + 1] = 13.5;
            bed[(size / 2) * size + size - 1] = 15.5;
        }
        return new Grid(size, size, -1025, -2049, 1, bed);
    }

    private static List<WaterBudget> budgets(double bottom) {
        return List.of(new WaterBudget(0, 0, bottom), new WaterBudget(1, 0, bottom),
                new WaterBudget(1, 1, bottom - 2), new WaterBudget(1, 1, bottom),
                new WaterBudget(Math.nextUp(1d), 1, bottom - 1), new WaterBudget(Math.nextDown(1d), 1, bottom - 1),
                new WaterBudget(8, 2, bottom), new WaterBudget(4, .5, bottom));
    }

    private static double time(Grid grid, int seed, boolean reuse) {
        long start = System.nanoTime();
        var geometry = reuse ? prepareGeometry(grid, seed) : null;
        for (var budget : budgets(grid.bed(seed))) {
            var result = reuse ? geometry.solve(grid.boundaryCells(), budget) : solve(grid, seed, grid.boundaryCells(), budget);
            check(result.work() == grid.size(), "Complete exact search work identity");
        }
        return (System.nanoTime() - start) / 1e6;
    }

    public static void compare(Grid grid, Result a, Result b) {
        check(a.state() == b.state() && a.bottomCell() == b.bottomCell() && a.outletCell() == b.outletCell()
                && a.work() == b.work() && a.waterCells().equals(b.waterCells()) && a.outletPath().equals(b.outletPath()), "Result topology/order differs");
        bits(a.spillLevel(), b.spillLevel()); bits(a.waterLevel(), b.waterLevel()); bits(a.volume(), b.volume());
        bits(a.surfaceOutflow(), b.surfaceOutflow()); bits(a.groundwaterOutflow(), b.groundwaterOutflow());
        var qa = realizeBlocks(grid, a); var qb = realizeBlocks(grid, b);
        check(qa.firstAirY() == qb.firstAirY() && qa.anchor() == qb.anchor() && qa.waterBlocks() == qb.waterBlocks()
                && qa.columns().equals(qb.columns()), "Quantized water differs");
    }

    private static double[] nonfinite() { var a = new double[25]; a[3] = Double.NaN; return a; }
    private static void bits(double a, double b) { check(Double.doubleToRawLongBits(a) == Double.doubleToRawLongBits(b), "Floating bits differ"); }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Invalid geometry accepted"); } catch (IllegalArgumentException expected) { checks++; }
    }
}
