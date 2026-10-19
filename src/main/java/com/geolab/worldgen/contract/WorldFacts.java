package com.geolab.worldgen.contract;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Owned, versioned evidence shared by detectors. Domain is the supported local
 * or parent-reference domain; PRESENT does not certify an entire scientific layer.
 * Parent evidence may carry its immutable fingerprint as the value with unit
 * "sha256", so a shard can reference upstream facts without materializing them.
 */
public final class WorldFacts {
    public enum Status { PRESENT, UNAVAILABLE, UNKNOWN }

    public record Fact(String key, String owner, PlanningLayer layer, String domain,
                       String epoch, String version, String unit, Status status,
                       Optional<String> value) {
        public Fact {
            key = ContractValues.text(key, "key");
            owner = ContractValues.text(owner, "owner");
            Objects.requireNonNull(layer, "layer");
            domain = ContractValues.text(domain, "domain");
            epoch = ContractValues.text(epoch, "epoch");
            version = ContractValues.text(version, "version");
            unit = ContractValues.text(unit, "unit");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(value, "value");
            if ((status == Status.PRESENT) != value.isPresent()) {
                throw new IllegalArgumentException("Only present facts carry a value");
            }
        }
    }

    private final Map<String, Fact> facts;

    public WorldFacts(Collection<Fact> entries) {
        TreeMap<String, Fact> copy = new TreeMap<>();
        for (Fact fact : Objects.requireNonNull(entries, "entries")) {
            Objects.requireNonNull(fact, "fact");
            if (copy.putIfAbsent(fact.key(), fact) != null) throw new IllegalArgumentException("Duplicate fact: " + fact.key());
        }
        facts = Collections.unmodifiableMap(copy);
    }

    public Map<String, Fact> facts() { return facts; }
    public Optional<Fact> find(String key) { return Optional.ofNullable(facts.get(Objects.requireNonNull(key))); }
    public boolean complete() { return facts.values().stream().allMatch(fact -> fact.status() == Status.PRESENT); }

    public RecipeFingerprint fingerprint() {
        CanonicalHash hash = new CanonicalHash("geolab.world-facts.v1").number(facts.size());
        facts.values().forEach(fact -> {
            hash.text(fact.key()).text(fact.owner()).number(fact.layer().number()).text(fact.domain())
                    .text(fact.epoch()).text(fact.version()).text(fact.unit()).text(fact.status().name());
            fact.value().ifPresent(hash::text);
        });
        return hash.finish();
    }
}
