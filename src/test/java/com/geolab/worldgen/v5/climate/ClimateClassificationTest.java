package com.geolab.worldgen.v5.climate;

public final class ClimateClassificationTest {
    private static int checks;

    public static void main(String[] args) {
        testKoppenMapping();
        testDualLayerCopy();
        System.out.println("ClimateClassificationTest passed: " + checks + " checks");
    }

    private static void testKoppenMapping() {
        check("Af".equals(ClimateClassification.getKoppenCode("A", "f")), "Af");
        check("BWk".equals(ClimateClassification.getKoppenCode("B", "w")), "BWk");
        check("Cfa".equals(ClimateClassification.getKoppenCode("C", "f")), "Cfa");
        check("Csa".equals(ClimateClassification.getKoppenCode("C", "s")), "Csa");
        check("Cfb".equals(ClimateClassification.getKoppenCode("Do", "f")), "Cfb");
        check("Dwb".equals(ClimateClassification.getKoppenCode("Dc", "w")), "Dwb");
        check("Dsc".equals(ClimateClassification.getKoppenCode("E", "s")), "Dsc");
        check("ET".equals(ClimateClassification.getKoppenCode("F", "f")), "ET");

        String full = ClimateClassification.getFullClassificationCode("Dc", "Im-B", "w");
        check(full.contains("Trewartha Dc"), "full code trewartha");
        check(full.contains("Köppen Dwb"), "full code koppen");
        check(full.contains("Im-B"), "full code moisture");
    }

    private static void testDualLayerCopy() {
        for (String code : new String[]{"A", "B", "C", "Do", "Dc", "E", "F"}) {
            String layman = ClimateClassification.getLaymanDescription(code, "Im-B");
            String sci = ClimateClassification.getScientificDescription(code, "Im-B");
            check(!layman.isBlank(), "layman description present for " + code);
            check(!sci.isBlank(), "scientific description present for " + code);
            check(!layman.equals(sci), "layman and scientific differ for " + code);
        }
    }

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }
}
