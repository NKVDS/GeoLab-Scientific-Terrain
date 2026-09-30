package com.geolab.worldgen.height;

/**
 * Bounded section-buffer capacity for the negotiated scientific PLAY transport.
 *
 * <p>This is the uncompressed section byte array in ClientboundLevelChunkPacketData,
 * not a whole-packet, compression, split-packet, or connection memory allowance.
 * The pinned 26.2 receiver normally caps this array at two MiB. The 512-section
 * capacity probe found a vanilla global-palette payload of 4,197,888 bytes, so
 * the scientific protocol permits at most six MiB rather than removing a bound.
 * Network callers must establish the connection-owned, protocol-checked scope;
 * loading the mod, selecting a preset, and a half-finished handshake grant none.
 *
 * <p>Source: pinned net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData
 * receive constructor in Minecraft 26.2 / NeoForge 26.2.0.76.
 */
public final class TallChunkPacketLimits {
    public static final int ORDINARY_SECTION_BUFFER_LIMIT = 2 * 1024 * 1024;
    public static final int SCIENTIFIC_SECTION_BUFFER_LIMIT = 6 * 1024 * 1024;

    private TallChunkPacketLimits() { }

    public static int sectionBufferLimit(boolean scientific) {
        return scientific ? SCIENTIFIC_SECTION_BUFFER_LIMIT : ORDINARY_SECTION_BUFFER_LIMIT;
    }

    public static int currentSectionBufferLimit() {
        return sectionBufferLimit(TallWorldTransportScope.scientific());
    }

    /** Returns the original length after validating it, without clamping or allocating. */
    public static int validateSectionBufferLength(int length) {
        return validateSectionBufferLength(length, TallWorldTransportScope.scientific());
    }

    /** Pure policy entry point for boundary tests. */
    public static int validateSectionBufferLength(int length, boolean scientific) {
        if (length < 0) {
            throw new IllegalArgumentException("Negative chunk section payload length: " + length);
        }
        if (length > sectionBufferLimit(scientific)) {
            throw new IllegalArgumentException("Chunk Packet trying to allocate too much memory on read.");
        }
        return length;
    }
}
