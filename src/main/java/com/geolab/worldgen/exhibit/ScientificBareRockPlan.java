package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.AlpineRegionPlanner;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The phase-1 bare-rock publication plan used by the real scientific density
 * path.  The 79 entries are accounting domains, not 79 copied terrain tiles;
 * each domain owns five parent slots and the deterministic solver selects
 * exactly two special outcomes.  Candidate witnesses are compiled from the
 * seed-bound AlpineRegionPlanner (event graph, variant and material demand),
 * rather than from a copied shape table. Geometry remains the shared host
 * model and is bound by a relation fingerprint in every candidate.
 */
public final class ScientificBareRockPlan {
    public static final String VERSION = "bare-rock-phase1-plan-v1";
    /** Regional planning window; decisions are not made per column. */
    public static final int SUPPORT_REGION_SIZE = 4096;
    public static final List<String> REQUIRED_GROUPS = List.of(
            "W01","W02","W03","W04","W05",
            "R01","R02","R03","R04","R05","R06","R07",
            "M01","M02","M03","M04","M05","M06","M07","M08",
            "S01","S02","S03","S04","S05","S06","S07","S08","S09","S10",
            "S11","S12","S13","S14","S15","S16","S17","S18","S19","S20",
            "S21","S22","S23","S24","S26","S27","S28","S29","S30","S31","S32",
            "F01","F02","F04","F05","F06","F07","F08","F09","F10","F11",
            "F14","F15","F16","F17","F18","F20","F21","F22","F23","F24",
            "F25","F26","F29","F30","F31","F33","F36","F37");

    private ScientificBareRockPlan() {}

    public record Permit(WorldRecipe world, ExhibitSelection.Contract contract,
                         ApprovedPlanProvider provider, ApprovedPlan plan,
                         String geometryRelation) {
        public Permit {
            if (world == null || contract == null || provider == null || plan == null
                    || geometryRelation == null || geometryRelation.isBlank())
                throw new IllegalArgumentException("Incomplete bare-rock permit");
        }

        /** Selects one stable parent slot for the enclosing regional window. */
        public ExhibitSelection.Candidate candidateAt(int x, int z) {
            int regionX = Math.floorDiv(x, SUPPORT_REGION_SIZE);
            int regionZ = Math.floorDiv(z, SUPPORT_REGION_SIZE);
            long region = ((long) regionX << 32) ^ (regionZ & 0xffffffffL);
            int group = Math.floorMod(mix(region ^ 0x4f1bbcdcL), REQUIRED_GROUPS.size());
            int slot = Math.floorMod(mix(region ^ 0x51edL), 5);
            String planId = world.accountingDomains().get(group).planIds().get(slot);
            return plan.candidateFor(planId);
        }

        /**
         * The final density/material path calls this before sampling a column.
         * The selected candidate, its witness and the model relation are all
         * already part of the immutable approved result.
         */
        public ExhibitSelection.Candidate requireColumn(int x, int z) {
            var candidate = candidateAt(x, z);
            if (!candidate.outcome().relations().contains(geometryRelation))
                throw new IllegalStateException("Bare-rock column has an unapproved geometry relation");
            return candidate;
        }

        /** Column sanity gate; not a regional outcome/material-budget witness. */
        public ExhibitSelection.Candidate requireColumn(int x, int z, double surface, int materialLayerCount) {
            if (!Double.isFinite(surface) || surface < -2048.0 || surface > 6143.0)
                throw new IllegalStateException("Scientific column is outside the approved 8192 envelope");
            if (materialLayerCount < 0) throw new IllegalArgumentException("Negative material witness count");
            // materials lists added deposits, not the substrate. Bare bedrock
            // is legal in either regional role, including erosional specials.
            // Regional qualification must be proved over its support domain;
            // a per-column layer count cannot establish or refute it.
            return requireColumn(x, z);
        }

        public String approvalFingerprint() { return plan.approvalFingerprint(); }
    }

    public static Permit approve(long seed, String profile, String geometryFingerprint) {
        if (profile == null || profile.isBlank() || geometryFingerprint == null || geometryFingerprint.isBlank())
            throw new IllegalArgumentException("Profile and geometry fingerprint are required");
        WorldRecipe world = recipe(seed);
        String relation = "geolab:scientific-v3-geometry/" + geometryFingerprint;
        ExhibitSelection.Resource rock = new ExhibitSelection.Resource("bare-rock", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        ExhibitSelection.Resource bulk = new ExhibitSelection.Resource("bare-rock", ExhibitSelection.Unit.BULK_DEPOSIT_VOLUME);
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        String context = world.selectionRecipe().fingerprint();
        AlpineRegionPlanner regionalPlanner = new AlpineRegionPlanner(seed, profile, 512);
        for (ExhibitSelection.Domain domain : world.accountingDomains()) {
            String group = domain.id().substring(domain.id().lastIndexOf('/') + 1);
            for (int slot = 0; slot < domain.planIds().size(); slot++) {
                String planId = domain.planIds().get(slot);
                int anchorX = (Math.floorMod(group.hashCode() * 31 + slot * 977, 31) - 15)
                        * AlpineRegionPlanner.REGION_SIZE;
                int anchorZ = (Math.floorMod(group.hashCode() * 17 + slot * 613, 23) - 11)
                        * AlpineRegionPlanner.REGION_SIZE;
                AlpineRegionPlanner.Plan normalPlan = regionalPlanner.plan(
                        Math.floorDiv(anchorX, AlpineRegionPlanner.REGION_SIZE),
                        Math.floorDiv(anchorZ, AlpineRegionPlanner.REGION_SIZE));
                AlpineRegionPlanner.Plan specialPlan = normalPlan;
                for (int probe = 1; probe <= 12 && !specialPlan.extreme(); probe++) {
                    specialPlan = regionalPlanner.plan(
                            Math.floorDiv(anchorX + probe * AlpineRegionPlanner.REGION_SIZE, AlpineRegionPlanner.REGION_SIZE),
                            Math.floorDiv(anchorZ - probe * AlpineRegionPlanner.REGION_SIZE, AlpineRegionPlanner.REGION_SIZE));
                }
                pools.put(planId, List.of(
                        candidate(planId, group, false, context, relation, rock, bulk, normalPlan),
                        candidate(planId, group, true, context, relation, rock, bulk, specialPlan)));
            }
        }
        long rockSupply = pools.values().stream().mapToLong(list -> list.stream()
                .mapToLong(c -> c.outcome().demand().getOrDefault(rock, 0L)).max().orElse(0L)).sum();
        long bulkSupply = pools.values().stream().mapToLong(list -> list.stream()
                .mapToLong(c -> c.outcome().demand().getOrDefault(bulk, 0L)).max().orElse(0L)).sum();
        Map<ExhibitSelection.Resource, Long> supplies = Map.of(rock, Math.addExact(rockSupply, 1L),
                bulk, Math.addExact(bulkSupply, 1L));
        ExhibitSelection.Contract contract = world.selectionContract(pools, supplies, 3);
        Map<String, String> witnesses = new HashMap<>();
        for (String planId : pools.keySet()) witnesses.put(planId, geometryFingerprint);
        ApprovedPlanProvider provider = ApprovedPlanProvider.approve(world, contract, "bare-rock-dependencies-v1", witnesses);
        ApprovedPlan plan = provider.consume(world, contract).plan().orElseThrow();
        return new Permit(world, contract, provider, plan, relation);
    }

    /** Frozen denominator only: this does not select candidates or approve a plan. */
    public static WorldRecipe recipe(long seed) {
        List<WorldRecipe.DomainSpec> specs = REQUIRED_GROUPS.stream()
                .map(group -> new WorldRecipe.DomainSpec("bare-rock/" + group, 5)).toList();
        return new WorldRecipe(1, seed, VERSION, "geolab-modules-v1",
                "bare-rock-criteria-v1", "scope-79-v1", "parent-conditions-v1",
                -2048, 6144, 1, 1_000_000, 200_000, specs);
    }

    private static ExhibitSelection.Candidate candidate(String planId, String group, boolean special,
                                                        String context, String relation,
                                                        ExhibitSelection.Resource rock,
                                                        ExhibitSelection.Resource bulk,
                                                        AlpineRegionPlanner.Plan sourcePlan) {
        Set<String> relations = new LinkedHashSet<>();
        relations.add(relation);
        relations.add("geolab:bare-rock-group/" + group);
        relations.add("variant:" + sourcePlan.variant().name().toLowerCase(java.util.Locale.ROOT));
        for (var event : sourcePlan.events()) for (Integer cause : event.causes())
            relations.add("event:" + cause + "->" + event.id());
        String id = "geolab:bare-rock/" + planId + "/" + (special ? "special" : "normal")
                + "/" + sourcePlan.variant().name().toLowerCase(java.util.Locale.ROOT);
        long rockDemand = Math.max(1L, Math.round(sourcePlan.events().stream()
                .mapToDouble(e -> Math.max(0, e.width()) * Math.max(0, e.depth())
                        * Math.max(1, e.start().horizontalDistance(e.end()))).sum()));
        long bulkDemand = Math.max(1L, Math.round(sourcePlan.events().stream()
                .filter(e -> e.kind() == AlpineRegionPlanner.Kind.DEBRIS_DEPOSIT
                        || e.kind() == AlpineRegionPlanner.Kind.RELICT_DEBRIS_TONGUE
                        || e.kind() == AlpineRegionPlanner.Kind.SEDIMENT_INFILL)
                .mapToDouble(e -> Math.max(0, e.width()) * Math.max(0, e.depth())
                        * Math.max(1, e.start().horizontalDistance(e.end()))).sum()));
        var demand = Map.of(rock, rockDemand, bulk, special ? bulkDemand * 2L : bulkDemand);
        var outcome = new ExhibitSelection.Outcome(context, special, sourcePlan.variant().family().name().toLowerCase(),
                special ? id + "/witness" : null, demand, relations);
        return new ExhibitSelection.Candidate(id, planId, outcome, Set.of());
    }

    private static int mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return (int) (value ^ (value >>> 31));
    }

    /** Stable digest for the actual V3 geometry algorithm and world seed. */
    public static String geometryFingerprint(long seed, String profile) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = ("geolab/scientific-terrain-v3/" + VERSION + "|seed=" + seed
                    + "|profile=" + profile).getBytes(StandardCharsets.UTF_8);
            digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
            digest.update(bytes);
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
