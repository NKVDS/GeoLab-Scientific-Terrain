package com.geolab.worldgen.v5;

/** Pure contract checks for the optional playable outer-world adapter. */
public final class V5S1PlayableContinuationTest {
    public static void main(String[] args) {
        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73L));
        int extent = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int half = extent / 2;
        int checks = 0;

        var centre = V5S1PlayableContinuation.column(scene, 0, 0);
        check(centre.equals(V5S1BlockMapper.worldColumn(scene, 0, 0).orElseThrow()), "inside support remains frozen S1");
        checks++;

        for (var point : new int[][]{{half + 1, 0}, {-half - 1, 0}, {0, half + 1}, {0, -half - 1}, {4096, -4096}}) {
            var column = V5S1PlayableContinuation.column(scene, point[0], point[1]);
            check(column.highestOccupiedY() > column.bedrockTopY(), "outer column has solid support");
            check(column.surfaceY() >= com.geolab.worldgen.height.TallWorldSpec.MIN_Y
                    && column.surfaceY() <= com.geolab.worldgen.height.TallWorldSpec.MAX_BLOCK_Y,
                    "outer column height is playable");
            check(column.equals(V5S1PlayableContinuation.column(scene, point[0], point[1])), "outer column is deterministic");
            checks += 3;
        }

        var edge = V5S1BlockMapper.worldColumn(scene, half, 0).orElseThrow();
        var next = V5S1PlayableContinuation.column(scene, half + 1, 0);
        check(Math.abs(next.surfaceY() - edge.surfaceY()) < 3.0, "continuation starts without a hard cliff");
        checks++;

        check(V5S1BlockMapper.worldColumn(scene, half + 1, 0).isEmpty(), "finite mapper still rejects the outer domain");
        checks++;

        var features = java.util.EnumSet.noneOf(V5S1Part1Field.Feature.class);
        int snowColumns = 0;
        for (int z = -1400; z <= 1400; z += 50) for (int x = -1400; x <= 1400; x += 50) {
            if (Math.abs(x) <= half && Math.abs(z) <= half) continue;
            var field = V5S1Part1Field.sample(scene.request().seed(), x, z);
            features.add(field.feature());
            if (field.snowLayers() > 0) snowColumns++;
            var column = V5S1PlayableContinuation.column(scene, x, z);
            check(column.snowLayers() == field.snowLayers(), "outer snow projection follows the shared field");
            checks++;
        }
        check(features.containsAll(java.util.EnumSet.of(V5S1Part1Field.Feature.RIDGE,
                V5S1Part1Field.Feature.U_VALLEY, V5S1Part1Field.Feature.CIRQUE,
                V5S1Part1Field.Feature.TALUS)), "outer field exposes the required alpine feature families");
        check(snowColumns > 0, "outer field exposes positive high-cold snow");
        checks += 2;
        checks += verifyFullTransition(scene);
        checks += verifyBoundaryRing(scene);
        for (long seed : new long[]{0L, -918273L}) {
            var request = V5S1SceneRequest.defaultScene(seed);
            // Dry short histories isolate geometry and keep this matrix inexpensive.
            for (double datum : new double[]{800.0, 1400.0}) {
                checks += verifyFullTransition(V5S1SceneGenerator.generate(new V5S1SceneRequest(
                        seed, request.width(), request.depth(), request.cellSizeMetres(), datum,
                        0.0, 1.0, request.outletX(), request.outletZ())));
            }
        }
        System.out.println("V5_S1_PLAYABLE_CONTINUATION_OK checks=" + checks
                + " finite_support_preserved=true outer_columns_deterministic=true hard_boundary=false"
                + " alpine_feature_families=4 snow_columns=" + snowColumns
                + " scientific_inventory_excludes_outer=true");
    }

    /** Check every finite-domain edge column and its first outer neighbour. */
    private static int verifyBoundaryRing(V5S1Scene scene) {
        int extentX = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int extentZ = V5S1BlockMapper.extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        int minX = -extentX / 2, maxX = extentX + minX;
        int minZ = -extentZ / 2, maxZ = extentZ + minZ;
        int checks = 0;
        var cases = new java.util.LinkedHashMap<String, int[]>();
        for (int x = minX; x <= maxX; x++) {
            cases.put(x + ":" + minZ, new int[]{x, minZ, 0, -1});
            cases.put(x + ":" + maxZ, new int[]{x, maxZ, 0, 1});
        }
        for (int z = minZ; z <= maxZ; z++) {
            cases.put(minX + ":" + z, new int[]{minX, z, -1, 0});
            cases.put(maxX + ":" + z, new int[]{maxX, z, 1, 0});
        }
        for (var boundary : cases.values()) {
            int x = boundary[0], z = boundary[1], outwardX = boundary[2], outwardZ = boundary[3];
            var finite = V5S1BlockMapper.worldColumn(scene, x, z).orElseThrow();
            int outerX = x + outwardX, outerZ = z + outwardZ;
            var outer = V5S1PlayableContinuation.column(scene, outerX, outerZ);
            double finiteSurface = finite.surfaceY() + finite.surfaceQuantizationMetres();
            double outerSurface = outer.surfaceY() + outer.surfaceQuantizationMetres();
            check(Math.floor(finiteSurface) == finite.surfaceY(), "finite surface quantization is inconsistent");
            check(Math.floor(outerSurface) == outer.surfaceY(), "outer surface quantization is inconsistent");
            check(Math.abs(outerSurface - finiteSurface) <= 2.0,
                    "boundary ring has an artificial floating-height jump at " + x + "," + z);
            check(Math.abs(outer.surfaceY() - finite.surfaceY()) <= 2,
                    "boundary ring has an artificial integer-height jump at " + x + "," + z);
            check(V5S1BlockMapper.worldColumn(scene, outerX, outerZ).isEmpty(),
                    "finite mapper must keep the first outer neighbour void");
            checks += 5;
        }
        return checks;
    }

    private static int verifyFullTransition(V5S1Scene scene) {
        int half = V5S1BlockMapper.extentBlocks(scene.request().width(), scene.request().cellSizeMetres()) / 2;
        int checks = 0;
        double maxStep = 0.0;
        double minRelative = Double.POSITIVE_INFINITY, maxRelative = Double.NEGATIVE_INFINITY;
        for (int[] direction : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
            for (int tangent : new int[]{-half, -half / 2, 0, half / 2, half}) {
                int startX = direction[0] == 0 ? tangent : direction[0] * half;
                int startZ = direction[1] == 0 ? tangent : direction[1] * half;
                var previous = V5S1PlayableContinuation.column(scene, startX, startZ);
                for (int distance = 1; distance <= 1536; distance++) {
                    int x = startX + distance * direction[0], z = startZ + distance * direction[1];
                    var column = V5S1PlayableContinuation.column(scene, x, z);
                    double relative = column.surfaceY() - scene.request().baseElevationMetres();
                    minRelative = Math.min(minRelative, relative);
                    maxRelative = Math.max(maxRelative, relative);
                    double step = Math.abs(column.surfaceY() - previous.surfaceY())
                            / Math.hypot(direction[0], direction[1]);
                    maxStep = Math.max(maxStep, step);
                    check(relative >= -100 && relative <= 400,
                            "Full transition keeps the scene elevation datum at " + x + "," + z
                                    + ": relative_height=" + relative);
                    check(step <= 2.0, "Full transition has no artificial escarpment at " + x + "," + z
                            + ": blocks_per_metre=" + step);
                    previous = column;
                    checks += 2;
                }
            }
        }
        // The field is relief above the scene datum, including far from the seam.
        for (int[] point : new int[][]{{4096, -4096}, {-4096, 4096}, {24000, 17000}}) {
            var outer = V5S1PlayableContinuation.column(scene, point[0], point[1]);
            int expected = (int) Math.floor(scene.request().baseElevationMetres()
                    + V5S1Part1Field.sample(scene.request().seed(), point[0], point[1]).surface());
            check(outer.surfaceY() == expected, "Far terrain shares the inherited elevation datum");
            checks++;
        }
        System.out.println("V5_TRANSITION_PROFILE seed=" + scene.request().seed()
                + " datum=" + scene.request().baseElevationMetres() + " rays=40 length=1536"
                + " min_relative_y=" + minRelative + " max_relative_y=" + maxRelative
                + " max_step_per_metre=" + maxStep);
        return checks;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
