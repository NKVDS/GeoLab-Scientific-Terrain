package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Exact immutable 16x16 final columns; a snapshot is not itself a write permit. */
public final class ChunkColumnSnapshot {
    public enum Representation { HEIGHTFIELD, MULTI_LAYER }
    public enum Occupancy { SUBSTRATE, DEPOSIT, WATER, AIR, SNOW }
    public record Interval(int minY, int maxY, Occupancy occupancy,
                           SpatialMetreMaterialLedger.DepositMaterial material) {
        public Interval {
            if (minY > maxY || occupancy == null || (occupancy == Occupancy.DEPOSIT) != (material != null))
                throw new IllegalArgumentException("Invalid approved occupancy interval");
        }
    }
    private final NativeMetreColumnSource owner;
    private final Object worldOwner;
    private final ApprovedPlanProvider.ApprovalHandle approval;
    /** Optional root publication authority for a cached regional child. */
    private final Runnable parentApprovalCheck;
    private final Consumer<Runnable> parentWriteLease;
    private final String recipeFingerprint;
    private final int chunkX, chunkZ, minY, maxYExclusive;
    private final NativeMetreColumnSource.Column[] columns;
    /** Precomputed solid tops for the heightfield Y hot path. Presence remains in columns[]. */
    private final int[] solidTops;
    private final List<List<Interval>> intervals;
    private final long retainedBytes;
    private final Representation representation;
    private final int highestOccupiedY;

    ChunkColumnSnapshot(NativeMetreColumnSource owner, ApprovedPlanProvider.ApprovalHandle approval,
            String recipeFingerprint, int chunkX, int chunkZ, int minY, int maxYExclusive,
            NativeMetreColumnSource.Column[] columns) {
        if (owner == null || approval == null || recipeFingerprint == null || columns.length != 256
                || minY >= maxYExclusive)
            throw new IllegalArgumentException("Missing approved chunk snapshot context");
        this.owner = owner; this.approval = approval; this.recipeFingerprint = recipeFingerprint;
        this.parentApprovalCheck = null;
        this.parentWriteLease = null;
        this.worldOwner = owner;
        this.chunkX = chunkX; this.chunkZ = chunkZ; this.minY = minY; this.maxYExclusive = maxYExclusive;
        this.columns = columns.clone();
        this.solidTops = new int[256];
        for (int i = 0; i < this.columns.length; i++) {
            var column = this.columns[i];
            this.solidTops[i] = column == null ? 0 : column.solidTopY();
        }
        this.representation = Representation.HEIGHTFIELD;
        var allIntervals = new ArrayList<List<Interval>>(256);
        long bytes = 128 + 256L * 16;
        for (var column : this.columns) {
            if (column == null) { allIntervals.add(List.of()); continue; }
            if (column.substrateTopY() < minY || column.solidTopY() >= maxYExclusive
                    || (column.waterFirstAirY().isPresent() && column.waterFirstAirY().getAsInt() > maxYExclusive))
                throw new IllegalStateException("Approved column exceeds the scientific recipe envelope");
            var spans = new ArrayList<Interval>();
            spans.add(new Interval(minY, column.substrateTopY(), Occupancy.SUBSTRATE, null));
            for (var deposit : column.deposits())
                spans.add(new Interval(deposit.minY(), deposit.maxY(), Occupancy.DEPOSIT, deposit.material()));
            if(column.snowLayers()>0)
                spans.add(new Interval(column.solidTopY(),column.solidTopY(),Occupancy.SNOW,null));
            int firstAir = Math.addExact(column.solidTopY(), 1);
            if (column.waterFirstAirY().isPresent()) {
                firstAir = column.waterFirstAirY().getAsInt();
                spans.add(new Interval(Math.addExact(column.solidTopY(), 1), firstAir - 1, Occupancy.WATER, null));
            }
            if (firstAir < maxYExclusive)
                spans.add(new Interval(firstAir, maxYExclusive - 1, Occupancy.AIR, null));
            allIntervals.add(List.copyOf(spans));
            // Conservative fixed-layout accounting, including the retained column,
            // optional water value, list backing arrays and frozen deposit records.
            bytes += 128 + spans.size() * 64L + column.deposits().size() * 96L + column.rocks().size()*256L+(column.seasonal()==null?0:192L);
        }
        this.intervals = List.copyOf(allIntervals);
        this.retainedBytes = bytes;
        this.highestOccupiedY = highestOccupied(allIntervals, minY);
    }

    private ChunkColumnSnapshot(ChunkColumnSnapshot snapshot, Object worldOwner,
            Runnable parentApprovalCheck, Consumer<Runnable> parentWriteLease) {
        this.owner = snapshot.owner; this.approval = snapshot.approval; this.worldOwner = worldOwner;
        this.parentApprovalCheck = parentApprovalCheck;
        this.parentWriteLease = parentWriteLease;
        this.recipeFingerprint = snapshot.recipeFingerprint;
        this.chunkX = snapshot.chunkX; this.chunkZ = snapshot.chunkZ;
        this.minY = snapshot.minY; this.maxYExclusive = snapshot.maxYExclusive;
        this.columns = snapshot.columns; this.solidTops = snapshot.solidTops; this.intervals = snapshot.intervals;
        this.retainedBytes = snapshot.retainedBytes;
        this.representation = snapshot.representation; this.highestOccupiedY = snapshot.highestOccupiedY;
    }

    /** Model-only multi-layer snapshot; it cannot authorize unapproved world mutations. */
    public static ChunkColumnSnapshot immutableIntervals(int chunkX, int chunkZ, int minY, int maxYExclusive,
            List<List<Interval>> columns) {
        return new ChunkColumnSnapshot(chunkX, chunkZ, minY, maxYExclusive, columns);
    }

    private ChunkColumnSnapshot(int chunkX, int chunkZ, int minY, int maxYExclusive, List<List<Interval>> columns) {
        if (columns == null || columns.size() != 256 || minY >= maxYExclusive)
            throw new IllegalArgumentException("Invalid immutable interval snapshot envelope");
        this.owner = null; this.approval = null; this.worldOwner = new Object();
        this.parentApprovalCheck = null; this.parentWriteLease = null;
        this.recipeFingerprint = "unapproved-interval-model";
        this.chunkX = chunkX; this.chunkZ = chunkZ; this.minY = minY; this.maxYExclusive = maxYExclusive;
        this.columns = null; this.solidTops = null; this.representation = Representation.MULTI_LAYER;
        var copied = new ArrayList<List<Interval>>(256);
        long bytes = 128 + 256L * 8;
        for (var column : columns) {
            var spans = List.copyOf(column);
            long nextY = minY;
            for (var span : spans) {
                if (span.minY() != nextY || span.maxY() >= maxYExclusive)
                    throw new IllegalArgumentException("Intervals must cover the envelope without gaps or overlap");
                nextY = (long) span.maxY() + 1;
            }
            if (!spans.isEmpty() && nextY != maxYExclusive)
                throw new IllegalArgumentException("Nonempty interval columns must cover the whole envelope");
            copied.add(spans); bytes += 32 + spans.size() * 64L;
        }
        this.intervals = List.copyOf(copied); this.retainedBytes = bytes;
        this.highestOccupiedY = highestOccupied(copied, minY);
    }
    ChunkColumnSnapshot forWorld(Object worldOwner) {
        if (worldOwner == null) throw new IllegalArgumentException("Missing owning world publication");
        if (this.worldOwner == worldOwner) return this;
        return new ChunkColumnSnapshot(this, worldOwner, parentApprovalCheck, parentWriteLease);
    }
    /**
     * Tags a child-region snapshot with the root publication authority.  A
     * child has its own provider for candidate validation, but it must never
     * outlive the root world approval that admitted it.
     */
    ChunkColumnSnapshot forWorld(Object worldOwner, Runnable parentApprovalCheck,
            Consumer<Runnable> parentWriteLease) {
        if (worldOwner == null || parentApprovalCheck == null || parentWriteLease == null)
            throw new IllegalArgumentException("Missing root publication read/write authority");
        return new ChunkColumnSnapshot(this, worldOwner, parentApprovalCheck, parentWriteLease);
    }
    public void requireWorldOwner(Object expected) {
        if (worldOwner != expected) throw new IllegalStateException("Chunk snapshot belongs to another world publication");
        requireLive();
    }

    public int chunkX() { return chunkX; }
    public int chunkZ() { return chunkZ; }
    public int minY() { return minY; }
    public int maxYExclusive() { return maxYExclusive; }
    public long approvalEpoch() { return approval == null ? 0 : approval.epoch(); }
    public String recipeFingerprint() { return recipeFingerprint; }
    public long retainedBytes() { return retainedBytes; }
    public void requireLive() {
        if (approval != null) approval.requireCurrent();
        if (parentApprovalCheck != null) parentApprovalCheck.run();
    }
    public Representation representation() { return representation; }
    public void requireHeightfield() {
        requireLive();
        if (representation != Representation.HEIGHTFIELD)
            throw new UnsupportedOperationException("Multi-layer occupancy cannot dispatch through a heightfield writer");
    }
    /** For an empty snapshot this returns minY-1 (the supported world envelope cannot overflow). */
    public int highestOccupiedY() { requireLive(); return highestOccupiedY; }
    public boolean isVoid(int localX, int localZ) {
        requireLive();
        int index = index(localX, localZ);
        if (representation == Representation.HEIGHTFIELD) return columns[index] == null;
        for (var span : intervals.get(index)) if (span.occupancy() != Occupancy.AIR) return false;
        return true;
    }
    /** Exact occupied-solid-or-water intersection; AIR-only sections are proven empty. */
    public boolean hasOccupiedY(int firstY, int endYExclusive) {
        requireLive();
        if (firstY >= endYExclusive) throw new IllegalArgumentException("Empty/reversed occupancy query");
        if (endYExclusive <= minY || firstY >= maxYExclusive || firstY > highestOccupiedY) return false;
        if (representation == Representation.HEIGHTFIELD) return highestOccupiedY >= minY;
        for (var column : intervals) for (var span : column)
            if (span.occupancy() != Occupancy.AIR && span.minY() < endYExclusive && span.maxY() >= firstY) return true;
        return false;
    }

    public boolean contains(int x, int z) {
        return Math.floorDiv(x, 16) == chunkX && Math.floorDiv(z, 16) == chunkZ;
    }

    public NativeMetreColumnSource.Column column(int localX, int localZ) {
        requireHeightfield();
        return rawColumn(index(localX, localZ));
    }

    public NativeMetreColumnSource.Column columnAt(int x, int z) {
        return column(Math.floorMod(requireX(x, z), 16), Math.floorMod(z, 16));
    }

    /** No lookup, parsing, column construction or monitor acquisition in this Y path. */
    public double density(int x, int y, int z) {
        requireLive();
        requireX(x, z);
        int index = Math.floorMod(z, 16) * 16 + Math.floorMod(x, 16);
        if (representation == Representation.HEIGHTFIELD) {
            if (columns[index] == null) return -1;
            return solidTops[index] + 0.5 - y;
        }
        double distance = Double.POSITIVE_INFINITY;
        for (var interval : intervals.get(index)) {
            if (interval.occupancy() != Occupancy.SUBSTRATE && interval.occupancy() != Occupancy.DEPOSIT && interval.occupancy()!=Occupancy.SNOW) continue;
            double below = y - ((double) interval.minY() - .5), above = interval.maxY() + .5 - y;
            if (below > 0 && above > 0) return Math.min(below, above);
            distance = Math.min(distance, Math.min(Math.abs(below), Math.abs(above)));
        }
        return distance == Double.POSITIVE_INFINITY ? -1 : -distance;
    }

    public List<Interval> intervals(int localX, int localZ) {
        requireLive();
        int index = index(localX, localZ);
        if (representation == Representation.HEIGHTFIELD) rawColumn(index);
        return intervals.get(index);
    }

    public void withWriteLease(Runnable writes) {
        if (approval == null) throw new IllegalStateException("Unapproved interval snapshot cannot authorize world writes");
        if (writes == null) throw new IllegalArgumentException("Missing approved writes");
        if (parentWriteLease == null) approval.withWriteLease(writes);
        else parentWriteLease.accept(() -> approval.withWriteLease(writes));
    }
    boolean belongsTo(NativeMetreColumnSource source) { return owner == source; }

    private NativeMetreColumnSource.Column rawColumn(int index) {
        var column = columns[index];
        if (column == null) throw new IllegalArgumentException("Outside selected actual support; no legacy fallback");
        return column;
    }
    private int requireX(int x, int z) {
        if (!contains(x, z)) throw new IllegalArgumentException("Column belongs to another chunk snapshot");
        return x;
    }
    private static int index(int x, int z) {
        if (x < 0 || x >= 16 || z < 0 || z >= 16)
            throw new IllegalArgumentException("Column local coordinates must be in 0..15");
        return z * 16 + x;
    }
    private static int highestOccupied(List<List<Interval>> columns, int minY) {
        int highest = Math.subtractExact(minY, 1);
        for (var column : columns) for (var interval : column)
            if (interval.occupancy() != Occupancy.AIR) highest = Math.max(highest, interval.maxY());
        return highest;
    }
}
