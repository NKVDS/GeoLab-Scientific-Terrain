package com.geolab.worldgen.height;

public final class TallWorldEngineGateTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        TallWorldCapabilities pending = TallWorldCapabilities.contractOnly();
        TallWorldEngineGate.Decision pendingDecision = TallWorldEngineGate.evaluate(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, pending, false);
        check(pendingDecision.status() == TallWorldEngineGate.Status.H1B_ENGINE_ADAPTER_PENDING,
                "contract alone cannot open the engine");
        check(!pendingDecision.allowed() && pendingDecision.missingCapabilities().size() == 9,
                "all unverified consumer groups remain blocking");
        TallWorldEngineGate.Decision missingReport = TallWorldEngineGate.evaluate(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, null, false);
        check(missingReport.status() == TallWorldEngineGate.Status.H1B_ENGINE_ADAPTER_PENDING
                        && !missingReport.allowed() && missingReport.missingCapabilities().size() == 9,
                "null capability report is pending with all nine missing");
        check(TallWorldEngineGate.evaluate("minecraft:normal", spec, allEnabledForTest(), false).status()
                        == TallWorldEngineGate.Status.H1A_CONTRACT_ONLY,
                "ordinary worlds stay on old semantics");
        check(TallWorldEngineGate.evaluate(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec,
                        allEnabledForTest(), true).status()
                        == TallWorldEngineGate.Status.H1A_CONTRACT_ONLY,
                "existing worlds are not migrated");
        check(TallWorldEngineGate.evaluate(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec,
                        allEnabledForTest(), false).allowed(),
                "only a complete H1b evidence set opens the recipe");

        TallWorldWorldMetadata metadata = TallWorldWorldMetadata.from(spec);
        check(metadata.matches(spec), "metadata matches the active recipe");
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        metadata.write(new java.io.DataOutputStream(bytes));
        TallWorldWorldMetadata reread = TallWorldWorldMetadata.read(
                new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
        check(reread.equals(metadata), "metadata round trips without a legacy byte section");
        byte[] encoded = bytes.toByteArray();
        check(TallWorldWorldMetadata.decode(encoded, spec).equals(metadata),
                "framed metadata identity round trips");
        for (int length = 0; length < encoded.length; length++) {
            byte[] truncated = java.util.Arrays.copyOf(encoded, length);
            rejects(() -> TallWorldWorldMetadata.decode(truncated, spec),
                    "truncated metadata at byte " + length);
        }
        byte[] withTail = java.util.Arrays.copyOf(encoded, encoded.length + 1);
        withTail[encoded.length] = 0x55;
        rejects(() -> TallWorldWorldMetadata.decode(withTail, spec), "framed metadata rejects trailing bytes");
        java.io.DataInputStream unframed = new java.io.DataInputStream(new java.io.ByteArrayInputStream(withTail));
        check(TallWorldWorldMetadata.read(unframed).equals(metadata) && unframed.readUnsignedByte() == 0x55,
                "generic DataInput read leaves following fields available");
        rejects(() -> TallWorldWorldMetadata.decode(encode(new TallWorldWorldMetadata(
                        TallWorldWorldMetadata.FORMAT_VERSION, spec.presetId(), "different", spec.minY(), spec.height())), spec),
                "wrong recipe fingerprint is rejected");
        rejects(() -> TallWorldWorldMetadata.decode(encode(new TallWorldWorldMetadata(
                        TallWorldWorldMetadata.FORMAT_VERSION, "minecraft:normal", spec.fingerprint(),
                        spec.minY(), spec.height())), spec),
                "ordinary preset metadata is rejected");
        rejects(() -> TallWorldWorldMetadata.decode(encode(new TallWorldWorldMetadata(
                        TallWorldWorldMetadata.FORMAT_VERSION, spec.presetId(), spec.fingerprint(),
                        spec.minY() + 16, spec.height())), spec),
                "wrong minY is rejected");
        rejects(() -> TallWorldWorldMetadata.decode(encode(new TallWorldWorldMetadata(
                        TallWorldWorldMetadata.FORMAT_VERSION, spec.presetId(), spec.fingerprint(),
                        spec.minY(), spec.height() - 16)), spec),
                "wrong height is rejected");
        byte[] unknownVersion = encoded.clone();
        unknownVersion[3] = 2; // first four bytes are the metadata format version
        rejects(() -> TallWorldWorldMetadata.decode(unknownVersion, spec),
                "unknown metadata version is rejected at the read boundary");
        rejects(() -> new TallWorldWorldMetadata(2, spec.presetId(), spec.fingerprint(), spec.minY(), spec.height()),
                "unknown metadata version cannot be constructed");
        rejects(() -> new TallWorldWorldMetadata(1, spec.presetId(), spec.fingerprint(),
                        Integer.MAX_VALUE - 15, 16),
                "metadata exclusive bound overflow is rejected");
        rejects(() -> new TallWorldSpec(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        Integer.MAX_VALUE - 15, 16, 16,
                        Integer.MAX_VALUE - 15, Integer.MAX_VALUE - 15, 15),
                "recipe exclusive bound overflow is rejected");
        TallWorldSpec edge = new TallWorldSpec(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                Integer.MAX_VALUE - 31, 16, 16,
                Integer.MAX_VALUE - 31, Integer.MAX_VALUE - 31, 15);
        check(edge.maxYExclusive() == Integer.MAX_VALUE - 15 && edge.maxBlockY() == Integer.MAX_VALUE - 16,
                "near-limit but representable bounds remain valid");
        check(TallWorldSectionBounds.firstSectionY(spec) == -128
                        && TallWorldSectionBounds.lastSectionY(spec) == 383
                        && TallWorldSectionBounds.sectionCount(spec) == 512,
                "8192 blocks map to 512 section rows");
        check(TallWorldSectionBounds.containsSectionY(spec, -128)
                        && TallWorldSectionBounds.containsSectionY(spec, 383)
                        && !TallWorldSectionBounds.containsSectionY(spec, 384),
                "section boundaries are explicit");
        System.out.println("TALL_WORLD_ENGINE_GATE_OK assertions=" + assertions);
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }

    private static TallWorldCapabilities allEnabledForTest() {
        return new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);
    }

    private static byte[] encode(TallWorldWorldMetadata metadata) throws java.io.IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        metadata.write(new java.io.DataOutputStream(buffer));
        return buffer.toByteArray();
    }

    private static void rejects(CheckedAction action, String label) {
        try {
            action.run();
        } catch (java.io.IOException | IllegalArgumentException | IllegalStateException expected) {
            assertions++;
            return;
        }
        throw new AssertionError("Expected rejection: " + label);
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws java.io.IOException;
    }
}
