package com.geolab.worldgen.v5;

/** C1 evidence for the V5 S2 paleo-glacier fixture before any G2/world integration. */
public final class V5S2PaleoGlacierChecks {
    private V5S2PaleoGlacierChecks() {}

    public static void requireC1(V5S2PaleoGlacierScene.Scene scene) {
        var landscape = scene.landscape();
        var glacier = scene.glacier();
        landscape.requireComplete(); glacier.requireComplete();
        if (!landscape.meshFingerprint().equals(scene.mesh().fingerprint())
                || !landscape.planFingerprint().equals(scene.landscapePlan().fingerprint())
                || !glacier.meshFingerprint().equals(scene.mesh().fingerprint())
                || !glacier.planFingerprint().equals(scene.glacierPlan().fingerprint())
                || !glacier.sourceFingerprint().equals(landscape.fingerprint()))
            fail("C1: glacier does not bind this exact V5 landscape prefix");
        if (glacier.history().size() != 2 || !glacier.history().get(0).complete() || !glacier.history().get(1).complete()
                || !glacier.history().get(0).epochId().equals("cold-accumulation")
                || !glacier.history().get(1).epochId().equals("warm-retreat"))
            fail("C1: missing cold/retreat chronology");
        double coldIce = glacier.history().get(0).after().stream().mapToDouble(n -> n.iceCubicMetres()).sum();
        if (!(coldIce > 0) || glacier.iceBalance().finalIceCubicMetres() != 0
                || glacier.solidBalance().debrisStorageCubicMetres() != 0)
            fail("C1: modern snapshot is not a fully retired glacier with a cold-ice predecessor");
        if (!(glacier.solidBalance().detachedRockCubicMetres() > 0) || !(glacier.solidBalance().depositedCubicMetres() > 0)
                || Math.abs(glacier.solidBalance().residualCubicMetres()) > 1e-6
                || Math.abs(glacier.iceBalance().residualIceCubicMetres()) > 1e-6)
            fail("C1: glacier erosion/debris ledgers do not close detached="
                    + glacier.solidBalance().detachedRockCubicMetres() + " deposited="
                    + glacier.solidBalance().depositedCubicMetres() + " residual="
                    + glacier.solidBalance().residualCubicMetres() + " iceResidual="
                    + glacier.iceBalance().residualIceCubicMetres());
        for (var node : glacier.nodes()) {
            var reconstructed = scene.reconstruction().finalField().sample(node.xMetres(), node.zMetres());
            if (Math.abs(reconstructed.bedrockYMetres() - node.bedrockYMetres()) > 1e-8
                    || Math.abs(reconstructed.bulkSedimentThicknessMetres() - node.sedimentBulkThicknessMetres()) > 1e-8)
                fail("C1: frozen G2 field differs from executed glacier geometry");
        }
    }

    private static void fail(String message) { throw new IllegalStateException(message); }
}
