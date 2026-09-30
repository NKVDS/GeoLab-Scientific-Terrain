package com.geolab.worldgen.v3;

import static com.geolab.worldgen.v3.FiveScaleAtlas.*;

/**
 * Refines the same accepted drainage graph from world to range, massif and
 * 768-block landform cells. Local flow always decreases either parent rank or
 * distance to its parent's canonical exit, so no neighbor planning handshake or
 * chunk-generation order is needed. These ranks are NOT physical elevations.
 */
public final class HierarchicalDrainage {
    public record Cell(int level, Tile tile) {
        public Cell {
            if (level < 0 || level > 3 || tile == null) throw new IllegalArgumentException("Invalid hierarchy cell");
        }
    }
    public record Flow(Cell cell, Cell downstream, Point anchor, Point exit, long rank) {}
    public record Portal(long id, Cell low, Cell high, BoundaryKind kind, Point crossing,
                         Point tangent, Cell upstream, Cell downstream) {}
    private record Direction(int x, int z) {}

    private final FiveScaleAtlas atlas;

    public HierarchicalDrainage(FiveScaleAtlas atlas) { this.atlas = java.util.Objects.requireNonNull(atlas); }

    public int size(int level) {
        return switch (level) {
            case 0 -> atlas.grid().tileSize();
            case 1 -> atlas.grid().tileSize() / 4;
            case 2 -> atlas.grid().tileSize() / 16;
            case 3 -> atlas.grid().tileSize() / 128;
            default -> throw new IllegalArgumentException("Unknown hierarchy level");
        };
    }

    public Cell atBlock(int level, int x, int z) {
        Cell cell = new Cell(level, new Tile(Math.floorDiv(x, size(level)), Math.floorDiv(z, size(level))));
        requireInside(cell);
        return cell;
    }

    public Flow flow(Cell cell) {
        requireInside(cell);
        Point anchor = anchor(cell);
        if (cell.level == 0) {
            Node n = atlas.node(cell.tile);
            Cell downstream = n.downstream() == null ? null : new Cell(0, n.downstream());
            Point exit = downstream == null ? externalPoint(cell) : atlas.boundary(cell.tile, downstream.tile).crossing();
            return new Flow(cell, downstream, anchor, exit, n.rank());
        }

        int factor = factor(cell.level);
        Cell parent = parent(cell);
        Flow parentFlow = flow(parent);
        Direction direction = parentFlow.downstream == null ? exteriorDirection(parent)
                : direction(parent.tile, parentFlow.downstream.tile);
        Point parentExit = parentFlow.exit;
        int localX = Math.floorMod(cell.tile.x(), factor), localZ = Math.floorMod(cell.tile.z(), factor);
        int tangentSlot = direction.x != 0
                ? slot(parentExit.z(), parent.tile.z(), size(parent.level), size(cell.level), factor)
                : slot(parentExit.x(), parent.tile.x(), size(parent.level), size(cell.level), factor);
        int sinkX = direction.x < 0 ? 0 : direction.x > 0 ? factor - 1 : tangentSlot;
        int sinkZ = direction.z < 0 ? 0 : direction.z > 0 ? factor - 1 : tangentSlot;
        int distance = Math.abs(localX - sinkX) + Math.abs(localZ - sinkZ);
        long rank = parentFlow.rank * 32 + distance;
        Cell downstream;
        Point exit;
        if (distance == 0) {
            Tile next = new Tile(cell.tile.x() + direction.x, cell.tile.z() + direction.z);
            downstream = parentFlow.downstream == null ? null : new Cell(cell.level, next);
            exit = parentExit; // exact inherited point, not a second random approximation
        } else {
            int dx = Integer.signum(sinkX - localX), dz = Integer.signum(sinkZ - localZ);
            if (dx != 0 && dz != 0) {
                if ((cellHash(cell, 0x524f555445L) & 1) == 0) dz = 0;
                else dx = 0;
            }
            downstream = new Cell(cell.level, new Tile(cell.tile.x() + dx, cell.tile.z() + dz));
            exit = localPortal(cell, downstream).crossing;
        }
        return new Flow(cell, downstream, anchor, exit, rank);
    }

    public Portal boundary(Cell a, Cell b) {
        requireInside(a); requireInside(b);
        if (a.level != b.level || distance(a.tile, b.tile) != 1)
            throw new IllegalArgumentException("Cells must share a same-level edge");
        if (a.level == 0) {
            Boundary base = atlas.boundary(a.tile, b.tile);
            return new Portal(base.id(), new Cell(0, base.lowKey()), new Cell(0, base.highKey()), base.kind(),
                    base.crossing(), base.tangent(), base.upstream() == null ? null : new Cell(0, base.upstream()),
                    base.downstream() == null ? null : new Cell(0, base.downstream()));
        }
        Flow af = flow(a), bf = flow(b);
        Cell upstream = b.equals(af.downstream) ? a : a.equals(bf.downstream) ? b : null;
        Cell downstream = upstream == null ? null : upstream.equals(a) ? b : a;
        Portal own = localPortal(a, b);
        if (upstream != null && !parent(a).equals(parent(b))) {
            Portal inherited = boundary(parent(a), parent(b));
            if (inherited.kind != BoundaryKind.DRAINAGE)
                throw new IllegalStateException("Child stream crossed a parent divide");
            return new Portal(own.id, own.low, own.high, BoundaryKind.DRAINAGE,
                    inherited.crossing, inherited.tangent, upstream, downstream);
        }
        return new Portal(own.id, own.low, own.high, upstream == null ? BoundaryKind.DIVIDE : BoundaryKind.DRAINAGE,
                own.crossing, own.tangent, upstream, downstream);
    }

    public Cell parent(Cell cell) {
        if (cell.level == 0) throw new IllegalArgumentException("World node has no hierarchy parent");
        int factor = factor(cell.level);
        return new Cell(cell.level - 1, new Tile(Math.floorDiv(cell.tile.x(), factor), Math.floorDiv(cell.tile.z(), factor)));
    }

    public boolean contains(Cell cell) {
        int divisor = atlas.grid().tileSize() / size(cell.level);
        return atlas.grid().contains(new Tile(Math.floorDiv(cell.tile.x(), divisor), Math.floorDiv(cell.tile.z(), divisor)));
    }

    private Point anchor(Cell cell) {
        long key = cellHash(cell, 0x414e43484f52L);
        double x = .23 + .54 * unit(key), z = .23 + .54 * unit(mix(key));
        return new Point((cell.tile.x() + x) * size(cell.level), (cell.tile.z() + z) * size(cell.level));
    }

    private Portal localPortal(Cell a, Cell b) {
        Cell low = compare(a.tile, b.tile) < 0 ? a : b;
        Cell high = low.equals(a) ? b : a;
        boolean vertical = low.tile.x() != high.tile.x();
        long id = cellHash(low, vertical ? 0x4544474558L : 0x454447455aL);
        double t = .2 + .6 * unit(id), bend = .4 * (unit(mix(id)) - .5);
        Point crossing = vertical
                ? new Point((double) high.tile.x() * size(a.level), (low.tile.z() + t) * size(a.level))
                : new Point((low.tile.x() + t) * size(a.level), (double) high.tile.z() * size(a.level));
        Point tangent = vertical ? new Point(Math.cos(bend), Math.sin(bend)) : new Point(Math.sin(bend), Math.cos(bend));
        return new Portal(id, low, high, BoundaryKind.DIVIDE, crossing, tangent, null, null);
    }

    private Point externalPoint(Cell root) {
        Direction d = exteriorDirection(root);
        double t = .2 + .6 * unit(cellHash(root, 0x45585445524e414cL));
        return new Point((root.tile.x() + (d.x < 0 ? 0 : d.x > 0 ? 1 : t)) * size(root.level),
                (root.tile.z() + (d.z < 0 ? 0 : d.z > 0 ? 1 : t)) * size(root.level));
    }

    private Direction exteriorDirection(Cell cell) {
        int factor = atlas.grid().tileSize() / size(cell.level);
        int minX = atlas.grid().minTileX() * factor, minZ = atlas.grid().minTileZ() * factor;
        int maxX = (atlas.grid().minTileX() + atlas.grid().width()) * factor - 1;
        int maxZ = (atlas.grid().minTileZ() + atlas.grid().height()) * factor - 1;
        if (cell.tile.x() == minX) return new Direction(-1, 0);
        if (cell.tile.x() == maxX) return new Direction(1, 0);
        if (cell.tile.z() == minZ) return new Direction(0, -1);
        if (cell.tile.z() == maxZ) return new Direction(0, 1);
        throw new IllegalStateException("Internal cell claimed an external terminal");
    }

    private void requireInside(Cell cell) {
        if (!contains(cell)) throw new IllegalArgumentException("Hierarchy cell outside atlas");
    }
    private long cellHash(Cell cell, long salt) {
        return mix(atlas.cornerId(cell.tile.x(), cell.tile.z()) ^ salt ^ ((long) cell.level << 56));
    }
    private static int slot(double position, int parentIndex, int parentSize, int childSize, int factor) {
        int slot = (int) Math.floor((position - (double) parentIndex * parentSize) / childSize);
        if (slot < 0 || slot >= factor) throw new IllegalStateException("Parent portal outside child edge");
        return slot;
    }
    private static int factor(int level) { return level == 3 ? 8 : 4; }
    private static int compare(Tile a, Tile b) { int x = Integer.compare(a.x(), b.x()); return x == 0 ? Integer.compare(a.z(), b.z()) : x; }
    private static long distance(Tile a, Tile b) { return Math.abs((long) a.x() - b.x()) + Math.abs((long) a.z() - b.z()); }
    private static Direction direction(Tile a, Tile b) {
        if (distance(a, b) != 1) throw new IllegalStateException("Nonadjacent parent flow");
        return new Direction(b.x() - a.x(), b.z() - a.z());
    }
    private static double unit(long value) { return (value >>> 11) * 0x1.0p-53; }
    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
