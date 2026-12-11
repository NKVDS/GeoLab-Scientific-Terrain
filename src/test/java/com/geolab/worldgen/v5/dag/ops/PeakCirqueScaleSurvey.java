package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Locale;

/** Joins fully evolved process cores; neither the history halo nor the model is enlarged. */
final class PeakCirqueScaleSurvey {
    private static final int SPACING = CirqueWallHistory.SPACING;
    private static final int CORE = 80, STRIDE = 76, SIDE = CORE + STRIDE;

    static void report(S2MacroPatchEngine engine, int[][] sites) throws IOException {
        var identity = engine.worldIdentity();
        var valleys = new AntecedentValleyOperator(engine.inheritedRelief(), engine.lithologyField(), identity);
        int halo = SeededCirqueHistory.historyHalo(identity.model()), tileSide = CORE + 2 * halo;
        int minX = sites[0][0] / SPACING - SIDE / 2, minZ = sites[0][1] / SPACING - SIDE / 2;
        boolean phaseFlow = S2MacroPatchEngine.hasCirqueFlowEvidence(identity.model());
        var grid = new Snapshot(phaseFlow, S2MacroPatchEngine.hasRetreatTalus(identity.model()));
        for (int dz : new int[]{0, STRIDE}) for (int dx : new int[]{0, STRIDE}) {
            int x = minX + dx - halo, z = minZ + dz - halo;
            var in = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(
                    engine.inheritedRelief(), identity, engine.lithologyField(), x, z, tileSide, () -> {}, valleys),
                    identity);
            var result = SeededCirqueHistory.evolve(in, identity, engine.lithologyField(), x, z, () -> {});
            grid.join(dx, dz, halo, tileSide, in, result);
            System.out.printf("CIRQUE_SCALE_TILE seed=%d core_node=%d,%d covered=%d overlap=%d%n",
                    identity.seed(), minX + dx, minZ + dz, grid.present.cardinality(), grid.overlap);
        }
        if (grid.present.cardinality() != SIDE * SIDE) throw new AssertionError("Missing process core");
        var window = grid.window(minX, minZ);
        grid.save(identity.model(), identity.seed(), minX, minZ);
        int productionRadius = CirqueSummitSources.supportRadius(CirqueSummitSources.SourceMode.DRAINAGE_BASINS);
        for (int[] site : sites) for (int radius : new int[]{productionRadius, 33, 54}) {
            var probe = new CirqueSummitSources.BasinProbe();
            var sources = CirqueSummitSources.basinWalls(window, site[0] / SPACING - minX,
                    site[1] / SPACING - minZ, radius, probe, phaseFlow);
            System.out.printf("CIRQUE_SCALE seed=%d peak=%d,%d radius_m=%d steep_credited=%d outlets=%d "
                            + "supported_faces=%d disconnected_pairs=%d distinct=%d enclosing=%d rejected=%s%n",
                    identity.seed(), site[0], site[1], radius * SPACING, probe.steepCreditedFaces,
                    probe.geometryOutlets, probe.supportedFaces, probe.disconnectedFaceOutletPairs, sources.size(),
                    CirqueSummitSources.enclosingFaces(sources).size(), probe.rejected);
            if (phaseFlow) {
                var legacy = CirqueSummitSources.basinWalls(window, site[0] / SPACING - minX,
                        site[1] / SPACING - minZ, radius, null);
                System.out.printf("CIRQUE_SCALE_SAME_BED seed=%d peak=%d,%d radius_m=%d legacy=%d phase_flow=%d%n",
                        identity.seed(), site[0], site[1], radius * SPACING, legacy.size(), sources.size());
            }
            if (phaseFlow) for (int toeRadius : new int[]{16, 24}) {
                if (toeRadius >= radius) continue;
                var sensitivity = new CirqueSummitSources.BasinProbe();
                var extended = CirqueSummitSources.basinWalls(window, site[0] / SPACING - minX,
                        site[1] / SPACING - minZ, radius, sensitivity, true, toeRadius);
                System.out.printf(Locale.ROOT, "CIRQUE_TOE_REACH seed=%d peak=%d,%d basin_m=%d toe_m=%d "
                                + "steep_credited=%d outlets=%d supported_faces=%d distinct=%d enclosing=%d%n",
                        identity.seed(), site[0], site[1], radius * SPACING, toeRadius * SPACING,
                        sensitivity.steepCreditedFaces, sensitivity.geometryOutlets, sensitivity.supportedFaces,
                        extended.size(), CirqueSummitSources.enclosingFaces(extended).size());
                for (var wall : extended)
                    System.out.printf(Locale.ROOT, "CIRQUE_TOE_SOURCE toe=%d,%d wall=%d,%d cut_m=%.3f distance_m=%.1f%n",
                            wall.toeX(), wall.toeZ(), wall.wallX(), wall.wallZ(), wall.loss(),
                            Math.hypot(wall.toeX() - site[0], wall.toeZ() - site[1]));
            }
        }
    }

    private static final class Snapshot {
        final int count = SIDE * SIDE;
        final double[] bed = new double[count], wall = new double[count], basal = new double[count],
                deposit = new double[count], alluvium = new double[count], flow = new double[count],
                ice = new double[count], receipts = new double[8 * count];
        final int[] warm = new int[count];
        final CirqueFlowEvidence evidence;
        final double[] retreatTalus;
        final BitSet present = new BitSet(count);
        int overlap;

        Snapshot(boolean phaseFlow, boolean traceTalus) {
            evidence = phaseFlow ? new CirqueFlowEvidence(count) : null;
            retreatTalus = traceTalus ? new double[count] : null;
        }

        void join(int dx, int dz, int halo, int tileSide, CirqueWallHistory.Input in, CirqueWallHistory.Result r) {
            double[][] from = {in.bed(), r.wallCut(), r.bedCut(), r.depositedSolid(),
                    r.remainingAlluvialSolid(), r.transportedIce(), r.peakIce()};
            double[][] to = {bed, wall, basal, deposit, alluvium, flow, ice};
            for (int z = 0; z < CORE; z++) for (int x = 0; x < CORE; x++) {
                int i = (z + halo) * tileSide + x + halo, j = (z + dz) * SIDE + x + dx;
                boolean duplicate = present.get(j);
                for (int f = 0; f < from.length; f++) {
                    if (duplicate && to[f][j] != from[f][i])
                        throw new AssertionError("Overlapping history differs: " + (x + dx) + "," + (z + dz) + " field " + f);
                    to[f][j] = from[f][i];
                }
                for (int d = 0; d < 8; d++) {
                    double value = r.wallByToeDirection()[8 * i + d];
                    if (duplicate && receipts[8 * j + d] != value) throw new AssertionError("Wall receipts differ");
                    receipts[8 * j + d] = value;
                    if (evidence != null) {
                        byte stages = r.flowEvidence().wallStages()[8 * i + d];
                        if (duplicate && evidence.wallStages()[8 * j + d] != stages)
                            throw new AssertionError("Wall stages differ");
                        evidence.wallStages()[8 * j + d] = stages;
                    }
                }
                if (evidence != null) {
                    int direction = r.flowEvidence().flow()[i];
                    if (duplicate && evidence.flow()[j] != direction) throw new AssertionError("Ice directions differ");
                    evidence.flow()[j] = direction;
                }
                if (duplicate && warm[j] != r.temperateStages()[i]) throw new AssertionError("Warm stages differ");
                warm[j] = r.temperateStages()[i];
                if (retreatTalus != null) {
                    double talus = r.retreatTalusSolid()[i];
                    if (talus < 0 || talus > deposit[j] || duplicate && talus != retreatTalus[j])
                        throw new AssertionError("Retreat talus stock out of budget or inconsistent across windows");
                    retreatTalus[j] = talus;
                }
                if (duplicate) overlap++;
                present.set(j);
            }
        }

        SeededCirqueHistory.Window window(int x, int z) {
            double[] unused = new double[count];
            var input = new CirqueWallHistory.Input(SIDE, bed, unused, unused, unused, unused, unused);
            var result = new CirqueWallHistory.Result(wall, basal, deposit, ice, flow, unused, unused, receipts,
                    new int[count], warm, unused, alluvium, evidence);
            return new SeededCirqueHistory.Window(x, z, input, result);
        }

        void save(String model, long seed, int minX, int minZ) throws IOException {
            try (var out = Files.newBufferedWriter(Path.of("build", "cirque-scale-" + model + "-" + seed + ".csv"))) {
                out.write("x_m,z_m,antecedent_bed_m,surface_m,wall_cut_m,bed_cut_m,peak_ice_m,transported_ice_m,temperate_stages"
                        + (retreatTalus == null ? "\n" : ",retreat_talus_solid_m\n"));
                for (int i = 0; i < count; i++) {
                    double surface = bed[i] - wall[i] - basal[i] + (deposit[i] + alluvium[i]) / CirqueWallHistory.SOLID_FRACTION;
                    out.write(String.format(Locale.ROOT, "%d,%d,%.4f,%.4f,%.6f,%.6f,%.4f,%.4f,%d",
                            (minX + i % SIDE) * SPACING, (minZ + i / SIDE) * SPACING, bed[i], surface,
                            wall[i], basal[i], ice[i], flow[i], warm[i]));
                    if (retreatTalus != null) out.write(String.format(Locale.ROOT, ",%.9f", retreatTalus[i]));
                    out.newLine();
                }
            }
        }
    }

    private PeakCirqueScaleSurvey() {}
}
