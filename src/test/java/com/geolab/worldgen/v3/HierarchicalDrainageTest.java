package com.geolab.worldgen.v3;

import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

public final class HierarchicalDrainageTest {
    private static int assertions;

    public static void main(String[] args) {
        Grid grid = new Grid(-2, -2, 5, 5, WORLD_CELL);
        for (long seed : new long[]{0, 42, -9716354}) {
            HierarchicalDrainage graph = new HierarchicalDrainage(new FiveScaleAtlas(seed, grid));
            SplittableRandom random = new SplittableRandom(seed);
            for (int level = 0; level <= 3; level++) {
                int factor = WORLD_CELL / graph.size(level);
                for (int sample = 0; sample < 700; sample++) {
                    Cell cell = new Cell(level, new Tile(random.nextInt(-2 * factor, 3 * factor), random.nextInt(-2 * factor, 3 * factor)));
                    checkFlow(graph, cell);
                    checkFlow(graph, new Cell(level, new Tile(-2 * factor, -2 * factor)));
                    checkFlow(graph, new Cell(level, new Tile(3 * factor - 1, 3 * factor - 1)));
                }
            }
            // Complete paths, not just local edge samples. Ranks must strictly decrease.
            for (int sample = 0; sample < 12; sample++) {
                Cell start = graph.atBlock(3, random.nextInt(-WORLD_CELL, WORLD_CELL), random.nextInt(-WORLD_CELL, WORLD_CELL));
                Set<Cell> visited = new HashSet<>();
                Cell cell = start;
                while (cell != null) {
                    check(visited.add(cell), "no cycles in full fine route");
                    check(visited.size() <= 20_000, "bounded test-domain route");
                    cell = graph.flow(cell).downstream();
                }
            }
            check(graph.atBlock(3, -1, -1).tile().equals(new Tile(-1, -1)), "negative coordinates map to correct region");
        }
        System.out.println("HIERARCHICAL_DRAINAGE_TEST_OK assertions=" + assertions);
    }

    private static void checkFlow(HierarchicalDrainage graph, Cell cell) {
        Flow flow = graph.flow(cell);
        double minX = (double) cell.tile().x() * graph.size(cell.level()), minZ = (double) cell.tile().z() * graph.size(cell.level());
        double maxX = minX + graph.size(cell.level()), maxZ = minZ + graph.size(cell.level());
        check(flow.anchor().x() > minX && flow.anchor().x() < maxX && flow.anchor().z() > minZ && flow.anchor().z() < maxZ, "anchor inside owner");
        check(flow.exit().x() >= minX && flow.exit().x() <= maxX && flow.exit().z() >= minZ && flow.exit().z() <= maxZ, "exit on this cell support");
        if (flow.downstream() != null) {
            Flow downstream = graph.flow(flow.downstream());
            check(downstream.rank() < flow.rank(), "child rank decreases across all parent boundaries");
            Portal forward = graph.boundary(cell, flow.downstream());
            Portal reverse = graph.boundary(flow.downstream(), cell);
            check(forward.equals(reverse), "shared portal is identical from both sides");
            check(forward.kind() == BoundaryKind.DRAINAGE && forward.crossing().equals(flow.exit()), "flow uses canonical portal");
            if (cell.level() > 0 && !graph.parent(cell).equals(graph.parent(flow.downstream()))) {
                Portal parent = graph.boundary(graph.parent(cell), graph.parent(flow.downstream()));
                check(parent.crossing().equals(forward.crossing()), "exact parent point inherited through refinement");
                check(parent.tangent().equals(forward.tangent()), "exact parent tangent inherited");
            }
        }
    }

    private static void check(boolean value, String label) { assertions++; if (!value) throw new AssertionError(label); }
}
