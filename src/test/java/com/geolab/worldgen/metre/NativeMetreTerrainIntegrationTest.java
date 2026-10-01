package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v3.CirqueMorphology;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bounded synthetic parent fixtures verify integration, not production 79-group or Minecraft evidence. */
public final class NativeMetreTerrainIntegrationTest {
    private static int assertions;
    public static void main(String[] args) {
        gradesAndCirques();
        discoveredCatchmentProfiles();
        publicationAndBodies();
        System.out.println("NATIVE_METRE_TERRAIN_INTEGRATION_OK assertions=" + assertions
                + " synthetic_parents=true actual_chunks=false");
    }

    private static MetreValleyGrade grade(MetreValleyGrade.Kind kind) {
        return new MetreValleyGrade("grade/" + kind, "native-parent-fixture", kind,
                kind == MetreValleyGrade.Kind.HANGING_TRIBUTARY
                ? List.of(new MetreValleyGrade.Knot(0, 0), new MetreValleyGrade.Knot(.6, .08),
                    new MetreValleyGrade.Knot(.8, .88), new MetreValleyGrade.Knot(1, 1))
                : List.of(new MetreValleyGrade.Knot(0, 0), new MetreValleyGrade.Knot(.18, .04),
                    new MetreValleyGrade.Knot(.3, .4), new MetreValleyGrade.Knot(.62, .45),
                    new MetreValleyGrade.Knot(.75, .9), new MetreValleyGrade.Knot(1, 1)));
    }
    private static void gradesAndCirques() {
        var nodes = List.of(new MetreValleyNetwork.Node("head", new MetreValleyNetwork.Point(-32, 0), 2050, 10000, .6, .8, 0),
                new MetreValleyNetwork.Node("join", new MetreValleyNetwork.Point(0, 0), 1800, 10000, .6, .8, 0),
                new MetreValleyNetwork.Node("out", new MetreValleyNetwork.Point(32, 0), 1700, 10000, .6, .8, 0));
        var reaches = List.of(new MetreValleyNetwork.Reach("tributary", "head", "join", List.of(nodes.get(0).position(), nodes.get(1).position())),
                new MetreValleyNetwork.Reach("main", "join", "out", List.of(nodes.get(1).position(), nodes.get(2).position())));
        var settings = new MetreValleyNetwork.Settings(1600, 2300, .03, 5, 16, 10000);
        var hanging = grade(MetreValleyGrade.Kind.HANGING_TRIBUTARY);
        var steps = grade(MetreValleyGrade.Kind.ROCK_BAR_STEPS);
        var shaped = new MetreValleyNetwork(nodes, reaches, settings, "fixture-host", Map.of("tributary", hanging, "main", steps));
        var linear = new MetreValleyNetwork(nodes, reaches, settings, "fixture-host");
        check(shaped.section("tributary", 1).bedY() == shaped.section("main", 0).bedY(), "native grades preserve shared confluence bed");
        check(shaped.section("tributary", .6).bedY() > linear.section("tributary", .6).bedY() + 100,
                "hanging upper shelf changes actual native bed rather than just a label");
        check(shaped.section("main", .3).bedY() == 1760 && shaped.section("main", .62).bedY() == 1755,
                "two rock-bar drops and intervening tread use the real endpoint heights");
        check(!shaped.fingerprint().equals(linear.fingerprint()), "profile provenance and knots change terrain identity");
        var reversed = new ArrayList<>(nodes); java.util.Collections.reverse(reversed);
        check(shaped.fingerprint().equals(new MetreValleyNetwork(reversed, reaches, settings, "fixture-host",
                Map.of("main", steps, "tributary", hanging)).fingerprint()), "profile map and node order do not change geometry");
        rejects(() -> new MetreValleyNetwork(nodes, reaches, settings, "fixture-host", Map.of("absent", steps)), "a grade cannot fabricate a parent reach");
        rejects(() -> new MetreValleyGrade("p", "e", MetreValleyGrade.Kind.HANGING_TRIBUTARY,
                List.of(new MetreValleyGrade.Knot(0, 0), new MetreValleyGrade.Knot(.4, .8),
                        new MetreValleyGrade.Knot(.7, .2), new MetreValleyGrade.Knot(1, 1))), "upstream reversals are rejected");
        var bounds = new StagedMetrePatch.Bounds(-32, -8, 64, 16);
        var valley = StagedMetrePatch.sample(shaped, (x, z) -> 2250, "fixture-host", bounds, 1024);
        var cut = new MetreCirqueDryAdapter.Cut("native-cirque", -24, 0, 1750, 8, 0, 1, 20, CirqueMorphology.neutral());
        var combined = MetreCirqueDryAdapter.onFrozenSubstrate(valley, "fixture-glacial-parent", List.of(cut)).stage(1024);
        long combinedRemoval = 0; boolean monotone = true, originalHost = true;
        for (int z = -8; z < 8; z++) for (int x = -32; x < 32; x++) {
            monotone &= combined.stagedHeight(x, z) <= valley.stagedHeight(x, z);
            originalHost &= combined.stagedHostHeight(x, z) == 2250;
            combinedRemoval += 2250 - (long) Math.floor(combined.stagedHeight(x, z));
        }
        check(monotone, "later cirque cut cannot refill the frozen valley");
        check(originalHost, "composition keeps original host, not a second mutable host call");
        check(combined.witness().removedCubicMetres() == combinedRemoval && combinedRemoval > valley.witness().removedCubicMetres(),
                "combined excavation measures the union once against the original host");
        var stock = new MetreErosionInventory(List.of(new MetreErosionInventory.Source("combined", combined)));
        check(stock.supplies().values().iterator().next() == combinedRemoval, "composed valley/cirque supply reaches the existing ledger");
        rejects(() -> new MetreErosionInventory(List.of(new MetreErosionInventory.Source("first", valley),
                new MetreErosionInventory.Source("second", combined))), "cannot separately credit overlapping valley and cirque removals");
    }

    private static void discoveredCatchmentProfiles() {
        var grid = new MetreCatchmentCompiler.Grid(-1024, -2048, 17, 25, 128);
        var parent = new MetreCatchmentCompiler.Parent("fixture-discovered", "fixture-conditions", grid, 8, "shared-outlet", 900,
                new MetreValleyNetwork.Settings(600, 4000, .1, 100, 4096, 500000));
        double[] alteredHost = {0};
        var original = MetreCatchmentCompiler.compile(parent,
                (x, z) -> 1250 + .25 * (z + 2048) + .00030 * x * x + alteredHost[0],
                (x, z) -> new MetreCatchmentCompiler.Conditions(.6, .7, .1),
                new MetreCatchmentCompiler.Settings(80000, .015, 520, 425, 425));
        var reach = original.network().reaches().keySet().stream().sorted().findFirst().orElseThrow();
        var proposal = grade(MetreValleyGrade.Kind.ROCK_BAR_STEPS);
        var inherited = new MetreValleyGrade(proposal.processId(), original.evidence().fingerprint(), proposal.kind(), proposal.knots());
        var shaped = original.withGrades(Map.of(reach, inherited));
        double before = shaped.hostHeight(0, -2048);
        alteredHost[0] = 1000;
        check(shaped.hostHeight(0, -2048) == before, "profile integration uses frozen discovered host, not mutable callbacks");
        check(shaped.network().reaches().equals(original.network().reaches())
                && shaped.network().contributingAreas().equals(original.network().contributingAreas()),
                "profile integration preserves discovered routes and unique catchment areas");
        check(shaped.network().section(reach, 0).bedY() == original.network().section(reach, 0).bedY()
                && shaped.network().section(reach, 1).bedY() == original.network().section(reach, 1).bedY(),
                "discovered reach ports remain identical after longitudinal integration");
        var b = new StagedMetrePatch.Bounds(0, -2048, 16, 16);
        check(!shaped.stage(b, 256).witness().patchFingerprint().equals(original.stage(b, 256).witness().patchFingerprint()),
                "downstream staging binds profile identity even when later geometry masks it");
        rejects(() -> original.withGrades(Map.of(reach, proposal)), "unrelated parent evidence cannot shape a discovered reach");
    }

    private static void publicationAndBodies() {
        List<SpatialMetrePlanCompiler.Slot> slots = new ArrayList<>();
        List<StagedMetrePatch> dry = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            var b = new StagedMetrePatch.Bounds(i * 9, 0, 9, 9);
            slots.add(new SpatialMetrePlanCompiler.Slot("fixture-slot/" + i, b));
            final int index = i;
            dry.add(StagedMetrePatch.sampleFinalDry((x, z) -> {
                int dx = x - b.minX(); double surface = index == 0 ? 2000 + 2 * dx
                        : index == 1 ? basin(dx, z) : 2000;
                return new StagedMetrePatch.DryColumn(surface + (index == 2 ? 20 : 0), surface);
            }, "fixture-final/" + i, b, 81));
        }
        var parent = new SpatialMetrePlanCompiler.Parent("fixture-domain", new StagedMetrePatch.Bounds(0, 0, 45, 9),
                "fixture-catchment", "fixture-recharge", slots);
        var source = new MetreErosionInventory.Source("fixture-independent-supply", dry.get(2));
        var frozen = SpatialMetrePlanCompiler.freeze(77, -2048, 6144, 10000, "fixture-deps",
                new SpatialMetrePlanCompiler.Criteria(8, 1), List.of(parent), new MetreErosionInventory(List.of(source)));
        var basin = dry.get(1);
        var hydro = StagedMetreHydrology.compile(basin, new StagedMetreHydrology.Parent("fixture-water", "fixture-budget",
                basin.witness().patchFingerprint(), 13, 4,
                List.of(new StagedMetreHydrology.Outlet("out", 17, 4, basin.stagedHeight(17, 4))),
                new StaticBasinSolver.WaterBudget(12, 0, 1990)), 81);
        List<SpatialMetrePlanCompiler.Geometry> geometries = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            var patch = dry.get(i);
            var entries = List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "fixture-substrate/" + i, 81, 81));
            var deposits = i != 3 ? List.<SpatialMetreMaterialLedger.DepositDebit>of()
                    : List.of(SpatialMetreMaterialLedger.sampleDeposit(patch, "fixture-deposit", source.resource(),
                        SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25,
                        (x, z) -> patch.stagedHeight(x, z) + (x > 28 && x < 34 && z > 1 && z < 7 ? 2 : 0), 81));
            geometries.add(new SpatialMetrePlanCompiler.Geometry(slots.get(i).id(), "fixture-candidate/" + i,
                    patch, i == 1 ? hydro : null, SpatialMetreMaterialLedger.forPatch(patch, entries, deposits)));
        }
        var compilation = frozen.compile(geometries);
        check(compilation.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL, "complete finite native pool reaches approval");
        FakeAccess access = new FakeAccess();
        ScientificPlanningBootstrap.attachFresh(access, 77, compilation.world());
        check(access.lifecycle.state() == ScientificPlanningLifecycle.State.PLANNING
                && access.lifecycle.recipeFingerprint().equals(compilation.world().fingerprint()), "fresh provenance freezes actual spatial recipe");
        rejects(() -> ScientificPlanningBootstrap.attachFresh(new FakeAccess(), 78, compilation.world()), "wrong seed cannot freeze native recipe");
        rejects(() -> ScientificPlanningBootstrap.attachFresh(access, 77, compilation.world()), "fresh recipe cannot replace existing provenance");
        String approval = compilation.provider().consume(compilation.world(), compilation.contract()).plan().orElseThrow().approvalFingerprint();
        access.geolab$approveScientificPlanning(compilation.world().fingerprint(), approval);
        var publication = ScientificMetrePublication.bind(TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                access.lifecycle, compilation.world(), compilation.contract(), compilation.provider(), compilation.bindings());
        check(publication.column(30, 4).solidTopY() == 2002 && publication.column(30, 4).deposits().size() == 1,
                "same publication supplies final deposited top and typed funded interval");
        var settings = new ApprovedMetreCatalogue.Settings(2, 405, 16);
        var catalogue = publication.observe(settings);
        check(catalogue.defaultRadius(30.5, 4.5, 8192) == 4 && catalogue.defaultRadius(0, 0, 8192) == 0,
                "default native search fits finite support; uncovered boundary never becomes an absence claim");
        check(catalogue.defaultRadius(9, 4.5, 8192) == 4, "default coverage includes adjacent selected supports without a false seam");
        var bodies = MetreSurfaceBodyObservation.observe(NativeMetreColumnSource.bind(compilation.world(),
                compilation.contract(), compilation.provider(), compilation.bindings()),
                slots.stream().map(SpatialMetrePlanCompiler.Slot::support).toList(), 405);
        check(bodies.size() == 2, "one actual water body and one actual deposit, no per-column fabricated objects");
        var partialWater = MetreSurfaceBodyObservation.observe(NativeMetreColumnSource.bind(compilation.world(),
                compilation.contract(), compilation.provider(), compilation.bindings()),
                List.of(new StagedMetrePatch.Bounds(12, 3, 3, 3)), 9);
        check(partialWater.size() == 1 && partialWater.get(0).extent() == MetreSummitTopology.Extent.BOUNDARY_CENSORED
                && !partialWater.get(0).labels().contains("geolab:enclosed_water"), "cut survey cannot invent a closed water-body boundary");
        check(bodies.stream().filter(b -> b.labels().contains("geolab:standing_water")).findFirst().orElseThrow().blockVolume()
                == hydro.witness().quantizedWaterBlocks(), "connected water body preserves exact approved occupancy volume");
        check(bodies.stream().filter(b -> b.labels().contains("geolab:deposit_clay")).findFirst().orElseThrow().blockVolume() == 50,
                "connected material body measures actual two-block interval, not source stock or demand");
        check(catalogue.search(new NearestLandformSearch.Query(30.5, 4.5, 4, "geolab:deposited_body", 100), () -> false)
                .status() == NearestLandformSearch.Status.FOUND, "directory locates deposit on the same final publication");
        check(catalogue.search(new NearestLandformSearch.Query(13.5, 4.5, 4, "geolab:standing_water", 100), () -> false)
                .status() == NearestLandformSearch.Status.FOUND, "directory locates actual solved standing water");
        check(catalogue.observations().stream().noneMatch(o -> o.target().labels().contains("geolab:bedrock_tarn")),
                "a water body is not automatically renamed a glacial cirque lake");
        rejects(() -> publication.observe(new ApprovedMetreCatalogue.Settings(2, 404, 16)), "directory cannot silently coarsen over-budget terrain");
        compilation.provider().publishFailure(compilation.world(), compilation.contract(),
                new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture-revoked"), "fixture-revoked");
        rejects(() -> publication.column(30, 4), "revocation blocks generation columns");
        rejects(catalogue::observations, "same revocation blocks the final observation directory");
    }
    private static double basin(int x, int z) {
        if (z == 4 && x == 7) return 2008.8;
        if (z == 4 && x == 8) return 2005;
        if (x >= 2 && x <= 6 && z >= 2 && z <= 6) return 2000 + ((x + 2 * z) % 4) * .2;
        return 2012;
    }
    private static final class FakeAccess implements ScientificPlanningAccess {
        ScientificPlanningLifecycle lifecycle;
        public Optional<ScientificPlanningLifecycle> geolab$scientificPlanningLifecycle() { return Optional.ofNullable(lifecycle); }
        public void geolab$setScientificPlanningLifecycle(ScientificPlanningLifecycle value) { lifecycle = value; }
        public void geolab$approveScientificPlanning(String recipe, String approval) {
            if (lifecycle.state() != ScientificPlanningLifecycle.State.PLANNING || !lifecycle.matchesRecipe(recipe))
                throw new IllegalStateException("changed recipe");
            lifecycle = ScientificPlanningLifecycle.approved(recipe, approval);
        }
    }
    private static void check(boolean ok, String label) { assertions++; if (!ok) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        assertions++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(label);
    }
}
