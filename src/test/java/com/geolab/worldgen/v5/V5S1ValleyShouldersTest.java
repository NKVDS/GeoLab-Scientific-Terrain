package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;

/** Opt-in rejected S14 experiment; morphology assertions intentionally remain strict. */
public final class V5S1ValleyShouldersTest {
    private static int checks;

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73L);
        String model = V5S1SceneGenerator.VALLEY_SHOULDERS_MODEL_VERSION;
        check(model.equals("v5-s1-inherited-open-hollow-asymmetric-valley-shoulders-history-v25"),
                "v25 identity");
        check(!V5S1SceneGenerator.isSupportedModel(model), "v25 is not a production model");

        Mesh v24 = V5S1SceneGenerator.initialMeshForModel(V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION, request);
        Mesh v25 = V5S1SceneGenerator.initialMeshForModel(model, request);
        check(v25.context().parentId().equals(model), "mesh context records v25 identity");
        check(v24.edges().equals(v25.edges()) && v24.routingOnlyEdges().equals(v25.routingOnlyEdges()),
                "v25 preserves the v24 routing graph");
        check(v24.boundaryNodeIds().equals(v25.boundaryNodeIds()), "v25 preserves boundary node IDs");

        int changed = 0;
        double maxLowering = 0;
        for (Node before : v24.nodes()) {
            Node after = node(v25, before.id());
            check(before.parameters().equals(after.parameters()), "v25 preserves physical parameters");
            check(before.areaSquareMetres() == after.areaSquareMetres(), "v25 preserves control-volume areas");
            double delta = before.bedrockYMetres() - after.bedrockYMetres();
            check(delta >= -1e-12, "v25 never raises initial bedrock");
            if (delta > 1e-9) {
                changed++;
                maxLowering = Math.max(maxLowering, delta);
            }
            boolean boundary = before.xMetres() == 0 || before.zMetres() == 0
                    || before.xMetres() == (request.width() - 1) * request.cellSizeMetres()
                    || before.zMetres() == (request.depth() - 1) * request.cellSizeMetres();
            if (boundary) check(delta == 0, "all four boundary elevations remain exact");
        }
        check(changed > 0, "v25 has a nonzero shoulder support");
        check(maxLowering >= .05, "v25 retains a meaningful physical amplitude");

        int side = V5S1InheritedValleyShoulders.side(request);
        int featureX = (int) Math.rint((request.width() - 1) * .50);
        int trunk = (int) Math.rint(V5S1InheritedTributaries.centralTrunkCentreZ(request, featureX, true));
        int[] profileZ = outwardProfile(request, trunk, side);
        double[] beforeProfile = profile(v24, profileZ, featureX);
        double[] afterProfile = profile(v25, profileZ, featureX);
        dumpProfile("INITIAL", profileZ, beforeProfile, afterProfile);
        int witness = slopeBreak(beforeProfile, afterProfile, profileZ, trunk,
                V5S1InheritedValleyShoulders.innerWallDistanceCells(),
                V5S1InheritedValleyShoulders.outerWallDistanceCells());
        check(witness >= 1, "actual initial transverse profile contains a slope-break witness");
        check(noNewLateralTrough(beforeProfile, afterProfile, profileZ, trunk,
                        V5S1InheritedValleyShoulders.innerWallDistanceCells(),
                        V5S1InheritedValleyShoulders.outerWallDistanceCells()),
                "v25 adds no lateral trough on the supported flank");

        int gapX = (int) Math.rint((request.width() - 1)
                * (0.5 * (0.55 + 0.68)));
        check(gapX != featureX, "gap station differs from feature station");
        for (int z = 0; z < request.depth(); z++)
            check(node(v24, V5S1SceneGenerator.nodeId(gapX, z)).bedrockYMetres()
                            == node(v25, V5S1SceneGenerator.nodeId(gapX, z)).bedrockYMetres(),
                    "interrupted gap is unchanged");
        int oppositeZ = trunk - side * Math.max(2, (int) Math.rint((request.depth() - 1) * .27));
        check(oppositeZ > 0 && oppositeZ < request.depth() - 1, "opposite flank is interior");
        check(node(v24, V5S1SceneGenerator.nodeId(featureX, oppositeZ)).bedrockYMetres()
                        == node(v25, V5S1SceneGenerator.nodeId(featureX, oppositeZ)).bedrockYMetres(),
                "opposite flank remains the matched control");

        var baselineScene = V5S1SceneGenerator.generateModel(
                V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION, request);
        var scene = V5S1SceneGenerator.generateValleyShoulders(request);
        double[] finalBefore = profile(baselineScene, profileZ, featureX);
        double[] finalAfter = profile(scene, profileZ, featureX);
        dumpProfile("FINAL", profileZ, finalBefore, finalAfter);
        check(noNewLateralTrough(finalBefore, finalAfter, profileZ, trunk,
                        V5S1InheritedValleyShoulders.innerWallDistanceCells(),
                        V5S1InheritedValleyShoulders.outerWallDistanceCells()),
                "final frozen field adds no lateral trough");
        int finalWitness = slopeBreak(finalBefore, finalAfter, profileZ, trunk,
                V5S1InheritedValleyShoulders.innerWallDistanceCells(),
                V5S1InheritedValleyShoulders.outerWallDistanceCells());
        check(finalWitness >= 1, "final frozen field retains a finite shoulder slope break");
        int mappedDelta = 0;
        double continuousDelta = 0;
        for (int i = Math.max(0, finalWitness - 1); i <= Math.min(profileZ.length - 1, finalWitness + 2); i++) {
            int z = profileZ[i];
            var before = V5S1BlockMapper.column(baselineScene, featureX * (int) request.cellSizeMetres(),
                    z * (int) request.cellSizeMetres());
            var after = V5S1BlockMapper.column(scene, featureX * (int) request.cellSizeMetres(),
                    z * (int) request.cellSizeMetres());
            mappedDelta = Math.max(mappedDelta, before.surfaceY() - after.surfaceY());
            double beforeSurface = baselineScene.reconstruction().finalField().sample(
                    featureX * request.cellSizeMetres(), z * request.cellSizeMetres()).surfaceYMetres();
            double afterSurface = scene.reconstruction().finalField().sample(
                    featureX * request.cellSizeMetres(), z * request.cellSizeMetres()).surfaceYMetres();
            continuousDelta = Math.max(continuousDelta, beforeSurface - afterSurface);
        }
        check(mappedDelta >= 1, "final shoulder maps to at least one block in the profile section");
        check(continuousDelta >= .5, "mapped shoulder is backed by continuous surface lowering");
        check(scene.history().context().parentId().equals(model), "history records v25 identity");
        check(scene.history().waterBalance().retainedRunoffCubicMetres() == 0,
                "v25 retains no runoff");
        check(scene.history().waterBalance().outletExportCubicMetres() > 0,
                "v25 exports runoff at the admitted outlet");
        check(Math.abs(scene.history().waterBalance().residualCubicMetres()) < 1e-6,
                "v25 water balance closes");
        check(Math.abs(scene.history().solidBalance().residualCubicMetres()) < 1e-6,
                "v25 material balance closes");
        try {
            check(V5S1Archive.read(V5S1Archive.write(scene)).fingerprint().equals(scene.fingerprint()),
                    "v25 archive round-trip preserves fingerprint");
        } catch (java.io.IOException invalid) {
            throw new AssertionError("v25 archive round-trip failed", invalid);
        }
        for (long seed : new long[]{0, 1, 2, 99}) {
            var seeded = V5S1SceneRequest.defaultScene(seed);
            Mesh seededMesh = V5S1SceneGenerator.initialMeshForModel(model, seeded);
            check(V5S1InheritedTributaries.referenceCatchmentArea(seededMesh).size()
                            == seededMesh.nodes().size(),
                    "seed " + seed + " routes every node to the outlet");
        }
        var small = new V5S1SceneRequest(73L, 9, 9, 16, 1000, .8, 1000, 8, 4);
        check(!V5S1InheritedValleyShoulders.supports(small), "small scene is honestly unsupported");
        try {
            V5S1SceneGenerator.initialMeshForModel(model, small);
            throw new AssertionError("small v25 scene unexpectedly accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        System.out.println("V5_S1_VALLEY_SHOULDERS_OK checks=" + checks + " side=" + side
                + " feature_station_x=" + featureX + " max_lowering_m=" + maxLowering
                + " profile_trunk_z=" + trunk + " profile_witness_z=" + profileZ[witness]
                + " profile_witness_interval=" + witness + " final_witness_interval=" + finalWitness
                + " mapped_delta_blocks=" + mappedDelta + " continuous_delta_m=" + continuousDelta
                + " gap_x=" + gapX + " opposite_z=" + oppositeZ);
    }

    private static int slopeBreak(double[] before, double[] after, int[] z, int trunk,
                                  double innerDistance, double outerDistance) {
        for (int i = 1; i < after.length - 2; i++) {
            double distance = Math.abs((z[i] + z[i + 1]) / 2.0 - trunk);
            if (distance < innerDistance || distance > outerDistance) continue;
            double previous = after[i] - after[i - 1];
            double middle = after[i + 1] - after[i];
            double next = after[i + 2] - after[i + 1];
            double baseline = before[i + 1] - before[i];
            if (previous > middle + .01 && next > middle + .01
                    && middle > .01 && baseline - middle > .01
                    && after[i + 2] > after[i + 1]) return i;
        }
        return -1;
    }

    private static boolean noNewLateralTrough(double[] before, double[] after, int[] z, int trunk,
                                              double innerDistance, double outerDistance) {
        for (int i = 1; i < after.length; i++) {
            double d0 = Math.abs(z[i - 1] - trunk), d1 = Math.abs(z[i] - trunk);
            if (Math.max(d0, d1) < innerDistance || Math.min(d0, d1) > outerDistance) continue;
            double baseSlope = before[i] - before[i - 1];
            double modifiedSlope = after[i] - after[i - 1];
            if (baseSlope <= .01 || modifiedSlope <= .01) return false;
        }
        return true;
    }

    private static int[] outwardProfile(V5S1SceneRequest request, int trunk, int side) {
        int[] result = new int[side > 0 ? request.depth() - trunk : trunk + 1];
        for (int i = 0; i < result.length; i++) result[i] = trunk + side * i;
        return result;
    }

    private static double[] profile(Mesh mesh, int[] z, int x) {
        double[] result = new double[z.length];
        for (int i = 0; i < z.length; i++) result[i] = node(mesh,
                V5S1SceneGenerator.nodeId(x, z[i])).surfaceYMetres();
        return result;
    }

    private static double[] profile(V5S1Scene scene, int[] z, int x) {
        double[] result = new double[z.length];
        for (int i = 0; i < z.length; i++)
            result[i] = scene.reconstruction().finalField().sample(
                    x * scene.request().cellSizeMetres(), z[i] * scene.request().cellSizeMetres())
                    .surfaceYMetres();
        return result;
    }

    private static void dumpProfile(String phase, int[] z, double[] before, double[] after) {
        StringBuilder nodes = new StringBuilder();
        for (int i = 0; i < z.length; i++) {
            if (i > 0) nodes.append(';');
            nodes.append(z[i]).append(':').append(before[i]).append('/').append(after[i]);
        }
        StringBuilder half = new StringBuilder();
        for (int i = 0; i + 1 < z.length; i++) {
            if (i > 0) half.append(';');
            half.append(z[i]).append('.').append(z[i + 1]).append(':')
                    .append((before[i] + before[i + 1]) * .5).append('/')
                    .append((after[i] + after[i + 1]) * .5);
        }
        System.out.println("V5_S1_VALLEY_SHOULDERS_PROFILE_" + phase + " nodes=" + nodes);
        System.out.println("V5_S1_VALLEY_SHOULDERS_PROFILE_" + phase + " half_pl=" + half);
    }

    private static Node node(Mesh mesh, String id) {
        return mesh.nodes().stream().filter(value -> value.id().equals(id)).findFirst().orElseThrow();
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
