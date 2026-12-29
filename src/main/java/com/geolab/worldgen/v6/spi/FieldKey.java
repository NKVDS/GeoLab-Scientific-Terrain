package com.geolab.worldgen.v6.spi;

import java.util.Objects;
import java.util.function.Function;

/**
 * Typed immutable key for querying geophysical, planetary, or lazily derived pure-function
 * channels from a {@link FoundationFieldBus} without mutating core storage.
 */
public final class FieldKey<T> {
    private final String id;
    private final Class<T> valueType;
    private final Function<FoundationFieldBus.PointQuery, T> derivedComputer;

    private FieldKey(String id, Class<T> valueType, Function<FoundationFieldBus.PointQuery, T> derivedComputer) {
        this.id = Objects.requireNonNull(id, "id");
        this.valueType = Objects.requireNonNull(valueType, "valueType");
        if (id.isBlank()) throw new IllegalArgumentException("FieldKey id cannot be blank");
        this.derivedComputer = derivedComputer;
    }

    public static <T> FieldKey<T> primary(String id, Class<T> valueType) {
        return new FieldKey<>(id, valueType, null);
    }

    /**
     * Creates a pure-function derived channel so future modules can compute specialized
     * indices (e.g. karst dissolution potential) on top of core Pre-Batch fields with zero
     * modifications to {@link FoundationFieldBus} or existing modules.
     */
    public static <T> FieldKey<T> derived(String id, Class<T> valueType,
                                          Function<FoundationFieldBus.PointQuery, T> computer) {
        return new FieldKey<>(id, valueType, Objects.requireNonNull(computer, "computer"));
    }

    public String id() { return id; }
    public Class<T> valueType() { return valueType; }
    public boolean isDerived() { return derivedComputer != null; }
    public Function<FoundationFieldBus.PointQuery, T> derivedComputer() { return derivedComputer; }

    @Override public boolean equals(Object o) {
        return this == o || (o instanceof FieldKey<?> other && id.equals(other.id) && valueType.equals(other.valueType));
    }

    @Override public int hashCode() {
        return Objects.hash(id, valueType);
    }

    @Override public String toString() {
        return "FieldKey[" + id + "]";
    }
}
