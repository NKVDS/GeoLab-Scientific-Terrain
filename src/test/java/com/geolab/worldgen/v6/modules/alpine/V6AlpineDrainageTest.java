package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.spi.LithologyProvenanceVector;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Independent physical fixtures for the bounded drainage graph. */
public final class V6AlpineDrainageTest {
    private static int checks;

    private V6AlpineDrainageTest() {}

    public static void main(String[] args) {
        verifyDescendingActualChannels();
        verifyAlluvialBranches();
        verifyCurvedDescendingBed();
        verifyWholeEdgeRejection();
        verifyNoWaterWithoutSupply();
        verifyLocalCargoAgainstIndependentContributors();
        verifyWindowAndOrderIndependence();
        verifyBoundedRetention();
        System.out.println("V6_ALPINE_DRAINAGE_OK checks=" + checks);
    }

    private static void verifyAlluvialBranches() {
        var drainage = new AlpineDrainage(73L, (x, z) -> new AlpineDrainage.TerrainPoint(
                1000 - Math.floorDiv(x, 18), 260, true, ScientificRockType.GNEISS, true));
        int branches = 0;
        for (var edge : drainage.connectionsAtWindow(100, 100)) {
            int x = Math.floorDiv(edge.sourceX() + edge.targetX(), 2);
            int z = Math.floorDiv(edge.sourceZ() + edge.targetZ(), 2);
            var main = drainage.sampleAt(x, z);
            if (main == null || main.dischargeShare() == 1) continue;
            int runs = 0;
            boolean wet = false;
            double total = 0;
            for (int dz = -10; dz <= 10; dz++) {
                var water = drainage.sampleAt(x, z + dz);
                if (water != null && !wet) {
                    runs++;
                    total += water.dischargeShare();
                    check(water.localCargo().equals(main.localCargo()), "Branches must inherit the parent cargo");
                }
                wet = water != null;
            }
            check(runs == 2 && Math.abs(total - 1) < 1e-9, "Split discharge must sum to one across a dry bar");
            check(drainage.sampleAt(edge.sourceX(), edge.sourceZ()).dischargeShare() == 1
                    && drainage.sampleAt(edge.targetX(), edge.targetZ()).dischargeShare() == 1,
                    "Discharge must reunite before exiting the parent reach");
            branches++;
        }
        check(branches > 0, "A wet, shallow alluvial corridor should branch");
        System.out.println("[V6-DRAINAGE] alluvial plane splits=" + branches);
    }

    private static void verifyDescendingActualChannels() {
        var drainage = new AlpineDrainage(73L, V6AlpineDrainageTest::inclinedPlane);
        var connections = drainage.connectionsAtWindow(100, 100);
        check(!connections.isEmpty(), "A supplied, gently descending rock plane must support carved channels");
        int maxArea = 0;
        for (var edge : connections) {
            check(edge.sourceFloorY() > edge.targetFloorY() && edge.grade() > 0.0,
                    "Every published directed edge must strictly lose gravitational potential");
            maxArea = Math.max(maxArea, edge.localContributingAreaM2());
            int steps = (int) Math.ceil(Math.hypot(edge.targetX() - edge.sourceX(), edge.targetZ() - edge.sourceZ()));
            int previous = Integer.MAX_VALUE;
            for (int step = 0; step <= steps; step++) {
                double t = (double) step / steps;
                int x = (int) Math.round(edge.sourceX() + (edge.targetX() - edge.sourceX()) * t);
                int z = (int) Math.round(edge.sourceZ() + (edge.targetZ() - edge.sourceZ()) * t);
                var channel = drainage.sampleAt(x, z);
                check(channel != null, "A proved edge must contain a connected raster channel");
                check(channel.waterY() <= previous, "The actual sampled water grade must descend");
                check(channel.waterY() == channel.floorY() + 1, "Water is shallow and rock-supported");
                int raw = inclinedPlane(x, z).bedrockY();
                check(raw - channel.floorY() >= 1 && raw - channel.floorY() <= 3,
                        "A channel must use its proved bounded incision");
                previous = channel.waterY();
            }
        }
        check(maxArea > 64 * 64, "A real directed confluence must accumulate local contribution area");
        check(drainage.evidenceAt(100, 100).boundaryOutlets() > 0,
                "The bounded graph must explicitly record open boundary ports");
    }

    private static void verifyWholeEdgeRejection() {
        var obstructed = new AlpineDrainage(73L, (x, z) -> {
            int rise = Math.floorMod(x, 64) >= 50 && Math.floorMod(x, 64) <= 59 ? 12 : 0;
            return new AlpineDrainage.TerrainPoint(inclinedPlane(x, z).bedrockY() + rise, 100.0, true,
                    ScientificRockType.GNEISS);
        });
        var evidence = obstructed.evidenceAt(100, 100);
        check(evidence.provedEdges() == 0 && evidence.rejectedEdges() > 0,
                "A real intervening ridge must reject whole edges despite lower endpoints");
        check(obstructed.sampleAt(54, 30) == null, "A rejected edge cannot leave isolated water fragments");
    }

    private static void verifyCurvedDescendingBed() {
        AlpineDrainage.TerrainSampler curved = (x, z) -> new AlpineDrainage.TerrainPoint(
                1000 - Math.floorDiv(x, 32)
                        - (int) Math.floor(12.0 * V6DeterministicHash.smoothRamp(480.0, 512.0, x)),
                100.0, true, ScientificRockType.GNEISS);
        var drainage = new AlpineDrainage(73L, curved);
        boolean curvedWitness = false;
        for (var edge : drainage.connectionsAtWindow(100, 100)) {
            if (edge.sourceX() > 512 || edge.targetX() < 480) continue;
            double length = Math.hypot(edge.targetX() - edge.sourceX(), edge.targetZ() - edge.sourceZ());
            int previous = Integer.MAX_VALUE;
            double secantDeparture = 0.0;
            for (int i = 0; i <= (int) Math.ceil(length); i++) {
                double t = i / Math.ceil(length);
                int x = (int) Math.round(edge.sourceX() + t * (edge.targetX() - edge.sourceX()));
                int z = (int) Math.round(edge.sourceZ() + t * (edge.targetZ() - edge.sourceZ()));
                var sample = drainage.sampleAt(x, z);
                check(sample != null && sample.waterY() <= previous,
                        "A curved descending bed must retain a continuous non-rising water profile");
                previous = sample.waterY();
                double secant = edge.sourceFloorY() + t * (edge.targetFloorY() - edge.sourceFloorY());
                secantDeparture = Math.max(secantDeparture, Math.abs(sample.floorY() - secant));
            }
            curvedWitness |= secantDeparture > 3.0;
        }
        check(curvedWitness, "Physically descending curved beds must not require a straight longitudinal grade");
    }

    private static void verifyNoWaterWithoutSupply() {
        for (boolean eligible : new boolean[]{false, true}) {
            var dry = new AlpineDrainage(73L, (x, z) ->
                    new AlpineDrainage.TerrainPoint(inclinedPlane(x, z).bedrockY(), eligible ? -1.0 : 100.0, eligible,
                            ScientificRockType.GNEISS));
            check(dry.connectionsAtWindow(100, 100).isEmpty(),
                    "An ineligible or negative-water-balance corridor must remain dry");
        }
    }

    private static void verifyLocalCargoAgainstIndependentContributors() {
        var drainage = new AlpineDrainage(73L, (x, z) -> new AlpineDrainage.TerrainPoint(
                inclinedPlane(x, z).bedrockY(), 100.0, true,
                x < 512 ? ScientificRockType.GNEISS : ScientificRockType.QUARTZITE));
        var ordered = new ArrayList<>(drainage.connectionsAtWindow(100, 100));
        ordered.sort(Comparator.comparingInt(AlpineDrainage.ProvedConnection::sourceFloorY).reversed());
        Map<String, HashSet<String>> contributors = new HashMap<>();
        Map<String, ScientificRockType> rocks = new HashMap<>();
        for (var edge : ordered) {
            String source = edge.sourceX() + "," + edge.sourceZ();
            String target = edge.targetX() + "," + edge.targetZ();
            contributors.computeIfAbsent(source, k -> new HashSet<>()).add(source);
            contributors.computeIfAbsent(target, k -> new HashSet<>()).add(target);
            rocks.put(source, edge.sourceX() < 512 ? ScientificRockType.GNEISS : ScientificRockType.QUARTZITE);
            rocks.put(target, edge.targetX() < 512 ? ScientificRockType.GNEISS : ScientificRockType.QUARTZITE);
        }
        boolean mixedCargo = false;
        for (var edge : ordered) {
            String source = edge.sourceX() + "," + edge.sourceZ();
            String target = edge.targetX() + "," + edge.targetZ();
            var independent = contributors.get(source);
            long gneiss = independent.stream().filter(k -> rocks.get(k) == ScientificRockType.GNEISS).count();
            double expectedGneiss = (double) gneiss / independent.size();
            check(Math.abs(edge.expectedSourceProvenance().fraction(ScientificRockType.GNEISS) - expectedGneiss) < 1.0e-12,
                    "Graph cargo must equal an independent enumeration of actual contributing rock nodes");
            check(edge.localContributingAreaM2() == independent.size() * 64 * 64,
                    "Local area must count each proved contributor exactly once");
            mixedCargo |= expectedGneiss > 0.0 && expectedGneiss < 1.0;
            check(LithologyProvenanceVector.single(ScientificRockType.BASALT)
                            .hasUnexplainedForeignLithology(edge.expectedSourceProvenance(), 0.03),
                    "A rock absent from every contributing source must remain detectable");
            if (!edge.boundaryOutlet()) contributors.get(target).addAll(independent);
        }
        check(mixedCargo, "A downstream contact crossing must carry both upstream and local rock species");
    }

    private static void verifyWindowAndOrderIndependence() {
        var first = new AlpineDrainage(73L, V6AlpineDrainageTest::inclinedPlane);
        var second = new AlpineDrainage(73L, V6AlpineDrainageTest::inclinedPlane);
        Map<String, AlpineDrainage.ChannelSample> expected = new HashMap<>();
        for (int z = -12; z <= 12; z += 3) {
            for (int x = -20; x <= 20; x += 2) expected.put(x + "," + z, first.sampleAt(x, z));
        }
        second.evidenceAt(8192, -8192);
        second.evidenceAt(-4096, 4096);
        for (int z = 12; z >= -12; z -= 3) {
            for (int x = 20; x >= -20; x -= 2) {
                check(java.util.Objects.equals(expected.get(x + "," + z), second.sampleAt(x, z)),
                        "World-window seams and query order must preserve exact channel ownership and geometry");
            }
        }
    }

    private static void verifyBoundedRetention() {
        AtomicInteger samples = new AtomicInteger();
        var drainage = new AlpineDrainage(73L, (x, z) -> {
            samples.incrementAndGet();
            return inclinedPlane(x, z);
        });
        for (int i = 0; i < 20; i++) {
            drainage.evidenceAt(i * 1024, 4000);
            check(drainage.cachedWindowCount() <= AlpineDrainage.MAX_CACHED_WINDOWS,
                    "Long-distance travel must retain at most four immutable drainage windows");
        }
        int before = samples.get();
        drainage.evidenceAt(19 * 1024, 4000);
        check(samples.get() == before, "Warm drainage windows must skip all terrain proof sampling");
        check(drainage.evidenceAt(19 * 1024, 4000).terrainSamples() < 300_000,
                "A window proof has a finite bounded terrain-sample cost");
    }

    private static AlpineDrainage.TerrainPoint inclinedPlane(int x, int z) {
        return new AlpineDrainage.TerrainPoint(1000 - Math.floorDiv(x, 8), 100.0, true, ScientificRockType.GNEISS);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
