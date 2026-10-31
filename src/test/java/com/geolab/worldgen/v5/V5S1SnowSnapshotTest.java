package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Independent plane balances and counterfactuals; not field calibration or client acceptance. */
public final class V5S1SnowSnapshotTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var small = new V5S1SceneRequest(73, 5, 5, 4, 1000, 0, 1, 4, 2);
        var plane = plane();
        var cold = forcing(.06, -4, -2, 300, 0, Math.PI / 2);
        var baseline = compile(small, plane, cold);
        var ledger = baseline.ledger();
        near(ledger.precipitationWaterEquivalentCubicMetres(), 256 * .06, "finite horizontal precipitation");
        near(ledger.retainedWaterEquivalentCubicMetres(), 256 * .06, "cold no-wind plane retains all input");
        near(ledger.realizedSnowCubicMetres(), 256 * .125, "one native layer per cell");
        near(ledger.unrepresentedSnowCubicMetres(), 256 * .075, "density conversion retains the sublayer remainder");
        check(baseline.cells().stream().allMatch(c -> c.layers() == 1), "uniform plane has uniform layers");
        closed(baseline);
        var melt = compile(small, plane, forcing(.06, -4, 1, 300, 0, 0));
        near(melt.ledger().meltWaterEquivalentCubicMetres(), 256 * .006, "positive degree-day melt has independent analytic value");
        near(melt.ledger().retainedWaterEquivalentCubicMetres(), 256 * .054, "finite melt cannot exceed available stock");
        closed(melt);
        var phase = compile(small, plane, forcing(.06, 1, -2, 300, 0, 0));
        near(phase.ledger().rainWaterEquivalentCubicMetres(), 256 * .03, "one Celsius partitions precipitation equally");
        near(phase.ledger().retainedWaterEquivalentCubicMetres(), 256 * .03, "phase partition preserves the other half");
        closed(phase);
        var rain = compile(small, plane, forcing(.06, 4, 4, 300, 0, 0));
        near(rain.ledger().rainWaterEquivalentCubicMetres(), 256 * .06, "warm storm is all rain");
        near(rain.ledger().retainedWaterEquivalentCubicMetres(), 0, "rain does not mint snow");
        var thaw = compile(small, plane, forcing(.06, -4, 20, 300, 0, 0));
        near(thaw.ledger().meltWaterEquivalentCubicMetres(), 256 * .06, "warm thaw consumes all finite snow");
        check(thaw.cells().stream().allMatch(c -> c.layers() == 0), "fully melted control is bare");
        closed(thaw);
        var eastSun = new V5S1SnowSnapshot.Forcing(.06, -4, 4, 1000, 0, 2, .003, 300,
                0, 0, 16, 0, Math.toRadians(20), 12);
        var westSun = new V5S1SnowSnapshot.Forcing(.06, -4, 4, 1000, 0, 2, .003, 300,
                0, 0, 16, Math.PI, Math.toRadians(20), 12);
        var ridge = plane(1030);
        var eastLight = compile(small, ridge, eastSun);
        var westLight = compile(small, ridge, westSun);
        long shaded = eastLight.cells().stream().filter(c -> c.solarExposure() < .2).count();
        long exposed = eastLight.cells().stream().filter(c -> c.solarExposure() > .8).count();
        check(shaded > 0 && exposed > 0, "finite terrain horizon separates shadow and sunlit controls");
        check(eastLight.cells().stream().anyMatch(c -> c.solarExposure() < .2
                        && c.meltWaterEquivalentMetres() < westLight.cells().get(c.z() * 16 + c.x()).meltWaterEquivalentMetres()),
                "reversing sun azimuth changes melt on the same terrain cell");
        closed(eastLight); closed(westLight);
        var empty = compile(small, plane, forcing(0, -4, -2, 300, .6, 0));
        near(empty.ledger().realizedSnowCubicMetres(), 0, "no precipitation means no snow");
        closed(empty);
        var deep = compile(small, plane, forcing(1, -4, -2, 50, 0, 0));
        near(deep.ledger().realizedSnowCubicMetres(), 256, "native depth stops at eight layers");
        near(deep.ledger().unrepresentedSnowCubicMetres(), 256 * 19, "overflow remains explicitly unrepresented");
        closed(deep);
        var wind = compile(small, plane, forcing(.06, -4, -2, 300, .6, Math.PI / 2));
        near(wind.ledger().boundaryWindExportWaterEquivalentCubicMetres(), 256 * .018,
                "flat-plane mobile mass leaves the finite domain exactly once");
        near(wind.ledger().retainedWaterEquivalentCubicMetres(), 256 * .042, "wind spends only the donor snowfall");
        near(wind.ledger().suspendedWaterEquivalentCubicMetres(), 0, "16m fetch reaches the 16m boundary");
        closed(wind);

        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
        var snow = scene.snow();
        long snowy = snow.cells().stream().filter(c -> c.layers() > 0).count();
        long bare = snow.cells().stream().filter(c -> c.layers() == 0).count();
        check(snowy > 0 && bare > 0, "same physical event yields positive native snow and bare controls");
        check(snow.cells().stream().anyMatch(c -> c.receivedWaterEquivalentMetres() > 0), "terrain redistributes actual finite stock");
        near(snow.ledger().rainWaterEquivalentCubicMetres(), 0, "published cold recipe has no unrouted modern rain");
        near(snow.ledger().meltWaterEquivalentCubicMetres(), 0, "published cold recipe has no unrouted modern melt");
        closed(snow);
        var defaults = V5S1SnowSnapshot.Forcing.development(scene.request());
        var reverse = new V5S1SnowSnapshot.Forcing(defaults.precipitationWaterEquivalentMetres(),
                defaults.stormTemperatureCelsius(), defaults.thawTemperatureCelsius(), defaults.referenceElevationMetres(),
                defaults.lapseKelvinPerMetre(), defaults.thawDays(), defaults.meltWaterEquivalentMetresPerKelvinDay(),
                defaults.snowDensityKilogramsPerCubicMetre(), -Math.PI / 2, defaults.mobileFraction(), defaults.fetchMetres());
        var reversed = V5S1SnowSnapshot.compile(scene.request(), scene.history().fingerprint(),
                scene.reconstruction().finalField(), reverse, V5S1SnowSnapshot.Limits.development());
        check(!snow.cells().equals(reversed.cells()), "reversing wind changes the actual snow distribution");
        closed(reversed);
        var shuffled = new ArrayList<>(snow.cells());
        java.util.Collections.shuffle(shuffled, new java.util.Random(19));
        for (var c : shuffled) check(snow.layers(c.x(), c.z()) == c.layers(), "frozen queries have no traversal side effects");
        boolean immutable = false;
        try { snow.cells().clear(); } catch (UnsupportedOperationException expected) { immutable = true; }
        check(immutable, "published cells are immutable");
        int max = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        check(snow.layers(max, 0) == 0 && snow.layers(0, max) == 0, "solid hull nodes are not exterior snow footprints");
        rejects(() -> snow.layers(-1, 0), "outside queries refuse extrapolation");
        rejects(() -> snow.layers(max + 1, 0), "outside east queries refuse extrapolation");
        rejects(() -> snow.requireBound(scene.request(), "foreign", scene.reconstruction().finalField().fingerprint()), "foreign parent");
        rejects(() -> snow.requireBound(scene.request(), scene.history().fingerprint(), "foreign"), "foreign geometry");
        reversed.requireBound(scene.request(), scene.history().fingerprint(), scene.reconstruction().finalField().fingerprint());
        check(!reversed.fingerprint().equals(snow.fingerprint()), "alternate bounded forcing has an independent frozen identity");
        var partial = V5S1SnowSnapshot.compile(small, scene.history().fingerprint(), scene.reconstruction().finalField(),
                defaults, V5S1SnowSnapshot.Limits.development());
        rejects(() -> partial.requireBound(scene.request(), scene.history().fingerprint(), scene.reconstruction().finalField().fingerprint()),
                "smaller domain cannot impersonate the complete scene");
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(scene.request(), scene.columns(), scene.history(), scene.reconstruction(), partial)),
                "C1 rejects partial snow domain before projection");
        var mapped = new ArrayList<>(V5S1BlockMapper.map(scene));
        int i = 0;
        while (mapped.get(i).snowLayers() == 0) i++;
        var c = mapped.get(i);
        mapped.set(i, new V5S1BlockColumn(c.x(), c.z(), c.bedrockTopY(), c.surfaceY(), c.surfaceQuantizationMetres(),
                c.snowLayers() - 1, c.lithology()));
        rejects(() -> V5S1Checks.requireC2(scene, mapped), "C2 rejects tampered snow depth even with identical rock");
        var restored = V5S1Archive.read(V5S1Archive.write(scene));
        check(restored.fingerprint().equals(scene.fingerprint()) && restored.snow().fingerprint().equals(snow.fingerprint())
                && restored.snow().cells().equals(snow.cells()), "archive reproduces the complete snow-bound identity");
        rejects(() -> V5S1SnowSnapshot.compile(small, "plane", plane, cold, new V5S1SnowSnapshot.Limits(255, 100_000)), "cell budget");
        rejects(() -> V5S1SnowSnapshot.compile(small, "plane", plane, cold, new V5S1SnowSnapshot.Limits(256, 2000)), "work budget admission");
        var fractional = new V5S1SceneRequest(73, 5, 5, 4.1, 1000, 0, 1, 4, 2);
        rejects(() -> compile(fractional, plane, cold), "noninteger metre support");
        var polls = new java.util.concurrent.atomic.AtomicInteger();
        rejects(() -> PlanningCancellation.run(() -> polls.incrementAndGet() >= 100,
                () -> compile(small, plane, cold)), "sampling cancellation publishes no partial snow");
        var latePolls = new java.util.concurrent.atomic.AtomicInteger();
        rejects(() -> PlanningCancellation.run(() -> latePolls.incrementAndGet() >= 900,
                () -> compile(small, plane, cold)), "fingerprint cancellation publishes no partial snow");
        check(compile(small, plane, cold).fingerprint().equals(baseline.fingerprint()), "cancelled compile leaves deterministic result intact");
        System.out.println("V5_S1_SNOW_OK checks=" + checks + " snow_cells=" + snowy + " bare_cells=" + bare
                + " ledger=" + snow.ledger() + " fingerprint=" + snow.fingerprint() + " calibrated=false client=false");
    }

    private static V5S1SnowSnapshot.Forcing forcing(double precipitation, double storm, double thaw,
                                                    double density, double mobile, double azimuth) {
        return new V5S1SnowSnapshot.Forcing(precipitation, storm, thaw, 1000, 0, 2, .003, density, azimuth, mobile, 16);
    }
    private static V5S1SnowSnapshot.Result compile(V5S1SceneRequest request,
            SparseHistoryReconstruction.FrozenField plane, V5S1SnowSnapshot.Forcing forcing) {
        return V5S1SnowSnapshot.compile(request, "plane", plane, forcing, V5S1SnowSnapshot.Limits.development());
    }
    private static void closed(V5S1SnowSnapshot.Result result) {
        var l = result.ledger();
        near(l.precipitationWaterEquivalentCubicMetres(), l.rainWaterEquivalentCubicMetres()
                + l.meltWaterEquivalentCubicMetres() + l.boundaryWindExportWaterEquivalentCubicMetres()
                + l.suspendedWaterEquivalentCubicMetres() + l.retainedWaterEquivalentCubicMetres(), "finite SWE balance");
        near(l.retainedWaterEquivalentCubicMetres(), (l.realizedSnowCubicMetres() + l.unrepresentedSnowCubicMetres())
                * result.forcing().snowDensityKilogramsPerCubicMetre() / 1000, "native depths plus remainder preserve mass");
    }
    private static SparseHistoryReconstruction.FrozenField plane() { return plane(1000); }
    private static SparseHistoryReconstruction.FrozenField plane(double centerElevation) {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = List.of(new SparseLandscapeEvolution.Node("a", 0, 0, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("b", 16, 0, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("c", 16, 16, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("d", 0, 16, 256.0 / 6, 1000, .2, 0, 0, 0, p),
                new SparseLandscapeEvolution.Node("m", 8, 8, 256.0 / 3, centerElevation, .2, 0, 0, 0, p));
        var context = new SparseLandscapeEvolution.Context("plane", "plane", "plane", "plane", TallWorldSpec.scientificBareRock());
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var n : nodes.subList(0, 4)) {
            edges.add(new SparseLandscapeEvolution.Edge("e/" + n.id(), n.id(), "m", 8 * Math.sqrt(2), 8 * Math.sqrt(2)));
            ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux("p/" + n.id(), "plane", n.endpoint(),
                    new SparseLandscapeEvolution.Endpoint("outside/" + n.id(), n.xMetres() * 2 - 8, n.zMetres() * 2 - 8)));
        }
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, Set.of("a", "b", "c", "d"), ports,
                "disjoint plane controls", true, "complete exterior");
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("flat", .01, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
                new SparseLandscapeEvolution.Limits(8, 8, 8, 100_000, 1, 1e-8, .2, 1e-8));
        var triangles = List.of(new SparseHistoryReconstruction.Triangle("ab", "a", "b", "m"),
                new SparseHistoryReconstruction.Triangle("bc", "b", "c", "m"),
                new SparseHistoryReconstruction.Triangle("cd", "c", "d", "m"),
                new SparseHistoryReconstruction.Triangle("da", "d", "a", "m"));
        return SparseHistoryReconstruction.freeze(mesh, plan, SparseLandscapeEvolution.evolve(mesh, plan), triangles).finalField();
    }
    private static void near(double actual, double expected, String label) {
        check(Math.abs(actual - expected) <= Math.max(1, Math.abs(expected)) * 1e-9, label + ": " + actual + " != " + expected);
    }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void rejects(Action action, String label) throws Exception {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | PlanningCancellation.Cancelled expected) { return; }
        throw new AssertionError(label);
    }
}
