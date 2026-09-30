package com.geolab.worldgen.height;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Pure-Java contract fixture; not proof of real Minecraft engine wiring. */
public final class TallWorldEngineAdapterTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        InMemoryAdapter adapter = new InMemoryAdapter(spec, TallWorldCapabilities.contractOnly());

        GeoBlockKey low = new GeoBlockKey(0, 0, 0);
        GeoBlockKey high = new GeoBlockKey(0, 4096, 0);
        adapter.put(low, new byte[] {1});
        adapter.put(high, new byte[] {2});
        check(adapter.get(low)[0] == 1 && adapter.get(high)[0] == 2,
                "Y=0 and Y=4096 remain distinct");

        for (int sectionY : new int[] {-128, 0, 383}) {
            TallWorldSectionStorageAdapter.SectionData section =
                    TallWorldSectionStorageAdapter.SectionData.of(sectionY, new byte[] {(byte) sectionY});
            TallWorldSectionStorageAdapter.SectionData decoded = adapter.sections.decode(adapter.sections.encode(section));
            check(decoded.sectionY() == sectionY && decoded.payload()[0] == (byte) sectionY,
                    "section round trip " + sectionY);
        }
        rejects(() -> adapter.sections.encode(TallWorldSectionStorageAdapter.SectionData.of(384, new byte[] {1})));
        rejects(() -> adapter.sections.encode(TallWorldSectionStorageAdapter.SectionData.of(-129, new byte[] {1})));

        check(adapter.admission(false).status() == TallWorldEngineGate.Status.H1B_ENGINE_ADAPTER_PENDING,
                "fixture does not bypass the real-engine gate");
        check(!adapter.admission(false).allowed(), "default fixture cannot open 8192");
        check(new InMemoryAdapter(spec, allEnabledForTest()).admission(false).allowed(),
                "complete fixture capabilities open the contract gate");
        check(new InMemoryAdapter(spec, allEnabledForTest()).admission(true).status()
                        == TallWorldEngineGate.Status.H1A_CONTRACT_ONLY,
                "existing worlds remain isolated");

        System.out.println("TALL_WORLD_ENGINE_ADAPTER_OK assertions=" + assertions);
    }

    private static void rejects(Runnable action) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Expected invalid section Y to be rejected");
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }

    private static TallWorldCapabilities allEnabledForTest() {
        return new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);
    }

    private static final class InMemoryAdapter implements TallWorldEngineAdapter {
        private final TallWorldSpec spec;
        private final TallWorldCapabilities capabilities;
        private final TallWorldPositionAdapter positions = TallWorldPositionAdapter.contract();
        private final InMemorySectionStorage sections;
        private final Map<GeoBlockKey, byte[]> blocks = new HashMap<>();

        private InMemoryAdapter(TallWorldSpec spec, TallWorldCapabilities capabilities) {
            this.spec = spec;
            this.capabilities = capabilities;
            this.sections = new InMemorySectionStorage(spec);
        }

        private void put(GeoBlockKey key, byte[] value) {
            if (!spec.containsBlockY(key.y())) throw new IllegalArgumentException("Y outside spec");
            blocks.put(positions.decode(positions.encode(key)), value.clone());
        }

        private byte[] get(GeoBlockKey key) {
            byte[] value = blocks.get(positions.decode(positions.encode(key)));
            if (value == null) throw new AssertionError("Missing block " + key);
            return value.clone();
        }

        @Override public TallWorldSpec spec() { return spec; }
        @Override public TallWorldCapabilities capabilities() { return capabilities; }
        @Override public TallWorldPositionAdapter positionAdapter() { return positions; }
        @Override public TallWorldSectionStorageAdapter sectionStorageAdapter() { return sections; }
        @Override public TallWorldHandshake handshake() { return TallWorldHandshake.forSpec(spec); }
    }

    private static final class InMemorySectionStorage implements TallWorldSectionStorageAdapter {
        private final TallWorldSpec spec;
        private InMemorySectionStorage(TallWorldSpec spec) { this.spec = spec; }
        @Override public TallWorldSpec spec() { return spec; }

        private byte[] encode(SectionData section) {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                write(new DataOutputStream(bytes), section);
                return bytes.toByteArray();
            } catch (IOException impossible) { throw new AssertionError(impossible); }
        }

        private SectionData decode(byte[] encoded) {
            try { return read(new DataInputStream(new ByteArrayInputStream(encoded))); }
            catch (IOException invalid) { throw new IllegalArgumentException("Invalid section fixture", invalid); }
        }

        @Override
        public void write(DataOutput output, SectionData section) throws IOException {
            requireSectionY(section.sectionY());
            output.writeInt(FORMAT_VERSION);
            output.writeInt(section.sectionY());
            TallWorldSectionStorageAdapter.writeBytes(output, section.payload());
            TallWorldSectionStorageAdapter.writeBytes(output, section.blockLight());
            TallWorldSectionStorageAdapter.writeBytes(output, section.skyLight());
        }

        @Override
        public SectionData read(DataInput input) throws IOException {
            if (input.readInt() != FORMAT_VERSION) throw new IOException("Unsupported section fixture version");
            int sectionY = input.readInt();
            requireSectionY(sectionY);
            return new SectionData(sectionY, TallWorldSectionStorageAdapter.readBytes(input), TallWorldSectionStorageAdapter.readBytes(input), TallWorldSectionStorageAdapter.readBytes(input));
        }
    }
}
