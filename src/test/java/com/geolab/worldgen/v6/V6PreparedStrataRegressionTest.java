package com.geolab.worldgen.v6;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.CausalDomainEnvelope;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import java.util.EnumSet;

public final class V6PreparedStrataRegressionTest {
    private static final long[] SEEDS = {0L, -1L, 73L, 81L, Long.MIN_VALUE};
    private static final String[] SKELETONS = {
            "DEEPLY_INCISED_RANGE", "ELEVATED_ALPINE_PLATEAU", "BROAD_OROGENIC_BELT"
    };
    private static final int[][] COORDINATES = {
            {0, 0}, {-2048, 512}, {131_071, -65_537}, {-29_000_001, 29_000_000},
            {-769_979, -478_415}, {-769_980, -478_415}, {-859_235, 266_082}
    };
    private static final int MIN_ELEVATION_M = -1024;
    private static final int MAX_ELEVATION_M = 7167;
    // Captured from the unchanged pre-repair V6 jar (SHA-256 366b60cc11fe3fc8df40c2fca7ea7b18be73ec3a03b6fb5e58dc059d8036837c).
    private static final long ORIGINAL_ROCK_HASH = 0x7D32_9AA4_A093_6146L;

    private V6PreparedStrataRegressionTest() {}

    public static void main(String[] args) {
        verifyContactAndIntrusionFixtures();
        var a = fields(73, SKELETONS[0], 0);
        var b = fields(73, SKELETONS[0], 2);
        var initial = a.crustAt(60, -35);
        check(a.crustAt(60, -35) == initial, "Same-column crust work was repeated");
        check(!initial.equals(b.crustAt(60, -35)), "Pre-batch retry reused another sampler's crust");
        check(a.crustAt(60, -35).equals(initial), "Sampler switch changed the original column");
        var column = a.lithologyColumnAt(60, -35);
        check(column == a.lithologyColumnAt(60, -35), "Strata should be prepared once per worker column");
        a.geothermalAt(61, -35);
        check(column.rockAt(3000) == a.lithologyAt(60, 3000, -35).rockType(),
                "Column eviction must leave the prepared object immutable");
        long fingerprint = rockFingerprint();
        check(fingerprint == ORIGINAL_ROCK_HASH,
                "Original V6 rock realization changed: " + Long.toUnsignedString(fingerprint, 16));
        verifyPreparedAndFullQueries();
        System.out.println("V6_PREPARED_STRATA_REGRESSION_OK");
    }

    private static long rockFingerprint() {
        long hash = 0xCBF2_9CE4_8422_2325L;
        var observed = EnumSet.noneOf(ScientificRockType.class);
        for (long seed : SEEDS) {
            for (String skeleton : SKELETONS) {
                for (int attempt = 0; attempt < 3; attempt++) {
                    FoundationFieldBus fields = fields(seed, skeleton, attempt);
                    for (int[] coordinate : COORDINATES) {
                        int x = coordinate[0];
                        int z = coordinate[1];
                        var column = fields.lithologyColumnAt(x, z);
                        for (int elevation = MIN_ELEVATION_M; elevation <= MAX_ELEVATION_M; elevation++) {
                            ScientificRockType rock = column.rockAt(elevation);
                            observed.add(rock);
                            hash = (hash ^ rock.name().hashCode()) * 0x100_0000_01B3L;
                        }
                    }
                }
            }
        }
        check(observed.size() >= 10, "Golden sample must exercise several geological provinces: " + observed);
        return hash;
    }

    private static void verifyContactAndIntrusionFixtures() {
        var fields = fields(0L, SKELETONS[0], 0);
        check(fields.magmaAt(-769_979, -478_415).nearestContactDistanceM() < 215.0
                        && fields.lithologyAt(-769_979, 0, -478_415).contactMetamorphicAureole(),
                "Inside-contact fixture must exercise contact metamorphism");
        check(fields.magmaAt(-769_980, -478_415).nearestContactDistanceM() >= 215.0
                        && !fields.lithologyAt(-769_980, 0, -478_415).contactMetamorphicAureole(),
                "Outside-contact fixture must remain outside the aureole");
        check(fields.magmaAt(-859_235, 266_082).plutonIntensity() > 0.74,
                "Intrusion fixture must cross the pluton ceiling within the full-height golden sample");
    }

    private static void verifyPreparedAndFullQueries() {
        for (long seed : SEEDS) {
            for (String skeleton : SKELETONS) {
                for (int attempt = 0; attempt < 3; attempt++) {
                    var fields = fields(seed, skeleton, attempt);
                    for (int[] coordinate : COORDINATES) {
                        int x = coordinate[0];
                        int z = coordinate[1];
                        var column = fields.lithologyColumnAt(x, z);
                        ScientificRockType previous = null;
                        for (int elevation = MIN_ELEVATION_M; elevation <= MAX_ELEVATION_M; elevation++) {
                            ScientificRockType rock = column.rockAt(elevation);
                            if (elevation % 257 == 0 || rock != previous) {
                                check(rock == fields.lithologyAt(x, elevation, z).rockType(),
                                        "Prepared/full query mismatch at " + seed + "/" + x + "/" + elevation + "/" + z);
                                if (previous != null) {
                                    check(previous == fields.lithologyAt(x, elevation - 1, z).rockType(),
                                            "Stratum lower boundary mismatch at " + seed + "/" + x + "/" + elevation + "/" + z);
                                }
                            }
                            previous = rock;
                        }
                    }
                }
            }
        }
    }

    private static V6GeophysicalFieldSampler fields(long seed, String skeleton, int attempt) {
        var identity = new V6WorldIdentity(
                1, V6WorldIdentity.ARCHITECTURE_MAJOR,
                V6WorldIdentity.ScopeMode.DESIGNATED_SYSTEM, V6WorldIdentity.GLACIATED_ALPINE_ID,
                seed, -2048, 8192, -1024, 90_000, 42.5, 42_500,
                V6DeterministicHash.mix64(seed ^ 0x5636_504C_414E_4554L), "Dc", "Im-C", "w",
                skeleton, 726, 3556, "test");
        var envelope = new CausalDomainEnvelope(
                V6WorldIdentity.GLACIATED_ALPINE_ID, "Dc", 48.0, 62.0,
                2050.0, 3320.0, 1750.0, 4580.0, 3520.0, true);
        return new V6GeophysicalFieldSampler(identity, envelope, attempt);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
