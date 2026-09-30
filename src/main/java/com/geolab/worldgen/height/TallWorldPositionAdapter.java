package com.geolab.worldgen.height;

/**
 * Boundary for block-position transport in the scientific tall-world path.
 *
 * <p>The adapter deliberately exposes a full {@link GeoBlockKey} rather than
 * a vanilla packed {@code long}. A future Minecraft integration must route
 * every high-world position consumer through this boundary; implementing this
 * interface alone does not claim that the engine has been wired.</p>
 */
public interface TallWorldPositionAdapter {
    int protocolVersion();

    int encodedBytes();

    byte[] encode(GeoBlockKey position);

    GeoBlockKey decode(byte[] encoded);

    static TallWorldPositionAdapter contract() {
        return new TallWorldPositionAdapter() {
            @Override
            public int protocolVersion() {
                return TallWorldPositionCodec.VERSION;
            }

            @Override
            public int encodedBytes() {
                return TallWorldPositionCodec.BYTES;
            }

            @Override
            public byte[] encode(GeoBlockKey position) {
                return TallWorldPositionCodec.encode(position);
            }

            @Override
            public GeoBlockKey decode(byte[] encoded) {
                return TallWorldPositionCodec.decode(encoded);
            }
        };
    }
}
