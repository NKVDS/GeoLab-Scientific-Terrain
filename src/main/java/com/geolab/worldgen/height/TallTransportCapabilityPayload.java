package com.geolab.worldgen.height;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Configuration-phase offer/ack for the scientific transport contract. */
public record TallTransportCapabilityPayload(TallWorldHandshake handshake, boolean acknowledgement)
        implements CustomPacketPayload {
    public static final Type<TallTransportCapabilityPayload> TYPE =
            new CustomPacketPayload.Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(
                    "geolab", "tall_transport_capability"));
    public static final StreamCodec<FriendlyByteBuf, TallTransportCapabilityPayload> STREAM_CODEC =
            CustomPacketPayload.codec(TallTransportCapabilityPayload::write, TallTransportCapabilityPayload::read);

    private static void write(TallTransportCapabilityPayload payload, FriendlyByteBuf output) {
        TallWorldTransportHandshakeCodec.encode(output, payload.handshake());
        output.writeBoolean(payload.acknowledgement());
    }

    private static TallTransportCapabilityPayload read(FriendlyByteBuf input) {
        return new TallTransportCapabilityPayload(TallWorldTransportHandshakeCodec.decode(input), input.readBoolean());
    }

    @Override
    public Type<TallTransportCapabilityPayload> type() { return TYPE; }
}
