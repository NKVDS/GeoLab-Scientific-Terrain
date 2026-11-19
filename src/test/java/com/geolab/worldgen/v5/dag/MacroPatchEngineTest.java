package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v5.S2ClimateDraftSpec;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.ops.CascadingExnerRunoffOperator;
import com.geolab.worldgen.v5.dag.ops.HillslopeWeatheringCreepOperator;
import com.geolab.worldgen.v5.dag.ops.RockfallReleaseOperator;
import com.geolab.worldgen.v5.dag.ops.ShallowSlabFailureOperator;
import com.geolab.worldgen.v5.dag.ops.TalusRelaxationOperator;
import java.util.EnumSet;
import java.util.Set;

/**
 * Comprehensive verification suite for V5 Wave-1 {@link S2MacroPatchEngine} ({@code s2-layered-field-dag-v16}):
 * <ul>
 *   <li>Telescoping causal halo budget &amp; open {@link FieldKey} extensibility</li>
 *   <li>Exact {@code 0.0f} ULP cross-patch seam invariance across East/West and North/South borders</li>
 *   <li>Closed-domain solid mineral mass conservation across slope &amp; fluvial Exner operators</li>
 *   <li>Multi-lithology bedrock + 4-provenance deposit emergence + spillway boulder keep-out</li>
 *   <li>L7 climate/skeleton sensitivity &amp; {@link S2MacroPatchEngine#explainCell(int, int)} ledger integrity</li>
 * </ul>
 */
public final class MacroPatchEngineTest {

    public static void main(String[] args) {
        int checks = 0;
        checks += testHaloBudgetAndOpenFieldRegistry();
        checks += testZeroUlpCrossPatchSeamInvariance();
        checks += testClosedBowlMassConservation();
        checks += testLithologyAndDepositProvenanceEmergence();
        checks += testClimateSensitivityAndExplainCell();
        System.out.println("MACRO_PATCH_ENGINE_TEST_OK checks=" + checks + " version=" + S2MacroPatchEngine.VERSION);
    }

    private static int testHaloBudgetAndOpenFieldRegistry() {
        int checks = 0;
        S2MacroPatchEngine engine = S2MacroPatchEngine.createDefault(73L);
        check(engine.solver().totalHalo4m() == 86,
                "Expected exact telescoping halo 86 (0+32+4+4+8+16+22), got " + engine.solver().totalHalo4m());
        checks++;

        // Verify open FieldKey extensibility (e.g. future estuarine delta percolation field)
        FieldKey percolationKey = FieldKey.register(
                "delta_seepage_percolation_rate", FieldKey.ConservationGroup.NONE, 0.015, true);
        GeoStateWindow win = new GeoStateWindow(0, 0, 4);
        double[] channel = win.channel(percolationKey);
        check(channel.length == win.area() && channel[0] == 0.015,
                "Dynamic FieldKey channel must lazy-initialize to its declared default value");
        checks++;
        return checks;
    }

    private static int testZeroUlpCrossPatchSeamInvariance() {
        int checks = 0;
        S2MacroPatchEngine engine = S2MacroPatchEngine.createDefault(20261115L);

        FrozenMacroPatch p00 = engine.macroPatch(0, 0);
        FrozenMacroPatch p10 = engine.macroPatch(1, 0);
        FrozenMacroPatch p01 = engine.macroPatch(0, 1);

        // Shared East/West border at worldGridX = 32, worldGridZ = 0..32
        for (int gz = 0; gz <= 32; gz++) {
            int idxLeft = p00.nodeIndex(32, gz);
            int idxRight = p10.nodeIndex(32, gz);
            assertExactFloat(p00.zInitial(idxLeft), p10.zInitial(idxRight), "E/W zInitial gz=" + gz);
            assertExactFloat(p00.zBedrock(idxLeft), p10.zBedrock(idxRight), "E/W zBedrock gz=" + gz);
            assertExactFloat(p00.hRegolith(idxLeft), p10.hRegolith(idxRight), "E/W hRegolith gz=" + gz);
            assertExactFloat(p00.hTalus(idxLeft), p10.hTalus(idxRight), "E/W hTalus gz=" + gz);
            assertExactFloat(p00.hGlacialTill(idxLeft), p10.hGlacialTill(idxRight), "E/W hGlacialTill gz=" + gz);
            assertExactFloat(p00.hAlluvialGravel(idxLeft), p10.hAlluvialGravel(idxRight), "E/W hGravel gz=" + gz);
            assertExactFloat(p00.hAlluvialSilt(idxLeft), p10.hAlluvialSilt(idxRight), "E/W hSilt gz=" + gz);
            assertExactFloat(p00.qDischarge(idxLeft), p10.qDischarge(idxRight), "E/W qDischarge gz=" + gz);
            assertExactFloat(p00.wSnow(idxLeft), p10.wSnow(idxRight), "E/W wSnow gz=" + gz);
            checks += 9;
        }

        // Shared North/South border at worldGridZ = 32, worldGridX = 0..32
        for (int gx = 0; gx <= 32; gx++) {
            int idxTop = p00.nodeIndex(gx, 32);
            int idxBot = p01.nodeIndex(gx, 32);
            assertExactFloat(p00.zInitial(idxTop), p01.zInitial(idxBot), "N/S zInitial gx=" + gx);
            assertExactFloat(p00.zBedrock(idxTop), p01.zBedrock(idxBot), "N/S zBedrock gx=" + gx);
            assertExactFloat(p00.hRegolith(idxTop), p01.hRegolith(idxBot), "N/S hRegolith gx=" + gx);
            assertExactFloat(p00.hTalus(idxTop), p01.hTalus(idxBot), "N/S hTalus gx=" + gx);
            assertExactFloat(p00.hGlacialTill(idxTop), p01.hGlacialTill(idxBot), "N/S hGlacialTill gx=" + gx);
            assertExactFloat(p00.hAlluvialGravel(idxTop), p01.hAlluvialGravel(idxBot), "N/S hGravel gx=" + gx);
            assertExactFloat(p00.hAlluvialSilt(idxTop), p01.hAlluvialSilt(idxBot), "N/S hSilt gx=" + gx);
            assertExactFloat(p00.qDischarge(idxTop), p01.qDischarge(idxBot), "N/S qDischarge gx=" + gx);
            assertExactFloat(p00.wSnow(idxTop), p01.wSnow(idxBot), "N/S wSnow gx=" + gx);
            checks += 9;
        }

        // Verify batch projectChunkColumns matches single-column projectColumn bit-for-bit across patch border
        ColumnHorizons[] chunkCols = engine.projectChunkColumns(8, 0); // first chunk of patch (1, 0): wx = 128..143
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                ColumnHorizons single = engine.projectColumn(128 + lx, lz);
                ColumnHorizons batch = chunkCols[lz * 16 + lx];
                check(single.equals(batch), "Batch vs single column mismatch at (" + (128 + lx) + "," + lz + ")");
                checks++;
            }
        }
        return checks;
    }

    private static int testClosedBowlMassConservation() {
        int checks = 0;
        int totalHalo = 64; // 32 + 4 + 4 + 8 + 16
        GeoStateWindow win = new GeoStateWindow(0, 0, totalHalo);
        int side = win.side();
        double center = (side - 1) * 0.5;

        double[] zInit = win.channel(FieldKey.Z_INITIAL);
        double[] zBed = win.channel(FieldKey.Z_BEDROCK);
        double[] zFloor = win.channel(FieldKey.Z_ROCK_FLOOR);
        double[] erod = win.channel(FieldKey.ERODIBILITY);
        double[] cohesion = win.channel(FieldKey.COHESION_PA);

        // Closed bowl confined strictly inside the innermost 33x33 core (r < 60m) with a wide flat outer plateau
        // so zero mass or water crosses any active inset boundary during halo contraction!
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int i = z * side + x;
                double dx = (x - center) * 4.0;
                double dz = (z - center) * 4.0;
                double r = StrictMath.hypot(dx, dz);
                double elev;
                if (r >= 56.0) {
                    elev = 2600.0; // completely flat rim throughout all halo rings
                } else {
                    double norm = r / 56.0;
                    // Steep inner cliff walls (> 50 deg) dropping 160m into a central closed basin
                    elev = 2440.0 + 160.0 * norm * norm * (3.0 - 2.0 * norm);
                }
                zInit[i] = elev;
                zBed[i] = elev;
                zFloor[i] = elev - 18.0;
                erod[i] = 1.25;
                cohesion[i] = 8_500.0;
            }
        }

        double initialSolidSum = totalCoreSolidVolume(win);
        S2WorldNbt.Identity id = S2WorldNbt.prepare(99L, S2MacroPatchEngine.VERSION,
                S2WorldNbt.generationIdentity(S2MacroPatchEngine.VERSION));
        GeoOperator.Context ctx = new GeoOperator.Context(99L, id, () -> false);

        GeoOperator[] ops = {
                new HillslopeWeatheringCreepOperator(),
                new RockfallReleaseOperator(),
                new ShallowSlabFailureOperator(),
                new TalusRelaxationOperator(),
                new CascadingExnerRunoffOperator()
        };
        for (GeoOperator op : ops) {
            op.apply(win, ctx);
            double afterSum = totalCoreSolidVolume(win);
            double relErr = Math.abs(afterSum - initialSolidSum) / Math.max(1.0, Math.abs(initialSolidSum));
            check(relErr < 1.0e-9, "Solid mass conservation violated after " + op.id()
                    + ": before=" + initialSolidSum + ", after=" + afterSum + ", relErr=" + relErr);
            checks++;
        }
        return checks;
    }

    private static double totalCoreSolidVolume(GeoStateWindow win) {
        int halo = win.totalHalo4m();
        int side = win.side();
        double[] bed = win.channel(FieldKey.Z_BEDROCK);
        double[] reg = win.channel(FieldKey.H_REGOLITH);
        double[] tal = win.channel(FieldKey.H_TALUS);
        double[] til = win.channel(FieldKey.H_GLACIAL_TILL);
        double[] grv = win.channel(FieldKey.H_ALLUVIAL_GRAVEL);
        double[] slt = win.channel(FieldKey.H_ALLUVIAL_SILT);
        double sum = 0.0;
        // Sum over the core 33x33 patch (plus 2-node flat plateau margin) since the closed bowl (r < 56m = 14 nodes)
        // is 100% contained inside the 33x33 core!
        for (int cz = 0; cz < GeoStateWindow.CORE_NODES_SIDE; cz++) {
            int row = (halo + cz) * side + halo;
            for (int cx = 0; cx < GeoStateWindow.CORE_NODES_SIDE; cx++) {
                int i = row + cx;
                check(reg[i] >= -1e-9 && tal[i] >= -1e-9 && grv[i] >= -1e-9 && slt[i] >= -1e-9,
                        "Negative sediment thickness at core node (" + cx + "," + cz + ")");
                double coverSolidEquiv = GeoStateWindow.DEPOSIT_SOLID_FRACTION
                        * (reg[i] + tal[i] + til[i] + grv[i] + slt[i]);
                sum += (bed[i] + coverSolidEquiv) * GeoStateWindow.CELL_AREA_M2;
            }
        }
        return sum;
    }

    private static int testLithologyAndDepositProvenanceEmergence() {
        int checks = 0;
        S2MacroPatchEngine engine = S2MacroPatchEngine.createDefault(424242L);
        Set<ScientificRockType> observedRocks = EnumSet.noneOf(ScientificRockType.class);
        int regolithCols = 0;
        int talusCols = 0;
        int gravelCols = 0;
        int siltCols = 0;
        int snowCols = 0;
        int microformCount = 0;

        // Sample across a wide tectonic/geomorphic transect (-12..12 patches = 3.2 km span)
        for (int px = -12; px <= 12; px += 3) {
            for (int pz = -12; pz <= 12; pz += 3) {
                FrozenMacroPatch patch = engine.macroPatch(px, pz);
                for (FrozenMacroPatch.PlannedMicroform mf : patch.microforms()) {
                    int gx = Math.floorDiv(mf.anchorBlockX(), 4);
                    int gz = Math.floorDiv(mf.anchorBlockZ(), 4);
                    check(!patch.isSpillwayKeepout(gx, gz),
                            "Planned microform violated spillway keepout at (" + gx + "," + gz + ")");
                    microformCount++;
                    checks++;
                }
                int baseWx = px * 128;
                int baseWz = pz * 128;
                for (int dz = 8; dz < 128; dz += 24) {
                    for (int dx = 8; dx < 128; dx += 24) {
                        ColumnHorizons col = engine.projectColumn(baseWx + dx, baseWz + dz);
                        observedRocks.add(col.bedrockRock());
                        if (col.regolithTop() > col.bedrockTop()) regolithCols++;
                        if (col.talusTop() > col.regolithTop()) talusCols++;
                        if (col.gravelTop() > col.tillTop()) gravelCols++;
                        if (col.siltTop() > col.gravelTop()) siltCols++;
                        if (col.snowBlocks() > 0 || col.snowLayers() > 0) snowCols++;
                        checks++;
                    }
                }
            }
        }

        check(observedRocks.size() >= 6,
                "Expected >= 6 distinct ScientificRockTypes across 3.2km transect, got " + observedRocks);
        check(regolithCols > 0, "Expected weathered regolith columns > 0");
        check(talusCols > 0, "Expected talus breccia columns > 0");
        check(gravelCols > 0 || siltCols > 0, "Expected alluvial gravel/silt deposits in runoff valleys");
        check(snowCols > 0, "Expected seasonal snow accumulation above ELA");
        check(microformCount > 0, "Expected > 0 planned angular rockfall boulder microforms");
        checks += 6;
        return checks;
    }

    private static int testClimateSensitivityAndExplainCell() {
        int checks = 0;
        long seed = 314159L;
        S2ClimateDraftSpec equatorialPlateau = new S2ClimateDraftSpec(
                "A", 4.0, "Im-B", "f", "ELEVATED_ALPINE_PLATEAU");
        S2ClimateDraftSpec polarRange = new S2ClimateDraftSpec(
                "F", 68.0, "Im-B", "f", "DEEPLY_INCISED_RANGE");

        S2MacroPatchEngine eqEngine = new S2MacroPatchEngine(
                seed, equatorialPlateau.resolveIdentity(seed, S2MacroPatchEngine.VERSION));
        S2MacroPatchEngine polarEngine = new S2MacroPatchEngine(
                seed, polarRange.resolveIdentity(seed, S2MacroPatchEngine.VERSION));

        double sumEqElev = 0.0;
        double sumPolarElev = 0.0;
        for (int wx = -256; wx <= 256; wx += 64) {
            S2MacroPatchEngine.CellExplanation eqCell = eqEngine.explainCell(wx, wx);
            S2MacroPatchEngine.CellExplanation plCell = polarEngine.explainCell(wx, wx);
            check(Double.isFinite(eqCell.initialElevationY()) && Double.isFinite(eqCell.annualDischargeM3()),
                    "Equatorial explainCell must return finite values");
            check(Double.isFinite(plCell.initialElevationY()) && Double.isFinite(plCell.snowWaterEquivalentMetres()),
                    "Polar explainCell must return finite values");
            sumEqElev += eqCell.evolvedBedrockY();
            sumPolarElev += plCell.evolvedBedrockY();
            checks += 2;
        }
        check(sumEqElev > sumPolarElev + 900.0 * 9,
                "Equatorial high-mountain plateau must stand significantly higher than polar range");
        checks++;
        return checks;
    }

    private static void assertExactFloat(float a, float b, String label) {
        if (Float.compare(a, b) != 0) {
            throw new AssertionError("Seam mismatch (" + label + "): left=" + a + " vs right=" + b
                    + " (diff=" + Math.abs(a - b) + ")");
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }
}
