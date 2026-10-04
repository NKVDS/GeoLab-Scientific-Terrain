package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.Id;
import java.util.Objects;

/** Absence is not a number and must never be silently converted to zero. */
public sealed interface FactValue<T> {
    record Present<T>(T value) implements FactValue<T> { public Present { Objects.requireNonNull(value); } }
    record NotApplicable<T>(String reason) implements FactValue<T> {
        public NotApplicable { ExtensionTypes.text(reason, "absence reason"); }
    }
    record Uncertain<T>(T lower, T upper, String basis) implements FactValue<T> {
        public Uncertain {
            Objects.requireNonNull(lower); Objects.requireNonNull(upper);
            ExtensionTypes.text(basis, "uncertainty basis");
        }
    }
    record MissingProvider<T>(Id key) implements FactValue<T> { public MissingProvider { Objects.requireNonNull(key); } }
    record Invalid<T>(T value, String reason) implements FactValue<T> {
        public Invalid { ExtensionTypes.text(reason, "invalid fact reason"); }
    }
}
