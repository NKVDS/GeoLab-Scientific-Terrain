// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Six-face connectivity of the air above basal meltwater. An air route does not
 * establish a navigable passage or the direction of water flow. */
public final class V6IcePortal {
    private static final int RADIUS = 20, VERTICAL = 8, MAX_VISITED = 20_000;
    private static final int[][] STEPS = {{1,0,0}, {-1,0,0}, {0,0,1}, {0,0,-1}, {0,1,0}, {0,-1,0}};

    public enum State { NO_AIR, ENCLOSED, OPEN, UNRESOLVED }
    public record Cell(int x, int y, int z) {}
    public record Result(State state, List<Cell> route) {
        public Result {
            route = List.copyOf(route);
        }
    }

    private V6IcePortal() {}

    /** Begin in the first air block above the water. Only a column's open sky is an exit. */
    public static Result trace(V6PipelineEngine engine, int x, int z) {
        var first = engine.projectColumn(x, z);
        if (first.subglacialCavityBlocks() < 2) return new Result(State.NO_AIR, List.of());
        int base = first.mineralGroundTopY();
        var start = new Cell(x, base + 2, z);
        var queue = new ArrayDeque<Cell>();
        var parents = new HashMap<Cell, Cell>();
        var columns = new HashMap<Long, V6ColumnProfile>();
        queue.add(start);
        parents.put(start, null);
        boolean limited = false;
        int visited = 0;
        while (!queue.isEmpty()) {
            if (++visited > MAX_VISITED) return new Result(State.UNRESOLVED, List.of());
            var p = queue.removeFirst();
            long key = ((long) p.x() << 32) ^ (p.z() & 0xffff_ffffL);
            var column = columns.computeIfAbsent(key, unused -> engine.projectColumn(p.x(), p.z()));
            int height = p.y() - column.mineralGroundTopY();
            boolean outside = p.y() > column.topY();
            if (!outside && (height < 2 || height > column.subglacialCavityBlocks())) continue;
            // Probe one shell beyond the search box. A solid shell proves closure even if
            // the inner air touches the limit. Air beyond the box leaves the proof open.
            if (Math.abs(p.x() - x) > RADIUS || Math.abs(p.z() - z) > RADIUS
                    || Math.abs(p.y() - base) > VERTICAL) {
                limited = true;
                continue;
            }
            if (outside) {
                var route = new ArrayList<Cell>();
                for (Cell step = p; step != null; step = parents.get(step)) route.add(step);
                return new Result(State.OPEN, route.reversed());
            }
            for (int[] d : STEPS) {
                var next = new Cell(p.x() + d[0], p.y() + d[1], p.z() + d[2]);
                if (!parents.containsKey(next)) {
                    parents.put(next, p);
                    queue.addLast(next);
                }
            }
        }
        return new Result(limited ? State.UNRESOLVED : State.ENCLOSED, List.of());
    }
}
