package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

public final class FiveScaleAtlasTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        independentRoutingOracle();
        hierarchyAndBoundaryContracts();
        wholeWorldTopology();
        System.out.println("FIVE_SCALE_ATLAS_TEST_OK assertions=" + assertions);
    }

    private static void independentRoutingOracle() {
        Grid grid = new Grid(-4, -4, 9, 9, WORLD_CELL);
        SplittableRandom rng = new SplittableRandom(8932571);
        for (int sample = 0; sample < 35; sample++) {
            double[] bed = new double[grid.size()];
            for (int i = 0; i < bed.length; i++) bed[i] = rng.nextInt(20);
            FiveScaleAtlas atlas = new FiveScaleAtlas(sample, grid, bed);
            check(Arrays.equals(atlas.copyRawBed(), bed), "priority flood must not raise actual bed");
            for (int i = 0; i < grid.size(); i++) {
                Node node = atlas.node(grid.tile(i));
                int threshold = (int) bed[i];
                while (!reachesEdge(grid, bed, i, threshold)) threshold++;
                near(node.routingPotential(), threshold, "independent threshold flood oracle");
                if (node.downstream() != null) {
                    Node downstream = atlas.node(node.downstream());
                    check(downstream.rank() < node.rank(), "strictly descending topological rank");
                    check(downstream.routingPotential() <= node.routingPotential(), "nonrising routing potential");
                    check(downstream.terminal().equals(node.terminal()), "same terminal down chain");
                } else check(grid.boundary(i), "only explicit external boundary terminals");
            }
            check(atlas.signature() == new FiveScaleAtlas(sample, grid, bed).signature(), "deterministic graph signature");
        }
    }

    private static boolean reachesEdge(Grid g, double[] bed, int start, double threshold) {
        boolean[] seen = new boolean[g.size()];
        ArrayDeque<Integer> pending = new ArrayDeque<>();
        seen[start] = true;
        pending.add(start);
        while (!pending.isEmpty()) {
            int i = pending.removeFirst();
            if (g.boundary(i)) return true;
            for (int n : new int[]{i - 1, i + 1, i - g.width(), i + g.width()}) {
                if (!seen[n] && bed[n] <= threshold) { seen[n] = true; pending.addLast(n); }
            }
        }
        return false;
    }

    private static void hierarchyAndBoundaryContracts() throws Exception {
        Grid grid = new Grid(-4, -4, 9, 9, WORLD_CELL);
        FiveScaleAtlas atlas = new FiveScaleAtlas(123456789, grid);
        Context at = atlas.context(-1, -1);
        check(at.hierarchy().size() == 5, "five actual scope identities");
        for (ScaleCell cell : at.hierarchy()) check(cell.key().equals(new Tile(-1, -1)), "floor division at negative coordinates");
        check(at.hierarchy().get(3).size() == LANDFORM_CELL, "keep 768 block landform scale");
        check(at.hierarchy().get(1).size() == RANGE_CELL && at.hierarchy().get(2).size() == MASSIF_CELL, "parent scale sizes");
        for (int i = 0; i < grid.size(); i++) {
            Tile a = grid.tile(i);
            for (Tile b : List.of(new Tile(a.x() + 1, a.z()), new Tile(a.x(), a.z() + 1))) {
                if (!grid.contains(b)) continue;
                Boundary ab = atlas.boundary(a, b), ba = atlas.boundary(b, a);
                check(ab.equals(ba), "canonical boundary independent of requesting side");
                if (a.x() != b.x()) near(ab.crossing().x(), (double) b.x() * WORLD_CELL, "vertical shared edge");
                else near(ab.crossing().z(), (double) b.z() * WORLD_CELL, "horizontal shared edge");
                if (ab.kind() == BoundaryKind.DRAINAGE) {
                    check(atlas.node(ab.upstream()).downstream().equals(ab.downstream()), "portal follows accepted topology");
                }
            }
        }
        Conditions before = atlas.conditions(-.001, 45), after = atlas.conditions(.001, 45);
        near(before.jointDensity(), after.jointDensity(), "joint field no region-edge step");
        near(before.ancientIce(), after.ancientIce(), "ice field no region-edge step");
        check(!atlas.conditions(100, 100).equals(new FiveScaleAtlas(123456788, grid).conditions(100, 100)), "seed affects physical proxies");
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Context>> tasks = java.util.stream.IntStream.range(0, 200)
                    .<Callable<Context>>mapToObj(i -> () -> atlas.context(-769, 6145)).toList();
            Context expected = atlas.context(-769, 6145);
            for (var future : pool.invokeAll(tasks)) check(future.get().equals(expected), "parallel context lookup");
        }
        rejects(() -> atlas.boundary(new Tile(0, 0), new Tile(1, 1)), "diagonal edge");
        rejects(() -> atlas.context(Integer.MAX_VALUE, Integer.MAX_VALUE), "outside grid");
        rejects(() -> atlas.conditions(Double.NaN, 0), "invalid coordinate");
        rejects(() -> new Grid(0, 0, 1000, 1000, WORLD_CELL), "node budget");
    }

    private static void wholeWorldTopology() {
        long start = System.nanoTime();
        FiveScaleAtlas atlas = new FiveScaleAtlas(9081726354L, Grid.world());
        long totalAtTerminals = 0;
        int depressions = 0;
        for (int i = 0; i < atlas.nodeCount(); i++) {
            Node node = atlas.node(atlas.grid().tile(i));
            check(node.routingPotential() >= node.rawElevation(), "routing potential bounds raw relief");
            if (node.routingPotential() > node.rawElevation()) depressions++;
            if (node.downstream() == null) {
                check(atlas.grid().boundary(i), "global root on boundary");
                totalAtTerminals += node.contributingCells();
            } else {
                Node down = atlas.node(node.downstream());
                check(down.rank() < node.rank(), "global no cycles by strict rank");
                check(down.terminal().equals(node.terminal()), "global terminal consistency");
                check(Math.abs(node.tile().x() - down.tile().x()) + Math.abs(node.tile().z() - down.tile().z()) == 1, "global face connected");
            }
        }
        check(totalAtTerminals == atlas.nodeCount(), "all coarse catchment contributions terminate exactly once");
        check(depressions > 0, "depressions retained in raw terrain, not silently filled");
        check(atlas.context(-WORLD_LIMIT, WORLD_LIMIT).hierarchy().size() == 5, "far world coordinates covered");
        check(atlas.nodeCount() < MAX_NODES, "full map remains within fixed node budget");
        System.out.printf("ATLAS_FULL_WORLD nodes=%d depression_nodes=%d array_bytes=%d peak_queue=%d signature=%016x elapsed_ms=%.1f%n",
                atlas.nodeCount(), depressions, atlas.persistentArrayBytes(), atlas.peakQueue(), atlas.signature(), (System.nanoTime() - start) / 1e6);
    }

    private static void rejects(Runnable action, String label) {
        try { action.run(); } catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Did not reject " + label);
    }
    private static void near(double a, double b, String label) { check(Math.abs(a - b) < 1e-6, label); }
    private static void check(boolean value, String label) { assertions++; if (!value) throw new AssertionError(label); }
}
