package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.height.lighting.ScientificSkyLightStorage;
import com.geolab.worldgen.height.lighting.TallBlockLightNodes;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.DataLayerStorageMap;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.SkyLightSectionStorage;

/** Exercises real FML-transformed sky storage, without creating or modifying a world. */
public final class VisibleSkyFastPathProbe {
    private static final int SECTION_X = -2;
    private static final int SECTION_Z = 3;
    private static final int[] EDGES = {0, 1, 7, 15};
    private static int checks;
    private static int cases;
    private static int nativeComparisons;

    private VisibleSkyFastPathProbe() {}

    public static void main(String[] args) throws Exception {
        checks = 0;
        cases = 0;
        nativeComparisons = 0;
        for (int base : new int[] {-128, 0, 256, 380}) {
            CountedStorage subject = ordinary(base);
            CountedStorage oracle = ordinary(0);
            oracle.resetReads(1);
            check(oracle.nativeUpdating(BlockPos.asLong(SECTION_X * 16, 7, SECTION_Z * 16))
                    == nibble(0, 7, 0, 6), "Updating layer divergence must be observable natively");
            oracle.resetReads(4);
            check(oracle.nativeUpdating(BlockPos.asLong(SECTION_X * 16, 79, SECTION_Z * 16))
                    == nibble(0, 0, 0, 1), "Updating top divergence must be observable natively");
            for (int x : EDGES) for (int z : EDGES) for (int localY = 0; localY < 16; localY++) {
                verify(subject, oracle, x, base * 16 + localY, z,
                        nibble(x, localY, z, 2), 1, "stored lower layer");
                verify(subject, oracle, x, (base + 3) * 16 + localY, z,
                        nibble(x, localY, z, 9), 1, "stored upper layer");
                verify(subject, oracle, x, (base + 1) * 16 + localY, z,
                        nibble(x, 0, z, 9), 3, "two-section gap uses first row");
                verify(subject, oracle, x, (base + 2) * 16 + localY, z,
                        nibble(x, 0, z, 9), 2, "one-section gap uses first row");
            }
            for (int localY : EDGES) {
                verify(subject, oracle, 15, (base + 4) * 16 + localY, 0,
                        15, 0, "exact exclusive top");
                verify(subject, oracle, 0, (base + 120) * 16 + localY, 15,
                        15, 0, "far above top");
                verify(subject, oracle, 7, (base - 2) * 16 + localY, 1,
                        nibble(7, 0, 1, 2), 3, "below lowest materialized layer");
            }
            // A neighboring column has no top entry, even though this column has data.
            verify(subject, oracle, 16, base * 16 + 7, 1, 15, 0, "absent neighboring column");
            specialMetadata(base);
        }
        GeoLab.LOGGER.info("VISIBLE_SKY_FAST_PATH_OK checks={} cases={} native_comparisons={} "
                        + "transformed_storage=true above_top_layer_reads=0 absent_column_layer_reads=0 "
                        + "visible_updating_divergence=true full_xyz=true actual_world=false",
                checks, cases, nativeComparisons);
        verifySetterGuard();
        verifyBulkFillNotifications();
        verifyWholeSourceFill();
    }

    private static void verifyBulkFillNotifications() throws Exception {
        int before = checks;
        for (int base : new int[] {-128, 256, 383}) {
            CountedStorage subject = uniform(base, 0);
            CountedStorage oracle = uniform(0, 0);
            ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) subject;
            long section = SectionPos.asLong(SECTION_X, base, SECTION_Z);
            long nativeSection = SectionPos.asLong(SECTION_X, 0, SECTION_Z);
            DataLayer original = subject.visible().getLayer(section);
            transformed.geolab$fillSkyIfEmpty(section);
            oracle.nativeBulkFill(nativeSection);
            DataLayer updated = subject.updating().getLayer(section);
            check(updated != original && subject.visible().getLayer(section) == original,
                    "Bulk fill must copy the empty updating layer and preserve shared visible snapshot");
            check(backingData(original) == null && original.isDefinitelyFilledWith(0)
                            && backingData(updated) == null && updated.isDefinitelyFilledWith(15),
                    "Bulk fill must preserve compact exact zero visible and full-sky updating layers");
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                TallBlockLightNodes.Node point = node(base, x, y, z);
                check(transformed.geolab$storedSky(point) == 15 && transformed.geolab$visibleSky(point, 6143) == 0,
                        "All 4096 bulk-filled nibbles must become 15 while visible snapshot stays zero");
            }
            compareLayers(updated, oracle.updating().getLayer(nativeSection));
            LongSet expected = translated(oracle.affected(), base);
            check(expected.size() == 27 && subject.affected().equals(expected),
                    "Bulk fill must notify native section plus all 26 neighbors");
            check(subject.changed().size() == 1 && subject.changed().contains(section)
                            && subject.notifications.isEmpty(),
                    "Bulk fill must dirty exactly its section and defer callbacks until publication");

            transformed.geolab$fillSkyIfEmpty(section);
            check(subject.updating().getLayer(section) == updated && updated.isDefinitelyFilledWith(15)
                            && subject.affected().equals(expected) && subject.notifications.isEmpty(),
                    "Repeated nonempty bulk fill must preserve full-sky layer and existing pending notifications");
            subject.writeRequests = 0;
            for (int x : new int[] {0, 7, 15}) for (int y : new int[] {0, 7, 15})
                for (int z : new int[] {0, 7, 15}) transformed.geolab$setSky(node(base, x, y, z), 15);
            check(subject.writeRequests == 0 && subject.affected().equals(expected),
                    "Equal setSky after bulk fill must neither cancel nor add the existing 27 notifications");
            check(subject.updating().getLayer(section) == updated && backingData(updated) == null,
                    "Equal setSky after bulk fill must preserve compact full-sky updating snapshot");

            subject.publish();
            oracle.publish();
            check(subject.visible().getLayer(section) == updated && subject.changed().isEmpty()
                            && subject.affected().isEmpty(),
                    "Publication must share filled snapshot and clear dirty and notification sets");
            check(subject.notifications.equals(expected) && subject.notificationCalls == 27
                            && subject.notifications.equals(translated(oracle.notifications, base)),
                    "Bulk publication must deliver exactly the native 27 sky callbacks");
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
                check(transformed.geolab$visibleSky(node(base, x, y, z), 6143) == 15,
                        "All 4096 bulk-filled visible nibbles must publish as exact 15");
            }
            check(backingData(original) == null && original.isDefinitelyFilledWith(0),
                    "Bulk publication must preserve retained compact zero snapshot");

            transformed.geolab$fillSkyIfEmpty(section);
            check(subject.changed().isEmpty() && subject.writeRequests == 0
                            && subject.affected().isEmpty() && subject.updating().getLayer(section).isDefinitelyFilledWith(15),
                    "Nonempty bulk fill after publication must not queue more notifications or change nibbles");
            subject.publish();
            check(subject.notificationCalls == 27, "Repeated nonempty publication must not repeat bulk callbacks");
            long missing = SectionPos.asLong(SECTION_X + 8, base, SECTION_Z);
            transformed.geolab$fillSkyIfEmpty(missing);
            check(!subject.updating().hasLayer(missing) && subject.changed().isEmpty() && subject.affected().isEmpty(),
                    "Missing bulk-fill layer must remain missing without dirty sections or notifications");
            subject.publish();
            check(subject.notificationCalls == 27, "Missing bulk fill must not emit callbacks");
        }
        GeoLab.LOGGER.info("SKY_BULK_FILL_NOTIFICATIONS_OK checks={} sections=3 all_4096_nibbles=true "
                        + "compact_cow=true native_neighbors=27 equal_set_preserves_notifications=true "
                        + "repeat_nonempty_callbacks=0 missing_callbacks=0 publication=true actual_world=false",
                checks - before);
    }

    private static void verifyWholeSourceFill() throws Exception {
        int before = checks;
        for (int base : new int[] {-128, 256, 383}) for (int value = 0; value < 16; value++) {
            CountedStorage subject = uniform(base, value);
            ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) subject;
            long section = SectionPos.asLong(SECTION_X, base, SECTION_Z);
            DataLayer original = subject.visible().getLayer(section);
            check(transformed.geolab$fillSkySourceSection(section), "Whole source must accept a stored section");
            DataLayer updated = subject.updating().getLayer(section);
            if (value == 15) {
                check(updated == original && subject.writeRequests == 0 && subject.changed().isEmpty()
                                && subject.affected().isEmpty(), "Full sky bulk no-op must avoid COW and callbacks");
            } else {
                check(updated != original && original.isDefinitelyFilledWith(value)
                                && subject.visible().getLayer(section) == original,
                        "Whole source must preserve original visible snapshot for all initial light values");
                check(subject.changed().size() == 1 && subject.affected().size() == 27,
                        "Whole source must mark real bulk change and neighbors");
            }
            check(updated.isDefinitelyFilledWith(15) && backingData(updated) == null,
                    "Whole source must keep compact full sky");
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
                check(updated.get(x, y, z) == 15 && original.get(x, y, z) == value,
                        "Whole source exact all-nibble snapshot values");
            subject.publish();
            int callbacks = subject.notificationCalls;
            subject.writeRequests = 0;
            check(transformed.geolab$fillSkySourceSection(section) && subject.writeRequests == 0
                            && subject.changed().isEmpty() && subject.affected().isEmpty(),
                    "Published full-sky repeat must avoid COW and dirty work");
            subject.publish();
            check(subject.notificationCalls == callbacks, "Repeated whole source must not duplicate callbacks");
            long absent = SectionPos.asLong(SECTION_X + 8, base, SECTION_Z);
            check(!transformed.geolab$fillSkySourceSection(absent) && subject.writeRequests == 0,
                    "Missing whole-source section must remain missing");
        }
        for (int base : new int[] {-128, 256, 383}) {
            CountedStorage subject = ordinary(base);
            ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) subject;
            long section = SectionPos.asLong(SECTION_X, base, SECTION_Z);
            DataLayer original = subject.visible().getLayer(section);
            check(transformed.geolab$fillSkySourceSection(section), "Mixed whole source must be accepted");
            DataLayer updated = subject.updating().getLayer(section);
            check(updated != original && updated.isDefinitelyFilledWith(15) && subject.affected().size() == 27,
                    "Mixed whole-source bulk fill must preserve COW and full notifications");
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++)
                check(updated.get(x, y, z) == 15 && original.get(x, y, z) == nibble(x, y, z, 2),
                        "Mixed original snapshot remains exact");
        }
        GeoLab.LOGGER.info("SKY_WHOLE_SOURCE_BULK_OK checks={} full_nibble_values=true mixed=true "
                        + "snapshot_cow=true compact=true equal_no_write=true missing_preserved=true actual_world=false",
                checks - before);
    }

    private static void verifySetterGuard() throws Exception {
        int before = checks;
        int unchangedWrites = 0;
        int realWrites = 0;
        for (int base : new int[] {-128, 256, 383}) {
            for (int value = 0; value < 16; value++) {
                CountedStorage storage = uniform(base, value);
                long section = SectionPos.asLong(SECTION_X, base, SECTION_Z);
                DataLayer original = storage.updating().getLayer(section);
                ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) storage;
                for (int x : new int[] {0, 7, 15}) for (int y : new int[] {0, 7, 15})
                    for (int z : new int[] {0, 7, 15}) {
                        transformed.geolab$setSky(node(base, x, y, z), value);
                        unchangedWrites++;
                    }
                assertUnchanged(storage, section, original, value);
            }
            CountedStorage absent = new CountedStorage(base);
            ((ScientificSkyLightStorage) (Object) absent).geolab$setSky(node(base, 15, 15, 15), 15);
            check(absent.writeRequests == 0, "Missing-layer write must return before copy-on-write lookup");
            check(!absent.updating().hasLayer(SectionPos.asLong(SECTION_X, base, SECTION_Z)),
                    "Missing-layer write must not materialize storage");
            check(absent.changed().isEmpty() && absent.affected().isEmpty(),
                    "Missing-layer write must not create dirty sections or notifications");

            for (int value = 0; value < 16; value++) {
                for (int[] local : new int[][] {{7, 7, 7}, {0, 7, 7}, {15, 0, 7}, {0, 0, 0}, {15, 15, 15}}) {
                    verifyChangedWrite(base, value, local[0], local[1], local[2]);
                    realWrites += 2;
                }
            }
        }
        CountedStorage fullSky = uniform(383, 15);
        long topSection = SectionPos.asLong(SECTION_X, 383, SECTION_Z);
        DataLayer compactSky = fullSky.updating().getLayer(topSection);
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
            ((ScientificSkyLightStorage) (Object) fullSky).geolab$setSky(node(383, x, y, z), 15);
            unchangedWrites++;
        }
        assertUnchanged(fullSky, topSection, compactSky, 15);
        GeoLab.LOGGER.info("SKY_SET_UNCHANGED_GUARD_OK checks={} unchanged_writes={} real_writes={} "
                        + "all_nibble_values=true compact_full_sky=true no_copy=true no_materialization=true "
                        + "native_value_notification_comparison=true snapshot_cow=true publication=true actual_world=false",
                checks - before, unchangedWrites, realWrites);
    }

    private static CountedStorage uniform(int base, int value) throws Exception {
        CountedStorage storage = new CountedStorage(base);
        configure(storage.updating(), base - 4, base + 1);
        long section = SectionPos.asLong(SECTION_X, base, SECTION_Z);
        storage.updating().setLayer(section, new DataLayer(value));
        storage.changed().add(section);
        storage.publish();
        storage.notifications.clear();
        storage.notificationCalls = 0;
        check(storage.updating().getLayer(section) == storage.visible().getLayer(section),
                "Initial native publication must share the compact layer snapshot");
        return storage;
    }

    private static void assertUnchanged(CountedStorage storage, long section, DataLayer original, int value)
            throws Exception {
        check(storage.writeRequests == 0, "Equal light value must skip getDataLayerToWrite");
        check(storage.updating().getLayer(section) == original && storage.visible().getLayer(section) == original,
                "Equal light value must preserve updating and visible layer identity");
        check(backingData(original) == null && original.isDefinitelyFilledWith(value),
                "Equal light value must preserve null backing array and exact compact default nibble");
        check(storage.changed().isEmpty() && storage.affected().isEmpty(),
                "Equal light value must not dirty a section or queue notifications");
        check(storage.notifications.isEmpty() && storage.notificationCalls == 0,
                "Equal light value must not emit callbacks");
        Object visibleBefore = storage.visible();
        storage.publish();
        check(storage.visible() == visibleBefore, "Equal light value must not force a visible-map publication");
    }

    private static void verifyChangedWrite(int base, int oldValue, int x, int y, int z) throws Exception {
        CountedStorage subject = uniform(base, oldValue);
        CountedStorage oracle = uniform(0, oldValue);
        ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) subject;
        TallBlockLightNodes.Node target = node(base, x, y, z);
        long section = target.sectionLong();
        long nativeSection = SectionPos.asLong(SECTION_X, 0, SECTION_Z);
        long nativeBlock = BlockPos.asLong(target.x(), y, target.z());
        DataLayer original = subject.visible().getLayer(section);
        int nextValue = (oldValue + 1) & 15;
        transformed.geolab$setSky(target, nextValue);
        oracle.nativeSet(nativeBlock, nextValue);
        DataLayer updated = subject.updating().getLayer(section);
        check(subject.writeRequests == 1, "Changed value must request writable layer exactly once");
        check(updated != original && subject.visible().getLayer(section) == original,
                "First real write must clone updating layer and preserve visible snapshot identity");
        check(backingData(original) == null && original.isDefinitelyFilledWith(oldValue),
                "Real write must leave visible compact backing unmaterialized");
        check(backingData(updated) != null && backingData(updated).length == 2048,
                "Real write must materialize exactly one nibble layer in the updating snapshot");
        check(transformed.geolab$visibleSky(target, 6143) == oldValue
                        && transformed.geolab$storedSky(target) == nextValue,
                "Visible value must remain old while updating value changes");
        check(subject.changed().size() == 1 && subject.changed().contains(section),
                "Real write must dirty exactly its own section");
        compareLayers(updated, oracle.updating().getLayer(nativeSection));
        LongSet expectedAffected = translated(oracle.affected(), base);
        check(subject.affected().equals(expectedAffected), "Edge notification set must match native setStoredLevel");

        subject.writeRequests = 0;
        byte[] materialized = backingData(updated);
        transformed.geolab$setSky(target, nextValue);
        check(subject.writeRequests == 0 && subject.updating().getLayer(section) == updated
                        && backingData(updated) == materialized,
                "Repeated unchanged write must preserve the existing writable layer and backing identity");
        check(subject.affected().equals(expectedAffected), "Repeated unchanged write must preserve pending notifications");
        int lastValue = (oldValue + 2) & 15;
        transformed.geolab$setSky(target, lastValue);
        oracle.nativeSet(nativeBlock, lastValue);
        check(subject.writeRequests == 1 && subject.updating().getLayer(section) == updated,
                "Second real write in a dirty batch must reuse its first copy-on-write layer");
        compareLayers(updated, oracle.updating().getLayer(nativeSection));
        check(transformed.geolab$visibleSky(target, 6143) == oldValue,
                "Second real write must also preserve the original visible snapshot");
        check(oracle.nativeVisible(nativeBlock) == oldValue && oracle.nativeUpdating(nativeBlock) == lastValue,
                "Native visible/updating reads must match pre-publication values");

        subject.publish();
        oracle.publish();
        check(subject.visible().getLayer(section) == updated && transformed.geolab$visibleSky(target, 6143) == lastValue,
                "Native swap must publish the changed sky value and share updated snapshot");
        check(subject.changed().isEmpty() && subject.affected().isEmpty(),
                "Publication must clear dirty and affected sets");
        check(subject.notifications.equals(translated(oracle.notifications, base))
                        && subject.notifications.equals(expectedAffected)
                        && subject.notificationCalls == expectedAffected.size(),
                "Published edge callbacks must match native once per affected section");
        check(oracle.nativeVisible(nativeBlock) == lastValue, "Native published value must match changed sky value");
        check(backingData(original) == null, "Publishing must not materialize retained old snapshot");
    }

    private static TallBlockLightNodes.Node node(int base, int x, int y, int z) {
        return new TallBlockLightNodes.Node(SECTION_X * 16 + x, base * 16 + y, SECTION_Z * 16 + z);
    }

    private static byte[] backingData(DataLayer layer) throws Exception {
        Field field = DataLayer.class.getDeclaredField("data");
        field.setAccessible(true);
        return (byte[]) field.get(layer);
    }

    private static LongSet translated(LongSet sections, int sectionOffset) {
        LongSet result = new LongOpenHashSet();
        for (long section : sections) result.add(SectionPos.asLong(
                SectionPos.x(section), SectionPos.y(section) + sectionOffset, SectionPos.z(section)));
        return result;
    }

    private static void compareLayers(DataLayer actual, DataLayer nativeLayer) {
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
            check(actual.get(x, y, z) == nativeLayer.get(x, y, z), "Entire updated nibble layer must match native");
        }
    }

    private static CountedStorage ordinary(int base) throws Exception {
        CountedStorage storage = new CountedStorage(base);
        configure(storage.visible(), base - 4, base + 4);
        configure(storage.updating(), base - 8, base + 8);
        put(storage.visible(), base, 2);
        put(storage.visible(), base + 3, 9);
        put(storage.updating(), base, 6);
        put(storage.updating(), base + 3, 13);
        put(storage.updating(), base + 7, 1);
        check(storage.visible() != storage.updating(), "Visible map must be a separate superclass copy");
        check((Object) storage instanceof ScientificSkyLightStorage, "FML did not transform the actual storage superclass");
        return storage;
    }

    private static void specialMetadata(int base) throws Exception {
        CountedStorage subject = new CountedStorage(base);
        CountedStorage oracle = new CountedStorage(0);
        for (CountedStorage storage : new CountedStorage[] {subject, oracle}) {
            int b = storage.baseSection;
            configure(storage.visible(), b - 4, b + 1);
            configure(storage.updating(), b - 8, b + 5);
            put(storage.visible(), b + 2, 4);
            put(storage.updating(), b + 2, 12);
        }
        verify(subject, oracle, 1, (base + 2) * 16 + 15, 7, 15, 0,
                "visible top wins over updating top and orphan layer");

        for (CountedStorage storage : new CountedStorage[] {subject, oracle}) {
            int b = storage.baseSection;
            configure(storage.visible(), b + 9, b + 9);
            put(storage.visible(), b, 3);
        }
        verify(subject, oracle, 0, base * 16, 15, 15, 0,
                "top equals lowest sentinel despite stored layer");

        for (CountedStorage storage : new CountedStorage[] {subject, oracle}) {
            int b = storage.baseSection;
            configure(storage.visible(), b - 4, null);
        }
        verify(subject, oracle, 15, base * 16 + 15, 0, 15, 0,
                "absent column despite orphan stored layer");

        subject = new CountedStorage(base);
        oracle = new CountedStorage(0);
        for (CountedStorage storage : new CountedStorage[] {subject, oracle}) {
            int b = storage.baseSection;
            configure(storage.visible(), b - 4, b + 3);
            configure(storage.updating(), b - 8, b + 5);
            // Native gap search never samples the exclusive top section.
            put(storage.visible(), b + 3, 5);
            put(storage.updating(), b + 1, 10);
        }
        verify(subject, oracle, 7, base * 16 + 15, 1, 15, 3,
                "empty gap stops before exclusive top");
    }

    private static void verify(CountedStorage subject, CountedStorage oracle, int localX,
                               int y, int localZ, int expected, int expectedReads, String label) {
        cases++;
        int x = SECTION_X * 16 + localX;
        int z = SECTION_Z * 16 + localZ;
        TallBlockLightNodes.Node node = new TallBlockLightNodes.Node(x, y, z);
        ScientificSkyLightStorage transformed = (ScientificSkyLightStorage) (Object) subject;
        // The budget fails immediately if a regression tries to scan an above-data column.
        for (int maxY : new int[] {6143, Integer.MAX_VALUE}) {
            subject.resetReads(expectedReads);
            int actual = transformed.geolab$visibleSky(node, maxY);
            check(actual == expected, label + " full XYZ y=" + y + " maxY=" + maxY
                    + " expected=" + expected + " actual=" + actual);
            check(subject.layerReads == expectedReads, label + " layer reads=" + subject.layerReads
                    + " expected=" + expectedReads);
        }
        int translatedY = y - subject.baseSection * 16;
        compareNative(oracle, x, translatedY, z, expected, expectedReads, label + " translated native");
        // Packed BlockPos is a valid direct oracle only inside its signed 12-bit Y range.
        if (y >= -2048 && y <= 2047) {
            compareNative(subject, x, y, z, expected, expectedReads, label + " direct native");
        }
    }

    private static void compareNative(CountedStorage storage, int x, int y, int z,
                                      int expected, int expectedReads, String label) {
        check(y >= -2048 && y <= 2047, "Native comparison Y must not wrap: " + y);
        storage.resetReads(expectedReads);
        int actual = storage.nativeVisible(BlockPos.asLong(x, y, z));
        nativeComparisons++;
        check(actual == expected, label + " expected=" + expected + " actual=" + actual);
        check(storage.layerReads == expectedReads, label + " native layer reads=" + storage.layerReads
                + " expected=" + expectedReads);
    }

    private static void configure(DataLayerStorageMap<?> map, int lowest, Integer top) throws Exception {
        Field lowField = map.getClass().getDeclaredField("currentLowestY");
        Field topField = map.getClass().getDeclaredField("topSections");
        lowField.setAccessible(true);
        topField.setAccessible(true);
        lowField.setInt(map, lowest);
        Long2IntOpenHashMap tops = (Long2IntOpenHashMap) topField.get(map);
        tops.clear();
        tops.defaultReturnValue(lowest);
        if (top != null) tops.put(SectionPos.getZeroNode(SECTION_X, SECTION_Z), top.intValue());
        map.clearCache();
        map.disableCache();
    }

    private static void put(DataLayerStorageMap<?> map, int sectionY, int seed) {
        DataLayer layer = new DataLayer();
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) {
            layer.set(x, y, z, nibble(x, y, z, seed));
        }
        map.setLayer(SectionPos.asLong(SECTION_X, sectionY, SECTION_Z), layer);
        map.clearCache();
    }

    private static int nibble(int x, int y, int z, int seed) {
        return (3 * x + 5 * y + 7 * z + seed) & 15;
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class CountedStorage extends SkyLightSectionStorage {
        private final int baseSection;
        private final LongSet notifications;
        private int layerReads;
        private int readBudget = Integer.MAX_VALUE;
        private int writeRequests;
        private int notificationCalls;

        private CountedStorage(int baseSection) {
            this(baseSection, new RecordingChunks());
        }

        private CountedStorage(int baseSection, RecordingChunks chunks) {
            super(chunks);
            this.baseSection = baseSection;
            this.notifications = chunks.notifications;
            chunks.owner = this;
        }

        private DataLayerStorageMap<?> visible() throws Exception {
            return mapField("visibleSectionData");
        }

        private DataLayerStorageMap<?> updating() throws Exception {
            return mapField("updatingSectionData");
        }

        private DataLayerStorageMap<?> mapField(String name) throws Exception {
            Field field = LayerLightSectionStorage.class.getDeclaredField(name);
            field.setAccessible(true);
            return (DataLayerStorageMap<?>) field.get(this);
        }

        private void resetReads(int budget) {
            layerReads = 0;
            readBudget = budget;
        }

        @Override protected DataLayer getDataLayer(SkyDataLayerStorageMap map, long sectionNode) {
            if (++layerReads > readBudget) {
                throw new AssertionError("Sky lookup exceeded layer-read budget " + readBudget
                        + " at section Y=" + SectionPos.y(sectionNode));
            }
            return super.getDataLayer(map, sectionNode);
        }

        private int nativeVisible(long packedBlock) {
            return super.getLightValue(packedBlock, false);
        }

        private int nativeUpdating(long packedBlock) {
            return super.getLightValue(packedBlock, true);
        }

        @Override protected DataLayer getDataLayerToWrite(long sectionNode) {
            writeRequests++;
            return super.getDataLayerToWrite(sectionNode);
        }

        private LongSet changed() { return changedSections; }
        private LongSet affected() { return sectionsAffectedByLightUpdates; }
        private void publish() { super.swapSectionMap(); }
        private void nativeSet(long packedBlock, int level) { super.setStoredLevel(packedBlock, level); }
        private void nativeBulkFill(long sectionNode) {
            DataLayer layer = super.getDataLayerToWrite(sectionNode);
            layer.fill(15);
            super.markSectionAndNeighborsAsAffected(sectionNode);
        }
    }

    private static final class RecordingChunks implements LightChunkGetter {
        private final LongSet notifications = new LongOpenHashSet();
        private CountedStorage owner;

        @Override public LightChunk getChunkForLighting(int x, int z) {
            throw new AssertionError("Storage-only fixture unexpectedly requested a chunk");
        }
        @Override public BlockGetter getLevel() {
            throw new AssertionError("Storage-only fixture unexpectedly requested a level");
        }
        @Override public void onLightUpdate(LightLayer layer, SectionPos section) {
            check(layer == LightLayer.SKY, "Sky storage must emit only sky callbacks");
            notifications.add(section.asLong());
            owner.notificationCalls++;
        }
    }
}
