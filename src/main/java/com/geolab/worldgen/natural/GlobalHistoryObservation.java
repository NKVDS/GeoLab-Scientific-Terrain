package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** A clipped observation of executed global history, never a new physical domain.
 * Square control volumes own stocks; linear basis integrals allocate those stocks
 * to the requested rectangle and its complement. No lake head or publication is
 * inferred from retained water density. */
public final class GlobalHistoryObservation {
    public static final String VERSION = "global-history-observation-square-cv-v1";

    public record Limits(int maximumObservationNodes, int maximumTriangles,
                         int maximumNativeColumns, long maximumCombinedLogicalWork) {
        public Limits {
            if (maximumObservationNodes < 4 || maximumTriangles < 2 || maximumNativeColumns < 1
                    || maximumCombinedLogicalWork < 1) throw new IllegalArgumentException("Invalid observation allowance");
        }
        public static Limits conservative() { return new Limits(16_384, 32_768, 1_048_576, 1_200_000_000L); }
    }
    public enum RejectionReason { INCOMPLETE_HISTORY, RECIPE_MISMATCH, MISSING_ACCOUNT, INVALID_EVIDENCE, WORK_EXHAUSTED }
    public static final class Rejected extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final RejectionReason reason;
        private Rejected(RejectionReason reason, String detail) { super(detail); this.reason = reason; }
        public RejectionReason reason() { return reason; }
    }
    public record Work(long parentLogicalWork, long reservedObservationLogicalWork,
                       long combinedLogicalWork, int nativeColumnsPerEpoch) {}
    public record Inventory(double sedimentSolidCubicMetres, double sedimentBulkCubicMetres,
                            double storedWaterCubicMetres) {}
    public record SolidAccount(double initialSedimentCubicMetres, double detachedBedrockCubicMetres,
                               double externalImportCubicMetres, double finalSedimentCubicMetres,
                               double externalExportCubicMetres, double netToOtherAccountCubicMetres,
                               double entrainedSedimentCubicMetres, double depositedCubicMetres,
                               double residualCubicMetres) {}
    public record WaterAccount(double initialStoredCubicMetres, double rainfallCubicMetres,
                               double externalImportCubicMetres, double nonRunoffCubicMetres,
                               double finalStoredCubicMetres, double externalExportCubicMetres,
                               double netToOtherAccountCubicMetres, double residualCubicMetres) {}
    public record Account(Inventory before, Inventory after, SolidAccount solid, WaterAccount water) {}

    /** Endpoint debits/credits are retained separately from signed R -> B\R
     * exchange. An import from outside B is not an internal complementary stock. */
    public record PartitionedTransfer(GlobalNaturalHistory.FaceTransfer receipt,
                                      double requestedDebit, double requestedCredit,
                                      double complementDebit, double complementCredit,
                                      double requestedExternalImport, double requestedExternalExport,
                                      double complementExternalImport, double complementExternalExport,
                                      double requestedToComplement) {}
    public record StepAccounts(GlobalNaturalHistory.Step step, Account requested, Account complement,
                               List<PartitionedTransfer> transfers) {
        public StepAccounts { transfers = List.copyOf(transfers); }
    }

    private final StagedMetrePatch.Bounds requested;
    private final String parentFingerprint, historyFingerprint, recipeFingerprint, fingerprint;
    private final Map<GlobalNaturalHistory.NodeKey, Double> coveringAreas, requestedAreas,
            coveringComplementAreas, outsideCoveringAreas;
    private final SparseHistoryReconstruction.FrozenField initial, finalField;
    private final List<StepAccounts> history;
    private final Account requestedAccount, complementAccount;
    private final Work work;
    private volatile SparseHistoryReconstruction.NativeSamples initialNative, finalNative;

    private GlobalHistoryObservation(StagedMetrePatch.Bounds requested, GlobalNaturalHistory.Result parent,
            Map<GlobalNaturalHistory.NodeKey, Double> coveringAreas,
            Map<GlobalNaturalHistory.NodeKey, Double> requestedAreas,
            Map<GlobalNaturalHistory.NodeKey, Double> coveringComplementAreas,
            Map<GlobalNaturalHistory.NodeKey, Double> outsideCoveringAreas,
            SparseHistoryReconstruction.FrozenField initial, SparseHistoryReconstruction.FrozenField finalField,
            List<StepAccounts> history, Account requestedAccount, Account complementAccount, Work work) {
        this.requested = requested; parentFingerprint = parent.parentFingerprint(); historyFingerprint = parent.fingerprint();
        recipeFingerprint = parent.recipeFingerprint(); this.coveringAreas = immutable(coveringAreas);
        this.requestedAreas = immutable(requestedAreas); this.coveringComplementAreas = immutable(coveringComplementAreas);
        this.outsideCoveringAreas = immutable(outsideCoveringAreas); this.initial = initial; this.finalField = finalField;
        this.history = List.copyOf(history); this.requestedAccount = requestedAccount; this.complementAccount = complementAccount;
        this.work = work;
        fingerprint = NaturalDigests.digest(VERSION, parentFingerprint, historyFingerprint, recipeFingerprint,
                requested.toString(), this.requestedAreas.toString(), initial.fingerprint(), finalField.fingerprint(),
                this.history.toString(), requestedAccount.toString(), complementAccount.toString(), work.toString());
    }
    public StagedMetrePatch.Bounds requested() { return requested; }
    public String parentFingerprint() { return parentFingerprint; }
    public String historyFingerprint() { return historyFingerprint; }
    public String recipeFingerprint() { return recipeFingerprint; }
    public String fingerprint() { return fingerprint; }
    public Map<GlobalNaturalHistory.NodeKey, Double> coveringNodeAreasSquareMetres() { return coveringAreas; }
    public Map<GlobalNaturalHistory.NodeKey, Double> requestedNodeAreasSquareMetres() { return requestedAreas; }
    public Map<GlobalNaturalHistory.NodeKey, Double> coveringComplementNodeAreasSquareMetres() { return coveringComplementAreas; }
    public Map<GlobalNaturalHistory.NodeKey, Double> outsideCoveringNodeAreasSquareMetres() { return outsideCoveringAreas; }
    public SparseHistoryReconstruction.FrozenField initial() { return initial; }
    public SparseHistoryReconstruction.FrozenField finalField() { return finalField; }
    public List<StepAccounts> history() { return history; }
    public Account requestedAccount() { return requestedAccount; }
    public Account complementAccount() { return complementAccount; }
    public Work work() { return work; }
    public boolean publicationAuthorized() { return false; }
    public SparseHistoryReconstruction.NativeSamples sampleInitialNative() {
        var samples = initialNative;
        if (samples != null) return samples;
        synchronized (this) {
            if (initialNative == null)
                initialNative = initial.sampleNativeFootprints(requested.minX(), requested.minZ(), requested.width(), requested.depth());
            return initialNative;
        }
    }
    public SparseHistoryReconstruction.NativeSamples sampleFinalNative() {
        var samples = finalNative;
        if (samples != null) return samples;
        synchronized (this) {
            if (finalNative == null)
                finalNative = finalField.sampleNativeFootprints(requested.minX(), requested.minZ(), requested.width(), requested.depth());
            return finalNative;
        }
    }

    /** Supply this complete canonical centre ring as account nodes BEFORE
     * executing history; a dependency halo alone does not own inventories. */
    public static Set<GlobalNaturalHistory.NodeKey> requiredNodes(StagedMetrePatch.Bounds requested,
                                                                int spacing, Limits limits) {
        Ring ring = ring(requested, spacing, limits);
        var nodes = new TreeSet<GlobalNaturalHistory.NodeKey>();
        for (long x = ring.minX(); x <= ring.maxX(); x++) for (long z = ring.minZ(); z <= ring.maxZ(); z++)
            nodes.add(new GlobalNaturalHistory.NodeKey(x, z));
        return Collections.unmodifiableSet(nodes);
    }

    static Work reserveFor(GlobalNaturalHistory.Result parent, GlobalNaturalHistory.Recipe recipe,
                           StagedMetrePatch.Bounds requested, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(recipe);
        if (parent.status() != GlobalNaturalHistory.Status.COMPLETE)
            throw rejected(RejectionReason.INCOMPLETE_HISTORY, parent.reason() + ": " + parent.detail());
        if (!parent.recipeFingerprint().equals(recipe.fingerprint()))
            throw rejected(RejectionReason.RECIPE_MISMATCH, "Observation recipe differs from executed history");
        return reserve(parent, ring(requested, recipe.spacingMetres(), limits), limits);
    }

    public static GlobalHistoryObservation freeze(GlobalNaturalHistory.Result parent, GlobalNaturalHistory.Recipe recipe,
                                                   StagedMetrePatch.Bounds requested, Limits limits) {
        Objects.requireNonNull(parent); Objects.requireNonNull(recipe); Objects.requireNonNull(requested); Objects.requireNonNull(limits);
        if (parent.status() != GlobalNaturalHistory.Status.COMPLETE)
            throw rejected(RejectionReason.INCOMPLETE_HISTORY, parent.reason() + ": " + parent.detail());
        if (!parent.recipeFingerprint().equals(recipe.fingerprint()))
            throw rejected(RejectionReason.RECIPE_MISMATCH, "Observation recipe differs from executed history");
        Ring ring = ring(requested, recipe.spacingMetres(), limits);
        Work work = reserve(parent, ring, limits);
        Set<GlobalNaturalHistory.NodeKey> account = parent.accountDomain();
        if (!parent.initialNodes().keySet().equals(account) || account.isEmpty())
            throw rejected(RejectionReason.INVALID_EVIDENCE, "Initial/final parent accounts differ");
        double cellArea = (double) recipe.spacingMetres() * recipe.spacingMetres();
        for (var entry : parent.initialNodes().entrySet()) validateNode(entry.getKey(), entry.getValue(), recipe.spacingMetres(), cellArea);
        for (var entry : parent.finalNodes().entrySet()) validateNode(entry.getKey(), entry.getValue(), recipe.spacingMetres(), cellArea);
        var byId = new TreeMap<String, GlobalNaturalHistory.NodeKey>();
        var covering = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>((int) ring.triangles());
        for (long x = ring.minX(); x <= ring.maxX(); x++) for (long z = ring.minZ(); z <= ring.maxZ(); z++) {
            var key = new GlobalNaturalHistory.NodeKey(x, z);
            if (!account.contains(key)) throw rejected(RejectionReason.MISSING_ACCOUNT, "Unexecuted observation inventory: " + key.id());
            byId.put(key.id(), key);
        }
        for (long x = ring.minX(); x < ring.maxX(); x++) for (long z = ring.minZ(); z < ring.maxZ(); z++) {
            var sw = new GlobalNaturalHistory.NodeKey(x, z); var se = new GlobalNaturalHistory.NodeKey(x + 1, z);
            var ne = new GlobalNaturalHistory.NodeKey(x + 1, z + 1); var nw = new GlobalNaturalHistory.NodeKey(x, z + 1);
            addTriangle(triangles, covering, "global/triangle/" + x + "/" + z + "/0", sw, se, ne, cellArea / 6);
            addTriangle(triangles, covering, "global/triangle/" + x + "/" + z + "/1", sw, ne, nw, cellArea / 6);
        }
        var initial = SparseHistoryReconstruction.globalObservationField(parent, recipe, triangles, false);
        var end = SparseHistoryReconstruction.globalObservationField(parent, recipe, triangles, true);
        var areas = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        var fractions = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        var coveringComplement = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        var outsideCovering = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
        Map<String, Double> clipped = initial.integratedNodeAreas(requested.minX(), requested.minZ(),
                (long) requested.minX() + requested.width(), (long) requested.minZ() + requested.depth());
        for (var entry : clipped.entrySet()) {
            GlobalNaturalHistory.NodeKey node = byId.get(entry.getKey());
            if (node == null || !account.contains(node)) throw rejected(RejectionReason.MISSING_ACCOUNT, "Clipped basis lacks authoritative inventory");
            double area = entry.getValue();
            if (!Double.isFinite(area) || area < 0 || area > cellArea + tolerance(cellArea, recipe)
                    || area > covering.get(node) + tolerance(cellArea, recipe))
                throw rejected(RejectionReason.INVALID_EVIDENCE, "Clipped basis exceeds its square control volume");
            // Limit only floating-point overshoot at an exact full-cell basis.
            area = Math.min(area, cellArea);
            if (area > 0) { areas.put(node, area); fractions.put(node, area / cellArea); }
        }
        for (var node : account) {
            double covered = covering.getOrDefault(node, 0.0), observed = areas.getOrDefault(node, 0.0);
            if (covered > cellArea + tolerance(cellArea, recipe))
                throw rejected(RejectionReason.INVALID_EVIDENCE, "Covering triangulation duplicates global area");
            covered = Math.min(covered, cellArea);
            coveringComplement.put(node, Math.max(0, covered - observed)); outsideCovering.put(node, cellArea - covered);
        }
        equal(sum(areas), (double) requested.width() * requested.depth(), recipe, "Requested rectangle area");
        var steps = recipe.steps();
        if (parent.history().size() != (long) steps.size() * account.size() || parent.balances().size() != steps.size())
            throw rejected(RejectionReason.INVALID_EVIDENCE, "Incomplete global step/node evidence");
        var nodesByStep = new ArrayList<Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeStep>>(steps.size());
        var transfersByStep = new ArrayList<List<GlobalNaturalHistory.FaceTransfer>>(steps.size());
        for (int i = 0; i < steps.size(); i++) { nodesByStep.add(new TreeMap<>()); transfersByStep.add(new ArrayList<>()); }
        for (var node : parent.history()) {
            int t = node.step().index();
            if (t < 0 || t >= steps.size() || !node.step().equals(steps.get(t)) || !account.contains(node.key())
                    || nodesByStep.get(t).putIfAbsent(node.key(), node) != null)
                throw rejected(RejectionReason.INVALID_EVIDENCE, "Duplicate, foreign or reordered step/node evidence");
            validateNode(node.key(), node.before(), recipe.spacingMetres(), cellArea);
            validateNode(node.key(), node.after(), recipe.spacingMetres(), cellArea);
            nonnegative(node.detachedBedrockCubicMetres(), node.entrainedSedimentCubicMetres(), node.depositedSolidCubicMetres(),
                    node.rainfallCubicMetres(), node.nonRunoffCubicMetres());
        }
        var seen = new HashSet<String>();
        for (var transfer : parent.transfers()) {
            if (transfer.step() >= steps.size() || !transfer.parentFingerprint().equals(parent.parentFingerprint())
                    || !transfer.recipeFingerprint().equals(parent.recipeFingerprint())
                    || !transfer.epochId().equals(steps.get(transfer.step()).epochId()) || !seen.add(transfer.id()))
                throw rejected(RejectionReason.INVALID_EVIDENCE, "Duplicate or foreign executed face receipt");
            transfersByStep.get(transfer.step()).add(transfer);
        }
        var history = new ArrayList<StepAccounts>();
        Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeState> before = parent.initialNodes();
        var requestedTotals = new Totals(); var complementTotals = new Totals();
        for (int i = 0; i < steps.size(); i++) {
            Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeStep> nodes = nodesByStep.get(i);
            if (!nodes.keySet().equals(account)) throw rejected(RejectionReason.INVALID_EVIDENCE, "History step has missing parent nodes");
            var after = new TreeMap<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeState>();
            for (var h : nodes.values()) {
                if (!h.before().equals(before.get(h.key()))) throw rejected(RejectionReason.INVALID_EVIDENCE, "History continuity lost");
                after.put(h.key(), h.after());
            }
            var r = new Totals(); var c = new Totals(); var split = new ArrayList<PartitionedTransfer>();
            for (var h : nodes.values()) {
                double alpha = fractions.getOrDefault(h.key(), 0.0);
                r.local(h, alpha); c.local(h, 1 - alpha);
            }
            for (var transfer : transfersByStep.get(i)) {
                PartitionedTransfer receipt = partitionTransfer(transfer, account, fractions); split.add(receipt);
                r.transfer(receipt, false); c.transfer(receipt, true);
            }
            Account ra = account(before, after, fractions, false, r, recipe), ca = account(before, after, fractions, true, c, recipe);
            var parentBalance = parent.balances().get(i);
            if (!parentBalance.step().equals(steps.get(i))) throw rejected(RejectionReason.INVALID_EVIDENCE, "Parent balance has wrong clock");
            verifyParent(ra, ca, parentBalance.solid(), parentBalance.water(), recipe);
            history.add(new StepAccounts(steps.get(i), ra, ca, split));
            requestedTotals.add(r); complementTotals.add(c); before = after;
        }
        if (!before.equals(parent.finalNodes())) throw rejected(RejectionReason.INVALID_EVIDENCE, "Observed history has wrong final state");
        Account ra = account(parent.initialNodes(), parent.finalNodes(), fractions, false, requestedTotals, recipe);
        Account ca = account(parent.initialNodes(), parent.finalNodes(), fractions, true, complementTotals, recipe);
        verifyParent(ra, ca, parent.solidBalance(), parent.waterBalance(), recipe);
        return new GlobalHistoryObservation(requested, parent, covering, areas, coveringComplement, outsideCovering,
                initial, end, history, ra, ca, work);
    }

    static PartitionedTransfer partitionTransfer(GlobalNaturalHistory.FaceTransfer receipt,
            Set<GlobalNaturalHistory.NodeKey> account, Map<GlobalNaturalHistory.NodeKey, Double> fractions) {
        boolean from = account.contains(receipt.from()), to = account.contains(receipt.to());
        if (!from && !to) throw rejected(RejectionReason.INVALID_EVIDENCE, "Receipt has no parent-account endpoint");
        double a = from ? fractions.getOrDefault(receipt.from(), 0.0) : 0;
        double b = to ? fractions.getOrDefault(receipt.to(), 0.0) : 0;
        if (!Double.isFinite(a) || !Double.isFinite(b) || a < 0 || a > 1 || b < 0 || b > 1)
            throw rejected(RejectionReason.INVALID_EVIDENCE, "Invalid observation stock fraction");
        double v = receipt.cubicMetres(), rd = a * v, rc = b * v;
        double cd = from ? (1 - a) * v : 0, cc = to ? (1 - b) * v : 0;
        return new PartitionedTransfer(receipt, rd, rc, cd, cc,
                !from ? rc : 0, !to ? rd : 0, !from ? cc : 0, !to ? cd : 0,
                from && to ? rd - rc : 0);
    }

    private record Ring(long minX, long minZ, long maxX, long maxZ, long nodes, long triangles, long columns) {}
    private static Ring ring(StagedMetrePatch.Bounds b, int spacing, Limits limits) {
        Objects.requireNonNull(b); Objects.requireNonNull(limits);
        if (spacing < 2 || spacing > 65_536) throw rejected(RejectionReason.INVALID_EVIDENCE, "Invalid fixed global spacing");
        long minX = Math.floorDiv(2L * b.minX() - spacing, 2L * spacing);
        long minZ = Math.floorDiv(2L * b.minZ() - spacing, 2L * spacing);
        long maxX = -Math.floorDiv(-(2L * ((long) b.minX() + b.width()) - spacing), 2L * spacing);
        long maxZ = -Math.floorDiv(-(2L * ((long) b.minZ() + b.depth()) - spacing), 2L * spacing);
        try {
            long nodes = Math.multiplyExact(maxX - minX + 1, maxZ - minZ + 1);
            long triangles = Math.multiplyExact(2, Math.multiplyExact(maxX - minX, maxZ - minZ));
            long columns = Math.multiplyExact((long) b.width(), b.depth());
            if (nodes > limits.maximumObservationNodes() || triangles > limits.maximumTriangles()
                    || columns > limits.maximumNativeColumns()) throw rejected(RejectionReason.WORK_EXHAUSTED, "Observation allocation allowance exhausted");
            return new Ring(minX, minZ, maxX, maxZ, nodes, triangles, columns);
        } catch (ArithmeticException overflow) { throw rejected(RejectionReason.WORK_EXHAUSTED, "Observation allocation overflow"); }
    }
    private static Work reserve(GlobalNaturalHistory.Result parent, Ring ring, Limits limits) {
        try {
            // Fixed logical charges include validation, clipping/index creation,
            // the two once-only cached footprint reads, and executed parent work.
            long observation = Math.addExact(Math.multiplyExact(20L, parent.accountDomain().size()),
                    Math.addExact(Math.multiplyExact(64L, parent.history().size()),
                    Math.addExact(Math.multiplyExact(32L, parent.transfers().size()),
                    Math.addExact(Math.multiplyExact(256L, ring.triangles()), Math.multiplyExact(512L, ring.columns())))));
            long combined = Math.addExact(parent.work().logicalWork(), observation);
            if (combined > limits.maximumCombinedLogicalWork()) throw rejected(RejectionReason.WORK_EXHAUSTED, "Combined parent/observation work allowance exhausted");
            return new Work(parent.work().logicalWork(), observation, combined, Math.toIntExact(ring.columns()));
        } catch (ArithmeticException overflow) { throw rejected(RejectionReason.WORK_EXHAUSTED, "Combined work allowance overflow"); }
    }
    private static void addTriangle(List<SparseHistoryReconstruction.Triangle> triangles,
            Map<GlobalNaturalHistory.NodeKey, Double> covering, String id, GlobalNaturalHistory.NodeKey a,
            GlobalNaturalHistory.NodeKey b, GlobalNaturalHistory.NodeKey c, double nodalArea) {
        triangles.add(new SparseHistoryReconstruction.Triangle(id, a.id(), b.id(), c.id()));
        covering.merge(a, nodalArea, Double::sum); covering.merge(b, nodalArea, Double::sum); covering.merge(c, nodalArea, Double::sum);
    }
    private static void validateNode(GlobalNaturalHistory.NodeKey key, GlobalNaturalHistory.NodeState node, int spacing, double area) {
        if (node == null || !key.equals(node.key()) || node.xMetres() != key.xMetres(spacing) || node.zMetres() != key.zMetres(spacing)
                || node.areaSquareMetres() != area || !Double.isFinite(node.bedrockYMetres()) || !Double.isFinite(node.porosity())
                || node.porosity() < 0 || node.porosity() >= 1 || node.fingerprint() == null || node.fingerprint().isBlank())
            throw rejected(RejectionReason.INVALID_EVIDENCE, "Global node does not match square control-volume identity");
        nonnegative(node.sedimentSolidCubicMetres(), node.storedWaterCubicMetres());
    }
    private static Inventory inventory(Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeState> nodes,
                                       Map<GlobalNaturalHistory.NodeKey, Double> fractions, boolean complement) {
        double solid = 0, bulk = 0, water = 0;
        for (var node : nodes.values()) {
            double alpha = fractions.getOrDefault(node.key(), 0.0); if (complement) alpha = 1 - alpha;
            solid += alpha * node.sedimentSolidCubicMetres(); bulk += alpha * node.sedimentSolidCubicMetres() / (1 - node.porosity());
            water += alpha * node.storedWaterCubicMetres();
        }
        nonnegative(solid, bulk, water); return new Inventory(solid, bulk, water);
    }
    private static final class Totals {
        double detached, entrained, deposited, rain, nonRunoff, solidIn, solidOut, solidExchange, waterIn, waterOut, waterExchange;
        void local(GlobalNaturalHistory.NodeStep h, double alpha) {
            detached += alpha * h.detachedBedrockCubicMetres(); entrained += alpha * h.entrainedSedimentCubicMetres();
            deposited += alpha * h.depositedSolidCubicMetres(); rain += alpha * h.rainfallCubicMetres(); nonRunoff += alpha * h.nonRunoffCubicMetres();
        }
        void transfer(PartitionedTransfer receipt, boolean complement) {
            double in = complement ? receipt.complementExternalImport() : receipt.requestedExternalImport();
            double out = complement ? receipt.complementExternalExport() : receipt.requestedExternalExport();
            double exchange = (complement ? -1 : 1) * receipt.requestedToComplement();
            if (receipt.receipt().kind() == GlobalNaturalHistory.TransferKind.ROUTED_WATER) {
                waterIn += in; waterOut += out; waterExchange += exchange;
            } else { solidIn += in; solidOut += out; solidExchange += exchange; }
        }
        void add(Totals other) {
            detached += other.detached; entrained += other.entrained; deposited += other.deposited; rain += other.rain; nonRunoff += other.nonRunoff;
            solidIn += other.solidIn; solidOut += other.solidOut; solidExchange += other.solidExchange;
            waterIn += other.waterIn; waterOut += other.waterOut; waterExchange += other.waterExchange;
        }
    }
    private static Account account(Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeState> before,
            Map<GlobalNaturalHistory.NodeKey, GlobalNaturalHistory.NodeState> after,
            Map<GlobalNaturalHistory.NodeKey, Double> fractions, boolean complement, Totals t, GlobalNaturalHistory.Recipe recipe) {
        Inventory a = inventory(before, fractions, complement), b = inventory(after, fractions, complement);
        double solidResidual = a.sedimentSolidCubicMetres() + t.detached + t.solidIn - b.sedimentSolidCubicMetres() - t.solidOut - t.solidExchange;
        double waterResidual = a.storedWaterCubicMetres() + t.rain + t.waterIn - t.nonRunoff - b.storedWaterCubicMetres() - t.waterOut - t.waterExchange;
        equal(solidResidual, 0, recipe, "Observed solid balance", a.sedimentSolidCubicMetres() + t.detached + t.solidIn + Math.abs(t.solidExchange));
        equal(waterResidual, 0, recipe, "Observed water balance", a.storedWaterCubicMetres() + t.rain + t.waterIn + Math.abs(t.waterExchange));
        return new Account(a, b, new SolidAccount(a.sedimentSolidCubicMetres(), t.detached, t.solidIn, b.sedimentSolidCubicMetres(),
                t.solidOut, t.solidExchange, t.entrained, t.deposited, solidResidual),
                new WaterAccount(a.storedWaterCubicMetres(), t.rain, t.waterIn, t.nonRunoff, b.storedWaterCubicMetres(), t.waterOut, t.waterExchange, waterResidual));
    }
    static void verifyParent(Account r, Account c, GlobalNaturalHistory.SolidBalance solid,
                                     GlobalNaturalHistory.WaterBalance water, GlobalNaturalHistory.Recipe recipe) {
        double[] actual = {r.solid().initialSedimentCubicMetres() + c.solid().initialSedimentCubicMetres(),
                r.solid().detachedBedrockCubicMetres() + c.solid().detachedBedrockCubicMetres(), r.solid().externalImportCubicMetres() + c.solid().externalImportCubicMetres(),
                r.solid().finalSedimentCubicMetres() + c.solid().finalSedimentCubicMetres(), r.solid().externalExportCubicMetres() + c.solid().externalExportCubicMetres(),
                r.solid().entrainedSedimentCubicMetres() + c.solid().entrainedSedimentCubicMetres(), r.solid().depositedCubicMetres() + c.solid().depositedCubicMetres(),
                r.solid().residualCubicMetres() + c.solid().residualCubicMetres(), r.solid().netToOtherAccountCubicMetres() + c.solid().netToOtherAccountCubicMetres(),
                r.water().initialStoredCubicMetres() + c.water().initialStoredCubicMetres(), r.water().rainfallCubicMetres() + c.water().rainfallCubicMetres(),
                r.water().externalImportCubicMetres() + c.water().externalImportCubicMetres(), r.water().nonRunoffCubicMetres() + c.water().nonRunoffCubicMetres(),
                r.water().finalStoredCubicMetres() + c.water().finalStoredCubicMetres(), r.water().externalExportCubicMetres() + c.water().externalExportCubicMetres(),
                r.water().residualCubicMetres() + c.water().residualCubicMetres(), r.water().netToOtherAccountCubicMetres() + c.water().netToOtherAccountCubicMetres()};
        double[] expected = {solid.initialSedimentCubicMetres(), solid.detachedBedrockCubicMetres(), solid.importedCubicMetres(),
                solid.finalSedimentCubicMetres(), solid.exportedCubicMetres(), solid.entrainedSedimentCubicMetres(), solid.depositedCubicMetres(), solid.residualCubicMetres(), 0,
                water.initialStoredCubicMetres(), water.rainfallCubicMetres(), water.importedCubicMetres(), water.nonRunoffCubicMetres(), water.finalStoredCubicMetres(),
                water.exportedCubicMetres(), water.residualCubicMetres(), 0};
        double solidScale = scale(solid.initialSedimentCubicMetres(), solid.detachedBedrockCubicMetres(),
                solid.importedCubicMetres(), solid.finalSedimentCubicMetres(), solid.exportedCubicMetres(),
                solid.entrainedSedimentCubicMetres(), solid.depositedCubicMetres(),
                r.solid().netToOtherAccountCubicMetres(), c.solid().netToOtherAccountCubicMetres());
        double waterScale = scale(water.initialStoredCubicMetres(), water.rainfallCubicMetres(), water.importedCubicMetres(),
                water.nonRunoffCubicMetres(), water.finalStoredCubicMetres(), water.exportedCubicMetres(),
                r.water().netToOtherAccountCubicMetres(), c.water().netToOtherAccountCubicMetres());
        for (int i = 0; i < actual.length; i++) equal(actual[i], expected[i], recipe,
                "Subaccounts do not sum to parent at field " + i, i < 9 ? solidScale : waterScale);
    }
    private static double scale(double... values) {
        double scale = 1;
        for (double value : values) scale = Math.max(scale, Math.abs(value));
        return scale;
    }
    private static void nonnegative(double... values) {
        for (double value : values) if (!Double.isFinite(value) || value < 0)
            throw rejected(RejectionReason.INVALID_EVIDENCE, "Nonfinite or negative observed physical stock");
    }
    private static double tolerance(double scale, GlobalNaturalHistory.Recipe recipe) {
        return 1e-8 + recipe.relativeBalanceTolerance() * Math.max(1, Math.abs(scale));
    }
    private static void equal(double actual, double expected, GlobalNaturalHistory.Recipe recipe, String detail) {
        equal(actual, expected, recipe, detail, Math.max(Math.abs(actual), Math.abs(expected)));
    }
    private static void equal(double actual, double expected, GlobalNaturalHistory.Recipe recipe, String detail, double scale) {
        if (!Double.isFinite(actual) || !Double.isFinite(expected) || Math.abs(actual - expected) > tolerance(scale, recipe))
            throw rejected(RejectionReason.INVALID_EVIDENCE, detail + ": " + actual + " != " + expected);
    }
    private static double sum(Map<?, Double> values) { double sum = 0; for (double value : values.values()) sum += value; return sum; }
    private static <K extends Comparable<K>> Map<K, Double> immutable(Map<K, Double> values) { return Collections.unmodifiableMap(new TreeMap<>(values)); }
    private static Rejected rejected(RejectionReason reason, String detail) { return new Rejected(reason, detail); }
}
