package com.geolab.worldgen.natural;

import com.geolab.worldgen.extension.EffectBundle;
import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Epoch;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.extension.ExtensionTypes.Scale;
import com.geolab.worldgen.extension.ExtensionTypes.StateKey;
import com.geolab.worldgen.extension.ExtensionTypes.Support;
import com.geolab.worldgen.extension.PhysicalState;
import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Quantizes the whole supplied finite COMPLETE parent, never an observation
 * window. Only measured removed rock voxels fund native deposits. This is a
 * dry/material receipt, not lake water, natural admission or publication.
 * Initial sediment and imported stock need additional origin evidence and
 * are currently UNKNOWN rather than silently removed or assigned new credit.
 */
public final class SparseNativeRealization {
    public static final String VERSION = "sparse-native-realization-v1";
    private SparseNativeRealization() {}

    public enum Status { COMPLETE_DRY_ONLY, UNKNOWN }
    public enum Reason {
        NONE, PARENT_INCOMPLETE, SUPPORT_INCOMPLETE, WORK_EXHAUSTED,
        INITIAL_SEDIMENT_UNSUPPORTED, EXTERNAL_STOCK_UNSUPPORTED,
        MATERIAL_UNSUPPORTED, NATIVE_STOCK_OVERDRAW, INVALID_NATIVE_GEOMETRY
    }
    public record Limits(int maximumColumns, long maximumWork, int maximumMaterialBodies) {
        public Limits {
            if (maximumColumns < 1 || maximumWork < 1 || maximumMaterialBodies < 1)
                throw new IllegalArgumentException("Positive native realization limits required");
        }
    }
    /** Properties are explicit producer evidence, not inferred from a vanilla block ID. */
    public record MaterialEvidence(Id semanticMaterial, DepositMaterial proxy,
            double porosity, double conductivity, String physicalBasis) {
        public MaterialEvidence {
            Objects.requireNonNull(semanticMaterial); Objects.requireNonNull(proxy); text(physicalBasis);
            MetreErosionInventory.solidDebit(0, porosity);
            if (!Double.isFinite(conductivity) || conductivity < 0)
                throw new IllegalArgumentException("Invalid evidenced conductivity");
        }
    }
    /** One observed in-place rock voxel at the executed post-cut surface; not transport stock. */
    public record SubstrateEvidence(Id semanticMaterial, String physicalBasis) {
        public SubstrateEvidence { Objects.requireNonNull(semanticMaterial); text(physicalBasis); }
    }
    /** No supplied heights, source aliases, inventories or requested-volume credits. */
    public interface MaterialSource {
        String parentFingerprint();
        String fingerprint();
        MaterialEvidence at(int x, int z, SparseHistoryReconstruction.Column executedColumn);
        default SubstrateEvidence substrateAt(int x, int z, SparseHistoryReconstruction.Column executedColumn) { return null; }
    }
    /** Decimals preserve the recorded doubles' decimal values and exact integer quantization arithmetic. */
    public record Accounting(BigDecimal continuousDetachedSolid, BigDecimal sampledBedrockRemoval,
            long removedIntegerVoxels, BigDecimal continuousFinalSedimentSolid,
            BigDecimal sampledFinalSedimentSolid, BigDecimal sampledFinalSedimentBulk,
            long nativeDepositBulk, BigDecimal nativeStoredSolid, long roundedDepositDebit,
            BigDecimal debitRoundingReserve, long unallocatedIntegerStock,
            BigDecimal sampledMinusContinuousCut, BigDecimal integerMinusSampledCut,
            BigDecimal sampledMinusContinuousSediment, BigDecimal nativeMinusSampledSediment,
            BigDecimal continuousMobileSolid, BigDecimal continuousExportedSolid,
            BigDecimal sampledMobileSolid, BigDecimal sampledRetainedRunoff) {}

    public static final class Result {
        private final Status status;
        private final Reason reason;
        private final String detail, parentFingerprint, fingerprint;
        private final StagedMetrePatch.Bounds bounds;
        private final StagedMetrePatch baseline, postCut;
        private final MetreErosionInventory inventory;
        private final SpatialMetreMaterialLedger materials;
        private final PhysicalState.Snapshot state;
        private final Accounting accounting;
        private final Map<Cell, MaterialEvidence> materialEvidence;
        private final Map<Cell, SubstrateEvidence> substrateEvidence;
        private Result(Status status, Reason reason, String detail, String parentFingerprint,
                StagedMetrePatch.Bounds bounds, StagedMetrePatch baseline, StagedMetrePatch postCut,
                MetreErosionInventory inventory, SpatialMetreMaterialLedger materials, PhysicalState.Snapshot state,
                Accounting accounting, Map<Cell, MaterialEvidence> evidence, Map<Cell, SubstrateEvidence> substrate,
                String producerFingerprint) {
            this.status = status; this.reason = reason; this.detail = detail; this.parentFingerprint = parentFingerprint;
            this.bounds = bounds; this.baseline = baseline; this.postCut = postCut; this.inventory = inventory;
            this.materials = materials; this.state = state; this.accounting = accounting;
            materialEvidence = Collections.unmodifiableMap(new TreeMap<>(evidence));
            substrateEvidence = Collections.unmodifiableMap(new TreeMap<>(substrate));
            fingerprint = NaturalDigests.digest(VERSION, parentFingerprint, status.name(), reason.name(), detail,
                    bounds == null ? "" : bounds.toString(), postCut == null ? "" : postCut.witness().toString(),
                    materials == null ? "" : materials.fingerprint(), accounting == null ? "" : accounting.toString(),
                    producerFingerprint, materialEvidence.toString(), substrateEvidence.toString());
        }
        public Status status() { return status; }
        public Reason reason() { return reason; }
        public String detail() { return detail; }
        public String parentFingerprint() { return parentFingerprint; }
        public String fingerprint() { return fingerprint; }
        public boolean dryOnly() { return true; }
        public boolean publicationAllowed() { return false; }
        /** Retained runoff is an account, not a water level, lake volume or native water output. */
        public boolean nativeWaterAvailable() { return false; }
        public StagedMetrePatch.Bounds bounds() { requireComplete(); return bounds; }
        public StagedMetrePatch baseline() { requireComplete(); return baseline; }
        public StagedMetrePatch postCut() { requireComplete(); return postCut; }
        public MetreErosionInventory inventory() { requireComplete(); return inventory; }
        public MetreErosionInventory.Source source() { return inventory().sources().getFirst(); }
        public SpatialMetreMaterialLedger materials() { requireComplete(); return materials; }
        public PhysicalState.Snapshot state() { requireComplete(); return state; }
        public Accounting accounting() { requireComplete(); return accounting; }
        public Map<Cell, MaterialEvidence> materialEvidence() { requireComplete(); return materialEvidence; }
        public Map<Cell, SubstrateEvidence> substrateEvidence() { requireComplete(); return substrateEvidence; }
        public double finalSurfaceY(int x, int z) { return materials().finalSurfaceY(postCut(), x, z); }
        public Observation observe(NaturalSparseParentPlan.Window window) {
            requireComplete(); return new Observation(this, window);
        }
        private void requireComplete() {
            if (status != Status.COMPLETE_DRY_ONLY) throw new IllegalStateException("UNKNOWN native realization: " + reason + ": " + detail);
        }
    }
    /** Views retain the exact result and source; they cannot mint their own stock. */
    public static final class Observation {
        private final Result result;
        private final NaturalSparseParentPlan.Window window;
        private Observation(Result result, NaturalSparseParentPlan.Window window) {
            this.result = result; this.window = Objects.requireNonNull(window);
            var a = result.bounds; var b = window.bounds();
            if (b.minX() < a.minX() || b.minZ() < a.minZ()
                    || (long) b.minX() + b.width() > (long) a.minX() + a.width()
                    || (long) b.minZ() + b.depth() > (long) a.minZ() + a.depth())
                throw new IllegalArgumentException("Observation outside full native parent mask");
        }
        public Result result() { return result; }
        public MetreErosionInventory.Source source() { return result.source(); }
        public double finalSurfaceY(int x, int z) {
            var b = window.bounds();
            if (x < b.minX() || z < b.minZ() || (long) x >= (long) b.minX() + b.width()
                    || (long) z >= (long) b.minZ() + b.depth())
                throw new IllegalArgumentException("Outside native observation window");
            return result.finalSurfaceY(x, z);
        }
    }

    public static Result compile(SharedNaturalRegionCompiler.Result shared, MaterialSource source, Limits limits) {
        return compile(Objects.requireNonNull(shared).parent(), source, limits);
    }
    public static Result compile(NaturalSparseParentPlan.Result parent, MaterialSource source, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(limits);
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE)
            return unknown(parent, Reason.PARENT_INCOMPLETE, parent.reason() + ": " + parent.detail());
        try { return build(parent, source, limits); }
        catch (Unknown failure) { return unknown(parent, failure.reason, failure.getMessage()); }
        catch (IllegalArgumentException | IllegalStateException | ArithmeticException failure) {
            return unknown(parent, Reason.INVALID_NATIVE_GEOMETRY, failure.getMessage());
        }
    }
    private static Result build(NaturalSparseParentPlan.Result parent, MaterialSource properties, Limits limits) {
        var evolution = parent.evolution(); var frozen = parent.reconstruction();
        if (evolution != null && evolution.geologicalRockModel().isPresent())
            throw new Unknown(Reason.MATERIAL_UNSUPPORTED, "Layered geological solid/mass provenance requires its own native quantizer; dense-rock credit is forbidden");
        if (evolution == null || frozen == null || evolution.status() != SparseLandscapeEvolution.Status.COMPLETE
                || evolution.history().size() != parent.plan().epochs().size()
                || evolution.history().stream().anyMatch(epoch -> !epoch.complete()))
            throw new Unknown(Reason.PARENT_INCOMPLETE, "No entire executed sparse history");
        if (frozen.materialLedger().initialSedimentCubicMetres() != 0
                || evolution.initialNodes().stream().anyMatch(node -> node.sedimentBulkThicknessMetres() != 0))
            throw new Unknown(Reason.INITIAL_SEDIMENT_UNSUPPORTED, "Initial sediment origin/material preservation is not implemented; nothing was deleted");
        if (frozen.materialLedger().suppliedSourceCubicMetres() != 0 || parent.mesh().ports().stream()
                .anyMatch(port -> port.sourceSolidCubicMetres() != 0))
            throw new Unknown(Reason.EXTERNAL_STOCK_UNSUPPORTED, "Boundary stock has no measured native voxel source; no credit alias accepted");
        if (properties != null && !parent.fingerprint().equals(properties.parentFingerprint()))
            throw new Unknown(Reason.MATERIAL_UNSUPPORTED, "Foreign material source parent");
        if (properties != null) text(properties.fingerprint());
        var nodes = parent.mesh().nodes();
        double minX = nodes.stream().mapToDouble(SparseLandscapeEvolution.Node::xMetres).min().orElseThrow();
        double maxX = nodes.stream().mapToDouble(SparseLandscapeEvolution.Node::xMetres).max().orElseThrow();
        double minZ = nodes.stream().mapToDouble(SparseLandscapeEvolution.Node::zMetres).min().orElseThrow();
        double maxZ = nodes.stream().mapToDouble(SparseLandscapeEvolution.Node::zMetres).max().orElseThrow();
        if (minX != Math.rint(minX) || maxX != Math.rint(maxX) || minZ != Math.rint(minZ) || maxZ != Math.rint(maxZ))
            throw new Unknown(Reason.SUPPORT_INCOMPLETE, "Noninteger parent envelope is unsupported");
        var bounds = new StagedMetrePatch.Bounds(Math.toIntExact((long) minX), Math.toIntExact((long) minZ),
                Math.toIntExact((long) maxX - (long) minX + 1), Math.toIntExact((long) maxZ - (long) minZ + 1));
        long count = Math.multiplyExact((long) bounds.width(), bounds.depth());
        // Reserve scans for all possible material bodies and validators before
        // sampling; neither observers nor body grouping reset this allowance.
        long work = Math.addExact(nodes.size(), Math.addExact(parent.triangles().size(),
                Math.multiplyExact(count, 16L + 4L * limits.maximumMaterialBodies())));
        if (count > limits.maximumColumns() || work > limits.maximumWork())
            throw new Unknown(Reason.WORK_EXHAUSTED, "SEARCH_EXHAUSTED_UNKNOWN: whole-parent native mask/work exceeds fixed allowance");
        var initial = frozen.sampleInitialNative(bounds.minX(), bounds.minZ(), bounds.width(), bounds.depth());
        var after = frozen.sampleFinalNative(bounds.minX(), bounds.minZ(), bounds.width(), bounds.depth());
        if (initial.supportMask().size() != count || !initial.supportMask().equals(after.supportMask()))
            throw new Unknown(Reason.SUPPORT_INCOMPLETE, "Whole supplied native envelope has holes or unequal initial/final masks; no window closure substitution");
        var columns = new TreeMap<Cell, PhysicalState.Column>();
        var cuts = new ArrayList<EffectBundle.ColumnDelta>();
        var groups = new TreeMap<String, Group>();
        var evidence = new TreeMap<Cell, MaterialEvidence>();
        var substrateEvidence = new TreeMap<Cell, SubstrateEvidence>();
        BigDecimal sampledCut = BigDecimal.ZERO, sampledSolid = BigDecimal.ZERO, sampledBulk = BigDecimal.ZERO;
        BigDecimal sampledMobile = BigDecimal.ZERO, sampledRunoff = BigDecimal.ZERO;
        long stock = 0, nativeBulk = 0;
        for (var sampled : after.samples()) {
            int x = sampled.x(), z = sampled.z(); var cell = new Cell(x, z);
            var before = initial.at(x, z).column(); var end = sampled.column();
            SubstrateEvidence substrate = properties == null ? null : properties.substrateAt(x, z, end);
            if (substrate == null)
                throw new Unknown(Reason.MATERIAL_UNSUPPORTED, "Missing observed substrate material at " + cell);
            substrateEvidence.put(cell, substrate);
            if (before.bulkSedimentThicknessMetres() != 0 || end.bedrockYMetres() > before.bedrockYMetres())
                throw new Unknown(Reason.INVALID_NATIVE_GEOMETRY, "Cannot quantize initial sediment or bedrock gain into removal stock");
            int originalTop = integerTop(before.bedrockYMetres()), cutTop = integerTop(end.bedrockYMetres());
            int finalTop = integerTop(end.surfaceYMetres());
            long removed = (long) originalTop - cutTop, bulk = (long) finalTop - cutTop;
            stock = Math.addExact(stock, removed); nativeBulk = Math.addExact(nativeBulk, bulk);
            columns.put(cell, new PhysicalState.Column(originalTop, 0, List.of()));
            if (removed > 0) cuts.add(new EffectBundle.ColumnDelta(cell, -removed, 0, List.of()));
            sampledCut = sampledCut.add(decimal(before.bedrockYMetres()).subtract(decimal(end.bedrockYMetres())));
            sampledSolid = sampledSolid.add(decimal(end.solidPerAreaMetres()));
            sampledBulk = sampledBulk.add(decimal(end.bulkSedimentThicknessMetres()));
            sampledMobile = sampledMobile.add(decimal(end.mobileSolidPerAreaMetres()));
            sampledRunoff = sampledRunoff.add(decimal(end.retainedRunoffPerAreaMetres()));
            if (end.bulkSedimentThicknessMetres() > 0) {
                MaterialEvidence property = properties == null ? null : properties.at(x, z, end);
                if (property == null || property.porosity() != end.porosity())
                    throw new Unknown(Reason.MATERIAL_UNSUPPORTED, "Missing producer-bound material properties or porosity differs from executed field at " + cell);
                evidence.put(cell, property);
                if (bulk > 0) {
                    String key = property.toString();
                    Group group = groups.computeIfAbsent(key, ignored -> new Group(property));
                    group.thickness.put(cell, (double) bulk);
                    if (groups.size() > limits.maximumMaterialBodies())
                        throw new Unknown(Reason.WORK_EXHAUSTED, "SEARCH_EXHAUSTED_UNKNOWN: exact material-property groups exceed fixed allowance");
                }
            } else if (bulk != 0) throw new Unknown(Reason.INVALID_NATIVE_GEOMETRY, "Native deposit without continuous sediment evidence");
        }
        long debit = 0;
        BigDecimal stored = BigDecimal.ZERO;
        for (Group group : groups.values()) {
            long bulk = group.thickness.values().stream().mapToLong(Double::longValue).sum();
            group.debit = MetreErosionInventory.solidDebit(bulk, group.properties.porosity());
            debit = Math.addExact(debit, group.debit);
            stored = stored.add(BigDecimal.valueOf(bulk).multiply(BigDecimal.ONE.subtract(decimal(group.properties.porosity()))));
        }
        if (debit > stock) throw new Unknown(Reason.NATIVE_STOCK_OVERDRAW,
                "Measured native stock=" + stock + ", rounded actual deposit debit=" + debit + "; no top-up or deposit trimming");
        Support support = new Support(bounds.minX(), bounds.minZ(), bounds.minX() + bounds.width() - 1,
                bounds.minZ() + bounds.depth() - 1, Scale.COLUMN);
        Epoch epoch = new Epoch("whole-sparse-history/" + parent.plan().fingerprint(), evolution.history().size());
        String owner = parent.mesh().context().parentId();
        var cut = effect(parent, "cut", cuts, List.of(), List.of(), support, epoch, owner);
        StagedMetrePatch baseline, postCut; MetreErosionInventory.Source source;
        NativeEffectCompiler.ErosionWitness witness = null;
        PhysicalState nativeState;
        if (stock > 0) {
            witness = NativeEffectCompiler.freezeErosion(owner, parent.fingerprint(),
                    new PhysicalState(columns, Map.of(), Map.of()), cut, bounds, limits.maximumColumns());
            baseline = witness.baseline(); postCut = witness.postCut(); source = witness.source(); nativeState = witness.target();
        } else {
            baseline = StagedMetrePatch.sampleFinalDry((x, z) -> {
                double y = columns.get(new Cell(x, z)).bedrockY(); return new StagedMetrePatch.DryColumn(y, y);
            }, parent.fingerprint() + "/zero-cut", bounds, limits.maximumColumns());
            postCut = baseline;
            source = new MetreErosionInventory.Source("sparse-native-zero/" + parent.fingerprint(), postCut);
            nativeState = new PhysicalState(columns, Map.of(source.resource().sourceId(), 0.0), Map.of());
        }
        var inventory = new MetreErosionInventory(List.of(source), limits.maximumWork());
        if (inventory.totalSolidCubicMetres() != stock) throw new IllegalStateException("Independent voxel stock differs from frozen cut");
        var deposits = new ArrayList<SpatialMetreMaterialLedger.DepositDebit>();
        var bodies = new ArrayList<EffectBundle.MaterialBody>(); var transfers = new ArrayList<EffectBundle.Transfer>();
        var bindings = new TreeMap<String, NativeEffectCompiler.BodyBinding>();
        var depositGeometry = new ArrayList<EffectBundle.ColumnDelta>();
        for (Group group : groups.values()) {
            String id = "sparse-deposit/" + NaturalDigests.digest(parent.fingerprint(), properties.fingerprint(), group.properties.toString());
            var p = group.properties;
            StagedMetrePatch dry = postCut;
            deposits.add(SpatialMetreMaterialLedger.sampleDeposit(dry, id, source.resource(), p.proxy(), p.porosity(),
                    (x, z) -> dry.stagedHeight(x, z) + group.thickness.getOrDefault(new Cell(x, z), 0.0), limits.maximumColumns()));
            var body = new EffectBundle.MaterialBody(id, p.semanticMaterial(), support, group.thickness,
                    p.porosity(), p.conductivity(), p.physicalBasis());
            bodies.add(body);
            transfers.add(new EffectBundle.Transfer(source.resource().sourceId(), id, group.debit,
                    group.debit - body.solidVolume(), body.solidVolume()));
            bindings.put(id, new NativeEffectCompiler.BodyBinding(id, p.semanticMaterial(), p.proxy(),
                    p.porosity(), p.conductivity(), p.physicalBasis()));
            group.thickness.forEach((cell, thickness) -> depositGeometry.add(new EffectBundle.ColumnDelta(cell, 0, thickness, List.of())));
        }
        var substrateGroups = new TreeMap<String, List<Map.Entry<Cell, SubstrateEvidence>>>();
        substrateEvidence.entrySet().forEach(entry -> substrateGroups.computeIfAbsent(
                entry.getValue().semanticMaterial().value(), ignored -> new ArrayList<>()).add(entry));
        var substrateEntries = new ArrayList<SpatialMetreMaterialLedger.Entry>();
        for (var group : substrateGroups.entrySet()) {
            long observedTopVoxels = group.getValue().size();
            String basis = NaturalDigests.digest(parent.fingerprint(), properties.fingerprint(), group.getValue().toString());
            substrateEntries.add(new SpatialMetreMaterialLedger.Entry(group.getKey(), basis, observedTopVoxels, observedTopVoxels));
        }
        var materials = SpatialMetreMaterialLedger.forPatch(postCut, substrateEntries, deposits);
        if (!deposits.isEmpty()) {
            if (witness == null) throw new IllegalStateException("Positive deposit without measured cut");
            var depositEffect = effect(parent, "deposit", depositGeometry, bodies, transfers, support, epoch, owner);
            NativeEffectCompiler.realize(witness, nativeState, depositEffect, materials, bindings);
        }
        BigDecimal continuousCut = decimal(frozen.materialLedger().detachedBedrockCubicMetres());
        BigDecimal continuousSolid = decimal(frozen.finalSolidVolumeCubicMetres());
        var accounting = new Accounting(continuousCut, sampledCut, stock, continuousSolid, sampledSolid, sampledBulk,
                nativeBulk, stored, debit, BigDecimal.valueOf(debit).subtract(stored), stock - debit,
                sampledCut.subtract(continuousCut), BigDecimal.valueOf(stock).subtract(sampledCut),
                sampledSolid.subtract(continuousSolid), stored.subtract(sampledSolid),
                decimal(frozen.materialLedger().mobileStorageCubicMetres()), decimal(frozen.materialLedger().exportedCubicMetres()),
                sampledMobile, sampledRunoff);
        return new Result(Status.COMPLETE_DRY_ONLY, Reason.NONE,
                "Whole supplied native mask quantized; differences/reserves are uncredited. No native water, lake level, natural admission or publication authority",
                parent.fingerprint(), bounds, baseline, postCut, inventory, materials, nativeState.snapshot(), accounting,
                evidence, substrateEvidence, properties.fingerprint());
    }
    private static final class Group {
        final MaterialEvidence properties;
        final Map<Cell, Double> thickness = new TreeMap<>();
        long debit;
        Group(MaterialEvidence properties) { this.properties = properties; }
    }
    private static EffectBundle effect(NaturalSparseParentPlan.Result parent, String event,
            List<EffectBundle.ColumnDelta> geometry, List<EffectBundle.MaterialBody> bodies,
            List<EffectBundle.Transfer> transfers, Support support, Epoch epoch, String owner) {
        return new EffectBundle(geometry, bodies, transfers, Map.of(), Map.of(), Set.of(), support, epoch,
                new EffectBundle.Provenance("sparse-native/" + event + "/" + parent.fingerprint(), new Id("geolab:sparse_native"),
                        VERSION, new Id("geolab:whole_sparse_quantization"), VERSION, owner,
                        List.of(parent.fingerprint(), parent.evolution().fingerprint(), parent.reconstruction().fingerprint())),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
    }
    private static int integerTop(double y) {
        if (!Double.isFinite(y) || y < Integer.MIN_VALUE || y > Integer.MAX_VALUE)
            throw new Unknown(Reason.INVALID_NATIVE_GEOMETRY, "Native column outside integer world");
        return (int) Math.floor(y);
    }
    private static Result unknown(NaturalSparseParentPlan.Result parent, Reason reason, String detail) {
        return new Result(Status.UNKNOWN, reason, Objects.toString(detail, "Missing evidence"), parent.fingerprint(),
                null, null, null, null, null, null, null, Map.of(), Map.of(), "");
    }
    private static final class Unknown extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final Reason reason;
        Unknown(Reason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static BigDecimal decimal(double value) { return BigDecimal.valueOf(value); }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing producer identity/evidence");
    }
}
