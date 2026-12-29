package com.geolab.worldgen.height.lighting;

import java.util.HashMap;
import java.util.Random;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.DataLayer;

public final class ScientificLightPagesTest {
    private ScientificLightPagesTest() {}

    public static void main(String[] args) {
        var index = new ScientificLightPages();
        var reference = new HashMap<Long, DataLayer>();
        var random = new Random(73);
        long[] keys = new long[514 * 6];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = SectionPos.asLong(i / 514 - 2, i % 514 - 129, 2 - i / 514);
            var layer = new DataLayer(i & 15);
            check(index.put(keys[i], layer) == null, "overlapping section");
            reference.put(keys[i], layer);
        }
        check(index.pageCount() == 60, "adjacent sections must share pages including outer lighting halo");
        var first = index.copy();
        var firstValues = new HashMap<>(reference);
        for (int generation = 0; generation < 80; generation++) {
            var visible = index.copy();
            var before = new HashMap<>(reference);
            for (int i = 0; i < 250; i++) {
                long key = keys[random.nextInt(keys.length)];
                DataLayer layer = random.nextBoolean() ? new DataLayer(i & 15) : null;
                var old = layer == null ? reference.remove(key) : reference.put(key, layer);
                check(index.put(key, layer) == old, "incorrect previous layer");
            }
            for (long key : keys) {
                check(index.get(key) == reference.get(key), "writer mismatch");
                check(visible.get(key) == before.get(key), "visible epoch modified");
                check(first.get(key) == firstValues.get(key), "old reader modified");
            }
            visible.put(keys[0], new DataLayer());
            check(index.get(keys[0]) == reference.get(keys[0]), "copy writes leaked into writer");
        }
        for (long key : keys) index.put(key, null);
        check(index.pageCount() == 0, "last removal retained an empty page");
        for (long key : keys) check(first.get(key) == firstValues.get(key), "unload leaked into snapshot");
        System.out.println("V6_LIGHT_PAGES_OK epochs=80 keys=" + keys.length);
    }

    private static void check(boolean passed, String reason) {
        if (!passed) throw new AssertionError(reason);
    }
}
