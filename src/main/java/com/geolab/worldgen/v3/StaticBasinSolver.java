package com.geolab.worldgen.v3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Generation-time basin/outlet analysis. Never changes the supplied bed.
 *
 * <p>The spill is the minimum, over paths to the domain boundary, of each path's
 * maximum bed elevation. The flooded routing potential is NOT a replacement
 * terrain height. The parent must approve every lowest escape on the boundary;
 * otherwise this domain is incomplete and must be expanded, not walled off.
 *
 * <p>Water balance is a deliberately limited, static lumped model: constant net
 * recharge, a non-negative leak conductance to a lower head, and quasi-static
 * surface overflow at the spill. It does not model fluid pressure, transient
 * storage, evaporation history, or Minecraft fluid ticks. Units are block-volume
 * per model step (recharge) and block-area per model step (conductance).
 */
public final class StaticBasinSolver {
    public static final int MAX_CELLS = 65_536;
    public static final int MAX_NATIVE_CELLS = 1_048_576;

    public enum State {
        OPEN_DRAINAGE, DRY_BASIN, LEAKING_LAKE, OVERFLOW_LAKE, UNRESOLVED_BOUNDARY,
        /** Native multi-basin aggregate only; solve() itself never returns this state. */
        COMPOSITE
    }

    public record Cell(int x, int z) {}

    /** Discrete display geometry, separate from the continuous hydraulic solve.
     * A wet column must fit at least one actual block above its solid top and
     * below firstAirY. Quantization can split a connected continuous basin. */
    public static final class BlockWater {
        private final int firstAirY, anchor;
        private final BitSet columns;
        private final long waterBlocks;
        private BlockWater(int firstAirY,int anchor,BitSet columns,long waterBlocks){
            this.firstAirY=firstAirY;this.anchor=anchor;this.columns=(BitSet)columns.clone();this.waterBlocks=waterBlocks;
        }
        public boolean hasWater(){return !columns.isEmpty();}
        public int firstAirY(){return firstAirY;}
        public int anchor(){return anchor;}
        public boolean wet(int i){return i>=0&&columns.get(i);}
        public BitSet columns(){return (BitSet)columns.clone();}
        public long waterBlocks(){return waterBlocks;}
    }

    /** A complete, sampled dry surface. Coordinate axes are block X and Z. */
    public static final class Grid {
        private final int width, height, originX, originZ, step;
        private final double[] bed;

        public Grid(int width, int height, int originX, int originZ, int step, double[] bed) {
            this(width,height,originX,originZ,step,bed,MAX_CELLS);
        }
        /** Explicit larger native budget; legacy callers retain MAX_CELLS. */
        public Grid(int width, int height, int originX, int originZ, int step, double[] bed,int maximumCells) {
            if (maximumCells < 1 || maximumCells > MAX_NATIVE_CELLS
                    || width < 3 || height < 3 || (long) width * height > maximumCells
                    || step < 1 || step > 16 || bed.length != (long) width * height)
                throw new IllegalArgumentException("Invalid basin grid dimensions");
            long maxX = (long) originX + (long) (width - 1) * step;
            long maxZ = (long) originZ + (long) (height - 1) * step;
            if (maxX > Integer.MAX_VALUE || maxZ > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Basin coordinate overflow");
            this.width = width;
            this.height = height;
            this.originX = originX;
            this.originZ = originZ;
            this.step = step;
            this.bed = bed.clone();
            for (double y : this.bed) requireFinite(y, "bed");
        }

        public int width() { return width; }
        public int height() { return height; }
        public int step() { return step; }
        public int size() { return bed.length; }
        public double bed(int index) { check(index); return bed[index]; }
        public double[] copyBed() { return bed.clone(); }
        public int index(int x, int z) {
            if (x < 0 || x >= width || z < 0 || z >= height)
                throw new IllegalArgumentException("Cell outside basin grid");
            return z * width + x;
        }
        public Cell position(int index) {
            check(index);
            return new Cell(originX + index % width * step, originZ + index / width * step);
        }
        public boolean boundary(int index) {
            check(index);
            int x = index % width, z = index / width;
            return x == 0 || z == 0 || x == width - 1 || z == height - 1;
        }
        public BitSet boundaryCells() {
            BitSet result = new BitSet(size());
            for (int i = 0; i < size(); i++) if (boundary(i)) result.set(i);
            return result;
        }
        private void check(int i) {
            if (i < 0 || i >= size()) throw new IllegalArgumentException("Invalid cell " + i);
        }
    }

    public record WaterBudget(double netRecharge, double leakConductance, double receivingHead) {
        public WaterBudget {
            requireFinite(netRecharge, "netRecharge");
            requireFinite(leakConductance, "leakConductance");
            requireFinite(receivingHead, "receivingHead");
            if (netRecharge < 0 || leakConductance < 0)
                throw new IllegalArgumentException("Water budget must be non-negative");
        }
    }

    public static final class Result {
        private final State state;
        private final double spillLevel, waterLevel, volume, surfaceOutflow, groundwaterOutflow;
        private final int bottomCell, outletCell, work;
        private final BitSet water;
        private final List<Cell> outletPath;

        private Result(State state, double spill, double level, double volume,
                       double surface, double groundwater, int bottom, int outlet,
                       int work, BitSet water, List<Cell> path) {
            this.state = state;
            spillLevel = spill;
            waterLevel = level;
            this.volume = volume;
            surfaceOutflow = surface;
            groundwaterOutflow = groundwater;
            bottomCell = bottom;
            outletCell = outlet;
            this.work = work;
            this.water = (BitSet) water.clone();
            outletPath = List.copyOf(path);
        }
        public State state() { return state; }
        public boolean hasLake() { return !water.isEmpty(); }
        public double spillLevel() { return spillLevel; }
        public double waterLevel() { return waterLevel; }
        public double volume() { return volume; }
        public double surfaceOutflow() { return surfaceOutflow; }
        public double groundwaterOutflow() { return groundwaterOutflow; }
        public int bottomCell() { return bottomCell; }
        public int outletCell() { return outletCell; }
        public int work() { return work; }
        public boolean wet(int index) { return index >= 0 && water.get(index); }
        public BitSet waterCells() { return (BitSet) water.clone(); }
        public List<Cell> outletPath() { return outletPath; }
    }

    private record Visit(int index, double cost) {}
    private record Escape(double level, double[] cost, int[] parent, int outlet, int work) {}

    /** Exact immutable geometry, not outlet approval, water balance or world write authority. */
    public static final class PreparedGeometry {
        private final Grid grid;
        private final int seedCell;
        private final Escape escape;
        private final List<Cell> path;

        private PreparedGeometry(Grid grid, int seedCell) {
            this.grid = grid;
            this.seedCell = seedCell;
            escape = escape(grid, seedCell);
            path = List.copyOf(path(grid, seedCell, escape));
        }

        public Result solve(BitSet approvedOutlets, WaterBudget budget) {
            return solvePrepared(this, checkedOutlets(grid, approvedOutlets), budget);
        }

        public long retainedArrayBytes() { return (long) grid.size() * (Double.BYTES + Integer.BYTES); }
    }

    public static PreparedGeometry prepareGeometry(Grid grid, int seedCell) {
        grid.check(seedCell);
        if (grid.boundary(seedCell)) throw new IllegalArgumentException("Seed must be interior");
        return new PreparedGeometry(grid, seedCell);
    }

    private StaticBasinSolver() {}

    /** No bed, bank, water head or supply is altered to make a shallow lake fit
     * block resolution. The parent retains its unrounded water budget as a
     * physical proxy; this method only compiles its observable block footprint. */
    public static BlockWater realizeBlocks(Grid grid,Result solved){
        if(!solved.hasLake())return new BlockWater(0,-1,new BitSet(),0);
        double rounded=Math.floor(solved.waterLevel);
        if(rounded<Integer.MIN_VALUE||rounded>Integer.MAX_VALUE)
            throw new IllegalArgumentException("Water level outside block coordinate domain");
        int firstAir=(int)rounded,start=solved.bottomCell;
        grid.check(start);
        BitSet wet=new BitSet(grid.size());
        ArrayDeque<Integer> queue=new ArrayDeque<>();
        if(solved.water.get(start)&&Math.floor(grid.bed(start))+1<firstAir){wet.set(start);queue.add(start);}
        long blocks=0;
        while(!queue.isEmpty()){
            int i=queue.removeFirst();
            if(grid.boundary(i))throw new IllegalArgumentException("Discrete lake reaches unbounded grid edge");
            blocks+=firstAir-1L-(long)Math.floor(grid.bed(i));
            for(int n:neighbors(grid,i))if(!wet.get(n)&&solved.water.get(n)&&Math.floor(grid.bed(n))+1<firstAir){
                wet.set(n);queue.addLast(n);
            }
        }
        return new BlockWater(firstAir,wet.isEmpty()?-1:start,wet,blocks);
    }

    /**
     * approvedOutlets is a parent-derived boundary contract, not a user-selected
     * artificial fence. An empty/incomplete set returns UNRESOLVED_BOUNDARY.
     * seedCell must be an interior candidate basin low point.
     */
    public static Result solve(Grid grid, int seedCell, BitSet approvedOutlets, WaterBudget budget) {
        grid.check(seedCell);
        if (grid.boundary(seedCell)) throw new IllegalArgumentException("Seed must be interior");
        BitSet approved = checkedOutlets(grid, approvedOutlets);
        return solvePrepared(prepareGeometry(grid, seedCell), approved, budget);
    }

    private static BitSet checkedOutlets(Grid grid, BitSet approvedOutlets) {
        BitSet approved = (BitSet) approvedOutlets.clone();
        for (int i = approved.nextSetBit(0); i >= 0; i = approved.nextSetBit(i + 1))
            if (i >= grid.size() || !grid.boundary(i))
                throw new IllegalArgumentException("Approved outlet is not a boundary cell");
        return approved;
    }

    private static Result solvePrepared(PreparedGeometry geometry, BitSet approved, WaterBudget budget) {
        Grid grid = geometry.grid;
        int seedCell = geometry.seedCell;
        Escape escape = geometry.escape;
        List<Cell> path = geometry.path;
        for (int i = 0; i < grid.size(); i++) {
            if (grid.boundary(i) && escape.cost[i] <= escape.level && !approved.get(i))
                return empty(State.UNRESOLVED_BOUNDARY, escape, seedCell, 0, 0, path);
        }

        // No closed depression at this candidate. Do not construct one to keep water.
        if (escape.level <= grid.bed(seedCell))
            return empty(State.OPEN_DRAINAGE, escape, seedCell, budget.netRecharge, 0, path);

        int bottom = seedCell;
        for (int i = 0; i < grid.size(); i++) {
            // Do not move the lake to a deeper neighboring subbasin across a dry
            // internal saddle. Only descend within the seed's own low component.
            if (escape.cost[i] <= grid.bed(seedCell) && grid.bed(i) < grid.bed(bottom)) bottom = i;
        }

        double level;
        if (budget.netRecharge == 0) {
            return empty(State.DRY_BASIN, escape, bottom, 0, 0, path);
        } else if (budget.leakConductance == 0) {
            level = escape.level;
        } else {
            level = Math.min(escape.level, budget.receivingHead + budget.netRecharge / budget.leakConductance);
        }
        if (level <= grid.bed(bottom)) {
            // Recharge is absorbed without a positive standing-water depth.
            return empty(State.DRY_BASIN, escape, bottom, 0, budget.netRecharge, path);
        }

        BitSet wet = connectedWater(grid, bottom, level);
        double volume = 0;
        for (int i = wet.nextSetBit(0); i >= 0; i = wet.nextSetBit(i + 1)) {
            if (grid.boundary(i)) {
                // A genuinely flooded sample boundary indicates missing terrain,
                // even when its hydrological terminal was approved.
                return empty(State.UNRESOLVED_BOUNDARY, escape, bottom, 0, 0, path);
            }
            volume += (level - grid.bed(i)) * grid.step * grid.step;
        }
        if (!Double.isFinite(volume)) throw new IllegalArgumentException("Basin volume overflow");
        double groundwater = budget.leakConductance == 0 ? 0
                : Math.min(budget.netRecharge, budget.leakConductance * Math.max(0, level - budget.receivingHead));
        double surface = Math.max(0, budget.netRecharge - groundwater);
        State state = surface > 0 ? State.OVERFLOW_LAKE : State.LEAKING_LAKE;
        return new Result(state, escape.level, level, volume, surface, groundwater,
                bottom, escape.outlet, escape.work, wet, path);
    }

    private static Result empty(State state, Escape escape, int bottom, double surface,
                                double groundwater, List<Cell> path) {
        return new Result(state, escape.level, Double.NaN, 0, surface, groundwater,
                bottom, escape.outlet, escape.work, new BitSet(), path);
    }

    private static Escape escape(Grid grid, int start) {
        double[] cost = new double[grid.size()];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        int[] parent = new int[grid.size()];
        Arrays.fill(parent, -1);
        boolean[] settled = new boolean[grid.size()];
        PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingDouble(Visit::cost)
                .thenComparingInt(Visit::index));
        cost[start] = grid.bed(start);
        queue.add(new Visit(start, cost[start]));
        int work = 0, outlet = -1;
        while (!queue.isEmpty()) {
            Visit current = queue.remove();
            int i = current.index;
            if (settled[i] || current.cost != cost[i]) continue;
            settled[i] = true;
            work++;
            if (grid.boundary(i) && (outlet < 0 || cost[i] < cost[outlet]
                    || (cost[i] == cost[outlet] && i < outlet))) outlet = i;
            for (int n : neighbors(grid, i)) {
                if (settled[n]) continue;
                double proposed = Math.max(cost[i], grid.bed(n));
                if (proposed < cost[n]) {
                    cost[n] = proposed;
                    parent[n] = i;
                    queue.add(new Visit(n, proposed));
                }
            }
        }
        if (outlet < 0 || work > grid.size()) throw new IllegalStateException("Basin search failed");
        return new Escape(cost[outlet], cost, parent, outlet, work);
    }

    private static BitSet connectedWater(Grid grid, int start, double level) {
        BitSet result = new BitSet(grid.size());
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        if (grid.bed(start) < level) { result.set(start); queue.add(start); }
        while (!queue.isEmpty()) {
            int i = queue.removeFirst();
            for (int n : neighbors(grid, i)) if (!result.get(n) && grid.bed(n) < level) {
                result.set(n);
                queue.addLast(n);
            }
        }
        return result;
    }

    private static List<Cell> path(Grid grid, int start, Escape escape) {
        List<Cell> result = new ArrayList<>();
        int i = escape.outlet;
        while (i >= 0) {
            result.add(grid.position(i));
            if (i == start) return result.reversed();
            if (result.size() > grid.size()) throw new IllegalStateException("Cyclic basin route");
            i = escape.parent[i];
        }
        throw new IllegalStateException("Disconnected basin outlet");
    }

    private static int[] neighbors(Grid grid, int i) {
        int x = i % grid.width, z = i / grid.width;
        int[] neighbors = new int[4];
        int count = 0;
        if (z > 0) neighbors[count++] = i - grid.width;
        if (x > 0) neighbors[count++] = i - 1;
        if (x + 1 < grid.width) neighbors[count++] = i + 1;
        if (z + 1 < grid.height) neighbors[count++] = i + grid.width;
        return Arrays.copyOf(neighbors, count);
    }

    private static void requireFinite(double value, String field) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Non-finite " + field);
    }
}
