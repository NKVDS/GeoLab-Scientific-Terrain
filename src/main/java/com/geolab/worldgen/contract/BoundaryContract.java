package com.geolab.worldgen.contract;

import java.util.Map;
import java.util.Objects;

/** A detector's explicit boundary evidence, including unavailable boundaries. */
public record BoundaryContract(String id, String owner, PlanningLayer layer,
                               String domain, String epoch, String version,
                               Status status, Map<String, String> terms) {
    public enum Status { SATISFIED, UNAVAILABLE, UNKNOWN }

    public BoundaryContract {
        id = ContractValues.text(id, "id");
        owner = ContractValues.text(owner, "owner");
        Objects.requireNonNull(layer, "layer");
        domain = ContractValues.text(domain, "domain");
        epoch = ContractValues.text(epoch, "epoch");
        version = ContractValues.text(version, "version");
        Objects.requireNonNull(status, "status");
        terms = ContractValues.strings(terms);
    }

    public RecipeFingerprint fingerprint() {
        return new CanonicalHash("geolab.boundary-contract.v1").text(id).text(owner)
                .number(layer.number()).text(domain).text(epoch).text(version)
                .text(status.name()).strings(terms).finish();
    }
}
