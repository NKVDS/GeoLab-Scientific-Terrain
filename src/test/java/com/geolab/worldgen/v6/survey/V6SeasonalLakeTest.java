// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.survey;

import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import com.geolab.worldgen.v6.survey.V6SeasonalLake.Patch;
import com.geolab.worldgen.v6.survey.V6SeasonalLake.Point;
import java.util.List;

public final class V6SeasonalLakeTest {
    private V6SeasonalLakeTest() {}

    public static void main(String[] args) {
        near(V6SeasonalLake.thawDays(0, 12), 365.25 / 2);
        near(V6SeasonalLake.thawDays(30, 0), 365.25);
        near(V6SeasonalLake.thawDays(0, 0), 0);
        near(V6SeasonalLake.thawDays(-10, 10), 0);
        near(V6SeasonalLake.DAILY_MM * 62, 105);
        near(V6SeasonalLake.DAILY_MM * 30 - V6SeasonalLake.SEPTEMBER_MM, -12.193548387096776);
        topology();

        // The storage experiment is explicitly tied to the unmodified format 8 lake bed.
        var engine = V6TerrainSurvey.engine(73, new String[0], 0, 8);
        var survey = new V6TerrainSurvey(engine, -1089, 2120, 176);
        var study = V6SeasonalLake.evaluate(survey, V6SeasonalLake.DAILY_MM);
        check(study.layers().size() == 6 && study.full().volume() == 5423, "Full stage changed");
        near(study.full().net(), -269.80174337204426);
        near(study.full().breakEvenMmPerDay(), 0.4511632349180155);
        var tr = study.transfer();
        check(tr != null && tr.source().y() == 2341 && tr.target().y() == 2340, "Wrong saddle levels");
        check(tr.source().volume() == 3399 && tr.target().volume() == 521, "Wrong storage");
        check(study.direct().volume() == 3399 && study.routed().volume() == 3920, "Pooled a deficit twice");
        near(tr.requiredFraction(), 0.8546820869007541);
        check(tr.path().size() == 3, "Changed natural saddle");
        int previous = tr.source().y();
        for (int i = 1; i < tr.path().size(); i++) {
            var a = tr.path().get(i - 1);
            var b = tr.path().get(i);
            int floor = survey.at(b.x(), b.z()).floor();
            check(Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()) == 1 && floor <= previous, "Uphill spill");
            previous = floor;
        }
        near(study.bed().stream().mapToInt(study.routed()::depth).sum(), 3920);
        var restored = V6SeasonalLake.solve(study.bed(), 2342, study.full().runoff(), 0.45);
        check(restored.full().net() > 0 && restored.routed().volume() == 5423, "Low evaporation");
        var higher = V6SeasonalLake.solve(study.bed(), 2342, study.full().runoff(), 0.46);
        check(higher.full().net() < 0 && higher.routed().volume() < 5423, "High evaporation");
        var control = new V6TerrainSurvey(engine, -421, -358, 176);
        var stable = V6SeasonalLake.evaluate(control, V6SeasonalLake.DAILY_MM);
        check(stable.full().net() > 1549 && stable.direct().volume() == 3605 && stable.transfer() == null,
                "Lost full control lake");
        check(engine.projectColumn(-1089, 2120).hasStandingWater(), "Scenario mutated original terrain");
        System.out.println("V6_SEASONAL_LAKE_OK spill=5423 direct=3399 routed=3920 stable=3605");
    }

    private static void topology() {
        // A 1 m sill splits a five-cell trough into three isolated pockets. Do not
        // assign all surplus to a single destination in this ambiguous network.
        var c = new PlanetaryClimateSample(45, 10, 0, 10, 900, 0, 0, 0, 4000, "Dc", "Im-C", "w");
        var patches = List.of(new Patch(new Point(0, 0), 0, 0, -18, c),
                new Patch(new Point(1, 0), 1, 1, -18, c), new Patch(new Point(2, 0), 0, 0, -11, c),
                new Patch(new Point(3, 0), 1, 1, -18, c), new Patch(new Point(4, 0), 0, 0, -18, c));
        var test = V6SeasonalLake.solve(patches, 2, 0.2, 1.5);
        check(test.layers().getFirst().size() == 3 && test.transfer() == null, "Ambiguous transfer");
        check(test.direct().volume() == 2 && test.direct().pools().stream().allMatch(p -> p.runoff() == 0),
                "Reused the original inflow below its proven stage");
        var frozen = new V6SeasonalLake.Pool(1, 1, List.of(new Point(0, 0)), 1, 0, 1, 0, 0, 0);
        check(Double.isNaN(frozen.breakEvenMmPerDay()), "No thaw should have no finite threshold");
        var diagonal = List.of(patches.getFirst(), new Patch(new Point(1, 1), 0, 0, -18, c));
        try {
            V6SeasonalLake.solve(diagonal, 1, 0, 1);
            throw new AssertionError("Corner-only connection");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("Disconnected"), "Unexpected exception");
        }
    }

    private static void near(double actual, double expected) {
        check(Math.abs(actual - expected) < 1e-7, "Expected " + expected + ", found " + actual);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
