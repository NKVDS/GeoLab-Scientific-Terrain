package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlan;
import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Immutable, one-block-resolution staging surface. No world writes and no
 * legacy fallback. An approved reader serves exactly these sampled heights,
 * not a new call to a mutable host function or an unrelated old site planner.
 * This is substrate evidence only: no implied snow, water, deposits or role.
 */
public final class StagedMetrePatch {
    /** Already compiled native-metre dry geometry, not a legacy-world fallback. */
    public record DryColumn(double hostY, double surfaceY) {
        public DryColumn {
            if (!Double.isFinite(hostY) || !Double.isFinite(surfaceY) || surfaceY > hostY
                    || hostY < Integer.MIN_VALUE || hostY > Integer.MAX_VALUE
                    || surfaceY < Integer.MIN_VALUE || surfaceY > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Final dry geometry must be finite, integer-world bounded and cannot invent deposits");
        }
    }
    @FunctionalInterface public interface FinalDrySource { DryColumn column(int x, int z); }

    public record Bounds(int minX, int minZ, int width, int depth) {
        public Bounds {
            if (width < 1 || depth < 1 || (long) minX + width > Integer.MAX_VALUE
                    || (long) minZ + depth > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid staging support");
        }
    }
    public record Witness(String patchFingerprint, long columns, long removedCubicMetres,
                          double minSurface, double maxSurface, String scope) {}
    private final Bounds bounds;
    private final double[] heights;
    private final double[] hostHeights;
    private final Witness witness;
    private final MetreGenerationEvents.Lineage lineage;
    private final String geologicalFingerprint;

    private StagedMetrePatch(Bounds bounds, double[] heights, double[] hostHeights, Witness witness) {
        this(bounds, heights, hostHeights, witness, null);
    }
    private StagedMetrePatch(Bounds bounds, double[] heights, double[] hostHeights, Witness witness, MetreGenerationEvents.Lineage lineage) {
        this.bounds = bounds; this.heights = heights; this.hostHeights = hostHeights; this.witness = witness;
        this.lineage = lineage;
        this.geologicalFingerprint = lineage == null ? null : lineage.environment().geology()
                .map(com.geolab.worldgen.geology.GeologicalField::fingerprint).orElse(null);
    }
    // The environment captures its final geological source before a patch is frozen.
    String geologicalFingerprint() { return geologicalFingerprint; }
    public java.util.Optional<MetreGenerationEvents.Lineage> lineage() { return java.util.Optional.ofNullable(lineage); }
    /** Rebind immutable arrays without resampling or changing physical heights. */
    StagedMetrePatch withLineage(MetreGenerationEvents.Lineage lineage) {
        if(this.lineage!=null)throw new IllegalArgumentException("Cannot relabel an already tracked dry witness");
        String identity=MetreGenerationEvents.digest("common-native-dry-v1",witness.patchFingerprint(),lineage.fingerprint());
        var bound=new Witness(identity,witness.columns(),witness.removedCubicMetres(),witness.minSurface(),witness.maxSurface(),witness.scope()+";common-environment="+lineage.environment().fingerprint());
        return new StagedMetrePatch(bounds,heights,hostHeights,bound,lineage);
    }

    public static StagedMetrePatch sample(MetreValleyNetwork network, MetreValleyNetwork.Host host,
                                          String hostId, Bounds bounds, int maximumColumns) {
        long count = (long) bounds.width * bounds.depth;
        if (count > maximumColumns || maximumColumns < 1 || count > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Staging budget exhausted; approval cannot proceed");
        double[] values = new double[(int) count];
        double[] hosts = new double[(int) count];
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        long removed = 0;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            add(digest, "metre-stage-v1"); add(digest, network.fingerprint()); add(digest, bounds.toString());
            ByteBuffer bytes = ByteBuffer.allocate(16);
            for (int z = 0; z < bounds.depth; z++) for (int x = 0; x < bounds.width; x++) {
                var c = network.column(bounds.minX + x, bounds.minZ + z, host, hostId);
                values[z * bounds.width + x] = c.surfaceY();
                hosts[z * bounds.width + x] = c.hostY();
                min = Math.min(min, c.surfaceY()); max = Math.max(max, c.surfaceY());
                removed = Math.addExact(removed, (long) Math.floor(c.hostY()) - (long) Math.floor(c.surfaceY()));
                bytes.clear(); bytes.putDouble(c.hostY()).putDouble(c.surfaceY()); digest.update(bytes.array());
            }
            var witness = new Witness(HexFormat.of().formatHex(digest.digest()), count, removed, min, max,
                    "analytic_one_block_columns_not_world_blocks");
            return new StagedMetrePatch(bounds, values, hosts, witness);
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    public Bounds bounds() { return bounds; }

    /**
     * Freeze composed native-metre dry geometry, without requiring a new
     * valley-network implementation for each existing process algorithm.
     * Raw or rescaled V3 teaching-window samples are not metre evidence.
     * Parent/process identity and every actual column enter the fingerprint;
     * water, deposits, snow, roles and approval must be supplied separately.
     */
    public static StagedMetrePatch sampleFinalDry(FinalDrySource source, String sourceIdentity,
                                                 Bounds bounds, int maximumColumns) {
        java.util.Objects.requireNonNull(source, "final dry source");
        java.util.Objects.requireNonNull(bounds, "staging bounds");
        if (sourceIdentity == null || sourceIdentity.isBlank())
            throw new IllegalArgumentException("Missing native-metre final geometry identity");
        long count = Math.multiplyExact((long) bounds.width(), (long) bounds.depth());
        if (maximumColumns < 1 || count > maximumColumns || count > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Staging budget exhausted; approval cannot proceed");
        double[] values = new double[(int) count];
        double[] hosts = new double[(int) count];
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        long removed = 0;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            add(digest, "metre-final-dry-stage-v1"); add(digest, sourceIdentity); add(digest, bounds.toString());
            ByteBuffer bytes = ByteBuffer.allocate(16);
            for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++) {
                DryColumn c = java.util.Objects.requireNonNull(source.column(bounds.minX() + x, bounds.minZ() + z),
                        "final dry column");
                values[z * bounds.width() + x] = c.surfaceY();
                hosts[z * bounds.width() + x] = c.hostY();
                min = Math.min(min, c.surfaceY()); max = Math.max(max, c.surfaceY());
                removed = Math.addExact(removed, (long) Math.floor(c.hostY()) - (long) Math.floor(c.surfaceY()));
                bytes.clear(); bytes.putDouble(c.hostY()).putDouble(c.surfaceY()); digest.update(bytes.array());
            }
            return new StagedMetrePatch(bounds, values, hosts, new Witness(HexFormat.of().formatHex(digest.digest()),
                    count, removed, min, max, "analytic_one_block_columns_not_world_blocks"));
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    public Witness witness() { return witness; }
    public String geometryRelation() { return "geolab:staged-metre-geometry/" + witness.patchFingerprint; }

    /** Planning-only read, never a block-write authorization. */
    public double stagedHeight(int x, int z) { return heights[index(x, z)]; }

    /** Original frozen pre-erosion host, so later cuts measure the union once. */
    public double stagedHostHeight(int x, int z) { return hostHeights[index(x, z)]; }

    /**
     * Freeze the selected geometry association. Role classification, full-domain
     * resources and final-world checks must be supplied by their actual planners;
     * this method cannot manufacture a 3:2 denominator or a material allowance.
     */
    public Reader approvedReader(WorldRecipe world, ExhibitSelection.Contract contract,
                                  ApprovedPlanProvider provider, String planId) {
        if (world == null || contract == null || provider == null || planId == null)
            throw new IllegalArgumentException("Missing planning context");
        return provider.withApprovalRead(() -> {
            ApprovedPlan plan = approved(world, contract, provider);
            var decision = plan.candidateFor(planId);
            if (!decision.outcome().relations().contains(geometryRelation()))
                throw new IllegalStateException("Approved candidate has another staging geometry");
            var record = plan.witnessRecords().get(planId);
            if (record == null || !record.summary().equals(witness.toString()))
                throw new IllegalStateException("Approved witness does not describe the sampled columns");
            return new Reader(world, contract, provider, planId, plan.approvalFingerprint());
        });
    }

    public final class Reader {
        private final WorldRecipe world;
        private final ExhibitSelection.Contract contract;
        private final ApprovedPlanProvider provider;
        private final String planId, approvalFingerprint;
        private Reader(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
                       String planId, String fingerprint) {
            this.world = world; this.contract = contract; this.provider = provider;
            this.planId = planId; this.approvalFingerprint = fingerprint;
        }
        public String approvalFingerprint() { return approvalFingerprint; }
        public String planId() { return planId; }
        public double height(int x, int z) {
            return provider.withApprovalRead(() -> {
                ApprovedPlan current = approved(world, contract, provider);
                if (!approvalFingerprint.equals(current.approvalFingerprint()))
                    throw new IllegalStateException("Approval changed after geometry binding");
                return stagedHeight(x, z);
            });
        }
    }
    private static ApprovedPlan approved(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider) {
        var read = provider.consume(world, contract);
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Metre generation blocked: " + read.status() + " " + read.detail());
        return read.plan().orElseThrow();
    }
    private int index(int x, int z) {
        long dx = (long) x - bounds.minX, dz = (long) z - bounds.minZ;
        if (dx < 0 || dz < 0 || dx >= bounds.width || dz >= bounds.depth)
            throw new IllegalArgumentException("Outside approved support; no extrapolated or legacy terrain");
        return (int) (dz * bounds.width + dx);
    }
    private static void add(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
}
