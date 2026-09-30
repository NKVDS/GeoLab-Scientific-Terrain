package com.geolab.worldgen.height;

import net.minecraft.network.FriendlyByteBuf;

/** Wire codec for the pre-world scientific transport capability claim. */
public final class TallWorldTransportHandshakeCodec {
    private static final int MAX_FINGERPRINT_LENGTH = 256;

    private TallWorldTransportHandshakeCodec() {}

    public static void encode(FriendlyByteBuf output, TallWorldHandshake handshake) {
        if (output == null || handshake == null) throw new NullPointerException();
        output.writeVarInt(handshake.protocolVersion());
        output.writeUtf(handshake.recipeFingerprint(), MAX_FINGERPRINT_LENGTH);
    }

    public static TallWorldHandshake decode(FriendlyByteBuf input) {
        if (input == null) throw new NullPointerException("input");
        int version = input.readVarInt();
        String fingerprint = input.readUtf(MAX_FINGERPRINT_LENGTH);
        return new TallWorldHandshake(version, fingerprint);
    }
}
