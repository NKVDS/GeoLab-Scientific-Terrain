package com.geolab.worldgen;

public final class ScientificSingletonPackPolicyTest {
    private static int checks;
    public static void main(String[] args) {
        check(ScientificSingletonPackPolicy.enabled(null), "Validated exact singleton fast path needs no user JVM argument");
        check(!ScientificSingletonPackPolicy.enabled("false"), "Explicit opt-out");
        check(ScientificSingletonPackPolicy.enabled("true"), "Explicit opt-in");
        for (String invalid : new String[]{"TRUE", "False", "1", "", " true"}) {
            try {
                ScientificSingletonPackPolicy.enabled(invalid);
                throw new AssertionError("Invalid property was accepted: " + invalid);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains(ScientificSingletonPackPolicy.PROPERTY), "Diagnostic identifies property");
            }
        }
        for (int size : new int[]{Integer.MIN_VALUE, -1, 0, 1, 63, 64, 65, 4095, 4096, 4097, Integer.MAX_VALUE})
            for (int requested : new int[]{0, 1, 64, 4096})
                check(ScientificSingletonPackPolicy.compatibleSize(size, requested) == (size > 0 && size == requested),
                        "Storage and requested strategy must cover exactly the same positive domain");
        check(!ScientificSingletonPackPolicy.compatibleSize(64, 4096), "Biome storage cannot masquerade as block storage");
        check(!ScientificSingletonPackPolicy.compatibleSize(4096, 64), "Block storage cannot masquerade as biome storage");
        System.out.println("SINGLETON_PACK_POLICY_OK checks=" + checks + " minecraft=false");
    }

    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) throw new AssertionError(reason);
    }
}
