package com.geolab.worldgen;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Arrays;
import java.util.HashMap;
import java.util.function.IntConsumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Per-chunk immutable packed payloads; containers, palettes and locks remain independent. */
public final class ScientificPackedStorage {
    private ScientificPackedStorage() {}

    public static boolean isManaged(BitStorage storage) { return storage instanceof Shared; }

    public static boolean sameImmutablePayload(BitStorage a, BitStorage b) {
        return a instanceof Shared left && b instanceof Shared right
                && left.shared && right.shared && left.backing == right.backing;
    }

    /** Read-only native packet operations must not export a mutable backing array. */
    public static int serializedPayloadBytes(BitStorage storage) {
        var backing = storage instanceof Shared shared ? shared.backing : storage;
        return backing.getRaw().length * Long.BYTES;
    }

    public static void writePayload(BitStorage storage, FriendlyByteBuf buffer) {
        var backing = storage instanceof Shared shared ? shared.backing : storage;
        for (long value : backing.getRaw()) buffer.writeLong(value);
    }

    public static void compact(ChunkAccess chunk) {
        if (chunk.getMinY() != TallWorldSpec.MIN_Y || chunk.getHeight() != TallWorldSpec.HEIGHT) return;
        var pool = new Pool();
        for (var section : chunk.getSections()) {
            section.acquire();
            try {
                ((ScientificUniformPaletteAccess<?>) (Object) section.getStates()).geolab$shareStorageUnchecked(pool);
            } finally { section.release(); }
        }
    }

    public static final class Pool {
        private final HashMap<Key, BitStorage> payloads = new HashMap<>();

        public BitStorage share(BitStorage storage) {
            // A previously exported/mutated array stays exclusive. Tiny and
            // singleton arrays would cost more wrapper metadata than they save.
            if (storage instanceof Shared shared && !shared.shared) return storage;
            var backing = storage instanceof Shared shared ? shared.backing : storage;
            var raw = backing.getRaw();
            if (raw.length < 256) return storage;
            var key = new Key(storage.getBits(), storage.getSize(), raw);
            var canonical = payloads.get(key);
            if (canonical == null) {
                // Previously exported native arrays may still have external owners.
                canonical = backing.copy();
                payloads.put(new Key(storage.getBits(), storage.getSize(), canonical.getRaw()), canonical);
            }
            if (storage instanceof Shared shared && shared.backing == canonical) return storage;
            return new Shared(canonical);
        }
    }

    private record Key(int bits, int size, long[] values) {
        @Override public int hashCode() { return 31 * (31 * bits + size) + Arrays.hashCode(values); }
        @Override public boolean equals(Object other) {
            return other instanceof Key key && bits == key.bits && size == key.size && Arrays.equals(values, key.values);
        }
    }

    private static final class Shared implements BitStorage {
        private BitStorage backing;
        private boolean shared = true;

        private Shared(BitStorage backing) { this.backing = backing; }

        private void own() {
            if (shared) {
                backing = backing.copy();
                shared = false;
            }
        }

        @Override public int getAndSet(int index, int value) { own(); return backing.getAndSet(index, value); }
        @Override public void set(int index, int value) { own(); backing.set(index, value); }
        @Override public int get(int index) { return backing.get(index); }
        // Native packet reads write directly into this array. All raw exports,
        // must conservatively detach first. The narrow packet read-only path
        // above copies primitive values to the buffer without exporting aliases.
        @Override public long[] getRaw() { own(); return backing.getRaw(); }
        @Override public int getSize() { return backing.getSize(); }
        @Override public int getBits() { return backing.getBits(); }
        @Override public void getAll(IntConsumer output) { backing.getAll(output); }
        @Override public void unpack(int[] output) { backing.unpack(output); }
        @Override public BitStorage copy() { return shared ? new Shared(backing) : backing.copy(); }
    }
}
