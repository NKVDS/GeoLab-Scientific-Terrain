package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.v3.MaterialLedger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bridges frozen one-metre erosion samples to the existing material ledger
 * and exhibit solver. Supply is a measured removal, independent of candidate
 * demand. Removed integer voxels may never overlap, even under different
 * names or patch fingerprints. Sequential cuts may share horizontal support
 * when their removed vertical intervals only touch. No demand-sized top-up.
 *
 * This inventory belongs to the frozen substrate stage. The caller must bind
 * the referenced geometry into the approved plan and explicitly account for
 * subsequent alterations/exports; it is not a certificate of final blocks.
 */
public final class MetreErosionInventory {
    public static final long DEFAULT_MAXIMUM_WORK = 64_000_000;
    public record Source(String id, StagedMetrePatch patch, com.geolab.worldgen.geology.SourcedRockInventory particles) {
        public Source(String id,StagedMetrePatch patch){this(id,patch,com.geolab.worldgen.geology.SourcedRockInventory.measure(patch).orElse(null));}
        public Source {
            if (id == null || id.isBlank() || patch == null)
                throw new IllegalArgumentException("Measured erosion source required");
            if(particles!=null&&!particles.patchFingerprint().equals(patch.witness().patchFingerprint()))throw new IllegalArgumentException("Foreign geological source evidence");
            if(particles==null&&patch.lineage().flatMap(l->l.environment().geology()).isPresent())throw new IllegalArgumentException("Cannot drop geological particle source");
        }
        public ExhibitSelection.Resource resource() {
            return new ExhibitSelection.Resource(id + "/" + patch.witness().patchFingerprint(),
                    ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        }
        public long solidCubicMetres() { return particles==null?patch.witness().removedCubicMetres():particles.creditedSolidM3(); }
        public java.util.Optional<com.geolab.worldgen.geology.SourcedRockInventory> geologicalParticles(){return java.util.Optional.ofNullable(particles);}
        public String geometryRelation() { return patch.geometryRelation(); }
        @Override public String toString(){String old="Source[id="+id+", patch="+patch;return old+(particles==null?"]":", particles="+particles.fingerprint()+"]");}
    }
    private final List<Source> sources;
    private final Map<ExhibitSelection.Resource, Long> supplies;
    private final long totalSolidCubicMetres;

    public MetreErosionInventory(List<Source> input) {
        this(input, DEFAULT_MAXIMUM_WORK);
    }

    /**
     * Work units include source columns, source-pair bound comparisons, and
     * shared columns inspected for removed-voxel overlap. The complete upper
     * bound is checked before geometry scans; exhaustion is unknown, not safe.
     */
    public MetreErosionInventory(List<Source> input, long maximumWork) {
        if (input == null || input.isEmpty())
            throw new IllegalArgumentException("Missing source geometry");
        if (maximumWork < 1) throw new IllegalArgumentException("Positive inventory work limit required");
        long count = input.size();
        long pairWork = count * (count - 1) / 2;
        if (count > maximumWork || pairWork > maximumWork) throw exhausted();
        if (input.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("Missing source geometry");
        List<Source> sorted = new ArrayList<>(input);
        sorted.sort(Comparator.comparing(Source::id));
        long work = pairWork;
        long declaredTotal = 0;
        for (int i = 0; i < sorted.size(); i++) {
            Source source = sorted.get(i);
            long columns = (long) source.patch.bounds().width() * source.patch.bounds().depth();
            if (source.solidCubicMetres() < 0 || source.patch.witness().columns() != columns)
                throw new IllegalArgumentException("Incomplete one-block erosion witness");
            declaredTotal = checkedStockSum(declaredTotal, source.solidCubicMetres());
            work = boundedWork(work, columns, maximumWork);
            if (i > 0 && sorted.get(i - 1).id.equals(source.id))
                throw new IllegalArgumentException("Material source counted twice: " + source.id);
            for (int j = 0; j < i; j++)
                work = boundedWork(work, sharedColumns(source.patch.bounds(), sorted.get(j).patch.bounds()), maximumWork);
        }
        Map<ExhibitSelection.Resource, Long> credits = new LinkedHashMap<>();
        long measuredTotal = 0;
        for (int i = 0; i < sorted.size(); i++) {
            Source s = sorted.get(i);
            long measured = 0;
            var bounds = s.patch.bounds();
            for (int dz = 0; dz < bounds.depth(); dz++) for (int dx = 0; dx < bounds.width(); dx++) {
                int x = bounds.minX() + dx, z = bounds.minZ() + dz;
                long low = bottom(s.patch, x, z), high = top(s.patch, x, z);
                if (low > high) throw new IllegalArgumentException("Erosion column invents material");
                measured = checkedStockSum(measured, high - low);
            }
            if (measured != s.patch.witness().removedCubicMetres())
                throw new IllegalArgumentException("Erosion witness volume differs from actual removed integer voxels");
            long credit=s.solidCubicMetres();
            if(s.particles!=null&&s.particles.removedVoxels()!=measured)throw new IllegalArgumentException("Geological particle intervals differ from measured cut");
            measuredTotal = checkedStockSum(measuredTotal, credit);
            for (int j = 0; j < i; j++) {
                Source prior = sorted.get(j);
                if (removedVoxelsOverlap(prior.patch, s.patch))
                    throw new IllegalArgumentException("Material source counted twice: " + s.id);
            }
            credits.put(s.resource(), credit);
        }
        if (declaredTotal != measuredTotal) throw new IllegalArgumentException("Measured stock does not reconcile");
        sources = List.copyOf(sorted); supplies = java.util.Collections.unmodifiableMap(credits);
        totalSolidCubicMetres = measuredTotal;
    }
    public List<Source> sources() { return sources; }
    public Map<ExhibitSelection.Resource, Long> supplies() { return supplies; }
    public long totalSolidCubicMetres() { return totalSolidCubicMetres; }
    public MaterialLedger ledger() {
        MaterialLedger ledger = new MaterialLedger();
        for (Source source : sources) {
            // The legacy ledger uses doubles. Refuse conversion that would
            // round measured integer stock into a larger or smaller credit.
            double solid = source.solidCubicMetres();
            if (new java.math.BigDecimal(solid).compareTo(java.math.BigDecimal.valueOf(source.solidCubicMetres())) != 0)
                throw new IllegalArgumentException("Measured stock cannot be represented exactly by the double ledger");
            ledger.credit(new MaterialLedger.Source(source.resource().sourceId(), "one_metre_quantized_erosion", solid));
        }
        return ledger;
    }
    /** Exact decimal conversion rounds debit up, never inventing a fraction of solid stock. */
    public static long solidDebit(long bulkCubicMetres, double voidFraction) {
        if (bulkCubicMetres < 0 || !Double.isFinite(voidFraction) || voidFraction < 0 || voidFraction >= .8)
            throw new IllegalArgumentException("Invalid deposit volume/porosity");
        return java.math.BigDecimal.valueOf(bulkCubicMetres)
                .multiply(java.math.BigDecimal.ONE.subtract(java.math.BigDecimal.valueOf(voidFraction)))
                .setScale(0, java.math.RoundingMode.CEILING).longValueExact();
    }
    static long checkedStockSum(long accumulated, long added) {
        if (accumulated < 0 || added < 0) throw new IllegalArgumentException("Negative measured stock");
        try { return Math.addExact(accumulated, added); }
        catch (ArithmeticException overflow) { throw new IllegalArgumentException("Measured solid stock sum overflow", overflow); }
    }
    private static long boundedWork(long work, long added, long maximum) {
        if (added > maximum - work) throw exhausted();
        return work + added;
    }
    private static IllegalStateException exhausted() {
        return new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: removed-voxel inventory work budget exhausted");
    }
    private static long sharedColumns(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        long width = Math.max(0, Math.min((long) a.minX() + a.width(), (long) b.minX() + b.width()) - Math.max(a.minX(), b.minX()));
        long depth = Math.max(0, Math.min((long) a.minZ() + a.depth(), (long) b.minZ() + b.depth()) - Math.max(a.minZ(), b.minZ()));
        return Math.multiplyExact(width, depth);
    }
    private static boolean removedVoxelsOverlap(StagedMetrePatch a, StagedMetrePatch b) {
        var left = a.bounds(); var right = b.bounds();
        long minX = Math.max(left.minX(), right.minX()), minZ = Math.max(left.minZ(), right.minZ());
        long maxX = Math.min((long) left.minX() + left.width(), (long) right.minX() + right.width());
        long maxZ = Math.min((long) left.minZ() + left.depth(), (long) right.minZ() + right.depth());
        if (minX >= maxX || minZ >= maxZ) return false;
        for (long z = minZ; z < maxZ; z++)
            for (long x = minX; x < maxX; x++) {
                long aLow = bottom(a, (int) x, (int) z), aHigh = top(a, (int) x, (int) z);
                long bLow = bottom(b, (int) x, (int) z), bHigh = top(b, (int) x, (int) z);
                // Removed voxel tops are (low, high]; equality is adjacency,
                // not a shared voxel, including at negative elevations.
                if (Math.max(aLow, bLow) < Math.min(aHigh, bHigh)) return true;
            }
        return false;
    }
    private static long bottom(StagedMetrePatch patch, int x, int z) { return (long) Math.floor(patch.stagedHeight(x, z)); }
    private static long top(StagedMetrePatch patch, int x, int z) { return (long) Math.floor(patch.stagedHostHeight(x, z)); }
}
