package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.v6.core.V6WorldIdentity;
import java.util.List;
import java.util.Objects;

/**
 * Self-contained plug-in interface for a macro landform system in GeoLab V6.
 *
 * <p>Guarantees lossless O(1) extensibility: adding a 2nd, 10th, or 50th landform module
 * never touches existing module source files or adds O(N^2) pairwise transition code.
 * All inter-module boundaries interact solely through {@link FoundationFieldBus}
 * and {@link BoundaryPortContract}.</p>
 */
public interface MacroLandformModule {

    record BoundaryConnection(
            String connectionId,
            int sourceX,
            int sourceZ,
            int targetX,
            int targetZ,
            int sourceFloorY,
            int targetFloorY,
            BoundaryPortContract.PortState emitted,
            BoundaryPortContract.PortAcceptanceSpec receiver,
            LithologyProvenanceVector expectedSourceProvenance,
            LithologyProvenanceVector expectedTargetProvenance,
            boolean boundaryOutlet
    ) {
        public BoundaryConnection {
            Objects.requireNonNull(connectionId, "connectionId");
            Objects.requireNonNull(emitted, "emitted");
            Objects.requireNonNull(receiver, "receiver");
            Objects.requireNonNull(expectedSourceProvenance, "expectedSourceProvenance");
            if (!boundaryOutlet && expectedTargetProvenance == null) {
                throw new IllegalArgumentException("An interior connection requires target provenance evidence");
            }
        }
    }

    /** Synthesizes columns and diagnostic port states within a 512m Main-Batch domain. */
    interface DomainSynthesizer {
        V6ColumnProfile synthesizeColumn(FoundationFieldBus fieldBus, int worldX, int worldZ, int mainAttempt);

        BoundaryPortContract.PortState emittedOutletPort(FoundationFieldBus fieldBus, int worldX, int worldZ);

        default BoundaryPortContract.PortState emittedOutletPort(
                FoundationFieldBus fieldBus, int worldX, int worldZ, int mainAttempt) {
            return emittedOutletPort(fieldBus, worldX, worldZ);
        }

        default BoundaryPortContract.PortState emittedOutletPort(FoundationFieldBus fieldBus,
                int worldX, int worldZ, int mainAttempt, V6ColumnProfile witness) {
            return emittedOutletPort(fieldBus, worldX, worldZ, mainAttempt);
        }

        default LithologyProvenanceVector expectedUpstreamProvenance(
                FoundationFieldBus fieldBus, int worldX, int worldZ) {
            return null;
        }

        default List<BoundaryConnection> auditConnections(FoundationFieldBus fieldBus,
                int minX, int minZ, int maxXExclusive, int maxZExclusive, int mainAttempt) {
            return List.of();
        }

        default long estimatedRetainedBytes() {
            return 0;
        }
    }

    /** Canonical namespaced ID, e.g. {@code "geolab:glaciated_alpine"}. */
    String moduleId();

    String displayNameZh();

    String displayNameEn();

    /**
     * Returns the geophysical and elevation subspace envelope required when the player
     * selects this module in Mode A ({@link V6WorldIdentity.ScopeMode#DESIGNATED_SYSTEM}).
     */
    CausalDomainEnvelope designatedEnvelopeFor(String thermalCode, String moistureClass, String mountainSkeleton);

    /**
     * Evaluates macro physical suitability score in [0, 1] for Mode B planetary free-coupling
     * judgment routing based solely on read-only Pre-Batch foundation fields.
     */
    double macroSuitabilityScore(FoundationFieldBus fieldBus, int worldX, int worldZ);

    /** Physical boundary port acceptance contract at the upstream entry of this landform system. */
    BoundaryPortContract.PortAcceptanceSpec systemEntryAcceptance();

    /** Exhaustive list of concrete situation &amp; edge-case leaf IDs declared by this module. */
    List<String> declaredSituationIds();

    /** Stable manifest arity. Additional format-specific refinements use the terrain version. */
    default int manifestRootCount() { return declaredSituationIds().size(); }

    /** Creates a thread-safe stateless or immutable-config domain synthesizer for the bound world. */
    DomainSynthesizer createSynthesizer(V6WorldIdentity worldIdentity);

    /** Optional module-specific MainChecker rules composed orthogonally with universal MC-01..MC-05 gates. */
    default List<CheckerRuleRegistry.MainCheckRule<V6ColumnProfile>> moduleColumnCheckRules() {
        return List.of();
    }
}
