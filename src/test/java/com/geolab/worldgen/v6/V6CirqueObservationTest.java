// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6;

import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch.Bounds;
import com.geolab.worldgen.v6.carrier.V6ObservationSearch.Status;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.concurrent.atomic.AtomicInteger;

public final class V6CirqueObservationTest {
    private static final Bounds WORLD = new Bounds(-8192, -8192, 8192, 8192);
    private V6CirqueObservationTest() {}

    public static void main(String[] args) {
        var registry = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
        var spec = new V6ClimateDraftSpec("DESIGNATED_SYSTEM", GlaciatedAlpineModule.ID,
                "Dc", 42.5, "Im-B", "w", "DEEPLY_INCISED_RANGE");
        var engine = new V6PipelineEngine(spec.resolveIdentity(73, registry, 11), registry);
        var found = V6ObservationSearch.searchSituation(engine, "tarn", .5, .5, 1024, WORLD, () -> false);
        check(found.status() == Status.FOUND && found.visitedDomains() < 24, "Nearby tarn search");
        var match = found.match().orElseThrow();
        var target = engine.projectColumn(match.targetX(), match.targetZ());
        var bank = engine.projectColumn(match.landingX(), match.landingZ());
        check(target.hasStandingWater() && match.targetY() == target.waterSurfaceY()
                && bank.topY() == bank.bedrockTopY() && !bank.hasSurfaceWater() && bank.topY() + 1 == match.landingY(),
                "Wet target needs a separate exposed bank");
        var site = GlaciatedAlpineModule.basinAt(engine.situationDomainForBlock(match.targetX(), match.targetZ()),
                match.targetX(), match.targetZ()).orElseThrow();
        check(site.shoreAt(match.landingX(), match.landingZ()), "Landing is off the shoreline");
        double nearest = Double.POSITIVE_INFINITY;
        var center = site.report().site();
        for (int z = center.z() - 82; z <= center.z() + 82; z++) {
            for (int x = center.x() - 82; x <= center.x() + 82; x++) {
                if (site.wetAt(x, z)) nearest = Math.min(nearest, Math.hypot(x, z));
            }
        }
        check(match.distanceMetres() == nearest, "Returned a coarse sample instead of the closest lake column");
        var tiny = V6ObservationSearch.searchSituation(engine, "geolab:alpine/overdeepened_tarn_cirque",
                381.5, 493.5, 1, WORLD, () -> false).match().orElseThrow();
        check(tiny.targetX() == 381 && tiny.targetZ() == 493 && tiny.distanceMetres() == 0,
                "Tiny radius between all 32 m nodes");
        var limited = V6ObservationSearch.searchSituation(engine, "tarn", 381.5, 493.5, 10,
                new Bounds(381, 493, 381, 493), () -> false);
        check(limited.status() == Status.NOT_FOUND_IN_RADIUS, "No teleport past a border enclosing only water");
        check(V6ObservationSearch.searchSituation(engine, "tarn", -472.5, -884.5, 100, WORLD, () -> false)
                .status() == Status.NOT_FOUND_IN_RADIUS, "Permeable candidate reported as water");
        var visits = new AtomicInteger();
        try {
            V6ObservationSearch.searchSituation(engine, "tarn", 0, 0, 1024, WORLD,
                    () -> visits.incrementAndGet() >= 8);
            throw new AssertionError("Search ignored cancellation");
        } catch (PlanningCancellation.Cancelled expected) {
            check(visits.get() == 8, "Cancellation not immediate");
        }
        String wet = explain(engine, -421, -358), dry = explain(engine, -473, -885);
        check(wet.contains("本柱水深 4 m") && wet.contains("粉砂 2368 m³") && wet.contains("水 3605 m³")
                && wet.contains("岩槛") && wet.contains("局地挖蚀") && wet.contains("渗漏"), "Missing lake evidence");
        check(dry.contains("高渗") && dry.contains("本柱无湖水") && dry.contains("水 0 m³"), "Missing dry explanation");
        check(!explain(engine, 223, -303).contains("冰蚀岩盆"), "Basin diagnostics on a peak");
        check(V6ObservationSearch.searchSituation(engine, "horn", 0, 0, 2048, WORLD, () -> false)
                .status() == Status.FOUND, "Other landform searches regressed");
        check(V6ObservationSearch.searchRock(engine, engine.projectColumn(0, 0).surfaceBedrock(),
                0, 0, 2048, WORLD, () -> false).status() == Status.FOUND, "Rock searches regressed");
        System.out.printf("V6_CIRQUE_OBSERVATION_OK target=%d,%d bank=%d,%d tiny=%d,%d domains=%d%n",
                match.targetX(), match.targetZ(), match.landingX(), match.landingZ(), tiny.targetX(),
                tiny.targetZ(), found.visitedDomains());
    }

    private static String explain(V6PipelineEngine engine, int x, int z) {
        return String.join("\n", V6CommandDiagnostics.buildExplainReport(engine, x, z).lines());
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
