package com.geolab.worldgen.v5.dag.ops;

import java.util.List;

/** Focused S01 family contract: variants are geometry-derived, not label-only. */
public final class S01HornFamilyTest {
    public static void main(String[] args) {
        check(profile(64, 68, 72).variantKey().equals("horn_symmetric"), "symmetric variant");
        check(profile(32, 56, 64, 36, 58, 66).variantKey().equals("horn_asymmetric"),
                "asymmetric variant");
        check(profile(40, 44, 48).variantKey().equals("tall_narrow_peak"), "tall narrow variant");
        check(profile(86, 92, 94).variantKey().equals("low_stocky_peak"), "low stocky variant");
        check(profile(40, 55, 60, 50).variantKey().equals("residual_polyhedral_peak"),
                "polyhedral variant");
        check(profileWithZeroLowering().variantKey().isEmpty(), "invalid profile rejected");

        var labels = com.geolab.worldgen.v5.dag.S2ObservationSearch.landformLabels(
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.VERSION);
        for (String key : List.of("horn_symmetric", "horn_asymmetric",
                "residual_polyhedral_peak", "tall_narrow_peak", "low_stocky_peak")) {
            check(labels.containsKey(key) && labels.get(key).startsWith("S01"), "missing label " + key);
        }
        check(!com.geolab.worldgen.v5.dag.S2ObservationSearch.landformLabels(
                com.geolab.worldgen.v5.dag.S2MacroPatchEngine.RETREAT_VERSION).containsKey("horn_symmetric"),
                "retreat model advertises S01");
        System.out.println("S01_HORN_FAMILY_OK variants=5 labels=5");
    }

    private static CirqueCrownProfile.Profile profile(int... radii) {
        int count = radii.length >= 6 ? 3 : radii.length;
        var sides = new java.util.ArrayList<CirqueCrownProfile.Side>();
        for (int i = 0; i < count; i++) {
            int current = radii[i];
            int old = radii.length >= 6 ? radii[count + i] : current + 4;
            sides.add(side(i, old, current));
        }
        return new CirqueCrownProfile.Profile(0, 0, sides);
    }

    private static CirqueCrownProfile.Profile profileWithZeroLowering() {
        return new CirqueCrownProfile.Profile(0, 0, List.of(
                side(0, 64, 60), side(1, 68, 64), new CirqueCrownProfile.Side(
                        new CirqueSummitSources.Wall(0, 0, 1, 1, 2.0, 2.0), 72, 68, 0)));
    }

    private static CirqueCrownProfile.Side side(int index, int oldRadius, int radius) {
        double angle = index * (Math.PI * 2.0 / 4.0);
        int wallX = (int) Math.round(Math.cos(angle) * radius);
        int wallZ = (int) Math.round(Math.sin(angle) * radius);
        return new CirqueCrownProfile.Side(
                new CirqueSummitSources.Wall(0, 0, wallX, wallZ, 2.0 + index, angle),
                oldRadius, radius, Math.max(1, oldRadius - radius));
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
