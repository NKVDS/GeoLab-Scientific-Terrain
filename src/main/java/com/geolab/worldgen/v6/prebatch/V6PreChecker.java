package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AdjustmentDirective;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry.Violation;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.List;

/**
 * Role 2 — PreChecker (PC): Independent geophysical and topological gatekeeper auditing
 * PreGenerator (PG) outputs before freezing {@link FrozenPreBatchTile}.
 *
 * <ul>
 *   <li>{@code PC-01}: Geophysical covariance (crust-isostasy ratio, geothermal-magma/fault coupling,
 *       contact aureole consistency)</li>
 *   <li>{@code PC-02}: Landform existence conditions (relief vs ELA viability)</li>
 *   <li>{@code PC-03}: Mode-A designated system command fidelity &amp; {@code Y = -1500..4000} carrier bounds</li>
 *   <li>{@code PC-04}: Macro Drainage DAG acyclicity (zero topological cycles)</li>
 * </ul>
 */
public final class V6PreChecker {
    public static final int MAX_PRE_ATTEMPTS = 3;

    private V6PreChecker() {}

    public static FrozenPreBatchTile generateAndVerifyTile(
            V6WorldIdentity identity,
            V6ModuleRegistry registry,
            int tileX,
            int tileZ
    ) {
        CausalDomainEnvelope envelope = registry.require(identity.designatedSystemId())
                .designatedEnvelopeFor(identity.climateThermalCode(), identity.moistureClass(), identity.mountainSkeleton());

        CheckerRuleRegistry.AuditReport lastReport = null;
        for (int attempt = 0; attempt < MAX_PRE_ATTEMPTS; attempt++) {
            FrozenPreBatchTile candidate = V6PreGenerator.generateCandidate(identity, registry, tileX, tileZ, attempt);
            CheckerRuleRegistry.AuditReport report = auditCandidate(identity, envelope, candidate, attempt);
            if (report.passed()) {
                return new FrozenPreBatchTile(
                        candidate.tileX(), candidate.tileZ(), attempt, candidate.fieldBus(),
                        extractModules(candidate), extractSubtypes(candidate), extractRules(candidate),
                        extractFlags(candidate), extractPotentials(candidate), extractDownstream(candidate),
                        report
                );
            }
            lastReport = report;
        }
        throw new IllegalStateException("V6 PreChecker rejected Pre-Batch tile (" + tileX + "," + tileZ
                + ") after " + MAX_PRE_ATTEMPTS + " attempts: " + (lastReport != null ? lastReport.violations() : "unknown"));
    }

    public static CheckerRuleRegistry.AuditReport auditCandidate(
            V6WorldIdentity identity,
            CausalDomainEnvelope envelope,
            FrozenPreBatchTile tile,
            int attempt
    ) {
        List<CheckerRuleRegistry.PreCheckRule<FrozenPreBatchTile>> rules = List.of(
                (t, sink) -> checkPc01GeophysicalCovariance(envelope, t, sink),
                (t, sink) -> checkPc02LandformExistence(envelope, t, sink),
                (t, sink) -> checkPc03ModeAFidelityAndCarrierEnvelope(identity, envelope, t, sink),
                V6PreChecker::checkPc04DrainageDagAcyclicity
        );
        return CheckerRuleRegistry.runPreChecks(attempt, tile, rules);
    }

    private static void checkPc01GeophysicalCovariance(
            CausalDomainEnvelope envelope,
            FrozenPreBatchTile tile,
            List<Violation> sink
    ) {
        FoundationFieldBus bus = tile.fieldBus();
        // A cold mountain above the regional tree line can lie entirely below today's ELA.
        // A negative modern ice budget is a valid climatic end member in format 12.
        if (RegionalLandscape.from(bus) != null) {
            RegionalLandscape.verifyTile(tile, sink);
            if (RegionalLandscape.from(bus).relief()==null || !sink.isEmpty()) return;
        }
        for (int gz = 0; gz < FrozenPreBatchTile.GRID_DIM; gz += 2) {
            int wz = tile.cellCenterZ(gz);
            for (int gx = 0; gx < FrozenPreBatchTile.GRID_DIM; gx += 2) {
                int wx = tile.cellCenterX(gx);
                var crust = bus.crustAt(wx, wz);
                var magma = bus.magmaAt(wx, wz);
                var stress = bus.stressAt(wx, wz);
                var geo = bus.geothermalAt(wx, wz);

                if (crust.thicknessKm() < envelope.minCrustThicknessKm() - 0.5
                        || crust.thicknessKm() > envelope.maxCrustThicknessKm() + 0.5) {
                    sink.add(new Violation("PC-01-CRUST-ENVELOPE", "D_crust", wx, wz,
                            "Crust thickness outside causal envelope: " + crust.thicknessKm() + " km",
                            AdjustmentDirective.CLAMP_ENVELOPE_AND_RECHECK));
                    return;
                }
                // High geothermal anomaly (>= 105 mW/m^2) MUST be causally backed by shallow magma stock, conduit, or shear fault
                if (geo.heatFluxMwM2() >= 105.0) {
                    double causalSupport = magma.hydrothermalStockIntensity()
                            + magma.volcanicConduitIntensity()
                            + stress.shearProximity() * stress.thrustProximity();
                    if (causalSupport < 0.25) {
                        sink.add(new Violation("PC-01-UNCOUPLED-GEOTHERMAL", "Q_geo", wx, wz,
                                "High geothermal flux " + geo.heatFluxMwM2()
                                        + " mW/m^2 lacks magmatic or deep shear fault support",
                                AdjustmentDirective.FATAL_UNRECOVERABLE));
                        return;
                    }
                }
            }
        }
    }

    private static void checkPc02LandformExistence(
            CausalDomainEnvelope envelope,
            FrozenPreBatchTile tile,
            List<Violation> sink
    ) {
        FoundationFieldBus bus = tile.fieldBus();
        var landscape=RegionalLandscape.from(bus);
        if (landscape!=null && landscape.relief()!=null) {
            checkCatchments(tile,landscape.relief(),sink);
            return;
        }
        if (!envelope.requiresSufficientReliefAboveEla()) return;
        double maxSummitCapableM = Double.NEGATIVE_INFINITY;
        double minLocalElaM = Double.POSITIVE_INFINITY;
        for (int gz = FrozenPreBatchTile.HALO_CELLS; gz < FrozenPreBatchTile.HALO_CELLS + FrozenPreBatchTile.CORE_CELLS; gz++) {
            int wz = tile.cellCenterZ(gz);
            for (int gx = FrozenPreBatchTile.HALO_CELLS; gx < FrozenPreBatchTile.HALO_CELLS + FrozenPreBatchTile.CORE_CELLS; gx++) {
                int wx = tile.cellCenterX(gx);
                double potentialSummit = envelope.maxSummitEnvelopeM();
                double crustBase = bus.crustAt(wx, wz).isostaticBaseElevationM();
                maxSummitCapableM = Math.max(maxSummitCapableM, Math.min(potentialSummit, crustBase + 1650.0));
                minLocalElaM = Math.min(minLocalElaM, bus.localElaElevationM(wx, wz));
            }
        }
        // Even arid B high mountains must support high periglacial/nival summits near or above ELA
        if (maxSummitCapableM < minLocalElaM - 350.0) {
            sink.add(new Violation("PC-02-INSUFFICIENT-NIVAL-RELIEF", envelope.moduleId(),
                    tile.windowMinX(), tile.windowMinZ(),
                    "Max summit capability " + maxSummitCapableM + "m too far below ELA " + minLocalElaM + "m",
                    AdjustmentDirective.CLAMP_ENVELOPE_AND_RECHECK));
        }
    }

    // A cold or arid massif may legitimately lack modern ice. Verify the actual
    // structural divides and receiving beds instead of imposing a modern ELA.
    private static void checkCatchments(FrozenPreBatchTile tile,CatchmentRelief relief,List<Violation> sink) {
        int start=FrozenPreBatchTile.HALO_CELLS;
        int end=start+FrozenPreBatchTile.CORE_CELLS;
        for (int j=start;j<end;j++) for (int i=start;i<end;i++) {
            int x=tile.cellCenterX(i),z=tile.cellCenterZ(j);
            int s=relief.station(x,z);
            var fold=relief.foldAt(x,z);
            var a=relief.axis(fold,s);
            var b=relief.axis(fold,s+Integer.compare(a.low(),s));
            var branch=relief.inlet(fold,s);
            boolean valid=fold.left()<fold.low() && fold.low()<fold.right()
                    && a.elevationM()>=b.elevationM() && b.elevationM()>=a.baseM()
                    && Double.isFinite(a.elevationM()) && a.widthM()>0;
            if (branch!=null) {
                int mouth=branch.mouth().s();
                int mt=(int)Math.round(branch.mouth().centre());
                int mx=relief.x(mouth,mt),mz=relief.z(mouth,mt);
                var receiver=relief.at(mx,mz);
                int t=(int)Math.round(branch.mouth().centre()+branch.side()*fold.span(fold.low()+branch.side())*0.53);
                double flank=tile.fieldBus().crustAt(relief.x(mouth,t),relief.z(mouth,t)).isostaticBaseElevationM();
                valid &= branch.saddle().left()<mouth && mouth<branch.saddle().right()
                        && branch.reach()<fold.span(fold.low()+branch.side())
                        && flank>branch.mouth().elevationM() && branch.climb(branch.reach())>0
                        && receiver!=null && receiver.axis().transverse().low()==fold.low()
                        && receiver.valleyM()<=branch.mouth().elevationM();
            }
            if (!valid) {
                sink.add(new Violation("PC-02-CATCHMENT", "structural_drainage",x,z,
                        "Divide, contributing flank or receiving valley is inconsistent",
                        AdjustmentDirective.FATAL_UNRECOVERABLE));
                return;
            }
        }
    }

    private static void checkPc03ModeAFidelityAndCarrierEnvelope(
            V6WorldIdentity identity,
            CausalDomainEnvelope envelope,
            FrozenPreBatchTile tile,
            List<Violation> sink
    ) {
        int minAllowedWorldY = TallWorldSpec.NATURAL_MIN_Y;
        int maxAllowedWorldY = TallWorldSpec.NATURAL_MAX_Y;
        int envMinY = V6WorldIdentity.toWorldY(envelope.minValleyFloorM());
        int envMaxY = V6WorldIdentity.toWorldY(envelope.maxSummitEnvelopeM());
        if (envMinY < minAllowedWorldY || envMaxY > maxAllowedWorldY) {
            sink.add(new Violation("PC-03-CARRIER-ENVELOPE-OVERFLOW", envelope.moduleId(),
                    tile.windowMinX(), tile.windowMinZ(),
                    "Envelope world Y [" + envMinY + ", " + envMaxY + "] exceeds [-1500, 4000]",
                    AdjustmentDirective.RELAX_RELIEF_AMPLITUDE));
            return;
        }
        if (identity.scopeMode() == V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM) {
            for (int i = 0; i < FrozenPreBatchTile.TOTAL_CELLS; i++) {
                if (!identity.designatedSystemId().equals(tile.moduleIdAtCell(i))) {
                    sink.add(new Violation("PC-03-DESIGNATED-SYSTEM-DRIFT", tile.moduleIdAtCell(i),
                            tile.windowMinX(), tile.windowMinZ(),
                            "Mode-A tile allocated unrequested landform module " + tile.moduleIdAtCell(i),
                            AdjustmentDirective.FATAL_UNRECOVERABLE));
                    return;
                }
            }
        }
    }

    private static void checkPc04DrainageDagAcyclicity(FrozenPreBatchTile tile, List<Violation> sink) {
        // 0 = unvisited, 1 = visiting, 2 = verified acyclic
        byte[] state = new byte[FrozenPreBatchTile.TOTAL_CELLS];
        for (int start = 0; start < FrozenPreBatchTile.TOTAL_CELLS; start++) {
            if (state[start] == 2) continue;
            int cur = start;
            while (cur >= 0) {
                if (state[cur] == 1) {
                    sink.add(new Violation("PC-04-DRAINAGE-CYCLE", "MacroDrainageDAG",
                            tile.windowMinX(), tile.windowMinZ(),
                            "Cycle detected in Pre-Batch Macro Drainage DAG at cell " + cur,
                            AdjustmentDirective.FATAL_UNRECOVERABLE));
                    return;
                }
                if (state[cur] == 2) break;
                state[cur] = 1;
                int next = tile.downstreamIndexAtCell(cur);
                if (next >= 0 && tile.potentialElevationAtCell(next) >= tile.potentialElevationAtCell(cur)) {
                    sink.add(new Violation("PC-04-UPHILL-MACRO-FLOW", "MacroDrainageDAG",
                            tile.windowMinX(), tile.windowMinZ(),
                            "Non-descending macro potential edge " + cur + " -> " + next,
                            AdjustmentDirective.FATAL_UNRECOVERABLE));
                    return;
                }
                cur = next;
            }
            cur = start;
            while (cur >= 0 && state[cur] == 1) {
                state[cur] = 2;
                cur = tile.downstreamIndexAtCell(cur);
            }
        }
    }

    private static String[] extractModules(FrozenPreBatchTile t) {
        String[] a = new String[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.moduleIdAtCell(i);
        return a;
    }

    private static FrozenPreBatchTile.MacroSubtype[] extractSubtypes(FrozenPreBatchTile t) {
        FrozenPreBatchTile.MacroSubtype[] a = new FrozenPreBatchTile.MacroSubtype[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.subtypeAtCell(i);
        return a;
    }

    private static String[] extractRules(FrozenPreBatchTile t) {
        String[] a = new String[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.judgmentRuleAtCell(i);
        return a;
    }

    private static int[] extractFlags(FrozenPreBatchTile t) {
        int[] a = new int[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.edgeFlagsAtCell(i);
        return a;
    }

    private static double[] extractPotentials(FrozenPreBatchTile t) {
        double[] a = new double[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.potentialElevationAtCell(i);
        return a;
    }

    private static int[] extractDownstream(FrozenPreBatchTile t) {
        int[] a = new int[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.downstreamIndexAtCell(i);
        return a;
    }
}
