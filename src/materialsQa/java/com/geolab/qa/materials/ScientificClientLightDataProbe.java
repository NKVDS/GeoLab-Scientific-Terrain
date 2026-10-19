package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.client.model.ScientificClientLightData;
import com.geolab.worldgen.height.lighting.ScientificSkyLightStorage;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;

/** Native-layer/storage differential fixture; it does not create a client world. */
public final class ScientificClientLightDataProbe {
    private static int checks;

    private ScientificClientLightDataProbe() {}

    public static void main(String[] args) throws Exception {
        run();
    }

    public static int run() throws Exception {
        checks = 0;
        verifyDecodeAndOwnership();
        for (int sectionY : new int[] {-127, 0, 255, 382}) verifyStorageLifecycle(sectionY);
        GeoLab.LOGGER.info("SCIENTIFIC_CLIENT_LIGHT_DATA_OK assertions={} full_nibbles=4096 "
                + "full_brightness_compact=true zero_expanded=true ordinary_native_clone=true "
                + "mutation_copy_isolation=true native_storage_load_unload=true "
                + "synthetic_roof_shade_packet=true listener_interception=false actual_world=false", checks);
        return checks;
    }

    private static void verifyDecodeAndOwnership() throws Exception {
        byte[] full = fullPacket();
        DataLayer compact = decode(full, true);
        DataLayer nativeLayer = decode(full, false);
        DataLayer secondCompact = decode(full, true);
        check(compact != secondCompact, "Separate packet decodes never share mutable layers");
        compare(compact, nativeLayer);
        check(backing(compact) == null && compact.isDefinitelyFilledWith(15), "Full layer stays compact");
        check(!compact.isEmpty() && !nativeLayer.isEmpty(), "Full-layer empty classification is unchanged");
        check(backing(nativeLayer) != full && Arrays.equals(backing(nativeLayer), full), "Ordinary decode retains native clone");
        DataLayer copy = compact.copy();
        DataLayer nativeCopy = nativeLayer.copy();
        full[0] = 0;
        compare(compact, nativeLayer);
        compact.set(15, 15, 15, 3);
        nativeLayer.set(15, 15, 15, 3);
        compare(compact, nativeLayer);
        check(secondCompact.get(15, 15, 15) == 15 && backing(secondCompact) == null,
                "Mutation does not touch another decoded compact layer");
        check(backing(compact) != null && backing(compact).length == 2048, "First write materializes private array");
        check(copy.get(15, 15, 15) == 15 && backing(copy) == null, "Retained compact copy is independent");
        copy.set(0, 0, 0, 7);
        nativeCopy.set(0, 0, 0, 7);
        compare(copy, nativeCopy);
        check(compact.get(0, 0, 0) == 15 && backing(copy) != backing(compact), "Copy mutation cannot touch original");
        DataLayer expandedCopy = compact.copy();
        expandedCopy.set(1, 2, 3, 1);
        check(compact.get(1, 2, 3) == 15 && backing(expandedCopy) != backing(compact), "Expanded copy remains private");

        for (int changedByte : new int[] {0, 1023, 2047}) {
            byte[] mixed = fullPacket();
            mixed[changedByte] = (byte) 0x7f;
            DataLayer decoded = decode(mixed, true);
            compare(decoded, new DataLayer(mixed.clone()));
            check(backing(decoded) != null && backing(decoded) != mixed, "Mixed payload keeps native clone");
            mixed[changedByte] = 0;
            check(backing(decoded)[changedByte] == (byte) 0x7f, "Mixed payload ownership is independent");
        }
        byte[] zeros = new byte[2048];
        DataLayer zero = decode(zeros, true);
        compare(zero, new DataLayer(zeros.clone()));
        check(backing(zero) != null && !zero.isEmpty(), "Expanded zeros preserve native isEmpty semantics");
        byte[] otherUniform = new byte[2048];
        Arrays.fill(otherUniform, (byte) 0x77);
        check(backing(decode(otherUniform, true)) != null, "Only full brightness is compacted");
        for (int invalidSize : new int[] {2047, 2049}) {
            byte[] invalid = new byte[invalidSize];
            Arrays.fill(invalid, (byte) 0xff);
            check(!ScientificClientLightData.compactFullBrightness(invalid, true), "Invalid size is passed to native validation");
            try {
                decode(invalid, true);
                throw new AssertionError("Invalid payload was accepted");
            } catch (IllegalArgumentException expected) {
                checks++;
            }
        }
    }

    private static void verifyStorageLifecycle(int sectionY) throws Exception {
        RecordingChunks actualSource = new RecordingChunks();
        RecordingChunks oracleSource = new RecordingChunks();
        Storage actual = new Storage(actualSource);
        Storage oracle = new Storage(oracleSource);
        long section = SectionPos.asLong(-2, sectionY, 3);
        long nativeSection = SectionPos.asLong(-2, 0, 3);
        DataLayer initial = decode(fullPacket(), true);
        actual.load(section, initial);
        oracle.load(nativeSection, decode(fullPacket(), false));
        compare(actual.visible(section), oracle.visible(nativeSection));
        check(backing(actual.visible(section)) == null, "Native storage publishes compact decoded layer");
        compareNotifications(actualSource, oracleSource, sectionY, "Load");

        // Native packed block Y wraps above 2047; translate only the oracle.
        TallBlockLightNodes.Node point = new TallBlockLightNodes.Node(-2 * 16 + 7, sectionY * 16 + 8, 3 * 16 + 9);
        check(point.sectionLong() == section, "Lossless mutation targets the loaded scientific section");
        check(actual.updating(section) == initial && oracle.updating(nativeSection) != null,
                "Both updating layers exist before copy-on-write");
        ((ScientificSkyLightStorage) (Object) actual).geolab$setSky(point, 4);
        oracle.set(BlockPos.asLong(point.x(), 8, point.z()), 4);
        compare(actual.updating(section), oracle.updating(nativeSection));
        check(actual.updating(section).get(7, 8, 9) == 4, "Lossless write updates the intended nibble");
        check(actual.visible(section).get(7, 8, 9) == 15, "Visible epoch stays unchanged before publication");
        actual.publish();
        oracle.publish();
        compare(actual.visible(section), oracle.visible(nativeSection));
        check(initial.get(7, 8, 9) == 15 && backing(initial) == null, "COW preserves old compact layer");
        compareNotifications(actualSource, oracleSource, sectionY, "Mutation");

        DataLayer shade = new DataLayer(fullPacket());
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = 0; y < 8; y++) {
            shade.set(x, y, z, 0);
        }
        byte[] shadePacket = shade.getData();
        actual.replace(section, decode(shadePacket, true));
        oracle.replace(nativeSection, decode(shadePacket, false));
        compare(actual.visible(section), oracle.visible(nativeSection));
        check(actual.visible(section).get(7, 0, 9) == 0 && actual.visible(section).get(7, 15, 9) == 15,
                "Mixed shade packet replaces full light at every height");
        compareNotifications(actualSource, oracleSource, sectionY, "Replacement");

        DataLayer oldShade = actual.visible(section);
        actual.unload(section);
        oracle.unload(nativeSection);
        check(actual.visible(section) == null && oracle.visible(nativeSection) == null, "Unload removes visible layer");
        compareNotifications(actualSource, oracleSource, sectionY, "Unload");
        actual.load(section, decode(fullPacket(), true));
        oracle.load(nativeSection, decode(fullPacket(), false));
        compare(actual.visible(section), oracle.visible(nativeSection));
        check(backing(actual.visible(section)) == null, "Reload retains compact full layer");
        check(oldShade.get(7, 0, 9) == 0, "Reload does not mutate retained old shade layer");
        compareNotifications(actualSource, oracleSource, sectionY, "Reload");
    }

    private static void compareNotifications(RecordingChunks actual, RecordingChunks oracle, int sectionY, String phase) {
        Set<Long> translated = new HashSet<>();
        for (long section : oracle.notifications) {
            translated.add(SectionPos.asLong(SectionPos.x(section), SectionPos.y(section) + sectionY, SectionPos.z(section)));
        }
        check(actual.notifications.equals(translated) && actual.notificationCalls == oracle.notificationCalls,
                phase + " notification positions and counts match native");
    }

    /** Mirrors native readSectionList's clone followed by the constructor wrapper. */
    private static DataLayer decode(byte[] packet, boolean scientific) {
        byte[] nativeClone = packet.clone();
        return ScientificClientLightData.compactFullBrightness(nativeClone, scientific)
                ? new DataLayer(15) : new DataLayer(nativeClone);
    }

    private static byte[] fullPacket() {
        byte[] bytes = new byte[2048];
        Arrays.fill(bytes, (byte) 0xff);
        return bytes;
    }

    private static byte[] backing(DataLayer layer) throws Exception {
        Field field = DataLayer.class.getDeclaredField("data");
        field.setAccessible(true);
        return (byte[]) field.get(layer);
    }

    private static void compare(DataLayer actual, DataLayer oracle) {
        check(actual != null && oracle != null, "Both native storage layers are present");
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
            check(actual.get(x, y, z) == oracle.get(x, y, z), "Nibble differs at " + x + "," + y + "," + z);
        }
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (!condition) throw new AssertionError(description);
    }

    private static final class Storage extends SkyLightSectionStorage {
        private Storage(LightChunkGetter source) { super(source); }
        private void load(long section, DataLayer layer) {
            super.queueSectionData(section, layer);
            super.updateSectionStatus(section, false);
            flush();
        }
        private void replace(long section, DataLayer layer) {
            super.queueSectionData(section, layer);
            flush();
        }
        private void unload(long section) {
            super.queueSectionData(section, null);
            super.updateSectionStatus(section, true);
            flush();
        }
        private void flush() { super.markNewInconsistencies(null); publish(); }
        private void publish() { super.swapSectionMap(); }
        private void set(long point, int level) { super.setStoredLevel(point, level); }
        private DataLayer visible(long section) { return visibleSectionData.getLayer(section); }
        private DataLayer updating(long section) { return updatingSectionData.getLayer(section); }
    }

    private static final class RecordingChunks implements LightChunkGetter {
        private final Set<Long> notifications = new HashSet<>();
        private int notificationCalls;
        @Override public LightChunk getChunkForLighting(int x, int z) {
            throw new AssertionError("Storage fixture must not request chunks");
        }
        @Override public BlockGetter getLevel() {
            throw new AssertionError("Storage fixture must not request a world");
        }
        @Override public void onLightUpdate(LightLayer layer, SectionPos section) {
            check(layer == LightLayer.SKY, "Only sky storage callbacks are expected");
            notificationCalls++;
            notifications.add(section.asLong());
        }
    }
}
