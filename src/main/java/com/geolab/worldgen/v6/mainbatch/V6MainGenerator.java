package com.geolab.worldgen.v6.mainbatch;

import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile;
import com.geolab.worldgen.v6.spi.BoundaryPortContract;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;

/**
 * Role 3 — MainGenerator (MG): Executes Situation &amp; Edge-Case Judgment Trees and single-pass
 * 3D parametric landform synthesis over a {@link FrozenPreBatchTile}.
 */
public final class V6MainGenerator {
    private V6MainGenerator() {}

    public static FrozenSituationDomain generateDomainCandidate(
            V6WorldIdentity identity,
            V6ModuleRegistry registry,
            FrozenPreBatchTile preTile,
            int domainX,
            int domainZ,
            int attempt
    ) {
        int centerWorldX = domainX * FrozenSituationDomain.CORE_SIZE_M + FrozenSituationDomain.CORE_SIZE_M / 2;
        int centerWorldZ = domainZ * FrozenSituationDomain.CORE_SIZE_M + FrozenSituationDomain.CORE_SIZE_M / 2;
        String moduleId = preTile.moduleIdAtWorld(centerWorldX, centerWorldZ);
        MacroLandformModule module = registry.require(moduleId);
        MacroLandformModule.DomainSynthesizer synthesizer = module.createSynthesizer(identity);
        FoundationFieldBus bus = preTile.fieldBus();

        int n = FrozenSituationDomain.TOTAL_NODES;
        String[] situations = new String[n];
        BoundaryPortContract.PortState[] ports = new BoundaryPortContract.PortState[n];
        V6ColumnProfile[] witnesses = new V6ColumnProfile[n];

        int windowMinX = domainX * FrozenSituationDomain.CORE_SIZE_M - FrozenSituationDomain.HALO_M;
        int windowMinZ = domainZ * FrozenSituationDomain.CORE_SIZE_M - FrozenSituationDomain.HALO_M;

        for (int gz = 0; gz < FrozenSituationDomain.GRID_DIM; gz++) {
            int wz = windowMinZ + gz * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
            for (int gx = 0; gx < FrozenSituationDomain.GRID_DIM; gx++) {
                int wx = windowMinX + gx * FrozenSituationDomain.NODE_STEP_M + FrozenSituationDomain.NODE_STEP_M / 2;
                int idx = gz * FrozenSituationDomain.GRID_DIM + gx;
                V6ColumnProfile col = synthesizer.synthesizeColumn(bus, wx, wz, attempt);
                witnesses[idx] = col;
                situations[idx] = col.situationId();
                ports[idx] = synthesizer.emittedOutletPort(bus, wx, wz, attempt, col);
            }
        }

        return new FrozenSituationDomain(
                domainX, domainZ, attempt, bus, module, synthesizer,
                situations, ports, witnesses,
                CheckerRuleRegistry.AuditReport.pass("PENDING_MC", attempt)
        );
    }
}
