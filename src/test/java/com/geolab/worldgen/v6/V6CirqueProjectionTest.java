// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.mainbatch.TectonicSkeletonExtractor;
import com.geolab.worldgen.v6.modules.alpine.AlpineCirqueBasin;
import com.geolab.worldgen.v6.modules.alpine.AlpineSituation;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import com.geolab.worldgen.v6.survey.SurveyPalette;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reconstruct basins from the same checked chunk columns used by fillFromNoise. */
public final class V6CirqueProjectionTest {
    private static final int[][] D4 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private final V6PipelineEngine engine;
    private final Map<Long, V6ColumnProfile[]> chunks = new HashMap<>();

    private record Cell(int x, int z) {}

    private V6CirqueProjectionTest() {
        var reg = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var spec = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE");
        engine = new V6PipelineEngine(spec.resolveIdentity(73L, reg, 11), reg);
        check(engine.identity().generationIdentity().endsWith("/terrain-11"), "Fresh-world route");
    }

    public static void main(String[] args) {
        var test = new V6CirqueProjectionTest();
        test.lake(-421, -358, false);
        test.lake(-275, -624, false);
        test.lake(-509, 1571, true);
        test.lake(-658, 2061, true);
        test.lake(-1089, 2120, false);
        test.dry(-473, -885, AlpineCirqueBasin.State.PERMEABLE);
        test.dry(1238, 310, AlpineCirqueBasin.State.WATER_DEFICIT);
        test.dry(775, -752, AlpineCirqueBasin.State.UNRESOLVED);
        System.out.println("V6_CIRQUE_PROJECTION_OK chunks=" + test.chunks.size() + " checked_columns=" + 256 * test.chunks.size());
    }

    private V6ColumnProfile read(int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        long key = ((long) cx << 32) ^ (cz & 0xFFFF_FFFFL);
        return chunks.computeIfAbsent(key, k -> engine.projectChunkColumns(cx, cz))[(x & 15) + 16 * (z & 15)];
    }

    private AlpineCirqueBasin basin(int x, int z) {
        return GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(x, z), x, z).orElseThrow();
    }

    private void lake(int x, int z, boolean expectDomainSeam) {
        var start = read(x, z);
        var r = basin(x, z).report();
        check(start.hasStandingWater() && start.equals(engine.projectColumn(x, z)), "Point/chunk mismatch");
        int stage = start.waterSurfaceY();
        int volume = 0, silt = 0, capacity = 0, maxDepth = 0, removed = 0;
        double rain = 0, evaporation = 0, leakage = 0;
        Set<Integer> domains = new HashSet<>(), tiles = new HashSet<>(), buriedRockLevels = new HashSet<>();
        Set<Cell> water = new HashSet<>(), banks = new HashSet<>();
        var todo = new ArrayDeque<Cell>();
        todo.add(new Cell(x, z));
        // Traverse only materialized neighbours, without using the solver mask.
        while (!todo.isEmpty()) {
            var p = todo.removeFirst();
            if (!water.add(p)) continue;
            check(water.size() <= 4096, "Unbounded lake");
            var c = read(p.x, p.z);
            check(c.situationId().equals(AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId())
                    && c.hasStandingWater() && c.waterSurfaceY() == stage && c.topY() == stage, "Discontinuous head");
            var fields = engine.fieldBusForBlock(p.x, p.z);
            var point = TectonicSkeletonExtractor.evaluatePoint(fields, p.x, p.z,
                    TectonicSkeletonExtractor.Geometry.forWorld(engine.identity()));
            check(V6WorldIdentity.toWorldY(point.continuousBedrockElevationM()) == c.bedrockTopY(), "Altered lake bed");
            removed += V6WorldIdentity.toWorldY(point.continuousBedrockElevationM() + point.cirqueCutM()) - c.bedrockTopY();
            domains.add((p.x >> 9) * 1000 + (p.z >> 9));
            tiles.add((p.x >> 11) * 1000 + (p.z >> 11));
            capacity += stage - c.bedrockTopY();
            int depth = stage - c.solidOrIceTopY();
            maxDepth = Math.max(depth, maxDepth);
            check(depth > 0 && c.iceThicknessBlocks() == 0 && c.erraticClastBlocks() == 0, "Unsupported water");
            if (c.depositThicknessBlocks() > 0) {
                check(c.depositType() == ScientificDepositType.ALLUVIAL_SILT, "Wrong lake deposit");
                buriedRockLevels.add(c.bedrockTopY());
            }
            for (int y = c.bedrockTopY() + 1; y <= stage + 1; y++) {
                String material = c.materialAt(y, fields, SurveyPalette.NAMES);
                if (y <= c.solidOrIceTopY()) {
                    check(material.equals("ALLUVIAL_SILT"), "Silt readback");
                    silt++;
                } else if (y <= stage) {
                    check(material.equals("water"), "Standing water readback");
                    volume++;
                } else check(material.equals("air"), "Blocked air above the lake");
            }
            int h = V6WorldIdentity.toTrueElevationMetres(c.bedrockTopY());
            var climate = fields.climateAt(p.x, p.z);
            var rock = fields.lithologyAt(p.x, h, p.z);
            rain += climate.annualPrecipMm() / 1000.0;
            evaporation += Math.max(0, climate.meanSeaLevelTempC() - h * climate.lapseRateCPerM() + 5) * 0.030;
            double head = stage - c.bedrockTopY();
            leakage += Math.pow(10, rock.permeabilityLog10()) * 9810 / 0.0015 * (365.25 * 86400) * head / (20 + head);
            for (int[] d : D4) {
                var q = new Cell(p.x + d[0], p.z + d[1]);
                var next = read(q.x, q.z);
                if (next.hasStandingWater()) todo.add(q);
                else {
                    check(next.bedrockTopY() >= stage && next.topY() == next.bedrockTopY(),
                            "Leaking shoreline or artificial bank at " + q);
                    int natural = V6WorldIdentity.toWorldY(TectonicSkeletonExtractor.evaluateBedrockElevationOnly(
                            engine.fieldBusForBlock(q.x, q.z), q.x, q.z, TectonicSkeletonExtractor.Geometry.CIRQUE_BASINS));
                    check(natural == next.bedrockTopY(), "Raised retaining rim");
                    banks.add(q);
                }
            }
        }
        check(!expectDomainSeam || domains.size() > 1, "Fixture no longer crosses a domain seam");
        if (x == -658 && z == 2061) check(tiles.size() == 2, "Unexpected pre-batch seam");
        check(stage == r.spillY() && volume == r.waterM3() && silt == r.retainedSiltM3() && water.size() == r.footprintM2()
                && capacity == volume + silt && maxDepth == r.maxDepthM() && removed == r.excavatedM3(), "Volume mismatch");
        check(silt > 0 && buriedRockLevels.size() > 1, "Sediment flat must bury variable rock elevations");
        var b = r.budget();
        if (x == -1089 && z == 2120) {
            check(b.net() > 0 && b.net() < b.uplandRunoff(), "Missing uphill water subsidy");
        }
        check(Math.abs(rain - b.precipitation()) < 1e-7 && Math.abs(evaporation - b.evaporation()) < 1e-7
                && Math.abs(leakage - b.seepage()) < 1e-7 && r.annualOverflowM3() > 0
                && Math.abs(rain + b.runoff() - evaporation - leakage - r.annualOverflowM3()) < 1e-7,
                "Annual balance on projected bed");
        var previous = r.outlet().getFirst();
        check(previous.bedrockY() == stage && banks.contains(new Cell(previous.x(), previous.z())), "Disconnected sill");
        Set<AlpineCirqueBasin.Step> path = new HashSet<>();
        for (var step : r.outlet()) {
            var c = read(step.x(), step.z());
            check(path.add(step) && c.bedrockTopY() == step.bedrockY() && c.topY() == step.bedrockY()
                    && !c.hasSurfaceWater() && c.bedrockTopY() <= previous.bedrockY(), "Blocked or uphill spillway");
            check(path.size() == 1 || Math.abs(step.x() - previous.x()) + Math.abs(step.z() - previous.z()) == 1,
                    "Disconnected downstream step");
            previous = step;
        }
        check(previous.bedrockY() <= stage - 2, "Missing lower receiver");
        engine.invalidateCaches();
        check(start.equals(engine.projectColumn(x, z)) && r.equals(basin(x, z).report()), "Unstable cold reload");
        System.out.printf(Locale.ROOT, "lake=%d,%d stageY=%d area=%d water=%d silt=%d depth=%d banks=%d path=%d "
                        + "domains=%d tiles=%d overflow=%.2f%n",
                x, z, stage, water.size(), volume, silt, maxDepth, banks.size(), path.size(), domains.size(),
                tiles.size(), r.annualOverflowM3());
    }

    private void dry(int x, int z, AlpineCirqueBasin.State expected) {
        var r = basin(x, z).report();
        var c = read(x, z);
        check(r.state() == expected && !c.hasSurfaceWater() && r.waterM3() == 0 && r.annualOverflowM3() == 0
                && !c.situationId().equals(AlpineSituation.OVERDEEPENED_TARN_CIRQUE.situationId()), "Wrong dry control");
        if (expected == AlpineCirqueBasin.State.WATER_DEFICIT) check(r.budget().net() < 0, "Missing deficit");
        System.out.printf(Locale.ROOT, "dry=%d,%d state=%s capacity=%d water=%d%n",
                x, z, r.state(), r.capacityM3(), r.waterM3());
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
