package com.geolab.worldgen.performance;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/** Nonwaiting storage-owner exclusion; callers acquire approval authority first. */
public final class SectionWritePermits {
    private static final ConcurrentHashMap<IdentityKey, Object> ACTIVE = new ConcurrentHashMap<>();

    private SectionWritePermits() {}

    /** Run one bounded section, never wait for another writer while holding approval authority. */
    public static void withPermit(Object storageOwner, Runnable writes) {
        IdentityKey key = new IdentityKey(Objects.requireNonNull(storageOwner, "storage owner"));
        Objects.requireNonNull(writes, "section writes");
        Object permit = new Object();
        if (ACTIVE.putIfAbsent(key, permit) != null)
            throw new IllegalStateException("Section write blocked: storage owner already has an active writer");
        try {
            writes.run();
        } finally {
            ACTIVE.remove(key, permit);
        }
    }

    private static final class IdentityKey {
        private final Object owner;
        private final int hash;

        IdentityKey(Object owner) {
            this.owner = owner;
            this.hash = System.identityHashCode(owner);
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            return other instanceof IdentityKey key && owner == key.owner;
        }
    }
}
