package com.geolab.worldgen.natural;

import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Scale;
import com.geolab.worldgen.extension.ExtensionTypes.Support;
import com.geolab.worldgen.metre.MetreCatchmentCompiler;
import com.geolab.worldgen.metre.MetreCatchmentDiscovery;
import com.geolab.worldgen.metre.MetreValleyNetwork;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Pure support/compiler evidence, not continuous watershed or Minecraft acceptance. */
public final class ProcessSupportTest {
    private static int checks;
    private static final Support DOMAIN = new Support(-20, -20, 20, 20, Scale.CATCHMENT);

    public static void main(String[] args) {
        scopeValidation();
        nativeExecution();
        System.out.println("PROCESS_SUPPORT_TEST_OK checks=" + checks + " water_authority=false game_tested=false");
    }

    private static ProcessSupport metadata(Set<Cell> physical, Set<Cell> hydro,
            List<ProcessSupport.WorkShard> shards, long budget) {
        return ProcessSupport.exactDiscrete("geolab:owner", "basin", "algorithm-v1", "host-v1", 1,
                physical, hydro, DOMAIN, DOMAIN, shards, budget);
    }

    private static void scopeValidation() {
        Cell a = new Cell(-8, -8), b = new Cell(8, 8), c = new Cell(-8, 8);
        Set<Cell> physical = Set.of(a, b, c);
        var shard = new ProcessSupport.WorkShard("whole", physical, 3);
        var support = metadata(physical, Set.of(new Cell(0, 0)), List.of(shard), 10);
        check(support.intersects(new StagedMetrePatch.Bounds(-8, -8, 1, 1)), "negative native cell intersects");
        check(!support.intersects(new StagedMetrePatch.Bounds(-1, -1, 3, 3)), "bounding-box hole is not physical influence");
        check(!support.intersects(new StagedMetrePatch.Bounds(9, 8, 1, 1)), "exclusive bounds remain exact");
        check(support.containsHydrology(0, 0) && !support.containsPhysical(0, 0), "independent masks do not expand each other");
        check(support.checkedBoundaryColumns() == 0, "work budget is not boundary evidence");
        check(support.closureStatus() == ProcessSupport.ClosureStatus.CONTINUOUS_UNKNOWN,
                "arbitrary enumerated membership cannot manufacture discovered closure");
        rejects(support::network, "metadata has no executable network");
        rejects(() -> support.height(new NaturalTerrainField(7), 0, 0), "metadata cannot masquerade as host-only execution");
        rejects(() -> ProcessSupport.freeze(new NaturalTerrainField(7)), "C2 host alone is not basin closure");
        rejects(() -> metadata(physical, Set.of(), List.of(new ProcessSupport.WorkShard("a", Set.of(a, b), 2),
                new ProcessSupport.WorkShard("b", Set.of(b, c), 2)), 10), "partial overlap rejects even with new cells");
        rejects(() -> metadata(physical, Set.of(), List.of(new ProcessSupport.WorkShard("a", Set.of(a, b), 2)), 10),
                "incomplete work coverage rejects");
        rejects(() -> metadata(physical, Set.of(), List.of(new ProcessSupport.WorkShard("a", Set.of(a, b, c, new Cell(0, 0)), 4)), 10),
                "extra work coverage rejects");
        rejects(() -> metadata(physical, Set.of(new Cell(21, 0)), List.of(shard), 10), "hydrologic mask cannot leave query domain");
        rejects(() -> metadata(Set.of(new Cell(21, 0)), Set.of(),
                List.of(new ProcessSupport.WorkShard("outside", Set.of(new Cell(21, 0)), 1)), 10), "physical mask cannot leave query domain");
        rejects(() -> metadata(physical, Set.of(), List.of(shard), 2), "shards do not reset/exceed total budget");
        rejects(() -> metadata(physical, Set.of(), List.of(new ProcessSupport.WorkShard("same", Set.of(a), 1),
                new ProcessSupport.WorkShard("same", Set.of(b, c), 2)), 10), "duplicate shard identity rejects");
        rejects(() -> ProcessSupport.exactDiscrete("owner", "algo", 1, physical, Set.of(), DOMAIN,
                new Support(-21, -20, 20, 20, Scale.CATCHMENT), List.of(shard), 10), "observation must fit query domain");
        var reordered = new LinkedHashSet<Cell>(); reordered.add(c); reordered.add(b); reordered.add(a);
        check(support.closureFingerprint().equals(metadata(reordered, Set.of(new Cell(0, 0)),
                List.of(new ProcessSupport.WorkShard("different-partition-name", reordered, 3)), 10).closureFingerprint()),
                "mask order and work partition names do not perturb physical identity");
        var changed = ProcessSupport.exactDiscrete("other-owner", "basin", "algorithm-v1", "host-v1", 1,
                physical, Set.of(new Cell(0, 0)), DOMAIN, DOMAIN, List.of(shard), 10);
        check(!support.closureFingerprint().equals(changed.closureFingerprint()), "owner participates in witness identity");
        rejects(() -> support.physicalInfluenceMask().add(new Cell(0, 0)), "mask snapshot immutable");
        rejects(() -> new ProcessSupport.Port("port", a, new Cell(8, 8), "host", "network"), "non-D8 port rejects");
    }

    private static void nativeExecution() {
        var field = new NaturalTerrainField(7);
        var discovered = fixture(field);
        var search = discovered.search();
        var query = new Support(search.minX() - 1, search.minZ() - 1,
                search.minX() + search.width(), search.minZ() + search.depth(), Scale.CATCHMENT);
        var observation = new Support(search.minX(), search.minZ(), search.minX() + search.width() - 1,
                search.minZ() + search.depth() - 1, Scale.FEATURE);
        var parent = new MetreCatchmentCompiler.MaskedParent("native-test-basin", field.fingerprint(), discovered,
                "native-test-outlet", new MetreValleyNetwork.Settings(-1500, 4000, .02, .5, 10000, 1000000));
        var compiled = MetreCatchmentCompiler.compile(parent, (x, z) -> new MetreCatchmentCompiler.Conditions(.5, .6, 0),
                new MetreCatchmentCompiler.Settings(2, 1e-9, 1e-7, 10000, 10000));
        Set<Cell> cells = new LinkedHashSet<>(); for (var p : discovered.cells()) cells.add(new Cell(p.x(), p.z()));
        var shards = List.of(new ProcessSupport.WorkShard("native", cells, cells.size()));
        var process = ProcessSupport.fromMasked(compiled, field, "geolab:test-process", "native-test-v1", 1,
                query, observation, shards, 100000);
        check(process.basinId().equals(parent.id()) && process.ownerId().equals("geolab:test-process"), "basin and owner remain separate");
        check(process.hostFingerprint().equals(field.fingerprint()), "common host identity is not drainage identity");
        check(!process.hostFingerprint().equals(compiled.evidence().drainage().fingerprint()), "network host contract remains independent");
        check(process.network() == compiled.network(), "actual immutable network bound");
        check(process.closureStatus() == ProcessSupport.ClosureStatus.DISCRETE_EXACT, "native discovered finite D8 closure");
        check(process.checkedBoundaryColumns() == compiled.boundary().size(), "actual checked boundary evidence");
        check(process.hydrologicMask().isEmpty() && !process.authorizesWaterBudget(), "dry skeleton cannot invent hydrologic authority");
        check(process.ports().size() == 1, "one real directed outlet port retained");
        var port = process.ports().getFirst();
        check(port.inside().equals(new Cell(discovered.outlet().cell().x(), discovered.outlet().cell().z()))
                && port.outside().equals(new Cell(discovered.outlet().downstream().x(), discovered.outlet().downstream().z())),
                "actual sampled native short connection, not prescribed rectangle edge");
        for (var p : discovered.cells())
            check(process.height(field, p.x(), p.z()) == compiled.column(p.x(), p.z()).surfaceY(), "mask member uses compiled native cut");
        Cell outside = port.outside();
        check(process.height(field, outside.x(), outside.z()) == field.height(outside.x(), outside.z()), "outside port stays unchanged common host");
        check(!process.intersects(new StagedMetrePatch.Bounds(outside.x(), outside.z(), 1, 1)), "partial-overlap outside does not execute a process");
        var p = discovered.cells().getFirst();
        check(process.height(field, p.x() + .25, p.z() + .25) == field.height(p.x() + .25, p.z() + .25), "no fabricated continuous interpolation between native columns");
        rejects(() -> process.height(new NaturalTerrainField(8), p.x(), p.z()), "foreign host identity rejects even on a mask member");
        rejects(() -> process.height(new NaturalTerrainField(8), outside.x(), outside.z()), "foreign host identity rejects outside too");
        rejects(() -> ProcessSupport.fromMasked(compiled, new NaturalTerrainField(8), "owner", "algorithm", 1,
                query, observation, shards, 100000), "producer/source mismatch cannot bind");
        rejects(() -> ProcessSupport.fromMasked(compiled, field, "owner", "algorithm", 1,
                query, observation, shards, cells.size()), "complete halo validation shares a fixed bounded budget");
        var noHalo = new Support(search.minX(), search.minZ(), search.minX() + search.width() - 1,
                search.minZ() + search.depth() - 1, Scale.CATCHMENT);
        rejects(() -> ProcessSupport.fromMasked(compiled, field, "owner", "algorithm", 1,
                noHalo, observation, shards, 100000), "query must include sampled search halo, not only mask");
        var reversed = new ArrayList<Cell>(cells); java.util.Collections.reverse(reversed);
        var again = ProcessSupport.fromMasked(compiled, new NaturalTerrainField(7), "geolab:test-process", "native-test-v1", 1,
                query, observation, List.of(new ProcessSupport.WorkShard("other-shard", new LinkedHashSet<>(reversed), cells.size())), 100000);
        check(again.closureFingerprint().equals(process.closureFingerprint()) && again.ports().equals(process.ports()),
                "same host/mask replay is deterministic across visitation and shard order");
        System.out.println("PROCESS_SUPPORT_NATIVE_FIXTURE cells=" + cells.size() + " search=" + search);
    }

    /** Bounded test search near a measured native maximum, no modified/fabricated heights. */
    private static MetreCatchmentDiscovery.Discovered fixture(NaturalTerrainField field) {
        int peakX = 0, peakZ = 0; double peak = field.height(0, 0);
        for (int z = -16384; z <= 16384; z += 2048) for (int x = -16384; x <= 16384; x += 2048) {
            double height = field.height(x, z);
            if (height > peak) { peakX = x; peakZ = z; peak = height; }
        }
        for (int step = 1024; step >= 1; step /= 2) for (int moves = 0; moves < 64; moves++) {
            int nextX = peakX, nextZ = peakZ;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                int x = peakX + dx * step, z = peakZ + dz * step; double height = field.height(x, z);
                if (height > peak) { nextX = x; nextZ = z; peak = height; }
            }
            if (nextX == peakX && nextZ == peakZ) break;
            peakX = nextX; peakZ = nextZ;
        }
        var search = new MetreCatchmentDiscovery.Search(peakX - 16, peakZ - 16, 33, 33);
        return MetreCatchmentDiscovery.discoverTopographic(search,
                (x, z) -> MetreCatchmentDiscovery.Sample.dry(field.height(x, z), 0),
                new MetreCatchmentDiscovery.TopographicSettings(1225, 1000000, 2));
    }

    private static void check(boolean condition, String detail) {
        checks++; if (!condition) throw new AssertionError(detail);
    }
    private static void rejects(Runnable action, String detail) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException expected) {
            checks++; return;
        }
        throw new AssertionError("Expected rejection: " + detail);
    }
}
