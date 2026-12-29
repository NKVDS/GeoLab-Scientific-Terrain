package com.geolab.worldgen.v5;

import com.geolab.GeoLab;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Play-phase packet syncing authoritative server {@link S2WorldNbt.Identity} metadata to clients
 * so {@code PlanetaryHeaderBanner} reflects real world equator offset, climate codes, and elevation bounds
 * in both singleplayer and dedicated server sessions.
 */
public record S2PlanetaryHudPayload(
        boolean active,
        int equatorZ,
        long planetWaveSeed,
        double spawnLatitudeDeg,
        String thermalCode,
        String moistureClass,
        String seasonCode,
        String landformSkeleton,
        int regionalMinY,
        int regionalMaxY,
        String modelVersion
) implements CustomPacketPayload {

    public static final Type<S2PlanetaryHudPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(GeoLab.MODID, "s2_planetary_hud"));

    public static final StreamCodec<FriendlyByteBuf, S2PlanetaryHudPayload> STREAM_CODEC =
            CustomPacketPayload.codec(S2PlanetaryHudPayload::write, S2PlanetaryHudPayload::read);

    public S2PlanetaryHudPayload {
        Objects.requireNonNull(thermalCode, "thermalCode");
        Objects.requireNonNull(moistureClass, "moistureClass");
        Objects.requireNonNull(seasonCode, "seasonCode");
        Objects.requireNonNull(landformSkeleton, "landformSkeleton");
        Objects.requireNonNull(modelVersion, "modelVersion");
    }

    public static S2PlanetaryHudPayload inactive() {
        return new S2PlanetaryHudPayload(
                false, 45_000, 0L, 45.0, "", "", "", "", 0, 0, "");
    }

    public static S2PlanetaryHudPayload fromIdentity(S2WorldNbt.Identity id) {
        Objects.requireNonNull(id, "id");
        return new S2PlanetaryHudPayload(
                true,
                id.equatorZ(),
                id.planetWaveSeed(),
                id.spawnLatitudeDeg(),
                id.climateThermalCode(),
                id.moistureClass(),
                id.seasonCode(),
                id.landformSkeleton(),
                id.regionalMinY(),
                id.regionalMaxY(),
                id.model()
        );
    }

    public static S2PlanetaryHudPayload fromV6Identity(com.geolab.worldgen.v6.core.V6WorldIdentity id) {
        Objects.requireNonNull(id, "id");
        return new S2PlanetaryHudPayload(
                true,
                id.equatorZ(),
                id.planetWaveSeed(),
                id.spawnLatitudeDeg(),
                id.climateThermalCode(),
                id.moistureClass(),
                id.seasonCode(),
                id.mountainSkeleton(),
                id.regionalMinY(),
                id.regionalMaxY(),
                id.generationIdentity()
        );
    }

    private static void write(S2PlanetaryHudPayload payload, FriendlyByteBuf out) {
        out.writeBoolean(payload.active);
        out.writeInt(payload.equatorZ);
        out.writeLong(payload.planetWaveSeed);
        out.writeDouble(payload.spawnLatitudeDeg);
        out.writeUtf(payload.thermalCode, 32);
        out.writeUtf(payload.moistureClass, 32);
        out.writeUtf(payload.seasonCode, 16);
        out.writeUtf(payload.landformSkeleton, 64);
        out.writeInt(payload.regionalMinY);
        out.writeInt(payload.regionalMaxY);
        out.writeUtf(payload.modelVersion, 128);
    }

    private static S2PlanetaryHudPayload read(FriendlyByteBuf in) {
        return new S2PlanetaryHudPayload(
                in.readBoolean(),
                in.readInt(),
                in.readLong(),
                in.readDouble(),
                in.readUtf(32),
                in.readUtf(32),
                in.readUtf(16),
                in.readUtf(64),
                in.readInt(),
                in.readInt(),
                in.readUtf(128)
        );
    }

    @Override
    public Type<S2PlanetaryHudPayload> type() {
        return TYPE;
    }
}
