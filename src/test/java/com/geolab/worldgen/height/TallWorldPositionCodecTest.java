package com.geolab.worldgen.height;

import java.util.Arrays;

public final class TallWorldPositionCodecTest {
    private static int assertions;

    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        GeoBlockKey[] samples = {
                new GeoBlockKey(0, 0, 0),
                new GeoBlockKey(0, 4096, 0),
                new GeoBlockKey(0, 6143, 0),
                new GeoBlockKey(0, -2048, 0),
                new GeoBlockKey(29_999_999, -2048, -29_999_999),
                new GeoBlockKey(-29_999_999, 6143, 29_999_999)
        };
        for (GeoBlockKey sample : samples) {
            check(TallWorldPositionCodec.decode(TallWorldPositionCodec.encode(sample)).equals(sample),
                    "full coordinate round trip " + sample);
        }
        check(!Arrays.equals(TallWorldPositionCodec.encode(samples[0]),
                        TallWorldPositionCodec.encode(samples[1])),
                "Y=0 and Y=4096 remain distinct on the wide wire");
        check(TallWorldPositionCodec.encode(samples[0]).length == TallWorldPositionCodec.BYTES,
                "wire width is fixed");

        TallWorldHandshake local = TallWorldHandshake.forSpec(spec);
        check(local.accepts(new TallWorldHandshake(TallWorldPositionCodec.VERSION, spec.fingerprint())),
                "matching recipe and protocol are accepted");
        check(!local.accepts(new TallWorldHandshake(TallWorldPositionCodec.VERSION + 1, spec.fingerprint())),
                "protocol mismatch is rejected");
        check(!local.accepts(new TallWorldHandshake(TallWorldPositionCodec.VERSION, "different")),
                "recipe mismatch is rejected");

        check(sectionY(-2048) == -128 && sectionY(6143) == 383, "section range is lossless");
        System.out.println("TALL_WORLD_POSITION_CODEC_OK assertions=" + assertions
                + " bytes=" + TallWorldPositionCodec.BYTES);
    }

    private static int sectionY(int blockY) {
        return Math.floorDiv(blockY, 16);
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
