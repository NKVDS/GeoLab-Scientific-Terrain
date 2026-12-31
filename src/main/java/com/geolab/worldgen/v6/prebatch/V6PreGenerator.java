package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.CompiledJudgmentTree;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.MacroLandformModule;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.List;

/**
 * Role 1 — PreGenerator (PG): Evaluates the exhaustive Macro Landform Judgment Tree over
 * single-pass geophysical fields and constructs an acyclic potential-ordered Macro Drainage DAG.
 */
public final class V6PreGenerator {

    public record MacroCellContext(
            V6WorldIdentity identity,
            CausalDomainEnvelope envelope,
            FoundationFieldBus.CrustSample crust,
            FoundationFieldBus.TectonicStressSample stress,
            FoundationFieldBus.MagmaIntrusionSample magma,
            FoundationFieldBus.GeothermalSample geothermal,
            FoundationFieldBus.Lithology3DSample lithology,
            FoundationFieldBus.PlanetaryClimateSample climate,
            double localElaM
    ) {
        public double isostaticReliefAboveElaM() {
            return (crust.isostaticBaseElevationM() + 900.0) - localElaM;
        }

        public double crustNormalized() {
            double span = Math.max(0.5, envelope.maxCrustThicknessKm() - envelope.minCrustThicknessKm());
            return (crust.thicknessKm() - envelope.minCrustThicknessKm()) / span;
        }
    }

    private static final CompiledJudgmentTree<MacroCellContext, FrozenPreBatchTile.MacroSubtype> MACRO_SUBTYPE_TREE =
            buildMacroSubtypeTree();

    private V6PreGenerator() {}

    private static CompiledJudgmentTree<MacroCellContext, FrozenPreBatchTile.MacroSubtype> buildMacroSubtypeTree() {
        var axialLeaf = CompiledJudgmentTree.<MacroCellContext, FrozenPreBatchTile.MacroSubtype>leaf(
                "PG-MACRO-AXIAL-ACCUMULATION-CORE", FrozenPreBatchTile.MacroSubtype.AXIAL_CREST_ACCUMULATION_CORE);
        var faultEscarpmentLeaf = CompiledJudgmentTree.<MacroCellContext, FrozenPreBatchTile.MacroSubtype>leaf(
                "PG-MACRO-FAULT-ESCARPMENT-FLANK", FrozenPreBatchTile.MacroSubtype.FAULT_ESCARPMENT_MASSIF_FLANK);
        var cirqueTroughLeaf = CompiledJudgmentTree.<MacroCellContext, FrozenPreBatchTile.MacroSubtype>leaf(
                "PG-MACRO-CIRQUE-TROUGH-BELT", FrozenPreBatchTile.MacroSubtype.DEEP_INCISED_CIRQUE_TROUGH_BELT);
        var piedmontOutletLeaf = CompiledJudgmentTree.<MacroCellContext, FrozenPreBatchTile.MacroSubtype>leaf(
                "PG-MACRO-PROGLACIAL-PIEDMONT-OUTLET", FrozenPreBatchTile.MacroSubtype.PROGLACIAL_PIEDMONT_TRANSITION);

        // Priority edge overrides -> continuous crustal/tectonic threshold splits
        var structuralBranch = CompiledJudgmentTree.softThresholdBranch(
                "PG-BRANCH-FAULT-ESCARPMENT",
                ctx -> ctx.stress().thrustProximity() - 0.68,
                0.08,
                faultEscarpmentLeaf,
                cirqueTroughLeaf
        );

        var elevationTierBranch = CompiledJudgmentTree.softThresholdBranch(
                "PG-BRANCH-CRUST-AXIAL-CORE",
                ctx -> ctx.crustNormalized() - 0.68,
                0.08,
                axialLeaf,
                CompiledJudgmentTree.softThresholdBranch(
                        "PG-BRANCH-PIEDMONT-MARGIN",
                        ctx -> 0.22 - ctx.crustNormalized(),
                        0.06,
                        piedmontOutletLeaf,
                        structuralBranch
                )
        );

        return new CompiledJudgmentTree<>("geolab:v6_macro_landform_tree", elevationTierBranch);
    }

    public static FrozenPreBatchTile generateCandidate(
            V6WorldIdentity identity,
            V6ModuleRegistry registry,
            int tileX,
            int tileZ,
            int attempt
    ) {
        MacroLandformModule primaryModule = registry.require(identity.designatedSystemId());
        CausalDomainEnvelope envelope = primaryModule.designatedEnvelopeFor(
                identity.climateThermalCode(), identity.moistureClass(), identity.mountainSkeleton());
        V6GeophysicalFieldSampler bus = new V6GeophysicalFieldSampler(identity, envelope, attempt);

        int n = FrozenPreBatchTile.TOTAL_CELLS;
        String[] moduleIds = new String[n];
        FrozenPreBatchTile.MacroSubtype[] subtypes = new FrozenPreBatchTile.MacroSubtype[n];
        String[] ruleIds = new String[n];
        int[] flags = new int[n];
        double[] potentials = new double[n];
        int[] downstream = new int[n];

        int windowMinX = tileX * FrozenPreBatchTile.CORE_SIZE_M - FrozenPreBatchTile.HALO_M;
        int windowMinZ = tileZ * FrozenPreBatchTile.CORE_SIZE_M - FrozenPreBatchTile.HALO_M;
        List<MacroLandformModule> allModules = registry.allSorted();

        for (int gz = 0; gz < FrozenPreBatchTile.GRID_DIM; gz++) {
            int wz = windowMinZ + gz * FrozenPreBatchTile.CELL_STEP_M + FrozenPreBatchTile.CELL_STEP_M / 2;
            for (int gx = 0; gx < FrozenPreBatchTile.GRID_DIM; gx++) {
                int wx = windowMinX + gx * FrozenPreBatchTile.CELL_STEP_M + FrozenPreBatchTile.CELL_STEP_M / 2;
                int idx = gz * FrozenPreBatchTile.GRID_DIM + gx;

                var crust = bus.crustAt(wx, wz);
                var stress = bus.stressAt(wx, wz);
                var magma = bus.magmaAt(wx, wz);
                var geo = bus.geothermalAt(wx, wz);
                int refElev = (int) Math.round(crust.isostaticBaseElevationM() + 600.0);
                var litho = bus.lithologyAt(wx, refElev, wz);
                var climate = bus.climateAt(wx, wz);
                double ela = bus.localElaElevationM(wx, wz);

                // Mode A strictly honors player's designated module; Mode B selects highest suitability module
                String chosenModuleId;
                if (identity.scopeMode() == V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM || allModules.size() <= 1) {
                    chosenModuleId = primaryModule.moduleId();
                } else {
                    MacroLandformModule best = primaryModule;
                    double bestScore = -1.0;
                    for (MacroLandformModule candidate : allModules) {
                        double s = candidate.macroSuitabilityScore(bus, wx, wz);
                        if (s > bestScore) {
                            bestScore = s;
                            best = candidate;
                        }
                    }
                    chosenModuleId = best.moduleId();
                }
                moduleIds[idx] = chosenModuleId;

                MacroCellContext ctx = new MacroCellContext(identity, envelope, crust, stress, magma, geo, litho, climate, ela);
                var leaf = MACRO_SUBTYPE_TREE.evaluateCrisp(ctx);
                subtypes[idx] = leaf.payload();
                ruleIds[idx] = leaf.ruleId();

                int cellFlag = 0;
                if (geo.hydrothermalAnomaly()) cellFlag |= FrozenPreBatchTile.FLAG_GEOTHERMAL_ANOMALY;
                if (litho.beddingDipDeg() < 18.0 && litho.ucsMpa() >= 175.0) {
                    cellFlag |= FrozenPreBatchTile.FLAG_LOW_DIP_CAPROCK;
                }
                if (litho.rockType() == ScientificRockType.LIMESTONE || litho.permeabilityLog10() > -12.0) {
                    cellFlag |= FrozenPreBatchTile.FLAG_PERMEABLE_CARBONATE;
                }
                if (litho.contactMetamorphicAureole()) {
                    cellFlag |= FrozenPreBatchTile.FLAG_CONTACT_AUREOLE;
                }
                flags[idx] = cellFlag;

                // Macro gravitational potential strictly derived from global world coordinates (wx, wz)
                // so overlapping halos of neighboring 2048m tiles produce bitwise-identical drainage edges!
                double microTieBreak = 0.05 * V6DeterministicHash.unitDouble(
                        V6DeterministicHash.hashCoords(identity.worldSeed() ^ 0xDA60_71E3L, wx, wz));
                potentials[idx] = bus.landscape() == null
                        ? crust.isostaticBaseElevationM() + stress.thrustProximity() * 140.0 + microTieBreak
                        : bus.landscape().potential(wx, wz);
            }
        }

        // Build guaranteed-acyclic D8 Macro Drainage DAG: every cell routes ONLY to strictly lower potential
        for (int gz = 0; gz < FrozenPreBatchTile.GRID_DIM; gz++) {
            for (int gx = 0; gx < FrozenPreBatchTile.GRID_DIM; gx++) {
                int idx = gz * FrozenPreBatchTile.GRID_DIM + gx;
                if (gx == 0 || gz == 0 || gx == FrozenPreBatchTile.GRID_DIM - 1 || gz == FrozenPreBatchTile.GRID_DIM - 1) {
                    downstream[idx] = -1;
                    continue;
                }
                double p0 = potentials[idx];
                int bestTarget = -1;
                double bestSlope = 0.0;
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dz == 0) continue;
                        int nIdx = (gz + dz) * FrozenPreBatchTile.GRID_DIM + (gx + dx);
                        double drop = p0 - potentials[nIdx];
                        if (drop > 1e-6) {
                            double dist = (dx != 0 && dz != 0) ? 1.41421356237 : 1.0;
                            double slope = drop / dist;
                            if (slope > bestSlope) {
                                bestSlope = slope;
                                bestTarget = nIdx;
                            }
                        }
                    }
                }
                downstream[idx] = bestTarget; // -1 if local macro basin outlet / border
            }
        }

        return new FrozenPreBatchTile(
                tileX, tileZ, attempt, bus,
                moduleIds, subtypes, ruleIds, flags, potentials, downstream,
                com.geolab.worldgen.v6.spi.CheckerRuleRegistry.AuditReport.pass("PENDING_PC", attempt)
        );
    }
}
