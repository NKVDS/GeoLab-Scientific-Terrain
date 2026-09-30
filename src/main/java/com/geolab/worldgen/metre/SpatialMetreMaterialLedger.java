package com.geolab.worldgen.metre;

import com.geolab.worldgen.v3.MaterialLedger;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.BitSet;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bounded, planning-only material evidence for one frozen metre patch.
 *
 * <p>This is deliberately not a block-realization certificate.  It records
 * an explicit, independently named material observation for every sampled
 * column in the patch.  The dry patch fingerprint and support are part of the
 * ledger identity, so a ledger cannot be moved to another candidate or used
 * after the sampled surface changes.</p>
 */
public final class SpatialMetreMaterialLedger {
    public static final String VERSION = "spatial-metre-material-witness-v3";

    /** One material class observed in a bounded patch. */
    public record Entry(String materialId, String evidenceId, long columns, long solidVolume) {
        public Entry {
            text(materialId, "material identity");
            text(evidenceId, "material evidence identity");
            if (columns < 1 || solidVolume < 1)
                throw new IllegalArgumentException("Material witness entries must have positive columns and volume");
        }
    }

    /** Sampled final top of a deposit in native metre coordinates, above its frozen dry base. */
    @FunctionalInterface public interface DepositTop { double surfaceY(int x, int z); }

    /** Explicit stable vanilla block proxies; no falling-block or random lithology substitution. */
    public enum DepositMaterial {
        CLAY("minecraft:clay"), COBBLESTONE("minecraft:cobblestone"),
        ANDESITE("minecraft:andesite"), COARSE_DIRT("minecraft:coarse_dirt");
        private final String blockId;
        DepositMaterial(String blockId) { this.blockId = blockId; }
        public String blockId() { return blockId; }
    }

    /** Frozen inclusive deposited block interval, including source and geometry provenance. */
    public record DepositLayer(int minY, int maxY, DepositMaterial material,
                               ExhibitSelection.Resource source, String depositId, String geometryRelation) {
        public DepositLayer {
            if (minY > maxY || material == null || source == null
                    || source.unit() != ExhibitSelection.Unit.SOLID_ROCK_VOLUME)
                throw new IllegalArgumentException("Invalid frozen deposit interval");
            text(depositId, "deposit identity"); text(geometryRelation, "deposit geometry relation");
        }
    }

    /** A measured deposit, never a requested amount or a newly invented source credit. */
    public static final class DepositDebit {
        private final String id, dryFingerprint, geometryRelation;
        private final StagedMetrePatch.Bounds support;
        private final ExhibitSelection.Resource source;
        private final long bulkCubicMetres, solidCubicMetres;
        private final double voidFraction, maxSurfaceY;
        private final DepositMaterial material;
        private final double[] surfaces;
        private final int[] baseTops;
        private final BitSet occupied;

        private DepositDebit(String id, StagedMetrePatch dry, ExhibitSelection.Resource source,
                             long bulk, double porosity, double maxSurfaceY, DepositMaterial material,
                             double[] surfaces, int[] baseTops, BitSet occupied, String geometryFingerprint) {
            this.id = id; this.support = dry.bounds(); this.dryFingerprint = dry.witness().patchFingerprint();
            this.source = source; this.bulkCubicMetres = bulk; this.voidFraction = porosity;
            this.solidCubicMetres = MetreErosionInventory.solidDebit(bulk, porosity);
            this.maxSurfaceY = maxSurfaceY; this.material = material;
            this.surfaces = surfaces.clone(); this.baseTops = baseTops.clone();
            this.occupied = (BitSet) occupied.clone();
            this.geometryRelation = "geolab:staged-metre-deposit/" + geometryFingerprint;
        }
        public String id() { return id; }
        public ExhibitSelection.Resource source() { return source; }
        public long bulkCubicMetres() { return bulkCubicMetres; }
        public long solidCubicMetres() { return solidCubicMetres; }
        public double voidFraction() { return voidFraction; }
        public double maxSurfaceY() { return maxSurfaceY; }
        public DepositMaterial material() { return material; }
        public String geometryRelation() { return geometryRelation; }
        private int index(int x, int z) {
            long dx = (long) x - support.minX(), dz = (long) z - support.minZ();
            if (dx < 0 || dz < 0 || dx >= support.width() || dz >= support.depth())
                throw new IllegalArgumentException("Outside frozen deposit support");
            return Math.toIntExact(dz * support.width() + dx);
        }
        private DepositLayer layer(int index) {
            return new DepositLayer(Math.addExact(baseTops[index], 1), (int) Math.floor(surfaces[index]),
                    material, source, id, geometryRelation);
        }
    }

    /**
     * Freeze every metre column's final deposit top and measure actual bulk above the dry base.
     * Debit rounds solid demand up; no source volume is inferred from these measurements.
     */
    public static DepositDebit sampleDeposit(StagedMetrePatch dry, String id, ExhibitSelection.Resource source,
                                            DepositMaterial material, double voidFraction, DepositTop top, int maximumColumns) {
        Objects.requireNonNull(dry, "dry"); text(id, "deposit identity"); Objects.requireNonNull(top, "deposit geometry");
        Objects.requireNonNull(material, "explicit deposit block material");
        if (source == null || source.unit() != ExhibitSelection.Unit.SOLID_ROCK_VOLUME)
            throw new IllegalArgumentException("Deposit must name a solid-rock transport source");
        MetreErosionInventory.solidDebit(0, voidFraction);
        var bounds = dry.bounds();
        long columns = Math.multiplyExact((long) bounds.width(), bounds.depth());
        if (maximumColumns < 1 || columns > maximumColumns || columns > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Deposit measurement budget exhausted");
        List<String> identity = new ArrayList<>(List.of(VERSION, id, dry.witness().patchFingerprint(),
                bounds.toString(), source.sourceId(), source.unit().toString(), material.blockId(), Double.toString(voidFraction)));
        long bulk = 0; double maxSurfaceY = Double.NEGATIVE_INFINITY; BitSet occupied = new BitSet((int) columns);
        double[] surfaces = new double[(int) columns]; int[] baseTops = new int[(int) columns];
        for (int dz = 0; dz < bounds.depth(); dz++) for (int dx = 0; dx < bounds.width(); dx++) {
            int x = bounds.minX() + dx, z = bounds.minZ() + dz;
            double base = dry.stagedHeight(x, z), surface = top.surfaceY(x, z);
            if (!Double.isFinite(surface) || surface < base
                    || surface < Integer.MIN_VALUE || surface > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid final metre deposit top");
            long thickness = (long) Math.floor(surface) - (long) Math.floor(base);
            bulk = Math.addExact(bulk, thickness);
            maxSurfaceY = Math.max(maxSurfaceY, surface);
            int index = dz * bounds.width() + dx;
            surfaces[index] = surface; baseTops[index] = (int) Math.floor(base);
            if (thickness > 0) occupied.set(index);
            identity.add(Double.toString(surface));
        }
        if (bulk < 1) throw new IllegalArgumentException("Empty measured deposit; use no debit instead");
        return new DepositDebit(id, dry, source, bulk, voidFraction, maxSurfaceY, material,
                surfaces, baseTops, occupied, digest(identity.toArray(String[]::new)));
    }

    private final StagedMetrePatch.Bounds support;
    private final String dryFingerprint;
    private final List<Entry> entries;
    private final List<DepositDebit> deposits;
    private final Map<ExhibitSelection.Resource, Long> demand;
    private final String fingerprint;

    /**
     * Creates a complete material witness for {@code support}.  Entries are
     * sorted by material identity; their columns must cover the support once
     * and only once.
     */
    public SpatialMetreMaterialLedger(StagedMetrePatch.Bounds support, String dryFingerprint,
                                      List<Entry> entries) {
        this(support, dryFingerprint, entries, List.of());
    }

    public SpatialMetreMaterialLedger(StagedMetrePatch.Bounds support, String dryFingerprint,
                                      List<Entry> entries, List<DepositDebit> deposits) {
        this.support = Objects.requireNonNull(support, "support");
        text(dryFingerprint, "dry geometry fingerprint");
        if (entries == null || entries.isEmpty())
            throw new IllegalArgumentException("Missing bounded material witness entries");
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing(Entry::materialId).thenComparing(Entry::evidenceId));
        Set<String> materials = new HashSet<>();
        long covered = 0;
        for (Entry entry : sorted) {
            if (!materials.add(entry.materialId()))
                throw new IllegalArgumentException("Duplicate material identity in bounded witness: " + entry.materialId());
            covered = Math.addExact(covered, entry.columns());
        }
        long expected = Math.multiplyExact((long) support.width(), (long) support.depth());
        if (covered != expected)
            throw new IllegalArgumentException("Material witness must cover every bounded metre column exactly once");
        this.dryFingerprint = dryFingerprint;
        this.entries = List.copyOf(sorted);
        List<DepositDebit> sortedDeposits = new ArrayList<>(List.copyOf(deposits));
        sortedDeposits.sort(Comparator.comparing(DepositDebit::id));
        Set<String> depositIds = new HashSet<>(); BitSet occupied = new BitSet();
        Map<ExhibitSelection.Resource, Long> debits = new TreeMap<>(Comparator.comparing(ExhibitSelection.Resource::sourceId)
                .thenComparing(r -> r.unit().toString()));
        for (DepositDebit deposit : sortedDeposits) {
            if (!depositIds.add(deposit.id) || !support.equals(deposit.support)
                    || !dryFingerprint.equals(deposit.dryFingerprint) || occupied.intersects(deposit.occupied))
                throw new IllegalArgumentException("Duplicate, overlapping or unbound deposit geometry");
            occupied.or(deposit.occupied);
            debits.merge(deposit.source, deposit.solidCubicMetres, Math::addExact);
        }
        this.deposits = List.copyOf(sortedDeposits); this.demand = Map.copyOf(debits);
        List<String> identity = new ArrayList<>();
        identity.add(VERSION);
        identity.add(support.toString());
        identity.add(dryFingerprint);
        for (Entry entry : this.entries) {
            identity.add(entry.materialId());
            identity.add(entry.evidenceId());
            identity.add(Long.toString(entry.columns()));
            identity.add(Long.toString(entry.solidVolume()));
        }
        for (DepositDebit deposit : this.deposits) {
            identity.add(deposit.id()); identity.add(deposit.geometryRelation());
            identity.add(deposit.source().sourceId()); identity.add(deposit.source().unit().toString());
            identity.add(Long.toString(deposit.bulkCubicMetres()));
            identity.add(Long.toString(deposit.solidCubicMetres()));
            identity.add(Double.toString(deposit.voidFraction()));
            identity.add(deposit.material().blockId());
        }
        this.fingerprint = digest(identity.toArray(String[]::new));
    }

    /** Convenience constructor that binds a witness directly to a sampled patch. */
    public static SpatialMetreMaterialLedger forPatch(StagedMetrePatch dry, List<Entry> entries) {
        Objects.requireNonNull(dry, "dry");
        return new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), entries);
    }

    public StagedMetrePatch.Bounds support() { return support; }
    public static SpatialMetreMaterialLedger forPatch(StagedMetrePatch dry, List<Entry> entries, List<DepositDebit> deposits) {
        Objects.requireNonNull(dry, "dry");
        return new SpatialMetreMaterialLedger(dry.bounds(), dry.witness().patchFingerprint(), entries, deposits);
    }

    public String dryFingerprint() { return dryFingerprint; }
    public List<Entry> entries() { return entries; }
    public List<DepositDebit> deposits() { return deposits; }
    public Map<ExhibitSelection.Resource, Long> demand() { return demand; }
    public List<DepositLayer> layersAt(int x, int z) {
        for (DepositDebit deposit : deposits) {
            int index = deposit.index(x, z);
            if (deposit.occupied.get(index)) return List.of(deposit.layer(index));
        }
        return List.of();
    }
    public double finalSurfaceY(StagedMetrePatch dry, int x, int z) {
        if (!binds(dry)) throw new IllegalArgumentException("Final deposit surface needs the exact dry witness");
        for (DepositDebit deposit : deposits) {
            int index = deposit.index(x, z);
            if (deposit.occupied.get(index)) return deposit.surfaces[index];
        }
        return dry.stagedHeight(x, z);
    }
    public String fingerprint() { return fingerprint; }
    public String geometryRelation() { return "geolab:staged-metre-material/" + fingerprint; }

    /** True only when this complete ledger belongs to the exact sampled patch. */
    public boolean binds(StagedMetrePatch dry) {
        return dry != null && support.equals(dry.bounds())
                && dryFingerprint.equals(dry.witness().patchFingerprint());
    }

    /** Stable summary carried into the approval witness record. */
    public String summary() {
        return VERSION + "[support=" + support + ",dry=" + dryFingerprint
                + ",fingerprint=" + fingerprint + ",columns=" + coveredColumns() + "]";
    }

    public long coveredColumns() {
        return entries.stream().mapToLong(Entry::columns).sum();
    }

    /**
     * In-place material observations are not mobilized transport stock. This view therefore
     * has zero credits. Only an independently sampled MetreErosionInventory may credit supply.
     */
    public MaterialLedger ledger() {
        return new MaterialLedger();
    }

    @Override public String toString() { return summary(); }

    private static void text(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + label);
    }

    private static String digest(String... values) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
                hash.update(bytes);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
