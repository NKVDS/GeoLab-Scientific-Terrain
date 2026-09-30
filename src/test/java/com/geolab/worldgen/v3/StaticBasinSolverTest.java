package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.BitSet;
import java.util.SplittableRandom;

import static com.geolab.worldgen.v3.StaticBasinSolver.*;

/** Independent threshold flood is the outlet oracle; no expected State tags as oracle. */
public final class StaticBasinSolverTest {
    private static int assertions;

    public static void main(String[] args) {
        noWallAndWaterBudget();
        openAndIncompleteDomain();
        splitBasinsAndIslands();
        randomizedOutletOracle();
        inputAndImmutability();
        System.out.println("STATIC_BASIN_TEST_OK assertions=" + assertions);
    }

    private static Grid bowl() {
        double[] bed = new double[81];
        Arrays.fill(bed, 112);
        for (int z = 2; z <= 6; z++) for (int x = 2; x <= 6; x++) bed[z * 9 + x] = 92;
        // A real pre-existing threshold, with an external downhill route.
        bed[4 * 9 + 7] = 104;
        bed[4 * 9 + 8] = 100;
        return new Grid(9, 9, -770, 763, 1, bed);
    }

    private static void noWallAndWaterBudget() {
        Grid g = bowl();
        double[] before = g.copyBed();
        Result leaking = solve(g, g.index(4, 4), g.boundaryCells(), new WaterBudget(12, 2, 92));
        check(leaking.state() == State.LEAKING_LAKE, "leaking lake");
        near(leaking.spillLevel(), 104, "natural spill");
        near(leaking.waterLevel(), 98, "head follows recharge and leak");
        near(leaking.groundwaterOutflow(), 12, "groundwater balance");
        near(leaking.surfaceOutflow(), 0, "no forced surface outflow");
        near(leaking.volume(), 25 * 6, "water volume");

        Result full = solve(g, g.index(4, 4), g.boundaryCells(), new WaterBudget(12, 0, 80));
        check(full.state() == State.OVERFLOW_LAKE, "overflow lake");
        near(full.waterLevel(), 104, "water no higher than natural threshold");
        near(full.surfaceOutflow(), 12, "surface balance");
        check(!full.wet(g.index(7, 4)), "threshold not a fabricated water wall");
        check(!full.wet(g.index(8, 4)), "downstream river is not a lake cell");
        check(full.outletPath().getFirst().equals(g.position(g.index(4, 4))), "path starts in basin");
        check(full.outletPath().getLast().equals(g.position(g.index(8, 4))), "path reaches outlet");

        Result dry = solve(g, g.index(4, 4), g.boundaryCells(), new WaterBudget(0, 2, 80));
        check(dry.state() == State.DRY_BASIN && !dry.hasLake(), "dry snapshot is valid");
        Result drained = solve(g, g.index(4, 4), g.boundaryCells(), new WaterBudget(2, 2, 80));
        check(drained.state() == State.DRY_BASIN, "strong leakage can prevent a lake");
        near(drained.groundwaterOutflow(), 2, "dry recharge still accounted");
        check(Arrays.equals(before, g.copyBed()), "neither bed nor banks changed");
    }

    private static void openAndIncompleteDomain() {
        double[] slope = new double[49];
        for (int z = 0; z < 7; z++) for (int x = 0; x < 7; x++) slope[z * 7 + x] = 100 - x;
        Grid g = new Grid(7, 7, 0, 0, 1, slope);
        Result result = solve(g, g.index(3, 3), g.boundaryCells(), new WaterBudget(20, 0, 0));
        check(result.state() == State.OPEN_DRAINAGE && !result.hasLake(), "no wall to keep lake on slope");
        near(result.surfaceOutflow(), 20, "open runoff budget");

        Grid b = bowl();
        Result unknown = solve(b, b.index(4, 4), new BitSet(), new WaterBudget(12, 0, 0));
        check(unknown.state() == State.UNRESOLVED_BOUNDARY, "unknown domain is not a closed lake");
        BitSet incomplete = b.boundaryCells();
        incomplete.clear(b.index(8, 4));
        check(solve(b, b.index(4, 4), incomplete, new WaterBudget(12, 0, 0)).state()
                == State.UNRESOLVED_BOUNDARY, "missing lowest outlet rejected");
    }

    private static void splitBasinsAndIslands() {
        double[] bed = new double[121];
        Arrays.fill(bed, 120);
        for (int z = 2; z <= 8; z++) for (int x = 2; x <= 8; x++) bed[z * 11 + x] = 90;
        for (int z = 2; z <= 8; z++) bed[z * 11 + 5] = 101;
        bed[5 * 11 + 9] = 110;
        bed[5 * 11 + 10] = 100;
        bed[3 * 11 + 3] = 115; // island must not be submerged or excavated
        Grid g = new Grid(11, 11, 761, -772, 1, bed);
        WaterBudget low = new WaterBudget(5, 1, 90);
        Result west = solve(g, g.index(3, 5), g.boundaryCells(), low);
        Result east = solve(g, g.index(7, 5), g.boundaryCells(), low);
        check(west.wet(g.index(3, 5)) && !west.wet(g.index(7, 5)), "west subbasin isolated below saddle");
        check(east.wet(g.index(7, 5)) && !east.wet(g.index(3, 5)), "east subbasin isolated below saddle");
        Result mergedA = solve(g, g.index(3, 5), g.boundaryCells(), new WaterBudget(14, 1, 90));
        Result mergedB = solve(g, g.index(7, 5), g.boundaryCells(), new WaterBudget(14, 1, 90));
        check(mergedA.waterCells().equals(mergedB.waterCells()), "connected subbasins share one wet domain");
        near(mergedA.waterLevel(), mergedB.waterLevel(), "same connected liquid level");
        check(!mergedA.wet(g.index(3, 3)), "island retained");

        double[] unequal = bed.clone();
        for (int z = 2; z <= 8; z++) for (int x = 6; x <= 8; x++) unequal[z * 11 + x] = 70;
        Grid unequalGrid = new Grid(11, 11, 0, 0, 1, unequal);
        Result local = solve(unequalGrid, unequalGrid.index(3, 5), unequalGrid.boundaryCells(), low);
        check(local.wet(unequalGrid.index(3, 5)), "lake remains in requested low component");
        check(!local.wet(unequalGrid.index(7, 5)), "water not moved across dry saddle to deeper neighbor");
    }

    private static void randomizedOutletOracle() {
        SplittableRandom random = new SplittableRandom(0x5350494c4cL);
        for (int sample = 0; sample < 300; sample++) {
            double[] bed = new double[81];
            for (int i = 0; i < bed.length; i++) bed[i] = random.nextInt(25);
            int seed = 4 * 9 + 4;
            bed[seed] = 0;
            Grid g = new Grid(9, 9, sample % 2 == 0 ? -29_000_000 : 29_000_000, -3, 2, bed);
            Result result = solve(g, seed, g.boundaryCells(), new WaterBudget(10, 0, -1));
            // Independent integer threshold flood, not the production Dijkstra.
            int expected = 0;
            while (!reachesBoundary(g, seed, expected)) expected++;
            near(result.spillLevel(), expected, "independent minimax outlet oracle");
            check(result.work() <= g.size(), "bounded settled nodes");
            check(Arrays.equals(g.copyBed(), bed), "randomized no terrain writes");
            Result again = solve(g, seed, g.boundaryCells(), new WaterBudget(10, 0, -1));
            check(result.outletPath().equals(again.outletPath()), "deterministic path ties");
            check(result.waterCells().equals(again.waterCells()), "deterministic wet set");
            for (int i = 1; i < result.outletPath().size(); i++) {
                Cell a = result.outletPath().get(i - 1), b = result.outletPath().get(i);
                check(Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()) == g.step(), "face-connected route");
            }
        }
    }

    private static boolean reachesBoundary(Grid g, int seed, double level) {
        boolean[] seen = new boolean[g.size()];
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        if (g.bed(seed) <= level) { pending.add(seed); seen[seed] = true; }
        while (!pending.isEmpty()) {
            int i = pending.removeFirst(), x = i % g.width(), z = i / g.width();
            if (g.boundary(i)) return true;
            for (int n : new int[]{i - 1, i + 1, i - g.width(), i + g.width()}) {
                if (!seen[n] && g.bed(n) <= level) { seen[n] = true; pending.addLast(n); }
            }
        }
        return false;
    }

    private static void inputAndImmutability() {
        Grid g = bowl();
        double[] exported = g.copyBed();
        exported[0] = -1_000;
        near(g.bed(0), 112, "defensive bed copy");
        Result r = solve(g, 40, g.boundaryCells(), new WaterBudget(12, 0, 0));
        r.waterCells().clear();
        check(r.hasLake(), "defensive wet mask copy");
        rejects(() -> new WaterBudget(Double.NaN, 1, 0), "NaN recharge");
        rejects(() -> new WaterBudget(1, -1, 0), "negative conductance");
        rejects(() -> new Grid(2, 3, 0, 0, 1, new double[6]), "small domain");
        rejects(() -> new Grid(300, 300, 0, 0, 1, new double[90_000]), "work limit");
        rejects(() -> new Grid(3, 3, Integer.MAX_VALUE, 0, 16, new double[9]), "coordinate overflow");
        rejects(() -> solve(g, 0, g.boundaryCells(), new WaterBudget(1, 0, 0)), "boundary seed");
        BitSet invalid = new BitSet(); invalid.set(40);
        rejects(() -> solve(g, 40, invalid, new WaterBudget(1, 0, 0)), "nonboundary outlet");
    }

    private static void rejects(Runnable action, String label) {
        try { action.run(); } catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Did not reject: " + label);
    }
    private static void near(double a, double b, String label) { check(Math.abs(a - b) < 1e-8, label + " " + a + " != " + b); }
    private static void check(boolean value, String label) { assertions++; if (!value) throw new AssertionError(label); }
}
