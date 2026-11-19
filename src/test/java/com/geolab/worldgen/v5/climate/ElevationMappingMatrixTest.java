package com.geolab.worldgen.v5.climate;

public final class ElevationMappingMatrixTest {
    private static int checks;

    public static void main(String[] args) {
        testAllThermalCodesContainment();
        testMonotonicityAcrossThermalZones();
        testSkeletonMorphologyModifications();
        testMoistureIndexElaAdjustments();
        System.out.println("ElevationMappingMatrixTest passed: " + checks + " checks");
    }

    private static void testAllThermalCodesContainment() {
        String[] codes = {"A", "B", "C", "Do", "Dc", "E", "F", "AUTO"};
        String[] skeletons = {"DEEPLY_INCISED_RANGE", "ELEVATED_ALPINE_PLATEAU", "FAULT_BLOCK_ESCARPMENT"};
        String[] moistures = {"Im-A", "Im-B", "Im-C", "Im-D_E"};

        for (String c : codes) {
            for (String s : skeletons) {
                for (String m : moistures) {
                    var profile = ElevationMappingMatrix.resolve(c, s, m);
                    check(profile.regionalMinY() >= -1500, "minY within natural envelope");
                    check(profile.regionalMaxY() <= 4000, "maxY within natural envelope");
                    check(profile.regionalMaxY() > profile.regionalMinY(), "maxY > minY");
                    check(profile.spanY() >= 500, "spanY >= 500");
                    check(profile.minElevationMetres() >= -476, "minElevation >= -476m");
                    check(profile.maxElevationMetres() <= 5024, "maxElevation <= 5024m");
                }
            }
        }
    }

    private static void testMonotonicityAcrossThermalZones() {
        var a = ElevationMappingMatrix.resolve("A", "DEEPLY_INCISED_RANGE");
        var c = ElevationMappingMatrix.resolve("C", "DEEPLY_INCISED_RANGE");
        var dc = ElevationMappingMatrix.resolve("Dc", "DEEPLY_INCISED_RANGE");
        var e = ElevationMappingMatrix.resolve("E", "DEEPLY_INCISED_RANGE");
        var f = ElevationMappingMatrix.resolve("F", "DEEPLY_INCISED_RANGE");

        // Tropical alpine valleys are much higher than polar valleys
        check(a.minElevationMetres() > c.minElevationMetres(), "A valley > C valley");
        check(c.minElevationMetres() > dc.minElevationMetres(), "C valley > Dc valley");
        check(dc.minElevationMetres() > e.minElevationMetres(), "Dc valley > E valley");
        check(e.minElevationMetres() > f.minElevationMetres(), "E valley > F valley");

        // Tropical snowline ELA is much higher than polar snowline
        check(a.baselineElaMetres() > dc.baselineElaMetres(), "A ELA > Dc ELA");
        check(dc.baselineElaMetres() > e.baselineElaMetres(), "Dc ELA > E ELA");
        check(e.baselineElaMetres() > f.baselineElaMetres(), "E ELA > F ELA");
    }

    private static void testSkeletonMorphologyModifications() {
        var canyon = ElevationMappingMatrix.resolve("Dc", "DEEPLY_INCISED_RANGE");
        var plateau = ElevationMappingMatrix.resolve("Dc", "ELEVATED_ALPINE_PLATEAU");
        var scarp = ElevationMappingMatrix.resolve("Dc", "FAULT_BLOCK_ESCARPMENT");

        // Plateau lifts valley floor significantly (+500m)
        check(plateau.minElevationMetres() >= canyon.minElevationMetres() + 450, "plateau base lift");
        check(scarp.minElevationMetres() >= canyon.minElevationMetres() + 150, "scarp base lift");
        check(plateau.regionalMaxY() <= 4000, "plateau stays within 4000 ceiling");
    }

    private static void testMoistureIndexElaAdjustments() {
        int elaHumid = ElevationMappingMatrix.effectiveElaMetres("Dc", "Im-A");
        int elaBase = ElevationMappingMatrix.effectiveElaMetres("Dc", "Im-B");
        int elaSubhumid = ElevationMappingMatrix.effectiveElaMetres("Dc", "Im-C");
        int elaArid = ElevationMappingMatrix.effectiveElaMetres("Dc", "Im-D_E");

        check(elaHumid < elaBase, "Im-A lowers ELA due to heavy accumulation");
        check(elaBase < elaSubhumid, "Im-C raises ELA");
        check(elaSubhumid < elaArid, "Im-D_E raises ELA further due to aridity");
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
