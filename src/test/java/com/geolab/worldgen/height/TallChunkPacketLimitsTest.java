package com.geolab.worldgen.height;

/** Pure policy/scope checks; does not claim constructor Mixin or packet-path coverage. */
public final class TallChunkPacketLimitsTest {
    private static int assertions;

    public static void main(String[] args) throws InterruptedException {
        check(TallChunkPacketLimits.ORDINARY_SECTION_BUFFER_LIMIT == 2_097_152, "pinned ordinary bound");
        check(TallChunkPacketLimits.SCIENTIFIC_SECTION_BUFFER_LIMIT == 6_291_456, "finite scientific bound");
        check(TallChunkPacketLimits.currentSectionBufferLimit() == 2_097_152, "default is ordinary");
        for (boolean scientific : new boolean[] {false, true}) {
            int limit = TallChunkPacketLimits.sectionBufferLimit(scientific);
            for (int valid : new int[] {0, 1, limit - 1, limit}) {
                check(TallChunkPacketLimits.validateSectionBufferLength(valid, scientific) == valid,
                        "valid length remains exact scientific=" + scientific + " length=" + valid);
            }
            for (int invalid : new int[] {Integer.MIN_VALUE, -1, limit + 1, Integer.MAX_VALUE}) {
                rejects(() -> TallChunkPacketLimits.validateSectionBufferLength(invalid, scientific),
                        "invalid length scientific=" + scientific + " length=" + invalid);
            }
        }
        rejects(() -> TallChunkPacketLimits.validateSectionBufferLength(2_168_320), "unscoped eight-bit payload");
        try (var ignored = TallWorldTransportScope.enterScientific()) {
            check(TallChunkPacketLimits.currentSectionBufferLimit() == 6_291_456, "scientific bound selected");
            check(TallChunkPacketLimits.validateSectionBufferLength(2_168_320) == 2_168_320,
                    "measured eight-bit palette payload fits");
            check(TallChunkPacketLimits.validateSectionBufferLength(4_197_888) == 4_197_888,
                    "measured global palette payload fits");
            rejects(() -> TallChunkPacketLimits.validateSectionBufferLength(6_291_457), "scientific cap stays finite");
            try (var ordinary = TallWorldTransportScope.enterOrdinary()) {
                check(TallChunkPacketLimits.currentSectionBufferLimit() == 2_097_152, "nested ordinary masks science");
                rejects(() -> TallChunkPacketLimits.validateSectionBufferLength(2_168_320), "nested ordinary rejects");
            }
            check(TallChunkPacketLimits.currentSectionBufferLimit() == 6_291_456, "nested scope restores science");
            int[] otherThreadLimit = {0};
            Thread other = new Thread(() -> otherThreadLimit[0] = TallChunkPacketLimits.currentSectionBufferLimit());
            other.start();
            other.join();
            check(otherThreadLimit[0] == 2_097_152, "scientific bound is not inherited by unrelated thread");
        }
        check(TallChunkPacketLimits.currentSectionBufferLimit() == 2_097_152, "scope cleanup restores ordinary");
        System.out.println("TALL_CHUNK_PACKET_LIMITS_OK assertions=" + assertions);
    }

    private static void rejects(Runnable action, String label) {
        try {
            action.run();
            throw new AssertionError("Accepted " + label);
        } catch (IllegalArgumentException expected) {
            assertions++;
        }
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
