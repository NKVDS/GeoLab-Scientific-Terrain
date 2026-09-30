package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Read-only, bounded search for the nearest accepted landform observation anchor.
 * Does not generate Minecraft chunks, mutate plans or select unverified variants.
 *
 * <p>Catalog cells partition TARGET COORDINATES, not event-owner coordinates.
 * An event owned by cell A but observed in cell B must be indexed by B. This
 * invariant is what makes the rectangular distance bound a nearest proof.
 *
 * <p>A budget/cancellation result never exposes an unproven provisional target
 * as a successful teleport. Ties are settled by stable ID, independent of order.
 */
public final class NearestLandformSearch {
    public static final int MAX_CELLS = 16_384;
    public static final int MAX_TARGETS_PER_CELL = 512;

    public enum Status { FOUND, NOT_FOUND_IN_RADIUS, BUDGET_EXHAUSTED, CANCELLED }
    public record Cell(int x, int z) {}
    public record Target(String id, Set<String> labels, double x, double groundY, double z, long planSignature) {
        public Target {
            identifier(id);
            labels = Set.copyOf(labels);
            if (labels.isEmpty()) throw new IllegalArgumentException("Target has no measured label");
            for (String label : labels) identifier(label);
            if (!Double.isFinite(x) || !Double.isFinite(groundY) || !Double.isFinite(z)
                    || Math.abs(x) > FiveScaleAtlas.WORLD_LIMIT || Math.abs(z) > FiveScaleAtlas.WORLD_LIMIT)
                throw new IllegalArgumentException("Invalid target coordinate");
        }
    }
    public record Query(double x, double z, double radius, String label, int cellBudget) {
        public Query {
            identifier(label);
            if (!Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(radius)
                    || Math.abs(x) > FiveScaleAtlas.WORLD_LIMIT || Math.abs(z) > FiveScaleAtlas.WORLD_LIMIT
                    || radius < 1 || radius > 131_072 || cellBudget < 1 || cellBudget > MAX_CELLS)
                throw new IllegalArgumentException("Invalid landform search query");
        }
    }
    public record Result(Status status, Optional<Target> target, double distance, int visitedCells) {
        public Result {
            if (status == null || target == null || (status == Status.FOUND) != target.isPresent())
                throw new IllegalArgumentException("Only a proven FOUND result may expose a target");
            if (status == Status.FOUND && (!Double.isFinite(distance) || distance < 0))
                throw new IllegalArgumentException("Invalid proven distance");
        }
    }
    @FunctionalInterface public interface Catalog {
        /** Accepted, measured targets whose anchors lie inside this cell. Must be pure and bounded. */
        List<Target> targets(Cell cell);
    }
    private record CandidateCell(Cell cell, double distanceSquared) {}
    private final int cellSize;

    public NearestLandformSearch(int cellSize) {
        if (cellSize < 16 || cellSize > 4096) throw new IllegalArgumentException("Invalid search cell size");
        this.cellSize = cellSize;
    }
    public Cell index(double x, double z) {
        return new Cell((int) Math.floor(x / cellSize), (int) Math.floor(z / cellSize));
    }
    public Result search(Query query, Catalog catalog) { return search(query, catalog, () -> false); }

    public Result search(Query query, Catalog catalog, BooleanSupplier cancelled) {
        double radiusSquared = query.radius * query.radius;
        PriorityQueue<CandidateCell> frontier = new PriorityQueue<>(Comparator
                .comparingDouble(CandidateCell::distanceSquared)
                .thenComparingInt(c -> c.cell.x).thenComparingInt(c -> c.cell.z));
        Set<Cell> queued = new HashSet<>();
        Cell start = index(query.x, query.z);
        frontier.add(new CandidateCell(start, lowerBound(query, start)));
        queued.add(start);
        Target best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        int visited = 0;
        Set<String> acceptedIds = new HashSet<>();
        while (!frontier.isEmpty()) {
            if (cancelled.getAsBoolean()) return none(Status.CANCELLED, visited);
            CandidateCell current = frontier.peek();
            if (best != null && current.distanceSquared > bestDistance) return found(best, bestDistance, visited);
            if (current.distanceSquared > radiusSquared) break;
            if (visited >= query.cellBudget) return none(Status.BUDGET_EXHAUSTED, visited);
            frontier.remove();
            List<Target> targets = List.copyOf(catalog.targets(current.cell));
            if (targets.size() > MAX_TARGETS_PER_CELL) throw new IllegalArgumentException("Catalog cell target budget exceeded");
            visited++;
            for (Target target : targets) {
                if (!index(target.x, target.z).equals(current.cell))
                    throw new IllegalArgumentException("Target not indexed by anchor coordinates: " + target.id);
                if (!acceptedIds.add(target.id)) throw new IllegalArgumentException("Duplicate spatial target identity: " + target.id);
                if (!target.labels.contains(query.label)) continue;
                double dx = target.x - query.x, dz = target.z - query.z;
                double distance = dx * dx + dz * dz;
                if (distance <= radiusSquared && (distance < bestDistance
                        || (distance == bestDistance && target.id.compareTo(best.id) < 0))) {
                    best = target;
                    bestDistance = distance;
                }
            }
            Cell c = current.cell;
            for (Cell neighbor : List.of(new Cell(c.x - 1, c.z), new Cell(c.x + 1, c.z),
                    new Cell(c.x, c.z - 1), new Cell(c.x, c.z + 1))) {
                if (!intersectsWorld(neighbor) || !queued.add(neighbor)) continue;
                double distance = lowerBound(query, neighbor);
                if (distance <= radiusSquared) frontier.add(new CandidateCell(neighbor, distance));
            }
        }
        return best == null ? none(Status.NOT_FOUND_IN_RADIUS, visited) : found(best, bestDistance, visited);
    }

    private boolean intersectsWorld(Cell c) {
        double minX = (double) c.x * cellSize, minZ = (double) c.z * cellSize;
        return minX <= FiveScaleAtlas.WORLD_LIMIT && minZ <= FiveScaleAtlas.WORLD_LIMIT
                && minX + cellSize > -FiveScaleAtlas.WORLD_LIMIT && minZ + cellSize > -FiveScaleAtlas.WORLD_LIMIT;
    }
    private double lowerBound(Query q, Cell c) {
        double minX = (double) c.x * cellSize, minZ = (double) c.z * cellSize;
        double dx = Math.max(0, Math.max(minX - q.x, q.x - minX - cellSize));
        double dz = Math.max(0, Math.max(minZ - q.z, q.z - minZ - cellSize));
        return dx * dx + dz * dz;
    }
    private static Result found(Target target, double squared, int visited) {
        return new Result(Status.FOUND, Optional.of(target), Math.sqrt(squared), visited);
    }
    private static Result none(Status status, int visited) { return new Result(status, Optional.empty(), Double.NaN, visited); }
    private static void identifier(String id) {
        if (id == null || !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("Invalid catalog identity " + id);
    }
}
