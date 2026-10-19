package com.geolab.worldgen.contract;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

final class ContractValues {
    private ContractValues() {}

    static String text(String value, String name) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + name);
        return value;
    }

    static Map<String, String> strings(Map<String, String> source) {
        TreeMap<String, String> copy = new TreeMap<>();
        Objects.requireNonNull(source, "source").forEach((key, value) ->
                copy.put(text(key, "key"), Objects.requireNonNull(value, "value")));
        return Collections.unmodifiableMap(copy);
    }

    static Set<String> strings(Set<String> source) {
        TreeSet<String> copy = new TreeSet<>();
        for (String value : Objects.requireNonNull(source, "source")) copy.add(text(value, "value"));
        return Collections.unmodifiableSet(copy);
    }
}
