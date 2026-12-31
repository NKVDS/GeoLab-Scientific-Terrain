package com.geolab.worldgen.v6.mainbatch;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.Objects;

/**
 * Immutable Main-Batch output for a {@code 512m x 512m} situation domain plus its {@code 256m} halo
 * ({@code 1024m x 1024m} window sampled at {@code 32m} mesoscale situation/port lattice = {@code 32 x 32} nodes),
 * paired with on-demand exact {@code 1m} {@link V6ColumnProfile} synthesis.
 *
 * <p>Frozen only after passing all {@link V6MainChecker} gates ({@code MC-01..MC-05}).</p>
 */
public final class FrozenSituationDomain {
    public static final int CORE_SIZE_M = 512;
    public static final int HALO_M = 256;
    public static final int NODE_STEP_M = 32;
    public static final int CORE_NODES = CORE_SIZE_M / NODE_STEP_M; // 16
    public static final int HALO_NODES = HALO_M / NODE_STEP_M;      // 8
    public static final int GRID_DIM = CORE_NODES + 2 * HALO_NODES; // 32
    public static final int TOTAL_NODES = GRID_DIM * GRID_DIM;      // 1024

    public record NodeWitness(String situationId, int topY, boolean hasStandingWater,
                              ScientificRockType surfaceBedrock, ScientificRockType erraticClastRock,
                              double geothermalFluxMwM2, int netIceM) {
        private static NodeWitness from(V6ColumnProfile column) {
            return new NodeWitness(column.situationId(), column.topY(), column.hasStandingWater(),
                    column.surfaceBedrock(), column.erraticClastRock(), column.geothermalFluxMwM2(),
                    column.iceThicknessBlocks() - column.subglacialCavityBlocks());
        }
    }

    private final int domainX;
    private final int domainZ;
    private final int windowMinX;
    private final int windowMinZ;
    private final int acceptedAttempt;
    private final FoundationFieldBus fieldBus;
    private final MacroLandformModule module;
    private final MacroLandformModule.DomainSynthesizer synthesizer;
    private final String[] nodeSituationIds;
    private final BoundaryPortContract.PortState[] nodePortStates;
    private final V6ColumnProfile[] nodeWitnessColumns;
    private final NodeWitness[] auditedNodes;
    private final CheckerRuleRegistry.AuditReport auditReport;

    public FrozenSituationDomain(
            int domainX,
            int domainZ,
            int acceptedAttempt,
            FoundationFieldBus fieldBus,
            MacroLandformModule module,
            MacroLandformModule.DomainSynthesizer synthesizer,
            String[] nodeSituationIds,
            BoundaryPortContract.PortState[] nodePortStates,
            V6ColumnProfile[] nodeWitnessColumns,
            CheckerRuleRegistry.AuditReport auditReport
    ) {
        this.domainX = domainX;
        this.domainZ = domainZ;
        this.windowMinX = domainX * CORE_SIZE_M - HALO_M;
        this.windowMinZ = domainZ * CORE_SIZE_M - HALO_M;
        this.acceptedAttempt = acceptedAttempt;
        this.fieldBus = Objects.requireNonNull(fieldBus, "fieldBus");
        this.module = Objects.requireNonNull(module, "module");
        this.synthesizer = Objects.requireNonNull(synthesizer, "synthesizer");
        this.nodeSituationIds = nodeSituationIds;
        this.nodePortStates = nodePortStates;
        this.nodeWitnessColumns = nodeWitnessColumns;
        this.auditedNodes = null;
        this.auditReport = Objects.requireNonNull(auditReport, "auditReport");
    }

    private FrozenSituationDomain(FrozenSituationDomain candidate, CheckerRuleRegistry.AuditReport report) {
        this.domainX = candidate.domainX;
        this.domainZ = candidate.domainZ;
        this.windowMinX = candidate.windowMinX;
        this.windowMinZ = candidate.windowMinZ;
        this.acceptedAttempt = candidate.acceptedAttempt;
        this.fieldBus = candidate.fieldBus;
        this.module = candidate.module;
        this.synthesizer = candidate.synthesizer;
        this.nodeSituationIds = null;
        this.nodePortStates = null;
        this.nodeWitnessColumns = null;
        this.auditReport = report;
        this.auditedNodes = new NodeWitness[TOTAL_NODES];
        for (int i = 0; i < TOTAL_NODES; i++) {
            auditedNodes[i] = NodeWitness.from(candidate.nodeWitnessColumns[i]);
        }
    }

    FrozenSituationDomain withPassedAudit(CheckerRuleRegistry.AuditReport report) {
        if (!report.passed()) throw new IllegalArgumentException("Cannot freeze a rejected domain");
        return new FrozenSituationDomain(this, report);
    }

    public static int domainCoordForBlock(int blockCoord) {
        return Math.floorDiv(blockCoord, CORE_SIZE_M);
    }

    public int domainX() { return domainX; }
    public int domainZ() { return domainZ; }
    public int windowMinX() { return windowMinX; }
    public int windowMinZ() { return windowMinZ; }
    public int acceptedAttempt() { return acceptedAttempt; }
    public FoundationFieldBus fieldBus() { return fieldBus; }
    public MacroLandformModule module() { return module; }
    public MacroLandformModule.DomainSynthesizer synthesizer() { return synthesizer; }
    public CheckerRuleRegistry.AuditReport auditReport() { return auditReport; }

    public String situationAtNode(int idx) {
        return auditedNodes == null ? nodeSituationIds[idx] : auditedNodes[idx].situationId();
    }

    public BoundaryPortContract.PortState portAtNode(int idx) {
        return nodePortStates == null ? emittedPortAt(nodeX(idx), nodeZ(idx)) : nodePortStates[idx];
    }

    public V6ColumnProfile witnessColumnAtNode(int idx) {
        return nodeWitnessColumns == null ? synthesizeColumnAt(nodeX(idx), nodeZ(idx)) : nodeWitnessColumns[idx];
    }

    public NodeWitness observationAtNode(int idx) {
        return auditedNodes == null ? NodeWitness.from(nodeWitnessColumns[idx]) : auditedNodes[idx];
    }

    private int nodeX(int idx) { return windowMinX + (idx % GRID_DIM) * NODE_STEP_M + NODE_STEP_M / 2; }

    private int nodeZ(int idx) { return windowMinZ + (idx / GRID_DIM) * NODE_STEP_M + NODE_STEP_M / 2; }

    /** Synthesizes an exact 1m column using the MainChecker-approved attempt setting. */
    public V6ColumnProfile synthesizeColumnAt(int worldX, int worldZ) {
        return synthesizer.synthesizeColumn(fieldBus, worldX, worldZ, acceptedAttempt);
    }

    public BoundaryPortContract.PortState emittedPortAt(int worldX, int worldZ) {
        return synthesizer.emittedOutletPort(fieldBus, worldX, worldZ, acceptedAttempt);
    }

    public long estimatedBytes() {
        // Include conservative object, reference and cache entry overhead.
        long witnessBytes = auditedNodes == null ? 512L * 1024 : 96L * 1024;
        return Math.addExact(witnessBytes, Math.max(0L, synthesizer.estimatedRetainedBytes()));
    }
}
