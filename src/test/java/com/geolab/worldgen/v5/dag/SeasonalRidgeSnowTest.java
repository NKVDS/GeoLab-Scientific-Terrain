package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.ops.SeasonalSnowOperator;

/** Four real seasonal epochs across a shared patch edge, with the saved v16 physics as a control. */
public final class SeasonalRidgeSnowTest {
    public static void main(String[] args) {
        GeoStateWindow old = evolve(0, false, true);
        GeoStateWindow current = evolve(0, true, true);
        GeoStateWindow east = evolve(1, true, true);
        GeoStateWindow flat = evolve(0, true, false);
        GeoStateWindow flatControl = evolve(0, false, false);
        double loss = snow(old, 104, 72) - snow(current, 104, 72);
        double gain = snow(current, 120, 72) - snow(old, 120, 72);
        if (!(loss > .01 && gain > .01 && Math.abs(loss - gain) < 1e-12))
            throw new AssertionError("Unbalanced ridge-to-lee transfer: " + loss + ", " + gain);
        double[] ledger = current.channel(FieldKey.NET_SNOW_DRIFT);
        if (Math.abs(ledger[index(current, 104, 72)] + loss) > 1e-12
                || Math.abs(ledger[index(current, 120, 72)] - gain) > 1e-12)
            throw new AssertionError("Signed wind ledger differs from the independent no-drift control");
        for (int z = 0; z <= 128; z += 4) {
            if (snow(current, 128, z) != snow(east, 128, z)
                    || ledger[index(current, 128, z)] != east.channel(FieldKey.NET_SNOW_DRIFT)[index(east, 128, z)])
                throw new AssertionError("Shared X edge differs at z=" + z);
            for (int x = 0; x <= 128; x += 4) {
                if (snow(flat, x, z) != snow(flatControl, x, z))
                    throw new AssertionError("Flat no-drift control differs");
            }
        }
        // Seed 73, default identity, physical (not prescribed) relief on negative coordinates.
        long seed = 73;
        String ridgeModel = S2MacroPatchEngine.RIDGE_VERSION;
        var newEngine = new S2MacroPatchEngine(seed,
                S2WorldNbt.prepare(seed, ridgeModel, S2WorldNbt.generationIdentity(ridgeModel)));
        String model = S2MacroPatchEngine.LEGACY_DAG_VERSION;
        var oldEngine = new S2MacroPatchEngine(seed,
                S2WorldNbt.prepare(seed, model, S2WorldNbt.generationIdentity(model)));
        assertEighths(oldEngine, -11, -117, 5);
        assertEighths(newEngine, -11, -117, 4);
        assertEighths(oldEngine, -124, -127, 7);
        assertEighths(newEngine, -124, -127, 8);
        var bounds = new S2ObservationSearch.Bounds(-512, -512, 512, 512);
        for (String key : new String[]{"lee_snow_patch", "wind_scoured_crest"}) {
            if (S2ObservationSearch.landformLabels(model).containsKey(key))
                throw new AssertionError("v16 does not contain a wind transfer ledger");
            var match = S2ObservationSearch.searchLandform(newEngine, key, 0, 0, 512, bounds, () -> false)
                    .match().orElseThrow();
            int x = match.targetX(), z = match.targetZ();
            var patch = newEngine.macroPatch(S2MacroPatchEngine.patchCoordFromBlock(x),
                    S2MacroPatchEngine.patchCoordFromBlock(z));
            double net = patch.netSnowDrift(x, z);
            var col = newEngine.projectColumn(x, z);
            int snowEighths = col.snowBlocks() * 8 + col.snowLayers();
            boolean valid = key.equals("lee_snow_patch") ? net >= .01 && snowEighths >= 2
                    : net <= -.01 && snowEighths < 8;
            if (!valid) throw new AssertionError("Unwitnessed snow target " + match);
        }
        System.out.println("S2_SEASONAL_RIDGE_SNOW_OK loss_swe_m=" + loss + " gain_swe_m=" + gain);
    }

    private static void assertEighths(S2MacroPatchEngine engine, int x, int z, int eighths) {
        var col = engine.projectColumn(x, z);
        if (col.snowBlocks() * 8 + col.snowLayers() != eighths)
            throw new AssertionError("Unexpected snow projection at " + x + "," + z);
    }

    private static GeoStateWindow evolve(int px, boolean drift, boolean crest) {
        long seed = 73;
        String model = drift ? S2MacroPatchEngine.VERSION : S2MacroPatchEngine.LEGACY_DAG_VERSION;
        var identity = S2WorldNbt.prepare(seed, model, S2WorldNbt.generationIdentity(model));
        var op = new SeasonalSnowOperator(drift);
        var win = new GeoStateWindow(px, 0, op.causalHaloRings4m());
        double[] bed = win.channel(FieldKey.Z_BEDROCK);
        for (int z = 0; z < win.side(); z++) for (int x = 0; x < win.side(); x++) {
            // A four-metre crest on a cold plateau; its 14-degree flanks retain snow under gravity.
            double rise = Math.max(0, 4 - .25 * Math.abs(win.worldMetreX(x) - 104));
            bed[win.index(x, z)] = 3500 + (crest ? rise : 0);
        }
        op.apply(win, new GeoOperator.Context(seed, identity, () -> false));
        return win;
    }

    private static double snow(GeoStateWindow win, int x, int z) {
        return win.channel(FieldKey.W_SNOW)[index(win, x, z)];
    }

    private static int index(GeoStateWindow win, int x, int z) {
        return win.index(x / 4 - win.windowMinGridX(), z / 4 - win.windowMinGridZ());
    }
}
