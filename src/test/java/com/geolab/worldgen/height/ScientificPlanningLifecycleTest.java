package com.geolab.worldgen.height;

import java.io.IOException;
import java.util.Arrays;

/** Plain-Java codec and lifecycle regression; no world-save or terrain claim. */
public final class ScientificPlanningLifecycleTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        var approved = ScientificPlanningLifecycle.approved("recipe/next-native-metre", "approval/001");
        check(approved.usable(), "approved state is usable");
        check(approved.matchesRecipe("recipe/next-native-metre"), "recipe identity matches");
        check(approved.matchesApproval("approval/001"), "approval identity matches");
        approved.requireUsable("recipe/next-native-metre", "approval/001");

        byte[] encoded = approved.encode();
        var decoded = ScientificPlanningLifecycle.decode(encoded);
        check(decoded.equals(approved), "strict codec round trips exactly");
        check(Arrays.equals(encoded, decoded.encode()), "encoding is deterministic");
        check(decoded.revoke().state() == ScientificPlanningLifecycle.State.REVOKED,
                "revocation is explicit and immutable");
        fails(() -> decoded.revoke().requireUsable("recipe/next-native-metre", "approval/001"),
                "revoked lifecycle cannot be consumed");
        fails(() -> approved.requireUsable("recipe/changed", "approval/001"),
                "changed recipe cannot consume approval");
        fails(() -> approved.requireUsable("recipe/next-native-metre", "approval/changed"),
                "changed approval cannot consume publication");

        byte[] trailing = Arrays.copyOf(encoded, encoded.length + 1);
        trailing[trailing.length - 1] = 7;
        failsIo(() -> ScientificPlanningLifecycle.decode(trailing), "trailing bytes are rejected");
        byte[] badMagic = encoded.clone();
        badMagic[3] ^= 1;
        failsIo(() -> ScientificPlanningLifecycle.decode(badMagic), "bad framing is rejected");
        System.out.println("SCIENTIFIC_PLANNING_LIFECYCLE_OK assertions=" + assertions + " carrier_only=true");
    }

    private static void fails(Runnable action, String message) {
        try { action.run(); throw new AssertionError("Expected rejection: " + message); }
        catch (IllegalStateException expected) { check(true, message); }
    }

    private static void failsIo(IoAction action, String message) throws Exception {
        try { action.run(); throw new AssertionError("Expected rejection: " + message); }
        catch (IOException expected) { check(true, message); }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    @FunctionalInterface private interface IoAction { void run() throws IOException; }
}
