package com.geolab.worldgen.exhibit;

/** Planning scaffold checks, not evidence of 79 realized landform groups. */
public final class ScientificBareRockPlanTest {
    private static int assertions;

    public static void main(String[] args) {
        check(ScientificBareRockPlan.REQUIRED_GROUPS.size() == 79, "phase-1 scope has 79 required groups");
        var permit = ScientificBareRockPlan.approve(991L, "typical_landscape",
                ScientificBareRockPlan.geometryFingerprint(991L, "typical_landscape"));
        check(permit.world().domains().size() == 79, "all required groups have accounting domains");
        check(permit.contract().domains().stream().allMatch(d -> d.planIds().size() == 5),
                "each group owns five fixed parent slots");
        int special = 0;
        for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
            var selected = permit.candidateAt(x * 769, z * 769);
            check(selected.outcome().relations().contains(permit.geometryRelation()),
                    "coordinate selection keeps the geometry relation");
            if (selected.outcome().special()) special++;
        }
        check(special >= 1, "coordinate selection exposes approved special outcomes");
        check(permit.candidateAt(100, 100).id().equals(permit.candidateAt(3000, 3000).id()),
                "one regional support window keeps one parent decision");
        check(!permit.candidateAt(0, 0).id().equals(permit.candidateAt(ScientificBareRockPlan.SUPPORT_REGION_SIZE, 0).id()),
                "crossing a support boundary may select another planned parent");
        permit.requireColumn(100, 100, 1200.0, 1);
        // A regional special outcome may be an erosional landform. Its bare
        // bedrock columns do not require an added sediment/debris layer.
        int specialX = 0, specialZ = 0;
        boolean foundSpecial = false;
        for (int rz = -2; rz <= 2 && !foundSpecial; rz++) {
            for (int rx = -2; rx <= 2; rx++) {
                int x = rx * ScientificBareRockPlan.SUPPORT_REGION_SIZE;
                int z = rz * ScientificBareRockPlan.SUPPORT_REGION_SIZE;
                if (permit.candidateAt(x, z).outcome().special()) {
                    specialX = x; specialZ = z; foundSpecial = true; break;
                }
            }
        }
        check(foundSpecial, "regression uses a genuinely special regional candidate");
        permit.requireColumn(specialX, specialZ, 1200.0, 0);
        check(true, "bare bedrock inside a special region is a legal column");
        boolean rejected=false;
        try { permit.requireColumn(100, 100, 7000.0, 1); } catch (IllegalStateException expected) { rejected=true; }
        check(rejected, "out-of-envelope sampled columns are blocked");
        check(permit.approvalFingerprint().length() == 64, "approved plan has a stable fingerprint");
        System.out.println("SCIENTIFIC_BARE_ROCK_PLAN_OK assertions=" + assertions
                + " domains=" + permit.world().domains().size() + " sampled_special=" + special);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
