package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlan;
import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalInt;

/**
 * Local basin compilation AFTER the final dry metre surface is frozen. Never
 * shifts an old water surface, digs a lake to satisfy exhibit demand, or uses
 * a routing potential as terrain. The basin solver's static recharge/leakage
 * model and conservative block quantization remain explicit teaching proxies.
 *
 * The parent must provide the complete basin support, recharge and all lowest
 * boundary escapes. This class verifies that contract against the dry surface;
 * it does not invent catchment recharge or claim a realized downstream stream,
 * fluid-tick stability, final chunks, player access, or regional 3:2 evidence.
 */
public final class StagedMetreHydrology {
    public static final String VERSION = "metre-final-dry-hydrology-v1";

    public record Outlet(String id, int x, int z, double bedY) {
        public Outlet {
            text(id);
            if (!Double.isFinite(bedY)) throw new IllegalArgumentException("Non-finite outlet bed");
        }
    }

    public record Parent(String id, String conditionsFingerprint, String dryFingerprint,
                         int seedX, int seedZ, List<Outlet> outlets,
                         StaticBasinSolver.WaterBudget budget) {
        public Parent {
            text(id); text(conditionsFingerprint); text(dryFingerprint);
            java.util.Objects.requireNonNull(budget);
            outlets = List.copyOf(outlets).stream().sorted(Comparator.comparing(Outlet::id)).toList();
            var ids = new HashSet<String>();
            var positions = new HashSet<StaticBasinSolver.Cell>();
            for (Outlet outlet : outlets) {
                if (!ids.add(outlet.id) || !positions.add(new StaticBasinSolver.Cell(outlet.x, outlet.z)))
                    throw new IllegalArgumentException("Duplicate shared basin outlet");
            }
        }
    }

    public enum Failure { SEARCH_EXHAUSTED_UNKNOWN, INVALID_PARENT, SUBSTRATE_MISMATCH, UNRESOLVED_BOUNDARY }
    public static final class CompilationFailure extends IllegalStateException {
        private final Failure reason;
        private CompilationFailure(Failure reason, String detail) {
            super(reason + ": " + detail); this.reason = reason;
        }
        public Failure reason() { return reason; }
    }

    public record Witness(String fingerprint, String dryFingerprint, String parentId,
                          StaticBasinSolver.State state, int columns, double continuousWaterVolume,
                          double netRecharge, double surfaceOutflow, double groundwaterOutflow,
                          long quantizedWaterBlocks, String scope) {}

    /** Water occupies solidTopY+1 .. firstAirY-1; empty means no standing water. */
    public record Column(int solidTopY, OptionalInt waterFirstAirY) {
        public Column {
            java.util.Objects.requireNonNull(waterFirstAirY);
            if (waterFirstAirY.isPresent() && (long) waterFirstAirY.getAsInt() <= (long) solidTopY + 1)
                throw new IllegalArgumentException("Water must fit above the frozen solid surface");
        }
    }

    private final StagedMetrePatch dry;
    private final Parent parent;
    private final StaticBasinSolver.Result solution;
    private final StaticBasinSolver.BlockWater blockWater;
    private final Witness witness;

    private StagedMetreHydrology(StagedMetrePatch dry, Parent parent, StaticBasinSolver.Result solution,
                                 StaticBasinSolver.BlockWater blockWater, Witness witness) {
        this.dry = dry; this.parent = parent; this.solution = solution;
        this.blockWater = blockWater; this.witness = witness;
    }

    public static StagedMetreHydrology compile(StagedMetrePatch dry, Parent parent, int maximumColumns) {
        java.util.Objects.requireNonNull(dry); java.util.Objects.requireNonNull(parent);
        if (!parent.dryFingerprint.equals(dry.witness().patchFingerprint()))
            throw fail(Failure.SUBSTRATE_MISMATCH, "Dry geometry changed; re-plan water and outlet contracts");
        var bounds = dry.bounds();
        long count = (long) bounds.width() * bounds.depth();
        if (maximumColumns < 1 || count > maximumColumns || count > StaticBasinSolver.MAX_CELLS)
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN, "Basin exceeds one-metre sampling budget; do not shrink or coarsen it");
        if (bounds.width() < 3 || bounds.depth() < 3)
            throw fail(Failure.INVALID_PARENT, "Basin support needs an interior and complete boundary");
        double[] bed = new double[(int) count];
        for (int z = 0; z < bounds.depth(); z++) for (int x = 0; x < bounds.width(); x++)
            bed[z * bounds.width() + x] = dry.stagedHeight(
                    Math.toIntExact((long) bounds.minX() + x), Math.toIntExact((long) bounds.minZ() + z));
        var grid = new StaticBasinSolver.Grid(bounds.width(), bounds.depth(), bounds.minX(), bounds.minZ(), 1, bed);
        int seed = index(bounds, parent.seedX, parent.seedZ);
        if (grid.boundary(seed)) throw fail(Failure.INVALID_PARENT, "Candidate basin seed is not interior");
        BitSet approved = new BitSet(grid.size());
        for (Outlet outlet : parent.outlets) {
            int i = index(bounds, outlet.x, outlet.z);
            if (!grid.boundary(i)) throw fail(Failure.INVALID_PARENT, "Shared outlet is not a boundary cell: " + outlet.id);
            if (Double.compare(grid.bed(i), outlet.bedY) != 0)
                throw fail(Failure.SUBSTRATE_MISMATCH, "Shared outlet no longer matches final bed: " + outlet.id);
            approved.set(i);
        }
        var solved = StaticBasinSolver.solve(grid, seed, approved, parent.budget);
        if (solved.state() == StaticBasinSolver.State.UNRESOLVED_BOUNDARY)
            throw fail(Failure.UNRESOLVED_BOUNDARY, "Missing lowest escape or flooded support edge; no lake may be approved");
        var blocks = StaticBasinSolver.realizeBlocks(grid, solved);
        if(dry.lineage().isPresent()&&blocks.waterBlocks()>0)
            dry.lineage().orElseThrow().environment().requireNatural(blocks.firstAirY()-1);
        String fingerprint = fingerprint(parent);
        var witness = new Witness(fingerprint, parent.dryFingerprint, parent.id, solved.state(), grid.size(),
                solved.volume(), parent.budget.netRecharge(), solved.surfaceOutflow(), solved.groundwaterOutflow(),
                blocks.waterBlocks(), "final_dry_one_metre_basin_not_world_blocks_or_fluid_ticks");
        return new StagedMetreHydrology(dry, parent, solved, blocks, witness);
    }

    public java.util.Optional<MetreGenerationEvents.Lineage> lineage() {
        return dry.lineage().map(p->MetreGenerationEvents.append(p,MetreGenerationEvents.Stage.WATER,witness.fingerprint()));
    }
    public StagedMetrePatch dry() { return dry; }
    public Parent parent() { return parent; }
    public Witness witness() { return witness; }
    public StaticBasinSolver.Result solution() { return solution; }
    public String geometryRelation() { return "geolab:staged-metre-hydrology/" + witness.fingerprint; }

    /** Planning read only. A lake is either quantized here or absent, never shifted per column. */
    public Column stagedColumn(int x, int z) {
        int i = index(dry.bounds(), x, z);
        int solidTop = Math.toIntExact((long) Math.floor(dry.stagedHeight(x, z)));
        return new Column(solidTop, blockWater.wet(i) ? OptionalInt.of(blockWater.firstAirY()) : OptionalInt.empty());
    }

    /** Both dry and water fingerprints AND the combined witness must be approved. */
    public Reader approvedReader(WorldRecipe world, ExhibitSelection.Contract contract,
                                 ApprovedPlanProvider provider, String planId) {
        if (world == null || contract == null || provider == null || planId == null || planId.isBlank())
            throw new IllegalArgumentException("Missing water planning context");
        var recipe = world.selectionRecipe();
        if (recipe.modelMetresPerBlock() != 1 || dry.witness().minSurface() < recipe.minY()
                || dry.witness().maxSurface() >= recipe.maxYExclusive())
            throw new IllegalArgumentException("Final dry/water support does not fit the metre recipe envelope");
        synchronized (provider) {
            ApprovedPlan plan = approved(world, contract, provider);
            var candidate = plan.candidateFor(planId);
            if (!candidate.outcome().relations().contains(dry.geometryRelation())
                    || !candidate.outcome().relations().contains(geometryRelation()))
                throw new IllegalStateException("Approved candidate has another dry/water geometry");
            var record = plan.witnessRecords().get(planId);
            if (record == null || !record.summary().equals(witness.toString()))
                throw new IllegalStateException("Approved witness does not describe this final dry/water pair");
            return new Reader(world, contract, provider, planId, plan.approvalFingerprint());
        }
    }

    public final class Reader {
        private final WorldRecipe world;
        private final ExhibitSelection.Contract contract;
        private final ApprovedPlanProvider provider;
        private final String planId, approvalFingerprint;
        private Reader(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
                       String planId, String approvalFingerprint) {
            this.world = world; this.contract = contract; this.provider = provider;
            this.planId = planId; this.approvalFingerprint = approvalFingerprint;
        }
        public String planId() { return planId; }
        public String approvalFingerprint() { return approvalFingerprint; }
        public Column column(int x, int z) {
            synchronized (provider) {
                var plan = approved(world, contract, provider);
                if (!approvalFingerprint.equals(plan.approvalFingerprint()))
                    throw new IllegalStateException("Approval changed after final dry/water binding");
                return stagedColumn(x, z);
            }
        }
    }

    private static ApprovedPlan approved(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider) {
        var read = provider.consume(world, contract);
        if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
            throw new IllegalStateException("Metre hydrology blocked: " + read.status() + " " + read.detail());
        return read.plan().orElseThrow();
    }

    private static int index(StagedMetrePatch.Bounds b, int x, int z) {
        long dx = (long) x - b.minX(), dz = (long) z - b.minZ();
        if (dx < 0 || dz < 0 || dx >= b.width() || dz >= b.depth())
            throw fail(Failure.INVALID_PARENT, "Outside final dry support; no extrapolation");
        return (int) (dz * b.width() + dx);
    }
    private static String fingerprint(Parent p) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(VERSION, p.id, p.conditionsFingerprint, p.dryFingerprint,
                    Integer.toString(p.seedX), Integer.toString(p.seedZ),
                    Double.toHexString(p.budget.netRecharge()), Double.toHexString(p.budget.leakConductance()),
                    Double.toHexString(p.budget.receivingHead()), Integer.toString(p.outlets.size()))) add(digest, value);
            for (Outlet outlet : p.outlets) {
                add(digest, outlet.id); add(digest, Integer.toString(outlet.x));
                add(digest, Integer.toString(outlet.z)); add(digest, Double.toHexString(outlet.bedY));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void add(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing parent identity");
    }
    private static CompilationFailure fail(Failure reason, String detail) { return new CompilationFailure(reason, detail); }
}
