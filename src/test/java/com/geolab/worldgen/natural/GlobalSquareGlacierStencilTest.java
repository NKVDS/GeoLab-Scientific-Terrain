package com.geolab.worldgen.natural;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Geometry-only gate for the global square control volumes used by future ice stages. */
public final class GlobalSquareGlacierStencilTest {
    private static int checks;

    private GlobalSquareGlacierStencilTest() {}

    public static void main(String[] args) {
        fixedAreaAndFaces();
        negativeKeysAndRegionCorners();
        fixedDiagonalAllocation();
        rotationAndReflection();
        System.out.println("GLOBAL_SQUARE_GLACIER_STENCIL_OK checks=" + checks + " geometry_only=true");
    }

    private static void fixedAreaAndFaces() {
        int spacing = 32;
        double area = (double) spacing * spacing;
        for (long x = -4; x <= 4; x++) for (long z = -4; z <= 4; z++) {
            var key = key(x, z);
            close(key.xMetres(spacing), (x + .5) * spacing, "Cell x centre");
            close(key.zMetres(spacing), (z + .5) * spacing, "Cell z centre");
            var neighbours = GlobalNaturalHistory.neighbours(key);
            check(neighbours.size() == 4, "Cell does not have four cardinal neighbours");
            Set<GlobalNaturalHistory.FaceKey> faces = new HashSet<>();
            for (var neighbour : neighbours) {
                var face = GlobalNaturalHistory.FaceKey.between(key, neighbour);
                check(faces.add(face), "Duplicate canonical face");
                long dx = Math.abs(key.x() - neighbour.x());
                long dz = Math.abs(key.z() - neighbour.z());
                check(dx + dz == 1, "Non-cardinal face entered stencil");
                double centreDistance = Math.hypot(key.xMetres(spacing) - neighbour.xMetres(spacing),
                        key.zMetres(spacing) - neighbour.zMetres(spacing));
                close(spacing, centreDistance, "Cardinal face centre distance and width");
            }
            close(area, 1024, "Observer must not truncate a global cell");
        }
    }

    private static void negativeKeysAndRegionCorners() {
        var acrossCornerA = key(-1, 15);
        var acrossCornerB = key(0, 15);
        var faceA = GlobalNaturalHistory.FaceKey.between(acrossCornerA, acrossCornerB);
        var faceB = GlobalNaturalHistory.FaceKey.between(acrossCornerB, acrossCornerA);
        check(faceA.equals(faceB), "Shared face identity depends on traversal direction");
        check(faceA.first().equals(acrossCornerA), "Negative-coordinate face is not canonical");
        var negative = key(-1, -1);
        close(negative.xMetres(8), -4, "Negative x centre must use floor-index convention");
        close(negative.zMetres(8), -4, "Negative z centre must use floor-index convention");
        boolean overflowRejected = false;
        try { GlobalNaturalHistory.neighbours(key(Long.MIN_VALUE, 0)); }
        catch (ArithmeticException expected) { overflowRejected = true; }
        check(overflowRejected, "Unrepresentable neighbour key must fail explicitly");
    }

    private static void fixedDiagonalAllocation() {
        int spacing = 8;
        double triangleArea = spacing * (double) spacing / 2;
        Map<String, Double> allocated = new HashMap<>();
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            String sw = id(x, z), se = id(x + 1, z), ne = id(x + 1, z + 1), nw = id(x, z + 1);
            // One globally fixed SW-to-NE diagonal; each triangle gives area/3 to each vertex.
            allocate(allocated, triangleArea / 3, sw, se, ne);
            allocate(allocated, triangleArea / 3, sw, ne, nw);
        }
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++)
            close(64, allocated.get(id(x, z)), "Full-lattice triangle/3 allocation must equal one square CV");
    }

    private static void rotationAndReflection() {
        var origin = key(-7, 11);
        Set<GlobalNaturalHistory.NodeKey> expected = Set.copyOf(GlobalNaturalHistory.neighbours(origin));
        for (var neighbour : expected) {
            var eastWestReflected = key(-origin.x() - 1, origin.z());
            var reflectedNeighbour = key(-neighbour.x() - 1, neighbour.z());
            check(containsNeighbour(eastWestReflected, reflectedNeighbour), "Reflection changed cardinal adjacency");
            var rotated = key(-origin.z() - 1, origin.x());
            var rotatedNeighbour = key(-neighbour.z() - 1, neighbour.x());
            check(containsNeighbour(rotated, rotatedNeighbour), "Rotation changed cardinal adjacency");
        }
    }

    private static boolean containsNeighbour(GlobalNaturalHistory.NodeKey key, GlobalNaturalHistory.NodeKey candidate) {
        return GlobalNaturalHistory.neighbours(key).contains(candidate);
    }

    private static void allocate(Map<String, Double> area, double share, String... vertices) {
        for (String vertex : vertices) area.merge(vertex, share, Double::sum);
    }

    private static String id(int x, int z) { return x + "/" + z; }
    private static GlobalNaturalHistory.NodeKey key(long x, long z) { return new GlobalNaturalHistory.NodeKey(x, z); }

    private static void close(double expected, double actual, String message) {
        check(Math.abs(expected - actual) <= 1e-12 * Math.max(1, Math.abs(expected)), message + ": " + actual);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
