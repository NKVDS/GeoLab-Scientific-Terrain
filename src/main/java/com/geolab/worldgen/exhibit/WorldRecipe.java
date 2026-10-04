package com.geolab.worldgen.exhibit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Frozen P0a planning identity: neither an approved plan nor generated blocks. */
public final class WorldRecipe {
    public record DomainSpec(String parentDomainId, int planCount, ExhibitSelection.Mode mode) {
        public DomainSpec(String parentDomainId, int planCount) {
            this(parentDomainId, planCount, ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
        }
        public DomainSpec {
            if (blank(parentDomainId) || planCount <= 0 || mode == null
                    || (mode == ExhibitSelection.Mode.EXHIBIT_40_PERCENT && planCount % 5 != 0))
                throw new IllegalArgumentException("A domain requires a parent ID and positive slots; exhibits require 5k");
        }
    }

    private final int version;
    private final long seed;
    private final String algorithmVersion, moduleDependencyDigest, criteriaVersion;
    private final String candidatePartitionVersion, parentContractDigest;
    private final int minY, maxYExclusive, modelMetresPerBlock, workLimit;
    private final ExhibitSelection.Mode selectionMode;
    private final long quantizationMicrometres;
    private final List<DomainSpec> domains;
    private final String fingerprint;

    public WorldRecipe(int version, long seed, String algorithmVersion, String moduleDependencyDigest,
                       String criteriaVersion, String candidatePartitionVersion, String parentContractDigest,
                       int minY, int maxYExclusive, int modelMetresPerBlock,
                       long quantizationMicrometres, int workLimit, List<DomainSpec> domains) {
        this(version, seed, algorithmVersion, moduleDependencyDigest, criteriaVersion, candidatePartitionVersion,
                parentContractDigest, minY, maxYExclusive, modelMetresPerBlock, quantizationMicrometres,
                workLimit, domains, ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
    }

    public WorldRecipe(int version, long seed, String algorithmVersion, String moduleDependencyDigest,
                       String criteriaVersion, String candidatePartitionVersion, String parentContractDigest,
                       int minY, int maxYExclusive, int modelMetresPerBlock,
                       long quantizationMicrometres, int workLimit, List<DomainSpec> domains,
                       ExhibitSelection.Mode selectionMode) {
        if (version <= 0 || blank(algorithmVersion) || blank(moduleDependencyDigest)
                || blank(criteriaVersion) || blank(candidatePartitionVersion) || blank(parentContractDigest)
                || minY % 16 != 0 || maxYExclusive % 16 != 0 || maxYExclusive <= minY
                || modelMetresPerBlock <= 0 || quantizationMicrometres <= 0 || workLimit <= 0
                || domains == null || domains.isEmpty() || selectionMode == null)
            throw new IllegalArgumentException("Invalid world planning recipe");
        this.version = version;
        this.seed = seed;
        this.algorithmVersion = algorithmVersion;
        this.moduleDependencyDigest = moduleDependencyDigest;
        this.criteriaVersion = criteriaVersion;
        this.candidatePartitionVersion = candidatePartitionVersion;
        this.parentContractDigest = parentContractDigest;
        this.minY = minY;
        this.maxYExclusive = maxYExclusive;
        this.modelMetresPerBlock = modelMetresPerBlock;
        this.quantizationMicrometres = quantizationMicrometres;
        this.workLimit = workLimit;
        this.selectionMode = selectionMode;
        List<DomainSpec> ordered = new ArrayList<>(domains);
        if (ordered.contains(null)) throw new IllegalArgumentException("Null accounting domain");
        if (selectionMode == ExhibitSelection.Mode.EXHIBIT_40_PERCENT
                && ordered.stream().anyMatch(d -> d.planCount() % 5 != 0))
            throw new IllegalArgumentException("Exhibit accounting domains require 5k slots");
        ordered.sort(Comparator.comparing(DomainSpec::parentDomainId));
        Set<String> ids = new HashSet<>();
        for (DomainSpec domain : ordered)
            if (!ids.add(domain.parentDomainId())) throw new IllegalArgumentException("Duplicate accounting domain");
        this.domains = List.copyOf(ordered);

        Digest digest = new Digest().add("geolab/world-recipe/v2").add(version).add(seed)
                .add(algorithmVersion).add(moduleDependencyDigest).add(criteriaVersion)
                .add(candidatePartitionVersion).add(parentContractDigest).add(minY)
                .add(maxYExclusive).add(modelMetresPerBlock).add(quantizationMicrometres).add(selectionMode.name())
                .add(workLimit).add(ordered.size());
        for (DomainSpec domain : ordered) digest.add(domain.parentDomainId()).add(domain.planCount());
        if (selectionMode == ExhibitSelection.Mode.PRODUCTION_NATURAL)
            digest.add(ExhibitSelection.NATURAL_SELECTION_VERSION);
        this.fingerprint = digest.finish();
    }

    public String fingerprint() { return fingerprint; }
    public ExhibitSelection.Mode selectionMode() { return selectionMode; }
    /** Stable algorithm identity used to reject legacy V3 consumers at production seams. */
    public String algorithmVersion() { return algorithmVersion; }
    public List<DomainSpec> domains() { return domains; }

    /** Every declared recipe input is transitively bound to the finite solver context. */
    public ExhibitSelection.Recipe selectionRecipe() {
        return new ExhibitSelection.Recipe(version, seed, fingerprint, criteriaVersion,
                parentContractDigest, minY, maxYExclusive, modelMetresPerBlock, workLimit);
    }

    /** Construct a finite solver contract against exactly this frozen denominator. */
    public ExhibitSelection.Contract selectionContract(
            Map<String, List<ExhibitSelection.Candidate>> candidates,
            Map<ExhibitSelection.Resource, Long> supplies, int minSpecialFamilies) {
        return new ExhibitSelection.Contract(selectionRecipe(), accountingDomains(),
                candidates, supplies, minSpecialFamilies, selectionMode);
    }

    /** Stable IDs have no preassigned role, random draw, or fixed shape template. */
    public List<ExhibitSelection.Domain> accountingDomains() {
        List<ExhibitSelection.Domain> result = new ArrayList<>();
        for (DomainSpec domain : domains) {
            List<String> planIds = new ArrayList<>(domain.planCount());
            for (int slot = 0; slot < domain.planCount(); slot++) {
                String id = new Digest().add("geolab/accounting-plan/v1").add(fingerprint)
                        .add(domain.parentDomainId()).add(slot).finish();
                planIds.add("plan/" + id);
            }
            result.add(new ExhibitSelection.Domain(domain.parentDomainId(), planIds, selectionMode));
        }
        return List.copyOf(result);
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static final class Digest {
        private final MessageDigest hash;
        private Digest() {
            try { hash = MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        }
        private Digest add(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
            hash.update(bytes);
            return this;
        }
        private Digest add(long value) { return add(Long.toString(value)); }
        private String finish() { return java.util.HexFormat.of().formatHex(hash.digest()); }
    }
}
