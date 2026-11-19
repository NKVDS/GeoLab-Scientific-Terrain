package com.geolab.worldgen.v5.climate;

public final class TriCellAtmosphericCirculationTest {
    private static int checks;

    public static void main(String[] args) {
        testCellAssignment();
        testWindBeltAssignment();
        testWindVectorComponents();
        testCirculationDirections();
        System.out.println("TriCellAtmosphericCirculationTest passed: " + checks + " checks");
    }

    private static void testCellAssignment() {
        check(TriCellAtmosphericCirculation.cellForLatitude(0.0) == TriCellAtmosphericCirculation.CellType.HADLEY, "equator cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(15.0) == TriCellAtmosphericCirculation.CellType.HADLEY, "15 deg cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(-25.0) == TriCellAtmosphericCirculation.CellType.HADLEY, "-25 deg cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(45.0) == TriCellAtmosphericCirculation.CellType.FERREL, "45 deg cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(-50.0) == TriCellAtmosphericCirculation.CellType.FERREL, "-50 deg cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(75.0) == TriCellAtmosphericCirculation.CellType.POLAR, "75 deg cell");
        check(TriCellAtmosphericCirculation.cellForLatitude(-85.0) == TriCellAtmosphericCirculation.CellType.POLAR, "-85 deg cell");
    }

    private static void testWindBeltAssignment() {
        check(TriCellAtmosphericCirculation.windBeltForLatitude(2.0) == TriCellAtmosphericCirculation.WindBelt.ITCZ_DOLDRUMS, "itcz");
        check(TriCellAtmosphericCirculation.windBeltForLatitude(15.0) == TriCellAtmosphericCirculation.WindBelt.TRADE_WINDS, "trades");
        check(TriCellAtmosphericCirculation.windBeltForLatitude(30.0) == TriCellAtmosphericCirculation.WindBelt.SUBTROPICAL_HIGH, "subtropical high");
        check(TriCellAtmosphericCirculation.windBeltForLatitude(45.0) == TriCellAtmosphericCirculation.WindBelt.PREVAILING_WESTERLIES, "westerlies");
        check(TriCellAtmosphericCirculation.windBeltForLatitude(60.0) == TriCellAtmosphericCirculation.WindBelt.POLAR_FRONT, "polar front");
        check(TriCellAtmosphericCirculation.windBeltForLatitude(75.0) == TriCellAtmosphericCirculation.WindBelt.POLAR_EASTERLIES, "polar easterlies");
    }

    private static void testWindVectorComponents() {
        var w = TriCellAtmosphericCirculation.WindVector.of(3.0, 4.0);
        near(w.speed(), 5.0, 1e-9, "magnitude");
        check(w.mcDx() == 3.0, "mcDx matches u");
        check(w.mcDz() == -4.0, "mcDz matches -v");
        near(w.headingDeg(), Math.toDegrees(Math.atan2(3.0, 4.0)), 1e-6, "heading");
    }

    private static void testCirculationDirections() {
        long seed = 888L;
        // Ferrel cell in NH (45° N): Westerlies should blow Eastward (u > 0) and poleward (v > 0)
        var nhFerrel = TriCellAtmosphericCirculation.sampleWind(0, 0, 45.0, seed);
        check(nhFerrel.u() > 0, "NH westerlies must have positive zonal velocity (blowing East)");
        check(nhFerrel.v() > 0, "NH westerlies must have positive meridional velocity (blowing North)");

        // Ferrel cell in SH (-45° S): Westerlies should blow Eastward (u > 0) and poleward (v < 0)
        var shFerrel = TriCellAtmosphericCirculation.sampleWind(0, 0, -45.0, seed);
        check(shFerrel.u() > 0, "SH westerlies must have positive zonal velocity (blowing East)");
        check(shFerrel.v() < 0, "SH westerlies must have negative meridional velocity (blowing South)");

        // Trade winds in NH (15° N): Northeast trades blow Westward (u < 0) and equatorward (v < 0)
        var nhTrade = TriCellAtmosphericCirculation.sampleWind(0, 0, 15.0, seed);
        check(nhTrade.u() < 0, "NH trades must blow Westward (u < 0)");
        check(nhTrade.v() < 0, "NH trades must blow toward equator (v < 0)");

        // Polar easterlies in NH (75° N): Blow Westward (u < 0) and equatorward (v < 0)
        var nhPolar = TriCellAtmosphericCirculation.sampleWind(0, 0, 75.0, seed);
        check(nhPolar.u() < 0, "NH polar easterlies blow Westward (u < 0)");
        check(nhPolar.v() < 0, "NH polar easterlies blow equatorward (v < 0)");
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + ": " + a + " vs " + b);
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
