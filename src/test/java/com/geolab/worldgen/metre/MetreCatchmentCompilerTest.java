package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.metre.MetreCatchmentCompiler.*;

/** One bounded route and inventory regression; not the Phase-1 release suite. */
public final class MetreCatchmentCompilerTest {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        Grid grid = new Grid(-1024, -2048, 17, 25, 128);
        var valley = new MetreValleyNetwork.Settings(600, 4000, .1, 100, 4096, 500_000);
        Parent parent = new Parent("basin-A", "frozen-parent-A", grid, 8, "shared-outlet-A", 900, valley);
        Settings settings = new Settings(80_000, .015, 520, grid.count(), grid.count());
        // Two distinct parent height fields, not different rotations of a
        // prescribed valley route. Changing a ridge changes the drainage tree.
        MetreValleyNetwork.Host host = (x, z) -> 1250 + .25 * (z + 2048) + .00030 * x * x;
        Environment climate = (x, z) -> new Conditions(.5 + .1 * x / 1024, .6, .1 * x / 1024);
        Compiled a = compile(parent, host, climate, settings);
        Compiled replay = compile(parent, host, climate, settings);
        Compiled b = compile(parent, (x, z) -> host.height(x, z) + 250 * Math.exp(-Math.pow((x - 250) / 210, 2)), climate, settings);
        check(a.network().fingerprint().equals(replay.network().fingerprint()), "frozen inputs replay exactly");
        check(!routeSignature(a).equals(routeSignature(b)), "a changed parent ridge changes actual connectivity/waypoints");
        check(a.network().contributingAreas().get(parent.outletId()) == grid.count() * 128.0 * 128,
                "distinct cell areas arrive at the common outlet exactly once");
        check(a.evidence().headwaters() > 1 && a.evidence().junctions() > 0, "topology is branched, not a single stamped valley");
        for (var reach : a.network().reaches().values()) {
            check(a.network().section(reach.id(), 0).bedY() > a.network().section(reach.id(), 1).bedY(), "shared reach descends");
        }
        StagedMetrePatch patch = a.stage(new StagedMetrePatch.Bounds(-8, -2048, 16, 16), 256);
        check(patch.witness().removedCubicMetres() > 0 && patch.witness().columns() == 256, "exact one-metre removal witness");
        check(a.column(0, -2048).surfaceY() == parent.outletBedY(), "shared outlet bed actually realizes");
        rejects(Failure.SEARCH_EXHAUSTED_UNKNOWN, () -> compile(parent, host, climate,
                new Settings(80_000, .015, 520, grid.count() - 1, grid.count())));
        rejects(Failure.UNREALIZABLE_GRADE, () -> compile(new Parent("basin-A", "frozen-parent-A", grid, 8,
                "shared-outlet-A", 1350, valley), host, climate, settings));
        rejectsAny(() -> a.column(4000, 0));

        var source = new MetreErosionInventory.Source("source-A", patch);
        var inventory = new MetreErosionInventory(List.of(source));
        long measured = patch.witness().removedCubicMetres();
        check(inventory.supplies().get(source.resource()) == measured, "supply equals removed rock, not requested material");
        var ledger = inventory.ledger();
        double funded = ledger.allocate(source.resource().sourceId(), "oversubscribed-deposit", measured * 10.0, .25);
        check(Math.abs(funded * .75 - measured) < 1e-6 && ledger.snapshot().remaining().get(source.resource().sourceId()) == 0,
                "over-demand is limited by existing stock");
        rejectsAny(() -> new MetreErosionInventory(List.of(source, new MetreErosionInventory.Source("renamed-source", patch))));
        StagedMetrePatch crossing = a.stage(new StagedMetrePatch.Bounds(0, -2048, 16, 16), 256);
        rejectsAny(() -> new MetreErosionInventory(List.of(source, new MetreErosionInventory.Source("overlap", crossing))));
        check(MetreErosionInventory.solidDebit(101, .25) == 76, "bulk/solid conversion debits conservatively");
        check(selection(inventory, source.resource(), measured / 5).status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "real inventory can fund the five-plan contract");
        check(selection(inventory, source.resource(), measured).status() == ExhibitSelection.Status.INFEASIBLE_FOR_POOL,
                "solver cannot raise supply when five candidates overspend one source");
        Path dir = Path.of("build/metre-catchment-compiler"); Files.createDirectories(dir);
        String report = "status=staged_native_parent_and_measured_inventory\n" + a.evidence()
                + "\neroded_solid_cubic_metres=" + measured + "\nassertions=" + assertions
                + "\nnot_proven=complete_boundaries,final_hydrology,3:2_realized,actual_blocks,player_walk,release\n";
        Files.writeString(dir.resolve("witness.txt"), report);
        System.out.println("METRE_CATCHMENT_COMPILER_OK\n" + report);
    }
    private static String routeSignature(Compiled c) {
        return c.network().reaches().values().stream().sorted(java.util.Comparator.comparing(MetreValleyNetwork.Reach::id))
                .map(r -> r.upstream() + ":" + r.downstream() + ":" + r.centreline()).toList().toString();
    }
    private static ExhibitSelection.Result selection(MetreErosionInventory inventory, ExhibitSelection.Resource source, long demand) {
        WorldRecipe world = new WorldRecipe(1, 0, "observed-inventory-regression", "deps", "criteria", "parents", "contract",
                -2048, 6144, 1, 1000, 1000, List.of(new WorldRecipe.DomainSpec("one-domain", 5)));
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        for (String id : world.accountingDomains().getFirst().planIds()) {
            List<ExhibitSelection.Candidate> candidates = new ArrayList<>();
            // Roles here are solver fixtures, explicitly not landform witnesses.
            for (boolean special : new boolean[]{false, true}) candidates.add(new ExhibitSelection.Candidate(id + "/" + special, id,
                    new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), special, "fixture",
                            special ? id + "/witness" : null, Map.of(source, demand), Set.of("fixture")), Set.of()));
            pools.put(id, candidates);
        }
        return ExhibitSelection.solve(world.selectionContract(pools, inventory.supplies(), 1));
    }
    private static void check(boolean value, String detail) { assertions++; if (!value) throw new AssertionError(detail); }
    private static void rejects(Failure reason, Runnable work) {
        assertions++;
        try { work.run(); } catch (CompilationFailure expected) { if (expected.reason() == reason) return; throw expected; }
        throw new AssertionError("Expected " + reason);
    }
    private static void rejectsAny(Runnable work) {
        assertions++;
        try { work.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected rejected source/support");
    }
}
