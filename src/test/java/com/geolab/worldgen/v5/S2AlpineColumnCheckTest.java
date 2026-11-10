package com.geolab.worldgen.v5;

public final class S2AlpineColumnCheckTest {
    private static int checks;
    public static void main(String[] args) {
        for (double rock : new double[] {-63.51, -1.5, 0, 100.49, 300})
            for (double cover : new double[] {0, .01, .51, 2.25})
                for (double water : new double[] {0, .01, .04375, .2, .35, .7}) {
                    var input = column(rock, cover, water);
                    var actual = S2AlpineColumnCheck.check(input, -64, 384);
                    require(actual.rockTop() == input.terrain().rockTop(), "rock projection parity");
                    require(actual.groundTop() == input.terrain().surfaceTop(), "cover projection parity");
                    require(actual.snowBlocks() == input.snowBlocks()
                            && actual.snowLayers() == input.snowLayers(), "snow projection parity");
                    require(actual.top() == input.topY(), "top parity");
                    require(actual.unrepresentedSnowWaterMetres() >= -1e-15
                            && actual.unrepresentedSnowWaterMetres() <= .04375 + 1e-15, "bounded water loss");
                }
        reject(column(Double.NaN, 0, 0));
        reject(column(10, Double.POSITIVE_INFINITY, 0));
        reject(column(10, -.01, 0));
        reject(column(-65, 0, 0));
        reject(column(320, 0, 0));
        reject(column(319, 0, .35));
        reject(column(1e100, 0, 0));
        var full = S2AlpineColumnCheck.check(column(318, 0, .35), -64, 384);
        require(full.top() == 319 && full.snowBlocks() == 1 && full.snowLayers() == 0,
                "highest supported full snow block");
        System.out.println("S2AlpineColumnCheckTest checks=" + checks);
    }
    private static S2AlpineSnowHistory.Column column(double rock, double cover, double water) {
        return new S2AlpineSnowHistory.Column(new S2RockfallHistory.Column(rock, cover), water);
    }
    private static void reject(S2AlpineSnowHistory.Column column) {
        try { S2AlpineColumnCheck.check(column, -64, 384); }
        catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Invalid projection accepted");
    }
    private static void require(boolean good, String reason) {
        checks++; if (!good) throw new AssertionError(reason);
    }
}
