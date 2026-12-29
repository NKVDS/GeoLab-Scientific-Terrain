package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile;
import com.geolab.worldgen.v6.prebatch.V6PreChecker;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.CheckerRuleRegistry;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.Arrays;
import java.util.Locale;

/**
 * M1 Verification Suite: Single-pass covariance-constrained Pre-Batch geophysical & planetary fields,
 * Macro Landform Judgment Tree + acyclic D8 Macro Drainage DAG, PreChecker (PC-01..PC-04) positive/negative
 * gates, halo seam invariance across adjacent 2048m tiles, and throughput benchmark across 100 seeds.
 */
public final class V6PreBatchVerificationTest {
    private static int checks;

    public static void main(String[] args) {
        V6ModuleRegistry reg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        verify100SeedBenchmarkAndCovarianceInvariants(reg);
        verifyAdjacentTileHaloSeamInvariance(reg);
        verifyPreCheckerNegativeGates(reg);
        System.out.println("V6_M1_PREBATCH_OK checks=" + checks);
    }

    private static void verify100SeedBenchmarkAndCovarianceInvariants(V6ModuleRegistry reg) {
        String[] zones = {"AUTO", "A", "B", "C", "Do", "Dc", "E", "F"};
        String[] moistures = {"Im-A", "Im-B", "Im-C", "Im-D_E"};
        String[] seasons = {"f", "w", "s"};
        String[] skeletons = {"DEEPLY_INCISED_RANGE", "ELEVATED_ALPINE_PLATEAU", "FAULT_BLOCK_ESCARPMENT"};

        // Warmup JIT on 3 tiles
        for (int w = 0; w < 3; w++) {
            V6WorldIdentity warmId = V6ClimateDraftSpec.DEFAULT.resolveIdentity(100L + w, reg);
            V6PreChecker.generateAndVerifyTile(warmId, reg, 0, 0);
        }

        long startNanos = System.nanoTime();
        int hydrothermalCount = 0;
        int aureoleCount = 0;
        for (int i = 0; i < 100; i++) {
            String zone = zones[i % zones.length];
            String moisture = moistures[(i / 2) % moistures.length];
            String season = seasons[(i / 3) % seasons.length];
            String skeleton = skeletons[i % skeletons.length];
            double lat = switch (zone) {
                case "A" -> 8.0;
                case "B" -> 27.0;
                case "C" -> 31.0;
                case "Do" -> 47.0;
                case "Dc" -> 43.0;
                case "E" -> 61.0;
                case "F" -> 72.0;
                default -> 42.5;
            };
            V6ClimateDraftSpec spec = new V6ClimateDraftSpec(
                    "DESIGNATED_SYSTEM", V6WorldIdentity.GLACIATED_ALPINE_ID,
                    zone, (i % 2 == 0) ? lat : -lat, moisture, season, skeleton);
            long seed = 910_000L + i * 7919L;
            V6WorldIdentity id = spec.resolveIdentity(seed, reg);
            FrozenPreBatchTile tile = V6PreChecker.generateAndVerifyTile(id, reg, (i % 3) - 1, ((i / 3) % 3) - 1);
            check(tile.auditReport().passed(), "Pre-Batch tile must pass PC-01..PC-04 for seed " + seed);

            // Check positive crustal thickness <-> Airy isostatic base correlation across tile
            FoundationFieldBus bus = tile.fieldBus();
            double minCrust = Double.POSITIVE_INFINITY, baseAtMinCrust = 0.0;
            double maxCrust = Double.NEGATIVE_INFINITY, baseAtMaxCrust = 0.0;
            for (int c = 0; c < FrozenPreBatchTile.TOTAL_CELLS; c += 17) {
                int gx = c % FrozenPreBatchTile.GRID_DIM;
                int gz = c / FrozenPreBatchTile.GRID_DIM;
                var crust = bus.crustAt(tile.cellCenterX(gx), tile.cellCenterZ(gz));
                if (crust.thicknessKm() < minCrust) {
                    minCrust = crust.thicknessKm();
                    baseAtMinCrust = crust.isostaticBaseElevationM();
                }
                if (crust.thicknessKm() > maxCrust) {
                    maxCrust = crust.thicknessKm();
                    baseAtMaxCrust = crust.isostaticBaseElevationM();
                }
                int flags = tile.edgeFlagsAtCell(c);
                if ((flags & FrozenPreBatchTile.FLAG_GEOTHERMAL_ANOMALY) != 0) hydrothermalCount++;
                if ((flags & FrozenPreBatchTile.FLAG_CONTACT_AUREOLE) != 0) aureoleCount++;
            }
            check(maxCrust > minCrust && baseAtMaxCrust > baseAtMinCrust,
                    "Thicker crust must yield higher Airy isostatic base elevation");
        }
        double elapsedMs = (System.nanoTime() - startNanos) / 1_000_000.0;
        double meanMs = elapsedMs / 100.0;
        System.out.printf(Locale.ROOT,
                "[V6-M1] 100 Pre-Batch 2048m (+1024m halo) tiles generated & PC-verified: mean=%.2f ms/tile (hydrothermalCells=%d, aureoleCells=%d)%n",
                meanMs, hydrothermalCount, aureoleCount);
        check(meanMs < 50.0, "Pre-Batch mean generation time exceeded 50 ms budget: " + meanMs + " ms");
    }

    private static void verifyAdjacentTileHaloSeamInvariance(V6ModuleRegistry reg) {
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(424242L, reg);
        FrozenPreBatchTile west = V6PreChecker.generateAndVerifyTile(id, reg, 0, 0);
        FrozenPreBatchTile east = V6PreChecker.generateAndVerifyTile(id, reg, 1, 0);

        // West tile covers X in [-1024, 3072); East tile covers X in [1024, 5120).
        // Overlap region is X in [1024, 3072), Z in [-1024, 3072) -> 16 x 32 cells!
        for (int gz = 0; gz < FrozenPreBatchTile.GRID_DIM; gz++) {
            int wz = west.cellCenterZ(gz);
            for (int wx = 1024 + 64; wx < 3072; wx += FrozenPreBatchTile.CELL_STEP_M) {
                int idxW = west.cellIndexForWorld(wx, wz);
                int idxE = east.cellIndexForWorld(wx, wz);
                check(west.moduleIdAtCell(idxW).equals(east.moduleIdAtCell(idxE)),
                        "Overlapping halo module allocation mismatch at (" + wx + "," + wz + ")");
                check(west.subtypeAtCell(idxW) == east.subtypeAtCell(idxE),
                        "Overlapping halo macro subtype mismatch at (" + wx + "," + wz + ")");
                check(Double.compare(west.potentialElevationAtCell(idxW), east.potentialElevationAtCell(idxE)) == 0,
                        "Overlapping halo macro potential must be bitwise identical at (" + wx + "," + wz + ")");
                check(west.fieldBus().crustAt(wx, wz).equals(east.fieldBus().crustAt(wx, wz)),
                        "Overlapping halo crust sample must be bitwise identical");
                check(west.fieldBus().geothermalAt(wx, wz).equals(east.fieldBus().geothermalAt(wx, wz)),
                        "Overlapping halo geothermal sample must be bitwise identical");
            }
        }
    }

    private static void verifyPreCheckerNegativeGates(V6ModuleRegistry reg) {
        V6WorldIdentity id = V6ClimateDraftSpec.DEFAULT.resolveIdentity(777L, reg);
        FrozenPreBatchTile valid = V6PreChecker.generateAndVerifyTile(id, reg, 0, 0);
        CausalDomainEnvelope env = reg.require(id.designatedSystemId())
                .designatedEnvelopeFor(id.climateThermalCode(), id.moistureClass(), id.mountainSkeleton());

        // 1. PC-04: Inject a 2-node drainage cycle (100 -> 101 -> 100)
        int[] cyclicDownstream = copyDownstream(valid);
        double[] equalPotentials = copyPotentials(valid);
        cyclicDownstream[100] = 101;
        cyclicDownstream[101] = 100;
        equalPotentials[100] = 2600.0;
        equalPotentials[101] = 2500.0; // 101 -> 100 goes uphill AND forms a cycle
        FrozenPreBatchTile cyclicTile = rebuildTile(valid, valid.fieldBus(), copyModules(valid),
                equalPotentials, cyclicDownstream);
        var rCycle = V6PreChecker.auditCandidate(id, env, cyclicTile, 0);
        check(!rCycle.passed() && hasCode(rCycle, "PC-04"),
                "PreChecker must veto cyclic / uphill Macro Drainage DAG (PC-04)");

        // 2. PC-03: Inject unrequested module drift in Mode A
        String[] driftedModules = copyModules(valid);
        driftedModules[512] = "geolab:unrequested_ocean_trench";
        FrozenPreBatchTile driftedTile = rebuildTile(valid, valid.fieldBus(), driftedModules,
                copyPotentials(valid), copyDownstream(valid));
        var rDrift = V6PreChecker.auditCandidate(id, env, driftedTile, 0);
        check(!rDrift.passed() && hasCode(rDrift, "PC-03-DESIGNATED-SYSTEM-DRIFT"),
                "PreChecker must veto unrequested landform drift in Mode A (PC-03)");

        // 3. PC-03: Out-of-bounds carrier envelope (> 4000 world Y, i.e., > 5024m true elevation)
        CausalDomainEnvelope overflowEnv = new CausalDomainEnvelope(
                env.moduleId(), env.thermalCode(), env.minCrustThicknessKm(), env.maxCrustThicknessKm(),
                env.minIsostaticBaseM(), env.maxIsostaticBaseM(), 1800.0, 5600.0, env.targetElaM(), true);
        var rOverflow = V6PreChecker.auditCandidate(id, overflowEnv, valid, 0);
        check(!rOverflow.passed() && hasCode(rOverflow, "PC-03-CARRIER-ENVELOPE-OVERFLOW"),
                "PreChecker must veto envelope exceeding Y=4000 natural ceiling (PC-03)");

        // 4. PC-01: Uncoupled high geothermal spike (>= 105 mW/m^2 with zero magma and zero shear fault)
        FoundationFieldBus uncoupledGeoBus = new DelegatingFieldBus(valid.fieldBus()) {
            @Override public GeothermalSample geothermalAt(int wx, int wz) {
                return new GeothermalSample(165.0, true);
            }
            @Override public MagmaIntrusionSample magmaAt(int wx, int wz) {
                return new MagmaIntrusionSample(0.0, 0.0, 0.0, 5000.0);
            }
            @Override public TectonicStressSample stressAt(int wx, int wz) {
                return new TectonicStressSample(0.0, 0.3, 0.05, 0.02, 0.5, 45.0);
            }
        };
        FrozenPreBatchTile uncoupledTile = rebuildTile(valid, uncoupledGeoBus, copyModules(valid),
                copyPotentials(valid), copyDownstream(valid));
        var rUncoupled = V6PreChecker.auditCandidate(id, env, uncoupledTile, 0);
        check(!rUncoupled.passed() && hasCode(rUncoupled, "PC-01-UNCOUPLED-GEOTHERMAL"),
                "PreChecker must veto high geothermal spike lacking magmatic/fault support (PC-01)");

        // 5. PC-01 & PC-02: Thin lowland crust (22 km) & low isostatic base (150m) under high ELA (3600m)
        FoundationFieldBus thinCrustBus = new DelegatingFieldBus(valid.fieldBus()) {
            @Override public CrustSample crustAt(int wx, int wz) {
                return new CrustSample(22.0, 150.0, 0.0, 0.0);
            }
            @Override public double localElaElevationM(int wx, int wz) {
                return 3600.0;
            }
        };
        FrozenPreBatchTile thinTile = rebuildTile(valid, thinCrustBus, copyModules(valid),
                copyPotentials(valid), copyDownstream(valid));
        var rThin = V6PreChecker.auditCandidate(id, env, thinTile, 0);
        check(!rThin.passed() && hasCode(rThin, "PC-01-CRUST-ENVELOPE") && hasCode(rThin, "PC-02-INSUFFICIENT-NIVAL-RELIEF"),
                "PreChecker must veto thin lowland crust and insufficient nival relief (PC-01 & PC-02)");
    }

    private static boolean hasCode(CheckerRuleRegistry.AuditReport report, String prefix) {
        return report.violations().stream().anyMatch(v -> v.ruleCode().startsWith(prefix));
    }

    private static String[] copyModules(FrozenPreBatchTile t) {
        String[] a = new String[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.moduleIdAtCell(i);
        return a;
    }

    private static double[] copyPotentials(FrozenPreBatchTile t) {
        double[] a = new double[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.potentialElevationAtCell(i);
        return a;
    }

    private static int[] copyDownstream(FrozenPreBatchTile t) {
        int[] a = new int[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < a.length; i++) a[i] = t.downstreamIndexAtCell(i);
        return a;
    }

    private static FrozenPreBatchTile rebuildTile(
            FrozenPreBatchTile base,
            FoundationFieldBus bus,
            String[] modules,
            double[] potentials,
            int[] downstream
    ) {
        FrozenPreBatchTile.MacroSubtype[] subs = new FrozenPreBatchTile.MacroSubtype[FrozenPreBatchTile.TOTAL_CELLS];
        String[] rules = new String[FrozenPreBatchTile.TOTAL_CELLS];
        int[] flags = new int[FrozenPreBatchTile.TOTAL_CELLS];
        for (int i = 0; i < subs.length; i++) {
            subs[i] = base.subtypeAtCell(i);
            rules[i] = base.judgmentRuleAtCell(i);
            flags[i] = base.edgeFlagsAtCell(i);
        }
        return new FrozenPreBatchTile(base.tileX(), base.tileZ(), 0, bus, modules, subs, rules, flags,
                potentials, downstream, base.auditReport());
    }

    private static class DelegatingFieldBus implements FoundationFieldBus {
        private final FoundationFieldBus delegate;
        DelegatingFieldBus(FoundationFieldBus delegate) { this.delegate = delegate; }
        @Override public long worldSeed() { return delegate.worldSeed(); }
        @Override public CrustSample crustAt(int wx, int wz) { return delegate.crustAt(wx, wz); }
        @Override public TectonicStressSample stressAt(int wx, int wz) { return delegate.stressAt(wx, wz); }
        @Override public MagmaIntrusionSample magmaAt(int wx, int wz) { return delegate.magmaAt(wx, wz); }
        @Override public GeothermalSample geothermalAt(int wx, int wz) { return delegate.geothermalAt(wx, wz); }
        @Override public Lithology3DSample lithologyAt(int wx, int elevM, int wz) { return delegate.lithologyAt(wx, elevM, wz); }
        @Override public PlanetaryClimateSample climateAt(int wx, int wz) { return delegate.climateAt(wx, wz); }
        @Override public double localElaElevationM(int wx, int wz) { return delegate.localElaElevationM(wx, wz); }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
