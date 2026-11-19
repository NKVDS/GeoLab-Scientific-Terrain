package com.geolab.client;

import com.geolab.client.gui.PlanetaryHeaderBanner;
import com.geolab.worldgen.v5.S2PlanetaryHudPayload;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-side receiver updating {@link PlanetaryHeaderBanner} from authoritative server identity packets. */
public final class S2PlanetaryClientHudSync {
    private S2PlanetaryClientHudSync() {}

    public static void registerPayloads(RegisterClientPayloadHandlersEvent event) {
        event.register(S2PlanetaryHudPayload.TYPE, S2PlanetaryClientHudSync::handlePayload);
    }

    private static void handlePayload(S2PlanetaryHudPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> PlanetaryHeaderBanner.applySyncedIdentity(payload));
    }
}
