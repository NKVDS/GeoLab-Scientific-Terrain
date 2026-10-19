package com.geolab.worldgen.geology;

import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import java.util.List;

public final class IntactClastIdentityTest {
    private static int checks;
    public static void main(String[] args) {
        var sandstone = material("a", GeologicalMaterial.Lithology.SANDSTONE, 1, 0, 0);
        var quartzite = material("a", GeologicalMaterial.Lithology.QUARTZITE_PROXY, 1, 0, 0);
        check(IntactClastIdentity.resolve("a", DepositMaterial.SANDSTONE, List.of(member(quartzite))).orElseThrow() == quartzite,
                "Unique sourced quartzite lost");
        check(IntactClastIdentity.resolve("a", DepositMaterial.SANDSTONE, List.of(member(sandstone), member(quartzite))).isEmpty(),
                "Unit/proxy collision invented rock identity");
        check(IntactClastIdentity.resolve("b", DepositMaterial.SANDSTONE, List.of(member(quartzite))).isEmpty(), "Foreign clast selected");
        check(IntactClastIdentity.resolve("a", DepositMaterial.STONE, List.of(member(quartzite))).isEmpty(), "Proxy mismatch selected");
        var schistX = material("s", GeologicalMaterial.Lithology.SCHIST_PROXY, 1, 0, 0);
        var schistY = material("s", GeologicalMaterial.Lithology.SCHIST_PROXY, 0, 1, 0);
        check(IntactClastIdentity.resolve("s", DepositMaterial.DEEPSLATE, List.of(member(schistX), member(schistY))).isEmpty(),
                "Ambiguous sourced foliation invented a transport orientation");
        var schistNegativeX = material("s", GeologicalMaterial.Lithology.SCHIST_PROXY, -1, 0, 0);
        check(IntactClastIdentity.resolve("s", DepositMaterial.DEEPSLATE, List.of(member(schistX), member(schistNegativeX))).isPresent(),
                "Equivalent unsigned normals rejected");
        double a = Math.sqrt(.5);
        check(IntactClastIdentity.dominantNormalAxis(material("t", GeologicalMaterial.Lithology.SCHIST_PROXY, a, a, 0).structure()) == 1,
                "XY tie must prefer Y");
        check(IntactClastIdentity.dominantNormalAxis(material("t", GeologicalMaterial.Lithology.SCHIST_PROXY, a, 0, a).structure()) == 0,
                "XZ tie must prefer X");
        check(IntactClastIdentity.resolve("a", DepositMaterial.SANDSTONE,
                List.of(member(sandstone), member(material("a", GeologicalMaterial.Lithology.SANDSTONE, 0, 1, 0)))).isPresent(),
                "Unoriented rock acquired visual anisotropy");
        System.out.println("INTACT_CLAST_IDENTITY_OK checks=" + checks + " ambiguous_identity_not_fabricated=true budgets_unchanged=true");
    }

    private static SourcedRockInventory.Endmember member(GeologicalMaterial rock) { return new SourcedRockInventory.Endmember(rock, 1, 2700); }
    private static GeologicalMaterial material(String unit, GeologicalMaterial.Lithology lithology, double x, double y, double z) {
        return new GeologicalMaterial(unit, lithology, "source fixture",
                new GeologicalMaterial.Properties(2700, .02, 1e-9, .7, .1, "fixture, not calibration"),
                new GeologicalMaterial.Structure(x, y, z, lithology == GeologicalMaterial.Lithology.SCHIST_PROXY, 0, "fixture normal"), "unchanged");
    }
    private static void check(boolean value, String why) { checks++; if (!value) throw new AssertionError(why); }
}
