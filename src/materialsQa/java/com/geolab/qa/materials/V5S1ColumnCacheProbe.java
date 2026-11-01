package com.geolab.qa.materials;

import com.geolab.worldgen.v5.V5S1BlockColumn;
import com.geolab.worldgen.v5.V5S1PlayableChunkGenerator;
import com.geolab.worldgen.v5.V5S1PlayableContinuation;
import com.geolab.worldgen.v5.V5S1Scene;
import java.lang.ref.WeakReference;

/** Deterministic cache ownership/invalidation controls; no GC timing or heap claim. */
public final class V5S1ColumnCacheProbe {
    private int assertions;

    private V5S1ColumnCacheProbe() {}

    public static int run(V5S1PlayableChunkGenerator generator) {
        var probe = new V5S1ColumnCacheProbe();
        probe.verify(generator);
        return probe.assertions;
    }

    private void verify(V5S1PlayableChunkGenerator generator) {
        var original = generator.requireScene();
        try {
            var cacheField = V5S1PlayableChunkGenerator.class.getDeclaredField("columnCache");
            cacheField.setAccessible(true);
            var local = (ThreadLocal<?>) cacheField.get(generator);
            var cache = local.get();
            var cacheClass = cache.getClass();
            var get = cacheClass.getDeclaredMethod("get", V5S1Scene.class, int.class, int.class);
            get.setAccessible(true);
            var owner = cacheClass.getDeclaredField("scene");
            owner.setAccessible(true);
            var columnsField = cacheClass.getDeclaredField("columns");
            columnsField.setAccessible(true);
            var presentField = cacheClass.getDeclaredField("present");
            presentField.setAccessible(true);
            var columns = (V5S1BlockColumn[]) columnsField.get(cache);
            var present = (boolean[]) presentField.get(cache);
            check(columns.length == 256 && present.length == 256, "cache retains exactly one chunk's slots");
            try {
                generator.column(-1, -1).orElseThrow();
                var reference = (WeakReference<?>) owner.get(cache);
                check(reference.get() == original, "cache weak owner matches the generator's actual scene");
                for (int[] point : new int[][]{{-1, -1}, {-16, -16}, {-17, -16},
                        {0, 0}, {15, 15}, {16, 16}, {512, -513}}) {
                    int x = point[0], z = point[1];
                    var column = generator.column(x, z).orElseThrow();
                    check(column.equals(V5S1PlayableContinuation.column(original, x, z)),
                            "cache matches direct continuation across chunks and negative coordinates");
                    check(column == generator.column(x, z).orElseThrow(), "same-scene column is a cache hit");
                    check(owner.get(cache) == reference, "moving chunks does not allocate a new scene reference");
                    check(columnsField.get(cache) == columns && presentField.get(cache) == present,
                            "chunk movement does not grow the retained working set");
                }

                int x = 512, z = -513;
                var beforeSwitch = generator.column(x, z).orElseThrow();
                var equivalent = new V5S1Scene(original.request(), original.columns(), original.history(),
                        original.reconstruction(), original.snow());
                check(equivalent != original && equivalent.fingerprint().equals(original.fingerprint()),
                        "scene identity control shares the exact frozen physical inputs");
                var switched = (V5S1BlockColumn) get.invoke(cache, equivalent, x, z);
                check(switched.equals(beforeSwitch) && switched != beforeSwitch,
                        "equivalent but distinct scene identity invalidates cached columns");
                var switchedReference = (WeakReference<?>) owner.get(cache);
                check(switchedReference != reference && switchedReference.get() == equivalent,
                        "scene switch replaces only the weak owner reference");
                check(get.invoke(cache, equivalent, x, z) == switched, "new scene has stable cache hits");

                // Explicit clearing models reference loss without depending on nondeterministic GC.
                switchedReference.clear();
                var rebuilt = (V5S1BlockColumn) get.invoke(cache, equivalent, x, z);
                check(rebuilt.equals(switched) && rebuilt != switched,
                        "cleared weak owner reconstructs the same physical column");
                var rebuiltReference = (WeakReference<?>) owner.get(cache);
                check(rebuiltReference != switchedReference && rebuiltReference.get() == equivalent,
                        "reference loss replaces the weak owner before further hits");
                check(get.invoke(cache, equivalent, x, z) == rebuilt, "reconstructed column is cached");

                var restored = generator.column(x, z).orElseThrow();
                check(restored.equals(beforeSwitch) && restored != rebuilt,
                        "normal generator call restores its actual scene after the disposable control");
                check(((WeakReference<?>) owner.get(cache)).get() == original,
                        "restored cache has no foreign scene owner");
            } finally {
                // Only the current QA thread's working set is removed; no worker shutdown is claimed.
                local.remove();
            }
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot inspect V5 column cache ownership", failure);
        }
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError("V5 column cache: " + message);
        assertions++;
    }
}
