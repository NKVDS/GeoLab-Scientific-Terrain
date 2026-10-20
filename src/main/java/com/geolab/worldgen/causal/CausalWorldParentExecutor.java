package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.contract.PlanningLayer;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** World-lifetime parent-history stage selected solely by the saved causal
 * manifest. Global node addresses express dependencies, not GLOBAL L6/L7 or
 * a prerequisite to reconstruct the entire world's tectonic history.
 * No legacy bridge/heightfield/water supplier is invoked on failure. */
public final class CausalWorldParentExecutor {
    public static final String EXECUTOR = "saved-causal-world-original-primal-parent-stage-v1";
    private final CausalWorldManifestStore.Lease owner;
    private final CausalWorldManifest manifest;
    private final GlobalPrimalNaturalHistory engine;
    public record Execution(GlobalPrimalNaturalHistory.Result history, long supportAdmissionWork, long totalWork) {
        public Execution {
            Objects.requireNonNull(history);
            if (supportAdmissionWork < 1 || totalWork != Math.addExact(supportAdmissionWork, history.work().logicalWork()))
                throw new IllegalArgumentException("Parent stage omitted support preparation from total cost");
        }
    }
    public record SurfaceExecution(Execution parent,
            GlobalPrimalSedimentSurface.Outcome<GlobalPrimalSedimentSurface.Program> surface,
            long supportPreparationWork, long totalWork) {
        public SurfaceExecution {
            Objects.requireNonNull(parent); Objects.requireNonNull(surface);
            if (supportPreparationWork < 0 || totalWork != Math.addExact(parent.totalWork(),
                    Math.addExact(supportPreparationWork, surface.workConsumed())))
                throw new IllegalArgumentException("Spatial stage omitted parent or support work");
        }
    }
    private CausalWorldParentExecutor(CausalWorldManifestStore.Lease owner, CausalWorldManifest manifest,
            GlobalPrimalNaturalHistory engine) {
        this.owner = owner; this.manifest = manifest; this.engine = engine;
    }
    public static CausalWorldParentExecutor open(CausalWorldManifestStore.Lease owner) {
        Objects.requireNonNull(owner); owner.requireOpen(); var manifest = owner.manifest();
        var activation = manifest.inputs().capabilitySelection().orElseThrow().declaration().activation();
        for (var layer : List.of(PlanningLayer.L5, PlanningLayer.L4, PlanningLayer.L1))
            if (!activation.active(layer)) throw new IllegalArgumentException("Saved parent stage is unavailable or unknown: " + layer);
        var source = CausalPrimalGeologicalSource.compile(manifest);
        var identity = new NaturalSparseParentPlan.Identity(manifest.seed(), CausalWorldManifest.MODEL,
                manifest.fingerprint(), source.hostFingerprint(), manifest.inputs().approvalEpoch());
        var engine = new GlobalPrimalNaturalHistory(identity, source, manifest.clock());
        owner.requireOpen(); PlanningCancellation.checkpoint();
        return new CausalWorldParentExecutor(owner, manifest, engine);
    }

    /** Every full original square touching the chunk contributes ALL five
     * nodes. Kernel dependencies then expand by physical history and actual
     * contemporary upstreams, rather than treating these edges as divides. */
    public Execution historyForChunk(int chunkX, int chunkZ) {
        owner.requireOpen(); PlanningCancellation.checkpoint();
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        long highX = (long) minX + 16, highZ = (long) minZ + 16;
        if (minX < -30_000_000 || minZ < -30_000_000 || highX > 30_000_000 || highZ > 30_000_000)
            throw new IllegalArgumentException("Causal demand exceeds the existing horizontal envelope");
        int spacing = manifest.clock().spacingMetres();
        long x0 = Math.floorDiv(minX, spacing), x1 = Math.floorDiv(highX - 1, spacing);
        long z0 = Math.floorDiv(minZ, spacing), z1 = Math.floorDiv(highZ - 1, spacing);
        long squares = Math.multiplyExact(x1 - x0 + 1, z1 - z0 + 1);
        long admission = Math.addExact(1, Math.multiplyExact(squares, 5));
        var saved = manifest.dependencies();
        long combined = Math.min(saved.maximumLogicalWork(), manifest.inputs().maximumCombinedWork());
        if (admission > saved.maximumGlobalNodes() || admission >= combined)
            throw new NaturalSparseParentPlan.SourceAllowanceExhausted("Original chunk support exceeds saved parent admission");
        var nodes = new TreeSet<NodeKey>();
        for (long x = x0; x <= x1; x++) for (long z = z0; z <= z1; z++) {
            PlanningCancellation.checkpoint();
            nodes.add(new NodeKey(x, z, NodeKind.CORNER)); nodes.add(new NodeKey(x + 1, z, NodeKind.CORNER));
            nodes.add(new NodeKey(x + 1, z + 1, NodeKind.CORNER)); nodes.add(new NodeKey(x, z + 1, NodeKind.CORNER));
            nodes.add(new NodeKey(x, z, NodeKind.CENTRE));
        }
        // Admission is reserved before allocating support; the remaining
        // immutable request allowance is shared by physical and source DAGs.
        var remaining = new GlobalPrimalNaturalHistory.Limits(saved.maximumGlobalNodes(), saved.maximumStageKeys(),
                saved.maximumFaces(), combined - admission,
                saved.maximumStackDepth(), saved.maximumElapsedMillis());
        var result = PlanningCancellation.run(() -> !owner.isOpen(), () ->
                engine.evaluateWithSources(nodes, remaining, manifest.sourceTraceLimits()));
        owner.requireOpen(); PlanningCancellation.checkpoint();
        return new Execution(result, admission, Math.addExact(admission, result.work().logicalWork()));
    }

    /** The saved reconstruction law consumes the ACTUAL natural source trace.
     * It does not fabricate a laboratory joint-history carrier. No water or
     * native approval follows from a complete stock-roof program. */
    public SurfaceExecution sedimentForChunk(int chunkX, int chunkZ) {
        var parent = historyForChunk(chunkX, chunkZ);
        if (parent.history().status() != GlobalPrimalNaturalHistory.Status.COMPLETE)
            return surfaceFailure(parent, "PARENT_" + parent.history().reason(), 0);
        long remaining = Math.min(manifest.dependencies().maximumLogicalWork(), manifest.inputs().maximumCombinedWork()) - parent.totalWork();
        long preparation = Math.addExact(1, parent.history().accountDomain().size());
        if (preparation >= remaining) return surfaceFailure(parent, "WORK_EXHAUSTED", 0);
        var squares = new ArrayList<GlobalPrimalSedimentSurface.Square>();
        for (var node : parent.history().accountDomain()) {
            owner.requireOpen(); PlanningCancellation.checkpoint();
            if (node.kind() == NodeKind.CENTRE) squares.add(new GlobalPrimalSedimentSurface.Square(node.x(), node.z()));
        }
        var saved = manifest.spatialPolicy().reconstruction();
        var limits = new GlobalPrimalSedimentSurface.Limits(saved.maximumTriangles(), saved.maximumSourceEntries(),
                saved.maximumRationalBits(), Math.min(saved.maximumWork(), remaining - preparation));
        var result = PlanningCancellation.run(() -> !owner.isOpen(), () ->
                GlobalPrimalSedimentSurface.compile(parent.history(), manifest.clock(), squares, limits));
        owner.requireOpen(); PlanningCancellation.checkpoint();
        return new SurfaceExecution(parent, result, preparation,
                Math.addExact(parent.totalWork(), Math.addExact(preparation, result.workConsumed())));
    }
    private static SurfaceExecution surfaceFailure(Execution parent, String reason, long preparation) {
        return new SurfaceExecution(parent, new GlobalPrimalSedimentSurface.Outcome<>(Optional.empty(), reason, 0), preparation,
                Math.addExact(parent.totalWork(), preparation));
    }
    public String manifestFingerprint() { owner.requireOpen(); return manifest.fingerprint(); }
    public boolean nativeWorldPublicationAuthorized() { return false; }
}
